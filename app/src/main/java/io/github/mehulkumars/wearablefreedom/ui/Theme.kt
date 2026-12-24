package io.github.mehulkumars.wearablefreedom.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF0B6B5C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3EDE6),
    onPrimaryContainer = Color(0xFF06362E),
    secondaryContainer = Color(0xFFE3E9EC),
    onSecondaryContainer = Color(0xFF26343A),
    tertiaryContainer = Color(0xFFFFE6B8),
    onTertiaryContainer = Color(0xFF4A3000),
    background = Color(0xFFF3F6F7),
    onBackground = Color(0xFF162024),
    surface = Color(0xFFF3F6F7),
    onSurface = Color(0xFF162024),
    onSurfaceVariant = Color(0xFF4E5C62),
    surfaceContainerLowest = Color.White,
    surfaceContainerHigh = Color.White,
    outline = Color(0xFF7B8A90),
    outlineVariant = Color(0xFFD5DDE0),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7FD6C3),
    onPrimary = Color(0xFF00382F),
    primaryContainer = Color(0xFF174F45),
    onPrimaryContainer = Color(0xFFD3EDE6),
    secondaryContainer = Color(0xFF2A373C),
    onSecondaryContainer = Color(0xFFDCE5E9),
    tertiaryContainer = Color(0xFF573C06),
    onTertiaryContainer = Color(0xFFFFE6B8),
    background = Color(0xFF10181B),
    onBackground = Color(0xFFE3EAED),
    surface = Color(0xFF10181B),
    onSurface = Color(0xFFE3EAED),
    onSurfaceVariant = Color(0xFFAFBDC3),
    surfaceContainerLowest = Color(0xFF1A2529),
    surfaceContainerHigh = Color(0xFF202D32),
    outline = Color(0xFF84949A),
    outlineVariant = Color(0xFF33434A),
)

@Composable
fun AppTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
