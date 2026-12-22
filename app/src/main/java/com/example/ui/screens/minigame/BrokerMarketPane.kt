package com.example.ui.screens.minigame

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Vibration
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.GlassMorphButton
import com.example.ui.components.RollingNumberText
import com.example.ui.components.glassTopHighlight
import com.example.ui.components.rememberMorphingPillShape
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalTrendColors
import com.example.ui.theme.TabularNumericStyle
import java.util.Locale

internal fun fmtMoney(value: Double): String =
    String.format(Locale.US, "%.2f", value)

@Composable
internal fun qtyLabelRes(qty: Int): Int = when (qty) {
    1 -> R.string.game_qty_1
    3 -> R.string.game_qty_3
    5 -> R.string.game_qty_5
    10 -> R.string.game_qty_10
    20 -> R.string.game_qty_20
    50 -> R.string.game_qty_50
    100 -> R.string.game_qty_100
    else -> R.string.game_qty_max
}

@Composable
internal fun BrokerPortfolioCard(
    totalPortfolio: Double,
    totalPnl: Double,
    totalPnlPct: Double,
    bestPortfolio: Double,
    cash: Double,
    investedValue: Double,
    isPaused: Boolean,
    speed2x: Boolean,
    hapticsEnabled: Boolean,
    compact: Boolean,
    onToggleSpeed: () -> Unit,
    onTogglePause: () -> Unit,
    onReset: () -> Unit,
    onToggleHaptics: () -> Unit,
    onShowTutorial: () -> Unit,
    onStartGuidedTour: (() -> Unit)? = null,
    onRegisterTourTarget: ((GuidedTourTarget, Rect) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val trendColors = LocalTrendColors.current
    val portfolioTrendColor = when {
        totalPnl > 0.005 -> trendColors.upAccent
        totalPnl < -0.005 -> trendColors.downAccent
        else -> trendColors.onFlatContainer
    }
    val heroShape = RoundedCornerShape(if (compact) 18.dp else 26.dp)
    Card(
        shape = heroShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = modifier
            .fillMaxWidth()
            .glassTopHighlight(shape = heroShape)
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (compact) 10.dp else 16.dp,
                vertical = if (compact) 6.dp else 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.game_portfolio_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                        maxLines = 1
                    )
                    RollingNumberText(
                        text = "$${fmtMoney(totalPortfolio)}",
                        style = (if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.displaySmall)
                            .merge(TabularNumericStyle),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    totalPnl > 0.005 -> Icons.AutoMirrored.Rounded.TrendingUp
                                    totalPnl < -0.005 -> Icons.AutoMirrored.Rounded.TrendingDown
                                    else -> Icons.AutoMirrored.Rounded.TrendingFlat
                                },
                                contentDescription = null,
                                tint = portfolioTrendColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "${if (totalPnl >= 0) "+" else ""}${fmtMoney(totalPnl)} (${if (totalPnlPct >= 0) "+" else ""}${String.format(Locale.US, "%.1f", totalPnlPct)}%)",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                color = portfolioTrendColor,
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.game_best_record, fmtMoney(bestPortfolio)),
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                        maxLines = 1
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
            ) {
                PortfolioMiniStat(stringResource(R.string.game_cash_label), "$${fmtMoney(cash)}", compact, Modifier.weight(1f))
                PortfolioMiniStat(stringResource(R.string.game_invested_label), "$${fmtMoney(investedValue)}", compact, Modifier.weight(1f))
            }

            // Controles rápidos
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val btnSize = if (compact) 36.dp else 48.dp
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.tourTarget(GuidedTourTarget.SPEED_PAUSE, onRegisterTourTarget)
                ) {
                    FilledTonalIconButton(
                        onClick = onToggleSpeed,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (speed2x) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                            contentColor = if (speed2x) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .size(btnSize)
                            .testTag("game_speed_button")
                    ) {
                        Text(
                            text = stringResource(if (speed2x) R.string.game_speed_2x else R.string.game_speed_1x),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onTogglePause,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                        ),
                        modifier = Modifier
                            .size(btnSize)
                            .testTag("game_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = stringResource(if (isPaused) R.string.game_play_cd else R.string.game_pause_cd),
                            modifier = Modifier.size(if (compact) 19.dp else 22.dp)
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.tourTarget(GuidedTourTarget.HAPTICS_RESET, onRegisterTourTarget)
                ) {
                    FilledTonalIconButton(
                        onClick = onToggleHaptics,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (hapticsEnabled) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                            contentColor = if (hapticsEnabled) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier
                            .size(btnSize)
                            .testTag("game_haptics_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Vibration,
                            contentDescription = stringResource(R.string.game_haptics_cd),
                            modifier = Modifier.size(if (compact) 18.dp else 21.dp)
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onReset,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                        ),
                        modifier = Modifier
                            .size(btnSize)
                            .testTag("game_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.game_reset_cd),
                            modifier = Modifier.size(if (compact) 19.dp else 22.dp)
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onShowTutorial,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                        ),
                        modifier = Modifier
                            .size(btnSize)
                            .testTag("game_tutorial_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                            contentDescription = stringResource(R.string.game_tutorial_help_cd),
                            modifier = Modifier.size(if (compact) 19.dp else 22.dp)
                        )
                    }
                    if (onStartGuidedTour != null) {
                        FilledTonalIconButton(
                            onClick = onStartGuidedTour,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier
                                .size(btnSize)
                                .testTag("game_guided_tour_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Explore,
                                contentDescription = stringResource(R.string.game_guided_tour_cd),
                                modifier = Modifier.size(if (compact) 18.dp else 21.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BrokerNewsStrip(
    displayText: String,
    isRadar: Boolean,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    Surface(
        shape = RoundedCornerShape(if (compact) 12.dp else 16.dp),
        color = if (isRadar) {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.76f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 10.dp else 12.dp,
                vertical = if (compact) 5.dp else 8.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (isRadar) Icons.Rounded.Radar else Icons.Rounded.Bolt,
                contentDescription = null,
                tint = if (isRadar) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(if (compact) 15.dp else 18.dp)
            )
            AnimatedContent(
                targetState = displayText,
                transitionSpec = {
                    if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                    else fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                },
                label = "gameNewsTicker"
            ) { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isRadar) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun BrokerAssetSelector(
    assets: List<SimAsset>,
    selectedTicker: String,
    compact: Boolean = false,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val trendColors = LocalTrendColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp)
    ) {
        assets.forEach { asset ->
            val selected = asset.ticker == selectedTicker
            val chipColor = when {
                asset.delta > 0.005 -> trendColors.upAccent
                asset.delta < -0.005 -> trendColors.downAccent
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            if (compact) {
                Surface(
                    onClick = { onSelect(asset.ticker) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .heightIn(min = 30.dp)
                        .testTag("game_asset_${asset.ticker}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = asset.ticker,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$${fmtMoney(asset.currentPrice)}",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                            color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else chipColor
                        )
                    }
                }
            } else {
                FilterChip(
                    selected = selected,
                    onClick = { onSelect(asset.ticker) },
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
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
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
    }
}

@Composable
internal fun BrokerChartCard(
    selectedAsset: SimAsset,
    chartMode: ChartMode,
    showSma: Boolean,
    candleWindow: Int,
    tradeFeedback: TradeFeedback?,
    chartHeight: Dp?,
    compact: Boolean = false,
    onChangeChartMode: (ChartMode) -> Unit,
    onToggleSma: () -> Unit,
    onCycleWindow: () -> Unit,
    onInspectCandle: () -> Unit,
    onRegisterTourTarget: ((GuidedTourTarget, Rect) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val trendColors = LocalTrendColors.current
    val assetTrendColor = when {
        selectedAsset.delta > 0.005 -> trendColors.upAccent
        selectedAsset.delta < -0.005 -> trendColors.downAccent
        else -> trendColors.onFlatContainer
    }
    val visibleCandles = remember(selectedAsset.candles, candleWindow) {
        selectedAsset.candles.takeLast(candleWindow)
    }
    var compactInspectedIndex by remember(selectedAsset.ticker, visibleCandles.size) { mutableStateOf<Int?>(null) }
    val chartCardShape = RoundedCornerShape(if (compact) 18.dp else 24.dp)

    Card(
        shape = chartCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier
            .fillMaxWidth()
            .then(if (chartHeight == null) Modifier.fillMaxHeight() else Modifier)
            .glassTopHighlight(shape = chartCardShape)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (chartHeight == null) Modifier.fillMaxHeight() else Modifier)
                .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = if (compact) 6.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 10.dp)
        ) {
            // Cabecera de activo + precio
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "${selectedAsset.ticker} · ${stringResource(selectedAsset.nameRes)}",
                        style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(selectedAsset.sectorRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RollingNumberText(
                        text = "$${fmtMoney(selectedAsset.currentPrice)}",
                        style = (if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall)
                            .merge(TabularNumericStyle),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${if (selectedAsset.delta >= 0) "+" else ""}${String.format(Locale.US, "%.1f", selectedAsset.deltaPct)}%",
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                        color = assetTrendColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Controles de gráfico + navegación accesible < > en modo compacto
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .tourTarget(GuidedTourTarget.CHART_CONTROLS, onRegisterTourTarget),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChartModeChip(
                        selected = chartMode == ChartMode.CANDLES,
                        icon = Icons.Rounded.CandlestickChart,
                        label = stringResource(R.string.game_chart_candles),
                        compact = compact,
                        onClick = { onChangeChartMode(ChartMode.CANDLES) },
                        tag = "game_chart_candles"
                    )
                    ChartModeChip(
                        selected = chartMode == ChartMode.LINE,
                        icon = Icons.AutoMirrored.Rounded.ShowChart,
                        label = stringResource(R.string.game_chart_line),
                        compact = compact,
                        onClick = { onChangeChartMode(ChartMode.LINE) },
                        tag = "game_chart_line"
                    )
                    ChartModeChip(
                        selected = showSma,
                        icon = Icons.Rounded.Timeline,
                        label = stringResource(R.string.game_chart_sma),
                        compact = compact,
                        onClick = onToggleSma,
                        tag = "game_chart_sma"
                    )
                    Surface(
                        onClick = onCycleWindow,
                        shape = RoundedCornerShape(if (compact) 8.dp else 10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .heightIn(min = if (compact) 28.dp else 48.dp)
                            .testTag("game_chart_zoom")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = if (compact) 7.dp else 10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.game_chart_zoom_label, candleWindow),
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                maxLines = 1
                            )
                        }
                    }
                }
                if (compact && visibleCandles.isNotEmpty()) {
                    Surface(
                        onClick = {
                            val cur = compactInspectedIndex ?: visibleCandles.lastIndex
                            val next = (cur - 1).coerceAtLeast(0)
                            if (next != compactInspectedIndex) {
                                compactInspectedIndex = next
                                onInspectCandle()
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("game_chart_prev_bar")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.game_chart_prev_bar_cd),
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            val cur = compactInspectedIndex ?: 0
                            val next = (cur + 1).coerceAtMost(visibleCandles.lastIndex)
                            if (next != compactInspectedIndex) {
                                compactInspectedIndex = next
                                onInspectCandle()
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("game_chart_next_bar")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.game_chart_next_bar_cd),
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .tourTarget(GuidedTourTarget.ORDER_BOOK, onRegisterTourTarget),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)
            ) {
                OrderBookMini(stringResource(R.string.game_bid_label), fmtMoney(selectedAsset.bidPrice), trendColors.upAccent, compact, Modifier.weight(1f))
                OrderBookMini(stringResource(R.string.game_ask_label), fmtMoney(selectedAsset.askPrice), trendColors.downAccent, compact, Modifier.weight(1f))
                OrderBookMini(stringResource(R.string.game_high_label), fmtMoney(selectedAsset.sessionHigh), MaterialTheme.colorScheme.onSurface, compact, Modifier.weight(1f))
                OrderBookMini(stringResource(R.string.game_low_label), fmtMoney(selectedAsset.sessionLow), MaterialTheme.colorScheme.onSurface, compact, Modifier.weight(1f))
            }

            val chartCd = stringResource(R.string.game_chart_cd, selectedAsset.ticker)
            val chartModifier = if (chartHeight != null) {
                Modifier
                    .fillMaxWidth()
                    .height(chartHeight)
            } else {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .heightIn(min = if (compact) 110.dp else 180.dp)
            }
            Box(modifier = chartModifier.tourTarget(GuidedTourTarget.CHART_PLOT, onRegisterTourTarget)) {
                BrokerCandleChart(
                    candles = visibleCandles,
                    chartMode = chartMode,
                    showSma = showSma,
                    avgEntry = selectedAsset.avgCost.takeIf { selectedAsset.sharesOwned > 0 && it > 0.0 },
                    bullColor = trendColors.upAccent,
                    bearColor = trendColors.downAccent,
                    smaColor = MaterialTheme.colorScheme.tertiary,
                    gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    onInspectCandleChanged = onInspectCandle,
                    compact = compact,
                    inspectedIndexOverride = if (compact) compactInspectedIndex else null,
                    onInspectedIndexChange = if (compact) { idx -> compactInspectedIndex = idx } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (chartHeight != null) Modifier.height(chartHeight) else Modifier.matchParentSize())
                        .semantics { contentDescription = chartCd }
                )

                androidx.compose.animation.AnimatedVisibility(
                    visible = tradeFeedback != null,
                    enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(180)) + slideInVertically { -it / 2 },
                    exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(180)) + slideOutVertically { -it / 2 },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 34.dp)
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
        }
    }
}

@Composable
internal fun BrokerOrderPanel(
    selectedAsset: SimAsset,
    orderQtyMode: Int,
    effectiveBuyQty: Int,
    effectiveSellQty: Int,
    hasTurboSkill: Boolean,
    turboEnabled: Boolean,
    compact: Boolean = false,
    onSelectQty: (Int) -> Unit,
    onToggleTurbo: () -> Unit,
    onBuy: (Int) -> Unit,
    onSell: (Int) -> Unit,
    onRegisterTourTarget: ((GuidedTourTarget, Rect) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val trendColors = LocalTrendColors.current
    val panelShape = RoundedCornerShape(if (compact) 18.dp else 22.dp)
    val row1 = ORDER_QTY_OPTIONS.take(4) // 1, 3, 5, 10
    val row2 = ORDER_QTY_OPTIONS.drop(4) // 20, 50, 100, Máx

    Card(
        shape = panelShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier
            .fillMaxWidth()
            .glassTopHighlight(shape = panelShape)
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (compact) 9.dp else 14.dp,
                vertical = if (compact) 6.dp else 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "${selectedAsset.ticker} · ${stringResource(R.string.game_shares_owned, selectedAsset.sharesOwned)}",
                        style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    if (selectedAsset.sharesOwned > 0) {
                        Text(
                            text = stringResource(R.string.game_avg_cost, fmtMoney(selectedAsset.avgCost)),
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                if (hasTurboSkill) {
                    Surface(
                        onClick = onToggleTurbo,
                        shape = RoundedCornerShape(50),
                        color = if (turboEnabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (turboEnabled) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("game_turbo_chip")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(13.dp))
                            Text(
                                text = stringResource(R.string.game_turbo_active),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Cuadrícula compacta 2x4: 1, 3, 5, 10 / 20, 50, 100, Máx (todos visibles a la vez)
            Column(
                modifier = Modifier.tourTarget(GuidedTourTarget.ORDER_QTY, onRegisterTourTarget),
                verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)
            ) {
                listOf(row1, row2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)
                    ) {
                        rowItems.forEach { qty ->
                            val selected = orderQtyMode == qty
                            Surface(
                                onClick = { onSelectQty(qty) },
                                shape = RoundedCornerShape(if (compact) 10.dp else 12.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                contentColor = if (selected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                border = if (selected) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                                } else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = if (compact) 28.dp else 44.dp)
                                    .testTag("game_qty_$qty")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                                    Text(
                                        text = stringResource(qtyLabelRes(qty)),
                                        style = (if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium)
                                            .merge(TabularNumericStyle),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .tourTarget(GuidedTourTarget.ORDER_ACTIONS, onRegisterTourTarget),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val buyInteraction = remember { MutableInteractionSource() }
                val sellInteraction = remember { MutableInteractionSource() }
                val btnHeight = if (compact) 40.dp else 52.dp
                GlassMorphButton(
                    onClick = { onBuy(effectiveBuyQty) },
                    enabled = true,
                    interactionSource = buyInteraction,
                    shape = rememberMorphingPillShape(buyInteraction),
                    containerColor = if (effectiveBuyQty >= 1) trendColors.upAccent else trendColors.upAccent.copy(alpha = 0.42f),
                    contentColor = Color.White,
                    minHeight = btnHeight,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = if (compact) 6.dp else 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("game_buy_1")
                ) {
                    Text(
                        text = stringResource(R.string.game_buy_action, effectiveBuyQty),
                        style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                GlassMorphButton(
                    onClick = { onSell(effectiveSellQty) },
                    enabled = true,
                    interactionSource = sellInteraction,
                    shape = rememberMorphingPillShape(sellInteraction),
                    containerColor = if (effectiveSellQty >= 1) trendColors.downAccent else trendColors.downAccent.copy(alpha = 0.42f),
                    contentColor = Color.White,
                    minHeight = btnHeight,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = if (compact) 6.dp else 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("game_sell_1")
                ) {
                    Text(
                        text = stringResource(R.string.game_sell_action, effectiveSellQty),
                        style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartModeChip(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    compact: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(if (compact) 8.dp else 12.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .heightIn(min = if (compact) 28.dp else 48.dp)
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = if (compact) 7.dp else 10.dp, vertical = if (compact) 3.dp else 6.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(if (compact) 13.dp else 16.dp))
            Text(
                text = label,
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun OrderBookMini(
    label: String,
    value: String,
    valueColor: Color,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(if (compact) 7.dp else 10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) {
        if (compact) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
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
                    fontWeight = FontWeight.SemiBold,
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PortfolioMiniStat(
    label: String,
    value: String,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(if (compact) 11.dp else 16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 9.dp else 12.dp,
                vertical = if (compact) 4.dp else 8.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = (if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall)
                    .merge(TabularNumericStyle),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
