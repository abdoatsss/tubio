/**
 * Tubio Music (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.tubio

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Tubio's design tokens (tubio_colors.xml / tubio_palette.xml), resolved for Compose. */
@Immutable
data class TubioColors(
    val background: Color,
    val glassFill: Color,
    val glassFillLight: Color,
    val panelFill: Color,
    val capsuleFill: Color,
    val accent: Color,
) {
    val glassStroke = Color(0x33FFFFFF)
    val focusFill = Color.White
    val focusText = Color(0xFF111114)
    val textPrimary = Color(0xFFF5F5F7)
    val textSecondary = Color(0xB3F5F5F7)
    val textTertiary = Color(0x80F5F5F7)
    val cardPlaceholder = Color(0xFF1E1E22)
    val progressTrack = Color(0x40FFFFFF)

    /** Progress and highlights: white on Graphite/OLED, the scheme accent elsewhere. */
    val progress: Color get() = accent

    companion object {
        val Graphite = TubioColors(
            background = Color(0xFF0B0B0D),
            glassFill = Color(0xC72A2A30),
            glassFillLight = Color(0x9E3A3A42),
            panelFill = Color(0xB3585A62),
            capsuleFill = Color(0x8C3A3A40),
            accent = Color.White,
        )

        fun fromPalette(palette: IntArray?): TubioColors {
            if (palette == null || palette.size < 6) return Graphite
            return TubioColors(
                background = Color(palette[0]),
                glassFill = Color(palette[1]),
                glassFillLight = Color(palette[2]),
                panelFill = Color(palette[3]),
                capsuleFill = Color(palette[4]),
                accent = Color(palette[5]),
            )
        }
    }
}

/** Tubio type scale: sans-serif / sans-serif-medium only, big and calm. */
object TubioType {
    private val sans = FontFamily.SansSerif
    val largeTitle = TextStyle(fontFamily = sans, fontWeight = FontWeight.Medium, fontSize = 44.sp, lineHeight = 50.sp)
    val title = TextStyle(fontFamily = sans, fontWeight = FontWeight.Medium, fontSize = 30.sp, lineHeight = 36.sp)
    val headline = TextStyle(fontFamily = sans, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 26.sp)
    val body = TextStyle(fontFamily = sans, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 23.sp)
    val callout = TextStyle(fontFamily = sans, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 20.sp)
    val caption = TextStyle(fontFamily = sans, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 17.sp, letterSpacing = 0.8.sp)
    val lyricActive = TextStyle(fontFamily = sans, fontWeight = FontWeight.Medium, fontSize = 34.sp, lineHeight = 42.sp)
    val lyric = TextStyle(fontFamily = sans, fontWeight = FontWeight.Medium, fontSize = 26.sp, lineHeight = 34.sp)
}

object TubioShapes {
    val card = RoundedCornerShape(16.dp)
    val pill = RoundedCornerShape(percent = 50)
    val panel = RoundedCornerShape(28.dp)
    val tile = RoundedCornerShape(22.dp)
}

/** Screen padding shared by every page so rows line up with Tubio's video home. */
object TubioSpace {
    val screenStart = 58.dp
    val screenEnd = 58.dp
    val rowGap = 28.dp
    val cardGap = 22.dp
}

val LocalTubioColors = staticCompositionLocalOf { TubioColors.Graphite }

@Composable
fun TubioMusicTheme(palette: IntArray?, content: @Composable () -> Unit) {
    val colors = remember(palette) { TubioColors.fromPalette(palette) }
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = colors.focusFill,
            onPrimary = colors.focusText,
            background = colors.background,
            surface = colors.background,
            onSurface = colors.textPrimary,
            onBackground = colors.textPrimary,
        ),
    ) {
        CompositionLocalProvider(
            LocalTubioColors provides colors,
            LocalContentColor provides colors.textPrimary,
            content = content,
        )
    }
}
