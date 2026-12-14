package com.zuno.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Z {
    val Bg = Color(0xFF0A0A0F)
    val Surface = Color(0xFF13131B)
    val SurfaceHigh = Color(0xFF1B1B26)
    val Outline = Color(0xFF262633)
    val Text = Color(0xFFF4F4F8)
    val TextDim = Color(0xFF9A9AAE)
    val TextFaint = Color(0xFF5E5E72)
    val Violet = Color(0xFF7C5CFF)
    val Pink = Color(0xFFFF4D8D)
    val Amber = Color(0xFFFFB547)
    val Mint = Color(0xFF3DDC97)
    val Error = Color(0xFFFF5C6C)
    val brand = listOf(Violet, Pink, Amber)
    val brandBrush: Brush get() = Brush.linearGradient(brand)
}

private val colors = darkColorScheme(
    primary = Z.Violet,
    onPrimary = Color.White,
    secondary = Z.Pink,
    onSecondary = Color.White,
    tertiary = Z.Amber,
    background = Z.Bg,
    onBackground = Z.Text,
    surface = Z.Surface,
    onSurface = Z.Text,
    surfaceVariant = Z.SurfaceHigh,
    onSurfaceVariant = Z.TextDim,
    surfaceContainer = Z.Surface,
    surfaceContainerHigh = Z.SurfaceHigh,
    surfaceContainerHighest = Z.SurfaceHigh,
    surfaceContainerLow = Z.Surface,
    outline = Z.Outline,
    outlineVariant = Z.Outline,
    error = Z.Error,
)

private val typography = Typography().run {
    copy(
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun ZunoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = colors,
        typography = typography,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp),
        ),
        content = content,
    )
}
