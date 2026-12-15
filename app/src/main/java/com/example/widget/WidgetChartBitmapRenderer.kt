package com.example.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import com.example.domain.model.RateHistoryPoint

object WidgetChartBitmapRenderer {

    fun renderTrendSparkline(
        points: List<RateHistoryPoint>,
        lineColor: Int,
        fillTopColor: Int,
        fillBottomColor: Int,
        widthPx: Int = 520,
        heightPx: Int = 140
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (points.size < 2) {
            val midY = heightPx * 0.55f
            val flatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = lineColor
                strokeWidth = 5f
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(16f, midY, widthPx - 16f, midY, flatPaint)
            return bitmap
        }

        val padX = 16f
        val padY = 18f
        val drawW = (widthPx - padX * 2).coerceAtLeast(1f)
        val drawH = (heightPx - padY * 2).coerceAtLeast(1f)

        val minVal = points.minOf { it.cup }
        val maxVal = points.maxOf { it.cup }
        val range = (maxVal - minVal).takeIf { it > 0.001 } ?: 1.0

        val coords = points.mapIndexed { idx, pt ->
            val x = padX + (idx.toFloat() / (points.size - 1).coerceAtLeast(1)) * drawW
            val normY = ((pt.cup - minVal) / range).toFloat()
            val y = padY + (1f - normY) * drawH
            x to y
        }

        val linePath = Path().apply {
            moveTo(coords.first().first, coords.first().second)
            for (i in 0 until coords.lastIndex) {
                val (x0, y0) = coords[i]
                val (x1, y1) = coords[i + 1]
                val cx = (x0 + x1) / 2f
                cubicTo(cx, y0, cx, y1, x1, y1)
            }
        }

        val fillPath = Path(linePath).apply {
            lineTo(coords.last().first, heightPx.toFloat())
            lineTo(coords.first().first, heightPx.toFloat())
            close()
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f,
                padY,
                0f,
                heightPx.toFloat(),
                fillTopColor,
                fillBottomColor,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(fillPath, fillPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            strokeWidth = 6f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(linePath, strokePaint)

        val (lastX, lastY) = coords.last()
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(lastX, lastY, 9f, dotPaint)

        return bitmap
    }
}
