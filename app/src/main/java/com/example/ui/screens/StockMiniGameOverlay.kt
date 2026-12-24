package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.R
import com.example.ui.screens.minigame.BrokerAssetSelector
import com.example.ui.screens.minigame.BrokerChartCard
import com.example.ui.screens.minigame.BrokerHapticEvent
import com.example.ui.screens.minigame.BrokerLevelStrip
import com.example.ui.screens.minigame.BrokerMissionsView
import com.example.ui.screens.minigame.BrokerNewsStrip
import com.example.ui.screens.minigame.BrokerOrderPanel
import com.example.ui.screens.minigame.BrokerPortfolioCard
import com.example.ui.screens.minigame.BrokerSaveManager
import com.example.ui.screens.minigame.BrokerSavesDialog
import com.example.ui.screens.minigame.BrokerSkill
import com.example.ui.screens.minigame.BrokerSkillsView
import com.example.ui.screens.minigame.BrokerTab
import com.example.ui.screens.minigame.BrokerTabSelector
import com.example.ui.screens.minigame.BrokerGuidedTourOverlay
import com.example.ui.screens.minigame.BrokerTutorialOverlay
import com.example.ui.screens.minigame.GUIDED_TOUR_STEPS
import com.example.ui.screens.minigame.GuidedTourTarget
import com.example.ui.screens.minigame.tourTarget
import com.example.ui.screens.minigame.ChartMode
import com.example.ui.screens.minigame.DEFAULT_TICKER
import com.example.ui.screens.minigame.GAME_PREFS_NAME
import com.example.ui.screens.minigame.GameProgress
import com.example.ui.screens.minigame.GameSnapshot
import com.example.ui.screens.minigame.KEY_SEEN_TUTORIAL
import com.example.ui.screens.minigame.MAX_CANDLE_HISTORY
import com.example.ui.screens.minigame.MissionKind
import com.example.ui.screens.minigame.MissionCelebrationBurst
import com.example.ui.screens.minigame.RadarForecast
import com.example.ui.screens.minigame.SAVE_SLOT_AUTO
import com.example.ui.screens.minigame.STARTING_CASH
import com.example.ui.screens.minigame.SimAsset
import com.example.ui.screens.minigame.TradeFeedback
import com.example.ui.screens.minigame.applyXp
import com.example.ui.screens.minigame.createMissionForSlot
import com.example.ui.screens.minigame.fmtMoney
import com.example.ui.screens.minigame.initialBrokerAssets
import com.example.ui.screens.minigame.loadGameProgress
import com.example.ui.screens.minigame.missionStreakBonusPct
import com.example.ui.screens.minigame.newsResForAsset
import com.example.ui.screens.minigame.nextCandleFor
import com.example.ui.screens.minigame.rememberBrokerHaptics
import com.example.ui.screens.minigame.saveGameProgress
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalTrendColors
import com.example.ui.theme.LocalUseGranateIcon
import com.example.ui.theme.TabularNumericStyle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.screens.minigame.KEY_SEEN_GUIDED_TOUR
import com.example.ui.screens.minigame.MAX_REASONABLE_CASH
import com.example.ui.screens.minigame.SkillType
import com.example.ui.screens.minigame.computeBuyCost
import com.example.ui.screens.minigame.computeSellExecution
import com.example.ui.screens.minigame.createInitialMissionRounds
import com.example.ui.screens.minigame.createInitialMissions
import com.example.ui.screens.minigame.effectiveAskPrice
import com.example.ui.screens.minigame.maxAffordableShares
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.random.Random

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun configureGameWindow(
    window: Window?,
    useDarkIcons: Boolean,
    hideSystemBars: Boolean
) {
    if (window == null) return
    runCatching {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = AndroidColor.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = AndroidColor.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = useDarkIcons
        controller.isAppearanceLightNavigationBars = useDarkIcons
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hideSystemBars) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StockMiniGameOverlay(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val view = LocalView.current
    val activity = remember(context) { context.findActivity() }
    val dialogWindow = remember(view) { (view.parent as? DialogWindowProvider)?.window }
    val useDarkSystemBarIcons = MaterialTheme.colorScheme.background.luminance() >= 0.5f
    val gamePrefs = remember(context) {
        context.getSharedPreferences(GAME_PREFS_NAME, Context.MODE_PRIVATE)
    }

    val initialAuto = remember(gamePrefs) { BrokerSaveManager.loadSnapshot(gamePrefs, SAVE_SLOT_AUTO) }
    var landscapeEnabled by remember { mutableStateOf(BrokerSaveManager.loadLandscapeEnabled(gamePrefs)) }
    var hapticsEnabled by remember { mutableStateOf(BrokerSaveManager.loadHapticsEnabled(gamePrefs)) }
    val haptics = rememberBrokerHaptics(enabled = hapticsEnabled)

    val hasSeenOnboarding = remember(gamePrefs) {
        gamePrefs.getBoolean(KEY_SEEN_GUIDED_TOUR, false) || gamePrefs.getBoolean(KEY_SEEN_TUTORIAL, false)
    }
    var showTutorial by remember { mutableStateOf(false) }
    var showGuidedTour by remember { mutableStateOf(!hasSeenOnboarding) }
    var guidedTourStep by remember { mutableIntStateOf(0) }
    var tabBeforeTour by remember { mutableStateOf(BrokerTab.MARKET) }
    var overlayOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    val tourTargets = remember { mutableStateMapOf<GuidedTourTarget, Rect>() }
    val registerTourTarget: (GuidedTourTarget, Rect) -> Unit = remember {
        { target, rect -> tourTargets[target] = rect }
    }
    val assetBringIntoView = remember { BringIntoViewRequester() }
    val chartBringIntoView = remember { BringIntoViewRequester() }
    val portfolioBringIntoView = remember { BringIntoViewRequester() }
    val newsBringIntoView = remember { BringIntoViewRequester() }
    val orderBringIntoView = remember { BringIntoViewRequester() }
    val tabsBringIntoView = remember { BringIntoViewRequester() }
    val headerBringIntoView = remember { BringIntoViewRequester() }

    var showSavesDialog by remember { mutableStateOf(false) }
    var showResetProgressDialog by remember { mutableStateOf(false) }
    var headerMenuExpanded by remember { mutableStateOf(false) }
    var saveSummaries by remember { mutableStateOf(BrokerSaveManager.listAllSummaries(gamePrefs)) }
    var activeTab by remember { mutableStateOf(BrokerTab.MARKET) }

    val defaultNews = stringResource(R.string.game_news_default)
    val rallyNews = stringResource(R.string.game_news_rally)
    val radarHintTemplate = stringResource(R.string.game_radar_hint)
    val radarUpWord = stringResource(R.string.game_radar_up)
    val radarDownWord = stringResource(R.string.game_radar_down)
    val shieldSavedText = stringResource(R.string.game_shield_saved)
    val freezeSavedText = stringResource(R.string.game_skill_freeze_saved)
    val yieldPayoutTemplate = stringResource(R.string.game_skill_yield_payout)
    val skillActivatedTemplate = stringResource(R.string.game_skill_activated_feedback)
    val missionDoneText = stringResource(R.string.game_mission_completed)
    val boughtTemplate = stringResource(R.string.game_order_bought)
    val soldTemplate = stringResource(R.string.game_order_sold)
    val errFundsText = stringResource(R.string.game_order_error_funds)
    val errSharesText = stringResource(R.string.game_order_error_shares)

    var assets by remember { mutableStateOf(initialAuto?.assets ?: initialBrokerAssets()) }
    var selectedTicker by remember { mutableStateOf(initialAuto?.selectedTicker ?: DEFAULT_TICKER) }
    var cash by remember { mutableDoubleStateOf(initialAuto?.cash ?: STARTING_CASH) }
    var isPaused by remember { mutableStateOf(initialAuto?.isPaused ?: false) }
    var speed2x by remember { mutableStateOf(initialAuto?.speed2x ?: false) }
    var chartMode by remember { mutableStateOf(initialAuto?.chartMode ?: ChartMode.CANDLES) }
    var showSma by remember { mutableStateOf(initialAuto?.showSma ?: BrokerSaveManager.loadShowSma(gamePrefs)) }
    var candleWindow by remember { mutableIntStateOf(initialAuto?.candleWindow ?: BrokerSaveManager.loadCandleWindow(gamePrefs)) }
    var orderQtyMode by remember { mutableIntStateOf(initialAuto?.orderQtyMode ?: 1) }
    var turboEnabled by remember { mutableStateOf(initialAuto?.turboEnabled ?: false) }

    var progress by remember { mutableStateOf(initialAuto?.progress ?: loadGameProgress(gamePrefs)) }
    var missionRounds by remember { mutableStateOf(initialAuto?.missionRounds ?: createInitialMissionRounds()) }
    var missions by remember {
        mutableStateOf(initialAuto?.missions ?: createInitialMissions())
    }
    var winStreak by remember { mutableIntStateOf(initialAuto?.winStreak ?: 0) }
    var missionStreak by remember { mutableIntStateOf(initialAuto?.missionStreak ?: 0) }
    var cumulativeProfit by remember { mutableDoubleStateOf(initialAuto?.cumulativeProfit ?: 0.0) }
    var newsTicker by remember { mutableStateOf(initialAuto?.newsTicker?.ifBlank { defaultNews } ?: defaultNews) }
    var tickCount by remember { mutableLongStateOf(initialAuto?.tickCount ?: 0L) }
    var newsActiveTicks by remember { mutableIntStateOf(0) }
    var activeSkillRemainingTicks by remember {
        mutableStateOf(initialAuto?.activeSkillRemainingTicks ?: emptyMap())
    }
    var activeSkillCooldownTicks by remember {
        mutableStateOf(initialAuto?.activeSkillCooldownTicks ?: emptyMap())
    }
    var rallyTargetTicker by remember { mutableStateOf<String?>(null) }

    var feedbackSeq by remember { mutableLongStateOf(0L) }
    var celebrationSeq by remember { mutableLongStateOf(0L) }
    var tradeFeedback by remember { mutableStateOf<TradeFeedback?>(null) }
    var levelUpBanner by remember { mutableStateOf<Int?>(null) }
    var radarForecast by remember { mutableStateOf<RadarForecast?>(null) }

    fun captureSnapshot(): GameSnapshot = GameSnapshot(
        assets = assets,
        selectedTicker = selectedTicker,
        cash = cash,
        isPaused = isPaused,
        speed2x = speed2x,
        chartMode = chartMode,
        showSma = showSma,
        candleWindow = candleWindow,
        orderQtyMode = orderQtyMode,
        turboEnabled = turboEnabled,
        progress = progress,
        missionRounds = missionRounds,
        missions = missions,
        winStreak = winStreak,
        missionStreak = missionStreak,
        cumulativeProfit = cumulativeProfit,
        newsTicker = newsTicker,
        tickCount = tickCount,
        savedAtMillis = System.currentTimeMillis(),
        activeSkillRemainingTicks = activeSkillRemainingTicks,
        activeSkillCooldownTicks = activeSkillCooldownTicks
    )

    val autosaveErrorText = resources.getString(R.string.game_saves_save_error)
    val autosaveHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    fun enqueueAutosave(snapshot: GameSnapshot) {
        BrokerSaveManager.enqueueAutosave(gamePrefs, snapshot) {
            autosaveHandler.post {
                android.widget.Toast.makeText(context.applicationContext, autosaveErrorText, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    var pendingAutosaveSeq by remember { mutableLongStateOf(0L) }
    var isLifecycleResumed by remember { mutableStateOf(true) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        isLifecycleResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        val observer = LifecycleEventObserver { _, _ ->
            isLifecycleResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun persistAutosave(immediate: Boolean = false) {
        if (immediate) {
            pendingAutosaveSeq = 0L
            enqueueAutosave(captureSnapshot())
        } else {
            pendingAutosaveSeq += 1L
        }
    }

    LaunchedEffect(pendingAutosaveSeq) {
        if (pendingAutosaveSeq == 0L) return@LaunchedEffect
        delay(350L)
        enqueueAutosave(captureSnapshot())
    }

    fun applySnapshot(snap: GameSnapshot) {
        assets = snap.assets
        selectedTicker = snap.selectedTicker
        cash = snap.cash
        isPaused = snap.isPaused
        speed2x = snap.speed2x
        chartMode = snap.chartMode
        showSma = snap.showSma
        candleWindow = snap.candleWindow
        orderQtyMode = snap.orderQtyMode
        turboEnabled = snap.turboEnabled
        progress = snap.progress
        saveGameProgress(gamePrefs, snap.progress)
        missionRounds = snap.missionRounds
        missions = snap.missions
        winStreak = snap.winStreak
        missionStreak = snap.missionStreak
        cumulativeProfit = snap.cumulativeProfit
        newsTicker = snap.newsTicker.ifBlank { defaultNews }
        tickCount = snap.tickCount
        activeSkillRemainingTicks = snap.activeSkillRemainingTicks
        activeSkillCooldownTicks = snap.activeSkillCooldownTicks
        rallyTargetTicker = null
        radarForecast = null
        newsActiveTicks = 0
    }

    // Solo en el minijuego se permite rotar; al salir se vuelve a bloquear en vertical
    LaunchedEffect(landscapeEnabled, useDarkSystemBarIcons, activity, dialogWindow) {
        if (activity != null) {
            val target = if (landscapeEnabled) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR
            }
            if (activity.requestedOrientation != target) {
                persistAutosave(immediate = true)
                activity.requestedOrientation = target
            }
        }
        configureGameWindow(
            window = activity?.window,
            useDarkIcons = useDarkSystemBarIcons,
            hideSystemBars = landscapeEnabled
        )
        configureGameWindow(
            window = dialogWindow,
            useDarkIcons = useDarkSystemBarIcons,
            hideSystemBars = landscapeEnabled
        )
    }

    DisposableEffect(activity, dialogWindow, useDarkSystemBarIcons) {
        onDispose {
            persistAutosave(immediate = true)
            if (activity != null && !activity.isChangingConfigurations) {
                configureGameWindow(
                    window = activity.window,
                    useDarkIcons = useDarkSystemBarIcons,
                    hideSystemBars = false
                )
                configureGameWindow(
                    window = dialogWindow,
                    useDarkIcons = useDarkSystemBarIcons,
                    hideSystemBars = false
                )
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
    }

    fun closeOverlay() {
        persistAutosave(immediate = true)
        configureGameWindow(
            window = activity?.window,
            useDarkIcons = useDarkSystemBarIcons,
            hideSystemBars = false
        )
        configureGameWindow(
            window = dialogWindow,
            useDarkIcons = useDarkSystemBarIcons,
            hideSystemBars = false
        )
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDismiss()
    }

    fun markOnboardingSeen() {
        gamePrefs.edit()
            .putBoolean(KEY_SEEN_TUTORIAL, true)
            .putBoolean(KEY_SEEN_GUIDED_TOUR, true)
            .apply()
    }

    fun dismissTutorial() {
        markOnboardingSeen()
        showTutorial = false
    }

    fun startGuidedTour() {
        haptics.trigger(BrokerHapticEvent.TICK)
        if (showTutorial) dismissTutorial()
        showSavesDialog = false
        headerMenuExpanded = false
        tabBeforeTour = activeTab
        guidedTourStep = 0
        showGuidedTour = true
    }

    fun closeGuidedTour() {
        markOnboardingSeen()
        showGuidedTour = false
        activeTab = tabBeforeTour
    }

    LaunchedEffect(showGuidedTour, guidedTourStep) {
        if (!showGuidedTour) return@LaunchedEffect
        val step = GUIDED_TOUR_STEPS[guidedTourStep.coerceIn(0, GUIDED_TOUR_STEPS.lastIndex)]
        if (activeTab != step.requiredTab) {
            activeTab = step.requiredTab
        }
        delay(120L)
        when (step.target) {
            GuidedTourTarget.ASSET_SELECTOR -> assetBringIntoView.bringIntoView()
            GuidedTourTarget.CHART_CONTROLS,
            GuidedTourTarget.ORDER_BOOK,
            GuidedTourTarget.CHART_PLOT -> chartBringIntoView.bringIntoView()
            GuidedTourTarget.PORTFOLIO_CARD,
            GuidedTourTarget.SPEED_PAUSE,
            GuidedTourTarget.HAPTICS_RESET -> portfolioBringIntoView.bringIntoView()
            GuidedTourTarget.NEWS_STRIP -> newsBringIntoView.bringIntoView()
            GuidedTourTarget.ORDER_QTY,
            GuidedTourTarget.ORDER_ACTIONS -> orderBringIntoView.bringIntoView()
            GuidedTourTarget.TAB_MISSIONS,
            GuidedTourTarget.TAB_SKILLS -> tabsBringIntoView.bringIntoView()
            GuidedTourTarget.HEADER_ACTIONS -> headerBringIntoView.bringIntoView()
        }
    }

    BackHandler {
        when {
            showResetProgressDialog -> showResetProgressDialog = false
            headerMenuExpanded -> headerMenuExpanded = false
            showSavesDialog -> showSavesDialog = false
            showGuidedTour -> closeGuidedTour()
            showTutorial -> dismissTutorial()
            activeTab != BrokerTab.MARKET -> activeTab = BrokerTab.MARKET
            else -> closeOverlay()
        }
    }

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
            celebrationSeq += 1L
            haptics.trigger(BrokerHapticEvent.LEVEL_UP)
        }
    }

    fun evaluateMissions(
        didTrade: Boolean = false,
        didWinningSell: Boolean = false,
        didNewsTrade: Boolean = false,
        tradeVolumeAdded: Double = 0.0,
        boughtSharesAdded: Int = 0,
        soldSharesAdded: Int = 0,
        singleSaleProfit: Double = 0.0,
        tickWithHoldings: Boolean = false,
        didUseActiveSkill: Boolean = false,
        currentAssets: List<SimAsset> = assets,
        currentCash: Double = cash,
        currentPortfolio: Double = cash + assets.sumOf { it.sharesOwned * it.currentPrice },
        currentStreak: Int = winStreak,
        currentCumulativeProfit: Double = cumulativeProfit
    ) {
        val heldAssets = currentAssets.filter { it.sharesOwned > 0 }
        val heldCount = heldAssets.size
        val sectorCount = heldAssets.map { it.sectorRes }.distinct().size
        val profitableAssetsCount = heldAssets.count { it.currentPrice > it.avgCost + 0.01 }
        var bonusXp = 0
        var bonusCash = 0.0
        var completedCount = 0
        val newRounds = missionRounds.toMutableList()

        val streakPct = missionStreakBonusPct(missionStreak)
        val masterBonusPct = if (progress.hasSkill(BrokerSkill.MISSION_MASTER)) 25 else 0
        val totalBonusPct = streakPct + masterBonusPct
        val updated = missions.mapIndexed { slot, m ->
            val nextProgress = when (m.kind) {
                MissionKind.EXECUTE_TRADES -> if (didTrade) m.progress + 1 else m.progress
                MissionKind.WINNING_SELL -> if (didWinningSell) m.progress + 1 else m.progress
                MissionKind.HOLD_TWO_ASSETS -> maxOf(m.progress, heldCount)
                MissionKind.PROFIT_TARGET -> maxOf(m.progress, currentCumulativeProfit.toInt().coerceAtLeast(0))
                MissionKind.WIN_STREAK -> maxOf(m.progress, currentStreak)
                MissionKind.SECTOR_DIVERSIFY -> maxOf(m.progress, sectorCount)
                MissionKind.HIGH_VOL_TRADE -> if (didNewsTrade) m.progress + 1 else m.progress
                MissionKind.PORTFOLIO_GOAL -> maxOf(m.progress, currentPortfolio.toInt())
                MissionKind.TRADE_VOLUME -> m.progress + tradeVolumeAdded.toInt().coerceAtLeast(0)
                MissionKind.USE_ACTIVE_SKILL -> if (didUseActiveSkill) m.progress + 1 else m.progress
                MissionKind.BUY_SHARES_TOTAL -> m.progress + boughtSharesAdded.coerceAtLeast(0)
                MissionKind.MULTI_ASSET_PROFIT -> maxOf(m.progress, profitableAssetsCount)
                MissionKind.SELL_SHARES_TOTAL -> m.progress + soldSharesAdded.coerceAtLeast(0)
                MissionKind.REACH_CASH_RESERVE -> maxOf(m.progress, currentCash.toInt())
                MissionKind.HOLD_ALL_ASSETS -> maxOf(m.progress, heldCount)
                MissionKind.BIG_SINGLE_PROFIT -> maxOf(m.progress, singleSaleProfit.toInt().coerceAtLeast(0))
                MissionKind.LOW_RISK_DIVERSIFY -> maxOf(m.progress, sectorCount)
                MissionKind.QUICK_TICK_SURVIVE -> if (tickWithHoldings && heldCount > 0) m.progress + 1 else m.progress
            }
            val candidate = m.copy(progress = nextProgress)
            if (candidate.isDone) {
                val xpGain = candidate.xpReward + (candidate.xpReward * totalBonusPct / 100)
                val cashGain = candidate.cashReward + (candidate.cashReward * totalBonusPct / 100)
                bonusXp += xpGain
                bonusCash += cashGain.toDouble()
                completedCount += 1
                val nextRound = newRounds.getOrElse(slot) { 0 } + 1
                if (slot < newRounds.size) newRounds[slot] = nextRound
                createMissionForSlot(slot, nextRound)
            } else {
                candidate
            }
        }
        missions = updated
        if (completedCount > 0) {
            missionRounds = newRounds
            missionStreak += completedCount
            cash = (cash + bonusCash).coerceAtMost(MAX_REASONABLE_CASH)
            celebrationSeq += 1L
            haptics.trigger(BrokerHapticEvent.MISSION_COMPLETE)
            val nextBase = progress.copy(completedMissions = progress.completedMissions + completedCount)
            grantXp(bonusXp, nextBase)
            emitFeedback("$missionDoneText +$bonusXp XP · +$${bonusCash.toInt()}", true)
            persistAutosave()
        }
    }

    LaunchedEffect(tradeFeedback?.id) {
        if (tradeFeedback != null) {
            delay(2300L)
            tradeFeedback = null
        }
    }

    LaunchedEffect(levelUpBanner) {
        if (levelUpBanner != null) {
            delay(2900L)
            levelUpBanner = null
        }
    }

    // CEO-033: pausar la simulación fuera de primer plano (Lifecycle.RESUMED)
    LaunchedEffect(isPaused, showTutorial, showGuidedTour, showSavesDialog, showResetProgressDialog, speed2x, isLifecycleResumed) {
        if (isPaused || showTutorial || showGuidedTour || showSavesDialog || showResetProgressDialog || !isLifecycleResumed) return@LaunchedEffect
        val rng = Random(System.currentTimeMillis())
        var ticksUntilEvent = 4
        var queuedEventIdx = -1
        var queuedDirection = 1.0
        while (true) {
            delay(if (speed2x) 680L else 1250L)
            tickCount += 1L
            ticksUntilEvent -= 1
            if (newsActiveTicks > 0) newsActiveTicks -= 1

            val radarUnlocked = progress.hasSkill(BrokerSkill.NEWS_RADAR)
            val flashRadarActive = (activeSkillRemainingTicks[BrokerSkill.FLASH_RADAR.id] ?: 0) > 0
            val freezeActive = (activeSkillRemainingTicks[BrokerSkill.MARKET_FREEZE.id] ?: 0) > 0
            val rallyActive = (activeSkillRemainingTicks[BrokerSkill.GOLDEN_RALLY.id] ?: 0) > 0

            if (activeSkillRemainingTicks.isNotEmpty()) {
                activeSkillRemainingTicks = activeSkillRemainingTicks.mapValues { it.value - 1 }.filterValues { it > 0 }
                if (BrokerSkill.GOLDEN_RALLY.id !in activeSkillRemainingTicks) {
                    rallyTargetTicker = null
                }
            }
            if (activeSkillCooldownTicks.isNotEmpty()) {
                activeSkillCooldownTicks = activeSkillCooldownTicks.mapValues { it.value - 1 }.filterValues { it > 0 }
            }

            if (ticksUntilEvent == 2 || (flashRadarActive && radarForecast == null && ticksUntilEvent > 0)) {
                if (queuedEventIdx < 0) {
                    queuedEventIdx = rng.nextInt(assets.size)
                    queuedDirection = if (rng.nextBoolean()) 1.0 else -1.0
                }
                if (radarUnlocked || flashRadarActive) {
                    val forecastAsset = assets[queuedEventIdx]
                    radarForecast = RadarForecast(forecastAsset.ticker, queuedDirection > 0)
                    haptics.trigger(BrokerHapticEvent.NEWS_ALERT)
                }
            }

            val eventNow = ticksUntilEvent <= 0 && queuedEventIdx >= 0
            val eventIdx = if (eventNow) queuedEventIdx else -1
            val eventDir = queuedDirection
            val shieldOn = progress.hasSkill(BrokerSkill.STOP_LOSS_SHIELD)
            var anyShielded = false
            var anyFrozen = false

            val nextAssets = assets.mapIndexed { idx, asset ->
                val eventCatalyst = if (idx == eventIdx) eventDir else null
                val rallyCatalyst = if (rallyActive && asset.ticker == rallyTargetTicker) 1.0 else null
                val catalyst = when {
                    eventCatalyst != null && rallyCatalyst != null -> maxOf(eventCatalyst, rallyCatalyst)
                    rallyCatalyst != null -> rallyCatalyst
                    else -> eventCatalyst
                }
                val (candle, shielded) = nextCandleFor(
                    asset = asset,
                    rng = rng,
                    catalystDirection = catalyst,
                    shieldActive = shieldOn,
                    tickIndex = tickCount,
                    freezeLosses = freezeActive
                )
                if (shielded) {
                    if (freezeActive) anyFrozen = true else anyShielded = true
                }
                asset.copy(candles = (asset.candles + candle).takeLast(MAX_CANDLE_HISTORY))
            }
            assets = nextAssets

            // Pasiva: Interés de Caja cada 12 velas
            if (progress.hasSkill(BrokerSkill.CASH_YIELD) && tickCount % 12L == 0L && cash > 1.0) {
                val interest = (cash * 0.0035).coerceAtLeast(0.01)
                cash = (cash + interest).coerceAtMost(MAX_REASONABLE_CASH)
                emitFeedback(String.format(yieldPayoutTemplate, fmtMoney(interest)), true)
            }

            if (anyFrozen) {
                haptics.trigger(BrokerHapticEvent.SHIELD_SAVE)
                emitFeedback(freezeSavedText, true)
            } else if (anyShielded) {
                haptics.trigger(BrokerHapticEvent.SHIELD_SAVE)
                emitFeedback(shieldSavedText, true)
            }

            if (eventNow) {
                val chosen = nextAssets[eventIdx]
                newsTicker = resources.getString(newsResForAsset(chosen.ticker, eventDir > 0), chosen.ticker)
                newsActiveTicks = 3
                radarForecast = null
                ticksUntilEvent = rng.nextInt(5, 9)
                queuedEventIdx = -1
                haptics.trigger(BrokerHapticEvent.NEWS_ALERT)
            } else if (rng.nextInt(100) < 8 && radarForecast == null) {
                newsTicker = rallyNews
            }

            val nextPortfolio = cash + nextAssets.sumOf { it.sharesOwned * it.currentPrice }
            if (nextPortfolio > progress.bestPortfolio + 0.5) {
                val updatedBest = progress.copy(bestPortfolio = nextPortfolio)
                progress = updatedBest
                saveGameProgress(gamePrefs, updatedBest)
            }
            evaluateMissions(
                tickWithHoldings = true,
                currentAssets = nextAssets,
                currentCash = cash,
                currentPortfolio = nextPortfolio
            )
            if (tickCount % 5L == 0L) persistAutosave()
        }
    }

    val selectedAsset = assets.firstOrNull { it.ticker == selectedTicker } ?: assets.first()
    val spreadDiscountActive = progress.hasSkill(BrokerSkill.SPREAD_DISCOUNT)
    val investedValue = assets.sumOf { it.sharesOwned * it.currentPrice }
    val totalPortfolio = cash + investedValue
    val totalPnl = totalPortfolio - STARTING_CASH
    val totalPnlPct = (totalPnl / STARTING_CASH) * 100.0
    val maxBuyShares = maxAffordableShares(cash, selectedAsset, spreadDiscountActive)
    val effectiveBuyQty = when (orderQtyMode) {
        0 -> maxBuyShares
        else -> orderQtyMode.coerceAtMost(maxBuyShares)
    }
    val effectiveSellQty = when (orderQtyMode) {
        0 -> selectedAsset.sharesOwned
        else -> orderQtyMode.coerceAtMost(selectedAsset.sharesOwned)
    }

    fun buyShares(count: Int) {
        if (count <= 0 || count > maxBuyShares) {
            haptics.trigger(BrokerHapticEvent.ERROR)
            emitFeedback(errFundsText, false)
            return
        }
        val executionPrice = effectiveAskPrice(selectedAsset, spreadDiscountActive)
        val cost = computeBuyCost(selectedAsset, count, spreadDiscountActive)
        if (!cost.isFinite() || cost > cash + 0.0001) {
            haptics.trigger(BrokerHapticEvent.ERROR)
            emitFeedback(errFundsText, false)
            return
        }
        haptics.trigger(BrokerHapticEvent.BUY)
        cash = (cash - cost).coerceIn(0.0, MAX_REASONABLE_CASH)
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
        emitFeedback(String.format(boughtTemplate, count, selectedAsset.ticker, fmtMoney(executionPrice)), true)
        evaluateMissions(
            didTrade = true,
            didNewsTrade = newsActiveTicks > 0,
            tradeVolumeAdded = cost,
            boughtSharesAdded = count,
            currentAssets = nextAssets,
            currentPortfolio = cash + nextAssets.sumOf { it.sharesOwned * it.currentPrice }
        )
        persistAutosave()
    }

    fun sellShares(count: Int) {
        if (count <= 0 || selectedAsset.sharesOwned < count) {
            haptics.trigger(BrokerHapticEvent.ERROR)
            emitFeedback(errSharesText, false)
            return
        }
        val execution = computeSellExecution(
            asset = selectedAsset,
            count = count,
            turboActive = turboEnabled && progress.hasSkill(BrokerSkill.TURBO_15X),
            profitBoostActive = progress.hasSkill(BrokerSkill.PROFIT_BOOST),
            spreadDiscountActive = spreadDiscountActive
        )
        val realizedPnl = execution.realizedPnl
        cash = (cash + execution.finalProceeds).coerceIn(0.0, MAX_REASONABLE_CASH)

        val nextAssets = assets.map { asset ->
            if (asset.ticker == selectedAsset.ticker) {
                val remaining = asset.sharesOwned - count
                asset.copy(sharesOwned = remaining, avgCost = if (remaining == 0) 0.0 else asset.avgCost)
            } else asset
        }
        assets = nextAssets

        val isWin = realizedPnl > 0.005
        haptics.trigger(if (isWin) BrokerHapticEvent.SELL_WIN else BrokerHapticEvent.SELL_LOSS)
        val nextStreak = if (isWin) winStreak + 1 else 0
        winStreak = nextStreak
        val nextCumProfit = if (isWin) (cumulativeProfit + realizedPnl).coerceAtMost(MAX_REASONABLE_CASH) else cumulativeProfit
        cumulativeProfit = nextCumProfit

        val nextPortfolio = cash + nextAssets.sumOf { it.sharesOwned * it.currentPrice }
        val nextBest = maxOf(progress.bestPortfolio, nextPortfolio).coerceAtMost(MAX_REASONABLE_CASH)
        val nextBase = progress.copy(
            totalTrades = progress.totalTrades + 1,
            winningTrades = progress.winningTrades + if (isWin) 1 else 0,
            bestPortfolio = nextBest
        )
        grantXp(if (isWin) 28 else 12, nextBase)

        val sign = if (realizedPnl >= 0) "+" else "-"
        emitFeedback(String.format(soldTemplate, count, selectedAsset.ticker, sign, fmtMoney(abs(realizedPnl))), realizedPnl >= 0)
        evaluateMissions(
            didTrade = true,
            didWinningSell = isWin,
            didNewsTrade = newsActiveTicks > 0,
            tradeVolumeAdded = execution.finalProceeds,
            soldSharesAdded = count,
            singleSaleProfit = if (isWin) realizedPnl else 0.0,
            currentAssets = nextAssets,
            currentCash = cash,
            currentPortfolio = nextPortfolio,
            currentStreak = nextStreak,
            currentCumulativeProfit = nextCumProfit
        )
        persistAutosave()
    }

    fun unlockSkill(skill: BrokerSkill) {
        if (progress.hasSkill(skill) || progress.skillPoints < skill.costSp) {
            haptics.trigger(BrokerHapticEvent.ERROR)
            return
        }
        haptics.trigger(BrokerHapticEvent.SKILL_UNLOCK)
        val next = progress.copy(
            skillPoints = progress.skillPoints - skill.costSp,
            unlockedSkills = progress.unlockedSkills + skill.id
        )
        progress = next
        saveGameProgress(gamePrefs, next)
        if (skill == BrokerSkill.TURBO_15X) turboEnabled = true
        emitFeedback("${resources.getString(skill.titleRes)} ✓", true)
        persistAutosave()
    }

    fun activateSkill(skill: BrokerSkill) {
        if (!progress.hasSkill(skill) || skill.type != SkillType.ACTIVE) {
            haptics.trigger(BrokerHapticEvent.ERROR)
            return
        }
        if (skill.isToggle) {
            val nextEnabled = !turboEnabled
            turboEnabled = nextEnabled
            haptics.trigger(BrokerHapticEvent.TICK)
            if (nextEnabled) {
                emitFeedback(String.format(skillActivatedTemplate, resources.getString(skill.titleRes)), true)
                evaluateMissions(didUseActiveSkill = true)
            }
            persistAutosave()
            return
        }
        val running = (activeSkillRemainingTicks[skill.id] ?: 0) > 0
        val cooling = (activeSkillCooldownTicks[skill.id] ?: 0) > 0
        if (running || cooling) {
            haptics.trigger(BrokerHapticEvent.ERROR)
            return
        }
        haptics.trigger(BrokerHapticEvent.SKILL_UNLOCK)
        activeSkillRemainingTicks = activeSkillRemainingTicks + (skill.id to skill.durationTicks)
        activeSkillCooldownTicks = activeSkillCooldownTicks + (skill.id to (skill.durationTicks + skill.cooldownTicks))
        when (skill) {
            BrokerSkill.GOLDEN_RALLY -> {
                rallyTargetTicker = selectedAsset.ticker
            }
            BrokerSkill.FLASH_RADAR -> {
                val previewAsset = assets.random()
                val bullish = Random.nextBoolean()
                radarForecast = RadarForecast(previewAsset.ticker, bullish)
                haptics.trigger(BrokerHapticEvent.NEWS_ALERT)
            }
            else -> Unit
        }
        emitFeedback(String.format(skillActivatedTemplate, resources.getString(skill.titleRes)), true)
        evaluateMissions(didUseActiveSkill = true)
        persistAutosave()
    }

    fun resetGame() {
        haptics.trigger(BrokerHapticEvent.TICK)
        assets = initialBrokerAssets()
        selectedTicker = DEFAULT_TICKER
        cash = STARTING_CASH
        isPaused = false
        speed2x = false
        turboEnabled = false
        winStreak = 0
        missionStreak = 0
        cumulativeProfit = 0.0
        newsActiveTicks = 0
        activeSkillRemainingTicks = emptyMap()
        activeSkillCooldownTicks = emptyMap()
        rallyTargetTicker = null
        radarForecast = null
        tradeFeedback = null
        missionRounds = createInitialMissionRounds()
        missions = createInitialMissions()
        newsTicker = defaultNews
        persistAutosave()
    }

    fun resetAllProgress() {
        haptics.trigger(BrokerHapticEvent.TICK)
        pendingAutosaveSeq = 0L
        val freshProgress = GameProgress()
        progress = freshProgress
        saveGameProgress(gamePrefs, freshProgress)
        BrokerSaveManager.deleteSlot(gamePrefs, SAVE_SLOT_AUTO)
        resetGame()
        persistAutosave(immediate = true)
        saveSummaries = BrokerSaveManager.listAllSummaries(gamePrefs)
        emitFeedback(resources.getString(R.string.game_reset_progress_done), true)
    }

    fun toggleLandscape(target: Boolean) {
        haptics.trigger(BrokerHapticEvent.TICK)
        landscapeEnabled = target
        BrokerSaveManager.saveLandscapeEnabled(gamePrefs, target)
        persistAutosave()
    }

    fun toggleHaptics(target: Boolean) {
        hapticsEnabled = target
        BrokerSaveManager.saveHapticsEnabled(gamePrefs, target)
        if (target) haptics.trigger(BrokerHapticEvent.TICK)
    }

    val reduceMotion = LocalReduceMotion.current
    val trendColors = LocalTrendColors.current
    val liveTransition = rememberInfiniteTransition(label = "brokerHeaderLive")
    val liveDotAlpha by liveTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "brokerHeaderLiveAlpha"
    )
    val displayNews = radarForecast?.let { f ->
        String.format(radarHintTemplate, f.ticker, if (f.directionUp) radarUpWord else radarDownWord)
    } ?: newsTicker
    val missionsAlmostDone = missions.any { it.isAlmostDone }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onGloballyPositioned { coords -> overlayOriginInRoot = coords.positionInRoot() }
            .testTag("stock_minigame_overlay")
    ) {
        val isLandscapeLayout = maxWidth >= 560.dp && maxWidth > maxHeight
        val isUltraShortLandscape = maxHeight < 280.dp
        val useGranateIcon = LocalUseGranateIcon.current
        // Compose colapsa statusBars/navigationBars automáticamente a 0.dp cuando el modo inmersivo los oculta
        val safeModifier = Modifier
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()

        val logoBadge: @Composable (sizeDp: Int) -> Unit = { sz ->
            val brandShape = RoundedCornerShape(if (sz <= 36) 10.dp else 13.dp)
            Box(
                modifier = Modifier
                    .size(sz.dp)
                    .clip(brandShape)
                    .background(if (useGranateIcon) Color(0xFFFDF2F4) else Color(0xFFF4F7FB)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_home_bar_logo),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp)
                )
            }
        }

        val menuArrowRotation by animateFloatAsState(
            targetValue = if (headerMenuExpanded) 180f else 0f,
            animationSpec = if (reduceMotion) snap() else spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "headerSplitArrow"
        )
        val headerMenuExpandedState = stringResource(R.string.converter_menu_expanded)
        val headerMenuCollapsedState = stringResource(R.string.converter_menu_collapsed)
        val headerMenuCd = stringResource(R.string.game_header_menu_cd)

        val headerSplitButton: @Composable (compactBar: Boolean) -> Unit = { compactBar ->
            Box(
                modifier = Modifier
                    .bringIntoViewRequester(headerBringIntoView)
                    .tourTarget(GuidedTourTarget.HEADER_ACTIONS, registerTourTarget)
            ) {
                SplitButtonLayout(
                    leadingButton = {
                        SplitButtonDefaults.TonalLeadingButton(
                            onClick = {
                                haptics.trigger(BrokerHapticEvent.TICK)
                                isPaused = !isPaused
                            },
                            colors = if (isPaused) {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                ButtonDefaults.filledTonalButtonColors()
                            },
                            contentPadding = if (compactBar) {
                                PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                            } else {
                                PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                            },
                            modifier = Modifier
                                .then(if (compactBar) Modifier.height(32.dp) else Modifier)
                                .tourTarget(GuidedTourTarget.SPEED_PAUSE, registerTourTarget)
                                .testTag("game_pause_button")
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = stringResource(if (isPaused) R.string.game_play_cd else R.string.game_pause_cd),
                                modifier = Modifier.size(if (compactBar) 18.dp else 22.dp)
                            )
                        }
                    },
                    trailingButton = {
                        SplitButtonDefaults.TonalTrailingButton(
                            checked = headerMenuExpanded,
                            onCheckedChange = { headerMenuExpanded = it },
                            contentPadding = if (compactBar) {
                                PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            } else {
                                PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                            },
                            modifier = Modifier
                                .then(if (compactBar) Modifier.height(32.dp) else Modifier)
                                .tourTarget(GuidedTourTarget.HAPTICS_RESET, registerTourTarget)
                                .semantics {
                                    stateDescription = if (headerMenuExpanded) headerMenuExpandedState else headerMenuCollapsedState
                                    contentDescription = headerMenuCd
                                }
                                .testTag("game_header_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(if (compactBar) 18.dp else SplitButtonDefaults.TrailingIconSize)
                                    .graphicsLayer { rotationZ = menuArrowRotation }
                            )
                        }
                    }
                )

                DropdownMenu(
                    expanded = headerMenuExpanded,
                    onDismissRequest = { headerMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.game_menu_speed_title)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.FastForward,
                                contentDescription = null,
                                tint = if (speed2x) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (speed2x) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
                            ) {
                                Text(
                                    text = stringResource(if (speed2x) R.string.game_speed_2x else R.string.game_speed_1x),
                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                    color = if (speed2x) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        },
                        onClick = {
                            haptics.trigger(BrokerHapticEvent.TICK)
                            speed2x = !speed2x
                            headerMenuExpanded = false
                        },
                        modifier = Modifier.testTag("game_speed_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.game_menu_haptics_title)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Vibration,
                                contentDescription = null,
                                tint = if (hapticsEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            Text(
                                text = stringResource(if (hapticsEnabled) R.string.game_menu_on else R.string.game_menu_off),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hapticsEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = {
                            toggleHaptics(!hapticsEnabled)
                            headerMenuExpanded = false
                        },
                        modifier = Modifier.testTag("game_haptics_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.game_menu_tutorial_title)) },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = null)
                        },
                        onClick = {
                            headerMenuExpanded = false
                            haptics.trigger(BrokerHapticEvent.TICK)
                            showTutorial = true
                        },
                        modifier = Modifier.testTag("game_tutorial_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.game_menu_tour_title)) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Explore, contentDescription = null)
                        },
                        onClick = {
                            headerMenuExpanded = false
                            startGuidedTour()
                        },
                        modifier = Modifier.testTag("game_guided_tour_button")
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.game_menu_saves_title)) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Save, contentDescription = null)
                        },
                        onClick = {
                            headerMenuExpanded = false
                            haptics.trigger(BrokerHapticEvent.TICK)
                            saveSummaries = BrokerSaveManager.listAllSummaries(gamePrefs)
                            showSavesDialog = true
                        },
                        modifier = Modifier.testTag("game_saves_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.game_menu_rotate_title)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.ScreenRotation,
                                contentDescription = null,
                                tint = if (landscapeEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            Text(
                                text = stringResource(if (landscapeEnabled) R.string.game_menu_on else R.string.game_menu_off),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (landscapeEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = {
                            headerMenuExpanded = false
                            toggleLandscape(!landscapeEnabled)
                        },
                        modifier = Modifier.testTag("game_landscape_button")
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.game_menu_reset_title)) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                        },
                        onClick = {
                            headerMenuExpanded = false
                            resetGame()
                        },
                        modifier = Modifier.testTag("game_reset_button")
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.game_menu_reset_progress_title),
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.DeleteForever,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            headerMenuExpanded = false
                            haptics.trigger(BrokerHapticEvent.TICK)
                            showResetProgressDialog = true
                        },
                        modifier = Modifier.testTag("game_reset_progress_button")
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.game_menu_close_title)) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Close, contentDescription = null)
                        },
                        onClick = {
                            headerMenuExpanded = false
                            closeOverlay()
                        },
                        modifier = Modifier.testTag("game_close_button")
                    )
                }
            }
        }

        val headerRow: @Composable () -> Unit = {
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
                    logoBadge(42)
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
                                color = if (isPaused) MaterialTheme.colorScheme.surfaceContainerHighest else trendColors.upAccent.copy(alpha = 0.16f)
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
                                        text = stringResource(if (isPaused) R.string.game_paused_badge else R.string.game_live_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPaused) MaterialTheme.colorScheme.onSurfaceVariant else trendColors.upAccent
                                    )
                                }
                            }
                        }
                    }
                }
                headerSplitButton(false)
            }
        }

        if (isLandscapeLayout) {
            // Desactivar el mínimo implícito de 48.dp de M3 solo en horizontal compacto para que
            // la gráfica de velas, la cartera y todos los botones quepan en pantallas de 310-360.dp+.
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(safeModifier)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    val showFullWidthDisclaimer = maxHeight >= 312.dp
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(if (showFullWidthDisclaimer) 5.dp else 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                logoBadge(26)
                                Text(
                                    text = stringResource(R.string.game_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isPaused) MaterialTheme.colorScheme.surfaceContainerHighest else trendColors.upAccent.copy(alpha = 0.16f)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .alpha(if (reduceMotion || isPaused) 1f else liveDotAlpha)
                                                .background(
                                                    if (isPaused) MaterialTheme.colorScheme.onSurfaceVariant else trendColors.upAccent,
                                                    CircleShape
                                                )
                                        )
                                        Text(
                                            text = stringResource(if (isPaused) R.string.game_paused_badge else R.string.game_live_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isPaused) MaterialTheme.colorScheme.onSurfaceVariant else trendColors.upAccent
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = "${stringResource(R.string.game_level_label, progress.level)} · ${stringResource(R.string.game_sp_badge, progress.skillPoints)}",
                                        style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                BrokerTabSelector(
                                    activeTab = activeTab,
                                    skillPoints = progress.skillPoints,
                                    missionsAlmostDone = missionsAlmostDone,
                                    compact = true,
                                    onSelect = {
                                        haptics.trigger(BrokerHapticEvent.TICK)
                                        activeTab = it
                                    },
                                    onRegisterTourTarget = registerTourTarget,
                                    modifier = Modifier.bringIntoViewRequester(tabsBringIntoView)
                                )
                            }
                            headerSplitButton(true)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Columna izquierda: gráfico y selector de activos ajustados dinámicamente sin scroll
                            Column(
                                modifier = Modifier
                                    .weight(1.48f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                BrokerAssetSelector(
                                    assets = assets,
                                    selectedTicker = selectedAsset.ticker,
                                    compact = true,
                                    onSelect = {
                                        haptics.trigger(BrokerHapticEvent.TICK)
                                        selectedTicker = it
                                    },
                                    modifier = Modifier
                                        .bringIntoViewRequester(assetBringIntoView)
                                        .tourTarget(GuidedTourTarget.ASSET_SELECTOR, registerTourTarget)
                                )
                                BrokerChartCard(
                                    selectedAsset = selectedAsset,
                                    chartMode = chartMode,
                                    showSma = showSma,
                                    candleWindow = candleWindow,
                                    tradeFeedback = tradeFeedback,
                                    chartHeight = null,
                                    compact = true,
                                    spreadDiscountActive = spreadDiscountActive,
                                    onChangeChartMode = {
                                        haptics.trigger(BrokerHapticEvent.TICK)
                                        chartMode = it
                                    },
                                    onToggleSma = {
                                        haptics.trigger(BrokerHapticEvent.TICK)
                                        showSma = !showSma
                                        BrokerSaveManager.saveShowSma(gamePrefs, showSma)
                                    },
                                    onCycleWindow = {
                                        haptics.trigger(BrokerHapticEvent.TICK)
                                        candleWindow = when (candleWindow) { 16 -> 28; 28 -> 40; else -> 16 }
                                        BrokerSaveManager.saveCandleWindow(gamePrefs, candleWindow)
                                    },
                                    onInspectCandle = { haptics.trigger(BrokerHapticEvent.CHART_SCRUB) },
                                    onRegisterTourTarget = registerTourTarget,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .bringIntoViewRequester(chartBringIntoView)
                                )
                            }

                            // Columna derecha: en Mercado los componentes llenan el 100% de la altura
                            // dinámicamente sin scroll ni huecos vacíos.
                            BoxWithConstraints(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                val rightTightness = ((290.dp - maxHeight) / 42.dp).coerceIn(0f, 1f)
                                val rightRoominess = ((maxHeight - 275.dp) / 65.dp).coerceIn(0f, 1f)
                                val rightGap = if (activeTab == BrokerTab.MARKET) {
                                    androidx.compose.ui.unit.lerp(
                                        androidx.compose.ui.unit.lerp(5.dp, 3.dp, rightTightness),
                                        8.dp,
                                        rightRoominess
                                    )
                                } else {
                                    5.dp
                                }
                                if (activeTab == BrokerTab.MARKET) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(rightGap)
                                    ) {
                                        BrokerPortfolioCard(
                                            totalPortfolio = totalPortfolio,
                                            totalPnl = totalPnl,
                                            totalPnlPct = totalPnlPct,
                                            bestPortfolio = progress.bestPortfolio,
                                            cash = cash,
                                            investedValue = investedValue,
                                            compact = true,
                                            collapseFraction = rightTightness,
                                            roominess = rightRoominess,
                                            modifier = Modifier
                                                .bringIntoViewRequester(portfolioBringIntoView)
                                                .tourTarget(GuidedTourTarget.PORTFOLIO_CARD, registerTourTarget)
                                        )
                                        BrokerNewsStrip(
                                            displayText = displayNews,
                                            isRadar = radarForecast != null,
                                            compact = true,
                                            tightness = rightTightness,
                                            roominess = rightRoominess,
                                            modifier = Modifier
                                                .bringIntoViewRequester(newsBringIntoView)
                                                .tourTarget(GuidedTourTarget.NEWS_STRIP, registerTourTarget)
                                        )
                                        BrokerOrderPanel(
                                            selectedAsset = selectedAsset,
                                            orderQtyMode = orderQtyMode,
                                            effectiveBuyQty = effectiveBuyQty,
                                            effectiveSellQty = effectiveSellQty,
                                            hasTurboSkill = progress.hasSkill(BrokerSkill.TURBO_15X),
                                            turboEnabled = turboEnabled,
                                            spreadDiscountActive = spreadDiscountActive,
                                            compact = true,
                                            tightness = rightTightness,
                                            roominess = rightRoominess,
                                            fillAvailableHeight = true,
                                            onSelectQty = { haptics.trigger(BrokerHapticEvent.TICK); orderQtyMode = it },
                                            onToggleTurbo = { activateSkill(BrokerSkill.TURBO_15X) },
                                            onBuy = ::buyShares,
                                            onSell = ::sellShares,
                                            onRegisterTourTarget = registerTourTarget,
                                            modifier = Modifier
                                                .weight(1f)
                                                .bringIntoViewRequester(orderBringIntoView)
                                        )
                                        if (!showFullWidthDisclaimer) {
                                            Text(
                                                text = stringResource(R.string.game_disclaimer),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 9.sp,
                                                    lineHeight = 10.sp
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                } else {
                                    val landscapeScrollState = rememberScrollState()
                                    val density = LocalDensity.current
                                    val bgColor = MaterialTheme.colorScheme.background
                                    val landscapeCollapseFraction by remember(landscapeScrollState, density) {
                                        derivedStateOf {
                                            val rangePx = with(density) { 110.dp.toPx() }.coerceAtLeast(1f)
                                            (landscapeScrollState.value.toFloat() / rangePx).coerceIn(0f, 1f)
                                        }
                                    }
                                    var landscapePortfolioHeightPx by remember { mutableIntStateOf(0) }
                                    val landscapePortfolioHeightDp = with(density) { landscapePortfolioHeightPx.toDp() }
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .verticalScroll(landscapeScrollState)
                                                .padding(
                                                    top = if (landscapePortfolioHeightPx > 0) landscapePortfolioHeightDp + 6.dp else 88.dp,
                                                    bottom = 4.dp
                                                ),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            BrokerLevelStrip(progress = progress)
                                            if (activeTab == BrokerTab.MISSIONS) {
                                                BrokerMissionsView(
                                                    progress = progress,
                                                    winStreak = winStreak,
                                                    missionStreak = missionStreak,
                                                    missions = missions
                                                )
                                            } else {
                                                BrokerSkillsView(
                                                    progress = progress,
                                                    turboEnabled = turboEnabled,
                                                    activeSkillRemainingTicks = activeSkillRemainingTicks,
                                                    activeSkillCooldownTicks = activeSkillCooldownTicks,
                                                    onUnlockSkill = ::unlockSkill,
                                                    onActivateSkill = ::activateSkill
                                                )
                                            }
                                            if (!showFullWidthDisclaimer) {
                                                Text(
                                                    text = stringResource(R.string.game_disclaimer),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .align(Alignment.TopCenter)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(bgColor)
                                                    .onSizeChanged { landscapePortfolioHeightPx = it.height }
                                            ) {
                                                BrokerPortfolioCard(
                                                    totalPortfolio = totalPortfolio,
                                                    totalPnl = totalPnl,
                                                    totalPnlPct = totalPnlPct,
                                                    bestPortfolio = progress.bestPortfolio,
                                                    cash = cash,
                                                    investedValue = investedValue,
                                                    compact = true,
                                                    collapseFraction = landscapeCollapseFraction,
                                                    modifier = Modifier
                                                        .bringIntoViewRequester(portfolioBringIntoView)
                                                        .tourTarget(GuidedTourTarget.PORTFOLIO_CARD, registerTourTarget)
                                                )
                                            }
                                            // Difuminado alfa progresivo bajo la tarjeta de Patrimonio (sin desenfoque)
                                            Spacer(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(13.dp)
                                                    .background(
                                                        Brush.verticalGradient(
                                                            0.0f to bgColor.copy(alpha = 0.85f),
                                                            0.45f to bgColor.copy(alpha = 0.34f),
                                                            1.0f to Color.Transparent
                                                        )
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (showFullWidthDisclaimer) {
                            Text(
                                text = stringResource(R.string.game_disclaimer),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        } else {
            // Composición vertical edge-to-edge: barra y tarjeta de Patrimonio fijas que se
            // reducen ligeramente al hacer scroll; debajo llevan el difuminado alfa (sin desenfoque).
            val layoutDirection = LocalLayoutDirection.current
            val edgeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
            val portraitScrollState = rememberScrollState()
            val bgColor = MaterialTheme.colorScheme.background
            val density = LocalDensity.current
            val portraitCollapseFraction by remember(portraitScrollState, density) {
                derivedStateOf {
                    val rangePx = with(density) { 120.dp.toPx() }.coerceAtLeast(1f)
                    (portraitScrollState.value.toFloat() / rangePx).coerceIn(0f, 1f)
                }
            }
            var pinnedTopHeightPx by remember { mutableIntStateOf(0) }
            val pinnedTopHeightDp = with(density) { pinnedTopHeightPx.toDp() }
            val startPad = edgeInsets.calculateStartPadding(layoutDirection) + 16.dp
            val endPad = edgeInsets.calculateEndPadding(layoutDirection) + 16.dp

            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(portraitScrollState)
                        .padding(
                            start = startPad,
                            end = endPad,
                            top = if (pinnedTopHeightPx > 0) {
                                pinnedTopHeightDp + 12.dp
                            } else {
                                edgeInsets.calculateTopPadding() + 194.dp
                            },
                            bottom = edgeInsets.calculateBottomPadding() + 16.dp
                        )
                        .widthIn(max = 680.dp)
                        .align(Alignment.TopCenter),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BrokerLevelStrip(progress = progress)
                    BrokerTabSelector(
                        activeTab = activeTab,
                        skillPoints = progress.skillPoints,
                        missionsAlmostDone = missionsAlmostDone,
                        onSelect = {
                            haptics.trigger(BrokerHapticEvent.TICK)
                            activeTab = it
                        },
                        onRegisterTourTarget = registerTourTarget,
                        modifier = Modifier.bringIntoViewRequester(tabsBringIntoView)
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
                            missionStreak = missionStreak,
                            missions = missions
                        )
                        BrokerTab.SKILLS -> BrokerSkillsView(
                            progress = progress,
                            turboEnabled = turboEnabled,
                            activeSkillRemainingTicks = activeSkillRemainingTicks,
                            activeSkillCooldownTicks = activeSkillCooldownTicks,
                            onUnlockSkill = ::unlockSkill,
                            onActivateSkill = ::activateSkill
                        )
                        BrokerTab.MARKET -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            BrokerNewsStrip(
                                displayText = displayNews,
                                isRadar = radarForecast != null,
                                modifier = Modifier
                                    .bringIntoViewRequester(newsBringIntoView)
                                    .tourTarget(GuidedTourTarget.NEWS_STRIP, registerTourTarget)
                            )
                            BrokerAssetSelector(
                                assets = assets,
                                selectedTicker = selectedAsset.ticker,
                                onSelect = {
                                    haptics.trigger(BrokerHapticEvent.TICK)
                                    selectedTicker = it
                                },
                                modifier = Modifier
                                    .bringIntoViewRequester(assetBringIntoView)
                                    .tourTarget(GuidedTourTarget.ASSET_SELECTOR, registerTourTarget)
                            )
                            BrokerChartCard(
                                selectedAsset = selectedAsset,
                                chartMode = chartMode,
                                showSma = showSma,
                                candleWindow = candleWindow,
                                tradeFeedback = tradeFeedback,
                                chartHeight = 256.dp,
                                spreadDiscountActive = spreadDiscountActive,
                                onChangeChartMode = {
                                    haptics.trigger(BrokerHapticEvent.TICK)
                                    chartMode = it
                                },
                                onToggleSma = {
                                    haptics.trigger(BrokerHapticEvent.TICK)
                                    showSma = !showSma
                                    BrokerSaveManager.saveShowSma(gamePrefs, showSma)
                                },
                                onCycleWindow = {
                                    haptics.trigger(BrokerHapticEvent.TICK)
                                    candleWindow = when (candleWindow) { 16 -> 28; 28 -> 40; else -> 16 }
                                    BrokerSaveManager.saveCandleWindow(gamePrefs, candleWindow)
                                },
                                onInspectCandle = { haptics.trigger(BrokerHapticEvent.CHART_SCRUB) },
                                onRegisterTourTarget = registerTourTarget,
                                modifier = Modifier.bringIntoViewRequester(chartBringIntoView)
                            )
                            BrokerOrderPanel(
                                selectedAsset = selectedAsset,
                                orderQtyMode = orderQtyMode,
                                effectiveBuyQty = effectiveBuyQty,
                                effectiveSellQty = effectiveSellQty,
                                hasTurboSkill = progress.hasSkill(BrokerSkill.TURBO_15X),
                                turboEnabled = turboEnabled,
                                spreadDiscountActive = spreadDiscountActive,
                                onSelectQty = { haptics.trigger(BrokerHapticEvent.TICK); orderQtyMode = it },
                                onToggleTurbo = { activateSkill(BrokerSkill.TURBO_15X) },
                                onBuy = ::buyShares,
                                onSell = ::sellShares,
                                onRegisterTourTarget = registerTourTarget,
                                modifier = Modifier.bringIntoViewRequester(orderBringIntoView)
                            )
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

                // Cabecera + Patrimonio fijos con difuminado/desenfoque al 50% debajo (sin franja blanca sólida)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bgColor)
                            .onSizeChanged { pinnedTopHeightPx = it.height }
                            .padding(
                                start = startPad,
                                end = endPad,
                                top = edgeInsets.calculateTopPadding() + 8.dp,
                                bottom = 0.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp)
                                .align(Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            headerRow()
                            BrokerPortfolioCard(
                                totalPortfolio = totalPortfolio,
                                totalPnl = totalPnl,
                                totalPnlPct = totalPnlPct,
                                bestPortfolio = progress.bestPortfolio,
                                cash = cash,
                                investedValue = investedValue,
                                compact = false,
                                collapseFraction = portraitCollapseFraction,
                                modifier = Modifier
                                    .bringIntoViewRequester(portfolioBringIntoView)
                                    .tourTarget(GuidedTourTarget.PORTFOLIO_CARD, registerTourTarget)
                            )
                        }
                    }
                    // Difuminado alfa progresivo bajo la tarjeta de Patrimonio (sin desenfoque)
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(13.dp)
                            .background(
                                Brush.verticalGradient(
                                    0.0f to bgColor.copy(alpha = 0.85f),
                                    0.45f to bgColor.copy(alpha = 0.34f),
                                    1.0f to Color.Transparent
                                )
                            )
                            .testTag("game_portfolio_fade")
                    )
                }
            }
        }

        // Explosión de confeti al completar misión o subir de nivel
        MissionCelebrationBurst(burstKey = celebrationSeq)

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
                        Icon(Icons.Rounded.EmojiEvents, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                        Text(
                            text = stringResource(R.string.game_level_up_banner, lvl),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }

        BrokerSavesDialog(
            visible = showSavesDialog,
            summaries = saveSummaries,
            landscapeEnabled = landscapeEnabled,
            hapticsEnabled = hapticsEnabled,
            onToggleLandscape = ::toggleLandscape,
            onToggleHaptics = ::toggleHaptics,
            onSaveSlot = { slotId ->
                val ok = BrokerSaveManager.saveSnapshot(gamePrefs, slotId, captureSnapshot())
                saveSummaries = BrokerSaveManager.listAllSummaries(gamePrefs)
                haptics.trigger(if (ok) BrokerHapticEvent.SAVE_OK else BrokerHapticEvent.ERROR)
                if (ok) {
                    emitFeedback(resources.getString(R.string.game_saves_saved_feedback, slotId), true)
                } else {
                    emitFeedback(autosaveErrorText, false)
                }
            },
            onLoadSlot = { slotId ->
                val loaded = BrokerSaveManager.loadSnapshot(gamePrefs, slotId)
                if (loaded != null) {
                    applySnapshot(loaded)
                    persistAutosave(immediate = true)
                    showSavesDialog = false
                    haptics.trigger(BrokerHapticEvent.LOAD_OK)
                    val msg = if (slotId == SAVE_SLOT_AUTO) {
                        resources.getString(R.string.game_saves_auto_loaded_feedback)
                    } else {
                        resources.getString(R.string.game_saves_loaded_feedback, slotId)
                    }
                    emitFeedback(msg, true)
                } else {
                    haptics.trigger(BrokerHapticEvent.ERROR)
                    emitFeedback(resources.getString(R.string.game_saves_load_error), false)
                }
            },
            onDeleteSlot = { slotId ->
                if (slotId == SAVE_SLOT_AUTO) pendingAutosaveSeq = 0L
                BrokerSaveManager.deleteSlot(gamePrefs, slotId)
                saveSummaries = BrokerSaveManager.listAllSummaries(gamePrefs)
                haptics.trigger(BrokerHapticEvent.TICK)
                emitFeedback(resources.getString(R.string.game_saves_deleted_feedback, slotId), true)
            },
            onDismiss = { showSavesDialog = false }
        )

        BrokerTutorialOverlay(
            visible = showTutorial,
            onStart = {
                haptics.trigger(BrokerHapticEvent.SKILL_UNLOCK)
                dismissTutorial()
            },
            onStepChanged = { haptics.trigger(BrokerHapticEvent.TICK) },
            onLaunchGuidedTour = ::startGuidedTour
        )

        BrokerGuidedTourOverlay(
            visible = showGuidedTour,
            stepIndex = guidedTourStep,
            targetsInRoot = tourTargets,
            overlayOriginInRoot = overlayOriginInRoot,
            onStepChange = { next ->
                haptics.trigger(BrokerHapticEvent.TICK)
                guidedTourStep = next.coerceIn(0, GUIDED_TOUR_STEPS.lastIndex)
            },
            onDismiss = {
                haptics.trigger(BrokerHapticEvent.TICK)
                closeGuidedTour()
            },
            onFinish = {
                haptics.trigger(BrokerHapticEvent.SKILL_UNLOCK)
                closeGuidedTour()
            }
        )

        if (showResetProgressDialog) {
            AlertDialog(
                onDismissRequest = { showResetProgressDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.DeleteForever,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                title = {
                    Text(stringResource(R.string.game_reset_progress_dialog_title))
                },
                text = {
                    Text(stringResource(R.string.game_reset_progress_dialog_body))
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showResetProgressDialog = false
                            resetAllProgress()
                        },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.testTag("game_reset_progress_confirm")
                    ) {
                        Text(stringResource(R.string.game_reset_progress_confirm))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showResetProgressDialog = false },
                        modifier = Modifier.testTag("game_reset_progress_cancel")
                    ) {
                        Text(stringResource(R.string.game_reset_progress_cancel))
                    }
                },
                modifier = Modifier.testTag("game_reset_progress_dialog")
            )
        }
    }
}
