package com.example.ui.screens.minigame

import android.content.SharedPreferences
import com.example.R
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

internal const val STARTING_CASH = 1_000.0
internal const val MAX_CANDLE_HISTORY = 48
internal const val MAX_REASONABLE_PRICE = 1_000_000.0
internal const val MAX_REASONABLE_CASH = 1_000_000_000.0
internal const val MAX_REASONABLE_SHARES = 1_000_000
internal const val DEFAULT_TICKER = "HAB"
internal val ORDER_QTY_OPTIONS = listOf(1, 3, 5, 10, 20, 50, 100, 0)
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

private val LEGACY_TICKER_MAP = mapOf(
    "CAFÉ" to "CAF",
    "CAFE" to "CAF",
    "SOLR" to "SOL",
    "NUBE" to "HAB",
    "BRIS" to "ENV"
)

internal fun migrateLegacyTicker(raw: String): String {
    val clean = raw.trim().uppercase()
    return LEGACY_TICKER_MAP[clean] ?: clean
}

internal data class CandlePoint(
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Float,
    val timestampTick: Long = 0L
) {
    val isBullish: Boolean get() = close >= open
    val changePct: Double get() = if (open > 0.0) ((close - open) / open) * 100.0 else 0.0
}

internal data class SimAsset(
    val ticker: String,
    val nameRes: Int,
    val basePrice: Double,
    val volatility: Double,
    val candles: List<CandlePoint>,
    val sharesOwned: Int = 0,
    val avgCost: Double = 0.0,
    val sectorRes: Int = R.string.game_sector_agro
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
    val avgVolume: Float get() = if (candles.isEmpty()) 0f else candles.map { it.volume }.average().toFloat()
}

internal fun maxAffordableShares(cash: Double, asset: SimAsset): Int {
    val ask = asset.askPrice
    if (!cash.isFinite() || cash <= 0.0 || !ask.isFinite() || ask <= 0.0) return 0
    val headroom = (MAX_REASONABLE_SHARES - asset.sharesOwned).coerceAtLeast(0)
    return kotlin.math.floor(cash / ask).toInt().coerceIn(0, headroom)
}

internal fun computeBuyCost(asset: SimAsset, count: Int): Double =
    if (count <= 0) 0.0 else asset.askPrice * count

internal data class SellExecution(
    val realizedPnl: Double,
    val finalProceeds: Double
)

internal fun computeSellExecution(
    asset: SimAsset,
    count: Int,
    turboActive: Boolean,
    profitBoostActive: Boolean
): SellExecution {
    val costBasis = asset.avgCost * count
    val rawProceeds = asset.bidPrice * count
    var realizedPnl = rawProceeds - costBasis
    if (turboActive) realizedPnl *= 1.5
    if (realizedPnl > 0.0 && profitBoostActive) realizedPnl *= 1.15
    val finalProceeds = (costBasis + realizedPnl).coerceAtLeast(0.0)
    return SellExecution(realizedPnl = realizedPnl, finalProceeds = finalProceeds)
}

internal fun computeSma(candles: List<CandlePoint>, period: Int = 5): List<Double?> {
    if (candles.isEmpty() || period <= 0) return emptyList()
    return candles.indices.map { idx ->
        if (idx + 1 < period) {
            null
        } else {
            var sum = 0.0
            for (j in (idx - period + 1)..idx) {
                sum += candles[j].close
            }
            sum / period
        }
    }
}

internal fun computeEma(candles: List<CandlePoint>, period: Int = 5): List<Double?> {
    if (candles.isEmpty() || period <= 0) return emptyList()
    val k = 2.0 / (period + 1)
    val result = ArrayList<Double?>(candles.size)
    var ema = candles.first().close
    candles.forEachIndexed { idx, c ->
        ema = if (idx == 0) c.close else c.close * k + ema * (1.0 - k)
        result += if (idx + 1 < period) null else ema
    }
    return result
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
    PORTFOLIO_GOAL,
    SECTOR_DIVERSIFY,
    HIGH_VOL_TRADE
}

