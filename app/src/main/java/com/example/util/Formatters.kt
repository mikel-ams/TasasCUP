package com.example.util

import android.content.Context
import com.example.R
import com.example.data.remote.parser.ElToqueWebParser
import com.example.domain.model.DataSourceType
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object Formatters {
    private val spanishLocale = Locale.forLanguageTag("es-ES")
    private val shortDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy · h:mm a", spanishLocale)
    private val compactDateFormatter = DateTimeFormatter.ofPattern("d MMM · h:mm a", spanishLocale)
    private val short24hDateFormatter = DateTimeFormatter.ofPattern("d MMM · HH:mm", spanishLocale)
    private val microDateFormatter = DateTimeFormatter.ofPattern("d/MM HH:mm", spanishLocale)
    private val axisDateFormatter = DateTimeFormatter.ofPattern("d MMM", spanishLocale)
    private val fullPointDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", spanishLocale)

    fun formatCup(value: Double): String = String.format(Locale.US, "%.2f", value)

    fun formatDelta(delta: Double?): String {
        if (delta == null || abs(delta) < 0.005) return "0.00"
        val sign = if (delta > 0) "+" else ""
        return String.format(Locale.US, "%s%.2f", sign, delta)
    }

    fun formatPercent(delta: Double?, currentCup: Double): String? {
        if (delta == null || currentCup <= 0.0 || abs(delta) < 0.005) return null
        val prev = currentCup - delta
        if (prev <= 0.0) return null
        val pct = (delta / prev) * 100.0
        val sign = if (pct > 0) "+" else ""
        return String.format(Locale.US, "%s%.2f%%", sign, pct)
    }

    fun formatDateTime(zonedDateTime: ZonedDateTime): String =
        zonedDateTime.withZoneSameInstant(ElToqueWebParser.HAVANA).format(shortDateFormatter)

    fun formatCompactDateTime(zonedDateTime: ZonedDateTime): String =
        zonedDateTime.withZoneSameInstant(ElToqueWebParser.HAVANA).format(compactDateFormatter)

    fun formatShort24hDateTime(zonedDateTime: ZonedDateTime): String =
        zonedDateTime.withZoneSameInstant(ElToqueWebParser.HAVANA).format(short24hDateFormatter)

    fun formatMicroDateTime(zonedDateTime: ZonedDateTime): String =
        zonedDateTime.withZoneSameInstant(ElToqueWebParser.HAVANA).format(microDateFormatter)

    fun formatAxisDate(epochMillis: Long): String =
        java.time.Instant.ofEpochMilli(epochMillis)
            .atZone(ElToqueWebParser.HAVANA)
            .format(axisDateFormatter)

    fun formatPointDate(epochMillis: Long): String =
        java.time.Instant.ofEpochMilli(epochMillis)
            .atZone(ElToqueWebParser.HAVANA)
            .format(fullPointDateFormatter)

    fun formatRelativeTime(
        context: Context,
        zonedDateTime: ZonedDateTime,
        now: ZonedDateTime = ZonedDateTime.now(ElToqueWebParser.HAVANA)
    ): String {
        val minutes = Duration.between(zonedDateTime, now).toMinutes().coerceAtLeast(0)
        return when {
            minutes < 2 -> context.getString(R.string.home_relative_just_now)
            minutes < 60 -> context.getString(R.string.home_relative_minutes, minutes.toInt())
            minutes < 24 * 60 -> context.getString(R.string.home_relative_hours, (minutes / 60).toInt())
            else -> context.getString(R.string.home_relative_days, (minutes / (24 * 60)).toInt())
        }
    }

    fun sourceLabel(context: Context, source: DataSourceType): String = when (source) {
        DataSourceType.WEB -> context.getString(R.string.home_source_web)
        DataSourceType.CUBADIVISAS -> context.getString(R.string.home_source_cubadivisas)
        DataSourceType.TELEGRAM -> context.getString(R.string.home_source_telegram)
        DataSourceType.API -> context.getString(R.string.home_source_api)
        DataSourceType.BCC -> context.getString(R.string.home_source_bcc)
        DataSourceType.CACHE -> context.getString(R.string.home_source_cache)
    }

    fun sourceShortLabel(context: Context, source: DataSourceType): String = when (source) {
        DataSourceType.WEB -> context.getString(R.string.widget_source_web_short)
        DataSourceType.CUBADIVISAS -> context.getString(R.string.widget_source_cubadivisas_short)
        DataSourceType.TELEGRAM -> context.getString(R.string.widget_source_tg_short)
        DataSourceType.API -> context.getString(R.string.widget_source_api_short)
        DataSourceType.BCC -> context.getString(R.string.widget_source_bcc_short)
        DataSourceType.CACHE -> context.getString(R.string.widget_source_cache_short)
    }

    /**
     * Devuelve el símbolo monetario compacto para etiquetas pequeñas y avatares:
     * €, £, ¢ para las divisas correspondientes y $ para USD y monedas cubanas (CUP, MLC, Clásica, etc.).
     */
    fun currencySymbol(code: String): String = when (code.trim().uppercase(Locale.US)) {
        "EUR", "EURO" -> "€"
        "GBP", "LIBRA" -> "£"
        "CENT", "CENTS", "CENTAVO", "CENTAVOS" -> "¢"
        "JPY", "CNY" -> "¥"
        "USD", "CUP", "MLC", "CLA", "CLASICA", "CLÁSICA", "ECU",
        "CAD", "MXN", "ZELLE", "USDT", "USDT_TRC20" -> "$"
        else -> "$"
    }

    /**
     * Etiqueta legible para mostrar el código de moneda (normalizando CLA/CLASICA -> Clásica).
     */
    fun currencyShortCode(code: String): String = when (code.trim().uppercase(Locale.US)) {
        "CLA", "CLASICA", "CLÁSICA" -> "Clásica"
        else -> code.trim().uppercase(Locale.US)
    }

    /**
     * Símbolo + código para chips compactos (ej. "$ USD", "€ EUR", "$ Clásica").
     */
    fun currencyBadgeLabel(code: String): String =
        "${currencySymbol(code)} ${currencyShortCode(code)}"
}
