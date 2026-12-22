package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.source.AppUpdateException
import com.example.data.remote.source.GitHubReleaseDataSource
import com.example.data.repository.AndroidApkVerifier
import com.example.data.repository.ApkVerificationResult
import com.example.data.repository.ApkVerifier
import com.example.data.repository.AppUpdateManager
import com.example.data.repository.UpdateDigestUtils
import com.example.domain.model.AppUpdateErrorKind
import com.example.domain.model.AppUpdateState
import com.example.domain.model.UpdateChannel
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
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
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppUpdateSecurityTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun testClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    @Test
    fun `rejects non-HTTPS download URLs and untrusted hosts under default strict policy`() = runTest {
        val dataSource = GitHubReleaseDataSource(testClient(), json)
        val httpRelease = """
            {
              "tag_name": "v2.0.0",
              "name": "elCAMBIO v2.0.0",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "elCAMBIO-v2.0.0-release.apk",
                  "browser_download_url": "http://github.com/mikel-ams/TasasCUP/releases/download/v2.0.0/elCAMBIO-v2.0.0-release.apk",
                  "size": 100
                }
              ]
            }
        """.trimIndent()
        assertEquals(null, dataSource.parseReleaseJson(httpRelease).apkAsset)

        val evilHostRelease = """
            {
              "tag_name": "v2.0.0",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "elCAMBIO-v2.0.0-release.apk",
                  "browser_download_url": "https://evil.example.com/elCAMBIO-v2.0.0-release.apk",
                  "size": 100
                }
              ]
            }
        """.trimIndent()
        assertEquals(null, dataSource.parseReleaseJson(evilHostRelease).apkAsset)
    }

    @Test
    fun `returns NO_RELEASES error on HTTP 404 and filters prerelease for stable channel`() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            val port = server.address.port
            val baseUrl = "http://127.0.0.1:$port"
            var mode = "404"
            server.createContext("/repos/mikel-ams/TasasCUP/releases/latest") { exchange ->
                when (mode) {
                    "404" -> exchange.sendResponseHeaders(404, -1)
                    "prerelease" -> {
                        val body = """
                            {
                              "tag_name": "v2.0.0-beta.1",
                              "draft": false,
                              "prerelease": true,
                              "assets": []
                            }
                        """.trimIndent().toByteArray()
                        exchange.sendResponseHeaders(200, body.size.toLong())
                        exchange.responseBody.use { it.write(body) }
                    }
                }
            }
            server.start()

            val dataSource = GitHubReleaseDataSource(
                okHttpClient = testClient(),
                json = json,
                baseApiUrl = baseUrl,
                requireHttps = false
            )

            try {
                dataSource.fetchLatestRelease(expectedChannel = UpdateChannel.STABLE)
                fail("Expected AppUpdateException(NO_RELEASES)")
            } catch (e: AppUpdateException) {
                assertEquals(AppUpdateErrorKind.NO_RELEASES, e.kind)
            }

            mode = "prerelease"
            try {
                dataSource.fetchLatestRelease(expectedChannel = UpdateChannel.STABLE)
                fail("Expected AppUpdateException(NO_RELEASES) for prerelease on stable channel")
            } catch (e: AppUpdateException) {
                assertEquals(AppUpdateErrorKind.NO_RELEASES, e.kind)
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `rejects redirects pointing to disallowed host`() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            val port = server.address.port
            val baseUrl = "http://127.0.0.1:$port"
            server.createContext("/repos/mikel-ams/TasasCUP/releases/latest") { exchange ->
                exchange.responseHeaders.add("Location", "https://malicious.invalid/release.json")
                exchange.sendResponseHeaders(302, -1)
            }
            server.start()

            val dataSource = GitHubReleaseDataSource(
                okHttpClient = testClient(),
                json = json,
                baseApiUrl = baseUrl,
                requireHttps = false
            )
            try {
                dataSource.fetchLatestRelease()
                fail("Expected redirect rejection")
            } catch (e: AppUpdateException) {
                assertEquals(AppUpdateErrorKind.COMPATIBILITY, e.kind)
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `AndroidApkVerifier rejects missing empty size-mismatch SHA-mismatch and corrupt APK`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val verifier = AndroidApkVerifier(context) { setOf("a".repeat(64)) }

        val missing = File(context.cacheDir, "does_not_exist.apk")
        val missingResult = verifier.verify(missing, "com.ams.elcambio", 10L, null, 1L, true, null)
        assertTrue(missingResult is ApkVerificationResult.Invalid)
        assertEquals(AppUpdateErrorKind.INTEGRITY, (missingResult as ApkVerificationResult.Invalid).kind)

        val tempFile = File(context.cacheDir, "corrupt_test.apk").apply {
            writeBytes("NOT_A_REAL_APK".toByteArray())
        }
        try {
            val sizeMismatch = verifier.verify(tempFile, "com.ams.elcambio", 999L, null, 1L, true, null)
            assertTrue(sizeMismatch is ApkVerificationResult.Invalid)
            assertEquals(AppUpdateErrorKind.INTEGRITY, (sizeMismatch as ApkVerificationResult.Invalid).kind)

            val shaMismatch = verifier.verify(
                tempFile,
                "com.ams.elcambio",
                tempFile.length(),
                "0".repeat(64),
                1L,
                true,
                null
            )
            assertTrue(shaMismatch is ApkVerificationResult.Invalid)
            assertEquals(AppUpdateErrorKind.INTEGRITY, (shaMismatch as ApkVerificationResult.Invalid).kind)

            val validSha = UpdateDigestUtils.sha256Hex(tempFile)
            val corruptApk = verifier.verify(
                tempFile,
                "com.ams.elcambio",
                tempFile.length(),
                validSha,
                1L,
                true,
                null
            )
            assertTrue(corruptApk is ApkVerificationResult.Invalid)
            assertEquals(AppUpdateErrorKind.INVALID_APK, (corruptApk as ApkVerificationResult.Invalid).kind)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun `AppUpdateManager parses update-manifest rejects wrong packageId and cleans invalid APK files`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val apkBytes = "MOCK_PAYLOAD_BYTES".toByteArray()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            val port = server.address.port
            val baseUrl = "http://127.0.0.1:$port"
            var manifestAppId = "com.evil.other"
            server.createContext("/repos/mikel-ams/TasasCUP/releases/latest") { exchange ->
                val payload = """
                    {
                      "tag_name": "v1.2.0",
                      "name": "elCAMBIO v1.2.0",
                      "draft": false,
                      "prerelease": false,
                      "assets": [
                        {
                          "name": "elCAMBIO-v1.2.0-release.apk",
                          "browser_download_url": "$baseUrl/download/elCAMBIO-v1.2.0-release.apk",
                          "size": ${apkBytes.size},
                          "content_type": "application/vnd.android.package-archive"
                        },
                        {
                          "name": "update-manifest.json",
                          "browser_download_url": "$baseUrl/download/update-manifest.json",
                          "size": 256,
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
                      "applicationId": "$manifestAppId",
                      "channel": "stable",
                      "versionName": "1.2.0",
                      "versionCode": 5,
                      "signingCertificateSha256": "${"a".repeat(64)}",
                      "apk": {
                        "name": "elCAMBIO-v1.2.0-release.apk",
                        "url": "$baseUrl/download/elCAMBIO-v1.2.0-release.apk",
                        "sizeBytes": ${apkBytes.size},
                        "sha256": "${UpdateDigestUtils.sha256Hex(apkBytes)}"
                      }
                    }
                """.trimIndent().toByteArray()
                exchange.sendResponseHeaders(200, manifest.size.toLong())
                exchange.responseBody.use { it.write(manifest) }
            }
            server.createContext("/download/elCAMBIO-v1.2.0-release.apk") { exchange ->
                exchange.sendResponseHeaders(200, apkBytes.size.toLong())
                exchange.responseBody.use { it.write(apkBytes) }
            }
            server.start()

            val dataSource = GitHubReleaseDataSource(
                okHttpClient = testClient(),
                json = json,
                baseApiUrl = baseUrl,
                requireHttps = false
            )

            // 1) applicationId distinto en manifest debe rechazarse como COMPATIBILITY
            val mismatchManager = AppUpdateManager(
                context = context,
                releaseDataSource = dataSource,
                currentVersionProvider = { "1.0.0" },
                currentVersionCodeProvider = { 1L },
                expectedPackageName = "com.ams.elcambio",
                installPermissionChecker = { true }
            )
            mismatchManager.checkForUpdates()
            val errState = mismatchManager.state.value as? AppUpdateState.Error
            assertNotNull(errState)
            assertEquals(AppUpdateErrorKind.COMPATIBILITY, errState!!.errorKind)

            // 2) applicationId válido + versión mayor, pero firma inválida -> borra APK y no deja .part
            manifestAppId = "com.ams.elcambio"
            val rejectingVerifier = object : ApkVerifier {
                override fun verify(
                    apkFile: File,
                    expectedPackageName: String,
                    expectedSizeBytes: Long,
                    expectedSha256: String?,
                    installedVersionCode: Long,
                    requireStrictlyNewerVersionCode: Boolean,
                    expectedSigningCertSha256FromManifest: String?,
                    expectedVersionCodeFromManifest: Long?,
                    expectedVersionNameFromManifest: String?
                ): ApkVerificationResult = ApkVerificationResult.Invalid(
                    AppUpdateErrorKind.SIGNATURE,
                    "Signature mismatch"
                )
            }
            val sigFailManager = AppUpdateManager(
                context = context,
                releaseDataSource = dataSource,
                currentVersionProvider = { "1.0.0" },
                currentVersionCodeProvider = { 1L },
                expectedPackageName = "com.ams.elcambio",
                apkVerifier = rejectingVerifier,
                installPermissionChecker = { true }
            )
            sigFailManager.checkForUpdates()
            assertTrue(sigFailManager.state.value is AppUpdateState.UpdateAvailable)
            sigFailManager.downloadUpdate()
            val sigError = sigFailManager.state.value as? AppUpdateState.Error
            assertNotNull(sigError)
            assertEquals(AppUpdateErrorKind.SIGNATURE, sigError!!.errorKind)
            val updatesDir = File(context.cacheDir, "apk_updates")
            assertFalse(File(updatesDir, "elCAMBIO-v1.2.0-release.apk").exists())
            assertFalse(File(updatesDir, "elCAMBIO-v1.2.0-release.apk.part").exists())
        } finally {
            server.stop(0)
        }
    }
}
