package com.anisequel.domain.ui

/**
 * How a pull-to-refresh is drawn, app-wide.
 *
 * One choice rather than a per-screen one: a list that rolls a cookie into
 * place and the next list that spins an arrow would read as two apps sharing
 * a launcher, and the reader chose a feel for the app, not for a page. The
 * eight expressive shapes are drawn from the same Material shape library the
 * empty-state orb morphs between - morph, sunny, cookie, flower, clover,
 * heart, gem and boom - and each has its own motion in `FigureTempo`, so two
 * of them are never the same picture with a different outline. The three
 * former pixel characters are Material 3 shapes too (Bun, Puffy and
 * PixelCircle) and keep their historical `pixel_*` storage keys so existing
 * installs keep their pick.
 *
 * Stored by [storageValue] rather than ordinal, for the same reason every
 * other interface enum is: reordering the entries must not silently change
 * an install's indicator, and a value written by a newer build (or a
 * hand-edited preferences file) falls back to [DEFAULT] instead of
 * crashing - the same rule `ProgressBarStyle.fromStorage` documents.
 */
enum class RefreshAnimationStyle(
    val storageValue: String,
    val displayName: String,
    val blurb: String
) {
    MORPH(
        storageValue = "morph",
        displayName = "Morph",
        blurb = "The shape melts from one expressive silhouette into the next " +
            "as you pull, and settles back when the refresh lands."
    ),
    SUNNY(
        storageValue = "sunny",
        displayName = "Sunny",
        blurb = "A little sun-face turns with your pull and keeps glowing " +
            "while the page refreshes."
    ),
    COOKIE(
        storageValue = "cookie",
        displayName = "Cookie",
        blurb = "A four-sided cookie rolls in with three bright sprinkles and " +
            "rocks to rest while the page refreshes."
    ),
    FLOWER(
        storageValue = "flower",
        displayName = "Flower",
        blurb = "Petals open as the pull grows - the harder you pull, the " +
            "fuller the bloom."
    ),
    CLOVER(
        storageValue = "clover",
        displayName = "Clover",
        blurb = "A four-leaf clover turns with your pull and hops a little on " +
            "every turn while the page refreshes."
    ),
    HEART(
        storageValue = "heart",
        displayName = "Heart",
        blurb = "A heart grows with the pull and beats twice a loop while the " +
            "page refreshes - it never spins."
    ),
    GEM(
        storageValue = "gem",
        displayName = "Gem",
        blurb = "A faceted gem turns with the pull, its cut edges catching a " +
            "glint on every refresh."
    ),
    BOOM(
        storageValue = "boom",
        displayName = "Boom",
        blurb = "A soft burst that turns with the pull and flashes its rays " +
            "white while the page refreshes."
    ),
    PIXEL_CAT(
        storageValue = "pixel_cat",
        displayName = "Cat",
        blurb = "Material's Bun shape turns with your pull and breathes " +
            "while your lists refresh."
    ),
    PIXEL_DOG(
        storageValue = "pixel_dog",
        displayName = "Dog",
        blurb = "Material's Puffy shape hops in with the pull and settles " +
            "into a happy bounce during refresh."
    ),
    PIXEL_BALL(
        storageValue = "pixel_ball",
        displayName = "Ball",
        blurb = "Material's PixelCircle shape rolls in with the pull and " +
            "keeps turning while the page refreshes."
    ),
    CUSTOM_GIF(
        storageValue = "custom_gif",
        displayName = "My GIF",
        blurb = "Your own animated GIF, shrunk to fit inside the same pill " +
            "every figure rides in - as small or as large as you set it below."
    );

    companion object {
        /** The shipped indicator's replacement: the morph the loader already uses. */
        val DEFAULT = MORPH

        fun fromStorage(value: String?): RefreshAnimationStyle =
            entries.firstOrNull { it.storageValue == value } ?: DEFAULT
    }
}
