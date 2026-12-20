package com.example.ui.screens.minigame

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.TabularNumericStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Composable
internal fun BrokerCandleChart(
    candles: List<CandlePoint>,
    chartMode: ChartMode,
    avgEntry: Double?,
    bullColor: Color,
    bearColor: Color,
    gridColor: Color,
    labelColor: Color,
    modifier: Modifier = Modifier
) {
    if (candles.isEmpty()) return
    val reduceMotion = LocalReduceMotion.current
    val pulseTransition = rememberInfiniteTransition(label = "brokerLivePulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "brokerPulseAlpha"
    )
    val effectivePulseAlpha = if (reduceMotion) 0.45f else pulseAlpha

    val rawMin = min(candles.minOf { it.low }, avgEntry ?: Double.MAX_VALUE)
    val rawMax = max(candles.maxOf { it.high }, avgEntry ?: Double.MIN_VALUE)
    val pad = ((rawMax - rawMin) * 0.14).coerceAtLeast(0.8)
    val lo = (rawMin - pad).coerceAtLeast(0.0)
    val hi = rawMax + pad
    val range = (hi - lo).coerceAtLeast(0.1)
    val last = candles.last()
    val lastColor = if (last.isBullish) bullColor else bearColor

    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(end = 54.dp)
        ) {
            val w = size.width
            val h = size.height
            if (w <= 8f || h <= 8f) return@Canvas

            val priceHeight = h * 0.77f
            val volTop = h * 0.82f
            val volHeight = h - volTop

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

            if (avgEntry != null) {
                val entryY = priceHeight - (((avgEntry - lo) / range).toFloat() * priceHeight)
                drawLine(
                    color = Color(0xFFFFB300).copy(alpha = 0.90f),
                    start = Offset(0f, entryY),
                    end = Offset(w, entryY),
                    strokeWidth = 2.2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                )
            }

            val slotW = w / candles.size.coerceAtLeast(1)
            val bodyW = (slotW * 0.58f).coerceIn(3f, 16f)

            // Barras inferiores de volumen estilo broker
            candles.forEachIndexed { idx, c ->
                val cx = slotW * idx + slotW * 0.5f
                val vh = (c.volume * volHeight).coerceAtLeast(2f)
                val barColor = (if (c.isBullish) bullColor else bearColor).copy(alpha = 0.32f)
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(cx - bodyW * 0.45f, h - vh),
                    size = Size(bodyW * 0.9f, vh),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }

            if (chartMode == ChartMode.CANDLES) {
                candles.forEachIndexed { idx, c ->
                    val cx = slotW * idx + slotW * 0.5f
                    val color = if (c.isBullish) bullColor else bearColor
                    val yHigh = priceHeight - (((c.high - lo) / range).toFloat() * priceHeight)
                    val yLow = priceHeight - (((c.low - lo) / range).toFloat() * priceHeight)
                    val yOpen = priceHeight - (((c.open - lo) / range).toFloat() * priceHeight)
                    val yClose = priceHeight - (((c.close - lo) / range).toFloat() * priceHeight)

                    // Mecha OHLC
                    drawLine(
                        color = color,
                        start = Offset(cx, yHigh),
                        end = Offset(cx, yLow),
                        strokeWidth = 2f,
                        cap = StrokeCap.Round
                    )
                    // Cuerpo de la vela
                    val topY = min(yOpen, yClose)
                    val rectH = max(abs(yClose - yOpen), 3f)
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(cx - bodyW / 2f, topY),
                        size = Size(bodyW, rectH),
                        cornerRadius = CornerRadius(2.5f, 2.5f)
                    )
                }
            } else {
                val linePath = Path()
                val fillPath = Path()
                candles.forEachIndexed { idx, c ->
                    val x = slotW * idx + slotW * 0.5f
                    val y = priceHeight - (((c.close - lo) / range).toFloat() * priceHeight)
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, priceHeight)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                val lastX = slotW * (candles.size - 1) + slotW * 0.5f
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
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // Línea de precio actual con pulso animado
            val liveY = priceHeight - (((last.close - lo) / range).toFloat() * priceHeight)
            val liveX = slotW * (candles.size - 1) + slotW * 0.5f
            drawLine(
                color = lastColor.copy(alpha = 0.7f),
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
        }

        // Eje derecho de precios + etiqueta en vivo
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 0.dp, bottom = 36.dp)
        ) {
            Text(
                text = String.format(Locale.US, "%.1f", hi),
                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                color = labelColor
            )
        }
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = lastColor,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(bottom = 18.dp)
        ) {
            Text(
                text = String.format(Locale.US, "%.2f", last.close),
                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                color = Color.White,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 42.dp)
        ) {
            Text(
                text = String.format(Locale.US, "%.1f", lo),
                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                color = labelColor
            )
        }
    }
}
