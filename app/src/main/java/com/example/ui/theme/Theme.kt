package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = EmeraldOnPrimaryDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = EmeraldOnContainerDark,
    secondary = GoldSecondaryDark,
    onSecondary = GoldOnContainerLight,
    secondaryContainer = GoldContainerDark,
    onSecondaryContainer = GoldOnContainerDark,
    tertiary = SlateTealTertiaryDark,
    onTertiary = SlateTealOnContainerLight,
    tertiaryContainer = SlateTealContainerDark,
    onTertiaryContainer = SlateTealOnContainerDark,
    background = DarkForestBg,
    onBackground = DarkForestInk,
    surface = DarkForestSurface,
    onSurface = DarkForestInk,
    surfaceVariant = DarkForestSurfaceVariant,
    onSurfaceVariant = DarkForestMuted,
    outline = DarkForestOutline,
    error = CoralDangerDark,
    onError = Color(0xFF3E0E0E),
    errorContainer = CoralDangerContainerDark,
    onErrorContainer = Color(0xFFFFDAD6)
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = EmeraldOnContainerLight,
    secondary = GoldSecondary,
    onSecondary = Color.White,
    secondaryContainer = GoldContainerLight,
    onSecondaryContainer = GoldOnContainerLight,
    tertiary = SlateTealTertiary,
    onTertiary = Color.White,
    tertiaryContainer = SlateTealContainerLight,
    onTertiaryContainer = SlateTealOnContainerLight,
    background = WarmAlabasterBg,
    onBackground = CharcoalInk,
    surface = WarmSurface,
    onSurface = CharcoalInk,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = MutedSageInk,
    outline = SoftOutline,
    error = CoralDangerLight,
    onError = Color.White,
    errorContainer = CoralDangerContainerLight,
    onErrorContainer = Color(0xFF410002)
)

val SakuShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SakuBulanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SakuTypography,
        shapes = SakuShapes,
        content = content
    )
}
