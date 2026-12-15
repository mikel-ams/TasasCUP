package com.example.data.remote.parser

import com.example.data.remote.parser.HtmlExtractionUtils.asNullableFiniteDouble
import com.example.data.remote.parser.HtmlExtractionUtils.asPositiveFiniteDouble
import com.example.data.remote.parser.HtmlExtractionUtils.stringField
import com.example.domain.model.BankRate
import com.example.domain.model.DataSourceType
import com.example.domain.model.ParseException
import com.example.domain.model.RateEntry
import com.example.domain.model.WebSnapshot
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.time.ZoneId
import java.time.ZonedDateTime

object ElToqueWebParser {
    val HAVANA: ZoneId = ZoneId.of("America/Havana")

    private val MONTHS = mapOf(
        "enero" to 1,
        "febrero" to 2,
        "marzo" to 3,
        "abril" to 4,
        "mayo" to 5,
        "junio" to 6,
        "julio" to 7,
        "agosto" to 8,
        "septiembre" to 9,
        "setiembre" to 9,
        "octubre" to 10,
        "noviembre" to 11,
        "diciembre" to 12
    )

    private val TS = Regex(
        """(\d{1,2})\s+de\s+([a-záéíóú]+)\s+de\s+(\d{4})\s+a\s+las\s+(\d{1,2}):(\d{2})\s*([ap])\.?\s*m\.?""",
        RegexOption.IGNORE_CASE
    )

    private val KNOWN = listOf(
        "USDT", "ZELLE", "USD", "EUR", "MLC", "CAD", "MXN", "CLA", "BTC", "TRX", "GBP", "CHF"
    )

    private val DEFAULT_NAMES = HtmlExtractionUtils.DEFAULT_CURRENCY_NAMES

    private val ROW = Regex(
        """^1\s*([A-Z]{2,6})\s*(.*?)\s*(\d[\d.,]*)\s*CUP\s*([+\-−]\s*\d[\d.,]*)?\s*$"""
    )

    private val NUM = Regex("""(\d[\d.,]*)\s*([+\-−]\s*\d[\d.,]*)?""")
    private val FORMAL_TABLE_MARKER = Regex("""BPA|BANDEC|BANMET|CADECA""", RegexOption.IGNORE_CASE)
    private val INFORMAL_TABLE_MARKER = Regex("""\b1\s*[A-Z]{2,6}""")
    private val CURRENCY_CODE_HEADER = Regex("""\b([A-Z]{3})\b""")

    fun clean(s: String): String = HtmlExtractionUtils.cleanText(s)

    fun parseNumber(raw: String): Double {
        val compact = raw.replace(" ", "").replace('−', '-')
        val lastDot = compact.lastIndexOf('.')
        val lastComma = compact.lastIndexOf(',')
        val normalized = when {
            lastDot >= 0 && lastComma >= 0 -> {
                if (lastDot > lastComma) compact.replace(",", "")
                else compact.replace(".", "").replace(",", ".")
            }
            lastComma >= 0 -> compact.replace(",", ".")
            else -> compact
        }
        return normalized.toDouble()
    }

    fun parseTimestamps(text: String): List<ZonedDateTime> =
        TS.findAll(clean(text)).mapNotNull { m ->
            val (d, mon, y, h, min, ap) = m.destructured
            val month = MONTHS[mon.lowercase()] ?: return@mapNotNull null
            var hour = h.toInt() % 12
            if (ap.lowercase() == "p") hour += 12
            runCatching {
                ZonedDateTime.of(y.toInt(), month, d.toInt(), hour, min.toInt(), 0, 0, HAVANA)
            }.getOrNull()
        }.toList()