internal data class BrokerMission(
    val id: Int,
    val kind: MissionKind,
    val title: String,
    val target: Int,
    val progress: Int,
    val xpReward: Int,
    val cashReward: Int,
    val subtitle: String = ""
) {
    val isDone: Boolean get() = progress >= target
    val isAlmostDone: Boolean get() = !isDone && fraction >= 0.7f
    val fraction: Float get() = if (target > 0) (progress.toFloat() / target).coerceIn(0f, 1f) else 1f
}

internal fun missionStreakBonusPct(missionStreak: Int): Int =
    (missionStreak.coerceAtLeast(0) * 10).coerceAtMost(50)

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

internal data class GameSnapshot(
    val assets: List<SimAsset>,
    val selectedTicker: String,
    val cash: Double,
    val isPaused: Boolean,
    val speed2x: Boolean,
    val chartMode: ChartMode,
    val showSma: Boolean,
    val candleWindow: Int,
    val orderQtyMode: Int,
    val turboEnabled: Boolean,
    val progress: GameProgress,
    val missionRounds: List<Int>,
    val missions: List<BrokerMission>,
    val winStreak: Int,
    val missionStreak: Int,
    val cumulativeProfit: Double,
    val newsTicker: String,
    val tickCount: Long,
    val savedAtMillis: Long
) {
    val investedValue: Double get() = assets.sumOf { it.sharesOwned * it.currentPrice }
    val totalPortfolio: Double get() = cash + investedValue
    val heldAssetsCount: Int get() = assets.count { it.sharesOwned > 0 }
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
            .takeIf { it.isFinite() }
            ?.coerceAtLeast(STARTING_CASH) ?: STARTING_CASH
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
    var xp = progress.xp + gainedXp.coerceAtLeast(0)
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
    val kindIndex = (slotId + round * 3) % 8
    return when (kindIndex) {
        0 -> BrokerMission(
            id = slotId * 100 + round,
            kind = MissionKind.EXECUTE_TRADES,
            title = "Ejecuta ${2 + scale} operaciones",
            subtitle = "Compra o vende en cualquier mercado cubano",
            target = 2 + scale,
            progress = 0,
            xpReward = 40 + round * 10,
            cashReward = 30 + round * 15
        )
        1 -> BrokerMission(
            id = slotId * 100 + round,
            kind = MissionKind.WINNING_SELL,
            title = "Cierra ${1 + round / 3} venta en verde",
            subtitle = "Vende por encima de tu precio promedio",
            target = 1 + round / 3,
            progress = 0,
            xpReward = 55 + round * 10,
            cashReward = 45 + round * 15
        )
        2 -> BrokerMission(
            id = slotId * 100 + round,
            kind = MissionKind.HOLD_TWO_ASSETS,
            title = "Mantén 2 activos a la vez",
            subtitle = "Equilibra riesgo entre dos tickers",
            target = 2,
            progress = 0,
            xpReward = 45 + round * 8,
            cashReward = 35 + round * 10
        )
        3 -> BrokerMission(
            id = slotId * 100 + round,
            kind = MissionKind.PROFIT_TARGET,
            title = "Suma +\$${20 * scale} en ventas ganadoras",
            subtitle = "Aprovecha picos de noticia y tendencia",
            target = 20 * scale,
            progress = 0,
            xpReward = 65 + round * 12,
            cashReward = 55 + round * 18
        )
        4 -> BrokerMission(
            id = slotId * 100 + round,
            kind = MissionKind.WIN_STREAK,
            title = "Racha de ${2 + (round / 4)} aciertos seguidos",
            subtitle = "Evita cerrar ventas en negativo",
            target = 2 + (round / 4),
            progress = 0,
            xpReward = 70 + round * 12,
            cashReward = 60 + round * 20
        )
        5 -> BrokerMission(
            id = slotId * 100 + round,
            kind = MissionKind.SECTOR_DIVERSIFY,
            title = "Diversifica en 3 sectores cubanos",
            subtitle = "Ej. Turismo, Agro, Energía o Logística",
            target = 3,
            progress = 0,
            xpReward = 75 + round * 12,
            cashReward = 65 + round * 18
        )
        6 -> BrokerMission(
            id = slotId * 100 + round,
            kind = MissionKind.HIGH_VOL_TRADE,
            title = "Opera tras ${1 + round / 4} noticia del mercado",
            subtitle = "Reacciona rápido cuando sale un titular",
            target = 1 + round / 4,
            progress = 0,
            xpReward = 60 + round * 10,
            cashReward = 50 + round * 15
        )
        else -> BrokerMission(
            id = slotId * 100 + round,
            kind = MissionKind.PORTFOLIO_GOAL,
            title = "Lleva tu patrimonio a \$${1_060 + round * 55}",
            subtitle = "Combina efectivo y posiciones abiertas",
            target = 1_060 + round * 55,
            progress = STARTING_CASH.toInt(),
            xpReward = 80 + round * 15,
            cashReward = 75 + round * 20
        )
    }
}

