package com.goelinfosys.tuitionmanager.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.goelinfosys.tuitionmanager.data.settings.DarkMode
import com.goelinfosys.tuitionmanager.data.settings.Palette

private data class Seed(
    val primary: Color, val onPrimaryContainer: Color, val primaryContainer: Color,
    val secondary: Color, val tertiary: Color,
    val darkPrimary: Color, val darkPrimaryContainer: Color, val darkOnPrimaryContainer: Color,
)

private val seeds = mapOf(
    Palette.INDIGO to Seed(Color(0xFF4F46E5), Color(0xFF1E1B4B), Color(0xFFE0E7FF), Color(0xFF0EA5E9), Color(0xFFF59E0B),
        Color(0xFFA5B4FC), Color(0xFF3730A3), Color(0xFFE0E7FF)),
    Palette.TEAL to Seed(Color(0xFF0F766E), Color(0xFF042F2E), Color(0xFFCCFBF1), Color(0xFF6366F1), Color(0xFFF97316),
        Color(0xFF5EEAD4), Color(0xFF115E59), Color(0xFFCCFBF1)),
    Palette.SAFFRON to Seed(Color(0xFFC2410C), Color(0xFF431407), Color(0xFFFFEDD5), Color(0xFF15803D), Color(0xFF7C3AED),
        Color(0xFFFDBA74), Color(0xFF9A3412), Color(0xFFFFEDD5)),
    Palette.ROSE to Seed(Color(0xFFBE185D), Color(0xFF500724), Color(0xFFFCE7F3), Color(0xFF7C3AED), Color(0xFF0891B2),
        Color(0xFFF9A8D4), Color(0xFF9D174D), Color(0xFFFCE7F3)),
)

private fun schemeFor(p: Palette, dark: Boolean): ColorScheme {
    val s = seeds[p] ?: seeds.getValue(Palette.INDIGO)
    return if (dark) darkColorScheme(
        primary = s.darkPrimary, onPrimary = Color(0xFF0B0B12),
        primaryContainer = s.darkPrimaryContainer, onPrimaryContainer = s.darkOnPrimaryContainer,
        secondary = s.secondary, tertiary = s.tertiary,
        background = Color(0xFF111117), surface = Color(0xFF111117),
        surfaceContainer = Color(0xFF1C1C24), surfaceContainerHigh = Color(0xFF24242E),
        surfaceContainerLow = Color(0xFF17171E),
    ) else lightColorScheme(
        primary = s.primary, onPrimary = Color.White,
        primaryContainer = s.primaryContainer, onPrimaryContainer = s.onPrimaryContainer,
        secondary = s.secondary, tertiary = s.tertiary,
        background = Color(0xFFF7F7FB), surface = Color(0xFFF7F7FB),
        surfaceContainer = Color(0xFFFFFFFF), surfaceContainerHigh = Color(0xFFF0F0F6),
        surfaceContainerLow = Color(0xFFFBFBFE),
    )
}

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

private val base = Typography()
val AppTypography = base.copy(
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

val MoneyStyle = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = (-0.3).sp)

/** Status colours that stay readable in every theme: lighter shades on dark backgrounds. */
object StatusColors {
    private val isDark: Boolean
        @Composable get() = MaterialTheme.colorScheme.background.luminance() < 0.3f
    val held: Color @Composable get() = if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
    val absent: Color @Composable get() = if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)
    val cancelled: Color @Composable get() = if (isDark) Color(0xFF9CA3AF) else Color(0xFF6B7280)
    val overdue: Color @Composable get() = if (isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626)
}

@Composable
fun TuitionTheme(palette: Palette, darkMode: DarkMode, content: @Composable () -> Unit) {
    val dark = when (darkMode) {
        DarkMode.SYSTEM -> isSystemInDarkTheme()
        DarkMode.LIGHT -> false
        DarkMode.DARK -> true
    }
    val target = if (palette == Palette.DEVICE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val ctx = LocalContext.current
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else schemeFor(if (palette == Palette.DEVICE) Palette.INDIGO else palette, dark)

    // Theme changes fade instead of jumping.
    val spec = tween<Color>(400)
    val primary by animateColorAsState(target.primary, spec, label = "primary")
    val primaryContainer by animateColorAsState(target.primaryContainer, spec, label = "pc")
    val background by animateColorAsState(target.background, spec, label = "bg")
    val surface by animateColorAsState(target.surface, spec, label = "surface")
    val surfaceContainer by animateColorAsState(target.surfaceContainer, spec, label = "sc")
    val scheme = target.copy(
        primary = primary, primaryContainer = primaryContainer,
        background = background, surface = surface, surfaceContainer = surfaceContainer,
    )
    MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
}
