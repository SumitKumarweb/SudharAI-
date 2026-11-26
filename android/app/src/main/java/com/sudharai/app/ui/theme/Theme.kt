package com.sudharai.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// PRD "study-sheet" palette
object SColors {
    val Canvas = Color(0xFFFFFFFF)
    val Card = Color(0xFFF8FAFC)
    val Text = Color(0xFF0F172A)
    val TextMuted = Color(0xFF475569)
    val Blue = Color(0xFF1D4ED8)
    val BlueSoft = Color(0xFFDBEAFE)
    val Emerald = Color(0xFF0F766E)
    val EmeraldSoft = Color(0xFFCCFBF1)
    val Border = Color(0xFFE2E8F0)
    val Red = Color(0xFFDC2626)
    val RedSoft = Color(0xFFFEE2E2)
    val Amber = Color(0xFFD97706)
    val AmberSoft = Color(0xFFFEF3C7)
}

private val scheme = lightColorScheme(
    primary = SColors.Blue,
    onPrimary = Color.White,
    primaryContainer = SColors.BlueSoft,
    onPrimaryContainer = SColors.Text,
    secondary = SColors.Emerald,
    onSecondary = Color.White,
    secondaryContainer = SColors.EmeraldSoft,
    background = SColors.Canvas,
    onBackground = SColors.Text,
    surface = SColors.Canvas,
    onSurface = SColors.Text,
    surfaceVariant = SColors.Card,
    onSurfaceVariant = SColors.TextMuted,
    outline = SColors.Border,
    outlineVariant = SColors.Border,
    error = SColors.Red,
)

private val typography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = SColors.Text),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun SudharTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
