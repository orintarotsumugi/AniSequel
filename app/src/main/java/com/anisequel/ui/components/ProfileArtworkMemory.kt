/*
 * Adapted from Dantotsu (https://github.com/itsmechinmoy/Dantotsu) by
 * itsmechinmoy (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-20: added a bounded in-memory painter cache so profile
 * avatar and banner artwork survives the composition being disposed by tab
 * switching and lazy-list recycling. Dantotsu's ProfileHeader keeps its Glide
 * ImageView alive across tab changes; AniSequel's Compose header is recreated,
 * so the last successfully drawn painter is retained per artwork key and used
 * as the placeholder while Coil revalidates. No Dantotsu code was copied.
 */

package com.anisequel.ui.components

import androidx.compose.ui.graphics.painter.Painter

/**
 * The last successfully drawn painter for each profile avatar and banner.
 *
 * ## Why this exists next to Coil's memory cache
 *
 * Coil already retains decoded bitmaps, but `AsyncImage` starts every new
 * composition in its loading state and only hands the cached bitmap back on a
 * later frame. The profile header is the first item of a `LazyColumn` inside a
 * tab `AnimatedContent`, so switching tabs or scrolling the header away
 * disposes it; coming back used to show the placeholder or the fallback
 * gradient for a frame and then fade the picture in - the "it loads every
 * time" complaint. Keeping the painter itself lets the next composition draw
 * the real picture on its first frame while Coil confirms or refreshes it.
 *
 * Bounded and memory-only on purpose: this is a paint shortcut, not a cache
 * worth a file. A handful of profile artworks covers a session, and evicting
 * the oldest costs only one placeholder frame. Keys are distinct per role and
 * URL so the 36dp navigation avatar cannot stand in for the 92dp header
 * portrait and the banner's own resolution stays separate.
 */
internal object ProfileArtworkMemory {

    internal const val MAX_ENTRIES = 12

    private val painters = object : LinkedHashMap<String, Painter>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Painter>?): Boolean =
            size > MAX_ENTRIES
    }

    /** The painter last drawn for [key], or null if this process has not seen it. */
    @Synchronized
    fun painter(key: String): Painter? = painters[key]

    /** Records the painter Coil just drew for [key]. */
    @Synchronized
    fun remember(key: String, painter: Painter) {
        painters[key] = painter
    }

    /** Empties the memory. Tests only. */
    @Synchronized
    internal fun clear() {
        painters.clear()
    }
}
