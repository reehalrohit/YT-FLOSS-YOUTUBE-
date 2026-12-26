package io.github.ytfloss.ui.theme

import android.app.Activity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import io.github.ytfloss.data.model.ThemeOption

private fun darkPalette(
    background: Color,
    surface: Color,
    surfaceVariant: Color,
    surfaceHigh: Color,
    primary: Color,
    onPrimary: Color,
    outline: Color,
    onBackground: Color = Color(0xFFF5F5F5),
    onSurfaceVariant: Color = Color(0xFFA0A0A0),
): ColorScheme = darkColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = surfaceHigh,
    onPrimaryContainer = onBackground,
    secondary = primary.copy(alpha = 0.85f),
    onSecondary = onPrimary,
    secondaryContainer = surfaceHigh,
    onSecondaryContainer = onBackground,
    background = background,
    onBackground = onBackground,
    surface = surface,
    onSurface = onBackground,
    surfaceVariant = surfaceVariant,
    onSurfaceVariant = onSurfaceVariant,
    surfaceContainerLowest = background,
    surfaceContainerLow = surface,
    surfaceContainer = surfaceVariant,
    surfaceContainerHigh = surfaceHigh,
    surfaceContainerHighest = surfaceHigh.copy(alpha = 0.92f),
    outline = outline,
    outlineVariant = outline.copy(alpha = 0.55f),
    error = Color(0xFFFF5C5C),
    onError = Color.Black,
)

fun colorSchemeFor(option: ThemeOption): ColorScheme = when (option) {
    ThemeOption.OLED_BLACK -> darkPalette(
        background = Color(0xFF000000),
        surface = Color(0xFF0B0B0B),
        surfaceVariant = Color(0xFF181818),
        surfaceHigh = Color(0xFF282828),
        primary = Color(0xFFFFFFFF),
        onPrimary = Color(0xFF000000),
        outline = Color(0xFF2E2E2E),
    )

    ThemeOption.MIDNIGHT -> darkPalette(
        background = Color(0xFF0F1115),
        surface = Color(0xFF15181F),
        surfaceVariant = Color(0xFF1F242E),
        surfaceHigh = Color(0xFF2C3240),
        primary = Color(0xFFE8ECF4),
        onPrimary = Color(0xFF0F1115),
        outline = Color(0xFF343B4A),
    )

    ThemeOption.OCEAN_BLUE -> darkPalette(
        background = Color(0xFF061019),
        surface = Color(0xFF0B1926),
        surfaceVariant = Color(0xFF122638),
        surfaceHigh = Color(0xFF1C354C),
        primary = Color(0xFF4FC3F7),
        onPrimary = Color(0xFF031521),
        outline = Color(0xFF22415C),
    )

    ThemeOption.CRIMSON -> darkPalette(
        background = Color(0xFF090708),
        surface = Color(0xFF120C0E),
        surfaceVariant = Color(0xFF1E1417),
        surfaceHigh = Color(0xFF2F1F24),
        primary = Color(0xFFFF4D67),
        onPrimary = Color(0xFFFFFFFF),
        outline = Color(0xFF3D272D),
    )

    ThemeOption.FOREST -> darkPalette(
        background = Color(0xFF07100C),
        surface = Color(0xFF0D1A14),
        surfaceVariant = Color(0xFF15271F),
        surfaceHigh = Color(0xFF20392E),
        primary = Color(0xFF4ADE80),
        onPrimary = Color(0xFF052011),
        outline = Color(0xFF2A4A3C),
    )

    ThemeOption.SUNSET -> darkPalette(
        background = Color(0xFF100B08),
        surface = Color(0xFF18110C),
        surfaceVariant = Color(0xFF241A13),
        surfaceHigh = Color(0xFF35261B),
        primary = Color(0xFFFF9F43),
        onPrimary = Color(0xFF1E1105),
        outline = Color(0xFF453122),
    )

    ThemeOption.LIGHT -> lightColorScheme(
        primary = Color(0xFF111111),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFEAEAEA),
        onPrimaryContainer = Color(0xFF111111),
        secondary = Color(0xFF333333),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE6E6E6),
        onSecondaryContainer = Color(0xFF111111),
        background = Color(0xFFFAFAFA),
        onBackground = Color(0xFF111111),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF111111),
        surfaceVariant = Color(0xFFF0F0F0),
        onSurfaceVariant = Color(0xFF5F5F5F),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF6F6F6),
        surfaceContainer = Color(0xFFF0F0F0),
        surfaceContainerHigh = Color(0xFFE6E6E6),
        outline = Color(0xFFD6D6D6),
        error = Color(0xFFD32F2F),
        onError = Color.White,
    )
}

private val YtFlossTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = TextStyle(
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelSmall = TextStyle(
        fontSize = 10.5.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.Medium,
    ),
)

@Composable
fun YtFlossTheme(
    themeOption: ThemeOption = ThemeOption.OLED_BLACK,
    content: @Composable () -> Unit,
) {
    val colorScheme = colorSchemeFor(themeOption)
    val isLight = themeOption == ThemeOption.LIGHT
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = colorScheme.background.toArgb()
            window.navigationBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = isLight
                isAppearanceLightNavigationBars = isLight
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = YtFlossTypography,
        content = content,
    )
}
