package com.example.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.GlassMorphButton
import com.example.ui.components.RollingNumberText
import com.example.ui.components.glassTopHighlight
import com.example.ui.components.rememberMorphingPillShape
import com.example.ui.screens.minigame.BrokerCandleChart
import com.example.ui.screens.minigame.BrokerLevelStrip
import com.example.ui.screens.minigame.BrokerMissionsView
import com.example.ui.screens.minigame.BrokerSkill
import com.example.ui.screens.minigame.BrokerSkillsView
import com.example.ui.screens.minigame.BrokerTab
import com.example.ui.screens.minigame.BrokerTabSelector
import com.example.ui.screens.minigame.BrokerTutorialOverlay
import com.example.ui.screens.minigame.ChartMode
import com.example.ui.screens.minigame.GAME_PREFS_NAME
import com.example.ui.screens.minigame.GameProgress
import com.example.ui.screens.minigame.KEY_SEEN_TUTORIAL
import com.example.ui.screens.minigame.MAX_CANDLE_HISTORY
import com.example.ui.screens.minigame.MissionKind
import com.example.ui.screens.minigame.RadarForecast
import com.example.ui.screens.minigame.STARTING_CASH
import com.example.ui.screens.minigame.TradeFeedback
import com.example.ui.screens.minigame.applyXp
import com.example.ui.screens.minigame.createMissionForSlot
import com.example.ui.screens.minigame.initialBrokerAssets
import com.example.ui.screens.minigame.loadGameProgress
import com.example.ui.screens.minigame.nextCandleFor
import com.example.ui.screens.minigame.saveGameProgress
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalTrendColors
import com.example.ui.theme.TabularNumericStyle
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.floor
import kotlin.random.Random

private fun fmtMoney(value: Double): String =
    String.format(Locale.US, "%.2f", value)

