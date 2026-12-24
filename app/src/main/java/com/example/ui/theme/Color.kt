package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.domain.model.AppAccentPalette

// 1. Turquesa Caribe (predeterminada clásica — sin coral)
val CaribeTealPrimary = Color(0xFF006B76)
val CaribeTealOnPrimary = Color(0xFFFFFFFF)
val CaribeTealContainer = Color(0xFFA2EFFB)
val CaribeTealOnContainer = Color(0xFF001F24)

val CaribeSlateSecondary = Color(0xFF4A6267)
val CaribeSlateOnSecondary = Color(0xFFFFFFFF)
val CaribeSlateSecondaryContainer = Color(0xFFCDE7EC)
val CaribeSlateOnSecondaryContainer = Color(0xFF051F23)

val CaribeMintTertiary = Color(0xFF0F7A65)
val CaribeMintOnTertiary = Color(0xFFFFFFFF)
val CaribeMintTertiaryContainer = Color(0xFFA7F3DF)
val CaribeMintOnTertiaryContainer = Color(0xFF00201A)

val CaribeTealPrimaryDark = Color(0xFF56D6E4)
val CaribeTealOnPrimaryDark = Color(0xFF00363C)
val CaribeTealContainerDark = Color(0xFF004F57)
val CaribeTealOnContainerDark = Color(0xFFA2EFFB)

val CaribeSlateSecondaryDark = Color(0xFFB1CBD0)
val CaribeSlateOnSecondaryDark = Color(0xFF1C3438)
val CaribeSlateSecondaryContainerDark = Color(0xFF334B4F)
val CaribeSlateOnSecondaryContainerDark = Color(0xFFCDE7EC)

val CaribeMintTertiaryDark = Color(0xFF66DBBF)
val CaribeMintOnTertiaryDark = Color(0xFF00382D)
val CaribeMintTertiaryContainerDark = Color(0xFF005142)
val CaribeMintOnTertiaryContainerDark = Color(0xFFA7F3DF)

// 2. Verde Billete (esmeralda papel moneda)
val VerdeBilletePrimary = Color(0xFF0E7254)
val VerdeBilleteContainer = Color(0xFFA6F3D5)
val VerdeBilleteOnContainer = Color(0xFF002116)
val VerdeBilleteSecondary = Color(0xFF46655B)
val VerdeBilleteSecondaryContainer = Color(0xFFC8EADE)
val VerdeBilleteOnSecondaryContainer = Color(0xFF022018)

val VerdeBilletePrimaryDark = Color(0xFF5ADBB0)
val VerdeBilleteOnPrimaryDark = Color(0xFF003828)
val VerdeBilleteContainerDark = Color(0xFF00513B)
val VerdeBilleteSecondaryDark = Color(0xFFADCBC0)
val VerdeBilleteOnSecondaryDark = Color(0xFF19352C)
val VerdeBilleteSecondaryContainerDark = Color(0xFF304C43)

// 3. Jade Divisa (jade líquido de cambio)
val JadeDivisaPrimary = Color(0xFF007A6E)
val JadeDivisaContainer = Color(0xFF9AF5E8)
val JadeDivisaOnContainer = Color(0xFF00201C)
val JadeDivisaSecondary = Color(0xFF446460)
val JadeDivisaSecondaryContainer = Color(0xFFC6EAE4)
val JadeDivisaOnSecondaryContainer = Color(0xFF00201D)
val JadeDivisaTertiary = Color(0xFF146786)
val JadeDivisaTertiaryContainer = Color(0xFFC1E8FB)

val JadeDivisaPrimaryDark = Color(0xFF54DEC9)
val JadeDivisaOnPrimaryDark = Color(0xFF003731)
val JadeDivisaContainerDark = Color(0xFF005048)
val JadeDivisaSecondaryDark = Color(0xFFA9CCC7)
val JadeDivisaOnSecondaryDark = Color(0xFF163532)
val JadeDivisaSecondaryContainerDark = Color(0xFF2D4C48)
val JadeDivisaTertiaryDark = Color(0xFF73D1F2)
val JadeDivisaOnTertiaryDark = Color(0xFF003547)
val JadeDivisaTertiaryContainerDark = Color(0xFF004D66)

