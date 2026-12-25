package com.example.ui.screens.minigame

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

internal const val SAVE_SLOT_AUTO = 0
internal const val MANUAL_SAVE_SLOT_COUNT = 3
internal val MANUAL_SAVE_SLOTS: List<Int> = (1..MANUAL_SAVE_SLOT_COUNT).toList()

internal const val KEY_LANDSCAPE_MODE = "broker_landscape_mode"
internal const val KEY_HAPTICS_ENABLED = "broker_haptics_enabled"
internal const val KEY_SHOW_SMA = "broker_show_sma"
internal const val KEY_CANDLE_WINDOW = "broker_candle_window"
internal const val KEY_PORTFOLIO_EXPANDED = "broker_portfolio_expanded"
private const val KEY_SAVE_PREFIX = "broker_save_slot_"
private const val SAVE_SCHEMA_VERSION = 2
private val SAVE_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.forLanguageTag("es"))

internal data class SaveSlotSummary(
    val slotId: Int,
    val isOccupied: Boolean,
    val isCorrupted: Boolean,
    val savedAtMillis: Long = 0L,
    val portfolioValue: Double = 0.0,
    val cash: Double = 0.0,
    val level: Int = 1,
    val selectedTicker: String = DEFAULT_TICKER,
    val heldAssetsCount: Int = 0,
    val completedMissions: Int = 0,
    val winStreak: Int = 0
) {
    val formattedTimestamp: String
        get() = if (savedAtMillis > 0L) {
            runCatching {
                Instant.ofEpochMilli(savedAtMillis).let { it.atZone(com.example.util.HavanaTime.displayZoneFor(it)) }.format(SAVE_TIME_FORMATTER)
            }.getOrDefault("--/-- --:--")
        } else {
            "--/-- --:--"
        }
}

internal object BrokerSaveManager {
    private val saveLock = Any()
    private val autoWriter = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val pendingLock = Any()
    private class PendingAutosave(val snapshot: GameSnapshot, val onFailure: () -> Unit)
    private val pending = mutableMapOf<SharedPreferences, PendingAutosave>()
    private val scheduled = mutableSetOf<SharedPreferences>()

    /** Keep only the latest pending capture, with at most one writer task per preferences file. */
    fun enqueueAutosave(
        prefs: SharedPreferences,
        snapshot: GameSnapshot,
        writer: java.util.concurrent.Executor = autoWriter,
        onFailure: () -> Unit
    ) {
        val shouldSchedule = synchronized(pendingLock) {
            pending[prefs] = PendingAutosave(snapshot, onFailure)
            scheduled.add(prefs)
        }
        if (!shouldSchedule) return
        try {
            writer.execute {
                while (true) {
                    val failure = synchronized(saveLock) {
                        val capture = synchronized(pendingLock) {
                            pending[prefs].also {
                                if (it == null) scheduled.remove(prefs)
                            }
                        } ?: return@execute
                        val written = writeSnapshot(prefs, SAVE_SLOT_AUTO, capture.snapshot)
                        val stop = synchronized(pendingLock) {
                            if (pending[prefs] === capture) {
                                if (written) pending.remove(prefs)
                                else scheduled.remove(prefs)
                                !written
                            } else false
                        }
                        if (written) null else capture to stop
                    }
                    if (failure != null) {
                        failure.first.onFailure()
                        if (failure.second) return@execute
                    }
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            synchronized(pendingLock) { scheduled.remove(prefs) }
            onFailure()
        }
    }

    private fun slotKey(slotId: Int): String = "$KEY_SAVE_PREFIX$slotId"

    fun loadLandscapeEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_LANDSCAPE_MODE, false)

    fun saveLandscapeEnabled(prefs: SharedPreferences, enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LANDSCAPE_MODE, enabled).apply()
    }

