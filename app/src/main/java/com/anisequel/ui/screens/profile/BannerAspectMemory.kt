package com.anisequel.ui.screens.profile

import androidx.compose.ui.geometry.Size

/**
 * The last measured size of every banner this process has drawn, keyed by URL.
 *
 * [ProfileHeaderCard] sizes the header from the picture itself, and the picture's
 * dimensions are only known once it has been decoded - so the first frame of
 * every open used the landscape placeholder and the header settled into its real
 * height a moment later. That animation is right for a banner the reader has
 * never seen; it is noise on the tenth visit to a profile whose banner has been
 * on disk since the first, and it is the "header jumps on open" the measurement
 * exists to avoid.
 *
 * Bounded and in-memory on purpose: this is a layout hint, not cache worth a file.
 * Twenty-four entries are more banners than a session moves between, and a wrong
 * or missing hint costs exactly one animation.
 *
 * Split out of `ProfileHeaderCard.kt` so the header stays under the repository's
 * 900-line ceiling while this hint keeps one job of its own.
 */
internal object BannerAspectMemory {

    internal const val MAX_ENTRIES = 24

    private val sizes = object : LinkedHashMap<String, Size>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Size>?): Boolean =
            size > MAX_ENTRIES
    }

    /** The size measured for [url], or null if this process has never seen it. */
    @Synchronized
    fun of(url: String?): Size? = url?.let(sizes::get)

    /**
     * Records what [url] measured.
     *
     * An unusable measurement is not stored: `PannableBackdrop` reports `Size.Zero`
     * for a banner whose intrinsic size it could not read (an SVG, some animated
     * formats), and remembering that would size the header to the placeholder
     * forever.
     */
    @Synchronized
    fun remember(url: String?, size: Size) {
        if (url == null) return
        if (size.width.isNaN() || size.height.isNaN()) return
        if (size.width <= 0f || size.height <= 0f) return
        sizes[url] = size
    }

    /** Empties the memory. Tests only. */
    @Synchronized
    internal fun clear() {
        sizes.clear()
    }
}
