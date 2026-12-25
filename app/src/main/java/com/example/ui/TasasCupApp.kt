package com.example.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import com.example.domain.model.AppUpdateState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.domain.model.RateEntry
import com.example.domain.model.RateHistoryPoint
import com.example.ui.components.AnimatedUpdateNavBadge
import com.example.ui.components.BackdropBlurGlassSurface
import com.example.ui.components.BottomProgressiveBlurOverlay
import com.example.ui.components.ConfirmPrimaryCurrencyDialog
import com.example.ui.components.CurrencyDetailOverlay
import com.example.ui.components.ExpressiveAnimatedNavIcon
import com.example.ui.components.NavIconKind
import com.example.ui.components.glassTopHighlight
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.ConverterScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StockMiniGameOverlay
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.viewmodel.AppUpdateViewModel
import com.example.ui.viewmodel.ConverterViewModel
import com.example.ui.viewmodel.HistoryViewModel
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.SettingsViewModel
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.serialization.Serializable
import java.io.File

@Serializable data object HomeRoute
@Serializable data object HistoryRoute
@Serializable data object ConverterRoute
@Serializable data object SettingsRoute
@Serializable data object AboutRoute

private data class TopDestination(
    val route: Any,
    @StringRes val labelRes: Int,
    val iconKind: NavIconKind,
    val testTag: String
)

private val TopDestinations = listOf(
    TopDestination(
        route = HomeRoute,
        labelRes = R.string.nav_home,
        iconKind = NavIconKind.HOME_CUP_EXCHANGE,
        testTag = "nav_home"
    ),
    TopDestination(
        route = HistoryRoute,
        labelRes = R.string.nav_history,
        iconKind = NavIconKind.HISTORY_LINE,
        testTag = "nav_history"
    ),
    TopDestination(
        route = ConverterRoute,
        labelRes = R.string.nav_converter,
        iconKind = NavIconKind.CONVERTER_CALC,
        testTag = "nav_converter"
    ),
    TopDestination(
        route = SettingsRoute,
        labelRes = R.string.nav_settings,
        iconKind = NavIconKind.SETTINGS_GEAR,
        testTag = "nav_settings"
    ),
    TopDestination(
        route = AboutRoute,
        labelRes = R.string.nav_about,
        iconKind = NavIconKind.ABOUT_INFO,
        testTag = "nav_about"
    )
)

