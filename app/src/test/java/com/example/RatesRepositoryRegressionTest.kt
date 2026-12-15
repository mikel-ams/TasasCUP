package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.BankRateEntity
import com.example.data.local.db.RateEntryEntity
import com.example.data.local.db.RateSnapshotEntity
import com.example.data.local.db.SnapshotWithRates
import com.example.data.local.db.TasasDao
import com.example.data.local.db.TasasDatabase
import com.example.data.remote.parser.ElToqueWebParser
import com.example.data.remote.source.WebScraperDataSource
import com.example.data.repository.RatesRepository
import com.example.data.repository.SyncResult
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.BankRate
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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

    private fun readResource(name: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream(name)) {
            "Missing test resource: $name"
        }.bufferedReader().use { it.readText() }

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
        var callIdx = 0
        val web = FakeRatesDataSource(DataSourceType.WEB) {
            callIdx++
            FetchOutcome.Success(
                snapshot = sampleSnapshot(
                    informalOrderReversed = (callIdx == 2),
                    timestamp = ZonedDateTime.of(2026, 4, 10, 12, callIdx, 0, 0, ElToqueWebParser.HAVANA)
                ),
                etag = "\"v$callIdx\""
            )
        }
        val unused = FakeRatesDataSource(DataSourceType.TELEGRAM) { error("should not be called") }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            webDataSource = web,
            telegramDataSource = unused,
            apiDataSource = unused,
            widgetUpdater = noOpWidgetUpdater
        )

        val first = repo.syncRates(forceRefresh = true)
        val second = repo.syncRates(forceRefresh = true)

        assertTrue(first is SyncResult.Updated)
        assertTrue(second is SyncResult.Updated)
        val usdHistory = repo.observeHistoryForCurrency("USD").first()
        assertEquals("Reordered identical rates must not duplicate history", 1, usdHistory.size)
        val eurHistory = repo.observeHistoryForCurrency("EUR").first()
        assertEquals(1, eurHistory.size)
    }

    @Test
    fun `change only in informal delta24h is persisted as new observation`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "dedup_delta")
        var step = 0
        val web = FakeRatesDataSource(DataSourceType.WEB) {
            step++
            FetchOutcome.Success(
                snapshot = sampleSnapshot(
                    usdCup = 360.0,
                    usdDelta = if (step == 1) 1.0 else 3.5,
                    timestamp = ZonedDateTime.of(2026, 4, 10, 12, step * 10, 0, 0, ElToqueWebParser.HAVANA)
                )
            )
        }
        val unused = FakeRatesDataSource(DataSourceType.TELEGRAM) { error("unused") }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            webDataSource = web,
            telegramDataSource = unused,
            apiDataSource = unused,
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
        var step = 0
        val t1 = ZonedDateTime.of(2026, 4, 10, 10, 0, 0, 0, ElToqueWebParser.HAVANA)
        val t2 = ZonedDateTime.of(2026, 4, 10, 14, 0, 0, 0, ElToqueWebParser.HAVANA)
        val web = FakeRatesDataSource(DataSourceType.WEB) {
            step++
            val formal = if (step == 1) {
                listOf(BankRate("BPA", "USD", 110.40, 0.0, 123.60, 0.0, t1))
            } else {
                listOf(BankRate("BPA", "USD", 110.40, 0.5, 124.10, 0.5, t2))
            }
            FetchOutcome.Success(
                snapshot = sampleSnapshot(
                    usdCup = 360.0,
                    usdDelta = 2.0,
                    timestamp = if (step == 1) t1 else t2,
                    formalRates = formal,
                    formalTimestamp = if (step == 1) t1 else t2
                )
            )
        }
        val unused = FakeRatesDataSource(DataSourceType.TELEGRAM) { error("unused") }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            webDataSource = web,
            telegramDataSource = unused,
            apiDataSource = unused,
            widgetUpdater = noOpWidgetUpdater
        )

        repo.syncRates(forceRefresh = true)
        repo.syncRates(forceRefresh = true)

        // El historial informal no se duplica si solo cambió el mercado formal
        val usdHistory = repo.observeHistoryForCurrency("USD").first()
        assertEquals(1, usdHistory.size)

        // El mercado formal sí refleja la actualización nueva
        val latest = repo.observeLatestRates().first()
        assertNotNull(latest)
        assertEquals(124.10, latest!!.formal.first { it.entity == "BPA" }.sell, 0.001)
        assertEquals(0.5, latest.formal.first { it.entity == "BPA" }.sellDelta ?: 0.0, 0.001)
    }

    @Test
    fun `informal only source never erases last valid formal bank rates`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "preserve_formal")
        val t1 = ZonedDateTime.of(2026, 4, 10, 10, 0, 0, 0, ElToqueWebParser.HAVANA)
        val t2 = ZonedDateTime.of(2026, 4, 10, 16, 0, 0, 0, ElToqueWebParser.HAVANA)
        var failWeb = false

        val web = FakeRatesDataSource(DataSourceType.WEB) {
            if (failWeb) throw IOException("Web down")
            FetchOutcome.Success(
                snapshot = sampleSnapshot(
                    usdCup = 360.0,
                    timestamp = t1,
                    formalRates = listOf(BankRate("CADECA", "USD", 110.40, null, 123.60, null, t1)),
                    formalTimestamp = t1
                )
            )
        }
        val telegram = FakeRatesDataSource(DataSourceType.TELEGRAM) {
            FetchOutcome.Success(
                snapshot = sampleSnapshot(
                    source = DataSourceType.TELEGRAM,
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
            webDataSource = web,
            telegramDataSource = telegram,
            apiDataSource = telegram,
            widgetUpdater = noOpWidgetUpdater
        )

        repo.syncRates(forceRefresh = true)
        failWeb = true
        val second = repo.syncRates(forceRefresh = true)

        assertTrue(second is SyncResult.Updated)
        val latest = repo.observeLatestRates().first()!!
        assertEquals(DataSourceType.TELEGRAM, latest.informalSource)
        assertEquals(365.0, latest.informal.first { it.code == "USD" }.cup, 0.001)
        assertEquals("Formal bank rates must be preserved", 1, latest.formal.size)
        assertEquals("CADECA", latest.formal.first().entity)
    }

    @Test
    fun `historical 30 day min max excludes points older than 30 days`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "range_30d")
        val tOld = ZonedDateTime.of(2026, 2, 1, 10, 0, 0, 0, ElToqueWebParser.HAVANA)
        val tRecent1 = ZonedDateTime.of(2026, 4, 5, 10, 0, 0, 0, ElToqueWebParser.HAVANA)
        val tRecent2 = ZonedDateTime.of(2026, 4, 15, 10, 0, 0, 0, ElToqueWebParser.HAVANA)

        val snapshots = listOf(
            sampleSnapshot(usdCup = 200.0, timestamp = tOld),
            sampleSnapshot(usdCup = 350.0, timestamp = tRecent1),
            sampleSnapshot(usdCup = 380.0, timestamp = tRecent2)
        )
        var idx = 0
        val web = FakeRatesDataSource(DataSourceType.WEB) {
            FetchOutcome.Success(snapshots[idx++])
        }
        val unused = FakeRatesDataSource(DataSourceType.TELEGRAM) { error("unused") }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            webDataSource = web,
            telegramDataSource = unused,
            apiDataSource = unused,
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
    fun `http 304 with compatible web cache returns UpToDate in single request`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "http_304_ok")
        val webHtml = readResource("eltoque_sample.html")
        var requestCount = 0

        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                requestCount++
                if (requestCount == 1) {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("ETag", "\"etag-1\"")
                        .body(webHtml.toResponseBody("text/html".toMediaType()))
                        .build()
                } else {
                    assertEquals("\"etag-1\"", chain.request().header("If-None-Match"))
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(304)
                        .message("Not Modified")
                        .body("".toResponseBody("text/plain".toMediaType()))
                        .build()
                }
            })
            .build()

        val unused = FakeRatesDataSource(DataSourceType.TELEGRAM) { error("unused") }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            webDataSource = WebScraperDataSource(client, harness.preferencesStore),
            telegramDataSource = unused,
            apiDataSource = unused,
            widgetUpdater = noOpWidgetUpdater
        )

        val first = repo.syncRates(forceRefresh = false)
        assertTrue(first is SyncResult.Updated)
        assertEquals("\"etag-1\"", harness.preferencesStore.getPreferencesOnce().webEtag)

        val second = repo.syncRates(forceRefresh = false)
        assertEquals(SyncResult.UpToDate, second)
        assertEquals(2, requestCount)
    }

    @Test
    fun `http 304 with empty db retries once unconditionally without validators`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "http_304_empty")
        harness.preferencesStore.updateWebCacheHeaders(
            etag = "\"stale-etag\"",
            lastModified = "Wed, 01 Apr 2026 00:00:00 GMT",
            attemptMillis = 1_000L
        )
        val webHtml = readResource("eltoque_sample.html")
        val seenIfNoneMatch = mutableListOf<String?>()

        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val etagHeader = chain.request().header("If-None-Match")
                seenIfNoneMatch += etagHeader
                if (seenIfNoneMatch.size == 1) {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(304)
                        .message("Not Modified")
                        .body("".toResponseBody("text/plain".toMediaType()))
                        .build()
                } else {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("ETag", "\"fresh-etag\"")
                        .body(webHtml.toResponseBody("text/html".toMediaType()))
                        .build()
                }
            })
            .build()

        val unused = FakeRatesDataSource(DataSourceType.TELEGRAM) { error("unused") }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            webDataSource = WebScraperDataSource(client, harness.preferencesStore),
            telegramDataSource = unused,
            apiDataSource = unused,
            widgetUpdater = noOpWidgetUpdater
        )

        val result = repo.syncRates(forceRefresh = false)
        assertTrue(result is SyncResult.Updated)
        assertEquals(listOf("\"stale-etag\"", null), seenIfNoneMatch)
        assertEquals("\"fresh-etag\"", harness.preferencesStore.getPreferencesOnce().webEtag)
        assertNotNull(database.tasasDao().getLatestInformalSnapshotOnce())
    }

    @Test
    fun `http 304 when local cache came from telegram retries unconditionally without validators`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "http_304_tg_cache")
        val webHtml = readResource("eltoque_sample.html")

        // Sembramos caché previa proveniente de Telegram y un ETag obsoleto
        val tgSnap = sampleSnapshot(source = DataSourceType.TELEGRAM, usdCup = 355.0)
        database.tasasDao().insertFullSnapshot(
            snapshot = RateSnapshotEntity(
                source = DataSourceType.TELEGRAM.id,
                fetchedAtEpochMillis = tgSnap.fetchedAt.toInstant().toEpochMilli(),
                informalTimestampEpochMillis = tgSnap.informalTimestamp.toInstant().toEpochMilli(),
                formalTimestampEpochMillis = null,
                isInformalApproximate = false,
                isFormalApproximate = false
            ),
            entries = tgSnap.informal.map {
                RateEntryEntity(
                    snapshotId = 0,
                    code = it.code,
                    name = it.name,
                    cup = it.cup,
                    delta24h = it.delta24h,
                    timestampEpochMillis = it.timestamp.toInstant().toEpochMilli(),
                    source = it.source,
                    isApproximateTimestamp = false
                )
            },
            bankRates = emptyList()
        )
        harness.preferencesStore.updateWebCacheHeaders("\"old-web-etag\"", null, attemptMillis = 1_000L)

        val seenHeaders = mutableListOf<String?>()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                seenHeaders += chain.request().header("If-None-Match")
                if (seenHeaders.size == 1) {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(304)
                        .message("Not Modified")
                        .body("".toResponseBody("text/plain".toMediaType()))
                        .build()
                } else {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("ETag", "\"new-web-etag\"")
                        .body(webHtml.toResponseBody("text/html".toMediaType()))
                        .build()
                }
            })
            .build()

        val unused = FakeRatesDataSource(DataSourceType.TELEGRAM) { error("unused") }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            webDataSource = WebScraperDataSource(client, harness.preferencesStore),
            telegramDataSource = unused,
            apiDataSource = unused,
            widgetUpdater = noOpWidgetUpdater
        )

        val result = repo.syncRates(forceRefresh = false)
        assertTrue(result is SyncResult.Updated)
        assertEquals(DataSourceType.WEB, (result as SyncResult.Updated).source)
        assertEquals(listOf("\"old-web-etag\"", null), seenHeaders)
        assertEquals("\"new-web-etag\"", harness.preferencesStore.getPreferencesOnce().webEtag)
    }

    @Test
    fun `http validators are NOT saved when local Room persistence fails`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "db_fail_etag")
        val failingDao = object : TasasDao by database.tasasDao() {
            override suspend fun insertFullSnapshot(
                snapshot: RateSnapshotEntity,
                entries: List<RateEntryEntity>,
                bankRates: List<BankRateEntity>
            ): Long {
                throw IllegalStateException("Disk full simulated")
            }
        }
        val web = FakeRatesDataSource(DataSourceType.WEB) {
            FetchOutcome.Success(
                snapshot = sampleSnapshot(),
                etag = "\"should-not-be-saved\"",
                lastModified = "Mon, 10 Apr 2026 12:00:00 GMT"
            )
        }
        val telegram = FakeRatesDataSource(DataSourceType.TELEGRAM) { error("Must not fallback on DB write error") }
        val repo = RatesRepository(
            dao = failingDao,
            preferencesStore = harness.preferencesStore,
            webDataSource = web,
            telegramDataSource = telegram,
            apiDataSource = telegram,
            widgetUpdater = noOpWidgetUpdater
        )

        val result = repo.syncRates(forceRefresh = true)
        assertTrue(result is SyncResult.Failure)
        assertEquals(0, telegram.calls)
        assertNull(harness.preferencesStore.getPreferencesOnce().webEtag)
        assertNull(harness.preferencesStore.getPreferencesOnce().webLastModified)
    }

    @Test
    fun `cancellation during web fetch rethrows without falling back to telegram`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "cancel_no_fallback")
        val webStarted = CompletableDeferred<Unit>()
        val neverCompletes = CompletableDeferred<FetchOutcome>()

        val web = FakeRatesDataSource(DataSourceType.WEB) {
            webStarted.complete(Unit)
            neverCompletes.await()
        }
        val telegram = FakeRatesDataSource(DataSourceType.TELEGRAM) {
            FetchOutcome.Success(sampleSnapshot(source = DataSourceType.TELEGRAM))
        }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            webDataSource = web,
            telegramDataSource = telegram,
            apiDataSource = telegram,
            widgetUpdater = noOpWidgetUpdater
        )

        val job = async { repo.syncRates(forceRefresh = true) }
        webStarted.await()
        job.cancel()

        try {
            job.await()
            fail("Expected CancellationException")
        } catch (_: CancellationException) {
            // esperado
        }
        assertEquals("Telegram fallback must never run after cancellation", 0, telegram.calls)
    }

    @Test
    fun `widget update error does not fail already persisted sync`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "widget_error_isolated")
        val web = FakeRatesDataSource(DataSourceType.WEB) {
            FetchOutcome.Success(
                snapshot = sampleSnapshot(usdCup = 368.0),
                etag = "\"persisted-etag\""
            )
        }
        val unused = FakeRatesDataSource(DataSourceType.TELEGRAM) { error("unused") }
        val brokenWidget = object : WidgetUpdater {
            override suspend fun updateAllWidgets() {
                throw RuntimeException("Glance RemoteViews failure")
            }
        }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            webDataSource = web,
            telegramDataSource = unused,
            apiDataSource = unused,
            widgetUpdater = brokenWidget
        )

        val result = repo.syncRates(forceRefresh = true)
        assertTrue("Sync must still succeed when only widget update fails", result is SyncResult.Updated)
        val latest = repo.observeLatestRates().first()
        assertNotNull(latest)
        assertEquals(368.0, latest!!.informal.first { it.code == "USD" }.cup, 0.001)
        assertEquals("\"persisted-etag\"", harness.preferencesStore.getPreferencesOnce().webEtag)
    }
}
