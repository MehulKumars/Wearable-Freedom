package io.github.mehulkumars.wearablefreedom.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mehulkumars.wearablefreedom.R
import io.github.mehulkumars.wearablefreedom.rules.Shade

/*
 * Colour means one thing here. Every device has its own, like the wires on a switchboard; blue is
 * the app doing something; everything else is ink on paper.
 */

private val Light = lightColorScheme(
    primary = Color(0xFF2B46F0),
    onPrimary = Color(0xFFFBFCFF),
    primaryContainer = Color(0xFFDCE2FF),
    onPrimaryContainer = Color(0xFF1A2145),
    secondary = Color(0xFF2B46F0),
    onSecondary = Color(0xFFFBFCFF),
    secondaryContainer = Color(0xFFDCE2FF),
    onSecondaryContainer = Color(0xFF1A2145),
    tertiary = Color(0xFF2B46F0),
    tertiaryContainer = Color(0xFFDCE2FF),
    onTertiaryContainer = Color(0xFF1A2145),
    background = Color(0xFFE9EDF5),
    onBackground = Color(0xFF1A2145),
    surface = Color(0xFFE9EDF5),
    onSurface = Color(0xFF1A2145),
    surfaceVariant = Color(0xFFDDE3F0),
    onSurfaceVariant = Color(0xFF555E80),
    surfaceContainerLowest = Color(0xFFFBFCFF),
    surfaceContainerLow = Color(0xFFFBFCFF),
    surfaceContainer = Color(0xFFFBFCFF),
    surfaceContainerHigh = Color(0xFFFBFCFF),
    surfaceContainerHighest = Color(0xFFDDE3F0),
    outline = Color(0xFF7C85A6),
    outlineVariant = Color(0xFFCDD4E6),
    inverseSurface = Color(0xFF1A2145),
    inverseOnSurface = Color(0xFFEDF0FF),
    inversePrimary = Color(0xFF8E9DFF),
    error = Color(0xFFBF2B24),
    onError = Color(0xFFFBFCFF),
    errorContainer = Color(0xFFFFE1DE),
    onErrorContainer = Color(0xFF5C100C),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8E9DFF),
    onPrimary = Color(0xFF0F1533),
    primaryContainer = Color(0xFF2A3470),
    onPrimaryContainer = Color(0xFFEDF0FF),
    secondary = Color(0xFF8E9DFF),
    onSecondary = Color(0xFF0F1533),
    secondaryContainer = Color(0xFF2A3470),
    onSecondaryContainer = Color(0xFFEDF0FF),
    tertiary = Color(0xFF8E9DFF),
    tertiaryContainer = Color(0xFF2A3470),
    onTertiaryContainer = Color(0xFFEDF0FF),
    background = Color(0xFF0F1533),
    onBackground = Color(0xFFEDF0FF),
    surface = Color(0xFF0F1533),
    onSurface = Color(0xFFEDF0FF),
    surfaceVariant = Color(0xFF27305E),
    onSurfaceVariant = Color(0xFFA9B2D4),
    surfaceContainerLowest = Color(0xFF1A2248),
    surfaceContainerLow = Color(0xFF1A2248),
    surfaceContainer = Color(0xFF1A2248),
    surfaceContainerHigh = Color(0xFF1A2248),
    surfaceContainerHighest = Color(0xFF2B3565),
    outline = Color(0xFF7681B3),
    outlineVariant = Color(0xFF333D6B),
    inverseSurface = Color(0xFFEDF0FF),
    inverseOnSurface = Color(0xFF1A2145),
    inversePrimary = Color(0xFF2B46F0),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF3B0805),
    errorContainer = Color(0xFF53201F),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val LightWires = listOf(0xFFE8453C, 0xFF00917C, 0xFFC97A00, 0xFF7A4FE0, 0xFFD4357F, 0xFF3E8E2F, 0xFF0E84B8, 0xFF8A6248).map(::Color)
private val DarkWires = listOf(0xFFFF7A70, 0xFF3FD1B8, 0xFFFFB84D, 0xFFB79BFF, 0xFFFF85B8, 0xFF8FD67C, 0xFF6CC7F2, 0xFFD3AE92).map(::Color)

/**
 * @property wires the colours of devices
 * @property onWire what is drawn on top of them
 * @property sheet the surface that things you can change sit on
 */
@Immutable
data class Board(val wires: List<Color>, val onWire: Color, val sheet: Color)

val LocalBoard = staticCompositionLocalOf { Board(LightWires, Color.White, Color.White) }

/** Anek is an Indian family with the same design in ten scripts, so translations will match. */
private val Anek = FontFamily(
    Font(R.font.anek_regular, FontWeight.Normal),
    Font(R.font.anek_semibold, FontWeight.SemiBold),
    Font(R.font.anek_bold, FontWeight.Bold),
)

private fun type(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, spacing: Double = 0.0) = TextStyle(
    fontFamily = Anek,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = spacing.sp,
    // Headlines break into lines of even length, and text does not leave a word alone.
    lineBreak = if (weight == FontWeight.Bold) LineBreak.Heading else LineBreak.Paragraph,
)

private val Type = Typography(
    displayLarge = type(56, 60, FontWeight.Bold, -1.0),
    displayMedium = type(46, 48, FontWeight.Bold, -1.0),
    displaySmall = type(38, 40, FontWeight.Bold, -0.8),
    headlineLarge = type(32, 35, FontWeight.Bold, -0.5),
    headlineMedium = type(30, 33, FontWeight.Bold, -0.4),
    headlineSmall = type(24, 28, FontWeight.Bold, -0.2),
    titleLarge = type(21, 26, FontWeight.SemiBold),
    titleMedium = type(19, 24, FontWeight.SemiBold),
    titleSmall = type(17, 22, FontWeight.SemiBold),
    bodyLarge = type(17, 23),
    bodyMedium = type(16, 21),
    bodySmall = type(15, 19),
    labelLarge = type(17, 21, FontWeight.SemiBold),
    labelMedium = type(14, 18, FontWeight.SemiBold),
    labelSmall = type(13, 17, FontWeight.SemiBold),
)

/** Parts plug into the line on their left, so that side is nearly square. */
val SocketShape = RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 22.dp, bottomEnd = 22.dp)
val SheetShape = RoundedCornerShape(22.dp)

@Composable
fun AppTheme(shade: Shade = Shade.SYSTEM, phoneColours: Boolean = false, content: @Composable () -> Unit) {
    val dark = when (shade) {
        Shade.SYSTEM -> isSystemInDarkTheme()
        Shade.LIGHT -> false
        Shade.DARK -> true
    }
    val colours: ColorScheme = when {
        phoneColours && dark -> dynamicDarkColorScheme(LocalContext.current)
        phoneColours -> dynamicLightColorScheme(LocalContext.current)
        dark -> Dark
        else -> Light
    }
    val board = Board(
        wires = if (dark) DarkWires else LightWires,
        onWire = if (dark) Dark.background else Light.onPrimary,
        sheet = if (dark) colours.surfaceContainerHigh else colours.surfaceContainerLowest,
    )
    CompositionLocalProvider(LocalBoard provides board) {
        MaterialTheme(colorScheme = colours, typography = Type, content = content)
    }
}
