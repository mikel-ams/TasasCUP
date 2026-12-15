package com.example.ui.components

import android.graphics.Matrix
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import com.example.R
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalTrendColors
import com.example.util.Formatters
import kotlin.math.abs

/**
 * Contorno especular de 1.5px en la parte superior y esquinas superiores de tarjetas, botones y pills,
 * ajustándose en tiempo real incluso cuando la forma hace morphing al pulsar o seleccionar,
 * y desvaneciéndose verticalmente al descender por los laterales para simular un borde de cristal.
 */
fun Modifier.glassTopHighlight(
    shape: Shape,
    fadeDistance: Dp = 26.dp,
    strokeWidthPx: Float = 1.5f,
    highlightColor: Color? = null
): Modifier = composed {
    val isDark = isSystemInDarkTheme()
    val tint = highlightColor ?: if (isDark) {
        Color.White.copy(alpha = 0.36f)
    } else {
        Color.White.copy(alpha = 0.78f)
    }
    val currentShape by androidx.compose.runtime.rememberUpdatedState(shape)
    val currentTint by androidx.compose.runtime.rememberUpdatedState(tint)
    val currentFade by androidx.compose.runtime.rememberUpdatedState(fadeDistance)
    val currentStroke by androidx.compose.runtime.rememberUpdatedState(strokeWidthPx)

    drawWithContent {
        drawContent()
        if (size.width <= 0f || size.height <= 0f || currentTint.alpha <= 0.004f) return@drawWithContent
        val fadePx = minOf(currentFade.toPx(), size.height * 0.48f).coerceAtLeast(2f)
        val brush = Brush.verticalGradient(
            0.0f to currentTint,
            0.34f to currentTint.copy(alpha = currentTint.alpha * 0.45f),
            1.0f to Color.Transparent,
            startY = 0f,
            endY = fadePx
        )
        val outline = currentShape.createOutline(size, layoutDirection, this)
        drawOutline(
            outline = outline,
            brush = brush,
            style = Stroke(width = currentStroke)
        )
    }
}

@Composable
fun rememberMorphingToggleShape(
    checked: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    interactionSource: MutableInteractionSource,
    outerCorner: Dp = 24.dp,
    checkedInnerCorner: Dp = 24.dp,
    uncheckedInnerCorner: Dp = 10.dp,
    pressedOuterCorner: Dp = 16.dp,
    pressedInnerCorner: Dp = 6.dp
): Shape {
    val reduceMotion = LocalReduceMotion.current
    val pressed by interactionSource.collectIsPressedAsState()
    val cornerSpec = if (reduceMotion) snap() else spring<Dp>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )
    val outer by animateDpAsState(
        targetValue = if (pressed) pressedOuterCorner else outerCorner,
        animationSpec = cornerSpec,
        label = "morphToggleOuter"
    )
    val inner by animateDpAsState(
        targetValue = when {
            pressed -> pressedInnerCorner
            checked -> checkedInnerCorner
            else -> uncheckedInnerCorner
        },
        animationSpec = cornerSpec,
        label = "morphToggleInner"
    )
    val start = if (isFirst) outer else inner
    val end = if (isLast) outer else inner
    return RoundedCornerShape(
        topStart = start,
        bottomStart = start,
        topEnd = end,
        bottomEnd = end
    )
}

@Composable
fun rememberMorphingPillShape(
    interactionSource: MutableInteractionSource,
    restingCorner: Dp = 24.dp,
    pressedCorner: Dp = 12.dp
): Shape {
    val reduceMotion = LocalReduceMotion.current
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) pressedCorner else restingCorner,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "morphPillCorner"
    )
    return RoundedCornerShape(corner)
}

class MorphPolygonShape(
    private val morph: Morph,
    private val progress: Float
) : Shape {
    private val androidPath = android.graphics.Path()
    private val matrix = Matrix()

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        androidPath.reset()
        morph.toPath(progress.coerceIn(0f, 1f), androidPath)
        matrix.reset()
        matrix.setScale(size.width, size.height)
        androidPath.transform(matrix)
        return Outline.Generic(androidPath.asComposePath())
    }
}

class PolygonShape(private val polygon: RoundedPolygon) : Shape {
    private val androidPath = android.graphics.Path()
    private val matrix = Matrix()

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        androidPath.reset()
        polygon.toPath(androidPath)
        matrix.reset()
        matrix.setScale(size.width, size.height)
        androidPath.transform(matrix)
        return Outline.Generic(androidPath.asComposePath())
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun currencyPolygonFor(code: String): RoundedPolygon = when (code.uppercase()) {
    "USD" -> MaterialShapes.Cookie4Sided
    "EUR" -> MaterialShapes.Cookie7Sided
    "CAD" -> MaterialShapes.Clover4Leaf
    "MXN" -> MaterialShapes.SoftBurst
    "ZELLE" -> MaterialShapes.Pill
    "CLA" -> MaterialShapes.Diamond
    "MLC" -> MaterialShapes.Sunny
    "USDT" -> MaterialShapes.Pentagon
    else -> MaterialShapes.Slanted
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CurrencyMorphAvatar(
    code: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp
) {
    val reduceMotion = LocalReduceMotion.current
    val basePolygon = remember(code) { currencyPolygonFor(code) }
    val targetPolygon = MaterialShapes.Cookie9Sided
    val morph = remember(basePolygon, targetPolygon) { Morph(basePolygon, targetPolygon) }

    val progress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "currencyShapeMorph"
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "currencyScale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        label = "avatarBg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        },
        label = "avatarFg"
    )