    fun parse(html: String, fetchedAt: ZonedDateTime = ZonedDateTime.now(HAVANA)): WebSnapshot {
        val doc = Jsoup.parse(html)
        val stamps = parseTimestamps(doc.body().text())
        val tsInformal = stamps.getOrNull(0) ?: fetchedAt
        val isInformalApprox = stamps.getOrNull(0) == null
        val tsFormal = stamps.getOrNull(1) ?: tsInformal
        val isFormalApprox = stamps.getOrNull(1) == null

        var informal = emptyList<RateEntry>()
        val formalAccumulator = mutableListOf<BankRate>()

        for (table in doc.select("table")) {
            val txt = clean(table.text())
            when {
                FORMAL_TABLE_MARKER.containsMatchIn(txt) -> {
                    val parsedFormal = parseFormal(table, tsFormal, isFormalApprox)
                    if (parsedFormal.isNotEmpty()) formalAccumulator.addAll(parsedFormal)
                }
                txt.contains("CUP") && INFORMAL_TABLE_MARKER.containsMatchIn(txt) -> {
                    val parsedInformal = parseInformal(table, tsInformal, isInformalApprox)
                    if (parsedInformal.isNotEmpty()) informal = parsedInformal
                }
            }
        }

        val jsonRoots = HtmlExtractionUtils.extractJsonRootsFromDocument(doc)
        if (informal.isEmpty() || formalAccumulator.isEmpty()) {
            for (root in jsonRoots) {
                if (formalAccumulator.isEmpty()) {
                    collectFormalFromJson(root, tsFormal, isFormalApprox, formalAccumulator)
                }
            }
        }

        if (informal.isEmpty()) {
            throw ParseException("Tabla informal no encontrada o vacía en el HTML oficial")
        }

        val formal = formalAccumulator
            .filter { it.buy.isFinite() && it.buy > 0.0 && it.sell.isFinite() && it.sell > 0.0 }
            .distinctBy { it.entity.uppercase() to it.currency.uppercase() }

        val historicalInformal = extractEmbeddedInformalHistory(doc, tsInformal)

        return WebSnapshot(
            informal = informal,
            formal = formal,
            source = DataSourceType.WEB,
            informalTimestamp = tsInformal,
            formalTimestamp = if (formal.isNotEmpty()) tsFormal else null,
            isInformalApproximate = isInformalApprox,
            isFormalApproximate = isFormalApprox,
            fetchedAt = fetchedAt,
            historicalInformal = historicalInformal
        )
    }

    private fun extractEmbeddedInformalHistory(
        doc: Document,
        referenceTs: ZonedDateTime
    ): List<RateEntry> {
        val cutoffMillis = referenceTs.toInstant().toEpochMilli() - HtmlExtractionUtils.THIRTY_DAYS_MILLIS
        val collected = mutableListOf<RateEntry>()

        // 1. Series embebidas en scripts JSON / Next.js (__NEXT_DATA__)
        for (root in HtmlExtractionUtils.extractJsonRootsFromDocument(doc)) {
            collectHistoryFromJson(root, referenceTs, cutoffMillis, collected)
        }

        // 2. Series estilo Chart.js si están presentes en scripts
        for ((label, ts, cup) in HtmlExtractionUtils.extractChartJsSeriesFromScripts(doc, referenceTs)) {
            val code = HtmlExtractionUtils.normalizeCurrencyCode(label) ?: continue
            val epoch = ts.toInstant().toEpochMilli()
            if (epoch < cutoffMillis) continue
            collected.add(
                RateEntry(
                    code = code,
                    name = DEFAULT_NAMES[code] ?: code,
                    cup = cup,
                    delta24h = null,
                    timestamp = ts,
                    source = DataSourceType.WEB.id,
                    isApproximateTimestamp = true
                )
            )
        }

        return collected
            .distinctBy { it.code to it.timestamp.toLocalDate() }
            .sortedBy { it.timestamp.toInstant().toEpochMilli() }
    }

