package com.sentinelatlas.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object Hud {
    val Space = Color(0xFF05070E)
    val Panel = Color(0xE60A1220)
    val PanelSolid = Color(0xFF0A1220)
    val Stroke = Color(0x334FE3FF)
    val Cyan = Color(0xFF4FE3FF)
    val CyanDim = Color(0xFF2C93AD)
    val Amber = Color(0xFFFFB547)
    val Green = Color(0xFF7CFFB2)
    val Red = Color(0xFFFF5A5F)
    val Text = Color(0xFFE7F4FA)
    val Muted = Color(0xFF8FA8B8)
    val Violet = Color(0xFFC792EA)
}

val SentinelMono = FontFamily.Monospace

private val SentinelColors = darkColorScheme(
    primary = Hud.Cyan,
    onPrimary = Hud.Space,
    secondary = Hud.Amber,
    onSecondary = Hud.Space,
    tertiary = Hud.Green,
    background = Hud.Space,
    onBackground = Hud.Text,
    surface = Hud.PanelSolid,
    onSurface = Hud.Text,
    surfaceVariant = Color(0xFF111C2C),
    onSurfaceVariant = Hud.Muted,
    outline = Hud.Stroke,
    error = Hud.Red
)

private val SentinelTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = SentinelMono,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        letterSpacing = 2.sp
    ),
    titleMedium = TextStyle(
        fontFamily = SentinelMono,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        letterSpacing = 1.sp
    ),
    labelLarge = TextStyle(
        fontFamily = SentinelMono,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        letterSpacing = 1.sp
    ),
    labelSmall = TextStyle(
        fontFamily = SentinelMono,
        fontSize = 10.sp,
        letterSpacing = 1.2.sp
    ),
    bodyMedium = TextStyle(fontSize = 13.sp),
    bodySmall = TextStyle(fontSize = 11.sp)
)

@Composable
fun SentinelTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SentinelColors,
        typography = SentinelTypography,
        content = content
    )
}
