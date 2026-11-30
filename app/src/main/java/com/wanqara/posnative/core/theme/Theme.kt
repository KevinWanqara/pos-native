package com.wanqara.posnative.core.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Always the light Wanqara scheme, whatever the device theme is: no dynamic
 * color and no dark scheme, like the web (BLUE_THEME). Force-dark is also
 * turned off in themes.xml so Android 16's "dark theme for all apps" option
 * does not invert the screens.
 */
private val WqColorScheme = lightColorScheme(
    primary = WqColors.Primary,
    onPrimary = WqColors.White,
    primaryContainer = WqColors.PrimaryLighten5,
    onPrimaryContainer = WqColors.Primary,
    secondary = WqColors.Secondary,
    onSecondary = WqColors.White,
    error = WqColors.ErrorStrong,
    background = WqColors.Background,
    onBackground = WqColors.TextPrimary,
    surface = WqColors.ContainerBg,
    onSurface = WqColors.TextPrimary,
    surfaceVariant = WqColors.Grey100,
    onSurfaceVariant = WqColors.TextSecondary,
    outline = WqColors.InputBorder,
    outlineVariant = WqColors.BorderColor,
)

/**
 * The web uses Inter (scss/_variables.scss). The prototype uses the system
 * sans-serif to avoid shipping/downloading a font; drop Inter TTFs into
 * res/font and point [WqFont] at them to match pixel for pixel.
 */
val WqFont: FontFamily = FontFamily.SansSerif

/**
 * No color in the text styles: a color here overrides the content color that
 * buttons set, which is what made "Iniciar Sesión" / "Terminar Venta" render
 * black on primary blue. Text color comes from LocalContentColor instead.
 */
private fun style(size: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = WqFont, fontSize = size.sp, fontWeight = weight)

private val WqTypography = Typography(
    headlineSmall = style(22, FontWeight.Bold),
    titleLarge = style(20, FontWeight.Bold),
    titleMedium = style(16, FontWeight.SemiBold),
    titleSmall = style(14, FontWeight.SemiBold),
    bodyLarge = style(15),
    bodyMedium = style(14),
    bodySmall = style(12),
    labelLarge = style(14, FontWeight.Medium),
    labelMedium = style(12, FontWeight.Medium),
    labelSmall = style(11, FontWeight.Medium),
)

/** Vuetify `rounded="md"` = 4px; cards use 6-8px in the POS. */
private val WqShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
)

@Composable
fun WanqaraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WqColorScheme,
        typography = WqTypography,
        shapes = WqShapes,
    ) {
        // Default text/icon color for everything outside a Button/Surface.
        CompositionLocalProvider(LocalContentColor provides WqColors.TextPrimary, content = content)
    }
}
