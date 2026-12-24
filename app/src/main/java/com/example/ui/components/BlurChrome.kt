package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import com.example.ui.theme.TitleBarTextStyle

/**
 * Encabezado superior fijo con desenfoque progresivo Haze (de 100% arriba a 0% abajo)
 * combinado con un difuminado de dureza 80% → 0% hacia el color de fondo de la ventana.
 * El título permanece fijo mientras las tarjetas se desenfocan y desvanecen al pasar por debajo.
 */
@Composable
fun TopFixedBlurredHeader(
    hazeState: HazeState,
    title: String,
    subtitle: String,
    onMeasuredHeight: (Dp) -> Unit,
    modifier: Modifier = Modifier,
    maxContentWidth: Dp = 960.dp,
    centerTitle: Boolean = false,
    testTag: String = "fixed_screen_header",
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    titleModifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val backgroundColor = MaterialTheme.colorScheme.background
    val headerStyle = HazeStyle(
        backgroundColor = backgroundColor,
        blurRadius = 24.dp,
        noiseFactor = 0.0f,
        tint = HazeTint(backgroundColor.copy(alpha = 0.24f)),
        fallbackTint = HazeTint(backgroundColor.copy(alpha = 0.88f))
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { size ->
                if (size.height > 0) {
                    with(density) {
                        onMeasuredHeight(size.height.toDp())
                    }
                }
            }
            .testTag(testTag),
        contentAlignment = Alignment.TopCenter
    ) {
        // Fondo con desenfoque progresivo Haze + difuminado vertical 80% -> 0%
        Spacer(
            modifier = Modifier
                .matchParentSize()
                .clipToBounds()
                .hazeEffect(state = hazeState, style = headerStyle) {
                    progressive = HazeProgressive.verticalGradient(
                        startIntensity = 1f,
                        endIntensity = 0f
                    )
                }
                .background(
                    Brush.verticalGradient(
                        0.0f to backgroundColor.copy(alpha = 0.70f),
                        0.45f to backgroundColor.copy(alpha = 0.60f),
                        0.78f to backgroundColor.copy(alpha = 0.22f),
                        1.0f to backgroundColor.copy(alpha = 0.0f)
                    )
                )
        )

        // Título y subtítulo fijos sobre el borde difuminado
        androidx.compose.foundation.layout.Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = maxContentWidth)
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp),
            horizontalArrangement = if (centerTitle) Arrangement.Center else Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingContent != null && !centerTitle) {
                leadingContent()
            }
            Column(
                modifier = if (centerTitle) Modifier.fillMaxWidth() else Modifier.weight(1f),
                horizontalAlignment = if (centerTitle) Alignment.CenterHorizontally else Alignment.Start
            ) {
                Text(
                    text = title,
                    style = TitleBarTextStyle,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = if (centerTitle) androidx.compose.ui.text.style.TextAlign.Center else androidx.compose.ui.text.style.TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = titleModifier
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = if (centerTitle) androidx.compose.ui.text.style.TextAlign.Center else androidx.compose.ui.text.style.TextAlign.Start,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailingContent != null && !centerTitle) {
                trailingContent()
            }
        }
    }
}

/**
 * Overlay inferior con desenfoque progresivo Haze (0% arriba → 100% abajo)
 * y degradado suave hacia el color de fondo en el extremo inferior de la pantalla.
 */
@Composable
fun BottomProgressiveBlurOverlay(
    hazeState: HazeState,
    totalHeight: Dp,
    modifier: Modifier = Modifier
) {
    val backgroundColor = MaterialTheme.colorScheme.background
    val bottomStyle = HazeStyle(
        backgroundColor = backgroundColor,
        blurRadius = 22.dp,
        noiseFactor = 0.0f,
        tint = HazeTint(backgroundColor.copy(alpha = 0.22f)),
        fallbackTint = HazeTint(backgroundColor.copy(alpha = 0.84f))
    )

    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            .clipToBounds()
            .hazeEffect(state = hazeState, style = bottomStyle) {
                progressive = HazeProgressive.verticalGradient(
                    startIntensity = 0f,
                    endIntensity = 1f
                )
            }
            .background(
                Brush.verticalGradient(
                    0.0f to backgroundColor.copy(alpha = 0.0f),
                    0.35f to backgroundColor.copy(alpha = 0.24f),
                    0.75f to backgroundColor.copy(alpha = 0.38f),
                    1.0f to backgroundColor.copy(alpha = 0.60f)
                )
            )
            .testTag("bottom_progressive_blur_overlay")
    )
}

/**
 * Superficie translúcida tipo cristal esmerilado con Haze para la barra de navegación flotante,
 * manteniendo totalmente nítidos los iconos y la etiqueta activa.
 */
@Composable
fun BackdropBlurGlassSurface(
    hazeState: HazeState,
    shape: Shape,
    tintColor: Color,
    border: BorderStroke,
    modifier: Modifier = Modifier,
    shadowElevation: Dp = 10.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val highlightColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val isDarkSurface = tintColor.luminance() < 0.4f
    val navStyle = HazeStyle(
        backgroundColor = tintColor,
        blurRadius = 18.dp,
        noiseFactor = 0f,
        tint = HazeTint(tintColor.copy(alpha = 0.60f)),
        fallbackTint = HazeTint(tintColor.copy(alpha = 0.97f))
    )

    Box(
        modifier = modifier
            .shadow(elevation = shadowElevation, shape = shape, clip = false)
            .clip(shape)
            .hazeEffect(state = hazeState, style = navStyle)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        highlightColor.copy(alpha = 0.10f),
                        Color.Transparent
                    )
                ),
                shape = shape
            )
            .border(border = border, shape = shape)
            .glassTopHighlight(
                shape = shape,
                fadeDistance = 28.dp,
                strokeWidthPx = 1.5f,
                highlightColor = Color.White.copy(alpha = if (isDarkSurface) 0.16f else 0.38f)
            )
    ) {
        content()
    }
}

@Composable
fun defaultFixedHeaderHeightDp(): Dp {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return statusTop + 68.dp
}
