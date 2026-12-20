package com.example.ui.theme

import android.os.Build
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppAccentPalette

val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalUseGranateIcon = staticCompositionLocalOf { false }

val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TasasCupTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    accentPalette: AppAccentPalette = AppAccentPalette.CARIBE_TEAL,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val targetColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorSchemeFor(accentPalette)
        else -> lightColorSchemeFor(accentPalette)
    }

    val targetTrendColors = if (darkTheme) DarkTrendColors else LightTrendColors

    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    val colorAnimSpec: AnimationSpec<Color> = remember(reduceMotion) {
        if (reduceMotion) snap() else tween(durationMillis = 420, easing = FastOutSlowInEasing)
    }

    val animatedColorScheme = animateColorSchemeAsState(targetColorScheme, colorAnimSpec)
    val animatedTrendColors = animateTrendColorsAsState(targetTrendColors, colorAnimSpec)

    val motionScheme = if (reduceMotion) {
        MotionScheme.standard()
    } else {
        MotionScheme.expressive()
    }

    val useGranateIcon = !dynamicColor && accentPalette == AppAccentPalette.EURO_CLASICO

    CompositionLocalProvider(
        LocalTrendColors provides animatedTrendColors,
        LocalReduceMotion provides reduceMotion,
        LocalUseGranateIcon provides useGranateIcon
    ) {
        MaterialExpressiveTheme(
            colorScheme = animatedColorScheme,
            motionScheme = motionScheme,
            typography = AppTypography,
            shapes = ExpressiveShapes,
            content = content
        )
    }
}

@Composable
private fun animateThemeColor(
    target: Color,
    spec: AnimationSpec<Color>,
    label: String
): Color = animateColorAsState(
    targetValue = target,
    animationSpec = spec,
    label = label
).value

@Composable
private fun animateColorSchemeAsState(
    target: ColorScheme,
    spec: AnimationSpec<Color>
): ColorScheme = target.copy(
    primary = animateThemeColor(target.primary, spec, "primary"),
    onPrimary = animateThemeColor(target.onPrimary, spec, "onPrimary"),
    primaryContainer = animateThemeColor(target.primaryContainer, spec, "primaryContainer"),
    onPrimaryContainer = animateThemeColor(target.onPrimaryContainer, spec, "onPrimaryContainer"),
    inversePrimary = animateThemeColor(target.inversePrimary, spec, "inversePrimary"),
    secondary = animateThemeColor(target.secondary, spec, "secondary"),
    onSecondary = animateThemeColor(target.onSecondary, spec, "onSecondary"),
    secondaryContainer = animateThemeColor(target.secondaryContainer, spec, "secondaryContainer"),
    onSecondaryContainer = animateThemeColor(target.onSecondaryContainer, spec, "onSecondaryContainer"),
    tertiary = animateThemeColor(target.tertiary, spec, "tertiary"),
    onTertiary = animateThemeColor(target.onTertiary, spec, "onTertiary"),
    tertiaryContainer = animateThemeColor(target.tertiaryContainer, spec, "tertiaryContainer"),
    onTertiaryContainer = animateThemeColor(target.onTertiaryContainer, spec, "onTertiaryContainer"),
    background = animateThemeColor(target.background, spec, "background"),
    onBackground = animateThemeColor(target.onBackground, spec, "onBackground"),
    surface = animateThemeColor(target.surface, spec, "surface"),
    onSurface = animateThemeColor(target.onSurface, spec, "onSurface"),
    surfaceVariant = animateThemeColor(target.surfaceVariant, spec, "surfaceVariant"),
    onSurfaceVariant = animateThemeColor(target.onSurfaceVariant, spec, "onSurfaceVariant"),
    surfaceTint = animateThemeColor(target.surfaceTint, spec, "surfaceTint"),
    inverseSurface = animateThemeColor(target.inverseSurface, spec, "inverseSurface"),
    inverseOnSurface = animateThemeColor(target.inverseOnSurface, spec, "inverseOnSurface"),
    error = animateThemeColor(target.error, spec, "error"),
    onError = animateThemeColor(target.onError, spec, "onError"),
    errorContainer = animateThemeColor(target.errorContainer, spec, "errorContainer"),
    onErrorContainer = animateThemeColor(target.onErrorContainer, spec, "onErrorContainer"),
    outline = animateThemeColor(target.outline, spec, "outline"),
    outlineVariant = animateThemeColor(target.outlineVariant, spec, "outlineVariant"),
    scrim = animateThemeColor(target.scrim, spec, "scrim"),
    surfaceBright = animateThemeColor(target.surfaceBright, spec, "surfaceBright"),
    surfaceDim = animateThemeColor(target.surfaceDim, spec, "surfaceDim"),
    surfaceContainer = animateThemeColor(target.surfaceContainer, spec, "surfaceContainer"),
    surfaceContainerHigh = animateThemeColor(target.surfaceContainerHigh, spec, "surfaceContainerHigh"),
    surfaceContainerHighest = animateThemeColor(target.surfaceContainerHighest, spec, "surfaceContainerHighest"),
    surfaceContainerLow = animateThemeColor(target.surfaceContainerLow, spec, "surfaceContainerLow"),
    surfaceContainerLowest = animateThemeColor(target.surfaceContainerLowest, spec, "surfaceContainerLowest")
)

@Composable
private fun animateTrendColorsAsState(
    target: TrendColors,
    spec: AnimationSpec<Color>
): TrendColors = TrendColors(
    upContainer = animateThemeColor(target.upContainer, spec, "trendUpContainer"),
    onUpContainer = animateThemeColor(target.onUpContainer, spec, "trendOnUpContainer"),
    upAccent = animateThemeColor(target.upAccent, spec, "trendUpAccent"),
    downContainer = animateThemeColor(target.downContainer, spec, "trendDownContainer"),
    onDownContainer = animateThemeColor(target.onDownContainer, spec, "trendOnDownContainer"),
    downAccent = animateThemeColor(target.downAccent, spec, "trendDownAccent"),
    flatContainer = animateThemeColor(target.flatContainer, spec, "trendFlatContainer"),
    onFlatContainer = animateThemeColor(target.onFlatContainer, spec, "trendOnFlatContainer")
)
