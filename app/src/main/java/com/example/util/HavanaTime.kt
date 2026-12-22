package com.example.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

object HavanaTime {
    val ZONE_ID: ZoneId = ZoneId.of("America/Havana")

    // Cuba canceló el regreso al horario de invierno el 1 de noviembre de 2026 y se mantuvo en UTC-4.
    // Ajuste temporal hasta el próximo cambio de horario internacional (14 de marzo de 2027, 05:00 UTC),
    // momento en el que America/Havana vuelve naturalmente a UTC-4 y este ajuste deja de aplicarse.
    private val NO_FALLBACK_START: Instant = Instant.parse("2026-11-01T05:00:00Z")
    private val NEXT_INTL_DST_TRANSITION: Instant = Instant.parse("2027-03-14T05:00:00Z")
    private val CUBA_DST_OFFSET: ZoneOffset = ZoneOffset.ofHours(-4)
    private val OUTDATED_WINTER_OFFSET: ZoneOffset = ZoneOffset.ofHours(-5)

    /**
     * Devuelve la zona horaria efectiva para mostrar un instante en hora local de Cuba.
     * Solo corrige a UTC-4 cuando el instante cae dentro de 2026-11-01..2027-03-14 y
     * el tzdata del dispositivo todavía reporta UTC-5 (evitando doble desplazamiento
     * en dispositivos ya actualizados).
     */
    fun displayZoneFor(instant: Instant): ZoneId {
        if (!instant.isBefore(NO_FALLBACK_START) && instant.isBefore(NEXT_INTL_DST_TRANSITION)) {
            if (ZONE_ID.rules.getOffset(instant) == OUTDATED_WINTER_OFFSET) {
                return CUBA_DST_OFFSET
            }
        }
        return ZONE_ID
    }

    /** Convierte una fecha-hora local de Cuba a [Instant] aplicando la regla unificada. */
    fun localDateTimeToInstant(localDateTime: LocalDateTime): Instant {
        val candidate = localDateTime.atZone(ZONE_ID).toInstant()
        val effectiveZone = displayZoneFor(candidate)
        return localDateTime.atZone(effectiveZone).toInstant()
    }

    /** Devuelve el día calendario de Cuba correspondiente a un [Instant]. */
    fun localDateFor(instant: Instant): LocalDate =
        instant.atZone(displayZoneFor(instant)).toLocalDate()
}
