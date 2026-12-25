package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.R
import android.util.LruCache
import kotlin.math.roundToInt

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val GoogleSansFlex = FontFamily(
    *listOf(400, 500, 600, 650, 700, 750, 800, 850, 900).map { weight ->
        Font(
            resId = R.font.google_sans_flex_variable,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(
                FontVariation.weight(weight),
                FontVariation.Setting("ROND", 75f)
            )
        )
    }.toTypedArray()
)

private val HeroAxisFontCache = LruCache<Int, FontFamily>(128)
private val HeroDetailFontCache = LruCache<Int, FontFamily>(32)

private inline fun LruCache<Int, FontFamily>.family(key: Int, create: () -> FontFamily): FontFamily =
    synchronized(this) { get(key) ?: create().also { put(key, it) } }

/**
 * Familia variable Google Sans Flex para el valor principal de cambio:
 * - Tarjeta expandida (collapseFraction = 0): wdth = 140, wght = 400, ROND = 50, slnt = 0, opsz = Auto.
 * - Tarjeta contraída (collapseFraction = 1): wdth = 110, wght = 700 (negrita), ROND = 50, slnt = 0, opsz = Auto.
 * Interpolación lineal de alta resolución (60 pasos) con caché acotada para transiciones fluidas sin saltos.
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
fun heroRateFontFamily(collapseFraction: Float, opticalSizeSp: Float): FontFamily {
    val step = (collapseFraction.coerceIn(0f, 1f) * 60f).roundToInt().coerceIn(0, 60)
    val opszBucket = ((opticalSizeSp / 2f).roundToInt() * 2).coerceIn(16, 144)
    val cacheKey = step * 256 + opszBucket
    return HeroAxisFontCache.family(cacheKey) {
        val t = step / 60f
        val width = lerp(140f, 110f, t)
        val weight = lerp(400, 700, t)
        FontFamily(
            Font(
                resId = R.font.google_sans_flex_variable,
                weight = FontWeight(weight),
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(weight),
                    FontVariation.width(width),
                    FontVariation.slant(0f),
                    FontVariation.Setting("ROND", 50f),
                    FontVariation.Setting("opsz", opszBucket.toFloat())
                )
            )
        )
    }
}

/**
 * Familia variable Google Sans Flex para el detalle expandido al pulsar la tarjeta principal:
 * mantiene estiramiento horizontal y peso constante (`wdth = 125`, `wght = 550`, `ROND = 50`, `slnt = 0`, `opsz = Auto`).
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
fun heroDetailRateFontFamily(opticalSizeSp: Float): FontFamily {
    val opszBucket = ((opticalSizeSp / 2f).roundToInt() * 2).coerceIn(16, 144)
    return HeroDetailFontCache.family(opszBucket) {
        FontFamily(
            Font(
                resId = R.font.google_sans_flex_variable,
                weight = FontWeight(550),
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(550),
                    FontVariation.width(125f),
                    FontVariation.slant(0f),
                    FontVariation.Setting("ROND", 50f),
                    FontVariation.Setting("opsz", opszBucket.toFloat())
                )
            )
        )
    }
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val CondensedHeroBadgeFontFamily = FontFamily(
    Font(
        resId = R.font.google_sans_flex_variable,
        weight = FontWeight(600),
        variationSettings = FontVariation.Settings(
            FontVariation.weight(600),
            FontVariation.width(82f),
            FontVariation.slant(0f),
            FontVariation.Setting("ROND", 65f)
        )
    )
)

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val TitleBarFontFamily = FontFamily(
    Font(
        resId = R.font.google_sans_flex_variable,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(400),
            FontVariation.width(128f),
            FontVariation.slant(0f),
            FontVariation.Setting("ROND", 60f)
        )
    )
)

val TitleBarTextStyle = TextStyle(
    fontFamily = TitleBarFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 26.sp,
    lineHeight = 34.sp,
    letterSpacing = 0.15.sp
)

val RoundedDisplayFontFamily = GoogleSansFlex
val RoundedBodyFontFamily = GoogleSansFlex

private val StretchedTitleTransform = TextGeometricTransform(scaleX = 1f)
private val StretchedHeroNumberTransform = TextGeometricTransform(scaleX = 1f)

val TabularNumericStyle = TextStyle(
    fontFamily = RoundedBodyFontFamily,
    fontFeatureSettings = "tnum"
)

val AppTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = RoundedDisplayFontFamily,
        fontWeight = FontWeight(650),
        fontSize = 58.sp,
        lineHeight = 62.sp,
        letterSpacing = (-0.25).sp,
        fontFeatureSettings = "tnum",
        textGeometricTransform = StretchedHeroNumberTransform
    ),
    displayMedium = TextStyle(
        fontFamily = RoundedDisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum"
    ),
    displaySmall = TextStyle(
        fontFamily = RoundedDisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontFamily = RoundedDisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 27.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.2.sp,
        textGeometricTransform = StretchedTitleTransform
    ),
    headlineMedium = TextStyle(
        fontFamily = RoundedDisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.15.sp,
        textGeometricTransform = StretchedTitleTransform
    ),
    headlineSmall = TextStyle(
        fontFamily = RoundedDisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.12.sp,
        textGeometricTransform = StretchedTitleTransform
    ),
    titleLarge = TextStyle(
        fontFamily = RoundedDisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.12.sp,
        textGeometricTransform = StretchedTitleTransform
    ),
    titleMedium = TextStyle(
        fontFamily = RoundedBodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp
    ),
    titleSmall = TextStyle(
        fontFamily = RoundedBodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = RoundedBodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = RoundedBodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = RoundedBodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = RoundedBodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = RoundedBodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.25.sp
    ),
    labelSmall = TextStyle(
        fontFamily = RoundedBodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.35.sp
    )
)
