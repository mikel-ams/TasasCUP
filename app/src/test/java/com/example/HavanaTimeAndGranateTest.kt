package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.util.AppIconSwitcher
import com.example.util.Formatters
import com.example.util.HavanaTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HavanaTimeAndGranateTest {

    @Test
    fun `cuba winter 2026 formats UTC 03_50 as 11_50 PM and expires after next DST transition`() {
        val sampleUtc = Instant.parse("2026-12-20T03:50:56.836Z")
        val formattedShort = Formatters.formatShort24hDateTime(sampleUtc.atZone(ZoneOffset.UTC))
        val formattedFull = Formatters.formatDateTime(sampleUtc.atZone(ZoneOffset.UTC))

        assertTrue("Expected 23:50 in Cuba UTC-4, got: $formattedShort", formattedShort.contains("23:50"))
        assertTrue("Expected 19 dic 2026, got: $formattedFull", formattedFull.startsWith("19 dic 2026"))
        assertTrue("Expected 11:50 in Cuba UTC-4, got: $formattedFull", formattedFull.contains("11:50"))

        val afterNextDst = Instant.parse("2027-03-14T05:00:00Z")
        assertEquals(HavanaTime.ZONE_ID, HavanaTime.displayZoneFor(afterNextDst))
    }

    @Test
    fun `granate pastel strings and icon alias resources exist and match`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Granate Pastel", context.getString(R.string.settings_palette_euro_clasico))
        assertEquals("para mi esposa", context.getString(R.string.settings_palette_granate_dedication_chip))
        assertTrue(R.drawable.ic_launcher_foreground_art_granate != 0)
        assertTrue(R.mipmap.ic_launcher_granate != 0)
        assertTrue(R.mipmap.ic_launcher_granate_round != 0)
        assertEquals("com.example.MainActivityDefaultAlias", AppIconSwitcher.DEFAULT_ALIAS)
        assertEquals("com.example.MainActivityGranateAlias", AppIconSwitcher.GRANATE_ALIAS)
    }
}
