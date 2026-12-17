package com.vst.walls.ui.theme

import androidx.annotation.FontRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.vst.walls.R

// "Midnight gallery": the artwork is the only colour on screen, amber marks actions.
val Ink = Color(0xFF0E1014)
val Surface = Color(0xFF12141A)
val SurfaceHigh = Color(0xFF1D2027)
val Line = Color(0xFF3A404A)
val Paper = Color(0xFFEEEBE4)
val Muted = Color(0xFFA7ABB3)
val Amber = Color(0xFFF2B84B)
val OnAmber = Color(0xFF1A1406)

private val Colors = darkColorScheme(
    primary = Amber,
    onPrimary = OnAmber,
    secondary = Amber,
    onSecondary = OnAmber,
    background = Ink,
    onBackground = Paper,
    surface = Surface,
    onSurface = Paper,
    surfaceVariant = SurfaceHigh,
    onSurfaceVariant = Muted,
    surfaceContainer = Surface,
    surfaceContainerLow = Surface,
    surfaceContainerHigh = SurfaceHigh,
    secondaryContainer = Amber,
    onSecondaryContainer = OnAmber,
    outline = Line,
    outlineVariant = Line,
    // The short messages at the bottom, and their Undo.
    inverseSurface = Paper,
    inverseOnSurface = Ink,
    inversePrimary = Color(0xFF7A5200),
)

// Both are variable fonts: one file each, with the weight set per use (works from Android 8, our minimum).
@OptIn(ExperimentalTextApi::class)
private fun variableFont(@FontRes file: Int) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
        Font(file, weight = it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

/** Titles and headings. */
val SpaceGrotesk = variableFont(R.font.space_grotesk)

/** All other text. The default for every Text, through the typography below. */
val Inter = variableFont(R.font.inter)

private val AppTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = SpaceGrotesk),
        displayMedium = displayMedium.copy(fontFamily = SpaceGrotesk),
        displaySmall = displaySmall.copy(fontFamily = SpaceGrotesk),
        headlineLarge = headlineLarge.copy(fontFamily = SpaceGrotesk),
        headlineMedium = headlineMedium.copy(fontFamily = SpaceGrotesk),
        headlineSmall = headlineSmall.copy(fontFamily = SpaceGrotesk),
        titleLarge = titleLarge.copy(fontFamily = SpaceGrotesk),
        titleMedium = titleMedium.copy(fontFamily = Inter),
        titleSmall = titleSmall.copy(fontFamily = Inter),
        bodyLarge = bodyLarge.copy(fontFamily = Inter), // MaterialTheme makes this the LocalTextStyle
        bodyMedium = bodyMedium.copy(fontFamily = Inter),
        bodySmall = bodySmall.copy(fontFamily = Inter),
        labelLarge = labelLarge.copy(fontFamily = Inter),
        labelMedium = labelMedium.copy(fontFamily = Inter),
        labelSmall = labelSmall.copy(fontFamily = Inter),
    )
}

@Composable
fun VstWallsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = AppTypography, content = content)
}
