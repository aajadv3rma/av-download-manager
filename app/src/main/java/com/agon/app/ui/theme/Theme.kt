package com.agon.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/** Colors of the speed panel, which stays deep green in both themes. */
@Immutable
data class PanelColors(val background: Color, val content: Color, val muted: Color, val live: Color)

val LocalPanelColors = staticCompositionLocalOf {
    PanelColors(Color(0xFF0C4A3C), Color(0xFFEAF6F1), Color(0xFFABCFC2), Color(0xFFFFB385))
}

private val Hanken = FontFamily.Default

private fun TextStyle.styled(weight: FontWeight = fontWeight ?: FontWeight.Normal) =
    copy(fontFamily = Hanken, fontWeight = weight, fontFeatureSettings = "tnum", letterSpacing = 0.sp)

private val AppTypography = Typography().run {
    Typography(
        displayLarge = displayLarge.styled(FontWeight.SemiBold).copy(letterSpacing = (-1.5).sp),
        displayMedium = displayMedium.styled(FontWeight.SemiBold).copy(letterSpacing = (-1).sp),
        displaySmall = displaySmall.styled(FontWeight.SemiBold).copy(letterSpacing = (-0.5).sp),
        headlineLarge = headlineLarge.styled(FontWeight.SemiBold).copy(letterSpacing = (-0.5).sp),
        headlineMedium = headlineMedium.styled(FontWeight.SemiBold).copy(letterSpacing = (-0.3).sp),
        headlineSmall = headlineSmall.styled(FontWeight.SemiBold),
        titleLarge = titleLarge.styled(FontWeight.SemiBold),
        titleMedium = titleMedium.styled(FontWeight.SemiBold),
        titleSmall = titleSmall.styled(FontWeight.SemiBold),
        bodyLarge = bodyLarge.styled(),
        bodyMedium = bodyMedium.styled(),
        bodySmall = bodySmall.styled(),
        labelLarge = labelLarge.styled(FontWeight.SemiBold),
        labelMedium = labelMedium.styled(FontWeight.Medium),
        labelSmall = labelSmall.styled(FontWeight.Medium),
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AgonAppTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            (view.context as? Activity)?.window?.let {
                WindowCompat.getInsetsController(it, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }
    val panel = if (darkTheme) PanelColors(Color(0xFF133129), Color(0xFFEAF6F1), Color(0xFF9DC2B4), Color(0xFFFFB385))
    else PanelColors(Color(0xFF0C4A3C), Color(0xFFEAF6F1), Color(0xFFABCFC2), Color(0xFFFFB385))
    CompositionLocalProvider(LocalPanelColors provides panel) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
