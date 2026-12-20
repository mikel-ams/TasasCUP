package com.example.util

import android.content.Context
import com.example.R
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
        if (delta == null || !delta.isFinite()) return "—"
        if (abs(delta) < 0.005) return "0.00"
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

    fun formatDateTime(zonedDateTime: ZonedDateTime): String {
        val instant = zonedDateTime.toInstant()
        return instant.atZone(HavanaTime.displayZoneFor(instant)).format(shortDateFormatter)
    }

    fun formatCompactDateTime(zonedDateTime: ZonedDateTime): String {
        val instant = zonedDateTime.toInstant()
        return instant.atZone(HavanaTime.displayZoneFor(instant)).format(compactDateFormatter)
    }

    fun formatShort24hDateTime(zonedDateTime: ZonedDateTime): String {
        val instant = zonedDateTime.toInstant()
        return instant.atZone(HavanaTime.displayZoneFor(instant)).format(short24hDateFormatter)
    }

    fun formatMicroDateTime(zonedDateTime: ZonedDateTime): String {
        val instant = zonedDateTime.toInstant()
        return instant.atZone(HavanaTime.displayZoneFor(instant)).format(microDateFormatter)
    }

    fun formatAxisDate(epochMillis: Long): String {
        val instant = java.time.Instant.ofEpochMilli(epochMillis)
        return instant.atZone(HavanaTime.displayZoneFor(instant)).format(axisDateFormatter)
    }

    fun formatPointDate(epochMillis: Long): String {
        val instant = java.time.Instant.ofEpochMilli(epochMillis)
        return instant.atZone(HavanaTime.displayZoneFor(instant)).format(fullPointDateFormatter)
    }

    fun formatRelativeTime(
        context: Context,
        zonedDateTime: ZonedDateTime,
        now: ZonedDateTime = ZonedDateTime.now(HavanaTime.ZONE_ID)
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
        DataSourceType.API,
        DataSourceType.WEB,
        DataSourceType.TELEGRAM,
        DataSourceType.CACHE -> context.getString(R.string.home_source_eltoque)
        DataSourceType.CUBADIVISAS -> context.getString(R.string.home_source_alternative)
        DataSourceType.BCC -> context.getString(R.string.home_source_bcc)
    }

    fun sourceShortLabel(context: Context, source: DataSourceType): String = when (source) {
        DataSourceType.API,
        DataSourceType.WEB,
        DataSourceType.TELEGRAM -> context.getString(R.string.widget_source_eltoque_short)
        DataSourceType.CUBADIVISAS -> context.getString(R.string.widget_source_alt_short)
        DataSourceType.BCC -> context.getString(R.string.widget_source_bcc_short)
        DataSourceType.CACHE -> context.getString(R.string.widget_source_cache_short)
    }

    /**
     * Devuelve el símbolo monetario compacto para etiquetas pequeñas y avatares:
     * ₱ para monedas de peso (CUP, MXN, etc.), $ para dólares y €, £, etc. para el resto.
     */
    fun currencySymbol(code: String): String = when (code.trim().uppercase(Locale.US)) {
        "EUR", "EURO" -> "€"
        "GBP", "LIBRA" -> "£"
        "CHF", "FRANCO", "FRANCO SUIZO" -> "₣"
        "RUB", "RUBLO" -> "₽"
        "INR", "RUPIA" -> "₹"
        "BRL", "REAL" -> "R$"
        "BTC", "BITCOIN" -> "₿"
        "USDT", "USDT_TRC20" -> "₮"
        "CENT", "CENTS", "CENTAVO", "CENTAVOS" -> "¢"
        "JPY", "CNY" -> "¥"
        "CUP", "PESO", "PESO CUBANO", "MXN", "DOP", "COP", "ARS", "CLP", "UYU", "PHP" -> "₱"
        "USD", "MLC", "CLA", "CLASICA", "CLÁSICA", "ECU",
        "CAD", "AUD", "NZD", "SGD", "HKD", "TWD", "ZELLE" -> "$"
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