    fun loadHapticsEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_HAPTICS_ENABLED, true)

    fun saveHapticsEnabled(prefs: SharedPreferences, enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTICS_ENABLED, enabled).apply()
    }

    fun loadShowSma(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SHOW_SMA, true)

    fun saveShowSma(prefs: SharedPreferences, enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_SMA, enabled).apply()
    }

    fun loadCandleWindow(prefs: SharedPreferences): Int =
        prefs.getInt(KEY_CANDLE_WINDOW, 28).let { if (it in setOf(16, 28, 40)) it else 28 }

    fun saveCandleWindow(prefs: SharedPreferences, window: Int) {
        val safe = if (window in setOf(16, 28, 40)) window else 28
        prefs.edit().putInt(KEY_CANDLE_WINDOW, safe).apply()
    }

    fun loadPortfolioExpanded(prefs: SharedPreferences, defaultValue: Boolean): Boolean =
        if (prefs.contains(KEY_PORTFOLIO_EXPANDED)) prefs.getBoolean(KEY_PORTFOLIO_EXPANDED, defaultValue) else defaultValue

    fun savePortfolioExpanded(prefs: SharedPreferences, expanded: Boolean) {
        prefs.edit().putBoolean(KEY_PORTFOLIO_EXPANDED, expanded).apply()
    }

    private fun writeSnapshot(prefs: SharedPreferences, slotId: Int, snapshot: GameSnapshot): Boolean =
        runCatching {
            val encoded = encodeSnapshot(snapshot)
            prefs.edit().putString(slotKey(slotId), encoded).commit()
        }.getOrDefault(false)

    fun saveSnapshot(prefs: SharedPreferences, slotId: Int, snapshot: GameSnapshot): Boolean = synchronized(saveLock) {
        if (slotId == SAVE_SLOT_AUTO) synchronized(pendingLock) { pending.remove(prefs) }
        writeSnapshot(prefs, slotId, snapshot)
    }

    private fun pendingSnapshot(prefs: SharedPreferences, slotId: Int): GameSnapshot? =
        if (slotId == SAVE_SLOT_AUTO) synchronized(pendingLock) { pending[prefs]?.snapshot } else null

    fun loadSnapshot(prefs: SharedPreferences, slotId: Int): GameSnapshot? {
        pendingSnapshot(prefs, slotId)?.let { return it }
        val raw = prefs.getString(slotKey(slotId), null) ?: return null
        return decodeSnapshot(raw)
    }

    fun deleteSlot(prefs: SharedPreferences, slotId: Int) = synchronized(saveLock) {
        if (slotId == SAVE_SLOT_AUTO) synchronized(pendingLock) { pending.remove(prefs) }
        prefs.edit().remove(slotKey(slotId)).apply()
    }

    fun getSlotSummary(prefs: SharedPreferences, slotId: Int): SaveSlotSummary {
        val decoded = pendingSnapshot(prefs, slotId) ?: run {
            val raw = prefs.getString(slotKey(slotId), null)
            if (raw.isNullOrBlank()) {
                return SaveSlotSummary(slotId = slotId, isOccupied = false, isCorrupted = false)
            }
            decodeSnapshot(raw)
                ?: return SaveSlotSummary(slotId = slotId, isOccupied = true, isCorrupted = true)
        }
        return SaveSlotSummary(
            slotId = slotId,
            isOccupied = true,
            isCorrupted = false,
            savedAtMillis = decoded.savedAtMillis,
            portfolioValue = decoded.totalPortfolio,
            cash = decoded.cash,
            level = decoded.progress.level,
            selectedTicker = decoded.selectedTicker,
            heldAssetsCount = decoded.heldAssetsCount,
            completedMissions = decoded.progress.completedMissions,
            winStreak = decoded.winStreak
        )
    }

    fun listAllSummaries(prefs: SharedPreferences): List<SaveSlotSummary> =
        (listOf(SAVE_SLOT_AUTO) + MANUAL_SAVE_SLOTS).map { id -> getSlotSummary(prefs, id) }
}

