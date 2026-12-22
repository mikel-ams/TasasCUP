package com.example.data.remote.parser

import com.example.data.remote.parser.HtmlExtractionUtils.asNullableFiniteDouble
import com.example.data.remote.parser.HtmlExtractionUtils.asPositiveFiniteDouble
import com.example.data.remote.parser.HtmlExtractionUtils.cleanText
import com.example.data.remote.parser.HtmlExtractionUtils.normalizeCurrencyCode
import com.example.data.remote.parser.HtmlExtractionUtils.parseFlexibleDateTime
import com.example.data.remote.parser.HtmlExtractionUtils.parseFlexibleNumber
import com.example.data.remote.parser.HtmlExtractionUtils.stringField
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
import java.time.ZonedDateTime

/**
 * Parser robusto multi-estrategia para `https://cubadivisas.com`.
 * Extrae tasas actuales del mercado informal y series históricas de hasta 30 días desde:
 * 1. Payloads JSON / hidratación embebida en `<script>` y datos Chart.js.
 * 2. Tablas HTML de tasas y tablas de historial.
 * 3. Tarjetas o bloques HTML con divisas, valores CUP y variaciones 24h.
 */
object CubaDivisasParser {

    private val DELTA_REGEX = Regex("""([+\-−]\s*\d[\d.,]*)(?!\s*%)""")
    private val VALUE_CUP_REGEX = Regex("""(\d[\d.,]*)\s*(?:CUP|\$)?""", RegexOption.IGNORE_CASE)

    fun parse(
        html: String,
        fetchedAt: ZonedDateTime = ZonedDateTime.now(HtmlExtractionUtils.HAVANA)
    ): WebSnapshot {
        val doc = Jsoup.parse(html)
        val bodyText = cleanText(doc.body().text())

        val detectedTimestamp = detectTimestamp(doc, bodyText)
        val publicationTs = detectedTimestamp?.first ?: fetchedAt
        val isApprox = detectedTimestamp?.second ?: true

        val jsonRoots = HtmlExtractionUtils.extractJsonRootsFromDocument(doc)
        val ratesByCode = linkedMapOf<String, RateEntry>()
        val historicalPoints = mutableListOf<RateEntry>()

        // Estrategia 1: JSON embebido / hidratación
        for (root in jsonRoots) {
            extractFromJson(
                element = root,
                defaultTs = publicationTs,
                isApprox = isApprox,
                cutoffMillis = publicationTs.toInstant().toEpochMilli() - HtmlExtractionUtils.THIRTY_DAYS_MILLIS,
                ratesOut = ratesByCode,
                historyOut = historicalPoints
            )
        }

        // Estrategia 2: Tablas HTML (tasas actuales + tablas históricas si existen)
        for (table in doc.select("table")) {
            val tableTxt = cleanText(table.text())
            if (isHistoricalTable(table)) {
                extractHistoricalTable(
                    table = table,
                    referenceTs = publicationTs,
                    out = historicalPoints
                )
            } else if (tableTxt.contains("CUP", ignoreCase = true) ||
                normalizeCurrencyCode(tableTxt) != null
            ) {
                extractFromRateTable(table, publicationTs, isApprox, ratesByCode)
            }
        }

        // Estrategia 3: Tarjetas / bloques de divisas en el DOM
        if (ratesByCode.isEmpty()) {
            extractFromDomCards(doc, publicationTs, isApprox, ratesByCode)
        }

        // Estrategia complementaria de gráficos Chart.js para poblar 30 días
        for ((label, ts, cup) in HtmlExtractionUtils.extractChartJsSeriesFromScripts(doc, publicationTs)) {
            val code = normalizeCurrencyCode(label) ?: continue
            val cutoffMillis = publicationTs.toInstant().toEpochMilli() - HtmlExtractionUtils.THIRTY_DAYS_MILLIS
            if (ts.toInstant().toEpochMilli() < cutoffMillis) continue
            historicalPoints.add(
                RateEntry(
                    code = code,
                    name = HtmlExtractionUtils.DEFAULT_CURRENCY_NAMES[code] ?: code,
                    cup = cup,
                    delta24h = null,
                    timestamp = ts,
                    source = DataSourceType.CUBADIVISAS.id,
                    isApproximateTimestamp = true
                )
            )
        }

        val currentRates = ratesByCode.values
            .filter { it.cup.isFinite() && it.cup > 0.0 }
            .toList()

        if (currentRates.isEmpty()) {
            throw ParseException("No se encontraron tasas válidas del mercado informal en cubadivisas.com")
        }

        val cutoffMillis = publicationTs.toInstant().toEpochMilli() - HtmlExtractionUtils.THIRTY_DAYS_MILLIS
        val cleanedHistory = historicalPoints
            .filter { it.cup.isFinite() && it.cup > 0.0 && it.timestamp.toInstant().toEpochMilli() >= cutoffMillis }
            .distinctBy { it.code to it.timestamp.toLocalDate() }
            .sortedBy { it.timestamp.toInstant().toEpochMilli() }

        return WebSnapshot(
            informal = currentRates,
            formal = emptyList(),
            source = DataSourceType.CUBADIVISAS,
            informalTimestamp = publicationTs,
            formalTimestamp = null,
            isInformalApproximate = isApprox,
            isFormalApproximate = false,
            fetchedAt = fetchedAt,
            historicalInformal = cleanedHistory
        )
    }

