package com.example.ui.screens.minigame

import android.content.SharedPreferences
import com.example.R
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

internal const val STARTING_CASH = 1_000.0
internal const val MAX_CANDLE_HISTORY = 32
internal const val GAME_PREFS_NAME = "elcambio_game_prefs"
internal const val KEY_SEEN_TUTORIAL = "seen_tutorial"
private const val KEY_LEVEL = "broker_level"
private const val KEY_XP = "broker_xp"
private const val KEY_SP = "broker_skill_points"
private const val KEY_SKILLS = "broker_unlocked_skills"
private const val KEY_COMPLETED_MISSIONS = "broker_completed_missions"
private const val KEY_TOTAL_TRADES = "broker_total_trades"
private const val KEY_WINNING_TRADES = "broker_winning_trades"
private const val KEY_BEST_PORTFOLIO = "broker_best_portfolio"

internal data class CandlePoint(
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Float
) {
    val isBullish: Boolean get() = close >= open
}

internal data class SimAsset(
    val ticker: String,
    val nameRes: Int,
    val basePrice: Double,
    val volatility: Double,
    val candles: List<CandlePoint>,
    val sharesOwned: Int = 0,
    val avgCost: Double = 0.0
) {
    val currentPrice: Double get() = candles.lastOrNull()?.close ?: basePrice
    val prevPrice: Double get() = if (candles.size >= 2) candles[candles.lastIndex - 1].close else basePrice
    val delta: Double get() = currentPrice - prevPrice
    val deltaPct: Double get() = if (prevPrice > 0.0) (delta / prevPrice) * 100.0 else 0.0
    val bidPrice: Double get() = currentPrice * 0.9985
    val askPrice: Double get() = currentPrice * 1.0015
    val sessionHigh: Double get() = candles.maxOfOrNull { it.high } ?: currentPrice
    val sessionLow: Double get() = candles.minOfOrNull { it.low } ?: currentPrice
    val prices: List<Double> get() = candles.map { it.close }
}

internal enum class BrokerTab { MARKET, MISSIONS, SKILLS }

internal enum class ChartMode { CANDLES, LINE }

internal enum class BrokerSkill(
    val id: String,
    val titleRes: Int,
    val descRes: Int,
    val costSp: Int
) {
    NEWS_RADAR("news_radar", R.string.game_skill_radar_title, R.string.game_skill_radar_desc, 1),
    STOP_LOSS_SHIELD("stop_loss_shield", R.string.game_skill_shield_title, R.string.game_skill_shield_desc, 1),
    PROFIT_BOOST("profit_boost", R.string.game_skill_boost_title, R.string.game_skill_boost_desc, 1),
    TURBO_15X("turbo_15x", R.string.game_skill_turbo_title, R.string.game_skill_turbo_desc, 2)
}

internal enum class MissionKind {
    EXECUTE_TRADES,
    WINNING_SELL,
    HOLD_TWO_ASSETS,
    PROFIT_TARGET,
    WIN_STREAK,
    PORTFOLIO_GOAL
}

internal data class BrokerMission(
    val id: Int,
    val kind: MissionKind,
    val title: String,
    val target: Int,
    val progress: Int,
    val xpReward: Int,
    val cashReward: Int
) {
    val isDone: Boolean get() = progress >= target
    val fraction: Float get() = if (target > 0) (progress.toFloat() / target).coerceIn(0f, 1f) else 1f
}

internal data class RadarForecast(
    val ticker: String,
    val directionUp: Boolean
)

internal data class TradeFeedback(
    val id: Long,
    val message: String,
    val isPositive: Boolean
)

internal data class GameProgress(
    val level: Int = 1,
    val xp: Int = 0,
    val skillPoints: Int = 1,
    val unlockedSkills: Set<String> = emptySet(),
    val completedMissions: Int = 0,
    val totalTrades: Int = 0,
    val winningTrades: Int = 0,
    val bestPortfolio: Double = STARTING_CASH
) {
    val xpNeeded: Int get() = xpForNextLevel(level)
    val xpFraction: Float get() = (xp.toFloat() / xpNeeded).coerceIn(0f, 1f)
    fun hasSkill(skill: BrokerSkill): Boolean = skill.id in unlockedSkills
}

