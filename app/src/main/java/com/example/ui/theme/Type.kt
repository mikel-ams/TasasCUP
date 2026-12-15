package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.unit.sp
import com.example.R

/**
 * Tipografías genuinamente redondeadas (Fredoka para titulares/cifras principales y Nunito
 * para cuerpo y etiquetas) sin mapeos fijos de pesos para permitir síntesis limpia de negritas
 * en todo rango de grosor (especialmente en la cifra hero al contraerse).
 */
val RoundedDisplayFontFamily = FontFamily(
    Font(resId = R.font.fredoka, weight = FontWeight.Normal)
)

val RoundedBodyFontFamily = FontFamily(
    Font(resId = R.font.nunito, weight = FontWeight.Normal)
)

private val StretchedTitleTransform = TextGeometricTransform(scaleX = 1.05f)
private val StretchedHeroNumberTransform = TextGeometricTransform(scaleX = 1.12f)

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
