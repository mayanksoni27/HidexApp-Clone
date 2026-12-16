package com.privacyvault.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightFallback = lightColorScheme(
    primary = Color(0xFF1E4FD8),
    secondary = Color(0xFF5B6478),
    tertiary = Color(0xFF00796B),
    primaryContainer = Color(0xFFDCE4FF),
    secondaryContainer = Color(0xFFE1E4F0),
    tertiaryContainer = Color(0xFFCDEDE8)
)

private val DarkFallback = darkColorScheme(
    primary = Color(0xFFB4C5FF),
    secondary = Color(0xFFC3C8DC),
    tertiary = Color(0xFF80CBC4),
    primaryContainer = Color(0xFF1B3A9E),
    secondaryContainer = Color(0xFF444A5C),
    tertiaryContainer = Color(0xFF00504A)
)

/** mode: 0 = follow system, 1 = light, 2 = dark. Uses Material You dynamic colors on Android 12+. */
@Composable
fun HidexTheme(mode: Int, content: @Composable () -> Unit) {
    val dark = when (mode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> DarkFallback
        else -> LightFallback
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = scheme.surface.toArgb()
            window.navigationBarColor = scheme.surface.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
}
