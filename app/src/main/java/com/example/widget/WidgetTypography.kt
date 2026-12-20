package com.example.widget

import android.content.Context
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs

/**
 * Escala tipográfica y de espaciado dinámica para los widgets Glance de TasasCUP.
 * Calcula tamaños legibles y sin cortes a partir del tamaño real del widget (`DpSize`),
 * la densidad/ancho de pantalla (`smallestScreenWidthDp`) y el `fontScale` del sistema.
 */
internal data class WidgetTypeScale(
    val heroValueSp: TextUnit,
    val heroUnitSp: TextUnit,
    val cardCodeSp: TextUnit,
    val cardValueSp: TextUnit,
    val deltaSp: TextUnit,
    val headerSp: TextUnit,
    val metaSp: TextUnit,
    val outerPad: Dp,
    val cardPadH: Dp,
    val cardPadV: Dp,
    val useShortDecimals: Boolean
)

internal fun computeWidgetTypeScale(
    size: DpSize,
    bucket: WidgetLayoutBucket,
    fontScale: Float,
    smallestScreenWidthDp: Int
): WidgetTypeScale {
    val safeFontScale = fontScale.coerceIn(0.85f, 1.55f)
    // Compensa parcialmente escalas de texto grandes del sistema para evitar cortes en RemoteViews
    val fontGuard = if (safeFontScale > 1.0f) {
        (1f / (1f + (safeFontScale - 1f) * 0.72f)).coerceIn(0.72f, 1f)
    } else {
        1f
    }
    val screenFactor = when {
        smallestScreenWidthDp in 1..339 -> 0.91f
        smallestScreenWidthDp in 340..369 -> 0.96f
        smallestScreenWidthDp >= 420 -> 1.04f
        else -> 1f
    }

    val (refW, refH) = when (bucket) {
        WidgetLayoutBucket.SIZE_2X1 -> 142f to 62f
        WidgetLayoutBucket.SIZE_3X1 -> 220f to 64f
        WidgetLayoutBucket.SIZE_4X1 -> 316f to 64f
        WidgetLayoutBucket.SIZE_2X2 -> 150f to 146f
        WidgetLayoutBucket.SIZE_3X2 -> 236f to 146f
        WidgetLayoutBucket.SIZE_4X2 -> 316f to 150f
        WidgetLayoutBucket.SIZE_TALL_2X3 -> 164f to 228f
        WidgetLayoutBucket.SIZE_4X3 -> 316f to 240f
    }

    val wRatio = (size.width.value / refW).coerceIn(0.74f, 1.24f)
    val hRatio = (size.height.value / refH).coerceIn(0.72f, 1.24f)
    val sizeFactor = (wRatio * 0.58f + hRatio * 0.42f).coerceIn(0.75f, 1.22f)
    val k = (sizeFactor * screenFactor * fontGuard).coerceIn(0.70f, 1.22f)

    fun scaled(base: Float, minSp: Float, maxSp: Float): TextUnit =
        (base * k).coerceIn(minSp, maxSp).sp

    val isShortHeight = size.height < 132.dp
    val isNarrow = size.width < 176.dp
    val isVeryCompact = bucket == WidgetLayoutBucket.SIZE_2X1 || isNarrow

    return when (bucket) {
        WidgetLayoutBucket.SIZE_2X1 -> WidgetTypeScale(
            heroValueSp = scaled(18.5f, 13.5f, 21.5f),
            heroUnitSp = scaled(10f, 8.5f, 11.5f),
            cardCodeSp = scaled(10.5f, 9f, 12f),
            cardValueSp = scaled(13.5f, 11f, 15.5f),
            deltaSp = scaled(9.5f, 8.5f, 11f),
            headerSp = scaled(10f, 8.5f, 11.5f),
            metaSp = scaled(9.5f, 8.5f, 11f),
            outerPad = if (size.width < 138.dp || size.height < 58.dp) 6.dp else 8.dp,
            cardPadH = if (size.width < 138.dp) 6.dp else 8.dp,
            cardPadV = if (size.height < 58.dp) 2.dp else 4.dp,
            useShortDecimals = size.width < 145.dp
        )

        WidgetLayoutBucket.SIZE_3X1,
        WidgetLayoutBucket.SIZE_4X1 -> WidgetTypeScale(
            heroValueSp = scaled(15.5f, 12.5f, 18.5f),
            heroUnitSp = scaled(9.5f, 8.5f, 11f),
            cardCodeSp = scaled(10.5f, 9f, 12f),
            cardValueSp = scaled(13.5f, 11f, 15.5f),
            deltaSp = scaled(9.5f, 8.5f, 11f),
            headerSp = scaled(10.5f, 9.5f, 12f),
            metaSp = scaled(9.5f, 8.5f, 11f),
            outerPad = if (size.height < 60.dp) 7.dp else 9.dp,
            cardPadH = 8.dp,
            cardPadV = if (size.height < 60.dp) 3.dp else 5.dp,
            useShortDecimals = size.width < 215.dp
        )

        WidgetLayoutBucket.SIZE_2X2 -> WidgetTypeScale(
            heroValueSp = if (isShortHeight) {
                scaled(16.5f, 13f, 19.5f)
            } else {
                scaled(18.5f, 14f, 22.5f)
            },
            heroUnitSp = scaled(9.5f, 8.5f, 11f),
            cardCodeSp = scaled(10.5f, 9f, 12f),
            cardValueSp = scaled(12f, 10f, 14f),
            deltaSp = scaled(9.5f, 8.5f, 10.5f),
            headerSp = scaled(10.5f, 9f, 12f),
            metaSp = scaled(9f, 8f, 10.5f),
            outerPad = when {
                size.height < 122.dp -> 6.dp
                isShortHeight -> 7.dp
                else -> 9.dp
            },
            cardPadH = if (size.width < 140.dp) 6.dp else 8.dp,
            cardPadV = when {
                size.height < 122.dp -> 2.dp
                isShortHeight -> 3.dp
                else -> 5.dp
            },
            useShortDecimals = isVeryCompact && size.width < 152.dp
        )

        WidgetLayoutBucket.SIZE_3X2 -> WidgetTypeScale(
            heroValueSp = scaled(18.5f, 13.5f, 22f),
            heroUnitSp = scaled(10f, 8.5f, 11.5f),
            cardCodeSp = scaled(10f, 8.5f, 11.5f),
            cardValueSp = scaled(11f, 9.5f, 13f),
            deltaSp = scaled(9.5f, 8.5f, 11f),
            headerSp = scaled(10.5f, 9f, 12f),
            metaSp = scaled(9f, 8f, 10.5f),
            outerPad = if (isShortHeight) 7.dp else 9.dp,
            cardPadH = 7.dp,
            cardPadV = if (isShortHeight) 2.dp else 4.dp,
            useShortDecimals = size.width < 225.dp
        )

        WidgetLayoutBucket.SIZE_4X2 -> WidgetTypeScale(
            heroValueSp = scaled(22f, 16.5f, 26.5f),
            heroUnitSp = scaled(10.5f, 9f, 12.5f),
            cardCodeSp = scaled(11f, 9.5f, 12.5f),
            cardValueSp = scaled(12f, 10f, 14f),
            deltaSp = scaled(10f, 8.5f, 11.5f),
            headerSp = scaled(11f, 9.5f, 12.5f),
            metaSp = scaled(9.5f, 8.5f, 11f),
            outerPad = if (isShortHeight) 8.dp else 10.dp,
            cardPadH = 8.dp,
            cardPadV = if (isShortHeight) 2.dp else 5.dp,
            useShortDecimals = false
        )

        WidgetLayoutBucket.SIZE_TALL_2X3 -> WidgetTypeScale(
            heroValueSp = scaled(20.5f, 15.5f, 24.5f),
            heroUnitSp = scaled(10.5f, 9f, 12f),
            cardCodeSp = scaled(11f, 9.5f, 12.5f),
            cardValueSp = scaled(12f, 10.5f, 14f),
            deltaSp = scaled(10f, 9f, 11.5f),
            headerSp = scaled(11f, 9.5f, 12.5f),
            metaSp = scaled(9.5f, 8.5f, 11f),
            outerPad = 10.dp,
            cardPadH = 8.dp,
            cardPadV = 5.dp,
            useShortDecimals = size.width < 160.dp
        )

        WidgetLayoutBucket.SIZE_4X3 -> WidgetTypeScale(
            heroValueSp = scaled(24f, 18f, 29f),
            heroUnitSp = scaled(11.5f, 9.5f, 13f),
            cardCodeSp = scaled(11.5f, 10f, 13f),
            cardValueSp = scaled(12.5f, 10.5f, 14.5f),
            deltaSp = scaled(10.5f, 9f, 12f),
            headerSp = scaled(11.5f, 10f, 13f),
            metaSp = scaled(10f, 9f, 11.5f),
            outerPad = 11.dp,
            cardPadH = 9.dp,
            cardPadV = 5.dp,
            useShortDecimals = false
        )
    }
}

internal fun computeWidgetTypeScale(context: Context, size: DpSize, bucket: WidgetLayoutBucket): WidgetTypeScale {
    val config = context.resources.configuration
    return computeWidgetTypeScale(
        size = size,
        bucket = bucket,
        fontScale = config.fontScale,
        smallestScreenWidthDp = config.smallestScreenWidthDp
    )
}

internal fun formatWidgetCupValue(value: Double, compactDigits: Boolean): String {
    if (compactDigits && abs(value - value.toLong().toDouble()) < 0.005) {
        return value.toLong().toString()
    }
    return if (compactDigits && value >= 1000.0) {
        String.format(Locale.US, "%.1f", value)
    } else {
        String.format(Locale.US, "%.2f", value)
    }
}
