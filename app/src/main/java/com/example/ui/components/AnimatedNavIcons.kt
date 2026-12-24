package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.UpdateBadgeRed
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class NavIconKind {
    HOME_CUP_EXCHANGE,
    HISTORY_LINE,
    CONVERTER_CALC,
    SETTINGS_GEAR,
    ABOUT_INFO
}

/**
 * Icono de navegación con micro-animación dedicada por pestaña:
 * - Inicio: solo giran las flechas circulares alrededor del símbolo estático de CUP (₱).
 * - Historial: gráfica de líneas dibujada progresivamente de izquierda a derecha siguiendo su curvatura.
 * - Conversor: los símbolos internos de la calculadora aparecen uno a uno con pop-up y pop-in.
 * - Ajustes: mantiene el giro de la rueda dentada.
 * - Acerca de: el punto de la "i" rebota dentro del círculo exterior y el bastón se encoge al impacto.
 */
@Composable
fun ExpressiveAnimatedNavIcon(
    kind: NavIconKind,
    contentDescription: String,
    selected: Boolean,
    pressed: Boolean,
    tapTrigger: Int,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current

    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.90f else 1f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "navPressScale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(24.dp)
            .semantics { this.contentDescription = contentDescription }
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                clip = false
            }
    ) {
        when (kind) {
            NavIconKind.HOME_CUP_EXCHANGE -> HomeCupExchangeIcon(
                selected = selected,
                tapTrigger = tapTrigger,
                reduceMotion = reduceMotion,
                tint = tint
            )
            NavIconKind.HISTORY_LINE -> HistoryLineChartIcon(
                selected = selected,
                tapTrigger = tapTrigger,
                reduceMotion = reduceMotion,
                tint = tint
            )
            NavIconKind.CONVERTER_CALC -> ConverterCalculatorIcon(
                selected = selected,
                tapTrigger = tapTrigger,
                reduceMotion = reduceMotion,
                tint = tint
            )
            NavIconKind.SETTINGS_GEAR -> SettingsGearIcon(
                selected = selected,
                tapTrigger = tapTrigger,
                reduceMotion = reduceMotion,
                tint = tint
            )
            NavIconKind.ABOUT_INFO -> AboutBounceInfoIcon(
                selected = selected,
                tapTrigger = tapTrigger,
                reduceMotion = reduceMotion,
                tint = tint
            )
        }
    }
}