    private fun detectTimestamp(doc: Document, bodyText: String): Pair<ZonedDateTime, Boolean>? {
        val timeElements = doc.select("time[datetime], meta[property=article:modified_time], meta[name=updated_at]")
        for (el in timeElements) {
            val raw = el.attr("datetime").ifBlank { el.attr("content") }.ifBlank { el.text() }
            parseFlexibleDateTime(raw)?.let { return it }
        }
        val tsLabelRegex = Regex(
            """(?:actualizad[oa]|publicad[oa]|fecha|vigente)[^.\n]{0,40}?(\d{1,2}\s+de\s+[a-záéíóú]+\s+de\s+\d{4}(?:\s*(?:a\s+las|,)?\s*\d{1,2}:\d{2}(?:\s*[ap]\.?\s*m\.?)?)?|\d{4}-\d{2}-\d{2}(?:[T\s]\d{2}:\d{2})?|\d{1,2}/\d{1,2}/\d{4}(?:\s+\d{2}:\d{2})?)""",
            RegexOption.IGNORE_CASE
        )
        tsLabelRegex.find(bodyText)?.let { match ->
            parseFlexibleDateTime(match.groupValues[1])?.let { return it }
        }
        return parseFlexibleDateTime(bodyText)
    }

    private fun extractFromJson(
        element: JsonElement,
        defaultTs: ZonedDateTime,
        isApprox: Boolean,
        cutoffMillis: Long,
        ratesOut: MutableMap<String, RateEntry>,
        historyOut: MutableList<RateEntry>,
        currencyHint: String? = null
    ) {
        when (element) {
            is JsonObject -> {
                // Caso A: objeto mapa directo { "USD": 365, "EUR": 380 }
                val dateField = element.stringField("date", "fecha", "timestamp", "updatedAt", "updated_at", "day")
                val parsedDate = dateField?.let { parseFlexibleDateTime(it, defaultTs.year) }

                val directCode = element.stringField("code", "currency", "moneda", "symbol")
                    ?.let(::normalizeCurrencyCode)
                    ?: currencyHint
                val directCup = (element["cup"] as? JsonPrimitive
                    ?: element["rate"] as? JsonPrimitive
                    ?: element["price"] as? JsonPrimitive
                    ?: element["value"] as? JsonPrimitive
                    ?: element["sell"] as? JsonPrimitive
                    ?: element["median"] as? JsonPrimitive)
                    ?.asPositiveFiniteDouble()
                val directDelta = (element["delta24h"] as? JsonPrimitive
                    ?: element["delta"] as? JsonPrimitive
                    ?: element["change"] as? JsonPrimitive
                    ?: element["variation"] as? JsonPrimitive)
                    ?.asNullableFiniteDouble()

                if (directCode != null && directCup != null) {
                    val ts = parsedDate?.first ?: defaultTs
                    val approx = parsedDate?.second ?: isApprox
                    if (parsedDate != null && ts.toInstant().toEpochMilli() in cutoffMillis until defaultTs.toInstant().toEpochMilli()) {
                        historyOut.add(
                            RateEntry(
                                code = directCode,
                                name = HtmlExtractionUtils.DEFAULT_CURRENCY_NAMES[directCode] ?: directCode,
                                cup = directCup,
                                delta24h = directDelta,
                                timestamp = ts,
                                source = DataSourceType.CUBADIVISAS.id,
                                isApproximateTimestamp = approx
                            )
                        )
                    } else if (!ratesOut.containsKey(directCode)) {
                        ratesOut[directCode] = RateEntry(
                            code = directCode,
                            name = element.stringField("name", "nombre")
                                ?: HtmlExtractionUtils.DEFAULT_CURRENCY_NAMES[directCode]
                                ?: directCode,
                            cup = directCup,
                            delta24h = directDelta,
                            timestamp = ts,
                            source = DataSourceType.CUBADIVISAS.id,
                            isApproximateTimestamp = approx
                        )
                    }
                } else {
                    for ((key, value) in element.entries) {
                        val code = normalizeCurrencyCode(key)
                        val prim = value as? JsonPrimitive
                        if (code != null && prim != null) {
                            val cup = prim.asPositiveFiniteDouble() ?: continue
                            val ts = parsedDate?.first ?: defaultTs
                            val approx = parsedDate?.second ?: isApprox
                            if (parsedDate != null && ts.toInstant().toEpochMilli() in cutoffMillis until defaultTs.toInstant().toEpochMilli()) {
                                historyOut.add(
                                    RateEntry(
                                        code = code,
                                        name = HtmlExtractionUtils.DEFAULT_CURRENCY_NAMES[code] ?: code,
                                        cup = cup,
                                        delta24h = null,
                                        timestamp = ts,
                                        source = DataSourceType.CUBADIVISAS.id,
                                        isApproximateTimestamp = approx
                                    )
                                )
                            } else if (!ratesOut.containsKey(code)) {
                                ratesOut[code] = RateEntry(
                                    code = code,
                                    name = HtmlExtractionUtils.DEFAULT_CURRENCY_NAMES[code] ?: code,
                                    cup = cup,
                                    delta24h = null,
                                    timestamp = ts,
                                    source = DataSourceType.CUBADIVISAS.id,
                                    isApproximateTimestamp = approx
                                )
                            }
                        } else {
                            extractFromJson(
                                element = value,
                                defaultTs = defaultTs,
                                isApprox = isApprox,
                                cutoffMillis = cutoffMillis,
                                ratesOut = ratesOut,
                                historyOut = historyOut,
                                currencyHint = code ?: currencyHint
                            )
                        }
                    }
                }
            }
            is JsonArray -> {
                for (item in element) {
                    extractFromJson(
                        element = item,
                        defaultTs = defaultTs,
                        isApprox = isApprox,
                        cutoffMillis = cutoffMillis,
                        ratesOut = ratesOut,
                        historyOut = historyOut,
                        currencyHint = currencyHint
                    )
                }
            }
            else -> Unit
        }
    }

