package app.burrow.android

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

private val manrope =
    FontFamily(
        Font(R.font.manrope),
        Font(R.font.manrope, FontWeight.Medium),
        Font(R.font.manrope, FontWeight.SemiBold),
        Font(R.font.manrope, FontWeight.Bold),
    )
private val lora = FontFamily(Font(R.font.lora), Font(R.font.lora, FontWeight.Medium))
private val base = Typography()
private val type =
    Typography(
        displayLarge = base.displayLarge.copy(fontFamily = lora),
        displayMedium = base.displayMedium.copy(fontFamily = lora),
        displaySmall = base.displaySmall.copy(fontFamily = lora),
        headlineLarge = base.headlineLarge.copy(fontFamily = lora),
        headlineMedium = base.headlineMedium.copy(fontFamily = lora),
        headlineSmall = base.headlineSmall.copy(fontFamily = lora),
        titleLarge = base.titleLarge.copy(fontFamily = manrope),
        titleMedium = base.titleMedium.copy(fontFamily = manrope),
        titleSmall = base.titleSmall.copy(fontFamily = manrope),
        bodyLarge = base.bodyLarge.copy(fontFamily = manrope),
        bodyMedium = base.bodyMedium.copy(fontFamily = manrope),
        bodySmall = base.bodySmall.copy(fontFamily = manrope),
        labelLarge = base.labelLarge.copy(fontFamily = manrope),
        labelMedium = base.labelMedium.copy(fontFamily = manrope),
        labelSmall = base.labelSmall.copy(fontFamily = manrope),
    )
// Palette and portrait-led catalogue hierarchy adapted from the user supplied Burrow starter.
private val paper =
    lightColorScheme(
        primary = Color(0xFF9C6938),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF9C6938),
        background = Color(0xFFF7F4EE),
        onBackground = Color(0xFF161513),
        surface = Color(0xFFF7F4EE),
        onSurface = Color(0xFF161513),
        surfaceVariant = Color(0xFFEFECE5),
        onSurfaceVariant = Color(0xFF66625B),
        outline = Color(0xFF8E887D),
        outlineVariant = Color(0xFFD4CEC3),
        surfaceContainer = Color(0xFFEFECE5),
        surfaceContainerHigh = Color(0xFFE5E0D6),
        secondaryContainer = Color(0xFFE5E0D6),
        onSecondaryContainer = Color(0xFF161513),
    )
private val ink =
    darkColorScheme(
        primary = Color(0xFFD4A373),
        onPrimary = Color(0xFF161513),
        secondary = Color(0xFFD4A373),
        background = Color(0xFF0A0A0C),
        onBackground = Color(0xFFF3EFEA),
        surface = Color(0xFF0A0A0C),
        onSurface = Color(0xFFF3EFEA),
        surfaceVariant = Color(0xFF121216),
        onSurfaceVariant = Color(0xFF9A9790),
        outline = Color(0xFF6F6D71),
        outlineVariant = Color(0xFF2B2B33),
        surfaceContainer = Color(0xFF121216),
        surfaceContainerHigh = Color(0xFF1B1B21),
        secondaryContainer = Color(0xFF1B1B21),
        onSecondaryContainer = Color(0xFFF3EFEA),
    )

@Composable
fun BurrowTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark =
        when (mode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
        }
    MaterialTheme(colorScheme = if (dark) ink else paper, typography = type, content = content)
}
