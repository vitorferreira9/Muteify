package com.muteify.app.core.design

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Muteify palette: AMOLED black base with a faint lime tint, and lime as the one accent: full
 * lime for highlights, [LimeSoft] for small touches, [LimeDeep] where it must stay quiet. Every
 * color the app draws comes from here; screens never write a `Color(0x…)` of their own.
 */
object MuteifyColors {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF0E100B)
    val SurfaceHigh = Color(0xFF171A12)
    val SurfaceHighest = Color(0xFF22261B)
    val Outline = Color(0xFF2E3424)

    /** The bottom bar: almost black, so it reads as part of the AMOLED background. */
    val BarSurface = Color(0xFF0A0B08)

    val Lime = Color(0xFFC6F24E)
    /** Paler lime for section labels, setting icons and secondary accents. */
    val LimeSoft = Color(0xFFDDF59B)
    /** Darker lime for gradient starts and tinted panels. */
    val LimeDeep = Color(0xFF6E9418)
    val OnLime = Color(0xFF0E1205)

    val TextPrimary = Color(0xFFF5F3FA)
    val TextSecondary = Color(0xFFA4A99B)
    val TextTertiary = Color(0xFF6B7062)
    val Error = Color(0xFFFF6B81)

    /**
     * Text and icons drawn over artwork or a cover-tinted surface (the player, lyrics,
     * cover labels), from full white down to the disabled state.
     */
    val OnMedia = Color.White
    val OnMediaStrong = Color.White.copy(alpha = 0.85f)
    val OnMediaSecondary = Color.White.copy(alpha = 0.7f)
    val OnMediaMuted = Color.White.copy(alpha = 0.6f)
    val OnMediaFaint = Color.White.copy(alpha = 0.32f)
    val OnMediaDisabled = Color.White.copy(alpha = 0.25f)

    /** A card over the blurred cover, which shows through it. */
    val OnMediaPanel = Color.White.copy(alpha = 0.1f)

    /** Darkens a cover while something loads over it. */
    val Scrim = Color.Black.copy(alpha = 0.55f)

    /** Deep lime-tinted green used where a cover color is expected but none can be read. */
    val CoverFallback = Color(0xFF1B2410)

    /** Gradient pairs for generated covers, so placeholders never look random. */
    val ArtworkGradients = listOf(
        LimeDeep to Lime,
        Color(0xFF1F3A12) to LimeSoft,
        Color(0xFF0F3B2E) to Color(0xFF4FD6A0),
        Color(0xFF2A3A0C) to Color(0xFFE8D64A),
        Color(0xFF143326) to Lime,
        Color(0xFF3A3A10) to Color(0xFFF2B84A),
    )

    /** Brand gradient, used sparingly: hero words, the app mark, active progress. */
    val BrandGradient = Brush.linearGradient(listOf(LimeDeep, Lime, LimeSoft))
    val TitleGradient = Brush.horizontalGradient(listOf(Lime, LimeSoft))
}