internal fun xpForNextLevel(level: Int): Int = 100 + (level - 1) * 55

internal fun loadGameProgress(prefs: SharedPreferences): GameProgress {
    val rawSkills = prefs.getStringSet(KEY_SKILLS, emptySet())?.toSet().orEmpty()
    return GameProgress(
        level = prefs.getInt(KEY_LEVEL, 1).coerceAtLeast(1),
        xp = prefs.getInt(KEY_XP, 0).coerceAtLeast(0),
        skillPoints = prefs.getInt(KEY_SP, 1).coerceAtLeast(0),
        unlockedSkills = rawSkills,
        completedMissions = prefs.getInt(KEY_COMPLETED_MISSIONS, 0).coerceAtLeast(0),
        totalTrades = prefs.getInt(KEY_TOTAL_TRADES, 0).coerceAtLeast(0),
        winningTrades = prefs.getInt(KEY_WINNING_TRADES, 0).coerceAtLeast(0),
        bestPortfolio = prefs.getFloat(KEY_BEST_PORTFOLIO, STARTING_CASH.toFloat()).toDouble()
            .coerceAtLeast(STARTING_CASH)
    )
}

internal fun saveGameProgress(prefs: SharedPreferences, progress: GameProgress) {
    prefs.edit()
        .putInt(KEY_LEVEL, progress.level)
        .putInt(KEY_XP, progress.xp)
        .putInt(KEY_SP, progress.skillPoints)
        .putStringSet(KEY_SKILLS, progress.unlockedSkills)
        .putInt(KEY_COMPLETED_MISSIONS, progress.completedMissions)
        .putInt(KEY_TOTAL_TRADES, progress.totalTrades)
        .putInt(KEY_WINNING_TRADES, progress.winningTrades)
        .putFloat(KEY_BEST_PORTFOLIO, progress.bestPortfolio.toFloat())
        .apply()
}

internal fun applyXp(progress: GameProgress, gainedXp: Int): Pair<GameProgress, Boolean> {
    var lvl = progress.level
    var xp = progress.xp + gainedXp
    var sp = progress.skillPoints
    var leveledUp = false
    while (xp >= xpForNextLevel(lvl)) {
        xp -= xpForNextLevel(lvl)
        lvl += 1
        sp += 1
        leveledUp = true
    }
    return progress.copy(level = lvl, xp = xp, skillPoints = sp) to leveledUp
}

internal fun createMissionForSlot(slotId: Int, round: Int): BrokerMission {
    val scale = 1 + round / 2
    return when ((slotId + round) % 6) {
        0 -> BrokerMission(
            id = slotId * 100 + round,
            kind = MissionKind.EXECUTE_TRADES,
            title = "Ejecuta ${2 + scale} operaciones",
            target = 2 + scale,
            progress = 0,
            xpReward = 40 + round * 10,
            cashReward = 30 + round * 15
        )
        1 -> BrokerMission(
            id = slotId * 100 + round,
            kind = MissionKind.WINNING_SELL,
            title = "Cierra ${1 + round / 3} venta en ganancia",
            target = 1 + round / 3,
            progress = 0,
            xpReward = 55 + round * 10,
            cashReward = 45 + round * 15
        )
        2 -> BrokerMission(
            id = slotId * 100 + round,
            kind = MissionKind.HOLD_TWO_ASSETS,
            title = "Diversifica en 2 activos a la vez",
            target = 2,
            progress = 0,
            xpReward = 45 + round * 8,
            cashReward = 35 + round * 10
        )
        3 -> BrokerMission(
            id = slotId * 100 + round,
            kind = MissionKind.PROFIT_TARGET,
            title = "Gana +\$${20 * scale} acumulados en ventas",
            target = 20 * scale,
            progress = 0,
            xpReward = 65 + round * 12,
            cashReward = 55 + round * 18
        )
        4 -> BrokerMission(
            id = slotId * 100 + round,
            kind = MissionKind.WIN_STREAK,
            title = "Logra racha de ${2 + (round / 4)} aciertos",
            target = 2 + (round / 4),
            progress = 0,
            xpReward = 70 + round * 12,
            cashReward = 60 + round * 20
        )
        else -> BrokerMission(
            id = slotId * 100 + round,
            kind = MissionKind.PORTFOLIO_GOAL,
            title = "Lleva tu patrimonio a \$${1_060 + round * 55}",
            target = 1_060 + round * 55,
            progress = STARTING_CASH.toInt(),
            xpReward = 80 + round * 15,
            cashReward = 75 + round * 20
        )
    }
}