// 4. Azul Bóveda (azul cian bancario / tesorería)
val AzulBovedaPrimary = Color(0xFF0D648A)
val AzulBovedaContainer = Color(0xFFBEE9FF)
val AzulBovedaOnContainer = Color(0xFF001E2D)
val AzulBovedaSecondary = Color(0xFF49626E)
val AzulBovedaSecondaryContainer = Color(0xFFCCE7F5)
val AzulBovedaOnSecondaryContainer = Color(0xFF041E29)
val AzulBovedaTertiary = Color(0xFF0E7A62)
val AzulBovedaTertiaryContainer = Color(0xFFA4F3DD)

val AzulBovedaPrimaryDark = Color(0xFF6ACDF7)
val AzulBovedaOnPrimaryDark = Color(0xFF00344A)
val AzulBovedaContainerDark = Color(0xFF004C6A)
val AzulBovedaSecondaryDark = Color(0xFFB0C9D6)
val AzulBovedaOnSecondaryDark = Color(0xFF1B333E)
val AzulBovedaSecondaryContainerDark = Color(0xFF324A56)
val AzulBovedaTertiaryDark = Color(0xFF60DCBE)
val AzulBovedaOnTertiaryDark = Color(0xFF00382B)
val AzulBovedaTertiaryContainerDark = Color(0xFF005140)

// 5. Euro Clásico (primario: billete de 10 € rojo coral / secundario: billete de 500 € violeta)
val EuroClasicoPrimary = Color(0xFFB93E3E)
val EuroClasicoContainer = Color(0xFFFFDAD6)
val EuroClasicoOnContainer = Color(0xFF410004)
val EuroClasicoSecondary = Color(0xFF74478F)
val EuroClasicoSecondaryContainer = Color(0xFFF0DBFF)
val EuroClasicoOnSecondaryContainer = Color(0xFF2B0047)
val EuroClasicoTertiary = Color(0xFF80496E)
val EuroClasicoTertiaryContainer = Color(0xFFFFD8EE)

val EuroClasicoPrimaryDark = Color(0xFFFFB3AE)
val EuroClasicoOnPrimaryDark = Color(0xFF68000A)
val EuroClasicoContainerDark = Color(0xFF8A2226)
val EuroClasicoSecondaryDark = Color(0xFFDFB8FF)
val EuroClasicoOnSecondaryDark = Color(0xFF42185D)
val EuroClasicoSecondaryContainerDark = Color(0xFF5A2F75)
val EuroClasicoTertiaryDark = Color(0xFFF1B3DA)
val EuroClasicoOnTertiaryDark = Color(0xFF4C1C3E)
val EuroClasicoTertiaryContainerDark = Color(0xFF653255)

// Superficies base neutras frías (claro y oscuro)
val IvoryBackgroundLight = Color(0xFFF5FAFA)
val IvorySurfaceContainerLowLight = Color(0xFFEEF4F4)
val IvorySurfaceContainerLight = Color(0xFFE7EFEF)
val IvorySurfaceContainerHighLight = Color(0xFFDFE8E9)
val DeepMarineOnSurface = Color(0xFF141D1E)
val SlateOnSurfaceVariant = Color(0xFF3E494B)
val OutlineLight = Color(0xFF6E797B)
val OutlineVariantLight = Color(0xFFBEC8CA)

val DeepMarineBackgroundDark = Color(0xFF0D1516)
val DeepMarineSurfaceContainerLowDark = Color(0xFF151E1F)
val DeepMarineSurfaceContainerDark = Color(0xFF1A2325)
val DeepMarineSurfaceContainerHighDark = Color(0xFF242E30)
val SeafoamOnSurfaceDark = Color(0xFFDEE4E5)
val SeafoamOnSurfaceVariantDark = Color(0xFFBEC8CA)
val OutlineDark = Color(0xFF889395)
val OutlineVariantDark = Color(0xFF3E494B)

val LightColorScheme: ColorScheme = lightColorSchemeFor(AppAccentPalette.CARIBE_TEAL)
val DarkColorScheme: ColorScheme = darkColorSchemeFor(AppAccentPalette.CARIBE_TEAL)

