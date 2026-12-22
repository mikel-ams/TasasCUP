package com.example

import com.example.data.remote.parser.CubaDivisasParser
import com.example.data.remote.source.AppUpdateException
import com.example.data.remote.source.GitHubReleaseDataSource
import com.example.domain.model.AppUpdateErrorKind
import com.example.domain.model.UpdateChannel
import com.example.ui.screens.minigame.BrokerSaveManager
import com.example.ui.screens.minigame.DEFAULT_TICKER
import com.example.ui.screens.minigame.GameProgress
import com.example.ui.screens.minigame.GameSnapshot
import com.example.ui.screens.minigame.ChartMode
import com.example.ui.screens.minigame.computeBuyCost
import com.example.ui.screens.minigame.computeSellExecution
import com.example.ui.screens.minigame.decodeSnapshot
import com.example.ui.screens.minigame.encodeSnapshot
import com.example.ui.screens.minigame.initialBrokerAssets
import com.example.ui.screens.minigame.maxAffordableShares
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuditRegressionWaveTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun testClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    @Test
    fun `manifest v1 strict policy fails closed on missing corrupt 503 and wrong channel`() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            val port = server.address.port
            val baseUrl = "http://127.0.0.1:$port"
            var mode = "missing"
            server.createContext("/repos/mikel-ams/TasasCUP/releases/latest") { exchange ->
                val assets = if (mode == "missing") {
                    """[{"name":"elCAMBIO-v2.0.0-release.apk","browser_download_url":"$baseUrl/apk","size":100}]"""
                } else {
                    """[
                        {"name":"elCAMBIO-v2.0.0-release.apk","browser_download_url":"$baseUrl/apk","size":100},
                        {"name":"update-manifest.json","browser_download_url":"$baseUrl/manifest","size":200}
                    ]"""
                }
                val body = """{"tag_name":"v2.0.0","draft":false,"prerelease":false,"assets":$assets}""".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            server.createContext("/manifest") { exchange ->
                when (mode) {
                    "503" -> exchange.sendResponseHeaders(503, -1)
                    "corrupt" -> {
                        val bad = "{not-json".toByteArray()
                        exchange.sendResponseHeaders(200, bad.size.toLong())
                        exchange.responseBody.use { it.write(bad) }
                    }
                    "wrong_channel" -> {
                        val body = """
                            {
                              "schemaVersion": 1,
                              "applicationId": "com.ams.elcambio",
                              "channel": "beta",
                              "versionName": "2.0.0",
                              "versionCode": 9,
                              "signingCertificateSha256": "${"a".repeat(64)}",
                              "apk": {
                                "name": "elCAMBIO-v2.0.0-release.apk",
                                "url": "$baseUrl/apk",
                                "sizeBytes": 100,
                                "sha256": "${"b".repeat(64)}"
                              }
                            }
                        """.trimIndent().toByteArray()
                        exchange.sendResponseHeaders(200, body.size.toLong())
                        exchange.responseBody.use { it.write(body) }
                    }
                }
            }
            server.start()

            val ds = GitHubReleaseDataSource(
                okHttpClient = testClient(),
                json = json,
                baseApiUrl = baseUrl,
                requireHttps = false
            )

            for (caseMode in listOf("missing", "503", "corrupt", "wrong_channel")) {
                mode = caseMode
                try {
                    ds.fetchLatestRelease(expectedChannel = UpdateChannel.STABLE)
                    fail("Expected fail-closed rejection for mode=$caseMode")
                } catch (e: AppUpdateException) {
                    assertTrue(
                        "Unexpected kind ${e.kind} for $caseMode",
                        e.kind in setOf(
                            AppUpdateErrorKind.COMPATIBILITY,
                            AppUpdateErrorKind.INTEGRITY,
                            AppUpdateErrorKind.NETWORK
                        )
                    )
                }
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `CubaDivisasParser ignores percentage cells and signed deltas when extracting CUP rate`() {
        val html = """
            <html><body>
              <table>
                <tr><td>USD</td><td>+2.5%</td><td>+5</td><td>410 CUP</td></tr>
                <tr><td>MLC</td><td>0.85</td><td>-0.1</td></tr>
              </table>
            </body></html>
        """.trimIndent()
        val snap = CubaDivisasParser.parse(html)
        val usd = snap.informal.firstOrNull { it.code == "USD" }
        val mlc = snap.informal.firstOrNull { it.code == "MLC" }
        assertNotNull(usd)
        assertEquals(410.0, usd!!.cup, 0.001)
        assertEquals(5.0, usd.delta24h!!, 0.001)
        assertNotNull(mlc)
        assertEquals(0.85, mlc!!.cup, 0.001)
    }

    @Test
    fun `Bolsa Express executes buys at askPrice and sells at bidPrice`() {
        val asset = initialBrokerAssets().first { it.ticker == DEFAULT_TICKER }
        assertTrue(asset.askPrice > asset.currentPrice)
        assertTrue(asset.bidPrice < asset.currentPrice)

        val buyCost = computeBuyCost(asset, 2)
        assertEquals(asset.askPrice * 2, buyCost, 0.0001)
        assertEquals(
            kotlin.math.floor(1_000.0 / asset.askPrice).toInt(),
            maxAffordableShares(1_000.0, asset)
        )

        val held = asset.copy(sharesOwned = 2, avgCost = asset.askPrice)
        val immediateSell = computeSellExecution(
            asset = held,
            count = 2,
            turboActive = false,
            profitBoostActive = false
        )
        assertEquals((asset.bidPrice - asset.askPrice) * 2, immediateSell.realizedPnl, 0.0001)
        assertTrue(immediateSell.realizedPnl < 0.0)
    }

    @Test
    fun `BrokerSaveManager rejects future schema versions explicitly`() {
        val snapshot = GameSnapshot(
            assets = initialBrokerAssets(),
            selectedTicker = DEFAULT_TICKER,
            cash = 1_000.0,
            isPaused = false,
            speed2x = false,
            chartMode = ChartMode.CANDLES,
            showSma = true,
            candleWindow = 28,
            orderQtyMode = 1,
            turboEnabled = false,
            progress = GameProgress(),
            missionRounds = listOf(0, 0, 0),
            missions = emptyList(),
            winStreak = 0,
            missionStreak = 0,
            cumulativeProfit = 0.0,
            newsTicker = "",
            tickCount = 1L,
            savedAtMillis = 123456L
        )
        val encoded = encodeSnapshot(snapshot)
        assertNotNull(decodeSnapshot(encoded))

        val futureJson = JSONObject(encoded).apply { put("schema", 99) }.toString()
        assertNull(decodeSnapshot(futureJson))
        assertNotNull(BrokerSaveManager)
    }
}
