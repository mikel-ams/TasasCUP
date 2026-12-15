package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.ui.components.CurrencyMorphAvatar
import com.example.ui.components.ExpressiveMorphSurface
import com.example.ui.components.RollingNumberText
import com.example.ui.components.TopFixedBlurredHeader
import com.example.ui.components.defaultFixedHeaderHeightDp
import com.example.ui.components.glassTopHighlight
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.viewmodel.HomeUiState
import com.example.ui.viewmodel.MarketTab
import com.example.ui.viewmodel.SyncStatus
import com.example.util.Formatters
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay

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
    hazeState: HazeState,
    onSelectTab: (MarketTab) -> Unit,
    onRefresh: () -> Unit,
    onOpenDetail: (String?) -> Unit,
    onSetPrimaryCurrency: (String) -> Unit,
    onNavigateToConverter: (String) -> Unit,
    onNavigateToHistory: (String) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val shareChooserTitle = stringResource(R.string.home_share_rates)
    val haptic = LocalHapticFeedback.current
    val pullState = rememberPullToRefreshState()
    var fabExpanded by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = fabExpanded || uiState.selectedDetailCode != null) {
        if (uiState.selectedDetailCode != null) {
            onOpenDetail(null)
        } else {
            fabExpanded = false
        }
    }

    val columns = when (widthSizeClass) {
        WindowWidthSizeClass.Compact -> 1
        else -> 2
    }

    val defaultHeaderHeight = defaultFixedHeaderHeightDp()
    var headerHeightDp by remember { mutableStateOf(defaultHeaderHeight) }

    Box(modifier = modifier.fillMaxSize()) {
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
                .hazeSource(state = hazeState)
        ) {
            SharedTransitionLayout {
                AnimatedContent(
                    targetState = uiState.selectedDetailCode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "homeDetailTransition"
                ) { detailCode ->
                    val bundle = uiState.bundle
                    val detailEntry = detailCode?.let { code ->
                        bundle?.informal?.firstOrNull { it.code == code }
                    }

                    if (detailEntry != null) {
                        CurrencyDetailOverlay(
                            entry = detailEntry,
                            isPrimary = detailEntry.code == uiState.primaryCurrency,
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = this@AnimatedContent,
                            onSetPrimary = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSetPrimaryCurrency(detailEntry.code)
                            },
                            onOpenConverter = {
                                onOpenDetail(null)
                                onNavigateToConverter(detailEntry.code)
                            },
                            onOpenHistory = {
                                onOpenDetail(null)
                                onNavigateToHistory(detailEntry.code)
                            },
                            onClose = { onOpenDetail(null) }
                        )
                    } else {
                        val gridState = rememberLazyGridState()
                        val density = LocalDensity.current
                        val primaryEntry = if (uiState.selectedTab == MarketTab.INFORMAL && bundle != null) {
                            bundle.informal.firstOrNull { it.code == uiState.primaryCurrency }
                                ?: bundle.informal.firstOrNull()
                        } else null
                        val isHeroStickyMode = uiState.selectedTab == MarketTab.INFORMAL && primaryEntry != null

                        LaunchedEffect(uiState.selectedTab) {
                            gridState.scrollToItem(0)
                        }

                        val defaultHeaderSectionPx = with(density) { 126.dp.roundToPx() }
                        val defaultExpandedHeightPx = with(density) { 218.dp.roundToPx() }
                        val fontScaleExtra = (density.fontScale - 1f).coerceAtLeast(0f)
                        val collapsedTargetHeightPx = with(density) {
                            (94f + 14f * fontScaleExtra).dp.roundToPx()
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

                                    val headerAlpha = if (item0 != null && item0.size.height > 0) {
                                        val passed = (-item0.offset.y).coerceAtLeast(0).toFloat()
                                        (1f - passed / (item0.size.height * 0.70f)).coerceIn(0f, 1f)
                                    } else if (gridState.firstVisibleItemIndex >= 1) {
                                        0f
                                    } else {
                                        1f
                                    }

                                    val heroSlotTop = when {
                                        item1 != null -> item1.offset.y
                                        gridState.firstVisibleItemIndex >= 2 -> -heroExpandedHeightPx
                                        item0 != null -> item0.offset.y + item0.size.height + gridSpacingPx
                                        else -> headerSectionHeightPx + gridSpacingPx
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

                        Box(modifier = Modifier.fillMaxSize()) {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(columns),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = headerHeightDp,
                                    bottom = if (widthSizeClass == WindowWidthSizeClass.Compact) 118.dp else 96.dp
                                ),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = 960.dp)
                                    .align(Alignment.TopCenter)
                            ) {
                                item(key = "home_header_section", span = { GridItemSpan(columns) }) {
                                    val headerBlurDp = ((1f - scrollProgress.headerAlpha) * 8f).dp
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
                                            .then(
                                                if (headerBlurDp > 0.25.dp) Modifier.blur(headerBlurDp) else Modifier
                                            )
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

                                if (uiState.isInitialLoading && bundle == null) {
                                    item(span = { GridItemSpan(columns) }) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 64.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            ContainedLoadingIndicator(modifier = Modifier.size(56.dp))
                                        }
                                    }
                                } else if (bundle == null || (bundle.informal.isEmpty() && bundle.formal.isEmpty())) {
                                    item(span = { GridItemSpan(columns) }) {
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
                                    if (secondary.isNotEmpty()) {
                                        item(span = { GridItemSpan(columns) }) {
                                            Text(
                                                text = stringResource(R.string.home_all_currencies),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(top = 4.dp)
                                            )
                                        }
                                    }

                                    itemsIndexed(
                                        items = secondary,
                                        key = { _, item -> item.code }
                                    ) { index, entry ->
                                        StaggeredAppearItem(index = index) {
                                            InformalCurrencyCard(
                                                entry = entry,
                                                isPrimary = false,
                                                sharedTransitionScope = this@SharedTransitionLayout,
                                                animatedVisibilityScope = this@AnimatedContent,
                                                onClick = { onOpenDetail(entry.code) }
                                            )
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
                                        val groupedByEntity = bundle.formal.groupBy { it.entity }.entries.toList()
                                        itemsIndexed(
                                            items = groupedByEntity,
                                            key = { _, (entity, _) -> entity }
                                        ) { index, (entity, rates) ->
                                            StaggeredAppearItem(index = index) {
                                                FormalBankCard(entity = entity, rates = rates)
                                            }
                                        }
                                    }
                                }
                            }

                            if (isHeroStickyMode && primaryEntry != null && bundle != null) {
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
                                                .height(10.dp)
                                                .background(
                                                    Brush.verticalGradient(
                                                        0.0f to MaterialTheme.colorScheme.background.copy(
                                                            alpha = dockBackdropAlpha
                                                        ),
                                                        1.0f to Color.Transparent
                                                    )
                                                )
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .widthIn(max = 960.dp)
                                        .fillMaxWidth()
                                        .offset { IntOffset(0, scrollProgress.heroTopPx) }
                                        .padding(horizontal = 16.dp)
                                        .scrollable(
                                            state = gridState,
                                            orientation = Orientation.Vertical,
                                            reverseDirection = true
                                        )
                                ) {
                                    HeroRateCard(
                                        entry = primaryEntry,
                                        bundle = bundle,
                                        syncStatus = uiState.syncStatus,
                                        collapseFraction = scrollProgress.collapseFraction,
                                        sharedTransitionScope = this@SharedTransitionLayout,
                                        animatedVisibilityScope = this@AnimatedContent,
                                        onHeightChanged = { h ->
                                            if (h > 0) {
                                                heroCurrentHeightPx = h
                                                if (scrollProgress.collapseFraction <= 0.01f) {
                                                    heroExpandedHeightPx = h
                                                }
                                            }
                                        },
                                        onClick = { onOpenDetail(primaryEntry.code) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (uiState.selectedDetailCode == null) {
            TopFixedBlurredHeader(
                hazeState = hazeState,
                title = stringResource(R.string.app_name),
                subtitle = stringResource(R.string.home_subtitle),
                onMeasuredHeight = { headerHeightDp = it },
                maxContentWidth = 960.dp,
                testTag = "home_fixed_header",
                leadingContent = {
                    val brandShape = RoundedCornerShape(14.dp)
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(brandShape)
                            .background(Color(0xFFEBF3FD))
                            .glassTopHighlight(shape = brandShape, fadeDistance = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_brand_badge),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(2.dp)
                        )
                    }
                },
                modifier = Modifier.align(Alignment.TopCenter)
            )

            val fabBottomPadding = if (widthSizeClass == WindowWidthSizeClass.Compact) 80.dp else 16.dp
            val primaryColor = MaterialTheme.colorScheme.primary
            val tertiaryColor = MaterialTheme.colorScheme.tertiary
            FloatingActionButtonMenu(
                expanded = fabExpanded,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = fabBottomPadding),
                button = {
                    ToggleFloatingActionButton(
                        checked = fabExpanded,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            fabExpanded = it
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
                            val sourceStr = Formatters.sourceLabel(context, bundle.informalSource)
                            val tsStr = bundle.informalTimestamp?.let {
                                Formatters.formatDateTime(it)
                            } ?: "--"
                            val lines = bundle.informal.joinToString("\n") {
                                "1 ${it.code} = ${Formatters.formatCup(it.cup)} CUP (${Formatters.formatDelta(it.delta24h)})"
                            }
                            val shareText = resources.getString(
                                R.string.share_summary_template,
                                sourceStr,
                                tsStr,
                                lines
                            )
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(intent, shareChooserTitle))
                        }
                    },
                    icon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                    text = { Text(stringResource(R.string.home_share_rates)) },
                    modifier = Modifier.testTag("fab_share_rates")
                )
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
            modifier = Modifier.fillMaxWidth()
        ) {
            options.forEachIndexed { index, tab ->
                val checked = uiState.selectedTab == tab
                val labelRes = if (tab == MarketTab.INFORMAL) R.string.market_informal else R.string.market_formal
                customItem(
                    buttonGroupContent = {
                        ToggleButton(
                            checked = checked,
                            onCheckedChange = { if (it) onSelectTab(tab) },
                            shapes = if (index == 0) {
                                ButtonGroupDefaults.connectedLeadingButtonShapes()
                            } else {
                                ButtonGroupDefaults.connectedTrailingButtonShapes()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .glassTopHighlight(shape = RoundedCornerShape(24.dp), fadeDistance = 18.dp)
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

        // Subtítulo contextual diferenciando mercado informal y bancario formal
        Text(
            text = stringResource(
                if (uiState.selectedTab == MarketTab.INFORMAL) {
                    R.string.market_informal_desc
                } else {
                    R.string.market_formal_desc
                }
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Chips de fechas Informal / Formal
        if (bundle != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                bundle.informalTimestamp?.let { ts ->
                    val approx = if (bundle.isInformalApproximate) {
                        " (${stringResource(R.string.home_approximate_tag)})"
                    } else ""
                    val label = stringResource(
                        R.string.home_informal_chip,
                        "${Formatters.formatDateTime(ts)}$approx · ${Formatters.formatRelativeTime(context, ts)}"
                    )
                    AssistChip(
                        onClick = { onSelectTab(MarketTab.INFORMAL) },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                bundle.formalTimestamp?.let { ts ->
                    val approx = if (bundle.isFormalApproximate) {
                        " (${stringResource(R.string.home_approximate_tag)})"
                    } else ""
                    val label = stringResource(
                        R.string.home_formal_chip,
                        "${Formatters.formatDateTime(ts)}$approx · ${Formatters.formatRelativeTime(context, ts)}"
                    )
                    AssistChip(
                        onClick = { onSelectTab(MarketTab.FORMAL) },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
                        FilledTonalButton(
                            onClick = onRetry,
                            modifier = Modifier
                                .height(48.dp)
                                .glassTopHighlight(shape = RoundedCornerShape(50), fadeDistance = 18.dp)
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
    val sourceVisibility = (1f - collapseFraction * 1.45f).coerceIn(0f, 1f)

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
                    animatedVisibilityScope = animatedVisibilityScope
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
                                size = avatarSize
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(lerp(2.dp, 0.dp, collapseFraction))) {
                                if (badgeVisibility > 0.01f) {
                                    val badgeBlurDp = ((1f - badgeVisibility) * 8f).dp
                                    Box(
                                        modifier = Modifier
                                            .clipToBounds()
                                            .layout { measurable, constraints ->
                                                val placeable = measurable.measure(constraints)
                                                val h = (placeable.height * badgeVisibility).roundToInt()
                                                layout(placeable.width, h) {
                                                    placeable.placeRelative(0, 0)
                                                }
                                            }
                                            .graphicsLayer { alpha = badgeVisibility }
                                            .then(
                                                if (badgeBlurDp > 0.25.dp) Modifier.blur(badgeBlurDp) else Modifier
                                            )
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.primary
                                        ) {
                                            Text(
                                                text = stringResource(R.string.home_hero_currency_label),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "1 ${Formatters.currencyShortCode(entry.code)} · ${entry.name}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        AnimatedDeltaBadge(
                            delta = entry.delta24h,
                            referenceCup = entry.cup,
                            collapseFraction = collapseFraction
                        )
                    }

                    Spacer(Modifier.height(rowGap))

                    // Número principal: disminuye exactamente un 50% (58sp -> 29sp) y cambia forma
                    // tipográfica (ancho horizontal, tracking y grosor) al contraerse la tarjeta.
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val textMeasurer = rememberTextMeasurer()
                        val density = LocalDensity.current
                        val numberText = Formatters.formatCup(entry.cup)
                        val unitText = stringResource(R.string.home_cup_unit)

                        val targetFontSizeSp = lerp(58f, 29f, collapseFraction)
                        val targetLineHeightSp = lerp(62f, 31f, collapseFraction)
                        val targetWeight = FontWeight(lerp(650, 950, collapseFraction).coerceIn(100, 1000))
                        val targetScaleX = lerp(1.20f, 0.88f, collapseFraction)
                        val targetLetterSpacing = lerp(-0.2f, -0.7f, collapseFraction).sp
                        val unitFontSizeSp = lerp(21f, 12.5f, collapseFraction)

                        val unitReserveDp = lerp(54.dp, 34.dp, collapseFraction)
                        val availableWidthPx = with(density) {
                            (maxWidth - unitReserveDp - 8.dp).toPx().coerceAtLeast(40f)
                        }

                        val baseCandidateStyle = MaterialTheme.typography.displayLarge.copy(
                            fontSize = targetFontSizeSp.sp,
                            lineHeight = targetLineHeightSp.sp,
                            fontWeight = targetWeight,
                            letterSpacing = targetLetterSpacing,
                            textGeometricTransform = TextGeometricTransform(scaleX = targetScaleX)
                        )
                        val measuredWidthPx = remember(numberText, baseCandidateStyle, maxWidth) {
                            textMeasurer.measure(
                                text = numberText,
                                style = baseCandidateStyle,
                                maxLines = 1,
                                softWrap = false
                            ).size.width.toFloat()
                        }
                        val fitFactor = if (measuredWidthPx > availableWidthPx && measuredWidthPx > 0f) {
                            (availableWidthPx / measuredWidthPx) * 0.95f
                        } else {
                            1f
                        }
                        val fittedStyle = baseCandidateStyle.copy(
                            fontSize = (targetFontSizeSp * fitFactor).coerceAtLeast(24f).sp,
                            lineHeight = (targetLineHeightSp * fitFactor).coerceAtLeast(26f).sp
                        )

                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RollingNumberText(
                                text = numberText,
                                style = fittedStyle,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = unitText,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = unitFontSizeSp.sp,
                                    fontWeight = targetWeight
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.80f),
                                modifier = Modifier.padding(bottom = lerp(8.dp, 3.dp, collapseFraction))
                            )
                        }
                    }

                    // Etiqueta de fuente compacta (máx. 2 líneas, fondo suave de bajo contraste)
                    // que se oculta progresivamente al contraerse la tarjeta con el scroll.
                    if (sourceVisibility > 0.01f) {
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

                        val sourceBlurDp = ((1f - sourceVisibility) * 10f).dp
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clipToBounds()
                                .layout { measurable, constraints ->
                                    val placeable = measurable.measure(constraints)
                                    val h = (placeable.height * sourceVisibility).roundToInt()
                                    layout(placeable.width, h) {
                                        placeable.placeRelative(0, 0)
                                    }
                                }
                                .graphicsLayer { alpha = sourceVisibility }
                                .then(
                                    if (sourceBlurDp > 0.25.dp) Modifier.blur(sourceBlurDp) else Modifier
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
                    animatedVisibilityScope = animatedVisibilityScope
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
                        size = 48.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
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
                            RollingNumberText(
                                text = Formatters.formatCup(entry.cup),
                                style = MaterialTheme.typography.titleLarge.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.home_cup_unit),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        AnimatedDeltaBadge(
                            delta = entry.delta24h,
                            referenceCup = entry.cup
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
    rates: List<BankRate>
) {
    val isBcc = entity.startsWith(BccRatesParser.BCC_ENTITY_PREFIX)
    val bankCardShape = RoundedCornerShape(24.dp)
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
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                    Text(
                        text = entity,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isBcc) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = stringResource(R.string.home_formal_bcc_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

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
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = Formatters.currencyBadgeLabel(bankRate.currency),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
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

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun CurrencyDetailOverlay(
    entry: RateEntry,
    isPrimary: Boolean,
    sharedTransitionScope: SharedTransitionLayoutScopeCompat,
    animatedVisibilityScope: androidx.compose.animation.AnimatedVisibilityScope,
    onSetPrimary: () -> Unit,
    onOpenConverter: () -> Unit,
    onOpenHistory: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        with(sharedTransitionScope) {
            val detailShape = RoundedCornerShape(32.dp)
            Card(
                shape = detailShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .glassTopHighlight(shape = detailShape)
                    .sharedBounds(
                        sharedContentState = rememberSharedContentState(key = "card_${entry.code}"),
                        animatedVisibilityScope = animatedVisibilityScope
                    )
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CurrencyMorphAvatar(
                                code = entry.code,
                                selected = true,
                                size = 56.dp
                            )
                            Column {
                                Text(
                                    text = "1 ${entry.code}",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("detail_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.home_detail_close)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RollingNumberText(
                            text = Formatters.formatCup(entry.cup),
                            style = MaterialTheme.typography.displayMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.home_cup_unit),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }

                    AnimatedDeltaBadge(delta = entry.delta24h, referenceCup = entry.cup)

                    val sourceLabel = Formatters.sourceLabel(
                        context,
                        com.example.domain.model.DataSourceType.fromId(entry.source)
                    )
                    val approxSuffix = if (entry.isApproximateTimestamp) {
                        " (${stringResource(R.string.home_approximate_tag)})"
                    } else ""
                    Text(
                        text = stringResource(
                            R.string.home_source_and_time,
                            sourceLabel,
                            "${Formatters.formatDateTime(entry.timestamp)}$approxSuffix"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenConverter,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .glassTopHighlight(shape = RoundedCornerShape(50), fadeDistance = 18.dp)
                                .testTag("detail_converter_button")
                        ) {
                            Icon(Icons.Rounded.Calculate, contentDescription = null)
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(stringResource(R.string.home_open_converter))
                        }

                        OutlinedButton(
                            onClick = onOpenHistory,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .glassTopHighlight(shape = RoundedCornerShape(50), fadeDistance = 18.dp)
                                .testTag("detail_history_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ShowChart, contentDescription = null)
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(stringResource(R.string.home_detail_history))
                        }
                    }

                    if (!isPrimary) {
                        Button(
                            onClick = onSetPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .glassTopHighlight(shape = RoundedCornerShape(50), fadeDistance = 18.dp)
                                .testTag("detail_set_primary_button")
                        ) {
                            Icon(Icons.Rounded.Star, contentDescription = null)
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(stringResource(R.string.home_set_primary))
                        }
                    }
                }
            }
        }
    }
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
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .height(48.dp)
                    .glassTopHighlight(shape = RoundedCornerShape(50), fadeDistance = 18.dp)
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
    content: @Composable () -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    var visible by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            delay((index.coerceAtMost(8) * 35).toLong())
            visible = true
        }
    }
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

@OptIn(ExperimentalSharedTransitionApi::class)
private typealias SharedTransitionLayoutScopeCompat = androidx.compose.animation.SharedTransitionScope