fun lightColorSchemeFor(palette: AppAccentPalette): ColorScheme = when (palette) {
    AppAccentPalette.CARIBE_TEAL -> lightColorScheme(
        primary = CaribeTealPrimary,
        onPrimary = CaribeTealOnPrimary,
        primaryContainer = CaribeTealContainer,
        onPrimaryContainer = CaribeTealOnContainer,
        secondary = CaribeSlateSecondary,
        onSecondary = CaribeSlateOnSecondary,
        secondaryContainer = CaribeSlateSecondaryContainer,
        onSecondaryContainer = CaribeSlateOnSecondaryContainer,
        tertiary = CaribeMintTertiary,
        onTertiary = CaribeMintOnTertiary,
        tertiaryContainer = CaribeMintTertiaryContainer,
        onTertiaryContainer = CaribeMintOnTertiaryContainer,
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = IvoryBackgroundLight,
        onBackground = DeepMarineOnSurface,
        surface = IvoryBackgroundLight,
        onSurface = DeepMarineOnSurface,
        surfaceVariant = IvorySurfaceContainerLight,
        onSurfaceVariant = SlateOnSurfaceVariant,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = IvorySurfaceContainerLowLight,
        surfaceContainer = IvorySurfaceContainerLight,
        surfaceContainerHigh = IvorySurfaceContainerHighLight,
        surfaceContainerHighest = Color(0xFFD7E2E3),
        outline = OutlineLight,
        outlineVariant = OutlineVariantLight
    )

    AppAccentPalette.VERDE_BILLETE -> lightColorScheme(
        primary = VerdeBilletePrimary,
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = VerdeBilleteContainer,
        onPrimaryContainer = VerdeBilleteOnContainer,
        secondary = VerdeBilleteSecondary,
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = VerdeBilleteSecondaryContainer,
        onSecondaryContainer = VerdeBilleteOnSecondaryContainer,
        tertiary = CaribeTealPrimary,
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = CaribeTealContainer,
        onTertiaryContainer = CaribeTealOnContainer,
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFF4FAF7),
        onBackground = Color(0xFF141D19),
        surface = Color(0xFFF4FAF7),
        onSurface = Color(0xFF141D19),
        surfaceVariant = Color(0xFFE6EFEA),
        onSurfaceVariant = Color(0xFF3E4A44),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFEDF4F0),
        surfaceContainer = Color(0xFFE6EFEA),
        surfaceContainerHigh = Color(0xFFDDE8E2),
        surfaceContainerHighest = Color(0xFFD5E2DB),
        outline = Color(0xFF6D7A74),
        outlineVariant = Color(0xFFBCCAC3)
    )

    AppAccentPalette.JADE_DIVISA -> lightColorScheme(
        primary = JadeDivisaPrimary,
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = JadeDivisaContainer,
        onPrimaryContainer = JadeDivisaOnContainer,
        secondary = JadeDivisaSecondary,
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = JadeDivisaSecondaryContainer,
        onSecondaryContainer = JadeDivisaOnSecondaryContainer,
        tertiary = JadeDivisaTertiary,
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = JadeDivisaTertiaryContainer,
        onTertiaryContainer = Color(0xFF001E2B),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFF3FAF9),
        onBackground = Color(0xFF131D1C),
        surface = Color(0xFFF3FAF9),
        onSurface = Color(0xFF131D1C),
        surfaceVariant = Color(0xFFE5F0EE),
        onSurfaceVariant = Color(0xFF3D4A48),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFECF5F3),
        surfaceContainer = Color(0xFFE5F0EE),
        surfaceContainerHigh = Color(0xFFDCE8E6),
        surfaceContainerHighest = Color(0xFFD4E2DF),
        outline = Color(0xFF6C7A77),
        outlineVariant = Color(0xFFBBC9C6)
    )

    AppAccentPalette.AZUL_BOVEDA -> lightColorScheme(
        primary = AzulBovedaPrimary,
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = AzulBovedaContainer,
        onPrimaryContainer = AzulBovedaOnContainer,
        secondary = AzulBovedaSecondary,
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = AzulBovedaSecondaryContainer,
        onSecondaryContainer = AzulBovedaOnSecondaryContainer,
        tertiary = AzulBovedaTertiary,
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = AzulBovedaTertiaryContainer,
        onTertiaryContainer = Color(0xFF002019),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFF4F9FC),
        onBackground = Color(0xFF141C21),
        surface = Color(0xFFF4F9FC),
        onSurface = Color(0xFF141C21),
        surfaceVariant = Color(0xFFE6EFF4),
        onSurfaceVariant = Color(0xFF3E484E),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFEDF4F8),
        surfaceContainer = Color(0xFFE6EFF4),
        surfaceContainerHigh = Color(0xFFDDE7EE),
        surfaceContainerHighest = Color(0xFFD5E1E8),
        outline = Color(0xFF6E787F),
        outlineVariant = Color(0xFFBEC8CF)
    )

    AppAccentPalette.EURO_CLASICO -> lightColorScheme(
        primary = EuroClasicoPrimary,
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = EuroClasicoContainer,
        onPrimaryContainer = EuroClasicoOnContainer,
        secondary = EuroClasicoSecondary,
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = EuroClasicoSecondaryContainer,
        onSecondaryContainer = EuroClasicoOnSecondaryContainer,
        tertiary = EuroClasicoTertiary,
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = EuroClasicoTertiaryContainer,
        onTertiaryContainer = Color(0xFF340827),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFFCF7F9),
        onBackground = Color(0xFF1E171A),
        surface = Color(0xFFFCF7F9),
        onSurface = Color(0xFF1E171A),
        surfaceVariant = Color(0xFFEFE6EA),
        onSurfaceVariant = Color(0xFF4D4146),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF5EEF1),
        surfaceContainer = Color(0xFFEFE6EA),
        surfaceContainerHigh = Color(0xFFE7DDE2),
        surfaceContainerHighest = Color(0xFFDFD4DA),
        outline = Color(0xFF7E7075),
        outlineVariant = Color(0xFFD0C1C7)
    )
}

