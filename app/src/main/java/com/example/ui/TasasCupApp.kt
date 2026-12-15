package com.example.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CurrencyExchange
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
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
import com.example.ui.components.BackdropBlurGlassSurface
import com.example.ui.components.BottomProgressiveBlurOverlay
import com.example.ui.components.glassTopHighlight
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.ConverterScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.viewmodel.ConverterViewModel
import com.example.ui.viewmodel.HistoryViewModel
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.SettingsViewModel
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object HistoryRoute
@Serializable data object ConverterRoute
@Serializable data object SettingsRoute
@Serializable data object AboutRoute

private data class TopDestination(
    val route: Any,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TopDestinations = listOf(
    TopDestination(
        route = HomeRoute,
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Filled.CurrencyExchange,
        unselectedIcon = Icons.Outlined.CurrencyExchange,
        testTag = "nav_home"
    ),
    TopDestination(
        route = HistoryRoute,
        labelRes = R.string.nav_history,
        selectedIcon = Icons.AutoMirrored.Filled.ShowChart,
        unselectedIcon = Icons.AutoMirrored.Outlined.ShowChart,
        testTag = "nav_history"
    ),
    TopDestination(
        route = ConverterRoute,
        labelRes = R.string.nav_converter,
        selectedIcon = Icons.Filled.Calculate,
        unselectedIcon = Icons.Outlined.Calculate,
        testTag = "nav_converter"
    ),
    TopDestination(
        route = SettingsRoute,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings"
    ),
    TopDestination(
        route = AboutRoute,
        labelRes = R.string.nav_about,
        selectedIcon = Icons.Filled.Info,
        unselectedIcon = Icons.Outlined.Info,
        testTag = "nav_about"
    )
)

private fun NavDestination?.topRouteIndex(): Int {
    if (this == null) return 0
    return TopDestinations.indexOfFirst { hasRoute(it.route::class) }.takeIf { it >= 0 } ?: 0
}

@Composable
fun TasasCupApp(
    widthSizeClass: WindowWidthSizeClass,
    initialTabExtra: String? = null,
    onConsumeTabExtra: () -> Unit = {},
    homeViewModel: HomeViewModel = hiltViewModel(),
    historyViewModel: HistoryViewModel = hiltViewModel(),
    converterViewModel: ConverterViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val useNavigationRail = widthSizeClass != WindowWidthSizeClass.Compact
    val haptic = LocalHapticFeedback.current
    val hazeState = rememberHazeState()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    fun navigateTo(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(initialTabExtra) {
        when (initialTabExtra) {
            com.example.MainActivity.TAB_CONVERTER -> {
                navigateTo(ConverterRoute)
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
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
                                    tapTrigger++
                                    navigateTo(dest.route)
                                },
                                interactionSource = interactionSource,
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary
                                ),
                                icon = {
                                    AnimatedNavIcon(
                                        destination = dest,
                                        selected = selected,
                                        pressed = pressed,
                                        tapTrigger = tapTrigger,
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

                val reduceMotion = LocalReduceMotion.current
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    enterTransition = {
                        if (reduceMotion) {
                            EnterTransition.None
                        } else {
                            val fromIdx = initialState.destination.topRouteIndex()
                            val toIdx = targetState.destination.topRouteIndex()
                            val dir = if (toIdx >= fromIdx) 1 else -1
                            fadeIn(
                                animationSpec = tween(
                                    durationMillis = 175,
                                    delayMillis = 95,
                                    easing = FastOutSlowInEasing
                                )
                            ) + slideInHorizontally(
                                animationSpec = tween(
                                    durationMillis = 185,
                                    delayMillis = 95,
                                    easing = FastOutSlowInEasing
                                ),
                                initialOffsetX = { width -> dir * (width / 22) }
                            )
                        }
                    },
                    exitTransition = {
                        if (reduceMotion) {
                            ExitTransition.None
                        } else {
                            val fromIdx = initialState.destination.topRouteIndex()
                            val toIdx = targetState.destination.topRouteIndex()
                            val dir = if (toIdx >= fromIdx) 1 else -1
                            fadeOut(
                                animationSpec = tween(
                                    durationMillis = 85,
                                    easing = FastOutSlowInEasing
                                )
                            ) + slideOutHorizontally(
                                animationSpec = tween(
                                    durationMillis = 85,
                                    easing = FastOutSlowInEasing
                                ),
                                targetOffsetX = { width -> -dir * (width / 24) }
                            )
                        }
                    },
                    popEnterTransition = {
                        if (reduceMotion) {
                            EnterTransition.None
                        } else {
                            fadeIn(
                                animationSpec = tween(
                                    durationMillis = 175,
                                    delayMillis = 95,
                                    easing = FastOutSlowInEasing
                                )
                            ) + slideInHorizontally(
                                animationSpec = tween(
                                    durationMillis = 185,
                                    delayMillis = 95,
                                    easing = FastOutSlowInEasing
                                ),
                                initialOffsetX = { width -> -(width / 22) }
                            )
                        }
                    },
                    popExitTransition = {
                        if (reduceMotion) {
                            ExitTransition.None
                        } else {
                            fadeOut(
                                animationSpec = tween(
                                    durationMillis = 85,
                                    easing = FastOutSlowInEasing
                                )
                            ) + slideOutHorizontally(
                                animationSpec = tween(
                                    durationMillis = 85,
                                    easing = FastOutSlowInEasing
                                ),
                                targetOffsetX = { width -> width / 24 }
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable<HomeRoute> {
                        val state by homeViewModel.uiState.collectAsStateWithLifecycle()
                        HomeScreen(
                            uiState = state,
                            widthSizeClass = widthSizeClass,
                            hazeState = hazeState,
                            onSelectTab = homeViewModel::selectTab,
                            onRefresh = { homeViewModel.refresh(forceRefresh = true) },
                            onOpenDetail = homeViewModel::openDetail,
                            onSetPrimaryCurrency = homeViewModel::setPrimaryCurrency,
                            onNavigateToConverter = { code ->
                                converterViewModel.selectCurrency(code)
                                navigateTo(ConverterRoute)
                            },
                            onNavigateToHistory = { code ->
                                historyViewModel.selectInformalCurrencyFromHome(code)
                                navigateTo(HistoryRoute)
                            },
                            onDismissError = homeViewModel::dismissError
                        )
                    }

                    composable<HistoryRoute> {
                        val state by historyViewModel.uiState.collectAsStateWithLifecycle()
                        HistoryScreen(
                            uiState = state,
                            hazeState = hazeState,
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
                            hazeState = hazeState,
                            onSelectCurrency = converterViewModel::selectCurrency,
                            onToggleDirection = converterViewModel::toggleDirection,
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
                            hazeState = hazeState,
                            onSetPrimaryCurrency = settingsViewModel::setPrimaryCurrency,
                            onSetSyncInterval = settingsViewModel::setSyncIntervalMinutes,
                            onSetThemeMode = settingsViewModel::setThemeMode,
                            onSetAccentPalette = settingsViewModel::setAccentPalette,
                            onSetDynamicColor = settingsViewModel::setDynamicColor,
                            onSetRateAlertsEnabled = settingsViewModel::setRateAlertsEnabled,
                            onUpdateRateAlertRule = settingsViewModel::updateRateAlertRule,
                            onSetSyncSourcePreference = settingsViewModel::setSyncSourcePreference,
                            onSetIncludeBccOfficial = settingsViewModel::setIncludeBccOfficial,
                            onSaveApiKey = settingsViewModel::saveApiKey,
                            onClearApiKey = settingsViewModel::clearApiKey
                        )
                    }

                    composable<AboutRoute> {
                        val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
                        AboutScreen(
                            hazeState = hazeState,
                            liveCurrenciesCount = homeState.bundle?.informal?.size ?: 0
                        )
                    }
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
    }
}

@Composable
private fun FloatingBottomNavBar(
    currentDestination: NavDestination?,
    hazeState: HazeState,
    onSelectDestination: (TopDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current

    BackdropBlurGlassSurface(
        hazeState = hazeState,
        shape = RoundedCornerShape(32.dp),
        tintColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f)
        ),
        shadowElevation = 10.dp,
        modifier = modifier.testTag("floating_nav_bar")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TopDestinations.forEach { dest ->
                val isSelected = currentDestination?.hasRoute(dest.route::class) == true
                val interactionSource = remember { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                var tapTrigger by remember { mutableIntStateOf(0) }

                val pillColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Transparent
                    },
                    animationSpec = if (reduceMotion) snap() else spring(
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "floatingNavPillColor"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    label = "floatingNavContentColor"
                )

                val pillCorner by animateDpAsState(
                    targetValue = if (pressed) 16.dp else 24.dp,
                    animationSpec = if (reduceMotion) snap() else spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "floatingNavPillCorner"
                )
                val navPillShape = RoundedCornerShape(pillCorner)

                Surface(
                    shape = navPillShape,
                    color = pillColor,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(min = 48.dp)
                        .clip(navPillShape)
                        .glassTopHighlight(
                            shape = navPillShape,
                            fadeDistance = 18.dp,
                            strokeWidthPx = 1.5f,
                            highlightColor = Color.White.copy(alpha = if (isSelected) 0.78f else 0f)
                        )
                        .semantics { selected = isSelected }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = androidx.compose.material3.ripple(),
                            role = Role.Tab,
                            onClick = {
                                tapTrigger++
                                onSelectDestination(dest)
                            }
                        )
                        .testTag(dest.testTag)
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = if (isSelected) 12.dp else 10.dp,
                            vertical = 10.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        AnimatedNavIcon(
                            destination = dest,
                            selected = isSelected,
                            pressed = pressed,
                            tapTrigger = tapTrigger,
                            tint = contentColor
                        )
                        AnimatedVisibility(
                            visible = isSelected,
                            enter = if (reduceMotion) fadeIn(snap()) else {
                                fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                                    expandHorizontally(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        ),
                                        expandFrom = Alignment.Start
                                    )
                            },
                            exit = if (reduceMotion) fadeOut(snap()) else {
                                fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                                    shrinkHorizontally(
                                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                        shrinkTowards = Alignment.Start
                                    )
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(Modifier.width(5.dp))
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

@Composable
private fun AnimatedNavIcon(
    destination: TopDestination,
    selected: Boolean,
    pressed: Boolean,
    tapTrigger: Int,
    tint: Color
) {
    val reduceMotion = LocalReduceMotion.current

    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.84f else 1f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "navPressScale"
    )

    val bounceScale = remember { Animatable(1f) }
    val hopOffset = remember { Animatable(0f) }
    val spinRotation = remember { Animatable(0f) }

    LaunchedEffect(tapTrigger, selected) {
        if (reduceMotion) {
            bounceScale.snapTo(1f)
            hopOffset.snapTo(0f)
            spinRotation.snapTo(0f)
            return@LaunchedEffect
        }
        if (tapTrigger > 0 || selected) {
            launch {
                try {
                    bounceScale.snapTo(if (tapTrigger > 0) 0.88f else 0.94f)
                    bounceScale.animateTo(
                        targetValue = 1.16f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                    bounceScale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                } finally {
                    bounceScale.snapTo(1f)
                }
            }

            when (destination.route) {
                HomeRoute -> {
                    if (tapTrigger > 0) {
                        launch {
                            try {
                                spinRotation.snapTo(0f)
                                spinRotation.animateTo(
                                    targetValue = 360f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            } finally {
                                spinRotation.snapTo(0f)
                            }
                        }
                    } else {
                        spinRotation.snapTo(0f)
                    }
                }
                HistoryRoute -> {
                    launch {
                        try {
                            spinRotation.animateTo(
                                targetValue = -12f,
                                animationSpec = spring(stiffness = Spring.StiffnessMedium)
                            )
                            spinRotation.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        } finally {
                            spinRotation.snapTo(0f)
                        }
                    }
                    launch {
                        try {
                            hopOffset.animateTo(
                                targetValue = -3f,
                                animationSpec = spring(stiffness = Spring.StiffnessMedium)
                            )
                            hopOffset.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        } finally {
                            hopOffset.snapTo(0f)
                        }
                    }
                }
                ConverterRoute -> {
                    launch {
                        try {
                            hopOffset.animateTo(
                                targetValue = -4f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                            hopOffset.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        } finally {
                            hopOffset.snapTo(0f)
                        }
                    }
                }
                SettingsRoute -> {
                    if (tapTrigger > 0) {
                        launch {
                            try {
                                spinRotation.snapTo(0f)
                                spinRotation.animateTo(
                                    targetValue = 60f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            } finally {
                                spinRotation.snapTo(0f)
                            }
                        }
                    } else {
                        spinRotation.snapTo(0f)
                    }
                }
                AboutRoute -> {
                    launch {
                        try {
                            spinRotation.animateTo(
                                targetValue = -14f,
                                animationSpec = spring(stiffness = Spring.StiffnessMedium)
                            )
                            spinRotation.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        } finally {
                            spinRotation.snapTo(0f)
                        }
                    }
                    launch {
                        try {
                            hopOffset.animateTo(
                                targetValue = -3f,
                                animationSpec = spring(stiffness = Spring.StiffnessMedium)
                            )
                            hopOffset.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        } finally {
                            hopOffset.snapTo(0f)
                        }
                    }
                }
            }
        } else {
            bounceScale.snapTo(1f)
            hopOffset.snapTo(0f)
            spinRotation.snapTo(0f)
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.graphicsLayer {
            val totalScale = pressScale * bounceScale.value
            scaleX = totalScale
            scaleY = totalScale
            translationY = hopOffset.value * density
            rotationZ = spinRotation.value
        }
    ) {
        AnimatedContent(
            targetState = selected,
            transitionSpec = {
                if (reduceMotion) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    (fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                        scaleIn(
                            initialScale = 0.78f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        )) togetherWith (fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                        scaleOut(targetScale = 0.85f))
                }
            },
            label = "navIconSwap"
        ) { isSelected ->
            Icon(
                imageVector = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
                contentDescription = stringResource(destination.labelRes),
                tint = tint
            )
        }
    }
}
