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

private fun blend(a: Color, b: Color, ratio: Float): Color {
    val t = ratio.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * t,
        green = a.green + (b.green - a.green) * t,
        blue = a.blue + (b.blue - a.blue) * t,
        alpha = 1f,
    )
}

private fun darkPalette(
    background: Color,
    surface: Color,
    surfaceVariant: Color,
    surfaceHigh: Color,
    primary: Color,
    onPrimary: Color,
    outline: Color,
    secondary: Color? = null,
    tertiary: Color? = null,
    primaryContainer: Color? = null,
    onPrimaryContainer: Color? = null,
    onBackground: Color = Color(0xFFF3F4F6),
    onSurfaceVariant: Color = Color(0xFFA6AAB3),
): ColorScheme {
    val resolvedSecondary = secondary ?: blend(primary, onBackground, 0.22f)
    val resolvedTertiary = tertiary ?: blend(primary, Color(0xFF90CAF9), 0.35f)
    val resolvedPrimaryContainer = primaryContainer ?: blend(surfaceHigh, primary, 0.26f)
    val resolvedOnPrimaryContainer = onPrimaryContainer ?: blend(primary, Color.White, 0.68f)
    val resolvedSecondaryContainer = blend(surfaceHigh, resolvedSecondary, 0.20f)
    val resolvedTertiaryContainer = blend(surfaceHigh, resolvedTertiary, 0.22f)
    val resolvedSurfaceHighest = blend(surfaceHigh, onBackground, 0.08f)
    val resolvedOutlineVariant = blend(surfaceVariant, outline, 0.55f)
    val error = Color(0xFFFF6B6B)
    val errorContainer = Color(0xFF4A181B)
    val onErrorContainer = Color(0xFFFFDAD6)
    return darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = resolvedPrimaryContainer,
        onPrimaryContainer = resolvedOnPrimaryContainer,
        secondary = resolvedSecondary,
        onSecondary = onPrimary,
        secondaryContainer = resolvedSecondaryContainer,
        onSecondaryContainer = onBackground,
        tertiary = resolvedTertiary,
        onTertiary = Color(0xFF0A0A0A),
        tertiaryContainer = resolvedTertiaryContainer,
        onTertiaryContainer = onBackground,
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
        surfaceContainerHighest = resolvedSurfaceHighest,
        inverseSurface = onBackground,
        inverseOnSurface = background,
        inversePrimary = blend(primary, Color.Black, 0.28f),
        outline = outline,
        outlineVariant = resolvedOutlineVariant,
        error = error,
        onError = Color(0xFF2B0004),
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
    )
}

private fun lightPalette(
    background: Color,
    surface: Color,
    surfaceVariant: Color,
    surfaceHigh: Color,
    primary: Color,
    onPrimary: Color,
    outline: Color,
    secondary: Color? = null,
    tertiary: Color? = null,
    primaryContainer: Color? = null,
    onPrimaryContainer: Color? = null,
    onBackground: Color = Color(0xFF141518),
    onSurfaceVariant: Color = Color(0xFF565B64),
): ColorScheme {
    val resolvedSecondary = secondary ?: blend(primary, onBackground, 0.25f)
    val resolvedTertiary = tertiary ?: blend(primary, Color(0xFF00796B), 0.35f)
    val resolvedPrimaryContainer = primaryContainer ?: blend(surface, primary, 0.14f)
    val resolvedOnPrimaryContainer = onPrimaryContainer ?: blend(primary, Color.Black, 0.35f)
    val resolvedSecondaryContainer = blend(surfaceVariant, resolvedSecondary, 0.12f)
    val resolvedTertiaryContainer = blend(surfaceVariant, resolvedTertiary, 0.14f)
    val resolvedSurfaceHighest = blend(surfaceHigh, onBackground, 0.05f)
    val resolvedOutlineVariant = blend(surfaceVariant, outline, 0.55f)
    val error = Color(0xFFBA1A1A)
    val errorContainer = Color(0xFFFFDAD6)
    val onErrorContainer = Color(0xFF410002)
    return lightColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = resolvedPrimaryContainer,
        onPrimaryContainer = resolvedOnPrimaryContainer,
        secondary = resolvedSecondary,
        onSecondary = onPrimary,
        secondaryContainer = resolvedSecondaryContainer,
        onSecondaryContainer = onBackground,
        tertiary = resolvedTertiary,
        onTertiary = Color.White,
        tertiaryContainer = resolvedTertiaryContainer,
        onTertiaryContainer = onBackground,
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
        surfaceContainerHighest = resolvedSurfaceHighest,
        inverseSurface = onBackground,
        inverseOnSurface = surface,
        inversePrimary = blend(primary, Color.White, 0.45f),
        outline = outline,
        outlineVariant = resolvedOutlineVariant,
        error = error,
        onError = Color.White,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
    )
}