fun darkColorSchemeFor(palette: AppAccentPalette): ColorScheme = when (palette) {
    AppAccentPalette.CARIBE_TEAL -> darkColorScheme(
        primary = CaribeTealPrimaryDark,
        onPrimary = CaribeTealOnPrimaryDark,
        primaryContainer = CaribeTealContainerDark,
        onPrimaryContainer = CaribeTealOnContainerDark,
        secondary = CaribeSlateSecondaryDark,
        onSecondary = CaribeSlateOnSecondaryDark,
        secondaryContainer = CaribeSlateSecondaryContainerDark,
        onSecondaryContainer = CaribeSlateOnSecondaryContainerDark,
        tertiary = CaribeMintTertiaryDark,
        onTertiary = CaribeMintOnTertiaryDark,
        tertiaryContainer = CaribeMintTertiaryContainerDark,
        onTertiaryContainer = CaribeMintOnTertiaryContainerDark,
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = DeepMarineBackgroundDark,
        onBackground = SeafoamOnSurfaceDark,
        surface = DeepMarineBackgroundDark,
        onSurface = SeafoamOnSurfaceDark,
        surfaceVariant = DeepMarineSurfaceContainerDark,
        onSurfaceVariant = SeafoamOnSurfaceVariantDark,
        surfaceContainerLowest = Color(0xFF080F10),
        surfaceContainerLow = DeepMarineSurfaceContainerLowDark,
        surfaceContainer = DeepMarineSurfaceContainerDark,
        surfaceContainerHigh = DeepMarineSurfaceContainerHighDark,
        surfaceContainerHighest = Color(0xFF2E383A),
        outline = OutlineDark,
        outlineVariant = OutlineVariantDark
    )

    AppAccentPalette.VERDE_BILLETE -> darkColorScheme(
        primary = VerdeBilletePrimaryDark,
        onPrimary = VerdeBilleteOnPrimaryDark,
        primaryContainer = VerdeBilleteContainerDark,
        onPrimaryContainer = VerdeBilleteContainer,
        secondary = VerdeBilleteSecondaryDark,
        onSecondary = VerdeBilleteOnSecondaryDark,
        secondaryContainer = VerdeBilleteSecondaryContainerDark,
        onSecondaryContainer = VerdeBilleteSecondaryContainer,
        tertiary = CaribeTealPrimaryDark,
        onTertiary = CaribeTealOnPrimaryDark,
        tertiaryContainer = CaribeTealContainerDark,
        onTertiaryContainer = CaribeTealContainer,
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF0C1511),
        onBackground = Color(0xFFDCE5DF),
        surface = Color(0xFF0C1511),
        onSurface = Color(0xFFDCE5DF),
        surfaceVariant = Color(0xFF19241F),
        onSurfaceVariant = Color(0xFFBCCAC2),
        surfaceContainerLowest = Color(0xFF070F0B),
        surfaceContainerLow = Color(0xFF141E19),
        surfaceContainer = Color(0xFF19241F),
        surfaceContainerHigh = Color(0xFF232F29),
        surfaceContainerHighest = Color(0xFF2D3933),
        outline = Color(0xFF86948C),
        outlineVariant = Color(0xFF3C4A43)
    )

    AppAccentPalette.JADE_DIVISA -> darkColorScheme(
        primary = JadeDivisaPrimaryDark,
        onPrimary = JadeDivisaOnPrimaryDark,
        primaryContainer = JadeDivisaContainerDark,
        onPrimaryContainer = JadeDivisaContainer,
        secondary = JadeDivisaSecondaryDark,
        onSecondary = JadeDivisaOnSecondaryDark,
        secondaryContainer = JadeDivisaSecondaryContainerDark,
        onSecondaryContainer = JadeDivisaSecondaryContainer,
        tertiary = JadeDivisaTertiaryDark,
        onTertiary = JadeDivisaOnTertiaryDark,
        tertiaryContainer = JadeDivisaTertiaryContainerDark,
        onTertiaryContainer = JadeDivisaTertiaryContainer,
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF0C1514),
        onBackground = Color(0xFFDCE5E3),
        surface = Color(0xFF0C1514),
        onSurface = Color(0xFFDCE5E3),
        surfaceVariant = Color(0xFF192422),
        onSurfaceVariant = Color(0xFFBBC9C6),
        surfaceContainerLowest = Color(0xFF070F0E),
        surfaceContainerLow = Color(0xFF141E1D),
        surfaceContainer = Color(0xFF192422),
        surfaceContainerHigh = Color(0xFF232E2D),
        surfaceContainerHighest = Color(0xFF2D3937),
        outline = Color(0xFF859491),
        outlineVariant = Color(0xFF3C4A47)
    )

    AppAccentPalette.AZUL_BOVEDA -> darkColorScheme(
        primary = AzulBovedaPrimaryDark,
        onPrimary = AzulBovedaOnPrimaryDark,
        primaryContainer = AzulBovedaContainerDark,
        onPrimaryContainer = AzulBovedaContainer,
        secondary = AzulBovedaSecondaryDark,
        onSecondary = AzulBovedaOnSecondaryDark,
        secondaryContainer = AzulBovedaSecondaryContainerDark,
        onSecondaryContainer = AzulBovedaSecondaryContainer,
        tertiary = AzulBovedaTertiaryDark,
        onTertiary = AzulBovedaOnTertiaryDark,
        tertiaryContainer = AzulBovedaTertiaryContainerDark,
        onTertiaryContainer = AzulBovedaTertiaryContainer,
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF0D1419),
        onBackground = Color(0xFFDDE3E9),
        surface = Color(0xFF0D1419),
        onSurface = Color(0xFFDDE3E9),
        surfaceVariant = Color(0xFF192228),
        onSurfaceVariant = Color(0xFFBEC8CF),
        surfaceContainerLowest = Color(0xFF080E12),
        surfaceContainerLow = Color(0xFF141D22),
        surfaceContainer = Color(0xFF192228),
        surfaceContainerHigh = Color(0xFF232D33),
        surfaceContainerHighest = Color(0xFF2E383E),
        outline = Color(0xFF889299),
        outlineVariant = Color(0xFF3E484E)
    )

    AppAccentPalette.EURO_CLASICO -> darkColorScheme(
        primary = EuroClasicoPrimaryDark,
        onPrimary = EuroClasicoOnPrimaryDark,
        primaryContainer = EuroClasicoContainerDark,
        onPrimaryContainer = EuroClasicoContainer,
        secondary = EuroClasicoSecondaryDark,
        onSecondary = EuroClasicoOnSecondaryDark,
        secondaryContainer = EuroClasicoSecondaryContainerDark,
        onSecondaryContainer = EuroClasicoSecondaryContainer,
        tertiary = EuroClasicoTertiaryDark,
        onTertiary = EuroClasicoOnTertiaryDark,
        tertiaryContainer = EuroClasicoTertiaryContainerDark,
        onTertiaryContainer = EuroClasicoTertiaryContainer,
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF171113),
        onBackground = Color(0xFFECDFE4),
        surface = Color(0xFF171113),
        onSurface = Color(0xFFECDFE4),
        surfaceVariant = Color(0xFF251D20),
        onSurfaceVariant = Color(0xFFD0C1C7),
        surfaceContainerLowest = Color(0xFF110C0E),
        surfaceContainerLow = Color(0xFF20181B),
        surfaceContainer = Color(0xFF251D20),
        surfaceContainerHigh = Color(0xFF30262A),
        surfaceContainerHighest = Color(0xFF3B3035),
        outline = Color(0xFF998A90),
        outlineVariant = Color(0xFF4D4146)
    )
}