private class DetailOverlayCache {
    var entry: RateEntry? = null
    var history: List<RateHistoryPoint> = emptyList()
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun TasasCupApp(
    widthSizeClass: WindowWidthSizeClass,
    initialTabExtra: String? = null,
    onConsumeTabExtra: () -> Unit = {},
    showWhatsNewFromNotification: Boolean = false,
    onConsumeWhatsNewNotification: () -> Unit = {},
    showUpdateModalFromNotification: Boolean = false,
    onConsumeUpdateModalNotification: () -> Unit = {},
    snowfallEnabled: Boolean = true,
    homeViewModel: HomeViewModel = hiltViewModel(),
    historyViewModel: HistoryViewModel = hiltViewModel(),
    converterViewModel: ConverterViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    appUpdateViewModel: AppUpdateViewModel = hiltViewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val useNavigationRail = widthSizeClass != WindowWidthSizeClass.Compact
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val hazeState = rememberHazeState()
    val detailBackdropHazeState = rememberHazeState()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
    val updateState by appUpdateViewModel.uiState.collectAsStateWithLifecycle()
    val updateChannel by appUpdateViewModel.channel.collectAsStateWithLifecycle()
    val automaticUpdates by appUpdateViewModel.automatic.collectAsStateWithLifecycle()
    val lastUpdateCheck by appUpdateViewModel.lastCheck.collectAsStateWithLifecycle()
    val dismissedReleaseKey by appUpdateViewModel.dismissedReleaseKey.collectAsStateWithLifecycle()
    val developerToolsEnabled by appUpdateViewModel.developerToolsEnabled.collectAsStateWithLifecycle()
    val isSimulatingUpdate by appUpdateViewModel.isSimulatingUpdate.collectAsStateWithLifecycle()

    LaunchedEffect(automaticUpdates) {
        if (automaticUpdates) appUpdateViewModel.checkOnOpen()
    }
    LaunchedEffect(showUpdateModalFromNotification) {
        if (showUpdateModalFromNotification) {
            appUpdateViewModel.clearSessionDismissal()
            if (updateState is com.example.domain.model.AppUpdateState.Idle ||
                updateState is com.example.domain.model.AppUpdateState.UpToDate
            ) {
                appUpdateViewModel.checkForUpdates()
            }
            onConsumeUpdateModalNotification()
        }
    }
    val whatsNewVisible = com.example.ui.components.UpdateWhatsNew(
        forceShowFromNotification = showWhatsNewFromNotification,
        onConsumeNotificationFlag = onConsumeWhatsNewNotification
    )

    val installLaunchErrorMsg = stringResource(R.string.updates_install_launch_error)
    val isOnHome = currentDestination?.hasRoute<HomeRoute>() == true
    var pendingPrimaryCurrency by rememberSaveable { mutableStateOf<String?>(null) }
    var showStockGameFromFab by rememberSaveable { mutableStateOf(false) }
    val detailCache = remember { DetailOverlayCache() }

    val installScope = rememberCoroutineScope()
    fun launchApkInstaller(apkFile: File) {
        installScope.launch {
            try {
                context.startActivity(appUpdateViewModel.buildInstallIntent(apkFile))
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                Toast.makeText(context, installLaunchErrorMsg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun openInstallPermissionSettings() {
        try {
            context.startActivity(appUpdateViewModel.buildInstallPermissionIntent())
        } catch (_: Exception) {
            Toast.makeText(context, installLaunchErrorMsg, Toast.LENGTH_SHORT).show()
        }
    }

    val modalRelease = when (val st = updateState) {
        is com.example.domain.model.AppUpdateState.UpdateAvailable -> st.release
        is com.example.domain.model.AppUpdateState.Downloading -> st.release
        is com.example.domain.model.AppUpdateState.ReadyToInstall -> st.release
        is com.example.domain.model.AppUpdateState.Error -> if (st.isDownloadError) st.release else null
        else -> null
    }
    if (!whatsNewVisible && modalRelease != null && appUpdateViewModel.releaseSessionKey(modalRelease) != dismissedReleaseKey) {
        com.example.ui.components.UpdateAvailableModal(
            updateState = updateState,
            onDownloadUpdate = appUpdateViewModel::downloadUpdate,
            onCancelDownload = appUpdateViewModel::cancelDownload,
            onInstallApk = ::launchApkInstaller,
            onOpenInstallPermissionSettings = ::openInstallPermissionSettings,
            onDismissLater = { appUpdateViewModel.dismissUpdateModalForSession(modalRelease) }
        )
    }

    LaunchedEffect(appUpdateViewModel, context) {
        appUpdateViewModel.autoInstallRequests.collect { apkFile ->
            if (appUpdateViewModel.canInstallPackages()) {
                launchApkInstaller(apkFile)
            }
        }
    }

    val detailEntry = remember(homeState.selectedDetailCode, homeState.bundle) {
        homeState.selectedDetailCode?.let { code ->
            homeState.bundle?.informal?.firstOrNull { it.code == code }
        }
    }
    if (detailEntry != null) {
        detailCache.entry = detailEntry
        detailCache.history = homeState.detailHistory7d
    }
    val activeDetailEntry = detailEntry ?: detailCache.entry
    val activeDetailHistory = if (detailEntry != null) homeState.detailHistory7d else detailCache.history

    LaunchedEffect(isOnHome) {
        if (!isOnHome && homeState.selectedDetailCode != null) {
            homeViewModel.openDetail(null)
        }
    }

    BackHandler(enabled = pendingPrimaryCurrency != null) {
        pendingPrimaryCurrency = null
    }
    BackHandler(enabled = isOnHome && detailEntry != null && pendingPrimaryCurrency == null) {
        homeViewModel.openDetail(null)
    }

    fun navigateTo(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val hasUpdate = modalRelease != null
    LaunchedEffect(initialTabExtra) {
        when (initialTabExtra) {
            com.example.MainActivity.TAB_CONVERTER -> {
                navigateTo(ConverterRoute)
                onConsumeTabExtra()
            }
            com.example.MainActivity.TAB_SETTINGS -> {
                navigateTo(SettingsRoute)
                onConsumeTabExtra()
            }
            com.example.MainActivity.TAB_HISTORY -> {
                navigateTo(HistoryRoute)
                onConsumeTabExtra()
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        SharedTransitionLayout(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(state = detailBackdropHazeState)
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                if (useNavigationRail) {
                    NavigationRail(
                        modifier = Modifier
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        TopDestinations.forEach { dest ->
                            val selected = currentDestination?.hasRoute(dest.route::class) == true
                            val interactionSource = remember { MutableInteractionSource() }
                            val pressed by interactionSource.collectIsPressedAsState()
                            var tapTrigger by remember { mutableIntStateOf(0) }

                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (selected) tapTrigger++
                                    navigateTo(dest.route)
                                },
                                interactionSource = interactionSource,
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary
                                ),
                                icon = {
                                    NavIconWithUpdateBadge(
                                        destination = dest,
                                        selected = selected,
                                        pressed = pressed,
                                        tapTrigger = tapTrigger,
                                        showUpdateBadge = hasUpdate && dest.route == SettingsRoute,
                                        tint = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes), maxLines = 1) },
                                alwaysShowLabel = false,
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clipToBounds()
                        .background(MaterialTheme.colorScheme.background)
                        .hazeSource(state = hazeState)
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = HomeRoute,
                        enterTransition = {
                            if (reduceMotion) {
                                EnterTransition.None
                            } else {
                                fadeIn(
                                    animationSpec = tween(
                                        durationMillis = 170,
                                        delayMillis = 75,
                                        easing = FastOutSlowInEasing
                                    )
                                ) + scaleIn(
                                    initialScale = 0.985f,
                                    animationSpec = tween(
                                        durationMillis = 170,
                                        delayMillis = 75,
                                        easing = FastOutSlowInEasing
                                    )
                                )
                            }
                        },
                        exitTransition = {
                            if (reduceMotion) {
                                ExitTransition.None
                            } else {
                                fadeOut(
                                    animationSpec = tween(
                                        durationMillis = 80,
                                        easing = LinearOutSlowInEasing
                                    )
                                )
                            }
                        },
                        popEnterTransition = {
                            if (reduceMotion) {
                                EnterTransition.None
                            } else {
                                fadeIn(
                                    animationSpec = tween(
                                        durationMillis = 170,
                                        delayMillis = 75,
                                        easing = FastOutSlowInEasing
                                    )
                                ) + scaleIn(
                                    initialScale = 0.985f,
                                    animationSpec = tween(
                                        durationMillis = 170,
                                        delayMillis = 75,
                                        easing = FastOutSlowInEasing
                                    )
                                )
                            }
                        },
                        popExitTransition = {
                            if (reduceMotion) {
                                ExitTransition.None
                            } else {
                                fadeOut(
                                    animationSpec = tween(
                                        durationMillis = 80,
                                        easing = LinearOutSlowInEasing
                                    )
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable<HomeRoute> {
                            HomeScreen(
                                uiState = homeState,
                                widthSizeClass = widthSizeClass,
                                sharedTransitionScope = this@SharedTransitionLayout,
                                onSelectTab = homeViewModel::selectTab,
                                onRefresh = { homeViewModel.refresh(forceRefresh = true) },
                                onOpenDetail = homeViewModel::openDetail,
                                onNavigateToConverter = { code ->
                                    converterViewModel.selectCurrency(code)
                                    navigateTo(ConverterRoute)
                                },
                                onDismissError = homeViewModel::dismissError,
                                onOpenStockGame = { showStockGameFromFab = true }
                            )
                        }

                        composable<HistoryRoute> {
                            val state by historyViewModel.uiState.collectAsStateWithLifecycle()
                            HistoryScreen(
                                uiState = state,
                                onSelectMarketMode = historyViewModel::selectMarketMode,
                                onSelectBccSegment = historyViewModel::selectBccSegment,
                                onSelectCurrency = historyViewModel::selectCurrency,
                                onSelectRange = historyViewModel::selectRange,
                                onSelectChartMode = historyViewModel::selectChartMode,
                                onToggleComparisonCurrency = historyViewModel::toggleComparisonCurrency
                            )
                        }

                        composable<ConverterRoute> {
                            val state by converterViewModel.uiState.collectAsStateWithLifecycle()
                            ConverterScreen(
                                uiState = state,
                                widthSizeClass = widthSizeClass,
                                onSelectCurrency = converterViewModel::selectCurrency,
                                onToggleDirection = converterViewModel::toggleDirection,
                                onAdjustRateOffset = converterViewModel::adjustRateOffset,
                                onSetRateOffsetText = converterViewModel::setRateOffsetText,
                                onResetRateOffset = converterViewModel::resetRateOffset,
                                onAppendDigit = converterViewModel::appendDigit,
                                onBackspace = converterViewModel::backspace,
                                onClear = converterViewModel::clear,
                                onQuickAmount = converterViewModel::setQuickAmount
                            )
                        }

                        composable<SettingsRoute> {
                            val state by settingsViewModel.uiState.collectAsStateWithLifecycle()
                            SettingsScreen(
                                uiState = state,
                                onSetPrimaryCurrency = settingsViewModel::setPrimaryCurrency,
                                onSetSecondaryAlertCurrency = settingsViewModel::setSecondaryAlertCurrency,
                                onSetSyncInterval = settingsViewModel::setSyncIntervalMinutes,
                                onSetThemeMode = settingsViewModel::setThemeMode,
                                onSetAccentPalette = settingsViewModel::setAccentPalette,
                                onSetDynamicColor = settingsViewModel::setDynamicColor,
                                onSetSnowfallEnabled = settingsViewModel::setSnowfallEnabled,
                                onSetRateAlertsEnabled = settingsViewModel::setRateAlertsEnabled,
                                onUpdateRateAlertConfig = settingsViewModel::updateRateAlertConfig,
                                onSetIncludeBccOfficial = settingsViewModel::setIncludeBccOfficial,
                                updateChannel = updateChannel,
                                automaticUpdates = automaticUpdates,
                                lastUpdateCheck = lastUpdateCheck,
                                onUpdateChannel = appUpdateViewModel::changeChannel,
                                onAutomaticUpdates = appUpdateViewModel::setAutomatic,
                                updateState = updateState,
                                onCheckForUpdates = appUpdateViewModel::checkForUpdates,
                                onDownloadUpdate = appUpdateViewModel::downloadUpdate,
                                onCancelUpdateDownload = appUpdateViewModel::cancelDownload,
                                onInstallUpdate = ::launchApkInstaller,
                                onOpenInstallPermissionSettings = ::openInstallPermissionSettings,
                                onRefreshInstallPermission = appUpdateViewModel::refreshInstallPermission,
                                developerToolsEnabled = developerToolsEnabled,
                                isSimulatingUpdate = isSimulatingUpdate,
                                nextSimulatedVersionName = appUpdateViewModel.nextSimulatedVersionName,
                                onToggleSimulateUpdate = appUpdateViewModel::setSimulatedUpdateEnabled,
                                onOpenSimulatedUpdateModal = appUpdateViewModel::showUpdateModal,
                                onDisableDeveloperTools = appUpdateViewModel::disableDeveloperTools
                            )
                        }

                        composable<AboutRoute> {
                            AboutScreen(
                                liveCurrenciesCount = homeState.bundle?.informal?.size ?: 0,
                                updateState = updateState,
                                onCheckForUpdates = appUpdateViewModel::checkForUpdates,
                                onDownloadUpdate = appUpdateViewModel::downloadUpdate,
                                onCancelUpdateDownload = appUpdateViewModel::cancelDownload,
                                onInstallUpdate = ::launchApkInstaller,
                                onOpenInstallPermissionSettings = ::openInstallPermissionSettings,
                                onRefreshInstallPermission = appUpdateViewModel::refreshInstallPermission,
                                onUnlockDeveloperTools = appUpdateViewModel::unlockDeveloperTools
                            )
                        }
                    }

                    // Los copos se dibujan dentro de hazeSource para caer detrás de la barra flotante
                    // y del desenfoque progresivo inferior (visibles difuminados bajo el cristal).
                    com.example.ui.components.SnowfallOverlay(
                        enabled = snowfallEnabled && !showStockGameFromFab,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Desenfoque progresivo en el extremo inferior de la pantalla
            BottomProgressiveBlurOverlay(
                hazeState = hazeState,
                totalHeight = if (useNavigationRail) navBarBottom + 36.dp else navBarBottom + 78.dp,
                modifier = Modifier.align(Alignment.BottomCenter)
            )

                    // Barra de navegación flotante posicionada más abajo con cristal desenfocado Haze
                    if (!useNavigationRail) {
                        FloatingBottomNavBar(
                            currentDestination = currentDestination,
                            hazeState = hazeState,
                            hasUpdate = hasUpdate,
                            onSelectDestination = { dest ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                navigateTo(dest.route)
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(start = 10.dp, end = 10.dp, bottom = 4.dp)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = isOnHome && detailEntry != null,
                    enter = if (reduceMotion) EnterTransition.None else fadeIn(
                        tween(durationMillis = 180, easing = FastOutSlowInEasing)
                    ),
                    exit = if (reduceMotion) ExitTransition.None else fadeOut(
                        tween(durationMillis = 180, easing = FastOutSlowInEasing)
                    )
                ) {
                    activeDetailEntry?.let { entry ->
                        CurrencyDetailOverlay(
                            entry = entry,
                            history7d = activeDetailHistory,
                            isPrimary = entry.code == homeState.primaryCurrency,
                            backdropHazeState = detailBackdropHazeState,
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = this@AnimatedVisibility,
                            onSetPrimary = { pendingPrimaryCurrency = entry.code },
                            onOpenConverter = {
                                homeViewModel.openDetail(null)
                                converterViewModel.selectCurrency(entry.code)
                                navigateTo(ConverterRoute)
                            },
                            onOpenHistory = {
                                homeViewModel.openDetail(null)
                                historyViewModel.selectInformalCurrencyFromHome(entry.code)
                                navigateTo(HistoryRoute)
                            },
                            onClose = { homeViewModel.openDetail(null) }
                        )
                    }
                }

                pendingPrimaryCurrency?.let { candidateCode ->
                    ConfirmPrimaryCurrencyDialog(
                        targetCode = candidateCode,
                        onConfirm = {
                            pendingPrimaryCurrency = null
                            homeViewModel.setPrimaryCurrency(candidateCode)
                            homeViewModel.openDetail(null)
                        },
                        onDismiss = { pendingPrimaryCurrency = null }
                    )
                }

                if (showStockGameFromFab) {
                    Dialog(
                        onDismissRequest = { showStockGameFromFab = false },
                        properties = DialogProperties(
                            usePlatformDefaultWidth = false,
                            decorFitsSystemWindows = false
                        )
                    ) {
                        StockMiniGameOverlay(onDismiss = { showStockGameFromFab = false })
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingBottomNavBar(
    currentDestination: NavDestination?,
    hazeState: HazeState,
    onSelectDestination: (TopDestination) -> Unit,
    modifier: Modifier = Modifier,
    hasUpdate: Boolean = false
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelMedium
    val navPillShape = RoundedCornerShape(24.dp)
    val navBarShape = RoundedCornerShape(32.dp)
    val innerTrackShape = RoundedCornerShape(26.dp)

    val selectedIndex = TopDestinations.indexOfFirst {
        currentDestination?.hasRoute(it.route::class) == true
    }.takeIf { it >= 0 } ?: 0

    val resolvedLabels = TopDestinations.map { stringResource(it.labelRes) }
    val collapsedWidthPx = with(density) { 48.dp.toPx() }
    val spacingPx = with(density) { 2.dp.toPx() }
    val expandedChromePx = with(density) { (12.dp + 24.dp + 5.dp + 12.dp).toPx() }

    // Anchos finales pre-calculados para que el indicador adopte el tamaño del tab destino
    // desde el primer frame del recorrido (sin encogerse al ancho solo-ícono durante el viaje).
    val targetExpandedWidthsPx = remember(resolvedLabels, labelStyle, density) {
        resolvedLabels.map { label ->
            val labelW = textMeasurer.measure(
                text = label,
                style = labelStyle,
                maxLines = 1,
                softWrap = false
            ).size.width.toFloat()
            max(collapsedWidthPx, expandedChromePx + labelW)
        }
    }

    val measuredRowBounds = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val computedTargetOffsetPx = selectedIndex * (collapsedWidthPx + spacingPx)
    val computedTargetWidthPx = targetExpandedWidthsPx.getOrElse(selectedIndex) { collapsedWidthPx }

    var isReady by remember { mutableStateOf(false) }
    var selectedTabPressed by remember { mutableStateOf(false) }
    var rowMaxWidthPx by remember { mutableStateOf(0f) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        isReady = true
    }

    val slideOffsetSpec = if (!isReady || reduceMotion) {
        snap()
    } else {
        spring<Float>(
            dampingRatio = 0.68f,
            stiffness = 560f
        )
    }
    val slideWidthSpec = if (!isReady || reduceMotion) {
        snap()
    } else {
        spring<Float>(
            dampingRatio = 0.72f,
            stiffness = 620f
        )
    }

    val indicatorOffsetPxState = animateFloatAsState(
        targetValue = computedTargetOffsetPx,
        animationSpec = slideOffsetSpec,
        label = "floatingNavIndicatorOffset"
    )
    val indicatorWidthPxState = animateFloatAsState(
        targetValue = computedTargetWidthPx,
        animationSpec = slideWidthSpec,
        label = "floatingNavIndicatorWidth"
    )

    val indicatorPressScale by animateFloatAsState(
        targetValue = if (selectedTabPressed && !reduceMotion) 0.94f else 1f,
        animationSpec = if (reduceMotion) {
            snap()
        } else if (selectedTabPressed) {
            tween(durationMillis = 80, easing = FastOutSlowInEasing)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        },
        label = "floatingNavIndicatorPressScale"
    )

    BackdropBlurGlassSurface(
        hazeState = hazeState,
        shape = navBarShape,
        tintColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f)
        ),
        shadowElevation = 10.dp,
        modifier = modifier
            .clip(navBarShape)
            .testTag("floating_nav_bar")
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .clip(innerTrackShape)
                .onGloballyPositioned { coords ->
                    val w = coords.size.width.toFloat()
                    if (w > 0f && abs(w - rowMaxWidthPx) > 0.5f) {
                        rowMaxWidthPx = w
                    }
                }
        ) {
            // Indicador único deslizante recortado y acotado dentro de la barra (nunca se desborda)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(innerTrackShape),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .layout { measurable, constraints ->
                            val maxW = constraints.maxWidth.coerceAtLeast(0)
                            val targetW = indicatorWidthPxState.value.roundToInt()
                                .coerceIn(0, maxW)
                            val placeable = measurable.measure(
                                constraints.copy(minWidth = targetW, maxWidth = targetW)
                            )
                            layout(targetW, placeable.height) {
                                placeable.placeRelative(0, 0)
                            }
                        }
                        .graphicsLayer {
                            val currentW = size.width
                            val boundMaxX = (rowMaxWidthPx - currentW).coerceAtLeast(0f)
                            translationX = indicatorOffsetPxState.value.coerceIn(0f, boundMaxX)
                            scaleX = indicatorPressScale
                            scaleY = indicatorPressScale
                        }
                        .clip(navPillShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .glassTopHighlight(
                            shape = navPillShape,
                            fadeDistance = 18.dp,
                            strokeWidthPx = 1.5f,
                            highlightColor = Color.White.copy(alpha = 0.30f)
                        )
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TopDestinations.forEachIndexed { index, dest ->
                    val isSelected = index == selectedIndex
                    val interactionSource = remember { MutableInteractionSource() }
                    val pressed by interactionSource.collectIsPressedAsState()
                    var tapTrigger by remember { mutableIntStateOf(0) }

                    LaunchedEffect(isSelected, pressed) {
                        if (isSelected) {
                            selectedTabPressed = pressed
                        }
                    }

                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = if (reduceMotion) snap() else tween(
                            durationMillis = 150,
                            easing = FastOutSlowInEasing
                        ),
                        label = "floatingNavContentColor"
                    )

                    val pressScale by animateFloatAsState(
                        targetValue = if (pressed && !reduceMotion) 0.92f else 1f,
                        animationSpec = if (reduceMotion) {
                            snap()
                        } else if (pressed) {
                            tween(durationMillis = 80, easing = FastOutSlowInEasing)
                        } else {
                            spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        },
                        label = "floatingNavPressScale"
                    )
                    val pillHorizontalPadding by animateDpAsState(
                        targetValue = if (isSelected) 12.dp else 10.dp,
                        animationSpec = if (reduceMotion) snap() else spring(
                            dampingRatio = 0.86f,
                            stiffness = 750f
                        ),
                        label = "floatingNavPillPadH"
                    )

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                val x = coords.positionInParent().x
                                val w = coords.size.width.toFloat()
                                if (w > 0f) {
                                    val prev = measuredRowBounds[index]
                                    if (prev == null || abs(prev.first - x) > 0.5f || abs(prev.second - w) > 0.5f) {
                                        measuredRowBounds[index] = x to w
                                    }
                                }
                            }
                            .heightIn(min = 48.dp)
                            .widthIn(min = 48.dp)
                            .graphicsLayer {
                                scaleX = pressScale
                                scaleY = pressScale
                            }
                            .clip(navPillShape)
                            .semantics { selected = isSelected }
                            .clickable(
                                interactionSource = interactionSource,
                                indication = androidx.compose.material3.ripple(
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                ),
                                role = Role.Tab,
                                onClick = {
                                    if (isSelected) {
                                        tapTrigger++
                                    }
                                    onSelectDestination(dest)
                                }
                            )
                            .testTag(dest.testTag)
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = pillHorizontalPadding,
                                vertical = 10.dp
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            NavIconWithUpdateBadge(
                                destination = dest,
                                selected = isSelected,
                                pressed = false,
                                tapTrigger = tapTrigger,
                                showUpdateBadge = hasUpdate && dest.route == SettingsRoute,
                                tint = contentColor
                            )
                            AnimatedVisibility(
                                visible = isSelected,
                                enter = if (reduceMotion) fadeIn(snap()) else {
                                    fadeIn(tween(durationMillis = 150, easing = FastOutSlowInEasing)) +
                                        expandHorizontally(
                                            animationSpec = spring(
                                                dampingRatio = 0.86f,
                                                stiffness = 750f
                                            ),
                                            expandFrom = Alignment.Start
                                        )
                                },
                                exit = if (reduceMotion) fadeOut(snap()) else {
                                    fadeOut(tween(durationMillis = 100, easing = FastOutSlowInEasing)) +
                                        shrinkHorizontally(
                                            animationSpec = spring<IntSize>(
                                                dampingRatio = 0.90f,
                                                stiffness = 850f
                                            ),
                                            shrinkTowards = Alignment.Start
                                        )
                                }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Spacer(
                                        Modifier.width(
                                            if (hasUpdate && dest.route == SettingsRoute) 8.dp else 5.dp
                                        )
                                    )
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = contentColor,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavIconWithUpdateBadge(
    destination: TopDestination,
    selected: Boolean,
    pressed: Boolean,
    tapTrigger: Int,
    showUpdateBadge: Boolean,
    tint: Color
) {
    Box(contentAlignment = Alignment.Center) {
        ExpressiveAnimatedNavIcon(
            kind = destination.iconKind,
            contentDescription = stringResource(destination.labelRes),
            selected = selected,
            pressed = pressed,
            tapTrigger = tapTrigger,
            tint = tint
        )
        if (showUpdateBadge) {
            AnimatedUpdateNavBadge(
                contentDescription = stringResource(R.string.updates_nav_badge_cd),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .testTag("settings_update_nav_badge")
            )
        }
    }
}

