package com.sudharai.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sudharai.app.R
import com.sudharai.app.data.local.ThemePref

/**
 * "Notebook + highlighter" palette: warm paper, ink-black actions, marigold accent.
 * Mistake colours are distinct in hue AND lightness: Concept = red, Calculation = orange, Time = plum.
 */
@Immutable
data class AppColors(
    val isDark: Boolean,
    val stage: Color, val bg: Color, val surf: Color, val surf2: Color,
    val text: Color, val muted: Color, val border: Color,
    val pri: Color, val priBtn: Color, val onBtn: Color, val priSoft: Color,
    val hl: Color, val hlText: Color, val hero: Color, val heroBorder: Color,
    val em: Color, val emSoft: Color, val am: Color, val amSoft: Color,
    val red: Color, val redSoft: Color, val pl: Color, val plSoft: Color,
)

val LightColors = AppColors(
    isDark = false,
    stage = Color(0xFFE9E2D6), bg = Color(0xFFFAF7F2), surf = Color(0xFFFFFFFF), surf2 = Color(0xFFF3EEE6),
    text = Color(0xFF1F1B16), muted = Color(0xFF6B6358), border = Color(0xFFE8E0D3),
    pri = Color(0xFF2B2420), priBtn = Color(0xFF2B2420), onBtn = Color(0xFFFFF8EC), priSoft = Color(0xFFFFF0CC),
    hl = Color(0xFFE89B12), hlText = Color(0xFF8A5300), hero = Color(0xFF2B2420), heroBorder = Color(0xFF2B2420),
    em = Color(0xFF2F7D4E), emSoft = Color(0xFFE1F2E7), am = Color(0xFFC05621), amSoft = Color(0xFFFDEBDD),
    red = Color(0xFFC53030), redSoft = Color(0xFFFDE8E8), pl = Color(0xFF6B46C1), plSoft = Color(0xFFEFE9FB),
)

val DarkColors = AppColors(
    isDark = true,
    stage = Color(0xFF0C0A08), bg = Color(0xFF15120F), surf = Color(0xFF1F1B17), surf2 = Color(0xFF2A2520),
    text = Color(0xFFF3EDE4), muted = Color(0xFFA89F92), border = Color(0xFF3A332B),
    pri = Color(0xFFF4B23E), priBtn = Color(0xFFF4B23E), onBtn = Color(0xFF1F1B16), priSoft = Color(0xFF3A2E17),
    hl = Color(0xFFF4B23E), hlText = Color(0xFFF4B23E), hero = Color(0xFF262019), heroBorder = Color(0xFF3A332B),
    em = Color(0xFF6FCF97), emSoft = Color(0xFF173826), am = Color(0xFFF6AD55), amSoft = Color(0xFF3D2614),
    red = Color(0xFFFC8181), redSoft = Color(0xFF3F1A1A), pl = Color(0xFFB794F4), plSoft = Color(0xFF2D2346),
)

/** Fixed brand colours used on always-dark surfaces (splash, hero cards). */
object Brand {
    val Ink = Color(0xFF1F1B16)
    val Cream = Color(0xFFFFF8EC)
    val Marigold = Color(0xFFF4B23E)
    val MarginRed = Color(0x66E85D4B)
}

val LocalAppColors = staticCompositionLocalOf { LightColors }

/** Usage: `val c = AppTheme.colors` inside any composable. */
object AppTheme {
    val colors: AppColors
        @Composable @ReadOnlyComposable get() = LocalAppColors.current
}

val Display = FontFamily(
    Font(R.font.bricolage_bold, FontWeight.Bold),
    Font(R.font.bricolage_extrabold, FontWeight.ExtraBold),
)

val Body = FontFamily(
    Font(R.font.jakarta_regular, FontWeight.Normal),
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_semibold, FontWeight.SemiBold),
    Font(R.font.jakarta_bold, FontWeight.Bold),
    Font(R.font.jakarta_extrabold, FontWeight.ExtraBold),
)

private val typography = Typography(
    displaySmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 15.sp),
    labelMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.6.sp),
)

@Composable
fun SudharTheme(pref: ThemePref = ThemePref.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (pref) {
        ThemePref.SYSTEM -> isSystemInDarkTheme()
        ThemePref.LIGHT -> false
        ThemePref.DARK -> true
    }
    val c = if (dark) DarkColors else LightColors
    val scheme = if (dark) darkColorScheme(
        primary = c.priBtn, onPrimary = c.onBtn, primaryContainer = c.priSoft, onPrimaryContainer = c.text,
        secondary = c.em, background = c.bg, onBackground = c.text, surface = c.surf, onSurface = c.text,
        surfaceVariant = c.surf2, onSurfaceVariant = c.muted, outline = c.border, outlineVariant = c.border, error = c.red,
        surfaceContainer = c.surf, surfaceContainerHigh = c.surf, surfaceContainerLow = c.bg,
    ) else lightColorScheme(
        primary = c.priBtn, onPrimary = c.onBtn, primaryContainer = c.priSoft, onPrimaryContainer = c.text,
        secondary = c.em, background = c.bg, onBackground = c.text, surface = c.surf, onSurface = c.text,
        surfaceVariant = c.surf2, onSurfaceVariant = c.muted, outline = c.border, outlineVariant = c.border, error = c.red,
        surfaceContainer = c.surf, surfaceContainerHigh = c.surf, surfaceContainerLow = c.bg,
    )
    CompositionLocalProvider(LocalAppColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
