package com.example

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.util.SummaryImagePalette
import com.example.util.SummaryImageSharer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SummaryImageSharerTest {

    @Test
    fun `renderAndSaveSummaryPng generates PNG and FileProvider image share intent`() = runTest {
        runCatching {
            val cacheField = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            cacheField.isAccessible = true
            (cacheField.get(null) as? MutableMap<*, *>)?.clear()
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        val snapshot = sampleSnapshot(usdCup = 365.0, eurCup = 390.0)
        val bundle = com.example.data.repository.RatesBundle(
            informal = snapshot.informal,
            formal = snapshot.formal,
            informalSource = snapshot.source,
            informalTimestamp = snapshot.informalTimestamp,
            formalTimestamp = snapshot.formalTimestamp,
            isInformalApproximate = false,
            isFormalApproximate = false,
            lastFetchedAt = snapshot.fetchedAt
        )
        val palette = SummaryImagePalette(
            canvasBackground = Color.WHITE,
            cardGradientStart = Color.parseColor("#A2EFFB"),
            cardGradientEnd = Color.parseColor("#A7F3DF"),
            onCard = Color.parseColor("#001F24"),
            onCardMuted = Color.parseColor("#4A6267"),
            accent = Color.parseColor("#006B76"),
            onAccent = Color.WHITE,
            pillSurface = Color.argb(185, 255, 255, 255),
            divider = Color.argb(36, 0, 31, 36),
            trendUp = Color.parseColor("#0E7254"),
            trendDown = Color.parseColor("#B3261E"),
            trendNeutral = Color.parseColor("#4A6267")
        )

        val pngFile = SummaryImageSharer.renderAndSaveSummaryPng(
            context = context,
            bundle = bundle,
            primaryCode = "USD",
            palette = palette
        )
        assertNotNull(pngFile)
        assertTrue(pngFile!!.exists())
        assertTrue(pngFile.length() > 100L)
        assertEquals("elCAMBIO-resumen.png", pngFile.name)

        val intent = SummaryImageSharer.buildShareImageIntent(context, pngFile, "elCAMBIO")
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("image/png", intent.type)
        assertTrue((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        @Suppress("DEPRECATION")
        val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        assertNotNull(uri)
        assertTrue(uri.toString().contains(".fileprovider/shared_summary/"))
        assertEquals(
            "USD · ${context.getString(R.string.home_hero_currency_label)}",
            SummaryImageSharer.formatPrimaryPillLabel("USD", context.getString(R.string.home_hero_currency_label))
        )
        assertEquals(
            "Fuente: elTOQUE",
            context.getString(R.string.share_summary_source_footer, "elTOQUE")
        )
    }
}
