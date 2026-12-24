package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.source.GitHubReleaseDataSource
import com.example.data.repository.ApkVerificationResult
import com.example.data.repository.ApkVerifier
import com.example.data.repository.AppUpdateManager
import com.example.domain.model.AppUpdateState
import com.example.domain.model.SemVer
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppUpdateAndSemVerTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun testOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    private val passThroughVerifier = object : ApkVerifier {
        override fun verify(
            apkFile: java.io.File,
            expectedPackageName: String,
            expectedSizeBytes: Long,
            expectedSha256: String?,
            installedVersionCode: Long,
            requireStrictlyNewerVersionCode: Boolean,
            expectedSigningCertSha256FromManifest: String?,
            expectedVersionCodeFromManifest: Long?,
            expectedVersionNameFromManifest: String?
        ): ApkVerificationResult = ApkVerificationResult.Valid(
            packageName = expectedPackageName,
            versionCode = expectedVersionCodeFromManifest ?: (installedVersionCode + 1L),
            signingCertSha256s = setOf("a".repeat(64))
        )
    }

    @Test
    fun cached_update_cannot_downgrade_semver_and_is_invalidated_on_withdrawal() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("app_update_preferences", Context.MODE_PRIVATE)
        val dir = java.io.File(context.cacheDir, "apk_updates").apply { mkdirs() }
        val file = java.io.File(dir, "cached.apk")
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/repos/mikel-ams/TasasCUP/releases/latest") { exchange ->
            exchange.sendResponseHeaders(404, -1)
            exchange.close()
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            fun seedCache(version: String) {
                file.writeText("fake signed APK")
                prefs.edit().clear()
                    .putString("cached_release_tag", "v$version")
                    .putString("cached_release_name", "elCAMBIO $version — Build 10")
                    .putString("cached_release_asset_name", "elCAMBIO_${version}_10.apk")
                    .putString("cached_release_asset_url", "$baseUrl/apk")
                    .putLong("cached_release_asset_size", file.length())
                    .putLong("cached_release_version_code", 10L)
                    .putString("cached_release_channel", "stable")
                    .putString("cached_release_apk_path", file.absolutePath)
                    .commit()
            }
            val source = GitHubReleaseDataSource(testOkHttpClient(), json, baseApiUrl = baseUrl, requireHttps = false)
            val manager = AppUpdateManager(context, source,
                currentVersionProvider = { "2.0.0" }, currentVersionCodeProvider = { 2L },
                apkVerifier = passThroughVerifier)
            seedCache("1.9.0")
            manager.restoreCachedUpdateIfValid()
            assertTrue(manager.state.value is AppUpdateState.Idle)
            assertFalse(file.exists())
            seedCache("2.1.0")
            manager.restoreCachedUpdateIfValid()
            assertTrue(manager.state.value is AppUpdateState.ReadyToInstall)
            assertNotNull(prefs.getString("cached_release_asset_sha256", null))
            manager.checkForUpdates()
            assertTrue(manager.state.value is AppUpdateState.Error)
            assertFalse(file.exists())
            assertFalse(prefs.contains("cached_release_tag"))
        } finally {
            server.stop(0)
            file.delete()
            prefs.edit().clear().commit()
        }
    }

    @Test
    fun `SemVer parses 2-part and 3-part tags and compares accurately`() {
        val v10 = SemVer.parse("1.0")
        val v100 = SemVer.parse("v1.0.0")
        val v101 = SemVer.parse("v1.0.1")
        val v120 = SemVer.parse("1.2.0")
        val v200 = SemVer.parse("V2.0.0")

        assertEquals(SemVer(1, 0, 0), v10)
        assertEquals(v10, v100)
        assertTrue(v101!! > v10!!)
        assertTrue(v120!! > v101)
        assertTrue(v200!! > v120)
        assertNull(SemVer.parse(""))
        assertNull(SemVer.parse("release-abc"))
    }

    @Test
    fun `parseReleaseJson selects release apk asset and filters unsafe or missing assets`() {
        val dataSource = GitHubReleaseDataSource(testOkHttpClient(), json)
        val validJson = """
            {
              "tag_name": "v1.1.0",
              "name": "TasasCUP v1.1.0",
              "body": "Mejoras de rendimiento",
              "html_url": "https://github.com/mikel-ams/TasasCUP/releases/tag/v1.1.0",
              "draft": false,
              "prerelease": false,
              "published_at": "2026-12-18T10:00:00Z",
              "assets": [
                {
                  "name": "SHA256SUMS.txt",
                  "browser_download_url": "https://github.com/mikel-ams/TasasCUP/releases/download/v1.1.0/SHA256SUMS.txt",
                  "size": 128,
                  "content_type": "text/plain"
                },
                {
                  "name": "TasasCUP-v1.1.0-release.apk",
                  "browser_download_url": "https://github.com/mikel-ams/TasasCUP/releases/download/v1.1.0/TasasCUP-v1.1.0-release.apk",
                  "size": 1024000,
                  "content_type": "application/vnd.android.package-archive"
                }
              ]
            }
        """.trimIndent()

        val parsed = dataSource.parseReleaseJson(validJson)
        assertEquals("v1.1.0", parsed.tagName)
        assertEquals(SemVer(1, 1, 0), parsed.version)
        assertEquals("TasasCUP-v1.1.0-release.apk", parsed.apkAsset?.name)
        assertEquals(1024000L, parsed.apkAsset?.sizeBytes)

        val noApkJson = """
            {
              "tag_name": "v1.1.0",
              "html_url": "javascript:alert(1)",
              "assets": [
                {
                  "name": "TasasCUP-v1.1.0-release.apk",
                  "browser_download_url": "file:///etc/passwd",
                  "size": 100
                }
              ]
            }
        """.trimIndent()
        val parsedNoApk = dataSource.parseReleaseJson(noApkJson)
        assertNull(parsedNoApk.apkAsset)
        assertTrue(parsedNoApk.htmlUrl.startsWith("https://github.com/mikel-ams/TasasCUP/releases"))
    }

    @Test
    fun `checkForUpdates and downloadUpdate handle newer release permission states and FileProvider intent`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val apkBytes = "FAKE_APK_BINARY_CONTENT".toByteArray()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            val port = server.address.port
            val baseUrl = "http://127.0.0.1:$port"
            val apkSha = com.example.data.repository.UpdateDigestUtils.sha256Hex(apkBytes)
            server.createContext("/repos/mikel-ams/TasasCUP/releases/latest") { exchange ->
                val payload = """
                    {
                      "tag_name": "v1.5.0",
                      "name": "TasasCUP v1.5.0",
                      "body": "Soporte de actualizaciones",
                      "html_url": "$baseUrl/releases/v1.5.0",
                      "draft": false,
                      "prerelease": false,
                      "assets": [
                        {
                          "name": "TasasCUP-v1.5.0-release.apk",
                          "browser_download_url": "$baseUrl/download/TasasCUP-v1.5.0-release.apk",
                          "size": ${apkBytes.size},
                          "content_type": "application/vnd.android.package-archive"
                        },
                        {
                          "name": "update-manifest.json",
                          "browser_download_url": "$baseUrl/download/update-manifest.json",
                          "size": 320,
                          "content_type": "application/json"
                        }
                      ]
                    }
                """.trimIndent().toByteArray()
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { it.write(payload) }
            }
            server.createContext("/download/update-manifest.json") { exchange ->
                val manifest = """
                    {
                      "schemaVersion": 1,
                      "applicationId": "com.ams.elcambio",
                      "channel": "stable",
                      "versionName": "1.5.0",
                      "versionCode": 5,
                      "signingCertificateSha256": "${"a".repeat(64)}",
                      "apk": {
                        "name": "TasasCUP-v1.5.0-release.apk",
                        "url": "$baseUrl/download/TasasCUP-v1.5.0-release.apk",
                        "sizeBytes": ${apkBytes.size},
                        "sha256": "$apkSha"
                      }
                    }
                """.trimIndent().toByteArray()
                exchange.sendResponseHeaders(200, manifest.size.toLong())
                exchange.responseBody.use { it.write(manifest) }
            }
            server.createContext("/download/TasasCUP-v1.5.0-release.apk") { exchange ->
                exchange.sendResponseHeaders(200, apkBytes.size.toLong())
                exchange.responseBody.use { it.write(apkBytes) }
            }
            server.start()

            val dataSource = GitHubReleaseDataSource(
                okHttpClient = testOkHttpClient(),
                json = json,
                baseApiUrl = baseUrl,
                requireHttps = false
            )

            // 1) Ya actualizado si la versión local >= remota
            val upToDateManager = AppUpdateManager(
                context = context,
                releaseDataSource = dataSource,
                currentVersionProvider = { "1.5.0" },
                currentVersionCodeProvider = { 5L },
                expectedPackageName = "com.ams.elcambio",
                installPermissionChecker = { true },
                apkVerifier = passThroughVerifier
            )
            upToDateManager.checkForUpdates()
            assertTrue(upToDateManager.state.value is AppUpdateState.UpToDate)

            // 2) Permiso concedido: descarga APK y solicita auto-instalación
            var permissionGranted = true
            val updateManager = AppUpdateManager(
                context = context,
                releaseDataSource = dataSource,
                currentVersionProvider = { "1.0" },
                currentVersionCodeProvider = { 1L },
                expectedPackageName = "com.ams.elcambio",
                installPermissionChecker = { permissionGranted },
                apkVerifier = passThroughVerifier
            )
            val autoInstallDeferred = async { updateManager.autoInstallRequests.first() }
            updateManager.checkForUpdates()
            assertTrue(updateManager.state.value is AppUpdateState.UpdateAvailable)

            updateManager.downloadUpdate()
            val ready = updateManager.state.value as AppUpdateState.ReadyToInstall
            assertTrue(ready.canInstallPackages)
            assertTrue(ready.apkFile.exists())
            assertEquals(apkBytes.size.toLong(), ready.apkFile.length())
            assertEquals(ready.apkFile.absolutePath, autoInstallDeferred.await().absolutePath)

            val installIntent = updateManager.buildInstallIntent(ready.apkFile)
            assertEquals(Intent.ACTION_VIEW, installIntent.action)
            assertEquals("application/vnd.android.package-archive", installIntent.type)
            assertTrue((installIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
            assertNotNull(installIntent.data)
            assertTrue(installIntent.data.toString().contains(".fileprovider/apk_updates/"))

            // 3) Permiso denegado al inicio y luego concedido al regresar a la app
            ready.apkFile.delete()
            permissionGranted = false
            val gatedManager = AppUpdateManager(
                context = context,
                releaseDataSource = dataSource,
                currentVersionProvider = { "1.0" },
                currentVersionCodeProvider = { 1L },
                expectedPackageName = "com.ams.elcambio",
                installPermissionChecker = { permissionGranted },
                apkVerifier = passThroughVerifier
            )
            gatedManager.checkForUpdates()
            gatedManager.downloadUpdate()
            val gatedReady = gatedManager.state.value as AppUpdateState.ReadyToInstall
            assertFalse(gatedReady.canInstallPackages)

            permissionGranted = true
            gatedManager.refreshInstallPermission()
            val refreshedReady = gatedManager.state.value as AppUpdateState.ReadyToInstall
            assertTrue(refreshedReady.canInstallPackages)
            gatedReady.apkFile.delete()
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `checkForUpdates surfaces error on HTTP failure and propagates CancellationException`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            val port = server.address.port
            val baseUrl = "http://127.0.0.1:$port"
            server.createContext("/repos/mikel-ams/TasasCUP/releases/latest") { exchange ->
                exchange.sendResponseHeaders(500, -1)
            }
            server.start()

            val dataSource = GitHubReleaseDataSource(
                okHttpClient = testOkHttpClient(),
                json = json,
                baseApiUrl = baseUrl,
                requireHttps = false
            )
            val manager = AppUpdateManager(
                context = context,
                releaseDataSource = dataSource,
                currentVersionProvider = { "1.0" },
                installPermissionChecker = { true },
                apkVerifier = passThroughVerifier
            )
            manager.checkForUpdates()
            assertTrue(manager.state.value is AppUpdateState.Error)

            var cancelled = false
            val cancellingManager = AppUpdateManager(
                context = context,
                releaseDataSource = dataSource,
                currentVersionProvider = { throw CancellationException("cancelled") },
                installPermissionChecker = { true },
                apkVerifier = passThroughVerifier
            )
            // HTTP 500 throws before currentVersionProvider, so use valid JSON server for cancellation test
            server.removeContext("/repos/mikel-ams/TasasCUP/releases/latest")
            server.createContext("/repos/mikel-ams/TasasCUP/releases/latest") { exchange ->
                val payload = """
                    {
                      "tag_name": "v2.0.0",
                      "assets": [
                        {
                          "name": "elCAMBIO-v2.0.0-release.apk",
                          "browser_download_url": "$baseUrl/download/elCAMBIO-v2.0.0-release.apk",
                          "size": 100
                        },
                        {
                          "name": "update-manifest.json",
                          "browser_download_url": "$baseUrl/download/update-manifest-v2.json",
                          "size": 320
                        }
                      ]
                    }
                """.trimIndent().toByteArray()
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { it.write(payload) }
            }
            server.createContext("/download/update-manifest-v2.json") { exchange ->
                val manifest = """
                    {
                      "schemaVersion": 1,
                      "applicationId": "com.ams.elcambio",
                      "channel": "stable",
                      "versionName": "2.0.0",
                      "versionCode": 9,
                      "signingCertificateSha256": "${"a".repeat(64)}",
                      "apk": {
                        "name": "elCAMBIO-v2.0.0-release.apk",
                        "url": "$baseUrl/download/elCAMBIO-v2.0.0-release.apk",
                        "sizeBytes": 100,
                        "sha256": "${"b".repeat(64)}"
                      }
                    }
                """.trimIndent().toByteArray()
                exchange.sendResponseHeaders(200, manifest.size.toLong())
                exchange.responseBody.use { it.write(manifest) }
            }
            try {
                cancellingManager.checkForUpdates()
            } catch (_: CancellationException) {
                cancelled = true
            }
            assertTrue(cancelled)
            assertEquals(AppUpdateState.Idle, cancellingManager.state.value)
        } finally {
            server.stop(0)
        }
    }
}
