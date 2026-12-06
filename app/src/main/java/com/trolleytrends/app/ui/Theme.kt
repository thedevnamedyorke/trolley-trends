package com.trolleytrends.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class Palette(
    val bg: Color, val ink: Color, val muted: Color, val card: Color, val line: Color,
    val beet: Color, val beetDark: Color, val leaf: Color, val lemon: Color,
    val bad: Color, val good: Color, val onBeetMuted: Color,
)

private val Light = Palette(
    bg = Color(0xFFFFFFFF), ink = Color(0xFF18111A), muted = Color(0xFF6D5F69), card = Color(0xFFF7F1F4),
    line = Color(0xFFEADFE5), beet = Color(0xFFA3124A), beetDark = Color(0xFF7C0C38), leaf = Color(0xFF1D7F46),
    lemon = Color(0xFFFFD23F), bad = Color(0xFFC42A1B), good = Color(0xFF1D7F46), onBeetMuted = Color(0xFFFFE1EC),
)
private val Dark = Palette(
    bg = Color(0xFF130B10), ink = Color(0xFFF7EEF3), muted = Color(0xFFBBA9B4), card = Color(0xFF21151D),
    line = Color(0xFF33232D), beet = Color(0xFFC81D5E), beetDark = Color(0xFF8F1443), leaf = Color(0xFF4CC47F),
    lemon = Color(0xFFFFD23F), bad = Color(0xFFFF7A6B), good = Color(0xFF5FD28F), onBeetMuted = Color(0xFFFFE1EC),
)

val LocalPalette = staticCompositionLocalOf { Light }
val P: Palette @Composable get() = LocalPalette.current

val Display = TextStyle(fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 36.sp, letterSpacing = (-0.5).sp)
val Big = TextStyle(fontWeight = FontWeight.Bold, fontSize = 56.sp, lineHeight = 58.sp, letterSpacing = (-1.5).sp)
val Heading = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 24.sp)
val Body = TextStyle(fontSize = 16.sp, lineHeight = 23.sp)
val Small = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)

@Composable
fun TrolleyTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val p = if (dark) Dark else Light
    val scheme = if (dark) darkColorScheme(primary = p.beet, background = p.bg, surface = p.bg, onBackground = p.ink, onSurface = p.ink)
    else lightColorScheme(primary = p.beet, background = p.bg, surface = p.bg, onBackground = p.ink, onSurface = p.ink)
    androidx.compose.runtime.CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
