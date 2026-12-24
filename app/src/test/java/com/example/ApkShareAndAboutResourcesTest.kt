package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.util.ApkShareHelper
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ApkShareAndAboutResourcesTest {

    @Test
    fun `prepareApkFile and buildShareApkIntent use FileProvider and package mime type`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakeSourceApk = File(context.cacheDir, "fake_base.apk").apply {
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x01, 0x02))
        }
        context.applicationInfo.publicSourceDir = fakeSourceApk.absolutePath
        context.applicationInfo.sourceDir = fakeSourceApk.absolutePath

        val prepared = ApkShareHelper.prepareApkFile(context)
        assertNotNull(prepared)
        assertTrue(prepared!!.exists())
        assertTrue(prepared.name.startsWith("elCAMBIO-v"))
        assertTrue(prepared.name.endsWith(".apk"))
        assertEquals(fakeSourceApk.length(), prepared.length())

        val shareIntent = ApkShareHelper.buildShareApkIntent(context, prepared)
        assertEquals(Intent.ACTION_SEND, shareIntent.action)
        assertEquals("application/vnd.android.package-archive", shareIntent.type)
        assertTrue((shareIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        val uri = shareIntent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)
        assertNotNull(uri)
        assertTrue(uri.toString().contains(".fileprovider/shared_apk/"))
    }

    @OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
    @Test
    fun `about other apps strings and bundled drawables and fonts resolve`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("elCAMBIO", context.getString(R.string.app_name))
        assertEquals("Acerca de", context.getString(R.string.nav_about))
        assertEquals("para la comunidad", context.getString(R.string.about_tagline_country))
        assertEquals("Otras apps", context.getString(R.string.about_other_apps_toggle))
        assertEquals("MegasCU", context.getString(R.string.about_app_megascu_title))
        assertEquals("NautaGo", context.getString(R.string.about_app_nautago_title))
        assertNotNull(context.resources.getDrawable(R.drawable.ic_app_megascu, null))
        assertNotNull(context.resources.getDrawable(R.drawable.ic_app_nautago, null))
        assertNotNull(context.resources.getDrawable(R.drawable.ic_currency_cup, null))
        assertNotNull(context.resources.getDrawable(R.drawable.ic_currency_mlc, null))
        assertNotNull(context.resources.getDrawable(R.drawable.ic_currency_clasica, null))
        assertNotNull(context.resources.getDrawable(R.drawable.ic_launcher_foreground, null))
        assertNotNull(context.resources.getDrawable(R.mipmap.ic_launcher, null))
        assertNotNull(context.resources.getFont(R.font.google_sans_flex_variable))

        com.example.ui.components.CurrencyIconCatalog.allSpecs.forEach { spec ->
            assertNotNull(
                "Missing drawable for ${spec.canonicalCode}",
                context.resources.getDrawable(spec.iconRes, null)
            )
            assertEquals(
                spec.iconRes,
                com.example.ui.components.currencyIconResFor(spec.canonicalCode)
            )
        }

        assertEquals(R.drawable.ic_currency_cup, com.example.ui.components.currencyIconResFor("cup"))
        assertEquals(R.drawable.ic_currency_mlc, com.example.ui.components.currencyIconResFor("MLC"))
        assertEquals(R.drawable.ic_currency_clasica, com.example.ui.components.currencyIconResFor("CLA"))
        assertEquals(R.drawable.ic_currency_clasica, com.example.ui.components.currencyIconResFor("Clásica"))
        assertEquals(R.drawable.ic_currency_usd, com.example.ui.components.currencyIconResFor("USD"))
        assertEquals(R.drawable.ic_currency_eur, com.example.ui.components.currencyIconResFor("EUR"))
        assertEquals(R.drawable.ic_currency_gbp, com.example.ui.components.currencyIconResFor("GBP"))
        assertEquals(R.drawable.ic_currency_zelle, com.example.ui.components.currencyIconResFor("Zelle"))
        assertEquals(R.drawable.ic_currency_chf, com.example.ui.components.currencyIconResFor("CHF"))
        assertEquals(R.drawable.ic_currency_rub, com.example.ui.components.currencyIconResFor("RUB"))
        assertEquals(R.drawable.ic_currency_inr, com.example.ui.components.currencyIconResFor("INR"))
        assertEquals(R.drawable.ic_currency_brl, com.example.ui.components.currencyIconResFor("BRL"))
        assertEquals(null, com.example.ui.components.currencyIconResFor("XYZ"))
        assertNotNull(context.resources.getDrawable(R.drawable.ic_launcher_foreground_art, null))

        // Verify source strings no longer expose "La Habana"
        listOf(
            context.getString(R.string.home_source_and_time, "Web", "10:00"),
            context.getString(R.string.home_offline_cached_detail, "Web", "10:00"),
            context.getString(R.string.history_local_obs_note),
            context.getString(R.string.history_bcc_obs_note),
            context.getString(R.string.settings_last_read_source, "Web", "10:00"),
            context.getString(R.string.settings_last_formal_source, "10:00"),
            context.getString(R.string.about_transparency_body)
        ).forEach { resolved ->
            assertTrue("Unexpected 'La Habana' in: $resolved", !resolved.contains("La Habana", ignoreCase = true))
        }

        // Verify non-pointy, non-consecutive avatar shapes for primary currencies
        val primaryShapes = listOf("USD", "EUR", "MLC", "CLA", "CAD", "ZELLE", "MXN", "GBP")
            .map { com.example.ui.components.currencyPolygonFor(it) }
        assertEquals(primaryShapes.size, primaryShapes.toSet().size)

        val forbiddenShapes = setOf(
            androidx.compose.material3.MaterialShapes.Boom,
            androidx.compose.material3.MaterialShapes.SoftBoom,
            androidx.compose.material3.MaterialShapes.Flower
        )
        listOf("USD", "EUR", "MLC", "CLA", "CAD", "ZELLE", "MXN", "GBP", "CHF", "RUB", "INR", "BRL", "JPY", "CNY", "USDT", "BTC", "CUP")
            .forEach { code ->
                assertTrue(
                    "Forbidden shape used for $code",
                    com.example.ui.components.currencyPolygonFor(code) !in forbiddenShapes
                )
            }

        // Verify updated labels and mini-game resources
        assertEquals("Mercado Informal", context.getString(R.string.market_informal))
        assertEquals("Conversor", context.getString(R.string.converter_title))
        assertEquals("Bolsa Express", context.getString(R.string.game_title))
    }
}
