package com.example.notifications

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SpecialHolidayTest {
    @Test fun christmasAndInnocents() {
        // 2026-12-25 16:00Z = 12:00 Cuba (UTC-4) -> inside 09:00-13:59
        assertEquals(SpecialHoliday.CHRISTMAS, SpecialHoliday.at(Instant.parse("2026-12-25T16:00:00Z")))
        // 2026-12-28 16:00Z = 12:00 Cuba (UTC-4) -> inside 10:00-15:59
        assertEquals(SpecialHoliday.INNOCENTS, SpecialHoliday.at(Instant.parse("2026-12-28T16:00:00Z")))
    }

    @Test fun eveningHolidaysUseAppropriateCubaHours() {
        // Nochebuena: 17:00-22:59 Cuba (2026 UTC-4 -> 21:00Z-02:59Z)
        assertNull(SpecialHoliday.at(Instant.parse("2026-12-24T16:00:00Z"))) // 12:00 Cuba
        assertEquals(SpecialHoliday.CHRISTMAS_EVE, SpecialHoliday.at(Instant.parse("2026-12-24T22:00:00Z"))) // 18:00 Cuba
        assertEquals(SpecialHoliday.CHRISTMAS_EVE, SpecialHoliday.at(Instant.parse("2026-12-25T02:59:00Z"))) // 22:59 Cuba
        assertNull(SpecialHoliday.at(Instant.parse("2026-12-25T03:00:00Z"))) // 23:00 Cuba

        // Fin de año: 18:00-23:29 Cuba (2026 UTC-4 -> 22:00Z-03:29Z)
        assertNull(SpecialHoliday.at(Instant.parse("2026-12-31T21:59:00Z"))) // 17:59 Cuba
        assertEquals(SpecialHoliday.YEAR_END, SpecialHoliday.at(Instant.parse("2026-12-31T23:00:00Z"))) // 19:00 Cuba
        assertEquals(SpecialHoliday.YEAR_END, SpecialHoliday.at(Instant.parse("2027-01-01T03:29:00Z"))) // 23:29 Cuba
        assertNull(SpecialHoliday.at(Instant.parse("2027-01-01T03:30:00Z"))) // 23:30 Cuba
    }

    @Test fun noLateOrOrdinaryGreeting() {
        assertNull(SpecialHoliday.at(Instant.parse("2026-12-25T07:00:00Z"))) // 03:00 Cuba
        assertNull(SpecialHoliday.at(Instant.parse("2026-12-25T18:00:00Z"))) // 14:00 Cuba (past morning window)
        assertNull(SpecialHoliday.at(Instant.parse("2026-12-26T16:00:00Z"))) // ordinary day
    }

    @Test fun repeatsNextYear() {
        // 2028-01-01 16:00Z = 11:00 Cuba (UTC-5 after 2027-11-07) -> inside 09:00-13:59
        assertEquals(SpecialHoliday.NEW_YEAR, SpecialHoliday.at(Instant.parse("2028-01-01T16:00:00Z")))
        // 2027-05-01 12:00Z = 08:00 Cuba (UTC-4) -> inside 08:00-12:59
        assertEquals(SpecialHoliday.WORKERS, SpecialHoliday.at(Instant.parse("2027-05-01T12:00:00Z")))
    }

    @Test fun testNotificationDoesNotConsumeAnnualDelivery() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences(SpecialHolidayWorker.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        // Whether permission is granted or denied in Robolectric, annual delivery state must stay untouched.
        SpecialHolidayWorker.sendTestNotification(context, SpecialHoliday.CHRISTMAS_EVE)
        assertFalse(prefs.contains(SpecialHoliday.CHRISTMAS_EVE.name))
    }
}
