package com.muteify.app.core.design

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** Muteify palette: near-black base, violet/magenta accents and a lime highlight. */
object MuteifyColors {
    val Background = Color(0xFF07060B)
    val Surface = Color(0xFF121019)
    val SurfaceHigh = Color(0xFF1C1925)
    val SurfaceHighest = Color(0xFF282433)
    val Outline = Color(0xFF332E40)

    val Violet = Color(0xFF8B4DFF)
    val Magenta = Color(0xFFD94FD0)
    val Lavender = Color(0xFFC9A3F5)
    val Lime = Color(0xFFC6F24E)
    val OnLime = Color(0xFF0E1205)

    val TextPrimary = Color(0xFFF5F3FA)
    val TextSecondary = Color(0xFFA7A1B6)
    val TextTertiary = Color(0xFF6E6880)
    val Error = Color(0xFFFF6B81)

    /** Brand gradient, used sparingly: hero words, the app mark, active progress. */
    val BrandGradient = Brush.linearGradient(listOf(Violet, Magenta, Lime))
    val TitleGradient = Brush.horizontalGradient(listOf(Lavender, Magenta))
}
