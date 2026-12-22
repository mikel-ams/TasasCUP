package com.example.data.remote.parser

import com.example.data.remote.parser.HtmlExtractionUtils.asPositiveFiniteDouble
import com.example.data.remote.parser.HtmlExtractionUtils.cleanText
import com.example.data.remote.parser.HtmlExtractionUtils.normalizeCurrencyCode
import com.example.data.remote.parser.HtmlExtractionUtils.parseFlexibleDateTime
import com.example.data.remote.parser.HtmlExtractionUtils.parseFlexibleNumber
import com.example.data.remote.parser.HtmlExtractionUtils.stringField
import com.example.domain.model.BankRate
import com.example.domain.model.DataSourceType
import com.example.domain.model.OfficialHistoryPoint
import com.example.domain.model.ParseException
import com.example.domain.model.WebSnapshot
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.time.ZonedDateTime
import java.util.Locale

/**
 * Parser multi-estrategia para tasas oficiales e historial del Banco Central de Cuba
 * (`https://www.bc.gob.cu/tasas-de-cambio`).
 *
 * Soporta:
 * - Tablas multi-segmento (Tasa Oficial / Segmento I, Tasa Población / Segmento II,
 *   Tasa Especial / Segmento III) o tablas simples Vigente / Compra / Venta.
 * - Series históricas embebidas en gráficos Chart.js / Highcharts / JSON / tablas de tiempo,
 *   normalizadas a `America/Havana` y filtradas a los últimos 30 días.
 */
object BccRatesParser {

    const val BCC_ENTITY_PREFIX = "Banco Central de Cuba"
    const val SEGMENT_DEFAULT = "Oficial"
    const val SEGMENT_POPULATION = "Población"
    const val SEGMENT_SPECIAL = "Especial"

    fun parse(
        html: String,
        fetchedAt: ZonedDateTime = ZonedDateTime.now(HtmlExtractionUtils.HAVANA)
    ): WebSnapshot {
        val doc = Jsoup.parse(html)
        val bodyText = cleanText(doc.body().text())

        val detectedTs = detectBccTimestamp(doc, bodyText)
        val officialTs = detectedTs?.first ?: fetchedAt
        val isApprox = detectedTs?.second ?: true

        val formalRates = mutableListOf<BankRate>()
        val historyPoints = mutableListOf<OfficialHistoryPoint>()

        // 1. Tablas HTML de tasas vigentes y tablas históricas
        for (table in doc.select("table")) {
            if (isTimeSeriesTable(table)) {
                extractHistoricalTable(table, officialTs, historyPoints)
            } else {
                extractCurrentRatesTable(table, officialTs, isApprox, formalRates)
            }
        }

        // 2. JSON embebido / Chart.js de registros con gráficos de tiempo
        for (root in HtmlExtractionUtils.extractJsonRootsFromDocument(doc)) {
            extractFromJson(
                element = root,
                referenceTs = officialTs,
                cutoffMillis = officialTs.toInstant().toEpochMilli() - HtmlExtractionUtils.THIRTY_DAYS_MILLIS,
                ratesOut = formalRates,
                historyOut = historyPoints
            )
        }

        for ((label, ts, cup) in HtmlExtractionUtils.extractChartJsSeriesFromScripts(doc, officialTs)) {
            val currency = normalizeCurrencyCode(label) ?: continue
            val segment = inferSegmentFromText(label) ?: SEGMENT_DEFAULT
            val epoch = ts.toInstant().toEpochMilli()
            val cutoff = officialTs.toInstant().toEpochMilli() - HtmlExtractionUtils.THIRTY_DAYS_MILLIS
            if (epoch < cutoff) continue
            historyPoints.add(
                OfficialHistoryPoint(
                    currency = currency,
                    segment = segment,
                    cup = cup,
                    timestampEpochMillis = epoch,
                    source = DataSourceType.BCC.id
                )
            )
        }

        val deduplicatedFormal = formalRates
            .filter { it.buy.isFinite() && it.buy > 0.0 && it.sell.isFinite() && it.sell > 0.0 }
            .distinctBy { it.entity to it.currency }

        if (deduplicatedFormal.isEmpty()) {
            throw ParseException("No se encontraron tasas oficiales válidas en bc.gob.cu")
        }

        // Incorporar también las tasas vigentes como punto del día si el gráfico no incluyó la fecha actual
        val officialMillis = officialTs.toInstant().toEpochMilli()
        val officialDate = officialTs.toLocalDate()
        val existingKeys = historyPoints.mapTo(mutableSetOf()) { pt ->
            val ptDate = java.time.Instant.ofEpochMilli(pt.timestampEpochMillis)
                .atZone(HtmlExtractionUtils.HAVANA)
                .toLocalDate()
            Triple(pt.currency, pt.segment, ptDate)
        }
        for (rate in deduplicatedFormal) {
            val segment = extractSegmentFromEntity(rate.entity)
            val key = Triple(rate.currency, segment, officialDate)
            if (key !in existingKeys) {
                historyPoints.add(
                    OfficialHistoryPoint(
                        currency = rate.currency,
                        segment = segment,
                        cup = rate.sell,
                        timestampEpochMillis = officialMillis,
                        source = DataSourceType.BCC.id
                    )
                )
                existingKeys.add(key)
            }
        }

        val cutoffMillis = officialMillis - HtmlExtractionUtils.THIRTY_DAYS_MILLIS
        val cleanedHistory = historyPoints
            .filter { it.cup.isFinite() && it.cup > 0.0 && it.timestampEpochMillis >= cutoffMillis }
            .distinctBy {
                val day = java.time.Instant.ofEpochMilli(it.timestampEpochMillis)
                    .atZone(HtmlExtractionUtils.HAVANA)
                    .toLocalDate()
                Triple(it.currency, it.segment, day)
            }
            .sortedBy { it.timestampEpochMillis }

        return WebSnapshot(
            informal = emptyList(),
            formal = deduplicatedFormal,
            source = DataSourceType.BCC,
            informalTimestamp = officialTs,
            formalTimestamp = officialTs,
            isInformalApproximate = isApprox,
            isFormalApproximate = isApprox,
            fetchedAt = fetchedAt,
            historicalOfficial = cleanedHistory
        )
    }

