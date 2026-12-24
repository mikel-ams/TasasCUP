package com.example.ui.screens

import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.R
import com.example.data.remote.parser.BccRatesParser
import com.example.data.repository.RatesBundle
import com.example.domain.model.BankRate
import com.example.domain.model.RateEntry
import kotlin.math.abs
import kotlin.math.roundToInt
import com.example.ui.components.AnimatedDeltaBadge
import com.example.ui.components.AutoPingPongMarqueeText
import com.example.ui.components.CurrencyMorphAvatar
import com.example.ui.components.CurrencySymbolIcon
import com.example.ui.components.ExpressiveMorphSurface
import com.example.ui.components.HomeRatesSkeleton
import com.example.ui.components.TopFixedBlurredHeader
import com.example.ui.components.currencyIconResFor
import com.example.ui.components.defaultFixedHeaderHeightDp
import com.example.ui.components.glassTopHighlight
import com.example.ui.components.rememberMorphingPillShape
import com.example.ui.components.rememberMorphingToggleShape
import com.example.ui.theme.CondensedHeroBadgeFontFamily
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalTrendColors
import com.example.ui.theme.LocalUseGranateIcon
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.heroRateFontFamily
import com.example.ui.viewmodel.HomeUiState
import com.example.ui.viewmodel.MarketTab
import com.example.ui.viewmodel.SyncStatus
import com.example.util.Formatters
import com.example.util.SummaryImagePalette
import com.example.util.SummaryImageSharer
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val CRYPTO_CURRENCY_CODES = setOf(
    "USDT", "USDT_TRC20", "TETHER",
    "BTC", "BITCOIN",
    "TRX", "TRON",
    "ETH", "LTC", "SOL", "USDC", "BNB", "TON"
)

private fun isCryptoCurrencyCode(code: String): Boolean =
    code.trim().uppercase(java.util.Locale.US) in CRYPTO_CURRENCY_CODES