@Composable
fun StockMiniGameOverlay(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val gamePrefs = remember(context) {
        context.getSharedPreferences(GAME_PREFS_NAME, Context.MODE_PRIVATE)
    }
    var showTutorial by remember {
        mutableStateOf(!gamePrefs.getBoolean(KEY_SEEN_TUTORIAL, false))
    }
    var activeTab by remember { mutableStateOf(BrokerTab.MARKET) }

    fun dismissTutorial() {
        gamePrefs.edit().putBoolean(KEY_SEEN_TUTORIAL, true).apply()
        showTutorial = false
    }

    BackHandler {
        when {
            showTutorial -> dismissTutorial()
            activeTab != BrokerTab.MARKET -> activeTab = BrokerTab.MARKET
            else -> onDismiss()
        }
    }

    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val trendColors = LocalTrendColors.current

    var assets by remember { mutableStateOf(initialBrokerAssets()) }
    var selectedTicker by remember { mutableStateOf("CAFÉ") }
    var cash by remember { mutableDoubleStateOf(STARTING_CASH) }
    var isPaused by remember { mutableStateOf(false) }
    var speed2x by remember { mutableStateOf(false) }
    var chartMode by remember { mutableStateOf(ChartMode.CANDLES) }
    var orderQtyMode by remember { mutableIntStateOf(1) } // 1, 5, 0 = Máx
    var turboEnabled by remember { mutableStateOf(false) }

    var progress by remember { mutableStateOf(loadGameProgress(gamePrefs)) }
    var missionRounds by remember { mutableStateOf(listOf(0, 0, 0)) }
    var missions by remember {
        mutableStateOf(
            listOf(
                createMissionForSlot(0, 0),
                createMissionForSlot(1, 0),
                createMissionForSlot(2, 0)
            )
        )
    }
    var winStreak by remember { mutableIntStateOf(0) }
    var cumulativeProfit by remember { mutableDoubleStateOf(0.0) }

    var feedbackSeq by remember { mutableLongStateOf(0L) }
    var tradeFeedback by remember { mutableStateOf<TradeFeedback?>(null) }
    var levelUpBanner by remember { mutableStateOf<Int?>(null) }
    var radarForecast by remember { mutableStateOf<RadarForecast?>(null) }

    val defaultNews = stringResource(R.string.game_news_default)
    val surgeTemplate = stringResource(R.string.game_news_surge)
    val dipTemplate = stringResource(R.string.game_news_dip)
    val rallyNews = stringResource(R.string.game_news_rally)
    val radarHintTemplate = stringResource(R.string.game_radar_hint)
    val radarUpWord = stringResource(R.string.game_radar_up)
    val radarDownWord = stringResource(R.string.game_radar_down)
    val shieldSavedText = stringResource(R.string.game_shield_saved)
    val missionDoneText = stringResource(R.string.game_mission_completed)
    val boughtTemplate = stringResource(R.string.game_order_bought)
    val soldTemplate = stringResource(R.string.game_order_sold)
    var newsTicker by remember { mutableStateOf(defaultNews) }

    fun emitFeedback(message: String, positive: Boolean) {
        feedbackSeq += 1L
        tradeFeedback = TradeFeedback(feedbackSeq, message, positive)
    }

    fun grantXp(gained: Int, updatedBase: GameProgress = progress) {
        val (nextProg, leveledUp) = applyXp(updatedBase, gained)
        progress = nextProg
        saveGameProgress(gamePrefs, nextProg)
        if (leveledUp) {
            levelUpBanner = nextProg.level
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    fun evaluateMissions(
        didTrade: Boolean = false,
        didWinningSell: Boolean = false,
        currentAssets: List<com.example.ui.screens.minigame.SimAsset> = assets,
        currentPortfolio: Double = cash + assets.sumOf { it.sharesOwned * it.currentPrice },
        currentStreak: Int = winStreak,
        currentCumulativeProfit: Double = cumulativeProfit
    ) {
        val heldCount = currentAssets.count { it.sharesOwned > 0 }
        var bonusXp = 0
        var bonusCash = 0.0
        var completedCount = 0
        val newRounds = missionRounds.toMutableList()
        val updated = missions.mapIndexed { slot, m ->
            val nextProgress = when (m.kind) {
                MissionKind.EXECUTE_TRADES -> if (didTrade) m.progress + 1 else m.progress
                MissionKind.WINNING_SELL -> if (didWinningSell) m.progress + 1 else m.progress
                MissionKind.HOLD_TWO_ASSETS -> maxOf(m.progress, heldCount)
                MissionKind.PROFIT_TARGET -> maxOf(m.progress, currentCumulativeProfit.toInt().coerceAtLeast(0))
                MissionKind.WIN_STREAK -> maxOf(m.progress, currentStreak)
                MissionKind.PORTFOLIO_GOAL -> maxOf(m.progress, currentPortfolio.toInt())
            }
            val candidate = m.copy(progress = nextProgress)
            if (candidate.isDone) {
                bonusXp += candidate.xpReward
                bonusCash += candidate.cashReward.toDouble()
                completedCount += 1
                val nextRound = newRounds[slot] + 1
                newRounds[slot] = nextRound
                createMissionForSlot(slot, nextRound)
            } else {
                candidate
            }
        }
        missions = updated
        if (completedCount > 0) {
            missionRounds = newRounds
            cash += bonusCash
            val nextBase = progress.copy(completedMissions = progress.completedMissions + completedCount)
            grantXp(bonusXp, nextBase)
            emitFeedback("$missionDoneText +$bonusXp XP · +$${bonusCash.toInt()}", true)
        }
    }

    LaunchedEffect(tradeFeedback?.id) {
        if (tradeFeedback != null) {
            delay(2200L)
            tradeFeedback = null
        }
    }

    LaunchedEffect(levelUpBanner) {
        if (levelUpBanner != null) {
            delay(2800L)
            levelUpBanner = null
        }
    }

    LaunchedEffect(isPaused, showTutorial, speed2x) {
        if (isPaused || showTutorial) return@LaunchedEffect
        val rng = Random(System.currentTimeMillis())
        var ticksUntilEvent = 4
        var queuedEventIdx = -1
        var queuedDirection = 1.0
        while (true) {
            delay(if (speed2x) 650L else 1200L)
            ticksUntilEvent -= 1

            val radarUnlocked = progress.hasSkill(BrokerSkill.NEWS_RADAR)
            if (ticksUntilEvent == 2) {
                queuedEventIdx = rng.nextInt(assets.size)
                queuedDirection = if (rng.nextBoolean()) 1.0 else -1.0
                if (radarUnlocked) {
                    val forecastAsset = assets[queuedEventIdx]
                    radarForecast = RadarForecast(forecastAsset.ticker, queuedDirection > 0)
                }
            }

            val eventNow = ticksUntilEvent <= 0 && queuedEventIdx >= 0
            val eventIdx = if (eventNow) queuedEventIdx else -1
            val eventDir = queuedDirection
            val shieldOn = progress.hasSkill(BrokerSkill.STOP_LOSS_SHIELD)
            var anyShielded = false

            val nextAssets = assets.mapIndexed { idx, asset ->
                val catalyst = if (idx == eventIdx) eventDir else null
                val (candle, shielded) = nextCandleFor(asset, rng, catalyst, shieldOn)
                if (shielded) anyShielded = true
                asset.copy(candles = (asset.candles + candle).takeLast(MAX_CANDLE_HISTORY))
            }
            assets = nextAssets

            if (anyShielded) {
                emitFeedback(shieldSavedText, true)
            }

            if (eventNow) {
                val chosen = nextAssets[eventIdx]
                newsTicker = if (eventDir > 0) {
                    String.format(surgeTemplate, chosen.ticker)
                } else {
                    String.format(dipTemplate, chosen.ticker)
                }
                radarForecast = null
                ticksUntilEvent = rng.nextInt(5, 9)
                queuedEventIdx = -1
            } else if (rng.nextInt(100) < 9 && radarForecast == null) {
                newsTicker = rallyNews
            }

            val nextPortfolio = cash + nextAssets.sumOf { it.sharesOwned * it.currentPrice }
            if (nextPortfolio > progress.bestPortfolio + 0.5) {
                val updatedBest = progress.copy(bestPortfolio = nextPortfolio)
                progress = updatedBest
                saveGameProgress(gamePrefs, updatedBest)
            }
            evaluateMissions(currentAssets = nextAssets, currentPortfolio = nextPortfolio)
        }
    }

    val selectedAsset = assets.firstOrNull { it.ticker == selectedTicker } ?: assets.first()
    val investedValue = assets.sumOf { it.sharesOwned * it.currentPrice }
    val totalPortfolio = cash + investedValue
    val totalPnl = totalPortfolio - STARTING_CASH
    val totalPnlPct = (totalPnl / STARTING_CASH) * 100.0
    val maxBuyShares = if (selectedAsset.currentPrice > 0.0) {
        floor(cash / selectedAsset.currentPrice).toInt().coerceAtLeast(0)
    } else 0
    val effectiveBuyQty = when (orderQtyMode) {
        0 -> maxBuyShares
        else -> orderQtyMode.coerceAtMost(maxBuyShares)
    }
    val effectiveSellQty = when (orderQtyMode) {
        0 -> selectedAsset.sharesOwned
        else -> orderQtyMode.coerceAtMost(selectedAsset.sharesOwned)
    }

    fun buyShares(count: Int) {
        if (count <= 0) return
        val cost = selectedAsset.currentPrice * count
        if (cost > cash + 0.0001) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        cash = (cash - cost).coerceAtLeast(0.0)
        val nextAssets = assets.map { asset ->
            if (asset.ticker == selectedAsset.ticker) {
                val newQty = asset.sharesOwned + count
                val newAvg = ((asset.avgCost * asset.sharesOwned) + cost) / newQty
                asset.copy(sharesOwned = newQty, avgCost = newAvg)
            } else asset
        }
        assets = nextAssets
        val nextBase = progress.copy(totalTrades = progress.totalTrades + 1)
        grantXp(10, nextBase)
        emitFeedback(
            String.format(boughtTemplate, count, selectedAsset.ticker, fmtMoney(selectedAsset.currentPrice)),
            true
        )
        evaluateMissions(
            didTrade = true,
            currentAssets = nextAssets,
            currentPortfolio = cash + nextAssets.sumOf { it.sharesOwned * it.currentPrice }
        )
    }

    fun sellShares(count: Int) {
        if (count <= 0 || selectedAsset.sharesOwned < count) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val costBasis = selectedAsset.avgCost * count
        val rawProceeds = selectedAsset.currentPrice * count
        var realizedPnl = rawProceeds - costBasis
        if (turboEnabled && progress.hasSkill(BrokerSkill.TURBO_15X)) {
            realizedPnl *= 1.5
        }
        if (realizedPnl > 0.0 && progress.hasSkill(BrokerSkill.PROFIT_BOOST)) {
            realizedPnl *= 1.15
        }
        val finalProceeds = (costBasis + realizedPnl).coerceAtLeast(0.0)
        cash += finalProceeds

        val nextAssets = assets.map { asset ->
            if (asset.ticker == selectedAsset.ticker) {
                val remaining = asset.sharesOwned - count
                asset.copy(
                    sharesOwned = remaining,
                    avgCost = if (remaining == 0) 0.0 else asset.avgCost
                )
            } else asset
        }
        assets = nextAssets

        val isWin = realizedPnl > 0.005
        val nextStreak = if (isWin) winStreak + 1 else 0
        winStreak = nextStreak
        val nextCumProfit = if (isWin) cumulativeProfit + realizedPnl else cumulativeProfit
        cumulativeProfit = nextCumProfit

        val nextPortfolio = cash + nextAssets.sumOf { it.sharesOwned * it.currentPrice }
        val nextBest = maxOf(progress.bestPortfolio, nextPortfolio)
        val nextBase = progress.copy(
            totalTrades = progress.totalTrades + 1,
            winningTrades = progress.winningTrades + if (isWin) 1 else 0,
            bestPortfolio = nextBest
        )
        grantXp(if (isWin) 28 else 12, nextBase)

        val sign = if (realizedPnl >= 0) "+" else "-"
        emitFeedback(
            String.format(soldTemplate, count, selectedAsset.ticker, sign, fmtMoney(kotlin.math.abs(realizedPnl))),
            realizedPnl >= 0
        )
        evaluateMissions(
            didTrade = true,
            didWinningSell = isWin,
            currentAssets = nextAssets,
            currentPortfolio = nextPortfolio,
            currentStreak = nextStreak,
            currentCumulativeProfit = nextCumProfit
        )
    }

    fun unlockSkill(skill: BrokerSkill) {
        if (progress.hasSkill(skill) || progress.skillPoints < skill.costSp) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val next = progress.copy(
            skillPoints = progress.skillPoints - skill.costSp,
            unlockedSkills = progress.unlockedSkills + skill.id
        )
        progress = next
        saveGameProgress(gamePrefs, next)
        if (skill == BrokerSkill.TURBO_15X) turboEnabled = true
        emitFeedback("${context.getString(skill.titleRes)} ✓", true)
    }

    fun resetGame() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        assets = initialBrokerAssets()
        selectedTicker = "CAFÉ"
        cash = STARTING_CASH
        isPaused = false
        speed2x = false
        turboEnabled = false
        winStreak = 0
        cumulativeProfit = 0.0
        radarForecast = null
        tradeFeedback = null
        newsTicker = defaultNews
    }

    val portfolioTrendColor = when {
        totalPnl > 0.005 -> trendColors.upAccent
        totalPnl < -0.005 -> trendColors.downAccent
        else -> trendColors.onFlatContainer
    }
    val assetTrendColor = when {
        selectedAsset.delta > 0.005 -> trendColors.upAccent
        selectedAsset.delta < -0.005 -> trendColors.downAccent
        else -> trendColors.onFlatContainer
    }

    val liveTransition = rememberInfiniteTransition(label = "brokerHeaderLive")
    val liveDotAlpha by liveTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "brokerHeaderLiveAlpha"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("stock_minigame_overlay")
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .widthIn(max = 680.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Cabecera estilo broker con indicador EN VIVO
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.game_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isPaused) {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    } else {
                                        trendColors.upAccent.copy(alpha = 0.16f)
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .alpha(if (reduceMotion || isPaused) 1f else liveDotAlpha)
                                                .background(
                                                    if (isPaused) MaterialTheme.colorScheme.onSurfaceVariant else trendColors.upAccent,
                                                    CircleShape
                                                )
                                        )
                                        Text(
                                            text = stringResource(R.string.game_live_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isPaused) MaterialTheme.colorScheme.onSurfaceVariant else trendColors.upAccent
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.game_sim_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalIconButton(
                            onClick = { showTutorial = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("game_tutorial_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                                contentDescription = stringResource(R.string.game_tutorial_help_cd)
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("game_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.game_close_cd)
                            )
                        }
                    }
                }

                BrokerLevelStrip(progress = progress)

                BrokerTabSelector(
                    activeTab = activeTab,
                    skillPoints = progress.skillPoints,
                    onSelect = { activeTab = it }
                )

                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                        else fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                    },
                    label = "brokerTabContent"
                ) { tab ->
                    when (tab) {
                        BrokerTab.MISSIONS -> BrokerMissionsView(
                            progress = progress,
                            winStreak = winStreak,
                            missions = missions
                        )
                        BrokerTab.SKILLS -> BrokerSkillsView(
                            progress = progress,
                            onUnlockSkill = ::unlockSkill
                        )
                        BrokerTab.MARKET -> Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Patrimonio virtual + controles rápidos
                            val heroShape = RoundedCornerShape(26.dp)
                            Card(
                                shape = heroShape,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .glassTopHighlight(shape = heroShape)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.game_portfolio_label),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                            )
                                            RollingNumberText(
                                                text = "$${fmtMoney(totalPortfolio)}",
                                                style = MaterialTheme.typography.displaySmall.merge(TabularNumericStyle),
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            FilledTonalIconButton(
                                                onClick = { speed2x = !speed2x },
                                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                                    containerColor = if (speed2x) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
                                                    },
                                                    contentColor = if (speed2x) {
                                                        MaterialTheme.colorScheme.onPrimary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                ),
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("game_speed_button")
                                            ) {
                                                Text(
                                                    text = stringResource(if (speed2x) R.string.game_speed_2x else R.string.game_speed_1x),
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            }
                                            FilledTonalIconButton(
                                                onClick = { isPaused = !isPaused },
                                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
                                                ),
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("game_pause_button")
                                            ) {
                                                Icon(
                                                    imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                                    contentDescription = stringResource(
                                                        if (isPaused) R.string.game_play_cd else R.string.game_pause_cd
                                                    )
                                                )
                                            }
                                            FilledTonalIconButton(
                                                onClick = ::resetGame,
                                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
                                                ),
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("game_reset_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Refresh,
                                                    contentDescription = stringResource(R.string.game_reset_cd)
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = when {
                                                        totalPnl > 0.005 -> Icons.AutoMirrored.Rounded.TrendingUp
                                                        totalPnl < -0.005 -> Icons.AutoMirrored.Rounded.TrendingDown
                                                        else -> Icons.AutoMirrored.Rounded.TrendingFlat
                                                    },
                                                    contentDescription = null,
                                                    tint = portfolioTrendColor,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "${if (totalPnl >= 0) "+" else ""}${fmtMoney(totalPnl)} (${if (totalPnlPct >= 0) "+" else ""}${String.format(Locale.US, "%.1f", totalPnlPct)}%)",
                                                    style = MaterialTheme.typography.labelMedium.merge(TabularNumericStyle),
                                                    color = portfolioTrendColor
                                                )
                                            }
                                        }
                                        Text(
                                            text = stringResource(R.string.game_best_record, fmtMoney(progress.bestPortfolio)),
                                            style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        PortfolioMiniStat(
                                            label = stringResource(R.string.game_cash_label),
                                            value = "$${fmtMoney(cash)}",
                                            modifier = Modifier.weight(1f)
                                        )
                                        PortfolioMiniStat(
                                            label = stringResource(R.string.game_invested_label),
                                            value = "$${fmtMoney(investedValue)}",
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            // Ticker de noticias y señal Radar (si está desbloqueado)
                            val forecast = radarForecast
                            val displayTicker = if (forecast != null) {
                                String.format(
                                    radarHintTemplate,
                                    forecast.ticker,
                                    if (forecast.directionUp) radarUpWord else radarDownWord
                                )
                            } else {
                                newsTicker
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (forecast != null) {
                                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (forecast != null) Icons.Rounded.Radar else Icons.Rounded.Bolt,
                                        contentDescription = null,
                                        tint = if (forecast != null) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    AnimatedContent(
                                        targetState = displayTicker,
                                        transitionSpec = {
                                            if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                                            else fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                                        },
                                        label = "gameNewsTicker"
                                    ) { text ->
                                        Text(
                                            text = text,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (forecast != null) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            // Selector de activos
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                assets.forEach { asset ->
                                    val selected = asset.ticker == selectedAsset.ticker
                                    val chipColor = when {
                                        asset.delta > 0.005 -> trendColors.upAccent
                                        asset.delta < -0.005 -> trendColors.downAccent
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedTicker = asset.ticker },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        ),
                                        label = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = asset.ticker,
                                                    style = MaterialTheme.typography.labelLarge
                                                )
                                                Text(
                                                    text = "$${fmtMoney(asset.currentPrice)}",
                                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                                    color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else chipColor
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("game_asset_${asset.ticker}")
                                    )
                                }
                            }

                            // Tarjeta broker: gráfico de velas OHLC + Bid/Ask + órdenes
                            val chartCardShape = RoundedCornerShape(26.dp)
                            Card(
                                shape = chartCardShape,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .glassTopHighlight(shape = chartCardShape)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column {
                                            Text(
                                                text = "${selectedAsset.ticker} · ${stringResource(selectedAsset.nameRes)}",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.padding(top = 6.dp)
                                            ) {
                                                ChartModeChip(
                                                    selected = chartMode == ChartMode.CANDLES,
                                                    icon = Icons.Rounded.CandlestickChart,
                                                    label = stringResource(R.string.game_chart_candles),
                                                    onClick = { chartMode = ChartMode.CANDLES },
                                                    tag = "game_chart_candles"
                                                )
                                                ChartModeChip(
                                                    selected = chartMode == ChartMode.LINE,
                                                    icon = Icons.AutoMirrored.Rounded.ShowChart,
                                                    label = stringResource(R.string.game_chart_line),
                                                    onClick = { chartMode = ChartMode.LINE },
                                                    tag = "game_chart_line"
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            RollingNumberText(
                                                text = "$${fmtMoney(selectedAsset.currentPrice)}",
                                                style = MaterialTheme.typography.headlineSmall.merge(TabularNumericStyle),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${if (selectedAsset.delta >= 0) "+" else ""}${fmtMoney(selectedAsset.delta)} (${if (selectedAsset.deltaPct >= 0) "+" else ""}${String.format(Locale.US, "%.1f", selectedAsset.deltaPct)}%)",
                                                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                                color = assetTrendColor
                                            )
                                        }
                                    }

                                    // Barra Bid / Ask / Máx / Mín
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OrderBookMini(stringResource(R.string.game_bid_label), fmtMoney(selectedAsset.bidPrice), trendColors.upAccent, Modifier.weight(1f))
                                        OrderBookMini(stringResource(R.string.game_ask_label), fmtMoney(selectedAsset.askPrice), trendColors.downAccent, Modifier.weight(1f))
                                        OrderBookMini(stringResource(R.string.game_high_label), fmtMoney(selectedAsset.sessionHigh), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                                        OrderBookMini(stringResource(R.string.game_low_label), fmtMoney(selectedAsset.sessionLow), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                                    }

                                    val chartCd = stringResource(R.string.game_chart_cd, selectedAsset.ticker)
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        BrokerCandleChart(
                                            candles = selectedAsset.candles,
                                            chartMode = chartMode,
                                            avgEntry = selectedAsset.avgCost.takeIf { selectedAsset.sharesOwned > 0 && it > 0.0 },
                                            bullColor = trendColors.upAccent,
                                            bearColor = trendColors.downAccent,
                                            gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(198.dp)
                                                .semantics { contentDescription = chartCd }
                                        )

                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = tradeFeedback != null,
                                            enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(180)) + slideInVertically { -it / 2 },
                                            exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(180)) + slideOutVertically { -it / 2 },
                                            modifier = Modifier
                                                .align(Alignment.TopCenter)
                                                .padding(top = 4.dp)
                                        ) {
                                            tradeFeedback?.let { fb ->
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = if (fb.isPositive) trendColors.upAccent else trendColors.downAccent,
                                                    shadowElevation = 4.dp
                                                ) {
                                                    Text(
                                                        text = fb.message,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = Color.White,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.game_shares_owned, selectedAsset.sharesOwned),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (selectedAsset.sharesOwned > 0) {
                                            Text(
                                                text = stringResource(R.string.game_avg_cost, fmtMoney(selectedAsset.avgCost)),
                                                style = MaterialTheme.typography.labelMedium.merge(TabularNumericStyle),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    // Selector de tamaño de orden + Turbo 1.5x
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        listOf(
                                            1 to stringResource(R.string.game_qty_1),
                                            5 to stringResource(R.string.game_qty_5),
                                            0 to stringResource(R.string.game_qty_max)
                                        ).forEach { (qty, label) ->
                                            FilterChip(
                                                selected = orderQtyMode == qty,
                                                onClick = { orderQtyMode = qty },
                                                label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("game_qty_$qty")
                                            )
                                        }
                                        if (progress.hasSkill(BrokerSkill.TURBO_15X)) {
                                            FilterChip(
                                                selected = turboEnabled,
                                                onClick = { turboEnabled = !turboEnabled },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Speed,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                label = { Text(stringResource(R.string.game_turbo_active), maxLines = 1) },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("game_turbo_chip")
                                            )
                                        }
                                    }

                                    // Botones principales de orden
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val buyInteraction = remember { MutableInteractionSource() }
                                        val sellInteraction = remember { MutableInteractionSource() }
                                        GlassMorphButton(
                                            onClick = { buyShares(effectiveBuyQty) },
                                            enabled = effectiveBuyQty >= 1,
                                            interactionSource = buyInteraction,
                                            shape = rememberMorphingPillShape(buyInteraction),
                                            containerColor = trendColors.upAccent,
                                            contentColor = Color.White,
                                            minHeight = 52.dp,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("game_buy_1")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.game_buy_action, effectiveBuyQty),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        GlassMorphButton(
                                            onClick = { sellShares(effectiveSellQty) },
                                            enabled = effectiveSellQty >= 1,
                                            interactionSource = sellInteraction,
                                            shape = rememberMorphingPillShape(sellInteraction),
                                            containerColor = trendColors.downAccent,
                                            contentColor = Color.White,
                                            minHeight = 52.dp,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("game_sell_1")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.game_sell_action, effectiveSellQty),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.game_disclaimer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
                Spacer(Modifier.height(12.dp))
            }
        }

        // Banner animado de subida de nivel
        AnimatedVisibility(
            visible = levelUpBanner != null,
            enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(220)) + slideInVertically { -it },
            exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(220)) + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp, start = 24.dp, end = 24.dp)
        ) {
            levelUpBanner?.let { lvl ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 8.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.game_level_up_banner, lvl),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }

        BrokerTutorialOverlay(
            visible = showTutorial,
            onStart = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                dismissTutorial()
            }
        )
    }
}

@Composable
private fun ChartModeChip(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text = label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun OrderBookMini(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.merge(TabularNumericStyle),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PortfolioMiniStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.merge(TabularNumericStyle),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