fun palettePreviewSwatches(palette: AppAccentPalette): Pair<Color, Color> = when (palette) {
    AppAccentPalette.CARIBE_TEAL -> CaribeTealPrimary to CaribeMintTertiary
    AppAccentPalette.VERDE_BILLETE -> VerdeBilletePrimary to CaribeTealPrimary
    AppAccentPalette.JADE_DIVISA -> JadeDivisaPrimary to JadeDivisaTertiary
    AppAccentPalette.AZUL_BOVEDA -> AzulBovedaPrimary to AzulBovedaTertiary
    AppAccentPalette.EURO_CLASICO -> EuroClasicoPrimary to EuroClasicoSecondary
}

fun accentPrimaryColorInt(palette: AppAccentPalette): Int = when (palette) {
    AppAccentPalette.CARIBE_TEAL -> 0xFF006B76.toInt()
    AppAccentPalette.VERDE_BILLETE -> 0xFF0E7254.toInt()
    AppAccentPalette.JADE_DIVISA -> 0xFF007A6E.toInt()
    AppAccentPalette.AZUL_BOVEDA -> 0xFF0D648A.toInt()
    AppAccentPalette.EURO_CLASICO -> 0xFFB93E3E.toInt()
}

@Immutable
data class TrendColors(
    val upContainer: Color,
    val onUpContainer: Color,
    val upAccent: Color,
    val downContainer: Color,
    val onDownContainer: Color,
    val downAccent: Color,
    val flatContainer: Color,
    val onFlatContainer: Color
)

val LightTrendColors = TrendColors(
    upContainer = Color(0xFFD3F5EA),
    onUpContainer = Color(0xFF004736),
    upAccent = Color(0xFF007B5F),
    downContainer = Color(0xFFFFDAD6),
    onDownContainer = Color(0xFF410002),
    downAccent = Color(0xFFBA1A1A),
    flatContainer = Color(0xFFE4ECEC),
    onFlatContainer = Color(0xFF3E494B)
)

val DarkTrendColors = TrendColors(
    upContainer = Color(0xFF0D4738),
    onUpContainer = Color(0xFFA7F3D0),
    upAccent = Color(0xFF5EEAD4),
    downContainer = Color(0xFF7B1F23),
    onDownContainer = Color(0xFFFFDAD6),
    downAccent = Color(0xFFFFB4AB),
    flatContainer = Color(0xFF283234),
    onFlatContainer = Color(0xFFBEC8CA)
)

val LocalTrendColors = staticCompositionLocalOf { LightTrendColors }

val UpdateBadgeRed = Color(0xFFE53935)

