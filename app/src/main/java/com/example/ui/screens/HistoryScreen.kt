package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.MultilineChart
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.RateHistoryPoint
import com.example.ui.components.ChartSeriesSpec
import com.example.ui.components.CurrencyMorphAvatar
import com.example.ui.components.PolygonShape
import com.example.ui.components.RechartsStyleHistoryChart
import com.example.ui.components.TopFixedBlurredHeader
import com.example.ui.components.chartColorForCurrency
import com.example.ui.components.defaultFixedHeaderHeightDp
import com.example.ui.components.glassTopHighlight
import com.example.ui.components.rememberMorphingToggleShape
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalTrendColors
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.viewmodel.HistoryChartMode
import com.example.ui.viewmodel.HistoryMarketMode
import com.example.ui.viewmodel.HistoryRange
import com.example.ui.viewmodel.HistoryUiState
import com.example.util.Formatters
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HistoryScreen(
    uiState: HistoryUiState,
    onSelectMarketMode: (HistoryMarketMode) -> Unit,
    onSelectBccSegment: (String) -> Unit,
    onSelectCurrency: (String) -> Unit,
    onSelectRange: (HistoryRange) -> Unit,
    onSelectChartMode: (HistoryChartMode) -> Unit,
    onToggleComparisonCurrency: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val defaultHeaderHeight = defaultFixedHeaderHeightDp()
    val headerHeightDp = remember { mutableStateOf(defaultHeaderHeight) }
    val topHeaderHazeState = rememberHazeState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = topHeaderHazeState)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = headerHeightDp.value,
                    bottom = 14.dp
                )
                .widthIn(max = 920.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(
                    if (uiState.marketMode == HistoryMarketMode.INFORMAL) {
                        R.string.history_local_obs_note
                    } else {
                        R.string.history_bcc_obs_note
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Alternar entre Mercado Informal y BCC Oficial
            val marketModes = listOf(
                HistoryMarketMode.INFORMAL to stringResource(R.string.history_market_informal),
                HistoryMarketMode.OFFICIAL_BCC to stringResource(R.string.history_market_bcc)
            )
            ButtonGroup(
                overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) },
                expandedRatio = 1f,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                marketModes.forEachIndexed { index, (mMode, label) ->
                    val checked = uiState.marketMode == mMode
                    customItem(
                        buttonGroupContent = {
                            val marketInteraction = remember { MutableInteractionSource() }
                            val marketShape = rememberMorphingToggleShape(
                                checked = checked,
                                isFirst = index == 0,
                                isLast = index == marketModes.lastIndex,
                                interactionSource = marketInteraction
                            )
                            ToggleButton(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    if (isChecked) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectMarketMode(mMode)
                                    }
                                },
                                interactionSource = marketInteraction,
                                shapes = ToggleButtonShapes(
                                    shape = marketShape,
                                    pressedShape = marketShape,
                                    checkedShape = marketShape
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .glassTopHighlight(shape = marketShape, fadeDistance = 18.dp)
                                    .testTag("history_market_${mMode.name}")
                            ) {
                                Icon(
                                    imageVector = if (mMode == HistoryMarketMode.INFORMAL) {
                                        Icons.Rounded.AttachMoney
                                    } else {
                                        Icons.Rounded.AccountBalance
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
                                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        },
                        menuContent = { menuState ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    onSelectMarketMode(mMode)
                                    menuState.dismiss()
                                }
                            )
                        }
                    )
                }
            }

            // Selector de segmento BCC (cuando existan múltiples segmentos oficiales)
            AnimatedVisibility(
                visible = uiState.marketMode == HistoryMarketMode.OFFICIAL_BCC &&
                    uiState.availableBccSegments.size > 1
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.history_bcc_segment_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.availableBccSegments.forEach { segment ->
                            FilterChip(
                                selected = segment == uiState.selectedBccSegment,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectBccSegment(segment)
                                },
                                label = { Text(segment) },
                                modifier = Modifier.testTag("history_bcc_segment_$segment")
                            )
                        }
                    }
                }
            }

        // Selector de modo gráfico: Comparativa | Detalle individual
        val compareLabel = stringResource(R.string.history_mode_compare)
        val modes = listOf(
            HistoryChartMode.COMPARE_MAJOR to compareLabel,
            HistoryChartMode.SINGLE to stringResource(R.string.history_mode_single)
        )
        ButtonGroup(
            overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) },
            expandedRatio = 1f,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            modes.forEachIndexed { index, (mode, label) ->
                val checked = uiState.chartMode == mode
                customItem(
                    buttonGroupContent = {
                        val modeInteraction = remember { MutableInteractionSource() }
                        val modeShape = rememberMorphingToggleShape(
                            checked = checked,
                            isFirst = index == 0,
                            isLast = index == modes.lastIndex,
                            interactionSource = modeInteraction
                        )
                        ToggleButton(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                if (isChecked) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectChartMode(mode)
                                }
                            },
                            interactionSource = modeInteraction,
                            shapes = ToggleButtonShapes(
                                shape = modeShape,
                                pressedShape = modeShape,
                                checkedShape = modeShape
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .glassTopHighlight(shape = modeShape, fadeDistance = 18.dp)
                                .testTag("history_mode_${mode.name}")
                        ) {
                            if (mode == HistoryChartMode.COMPARE_MAJOR) {
                                CompareTwoLinesIcon(
                                    tint = androidx.compose.material3.LocalContentColor.current,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    menuContent = { menuState ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                onSelectChartMode(mode)
                                menuState.dismiss()
                            }
                        )
                    }
                )
            }
        }

        // Selector horizontal de divisas (visible en modo Detalle individual)
        AnimatedVisibility(visible = uiState.chartMode == HistoryChartMode.SINGLE) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.availableCurrencies.forEach { code ->
                    val selected = code == uiState.selectedCurrency
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectCurrency(code)
                        },
                        leadingIcon = {
                            CurrencyMorphAvatar(
                                code = code,
                                selected = selected,
                                size = 24.dp
                            )
                        },
                        label = { Text(Formatters.currencyShortCode(code)) },
                        modifier = Modifier.testTag("history_currency_$code")
                    )
                }
            }
        }

        // Selector de rango con ButtonGroup expresivo
        val ranges = listOf(
            HistoryRange.SEVEN_DAYS to stringResource(R.string.history_range_7d),
            HistoryRange.THIRTY_DAYS to stringResource(R.string.history_range_30d),
            HistoryRange.NINETY_DAYS to stringResource(R.string.history_range_90d),
            HistoryRange.ONE_YEAR to stringResource(R.string.history_range_365d),
            HistoryRange.ALL to stringResource(R.string.history_range_all)
        )
        ButtonGroup(
            overflowIndicator = { menuState ->
                ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
            },
            expandedRatio = 1f,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ranges.forEachIndexed { index, (range, label) ->
                customItem(
                    buttonGroupContent = {
                        val checked = uiState.selectedRange == range
                        val rangeInteraction = remember { MutableInteractionSource() }
                        val rangeShape = rememberMorphingToggleShape(
                            checked = checked,
                            isFirst = index == 0,
                            isLast = index == ranges.lastIndex,
                            interactionSource = rangeInteraction
                        )
                        ToggleButton(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                if (isChecked) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectRange(range)
                                }
                            },
                            interactionSource = rangeInteraction,
                            shapes = ToggleButtonShapes(
                                shape = rangeShape,
                                pressedShape = rangeShape,
                                checkedShape = rangeShape
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .glassTopHighlight(shape = rangeShape, fadeDistance = 18.dp)
                                .testTag("history_range_${range.name}")
                        ) {
                            Text(label, maxLines = 1)
                        }
                    },
                    menuContent = { menuState ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                onSelectRange(range)
                                menuState.dismiss()
                            }
                        )
                    }
                )
            }
        }

        uiState.rangeErrorMessage?.let { message ->
            Text(
                text = stringResource(message),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().testTag("history_range_error")
            )
        }
        AnimatedVisibility(visible = uiState.isLoadingRange) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LinearProgressIndicator(modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.history_loading_range),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        AnimatedVisibility(
            visible = uiState.isIncompleteHistory &&
                uiState.availableHistoryDays != null &&
                uiState.requestedHistoryDays != null
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_incomplete_notice")
            ) {
                Text(
                    text = stringResource(
                        R.string.history_incomplete_notice,
                        uiState.availableHistoryDays ?: 0,
                        uiState.requestedHistoryDays ?: 0
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        if (uiState.chartMode == HistoryChartMode.COMPARE_MAJOR) {
            val majorSeries = uiState.compareCurrencies.map { code ->
                ChartSeriesSpec(
                    code = code,
                    color = chartColorForCurrency(code),
                    points = uiState.comparisonSeries[code].orEmpty(),
                    visible = code in uiState.visibleComparisonCodes
                )
            }
            val combinedTimestamps = majorSeries
                .filter { it.visible }
                .flatMap { s -> s.points.map { it.timestampEpochMillis } }
                .distinct()

            if (combinedTimestamps.size < 2) {
                EmptyHistoryCard(
                    bodyText = stringResource(
                        if (uiState.marketMode == HistoryMarketMode.OFFICIAL_BCC) {
                            R.string.history_bcc_empty_body
                        } else {
                            R.string.history_compare_empty_body
                        }
                    ),
                    singlePoint = majorSeries.firstOrNull { it.points.isNotEmpty() }?.points?.lastOrNull()
                )
            } else {
                val compareTitle = if (uiState.marketMode == HistoryMarketMode.INFORMAL) {
                    stringResource(R.string.history_compare_title)
                } else {
                    stringResource(R.string.history_bcc_compare_title, uiState.selectedBccSegment)
                }
                RechartsStyleHistoryChart(
                    title = compareTitle,
                    subtitleHint = stringResource(R.string.history_compare_hint),
                    seriesList = majorSeries,
                    showLegend = true,
                    showAverageReferenceLine = false,
                    onToggleSeries = onToggleComparisonCurrency
                )

                // Tarjetas comparativas de variación por período para las monedas activas
                val visibleSummarySeries = majorSeries.filter { it.visible }
                if (visibleSummarySeries.size <= 3) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        visibleSummarySeries.forEach { spec ->
                            ComparisonSummaryCard(
                                code = spec.code,
                                accentColor = spec.color,
                                points = spec.points,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectCurrency(spec.code)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        visibleSummarySeries.forEach { spec ->
                            ComparisonSummaryCard(
                                code = spec.code,
                                accentColor = spec.color,
                                points = spec.points,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectCurrency(spec.code)
                                },
                                modifier = Modifier.width(114.dp)
                            )
                        }
                    }
                }
            }
        } else {
            if (uiState.points.size < 2) {
                EmptyHistoryCard(
                    bodyText = stringResource(
                        if (uiState.marketMode == HistoryMarketMode.OFFICIAL_BCC) {
                            R.string.history_bcc_empty_body
                        } else {
                            R.string.history_empty_body
                        }
                    ),
                    singlePoint = uiState.points.singleOrNull()
                )
            } else {
                val singleSpec = listOf(
                    ChartSeriesSpec(
                        code = uiState.selectedCurrency,
                        color = chartColorForCurrency(uiState.selectedCurrency),
                        points = uiState.points,
                        visible = true
                    )
                )
                RechartsStyleHistoryChart(
                    title = "1 ${Formatters.currencyBadgeLabel(uiState.selectedCurrency)} → $ CUP",
                    subtitleHint = stringResource(R.string.history_touch_hint),
                    seriesList = singleSpec,
                    showLegend = false,
                    showAverageReferenceLine = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatMiniCard(
                        title = stringResource(R.string.history_stat_min),
                        value = uiState.minCup?.let { "${Formatters.formatCup(it)} $" } ?: "--",
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniCard(
                        title = stringResource(R.string.history_stat_avg),
                        value = uiState.avgCup?.let { "${Formatters.formatCup(it)} $" } ?: "--",
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniCard(
                        title = stringResource(R.string.history_stat_max),
                        value = uiState.maxCup?.let { "${Formatters.formatCup(it)} $" } ?: "--",
                        highlighted = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                uiState.periodDeltaCup?.let { deltaCup ->
                    val pct = uiState.periodDeltaPercent
                    val trend = LocalTrendColors.current
                    val isUp = deltaCup > 0.005
                    val isDown = deltaCup < -0.005
                    val sign = if (isUp) "+" else ""
                    val pctSuffix = pct?.let {
                        val pctSign = if (it > 0) "+" else ""
                        " ($pctSign${String.format(java.util.Locale.US, "%.2f", it)}%)"
                    }.orEmpty()
                    val periodShape = RoundedCornerShape(20.dp)
                    Surface(
                        shape = periodShape,
                        color = when {
                            isUp -> trend.upContainer
                            isDown -> trend.downContainer
                            else -> trend.flatContainer
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassTopHighlight(shape = periodShape, fadeDistance = 20.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.history_period_change),
                                style = MaterialTheme.typography.labelLarge,
                                color = when {
                                    isUp -> trend.onUpContainer
                                    isDown -> trend.onDownContainer
                                    else -> trend.onFlatContainer
                                }
                            )
                            Text(
                                text = "$sign${Formatters.formatCup(deltaCup)} CUP$pctSuffix",
                                style = MaterialTheme.typography.titleSmall.merge(TabularNumericStyle),
                                color = when {
                                    isUp -> trend.onUpContainer
                                    isDown -> trend.onDownContainer
                                    else -> trend.onFlatContainer
                                }
                            )
                        }
                    }
                }
            }
        }

            Spacer(Modifier.height(104.dp))
        }

        TopFixedBlurredHeader(
            hazeState = topHeaderHazeState,
            title = stringResource(R.string.history_title),
            subtitle = "",
            onMeasuredHeight = { headerHeightDp.value = it },
            maxContentWidth = 920.dp,
            testTag = "history_fixed_header",
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun ComparisonSummaryCard(
    code: String,
    accentColor: Color,
    points: List<RateHistoryPoint>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latest = points.lastOrNull()?.cup
    val first = points.firstOrNull()?.cup
    val delta = if (points.size >= 2 && latest != null && first != null) latest - first else null
    val trend = LocalTrendColors.current

    val summaryShape = RoundedCornerShape(20.dp)
    Surface(
        onClick = onClick,
        shape = summaryShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .glassTopHighlight(shape = summaryShape, fadeDistance = 20.dp)
            .testTag("history_compare_card_$code")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Text(
                    text = Formatters.currencyShortCode(code),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = latest?.let { "${Formatters.formatCup(it)} $" } ?: "--",
                style = MaterialTheme.typography.titleMedium.merge(TabularNumericStyle),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = Formatters.formatDelta(delta),
                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle).copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = when {
                    delta != null && delta > 0.01 -> trend.upAccent
                    delta != null && delta < -0.01 -> trend.downAccent
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EmptyHistoryCard(
    bodyText: String,
    singlePoint: RateHistoryPoint?
) {
    val emptyShape = RoundedCornerShape(28.dp)
    Card(
        shape = emptyShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier
            .fillMaxWidth()
            .glassTopHighlight(shape = emptyShape)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            EmptyHistoryMotionGraphic(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
            )
            Text(
                text = stringResource(R.string.history_empty_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = bodyText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (singlePoint != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "1 ${singlePoint.code} = ${Formatters.formatCup(singlePoint.cup)} CUP · ${Formatters.formatPointDate(singlePoint.timestampEpochMillis)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatMiniCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    val statShape = RoundedCornerShape(20.dp)
    Surface(
        shape = statShape,
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = modifier.glassTopHighlight(shape = statShape, fadeDistance = 20.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.merge(TabularNumericStyle),
                color = if (highlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptyHistoryMotionGraphic(
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val transition = rememberInfiniteTransition(label = "emptyHistoryMotion")

    val traceProgress by if (reduceMotion) {
        remember { mutableStateOf(0.78f) }
    } else {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "curveTrace"
        )
    }

    val pulsePhase by if (reduceMotion) {
        remember { mutableStateOf(0.35f) }
    } else {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "pulseWave"
        )
    }

    val floatPhase by if (reduceMotion) {
        remember { mutableStateOf(0f) }
    } else {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "floatOrbit"
        )
    }

    val slowSpin by if (reduceMotion) {
        remember { mutableStateOf(0f) }
    } else {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 14000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shapeSpin"
        )
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val secondaryContainer = MaterialTheme.colorScheme.secondaryContainer
    val tertiaryContainer = MaterialTheme.colorScheme.tertiaryContainer
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        primaryContainer.copy(alpha = 0.5f),
                        secondaryContainer.copy(alpha = 0.35f),
                        tertiaryContainer.copy(alpha = 0.3f)
                    )
                )
            )
            .testTag("history_empty_motion_graphic")
    ) {
        val pathMeasure = remember { PathMeasure() }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            for (i in 1..3) {
                val y = h * (i / 4f)
                drawLine(
                    color = gridColor,
                    start = Offset(w * 0.08f, y),
                    end = Offset(w * 0.92f, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 10f))
                )
            }

            val center = Offset(w * 0.5f, h * 0.52f)
            val maxRadius = h * 0.42f
            val r1 = (pulsePhase * maxRadius).coerceAtLeast(1f)
            val r2 = (((pulsePhase + 0.5f) % 1f) * maxRadius).coerceAtLeast(1f)
            drawCircle(
                color = primary.copy(alpha = (1f - pulsePhase) * 0.22f),
                radius = r1,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = tertiary.copy(alpha = (1f - ((pulsePhase + 0.5f) % 1f)) * 0.18f),
                radius = r2,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            val fullPath = Path().apply {
                moveTo(w * 0.08f, h * 0.72f)
                cubicTo(
                    w * 0.22f, h * 0.72f,
                    w * 0.26f, h * 0.44f,
                    w * 0.40f, h * 0.50f
                )
                cubicTo(
                    w * 0.52f, h * 0.55f,
                    w * 0.58f, h * 0.28f,
                    w * 0.72f, h * 0.34f
                )
                cubicTo(
                    w * 0.82f, h * 0.38f,
                    w * 0.86f, h * 0.22f,
                    w * 0.92f, h * 0.24f
                )
            }

            drawPath(
                path = fullPath,
                color = primary.copy(alpha = 0.20f),
                style = Stroke(
                    width = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                )
            )

            pathMeasure.setPath(fullPath, false)
            val totalLen = pathMeasure.length
            if (totalLen > 0f) {
                val segment = Path()
                val currentDist = totalLen * traceProgress.coerceIn(0.02f, 1f)
                pathMeasure.getSegment(0f, currentDist, segment, true)

                drawPath(
                    path = segment,
                    brush = Brush.horizontalGradient(
                        colors = listOf(secondary, primary, tertiary)
                    ),
                    style = Stroke(
                        width = 3.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                val headPos = pathMeasure.getPosition(currentDist)
                drawCircle(
                    color = primary.copy(alpha = 0.24f),
                    radius = 12.dp.toPx(),
                    center = headPos
                )
                drawCircle(
                    color = primaryContainer,
                    radius = 6.5.dp.toPx(),
                    center = headPos
                )
                drawCircle(
                    color = primary,
                    radius = 4.dp.toPx(),
                    center = headPos
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 24.dp, top = 22.dp)
                .graphicsLayer {
                    translationY = sin(floatPhase) * 6.dp.toPx()
                    rotationZ = slowSpin * 0.25f
                }
                .size(38.dp)
                .clip(PolygonShape(MaterialShapes.Cookie7Sided))
                .background(primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 26.dp, bottom = 22.dp)
                .graphicsLayer {
                    translationY = sin(floatPhase + 2.1f) * 6.dp.toPx()
                    rotationZ = -slowSpin * 0.2f
                }
                .size(34.dp)
                .clip(PolygonShape(MaterialShapes.Cookie4Sided))
                .background(tertiaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "€",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 56.dp, top = 18.dp)
                .graphicsLayer {
                    translationY = sin(floatPhase + 4.0f) * 4.dp.toPx()
                    rotationZ = slowSpin * 0.35f
                }
                .size(20.dp)
                .clip(PolygonShape(MaterialShapes.SoftBurst))
                .background(secondary.copy(alpha = 0.75f))
        )
    }
}

/**
 * Icono de dos gráficas de línea cruzadas al estilo de la comparativa de la app.
 */
@Composable
private fun CompareTwoLinesIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeWidth = w * 0.11f

        val upperLine = Path().apply {
            moveTo(w * 0.08f, h * 0.66f)
            lineTo(w * 0.34f, h * 0.34f)
            lineTo(w * 0.60f, h * 0.48f)
            lineTo(w * 0.92f, h * 0.18f)
        }
        val lowerLine = Path().apply {
            moveTo(w * 0.08f, h * 0.84f)
            lineTo(w * 0.38f, h * 0.64f)
            lineTo(w * 0.66f, h * 0.78f)
            lineTo(w * 0.92f, h * 0.46f)
        }

        drawPath(
            path = upperLine,
            color = tint,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = lowerLine,
            color = tint.copy(alpha = 0.62f),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
