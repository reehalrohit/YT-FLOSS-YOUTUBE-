package io.github.ytfloss.ui.theme

import android.app.Activity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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

private fun lightPalette(
    background: Color,
    surface: Color,
    surfaceVariant: Color,
    surfaceHigh: Color,
    primary: Color,
    onPrimary: Color,
    outline: Color,
    onBackground: Color = Color(0xFF111111),
    onSurfaceVariant: Color = Color(0xFF5F5F5F),
): ColorScheme = lightColorScheme(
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
    surfaceContainerLowest = surface,
    surfaceContainerLow = surface,
    surfaceContainer = surfaceVariant,
    surfaceContainerHigh = surfaceHigh,
    surfaceContainerHighest = surfaceHigh.copy(alpha = 0.92f),
    outline = outline,
    outlineVariant = outline.copy(alpha = 0.6f),
    error = Color(0xFFD32F2F),
    onError = Color.White,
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

    ThemeOption.OLED_CRIMSON -> darkPalette(
        background = Color(0xFF000000),
        surface = Color(0xFF0A0A0A),
        surfaceVariant = Color(0xFF161314),
        surfaceHigh = Color(0xFF261D1F),
        primary = Color(0xFFFF3B4E),
        onPrimary = Color(0xFFFFFFFF),
        outline = Color(0xFF332225),
    )

    ThemeOption.OLED_CYAN -> darkPalette(
        background = Color(0xFF000000),
        surface = Color(0xFF070C0E),
        surfaceVariant = Color(0xFF10191D),
        surfaceHigh = Color(0xFF1A2930),
        primary = Color(0xFF00E5FF),
        onPrimary = Color(0xFF001A1F),
        outline = Color(0xFF1F3840),
    )

    ThemeOption.OLED_GOLD -> darkPalette(
        background = Color(0xFF000000),
        surface = Color(0xFF0D0B06),
        surfaceVariant = Color(0xFF1A160D),
        surfaceHigh = Color(0xFF2B2415),
        primary = Color(0xFFFFD54F),
        onPrimary = Color(0xFF1E1600),
        outline = Color(0xFF3A301B),
    )

    ThemeOption.OLED_ROSE -> darkPalette(
        background = Color(0xFF000000),
        surface = Color(0xFF0E080B),
        surfaceVariant = Color(0xFF1C1116),
        surfaceHigh = Color(0xFF2E1B24),
        primary = Color(0xFFF48FB1),
        onPrimary = Color(0xFF260915),
        outline = Color(0xFF422734),
        onBackground = Color(0xFFFCEFF4),
        onSurfaceVariant = Color(0xFFC2A3B0),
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

    ThemeOption.AMETHYST -> darkPalette(
        background = Color(0xFF0B0712),
        surface = Color(0xFF130D1F),
        surfaceVariant = Color(0xFF1E1530),
        surfaceHigh = Color(0xFF2D2047),
        primary = Color(0xFFB388FF),
        onPrimary = Color(0xFF160830),
        outline = Color(0xFF3B2A5C),
    )

    ThemeOption.VELVET_PLUM -> darkPalette(
        background = Color(0xFF120A14),
        surface = Color(0xFF1A0F1E),
        surfaceVariant = Color(0xFF27172D),
        surfaceHigh = Color(0xFF382240),
        primary = Color(0xFFE091E8),
        onPrimary = Color(0xFF240829),
        outline = Color(0xFF4A2E54),
        onBackground = Color(0xFFF6ECF8),
        onSurfaceVariant = Color(0xFFBBA1C2),
    )

    ThemeOption.BERRY_DARK -> darkPalette(
        background = Color(0xFF13080E),
        surface = Color(0xFF1C0D16),
        surfaceVariant = Color(0xFF2A1421),
        surfaceHigh = Color(0xFF3D1E30),
        primary = Color(0xFFF06292),
        onPrimary = Color(0xFF2B0714),
        outline = Color(0xFF522940),
        onBackground = Color(0xFFFCEBF2),
        onSurfaceVariant = Color(0xFFC49CAE),
    )

    ThemeOption.MAUVE_NIGHT -> darkPalette(
        background = Color(0xFF171217),
        surface = Color(0xFF1F1920),
        surfaceVariant = Color(0xFF2B222C),
        surfaceHigh = Color(0xFF3A2E3C),
        primary = Color(0xFFD9A7C7),
        onPrimary = Color(0xFF231320),
        outline = Color(0xFF4D3E50),
        onBackground = Color(0xFFF5EEF4),
        onSurfaceVariant = Color(0xFFB8A3B5),
    )

    ThemeOption.DRACULA -> darkPalette(
        background = Color(0xFF1E1F29),
        surface = Color(0xFF242632),
        surfaceVariant = Color(0xFF282A36),
        surfaceHigh = Color(0xFF383A4D),
        primary = Color(0xFFFF79C6),
        onPrimary = Color(0xFF1E1F29),
        outline = Color(0xFF44475A),
        onBackground = Color(0xFFF8F8F2),
        onSurfaceVariant = Color(0xFFA6ACCD),
    )

    ThemeOption.CATPPUCCIN_MOCHA -> darkPalette(
        background = Color(0xFF11111B),
        surface = Color(0xFF181825),
        surfaceVariant = Color(0xFF1E1E2E),
        surfaceHigh = Color(0xFF313244),
        primary = Color(0xFFCBA6F7),
        onPrimary = Color(0xFF11111B),
        outline = Color(0xFF45475A),
        onBackground = Color(0xFFCDD6F4),
        onSurfaceVariant = Color(0xFFA6ADC8),
    )

    ThemeOption.NORD -> darkPalette(
        background = Color(0xFF242933),
        surface = Color(0xFF292E39),
        surfaceVariant = Color(0xFF2E3440),
        surfaceHigh = Color(0xFF3B4252),
        primary = Color(0xFF88C0D0),
        onPrimary = Color(0xFF1E222A),
        outline = Color(0xFF4C566A),
        onBackground = Color(0xFFECEFF4),
        onSurfaceVariant = Color(0xFFD8DEE9),
    )

    ThemeOption.GRUVBOX -> darkPalette(
        background = Color(0xFF1D2021),
        surface = Color(0xFF232627),
        surfaceVariant = Color(0xFF282828),
        surfaceHigh = Color(0xFF3C3836),
        primary = Color(0xFFFE8019),
        onPrimary = Color(0xFF1D2021),
        outline = Color(0xFF504945),
        onBackground = Color(0xFFEBDBB2),
        onSurfaceVariant = Color(0xFFBDAE93),
    )

    ThemeOption.TOKYO_NIGHT -> darkPalette(
        background = Color(0xFF16161E),
        surface = Color(0xFF1A1B26),
        surfaceVariant = Color(0xFF24283B),
        surfaceHigh = Color(0xFF2F354F),
        primary = Color(0xFF7AA2F7),
        onPrimary = Color(0xFF12131A),
        outline = Color(0xFF414868),
        onBackground = Color(0xFFC0CAF5),
        onSurfaceVariant = Color(0xFF9AA5CE),
    )

    ThemeOption.ROSE_PINE -> darkPalette(
        background = Color(0xFF191724),
        surface = Color(0xFF1F1D2E),
        surfaceVariant = Color(0xFF26233A),
        surfaceHigh = Color(0xFF312E48),
        primary = Color(0xFFEBBCBA),
        onPrimary = Color(0xFF191724),
        outline = Color(0xFF403D52),
        onBackground = Color(0xFFE0DEF4),
        onSurfaceVariant = Color(0xFF908CAA),
    )

    ThemeOption.MONOCHROME_INK -> darkPalette(
        background = Color(0xFF121212),
        surface = Color(0xFF191919),
        surfaceVariant = Color(0xFF222222),
        surfaceHigh = Color(0xFF303030),
        primary = Color(0xFFCFCFCF),
        onPrimary = Color(0xFF121212),
        outline = Color(0xFF3A3A3A),
        onBackground = Color(0xFFEDEDED),
        onSurfaceVariant = Color(0xFF9E9E9E),
    )

    ThemeOption.LIGHT -> lightPalette(
        background = Color(0xFFFAFAFA),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFF0F0F0),
        surfaceHigh = Color(0xFFE6E6E6),
        primary = Color(0xFF111111),
        onPrimary = Color(0xFFFFFFFF),
        outline = Color(0xFFD6D6D6),
    )

    ThemeOption.SEPIA_PAPER -> lightPalette(
        background = Color(0xFFF4ECD8),
        surface = Color(0xFFFAF4E6),
        surfaceVariant = Color(0xFFEAE0C8),
        surfaceHigh = Color(0xFFDFD2B5),
        primary = Color(0xFF7A4E2D),
        onPrimary = Color(0xFFFFFAF0),
        outline = Color(0xFFC9BA9B),
        onBackground = Color(0xFF2E2218),
        onSurfaceVariant = Color(0xFF6B5949),
    )

    ThemeOption.SKY_LIGHT -> lightPalette(
        background = Color(0xFFF3F7FC),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFE4ECF7),
        surfaceHigh = Color(0xFFD5E2F2),
        primary = Color(0xFF0B66C3),
        onPrimary = Color(0xFFFFFFFF),
        outline = Color(0xFFBDD0E8),
        onBackground = Color(0xFF0E1B2A),
        onSurfaceVariant = Color(0xFF4F647B),
    )

    ThemeOption.SAKURA_LIGHT -> lightPalette(
        background = Color(0xFFFFF5F7),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFFCE4EC),
        surfaceHigh = Color(0xFFF8CDD9),
        primary = Color(0xFFC2185B),
        onPrimary = Color(0xFFFFFFFF),
        outline = Color(0xFFEAB7C8),
        onBackground = Color(0xFF2B111C),
        onSurfaceVariant = Color(0xFF7B4A5D),
    )

    ThemeOption.LAVENDER_LIGHT -> lightPalette(
        background = Color(0xFFF8F4FF),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFEDE4FF),
        surfaceHigh = Color(0xFFE0D2FA),
        primary = Color(0xFF7E57C2),
        onPrimary = Color(0xFFFFFFFF),
        outline = Color(0xFFCBB8EE),
        onBackground = Color(0xFF231738),
        onSurfaceVariant = Color(0xFF645082),
    )

    ThemeOption.PEACH_LIGHT -> lightPalette(
        background = Color(0xFFFFF6F0),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFFFE7D9),
        surfaceHigh = Color(0xFFFAD4BE),
        primary = Color(0xFFD85C43),
        onPrimary = Color(0xFFFFFFFF),
        outline = Color(0xFFEDC2A8),
        onBackground = Color(0xFF2E1811),
        onSurfaceVariant = Color(0xFF7A5344),
    )

    ThemeOption.ROSE_GOLD_LIGHT -> lightPalette(
        background = Color(0xFFFDF5F3),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFF5E3DF),
        surfaceHigh = Color(0xFFECD0CA),
        primary = Color(0xFFB76E79),
        onPrimary = Color(0xFFFFFFFF),
        outline = Color(0xFFDFB9B3),
        onBackground = Color(0xFF2D191B),
        onSurfaceVariant = Color(0xFF785458),
    )

    ThemeOption.MINT_BLOSSOM_LIGHT -> lightPalette(
        background = Color(0xFFF3FAF6),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFE0F1E8),
        surfaceHigh = Color(0xFFCCE7D9),
        primary = Color(0xFF2F8068),
        onPrimary = Color(0xFFFFFFFF),
        outline = Color(0xFFAAD3BF),
        onBackground = Color(0xFF10261F),
        onSurfaceVariant = Color(0xFF47695E),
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
    val isLight = themeOption.isLight
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = isLight
                isAppearanceLightNavigationBars = isLight
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = YtFlossTypography,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides colorScheme.onBackground,
            content = content,
        )
    }
}