    val symbol = Formatters.currencySymbol(code)
    val symbolStyle = if (size <= 28.dp) {
        MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
    } else {
        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(MorphPolygonShape(morph, progress))
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = symbol,
            style = symbolStyle,
            color = fgColor,
            maxLines = 1
        )
    }
}

@Composable
fun RollingNumberText(
    text: String,
    style: TextStyle,
    color: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        text.forEachIndexed { index, ch ->
            AnimatedContent(
                targetState = ch,
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        (slideInVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        ) { height -> height / 2 } + fadeIn())
                            .togetherWith(
                                slideOutVertically(
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                ) { height -> -height / 2 } + fadeOut()
                            )
                    }
                },
                label = "digit_$index"
            ) { targetChar ->
                Text(
                    text = targetChar.toString(),
                    style = style,
                    color = color,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun AnimatedDeltaBadge(
    delta: Double?,
    referenceCup: Double? = null,
    collapseFraction: Float = 0f,
    modifier: Modifier = Modifier
) {
    val trendColors = LocalTrendColors.current
    val reduceMotion = LocalReduceMotion.current
    val frac = collapseFraction.coerceIn(0f, 1f)
    val isUp = delta != null && delta > 0.005
    val isDown = delta != null && delta < -0.005

    val containerColor by animateColorAsState(
        targetValue = when {
            isUp -> trendColors.upContainer
            isDown -> trendColors.downContainer
            else -> trendColors.flatContainer
        },
        label = "deltaBg"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            isUp -> trendColors.onUpContainer
            isDown -> trendColors.onDownContainer
            else -> trendColors.onFlatContainer
        },
        label = "deltaFg"
    )
    val arrowRotation by animateFloatAsState(
        targetValue = when {
            isUp -> -45f
            isDown -> 45f
            else -> 0f
        },
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "deltaRotation"
    )

    val hPad = lerp(10.dp, 6.dp, frac)
    val vPad = lerp(5.dp, 2.dp, frac)
    val iconSize = lerp(15.dp, 11.dp, frac)
    val iconGap = lerp(4.dp, 2.5.dp, frac)
    val labelSizeSp = lerp(12f, 9.5f, frac).sp
    val labelLineHeightSp = lerp(16f, 12f, frac).sp

    val formattedDelta = Formatters.formatDelta(delta)
    val pctText = referenceCup?.let { Formatters.formatPercent(delta, it) }
    val label = buildString {
        append(formattedDelta)
        if (!pctText.isNullOrBlank()) {
            append(" (")
            append(pctText)
            append(")")
        }
    }
    val cdText = when {
        isUp -> stringResource(R.string.delta_up_cd, formattedDelta)
        isDown -> stringResource(R.string.delta_down_cd, formattedDelta)
        else -> stringResource(R.string.delta_flat_cd)
    }

    val badgeShape = RoundedCornerShape(50)
    Surface(
        modifier = modifier
            .glassTopHighlight(shape = badgeShape, fadeDistance = 12.dp, strokeWidthPx = 1.5f)
            .semantics { contentDescription = cdText },
        color = containerColor,
        shape = badgeShape
    ) {
        Row(
            modifier = Modifier.padding(horizontal = hPad, vertical = vPad),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (isUp || isDown) {
                    Icons.AutoMirrored.Rounded.ArrowForward
                } else {
                    Icons.Rounded.Remove
                },
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer { rotationZ = arrowRotation }
            )
            Spacer(modifier = Modifier.width(iconGap))
            Text(
                text = if (delta == null || abs(delta) < 0.005) {
                    stringResource(R.string.delta_flat)
                } else {
                    label
                },
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = labelSizeSp,
                    lineHeight = labelLineHeightSp,
                    fontFeatureSettings = "tnum"
                ),
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun ExpressiveMorphSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    restingCorner: Dp = 24.dp,
    pressedCorner: Dp = 14.dp,
    hapticEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val corner by animateDpAsState(
        targetValue = if (pressed) pressedCorner else restingCorner,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "surfaceCornerMorph"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "surfaceScale"
    )

    val morphShape = RoundedCornerShape(corner)
    Surface(
        onClick = {
            if (hapticEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onClick()
        },
        interactionSource = interactionSource,
        shape = morphShape,
        color = containerColor,
        tonalElevation = 2.dp,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .glassTopHighlight(shape = morphShape)
    ) {
        content()
    }
}