    private fun collectHistoryFromJson(
        element: JsonElement,
        referenceTs: ZonedDateTime,
        cutoffMillis: Long,
        out: MutableList<RateEntry>,
        currencyHint: String? = null
    ) {
        when (element) {
            is JsonArray -> {
                for (item in element) {
                    val obj = item as? JsonObject
                    if (obj != null) {
                        val dateRaw = obj.stringField("date", "fecha", "timestamp", "day", "time", "createdAt")
                        val parsedTs = dateRaw?.let {
                            HtmlExtractionUtils.parseFlexibleDateTime(it, referenceTs.year)
                        }
                        if (parsedTs != null && parsedTs.first.toInstant().toEpochMilli() >= cutoffMillis) {
                            val itemCode = obj.stringField("currency", "code", "moneda", "symbol")
                                ?.let(HtmlExtractionUtils::normalizeCurrencyCode)
                                ?: currencyHint
                            val directVal = (obj["cup"] as? JsonPrimitive
                                ?: obj["value"] as? JsonPrimitive
                                ?: obj["rate"] as? JsonPrimitive
                                ?: obj["price"] as? JsonPrimitive
                                ?: obj["median"] as? JsonPrimitive)
                                ?.asPositiveFiniteDouble()
                            val deltaVal = (obj["delta"] as? JsonPrimitive
                                ?: obj["delta24h"] as? JsonPrimitive
                                ?: obj["change"] as? JsonPrimitive)
                                ?.asNullableFiniteDouble()

                            if (itemCode != null && directVal != null) {
                                out.add(
                                    RateEntry(
                                        code = itemCode,
                                        name = DEFAULT_NAMES[itemCode] ?: itemCode,
                                        cup = directVal,
                                        delta24h = deltaVal,
                                        timestamp = parsedTs.first,
                                        source = DataSourceType.WEB.id,
                                        isApproximateTimestamp = parsedTs.second
                                    )
                                )
                            } else {
                                // Objeto multi-divisa por fecha: { "date": "2026-12-01", "USD": 360, "EUR": 375 }
                                for ((k, v) in obj.entries) {
                                    val c = HtmlExtractionUtils.normalizeCurrencyCode(k) ?: continue
                                    val prim = v as? JsonPrimitive ?: continue
                                    val cup = prim.asPositiveFiniteDouble() ?: continue
                                    out.add(
                                        RateEntry(
                                            code = c,
                                            name = DEFAULT_NAMES[c] ?: c,
                                            cup = cup,
                                            delta24h = null,
                                            timestamp = parsedTs.first,
                                            source = DataSourceType.WEB.id,
                                            isApproximateTimestamp = parsedTs.second
                                        )
                                    )
                                }
                            }
                        }
                    }
                    collectHistoryFromJson(item, referenceTs, cutoffMillis, out, currencyHint)
                }
            }
            is JsonObject -> {
                for ((k, v) in element.entries) {
                    val hint = HtmlExtractionUtils.normalizeCurrencyCode(k) ?: currencyHint
                    collectHistoryFromJson(v, referenceTs, cutoffMillis, out, hint)
                }
            }
            else -> Unit
        }
    }

