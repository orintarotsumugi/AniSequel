package com.anisequel.domain.ui

import java.util.Locale

sealed interface RefreshGifSelection {

    data object Imported : RefreshGifSelection

    data class Asset(val name: String) : RefreshGifSelection

    companion object {

        private const val IMPORTED_VALUE = "imported"
        private const val ASSET_PREFIX = "asset:"

        /**
         * The bundled figure shipped as `wagri.gif` before its rename.
         * Selections already stored under that name must keep resolving:
         * the rename changed the asset, not anybody's pick, and decoding
         * the old spelling onto the new file is what stops every existing
         * Waguri pick silently falling back to the morph.
         */
        private const val LEGACY_WAGRI_NAME = "wagri.gif"
        private const val WAGURI_NAME = "waguri.gif"

        fun decode(storage: String?): RefreshGifSelection? = when {
            storage == IMPORTED_VALUE -> Imported
            storage?.startsWith(ASSET_PREFIX) == true ->
                storage.removePrefix(ASSET_PREFIX).takeIf { it.isNotBlank() }?.let { stored ->
                    Asset(if (stored.equals(LEGACY_WAGRI_NAME, ignoreCase = true)) WAGURI_NAME else stored)
                }
            else -> null
        }

        fun encode(selection: RefreshGifSelection): String = when (selection) {
            Imported -> IMPORTED_VALUE
            is Asset -> ASSET_PREFIX + selection.name
        }
    }
}

/**
 * Whether the pull-to-refresh pill should play the custom GIF right now.
 *
 * Every "no" falls back to the still morph figure, by design: no GIF chosen
 * (the style can be picked before a file exists), the app in the background
 * (an animation nobody sees still costs frames), and Instant motion (which
 * means "nothing animates" everywhere else in the app — a GIF playing under
 * Instant would be the one exception, and an exception nobody asked for).
 * Pure so the whole fallback matrix is testable without a composition.
 */
internal fun shouldPlayCustomGif(
    selection: RefreshGifSelection?,
    resumed: Boolean,
    instantMotion: Boolean
): Boolean = selection != null && resumed && !instantMotion

/**
 * The row label for a bundled GIF file: `cat-spin.gif` reads "Cat spin".
 * A name that is nothing but separators (or empty) falls back to the raw
 * file name rather than an empty row.
 */
internal fun bundledGifLabel(name: String): String =
    (if (name.endsWith(".gif", ignoreCase = true)) name.dropLast(4) else name)
        .replace('_', ' ')
        .replace('-', ' ')
        .trim()
        .ifBlank { name }
        // Locale.ROOT: the default-locale fold turns a leading "i" into a
        // dotted capital on a Turkish device, which is how a file named
        // "iris.gif" used to label its chip "İris".
        .replaceFirstChar { it.uppercase(Locale.ROOT) }

object RefreshGifScale {

    const val MIN = 0.4f
    const val MAX = 1f
    const val DEFAULT = 0.9f

    fun clamp(value: Float): Float =
        if (value.isNaN() || value.isInfinite()) DEFAULT else value.coerceIn(MIN, MAX)
}
