package com.example.ui.screens.minigame

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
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
    compact: Boolean,
    collapseFraction: Float = 0f,
    roominess: Float = 0f,
    modifier: Modifier = Modifier
) {
    val trendColors = LocalTrendColors.current
    val f = collapseFraction.coerceIn(0f, 1f)
    val r = if (compact) roominess.coerceIn(0f, 1f) else 0f

    val portfolioTrendColor = when {
        totalPnl > 0.005 -> trendColors.upAccent
        totalPnl < -0.005 -> trendColors.downAccent
        else -> trendColors.onFlatContainer
    }
    val heroCorner = if (compact) lerp(lerp(18.dp, 14.dp, f), 22.dp, r) else lerp(26.dp, 18.dp, f)
    val heroShape = RoundedCornerShape(heroCorner)
    val horizontalPad = if (compact) lerp(lerp(10.dp, 8.dp, f), 14.dp, r) else lerp(16.dp, 12.dp, f)
    val verticalPad = if (compact) lerp(lerp(6.dp, 4.dp, f), 10.dp, r) else lerp(14.dp, 7.dp, f)
    val sectionGap = if (compact) lerp(lerp(4.dp, 2.dp, f), 7.dp, r) else lerp(8.dp, 3.dp, f)
    val totalFontSize = if (compact) lerp(lerp(20.sp, 16.sp, f), 25.sp, r) else lerp(28.sp, 20.sp, f)
    val totalLineHeight = if (compact) lerp(lerp(24.sp, 19.sp, f), 29.sp, r) else lerp(32.sp, 24.sp, f)
    val metaFontSize = if (compact) lerp(lerp(10.5.sp, 9.5.sp, f), 11.5.sp, r) else lerp(12.sp, 10.5.sp, f)

    Card(
        shape = heroShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = modifier
            .fillMaxWidth()
            .glassTopHighlight(shape = heroShape)
            .testTag("game_portfolio_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = horizontalPad, vertical = verticalPad),
            verticalArrangement = Arrangement.spacedBy(sectionGap)
        ) {
            // Fila superior: etiqueta + variación % a la izquierda, Récord a la derecha (siempre visible)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = stringResource(R.string.game_portfolio_label),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = metaFontSize),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = lerp(6.dp, 5.dp, f), vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    totalPnl > 0.005 -> Icons.AutoMirrored.Rounded.TrendingUp
                                    totalPnl < -0.005 -> Icons.AutoMirrored.Rounded.TrendingDown
                                    else -> Icons.AutoMirrored.Rounded.TrendingFlat
                                },
                                contentDescription = null,
                                tint = portfolioTrendColor,
                                modifier = Modifier.size(if (compact) 10.dp else lerp(12.dp, 10.dp, f))
                            )
                            Text(
                                text = "${if (totalPnlPct >= 0) "+" else ""}${String.format(Locale.US, "%.1f", totalPnlPct)}%",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = metaFontSize).merge(TabularNumericStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = portfolioTrendColor,
                                maxLines = 1
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.game_best_record, fmtMoney(bestPortfolio)),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = metaFontSize).merge(TabularNumericStyle),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }

            // Fila central: Patrimonio total con RollingNumberText + ganancia/pérdida exacta (siempre visible)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                RollingNumberText(
                    text = "$${fmtMoney(totalPortfolio)}",
                    style = MaterialTheme.typography.headlineMedium
                        .copy(fontSize = totalFontSize, lineHeight = totalLineHeight)
                        .merge(TabularNumericStyle),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "${if (totalPnl >= 0) "+" else ""}$${fmtMoney(totalPnl)}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = if (compact) lerp(11.sp, 10.sp, f) else lerp(13.sp, 11.sp, f)
                    ).merge(TabularNumericStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = portfolioTrendColor,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 8.dp, bottom = lerp(2.dp, 0.dp, f))
                )
            }

            // Fila inferior: Efectivo e Invertido siempre visibles, escalados suavemente al hacer scroll
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else lerp(8.dp, 6.dp, f))
            ) {
                PortfolioMiniStat(
                    label = stringResource(R.string.game_cash_label),
                    value = "$${fmtMoney(cash)}",
                    compact = compact,
                    collapseFraction = f,
                    roominess = r,
                    modifier = Modifier.weight(1f)
                )
                PortfolioMiniStat(
                    label = stringResource(R.string.game_invested_label),
                    value = "$${fmtMoney(investedValue)}",
                    compact = compact,
                    collapseFraction = f,
                    roominess = r,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
internal fun BrokerNewsStrip(
    displayText: String,
    isRadar: Boolean,
    compact: Boolean = false,
    tightness: Float = 0f,
    roominess: Float = 0f,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val t = tightness.coerceIn(0f, 1f)
    val r = if (compact) roominess.coerceIn(0f, 1f) else 0f
    Surface(
        shape = RoundedCornerShape(if (compact) lerp(lerp(12.dp, 9.dp, t), 15.dp, r) else 16.dp),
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
                horizontal = if (compact) lerp(lerp(10.dp, 7.dp, t), 12.dp, r) else 12.dp,
                vertical = if (compact) lerp(lerp(5.dp, 2.5.dp, t), 8.dp, r) else 8.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) lerp(lerp(6.dp, 4.dp, t), 8.dp, r) else 6.dp)
        ) {
            Icon(
                imageVector = if (isRadar) Icons.Rounded.Radar else Icons.Rounded.Bolt,
                contentDescription = null,
                tint = if (isRadar) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(if (compact) lerp(15.dp, 18.dp, r) else 18.dp)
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
                    style = if (compact && r > 0.55f) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelSmall,
                    color = if (isRadar) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (compact && r > 0.75f) 2 else 1,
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
    val rows = remember(assets) { assets.chunked(3) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)
    ) {
        rows.forEach { rowAssets ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)
            ) {
                rowAssets.forEach { asset ->
                    val selected = asset.ticker == selectedTicker
                    val isPositive = asset.delta > 0.005
                    val isNegative = asset.delta < -0.005
                    val accentColor = when {
                        isPositive -> trendColors.upAccent
                        isNegative -> trendColors.downAccent
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val containerColor = when {
                        isPositive && selected -> trendColors.upAccent.copy(alpha = 0.24f)
                        isNegative && selected -> trendColors.downAccent.copy(alpha = 0.24f)
                        isPositive -> trendColors.upAccent.copy(alpha = 0.11f)
                        isNegative -> trendColors.downAccent.copy(alpha = 0.11f)
                        selected -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                    }
                    val borderColor = when {
                        selected && isPositive -> trendColors.upAccent.copy(alpha = 0.78f)
                        selected && isNegative -> trendColors.downAccent.copy(alpha = 0.78f)
                        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                        isPositive -> trendColors.upAccent.copy(alpha = 0.26f)
                        isNegative -> trendColors.downAccent.copy(alpha = 0.26f)
                        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f)
                    }
                    val arrow = when {
                        isPositive -> "▲"
                        isNegative -> "▼"
                        else -> "•"
                    }

                    Surface(
                        onClick = { onSelect(asset.ticker) },
                        shape = RoundedCornerShape(if (compact) 10.dp else 14.dp),
                        color = containerColor,
                        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = if (compact) 25.dp else 48.dp)
                            .testTag("game_asset_${asset.ticker}")
                    ) {
                        if (compact) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = asset.ticker,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = "$arrow ${String.format(Locale.US, "%.1f", kotlin.math.abs(asset.deltaPct))}%",
                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentColor,
                                    maxLines = 1
                                )
                            }
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = asset.ticker,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = arrow,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accentColor,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = "$${fmtMoney(asset.currentPrice)}",
                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = accentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                repeat((3 - rowAssets.size).coerceAtLeast(0)) {
                    Spacer(Modifier.weight(1f))
                }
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
    spreadDiscountActive: Boolean = false,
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
                .padding(horizontal = if (compact) 8.dp else 14.dp, vertical = if (compact) 5.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 10.dp)
        ) {
            // Cabecera de activo + precio alineada con badges de sector y variación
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
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = stringResource(selectedAsset.sectorRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                Spacer(Modifier.size(6.dp))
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
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = assetTrendColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "${if (selectedAsset.delta >= 0) "+" else ""}${String.format(Locale.US, "%.1f", selectedAsset.deltaPct)}%",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                            color = assetTrendColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Controles de gráfico alineados: modos a la izquierda, zoom/navegación a la derecha
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .tourTarget(GuidedTourTarget.CHART_CONTROLS, onRegisterTourTarget),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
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
                }
                Surface(
                    onClick = onCycleWindow,
                    shape = RoundedCornerShape(if (compact) 8.dp else 12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .heightIn(min = if (compact) 26.dp else 48.dp)
                        .testTag("game_chart_zoom")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = if (compact) 8.dp else 12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.game_chart_zoom_label, candleWindow),
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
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
                            .size(26.dp)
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
                            .size(26.dp)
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
                OrderBookMini(stringResource(R.string.game_bid_label), fmtMoney(effectiveBidPrice(selectedAsset, spreadDiscountActive)), trendColors.upAccent, compact, Modifier.weight(1f))
                OrderBookMini(stringResource(R.string.game_ask_label), fmtMoney(effectiveAskPrice(selectedAsset, spreadDiscountActive)), trendColors.downAccent, compact, Modifier.weight(1f))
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
    spreadDiscountActive: Boolean = false,
    compact: Boolean = false,
    tightness: Float = 0f,
    roominess: Float = 0f,
    fillAvailableHeight: Boolean = false,
    onSelectQty: (Int) -> Unit,
    onToggleTurbo: () -> Unit,
    onBuy: (Int) -> Unit,
    onSell: (Int) -> Unit,
    onRegisterTourTarget: ((GuidedTourTarget, Rect) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val trendColors = LocalTrendColors.current
    val t = tightness.coerceIn(0f, 1f)
    val r = if (compact) roominess.coerceIn(0f, 1f) else 0f
    val showEstimates = !compact || r > 0.18f
    val showQtyLabel = !compact || r > 0.45f
    val panelShape = RoundedCornerShape(if (compact) lerp(lerp(18.dp, 13.dp, t), 22.dp, r) else 22.dp)
    val row1 = ORDER_QTY_OPTIONS.take(4) // 1, 3, 5, 10
    val row2 = ORDER_QTY_OPTIONS.drop(4) // 20, 50, 100, Máx
    val estBuyCost = computeBuyCost(selectedAsset, effectiveBuyQty, spreadDiscountActive)
    val estSellProceeds = if (effectiveSellQty > 0) {
        effectiveBidPrice(selectedAsset, spreadDiscountActive) * effectiveSellQty
    } else 0.0
    val fillModifier = if (fillAvailableHeight) Modifier.fillMaxHeight() else Modifier

    Card(
        shape = panelShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier
            .fillMaxWidth()
            .then(fillModifier)
            .glassTopHighlight(shape = panelShape)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(fillModifier)
                .padding(
                    horizontal = if (compact) lerp(lerp(9.dp, 6.dp, t), 12.dp, r) else 14.dp,
                    vertical = if (compact) lerp(lerp(6.dp, 4.dp, t), 11.dp, r) else 12.dp
                ),
            verticalArrangement = Arrangement.spacedBy(
                if (compact) lerp(lerp(5.dp, 3.dp, t), 9.dp, r) else 10.dp,
                if (fillAvailableHeight) Alignment.CenterVertically else Alignment.Top
            )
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
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "${selectedAsset.ticker} · ${stringResource(R.string.game_shares_owned, selectedAsset.sharesOwned)}",
                            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (selectedAsset.sharesOwned > 0) {
                        Text(
                            text = stringResource(R.string.game_avg_cost, fmtMoney(selectedAsset.avgCost)),
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (hasTurboSkill) {
                    Surface(
                        onClick = onToggleTurbo,
                        shape = RoundedCornerShape(50),
                        color = if (turboEnabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (turboEnabled) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .heightIn(min = if (compact) 26.dp else 36.dp)
                            .testTag("game_turbo_chip")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(13.dp))
                            Text(
                                text = stringResource(R.string.game_turbo_active),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Cuadrícula alineada 2x4: 1, 3, 5, 10 / 20, 50, 100, Máx
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (fillAvailableHeight) Modifier.weight(1f) else Modifier)
                    .tourTarget(GuidedTourTarget.ORDER_QTY, onRegisterTourTarget),
                verticalArrangement = Arrangement.spacedBy(
                    if (compact) lerp(lerp(4.dp, 2.dp, t), 7.dp, r) else 6.dp
                )
            ) {
                if (showQtyLabel) {
                    Text(
                        text = stringResource(R.string.game_order_qty_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                listOf(row1, row2).forEach { rowItems ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (fillAvailableHeight) {
                                    Modifier
                                        .weight(1f)
                                        .heightIn(max = 56.dp)
                                } else Modifier
                            ),
                        horizontalArrangement = Arrangement.spacedBy(
                            if (compact) lerp(lerp(4.dp, 3.dp, t), 6.dp, r) else 6.dp
                        )
                    ) {
                        rowItems.forEach { qty ->
                            val selected = orderQtyMode == qty
                            Surface(
                                onClick = { onSelectQty(qty) },
                                shape = RoundedCornerShape(if (compact) lerp(lerp(9.dp, 7.dp, t), 12.dp, r) else 12.dp),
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
                                    BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
                                } else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .then(
                                        if (fillAvailableHeight) {
                                            Modifier
                                                .fillMaxHeight()
                                                .heightIn(min = lerp(28.dp, 21.dp, t))
                                        } else {
                                            Modifier.heightIn(min = if (compact) lerp(28.dp, 21.dp, t) else 44.dp)
                                        }
                                    )
                                    .testTag("game_qty_$qty")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(
                                        horizontal = if (compact) 2.dp else 4.dp,
                                        vertical = if (compact) lerp(lerp(3.dp, 1.dp, t), 4.dp, r) else 4.dp
                                    )
                                ) {
                                    Text(
                                        text = stringResource(qtyLabelRes(qty)),
                                        style = (if (compact) {
                                            MaterialTheme.typography.labelSmall.copy(
                                                fontSize = lerp(lerp(11.sp, 9.5.sp, t), 12.5.sp, r)
                                            )
                                        } else MaterialTheme.typography.labelMedium)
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

            // Botones principales de Comprar y Vender con monto estimado alineado
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .tourTarget(GuidedTourTarget.ORDER_ACTIONS, onRegisterTourTarget),
                horizontalArrangement = Arrangement.spacedBy(if (compact) lerp(lerp(8.dp, 5.dp, t), 10.dp, r) else 8.dp)
            ) {
                val buyInteraction = remember { MutableInteractionSource() }
                val sellInteraction = remember { MutableInteractionSource() }
                val btnHeight = if (compact) lerp(lerp(38.dp, 30.dp, t), 54.dp, r) else 56.dp
                GlassMorphButton(
                    onClick = { onBuy(effectiveBuyQty) },
                    enabled = true,
                    interactionSource = buyInteraction,
                    shape = rememberMorphingPillShape(buyInteraction),
                    containerColor = if (effectiveBuyQty >= 1) trendColors.upAccent else trendColors.upAccent.copy(alpha = 0.42f),
                    contentColor = Color.White,
                    minHeight = btnHeight,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = if (compact && !showEstimates) 5.dp else 7.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("game_buy_1")
                ) {
                    if (!showEstimates) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(
                                text = stringResource(R.string.game_buy_action, effectiveBuyQty),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                                Text(
                                    text = stringResource(R.string.game_buy_action, effectiveBuyQty),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "$${fmtMoney(estBuyCost)}",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                color = Color.White.copy(alpha = 0.88f),
                                maxLines = 1
                            )
                        }
                    }
                }
                GlassMorphButton(
                    onClick = { onSell(effectiveSellQty) },
                    enabled = true,
                    interactionSource = sellInteraction,
                    shape = rememberMorphingPillShape(sellInteraction),
                    containerColor = if (effectiveSellQty >= 1) trendColors.downAccent else trendColors.downAccent.copy(alpha = 0.42f),
                    contentColor = Color.White,
                    minHeight = btnHeight,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = if (compact && !showEstimates) 5.dp else 7.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("game_sell_1")
                ) {
                    if (!showEstimates) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(
                                text = stringResource(R.string.game_sell_action, effectiveSellQty),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = null, modifier = Modifier.size(17.dp))
                                Text(
                                    text = stringResource(R.string.game_sell_action, effectiveSellQty),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "$${fmtMoney(estSellProceeds)}",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                color = Color.White.copy(alpha = 0.88f),
                                maxLines = 1
                            )
                        }
                    }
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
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
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 7.dp),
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
                    fontWeight = FontWeight.Bold,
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
    collapseFraction: Float = 0f,
    roominess: Float = 0f,
    modifier: Modifier = Modifier
) {
    val f = collapseFraction.coerceIn(0f, 1f)
    val r = if (compact) roominess.coerceIn(0f, 1f) else 0f
    Surface(
        shape = RoundedCornerShape(if (compact) lerp(lerp(10.dp, 8.dp, f), 13.dp, r) else lerp(16.dp, 11.dp, f)),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.68f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) lerp(lerp(8.dp, 6.dp, f), 10.dp, r) else lerp(12.dp, 9.dp, f),
                vertical = if (compact) lerp(lerp(4.dp, 2.dp, f), 7.dp, r) else lerp(8.dp, 4.dp, f)
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (compact) lerp(lerp(10.sp, 9.sp, f), 11.sp, r) else lerp(11.sp, 10.sp, f)
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = if (compact) lerp(lerp(11.sp, 10.sp, f), 12.5.sp, r) else lerp(13.sp, 11.sp, f)
                ).merge(TabularNumericStyle),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
