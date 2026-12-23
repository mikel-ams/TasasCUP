package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.BankRateEntity
import com.example.data.local.db.RateEntryEntity
import com.example.data.local.db.RateSnapshotEntity
import com.example.data.local.db.TasasDao
import com.example.data.local.db.TasasDatabase
import com.example.data.remote.source.TasasCupApiDataSource
import com.example.data.remote.source.WorkerFormalPayload
import com.example.data.remote.source.WorkerRatesResult
import com.example.data.repository.RatesRepository
import com.example.data.repository.SyncResult
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.ApiDataStatus
import com.example.domain.model.BankRate
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.util.HavanaTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RatesRepositoryRegressionTest {

    private lateinit var context: Context
    private lateinit var database: TasasDatabase

    private val noOpWidgetUpdater = object : WidgetUpdater {
        override suspend fun updateAllWidgets() = Unit
    }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, TasasDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun `identical fetch and reordered rows create no duplicate history points`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "dedup_same")
        harness.preferencesStore.setIncludeBccOfficial(false)
        var callIdx = 0
        val api = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                callIdx++
                sampleWorkerResult(
                    snapshot = sampleSnapshot(
                        informalOrderReversed = (callIdx == 2),
                        timestamp = ZonedDateTime.of(2026, 4, 10, 12, callIdx, 0, 0, HavanaTime.ZONE_ID),
                        formalRates = emptyList()
                    )
                )
            }
        )
        val unusedFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { error("should not be called") }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = api,
            cubaDivisasFallback = unusedFallback,
            bccDataSource = null,
            widgetUpdater = noOpWidgetUpdater
        )

        val first = repo.syncRates(forceRefresh = true)
        val second = repo.syncRates(forceRefresh = true)

        assertTrue(first is SyncResult.Updated)
        assertEquals(SyncResult.UpToDate, second)
        val usdHistory = repo.observeHistoryForCurrency("USD").first()
        assertEquals("Reordered identical rates must not duplicate history", 1, usdHistory.size)
        val eurHistory = repo.observeHistoryForCurrency("EUR").first()
        assertEquals(1, eurHistory.size)
        val latest = repo.observeLatestRates().first()!!
        assertEquals(latest.informalTimestamp!!.toInstant(), latest.informal.first { it.code == "USD" }.timestamp.toInstant())
        assertEquals(DataSourceType.API.id, latest.informal.first { it.code == "USD" }.source)
        assertEquals(ZonedDateTime.of(2026, 4, 10, 12, 1, 0, 0, HavanaTime.ZONE_ID).toInstant().toEpochMilli(), usdHistory.single().timestampEpochMillis)
    }

    @Test
    fun `change only in informal delta24h is persisted as new observation`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "dedup_delta")
        harness.preferencesStore.setIncludeBccOfficial(false)
        var step = 0
        val api = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                step++
                sampleWorkerResult(
                    snapshot = sampleSnapshot(
                        usdCup = 360.0,
                        usdDelta = if (step == 1) 1.0 else 3.5,
                        timestamp = ZonedDateTime.of(2026, 4, 10, 12, step * 10, 0, 0, HavanaTime.ZONE_ID),
                        formalRates = emptyList()
                    )
                )
            }
        )
        val unusedFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { error("unused") }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = api,
            cubaDivisasFallback = unusedFallback,
            bccDataSource = null,
            widgetUpdater = noOpWidgetUpdater
        )

        repo.syncRates(forceRefresh = true)
        repo.syncRates(forceRefresh = true)

        val usdHistory = repo.observeHistoryForCurrency("USD").first()
        assertEquals(2, usdHistory.size)
        assertEquals(3.5, usdHistory.last().delta24h ?: 0.0, 0.001)
    }

    @Test
    fun `change only in formal buy sell or deltas persists formal without duplicating informal history`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "dedup_formal")
        harness.preferencesStore.setIncludeBccOfficial(false)
        var ratesStep = 0
        var formalStep = 0
        val t1 = ZonedDateTime.of(2026, 4, 10, 10, 0, 0, 0, HavanaTime.ZONE_ID)
        val t2 = ZonedDateTime.of(2026, 4, 10, 14, 0, 0, 0, HavanaTime.ZONE_ID)
        val api = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                ratesStep++
                sampleWorkerResult(
                    snapshot = sampleSnapshot(
                        usdCup = 360.0,
                        usdDelta = 2.0,
                        timestamp = if (ratesStep == 1) t1 else t2,
                        formalRates = emptyList()
                    )
                )
            },
            formalHandler = {
                formalStep++
                val formal = if (formalStep == 1) {
                    listOf(BankRate("BPA", "USD", 110.40, 0.0, 123.60, 0.0, t1))
                } else {
                    listOf(BankRate("BPA", "USD", 110.40, 0.5, 124.10, 0.5, t2))
                }
                WorkerFormalPayload(
                    rates = formal,
                    timestamp = if (formalStep == 1) t1 else t2,
                    isApproximate = false
                )
            }
        )
        val unusedFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { error("unused") }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = api,
            cubaDivisasFallback = unusedFallback,
            bccDataSource = null,
            widgetUpdater = noOpWidgetUpdater
        )

        repo.syncRates(forceRefresh = true)
        repo.syncRates(forceRefresh = true)

        val usdHistory = repo.observeHistoryForCurrency("USD").first()
        assertEquals(1, usdHistory.size)

        val latest = repo.observeLatestRates().first()
        assertNotNull(latest)
        assertEquals(124.10, latest!!.formal.first { it.entity == "BPA" }.sell, 0.001)
        assertEquals(0.5, latest.formal.first { it.entity == "BPA" }.sellDelta ?: 0.0, 0.001)
    }

    @Test
    fun `informal only fallback never erases last valid formal bank rates`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "preserve_formal")
        harness.preferencesStore.setIncludeBccOfficial(false)
        val t1 = ZonedDateTime.of(2026, 4, 10, 10, 0, 0, 0, HavanaTime.ZONE_ID)
        val t2 = ZonedDateTime.of(2026, 4, 10, 16, 0, 0, 0, HavanaTime.ZONE_ID)
        var failApi = false

        val api = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                if (failApi) throw IOException("API down")
                sampleWorkerResult(
                    snapshot = sampleSnapshot(usdCup = 360.0, timestamp = t1, formalRates = emptyList())
                )
            },
            formalHandler = {
                if (failApi) throw IOException("Formal API down")
                WorkerFormalPayload(
                    rates = listOf(BankRate("CADECA", "USD", 110.40, null, 123.60, null, t1)),
                    timestamp = t1,
                    isApproximate = false
                )
            }
        )
        val fallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) {
            FetchOutcome.Success(
                snapshot = sampleSnapshot(
                    source = DataSourceType.CUBADIVISAS,
                    usdCup = 365.0,
                    timestamp = t2,
                    formalRates = emptyList(),
                    formalTimestamp = null
                )
            )
        }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = api,
            cubaDivisasFallback = fallback,
            bccDataSource = null,
            widgetUpdater = noOpWidgetUpdater
        )

        repo.syncRates(forceRefresh = true)
        failApi = true
        val second = repo.syncRates(forceRefresh = true)

        assertTrue(second is SyncResult.Updated)
        val latest = repo.observeLatestRates().first()!!
        assertEquals(DataSourceType.CUBADIVISAS, latest.informalSource)
        assertEquals(365.0, latest.informal.first { it.code == "USD" }.cup, 0.001)
        assertEquals("Formal bank rates must be preserved", 1, latest.formal.size)
        assertEquals("CADECA", latest.formal.first().entity)
    }

    @Test
    fun `historical 30 day min max excludes points older than 30 days`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "range_30d")
        harness.preferencesStore.setIncludeBccOfficial(false)
        val tOld = ZonedDateTime.of(2026, 2, 1, 10, 0, 0, 0, HavanaTime.ZONE_ID)
        val tRecent1 = ZonedDateTime.of(2026, 4, 5, 10, 0, 0, 0, HavanaTime.ZONE_ID)
        val tRecent2 = ZonedDateTime.of(2026, 4, 15, 10, 0, 0, 0, HavanaTime.ZONE_ID)

        val snapshots = listOf(
            sampleSnapshot(usdCup = 200.0, timestamp = tOld, formalRates = emptyList()),
            sampleSnapshot(usdCup = 350.0, timestamp = tRecent1, formalRates = emptyList()),
            sampleSnapshot(usdCup = 380.0, timestamp = tRecent2, formalRates = emptyList())
        )
        var idx = 0
        val api = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ -> sampleWorkerResult(snapshots[idx++]) }
        )
        val unusedFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { error("unused") }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = api,
            cubaDivisasFallback = unusedFallback,
            bccDataSource = null,
            widgetUpdater = noOpWidgetUpdater
        )

        repeat(3) { repo.syncRates(forceRefresh = true) }

        val latest = repo.observeLatestRates().first()!!
        val usd = latest.informal.first { it.code == "USD" }
        assertEquals(350.0, usd.historicalMinCup!!, 0.001)
        assertEquals(380.0, usd.historicalMaxCup!!, 0.001)
        assertEquals(30, usd.historicalRangeDays)
    }

    @Test
    fun `automatic sync respects server refreshInterval cooldown and forceRefresh bypasses it`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "worker_cooldown")
        harness.preferencesStore.setIncludeBccOfficial(false)
        var nowMillis = ZonedDateTime.of(2026, 12, 18, 12, 0, 0, 0, HavanaTime.ZONE_ID).toInstant().toEpochMilli()
        val api = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                sampleWorkerResult(
                    snapshot = sampleSnapshot(usdCup = 970.0, timestamp = java.time.Instant.ofEpochMilli(nowMillis).atZone(HavanaTime.ZONE_ID), formalRates = emptyList()),
                    refreshIntervalSeconds = 1200,
                    lastSuccessfulFetchMillis = nowMillis
                )
            }
        )
        val unusedFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { error("unused") }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = api,
            cubaDivisasFallback = unusedFallback,
            bccDataSource = null,
            widgetUpdater = noOpWidgetUpdater,
            clockMillis = { nowMillis }
        )

        val first = repo.syncRates(forceRefresh = false)
        assertTrue(first is SyncResult.Updated)
        assertEquals(1, api.ratesCalls)

        // Dentro de los 1200s (20 min) no debe consultar de nuevo
        nowMillis += 600_000L
        val skipped = repo.syncRates(forceRefresh = false)
        assertEquals(SyncResult.UpToDate, skipped)
        assertEquals(1, api.ratesCalls)

        // forceRefresh=true siempre ignora el cooldown
        val forced = repo.syncRates(forceRefresh = true)
        assertEquals(SyncResult.UpToDate, forced)
        assertEquals(2, api.ratesCalls)

        // Pasados 1200s, sincronización automática sí consulta
        nowMillis += 1_201_000L
        repo.syncRates(forceRefresh = false)
        assertEquals(3, api.ratesCalls)
    }

    @Test
    fun `stale or degraded metadata is stored and previous valid rates survive 503 and malformed json`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "stale_preserve")
        harness.preferencesStore.setIncludeBccOfficial(false)
        var mode = "stale"
        val json = Json { ignoreUnknownKeys = true }
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val url = chain.request().url.toString()
                val (code, body) = when {
                    url.contains("/api/v1/formal") -> 500 to """{"error":"down"}"""
                    url.contains("/api/v1/history") -> 500 to """{"error":"down"}"""
                    mode == "stale" -> 200 to """
                        {
                          "success": true,
                          "source": "elTOQUE",
                          "status": "stale",
                          "stale": true,
                          "lastSuccessfulFetch": "2026-12-18T10:00:00.000Z",
                          "lastError": "upstream_timeout",
                          "refreshInterval": 1200,
                          "rates": {"USD": 970.0, "EUR": 1020.0},
                          "details": [
                            {"moneda": "USD", "nombre": "Dólar estadounidense", "valor": 970.0},
                            {"moneda": "EUR", "nombre": "Euro", "valor": 1020.0}
                          ],
                          "provider": {"fecha": "2026-12-18", "hora": "10:00:00"}
                        }
                    """.trimIndent()
                    mode == "503" -> 503 to """{"success":false,"status":"unavailable"}"""
                    else -> 200 to "{malformed-json"
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("Mock")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val failingFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) {
            throw IOException("Fallback down")
        }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = TasasCupApiDataSource(client, json),
            cubaDivisasFallback = failingFallback,
            bccDataSource = null,
            widgetUpdater = noOpWidgetUpdater
        )

        val first = repo.syncRates(forceRefresh = true)
        assertTrue(first is SyncResult.Updated)
        assertTrue((first as SyncResult.Updated).isStale)
        assertEquals(ApiDataStatus.STALE, first.apiStatus)

        val afterStale = repo.observeLatestRates().first()!!
        assertTrue(afterStale.isStale)
        assertEquals(970.0, afterStale.informal.first { it.code == "USD" }.cup, 0.001)

        // HTTP 503 + fallback caído conserva tasas previas y reporta hasCachedData=true
        mode = "503"
        val on503 = repo.syncRates(forceRefresh = true)
        assertTrue(on503 is SyncResult.Failure)
        assertTrue((on503 as SyncResult.Failure).hasCachedData)
        assertEquals(970.0, repo.observeLatestRates().first()!!.informal.first { it.code == "USD" }.cup, 0.001)

        // JSON malformado + fallback caído conserva tasas previas
        mode = "malformed"
        val onMalformed = repo.syncRates(forceRefresh = true)
        assertTrue(onMalformed is SyncResult.Failure)
        assertTrue((onMalformed as SyncResult.Failure).hasCachedData)
        assertEquals(970.0, repo.observeLatestRates().first()!!.informal.first { it.code == "USD" }.cup, 0.001)
    }

    @Test
    fun `worker metadata is NOT saved when local Room persistence fails`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "db_fail_meta")
        harness.preferencesStore.setIncludeBccOfficial(false)
        val failingDao = object : TasasDao by database.tasasDao() {
            override suspend fun insertFullSnapshot(
                snapshot: RateSnapshotEntity,
                entries: List<RateEntryEntity>,
                bankRates: List<BankRateEntity>
            ): Long {
                throw IllegalStateException("Disk full simulated")
            }
        }
        val api = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                sampleWorkerResult(snapshot = sampleSnapshot(formalRates = emptyList()))
            }
        )
        val fallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) {
            error("Must not fallback on DB write error")
        }
        val repo = RatesRepository(
            dao = failingDao,
            preferencesStore = harness.preferencesStore,
            apiDataSource = api,
            cubaDivisasFallback = fallback,
            bccDataSource = null,
            widgetUpdater = noOpWidgetUpdater
        )

        val result = repo.syncRates(forceRefresh = true)
        assertTrue(result is SyncResult.Failure)
        assertEquals(0, fallback.calls)
        assertNull(harness.preferencesStore.getPreferencesOnce().workerLastSuccessfulFetchMillis)
    }

    @Test
    fun `cancellation during api fetch rethrows without falling back to cubadivisas`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "cancel_no_fallback")
        harness.preferencesStore.setIncludeBccOfficial(false)
        val apiStarted = CompletableDeferred<Unit>()
        val neverCompletes = CompletableDeferred<WorkerRatesResult>()

        val api = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                apiStarted.complete(Unit)
                neverCompletes.await()
            }
        )
        val fallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) {
            FetchOutcome.Success(sampleSnapshot(source = DataSourceType.CUBADIVISAS))
        }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = api,
            cubaDivisasFallback = fallback,
            bccDataSource = null,
            widgetUpdater = noOpWidgetUpdater
        )

        val job = async { repo.syncRates(forceRefresh = true) }
        apiStarted.await()
        job.cancel()

        try {
            job.await()
            fail("Expected CancellationException")
        } catch (_: CancellationException) {
            // esperado
        }
        assertEquals("Fallback must never run after cancellation", 0, fallback.calls)
    }

    @Test
    fun `widget update error does not fail already persisted sync`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "widget_error_isolated")
        harness.preferencesStore.setIncludeBccOfficial(false)
        val api = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                sampleWorkerResult(
                    snapshot = sampleSnapshot(usdCup = 368.0, formalRates = emptyList()),
                    lastSuccessfulFetchMillis = 123_456L
                )
            }
        )
        val unusedFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { error("unused") }
        val brokenWidget = object : WidgetUpdater {
            override suspend fun updateAllWidgets() {
                throw RuntimeException("Glance RemoteViews failure")
            }
        }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = api,
            cubaDivisasFallback = unusedFallback,
            bccDataSource = null,
            widgetUpdater = brokenWidget
        )

        val result = repo.syncRates(forceRefresh = true)
        assertTrue("Sync must still succeed when only widget update fails", result is SyncResult.Updated)
        val latest = repo.observeLatestRates().first()
        assertNotNull(latest)
        assertEquals(368.0, latest!!.informal.first { it.code == "USD" }.cup, 0.001)
        assertEquals(123_456L, harness.preferencesStore.getPreferencesOnce().workerLastSuccessfulFetchMillis)
    }
}
