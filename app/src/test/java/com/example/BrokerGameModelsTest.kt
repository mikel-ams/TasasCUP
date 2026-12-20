package com.example

import com.example.ui.screens.minigame.GameProgress
import com.example.ui.screens.minigame.SimAsset
import com.example.ui.screens.minigame.applyXp
import com.example.ui.screens.minigame.createMissionForSlot
import com.example.ui.screens.minigame.initialBrokerAssets
import com.example.ui.screens.minigame.nextCandleFor
import com.example.ui.screens.minigame.xpForNextLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BrokerGameModelsTest {

    @Test
    fun applyXp_levelsUpAndGrantsSkillPoint() {
        val start = GameProgress(level = 1, xp = 80, skillPoints = 1)
        val (updated, leveledUp) = applyXp(start, gainedXp = 35)
        assertTrue(leveledUp)
        assertEquals(2, updated.level)
        assertEquals(115 - xpForNextLevel(1), updated.xp)
        assertEquals(2, updated.skillPoints)
    }

    @Test
    fun applyXp_withoutThresholdDoesNotLevelUp() {
        val start = GameProgress(level = 2, xp = 10, skillPoints = 0)
        val (updated, leveledUp) = applyXp(start, gainedXp = 25)
        assertFalse(leveledUp)
        assertEquals(2, updated.level)
        assertEquals(35, updated.xp)
        assertEquals(0, updated.skillPoints)
    }

    @Test
    fun nextCandleFor_shieldCapsSharpDropWhenOwningShares() {
        val asset = initialBrokerAssets().first().copy(sharesOwned = 3, avgCost = 50.0)
        val basePrice = asset.currentPrice
        val (candle, shielded) = nextCandleFor(
            asset = asset,
            rng = Random(42),
            catalystDirection = -1.0,
            shieldActive = true
        )
        assertTrue(shielded)
        assertTrue(candle.close >= basePrice * 0.954)
        assertTrue(candle.high >= maxOf(candle.open, candle.close))
        assertTrue(candle.low <= minOf(candle.open, candle.close))
    }

    @Test
    fun nextCandleFor_withoutSharesDoesNotTriggerShield() {
        val asset = initialBrokerAssets().first().copy(sharesOwned = 0)
        val (_, shielded) = nextCandleFor(
            asset = asset,
            rng = Random(42),
            catalystDirection = -1.0,
            shieldActive = true
        )
        assertFalse(shielded)
    }

    @Test
    fun createMissionForSlot_producesUniqueScaledMissions() {
        val m0 = createMissionForSlot(0, 0)
        val m1 = createMissionForSlot(0, 1)
        assertTrue(m0.id != m1.id)
        assertTrue(m0.target > 0)
        assertTrue(m0.xpReward > 0)
        assertTrue(m0.cashReward > 0)
        assertTrue(m1.xpReward >= m0.xpReward)
    }
}
