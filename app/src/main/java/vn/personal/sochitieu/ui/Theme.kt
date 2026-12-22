package vn.personal.sochitieu.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Màu biểu đồ và trạng thái; bộ sáng và tối được chọn riêng. */
data class ChartColors(val income: Color, val expense: Color, val warning: Color, val critical: Color, val track: Color)

private val LightChart = ChartColors(Color(0xFF257DE0), Color(0xFFF47230), Color(0xFFFBB315), Color(0xFFDC3C3D), Color(0xFFE6E8EB))
private val DarkChart = ChartColors(Color(0xFF338CED), Color(0xFFE76624), Color(0xFFFBB315), Color(0xFFDC3C3D), Color(0xFF34373B))
val LocalChart = staticCompositionLocalOf { LightChart }

private val Light = lightColorScheme(
    primary = Color(0xFF1757AC), secondaryContainer = Color(0xFFDCE8F8), onSecondaryContainer = Color(0xFF0E3D7E),
    background = Color.White, surface = Color.White, surfaceContainer = Color(0xFFF4F6F8),
    surfaceContainerHigh = Color(0xFFF4F6F8), surfaceContainerHighest = Color(0xFFEDF0F3), surfaceVariant = Color(0xFFEDF0F3),
    primaryContainer = Color(0xFFDCE8F8), onPrimaryContainer = Color(0xFF0E3D7E),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF84B9F3), onPrimary = Color(0xFF0A2A56), secondaryContainer = Color(0xFF1B3A63), onSecondaryContainer = Color(0xFFCCE3FD),
    background = Color(0xFF191919), surface = Color(0xFF191919), surfaceContainer = Color(0xFF222427),
    surfaceContainerHigh = Color(0xFF2A2D31), surfaceContainerHighest = Color(0xFF303438), surfaceVariant = Color(0xFF303438),
    primaryContainer = Color(0xFF1B3A63), onPrimaryContainer = Color(0xFFCCE3FD),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalChart provides if (dark) DarkChart else LightChart) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
    }
}
