package com.example.data.remote.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import org.jsoup.nodes.Document
import com.example.util.HavanaTime
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object HtmlExtractionUtils {
    val HAVANA: ZoneId = HavanaTime.ZONE_ID
    const val THIRTY_DAYS_MILLIS: Long = 30L * 24L * 60L * 60L * 1000L

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val MONTHS_ES = mapOf(
        "enero" to 1, "ene" to 1,
        "febrero" to 2, "feb" to 2,
        "marzo" to 3, "mar" to 3,
        "abril" to 4, "abr" to 4,
        "mayo" to 5, "may" to 5,
        "junio" to 6, "jun" to 6,
        "julio" to 7, "jul" to 7,
        "agosto" to 8, "ago" to 8,
        "septiembre" to 9, "setiembre" to 9, "sep" to 9, "sept" to 9,
        "octubre" to 10, "oct" to 10,
        "noviembre" to 11, "nov" to 11,
        "diciembre" to 12, "dic" to 12
    )

    private val SPANISH_FULL_TS = Regex(
        """(\d{1,2})\s+de\s+([a-záéíóú]+)\s+de\s+(\d{4})(?:\s*(?:a\s+las|,)?\s*(\d{1,2}):(\d{2})(?:\s*([ap])\.?\s*m\.?)?)?""",
        RegexOption.IGNORE_CASE
    )
    private val DMY_REGEX = Regex("""\b(\d{1,2})[/\-](\d{1,2})[/\-](\d{4})(?:\s+(\d{1,2}):(\d{2})(?::(\d{2}))?)?\b""")
    private val YMD_REGEX = Regex("""\b(\d{4})[/\-](\d{1,2})[/\-](\d{1,2})(?:[T\s](\d{1,2}):(\d{2})(?::(\d{2}))?)?\b""")
    private val DM_SHORT_REGEX = Regex("""\b(\d{1,2})[/\-](\d{1,2})\b""")

    val DEFAULT_CURRENCY_NAMES: Map<String, String> = mapOf(
        "USD" to "Dólar Estadounidense",
        "EUR" to "Euro",
        "MLC" to "Moneda Libremente Convertible",
        "CAD" to "Dólar Canadiense",
        "MXN" to "Peso Mexicano",
        "ZELLE" to "Zelle",
        "CLA" to "Clásica",
        "USDT" to "Tether (USDT)",
        "GBP" to "Libra Esterlina",
        "CHF" to "Franco Suizo",
        "JPY" to "Yen Japonés",
        "RUB" to "Rublo Ruso",
        "AUD" to "Dólar Australiano",
        "CNY" to "Yuan Chino",
        "NOK" to "Corona Noruega",
        "SEK" to "Corona Sueca",
        "DKK" to "Corona Danesa",
        "BRL" to "Real Brasileño",
        "BTC" to "Bitcoin",
        "TRX" to "TRON"
    )

    fun cleanText(raw: String): String = raw
        .replace(Regex("[\\u0000-\\u001F\\u007F]"), " ")
        .replace('\u00A0', ' ')
        .replace('\u202F', ' ')
        .replace('\u200B', ' ')
        .replace('−', '-')
        .replace(Regex("\\s+"), " ")
        .trim()

    fun parseFlexibleNumber(raw: String): Double? {
        val stripped = raw
            .replace("\u00A0", "")
            .replace(" ", "")
            .replace('−', '-')
            .replace("$", "")
            .replace("€", "")
            .replace("£", "")
            .replace("CUP", "", ignoreCase = true)
            .trim()
        if (stripped.isEmpty()) return null
        val match = Regex("""^[+\-]?\d[\d.,]*$""").find(stripped) ?: return null
        val token = match.value
        val lastDot = token.lastIndexOf('.')
        val lastComma = token.lastIndexOf(',')
        val normalized = when {
            lastDot >= 0 && lastComma >= 0 -> {
                if (lastDot > lastComma) token.replace(",", "")
                else token.replace(".", "").replace(",", ".")
            }
            lastComma >= 0 -> {
                val afterComma = token.length - lastComma - 1
                if (afterComma == 3 && token.count { it == ',' } == 1 && token.substring(0, lastComma).length <= 3) {
                    // Ej. "1,005" o "1,250" como separador de miles cuando hay exactamente 3 dígitos detrás
                    // Solo si no parece decimal pequeño (ej. "0,500" sí sería decimal)
                    val prefixDigits = token.substring(0, lastComma).trimStart('+', '-')
                    if (prefixDigits != "0" && prefixDigits.length >= 1) token.replace(",", "") else token.replace(",", ".")
                } else {
                    token.replace(",", ".")
                }
            }
            else -> token
        }
        return normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun normalizeCurrencyCode(raw: String): String? {
        val cleaned = cleanText(raw).uppercase(Locale.US)
        if (cleaned.isBlank()) return null

        val directAliases = listOf(
            "CLASICA" to "CLA",
            "CLÁSICA" to "CLA",
            "TARJETA CLASICA" to "CLA",
            "TARJETA CLÁSICA" to "CLA",
            "DOLAR CANADIENSE" to "CAD",
            "DÓLAR CANADIENSE" to "CAD",
            "DOLAR AUSTRALIANO" to "AUD",
            "DÓLAR AUSTRALIANO" to "AUD",
            "DOLAR ESTADOUNIDENSE" to "USD",
            "DÓLAR ESTADOUNIDENSE" to "USD",
            "DOLAR NORTEAMERICANO" to "USD",
            "DÓLAR NORTEAMERICANO" to "USD",
            "DOLAR AMERICANO" to "USD",
            "DÓLAR AMERICANO" to "USD",
            "DOLAR DE LOS EE.UU." to "USD",
            "DÓLAR DE LOS EE.UU." to "USD",
            "DOLAR DE EE.UU." to "USD",
            "DÓLAR DE EE.UU." to "USD",
            "DOLAR USA" to "USD",
            "DÓLAR USA" to "USD",
            "DOLAR EEUU" to "USD",
            "DÓLAR EEUU" to "USD",
            "US DOLLAR" to "USD",
            "DOLARES" to "USD",
            "DÓLARES" to "USD",
            "DOLAR" to "USD",
            "DÓLAR" to "USD",
            "EURO" to "EUR",
            "LIBRA ESTERLINA" to "GBP",
            "LIBRA" to "GBP",
            "PESO MEXICANO" to "MXN",
            "FRANCO SUIZO" to "CHF",
            "YEN JAPONES" to "JPY",
            "YEN JAPONÉS" to "JPY",
            "RUBLO RUSO" to "RUB",
            "RUBLO" to "RUB",
            "CORONA NORUEGA" to "NOK",
            "CORONA SUECA" to "SEK",
            "CORONA DANESA" to "DKK",
            "YUAN CHINO" to "CNY",
            "RENMINBI" to "CNY",
            "REAL BRASILEÑO" to "BRL",
            "REAL BRASILENO" to "BRL",
            "TETHER" to "USDT",
            "USDT_TRC20" to "USDT",
            "ZELLE" to "ZELLE",
            "MONEDA LIBREMENTE CONVERTIBLE" to "MLC",
            "MLC" to "MLC",
            "ECU" to "MLC"
        )
        for ((alias, code) in directAliases) {
            if (cleaned == alias || cleaned.contains(alias)) {
                return code
            }
        }

        val knownTokens = listOf(
            "USDT", "ZELLE", "USD", "EUR", "MLC", "CLA", "CAD", "MXN",
            "GBP", "CHF", "JPY", "RUB", "AUD", "CNY", "NOK", "SEK", "DKK", "BRL", "BTC", "TRX"
        )
        for (token in knownTokens) {
            if (Regex("""(?:^|[^A-Z])$token(?:$|[^A-Z])""").containsMatchIn(cleaned)) {
                return token
            }
        }
        return null
    }

    private fun localHavana(local: LocalDateTime): ZonedDateTime =
        HavanaTime.localDateTimeToInstant(local).let { it.atZone(HavanaTime.displayZoneFor(it)) }

    fun parseFlexibleDateTime(
        raw: String,
        fallbackYear: Int = ZonedDateTime.now(HAVANA).year
    ): Pair<ZonedDateTime, Boolean>? {
        val text = cleanText(raw)
        if (text.isBlank()) return null

        // 1. Epoch numérico (segundos o milisegundos)
        text.toLongOrNull()?.takeIf { it > 946_684_800L }?.let { epoch ->
            val instant = if (epoch < 10_000_000_000L) Instant.ofEpochSecond(epoch) else Instant.ofEpochMilli(epoch)
            return instant.atZone(HavanaTime.displayZoneFor(instant)) to false
        }

        // 2. ISO-8601 con offset o Z
        if (text.contains('T')) {
            runCatching {
                ZonedDateTime.parse(text, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                    .toInstant().let { it.atZone(HavanaTime.displayZoneFor(it)) }
            }.getOrNull()?.let { return it to false }

            runCatching {
                Instant.parse(text).let { it.atZone(HavanaTime.displayZoneFor(it)) }
            }.getOrNull()?.let { return it to false }
        }

        // 3. Español completo ("14 de diciembre de 2026 a las 9:30 a.m." o "14 de diciembre de 2026")
        SPANISH_FULL_TS.find(text)?.let { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return@let
            val mon = MONTHS_ES[m.groupValues[2].lowercase(Locale.US)] ?: return@let
            val y = m.groupValues[3].toIntOrNull() ?: return@let
            val hRaw = m.groupValues[4].toIntOrNull()
            val minRaw = m.groupValues[5].toIntOrNull()
            val ap = m.groupValues[6]
            if (hRaw != null && minRaw != null) {
                var hour = hRaw
                if (ap.isNotBlank()) {
                    hour %= 12
                    if (ap.equals("p", ignoreCase = true)) hour += 12
                }
                runCatching {
                    localHavana(LocalDateTime.of(y, mon, d, hour, minRaw, 0))
                }.getOrNull()?.let { return it to false }
            } else {
                runCatching {
                    localHavana(LocalDateTime.of(y, mon, d, 12, 0, 0))
                }.getOrNull()?.let { return it to true }
            }
        }

        // 4. YYYY-MM-DD [HH:mm[:ss]]
        YMD_REGEX.find(text)?.let { m ->
            val y = m.groupValues[1].toIntOrNull() ?: return@let
            val mon = m.groupValues[2].toIntOrNull() ?: return@let
            val d = m.groupValues[3].toIntOrNull() ?: return@let
            val h = m.groupValues[4].toIntOrNull()
            val min = m.groupValues[5].toIntOrNull()
            val sec = m.groupValues[6].toIntOrNull() ?: 0
            runCatching {
                if (h != null && min != null) {
                    localHavana(LocalDateTime.of(y, mon, d, h, min, sec)) to false
                } else {
                    localHavana(LocalDateTime.of(y, mon, d, 12, 0, 0)) to true
                }
            }.getOrNull()?.let { return it }
        }

        // 5. DD/MM/YYYY [HH:mm[:ss]]
        DMY_REGEX.find(text)?.let { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return@let
            val mon = m.groupValues[2].toIntOrNull() ?: return@let
            val y = m.groupValues[3].toIntOrNull() ?: return@let
            val h = m.groupValues[4].toIntOrNull()
            val min = m.groupValues[5].toIntOrNull()
            val sec = m.groupValues[6].toIntOrNull() ?: 0
            runCatching {
                if (h != null && min != null) {
                    localHavana(LocalDateTime.of(y, mon, d, h, min, sec)) to false
                } else {
                    localHavana(LocalDateTime.of(y, mon, d, 12, 0, 0)) to true
                }
            }.getOrNull()?.let { return it }
        }

        // 6. DD/MM corto (común en etiquetas de gráficos Chart.js)
        DM_SHORT_REGEX.find(text)?.let { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return@let
            val mon = m.groupValues[2].toIntOrNull() ?: return@let
            if (mon in 1..12 && d in 1..31) {
                runCatching {
                    val candidate = LocalDate.of(fallbackYear, mon, d)
                    localHavana(candidate.atTime(LocalTime.NOON)) to true
                }.getOrNull()?.let { return it }
            }
        }

        return null
    }

    fun parseJsonSafely(raw: String): JsonElement? =
        runCatching { lenientJson.parseToJsonElement(raw) }.getOrNull()

    /**
     * Extrae elementos JSON desde etiquetas `<script id="__NEXT_DATA__">`, `type="application/json"`
     * o asignaciones embebidas de hidratación en HTML.
     */
    fun extractJsonRootsFromDocument(doc: Document): List<JsonElement> {
        val roots = mutableListOf<JsonElement>()
        val scripts = doc.select("script")
        for (script in scripts) {
            val id = script.id()
            val type = script.attr("type").lowercase(Locale.US)
            val data = script.data().trim()
            if (data.isBlank()) continue

            if (id == "__NEXT_DATA__" || type.contains("json")) {
                parseJsonSafely(data)?.let(roots::add)
                continue
            }

            // Buscar objetos/arreglos JSON embebidos en variables de hidratación o gráficos
            val jsonAssignments = Regex(
                """(?:__DATA__|__INITIAL_STATE__|chartData|historyData|ratesData|exchangeData)\s*=\s*(\{.*?\}|\[.*?\])\s*;""",
                setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
            )
            for (match in jsonAssignments.findAll(data)) {
                parseJsonSafely(match.groupValues[1])?.let(roots::add)
            }
        }
        return roots
    }

    /**
     * Extrae series temporales estilo Chart.js (`labels: [...], datasets: [{ label: "...", data: [...] }]`)
     * desde bloques `<script>` en cualquier página web.
     */
    fun extractChartJsSeriesFromScripts(
        doc: Document,
        referenceTime: ZonedDateTime
    ): List<Triple<String, ZonedDateTime, Double>> {
        val out = mutableListOf<Triple<String, ZonedDateTime, Double>>()
        val labelsStartRegex = Regex("""["']?labels["']?\s*:\s*\[""")
        val datasetsStartRegex = Regex("""["']?datasets["']?\s*:\s*\[""")

        for (script in doc.select("script")) {
            val body = script.data()
            if (body.isBlank() || !body.contains("datasets", ignoreCase = true)) continue

            val labelMatches = labelsStartRegex.findAll(body).mapNotNull { m ->
                val bracketStart = body.indexOf('[', m.range.first)
                extractBalancedBracketBlock(body, bracketStart)?.let { m.range.first to it }
            }.toList()
            val datasetMatches = datasetsStartRegex.findAll(body).mapNotNull { m ->
                val bracketStart = body.indexOf('[', m.range.first)
                extractBalancedBracketBlock(body, bracketStart)?.let { m.range.first to it }
            }.toList()

            if (labelMatches.isEmpty() || datasetMatches.isEmpty()) continue

            for ((dsPos, dsRawBlock) in datasetMatches) {
                val nearestLabels = labelMatches
                    .filter { it.first <= dsPos }
                    .maxByOrNull { it.first }
                    ?: labelMatches.firstOrNull()
                    ?: continue

                val labelsArr = parseJsArrayStrings(nearestLabels.second)
                if (labelsArr.isEmpty()) continue

                val dsJsonRaw = dsRawBlock
                    .replace(Regex("""([\{,]\s*)([a-zA-Z_][a-zA-Z0-9_]*)\s*:"""), "$1\"$2\":")
                    .replace('\'', '"')
                    .replace(Regex(""",\s*([\]\}])"""), "$1")

                val parsedDatasets = parseJsonSafely(dsJsonRaw) as? JsonArray ?: continue
                for (dsEl in parsedDatasets) {
                    val dsObj = dsEl as? JsonObject ?: continue
                    val rawLabel = (dsObj["label"] as? JsonPrimitive)?.content.orEmpty()
                    val dataArr = dsObj["data"] as? JsonArray ?: continue
                    val seriesLabel = rawLabel.ifBlank { "USD" }

                    val count = minOf(labelsArr.size, dataArr.size)
                    for (i in 0 until count) {
                        val parsedDate = parseFlexibleDateTime(labelsArr[i], referenceTime.year)?.first ?: continue
                        val num = (dataArr[i] as? JsonPrimitive)?.let { prim ->
                            if (prim.isString) parseFlexibleNumber(prim.content) else prim.doubleOrNull
                        }?.takeIf { it.isFinite() && it > 0.0 } ?: continue
                        out.add(Triple(seriesLabel, parsedDate, num))
                    }
                }
            }
        }
        return out
    }

    private fun extractBalancedBracketBlock(text: String, openIndex: Int): String? {
        if (openIndex < 0 || openIndex >= text.length || text[openIndex] != '[') return null
        var depth = 0
        var inSingleQuote = false
        var inDoubleQuote = false
        var escaped = false

        for (i in openIndex until text.length) {
            val ch = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && (inSingleQuote || inDoubleQuote)) {
                escaped = true
                continue
            }
            if (ch == '\'' && !inDoubleQuote) {
                inSingleQuote = !inSingleQuote
                continue
            }
            if (ch == '"' && !inSingleQuote) {
                inDoubleQuote = !inDoubleQuote
                continue
            }
            if (!inSingleQuote && !inDoubleQuote) {
                if (ch == '[') depth++
                else if (ch == ']') {
                    depth--
                    if (depth == 0) {
                        return text.substring(openIndex, i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun parseJsArrayStrings(rawArray: String): List<String> {
        val jsonReady = rawArray
            .replace('\'', '"')
            .replace(Regex(""",\s*\]"""), "]")
        val arr = parseJsonSafely(jsonReady) as? JsonArray ?: return emptyList()
        return arr.mapNotNull { (it as? JsonPrimitive)?.content?.trim()?.takeIf { s -> s.isNotEmpty() } }
    }

    fun JsonPrimitive.asPositiveFiniteDouble(): Double? {
        val value = if (isString) parseFlexibleNumber(content) else doubleOrNull
        return value?.takeIf { it.isFinite() && it > 0.0 }
    }

    fun JsonPrimitive.asNullableFiniteDouble(): Double? {
        val value = if (isString) parseFlexibleNumber(content) else doubleOrNull
        return value?.takeIf { it.isFinite() }
    }

    fun JsonObject.stringField(vararg keys: String): String? {
        for (k in keys) {
            val prim = this[k] as? JsonPrimitive ?: continue
            if (prim.isString && prim.content.isNotBlank()) return prim.content.trim()
        }
        return null
    }

    fun JsonObject.longField(vararg keys: String): Long? {
        for (k in keys) {
            val prim = this[k] as? JsonPrimitive ?: continue
            val parsed = prim.longOrNull ?: prim.content.trim().toLongOrNull()
            if (parsed != null) return parsed
        }
        return null
    }
}
