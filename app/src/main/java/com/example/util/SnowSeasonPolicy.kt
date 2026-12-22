package com.example.util

import java.time.Instant
import java.time.LocalDate
import java.time.Month

/**
 * Regla de temporada para el efecto sutil de copos de nieve:
 * activo desde el 20 de diciembre hasta el 6 de enero (ambos inclusive)
 * según la fecha local de Cuba.
 */
object SnowSeasonPolicy {

    fun isSnowSeason(date: LocalDate): Boolean {
        return (date.month == Month.DECEMBER && date.dayOfMonth >= 20) ||
            (date.month == Month.JANUARY && date.dayOfMonth <= 6)
    }

    fun isSnowSeason(instant: Instant): Boolean {
        val zone = HavanaTime.displayZoneFor(instant)
        return isSnowSeason(instant.atZone(zone).toLocalDate())
    }

    fun shouldShowSnowfall(date: LocalDate, snowfallEnabled: Boolean): Boolean =
        snowfallEnabled && isSnowSeason(date)

    fun currentCubaDate(now: Instant = Instant.now()): LocalDate {
        val zone = HavanaTime.displayZoneFor(now)
        return now.atZone(zone).toLocalDate()
    }
}
