package com.anisequel.domain.color

/**
 * The correction that keeps a cover's neutrals legible on the detail page.
 *
 * The page builds its scheme from the artwork, so its "neutrals" are the cover's
 * hue at a low chroma. Over a translucent card that is the point - the page should
 * look like the show - but a surface at full chroma starts competing with the
 * artwork behind it, and the caption weights drift with it.
 *
 * It used to be `lerp(coverSurface, brandSurface, 0.14f)` in sRGB. Mixing two
 * finished colours is not a correction in a colour space: it carried the page's
 * neutrals 14% of the way toward the brand's blue, so a warm cover's cards turned
 * faintly blue, and because the two surfaces are not at exactly the same tone the
 * blend moved contrast too. This keeps the cover's hue and tone and removes 14% of
 * the chroma - the part that actually fights the artwork. Contrast is untouched
 * because HCT tone *is* lightness, and a warm cover stays warm.
 *
 * Fourteen percent is unchanged from the old blend so a page does not jump; only
 * the axis the correction moves along changed.
 */
object NeutralCorrection {
    /** The share of chroma the correction takes off a page surface. */
    const val REMOVED_CHROMA = 0.14

    /** The share that survives, so the two constants cannot disagree. */
    const val KEPT_CHROMA = 1.0 - REMOVED_CHROMA

    /**
     * A surface at 14% less chroma, at the same tone and hue.
     *
     * A colour with no meaningful chroma is returned exactly: it has nothing to
     * remove, and a round trip through HCT could only round a value the tonal
     * ladder chose.
     */
    fun corrected(argb: Int): Int {
        val hct = Hct.fromInt(argb)
        if (hct.chroma < MIN_CHROMA) return argb
        val corrected = Hct.from(hct.hue, hct.chroma * KEPT_CHROMA, hct.tone).argb
        // `Hct` carries no alpha; the scheme's roles are opaque, but keeping the
        // input's byte means this stays a correction of the colour, not a copy of
        // a role that happened to be opaque.
        return (argb and ALPHA_MASK) or (corrected and RGB_MASK)
    }

    /** Below this the HCT hue is noise, so there is no chroma worth scaling. */
    private const val MIN_CHROMA = 0.5

    private const val ALPHA_MASK = 0xFF000000.toInt()
    private const val RGB_MASK = 0x00FFFFFF
}