    /**
     * Parsea respuestas JSON directas de la API oficial del BCC (`api.bc.gob.cu/v1/tasas-de-cambio/activas`).
     */
    fun parseJson(
        jsonRaw: String,
        fetchedAt: ZonedDateTime = ZonedDateTime.now(HtmlExtractionUtils.HAVANA),
        historyJsonRaw: String? = null,
        extraHistoryPoints: List<OfficialHistoryPoint> = emptyList()
    ): WebSnapshot {
        val root = HtmlExtractionUtils.parseJsonSafely(jsonRaw)
            ?: throw ParseException("JSON inválido desde api.bc.gob.cu")

        val rootDate = detectDateInJsonRoot(root, fetchedAt.year)
        val officialTs = rootDate?.first ?: fetchedAt
        val isApprox = rootDate?.second ?: true
        val cutoffMillis = officialTs.toInstant().toEpochMilli() - HtmlExtractionUtils.THIRTY_DAYS_MILLIS

        val formalRates = mutableListOf<BankRate>()
        val historyPoints = mutableListOf<OfficialHistoryPoint>()

        extractFromJson(
            element = root,
            referenceTs = officialTs,
            cutoffMillis = cutoffMillis,
            ratesOut = formalRates,
            historyOut = historyPoints,
            dateHint = rootDate
        )

        if (!historyJsonRaw.isNullOrBlank()) {
            historyPoints.addAll(parseHistoryJson(historyJsonRaw, officialTs))
        }
        if (extraHistoryPoints.isNotEmpty()) {
            historyPoints.addAll(extraHistoryPoints)
        }

        val deduplicatedFormal = formalRates
            .filter { it.buy.isFinite() && it.buy > 0.0 && it.sell.isFinite() && it.sell > 0.0 }
            .distinctBy { it.entity to it.currency }

        if (deduplicatedFormal.isEmpty()) {
            throw ParseException("No se encontraron tasas oficiales válidas en api.bc.gob.cu")
        }

        val officialMillis = officialTs.toInstant().toEpochMilli()
        val officialDate = officialTs.toLocalDate()
        val existingKeys = historyPoints.mapTo(mutableSetOf()) { pt ->
            val ptDate = java.time.Instant.ofEpochMilli(pt.timestampEpochMillis)
                .atZone(HtmlExtractionUtils.HAVANA)
                .toLocalDate()
            Triple(pt.currency, pt.segment, ptDate)
        }
        for (rate in deduplicatedFormal) {
            val segment = extractSegmentFromEntity(rate.entity)
            val key = Triple(rate.currency, segment, officialDate)
            if (key !in existingKeys) {
                historyPoints.add(
                    OfficialHistoryPoint(
                        currency = rate.currency,
                        segment = segment,
                        cup = rate.sell,
                        timestampEpochMillis = officialMillis,
                        source = DataSourceType.BCC.id
                    )
                )
                existingKeys.add(key)
            }
        }

        val cleanedHistory = historyPoints
            .filter { it.cup.isFinite() && it.cup > 0.0 && it.timestampEpochMillis >= cutoffMillis }
            .distinctBy {
                val day = java.time.Instant.ofEpochMilli(it.timestampEpochMillis)
                    .atZone(HtmlExtractionUtils.HAVANA)
                    .toLocalDate()
                Triple(it.currency, it.segment, day)
            }
            .sortedBy { it.timestampEpochMillis }

        return WebSnapshot(
            informal = emptyList(),
            formal = deduplicatedFormal,
            source = DataSourceType.BCC,
            informalTimestamp = officialTs,
            formalTimestamp = officialTs,
            isInformalApproximate = isApprox,
            isFormalApproximate = isApprox,
            fetchedAt = fetchedAt,
            historicalOfficial = cleanedHistory
        )
    }