    private fun extractFromRateTable(
        table: org.jsoup.nodes.Element,
        ts: ZonedDateTime,
        isApprox: Boolean,
        ratesOut: MutableMap<String, RateEntry>
    ) {
        for (row in table.select("tr")) {
            val cells = row.select("th,td")
            if (cells.isEmpty()) continue
            val rowText = cleanText(row.text())
            if (rowText.contains("Moneda", ignoreCase = true) && !rowText.any { it.isDigit() }) continue

            val code = cells.firstNotNullOfOrNull { normalizeCurrencyCode(it.text()) }
                ?: normalizeCurrencyCode(rowText)
                ?: continue

            // Buscar valor CUP y variación en celdas numéricas
            val numericCells = cells.drop(1).map { cleanText(it.text()) }.ifEmpty { listOf(rowText) }
            var cup: Double? = null
            var delta: Double? = null

            for (cellText in numericCells) {
                val trimmed = cellText.trim()
                if (trimmed.contains("%")) continue
                val match = Regex("""(\d[\d.,]*)\s*(?:CUP)?(?:\s*([+\-−]\s*\d[\d.,]*))?""", RegexOption.IGNORE_CASE)
                    .find(trimmed) ?: continue
                val isSignedOnlyDelta = trimmed.startsWith("+") || trimmed.startsWith("-") || trimmed.startsWith("−")
                if (cup == null && !isSignedOnlyDelta) {
                    val candidate = parseFlexibleNumber(match.groupValues[1])
                    if (candidate != null && candidate > 0.0) {
                        cup = candidate
                    }
                }
                if (delta == null && match.groupValues[2].isNotBlank()) {
                    delta = parseFlexibleNumber(match.groupValues[2])
                } else if (delta == null && isSignedOnlyDelta) {
                    delta = parseFlexibleNumber(trimmed)
                }
            }

            if (cup != null && cup > 0.0 && !ratesOut.containsKey(code)) {
                ratesOut[code] = RateEntry(
                    code = code,
                    name = HtmlExtractionUtils.DEFAULT_CURRENCY_NAMES[code] ?: code,
                    cup = cup,
                    delta24h = delta,
                    timestamp = ts,
                    source = DataSourceType.CUBADIVISAS.id,
                    isApproximateTimestamp = isApprox
                )
            }
        }
    }

