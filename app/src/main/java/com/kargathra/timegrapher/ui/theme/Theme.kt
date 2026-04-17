package com.kargathra.timegrapher.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ── Colour palette ────────────────────────────────────────────────────────────
object KargathraColors {
    val Background     = Color(0xFF0A0C10)  // near-black blue
    val Surface        = Color(0xFF141720)  // card/panel surface
    val SurfaceVariant = Color(0xFF1A1D26)  // slightly lighter panel
    val Border         = Color(0xFF252935)  // subtle border

    val Gold            = Color(0xFFE8C47A)  // warm gold — primary brand
    val GoldDim         = Color(0xFF8A6E38)  // dimmed gold for inactive
    val GoldSurface     = Color(0xFF1E1A0E)  // gold-tinted surface

    val Green           = Color(0xFF52E88A)  // good/accurate
    val GreenDim        = Color(0xFF1A3A2A)  // green surface
    val Amber           = Color(0xFFFFB347)  // warning
    val Red             = Color(0xFFFF6B6B)  // bad/error
    val Blue            = Color(0xFF3A7BD5)  // info/progress

    val TextPrimary     = Color(0xFFE8E0D0)  // warm white
    val TextSecondary   = Color(0xFF8A8070)  // muted warm grey
    val TextMuted       = Color(0xFF454035)  // very muted
}

// ── Typography ────────────────────────────────────────────────────────────────
// Using system fonts as fallback — in production you'd embed Cormorant + Share Tech Mono
val MonoFamily = FontFamily.Monospace
val SerifFamily = FontFamily.Serif

val KargathraTypography = Typography(
    // Brand header: KARGATHRA & Co
    displayLarge = TextStyle(
        fontFamily = SerifFamily,
        fontWeight = FontWeight.Light,
        fontSize = 28.sp,
        letterSpacing = 4.sp,
        color = KargathraColors.Gold
    ),
    // Section labels: DAILY RATE, BEAT ERROR
    labelSmall = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 10.sp,
        letterSpacing = 2.sp,
        color = KargathraColors.TextSecondary
    ),
    // Metric values: +12.3
    headlineLarge = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Light,
        fontSize = 40.sp,
        color = KargathraColors.Gold
    ),
    // Metric unit: sec/day
    bodySmall = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        color = KargathraColors.TextSecondary
    ),
    // Body text
    bodyMedium = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        color = KargathraColors.TextPrimary
    )
)

// ── Material3 colour scheme ───────────────────────────────────────────────────
private val DarkColorScheme = darkColorScheme(
    primary            = KargathraColors.Gold,
    onPrimary          = KargathraColors.Background,
    primaryContainer   = KargathraColors.GoldSurface,
    onPrimaryContainer = KargathraColors.Gold,
    secondary          = KargathraColors.Green,
    onSecondary        = KargathraColors.Background,
    background         = KargathraColors.Background,
    onBackground       = KargathraColors.TextPrimary,
    surface            = KargathraColors.Surface,
    onSurface          = KargathraColors.TextPrimary,
    surfaceVariant     = KargathraColors.SurfaceVariant,
    onSurfaceVariant   = KargathraColors.TextSecondary,
    outline            = KargathraColors.Border,
    error              = KargathraColors.Red,
    onError            = KargathraColors.Background,
)

@Composable
fun KargathraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = KargathraTypography,
        content = content
    )
}
