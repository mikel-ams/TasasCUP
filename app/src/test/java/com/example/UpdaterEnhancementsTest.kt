package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.source.GitHubReleaseDataSource
import com.example.data.remote.source.PartialDownloadMeta
import com.example.domain.model.GitHubApkAsset
import com.example.domain.model.GitHubReleaseInfo
import com.example.domain.model.SemVer
import com.example.ui.components.ChangelogCategoryKind
import com.example.ui.components.MarkdownBlock
import com.example.ui.components.MarkdownInline
import com.example.ui.components.classifyChangelogCategory
import com.example.ui.components.extractChangelogSection
import com.example.ui.components.isSafeMarkdownHttpsUrl
import com.example.ui.components.parseChangelogEntries
import com.example.ui.components.parseMarkdownBlocks
import com.example.worker.AppUpdateWorker
import com.example.worker.AppUpdatedReceiver
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UpdaterEnhancementsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun daytime_window_checks_only_08_to_22_inclusive() {
        assertFalse(AppUpdateWorker.isWithinDaytimeWindow(0))
        assertFalse(AppUpdateWorker.isWithinDaytimeWindow(7))
        assertTrue(AppUpdateWorker.isWithinDaytimeWindow(8))
        assertTrue(AppUpdateWorker.isWithinDaytimeWindow(12))
        assertTrue(AppUpdateWorker.isWithinDaytimeWindow(22))
        assertFalse(AppUpdateWorker.isWithinDaytimeWindow(23))
    }

    @Test
    fun downloadApk_resumes_safely_on_206_with_matching_etag_and_content_range() = runTest {
        val fullPayload = ByteArray(1024) { (it % 251).toByte() }
        val split = 400
        val etag = "\"abc123-strong\""
        var receivedRange: String? = null
        var receivedIfRange: String? = null

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/elCAMBIO.apk") { exchange ->
            receivedRange = exchange.requestHeaders.getFirst("Range")
            receivedIfRange = exchange.requestHeaders.getFirst("If-Range")
            val slice = fullPayload.copyOfRange(split, fullPayload.size)
            exchange.responseHeaders.add("ETag", etag)
            exchange.responseHeaders.add("Content-Range", "bytes $split-${fullPayload.size - 1}/${fullPayload.size}")
            exchange.sendResponseHeaders(206, slice.size.toLong())
            exchange.responseBody.use { it.write(slice) }
        }
        server.start()
        try {
            val port = server.address.port
            val tempDir = Files.createTempDirectory("resume_206").toFile()
            val target = File(tempDir, "elCAMBIO.apk")
            val part = File(tempDir, "elCAMBIO.apk.part")
            val meta = File(tempDir, "elCAMBIO.apk.part.meta")
            val url = "http://127.0.0.1:$port/elCAMBIO.apk"
            part.writeBytes(fullPayload.copyOfRange(0, split))
            meta.writeText(
                json.encodeToString(
                    PartialDownloadMeta.serializer(),
                    PartialDownloadMeta(
                        url = url,
                        expectedSizeBytes = fullPayload.size.toLong(),
                        expectedSha256 = null,
                        validator = etag
                    )
                )
            )

            val ds = GitHubReleaseDataSource(
                okHttpClient = OkHttpClient(),
                json = json,
                baseApiUrl = "http://127.0.0.1:$port",
                requireHttps = false
            )
            var restarted = false
            ds.downloadApk(
                asset = GitHubApkAsset("elCAMBIO.apk", url, fullPayload.size.toLong(), null),
                targetFile = target,
                onRestartedFromZero = { restarted = true },
                onProgress = { _, _ -> }
            )

            assertEquals("bytes=$split-", receivedRange)
            assertEquals(etag, receivedIfRange)
            assertFalse(restarted)
            assertArrayEquals(fullPayload, target.readBytes())
            assertFalse(part.exists())
            assertFalse(meta.exists())
            tempDir.deleteRecursively()
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun downloadApk_restarts_from_zero_and_notifies_on_200_fallback() = runTest {
        val fullPayload = ByteArray(600) { (it % 199).toByte() }
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/elCAMBIO.apk") { exchange ->
            exchange.responseHeaders.add("ETag", "\"new-version\"")
            exchange.sendResponseHeaders(200, fullPayload.size.toLong())
            exchange.responseBody.use { it.write(fullPayload) }
        }
        server.start()
        try {
            val port = server.address.port
            val tempDir = Files.createTempDirectory("resume_200").toFile()
            val target = File(tempDir, "elCAMBIO.apk")
            val part = File(tempDir, "elCAMBIO.apk.part")
            val meta = File(tempDir, "elCAMBIO.apk.part.meta")
            val url = "http://127.0.0.1:$port/elCAMBIO.apk"
            part.writeBytes(ByteArray(120) { 0x7F })
            meta.writeText(
                json.encodeToString(
                    PartialDownloadMeta.serializer(),
                    PartialDownloadMeta(
                        url = url,
                        expectedSizeBytes = fullPayload.size.toLong(),
                        expectedSha256 = null,
                        validator = "\"old-version\""
                    )
                )
            )

            val ds = GitHubReleaseDataSource(
                okHttpClient = OkHttpClient(),
                json = json,
                baseApiUrl = "http://127.0.0.1:$port",
                requireHttps = false
            )
            var restartedCount = 0
            ds.downloadApk(
                asset = GitHubApkAsset("elCAMBIO.apk", url, fullPayload.size.toLong(), null),
                targetFile = target,
                onRestartedFromZero = { restartedCount++ },
                onProgress = { _, _ -> }
            )

            assertEquals(1, restartedCount)
            assertArrayEquals(fullPayload, target.readBytes())
            assertFalse(part.exists())
            assertFalse(meta.exists())
            tempDir.deleteRecursively()
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun downloadApk_restarts_once_and_notifies_on_416() = runTest {
        val fullPayload = ByteArray(512) { (it % 127).toByte() }
        val calls = AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/elCAMBIO.apk") { exchange ->
            val attempt = calls.incrementAndGet()
            if (attempt == 1) {
                exchange.sendResponseHeaders(416, -1)
                exchange.close()
            } else {
                exchange.responseHeaders.add("ETag", "\"fresh\"")
                exchange.sendResponseHeaders(200, fullPayload.size.toLong())
                exchange.responseBody.use { it.write(fullPayload) }
            }
        }
        server.start()
        try {
            val port = server.address.port
            val tempDir = Files.createTempDirectory("resume_416").toFile()
            val target = File(tempDir, "elCAMBIO.apk")
            val part = File(tempDir, "elCAMBIO.apk.part")
            val meta = File(tempDir, "elCAMBIO.apk.part.meta")
            val url = "http://127.0.0.1:$port/elCAMBIO.apk"
            part.writeBytes(ByteArray(200) { 0x11 })
            meta.writeText(
                json.encodeToString(
                    PartialDownloadMeta.serializer(),
                    PartialDownloadMeta(
                        url = url,
                        expectedSizeBytes = fullPayload.size.toLong(),
                        expectedSha256 = null,
                        validator = "\"stale\""
                    )
                )
            )

            val ds = GitHubReleaseDataSource(
                okHttpClient = OkHttpClient(),
                json = json,
                baseApiUrl = "http://127.0.0.1:$port",
                requireHttps = false
            )
            var restartedCount = 0
            ds.downloadApk(
                asset = GitHubApkAsset("elCAMBIO.apk", url, fullPayload.size.toLong(), null),
                targetFile = target,
                onRestartedFromZero = { restartedCount++ },
                onProgress = { _, _ -> }
            )

            assertEquals(2, calls.get())
            assertEquals(1, restartedCount)
            assertArrayEquals(fullPayload, target.readBytes())
            tempDir.deleteRecursively()
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun downloadApk_restarts_when_206_has_no_matching_strong_etag() = runTest {
        val payload = ByteArray(512) { (it % 127).toByte() }
        val calls = AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/apk") { exchange ->
            if (calls.incrementAndGet() == 1) {
                val tail = payload.copyOfRange(128, payload.size)
                exchange.responseHeaders.add("Content-Range", "bytes 128-511/512")
                // No ETag: even a syntactically valid range must not be appended.
                exchange.sendResponseHeaders(206, tail.size.toLong())
                exchange.responseBody.use { it.write(tail) }
            } else {
                exchange.responseHeaders.add("ETag", "\"fresh\"")
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { it.write(payload) }
            }
        }
        val dir = Files.createTempDirectory("resume_missing_validator").toFile()
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/apk"
            val target = File(dir, "elCAMBIO.apk")
            File(dir, "elCAMBIO.apk.part").writeBytes(ByteArray(128))
            File(dir, "elCAMBIO.apk.part.meta").writeText(json.encodeToString(
                PartialDownloadMeta.serializer(), PartialDownloadMeta(url, 512L, null, "\"stale\"")
            ))
            val ds = GitHubReleaseDataSource(OkHttpClient(), json, requireHttps = false)
            var restarts = 0
            ds.downloadApk(GitHubApkAsset("elCAMBIO.apk", url, 512L), target,
                onRestartedFromZero = { restarts++ }, onProgress = { _, _ -> })
            assertEquals(2, calls.get())
            assertEquals(1, restarts)
            assertArrayEquals(payload, target.readBytes())
        } finally {
            server.stop(0)
            dir.deleteRecursively()
        }
    }

    @Test
    fun downloadApk_incomplete_chunked_response_is_never_promoted_and_can_resume() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/apk") { exchange ->
            exchange.responseHeaders.add("ETag", "\"strong\"")
            // Chunked transfer ends cleanly but is shorter than the release asset.
            exchange.sendResponseHeaders(200, 0)
            exchange.responseBody.use { it.write(ByteArray(128)) }
        }
        val dir = Files.createTempDirectory("resume_short").toFile()
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/apk"
            val target = File(dir, "elCAMBIO.apk")
            val asset = GitHubApkAsset("elCAMBIO.apk", url, 512L)
            val ds = GitHubReleaseDataSource(OkHttpClient(), json, requireHttps = false)
            try {
                ds.downloadApk(asset, target) { _, _ -> }
                org.junit.Assert.fail("Expected incomplete response error")
            } catch (e: com.example.data.remote.source.AppUpdateException) {
                assertEquals(com.example.domain.model.AppUpdateErrorKind.NETWORK, e.kind)
            }
            assertFalse(target.exists())
            assertEquals(128L, ds.partialDownloadBytes(asset, target))
        } finally {
            server.stop(0)
            dir.deleteRecursively()
        }
    }

    @Test
    fun package_replaced_marks_whats_new_and_cleans_only_obsolete_cached_apk() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences(AppUpdateWorker.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val updatesDir = File(ctx.cacheDir, "apk_updates").apply { mkdirs() }
        val oldApk = File(updatesDir, "old.apk").apply { writeText("old") }
        prefs.edit().putLong("cached_release_version_code", 2L).commit()

        AppUpdatedReceiver.handlePackageReplaced(
            context = ctx,
            installedVersionCode = 2,
            installedVersionName = "1.1.0",
            rescheduleWorker = false
        )

        assertEquals(2, prefs.getInt(AppUpdatedReceiver.KEY_PENDING_WHATS_NEW_BUILD, 0))
        assertEquals("1.1.0", prefs.getString(AppUpdatedReceiver.KEY_PENDING_WHATS_NEW_VERSION, null))
        assertFalse(oldApk.exists())

        val futureApk = File(updatesDir, "future.apk").apply { writeText("future") }
        prefs.edit().putLong("cached_release_version_code", 5L).commit()
        AppUpdatedReceiver.handlePackageReplaced(
            context = ctx,
            installedVersionCode = 3,
            installedVersionName = "1.2.0",
            rescheduleWorker = false
        )
        assertTrue(futureApk.exists())
        futureApk.delete()
    }

    @Test
    fun markdown_parser_handles_headings_lists_styles_and_blocks_unsafe_links() {
        val sample = """
            ## [1.2.0] — Build 3
            ### Añadido
            - Descarga **reanudable** con `Range` y *progreso*.
            1. Ver [notas](https://github.com/mikel-ams/TasasCUP/releases)
            2. Bloqueado [malo](javascript:alert(1)) y [http](http://example.com)
            > Aviso importante
            ---
        """.trimIndent()

        val blocks = parseMarkdownBlocks(sample)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals(2, (blocks[0] as MarkdownBlock.Heading).level)
        assertTrue(blocks[1] is MarkdownBlock.Heading)
        assertEquals(3, (blocks[1] as MarkdownBlock.Heading).level)
        val bullet = blocks[2] as MarkdownBlock.Bullet
        assertTrue(bullet.inlines.any { it is MarkdownInline.Bold && it.text == "reanudable" })
        assertTrue(bullet.inlines.any { it is MarkdownInline.Code && it.text == "Range" })
        assertTrue(bullet.inlines.any { it is MarkdownInline.Italic && it.text == "progreso" })

        val safeItem = blocks[3] as MarkdownBlock.Numbered
        assertTrue(safeItem.inlines.any { it is MarkdownInline.Link && it.url == "https://github.com/mikel-ams/TasasCUP/releases" })

        val unsafeItem = blocks[4] as MarkdownBlock.Numbered
        assertFalse(unsafeItem.inlines.any { it is MarkdownInline.Link })

        assertTrue(blocks[5] is MarkdownBlock.Quote)
        assertTrue(blocks[6] is MarkdownBlock.Divider)
        assertFalse(isSafeMarkdownHttpsUrl("http://example.com"))
        assertFalse(isSafeMarkdownHttpsUrl("https://user:pass@example.com"))
        assertTrue(isSafeMarkdownHttpsUrl("https://github.com/mikel-ams/TasasCUP"))
    }

    @Test
    fun extractChangelogSection_selects_matching_version_or_latest() {
        val raw = """
            # Registro de cambios

            ## [1.2.0] — Build 3
            - Nuevo 1.2.0

            ## [1.1.0] — Build 2
            - Anterior 1.1.0
        """.trimIndent()

        val exact = extractChangelogSection(raw, versionName = "1.1.0", latestOnly = true)
        assertTrue(exact.contains("Anterior 1.1.0"))
        assertFalse(exact.contains("Nuevo 1.2.0"))

        val latest = extractChangelogSection(raw, versionName = "9.9.9", latestOnly = true)
        assertTrue(latest.contains("Nuevo 1.2.0"))
        assertFalse(latest.contains("Anterior 1.1.0"))
    }

    @Test
    fun parseChangelogEntries_parses_versions_dates_builds_and_categories() {
        val raw = """
            # Registro de cambios

            ## [1.2.0] — 2026-12-22 · Build 5

            ### Nuevo
            - **Inicio.** Mejor contraste en tarjetas.

            ### Cambiado
            - Actualización más rápida.

            ### Corregido
            - Corrección de alineación.

            ## [1.0.0] — Candidata · Build 1

            ### Añadido
            - Primera versión pública.

            ## v0.9.0 (13/12/2026)
            - Nota suelta sin categoría.
        """.trimIndent()

        val entries = parseChangelogEntries(raw)
        assertEquals(3, entries.size)

        val newest = entries[0]
        assertEquals("1.2.0", newest.version)
        assertEquals("22/12/2026", newest.dateLabel)
        assertEquals("Build 5", newest.buildLabel)
        assertEquals(3, newest.groups.size)
        assertEquals(ChangelogCategoryKind.ADDED, newest.groups[0].kind)
        assertEquals("Nuevo", newest.groups[0].title)
        assertEquals(ChangelogCategoryKind.CHANGED, newest.groups[1].kind)
        assertEquals(ChangelogCategoryKind.FIXED, newest.groups[2].kind)

        val candidate = entries[1]
        assertEquals("1.0.0", candidate.version)
        assertEquals(null, candidate.dateLabel)
        assertEquals("Build 1", candidate.buildLabel)
        assertEquals(ChangelogCategoryKind.ADDED, candidate.groups[0].kind)

        val older = entries[2]
        assertEquals("0.9.0", older.version)
        assertEquals("13/12/2026", older.dateLabel)
        assertEquals(null, older.buildLabel)
        assertEquals(1, older.groups.size)
        assertEquals(null, older.groups[0].title)
        assertEquals(ChangelogCategoryKind.GENERAL, older.groups[0].kind)
    }

    @Test
    fun parseChangelogEntries_returns_empty_for_headerless_text_and_classifies_categories() {
        assertTrue(parseChangelogEntries("Solo texto sin encabezados de versión.").isEmpty())
        assertEquals(ChangelogCategoryKind.ADDED, classifyChangelogCategory("Novedades"))
        assertEquals(ChangelogCategoryKind.CHANGED, classifyChangelogCategory("Mejorado"))
        assertEquals(ChangelogCategoryKind.FIXED, classifyChangelogCategory("Fixed"))
        assertEquals(ChangelogCategoryKind.REMOVED, classifyChangelogCategory("Eliminado"))
        assertEquals(ChangelogCategoryKind.REMOVED, classifyChangelogCategory("Seguridad"))
        assertEquals(ChangelogCategoryKind.GENERAL, classifyChangelogCategory("Notas"))
    }
}