internal fun initialBrokerAssets(): List<SimAsset> = listOf(
    SimAsset("HAB", R.string.game_asset_hab, 128.0, 0.070, seedCandles(128.0, 0.050, 1), sectorRes = R.string.game_sector_turismo),
    SimAsset("TAB", R.string.game_asset_tab, 74.0, 0.064, seedCandles(74.0, 0.046, 2), sectorRes = R.string.game_sector_agro),
    SimAsset("CAF", R.string.game_asset_caf, 42.0, 0.058, seedCandles(42.0, 0.044, 3), sectorRes = R.string.game_sector_agro),
    SimAsset("AZÚ", R.string.game_asset_azu, 31.0, 0.068, seedCandles(31.0, 0.052, 4), sectorRes = R.string.game_sector_industria),
    SimAsset("SOL", R.string.game_asset_sol, 88.0, 0.082, seedCandles(88.0, 0.058, 5), sectorRes = R.string.game_sector_energia),
    SimAsset("ENV", R.string.game_asset_env, 24.0, 0.092, seedCandles(24.0, 0.064, 6), sectorRes = R.string.game_sector_logistica)
)

internal fun newsResForAsset(ticker: String, bullish: Boolean): Int = when (migrateLegacyTicker(ticker)) {
    "HAB" -> if (bullish) R.string.game_news_hab_up else R.string.game_news_hab_down
    "TAB" -> if (bullish) R.string.game_news_tab_up else R.string.game_news_tab_down
    "CAF" -> if (bullish) R.string.game_news_caf_up else R.string.game_news_caf_down
    "AZÚ" -> if (bullish) R.string.game_news_azu_up else R.string.game_news_azu_down
    "SOL" -> if (bullish) R.string.game_news_sol_up else R.string.game_news_sol_down
    "ENV" -> if (bullish) R.string.game_news_env_up else R.string.game_news_env_down
    else -> if (bullish) R.string.game_news_surge else R.string.game_news_dip
}

private fun seedCandles(base: Double, vol: Double, seed: Int): List<CandlePoint> {
    val rng = Random(seed * 997 + 17)
    val list = mutableListOf<CandlePoint>()
    var open = base
    for (i in 0 until 28) {
        val drift = (base - open) * 0.09
        val move = (rng.nextDouble() - 0.5) * 2.0 * vol * open + drift
        val close = (open + move).coerceIn(base * 0.45, base * 2.2)
        val wickUp = abs(move) * (0.35 + rng.nextDouble() * 0.7) + open * vol * 0.25
        val wickDown = abs(move) * (0.35 + rng.nextDouble() * 0.7) + open * vol * 0.25
        val high = max(open, close) + wickUp
        val low = (min(open, close) - wickDown).coerceAtLeast(base * 0.2)
        val volBar = (0.3f + (abs(move) / (open * vol)).toFloat() * 0.7f).coerceIn(0.15f, 1.0f)
        list += CandlePoint(open, high, low, close, volBar, timestampTick = i.toLong() - 27L)
        open = close
    }
    return list
}

internal fun nextCandleFor(
    asset: SimAsset,
    rng: Random,
    catalystDirection: Double?,
    shieldActive: Boolean,
    tickIndex: Long = 0L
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
        rng.nextFloat() * 0.18f + if (catalystDirection != null) 0.22f else 0f).coerceIn(0.15f, 1.0f)
    return CandlePoint(open, high, low, close, volume, timestampTick = tickIndex) to shielded
}
