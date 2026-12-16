package com.anisequel.domain.ui

/**
 * How a pull-to-refresh is drawn, app-wide.
 *
 * One choice rather than a per-screen one: a list that rolls a cookie into
 * place and the next list that spins an arrow would read as two apps sharing
 * a launcher, and the reader chose a feel for the app, not for a page. Every
 * figure is a silhouette from Material 3's own shape set (`MaterialShapes`),
 * drawn through the same `writeSilhouette` the empty-state orb uses - morph,
 * sunny, cookie, flower, clover, heart, gem, boom, clamshell, ghost, bun,
 * puffy, fan and arch - and each has its own motion in `FigureTempo`, so two
 * of them are never the same picture with a different outline.
 *
 * The three pixel characters (cat, dog, ball) are gone: they were the only
 * figures not built from the Material shape library, and the request was to
 * dress every choice in Material's shapes. Existing installs that had one
 * stored fall back to [DEFAULT] through `fromStorage`, which is the same
 * forward-compatibility rule every other value follows.
 *
 * The refreshing motion is Material 3's loading-indicator motion rather than a
 * private loop: a morph step every 650ms with a low-damping spring, a quarter
 * turn wound on at each step, and a slow global rotation underneath - see
 * `RefreshFigureMotion`.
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
        blurb = "Material's own loading-indicator shapes melt from one " +
            "silhouette into the next as you pull and keep morphing while the " +
            "page refreshes."
    ),
    SUNNY(
        storageValue = "sunny",
        displayName = "Sunny",
        blurb = "A little sun turns with your pull and keeps turning while the " +
            "page refreshes."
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
            "while the page refreshes."
    ),
    CLAMSHELL(
        storageValue = "clamshell",
        displayName = "Clamshell",
        blurb = "A fan-shell shape opens with the pull and turns through the " +
            "refresh."
    ),
    GHOST(
        storageValue = "ghost",
        displayName = "Ghost",
        blurb = "A friendly ghost silhouette floats up with the pull and " +
            "bobs while the page refreshes."
    ),
    BUN(
        storageValue = "bun",
        displayName = "Bun",
        blurb = "A soft bun rolls in with the pull and kneads its way through " +
            "the refresh."
    ),
    PUFFY(
        storageValue = "puffy",
        displayName = "Puffy",
        blurb = "A puffy cloud puff breathes open with the pull and pulses " +
            "while the page refreshes."
    ),
    FAN(
        storageValue = "fan",
        displayName = "Fan",
        blurb = "A folding fan shape sweeps open as you pull and turns through " +
            "the refresh."
    ),
    ARCH(
        storageValue = "arch",
        displayName = "Arch",
        blurb = "A rounded arch rises with your pull and sways through the " +
            "refresh."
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
