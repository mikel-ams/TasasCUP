package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.DataSourceType
import com.example.domain.model.RateHistoryPoint
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.TabularNumericStyle
import com.example.util.Formatters
import kotlin.math.abs
import kotlin.math.roundToInt

data class ChartSeriesSpec(
    val code: String,
    val color: Color,
    val points: List<RateHistoryPoint>,
    val visible: Boolean = true
)

@Composable
fun chartColorForCurrency(code: String): Color {
    val isDark = isSystemInDarkTheme()
    return when (code.uppercase()) {
        "USD" -> MaterialTheme.colorScheme.primary
        "EUR" -> if (isDark) Color(0xFF5DE0AC) else Color(0xFF14855B)
        "MLC" -> if (isDark) Color(0xFFF2C14E) else Color(0xFFB37D00)
        "CLA" -> if (isDark) Color(0xFF83B8FF) else Color(0xFF2860A8)
        else -> MaterialTheme.colorScheme.tertiary
    }
}

/**
 * Gráfico interactivo nativo inspirado en Recharts (AreaChart / ComposedChart):
 * - CartesianGrid punteada (horizontal y vertical)
 * - Eje Y con marcas en CUP y Eje X con fechas de La Habana
 * - ReferenceLine de promedio en modo individual
 * - Curvas suaves monotónicas con relleno degradado para una o múltiples series (USD · EUR · MLC)
 * - Crosshair vertical interactivo + Tooltip flotante + Leyenda interactiva + Inspector accesible
 */
