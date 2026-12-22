package com.example.ui.screens.minigame

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.TabularNumericStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
internal fun BrokerCandleChart(
    candles: List<CandlePoint>,
    chartMode: ChartMode,
    showSma: Boolean,
    avgEntry: Double?,
    bullColor: Color,
    bearColor: Color,
    smaColor: Color,
    gridColor: Color,
    labelColor: Color,
    onInspectCandleChanged: () -> Unit = {},
    compact: Boolean = false,
    inspectedIndexOverride: Int? = null,
    onInspectedIndexChange: ((Int?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (candles.isEmpty()) return
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current

    // Pulso continuo en la vela viva
    val pulseTransition = rememberInfiniteTransition(label = "brokerLivePulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(880),
            repeatMode = RepeatMode.Reverse
        ),
        label = "brokerPulseAlpha"
    )
    val effectivePulseAlpha = if (reduceMotion) 0.45f else pulseAlpha

    // Animación de aparición y desplazamiento suave cuando llega una nueva vela
    val revealAnim = remember { Animatable(1f) }
    val slideAnim = remember { Animatable(0f) }
    val lastCandleKey = candles.lastOrNull()?.let { "${it.timestampTick}_${it.close}" } ?: ""
    var seenKey by remember { mutableStateOf(lastCandleKey) }
    var seenSize by remember { mutableIntStateOf(candles.size) }

    LaunchedEffect(lastCandleKey, candles.size) {
        if (lastCandleKey != seenKey) {
            val addedNew = candles.size >= seenSize
            seenKey = lastCandleKey
            seenSize = candles.size
            if (!reduceMotion) {
                revealAnim.snapTo(0.18f)
                if (addedNew) slideAnim.snapTo(1f)
                revealAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                )
            } else {
                revealAnim.snapTo(1f)
                slideAnim.snapTo(0f)
            }
        }
    }
    LaunchedEffect(lastCandleKey) {
        if (!reduceMotion && slideAnim.value > 0f) {
            slideAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
            )
        }
    }

    // Estado de inspección interactiva (crosshair OHLC)
    var internalInspectedIndex by remember(candles.size) { mutableStateOf<Int?>(null) }
    val useExternalInspect = onInspectedIndexChange != null
    val inspectedIndex = if (useExternalInspect) inspectedIndexOverride else internalInspectedIndex
    fun updateInspected(newIdx: Int?) {
        if (onInspectedIndexChange != null) {
            onInspectedIndexChange(newIdx)
        } else {
            internalInspectedIndex = newIdx
        }
    }
    val activeIdx = inspectedIndex?.coerceIn(0, candles.lastIndex)

    val smaValues = remember(candles, showSma) {
        if (showSma) computeSma(candles, period = 5) else emptyList()
    }

    val rawMin = min(
        candles.minOf { it.low },
        min(avgEntry ?: Double.MAX_VALUE, smaValues.filterNotNull().minOrNull() ?: Double.MAX_VALUE)
    )
    val rawMax = max(
        candles.maxOf { it.high },
        max(avgEntry ?: Double.MIN_VALUE, smaValues.filterNotNull().maxOrNull() ?: Double.MIN_VALUE)
    )
    val pad = ((rawMax - rawMin) * 0.14).coerceAtLeast(0.6)
    val lo = (rawMin - pad).coerceAtLeast(0.0)
    val hi = rawMax + pad
    val range = (hi - lo).coerceAtLeast(0.1)
    val midPrice = lo + range * 0.5
    val last = candles.last()
    val lastColor = if (last.isBullish) bullColor else bearColor

    val reveal = revealAnim.value.coerceIn(0.05f, 1f)
    val animLastClose = last.open + (last.close - last.open) * reveal
    val animLastHigh = max(last.open, animLastClose) + (last.high - max(last.open, last.close)) * reveal
    val animLastLow = min(last.open, animLastClose) - (min(last.open, last.close) - last.low) * reveal
    val animLastVol = last.volume * (0.45f + 0.55f * reveal)

    val axisWidthDp = if (compact) 52.dp else 58.dp
    val axisWidthPx = with(density) { axisWidthDp.toPx() }
    val entryColor = Color(0xFFFFB300)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 4.dp)) {
        if (!compact) {
        // Barra OHLC interactiva + navegación accesible entre velas
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 30.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val inspected = activeIdx?.let { candles[it] }
            if (inspected != null) {
                val cColor = if (inspected.isBullish) bullColor else bearColor
                val sign = if (inspected.changePct >= 0.0) "+" else ""
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${stringResource(R.string.game_chart_ohlc_open)} ${String.format(Locale.US, "%.1f", inspected.open)}",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Text(
                            text = "${stringResource(R.string.game_chart_ohlc_high)} ${String.format(Locale.US, "%.1f", inspected.high)}",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                            color = bullColor,
                            maxLines = 1
                        )
                        Text(
                            text = "${stringResource(R.string.game_chart_ohlc_low)} ${String.format(Locale.US, "%.1f", inspected.low)}",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                            color = bearColor,
                            maxLines = 1
                        )
                        Text(
                            text = "${stringResource(R.string.game_chart_ohlc_close)} ${String.format(Locale.US, "%.1f", inspected.close)}",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                            color = cColor,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = "$sign${String.format(Locale.US, "%.1f", inspected.changePct)}%",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                            color = cColor,
                            maxLines = 1
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.game_chart_inspect_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        val cur = activeIdx ?: candles.lastIndex
                        val next = (cur - 1).coerceAtLeast(0)
                        if (next != inspectedIndex) {
                            updateInspected(next)
                            onInspectCandleChanged()
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("game_chart_prev_bar")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.game_chart_prev_bar_cd),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        val cur = activeIdx ?: 0
                        val next = (cur + 1).coerceAtMost(candles.lastIndex)
                        if (next != inspectedIndex) {
                            updateInspected(next)
                            onInspectCandleChanged()
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("game_chart_next_bar")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.game_chart_next_bar_cd),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AnimatedVisibility(visible = activeIdx != null, enter = fadeIn(), exit = fadeOut()) {
                    IconButton(
                        onClick = { updateInspected(null) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.game_chart_clear_inspect_cd),
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .heightIn(min = if (compact) 110.dp else 140.dp)
                .testTag("game_chart_plot")
        ) {
            val totalHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(10f)
            val priceHeightRatio = 0.76f
            val priceHeightPx = totalHeightPx * priceHeightRatio
            val liveYFraction = (1.0 - ((animLastClose - lo) / range)).toFloat().coerceIn(0f, 1f)
            val liveYPx = (liveYFraction * priceHeightPx - with(density) { 10.dp.toPx() })
                .coerceIn(0f, (priceHeightPx - with(density) { 20.dp.toPx() }).coerceAtLeast(0f))

            val entryYPx = avgEntry?.let { entry ->
                val frac = (1.0 - ((entry - lo) / range)).toFloat().coerceIn(0f, 1f)
                (frac * priceHeightPx - with(density) { 9.dp.toPx() })
                    .coerceIn(0f, (priceHeightPx - with(density) { 18.dp.toPx() }).coerceAtLeast(0f))
            }

            fun resolveIndex(touchX: Float, widthPx: Float): Int {
                val plotW = (widthPx - axisWidthPx).coerceAtLeast(1f)
                val norm = (touchX / plotW).coerceIn(0f, 0.9999f)
                return (norm * candles.size).toInt().coerceIn(0, candles.lastIndex)
            }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = axisWidthDp)
                    .pointerInput(candles.size) {
                        detectTapGestures { offset ->
                            val idx = resolveIndex(offset.x, size.width + axisWidthPx)
                            if (inspectedIndex == idx) {
                                updateInspected(null)
                            } else {
                                updateInspected(idx)
                                onInspectCandleChanged()
                            }
                        }
                    }
                    .pointerInput(candles.size) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                val idx = resolveIndex(offset.x, size.width + axisWidthPx)
                                if (idx != inspectedIndex) {
                                    updateInspected(idx)
                                    onInspectCandleChanged()
                                }
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val idx = resolveIndex(change.position.x, size.width + axisWidthPx)
                                if (idx != inspectedIndex) {
                                    updateInspected(idx)
                                    onInspectCandleChanged()
                                }
                            }
                        )
                    }
            ) {
                val w = size.width
                val h = size.height
                if (w <= 8f || h <= 8f) return@Canvas

                val priceHeight = h * priceHeightRatio
                val volTop = h * 0.81f
                val volHeight = (h - volTop).coerceAtLeast(4f)
                val slotW = w / candles.size.coerceAtLeast(1)
                val shiftX = slideAnim.value * slotW * 0.45f
                val bodyW = (slotW * 0.62f).coerceIn(3f, 18f)

                fun priceToY(price: Double): Float =
                    priceHeight - (((price - lo) / range).toFloat() * priceHeight)

                // Rejilla horizontal suave + separador del histograma de volumen
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                for (i in 0..3) {
                    val y = priceHeight * (i / 3f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.2f,
                        pathEffect = dash
                    )
                }
                drawLine(
                    color = gridColor.copy(alpha = 0.65f),
                    start = Offset(0f, volTop - 3f),
                    end = Offset(w, volTop - 3f),
                    strokeWidth = 1f
                )

                // Línea de entrada promedio si hay posición abierta
                if (avgEntry != null) {
                    val entryY = priceToY(avgEntry)
                    drawLine(
                        color = entryColor.copy(alpha = 0.90f),
                        start = Offset(0f, entryY),
                        end = Offset(w, entryY),
                        strokeWidth = 2.0f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                    )
                }

                // Barras inferiores de volumen (resalta picos > 0.75)
                candles.forEachIndexed { idx, c ->
                    val isLast = idx == candles.lastIndex
                    val cx = slotW * idx + slotW * 0.5f + shiftX
                    val volVal = if (isLast) animLastVol else c.volume
                    val vh = (volVal * volHeight).coerceAtLeast(2f)
                    val isSpike = volVal >= 0.76f
                    val isFocused = activeIdx == idx
                    val alpha = when {
                        isFocused -> 0.85f
                        isSpike -> 0.58f
                        else -> 0.28f
                    }
                    val baseCol = if (isLast) {
                        if (animLastClose >= c.open) bullColor else bearColor
                    } else {
                        if (c.isBullish) bullColor else bearColor
                    }
                    drawRoundRect(
                        color = baseCol.copy(alpha = alpha),
                        topLeft = Offset(cx - bodyW * 0.44f, h - vh),
                        size = Size(bodyW * 0.88f, vh),
                        cornerRadius = CornerRadius(2.5f, 2.5f)
                    )
                }

                if (chartMode == ChartMode.CANDLES) {
                    candles.forEachIndexed { idx, c ->
                        val isLast = idx == candles.lastIndex
                        val cx = slotW * idx + slotW * 0.5f + shiftX
                        val cOpen = c.open
                        val cClose = if (isLast) animLastClose else c.close
                        val cHigh = if (isLast) animLastHigh else c.high
                        val cLow = if (isLast) animLastLow else c.low
                        val isBull = cClose >= cOpen
                        val isFocused = activeIdx == idx
                        val baseColor = if (isBull) bullColor else bearColor
                        val color = if (activeIdx != null && !isFocused) baseColor.copy(alpha = 0.52f) else baseColor

                        val yHigh = priceToY(cHigh)
                        val yLow = priceToY(cLow)
                        val yOpen = priceToY(cOpen)
                        val yClose = priceToY(cClose)

                        // Halo suave en la vela viva o seleccionada
                        if (isLast && !isFocused) {
                            drawRoundRect(
                                color = baseColor.copy(alpha = effectivePulseAlpha * 0.16f),
                                topLeft = Offset(cx - slotW * 0.48f, min(yHigh, yLow) - 4f),
                                size = Size(slotW * 0.96f, max(abs(yLow - yHigh) + 8f, 12f)),
                                cornerRadius = CornerRadius(4f, 4f)
                            )
                        }

                        // Mecha OHLC
                        drawLine(
                            color = color,
                            start = Offset(cx, yHigh),
                            end = Offset(cx, yLow),
                            strokeWidth = if (isFocused) 2.8f else 2f,
                            cap = StrokeCap.Round
                        )
                        // Cuerpo de la vela
                        val topY = min(yOpen, yClose)
                        val rectH = max(abs(yClose - yOpen), 3.2f)
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(cx - bodyW / 2f, topY),
                            size = Size(bodyW, rectH),
                            cornerRadius = CornerRadius(2.8f, 2.8f)
                        )
                    }
                } else {
                    val linePath = Path()
                    val fillPath = Path()
                    candles.forEachIndexed { idx, c ->
                        val isLast = idx == candles.lastIndex
                        val x = slotW * idx + slotW * 0.5f + shiftX
                        val y = priceToY(if (isLast) animLastClose else c.close)
                        if (idx == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, priceHeight)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    val lastX = slotW * (candles.size - 1) + slotW * 0.5f + shiftX
                    fillPath.lineTo(lastX, priceHeight)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            0f to lastColor.copy(alpha = 0.28f),
                            1f to Color.Transparent,
                            endY = priceHeight
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = lastColor,
                        style = Stroke(width = 3.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                // Línea de Media Móvil Simple (SMA-5)
                if (showSma && smaValues.size == candles.size) {
                    val smaPath = Path()
                    var started = false
                    smaValues.forEachIndexed { idx, sma ->
                        if (sma != null) {
                            val x = slotW * idx + slotW * 0.5f + shiftX
                            val y = priceToY(sma)
                            if (!started) {
                                smaPath.moveTo(x, y)
                                started = true
                            } else {
                                smaPath.lineTo(x, y)
                            }
                        }
                    }
                    if (started) {
                        drawPath(
                            path = smaPath,
                            color = smaColor.copy(alpha = 0.92f),
                            style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }

                // Línea de precio actual con pulso animado
                val liveY = priceToY(animLastClose)
                val liveX = slotW * (candles.size - 1) + slotW * 0.5f + shiftX
                drawLine(
                    color = lastColor.copy(alpha = 0.72f),
                    start = Offset(0f, liveY),
                    end = Offset(w, liveY),
                    strokeWidth = 1.6f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                )
                drawCircle(
                    color = lastColor.copy(alpha = effectivePulseAlpha),
                    radius = 12f,
                    center = Offset(liveX, liveY)
                )
                drawCircle(
                    color = lastColor,
                    radius = 5f,
                    center = Offset(liveX, liveY)
                )

                // Mira (crosshair) al inspeccionar una vela
                if (activeIdx != null) {
                    val c = candles[activeIdx]
                    val cx = slotW * activeIdx + slotW * 0.5f + shiftX
                    val cy = priceToY(if (activeIdx == candles.lastIndex) animLastClose else c.close)
                    val crossDash = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                    drawLine(
                        color = labelColor.copy(alpha = 0.75f),
                        start = Offset(cx, 0f),
                        end = Offset(cx, h),
                        strokeWidth = 1.4f,
                        pathEffect = crossDash
                    )
                    drawLine(
                        color = labelColor.copy(alpha = 0.55f),
                        start = Offset(0f, cy),
                        end = Offset(w, cy),
                        strokeWidth = 1.4f,
                        pathEffect = crossDash
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 6f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = if (c.isBullish) bullColor else bearColor,
                        radius = 4f,
                        center = Offset(cx, cy)
                    )
                }
            }

            // Etiquetas del eje derecho Y (máximo, medio, mínimo)
            Text(
                text = String.format(Locale.US, "%.1f", hi),
                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                color = labelColor.copy(alpha = 0.85f),
                modifier = Modifier.align(Alignment.TopEnd)
            )
            Text(
                text = String.format(Locale.US, "%.1f", midPrice),
                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                color = labelColor.copy(alpha = 0.52f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(0, (priceHeightPx * 0.46f).roundToInt()) }
            )
            Text(
                text = String.format(Locale.US, "%.1f", lo),
                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                color = labelColor.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(0, (priceHeightPx - with(density) { 14.dp.toPx() }).roundToInt().coerceAtLeast(0)) }
            )

            // Etiqueta de volumen
            Text(
                text = stringResource(R.string.game_chart_vol),
                style = MaterialTheme.typography.labelSmall,
                color = labelColor.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 2.dp)
            )

            // Pastilla de precio promedio de entrada posicionada exactamente en entryY
            if (avgEntry != null && entryYPx != null && abs(entryYPx - liveYPx) > with(density) { 22.dp.toPx() }) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = entryColor,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset { IntOffset(0, entryYPx.roundToInt()) }
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1f", avgEntry),
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                        color = Color(0xFF1F1600),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }

            // Pastilla de precio actual posicionada exactamente en liveY
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = lastColor,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(0, liveYPx.roundToInt()) }
            ) {
                Text(
                    text = String.format(Locale.US, "%.2f", animLastClose),
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }

            // En modo compacto, mostrar la pastilla OHLC flotando sobre la gráfica sin quitar altura
            if (compact) {
                val inspected = activeIdx?.let { candles[it] }
                if (inspected != null) {
                    val cColor = if (inspected.isBullish) bullColor else bearColor
                    val sign = if (inspected.changePct >= 0.0) "+" else ""
                    Surface(
                        onClick = { updateInspected(null) },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 2.dp, top = 2.dp, end = axisWidthDp + 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${stringResource(R.string.game_chart_ohlc_open)} ${String.format(Locale.US, "%.1f", inspected.open)}",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                text = "${stringResource(R.string.game_chart_ohlc_high)} ${String.format(Locale.US, "%.1f", inspected.high)}",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                color = bullColor,
                                maxLines = 1
                            )
                            Text(
                                text = "${stringResource(R.string.game_chart_ohlc_low)} ${String.format(Locale.US, "%.1f", inspected.low)}",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                color = bearColor,
                                maxLines = 1
                            )
                            Text(
                                text = "${stringResource(R.string.game_chart_ohlc_close)} ${String.format(Locale.US, "%.1f", inspected.close)}",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                color = cColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = "$sign${String.format(Locale.US, "%.1f", inspected.changePct)}%",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                color = cColor,
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.game_chart_clear_inspect_cd),
                                modifier = Modifier.size(12.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
