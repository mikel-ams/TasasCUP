package com.example.data.remote.parser

import com.example.domain.model.DataSourceType
import com.example.domain.model.ParseException
import com.example.domain.model.RateEntry
import com.example.domain.model.WebSnapshot
import org.jsoup.Jsoup
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object ElToqueTelegramParser {
    private val DEFAULT_NAMES = mapOf(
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
        "BTC" to "Bitcoin",
        "TRX" to "TRON"
    )

    // Matches: "4/12/2026 12:00am", "13/12/2026 6:48 a. m.", "04/12/2026 12:00 pm"
    private val NUMERIC_DATE_TIME = Regex(
        """(\d{1,2})/(\d{1,2})/(\d{4})\s+(\d{1,2}):(\d{2})\s*([ap])\.?\s*m\.?""",
        RegexOption.IGNORE_CASE
    )

    // Matches lines like:
    // "1 USD = 970.00 CUP (+3.22)" or "USD: 970 CUP -2.0" or "1 CAD Dólar 640.36 CUP +3.22"
    private val RATE_LINE = Regex(
        """(?:^|[^\p{L}\p{N}])(?:1\s*)?([A-Z]{2,6})\b[^0-9\n]{0,36}?[:=]?\s*(\d[\d.,]*)\s*CUP(?:\s*\(?\s*([+\-−]\s*\d[\d.,]*)\s*\)?)?""",
        RegexOption.IGNORE_CASE
    )

    private val KNOWN_CODES = setOf(
        "USD", "EUR", "MLC", "CAD", "MXN", "ZELLE", "CLA", "USDT", "GBP", "CHF", "BTC", "TRX"
    )

    fun parseMessageTimestamp(
        text: String,
        isoDatetimeAttr: String? = null,
        fetchedAt: ZonedDateTime = ZonedDateTime.now(ElToqueWebParser.HAVANA)
    ): Pair<ZonedDateTime, Boolean> {
        val cleaned = ElToqueWebParser.clean(text)

        ElToqueWebParser.parseTimestamps(cleaned).firstOrNull()?.let {
            return it to false
        }

        NUMERIC_DATE_TIME.find(cleaned)?.let { m ->
            val (d, mon, y, h, min, ap) = m.destructured
            var hour = h.toInt() % 12
            if (ap.lowercase() == "p") hour += 12
            val parsed = runCatching {
                ZonedDateTime.of(
                    y.toInt(),
                    mon.toInt(),
                    d.toInt(),
                    hour,
                    min.toInt(),
                    0,
                    0,
                    ElToqueWebParser.HAVANA
                )
            }.getOrNull()
            if (parsed != null) return parsed to false
        }

        if (!isoDatetimeAttr.isNullOrBlank()) {
            val parsedIso = runCatching {
                ZonedDateTime.parse(isoDatetimeAttr, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                    .withZoneSameInstant(ElToqueWebParser.HAVANA)
            }.getOrNull()
            if (parsedIso != null) return parsedIso to false
        }

        return fetchedAt to true
    }

    fun parseMessageText(
        rawText: String,
        isoDatetimeAttr: String? = null,
        fetchedAt: ZonedDateTime = ZonedDateTime.now(ElToqueWebParser.HAVANA)
    ): List<RateEntry> {
        val lines = rawText.lines().map { ElToqueWebParser.clean(it) }.filter { it.isNotBlank() }
        val (timestamp, isApproximate) = parseMessageTimestamp(rawText, isoDatetimeAttr, fetchedAt)
        val entries = LinkedHashMap<String, RateEntry>()

        for (line in lines) {
            for (match in RATE_LINE.findAll(line)) {
                val rawCode = match.groupValues[1].uppercase()
                if (rawCode !in KNOWN_CODES && rawCode.length !in 2..5) continue
                if (rawCode == "CUP") continue
                val cup = runCatching {
                    ElToqueWebParser.parseNumber(match.groupValues[2])
                }.getOrNull() ?: continue
                if (!cup.isFinite() || cup <= 0.0) continue

                val rawDelta = match.groupValues[3]
                val delta = rawDelta.takeIf { it.isNotBlank() }?.let {
                    runCatching { ElToqueWebParser.parseNumber(it) }.getOrNull()?.takeIf { v -> v.isFinite() }
                }
                entries.putIfAbsent(
                    rawCode,
                    RateEntry(
                        code = rawCode,
                        name = DEFAULT_NAMES[rawCode] ?: rawCode,
                        cup = cup,
                        delta24h = delta,
                        timestamp = timestamp,
                        source = DataSourceType.TELEGRAM.id,
                        isApproximateTimestamp = isApproximate
                    )
                )
            }
        }
        return entries.values.toList()
    }

    fun parseHtml(
        html: String,
        fetchedAt: ZonedDateTime = ZonedDateTime.now(ElToqueWebParser.HAVANA)
    ): WebSnapshot {
        val doc = Jsoup.parse(html)
        val messages = doc.select(".tgme_widget_message")

        if (messages.isEmpty()) {
            // Also support direct text containers if wrapper differs
            val texts = doc.select(".tgme_widget_message_text")
            for (el in texts.reversed()) {
                val htmlWithNewlines = el.html().replace(Regex("(?i)<br\\s*/?>"), "\n")
                val plain = Jsoup.parse(htmlWithNewlines).wholeText()
                val parsed = parseMessageText(plain, null, fetchedAt)
                if (parsed.size >= 2 || (parsed.isNotEmpty() && parsed.any { it.code == "USD" || it.code == "EUR" })) {
                    return WebSnapshot(
                        informal = parsed,
                        formal = emptyList(),
                        source = DataSourceType.TELEGRAM,
                        informalTimestamp = parsed.first().timestamp,
                        formalTimestamp = null,
                        isInformalApproximate = parsed.first().isApproximateTimestamp,
                        isFormalApproximate = false,
                        fetchedAt = fetchedAt
                    )
                }
            }
            throw ParseException("No se encontraron mensajes de tasas en el canal de Telegram")
        }

        for (msg in messages.reversed()) {
            val textEl = msg.selectFirst(".tgme_widget_message_text") ?: continue
            val htmlWithNewlines = textEl.html().replace(Regex("(?i)<br\\s*/?>"), "\n")
            val plainText = Jsoup.parse(htmlWithNewlines).wholeText()
            val timeAttr = msg.selectFirst(".tgme_widget_message_date time[datetime]")
                ?.attr("datetime")
            val parsed = parseMessageText(plainText, timeAttr, fetchedAt)
            if (parsed.size >= 2 || (parsed.isNotEmpty() && parsed.any { it.code == "USD" || it.code == "EUR" })) {
                return WebSnapshot(
                    informal = parsed,
                    formal = emptyList(),
                    source = DataSourceType.TELEGRAM,
                    informalTimestamp = parsed.first().timestamp,
                    formalTimestamp = null,
                    isInformalApproximate = parsed.first().isApproximateTimestamp,
                    isFormalApproximate = false,
                    fetchedAt = fetchedAt
                )
            }
        }

        throw ParseException("Ningún mensaje reciente de Telegram contiene tasas válidas")
    }
}