    fun parseHistoryJson(
        jsonRaw: String,
        referenceTs: ZonedDateTime = ZonedDateTime.now(HtmlExtractionUtils.HAVANA),
        currencyHint: String? = null
    ): List<OfficialHistoryPoint> {
        val root = HtmlExtractionUtils.parseJsonSafely(jsonRaw) ?: return emptyList()
        val cutoffMillis = referenceTs.toInstant().toEpochMilli() - HtmlExtractionUtils.THIRTY_DAYS_MILLIS
        val ratesSink = mutableListOf<BankRate>()
        val historyOut = mutableListOf<OfficialHistoryPoint>()
        val normalizedHint = currencyHint?.let(::normalizeCurrencyCode)
        extractFromJson(
            element = root,
            referenceTs = referenceTs,
            cutoffMillis = cutoffMillis,
            ratesOut = ratesSink,
            historyOut = historyOut,
            currencyHint = normalizedHint,
            dateHint = null
        )
        return historyOut
            .filter { it.cup.isFinite() && it.cup > 0.0 && it.timestampEpochMillis >= cutoffMillis }
            .distinctBy {
                val day = java.time.Instant.ofEpochMilli(it.timestampEpochMillis)
                    .atZone(HtmlExtractionUtils.HAVANA)
                    .toLocalDate()
                Triple(it.currency, it.segment, day)
            }
            .sortedBy { it.timestampEpochMillis }
    }

    fun extractWidgetIframeUrl(html: String): String? {
        val doc = Jsoup.parse(html)
        val iframe = doc.select("iframe[src*=tasas], iframe[src*=bc.gob.cu], iframe[src*=widget]")
            .firstOrNull()
            ?: return null
        val src = iframe.attr("src").trim()
        if (src.isBlank()) return null
        val candidate = when {
            src.startsWith("https://", ignoreCase = true) -> src
            src.startsWith("http://", ignoreCase = true) -> return null
            src.startsWith("//") -> "https:$src"
            src.startsWith("/") -> "https://www.bc.gob.cu$src"
            src.contains("://") || src.contains(":") -> return null
            else -> "https://www.bc.gob.cu/$src"
        }
        return candidate.takeIf { isAllowedBccHttpsUrl(it) }
    }

