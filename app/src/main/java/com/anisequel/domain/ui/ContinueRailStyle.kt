package com.anisequel.domain.ui

/**
 * How Home draws each card in the Continue Watching rail.
 *
 * The rail used to have one shape: a portrait cover with the title and progress
 * underneath. These styles answer how much of the card should be the artwork.
 * [POSTER] is the shipped layout and stays the default so an upgrade changes
 * nothing. [INSIDE] moves every line onto the cover itself, [WAVE] goes wide
 * with the Material 3 wavy progress line under the details, [CINEMA] lays the
 * text and the wavy line over the bottom of wide artwork, [GLASS] floats a
 * frosted info panel over its lower edge, and [SPLIT] puts the cover and the
 * details side by side.
 *
 * Stored by [storageValue] rather than ordinal, like every other interface
 * enum: reordering the entries must not silently repaint an install's rail, and
 * a value written by a newer build falls back to the poster layout.
 */
enum class ContinueRailStyle(
    val storageValue: String,
    val displayName: String,
    val blurb: String
) {
    POSTER(
        storageValue = "poster",
        displayName = "Poster",
        blurb = "A portrait cover with the episode, title and progress underneath."
    ),
    INSIDE(
        storageValue = "inside",
        displayName = "Inside card",
        blurb = "Everything on the cover: episode, title, what is left and a progress line inside the poster."
    ),
    WAVE(
        storageValue = "wave",
        displayName = "Wave",
        blurb = "A wide card with a Material 3 wavy progress line under the details."
    ),
    CINEMA(
        storageValue = "cinema",
        displayName = "Cinema",
        blurb = "Wide artwork with the title and a wavy progress line over the bottom edge."
    ),
    GLASS(
        storageValue = "glass",
        displayName = "Glass",
        blurb = "A portrait cover with a frosted info panel floating over its lower edge."
    ),
    SPLIT(
        storageValue = "split",
        displayName = "Split",
        blurb = "A horizontal card with the cover on the left and the details beside it."
    );

    companion object {
        val DEFAULT = POSTER

        fun fromStorage(value: String?): ContinueRailStyle =
            entries.firstOrNull { it.storageValue == value } ?: DEFAULT
    }
}
