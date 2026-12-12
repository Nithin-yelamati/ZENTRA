package com.nithinyelamati.zentra.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nithinyelamati.zentra.data.Accent
import com.nithinyelamati.zentra.data.ThemePref

val ZBlue = Color(0xFF2F6BFF)
val ZViolet = Color(0xFF7A5AF8)
val ZTeal = Color(0xFF0E9F9A)
val ZCoral = Color(0xFFF2685A)
val ZOk = Color(0xFF12A150)
val ZWarn = Color(0xFFC98A00)
val ZBad = Color(0xFFE5484D)

fun Accent.color(): Color = when (this) {
    Accent.BLUE -> ZBlue
    Accent.VIOLET -> ZViolet
    Accent.TEAL -> ZTeal
    Accent.CORAL -> ZCoral
}

private val Light = lightColorScheme(
    primary = ZBlue, onPrimary = Color.White, primaryContainer = Color(0xFFE8EFFF), onPrimaryContainer = Color(0xFF0B2A80),
    secondary = ZViolet, onSecondary = Color.White, secondaryContainer = Color(0xFFF0ECFF), onSecondaryContainer = Color(0xFF2A1A6E),
    tertiary = ZTeal, onTertiary = Color.White, tertiaryContainer = Color(0xFFE2F5F4), onTertiaryContainer = Color(0xFF053B39),
    error = ZBad, onError = Color.White,
    background = Color(0xFFF5F7FB), onBackground = Color(0xFF172033),
    surface = Color(0xFFF5F7FB), onSurface = Color(0xFF172033),
    surfaceVariant = Color(0xFFEEF1F7), onSurfaceVariant = Color(0xFF4A5568),
    outline = Color(0xFFC9D0DC), outlineVariant = Color(0xFFE1E6EF),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEEF1F7), surfaceContainerHighest = Color(0xFFE6EAF2),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF5B8BFF), onPrimary = Color.White, primaryContainer = Color(0xFF1A2747), onPrimaryContainer = Color(0xFFD6E1FF),
    secondary = Color(0xFF9A82FF), onSecondary = Color.White, secondaryContainer = Color(0xFF241F44), onSecondaryContainer = Color(0xFFE4DCFF),
    tertiary = Color(0xFF2CC2BC), onTertiary = Color(0xFF00201F), tertiaryContainer = Color(0xFF11302F), onTertiaryContainer = Color(0xFFC6F1EF),
    error = Color(0xFFFF6B6F), onError = Color.White,
    background = Color(0xFF0F1420), onBackground = Color(0xFFE8ECF4),
    surface = Color(0xFF0F1420), onSurface = Color(0xFFE8ECF4),
    surfaceVariant = Color(0xFF1C2436), onSurfaceVariant = Color(0xFFAAB3C5),
    outline = Color(0xFF3A465F), outlineVariant = Color(0xFF263046),
    surfaceContainerLowest = Color(0xFF121826), surfaceContainerLow = Color(0xFF161D2D), surfaceContainer = Color(0xFF161D2D),
    surfaceContainerHigh = Color(0xFF1C2436), surfaceContainerHighest = Color(0xFF232C40),
)

private val base = Typography()
private val ZTypography = Typography(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    bodyMedium = base.bodyMedium,
    bodySmall = base.bodySmall,
)

/** Big tabular numbers for stats. */
val StatNumber = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp, fontFeatureSettings = "tnum")

@Composable
fun ZentraTheme(pref: ThemePref, content: @Composable () -> Unit) {
    val dark = when (pref) {
        ThemePref.LIGHT -> false
        ThemePref.DARK -> true
        ThemePref.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        typography = ZTypography,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(14.dp),
            large = RoundedCornerShape(18.dp),
            extraLarge = RoundedCornerShape(24.dp),
        ),
        content = content,
    )
}
