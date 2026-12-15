package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.TasasDatabase
import com.example.data.remote.parser.BccRatesParser
import com.example.data.remote.parser.ElToqueWebParser
import com.example.data.repository.RatesRepository
import com.example.data.repository.SyncResult
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.BankRate
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.domain.model.OfficialHistoryPoint
import com.example.domain.model.RateEntry
import com.example.domain.model.SyncSourcePreference
import com.example.domain.model.WebSnapshot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.time.ZonedDateTime
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MultiSourceAndHistoryRepositoryTest {

    private lateinit var context: Context
    private lateinit var database: TasasDatabase

    private val refNow: ZonedDateTime =
        ZonedDateTime.of(2026, 4, 15, 12, 0, 0, 0, ElToqueWebParser.HAVANA)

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
    fun `auto chain falls back from eltoque to cubadivisas before telegram and imports 30d history`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "chain")
        val prefsStore = harness.preferencesStore
        prefsStore.setIncludeBccOfficial(false)

        val cubaHistory = listOf(
            RateEntry("USD", "Dólar Estadounidense", 350.0, null, refNow.minusDays(5), DataSourceType.CUBADIVISAS.id),
            RateEntry("USD", "Dólar Estadounidense", 355.0, null, refNow.minusDays(2), DataSourceType.CUBADIVISAS.id)
        )
        val cubaSnapshot = sampleSnapshot(
            source = DataSourceType.CUBADIVISAS,
            timestamp = refNow,
            usdCup = 362.0,
            formalRates = emptyList()
        ).copy(historicalInformal = cubaHistory)

        val webSource = FakeRatesDataSource(DataSourceType.WEB) {
            throw IOException("elTOQUE timeout")
        }
        val cubaSource = FakeRatesDataSource(DataSourceType.CUBADIVISAS) {
            FetchOutcome.Success(cubaSnapshot, etag = "\"cd-1\"")
        }
        val telegramSource = FakeRatesDataSource(DataSourceType.TELEGRAM) {
            FetchOutcome.Success(sampleSnapshot(source = DataSourceType.TELEGRAM, timestamp = refNow))
        }
        val apiSource = FakeRatesDataSource(DataSourceType.API) {
            throw AssertionError("API should not be called")
        }

        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = prefsStore,
            webDataSource = webSource,
            cubaDivisasDataSource = cubaSource,
            telegramDataSource = telegramSource,
            apiDataSource = apiSource,
            bccDataSource = null,
            widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit },
            clockMillis = { refNow.toInstant().toEpochMilli() }
        )

        val result = repo.syncRates(forceRefresh = true)
        assertTrue(result is SyncResult.Updated)
        val updated = result as SyncResult.Updated
        assertEquals(DataSourceType.CUBADIVISAS, updated.source)
        assertTrue(updated.usedFallback)
        assertEquals(1, webSource.calls)
        assertEquals(1, cubaSource.calls)
        assertEquals(0, telegramSource.calls)

        // Verificar que la última lectura sigue siendo el snapshot vivo (362.0) y el historial incluye los 2 días previos + hoy
        val latest = repo.observeLatestRates().first()
        assertEquals(362.0, latest?.informal?.first { it.code == "USD" }?.cup ?: 0.0, 0.001)

        val history = repo.observeHistoryForCurrency("USD").first()
        assertEquals(3, history.size)
        assertEquals(350.0, history[0].cup, 0.001)
        assertEquals(355.0, history[1].cup, 0.001)
        assertEquals(362.0, history[2].cup, 0.001)
    }

    @Test
    fun `explicit cubadivisas preference skips eltoque and telegram`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "explicit_cd")
        val prefsStore = harness.preferencesStore
        prefsStore.setSyncSourcePreference(SyncSourcePreference.CUBADIVISAS)
        prefsStore.setIncludeBccOfficial(false)

        val webSource = FakeRatesDataSource(DataSourceType.WEB) {
            throw AssertionError("Web should not be called when CUBADIVISAS is selected")
        }
        val cubaSource = FakeRatesDataSource(DataSourceType.CUBADIVISAS) {
            FetchOutcome.Success(
                sampleSnapshot(source = DataSourceType.CUBADIVISAS, timestamp = refNow, usdCup = 370.0)
            )
        }
        val telegramSource = FakeRatesDataSource(DataSourceType.TELEGRAM) {
            throw AssertionError("Telegram should not be called when CUBADIVISAS is selected")
        }
        val apiSource = FakeRatesDataSource(DataSourceType.API) {
            throw AssertionError("API should not be called")
        }

        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = prefsStore,
            webDataSource = webSource,
            cubaDivisasDataSource = cubaSource,
            telegramDataSource = telegramSource,
            apiDataSource = apiSource,
            bccDataSource = null,
            widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit },
            clockMillis = { refNow.toInstant().toEpochMilli() }
        )

        val result = repo.syncRates(forceRefresh = true)
        assertTrue(result is SyncResult.Updated)
        val updated = result as SyncResult.Updated
        assertEquals(DataSourceType.CUBADIVISAS, updated.source)
        assertFalse(updated.usedFallback)
    }

    @Test
    fun `combines bcc official with commercial banks and imports official 30d history`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "bcc_merge")
        val prefsStore = harness.preferencesStore
        prefsStore.setIncludeBccOfficial(true)

        val webSnapshot = sampleSnapshot(
            source = DataSourceType.WEB,
            timestamp = refNow,
            usdCup = 366.0,
            formalRates = listOf(
                BankRate("BPA", "USD", 110.40, null, 123.60, null, refNow),
                BankRate("BANDEC", "EUR", 120.10, null, 133.90, null, refNow)
            )
        )
        val bccSnapshot = WebSnapshot(
            informal = emptyList(),
            formal = listOf(
                BankRate(
                    entity = "${BccRatesParser.BCC_ENTITY_PREFIX} (${BccRatesParser.SEGMENT_POPULATION})",
                    currency = "USD",
                    buy = 110.40,
                    buyDelta = null,
                    sell = 123.60,
                    sellDelta = null,
                    timestamp = refNow
                ),
                BankRate(
                    entity = "${BccRatesParser.BCC_ENTITY_PREFIX} (${BccRatesParser.SEGMENT_DEFAULT})",
                    currency = "USD",
                    buy = 24.00,
                    buyDelta = null,
                    sell = 24.00,
                    sellDelta = null,
                    timestamp = refNow
                )
            ),
            source = DataSourceType.BCC,
            informalTimestamp = refNow,
            formalTimestamp = refNow,
            historicalOfficial = listOf(
                OfficialHistoryPoint(
                    currency = "USD",
                    segment = BccRatesParser.SEGMENT_POPULATION,
                    cup = 121.0,
                    timestampEpochMillis = refNow.minusDays(4).toInstant().toEpochMilli()
                ),
                OfficialHistoryPoint(
                    currency = "USD",
                    segment = BccRatesParser.SEGMENT_POPULATION,
                    cup = 123.6,
                    timestampEpochMillis = refNow.minusDays(1).toInstant().toEpochMilli()
                )
            )
        )

        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = prefsStore,
            webDataSource = FakeRatesDataSource(DataSourceType.WEB) { FetchOutcome.Success(webSnapshot) },
            cubaDivisasDataSource = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { throw IOException("unused") },
            telegramDataSource = FakeRatesDataSource(DataSourceType.TELEGRAM) { throw IOException("unused") },
            apiDataSource = FakeRatesDataSource(DataSourceType.API) { throw IOException("unused") },
            bccDataSource = FakeRatesDataSource(DataSourceType.BCC) { FetchOutcome.Success(bccSnapshot) },
            widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit },
            clockMillis = { refNow.toInstant().toEpochMilli() }
        )

        val result = repo.syncRates(forceRefresh = true)
        assertTrue(result is SyncResult.Updated)

        val bundle = repo.observeLatestRates().first()
        assertNotNull(bundle)
        // BCC aparece primero y convive con bancos comerciales BPA y BANDEC
        assertTrue(bundle!!.formal.first().entity.startsWith(BccRatesParser.BCC_ENTITY_PREFIX))
        assertTrue(bundle.formal.any { it.entity == "BPA" })
        assertTrue(bundle.formal.any { it.entity == "BANDEC" })

        val officialHistory = repo
            .observeOfficialHistoryForCurrency("USD", BccRatesParser.SEGMENT_POPULATION)
            .first()
        assertEquals(2, officialHistory.size)
        assertEquals(121.0, officialHistory[0].cup, 0.001)
        assertEquals(123.6, officialHistory[1].cup, 0.001)

        val segments = repo.observeKnownOfficialSegments().first()
        assertTrue(BccRatesParser.SEGMENT_POPULATION in segments)
    }

    @Test
    fun `bcc 304 NotModified preserves previously stored bcc currencies when web updates commercial banks`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "bcc_304_preserve")
        val prefsStore = harness.preferencesStore
        prefsStore.setIncludeBccOfficial(true)

        var webCall = 0
        var bccCall = 0
        val webSource = FakeRatesDataSource(DataSourceType.WEB) {
            webCall++
            sampleSnapshot(
                source = DataSourceType.WEB,
                timestamp = if (webCall == 1) refNow else refNow.plusHours(1),
                usdCup = if (webCall == 1) 365.0 else 368.0,
                formalRates = listOf(
                    BankRate("CADECA", "MLC", 110.0, null, 124.0, null, refNow),
                    BankRate("BPA", "USD", 110.4, null, 123.6, null, refNow)
                )
            ).let { FetchOutcome.Success(it, etag = "\"web-$webCall\"") }
        }
        val bccSource = FakeRatesDataSource(DataSourceType.BCC) {
            bccCall++
            if (bccCall == 1) {
                FetchOutcome.Success(
                    WebSnapshot(
                        informal = emptyList(),
                        formal = listOf(
                            BankRate("${BccRatesParser.BCC_ENTITY_PREFIX} (${BccRatesParser.SEGMENT_POPULATION})", "USD", 120.0, null, 120.0, null, refNow),
                            BankRate("${BccRatesParser.BCC_ENTITY_PREFIX} (${BccRatesParser.SEGMENT_POPULATION})", "EUR", 134.1, null, 134.1, null, refNow),
                            BankRate("${BccRatesParser.BCC_ENTITY_PREFIX} (${BccRatesParser.SEGMENT_POPULATION})", "CAD", 89.4, null, 89.4, null, refNow)
                        ),
                        source = DataSourceType.BCC,
                        informalTimestamp = refNow,
                        formalTimestamp = refNow
                    ),
                    etag = "\"bcc-1\""
                )
            } else {
                FetchOutcome.NotModified
            }
        }

        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = prefsStore,
            webDataSource = webSource,
            cubaDivisasDataSource = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { throw IOException("unused") },
            telegramDataSource = FakeRatesDataSource(DataSourceType.TELEGRAM) { throw IOException("unused") },
            apiDataSource = FakeRatesDataSource(DataSourceType.API) { throw IOException("unused") },
            bccDataSource = bccSource,
            widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit },
            clockMillis = { refNow.toInstant().toEpochMilli() }
        )

        // Primera sincronización guarda BCC (USD, EUR, CAD) + comerciales (CADECA, BPA)
        assertTrue(repo.syncRates(forceRefresh = true) is SyncResult.Updated)
        // Segunda sincronización: web actualiza informal + comerciales, BCC devuelve 304 NotModified
        assertTrue(repo.syncRates(forceRefresh = true) is SyncResult.Updated)

        val latest = repo.observeLatestRates().first()
        assertNotNull(latest)
        val bccCurrencies = latest!!.formal
            .filter { it.entity.startsWith(BccRatesParser.BCC_ENTITY_PREFIX) }
            .map { it.currency }
            .toSet()
        assertEquals(setOf("USD", "EUR", "CAD"), bccCurrencies)
        assertTrue(latest.formal.any { it.entity == "BPA" && it.currency == "USD" })
        assertTrue(latest.formal.any { it.entity == "CADECA" && it.currency == "MLC" })
    }

    @Test
    fun `room migration 1_2 preserves existing user snapshots and enables official history`() {
        val dbFile = File(context.cacheDir, "mig_test_${UUID.randomUUID()}.db")
        val v1OpenHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `rate_snapshots` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `source` TEXT NOT NULL,
                                `fetchedAtEpochMillis` INTEGER NOT NULL,
                                `informalTimestampEpochMillis` INTEGER NOT NULL,
                                `formalTimestampEpochMillis` INTEGER,
                                `isInformalApproximate` INTEGER NOT NULL,
                                `isFormalApproximate` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `rate_entries` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `snapshotId` INTEGER NOT NULL,
                                `code` TEXT NOT NULL,
                                `name` TEXT NOT NULL,
                                `cup` REAL NOT NULL,
                                `delta24h` REAL,
                                `timestampEpochMillis` INTEGER NOT NULL,
                                `source` TEXT NOT NULL,
                                `isApproximateTimestamp` INTEGER NOT NULL,
                                FOREIGN KEY(`snapshotId`) REFERENCES `rate_snapshots`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_rate_entries_snapshotId` ON `rate_entries` (`snapshotId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_rate_entries_code_timestampEpochMillis` ON `rate_entries` (`code`, `timestampEpochMillis`)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `bank_rates` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `snapshotId` INTEGER NOT NULL,
                                `entity` TEXT NOT NULL,
                                `currency` TEXT NOT NULL,
                                `buy` REAL NOT NULL,
                                `buyDelta` REAL,
                                `sell` REAL NOT NULL,
                                `sellDelta` REAL,
                                `timestampEpochMillis` INTEGER NOT NULL,
                                `isApproximateTimestamp` INTEGER NOT NULL,
                                FOREIGN KEY(`snapshotId`) REFERENCES `rate_snapshots`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_bank_rates_snapshotId` ON `bank_rates` (`snapshotId`)")

                        // Insertar fila v1 de usuario
                        db.execSQL(
                            "INSERT INTO `rate_snapshots` VALUES (1, 'web', 1713100000000, 1713100000000, NULL, 0, 0)"
                        )
                        db.execSQL(
                            "INSERT INTO `rate_entries` VALUES (1, 1, 'USD', 'Dólar Estadounidense', 358.0, 2.0, 1713100000000, 'web', 0)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        v1OpenHelper.writableDatabase.close()
        v1OpenHelper.close()

        val migratedDb = Room.databaseBuilder(context, TasasDatabase::class.java, dbFile.absolutePath)
            .addMigrations(TasasDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = migratedDb.tasasDao()
            val latest = kotlinx.coroutines.runBlocking { dao.getLatestInformalSnapshotOnce() }
            assertNotNull(latest)
            assertEquals(358.0, latest!!.informalRates.single().cup, 0.001)

            // Confirmar que la nueva tabla v2 funciona tras migrar
            kotlinx.coroutines.runBlocking {
                dao.insertOfficialHistoryPoints(
                    listOf(
                        com.example.data.local.db.OfficialHistoryEntity(
                            currency = "USD",
                            segment = "Oficial",
                            cup = 24.0,
                            timestampEpochMillis = 1713100000000L,
                            source = "bcc"
                        )
                    )
                )
                val rows = dao.getOfficialHistorySinceOnce(0L)
                assertEquals(1, rows.size)
                assertEquals(24.0, rows.single().cup, 0.001)
            }
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }
}