private data class HeroScrollProgress(
    val headerAlpha: Float,
    val heroTopPx: Int,
    val collapseFraction: Float
)

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalSharedTransitionApi::class
)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    widthSizeClass: WindowWidthSizeClass,
    sharedTransitionScope: SharedTransitionScope,
    onSelectTab: (MarketTab) -> Unit,
    onRefresh: () -> Unit,
    onOpenDetail: (String?) -> Unit,
    onNavigateToConverter: (String) -> Unit,
    onDismissError: () -> Unit,
    onOpenStockGame: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val shareScope = rememberCoroutineScope()
    val shareChooserTitle = stringResource(R.string.home_share_rates)
    val shareImageError = stringResource(R.string.home_share_image_error)
    val haptic = LocalHapticFeedback.current
    val pullState = rememberPullToRefreshState()
    var fabExpanded by rememberSaveable { mutableStateOf(false) }
    val trendColors = LocalTrendColors.current
    val colorScheme = MaterialTheme.colorScheme
    val useGranateIcon = LocalUseGranateIcon.current

    BackHandler(enabled = fabExpanded && uiState.selectedDetailCode == null) {
        fabExpanded = false
    }

    val columns = when (widthSizeClass) {
        WindowWidthSizeClass.Compact -> 1
        else -> 2
    }

    val defaultHeaderHeight = defaultFixedHeaderHeightDp()
    var headerHeightDp by remember { mutableStateOf(defaultHeaderHeight) }
    val topHeaderHazeState = rememberHazeState()
    val gridState = rememberLazyGridState()
    val reduceCardMotion = LocalReduceMotion.current
    var hasInitialStaggerPlayed by rememberSaveable { mutableStateOf(false) }
    var lastSelectedTab by rememberSaveable { mutableStateOf(uiState.selectedTab) }
    val marketTabAnim = remember { Animatable(1f) }
    var marketSlideDir by remember { mutableStateOf(1f) }

    LaunchedEffect(uiState.selectedTab) {
        if (uiState.selectedTab != lastSelectedTab) {
            marketSlideDir = if (uiState.selectedTab == MarketTab.FORMAL) 1f else -1f
            lastSelectedTab = uiState.selectedTab
            gridState.scrollToItem(0)
            if (reduceCardMotion) {
                marketTabAnim.snapTo(1f)
            } else {
                marketTabAnim.snapTo(0f)
                marketTabAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    LaunchedEffect(uiState.bundle != null) {
        if (uiState.bundle != null && !hasInitialStaggerPlayed) {
            delay(360)
            hasInitialStaggerPlayed = true
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onRefresh()
            },
            state = pullState,
            indicator = {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = headerHeightDp + 4.dp)
                ) {
                    if (uiState.isRefreshing) {
                        ContainedLoadingIndicator(modifier = Modifier.size(44.dp))
                    } else if (pullState.distanceFraction > 0.05f) {
                        val frac = pullState.distanceFraction.coerceIn(0f, 1f)
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            tonalElevation = 4.dp,
                            modifier = Modifier.graphicsLayer {
                                alpha = frac
                                scaleX = 0.6f + 0.4f * frac
                                scaleY = 0.6f + 0.4f * frac
                            }
                        ) {
                            LoadingIndicator(
                                progress = { frac },
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(32.dp)
                            )
                        }
                    } else {
                        PullToRefreshDefaults.Indicator(
                            state = pullState,
                            isRefreshing = false
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = topHeaderHazeState)
        ) {
            val bundle = uiState.bundle
            val density = LocalDensity.current
            val primaryEntry = if (uiState.selectedTab == MarketTab.INFORMAL && bundle != null) {
                bundle.informal.firstOrNull { it.code == uiState.primaryCurrency }
                    ?: bundle.informal.firstOrNull()
            } else null
            val isHeroStickyMode = uiState.selectedTab == MarketTab.INFORMAL && primaryEntry != null

                        val defaultHeaderSectionPx = with(density) { 126.dp.roundToPx() }
                        val defaultExpandedHeightPx = with(density) { 218.dp.roundToPx() }
                        val fontScaleExtra = (density.fontScale - 1f).coerceAtLeast(0f)
                        val collapsedTargetHeightPx = with(density) {
                            (108f + 14f * fontScaleExtra).dp.roundToPx()
                        }

                        var headerSectionHeightPx by remember { mutableIntStateOf(defaultHeaderSectionPx) }
                        var heroExpandedHeightPx by remember { mutableIntStateOf(defaultExpandedHeightPx) }
                        var heroCurrentHeightPx by remember { mutableIntStateOf(defaultExpandedHeightPx) }
                        val headerHeightPx = with(density) { headerHeightDp.roundToPx() }
                        val gridSpacingPx = with(density) { 12.dp.roundToPx() }

                        val scrollProgress by remember(
                            isHeroStickyMode,
                            headerHeightPx,
                            heroExpandedHeightPx,
                            headerSectionHeightPx,
                            collapsedTargetHeightPx,
                            gridSpacingPx
                        ) {
                            derivedStateOf {
                                if (!isHeroStickyMode) {
                                    HeroScrollProgress(
                                        headerAlpha = 1f,
                                        heroTopPx = headerHeightPx,
                                        collapseFraction = 0f
                                    )
                                } else {
                                    val visible = gridState.layoutInfo.visibleItemsInfo
                                    val item0 = visible.firstOrNull { it.index == 0 }
                                    val item1 = visible.firstOrNull { it.index == 1 }

                                    val heroSlotTop = when {
                                        item1 != null -> item1.offset.y
                                        gridState.firstVisibleItemIndex >= 2 -> -heroExpandedHeightPx
                                        item0 != null -> item0.offset.y + item0.size.height + gridSpacingPx
                                        else -> headerSectionHeightPx + gridSpacingPx
                                    }

                                    // Los elementos superiores alcanzan 100% transparencia justo cuando la tarjeta llega al tope superior
                                    val initialHeroSlotTop = (headerSectionHeightPx + gridSpacingPx)
                                        .coerceAtLeast(1)
                                        .toFloat()
                                    val headerAlpha = if (heroSlotTop <= 0) {
                                        0f
                                    } else {
                                        (heroSlotTop.toFloat() / initialHeroSlotTop).coerceIn(0f, 1f)
                                    }

                                    val heroTopPx = headerHeightPx + heroSlotTop.coerceAtLeast(0)
                                    val scrollPastPinPx = (-heroSlotTop).coerceAtLeast(0)
                                    val maxShrinkPx = (heroExpandedHeightPx - collapsedTargetHeightPx)
                                        .coerceAtLeast(1)
                                    val collapseFraction = (scrollPastPinPx.toFloat() / maxShrinkPx.toFloat())
                                        .coerceIn(0f, 1f)

                                    HeroScrollProgress(
                                        headerAlpha = headerAlpha,
                                        heroTopPx = heroTopPx,
                                        collapseFraction = collapseFraction
                                    )
                                }
                            }
                        }

                        val heroBottomInGridState = remember { mutableIntStateOf(0) }
                        heroBottomInGridState.intValue = if (isHeroStickyMode) {
                            (scrollProgress.heroTopPx - headerHeightPx).coerceAtLeast(0) + heroCurrentHeightPx
                        } else {
                            0
                        }

                        val formalGroups = remember(bundle?.formal) {
                            bundle?.formal?.let(::orderFormalEntityGroups).orEmpty()
                        }
                        var formalExpandedByEntity by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
                        val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        val gridBottomPadding = navBarBottomPadding + if (widthSizeClass == WindowWidthSizeClass.Compact) {
                            168.dp
                        } else {
                            100.dp
                        }

                        Box(modifier = Modifier.fillMaxSize()) {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(columns),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = headerHeightDp,
                                    bottom = gridBottomPadding
                                ),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = 960.dp)
                                    .align(Alignment.TopCenter)
                                    .testTag("home_rates_grid")
                            ) {
                                item(key = "home_header_section", span = { GridItemSpan(columns) }) {
                                    Box(
                                        modifier = Modifier
                                            .onSizeChanged { size ->
                                                if (size.height > 0) {
                                                    headerSectionHeightPx = size.height
                                                }
                                            }
                                            .graphicsLayer {
                                                alpha = scrollProgress.headerAlpha
                                            }
                                    ) {
                                        HomeHeaderSection(
                                            uiState = uiState,
                                            onSelectTab = { tab ->
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectTab(tab)
                                            },
                                            onRetry = onRefresh,
                                            onDismissError = onDismissError
                                        )
                                    }
                                }

                                val hasAnyRates = bundle != null && (bundle.informal.isNotEmpty() || bundle.formal.isNotEmpty())
                                if (!hasAnyRates && (uiState.isInitialLoading || uiState.isRefreshing)) {
                                    item(key = "home_skeleton", span = { GridItemSpan(columns) }) {
                                        HomeRatesSkeleton(columns = columns)
                                    }
                                } else if (!hasAnyRates) {
                                    item(key = "home_empty", span = { GridItemSpan(columns) }) {
                                        EmptyRatesCard(onRetry = onRefresh)
                                    }
                                } else if (uiState.selectedTab == MarketTab.INFORMAL) {
                                    if (primaryEntry != null) {
                                        item(key = "hero_spacer", span = { GridItemSpan(columns) }) {
                                            Spacer(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(with(density) { heroExpandedHeightPx.toDp() })
                                            )
                                        }
                                    }

                                    val secondary = bundle.informal.filter { it.code != primaryEntry?.code }
                                    val (cryptoCurrencies, otherCurrencies) = secondary.partition {
                                        isCryptoCurrencyCode(it.code)
                                    }
                                    val informalSections = buildList {
                                        if (otherCurrencies.isNotEmpty()) {
                                            add(Triple("otras_divisas_header", R.string.home_all_currencies, otherCurrencies))
                                        }
                                        if (cryptoCurrencies.isNotEmpty()) {
                                            add(Triple("criptomonedas_header", R.string.home_crypto_currencies, cryptoCurrencies))
                                        }
                                    }
                                    var runningCardIndex = 0
                                    informalSections.forEach { (headerKey, titleRes, sectionItems) ->
                                        item(key = headerKey, span = { GridItemSpan(columns) }) {
                                            val headerPassProgress by remember(isHeroStickyMode, headerKey) {
                                                derivedStateOf {
                                                    if (!isHeroStickyMode ||
                                                        (scrollProgress.collapseFraction <= 0.005f && gridState.firstVisibleItemIndex < 2)
                                                    ) {
                                                        0f
                                                    } else {
                                                        val info = gridState.layoutInfo.visibleItemsInfo
                                                            .firstOrNull { it.key == headerKey }
                                                        if (info == null) 0f
                                                        else {
                                                            val featherLeadPx = with(density) { 6.dp.toPx() }
                                                            val overlap = (heroBottomInGridState.intValue + featherLeadPx - info.offset.y).coerceAtLeast(0f)
                                                            val spanPx = (info.size.height.coerceAtLeast(1) + featherLeadPx)
                                                            smoothStep01(overlap / spanPx)
                                                        }
                                                    }
                                                }
                                            }
                                            val headerBlurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && headerPassProgress > 0.03f) {
                                                Modifier.blur((headerPassProgress * 7f).dp)
                                            } else {
                                                Modifier
                                            }
                                            Text(
                                                text = stringResource(titleRes),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier
                                                    .padding(top = 4.dp)
                                                    .then(headerBlurModifier)
                                                    .graphicsLayer {
                                                        val tabProg = marketTabAnim.value
                                                        val shiftPx = (1f - tabProg) * marketSlideDir * 24.dp.toPx()
                                                        translationX = shiftPx
                                                        alpha = ((1f - headerPassProgress) * tabProg).coerceIn(0f, 1f)
                                                        if (!reduceCardMotion) {
                                                            val s = 1f - headerPassProgress * 0.03f
                                                            scaleX = s
                                                            scaleY = s
                                                        }
                                                    }
                                                    .testTag(headerKey)
                                            )
                                        }

                                        val sectionStartIndex = runningCardIndex
                                        runningCardIndex += sectionItems.size
                                        itemsIndexed(
                                            items = sectionItems,
                                            key = { _, item -> item.code }
                                        ) { localIndex, entry ->
                                            val index = sectionStartIndex + localIndex
                                            val cardPassProgress by remember(isHeroStickyMode, entry.code) {
                                                derivedStateOf {
                                                    if (!isHeroStickyMode ||
                                                        (scrollProgress.collapseFraction <= 0.005f && gridState.firstVisibleItemIndex < 2)
                                                    ) {
                                                        0f
                                                    } else {
                                                        val info = gridState.layoutInfo.visibleItemsInfo
                                                            .firstOrNull { it.key == entry.code }
                                                        if (info == null) 0f
                                                        else {
                                                            val featherLeadPx = with(density) { 10.dp.toPx() }
                                                            val overlap = (heroBottomInGridState.intValue + featherLeadPx - info.offset.y).coerceAtLeast(0f)
                                                            val spanPx = (info.size.height.coerceAtLeast(1) + featherLeadPx * 0.5f)
                                                            smoothStep01(overlap / spanPx)
                                                        }
                                                    }
                                                }
                                            }
                                            val cardBlurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && cardPassProgress > 0.02f) {
                                                Modifier.blur((cardPassProgress * 9f).dp)
                                            } else {
                                                Modifier
                                            }
                                            val isCardSelected = uiState.selectedDetailCode == entry.code
                                            var preservedHeightDp by remember(entry.code) { mutableStateOf(0.dp) }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .then(
                                                        if (preservedHeightDp > 0.dp) {
                                                            Modifier.heightIn(min = preservedHeightDp)
                                                        } else {
                                                            Modifier
                                                        }
                                                    )
                                                    .onSizeChanged { measured ->
                                                        if (measured.height > 0 && !isCardSelected) {
                                                            preservedHeightDp = with(density) { measured.height.toDp() }
                                                        }
                                                    }
                                            ) {
                                                AnimatedVisibility(
                                                    visible = !isCardSelected,
                                                    enter = if (reduceCardMotion) EnterTransition.None else fadeIn(
                                                        tween(durationMillis = 160, easing = FastOutSlowInEasing)
                                                    ),
                                                    exit = if (reduceCardMotion) ExitTransition.None else fadeOut(
                                                        tween(durationMillis = 140, easing = FastOutSlowInEasing)
                                                    )
                                                ) {
                                                    StaggeredAppearItem(
                                                        index = index,
                                                        skipAnimation = hasInitialStaggerPlayed,
                                                        modifier = cardBlurModifier.graphicsLayer {
                                                            val tabProg = marketTabAnim.value
                                                            val shiftPx = (1f - tabProg) * marketSlideDir * 24.dp.toPx()
                                                            translationX = shiftPx
                                                            alpha = ((1f - cardPassProgress) * tabProg).coerceIn(0f, 1f)
                                                            if (!reduceCardMotion) {
                                                                val s = 1f - cardPassProgress * 0.035f
                                                                scaleX = s
                                                                scaleY = s
                                                            }
                                                        }
                                                    ) {
                                                        InformalCurrencyCard(
                                                            entry = entry,
                                                            isPrimary = false,
                                                            sharedTransitionScope = sharedTransitionScope,
                                                            animatedVisibilityScope = this@AnimatedVisibility,
                                                            onClick = {
                                                                fabExpanded = false
                                                                onOpenDetail(entry.code)
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    if (bundle.formal.isEmpty()) {
                                        item(span = { GridItemSpan(columns) }) {
                                            Surface(
                                                shape = MaterialTheme.shapes.large,
                                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .graphicsLayer {
                                                        val tabProg = marketTabAnim.value
                                                        translationX = (1f - tabProg) * marketSlideDir * 24.dp.toPx()
                                                        alpha = tabProg
                                                    }
                                                    .glassTopHighlight(shape = MaterialTheme.shapes.large)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.home_formal_empty),
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(24.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        itemsIndexed(
                                            items = formalGroups,
                                            key = { _, (entity, _) -> entity }
                                        ) { index, (entity, rates) ->
                                            val isExpanded = formalExpandedByEntity[entity] ?: (index == 0)
                                            StaggeredAppearItem(
                                                index = index,
                                                skipAnimation = hasInitialStaggerPlayed,
                                                modifier = Modifier.graphicsLayer {
                                                    val tabProg = marketTabAnim.value
                                                    translationX = (1f - tabProg) * marketSlideDir * 24.dp.toPx()
                                                    alpha = tabProg
                                                }
                                            ) {
                                                FormalBankCard(
                                                    entity = entity,
                                                    rates = rates,
                                                    expanded = isExpanded,
                                                    onToggleExpanded = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        formalExpandedByEntity = formalExpandedByEntity + (entity to !isExpanded)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (isHeroStickyMode && bundle != null) {
                                val dockBackdropAlpha = (scrollProgress.collapseFraction / 0.35f).coerceIn(0f, 1f)
                                if (dockBackdropAlpha > 0.01f) {
                                    val solidHeightPx = (scrollProgress.heroTopPx - headerHeightPx)
                                        .coerceAtLeast(0) + heroCurrentHeightPx
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .fillMaxWidth()
                                            .offset { IntOffset(0, headerHeightPx) }
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(with(density) { solidHeightPx.toDp() })
                                                .background(
                                                    MaterialTheme.colorScheme.background.copy(
                                                        alpha = dockBackdropAlpha
                                                    )
                                                )
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(26.dp)
                                                .background(
                                                    Brush.verticalGradient(
                                                        0.0f to MaterialTheme.colorScheme.background.copy(
                                                            alpha = dockBackdropAlpha
                                                        ),
                                                        0.42f to MaterialTheme.colorScheme.background.copy(
                                                            alpha = dockBackdropAlpha * 0.68f
                                                        ),
                                                        0.78f to MaterialTheme.colorScheme.background.copy(
                                                            alpha = dockBackdropAlpha * 0.22f
                                                        ),
                                                        1.0f to Color.Transparent
                                                    )
                                                )
                                        )
                                    }
                                }

                                val isHeroSelected = uiState.selectedDetailCode == primaryEntry.code
                                var heroPreservedHeightDp by remember(primaryEntry.code) { mutableStateOf(0.dp) }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .widthIn(max = 960.dp)
                                        .fillMaxWidth()
                                        .offset { IntOffset(0, scrollProgress.heroTopPx) }
                                        .graphicsLayer {
                                            val tabProg = marketTabAnim.value
                                            translationX = (1f - tabProg) * marketSlideDir * 24.dp.toPx()
                                            alpha = tabProg
                                        }
                                        .padding(horizontal = 16.dp)
                                        .then(
                                            if (heroPreservedHeightDp > 0.dp) {
                                                Modifier.heightIn(min = heroPreservedHeightDp)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .scrollable(
                                            state = gridState,
                                            orientation = Orientation.Vertical,
                                            reverseDirection = true
                                        )
                                ) {
                                    AnimatedVisibility(
                                        visible = !isHeroSelected,
                                        enter = if (reduceCardMotion) EnterTransition.None else fadeIn(
                                            tween(durationMillis = 160, easing = FastOutSlowInEasing)
                                        ),
                                        exit = if (reduceCardMotion) ExitTransition.None else fadeOut(
                                            tween(durationMillis = 140, easing = FastOutSlowInEasing)
                                        )
                                    ) {
                                        HeroRateCard(
                                            entry = primaryEntry,
                                            bundle = bundle,
                                            syncStatus = uiState.syncStatus,
                                            collapseFraction = scrollProgress.collapseFraction,
                                            sharedTransitionScope = sharedTransitionScope,
                                            animatedVisibilityScope = this@AnimatedVisibility,
                                            onHeightChanged = { h ->
                                                if (h > 0 && !isHeroSelected) {
                                                    heroPreservedHeightDp = with(density) { h.toDp() }
                                                    heroCurrentHeightPx = h
                                                    if (scrollProgress.collapseFraction <= 0.01f) {
                                                        heroExpandedHeightPx = h
                                                    }
                                                }
                                            },
                                            onClick = {
                                                fabExpanded = false
                                                onOpenDetail(primaryEntry.code)
                                            }
                                        )
                                    }
                                }
                            }
                        }
        }

        Box(modifier = Modifier.align(Alignment.TopCenter)) {
            TopFixedBlurredHeader(
                hazeState = topHeaderHazeState,
                title = stringResource(R.string.app_name),
                subtitle = "",
                onMeasuredHeight = { headerHeightDp = it },
                maxContentWidth = 960.dp,
                testTag = "home_fixed_header",
                leadingContent = {
                    val useGranateIcon = LocalUseGranateIcon.current
                    val brandShape = RoundedCornerShape(14.dp)
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(brandShape)
                            .background(if (useGranateIcon) Color(0xFFFDF2F4) else Color(0xFFF4F7FB))
                            .glassTopHighlight(shape = brandShape, fadeDistance = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(
                                id = if (useGranateIcon) {
                                    R.drawable.ic_brand_badge_granate
                                } else {
                                    R.drawable.ic_brand_badge
                                }
                            ),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp)
                        )
                    }
                }
            )
        }

        val isDetailOpen = uiState.selectedDetailCode != null
        var showFab by remember { mutableStateOf(!isDetailOpen) }
        LaunchedEffect(isDetailOpen, reduceCardMotion) {
            if (isDetailOpen) {
                fabExpanded = false
                showFab = false
            } else if (!showFab) {
                // Esperar a que termine la animación de cierre de la tarjeta antes de mostrar el FAB
                delay(if (reduceCardMotion) 0L else 280L)
                showFab = true
            }
        }
        val fabVisibilityAlpha by animateFloatAsState(
            targetValue = if (showFab) 1f else 0f,
            animationSpec = if (reduceCardMotion) {
                snap()
            } else {
                tween(
                    durationMillis = if (showFab) 260 else 180,
                    easing = FastOutSlowInEasing
                )
            },
            label = "homeFabAlpha"
        )
        val fabBlurDp by animateDpAsState(
            targetValue = if (showFab || reduceCardMotion) 0.dp else 14.dp,
            animationSpec = if (reduceCardMotion) {
                snap()
            } else {
                tween(
                    durationMillis = if (showFab) 260 else 180,
                    easing = FastOutSlowInEasing
                )
            },
            label = "homeFabBlur"
        )
        val fabBlurPx = with(LocalDensity.current) { fabBlurDp.toPx() }
        val fabBottomPadding = if (widthSizeClass == WindowWidthSizeClass.Compact) 80.dp else 16.dp
        val primaryColor = MaterialTheme.colorScheme.primary
        val tertiaryColor = MaterialTheme.colorScheme.tertiary
        AnimatedVisibility(
            visible = fabExpanded && showFab,
            enter = fadeIn(
                animationSpec = if (reduceCardMotion) snap() else tween(durationMillis = 220, easing = FastOutSlowInEasing)
            ),
            exit = fadeOut(
                animationSpec = if (reduceCardMotion) snap() else tween(durationMillis = 180, easing = FastOutSlowInEasing)
            ),
            modifier = Modifier.matchParentSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.46f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { fabExpanded = false }
                    )
                    .testTag("home_fab_scrim")
            )
        }
        if (showFab || fabVisibilityAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = fabBottomPadding)
                    .graphicsLayer {
                        alpha = fabVisibilityAlpha
                        val s = 0.90f + 0.10f * fabVisibilityAlpha
                        scaleX = s
                        scaleY = s
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            renderEffect = if (fabBlurPx > 0.5f) {
                                BlurEffect(
                                    radiusX = fabBlurPx,
                                    radiusY = fabBlurPx,
                                    edgeTreatment = TileMode.Decal
                                )
                            } else {
                                null
                            }
                        }
                    }
            ) {
                FloatingActionButtonMenu(
                    expanded = fabExpanded,
                    button = {
                        ToggleFloatingActionButton(
                            checked = fabExpanded,
                            onCheckedChange = {
                                if (showFab) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    fabExpanded = it
                                }
                            },
                            containerColor = ToggleFloatingActionButtonDefaults.containerColor(
                                initialColor = primaryColor,
                                finalColor = tertiaryColor
                            ),
                            modifier = Modifier.testTag("home_fab_menu_toggle")
                        ) {
                            val icon = if (fabExpanded) Icons.Rounded.Close else Icons.Rounded.Add
                            Icon(
                                imageVector = icon,
                                contentDescription = stringResource(R.string.cd_toolbar_actions),
                                tint = if (fabExpanded) {
                                    MaterialTheme.colorScheme.onTertiary
                                } else {
                                    MaterialTheme.colorScheme.onPrimary
                                }
                            )
                        }
                    }
                ) {
                    FloatingActionButtonMenuItem(
                        onClick = {
                            fabExpanded = false
                            onRefresh()
                        },
                        icon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                        text = { Text(stringResource(R.string.home_sync_now)) },
                        modifier = Modifier.testTag("fab_sync_now")
                    )
                    FloatingActionButtonMenuItem(
                        onClick = {
                            fabExpanded = false
                            onNavigateToConverter(uiState.primaryCurrency)
                        },
                        icon = { Icon(Icons.Rounded.Calculate, contentDescription = null) },
                        text = { Text(stringResource(R.string.home_open_converter)) },
                        modifier = Modifier.testTag("fab_open_converter")
                    )
                    FloatingActionButtonMenuItem(
                        onClick = {
                            fabExpanded = false
                            val bundle = uiState.bundle
                            if (bundle != null && bundle.informal.isNotEmpty()) {
                                val palette = SummaryImagePalette(
                                    canvasBackground = colorScheme.background.toArgb(),
                                    cardGradientStart = colorScheme.primaryContainer.toArgb(),
                                    cardGradientEnd = colorScheme.tertiaryContainer.toArgb(),
                                    onCard = colorScheme.onPrimaryContainer.toArgb(),
                                    onCardMuted = colorScheme.onPrimaryContainer.copy(alpha = 0.72f).toArgb(),
                                    accent = colorScheme.primary.toArgb(),
                                    onAccent = colorScheme.onPrimary.toArgb(),
                                    pillSurface = colorScheme.surface.copy(alpha = 0.72f).toArgb(),
                                    divider = colorScheme.onPrimaryContainer.copy(alpha = 0.14f).toArgb(),
                                    trendUp = trendColors.upAccent.toArgb(),
                                    trendDown = trendColors.downAccent.toArgb(),
                                    trendNeutral = trendColors.onFlatContainer.toArgb(),
                                    useGranateIcon = useGranateIcon
                                )
                                shareScope.launch {
                                    SummaryImageSharer.shareSummaryImage(
                                        context = context,
                                        bundle = bundle,
                                        primaryCode = uiState.primaryCurrency,
                                        palette = palette,
                                        chooserTitle = shareChooserTitle,
                                        errorMessage = shareImageError
                                    )
                                }
                            }
                        },
                        icon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                        text = { Text(stringResource(R.string.home_share_rates)) },
                        modifier = Modifier.testTag("fab_share_rates")
                    )
                    FloatingActionButtonMenuItem(
                        onClick = {
                            fabExpanded = false
                            onOpenStockGame()
                        },
                        icon = {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_broker_logo_mono),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        text = { Text(stringResource(R.string.game_title)) },
                        modifier = Modifier.testTag("fab_open_game")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HomeHeaderSection(
    uiState: HomeUiState,
    onSelectTab: (MarketTab) -> Unit,
    onRetry: () -> Unit,
    onDismissError: () -> Unit
) {
    val context = LocalContext.current
    val bundle = uiState.bundle

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Toggle segmentado expresivo (Informal | Mercado formal)
        val options = listOf(MarketTab.INFORMAL, MarketTab.FORMAL)
        ButtonGroup(
            overflowIndicator = { menuState ->
                ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
            },
            expandedRatio = 1f,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            options.forEachIndexed { index, tab ->
                val checked = uiState.selectedTab == tab
                val labelRes = if (tab == MarketTab.INFORMAL) R.string.market_informal else R.string.market_formal
                customItem(
                    buttonGroupContent = {
                        val toggleInteraction = remember { MutableInteractionSource() }
                        val toggleShape = rememberMorphingToggleShape(
                            checked = checked,
                            isFirst = index == 0,
                            isLast = index == options.lastIndex,
                            interactionSource = toggleInteraction
                        )
                        ToggleButton(
                            checked = checked,
                            onCheckedChange = { if (it) onSelectTab(tab) },
                            interactionSource = toggleInteraction,
                            shapes = ToggleButtonShapes(
                                shape = toggleShape,
                                pressedShape = toggleShape,
                                checkedShape = toggleShape
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .glassTopHighlight(shape = toggleShape, fadeDistance = 18.dp)
                                .testTag(
                                    if (tab == MarketTab.INFORMAL) "tab_informal" else "tab_formal"
                                )
                        ) {
                            Icon(
                                imageVector = when (tab) {
                                    MarketTab.INFORMAL -> if (checked) Icons.Filled.AttachMoney else Icons.Outlined.AttachMoney
                                    MarketTab.FORMAL -> if (checked) Icons.Filled.AccountBalance else Icons.Outlined.AccountBalance
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
                            Text(
                                text = stringResource(labelRes),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    menuContent = { menuState ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(stringResource(labelRes)) },
                            onClick = {
                                onSelectTab(tab)
                                menuState.dismiss()
                            }
                        )
                    }
                )
            }
        }

        // Subtítulo contextual animado diferenciando mercado informal y bancario formal
        val reduceMotion = LocalReduceMotion.current
        AnimatedContent(
            targetState = uiState.selectedTab,
            transitionSpec = {
                if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                else fadeIn(tween(220)) togetherWith fadeOut(tween(150))
            },
            label = "marketDescriptionTransition"
        ) { tab ->
            Text(
                text = stringResource(
                    if (tab == MarketTab.INFORMAL) {
                        R.string.market_informal_desc
                    } else {
                        R.string.market_formal_desc
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Chips de fechas Mercado Informal / Formal con desplazamiento ping-pong y difuminado alpha dinámico
        if (bundle != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                bundle.informalTimestamp?.let { ts ->
                    val approx = if (bundle.isInformalApproximate) {
                        " (${stringResource(R.string.home_approximate_tag)})"
                    } else ""
                    val dateOnly = "${Formatters.formatDateTime(ts)}$approx · ${Formatters.formatRelativeTime(context, ts)}"
                    AssistChip(
                        onClick = { onSelectTab(MarketTab.INFORMAL) },
                        label = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.home_informal_chip_prefix),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Spacer(Modifier.width(5.dp))
                                AutoPingPongMarqueeText(
                                    text = dateOnly,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        },
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                bundle.formalTimestamp?.let { ts ->
                    val approx = if (bundle.isFormalApproximate) {
                        " (${stringResource(R.string.home_approximate_tag)})"
                    } else ""
                    val dateOnly = "${Formatters.formatDateTime(ts)}$approx · ${Formatters.formatRelativeTime(context, ts)}"
                    AssistChip(
                        onClick = { onSelectTab(MarketTab.FORMAL) },
                        label = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.home_formal_chip_prefix),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Spacer(Modifier.width(5.dp))
                                AutoPingPongMarqueeText(
                                    text = dateOnly,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        },
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }

        AnimatedVisibility(visible = uiState.errorMessage != null) {
            val cachedDateText = bundle?.informalTimestamp?.let { Formatters.formatDateTime(it) }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_offline_banner")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (cachedDateText != null) {
                                    stringResource(R.string.home_offline_cached_detail, cachedDateText)
                                } else {
                                    stringResource(R.string.error_network_fallback)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        IconButton(
                            onClick = onDismissError,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.home_detail_close),
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        val retryInteraction = remember { MutableInteractionSource() }
                        val retryShape = rememberMorphingPillShape(interactionSource = retryInteraction)
                        FilledTonalButton(
                            onClick = onRetry,
                            interactionSource = retryInteraction,
                            shape = retryShape,
                            modifier = Modifier
                                .height(48.dp)
                                .glassTopHighlight(shape = retryShape, fadeDistance = 18.dp)
                                .testTag("home_error_retry_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(stringResource(R.string.home_retry))
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.usedFallbackNotice && uiState.errorMessage == null
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_fallback_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.home_fallback_banner),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismissError,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.home_detail_close),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.isStale && uiState.errorMessage == null && !uiState.usedFallbackNotice
        ) {
            val staleDateText = bundle?.informalTimestamp?.let { Formatters.formatDateTime(it) } ?: "—"
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_stale_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.home_stale_banner, staleDateText),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.isDegraded && !uiState.isStale && uiState.errorMessage == null && !uiState.usedFallbackNotice
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_degraded_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.home_degraded_banner),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun HeroRateCard(
    entry: RateEntry,
    bundle: RatesBundle,
    syncStatus: SyncStatus,
    collapseFraction: Float,
    sharedTransitionScope: SharedTransitionLayoutScopeCompat,
    animatedVisibilityScope: androidx.compose.animation.AnimatedVisibilityScope,
    onHeightChanged: (Int) -> Unit,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val gradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.tertiaryContainer
        )
    )

    val cardCorner = lerp(32.dp, 22.dp, collapseFraction)
    val horizontalPad = lerp(22.dp, 16.dp, collapseFraction)
    val verticalPad = lerp(20.dp, 9.dp, collapseFraction)
    val rowGap = lerp(10.dp, 2.dp, collapseFraction)
    val avatarSize = lerp(52.dp, 32.dp, collapseFraction)
    val badgeVisibility = (1f - collapseFraction * 1.75f).coerceIn(0f, 1f)
    val reduceSourceMotion = LocalReduceMotion.current
    val sourceVisibility = (1f - collapseFraction * 1.45f).coerceIn(0f, 1f)

    val sharedBoundsTransform = remember(reduceSourceMotion) {
        BoundsTransform { _, _ ->
            if (reduceSourceMotion) {
                snap()
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            }
        }
    }

    with(sharedTransitionScope) {
        ExpressiveMorphSurface(
            onClick = onClick,
            restingCorner = cardCorner,
            pressedCorner = 20.dp,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { size ->
                    if (size.height > 0) {
                        onHeightChanged(size.height)
                    }
                }
                .sharedBounds(
                    sharedContentState = rememberSharedContentState(key = "card_${entry.code}"),
                    animatedVisibilityScope = animatedVisibilityScope,
                    boundsTransform = sharedBoundsTransform,
                    resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds
                )
                .testTag("hero_rate_card")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(gradient)
                    .padding(horizontal = horizontalPad, vertical = verticalPad)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(lerp(12.dp, 10.dp, collapseFraction)),
                            modifier = Modifier.weight(1f)
                        ) {
                            CurrencyMorphAvatar(
                                code = entry.code,
                                selected = true,
                                size = avatarSize,
                                modifier = Modifier.sharedElement(
                                    sharedContentState = rememberSharedContentState(key = "avatar_${entry.code}"),
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    boundsTransform = sharedBoundsTransform
                                )
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(lerp(2.dp, 0.dp, collapseFraction))) {
                                if (badgeVisibility > 0.005f) {
                                    val badgeFadeAlpha = smoothStep01((badgeVisibility - 0.18f) / 0.82f)
                                    Box(
                                        modifier = Modifier
                                            .progressiveCollapseFade(
                                                heightFraction = badgeVisibility,
                                                contentAlpha = badgeFadeAlpha,
                                                fadeFromBottom = true
                                            )
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.primary
                                        ) {
                                            Text(
                                                text = stringResource(R.string.home_hero_currency_label),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = CondensedHeroBadgeFontFamily,
                                                    fontSize = 10.sp,
                                                    lineHeight = 12.sp,
                                                    letterSpacing = 0.sp
                                                ),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "1 ${Formatters.currencyShortCode(entry.code)} · ${entry.name}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.sharedBounds(
                                        sharedContentState = rememberSharedContentState(key = "title_${entry.code}"),
                                        animatedVisibilityScope = animatedVisibilityScope,
                                        boundsTransform = sharedBoundsTransform
                                    )
                                )
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        AnimatedDeltaBadge(
                            delta = entry.delta24h,
                            referenceCup = entry.cup,
                            collapseFraction = collapseFraction,
                            modifier = Modifier
                                .align(BiasAlignment.Vertical(lerp(-0.92f, 0f, collapseFraction)))
                                .sharedElement(
                                    sharedContentState = rememberSharedContentState(key = "delta_${entry.code}"),
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    boundsTransform = sharedBoundsTransform
                                )
                        )
                    }

                    Spacer(Modifier.height(rowGap))

                    // Número principal: transición estrictamente lineal de tamaño y ejes variables
                    // (wdth 140→110, wght 400→700, ROND 50, slnt 0, opsz Auto) sin saltos durante el scroll.
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val textMeasurer = rememberTextMeasurer()
                        val density = LocalDensity.current
                        val numberText = Formatters.formatCup(entry.cup)
                        val unitText = stringResource(R.string.home_cup_unit)

                        val linearFrac = collapseFraction.coerceIn(0f, 1f)
                        val targetWeight = FontWeight(lerp(400, 700, linearFrac).coerceIn(100, 1000))
                        val targetLetterSpacing = lerp(-0.5f, -0.35f, linearFrac).sp
                        val unitFontSizeSp = lerp(20f, 15f, linearFrac)

                        val maxWidthPx = with(density) { maxWidth.toPx().coerceAtLeast(80f) }
                        val unitGapPx = with(density) { 8.dp.toPx() }
                        val safetyMarginPx = with(density) { 6.dp.toPx() }

                        val expandedUnitStyle = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight(400)
                        )
                        val collapsedUnitStyle = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 15.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight(700)
                        )

                        val expandedRefStyle = MaterialTheme.typography.displayLarge.copy(
                            fontFamily = heroRateFontFamily(collapseFraction = 0f, opticalSizeSp = 72f),
                            fontSize = 72.sp,
                            lineHeight = 74.sp,
                            fontWeight = FontWeight(400),
                            letterSpacing = (-0.5).sp,
                            textGeometricTransform = TextGeometricTransform(scaleX = 1f)
                        )
                        val collapsedRefStyle = MaterialTheme.typography.displayLarge.copy(
                            fontFamily = heroRateFontFamily(collapseFraction = 1f, opticalSizeSp = 44f),
                            fontSize = 44.sp,
                            lineHeight = 46.sp,
                            fontWeight = FontWeight(700),
                            letterSpacing = (-0.35).sp,
                            textGeometricTransform = TextGeometricTransform(scaleX = 1f)
                        )
                        val endpointFontSizes = remember(numberText, unitText, maxWidth, expandedRefStyle, collapsedRefStyle) {
                            val expUnitW = textMeasurer.measure(
                                text = unitText,
                                style = expandedUnitStyle,
                                maxLines = 1,
                                softWrap = false
                            ).size.width.toFloat()
                            val colUnitW = textMeasurer.measure(
                                text = unitText,
                                style = collapsedUnitStyle,
                                maxLines = 1,
                                softWrap = false
                            ).size.width.toFloat()

                            val expandedAvailableWidthPx = (maxWidthPx - expUnitW - unitGapPx - safetyMarginPx).coerceAtLeast(40f)
                            val collapsedAvailableWidthPx = (maxWidthPx - colUnitW - unitGapPx - safetyMarginPx).coerceAtLeast(40f)

                            val expWidth = textMeasurer.measure(
                                text = numberText,
                                style = expandedRefStyle,
                                maxLines = 1,
                                softWrap = false
                            ).size.width.toFloat()
                            val expSp = if (expWidth > 0f) {
                                (72f * (expandedAvailableWidthPx / expWidth) * 0.94f)
                                    .coerceIn(30f, 88f)
                            } else {
                                68f
                            }
                            val colWidth = textMeasurer.measure(
                                text = numberText,
                                style = collapsedRefStyle,
                                maxLines = 1,
                                softWrap = false
                            ).size.width.toFloat()
                            val desiredColSp = (expSp * 0.64f).coerceIn(32f, 46f)
                            val maxFitColSp = if (colWidth > 0f) {
                                (44f * (collapsedAvailableWidthPx / colWidth) * 0.94f)
                            } else {
                                desiredColSp
                            }
                            expSp to minOf(desiredColSp, maxFitColSp).coerceAtLeast(26f)
                        }

                        val finalFontSizeSp = lerp(endpointFontSizes.first, endpointFontSizes.second, linearFrac)
                        val fittedStyle = MaterialTheme.typography.displayLarge.copy(
                            fontFamily = heroRateFontFamily(
                                collapseFraction = linearFrac,
                                opticalSizeSp = finalFontSizeSp
                            ),
                            fontSize = finalFontSizeSp.sp,
                            lineHeight = (finalFontSizeSp * 1.03f).sp,
                            fontWeight = targetWeight,
                            letterSpacing = targetLetterSpacing,
                            textGeometricTransform = TextGeometricTransform(scaleX = 1f)
                        )

                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = numberText,
                                style = fittedStyle.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .wrapContentSize()
                                    .sharedBounds(
                                        sharedContentState = rememberSharedContentState(key = "rate_number_${entry.code}"),
                                        animatedVisibilityScope = animatedVisibilityScope,
                                        enter = EnterTransition.None,
                                        exit = fadeOut(animationSpec = snap()),
                                        boundsTransform = sharedBoundsTransform,
                                        resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(
                                            ContentScale.Fit,
                                            Alignment.CenterStart
                                        )
                                    )
                            )
                            Text(
                                text = unitText,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = unitFontSizeSp.sp,
                                    lineHeight = (unitFontSizeSp * 1.1f).sp,
                                    fontWeight = targetWeight
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.80f),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .padding(bottom = lerp(8.dp, 3.dp, linearFrac))
                                    .wrapContentSize()
                                    .sharedBounds(
                                        sharedContentState = rememberSharedContentState(key = "rate_unit_${entry.code}"),
                                        animatedVisibilityScope = animatedVisibilityScope,
                                        enter = EnterTransition.None,
                                        exit = fadeOut(animationSpec = snap()),
                                        boundsTransform = sharedBoundsTransform,
                                        resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(
                                            ContentScale.Fit,
                                            Alignment.CenterStart
                                        )
                                    )
                            )
                        }
                    }

                    // Etiqueta de fuente compacta con difuminado dinámico progresivo al contraerse
                    // para disolverse con suavidad sin cortes duros.
                    if (sourceVisibility > 0.005f) {
                        val sourceLabel = Formatters.sourceLabel(context, bundle.informalSource)
                        val approxSuffix = if (bundle.isInformalApproximate) {
                            " (${stringResource(R.string.home_approximate_tag)})"
                        } else ""
                        val publishedText = bundle.informalTimestamp?.let {
                            "${Formatters.formatCompactDateTime(it)}$approxSuffix"
                        } ?: "--"
                        val statusText = when (syncStatus) {
                            SyncStatus.SYNCING -> stringResource(R.string.home_sync_status_syncing)
                            SyncStatus.UPDATED -> stringResource(R.string.home_sync_status_updated)
                            SyncStatus.UP_TO_DATE -> stringResource(R.string.home_sync_status_up_to_date)
                            SyncStatus.FAILED -> stringResource(R.string.home_sync_status_failed)
                            SyncStatus.IDLE -> bundle.lastFetchedAt?.let { fetched ->
                                stringResource(
                                    R.string.home_last_check_prefix,
                                    Formatters.formatCompactDateTime(fetched)
                                )
                            }
                        }

                        val sourceFadeAlpha = smoothStep01((sourceVisibility - 0.16f) / 0.84f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .progressiveCollapseFade(
                                    heightFraction = sourceVisibility,
                                    contentAlpha = sourceFadeAlpha,
                                    fadeFromBottom = true,
                                    translationYPx = if (reduceSourceMotion) 0f else (1f - sourceVisibility) * 4f
                                )
                        ) {
                            Column {
                                Spacer(Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.08f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.home_source_and_time,
                                                sourceLabel,
                                                publishedText
                                            ),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.5.sp,
                                                lineHeight = 13.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (statusText != null) {
                                            Text(
                                                text = statusText,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.sp,
                                                    lineHeight = 12.sp
                                                ),
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.64f),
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
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalSharedTransitionApi::class)
@Composable
private fun InformalCurrencyCard(
    entry: RateEntry,
    isPrimary: Boolean,
    sharedTransitionScope: SharedTransitionLayoutScopeCompat,
    animatedVisibilityScope: androidx.compose.animation.AnimatedVisibilityScope,
    onClick: () -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val sharedBoundsTransform = remember(reduceMotion) {
        BoundsTransform { _, _ ->
            if (reduceMotion) {
                snap()
            } else {
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            }
        }
    }
    with(sharedTransitionScope) {
        ExpressiveMorphSurface(
            onClick = onClick,
            restingCorner = 24.dp,
            pressedCorner = 14.dp,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .sharedBounds(
                    sharedContentState = rememberSharedContentState(key = "card_${entry.code}"),
                    animatedVisibilityScope = animatedVisibilityScope,
                    boundsTransform = sharedBoundsTransform,
                    resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds
                )
                .testTag("currency_card_${entry.code}")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CurrencyMorphAvatar(
                        code = entry.code,
                        selected = isPrimary,
                        size = 48.dp,
                        modifier = Modifier.sharedElement(
                            sharedContentState = rememberSharedContentState(key = "avatar_${entry.code}"),
                            animatedVisibilityScope = animatedVisibilityScope,
                            boundsTransform = sharedBoundsTransform
                        )
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .sharedBounds(
                                sharedContentState = rememberSharedContentState(key = "title_${entry.code}"),
                                animatedVisibilityScope = animatedVisibilityScope,
                                boundsTransform = sharedBoundsTransform
                            )
                    ) {
                        Text(
                            text = "1 ${Formatters.currencyShortCode(entry.code)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = Formatters.formatCup(entry.cup),
                                style = MaterialTheme.typography.titleLarge.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .wrapContentSize()
                                    .sharedBounds(
                                        sharedContentState = rememberSharedContentState(key = "rate_number_${entry.code}"),
                                        animatedVisibilityScope = animatedVisibilityScope,
                                        enter = EnterTransition.None,
                                        exit = fadeOut(animationSpec = snap()),
                                        boundsTransform = sharedBoundsTransform,
                                        resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(
                                            ContentScale.Fit,
                                            Alignment.CenterStart
                                        )
                                    )
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.home_cup_unit),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .padding(bottom = 2.dp)
                                    .wrapContentSize()
                                    .sharedBounds(
                                        sharedContentState = rememberSharedContentState(key = "rate_unit_${entry.code}"),
                                        animatedVisibilityScope = animatedVisibilityScope,
                                        enter = EnterTransition.None,
                                        exit = fadeOut(animationSpec = snap()),
                                        boundsTransform = sharedBoundsTransform,
                                        resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(
                                            ContentScale.Fit,
                                            Alignment.CenterStart
                                        )
                                    )
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        AnimatedDeltaBadge(
                            delta = entry.delta24h,
                            referenceCup = entry.cup,
                            modifier = Modifier.sharedElement(
                                sharedContentState = rememberSharedContentState(key = "delta_${entry.code}"),
                                animatedVisibilityScope = animatedVisibilityScope,
                                boundsTransform = sharedBoundsTransform
                            )
                        )
                    }
                }

                // Barra visual de rango histórico local en Room (últimos 30 días)
                val min = entry.historicalMinCup
                val max = entry.historicalMaxCup
                if (min != null && max != null && max > min) {
                    val progress = ((entry.cup - min) / (max - min)).toFloat().coerceIn(0.05f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearWavyProgressIndicator(
                            progress = { progress },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                        )
                        Text(
                            text = stringResource(
                                R.string.home_offer_range,
                                entry.historicalRangeDays,
                                Formatters.formatCup(min),
                                Formatters.formatCup(max)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FormalBankCard(
    entity: String,
    rates: List<BankRate>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit
) {
    val isBcc = entity.startsWith(BccRatesParser.BCC_ENTITY_PREFIX)
    val bankCardShape = RoundedCornerShape(24.dp)
    val reduceMotion = LocalReduceMotion.current
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "formalTableArrow_$entity"
    )
    val maxRate = remember(rates) {
        rates.maxOfOrNull { maxOf(it.buy, it.sell) } ?: 0.0
    }
    val toggleCd = stringResource(
        if (expanded) R.string.home_formal_collapse_cd else R.string.home_formal_expand_cd,
        entity
    )

    Card(
        shape = bankCardShape,
        colors = CardDefaults.cardColors(
            containerColor = if (isBcc) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .glassTopHighlight(shape = bankCardShape)
            .testTag("formal_bank_card_$entity")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onToggleExpanded)
                    .semantics { contentDescription = toggleCd }
                    .padding(horizontal = 2.dp, vertical = 4.dp)
                    .testTag("formal_bank_toggle_$entity"),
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
                        color = if (isBcc) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountBalance,
                            contentDescription = null,
                            tint = if (isBcc) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier
                                .padding(8.dp)
                                .size(20.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = entity,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!expanded) {
                            Text(
                                text = stringResource(
                                    R.string.home_formal_table_summary,
                                    rates.size,
                                    Formatters.formatCup(maxRate)
                                ),
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isBcc) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = stringResource(R.string.home_formal_bcc_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer { rotationZ = arrowRotation }
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = if (reduceMotion) EnterTransition.None else {
                    fadeIn(tween(180)) + expandVertically(tween(220, easing = FastOutSlowInEasing))
                },
                exit = if (reduceMotion) ExitTransition.None else {
                    fadeOut(tween(140)) + shrinkVertically(tween(200, easing = FastOutSlowInEasing))
                }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rates.forEachIndexed { idx, bankRate ->
                        if (idx > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                val isSingleOfficialRate = isBcc &&
                    abs(bankRate.buy - bankRate.sell) < 0.005 &&
                    bankRate.buyDelta == null &&
                    bankRate.sellDelta == null

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val badgeIconRes = currencyIconResFor(bankRate.currency)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        if (badgeIconRes != null) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                CurrencySymbolIcon(
                                    code = bankRate.currency,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    boxSize = 15.dp
                                )
                                Text(
                                    text = Formatters.currencyShortCode(bankRate.currency),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        } else {
                            Text(
                                text = Formatters.currencyBadgeLabel(bankRate.currency),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (isSingleOfficialRate) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = stringResource(R.string.home_formal_official_rate),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${Formatters.formatCup(bankRate.buy)} CUP",
                                style = MaterialTheme.typography.titleMedium.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    } else {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.home_formal_buy),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.formatCup(bankRate.buy),
                                style = MaterialTheme.typography.titleMedium.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            bankRate.buyDelta?.let {
                                Spacer(Modifier.height(2.dp))
                                AnimatedDeltaBadge(delta = it)
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.home_formal_sell),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.formatCup(bankRate.sell),
                                style = MaterialTheme.typography.titleMedium.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            bankRate.sellDelta?.let {
                                Spacer(Modifier.height(2.dp))
                                AnimatedDeltaBadge(delta = it)
                            }
                        }
                    }
                }
                    }
                }
            }
        }
    }
}

internal fun orderFormalEntityGroups(formal: List<BankRate>): List<Pair<String, List<BankRate>>> {
    return formal
        .groupBy { it.entity }
        .entries
        .sortedWith(
            compareByDescending<Map.Entry<String, List<BankRate>>> { entry ->
                entry.value.maxOfOrNull { maxOf(it.buy, it.sell) } ?: 0.0
            }
                .thenBy { entry ->
                    when {
                        entry.key.contains(BccRatesParser.SEGMENT_SPECIAL, ignoreCase = true) -> 0
                        entry.key.contains(BccRatesParser.SEGMENT_POPULATION, ignoreCase = true) -> 1
                        entry.key.contains(BccRatesParser.SEGMENT_DEFAULT, ignoreCase = true) -> 2
                        else -> 3
                    }
                }
                .thenBy { it.key }
        )
        .map { it.key to it.value }
}

@Composable
private fun EmptyRatesCard(onRetry: () -> Unit) {
    val emptyRatesShape = RoundedCornerShape(28.dp)
    Card(
        shape = emptyRatesShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier
            .fillMaxWidth()
            .glassTopHighlight(shape = emptyRatesShape)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WifiOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = stringResource(R.string.home_empty_title),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = stringResource(R.string.home_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val emptyRetryInteraction = remember { MutableInteractionSource() }
            val emptyRetryShape = rememberMorphingPillShape(interactionSource = emptyRetryInteraction)
            Button(
                onClick = onRetry,
                interactionSource = emptyRetryInteraction,
                shape = emptyRetryShape,
                modifier = Modifier
                    .height(48.dp)
                    .glassTopHighlight(shape = emptyRetryShape, fadeDistance = 18.dp)
                    .testTag("empty_retry_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null)
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.home_retry))
            }
        }
    }
}

@Composable
private fun StaggeredAppearItem(
    index: Int,
    skipAnimation: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val immediate = reduceMotion || skipAnimation
    var visible by remember { mutableStateOf(immediate) }
    LaunchedEffect(immediate) {
        if (!immediate && !visible) {
            delay((index.coerceAtMost(8) * 30).toLong())
            visible = true
        }
    }
    Box(modifier = modifier) {
        if (immediate) {
            content()
        } else {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn() + slideInVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) { it / 4 } + scaleIn(initialScale = 0.96f),
                exit = fadeOut() + scaleOut()
            ) {
                content()
            }
        }
    }
}

private fun smoothStep01(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Contrae la altura del contenido combinando opacidad suavizada y una máscara degradada dinámica
 * (`BlendMode.DstIn`) en el borde que se recoge para evitar cortes bruscos al colapsar la tarjeta.
 */
private fun Modifier.progressiveCollapseFade(
    heightFraction: Float,
    contentAlpha: Float,
    fadeFromBottom: Boolean = true,
    translationYPx: Float = 0f
): Modifier = this
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val clamped = heightFraction.coerceIn(0f, 1f)
        val targetHeight = (placeable.height * clamped).roundToInt()
        layout(placeable.width, targetHeight) {
            placeable.placeRelative(0, 0)
        }
    }
    .graphicsLayer {
        alpha = contentAlpha.coerceIn(0f, 1f)
        translationY = translationYPx * density
        compositingStrategy = if (heightFraction < 0.995f) {
            CompositingStrategy.Offscreen
        } else {
            CompositingStrategy.Auto
        }
    }
    .drawWithContent {
        drawContent()
        if (heightFraction < 0.995f && size.height > 0f) {
            val edgeBand = (1f - heightFraction).coerceIn(0.18f, 0.85f)
            val maskBrush = if (fadeFromBottom) {
                Brush.verticalGradient(
                    0.0f to Color.Black,
                    (1f - edgeBand).coerceIn(0.05f, 0.88f) to Color.Black,
                    1.0f to Color.Transparent
                )
            } else {
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    edgeBand.coerceIn(0.12f, 0.95f) to Color.Black,
                    1.0f to Color.Black
                )
            }
            drawRect(brush = maskBrush, blendMode = BlendMode.DstIn)
        }
    }


@OptIn(ExperimentalSharedTransitionApi::class)
private typealias SharedTransitionLayoutScopeCompat = androidx.compose.animation.SharedTransitionScope
