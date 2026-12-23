package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ui.screens.minigame.BrokerSaveManager
import com.example.ui.screens.minigame.BrokerSkill
import com.example.ui.screens.minigame.CandlePoint
import com.example.ui.screens.minigame.ChartMode
import com.example.ui.screens.minigame.GAME_PREFS_NAME
import com.example.ui.screens.minigame.GameProgress
import com.example.ui.screens.minigame.GameSnapshot
import com.example.ui.screens.minigame.MANUAL_SAVE_SLOTS
import com.example.ui.screens.minigame.MissionKind
import com.example.ui.screens.minigame.ORDER_QTY_OPTIONS
import com.example.ui.screens.minigame.SAVE_SLOT_AUTO
import com.example.ui.screens.minigame.computeEma
import com.example.ui.screens.minigame.computeSma
import com.example.ui.screens.minigame.createMissionForSlot
import com.example.ui.screens.minigame.decodeSnapshot
import com.example.ui.screens.minigame.encodeSnapshot
import com.example.ui.screens.minigame.initialBrokerAssets
import com.example.ui.screens.minigame.migrateLegacyTicker
import com.example.ui.screens.minigame.missionStreakBonusPct
import com.example.ui.screens.minigame.newsResForAsset
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrokerMiniGameUpgradeTest {

    @Test
    fun cubanAssetCatalog_hasSixUniqueValidAssets() {
        val assets = initialBrokerAssets()
        assertEquals(6, assets.size)
        assertEquals(setOf("HAB", "TAB", "CAF", "AZÚ", "SOL", "ENV"), assets.map { it.ticker }.toSet())
        assets.forEach { asset ->
            assertTrue(asset.basePrice.isFinite() && asset.basePrice > 0.0)
            assertTrue(asset.volatility.isFinite() && asset.volatility > 0.0)
            assertTrue(asset.candles.size >= 20)
            assertTrue(newsResForAsset(asset.ticker, true) != newsResForAsset(asset.ticker, false))
            asset.candles.forEach { c ->
                assertTrue(c.open.isFinite() && c.close.isFinite() && c.high.isFinite() && c.low.isFinite())
                assertTrue(c.high >= maxOf(c.open, c.close))
                assertTrue(c.low <= minOf(c.open, c.close))
                assertTrue(c.volume in 0.05f..1.0f)
            }
        }
    }

    @Test
    fun migrateLegacyTicker_mapsOldTickersToCubanEquivalents() {
        assertEquals("CAF", migrateLegacyTicker("CAFÉ"))
        assertEquals("CAF", migrateLegacyTicker(" cafe "))
        assertEquals("SOL", migrateLegacyTicker("SOLR"))
        assertEquals("HAB", migrateLegacyTicker("NUBE"))
        assertEquals("ENV", migrateLegacyTicker("BRIS"))
        assertEquals("TAB", migrateLegacyTicker("tab"))
    }

    @Test
    fun computeSmaAndEma_matchExpectedValuesAndHandleShortLists() {
        assertTrue(computeSma(emptyList(), 5).isEmpty())
        assertTrue(computeEma(emptyList(), 5).isEmpty())

        val points = listOf(10.0, 12.0, 14.0, 16.0, 18.0, 20.0).mapIndexed { i, close ->
            CandlePoint(close - 0.5, close + 1.0, close - 1.0, close, 0.5f, i.toLong())
        }
        val sma5 = computeSma(points, 5)
        assertEquals(6, sma5.size)
        assertNull(sma5[0])
        assertNull(sma5[3])
        assertEquals(14.0, sma5[4] ?: 0.0, 0.0001)
        assertEquals(16.0, sma5[5] ?: 0.0, 0.0001)

        val ema5 = computeEma(points, 5)
        assertEquals(6, ema5.size)
        assertNull(ema5[3])
        assertNotNull(ema5[4])
        assertTrue((ema5[5] ?: 0.0) > (ema5[4] ?: 0.0))
    }

    @Test
    fun saveManager_roundTripsSlotsPreferencesAndDelete() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences(GAME_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val baseAssets = initialBrokerAssets().mapIndexed { idx, a ->
            if (idx == 0) a.copy(sharesOwned = 4, avgCost = 122.5) else a
        }
        val snap = GameSnapshot(
            assets = baseAssets,
            selectedTicker = "TAB",
            cash = 742.35,
            isPaused = true,
            speed2x = true,
            chartMode = ChartMode.LINE,
            showSma = false,
            candleWindow = 40,
            orderQtyMode = 5,
            turboEnabled = true,
            progress = GameProgress(
                level = 3,
                xp = 45,
                skillPoints = 2,
                unlockedSkills = setOf(BrokerSkill.NEWS_RADAR.id, BrokerSkill.TURBO_15X.id),
                completedMissions = 7,
                totalTrades = 19,
                winningTrades = 12,
                bestPortfolio = 1480.0
            ),
            missionRounds = listOf(2, 1, 3),
            missions = listOf(
                createMissionForSlot(0, 2).copy(progress = 2),
                createMissionForSlot(1, 1).copy(progress = 1),
                createMissionForSlot(2, 3).copy(progress = 0)
            ),
            winStreak = 4,
            missionStreak = 3,
            cumulativeProfit = 135.75,
            newsTicker = "Cosecha destacada",
            tickCount = 42L,
            savedAtMillis = 1_760_000_000_000L
        )

        assertTrue(BrokerSaveManager.saveSnapshot(prefs, 2, snap))
        assertTrue(BrokerSaveManager.saveSnapshot(prefs, SAVE_SLOT_AUTO, snap.copy(cash = 500.0)))

        val loaded = BrokerSaveManager.loadSnapshot(prefs, 2)
        assertNotNull(loaded)
        assertEquals("TAB", loaded!!.selectedTicker)
        assertEquals(742.35, loaded.cash, 0.001)
        assertEquals(4, loaded.assets.first { it.ticker == "HAB" }.sharesOwned)
        assertEquals(122.5, loaded.assets.first { it.ticker == "HAB" }.avgCost, 0.001)
        assertEquals(ChartMode.LINE, loaded.chartMode)
        assertFalse(loaded.showSma)
        assertEquals(40, loaded.candleWindow)
        assertEquals(3, loaded.progress.level)
        assertTrue(loaded.progress.hasSkill(BrokerSkill.NEWS_RADAR))
        assertEquals(4, loaded.winStreak)
        assertEquals(3, loaded.missionStreak)

        val summaries = BrokerSaveManager.listAllSummaries(prefs)
        assertEquals(1 + MANUAL_SAVE_SLOTS.size, summaries.size)
        assertTrue(summaries.first { it.slotId == SAVE_SLOT_AUTO }.isOccupied)
        assertTrue(summaries.first { it.slotId == 2 }.isOccupied)
        assertFalse(summaries.first { it.slotId == 1 }.isOccupied)

        val queuedWrites = mutableListOf<Runnable>()
        val delayedWriter = java.util.concurrent.Executor { queuedWrites.add(it) }
        BrokerSaveManager.enqueueAutosave(prefs, snap.copy(cash = 625.0), delayedWriter) { }
        assertEquals(625.0, BrokerSaveManager.loadSnapshot(prefs, SAVE_SLOT_AUTO)!!.cash, 0.001)
        BrokerSaveManager.enqueueAutosave(prefs, snap.copy(cash = 700.0), delayedWriter) { }
        assertEquals(700.0, BrokerSaveManager.loadSnapshot(prefs, SAVE_SLOT_AUTO)!!.cash, 0.001)
        assertEquals(700.0, BrokerSaveManager.getSlotSummary(prefs, SAVE_SLOT_AUTO).cash, 0.001)
        // Simulate recreation before the queued disk writes execute.
        queuedWrites.first().run()
        assertEquals(700.0, BrokerSaveManager.loadSnapshot(prefs, SAVE_SLOT_AUTO)!!.cash, 0.001)
        BrokerSaveManager.deleteSlot(prefs, SAVE_SLOT_AUTO)
        queuedWrites.last().run()
        assertNull(BrokerSaveManager.loadSnapshot(prefs, SAVE_SLOT_AUTO))

        BrokerSaveManager.deleteSlot(prefs, 2)
        assertNull(BrokerSaveManager.loadSnapshot(prefs, 2))

        BrokerSaveManager.saveLandscapeEnabled(prefs, true)
        BrokerSaveManager.saveHapticsEnabled(prefs, false)
        assertTrue(BrokerSaveManager.loadLandscapeEnabled(prefs))
        assertFalse(BrokerSaveManager.loadHapticsEnabled(prefs))
    }

    @Test
    fun decodeSnapshot_rejectsCorruptAndMigratesLegacyTickers() {
        assertNull(decodeSnapshot(""))
        assertNull(decodeSnapshot("{not json"))
        assertNull(decodeSnapshot("""{"schema":2,"cash":-10,"assets":[]}"""))
        assertNull(decodeSnapshot("""{"schema":2,"cash":500,"assets":[]}"""))

        val legacyJson = JSONObject().apply {
            put("schema", 1)
            put("cash", 900.0)
            put("selectedTicker", "CAFÉ")
            put(
                "assets",
                JSONArray().put(
                    JSONObject().apply {
                        put("ticker", "NUBE")
                        put("sharesOwned", 2)
                        put("avgCost", 110.0)
                        put(
                            "candles",
                            JSONArray()
                                .put(JSONObject().put("o", 100.0).put("h", 105.0).put("l", 98.0).put("c", 102.0).put("v", 0.5))
                                .put(JSONObject().put("o", 102.0).put("h", 108.0).put("l", 101.0).put("c", 107.0).put("v", 0.6))
                                .put(JSONObject("""{"o":"invalid","h":108.0,"l":101.0,"c":107.0,"v":0.6}"""))
                        )
                    }
                )
            )
        }.toString()

        val migrated = decodeSnapshot(legacyJson)
        assertNotNull(migrated)
        assertEquals("CAF", migrated!!.selectedTicker)
        val hab = migrated.assets.first { it.ticker == "HAB" }
        assertEquals(2, hab.sharesOwned)
        assertEquals(2, hab.candles.size)
        val reencoded = encodeSnapshot(migrated)
        assertNotNull(decodeSnapshot(reencoded))
    }

    @Test
    fun missions_coverAllKindsAndCapStreakBonus() {
        val kindsSeen = mutableSetOf<MissionKind>()
        for (slot in 0..2) {
            for (round in 0..7) {
                val m = createMissionForSlot(slot, round)
                kindsSeen += m.kind
                assertTrue(m.target > 0)
                assertTrue(m.subtitle.isNotBlank())
            }
        }
        assertEquals(MissionKind.entries.toSet(), kindsSeen)
        assertEquals(0, missionStreakBonusPct(0))
        assertEquals(30, missionStreakBonusPct(3))
        assertEquals(50, missionStreakBonusPct(9))
    }

    @Test
    fun orderQtyOptions_containsExpectedValuesAndValidatesOnDecode() {
        assertEquals(listOf(1, 3, 5, 10, 20, 50, 100, 0), ORDER_QTY_OPTIONS)

        val baseSnapshot = GameSnapshot(
            assets = initialBrokerAssets(),
            selectedTicker = "HAB",
            cash = 1000.0,
            isPaused = false,
            speed2x = false,
            chartMode = ChartMode.CANDLES,
            showSma = true,
            candleWindow = 28,
            orderQtyMode = 20,
            turboEnabled = false,
            progress = GameProgress(),
            missionRounds = listOf(0, 0, 0),
            missions = listOf(
                createMissionForSlot(0, 0),
                createMissionForSlot(1, 0),
                createMissionForSlot(2, 0)
            ),
            winStreak = 0,
            missionStreak = 0,
            cumulativeProfit = 0.0,
            newsTicker = "",
            tickCount = 0L,
            savedAtMillis = 1_760_000_000_000L
        )

        val decoded20 = decodeSnapshot(encodeSnapshot(baseSnapshot.copy(orderQtyMode = 20)))
        val decoded100 = decodeSnapshot(encodeSnapshot(baseSnapshot.copy(orderQtyMode = 100)))
        val decodedInvalid = decodeSnapshot(encodeSnapshot(baseSnapshot.copy(orderQtyMode = 99)))
        assertEquals(20, decoded20?.orderQtyMode)
        assertEquals(100, decoded100?.orderQtyMode)
        assertEquals(1, decodedInvalid?.orderQtyMode)
    }
}