    private fun isHistoricalTable(table: org.jsoup.nodes.Element): Boolean {
        val header = cleanText(table.select("thead,tr").firstOrNull()?.text().orEmpty()).lowercase()
        return header.contains("fecha") || header.contains("hist") || header.contains("día")
    }

    private fun extractHistoricalTable(
        table: org.jsoup.nodes.Element,
        referenceTs: ZonedDateTime,
        out: MutableList<RateEntry>
    ) {
        val headerCells = (table.select("thead tr").firstOrNull() ?: table.select("tr").firstOrNull())
            ?.select("th,td")
            ?.map { normalizeCurrencyCode(it.text()) }
            ?: return
        val rows = table.select("tbody tr").ifEmpty { table.select("tr").drop(1) }
        for (row in rows) {
            val cells = row.select("th,td")
            if (cells.size < 2) continue
            val parsedDate = parseFlexibleDateTime(cells[0].text(), referenceTs.year) ?: continue
            for (idx in 1 until minOf(cells.size, headerCells.size)) {
                val code = headerCells[idx] ?: continue
                val cup = parseFlexibleNumber(cells[idx].text())?.takeIf { it > 0.0 } ?: continue
                out.add(
                    RateEntry(
                        code = code,
                        name = HtmlExtractionUtils.DEFAULT_CURRENCY_NAMES[code] ?: code,
                        cup = cup,
                        delta24h = null,
                        timestamp = parsedDate.first,
                        source = DataSourceType.CUBADIVISAS.id,
                        isApproximateTimestamp = parsedDate.second
                    )
                )
            }
        }
    }

    private fun extractFromDomCards(
        doc: Document,
        ts: ZonedDateTime,
        isApprox: Boolean,
        ratesOut: MutableMap<String, RateEntry>
    ) {
        val candidates = doc.select("[data-currency], [class*=rate], [class*=currency], [class*=card], article, li, tr, div")
        for (el in candidates) {
            if (el.children().size > 8) continue
            // Omitir contenedores padres cuando sus hijos representan tarjetas individuales de divisas
            val childCurrencyCount = el.children().count { child ->
                normalizeCurrencyCode(cleanText(child.text())) != null
            }
            if (childCurrencyCount >= 2) continue

            val text = cleanText(el.text())
            if (text.length > 140) continue

            val attrCode = el.attr("data-currency").takeIf { it.isNotBlank() }?.let(::normalizeCurrencyCode)
            val code = attrCode ?: normalizeCurrencyCode(text) ?: continue
            if (ratesOut.containsKey(code)) continue

            // Remover el número "1" del prefijo ("1 USD", "1 Tarjeta Clásica", etc.) antes de leer la tasa CUP
            val normalizedLine = text
                .replace(Regex("""^\s*1\s+(?=[A-Za-zÁÉÍÓÚáéíóúÑñ])"""), "")
                .replace(Regex("""\b1\s*(?:USD|EUR|MLC|CLA|CAD|MXN|ZELLE|USDT|GBP|CHF)\b""", RegexOption.IGNORE_CASE), "")
                .trim()

            val valueMatch = Regex("""(\d[\d.,]*)\s*(?:CUP)""", RegexOption.IGNORE_CASE).find(normalizedLine)
                ?: Regex("""(\d[\d.,]*)""").find(normalizedLine)
                ?: VALUE_CUP_REGEX.find(normalizedLine)
                ?: continue
            val cup = parseFlexibleNumber(valueMatch.groupValues[1])?.takeIf { it > 1.0 } ?: continue
            val remainder = normalizedLine.substring(valueMatch.range.last + 1)
            val delta = DELTA_REGEX.find(remainder)?.groupValues?.get(1)?.let(::parseFlexibleNumber)

            ratesOut[code] = RateEntry(
                code = code,
                name = HtmlExtractionUtils.DEFAULT_CURRENCY_NAMES[code] ?: code,
                cup = cup,
                delta24h = delta,
                timestamp = ts,
                source = DataSourceType.CUBADIVISAS.id,
                isApproximateTimestamp = isApprox
            )
        }
    }
}