@Composable
fun RechartsStyleHistoryChart(
    title: String,
    subtitleHint: String,
    seriesList: List<ChartSeriesSpec>,
    showLegend: Boolean,
    showAverageReferenceLine: Boolean,
    onToggleSeries: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current

    val activeSeries = remember(seriesList) {
        seriesList.filter { it.visible && it.points.isNotEmpty() }
    }
    val timeline = remember(activeSeries) {
        activeSeries
            .flatMap { series -> series.points.map { it.timestampEpochMillis } }
            .distinct()
            .sorted()
    }

    if (timeline.size < 2 || activeSeries.isEmpty()) return

    var selectedIndex by remember(timeline) { mutableIntStateOf(timeline.lastIndex) }
    val safeSelectedIndex = selectedIndex.coerceIn(0, timeline.lastIndex)
    var revealTarget by remember(timeline, activeSeries.size) { mutableStateOf(0f) }
    LaunchedEffect(timeline, activeSeries.size) {
        revealTarget = 1f
    }
    val drawProgress by animateFloatAsState(
        targetValue = revealTarget,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessVeryLow
        ),
        label = "rechartsReveal"
    )

    val allValues = remember(activeSeries) {
        activeSeries.flatMap { s -> s.points.map { it.cup } }
    }
    val rawMin = allValues.minOrNull() ?: 0.0
    val rawMax = allValues.maxOrNull() ?: 1.0
    val rawSpan = (rawMax - rawMin).takeIf { it > 0.01 } ?: (rawMax * 0.04).coerceAtLeast(1.0)
    val yMin = (rawMin - rawSpan * 0.10).coerceAtLeast(0.0)
    val yMax = rawMax + rawSpan * 0.12
    val ySpan = (yMax - yMin).coerceAtLeast(0.5)
    val avgValue = remember(activeSeries, showAverageReferenceLine) {
        if (showAverageReferenceLine && activeSeries.size == 1) {
            activeSeries.first().points.map { it.cup }.average()
        } else null
    }

    // Valores alineados por cada serie en cada marca de tiempo (exacto o último conocido para tooltip)
    val alignedSeriesMap = remember(activeSeries, timeline) {
        activeSeries.associate { spec ->
            val sortedPts = spec.points.sortedBy { it.timestampEpochMillis }
            val byTimestamp = sortedPts.associateBy { it.timestampEpochMillis }
            val valuesAtTimeline = timeline.map { ts ->
                byTimestamp[ts] ?: sortedPts.lastOrNull { it.timestampEpochMillis <= ts }
            }
            spec.code to valuesAtTimeline
        }
    }

    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
    val crosshairColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    val referenceLineColor = MaterialTheme.colorScheme.tertiary
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow

    val yAxisTicks = remember(yMin, yMax) {
        listOf(
            yMax,
            yMin + (yMax - yMin) * 0.67,
            yMin + (yMax - yMin) * 0.33,
            yMin
        )
    }

    val chartCardShape = RoundedCornerShape(28.dp)
    Card(
        shape = chartCardShape,
        colors = CardDefaults.cardColors(containerColor = surfaceColor),
        modifier = modifier
            .fillMaxWidth()
            .glassTopHighlight(shape = chartCardShape)
            .testTag("history_chart_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = stringResource(R.string.history_points_count, timeline.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Leyenda interactiva estilo Recharts (clic para activar/ocultar USD, EUR, MLC)
            if (showLegend && onToggleSeries != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    seriesList.forEach { spec ->
                        val latestCup = spec.points.lastOrNull()?.cup
                        val toggleCd = stringResource(R.string.history_legend_toggle_cd, spec.code)
                        val legendShape = RoundedCornerShape(50)
                        Surface(
                            shape = legendShape,
                            color = if (spec.visible) {
                                spec.color.copy(alpha = 0.15f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (spec.visible) {
                                    spec.color.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                }
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(legendShape)
                                .glassTopHighlight(shape = legendShape, fadeDistance = 16.dp)
                                .semantics { contentDescription = toggleCd }
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleSeries(spec.code)
                                }
                                .testTag("history_legend_${spec.code}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (spec.visible) spec.color
                                            else MaterialTheme.colorScheme.outlineVariant
                                        )
                                )
                                Text(
                                    text = Formatters.currencyBadgeLabel(spec.code),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (spec.visible) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                    }
                                )
                                if (latestCup != null) {
                                    Text(
                                        text = Formatters.formatCup(latestCup),
                                        style = MaterialTheme.typography.labelMedium.merge(TabularNumericStyle),
                                        color = if (spec.visible) {
                                            spec.color
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Área principal del gráfico: Eje Y (izquierda) + Lienzo CartesianGrid + Tooltip flotante
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(256.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // YAxis (4 etiquetas CUP)
                Column(
                    modifier = Modifier
                        .width(46.dp)
                        .fillMaxHeight()
                        .padding(top = 24.dp, bottom = 14.dp, end = 6.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    yAxisTicks.forEach { tick ->
                        Text(
                            text = if (tick >= 100.0) tick.roundToInt().toString() else Formatters.formatCup(tick),
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    val density = LocalDensity.current
                    val widthPx = with(density) { maxWidth.toPx() }
                    val heightPx = with(density) { maxHeight.toPx() }
                    val padStart = with(density) { 8.dp.toPx() }
                    val padEnd = with(density) { 10.dp.toPx() }
                    val padTop = with(density) { 28.dp.toPx() }
                    val padBottom = with(density) { 16.dp.toPx() }
                    val drawW = (widthPx - padStart - padEnd).coerceAtLeast(1f)
                    val drawH = (heightPx - padTop - padBottom).coerceAtLeast(1f)

                    val xCoords = remember(timeline, widthPx) {
                        timeline.indices.map { idx ->
                            padStart + (idx.toFloat() / (timeline.size - 1).coerceAtLeast(1)) * drawW
                        }
                    }

                    fun yForCup(cup: Double): Float {
                        val normY = ((cup - yMin) / ySpan).toFloat().coerceIn(0f, 1f)
                        return padTop + (1f - normY) * drawH
                    }

                    fun updateNearestIndex(touchX: Float) {
                        if (xCoords.isEmpty()) return
                        var bestIdx = 0
                        var bestDist = Float.MAX_VALUE
                        xCoords.forEachIndexed { idx, x ->
                            val d = abs(x - touchX)
                            if (d < bestDist) {
                                bestDist = d
                                bestIdx = idx
                            }
                        }
                        if (bestIdx != selectedIndex) {
                            selectedIndex = bestIdx
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(xCoords) {
                                detectTapGestures(
                                    onTap = { offset -> updateNearestIndex(offset.x) }
                                )
                            }
                            .pointerInput(xCoords) {
                                detectDragGestures(
                                    onDragStart = { offset -> updateNearestIndex(offset.x) },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        updateNearestIndex(change.position.x)
                                    }
                                )
                            }
                    ) {
                        // CartesianGrid: líneas horizontales punteadas
                        val hSteps = 3
                        for (i in 0..hSteps) {
                            val y = padTop + (i.toFloat() / hSteps) * drawH
                            drawLine(
                                color = gridColor,
                                start = Offset(padStart, y),
                                end = Offset(size.width - padEnd, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                            )
                        }

                        // CartesianGrid: guías verticales sutiles (inicio, centro, fin)
                        val vSteps = 4
                        for (i in 0..vSteps) {
                            val x = padStart + (i.toFloat() / vSteps) * drawW
                            drawLine(
                                color = gridColor.copy(alpha = 0.28f),
                                start = Offset(x, padTop),
                                end = Offset(x, size.height - padBottom),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 10f))
                            )
                        }

                        // ReferenceLine: línea de promedio en modo individual
                        if (avgValue != null) {
                            val avgY = yForCup(avgValue)
                            drawLine(
                                color = referenceLineColor.copy(alpha = 0.78f),
                                start = Offset(padStart, avgY),
                                end = Offset(size.width - padEnd, avgY),
                                strokeWidth = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                            )
                        }

                        val isMultiSeries = activeSeries.size > 1
                        val areaAlpha = if (isMultiSeries) 0.13f else 0.26f
                        val strokeWidthPx = if (isMultiSeries) 2.8.dp.toPx() else 3.4.dp.toPx()

                        // Series monotónicas suavizadas + relleno degradado
                        activeSeries.forEach { spec ->
                            val aligned = alignedSeriesMap[spec.code].orEmpty()
                            val rawOffsets = aligned.mapIndexedNotNull { idx, pt ->
                                pt?.let { Offset(xCoords[idx], yForCup(it.cup)) }
                            }
                            if (rawOffsets.size >= 2) {
                                val visibleCount = ((rawOffsets.size - 1) * drawProgress)
                                    .coerceAtLeast(0.01f)
                                val maxFullIdx = visibleCount.toInt().coerceIn(0, rawOffsets.lastIndex)
                                val frac = visibleCount - maxFullIdx

                                val animOffsets = rawOffsets.take(maxFullIdx + 1).toMutableList()
                                if (maxFullIdx < rawOffsets.lastIndex) {
                                    val a = rawOffsets[maxFullIdx]
                                    val b = rawOffsets[maxFullIdx + 1]
                                    animOffsets.add(
                                        Offset(
                                            a.x + (b.x - a.x) * frac,
                                            a.y + (b.y - a.y) * frac
                                        )
                                    )
                                }

                                if (animOffsets.size >= 2) {
                                    val linePath = Path().apply {
                                        moveTo(animOffsets.first().x, animOffsets.first().y)
                                        for (i in 0 until animOffsets.lastIndex) {
                                            val p0 = animOffsets[i]
                                            val p1 = animOffsets[i + 1]
                                            val cx = (p0.x + p1.x) / 2f
                                            cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                                        }
                                    }
                                    val fillPath = Path().apply {
                                        addPath(linePath)
                                        lineTo(animOffsets.last().x, size.height - padBottom)
                                        lineTo(animOffsets.first().x, size.height - padBottom)
                                        close()
                                    }
                                    drawPath(
                                        path = fillPath,
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                spec.color.copy(alpha = areaAlpha),
                                                Color.Transparent
                                            ),
                                            startY = padTop,
                                            endY = size.height - padBottom
                                        )
                                    )
                                    drawPath(
                                        path = linePath,
                                        color = spec.color,
                                        style = Stroke(
                                            width = strokeWidthPx,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                }
                            }
                        }

                        // Crosshair vertical interactivo + marcadores activos por cada serie
                        val activeX = xCoords.getOrNull(safeSelectedIndex)
                        if (activeX != null) {
                            drawLine(
                                color = crosshairColor,
                                start = Offset(activeX, padTop),
                                end = Offset(activeX, size.height - padBottom),
                                strokeWidth = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                            )
                            activeSeries.forEach { spec ->
                                val pt = alignedSeriesMap[spec.code]?.getOrNull(safeSelectedIndex)
                                if (pt != null) {
                                    val center = Offset(activeX, yForCup(pt.cup))
                                    drawCircle(
                                        color = spec.color.copy(alpha = 0.22f),
                                        radius = 10.dp.toPx(),
                                        center = center
                                    )
                                    drawCircle(
                                        color = surfaceColor,
                                        radius = 6.5.dp.toPx(),
                                        center = center
                                    )
                                    drawCircle(
                                        color = spec.color,
                                        radius = 4.2.dp.toPx(),
                                        center = center
                                    )
                                }
                            }
                        }
                    }

                    // Etiqueta flotante de ReferenceLine (promedio) en esquina superior derecha
                    if (avgValue != null) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.88f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 2.dp, end = 4.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.history_ref_avg_label,
                                    Formatters.formatCup(avgValue)
                                ),
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }

                    // Tooltip flotante estilo Recharts sobre el punto seleccionado
                    val activeX = xCoords.getOrNull(safeSelectedIndex)
                    val activeTimestamp = timeline.getOrNull(safeSelectedIndex)
                    this@Column.AnimatedVisibility(
                        visible = activeX != null && activeTimestamp != null,
                        enter = fadeIn() + scaleIn(initialScale = 0.90f),
                        exit = fadeOut() + scaleOut(),
                        modifier = Modifier.offset {
                            val xPx = activeX ?: 0f
                            val tooltipW = with(density) { 172.dp.toPx() }
                            val clampedX = (xPx - tooltipW / 2f)
                                .coerceIn(0f, (widthPx - tooltipW).coerceAtLeast(0f))
                            IntOffset(clampedX.roundToInt(), 0)
                        }
                    ) {
                        if (activeTimestamp != null) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.95f),
                                shadowElevation = 6.dp,
                                modifier = Modifier.widthIn(min = 148.dp, max = 186.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = Formatters.formatPointDate(activeTimestamp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.78f),
                                        maxLines = 1
                                    )
                                    activeSeries.forEach { spec ->
                                        val pt = alignedSeriesMap[spec.code]?.getOrNull(safeSelectedIndex)
                                        val prevPt = if (safeSelectedIndex > 0) {
                                            alignedSeriesMap[spec.code]?.getOrNull(safeSelectedIndex - 1)
                                        } else null
                                        val stepDelta = if (pt != null && prevPt != null) pt.cup - prevPt.cup else null

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(spec.color)
                                                )
                                                Text(
                                                    text = Formatters.currencyShortCode(spec.code),
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = MaterialTheme.colorScheme.inverseOnSurface
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = pt?.let { "${Formatters.formatCup(it.cup)} $" }
                                                        ?: stringResource(R.string.history_tooltip_no_value),
                                                    style = MaterialTheme.typography.labelMedium.merge(TabularNumericStyle),
                                                    color = MaterialTheme.colorScheme.inverseOnSurface
                                                )
                                                if (stepDelta != null && abs(stepDelta) >= 0.01) {
                                                    val sign = if (stepDelta > 0) "+" else ""
                                                    Text(
                                                        text = "$sign${Formatters.formatCup(stepDelta)}",
                                                        style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                                        color = if (stepDelta > 0) Color(0xFF8EF0C5) else Color(0xFFFFB4AB)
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

            // XAxis: fechas inicio · centro · fin alineadas con el área del gráfico
            val midTimestamp = timeline[timeline.size / 2]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 46.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = Formatters.formatAxisDate(timeline.first()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (timeline.size >= 3) {
                    Text(
                        text = Formatters.formatAxisDate(midTimestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = Formatters.formatAxisDate(timeline.last()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = subtitleHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            // Inspector paso a paso accesible (TalkBack y teclado)
            val currentTs = timeline[safeSelectedIndex]
            val pointDate = Formatters.formatPointDate(currentTs)
            val inspectorSummary = activeSeries.joinToString(" · ") { spec ->
                val pt = alignedSeriesMap[spec.code]?.getOrNull(safeSelectedIndex)
                val valStr = pt?.let { Formatters.formatCup(it.cup) } ?: "--"
                "${Formatters.currencySymbol(spec.code)}${Formatters.currencyShortCode(spec.code)} $valStr"
            }
            val singleSourceLabel = if (activeSeries.size == 1) {
                alignedSeriesMap[activeSeries.first().code]?.getOrNull(safeSelectedIndex)?.let { pt ->
                    Formatters.sourceLabel(context, DataSourceType.fromId(pt.source))
                }
            } else null

            val pointCd = if (activeSeries.size == 1 && singleSourceLabel != null) {
                val pt = alignedSeriesMap[activeSeries.first().code]?.getOrNull(safeSelectedIndex)
                stringResource(
                    R.string.history_selected_point_cd,
                    safeSelectedIndex + 1,
                    timeline.size,
                    pt?.let { Formatters.formatCup(it.cup) } ?: "--",
                    pointDate,
                    singleSourceLabel
                )
            } else {
                "$pointDate: $inspectorSummary"
            }

            val inspectorShape = RoundedCornerShape(18.dp)
            Surface(
                shape = inspectorShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .glassTopHighlight(shape = inspectorShape, fadeDistance = 18.dp)
                    .testTag("history_point_inspector")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (safeSelectedIndex > 0) {
                                selectedIndex = safeSelectedIndex - 1
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        enabled = safeSelectedIndex > 0,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("history_prev_point")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.history_prev_point_cd)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .semantics(mergeDescendants = true) {
                                contentDescription = pointCd
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.history_point_detail_title,
                                safeSelectedIndex + 1,
                                timeline.size
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = inspectorSummary,
                            style = MaterialTheme.typography.titleSmall.merge(TabularNumericStyle),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (singleSourceLabel != null) {
                                "$pointDate · ${stringResource(R.string.history_point_source, singleSourceLabel)}"
                            } else {
                                pointDate
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }

                    IconButton(
                        onClick = {
                            if (safeSelectedIndex < timeline.lastIndex) {
                                selectedIndex = safeSelectedIndex + 1
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        enabled = safeSelectedIndex < timeline.lastIndex,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("history_next_point")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.history_next_point_cd)
                        )
                    }
                }
            }
        }
    }
}
