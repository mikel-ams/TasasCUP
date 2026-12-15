package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.unit.sp
import com.example.R

/**
 * Google Sans Flex con bordes redondeados (eje ROND=100) para textos de cuerpo, etiquetas y cifras.
 */
@OptIn(ExperimentalTextApi::class)
val GoogleSansFlexFontFamily = FontFamily(
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.Setting("ROND", 100f),
            FontVariation.width(100f)
        )
    ),
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(
            FontVariation.Setting("ROND", 100f),
            FontVariation.weight(500),
            FontVariation.width(100f)
        )
    ),
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(
            FontVariation.Setting("ROND", 100f),
            FontVariation.weight(600),
            FontVariation.width(100f)
        )
    ),
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(
            FontVariation.Setting("ROND", 100f),
            FontVariation.weight(700),
            FontVariation.width(100f)
        )
    )
)

/**
 * Google Sans Flex estirada/expandida (eje wdth=135) para títulos de pantallas y encabezados.
 * Combinada con TextGeometricTransform(scaleX = 1.13f) en los estilos de título para garantizar
 * la proporción expandida incluso cuando el recurso TTF incluido es un subconjunto estático.
 */
@OptIn(ExperimentalTextApi::class)
val GoogleSansFlexStretchedFontFamily = FontFamily(
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(
            FontVariation.width(135f),
            FontVariation.weight(650),
            FontVariation.Setting("ROND", 40f)
        )
    ),
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(
            FontVariation.width(135f),
            FontVariation.weight(750),
            FontVariation.Setting("ROND", 40f)
        )
    )
)

/**
 * Google Sans Flex estirada con bordes redondeados (ROND=100) y pasos de peso/ancho
 * para que el número principal pueda estirarse en reposo y encogerse engrosándose a negritas al hacer scroll.
 */
@OptIn(ExperimentalTextApi::class)
val GoogleSansFlexHeroNumberFontFamily = FontFamily(
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight(650),
        variationSettings = FontVariation.Settings(
            FontVariation.width(142f),
            FontVariation.weight(650),
            FontVariation.Setting("ROND", 100f)
        )
    ),
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight(750),
        variationSettings = FontVariation.Settings(
            FontVariation.width(134f),
            FontVariation.weight(750),
            FontVariation.Setting("ROND", 100f)
        )
    ),
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight(850),
        variationSettings = FontVariation.Settings(
            FontVariation.width(124f),
            FontVariation.weight(850),
            FontVariation.Setting("ROND", 100f)
        )
    ),
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight(950),
        variationSettings = FontVariation.Settings(
            FontVariation.width(114f),
            FontVariation.weight(950),
            FontVariation.Setting("ROND", 100f)
        )
    )
)

private val StretchedTitleTransform = TextGeometricTransform(scaleX = 1.13f)
private val StretchedHeroNumberTransform = TextGeometricTransform(scaleX = 1.18f)

val TabularNumericStyle = TextStyle(
    fontFamily = GoogleSansFlexFontFamily,
    fontFeatureSettings = "tnum"
)

val AppTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = GoogleSansFlexHeroNumberFontFamily,
        fontWeight = FontWeight(650),
        fontSize = 58.sp,
        lineHeight = 62.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum",
        textGeometricTransform = StretchedHeroNumberTransform
    ),
    displayMedium = TextStyle(
        fontFamily = GoogleSansFlexFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    ),
    displaySmall = TextStyle(
        fontFamily = GoogleSansFlexFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontFamily = GoogleSansFlexStretchedFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 27.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.25.sp,
        textGeometricTransform = StretchedTitleTransform
    ),
    headlineMedium = TextStyle(
        fontFamily = GoogleSansFlexStretchedFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.2.sp,
        textGeometricTransform = StretchedTitleTransform
    ),
    headlineSmall = TextStyle(
        fontFamily = GoogleSansFlexStretchedFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.15.sp,
        textGeometricTransform = StretchedTitleTransform
    ),
    titleLarge = TextStyle(
        fontFamily = GoogleSansFlexStretchedFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.15.sp,
        textGeometricTransform = StretchedTitleTransform
    ),
    titleMedium = TextStyle(
        fontFamily = GoogleSansFlexFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp
    ),
    titleSmall = TextStyle(
        fontFamily = GoogleSansFlexFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = GoogleSansFlexFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = GoogleSansFlexFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = GoogleSansFlexFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = GoogleSansFlexFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = GoogleSansFlexFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp
    ),
    labelSmall = TextStyle(
        fontFamily = GoogleSansFlexFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    )
)