internal fun initialBrokerAssets(): List<SimAsset> = listOf(
    SimAsset("CAFÉ", R.string.game_asset_cafe, 42.0, 0.06, seedCandles(42.0, 0.048, 1)),
    SimAsset("SOLR", R.string.game_asset_solr, 85.0, 0.08, seedCandles(85.0, 0.058, 2)),
    SimAsset("NUBE", R.string.game_asset_nube, 128.0, 0.072, seedCandles(128.0, 0.052, 3)),
    SimAsset("BRIS", R.string.game_asset_bris, 24.0, 0.09, seedCandles(24.0, 0.065, 4))
)

private fun seedCandles(base: Double, vol: Double, seed: Int): List<CandlePoint> {
    val rng = Random(seed * 997 + 17)
    val list = mutableListOf<CandlePoint>()
    var open = base
    repeat(22) {
        val drift = (base - open) * 0.09
        val move = (rng.nextDouble() - 0.5) * 2.0 * vol * open + drift
        val close = (open + move).coerceIn(base * 0.45, base * 2.2)
        val wickUp = abs(move) * (0.35 + rng.nextDouble() * 0.7) + open * vol * 0.25
        val wickDown = abs(move) * (0.35 + rng.nextDouble() * 0.7) + open * vol * 0.25
        val high = max(open, close) + wickUp
        val low = (min(open, close) - wickDown).coerceAtLeast(base * 0.2)
        val volBar = (0.3f + (abs(move) / (open * vol)).toFloat() * 0.7f).coerceIn(0.15f, 1.0f)
        list += CandlePoint(open, high, low, close, volBar)
        open = close
    }
    return list
}

internal fun nextCandleFor(
    asset: SimAsset,
    rng: Random,
    catalystDirection: Double?,
    shieldActive: Boolean
): Pair<CandlePoint, Boolean> {
    val open = asset.currentPrice
    val reversion = (asset.basePrice - open) * 0.04
    var delta = (rng.nextDouble() - 0.5) * 2.0 * asset.volatility * open + reversion
    if (catalystDirection != null) {
        delta += catalystDirection * asset.volatility * 1.75 * open
    }
    var shielded = false
    if (shieldActive && asset.sharesOwned > 0 && delta < -open * 0.045) {
        delta = -open * 0.045
        shielded = true
    }
    val close = (open + delta).coerceIn(max(2.0, asset.basePrice * 0.22), asset.basePrice * 3.6)
    val body = abs(close - open)
    val wickUp = body * (0.28 + rng.nextDouble() * 0.85) + open * asset.volatility * 0.18
    val wickDown = body * (0.28 + rng.nextDouble() * 0.85) + open * asset.volatility * 0.18
    val high = max(open, close) + wickUp
    val low = (min(open, close) - wickDown).coerceAtLeast(max(1.0, asset.basePrice * 0.15))
    val volume = (0.22f + (body / max(0.01, open * asset.volatility)).toFloat() * 0.72f +
        rng.nextFloat() * 0.18f).coerceIn(0.15f, 1.0f)
    return CandlePoint(open, high, low, close, volume) to shielded
}
