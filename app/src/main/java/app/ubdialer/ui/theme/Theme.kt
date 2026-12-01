package app.ubdialer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ubdialer.core.ThemeMode

object UbColors {
    val Black = Color(0xFF05070A)
    val Charcoal = Color(0xFF0D1117)
    val Surface2 = Color(0xFF151B23)
    val Outline = Color(0xFF2A3441)
    val Cyan = Color(0xFF35D0FF)
    val Blue = Color(0xFF4C8DFF)
    val Success = Color(0xFF2ECC71)
    val Danger = Color(0xFFE5484D)
    val Warning = Color(0xFFF5A524)
}

private val DarkScheme = darkColorScheme(
    primary = UbColors.Cyan,
    onPrimary = Color(0xFF00212E),
    primaryContainer = Color(0xFF0B3A52),
    onPrimaryContainer = Color(0xFFCDEFFF),
    secondary = UbColors.Blue,
    onSecondary = Color(0xFF00133A),
    secondaryContainer = Color(0xFF14264A),
    onSecondaryContainer = Color(0xFFD8E4FF),
    tertiary = UbColors.Warning,
    background = UbColors.Black,
    onBackground = Color(0xFFE8EEF5),
    surface = UbColors.Charcoal,
    onSurface = Color(0xFFE8EEF5),
    surfaceVariant = UbColors.Surface2,
    onSurfaceVariant = Color(0xFF9AA7B5),
    surfaceContainer = UbColors.Charcoal,
    surfaceContainerHigh = UbColors.Surface2,
    outline = UbColors.Outline,
    outlineVariant = Color(0xFF1C2430),
    error = Color(0xFFFF6B70),
    onError = Color(0xFF3A0004),
    errorContainer = Color(0xFF4A1519),
    onErrorContainer = Color(0xFFFFD9DA)
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF0A6FD8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E7FF),
    onPrimaryContainer = Color(0xFF00264D),
    secondary = Color(0xFF00839C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDF1FA),
    onSecondaryContainer = Color(0xFF00252C),
    tertiary = Color(0xFFB36B00),
    background = Color(0xFFF4F7FB),
    onBackground = Color(0xFF10161D),
    surface = Color.White,
    onSurface = Color(0xFF10161D),
    surfaceVariant = Color(0xFFE6ECF3),
    onSurfaceVariant = Color(0xFF4B5766),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEAF0F6),
    outline = Color(0xFFC3CDD8),
    outlineVariant = Color(0xFFDDE4EC),
    error = Color(0xFFC62828),
    errorContainer = Color(0xFFFFDAD8),
    onErrorContainer = Color(0xFF410004)
)

private val UbTypography = Typography().let { base ->
    base.copy(
        headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Medium),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp)
    )
}

val DialNumberStyle = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Light,
    fontSize = 34.sp,
    letterSpacing = 1.sp
)

private val UbShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp)
)

@Composable
fun UbTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        typography = UbTypography,
        shapes = UbShapes,
        content = content
    )
}
