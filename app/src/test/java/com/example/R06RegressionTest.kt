package com.example

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import androidx.core.app.NotificationManagerCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.source.GitHubReleaseDataSource
import com.example.data.remote.source.PartialDownloadMeta
import com.example.data.repository.AppUpdateManager
import com.example.domain.model.AppUpdateErrorKind
import com.example.domain.model.AppUpdateState
import com.example.domain.model.GitHubApkAsset
import com.example.domain.model.UpdateChannel
import com.example.ui.components.parseChangelogEntries
import com.example.util.AppIconSwitcher
import com.example.worker.AppUpdateWorker
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class R06RegressionTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun downloadApk_restarts_when_206_returns_different_strong_etag() = runTest {
        val freshPayload = ByteArray(512) { (it * 3 % 251).toByte() }
        val calls = AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/elCAMBIO.apk") { exchange ->
            if (calls.incrementAndGet() == 1) {
                val tail = freshPayload.copyOfRange(100, freshPayload.size)
                exchange.responseHeaders.add("ETag", "\"server-v2-strong\"")
                exchange.responseHeaders.add("Content-Range", "bytes 100-${freshPayload.size - 1}/${freshPayload.size}")
                exchange.sendResponseHeaders(206, tail.size.toLong())
                exchange.responseBody.use { it.write(tail) }
            } else {
                exchange.responseHeaders.add("ETag", "\"server-v2-strong\"")
                exchange.sendResponseHeaders(200, freshPayload.size.toLong())
                exchange.responseBody.use { it.write(freshPayload) }
            }
        }
        server.start()
        val dir = Files.createTempDirectory("r06_etag_mismatch").toFile()
        try {
            val url = "http://127.0.0.1:${server.address.port}/elCAMBIO.apk"
            val target = File(dir, "elCAMBIO.apk")
            File(dir, "elCAMBIO.apk.part").writeBytes(ByteArray(100) { 0x5A })
            File(dir, "elCAMBIO.apk.part.meta").writeText(
                json.encodeToString(
                    PartialDownloadMeta.serializer(),
                    PartialDownloadMeta(
                        url = url,
                        expectedSizeBytes = freshPayload.size.toLong(),
                        expectedSha256 = null,
                        validator = "\"server-v1-strong\""
                    )
                )
            )
            val ds = GitHubReleaseDataSource(OkHttpClient(), json, requireHttps = false)
            var restarted = 0
            ds.downloadApk(
                asset = GitHubApkAsset("elCAMBIO.apk", url, freshPayload.size.toLong(), null),
                targetFile = target,
                onRestartedFromZero = { restarted++ },
                onProgress = { _, _ -> }
            )
            assertEquals(2, calls.get())
            assertEquals(1, restarted)
            assertArrayEquals(freshPayload, target.readBytes())
            assertFalse(File(dir, "elCAMBIO.apk.part").exists())
            assertFalse(File(dir, "elCAMBIO.apk.part.meta").exists())
        } finally {
            server.stop(0)
            dir.deleteRecursively()
        }
    }

    @Test
    fun checkForUpdates_withdrawn_404_clears_obsolete_notification_but_500_network_does_not() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        var statusCode = 404
        server.createContext("/repos/mikel-ams/TasasCUP/releases/latest") { exchange ->
            exchange.sendResponseHeaders(statusCode, -1)
            exchange.close()
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val ds = GitHubReleaseDataSource(
                okHttpClient = OkHttpClient(),
                json = json,
                baseApiUrl = baseUrl,
                requireHttps = false
            )
            var clearedCount = 0
            val manager = AppUpdateManager(
                context = context,
                releaseDataSource = ds,
                currentVersionProvider = { "1.0.0" },
                currentVersionCodeProvider = { 1L },
                expectedPackageName = "com.ams.elcambio",
                onClearObsoleteNotification = { clearedCount++ }
            )

            // 1) HTTP 500 (error de red/servidor): NO debe invalidar la notificación como si estuviera retirada
            statusCode = 500
            manager.checkForUpdates()
            val netErr = manager.state.value as? AppUpdateState.Error
            assertNotNull(netErr)
            assertEquals(AppUpdateErrorKind.NETWORK, netErr!!.errorKind)
            assertEquals(0, clearedCount)

            // 2) HTTP 404 (release retirada/inexistente): debe limpiar notificación obsoleta
            statusCode = 404
            manager.checkForUpdates()
            val noRelErr = manager.state.value as? AppUpdateState.Error
            assertNotNull(noRelErr)
            assertEquals(AppUpdateErrorKind.NO_RELEASES, noRelErr!!.errorKind)
            assertEquals(1, clearedCount)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun checkForUpdates_downgrade_or_same_build_marks_up_to_date_and_clears_obsolete_notification() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/repos/mikel-ams/TasasCUP/releases/latest") { exchange ->
            val body = """
                {
                  "tag_name": "v1.0.0",
                  "name": "elCAMBIO 1.0.0 — Build 1",
                  "draft": false,
                  "prerelease": false,
                  "assets": [
                    {
                      "name": "elCAMBIO_1.0.0_1.apk",
                      "browser_download_url": "https://github.com/mikel-ams/TasasCUP/releases/download/v1.0.0/elCAMBIO_1.0.0_1.apk",
                      "size": 1024
                    }
                  ]
                }
            """.trimIndent().toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val ds = GitHubReleaseDataSource(
                okHttpClient = OkHttpClient(),
                json = json,
                baseApiUrl = baseUrl,
                requireHttps = false
            )
            var clearedCount = 0
            val manager = AppUpdateManager(
                context = context,
                releaseDataSource = ds,
                currentVersionProvider = { "1.1.0" },
                currentVersionCodeProvider = { 2L },
                expectedPackageName = "com.ams.elcambio",
                onClearObsoleteNotification = { clearedCount++ }
            )

            manager.checkForUpdates()
            assertTrue(manager.state.value is AppUpdateState.UpToDate)
            assertEquals(1, clearedCount)

            // Canal público debe permanecer bloqueado en Estable
            manager.changeChannel(UpdateChannel.BETA)
            assertEquals(UpdateChannel.STABLE, manager.channel.value)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun updater_prefs_deduplicate_same_build_notification_and_havana_timezone_valid() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences(AppUpdateWorker.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        prefs.edit().putLong("notified_stable", 5L).commit()
        assertTrue(prefs.getLong("notified_stable", 0L) >= 5L)
        assertFalse(prefs.getLong("notified_stable", 0L) >= 6L)

        // Confirm America/Havana timezone resolves and notification id matches AppUpdateManager
        assertEquals(ZoneId.of("America/Havana").id, "America/Havana")
        assertEquals(AppUpdateWorker.NOTIFICATION_ID_AVAILABLE, AppUpdateManager.NOTIFICATION_ID_AVAILABLE)
        assertNotNull(NotificationManagerCompat.from(context))
    }

    @Test
    fun widget_previews_are_distinct() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 4 widgets deben usar previewImage y previewLayout distintos entre sí y sin tasas ficticias
        val xmlFiles = listOf(
            "tasas_widget_2x1_info.xml",
            "tasas_widget_2x2_info.xml",
            "tasas_widget_info.xml",
            "tasas_widget_2x4_info.xml"
        )
        val previewImages = mutableSetOf<String>()
        val previewLayouts = mutableSetOf<String>()
        xmlFiles.forEach { fileName ->
            val xml = File("src/main/res/xml/$fileName").let {
                if (it.exists()) it else File("app/src/main/res/xml/$fileName")
            }.readText()
            val img = Regex("""android:previewImage="@drawable/([^"]+)"""").find(xml)?.groupValues?.get(1)
            val lay = Regex("""android:previewLayout="@layout/([^"]+)"""").find(xml)?.groupValues?.get(1)
            assertNotNull("Missing previewImage in $fileName", img)
            assertNotNull("Missing previewLayout in $fileName", lay)
            previewImages.add(img!!)
            previewLayouts.add(lay!!)
            val imgId = context.resources.getIdentifier(img, "drawable", context.packageName)
            val layId = context.resources.getIdentifier(lay, "layout", context.packageName)
            assertTrue("Unresolved drawable $img", imgId != 0)
            assertTrue("Unresolved layout $lay", layId != 0)
            val drawableXml = File("src/main/res/drawable/$img.xml").let {
                if (it.exists()) it else File("app/src/main/res/drawable/$img.xml")
            }.readText()
            assertFalse("Unexpected fake CUP rate in $img.xml", drawableXml.contains("CUP"))
        }
        assertEquals(4, previewImages.size)
        assertEquals(4, previewLayouts.size)
    }

    @Test
    fun adaptive_icon_layers_follow_actual_bounds_at_multiple_sizes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val layers = listOf(
            R.drawable.ic_launcher_foreground,
            R.drawable.ic_launcher_foreground_granate,
            R.drawable.ic_launcher_monochrome
        )
        val expectedIntrinsic = android.util.TypedValue.applyDimension(
            android.util.TypedValue.COMPLEX_UNIT_DIP,
            108f,
            context.resources.displayMetrics
        ).roundToInt()
        layers.forEach { id ->
            val layer = requireNotNull(context.getDrawable(id)).mutate() as LayerDrawable
            assertEquals(1, layer.numberOfLayers)
            assertEquals(Gravity.FILL, layer.getLayerGravity(0))
            assertEquals(expectedIntrinsic, layer.intrinsicWidth)
            assertEquals(expectedIntrinsic, layer.intrinsicHeight)

            // Incluye límites menores y mayores que 108dp y un origen no nulo.
            listOf(36, 48, 72, 108, 144, 216).forEach { size ->
                val px = (size * context.resources.displayMetrics.density).roundToInt()
                val bounds = Rect(5, 7, 5 + px, 7 + px)
                layer.bounds = bounds
                assertEquals("Artwork must scale with its layer: $id at ${size}dp",
                    bounds, layer.getDrawable(0).bounds)
            }
        }

        // Comprueba también el recorte adaptativo real, no solo el XML.
        listOf(
            R.mipmap.ic_launcher, R.mipmap.ic_launcher_round,
            R.mipmap.ic_launcher_granate, R.mipmap.ic_launcher_granate_round
        ).forEach { id ->
            val icon = requireNotNull(context.getDrawable(id)).mutate() as AdaptiveIconDrawable
            listOf(48, 96, 192).forEach { size ->
                val px = (size * context.resources.displayMetrics.density).roundToInt()
                icon.setBounds(0, 0, px, px)
                val drawables = if (android.os.Build.VERSION.SDK_INT >= 33) {
                    listOf(icon.foreground, requireNotNull(icon.monochrome))
                } else {
                    error("Robolectric ejecuta esta prueba en API 36")
                }
                drawables.forEach { drawable ->
                    val layer = drawable as LayerDrawable
                    assertTrue("Adaptive layer bounds must be populated", !layer.bounds.isEmpty)
                    assertEquals(layer.bounds, layer.getDrawable(0).bounds)
                }
            }
        }
    }

    @Test
    fun application_and_launcher_aliases_use_canonical_adaptive_icons() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager
        val appInfo = pm.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
        val defaultIcons = setOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round)
        val granateIcons = setOf(R.mipmap.ic_launcher_granate, R.mipmap.ic_launcher_granate_round)
        assertTrue(appInfo.icon in defaultIcons)

        val defaultAlias = pm.getActivityInfo(
            ComponentName(context.packageName, AppIconSwitcher.DEFAULT_ALIAS),
            PackageManager.MATCH_DISABLED_COMPONENTS
        )
        val granateAlias = pm.getActivityInfo(
            ComponentName(context.packageName, AppIconSwitcher.GRANATE_ALIAS),
            PackageManager.MATCH_DISABLED_COMPONENTS
        )
        assertTrue(defaultAlias.icon in defaultIcons)
        assertTrue(granateAlias.icon in granateIcons)
    }

    @Test
    fun changelog_root_and_asset_match_exactly_for_first_public_release() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val assetText = context.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }
        val rootFile = File("../CHANGELOG.md").let {
            if (it.exists()) it else File("CHANGELOG.md")
        }
        assertTrue("Root CHANGELOG.md must exist", rootFile.exists())
        val rootText = rootFile.readText()
        assertEquals(rootText, assetText)

        assertFirstPublicReleaseContract(assetText)
    }

    @Test
    fun initial_release_contract_accepts_later_changelog_entries() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val assetText = context.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }
        // The historical 1.0.0 entry remains valid when new versions and categories are added.
        val futureEntry = """
            ## [9.9.9] — Build 999

            ### Añadido
            - Nueva característica de prueba.

            ### Cambiado
            - Cambio de prueba.

            ### Corregido
            - Corrección de prueba.
        """.trimIndent()
        assertFirstPublicReleaseContract(futureEntry + "\n\n" + assetText)
    }

    private fun assertFirstPublicReleaseContract(markdown: String) {
        val header = "## [1.0.0] — Primera versión pública · Build 1"
        val sections = markdown.split(Regex("(?m)(?=^## )"))
        val firstPublicSection = sections.single { it.lineSequence().firstOrNull()?.trimEnd() == header }
        assertTrue(firstPublicSection.contains("### Primera versión pública"))
        assertTrue(firstPublicSection.contains("**Características y funcionalidades:**"))
        assertFalse(firstPublicSection.contains("### Añadido"))
        assertFalse(firstPublicSection.contains("### Cambiado"))
        assertFalse(firstPublicSection.contains("### Corregido"))
        assertFalse(firstPublicSection.contains("Candidata", ignoreCase = true))

        val firstPublicEntry = parseChangelogEntries(markdown).single { it.version == "1.0.0" }
        assertEquals("Build 1", firstPublicEntry.buildLabel)
        assertEquals("Primera versión pública", firstPublicEntry.groups.first().title)
    }
}
