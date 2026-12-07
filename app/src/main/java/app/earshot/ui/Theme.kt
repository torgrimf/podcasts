package app.earshot.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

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

@Composable
fun EarshotTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        typography = AppTypography,
        content = content,
    )
}