fun colorSchemeFor(option: ThemeOption): ColorScheme = when (option) {
    // ── AMOLED (7) ──────────────────────────────────────────────
    ThemeOption.OLED_BLACK -> darkPalette(
        background = Color(0xFF000000),
        surface = Color(0xFF0A0A0A),
        surfaceVariant = Color(0xFF171717),
        surfaceHigh = Color(0xFF262626),
        primary = Color(0xFFFFFFFF),
        onPrimary = Color(0xFF000000),
        secondary = Color(0xFFD0D4DC),
        tertiary = Color(0xFF64B5F6),
        primaryContainer = Color(0xFF2E2E2E),
        onPrimaryContainer = Color(0xFFFFFFFF),
        outline = Color(0xFF333333),
    )

    ThemeOption.OLED_CRIMSON -> darkPalette(
        background = Color(0xFF000000),
        surface = Color(0xFF0A0808),
        surfaceVariant = Color(0xFF171213),
        surfaceHigh = Color(0xFF261C1E),
        primary = Color(0xFFFF3B4E),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFFFF8A95),
        tertiary = Color(0xFFFFB74D),
        outline = Color(0xFF382428),
    )

    ThemeOption.OLED_CYAN -> darkPalette(
        background = Color(0xFF000000),
        surface = Color(0xFF060B0D),
        surfaceVariant = Color(0xFF0F191E),
        surfaceHigh = Color(0xFF192830),
        primary = Color(0xFF00E5FF),
        onPrimary = Color(0xFF001B20),
        secondary = Color(0xFF64FFDA),
        tertiary = Color(0xFF82B1FF),
        outline = Color(0xFF213A44),
    )

    ThemeOption.OLED_GOLD -> darkPalette(
        background = Color(0xFF000000),
        surface = Color(0xFF0C0A05),
        surfaceVariant = Color(0xFF1A150B),
        surfaceHigh = Color(0xFF2A2213),
        primary = Color(0xFFFFD54F),
        onPrimary = Color(0xFF1E1600),
        secondary = Color(0xFFFFB74D),
        tertiary = Color(0xFF80CBC4),
        outline = Color(0xFF3D321A),
    )

    ThemeOption.OLED_EMERALD -> darkPalette(
        background = Color(0xFF000000),
        surface = Color(0xFF050C08),
        surfaceVariant = Color(0xFF0D1B13),
        surfaceHigh = Color(0xFF162C20),
        primary = Color(0xFF00E676),
        onPrimary = Color(0xFF002110),
        secondary = Color(0xFF69F0AE),
        tertiary = Color(0xFF40C4FF),
        outline = Color(0xFF1F3E2D),
    )

    ThemeOption.OLED_VIOLET -> darkPalette(
        background = Color(0xFF000000),
        surface = Color(0xFF0A0710),
        surfaceVariant = Color(0xFF161022),
        surfaceHigh = Color(0xFF241B37),
        primary = Color(0xFFB388FF),
        onPrimary = Color(0xFF1A0638),
        secondary = Color(0xFFEA80FC),
        tertiary = Color(0xFF80D8FF),
        outline = Color(0xFF34264F),
    )

    ThemeOption.OLED_ROSE -> darkPalette(
        background = Color(0xFF000000),
        surface = Color(0xFF0E080B),
        surfaceVariant = Color(0xFF1C1116),
        surfaceHigh = Color(0xFF2E1B24),
        primary = Color(0xFFF48FB1),
        onPrimary = Color(0xFF260915),
        secondary = Color(0xFFF8BBD0),
        tertiary = Color(0xFFCE93D8),
        outline = Color(0xFF422734),
        onBackground = Color(0xFFFCEFF4),
        onSurfaceVariant = Color(0xFFC2A3B0),
    )

    // ── Dark (23) ───────────────────────────────────────────────
    ThemeOption.YOUTUBE_DARK -> darkPalette(
        background = Color(0xFF0F0F0F),
        surface = Color(0xFF171717),
        surfaceVariant = Color(0xFF222222),
        surfaceHigh = Color(0xFF303030),
        primary = Color(0xFFFF0033),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFFE0E0E0),
        tertiary = Color(0xFF3EA6FF),
        primaryContainer = Color(0xFF3D1119),
        onPrimaryContainer = Color(0xFFFFD9DE),
        outline = Color(0xFF3A3A3A),
        onBackground = Color(0xFFF1F1F1),
        onSurfaceVariant = Color(0xFFAAAAAA),
    )

    ThemeOption.MIDNIGHT -> darkPalette(
        background = Color(0xFF0F1115),
        surface = Color(0xFF161A21),
        surfaceVariant = Color(0xFF202530),
        surfaceHigh = Color(0xFF2D3443),
        primary = Color(0xFFE8ECF4),
        onPrimary = Color(0xFF0F1115),
        secondary = Color(0xFF93A3BD),
        tertiary = Color(0xFF7CB7FF),
        primaryContainer = Color(0xFF343C4D),
        onPrimaryContainer = Color(0xFFF4F6FA),
        outline = Color(0xFF373F50),
    )

    ThemeOption.OCEAN_BLUE -> darkPalette(
        background = Color(0xFF061019),
        surface = Color(0xFF0B1926),
        surfaceVariant = Color(0xFF122638),
        surfaceHigh = Color(0xFF1D364D),
        primary = Color(0xFF4FC3F7),
        onPrimary = Color(0xFF031724),
        secondary = Color(0xFF4DD0E1),
        tertiary = Color(0xFF81C784),
        outline = Color(0xFF244561),
    )

    ThemeOption.CRIMSON -> darkPalette(
        background = Color(0xFF0D080A),
        surface = Color(0xFF150E11),
        surfaceVariant = Color(0xFF22161A),
        surfaceHigh = Color(0xFF332127),
        primary = Color(0xFFFF4D67),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFFF48FB1),
        tertiary = Color(0xFFFFB74D),
        outline = Color(0xFF422A32),
    )

    ThemeOption.FOREST -> darkPalette(
        background = Color(0xFF07100C),
        surface = Color(0xFF0E1B15),
        surfaceVariant = Color(0xFF162820),
        surfaceHigh = Color(0xFF213A2F),
        primary = Color(0xFF4ADE80),
        onPrimary = Color(0xFF052011),
        secondary = Color(0xFF86EFAC),
        tertiary = Color(0xFFFBBF24),
        outline = Color(0xFF2C4D3F),
    )

    ThemeOption.SUNSET -> darkPalette(
        background = Color(0xFF120C08),
        surface = Color(0xFF1B120D),
        surfaceVariant = Color(0xFF281C14),
        surfaceHigh = Color(0xFF39281D),
        primary = Color(0xFFFF9F43),
        onPrimary = Color(0xFF211205),
        secondary = Color(0xFFFF6B6B),
        tertiary = Color(0xFFFFD166),
        outline = Color(0xFF4A3425),
    )

    ThemeOption.AMETHYST -> darkPalette(
        background = Color(0xFF0C0814),
        surface = Color(0xFF150F22),
        surfaceVariant = Color(0xFF201733),
        surfaceHigh = Color(0xFF2F224A),
        primary = Color(0xFFB388FF),
        onPrimary = Color(0xFF180833),
        secondary = Color(0xFFCE93D8),
        tertiary = Color(0xFF80DEEA),
        outline = Color(0xFF3E2C61),
    )

    ThemeOption.VELVET_PLUM -> darkPalette(
        background = Color(0xFF120A14),
        surface = Color(0xFF1A0F1E),
        surfaceVariant = Color(0xFF27172D),
        surfaceHigh = Color(0xFF382240),
        primary = Color(0xFFE091E8),
        onPrimary = Color(0xFF240829),
        secondary = Color(0xFFC48BFA),
        tertiary = Color(0xFFF48FB1),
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
        secondary = Color(0xFFFF8A80),
        tertiary = Color(0xFFCE93D8),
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
        secondary = Color(0xFFC39EC4),
        tertiary = Color(0xFFA7BFE8),
        outline = Color(0xFF4D3E50),
        onBackground = Color(0xFFF5EEF4),
        onSurfaceVariant = Color(0xFFB8A3B5),
    )

    ThemeOption.DRACULA -> darkPalette(
        background = Color(0xFF1E1F29),
        surface = Color(0xFF242633),
        surfaceVariant = Color(0xFF282A36),
        surfaceHigh = Color(0xFF383A4E),
        primary = Color(0xFFFF79C6),
        onPrimary = Color(0xFF1E1F29),
        secondary = Color(0xFF8BE9FD),
        tertiary = Color(0xFFBD93F9),
        outline = Color(0xFF474A5E),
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
        secondary = Color(0xFF94E2D5),
        tertiary = Color(0xFFFAB387),
        outline = Color(0xFF45475A),
        onBackground = Color(0xFFCDD6F4),
        onSurfaceVariant = Color(0xFFA6ADC8),
    )

    ThemeOption.NORD -> darkPalette(
        background = Color(0xFF242933),
        surface = Color(0xFF2A303C),
        surfaceVariant = Color(0xFF2E3440),
        surfaceHigh = Color(0xFF3B4252),
        primary = Color(0xFF88C0D0),
        onPrimary = Color(0xFF1D222B),
        secondary = Color(0xFF81A1C1),
        tertiary = Color(0xFFA3BE8C),
        outline = Color(0xFF4C566A),
        onBackground = Color(0xFFECEFF4),
        onSurfaceVariant = Color(0xFFD0D6E2),
    )

    ThemeOption.GRUVBOX -> darkPalette(
        background = Color(0xFF1D2021),
        surface = Color(0xFF242424),
        surfaceVariant = Color(0xFF282828),
        surfaceHigh = Color(0xFF3C3836),
        primary = Color(0xFFFE8019),
        onPrimary = Color(0xFF1D2021),
        secondary = Color(0xFFFABD2F),
        tertiary = Color(0xFFB8BB26),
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
        secondary = Color(0xFFBB9AF7),
        tertiary = Color(0xFF7DCFFF),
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
        secondary = Color(0xFFC4A7E7),
        tertiary = Color(0xFF9CCFD8),
        outline = Color(0xFF403D52),
        onBackground = Color(0xFFE0DEF4),
        onSurfaceVariant = Color(0xFF908CAA),
    )

    ThemeOption.ONE_DARK -> darkPalette(
        background = Color(0xFF1E222A),
        surface = Color(0xFF232730),
        surfaceVariant = Color(0xFF282C34),
        surfaceHigh = Color(0xFF353B45),
        primary = Color(0xFF61AFEF),
        onPrimary = Color(0xFF0E1D2B),
        secondary = Color(0xFFE06C75),
        tertiary = Color(0xFF98C379),
        outline = Color(0xFF444B58),
        onBackground = Color(0xFFDCDEE4),
        onSurfaceVariant = Color(0xFF9DA5B4),
    )

    ThemeOption.SOLARIZED_DARK -> darkPalette(
        background = Color(0xFF00212B),
        surface = Color(0xFF002B36),
        surfaceVariant = Color(0xFF073642),
        surfaceHigh = Color(0xFF0E4552),
        primary = Color(0xFF2AA198),
        onPrimary = Color(0xFF001C1A),
        secondary = Color(0xFF268BD2),
        tertiary = Color(0xFFB58900),
        outline = Color(0xFF205461),
        onBackground = Color(0xFFEEE8D5),
        onSurfaceVariant = Color(0xFF93A1A1),
    )

    ThemeOption.EVERFOREST_DARK -> darkPalette(
        background = Color(0xFF232A2E),
        surface = Color(0xFF293136),
        surfaceVariant = Color(0xFF343F44),
        surfaceHigh = Color(0xFF3D484D),
        primary = Color(0xFFA7C080),
        onPrimary = Color(0xFF1F2715),
        secondary = Color(0xFF7FBBB3),
        tertiary = Color(0xFFDBBC7F),
        outline = Color(0xFF4F585E),
        onBackground = Color(0xFFD3C6AA),
        onSurfaceVariant = Color(0xFF9DA9A0),
    )

    ThemeOption.KANAGAWA -> darkPalette(
        background = Color(0xFF16161D),
        surface = Color(0xFF1F1F28),
        surfaceVariant = Color(0xFF2A2A37),
        surfaceHigh = Color(0xFF363646),
        primary = Color(0xFF7E9CD8),
        onPrimary = Color(0xFF111521),
        secondary = Color(0xFFD27E99),
        tertiary = Color(0xFF98BB6C),
        outline = Color(0xFF4A4A5E),
        onBackground = Color(0xFFDCD7BA),
        onSurfaceVariant = Color(0xFFA6A69C),
    )

    ThemeOption.CYBERPUNK -> darkPalette(
        background = Color(0xFF0A0B14),
        surface = Color(0xFF111322),
        surfaceVariant = Color(0xFF191C32),
        surfaceHigh = Color(0xFF252A47),
        primary = Color(0xFFFF2A85),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF00F0FF),
        tertiary = Color(0xFFFFE600),
        outline = Color(0xFF393E63),
        onBackground = Color(0xFFF2F5FF),
        onSurfaceVariant = Color(0xFFA5ADD1),
    )

    ThemeOption.COFFEE -> darkPalette(
        background = Color(0xFF140F0C),
        surface = Color(0xFF1C1511),
        surfaceVariant = Color(0xFF261D17),
        surfaceHigh = Color(0xFF362A22),
        primary = Color(0xFFD4A373),
        onPrimary = Color(0xFF24160A),
        secondary = Color(0xFFE9C46A),
        tertiary = Color(0xFFB5838D),
        outline = Color(0xFF4A3A30),
        onBackground = Color(0xFFF4EDE6),
        onSurfaceVariant = Color(0xFFB8A99A),
    )

    ThemeOption.MONOCHROME_INK -> darkPalette(
        background = Color(0xFF121212),
        surface = Color(0xFF1A1A1A),
        surfaceVariant = Color(0xFF242424),
        surfaceHigh = Color(0xFF323232),
        primary = Color(0xFFCFCFCF),
        onPrimary = Color(0xFF121212),
        secondary = Color(0xFFA8A8A8),
        tertiary = Color(0xFF8C9EFF),
        primaryContainer = Color(0xFF383838),
        onPrimaryContainer = Color(0xFFF5F5F5),
        outline = Color(0xFF404040),
        onBackground = Color(0xFFEDEDED),
        onSurfaceVariant = Color(0xFF9E9E9E),
    )

    // ── Light (12) ──────────────────────────────────────────────
    ThemeOption.LIGHT -> lightPalette(
        background = Color(0xFFF7F8FA),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFECEEF2),
        surfaceHigh = Color(0xFFE0E3EA),
        primary = Color(0xFF16181D),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF4A5568),
        tertiary = Color(0xFF2563EB),
        primaryContainer = Color(0xFFE2E5EC),
        onPrimaryContainer = Color(0xFF111318),
        outline = Color(0xFFCFD4DF),
    )

    ThemeOption.YOUTUBE_LIGHT -> lightPalette(
        background = Color(0xFFFFFFFF),
        surface = Color(0xFFFAFAFA),
        surfaceVariant = Color(0xFFF2F2F2),
        surfaceHigh = Color(0xFFE5E5E5),
        primary = Color(0xFFCC0000),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF0F0F0F),
        tertiary = Color(0xFF065FD4),
        primaryContainer = Color(0xFFFFE5E5),
        onPrimaryContainer = Color(0xFF660000),
        outline = Color(0xFFD6D6D6),
        onBackground = Color(0xFF0F0F0F),
        onSurfaceVariant = Color(0xFF606060),
    )

    ThemeOption.SEPIA_PAPER -> lightPalette(
        background = Color(0xFFF4ECD8),
        surface = Color(0xFFFAF4E6),
        surfaceVariant = Color(0xFFEAE0C8),
        surfaceHigh = Color(0xFFDDD0B1),
        primary = Color(0xFF7A4E2D),
        onPrimary = Color(0xFFFFFAF0),
        secondary = Color(0xFF8C6239),
        tertiary = Color(0xFF4F6F52),
        primaryContainer = Color(0xFFE7D6BD),
        onPrimaryContainer = Color(0xFF3E2411),
        outline = Color(0xFFC6B696),
        onBackground = Color(0xFF2E2218),
        onSurfaceVariant = Color(0xFF685646),
    )

    ThemeOption.SKY_LIGHT -> lightPalette(
        background = Color(0xFFF2F7FD),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFE3EDF8),
        surfaceHigh = Color(0xFFD2E1F3),
        primary = Color(0xFF0B66C3),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF0284C7),
        tertiary = Color(0xFF0D9488),
        primaryContainer = Color(0xFFD6E8FA),
        onPrimaryContainer = Color(0xFF063464),
        outline = Color(0xFFB7CCE5),
        onBackground = Color(0xFF0E1B2A),
        onSurfaceVariant = Color(0xFF4C6178),
    )

    ThemeOption.SAKURA_LIGHT -> lightPalette(
        background = Color(0xFFFFF5F7),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFFCE4EC),
        surfaceHigh = Color(0xFFF7CCD9),
        primary = Color(0xFFC2185B),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFFD81B60),
        tertiary = Color(0xFF7B1FA2),
        primaryContainer = Color(0xFFFAD3E2),
        onPrimaryContainer = Color(0xFF5D0829),
        outline = Color(0xFFE8B4C6),
        onBackground = Color(0xFF2B111C),
        onSurfaceVariant = Color(0xFF744557),
    )

    ThemeOption.LAVENDER_LIGHT -> lightPalette(
        background = Color(0xFFF8F4FF),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFEDE4FF),
        surfaceHigh = Color(0xFFE0D2FA),
        primary = Color(0xFF7E57C2),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF5E35B1),
        tertiary = Color(0xFF00838F),
        primaryContainer = Color(0xFFE6DCFA),
        onPrimaryContainer = Color(0xFF2F185E),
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
        secondary = Color(0xFFEF6C00),
        tertiary = Color(0xFFAD1457),
        primaryContainer = Color(0xFFFCDFD4),
        onPrimaryContainer = Color(0xFF5F1E0E),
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
        secondary = Color(0xFF9C515D),
        tertiary = Color(0xFF6D597A),
        primaryContainer = Color(0xFFF4D9DD),
        onPrimaryContainer = Color(0xFF4F212A),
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
        secondary = Color(0xFF00897B),
        tertiary = Color(0xFF3949AB),
        primaryContainer = Color(0xFFCDE9DF),
        onPrimaryContainer = Color(0xFF0D3A2D),
        outline = Color(0xFFAAD3BF),
        onBackground = Color(0xFF10261F),
        onSurfaceVariant = Color(0xFF47695E),
    )

    ThemeOption.CATPPUCCIN_LATTE -> lightPalette(
        background = Color(0xFFEFF1F5),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFE6E9EF),
        surfaceHigh = Color(0xFFDCE0E8),
        primary = Color(0xFF8839EF),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF1E66F5),
        tertiary = Color(0xFF179299),
        primaryContainer = Color(0xFFE5D4FC),
        onPrimaryContainer = Color(0xFF3E107A),
        outline = Color(0xFFBCC0CC),
        onBackground = Color(0xFF4C4F69),
        onSurfaceVariant = Color(0xFF6C6F85),
    )

    ThemeOption.SOLARIZED_LIGHT -> lightPalette(
        background = Color(0xFFFDF6E3),
        surface = Color(0xFFFFFBF0),
        surfaceVariant = Color(0xFFEEE8D5),
        surfaceHigh = Color(0xFFE4DCC4),
        primary = Color(0xFF268BD2),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF2AA198),
        tertiary = Color(0xFFCB4B16),
        primaryContainer = Color(0xFFD7E9F5),
        onPrimaryContainer = Color(0xFF0E4266),
        outline = Color(0xFFCAC2AC),
        onBackground = Color(0xFF073642),
        onSurfaceVariant = Color(0xFF586E75),
    )

    ThemeOption.MATCHA_LIGHT -> lightPalette(
        background = Color(0xFFF3F8F1),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFE3EFE0),
        surfaceHigh = Color(0xFFD2E4CE),
        primary = Color(0xFF2E7D32),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF558B2F),
        tertiary = Color(0xFF00796B),
        primaryContainer = Color(0xFFD2EAD3),
        onPrimaryContainer = Color(0xFF123F15),
        outline = Color(0xFFB5CFB0),
        onBackground = Color(0xFF162717),
        onSurfaceVariant = Color(0xFF4C634E),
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
