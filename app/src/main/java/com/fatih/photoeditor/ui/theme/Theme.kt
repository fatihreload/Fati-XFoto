package com.fatih.photoeditor.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** "Dark Professional": neutral greys that do not bias colour judgement, lime accent. */
object AppColors {
    val Background = Color(0xFF101113)
    val Canvas = Color(0xFF0A0B0C)
    val Panel = Color(0xFF191B1E)
    val PanelRaised = Color(0xFF23262A)
    val Outline = Color(0xFF31353A)
    val Lime = Color(0xFFB6F23C)
    val LimeDim = Color(0xFF2B3813)
    val OnLime = Color(0xFF141A00)
    val TextPrimary = Color(0xFFF2F4F5)
    val TextSecondary = Color(0xFF9BA1A8)
    val Error = Color(0xFFFF7A6B)
}

private val ColorScheme = darkColorScheme(
    primary = AppColors.Lime,
    onPrimary = AppColors.OnLime,
    primaryContainer = AppColors.LimeDim,
    onPrimaryContainer = AppColors.Lime,
    secondary = AppColors.Lime,
    onSecondary = AppColors.OnLime,
    secondaryContainer = AppColors.LimeDim,
    onSecondaryContainer = AppColors.Lime,
    background = AppColors.Background,
    onBackground = AppColors.TextPrimary,
    surface = AppColors.Panel,
    onSurface = AppColors.TextPrimary,
    surfaceVariant = AppColors.PanelRaised,
    onSurfaceVariant = AppColors.TextSecondary,
    surfaceContainer = AppColors.Panel,
    surfaceContainerHigh = AppColors.PanelRaised,
    surfaceContainerHighest = AppColors.PanelRaised,
    outline = AppColors.Outline,
    error = AppColors.Error,
)

private val AppTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.8).sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp,
    ),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun PhotoEditorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