internal fun encodeSnapshot(snapshot: GameSnapshot): String {
    val root = JSONObject()
    root.put("schema", SAVE_SCHEMA_VERSION)
    root.put("savedAtMillis", snapshot.savedAtMillis)
    root.put("selectedTicker", snapshot.selectedTicker)
    root.put(
        "cash",
        snapshot.cash.takeIf { it.isFinite() && it >= 0.0 }?.coerceAtMost(MAX_REASONABLE_CASH) ?: STARTING_CASH
    )
    root.put("isPaused", snapshot.isPaused)
    root.put("speed2x", snapshot.speed2x)
    root.put("chartMode", snapshot.chartMode.name)
    root.put("showSma", snapshot.showSma)
    root.put("candleWindow", snapshot.candleWindow)
    root.put("orderQtyMode", snapshot.orderQtyMode)
    root.put("turboEnabled", snapshot.turboEnabled)
    root.put("winStreak", snapshot.winStreak.coerceAtLeast(0))
    root.put("missionStreak", snapshot.missionStreak.coerceAtLeast(0))
    root.put(
        "cumulativeProfit",
        snapshot.cumulativeProfit.takeIf { it.isFinite() && it >= 0.0 }?.coerceAtMost(MAX_REASONABLE_CASH) ?: 0.0
    )
    root.put("newsTicker", snapshot.newsTicker)
    root.put("tickCount", snapshot.tickCount.coerceAtLeast(0L))
    if (snapshot.activeSkillRemainingTicks.isNotEmpty()) {
        val activeObj = JSONObject()
        snapshot.activeSkillRemainingTicks.forEach { (id, ticks) ->
            if (ticks > 0) activeObj.put(id, ticks)
        }
        root.put("activeSkillRemainingTicks", activeObj)
    }
    if (snapshot.activeSkillCooldownTicks.isNotEmpty()) {
        val cdObj = JSONObject()
        snapshot.activeSkillCooldownTicks.forEach { (id, ticks) ->
            if (ticks > 0) cdObj.put(id, ticks)
        }
        root.put("activeSkillCooldownTicks", cdObj)
    }

    val progressObj = JSONObject().apply {
        put("level", snapshot.progress.level.coerceIn(1, 999))
        put("xp", snapshot.progress.xp.coerceAtLeast(0))
        put("skillPoints", snapshot.progress.skillPoints.coerceIn(0, 999))
        put("completedMissions", snapshot.progress.completedMissions.coerceAtLeast(0))
        put("totalTrades", snapshot.progress.totalTrades.coerceAtLeast(0))
        put("winningTrades", snapshot.progress.winningTrades.coerceAtLeast(0))
        put(
            "bestPortfolio",
            snapshot.progress.bestPortfolio
                .takeIf { it.isFinite() && it >= STARTING_CASH }
                ?.coerceAtMost(MAX_REASONABLE_CASH) ?: STARTING_CASH
        )
        put("skills", JSONArray(snapshot.progress.unlockedSkills.toList()))
    }
    root.put("progress", progressObj)

    root.put("missionRounds", JSONArray(snapshot.missionRounds))

    val missionsArr = JSONArray()
    snapshot.missions.forEach { m ->
        missionsArr.put(
            JSONObject().apply {
                put("id", m.id)
                put("kind", m.kind.name)
                put("title", m.title)
                put("subtitle", m.subtitle)
                put("target", m.target.coerceAtLeast(1))
                put("progress", m.progress.coerceAtLeast(0))
                put("xpReward", m.xpReward.coerceAtLeast(0))
                put("cashReward", m.cashReward.coerceAtLeast(0))
                put("isSide", m.isSide)
            }
        )
    }
    root.put("missions", missionsArr)

    val assetsArr = JSONArray()
    snapshot.assets.forEach { a ->
        val candlesArr = JSONArray()
        a.candles.takeLast(MAX_CANDLE_HISTORY).forEach { c ->
            candlesArr.put(
                JSONObject().apply {
                    put("o", c.open)
                    put("h", c.high)
                    put("l", c.low)
                    put("c", c.close)
                    put("v", c.volume.toDouble())
                    put("t", c.timestampTick)
                }
            )
        }
        assetsArr.put(
            JSONObject().apply {
                put("ticker", a.ticker)
                put("sharesOwned", a.sharesOwned.coerceIn(0, MAX_REASONABLE_SHARES))
                put(
                    "avgCost",
                    a.avgCost.takeIf { it.isFinite() && it >= 0.0 }?.coerceAtMost(MAX_REASONABLE_PRICE) ?: 0.0
                )
                put("candles", candlesArr)
            }
        )
    }
    root.put("assets", assetsArr)
    return root.toString()
}

