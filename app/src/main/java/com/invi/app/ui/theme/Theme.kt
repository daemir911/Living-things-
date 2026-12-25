package com.invi.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.invi.app.data.local.ThemeMode

private val InviDarkScheme = darkColorScheme(
    primary = InviLavender,
    onPrimary = Color(0xFF140D2A),
    primaryContainer = InviVioletContainer,
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = InviBlue,
    onSecondary = Color(0xFF0B1C36),
    secondaryContainer = InviBlueContainer,
    onSecondaryContainer = Color(0xFFDBEAFE),
    tertiary = InviViolet,
    onTertiary = Color.White,
    background = InviCharcoal,
    onBackground = InviTextPrimary,
    surface = InviSurface,
    onSurface = InviTextPrimary,
    surfaceVariant = InviSurfaceElevated,
    onSurfaceVariant = InviTextSecondary,
    outline = InviSurfaceBorder,
    outlineVariant = Color(0xFF222536),
    error = InviRose,
    onError = Color(0xFF2D0A12),
    errorContainer = InviRoseContainer,
    onErrorContainer = Color(0xFFFFE4E6)
)

private val InviAmoledScheme = InviDarkScheme.copy(
    background = InviObsidian,
    surface = Color(0xFF0E0F16),
    surfaceVariant = Color(0xFF171926)
)

private val InviLightScheme = lightColorScheme(
    primary = InviViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF2E1065),
    secondary = Color(0xFF2563EB),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBEAFE),
    onSecondaryContainer = Color(0xFF1E3A8A),
    background = InviLightBg,
    onBackground = InviLightTextPrimary,
    surface = InviLightSurface,
    onSurface = InviLightTextPrimary,
    surfaceVariant = InviLightSurfaceElevated,
    onSurfaceVariant = InviLightTextSecondary,
    outline = InviLightBorder,
    error = Color(0xFFE11D48),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF881337)
)

val InviShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun InviTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        ThemeMode.DARK -> InviDarkScheme
        ThemeMode.AMOLED -> InviAmoledScheme
        ThemeMode.LIGHT -> InviLightScheme
    }
    val isDark = themeMode != ThemeMode.LIGHT

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = InviTypography,
        shapes = InviShapes,
        content = content
    )
}