    fun isAllowedBccHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isISOControl() || it.isWhitespace() }) {
            return false
        }
        val uri = try {
            java.net.URI(trimmed)
        } catch (_: Exception) {
            return false
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
        if (scheme != "https" || uri.userInfo != null) return false
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        return host == "bc.gob.cu" || host.endsWith(".bc.gob.cu")
    }

    private fun detectBccTimestamp(doc: Document, bodyText: String): Pair<ZonedDateTime, Boolean>? {
        val candidates = doc.select("time[datetime], .fecha, .date, h1, h2, h3, caption, p")
        for (el in candidates) {
            val raw = el.attr("datetime").ifBlank { el.text() }
            if (raw.contains("tasa", ignoreCase = true) ||
                raw.contains("fecha", ignoreCase = true) ||
                raw.contains("vigente", ignoreCase = true) ||
                el.tagName() == "time"
            ) {
                parseFlexibleDateTime(raw)?.let { return it }
            }
        }
        return parseFlexibleDateTime(bodyText)
    }

    private fun isTimeSeriesTable(table: Element): Boolean {
        val header = cleanText(table.select("thead,tr").firstOrNull()?.text().orEmpty()).lowercase(Locale.US)
        return header.contains("fecha") && !header.contains("moneda")
    }

    private fun extractCurrentRatesTable(
        table: Element,
        ts: ZonedDateTime,
        isApprox: Boolean,
        out: MutableList<BankRate>
    ) {
        val theadRows = table.select("thead tr")
        val headerRows: List<Element> = if (theadRows.isNotEmpty()) {
            theadRows.filterNotNull()
        } else {
            listOfNotNull(table.select("tr").firstOrNull())
        }
        if (headerRows.isEmpty()) return

        val headerRow = headerRows.last()
        val headers = headerRow.select("th,td").map { cleanText(it.text()) }
        if (headers.size < 2) return

        val currencyColIdx = headers.indexOfFirst {
            it.contains("código", ignoreCase = true) ||
                it.contains("codigo", ignoreCase = true) ||
                it.contains("sigla", ignoreCase = true) ||
                it.contains("iso", ignoreCase = true) ||
                it.contains("moneda", ignoreCase = true) ||
                it.contains("divisa", ignoreCase = true)
        }

        val expandedHeaderCols = expandHeaderCurrencyColumns(headerRows)
        if (currencyColIdx < 0 && expandedHeaderCols.currencies.count { it != null } >= 1) {
            extractColumnarBccTable(
                table = table,
                headerRowCount = headerRows.size,
                headerCols = expandedHeaderCols,
                ts = ts,
                isApprox = isApprox,
                out = out
            )
            return
        }

        val buyColIdx = headers.indexOfFirst { it.contains("compra", ignoreCase = true) }
        val sellColIdx = headers.indexOfFirst { it.contains("venta", ignoreCase = true) }
        val segmentCols = headers.mapIndexedNotNull { idx, h ->
            val seg = inferSegmentFromText(h)
            if (seg != null) idx to seg else null
        }

        val rows = table.select("tbody tr").ifEmpty { table.select("tr").drop(theadRows.size.coerceAtLeast(1)) }
        for (row in rows) {
            val cells = row.select("th,td")
            if (cells.size < 2) continue

            val currency = currencyColIdx.takeIf { it in cells.indices }
                ?.let { extractCurrencyFromCell(cells[it]) }
                ?: cells.firstNotNullOfOrNull { cell ->
                    val txt = cleanText(cell.text())
                    if (txt.all { ch -> ch.isDigit() || ch == '.' || ch == ',' || ch == '-' || ch == ' ' }) null
                    else extractCurrencyFromCell(cell)
                }
                ?: continue

            when {
                segmentCols.size >= 2 -> {
                    // Tabla multi-segmento del BCC (Oficial Seg. I / Población Seg. II / Especial Seg. III)
                    for ((colIdx, segName) in segmentCols) {
                        val rawCell = cells.getOrNull(colIdx)?.text() ?: continue
                        val value = parseFlexibleNumber(cleanText(rawCell))?.takeIf { it > 0.0 } ?: continue
                        out.add(
                            BankRate(
                                entity = "$BCC_ENTITY_PREFIX ($segName)",
                                currency = currency,
                                buy = value,
                                buyDelta = null,
                                sell = value,
                                sellDelta = null,
                                timestamp = ts,
                                isApproximateTimestamp = isApprox
                            )
                        )
                    }
                }
                buyColIdx >= 0 || sellColIdx >= 0 -> {
                    val buy = buyColIdx.takeIf { it in cells.indices }
                        ?.let { parseFlexibleNumber(cleanText(cells[it].text())) }
                        ?.takeIf { it > 0.0 }
                    val sell = sellColIdx.takeIf { it in cells.indices }
                        ?.let { parseFlexibleNumber(cleanText(cells[it].text())) }
                        ?.takeIf { it > 0.0 }
                    val effectiveBuy = buy ?: sell
                    val effectiveSell = sell ?: buy
                    if (effectiveBuy != null && effectiveSell != null) {
                        val segName = inferSegmentFromTableContext(table) ?: SEGMENT_DEFAULT
                        out.add(
                            BankRate(
                                entity = "$BCC_ENTITY_PREFIX ($segName)",
                                currency = currency,
                                buy = effectiveBuy,
                                buyDelta = null,
                                sell = effectiveSell,
                                sellDelta = null,
                                timestamp = ts,
                                isApproximateTimestamp = isApprox
                            )
                        )
                    }
                }
                else -> {
                    // Tabla simple: País | Moneda | Código | Tasa Oficial / Población / Especial
                    val numericValues = cells.mapIndexedNotNull { idx, cell ->
                        if (idx == currencyColIdx) return@mapIndexedNotNull null
                        val txt = cleanText(cell.text())
                        if (normalizeCurrencyCode(txt) != null && !txt.any { it.isDigit() }) {
                            null
                        } else {
                            parseFlexibleNumber(txt)?.takeIf { it > 0.0 }
                        }
                    }
                    if (numericValues.isNotEmpty()) {
                        val value = numericValues.last()
                        val segName = inferSegmentFromTableContext(table) ?: SEGMENT_DEFAULT
                        out.add(
                            BankRate(
                                entity = "$BCC_ENTITY_PREFIX ($segName)",
                                currency = currency,
                                buy = numericValues.first(),
                                buyDelta = null,
                                sell = value,
                                sellDelta = null,
                                timestamp = ts,
                                isApproximateTimestamp = isApprox
                            )
                        )
                    }
                }
            }
        }
    }

    private data class ExpandedHeaderCols(
        val totalCols: Int,
        val currencies: List<String?>,
        val officialHeaderValues: Map<String, Double>
    )

    private fun expandHeaderCurrencyColumns(headerRows: List<Element>): ExpandedHeaderCols {
        val totalCols = headerRows.maxOfOrNull { row ->
            row.select("th,td").sumOf { cell ->
                cell.attr("colspan").toIntOrNull()?.coerceAtLeast(1) ?: 1
            }
        } ?: 0
        val currencies = MutableList<String?>(totalCols) { null }
        val officialHeaderValues = linkedMapOf<String, Double>()
        val occupied = Array(headerRows.size) { BooleanArray(totalCols) }

        for ((rIdx, hRow) in headerRows.withIndex()) {
            var colCursor = 0
            for (cell in hRow.select("th,td")) {
                while (colCursor < totalCols && occupied[rIdx][colCursor]) {
                    colCursor++
                }
                val colspan = cell.attr("colspan").toIntOrNull()?.coerceAtLeast(1) ?: 1
                val rowspan = cell.attr("rowspan").toIntOrNull()?.coerceAtLeast(1) ?: 1
                val text = cleanText(cell.text())
                val detectedCurr = extractCurrencyFromCell(cell)
                // Detectar celdas tipo "EUR 994.9302" o "USD 922.0000" en cabecera del BCC
                if (detectedCurr != null) {
                    val numberToken = Regex("""\d[\d.,]*""").find(text)?.value
                    val headerNumber = numberToken?.let { parseFlexibleNumber(it) }?.takeIf { it > 0.0 }
                    if (headerNumber != null) {
                        officialHeaderValues.putIfAbsent(detectedCurr, headerNumber)
                    }
                }
                for (rOff in 0 until rowspan) {
                    val tr = rIdx + rOff
                    for (cOff in 0 until colspan) {
                        val tc = colCursor + cOff
                        if (tr < headerRows.size && tc < totalCols) {
                            occupied[tr][tc] = true
                        }
                    }
                }
                for (cOff in 0 until colspan) {
                    val tc = colCursor + cOff
                    if (tc < totalCols && detectedCurr != null && currencies[tc] == null) {
                        currencies[tc] = detectedCurr
                    }
                }
                colCursor += colspan
            }
        }
        return ExpandedHeaderCols(totalCols, currencies, officialHeaderValues)
    }

    /**
     * Parsea tablas columnares de `bc.gob.cu/tasas-de-cambio` donde las monedas (`EUR`, `USD`, `CAD`, etc.)
     * ocupan los encabezados de columna y las filas tienen `rowspan` por operación (`Compra` / `Venta`).
     */
    private fun extractColumnarBccTable(
        table: Element,
        headerRowCount: Int,
        headerCols: ExpandedHeaderCols,
        ts: ZonedDateTime,
        isApprox: Boolean,
        out: MutableList<BankRate>
    ) {
        val totalCols = headerCols.totalCols
        if (totalCols < 2) return

        // 1. Tasas oficiales de cabecera ("Tasas oficiales" | EUR 994.9302 | USD 922.0000 | CAD 641.7931)
        for ((currency, officialVal) in headerCols.officialHeaderValues) {
            out.add(
                BankRate(
                    entity = "$BCC_ENTITY_PREFIX ($SEGMENT_DEFAULT)",
                    currency = currency,
                    buy = officialVal,
                    buyDelta = null,
                    sell = officialVal,
                    sellDelta = null,
                    timestamp = ts,
                    isApproximateTimestamp = isApprox
                )
            )
        }

        // 2. Expandir tbody respetando rowspan/colspan para alinear cada valor numérico con su columna de moneda
        val bodyRows = table.select("tbody tr").ifEmpty { table.select("tr").drop(headerRowCount) }
        if (bodyRows.isEmpty()) return

        val grid = Array(bodyRows.size) { Array(totalCols) { "" } }
        val occupied = Array(bodyRows.size) { BooleanArray(totalCols) }

        for ((rIdx, row) in bodyRows.withIndex()) {
            var colCursor = 0
            for (cell in row.select("th,td")) {
                while (colCursor < totalCols && occupied[rIdx][colCursor]) {
                    colCursor++
                }
                if (colCursor >= totalCols) break
                val colspan = cell.attr("colspan").toIntOrNull()?.coerceAtLeast(1) ?: 1
                val rowspan = cell.attr("rowspan").toIntOrNull()?.coerceAtLeast(1) ?: 1
                val cellText = cleanText(cell.text())
                for (rOff in 0 until rowspan) {
                    val tr = rIdx + rOff
                    for (cOff in 0 until colspan) {
                        val tc = colCursor + cOff
                        if (tr < bodyRows.size && tc < totalCols) {
                            occupied[tr][tc] = true
                            grid[tr][tc] = cellText
                        }
                    }
                }
                colCursor += colspan
            }
        }

        val firstCurrCol = headerCols.currencies.indexOfFirst { it != null }.coerceAtLeast(1)
        val buyMap = linkedMapOf<Pair<String, String>, Double>()
        val sellMap = linkedMapOf<Pair<String, String>, Double>()
        val channelOrder = linkedSetOf<String>()
        val currencyOrder = linkedSetOf<String>()

        for (rIdx in bodyRows.indices) {
            val metaTexts = (0 until firstCurrCol).map { c -> grid[rIdx][c] }.filter { it.isNotBlank() }
            val metaJoined = metaTexts.joinToString(" ")
            val isBuy = metaTexts.any { it.contains("compra", ignoreCase = true) } &&
                metaTexts.none { it.contains("venta", ignoreCase = true) }
            val isSell = metaTexts.any { it.contains("venta", ignoreCase = true) } &&
                metaTexts.none { it.contains("compra", ignoreCase = true) }

            val channelSeg = when {
                metaJoined.contains("especial", ignoreCase = true) -> SEGMENT_SPECIAL
                metaJoined.contains("poblac", ignoreCase = true) ||
                    metaJoined.contains("pública", ignoreCase = true) ||
                    metaJoined.contains("publica", ignoreCase = true) -> SEGMENT_POPULATION
                metaJoined.contains("oficial", ignoreCase = true) -> SEGMENT_DEFAULT
                metaJoined.contains("transferencia", ignoreCase = true) -> "Transferencias"
                metaJoined.contains("efectivo", ignoreCase = true) -> SEGMENT_SPECIAL
                else -> SEGMENT_POPULATION
            }
            val entityName = "$BCC_ENTITY_PREFIX ($channelSeg)"
            channelOrder.add(entityName)

            for (cIdx in firstCurrCol until totalCols) {
                val currency = headerCols.currencies[cIdx] ?: continue
                val value = parseFlexibleNumber(grid[rIdx][cIdx])?.takeIf { it > 0.0 } ?: continue
                currencyOrder.add(currency)
                val key = entityName to currency
                when {
                    isBuy -> buyMap.putIfAbsent(key, value)
                    isSell -> sellMap.putIfAbsent(key, value)
                    else -> {
                        buyMap.putIfAbsent(key, value)
                        sellMap.putIfAbsent(key, value)
                    }
                }
            }
        }

        for (entityName in channelOrder) {
            for (currency in currencyOrder) {
                val key = entityName to currency
                val buy = buyMap[key] ?: sellMap[key] ?: continue
                val sell = sellMap[key] ?: buyMap[key] ?: continue
                out.add(
                    BankRate(
                        entity = entityName,
                        currency = currency,
                        buy = buy,
                        buyDelta = null,
                        sell = sell,
                        sellDelta = null,
                        timestamp = ts,
                        isApproximateTimestamp = isApprox
                    )
                )
            }
        }
    }

    private fun extractCurrencyFromCell(cell: Element): String? {
        normalizeCurrencyCode(cell.text())?.let { return it }
        cell.attr("data-currency").takeIf { it.isNotBlank() }?.let(::normalizeCurrencyCode)?.let { return it }
        cell.select("img[alt]").forEach { img ->
            normalizeCurrencyCode(img.attr("alt"))?.let { return it }
        }
        return null
    }

    private fun inferSegmentFromTableContext(table: Element): String? {
        val candidates = listOfNotNull(
            table.select("caption").text(),
            table.previousElementSibling()?.text(),
            table.parent()?.select("> h1, > h2, > h3, > h4, > .card-title, > .section-title")?.text(),
            table.select("thead").text()
        )
        for (raw in candidates) {
            if (raw.isBlank()) continue
            inferSegmentFromText(raw)?.let { return it }
        }
        return null
    }

    private fun extractHistoricalTable(
        table: Element,
        referenceTs: ZonedDateTime,
        out: MutableList<OfficialHistoryPoint>
    ) {
        val headers = (table.select("thead tr").firstOrNull() ?: table.select("tr").firstOrNull())
            ?.select("th,td")
            ?.map { cleanText(it.text()) }
            ?: return
        val rows = table.select("tbody tr").ifEmpty { table.select("tr").drop(1) }
        for (row in rows) {
            val cells = row.select("th,td")
            if (cells.size < 2) continue
            val parsedDate = parseFlexibleDateTime(cells[0].text(), referenceTs.year) ?: continue
            val epoch = parsedDate.first.toInstant().toEpochMilli()
            for (idx in 1 until minOf(cells.size, headers.size)) {
                val currency = normalizeCurrencyCode(headers[idx]) ?: continue
                val segment = inferSegmentFromText(headers[idx]) ?: SEGMENT_DEFAULT
                val cup = parseFlexibleNumber(cleanText(cells[idx].text()))?.takeIf { it > 0.0 } ?: continue
                out.add(
                    OfficialHistoryPoint(
                        currency = currency,
                        segment = segment,
                        cup = cup,
                        timestampEpochMillis = epoch,
                        source = DataSourceType.BCC.id
                    )
                )
            }
        }
    }

    private fun detectDateInJsonRoot(root: JsonElement, fallbackYear: Int): Pair<ZonedDateTime, Boolean>? {
        val obj = root as? JsonObject ?: return null
        val raw = obj.stringField(
            "fechaDia", "fechaHoy", "fechaActivacion",
            "fecha", "fechaVigencia", "fecha_vigencia", "fechaPublicacion",
            "fecha_publicacion", "fechaActualizacion", "date", "rate_date",
            "timestamp", "validFrom", "updatedAt", "updated_at"
        ) ?: return null
        return parseFlexibleDateTime(raw, fallbackYear)
    }

    private fun extractFromJson(
        element: JsonElement,
        referenceTs: ZonedDateTime,
        cutoffMillis: Long,
        ratesOut: MutableList<BankRate>,
        historyOut: MutableList<OfficialHistoryPoint>,
        currencyHint: String? = null,
        segmentHint: String? = null,
        dateHint: Pair<ZonedDateTime, Boolean>? = null
    ) {
        when (element) {
            is JsonObject -> {
                val rawDate = element.stringField(
                    "fechaDia", "fechaActivacion", "fechaHoy",
                    "fecha", "fechaVigencia", "fecha_vigencia", "fechaPublicacion",
                    "fecha_publicacion", "fechaActualizacion", "date", "rate_date",
                    "timestamp", "day", "validFrom", "updatedAt", "updated_at"
                )
                val parsedDate = rawDate?.let { parseFlexibleDateTime(it, referenceTs.year) } ?: dateHint
                val effectiveTs = parsedDate?.first ?: referenceTs
                val effectiveApprox = parsedDate?.second ?: true

                val currency = element.stringField(
                    "codigoMoneda", "codigo_moneda", "codigo", "currency",
                    "code", "moneda", "iso", "siglas", "source"
                )?.let(::normalizeCurrencyCode)
                    ?: currencyHint

                // Esquema real de api.bc.gob.cu: cada objeto contiene tasaOficial / tasaPublica / tasaEspecial
                val segmentedRates = listOfNotNull(
                    (element["tasaOficial"] as? JsonPrimitive)?.asPositiveFiniteDouble()?.let { SEGMENT_DEFAULT to it },
                    (element["tasaPublica"] as? JsonPrimitive)?.asPositiveFiniteDouble()?.let { SEGMENT_POPULATION to it },
                    (element["tasaEspecial"] as? JsonPrimitive)?.asPositiveFiniteDouble()?.let { SEGMENT_SPECIAL to it }
                )

                if (currency != null && segmentedRates.isNotEmpty()) {
                    val epoch = effectiveTs.toInstant().toEpochMilli()
                    for ((segName, valCup) in segmentedRates) {
                        if (epoch >= cutoffMillis && parsedDate != null) {
                            historyOut.add(
                                OfficialHistoryPoint(
                                    currency = currency,
                                    segment = segName,
                                    cup = valCup,
                                    timestampEpochMillis = epoch,
                                    source = DataSourceType.BCC.id
                                )
                            )
                        }
                        ratesOut.add(
                            BankRate(
                                entity = "$BCC_ENTITY_PREFIX ($segName)",
                                currency = currency,
                                buy = valCup,
                                buyDelta = null,
                                sell = valCup,
                                sellDelta = null,
                                timestamp = effectiveTs,
                                isApproximateTimestamp = effectiveApprox
                            )
                        )
                    }
                    return
                }

                val rawSeg = element.stringField(
                    "segmento", "segment", "nombreSegmento", "nombre_segmento",
                    "rate_type", "tipo", "mercado", "categoria", "idSegmento"
                )
                val seg = rawSeg
                    ?.let { inferSegmentFromText(it) ?: it.replaceFirstChar { ch -> ch.uppercase() } }
                    ?: segmentHint
                    ?: SEGMENT_DEFAULT

                val directVal = (element["valor"] as? JsonPrimitive
                    ?: element["tasa"] as? JsonPrimitive
                    ?: element["rate"] as? JsonPrimitive
                    ?: element["cup"] as? JsonPrimitive
                    ?: element["value"] as? JsonPrimitive
                    ?: element["tasaCambio"] as? JsonPrimitive
                    ?: element["tasa_cambio"] as? JsonPrimitive
                    ?: element["precio"] as? JsonPrimitive)
                    ?.asPositiveFiniteDouble()

                val buyVal = (element["compra"] as? JsonPrimitive
                    ?: element["tasaCompra"] as? JsonPrimitive
                    ?: element["buy"] as? JsonPrimitive)
                    ?.asPositiveFiniteDouble()
                val sellVal = (element["venta"] as? JsonPrimitive
                    ?: element["tasaVenta"] as? JsonPrimitive
                    ?: element["sell"] as? JsonPrimitive)
                    ?.asPositiveFiniteDouble()

                val effectiveBuy = buyVal ?: directVal ?: sellVal
                val effectiveSell = sellVal ?: directVal ?: buyVal

                if (currency != null && effectiveBuy != null && effectiveSell != null) {
                    val epoch = effectiveTs.toInstant().toEpochMilli()
                    if (epoch >= cutoffMillis && parsedDate != null) {
                        historyOut.add(
                            OfficialHistoryPoint(
                                currency = currency,
                                segment = seg,
                                cup = effectiveSell,
                                timestampEpochMillis = epoch,
                                source = DataSourceType.BCC.id
                            )
                        )
                    }
                    ratesOut.add(
                        BankRate(
                            entity = "$BCC_ENTITY_PREFIX ($seg)",
                            currency = currency,
                            buy = effectiveBuy,
                            buyDelta = null,
                            sell = effectiveSell,
                            sellDelta = null,
                            timestamp = effectiveTs,
                            isApproximateTimestamp = effectiveApprox
                        )
                    )
                } else {
                    for ((k, v) in element.entries) {
                        val nextCurr = normalizeCurrencyCode(k) ?: currencyHint
                        val nextSeg = inferSegmentFromText(k) ?: segmentHint
                        extractFromJson(
                            element = v,
                            referenceTs = referenceTs,
                            cutoffMillis = cutoffMillis,
                            ratesOut = ratesOut,
                            historyOut = historyOut,
                            currencyHint = nextCurr,
                            segmentHint = nextSeg,
                            dateHint = parsedDate
                        )
                    }
                }
            }
            is JsonArray -> {
                for (item in element) {
                    extractFromJson(
                        element = item,
                        referenceTs = referenceTs,
                        cutoffMillis = cutoffMillis,
                        ratesOut = ratesOut,
                        historyOut = historyOut,
                        currencyHint = currencyHint,
                        segmentHint = segmentHint,
                        dateHint = dateHint
                    )
                }
            }
            else -> Unit
        }
    }

    fun inferSegmentFromText(text: String): String? {
        val trimmed = text.trim()
        val lower = trimmed.lowercase(Locale.US)
        return when {
            trimmed == "3" || trimmed.equals("III", ignoreCase = true) ||
                lower.contains("especial") || lower.contains("seg. iii") || lower.contains("segmento iii") ||
                lower.contains("segmento 3") || lower.contains("flotante") || lower.contains("special") -> SEGMENT_SPECIAL
            trimmed == "2" || trimmed.equals("II", ignoreCase = true) ||
                lower.contains("poblac") || lower.contains("pública") || lower.contains("publica") ||
                lower.contains("seg. ii") || lower.contains("segmento ii") || lower.contains("segmento 2") ||
                lower.contains("cadeca") -> SEGMENT_POPULATION
            trimmed == "1" || trimmed.equals("I", ignoreCase = true) ||
                lower.contains("oficial") || lower.contains("estatal") || lower.contains("seg. i") ||
                lower.contains("segmento i") || lower.contains("segmento 1") || lower.contains("tasa") -> SEGMENT_DEFAULT
            else -> null
        }
    }

    fun extractSegmentFromEntity(entity: String): String {
        val match = Regex("""\(([^)]+)\)""").find(entity)
        return match?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() } ?: SEGMENT_DEFAULT
    }
}
