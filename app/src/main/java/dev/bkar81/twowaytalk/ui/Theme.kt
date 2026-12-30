package dev.bkar81.twowaytalk.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Bg = Color(0xFF0E1116)
val Surface1 = Color(0xFF161B22)
val Surface2 = Color(0xFF1F2630)
val Teal = Color(0xFF2DD4BF)
val Amber = Color(0xFFFBBF24)
val TextMain = Color(0xFFE6EDF3)
val TextDim = Color(0xFF9AA7B4)
val Danger = Color(0xFFF87171)
val Good = Color(0xFF4ADE80)

/** Text size multiplier: 1.0 normally, larger in large-text mode. */
val LocalTextScale = compositionLocalOf { 1f }

private val scheme = darkColorScheme(
    primary = Teal,
    onPrimary = Color(0xFF00201C),
    secondary = Amber,
    onSecondary = Color(0xFF2A1B00),
    background = Bg,
    onBackground = TextMain,
    surface = Surface1,
    onSurface = TextMain,
    surfaceVariant = Surface2,
    onSurfaceVariant = TextDim,
    surfaceContainer = Surface1,
    surfaceContainerHigh = Surface2,
    surfaceContainerHighest = Surface2,
    surfaceContainerLow = Surface1,
    error = Danger,
    outline = Color(0xFF3A4452),
    outlineVariant = Color(0xFF2A323D),
)

@Composable
fun TwoWayTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = scheme,
        typography = Typography(
            titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
            titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
            bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 24.sp),
            bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
            labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 15.sp),
        ),
        content = content,
    )
}
