package com.anisequel.data.repository

import com.anisequel.domain.ui.RefreshAnimationStyle
import com.anisequel.domain.ui.RefreshGifScale
import com.anisequel.domain.ui.RefreshGifSelection

/**
 * One immutable read of the appearance preferences, so the theme can apply them
 * in a single pass.
 *
 * Top-level rather than nested in [ThemePreferences] because it is the contract
 * the UI reads, not part of the DataStore plumbing that produces it.
 *
 * [isLoaded] is what makes the difference between "the user chose the light
 * theme" and "we have not read their choice yet" - and DataStore reports
 * both as the same value. Without it, every cold start for someone who
 * picked a non-default theme painted the whole app in the default one and
 * then repainted it, which is the flash that reads as a bug.
 */
data class ThemeSettings(
    val themeMode: ThemeMode,
    val useDynamicColor: Boolean,
    val paletteId: String = "anisequel",
    val motionStyle: MotionStyle = MotionStyle.DEFAULT,
    /** Motion studio's cover-flight curve, visual smoothness and UI open/close feel. */
    val motionStudio: MotionStudioSettings = MotionStudioSettings.DEFAULT,
    /**
     * The pull-to-refresh figure, app-wide. Defaults to the expressive morph:
     * it is the silhouette the loading indicator already speaks, so a fresh
     * install changes how refresh looks without changing its language.
     */
    val refreshAnimationStyle: RefreshAnimationStyle = RefreshAnimationStyle.DEFAULT,
    val refreshGifSelection: RefreshGifSelection? = null,
    val refreshGifScale: Float = RefreshGifScale.DEFAULT,
    val trueBlack: Boolean = false,
    val customColorHex: String? = null,
    /**
     * The switch: whether opening a title is allowed to recolour the app.
     *
     * This used to be the same flag as [animeThemeActive], and the two mean
     * different things now that the layer lives in memory. Keeping them apart
     * is what lets a reader say "yes, do this for every title" without that
     * also being a stored claim that a layer is on right now.
     */
    val animeThemeEnabled: Boolean = false,
    /**
     * True while an immersive layer is applied - a sheet is open, or a
     * temporary colour has not timed out yet. Never survives the process.
     */
    val animeThemeActive: Boolean = false,
    /** The applied layer's colour; null when [animeThemeActive] is false. */
    val animeThemeColorHex: String? = null,
    /**
     * The cover colour this feature persisted as [customColorHex], if any.
     * Null means the current accent is the reader's own pick.
     */
    val animeThemeRetainedColorHex: String? = null,
    /**
     * The artwork's second hue that came with [animeThemeRetainedColorHex].
     *
     * Null when the cover had no second hue worth using - a one-hue poster,
     * or a seed the quantizer read on its own. That is not "use the previous
     * title's accent": it means tertiary goes back to Material's rotation,
     * exactly as it did before this key existed.
     */
    val animeThemeRetainedAccentHex: String? = null,
    /**
     * The live layer's second hue, when the sheet found one. Never stored.
     */
    val animeThemeAccentHex: String? = null,
    /**
     * Whether the cover colour is *kept* as the app's accent once the sheet
     * closes. Read by the detail sheet when deciding whether to persist the
     * colour, and by [ThemePreferences.setAnimeThemeRetainColor] when the choice
     * changes mid-session. Off means the layer is on a timer instead.
     */
    val animeThemeRetainColor: Boolean = true,
    /**
     * How much of the retained colour's tinted scheme the background keeps.
     * Full by default, which is the colour the reader was looking at in the
     * sheet; Subtle keeps the accent and leaves the surfaces to the palette.
     */
    val retainedTint: RetainedTint = RetainedTint.DEFAULT,
    val animeThemeRevertDuration: Int = 300,
    val appBackgroundColor: String? = null,
    /**
     * Hide the system bars, off by default.
     *
     * The stored key lives in `ThemePreferences.Keys`: an absent key means the bars
     * stay, and only an explicit `true` - written by the switch - hides them.
     */
    val immersive: Boolean = false,
    /** Reading scale for every text style; see [ThemePreferences.setFontScale]. */
    val fontScale: Float = 1f,
    /** The imported font's file path, or null for the system face. */
    val customFontPath: String? = null,
    /** The optional bold file of a downloaded family, when it has one. */
    val customFontBoldPath: String? = null,
    /** The imported font's original file name, for Settings to name it by. */
    val customFontName: String? = null,
    /** The system face used when [customFontPath] is null. */
    val systemFont: SystemFont = SystemFont.FALLBACK,
    /** Scroll speed for titles that outgrow their row, in dp per second. */
    val titleScrollDpPerSecond: Float = DEFAULT_TITLE_SCROLL_DP_PER_SECOND,
    /**
     * The artwork behind the Info page, and how soft it is.
     *
     * Defaults are "banner, soft": the wide key visual is what makes the page
     * feel like the title it belongs to, and the blur keeps the card text
     * legible without removing the colour. Both are appearance choices, so
     * Reset appearance clears them with the rest of this class.
     */
    val infoBackdropSource: InfoBackdropSource = InfoBackdropSource.DEFAULT,
    val infoBackdropBlur: InfoBackdropBlur = InfoBackdropBlur.DEFAULT,
    val infoBackdropTint: InfoBackdropTint = InfoBackdropTint.DEFAULT,
    /**
     * Whether the title page draws the estimated-time-watched line.
     *
     * On by default because the estimate is part of what the page was built
     * to answer, and off is the reader's own choice in the page's appearance
     * editor - not a Settings page three screens away from the line it hides.
     */
    val showInfoWatchTime: Boolean = true,
    /** Subtle blur on Nova UI backdrops; off by default. */
    val novaBackdropBlur: Boolean = false,
    /** False only until the stored values have actually been read once. */
    val isLoaded: Boolean = false
) {
    /**
     * The retained cover colour, if it is allowed to drive the scheme now.
     *
     * The marker on its own is provenance: it records who wrote the accent,
     * and it outlives the switch being flipped so that turning the feature back
     * on does not need a title opened to find the colour again. Only these two
     * switches decide whether it may tint, which is why the resolution lives
     * here rather than at each of the four call sites (the theme, the preview
     * card, the palette/hue selection state and the reset button) - four copies
     * is how one of them ends up naming a colour the app is not drawing.
     */
    val retainedAnimeColorHex: String?
        get() = animeThemeRetainedColorHex?.takeIf {
            animeThemeEnabled && animeThemeRetainColor
        }

    /**
     * The retained hue that belongs to [retainedAnimeColorHex], under the
     * same gate.
     *
     * Gated with the colour rather than on its own: an accent has no meaning
     * without the seed it was sampled beside, and a marker left by a build
     * before the feature was switched off must not recolour tertiary.
     */
    val retainedAnimeAccentHex: String?
        get() = animeThemeRetainedAccentHex?.takeIf {
            animeThemeEnabled && animeThemeRetainColor
        }
}
