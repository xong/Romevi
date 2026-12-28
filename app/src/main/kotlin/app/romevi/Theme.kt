package app.romevi

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF2F6B4F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE8DA),
    onPrimaryContainer = Color(0xFF0D2E1F),
    secondaryContainer = Color(0xFFCFE8DA),
    onSecondaryContainer = Color(0xFF0D2E1F),
    background = Color(0xFFFBFAF5),
    surface = Color(0xFFFBFAF5),
    surfaceContainerHighest = Color(0xFFEDEBE1),
    surfaceContainerHigh = Color(0xFFF3F1E8),
    surfaceContainer = Color(0xFFF3F1E8),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9FD3B8),
    onPrimary = Color(0xFF0D2E1F),
    primaryContainer = Color(0xFF2F6B4F),
    onPrimaryContainer = Color(0xFFDDF3E7),
    secondaryContainer = Color(0xFF2F6B4F),
    onSecondaryContainer = Color(0xFFDDF3E7),
    background = Color(0xFF141714),
    surface = Color(0xFF141714),
    surfaceContainerHighest = Color(0xFF2A2F2B),
    surfaceContainerHigh = Color(0xFF242925),
    surfaceContainer = Color(0xFF1E221F),
)

@Composable
fun RomeviTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
