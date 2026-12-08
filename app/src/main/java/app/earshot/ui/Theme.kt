package app.earshot.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.earshot.data.Prefs

/** Google Sans on Pixels (falls back to the default font elsewhere). */
private val Brand = FontFamily(
    Font(DeviceFontFamilyName("google-sans"), FontWeight.Normal),
    Font(DeviceFontFamilyName("google-sans"), FontWeight.Medium),
    Font(DeviceFontFamilyName("google-sans"), FontWeight.SemiBold),
    Font(DeviceFontFamilyName("google-sans"), FontWeight.Bold),
)

private fun TextStyle.brand() = copy(fontFamily = Brand)

private val AppTypography = Typography().run {
    copy(
        displayLarge = displayLarge.brand(),
        displayMedium = displayMedium.brand(),
        displaySmall = displaySmall.brand(),
        headlineLarge = headlineLarge.brand(),
        headlineMedium = headlineMedium.brand(),
        headlineSmall = headlineSmall.brand(),
        titleLarge = titleLarge.brand(),
        titleMedium = titleMedium.brand(),
        titleSmall = titleSmall.brand(),
        labelLarge = labelLarge.brand(),
    )
}

/** Whether the app is currently dark, from the theme setting (or the system). */
@Composable
fun appInDarkTheme(): Boolean {
    val theme by Prefs.theme.collectAsStateWithLifecycle()
    return when (theme) {
        Prefs.THEME_LIGHT -> false
        Prefs.THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }
}

/**
 * Pure black backgrounds for OLED screens. The tonal containers stay (just darker), so
 * cards, the player and buttons keep their Material You colour.
 */
private fun ColorScheme.amoled(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = lerp(surfaceContainerLow, Color.Black, 0.6f),
    surfaceContainer = lerp(surfaceContainer, Color.Black, 0.45f),
    surfaceContainerHigh = lerp(surfaceContainerHigh, Color.Black, 0.35f),
    surfaceContainerHighest = lerp(surfaceContainerHighest, Color.Black, 0.25f),
    surfaceBright = lerp(surfaceBright, Color.Black, 0.3f),
)

@Composable
fun EarshotTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = appInDarkTheme()
    val amoled by Prefs.amoled.collectAsStateWithLifecycle()
    val scheme = when {
        !dark -> dynamicLightColorScheme(context)
        amoled -> dynamicDarkColorScheme(context).amoled()
        else -> dynamicDarkColorScheme(context)
    }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        typography = AppTypography,
        content = content,
    )
}