    private fun parseInformal(
        table: Element,
        ts: ZonedDateTime,
        isApproximate: Boolean
    ): List<RateEntry> {
        val rows = table.select("tr")
        return rows.mapNotNull { tr ->
            val m = ROW.matchEntire(clean(tr.text())) ?: return@mapNotNull null
            var (code, name, value, delta) = m.destructured
            KNOWN.firstOrNull { code.startsWith(it) && code != it }?.let { known ->
                name = code.removePrefix(known) + name
                code = known
            }
            val cleanName = name.trim().ifBlank { DEFAULT_NAMES[code] ?: code }
            val cupValue = runCatching { parseNumber(value) }.getOrNull()
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?: return@mapNotNull null
            val deltaValue = delta.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { parseNumber(raw) }.getOrNull()?.takeIf { it.isFinite() }
            }
            RateEntry(
                code = code,
                name = cleanName,
                cup = cupValue,
                delta24h = deltaValue,
                timestamp = ts,
                source = DataSourceType.WEB.id,
                isApproximateTimestamp = isApproximate
            )
        }
    }

    private fun parseFormal(
        table: Element,
        ts: ZonedDateTime,
        isApproximate: Boolean
    ): List<BankRate> {
        val theadRows = table.select("thead tr")
        val allRows = table.select("tr")
        if (allRows.isEmpty()) return emptyList()

        val headerRows: List<Element> = if (theadRows.isNotEmpty()) {
            theadRows.filterNotNull()
        } else {
            listOfNotNull(allRows.firstOrNull())
        }
        val totalHeaderCols = headerRows.maxOfOrNull { row ->
            row.select("th,td").sumOf { cell ->
                cell.attr("colspan").toIntOrNull()?.coerceAtLeast(1) ?: 1
            }
        } ?: 0
        if (totalHeaderCols < 2) return emptyList()

        // Expandir encabezados multi-fila respetando rowspan y colspan para alinear divisa y COMPRA / VENTA
        val expandedCurrencies = MutableList<String?>(totalHeaderCols) { null }
        val expandedOps = MutableList<String?>(totalHeaderCols) { null }
        val expandedLabels = MutableList<String>(totalHeaderCols) { "" }
        val occupied = Array(headerRows.size) { BooleanArray(totalHeaderCols) }

        for ((rowIdx, hRow) in headerRows.withIndex()) {
            var colCursor = 0
            for (cell in hRow.select("th,td")) {
                while (colCursor < totalHeaderCols && occupied[rowIdx][colCursor]) {
                    colCursor++
                }
                val colspan = cell.attr("colspan").toIntOrNull()?.coerceAtLeast(1) ?: 1
                val rowspan = cell.attr("rowspan").toIntOrNull()?.coerceAtLeast(1) ?: 1
                val cellText = clean(cell.text())
                val detectedCurr = extractHeaderCurrency(cell, cellText)
                val detectedOp = when {
                    cellText.contains("compra", ignoreCase = true) -> "BUY"
                    cellText.contains("venta", ignoreCase = true) -> "SELL"
                    else -> null
                }
                for (rOffset in 0 until rowspan) {
                    val targetRow = rowIdx + rOffset
                    for (cOffset in 0 until colspan) {
                        val cIdx = colCursor + cOffset
                        if (targetRow < headerRows.size && cIdx < totalHeaderCols) {
                            occupied[targetRow][cIdx] = true
                        }
                    }
                }
                for (offset in 0 until colspan) {
                    val cIdx = colCursor + offset
                    if (cIdx < totalHeaderCols) {
                        if (expandedLabels[cIdx].isBlank()) expandedLabels[cIdx] = cellText
                        if (detectedCurr != null && expandedCurrencies[cIdx] == null) {
                            expandedCurrencies[cIdx] = detectedCurr
                        }
                        if (detectedOp != null && expandedOps[cIdx] == null) {
                            expandedOps[cIdx] = detectedOp
                        }
                    }
                }
                colCursor += colspan
            }
        }

        val bodyRows = table.select("tbody tr").ifEmpty { allRows.drop(headerRows.size) }
        if (bodyRows.isEmpty()) return emptyList()

        // Estrategia A: tabla orientada por filas (Entidad | Moneda/Divisa | Compra | Venta)
        val monedaCol = expandedLabels.indexOfFirst {
            it.contains("moneda", ignoreCase = true) ||
                it.contains("divisa", ignoreCase = true) ||
                it.contains("código", ignoreCase = true) ||
                it.contains("codigo", ignoreCase = true)
        }
        val buyHeaderCol = expandedOps.indexOfFirst { it == "BUY" }
        val sellHeaderCol = expandedOps.indexOfFirst { it == "SELL" }
        if (monedaCol >= 0 && (buyHeaderCol >= 0 || sellHeaderCol >= 0) &&
            expandedCurrencies.count { it != null } == 0
        ) {
            return parseFormalRowOriented(
                bodyRows = bodyRows,
                monedaCol = monedaCol,
                buyCol = buyHeaderCol,
                sellCol = sellHeaderCol,
                ts = ts,
                isApproximate = isApproximate
            )
        }

        // Estrategia B: tabla columnar por divisa (con soporte para rowspan en Entidad y filas COMPRA/VENTA separadas)
        val hasOperacionCol = expandedLabels.getOrNull(1)?.let {
            it.contains("operaci", ignoreCase = true) || it.contains("tipo", ignoreCase = true)
        } == true
        val currencyStartCol = expandedCurrencies.indexOfFirst { it != null }.takeIf { it >= 1 } ?: 1

        val results = mutableListOf<BankRate>()
        val splitAccum = linkedMapOf<Pair<String, String>, SplitBuySellAccumulator>()
        var lastEntity: String? = null

        for (tr in bodyRows) {
            val cells = tr.select("th,td")
            if (cells.isEmpty()) continue

            val firstText = clean(cells[0].text())
            if (firstText.equals("Entidad", ignoreCase = true) ||
                firstText.equals("Moneda", ignoreCase = true)
            ) {
                continue
            }

            // Detectar si falta la columna Entidad por rowspan en fila previa
            val firstIsOperation = firstText.equals("COMPRA", ignoreCase = true) ||
                firstText.equals("VENTA", ignoreCase = true) ||
                firstText.contains("COMPRA", ignoreCase = true) && !FORMAL_TABLE_MARKER.containsMatchIn(firstText)
            val entity: String
            val colShift: Int
            if (firstIsOperation && lastEntity != null) {
                entity = lastEntity
                colShift = 1 // cells[0] corresponde a header col 1 (Operación)
            } else {
                if (firstText.isBlank()) continue
                entity = normalizeBankEntityName(firstText)
                lastEntity = entity
                colShift = 0
            }

            val opColIdx = (1 - colShift).takeIf { it in cells.indices }
            val opText = opColIdx?.let { clean(cells[it].text()) }.orEmpty()
            val rowIsBuyOnly = (hasOperacionCol || firstIsOperation) &&
                opText.contains("compra", ignoreCase = true) &&
                !opText.contains("venta", ignoreCase = true)
            val rowIsSellOnly = (hasOperacionCol || firstIsOperation) &&
                opText.contains("venta", ignoreCase = true) &&
                !opText.contains("compra", ignoreCase = true)

            var cellIdx = (currencyStartCol - colShift).coerceAtLeast(if (firstIsOperation) 1 else 1)
            while (cellIdx < cells.size) {
                val headerIdx = cellIdx + colShift
                val currency = expandedCurrencies.getOrNull(headerIdx)
                if (currency == null) {
                    cellIdx++
                    continue
                }

                val cellText = clean(cells[cellIdx].text())
                val nums = extractRatePairs(cellText)

                // Sub-caso B1: dos columnas adyacentes para la misma divisa (COMPRA | VENTA)
                if (expandedCurrencies.getOrNull(headerIdx + 1) == currency && cellIdx + 1 < cells.size) {
                    val nextText = clean(cells[cellIdx + 1].text())
                    val nextNums = extractRatePairs(nextText)
                    val firstOp = expandedOps.getOrNull(headerIdx)
                    val secondOp = expandedOps.getOrNull(headerIdx + 1)
                    val buySide = if (firstOp == "SELL" && secondOp == "BUY") nextNums.firstOrNull() else nums.firstOrNull()
                    val sellSide = if (firstOp == "SELL" && secondOp == "BUY") nums.firstOrNull() else nextNums.firstOrNull()

                    val buyVal = buySide?.first ?: sellSide?.first
                    val sellVal = sellSide?.first ?: buySide?.first
                    if (buyVal != null && sellVal != null) {
                        results.add(
                            BankRate(
                                entity = entity,
                                currency = currency,
                                buy = buyVal,
                                buyDelta = buySide?.second,
                                sell = sellVal,
                                sellDelta = sellSide?.second,
                                timestamp = ts,
                                isApproximateTimestamp = isApproximate
                            )
                        )
                    }
                    cellIdx += 2
                    continue
                }

                // Sub-caso B2: una celda con 2 valores (Compra y Venta)
                if (nums.size >= 2) {
                    results.add(
                        BankRate(
                            entity = entity,
                            currency = currency,
                            buy = nums[0].first,
                            buyDelta = nums[0].second,
                            sell = nums[1].first,
                            sellDelta = nums[1].second,
                            timestamp = ts,
                            isApproximateTimestamp = isApproximate
                        )
                    )
                    cellIdx++
                    continue
                }

                // Sub-caso B3: 1 valor en celda (fila separada COMPRA / VENTA o tasa única / parcial con "-")
                if (nums.size == 1) {
                    val (valNum, valDelta) = nums[0]
                    if (rowIsBuyOnly) {
                        val acc = splitAccum.getOrPut(entity to currency) { SplitBuySellAccumulator() }
                        acc.buy = valNum
                        acc.buyDelta = valDelta
                    } else if (rowIsSellOnly) {
                        val acc = splitAccum.getOrPut(entity to currency) { SplitBuySellAccumulator() }
                        acc.sell = valNum
                        acc.sellDelta = valDelta
                    } else {
                        results.add(
                            BankRate(
                                entity = entity,
                                currency = currency,
                                buy = valNum,
                                buyDelta = valDelta,
                                sell = valNum,
                                sellDelta = valDelta,
                                timestamp = ts,
                                isApproximateTimestamp = isApproximate
                            )
                        )
                    }
                }
                cellIdx++
            }
        }

        for ((key, acc) in splitAccum) {
            val (entity, currency) = key
            val buy = acc.buy ?: acc.sell ?: continue
            val sell = acc.sell ?: acc.buy ?: continue
            results.add(
                BankRate(
                    entity = entity,
                    currency = currency,
                    buy = buy,
                    buyDelta = acc.buyDelta,
                    sell = sell,
                    sellDelta = acc.sellDelta,
                    timestamp = ts,
                    isApproximateTimestamp = isApproximate
                )
            )
        }

        return results
    }

    private fun parseFormalRowOriented(
        bodyRows: List<Element>,
        monedaCol: Int,
        buyCol: Int,
        sellCol: Int,
        ts: ZonedDateTime,
        isApproximate: Boolean
    ): List<BankRate> {
        val out = mutableListOf<BankRate>()
        var lastEntity = "Banco Comercial"
        for (tr in bodyRows) {
            val cells = tr.select("th,td")
            if (cells.size <= monedaCol) continue
            val rawCurr = clean(cells[monedaCol].text())
            val currency = HtmlExtractionUtils.normalizeCurrencyCode(rawCurr) ?: continue

            val candidateEntity = if (monedaCol > 0) clean(cells[0].text()) else ""
            val entity = if (candidateEntity.isNotBlank() &&
                HtmlExtractionUtils.normalizeCurrencyCode(candidateEntity) == null
            ) {
                normalizeBankEntityName(candidateEntity).also { lastEntity = it }
            } else {
                lastEntity
            }

            val buyPair = buyCol.takeIf { it in cells.indices }?.let { extractRatePairs(clean(cells[it].text())).firstOrNull() }
            val sellPair = sellCol.takeIf { it in cells.indices }?.let { extractRatePairs(clean(cells[it].text())).firstOrNull() }
            val buy = buyPair?.first ?: sellPair?.first ?: continue
            val sell = sellPair?.first ?: buyPair?.first ?: continue
            out.add(
                BankRate(
                    entity = entity,
                    currency = currency,
                    buy = buy,
                    buyDelta = buyPair?.second,
                    sell = sell,
                    sellDelta = sellPair?.second,
                    timestamp = ts,
                    isApproximateTimestamp = isApproximate
                )
            )
        }
        return out
    }

    private fun extractHeaderCurrency(cell: Element, cellText: String): String? {
        val candidates = buildList {
            add(cellText)
            cell.attr("data-currency").takeIf { it.isNotBlank() }?.let(::add)
            cell.select("[data-currency]").forEach { add(it.attr("data-currency")) }
            cell.select("img[alt]").forEach { add(it.attr("alt")) }
            cell.select("[aria-label]").forEach { add(it.attr("aria-label")) }
            cell.select("[title]").forEach { add(it.attr("title")) }
        }
        for (candidate in candidates) {
            val code = HtmlExtractionUtils.normalizeCurrencyCode(candidate)
            if (code != null) return code
            CURRENCY_CODE_HEADER.findAll(candidate.uppercase())
                .map { it.groupValues[1] }
                .firstOrNull { it != "CUP" }
                ?.let { return it }
        }
        return null
    }

    private fun extractRatePairs(cellText: String): List<Pair<Double, Double?>> {
        if (cellText.isBlank()) return emptyList()
        return NUM.findAll(cellText).mapNotNull { m ->
            val value = runCatching { parseNumber(m.groupValues[1]) }.getOrNull()
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?: return@mapNotNull null
            val delta = m.groupValues[2].takeIf { it.isNotBlank() }?.let { rawDelta ->
                runCatching { parseNumber(rawDelta) }.getOrNull()?.takeIf { it.isFinite() }
            }
            value to delta
        }.toList()
    }

    private fun normalizeBankEntityName(rawEntity: String): String = rawEntity
        .replace(Regex("(?i)(efectivo|transferencia|casas de cambio|hoteles y aeropuertos)$")) {
            " ${it.value}"
        }
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun collectFormalFromJson(
        element: JsonElement,
        ts: ZonedDateTime,
        isApproximate: Boolean,
        out: MutableList<BankRate>,
        entityHint: String? = null
    ) {
        when (element) {
            is JsonObject -> {
                val entityRaw = element.stringField("entity", "entidad", "bank", "banco", "institution")
                val cleanEntity = entityRaw?.let(::normalizeBankEntityName) ?: entityHint
                val currencyRaw = element.stringField("currency", "codigoMoneda", "code", "moneda")
                val currency = currencyRaw?.let(HtmlExtractionUtils::normalizeCurrencyCode)
                val buy = (element["buy"] as? JsonPrimitive
                    ?: element["compra"] as? JsonPrimitive
                    ?: element["tasaCompra"] as? JsonPrimitive)
                    ?.asPositiveFiniteDouble()
                val sell = (element["sell"] as? JsonPrimitive
                    ?: element["venta"] as? JsonPrimitive
                    ?: element["tasaVenta"] as? JsonPrimitive)
                    ?.asPositiveFiniteDouble()
                val buyDelta = (element["buyDelta"] as? JsonPrimitive ?: element["deltaCompra"] as? JsonPrimitive)
                    ?.asNullableFiniteDouble()
                val sellDelta = (element["sellDelta"] as? JsonPrimitive ?: element["deltaVenta"] as? JsonPrimitive)
                    ?.asNullableFiniteDouble()

                if (cleanEntity != null && currency != null && (buy != null || sell != null)) {
                    out.add(
                        BankRate(
                            entity = cleanEntity,
                            currency = currency,
                            buy = buy ?: sell!!,
                            buyDelta = buyDelta,
                            sell = sell ?: buy!!,
                            sellDelta = sellDelta,
                            timestamp = ts,
                            isApproximateTimestamp = isApproximate
                        )
                    )
                } else {
                    for ((k, v) in element.entries) {
                        val nextEntity = if (FORMAL_TABLE_MARKER.containsMatchIn(k)) {
                            normalizeBankEntityName(k)
                        } else {
                            cleanEntity
                        }
                        collectFormalFromJson(v, ts, isApproximate, out, nextEntity)
                    }
                }
            }
            is JsonArray -> {
                for (item in element) {
                    collectFormalFromJson(item, ts, isApproximate, out, entityHint)
                }
            }
            else -> Unit
        }
    }

    private data class SplitBuySellAccumulator(
        var buy: Double? = null,
        var buyDelta: Double? = null,
        var sell: Double? = null,
        var sellDelta: Double? = null
    )
}