internal fun decodeSnapshot(rawJson: String): GameSnapshot? {
    return runCatching {
        if (rawJson.isBlank() || rawJson.length > 250_000) return@runCatching null
        val root = JSONObject(rawJson)
        val schema = root.optInt("schema", 0)
        // CEO-031: rechazar esquemas futuros que esta versión no sabe interpretar
        if (schema < 1 || schema > SAVE_SCHEMA_VERSION) return@runCatching null

        val cash = root.optDouble("cash", Double.NaN)
        if (!cash.isFinite() || cash < 0.0 || cash > MAX_REASONABLE_CASH) return@runCatching null

        val savedAtMillis = root.optLong("savedAtMillis", 0L).coerceAtLeast(0L)
        val baseCatalog = initialBrokerAssets()
        val catalogByTicker = baseCatalog.associateBy { it.ticker }

        val parsedPositions = mutableMapOf<String, Pair<Int, Double>>()
        val parsedCandles = mutableMapOf<String, List<CandlePoint>>()
        val assetsArr = root.optJSONArray("assets") ?: return@runCatching null
        for (i in 0 until assetsArr.length()) {
            val obj = assetsArr.optJSONObject(i) ?: continue
            val ticker = migrateLegacyTicker(obj.optString("ticker", ""))
            if (ticker !in catalogByTicker) continue
            val shares = obj.optInt("sharesOwned", 0).coerceIn(0, MAX_REASONABLE_SHARES)
            val avgCost = obj.optDouble("avgCost", 0.0)
                .takeIf { it.isFinite() && it >= 0.0 && it <= MAX_REASONABLE_PRICE } ?: 0.0
            val candlesJson = obj.optJSONArray("candles")
            val validCandles = mutableListOf<CandlePoint>()
            if (candlesJson != null) {
                for (j in 0 until candlesJson.length()) {
                    val cObj = candlesJson.optJSONObject(j) ?: continue
                    val o = cObj.optDouble("o", Double.NaN)
                    val h = cObj.optDouble("h", Double.NaN)
                    val l = cObj.optDouble("l", Double.NaN)
                    val c = cObj.optDouble("c", Double.NaN)
                    val v = cObj.optDouble("v", 0.35)
                    val t = cObj.optLong("t", j.toLong())
                    val allFinite = o.isFinite() && h.isFinite() && l.isFinite() && c.isFinite() && v.isFinite()
                    val allPositive = o > 0.0 && h > 0.0 && l > 0.0 && c > 0.0
                    val bounded = o <= MAX_REASONABLE_PRICE && h <= MAX_REASONABLE_PRICE &&
                        l <= MAX_REASONABLE_PRICE && c <= MAX_REASONABLE_PRICE
                    if (allFinite && allPositive && bounded) {
                        val fixedHigh = maxOf(h, o, c)
                        val fixedLow = minOf(l, o, c).coerceAtLeast(0.01)
                        validCandles += CandlePoint(
                            open = o,
                            high = fixedHigh,
                            low = fixedLow,
                            close = c,
                            volume = v.toFloat().coerceIn(0.05f, 1.0f),
                            timestampTick = t
                        )
                    }
                }
            }
            if (ticker in parsedPositions) return@runCatching null
            parsedPositions[ticker] = shares to avgCost
            if (validCandles.size >= 2) {
                parsedCandles[ticker] = validCandles.takeLast(MAX_CANDLE_HISTORY)
            }
        }
        if (parsedCandles.isEmpty()) return@runCatching null

        val mergedAssets = baseCatalog.map { template ->
            val pos = parsedPositions[template.ticker]
            val candles = parsedCandles[template.ticker] ?: template.candles
            template.copy(
                candles = candles,
                sharesOwned = pos?.first ?: 0,
                avgCost = if ((pos?.first ?: 0) > 0) (pos?.second ?: 0.0) else 0.0
            )
        }

        val rawSelected = migrateLegacyTicker(root.optString("selectedTicker", DEFAULT_TICKER))
        val selectedTicker = if (rawSelected in catalogByTicker) rawSelected else DEFAULT_TICKER

        val progObj = root.optJSONObject("progress")
        val validSkillIds = BrokerSkill.entries.map { it.id }.toSet()
        val skillSet = mutableSetOf<String>()
        val skillsArr = progObj?.optJSONArray("skills")
        if (skillsArr != null) {
            for (i in 0 until skillsArr.length()) {
                val id = skillsArr.optString(i, "")
                if (id in validSkillIds) skillSet += id
            }
        }
        val bestPortRaw = progObj?.optDouble("bestPortfolio", STARTING_CASH) ?: STARTING_CASH
        val progress = GameProgress(
            level = (progObj?.optInt("level", 1) ?: 1).coerceIn(1, 999),
            xp = (progObj?.optInt("xp", 0) ?: 0).coerceAtLeast(0),
            skillPoints = (progObj?.optInt("skillPoints", 1) ?: 1).coerceIn(0, 999),
            unlockedSkills = skillSet,
            completedMissions = (progObj?.optInt("completedMissions", 0) ?: 0).coerceAtLeast(0),
            totalTrades = (progObj?.optInt("totalTrades", 0) ?: 0).coerceAtLeast(0),
            winningTrades = (progObj?.optInt("winningTrades", 0) ?: 0).coerceAtLeast(0),
            bestPortfolio = bestPortRaw.takeIf { it.isFinite() && it >= STARTING_CASH && it <= MAX_REASONABLE_CASH }
                ?: STARTING_CASH
        )

        val roundsArr = root.optJSONArray("missionRounds")
        val missionRounds = (0 until TOTAL_MISSION_SLOTS).map { idx ->
            roundsArr?.optInt(idx, 0)?.coerceAtLeast(0) ?: 0
        }

        val missionsArr = root.optJSONArray("missions")
        val missions = mutableListOf<BrokerMission>()
        if (missionsArr != null) {
            for (i in 0 until missionsArr.length().coerceAtMost(TOTAL_MISSION_SLOTS)) {
                val mObj = missionsArr.optJSONObject(i) ?: continue
                val kindName = mObj.optString("kind", "")
                val kind = MissionKind.entries.firstOrNull { it.name == kindName } ?: continue
                val target = mObj.optInt("target", 1).coerceAtLeast(1)
                val title = mObj.optString("title", "").ifBlank {
                    createMissionForSlot(i, missionRounds.getOrElse(i) { 0 }).title
                }
                val isSide = mObj.optBoolean("isSide", i >= MAIN_MISSION_SLOTS)
                missions += BrokerMission(
                    id = mObj.optInt("id", i * 100),
                    kind = kind,
                    title = title,
                    subtitle = mObj.optString("subtitle", ""),
                    target = target,
                    progress = mObj.optInt("progress", 0).coerceAtLeast(0),
                    xpReward = mObj.optInt("xpReward", 40).coerceAtLeast(1),
                    cashReward = mObj.optInt("cashReward", 30).coerceAtLeast(1),
                    isSide = isSide
                )
            }
        }
        val finalMissions = if (missions.size == TOTAL_MISSION_SLOTS) {
            missions
        } else {
            (0 until TOTAL_MISSION_SLOTS).map { slot ->
                missions.getOrNull(slot) ?: createMissionForSlot(slot, missionRounds[slot])
            }
        }

        val chartModeName = root.optString("chartMode", ChartMode.CANDLES.name)
        val chartMode = ChartMode.entries.firstOrNull { it.name == chartModeName } ?: ChartMode.CANDLES
        val rawWindow = root.optInt("candleWindow", 28)
        val candleWindow = if (rawWindow in setOf(16, 28, 40)) rawWindow else 28
        val rawQty = root.optInt("orderQtyMode", 1)
        val orderQtyMode = if (rawQty in ORDER_QTY_OPTIONS) rawQty else 1

        val activeTicksObj = root.optJSONObject("activeSkillRemainingTicks")
        val activeSkillRemainingTicks = buildMap {
            if (activeTicksObj != null) {
                val keys = activeTicksObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = activeTicksObj.optInt(key, 0).coerceIn(0, 999)
                    if (key in validSkillIds && value > 0) put(key, value)
                }
            }
        }
        val cooldownObj = root.optJSONObject("activeSkillCooldownTicks")
        val activeSkillCooldownTicks = buildMap {
            if (cooldownObj != null) {
                val keys = cooldownObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = cooldownObj.optInt(key, 0).coerceIn(0, 999)
                    if (key in validSkillIds && value > 0) put(key, value)
                }
            }
        }

        GameSnapshot(
            assets = mergedAssets,
            selectedTicker = selectedTicker,
            cash = cash,
            isPaused = root.optBoolean("isPaused", false),
            speed2x = root.optBoolean("speed2x", false),
            chartMode = chartMode,
            showSma = root.optBoolean("showSma", true),
            candleWindow = candleWindow,
            orderQtyMode = orderQtyMode,
            turboEnabled = root.optBoolean("turboEnabled", false),
            progress = progress,
            missionRounds = missionRounds,
            missions = finalMissions,
            winStreak = root.optInt("winStreak", 0).coerceAtLeast(0),
            missionStreak = root.optInt("missionStreak", 0).coerceAtLeast(0),
            cumulativeProfit = root.optDouble("cumulativeProfit", 0.0)
                .takeIf { it.isFinite() && it >= 0.0 && it <= MAX_REASONABLE_CASH } ?: 0.0,
            newsTicker = root.optString("newsTicker", ""),
            tickCount = root.optLong("tickCount", 0L).coerceAtLeast(0L),
            savedAtMillis = savedAtMillis,
            activeSkillRemainingTicks = activeSkillRemainingTicks,
            activeSkillCooldownTicks = activeSkillCooldownTicks
        )
    }.getOrNull()
}
