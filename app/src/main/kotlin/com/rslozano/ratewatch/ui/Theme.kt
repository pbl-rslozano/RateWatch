package com.rslozano.ratewatch.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.rslozano.ratewatch.R

val Bar = Color(0xFF0B1B33)
val MetaOnBar = Color(0xFF8EA3BD)
val RslBlue = Color(0xFF0755F5)
val RslViolet = Color(0xFF7524F4)

@OptIn(ExperimentalTextApi::class)
private fun grotesk(weight: Int) =
    Font(R.font.space_grotesk, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
val Grotesk = FontFamily(grotesk(500), grotesk(700))

/** Rates line up in columns because every digit has the same width. */
val Figures = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")

class MoveColors(val rise: Color, val fall: Color)
val LocalMoves = staticCompositionLocalOf { MoveColors(Color.Green, Color.Red) }

private val Light = lightColorScheme(
    primary = RslBlue, onPrimary = Color.White, primaryContainer = Color(0xFFDCE7FF), onPrimaryContainer = Color(0xFF062A78),
    secondaryContainer = Color(0xFFDCE7FF), onSecondaryContainer = Color(0xFF062A78),
    background = Color(0xFFF5F7FB), onBackground = Bar, surface = Color(0xFFF5F7FB), onSurface = Bar,
    surfaceContainerLow = Color.White, surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE9EEF6),
    onSurfaceVariant = Color(0xFF4F5E74), outline = Color(0xFF74839A), outlineVariant = Color(0xFFD5DDE9),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF8FB2FF), onPrimary = Color(0xFF04205E), primaryContainer = Color(0xFF17407F), onPrimaryContainer = Color(0xFFDCE7FF),
    secondaryContainer = Color(0xFF17407F), onSecondaryContainer = Color(0xFFDCE7FF),
    background = Color(0xFF081222), onBackground = Color(0xFFE6EDF7), surface = Color(0xFF081222), onSurface = Color(0xFFE6EDF7),
    surfaceContainerLow = Color(0xFF0F213D), surfaceContainer = Bar, surfaceContainerHigh = Color(0xFF14294A), surfaceContainerHighest = Color(0xFF1B3259),
    onSurfaceVariant = Color(0xFFA5B6CC), outline = Color(0xFF7488A3), outlineVariant = Color(0xFF24395C),
)

@Composable
fun isDark(theme: String) = when (theme) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }

@Composable
fun RateWatchTheme(theme: String, content: @Composable () -> Unit) {
    val dark = isDark(theme)
    val moves = if (dark) MoveColors(Color(0xFF5FD39A), Color(0xFFFF9A8F)) else MoveColors(Color(0xFF0B7A4B), Color(0xFFB9301F))
    CompositionLocalProvider(LocalMoves provides moves) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
    }
}