@Composable
private fun HomeCupExchangeIcon(
    selected: Boolean,
    tapTrigger: Int,
    reduceMotion: Boolean,
    tint: Color
) {
    val arrowRotation = remember { Animatable(0f) }

    LaunchedEffect(tapTrigger, selected, reduceMotion) {
        if (reduceMotion || !selected) {
            arrowRotation.snapTo(0f)
            return@LaunchedEffect
        }
        try {
            arrowRotation.snapTo(0f)
            arrowRotation.animateTo(
                targetValue = 360f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        } finally {
            withContext(NonCancellable) {
                arrowRotation.snapTo(0f)
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(24.dp)
    ) {
        // Flechas circulares que giran rodeando el símbolo de CUP
        Canvas(modifier = Modifier.size(24.dp)) {
            val u = size.minDimension / 24f
            val strokeW = (if (selected) 1.9f else 1.65f) * u
            val radius = 9.2f * u
            val center = Offset(size.width / 2f, size.height / 2f)
            val arcTopLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2f, radius * 2f)
            val headLen = 2.95f * u

            fun drawArrowHeadAt(endAngleDeg: Float) {
                val rad = endAngleDeg * PI / 180.0
                val tipX = center.x + radius * cos(rad).toFloat()
                val tipY = center.y + radius * sin(rad).toFloat()
                // Tangente en sentido horario (ángulo creciente): (-sin, cos); hacia atrás: (sin, -cos)
                val backAngle = rad - PI / 2.0
                val wingSpread = 36.0 * PI / 180.0
                val leftRad = backAngle - wingSpread
                val rightRad = backAngle + wingSpread
                val headPath = Path().apply {
                    moveTo(tipX + headLen * cos(leftRad).toFloat(), tipY + headLen * sin(leftRad).toFloat())
                    lineTo(tipX, tipY)
                    lineTo(tipX + headLen * cos(rightRad).toFloat(), tipY + headLen * sin(rightRad).toFloat())
                }
                drawPath(
                    path = headPath,
                    color = tint,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            rotate(degrees = arrowRotation.value, pivot = center) {
                // Arco superior (de 212° a 334°)
                drawArc(
                    color = tint,
                    startAngle = 212f,
                    sweepAngle = 122f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
                drawArrowHeadAt(endAngleDeg = 334f)

                // Arco inferior (de 32° a 154°)
                drawArc(
                    color = tint,
                    startAngle = 32f,
                    sweepAngle = 122f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
                drawArrowHeadAt(endAngleDeg = 154f)
            }
        }

        // Símbolo de CUP (₱) completamente estático en el centro
        Icon(
            painter = painterResource(R.drawable.ic_currency_cup),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(12.5.dp)
        )
    }
}

@Composable
private fun HistoryLineChartIcon(
    selected: Boolean,
    tapTrigger: Int,
    reduceMotion: Boolean,
    tint: Color
) {
    val drawProgress = remember { Animatable(1f) }
    val lastKey = remember { androidx.compose.runtime.mutableStateOf(selected to tapTrigger) }
    val needsResetBeforeDraw = !reduceMotion && selected && (lastKey.value != (selected to tapTrigger))

    LaunchedEffect(tapTrigger, selected, reduceMotion) {
        if (reduceMotion || !selected) {
            drawProgress.snapTo(1f)
            lastKey.value = selected to tapTrigger
            return@LaunchedEffect
        }
        try {
            drawProgress.snapTo(0f)
            lastKey.value = selected to tapTrigger
            drawProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 420,
                    easing = FastOutSlowInEasing
                )
            )
        } finally {
            withContext(NonCancellable) {
                drawProgress.snapTo(1f)
            }
        }
    }

    val pathMeasure = remember { PathMeasure() }

    Canvas(modifier = Modifier.size(24.dp)) {
        val u = size.minDimension / 24f
        val baseY = 19.6f * u
        val axisStroke = (if (selected) 1.75f else 1.55f) * u
        val lineStroke = (if (selected) 2.15f else 1.8f) * u

        // Solo línea base inferior (sin eje vertical)
        drawLine(
            color = tint.copy(alpha = 0.72f),
            start = Offset(3.6f * u, baseY),
            end = Offset(20.4f * u, baseY),
            strokeWidth = axisStroke,
            cap = StrokeCap.Round
        )

        val chartFloorY = baseY - 1.4f * u
        val pts = listOf(
            Offset(4.4f * u, chartFloorY - 4.2f * u),
            Offset(9.4f * u, chartFloorY - 11.0f * u),
            Offset(14.5f * u, chartFloorY - 7.2f * u),
            Offset(19.6f * u, chartFloorY - 13.6f * u)
        )

        val fullLinePath = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 0 until pts.lastIndex) {
                val p0 = pts[i]
                val p1 = pts[i + 1]
                val c1x = p0.x + (p1.x - p0.x) * 0.55f
                val c2x = p1.x - (p1.x - p0.x) * 0.55f
                cubicTo(c1x, p0.y, c2x, p1.y, p1.x, p1.y)
            }
        }

        val progress = if (needsResetBeforeDraw) 0f else drawProgress.value.coerceIn(0f, 1f)
        if (progress > 0.01f) {
            pathMeasure.setPath(fullLinePath, false)
            val totalLen = pathMeasure.length
            val currentDist = (totalLen * progress).coerceIn(0f, totalLen)
            val revealedPath = Path()
            pathMeasure.getSegment(0f, currentDist, revealedPath, true)
            val headPos = pathMeasure.getPosition(currentDist)

            if (selected) {
                val fillPath = Path().apply {
                    addPath(revealedPath)
                    lineTo(headPos.x, chartFloorY)
                    lineTo(pts.first().x, chartFloorY)
                    close()
                }
                drawPath(
                    path = fillPath,
                    color = tint.copy(alpha = 0.18f)
                )
            }

            drawPath(
                path = revealedPath,
                color = tint,
                style = Stroke(
                    width = lineStroke,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            drawCircle(
                color = tint,
                radius = (if (selected) 1.55f else 1.25f) * u,
                center = headPos
            )
        }
    }
}

@Composable
private fun ConverterCalculatorIcon(
    selected: Boolean,
    tapTrigger: Int,
    reduceMotion: Boolean,
    tint: Color
) {
    val sym0 = remember { Animatable(1f) }
    val sym1 = remember { Animatable(1f) }
    val sym2 = remember { Animatable(1f) }
    val sym3 = remember { Animatable(1f) }
    val lastKey = remember { androidx.compose.runtime.mutableStateOf(selected to tapTrigger) }
    val needsResetBeforeDraw = !reduceMotion && selected && (lastKey.value != (selected to tapTrigger))

    LaunchedEffect(tapTrigger, selected, reduceMotion) {
        if (reduceMotion || !selected) {
            sym0.snapTo(1f)
            sym1.snapTo(1f)
            sym2.snapTo(1f)
            sym3.snapTo(1f)
            lastKey.value = selected to tapTrigger
            return@LaunchedEffect
        }
        sym0.snapTo(0f)
        sym1.snapTo(0f)
        sym2.snapTo(0f)
        sym3.snapTo(0f)
        lastKey.value = selected to tapTrigger

        val symbols = listOf(sym0, sym1, sym2, sym3)
        symbols.forEachIndexed { idx, anim ->
            launch {
                try {
                    if (idx > 0) delay(idx * 55L)
                    anim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                } finally {
                    withContext(NonCancellable) {
                        anim.snapTo(1f)
                    }
                }
            }
        }
    }

    Canvas(modifier = Modifier.size(24.dp)) {
        val u = size.minDimension / 24f
        val frameStroke = (if (selected) 1.85f else 1.6f) * u

        // Marco exterior de calculadora
        drawRoundRect(
            color = tint,
            topLeft = Offset(3.5f * u, 2.5f * u),
            size = Size(17.0f * u, 19.0f * u),
            cornerRadius = CornerRadius(3.2f * u, 3.2f * u),
            style = Stroke(width = frameStroke)
        )

        // Franja superior de visor
        drawRoundRect(
            color = tint.copy(alpha = if (selected) 0.28f else 0.16f),
            topLeft = Offset(6.2f * u, 5.1f * u),
            size = Size(11.6f * u, 2.7f * u),
            cornerRadius = CornerRadius(1.0f * u, 1.0f * u)
        )
        drawLine(
            color = tint,
            start = Offset(6.6f * u, 6.45f * u),
            end = Offset(17.4f * u, 6.45f * u),
            strokeWidth = 1.25f * u,
            cap = StrokeCap.Round
        )

        val symStroke = (if (selected) 1.65f else 1.45f) * u
        val half = 1.75f * u

        // 1) Símbolo "+" (arriba izquierda)
        val p0 = if (needsResetBeforeDraw) 0f else sym0.value
        if (p0 > 0.02f) {
            val alpha0 = p0.coerceIn(0f, 1f)
            val lift0 = (1f - alpha0) * 2.2f * u
            val c0 = Offset(8.6f * u, 11.9f * u + lift0)
            scale(scale = p0.coerceAtLeast(0.01f), pivot = c0) {
                drawLine(tint.copy(alpha = alpha0), Offset(c0.x - half, c0.y), Offset(c0.x + half, c0.y), symStroke, StrokeCap.Round)
                drawLine(tint.copy(alpha = alpha0), Offset(c0.x, c0.y - half), Offset(c0.x, c0.y + half), symStroke, StrokeCap.Round)
            }
        }

        // 2) Símbolo "−" (arriba derecha)
        val p1 = if (needsResetBeforeDraw) 0f else sym1.value
        if (p1 > 0.02f) {
            val alpha1 = p1.coerceIn(0f, 1f)
            val lift1 = (1f - alpha1) * 2.2f * u
            val c1 = Offset(15.4f * u, 11.9f * u + lift1)
            scale(scale = p1.coerceAtLeast(0.01f), pivot = c1) {
                drawLine(tint.copy(alpha = alpha1), Offset(c1.x - half, c1.y), Offset(c1.x + half, c1.y), symStroke, StrokeCap.Round)
            }
        }

        // 3) Símbolo "×" (abajo izquierda)
        val p2 = if (needsResetBeforeDraw) 0f else sym2.value
        if (p2 > 0.02f) {
            val alpha2 = p2.coerceIn(0f, 1f)
            val lift2 = (1f - alpha2) * 2.2f * u
            val c2 = Offset(8.6f * u, 17.2f * u + lift2)
            val diag = half * 0.80f
            scale(scale = p2.coerceAtLeast(0.01f), pivot = c2) {
                drawLine(tint.copy(alpha = alpha2), Offset(c2.x - diag, c2.y - diag), Offset(c2.x + diag, c2.y + diag), symStroke, StrokeCap.Round)
                drawLine(tint.copy(alpha = alpha2), Offset(c2.x + diag, c2.y - diag), Offset(c2.x - diag, c2.y + diag), symStroke, StrokeCap.Round)
            }
        }

        // 4) Símbolo "=" (abajo derecha)
        val p3 = if (needsResetBeforeDraw) 0f else sym3.value
        if (p3 > 0.02f) {
            val alpha3 = p3.coerceIn(0f, 1f)
            val lift3 = (1f - alpha3) * 2.2f * u
            val c3 = Offset(15.4f * u, 17.2f * u + lift3)
            val eqGap = 0.95f * u
            scale(scale = p3.coerceAtLeast(0.01f), pivot = c3) {
                drawLine(tint.copy(alpha = alpha3), Offset(c3.x - half, c3.y - eqGap), Offset(c3.x + half, c3.y - eqGap), symStroke, StrokeCap.Round)
                drawLine(tint.copy(alpha = alpha3), Offset(c3.x - half, c3.y + eqGap), Offset(c3.x + half, c3.y + eqGap), symStroke, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun SettingsGearIcon(
    selected: Boolean,
    tapTrigger: Int,
    reduceMotion: Boolean,
    tint: Color
) {
    val bounceScale = remember { Animatable(1f) }
    val spinRotation = remember { Animatable(0f) }

    LaunchedEffect(tapTrigger, selected, reduceMotion) {
        if (reduceMotion || !selected) {
            bounceScale.snapTo(1f)
            spinRotation.snapTo(0f)
            return@LaunchedEffect
        }
        launch {
            try {
                bounceScale.snapTo(if (tapTrigger > 0) 0.92f else 0.96f)
                bounceScale.animateTo(
                    targetValue = 1.10f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
                bounceScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            } finally {
                withContext(NonCancellable) {
                    bounceScale.snapTo(1f)
                }
            }
        }
        if (tapTrigger > 0) {
            launch {
                try {
                    spinRotation.snapTo(0f)
                    spinRotation.animateTo(
                        targetValue = 60f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                } finally {
                    withContext(NonCancellable) {
                        spinRotation.snapTo(0f)
                    }
                }
            }
        } else {
            spinRotation.snapTo(0f)
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.graphicsLayer {
            scaleX = bounceScale.value
            scaleY = bounceScale.value
            rotationZ = spinRotation.value
        }
    ) {
        AnimatedContent(
            targetState = selected,
            transitionSpec = {
                if (reduceMotion) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    (fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                        scaleIn(
                            initialScale = 0.78f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        )) togetherWith (fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                        scaleOut(targetScale = 0.85f))
                }
            },
            label = "settingsGearSwap"
        ) { isSelected ->
            Icon(
                imageVector = if (isSelected) Icons.Filled.Settings else Icons.Outlined.Settings,
                contentDescription = null,
                tint = tint
            )
        }
    }
}

@Composable
private fun AboutBounceInfoIcon(
    selected: Boolean,
    tapTrigger: Int,
    reduceMotion: Boolean,
    tint: Color
) {
    val dotOffsetUnits = remember { Animatable(0f) }
    val stemCompression = remember { Animatable(1f) }

    LaunchedEffect(tapTrigger, selected, reduceMotion) {
        if (reduceMotion || !selected) {
            dotOffsetUnits.snapTo(0f)
            stemCompression.snapTo(1f)
            return@LaunchedEffect
        }
        try {
            // El punto salta hacia arriba manteniéndose estrictamente dentro del círculo exterior
            // (borde interior superior ≈ 3.75u; posición máxima del centro del punto = 8.0u - 1.9u = 6.1u)
            dotOffsetUnits.snapTo(0f)
            stemCompression.snapTo(1f)
            dotOffsetUnits.animateTo(
                targetValue = -1.9f,
                animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)
            )
            // Cae sobre el bastón provocando un ligero encogimiento elástico como respuesta
            dotOffsetUnits.animateTo(
                targetValue = 1.35f,
                animationSpec = tween(durationMillis = 115, easing = FastOutSlowInEasing)
            )
            launch {
                stemCompression.animateTo(
                    targetValue = 0.78f,
                    animationSpec = tween(durationMillis = 55, easing = FastOutSlowInEasing)
                )
                stemCompression.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
            // Segundo rebote más suave y asentamiento dentro del aro
            dotOffsetUnits.animateTo(
                targetValue = -0.95f,
                animationSpec = tween(durationMillis = 95, easing = FastOutSlowInEasing)
            )
            dotOffsetUnits.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        } finally {
            withContext(NonCancellable) {
                dotOffsetUnits.snapTo(0f)
                stemCompression.snapTo(1f)
            }
        }
    }

    Canvas(
        modifier = Modifier
            .size(24.dp)
            .graphicsLayer { clip = false }
    ) {
        val u = size.minDimension / 24f
        val center = Offset(size.width / 2f, size.height / 2f)
        val ringStroke = (if (selected) 1.9f else 1.65f) * u

        // Aro exterior del icono de información
        drawCircle(
            color = tint,
            radius = 9.2f * u,
            center = center,
            style = Stroke(width = ringStroke)
        )

        // Bastón de la "i" anclado en su base: se encoge levemente al recibir el rebote del punto
        val stemBottomY = 17.2f * u
        val stemBaseHeight = 5.4f * u
        val stemTopY = stemBottomY - stemBaseHeight * stemCompression.value
        val stemStroke = (if (selected) 2.25f else 1.95f) * u
        drawLine(
            color = tint,
            start = Offset(12.0f * u, stemTopY),
            end = Offset(12.0f * u, stemBottomY),
            strokeWidth = stemStroke,
            cap = StrokeCap.Round
        )

        // Punto de la "i" acotado estrictamente al interior del círculo exterior
        val dotY = (8.0f + dotOffsetUnits.value).coerceIn(5.8f, 10.0f) * u
        val dotRadius = (if (selected) 1.4f else 1.25f) * u
        drawCircle(
            color = tint,
            radius = dotRadius,
            center = Offset(12.0f * u, dotY)
        )
    }
}

/**
 * Punto rojo sólido de actualización con flecha descendente blanca que se dibuja
 * repetidamente de arriba hacia abajo (respetando reducción de movimiento).
 */
@Composable
fun AnimatedUpdateNavBadge(
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val cycleProgress = if (reduceMotion) {
        0.75f
    } else {
        val transition = rememberInfiniteTransition(label = "updateNavBadgeArrow")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "updateNavBadgeProgress"
        )
        animated
    }

    val shaftFraction = if (reduceMotion) {
        1f
    } else {
        ((cycleProgress / 0.42f).coerceIn(0f, 1f)).let { FastOutSlowInEasing.transform(it) }
    }
    val wingsFraction = if (reduceMotion) {
        1f
    } else {
        (((cycleProgress - 0.36f) / 0.34f).coerceIn(0f, 1f)).let { FastOutSlowInEasing.transform(it) }
    }
    val arrowAlpha = if (reduceMotion) {
        1f
    } else if (cycleProgress > 0.86f) {
        (1f - (cycleProgress - 0.86f) / 0.14f).coerceIn(0f, 1f)
    } else {
        1f
    }

    Canvas(
        modifier = modifier
            .size(13.dp)
            .semantics { this.contentDescription = contentDescription }
    ) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)

        // Punto rojo sólido de alto contraste sin borde exterior
        drawCircle(
            color = UpdateBadgeRed,
            radius = radius,
            center = center
        )

        // Flecha descendente blanca dibujada progresivamente de arriba hacia abajo
        if (arrowAlpha > 0.01f) {
            val arrowColor = Color.White.copy(alpha = arrowAlpha)
            val strokePx = 1.45.dp.toPx().coerceAtMost(radius * 0.32f)
            val topY = center.y - radius * 0.48f
            val tipY = center.y + radius * 0.48f
            val wingStartY = center.y + radius * 0.06f
            val wingHalfW = radius * 0.40f

            if (shaftFraction > 0.01f) {
                val currentShaftEndY = topY + (tipY - topY) * shaftFraction
                drawLine(
                    color = arrowColor,
                    start = Offset(center.x, topY),
                    end = Offset(center.x, currentShaftEndY),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            }

            if (wingsFraction > 0.01f) {
                val leftCurrentX = (center.x - wingHalfW) + wingHalfW * wingsFraction
                val rightCurrentX = (center.x + wingHalfW) - wingHalfW * wingsFraction
                val currentWingY = wingStartY + (tipY - wingStartY) * wingsFraction

                drawLine(
                    color = arrowColor,
                    start = Offset(center.x - wingHalfW, wingStartY),
                    end = Offset(leftCurrentX, currentWingY),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = arrowColor,
                    start = Offset(center.x + wingHalfW, wingStartY),
                    end = Offset(rightCurrentX, currentWingY),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

