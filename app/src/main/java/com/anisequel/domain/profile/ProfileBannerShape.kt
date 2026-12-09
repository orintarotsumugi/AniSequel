package com.anisequel.domain.profile

/**
 * The shape of the picture at the top of a profile.
 *
 * AniList banners are whatever the owner uploaded - a 16:9 key visual, a square
 * avatar-like crop, a vertical illustration - and the profile header used to be one
 * fixed height for all of them, so every picture that was not close to that height
 * was cropped to its middle band. [ADAPT] is the default and gives the banner the
 * picture's own ratio; the other three are the reader's override when the automatic
 * answer is not the one they want.
 *
 * [storageValue] is the preferences key and stays stable across a rename of the
 * label, for the same reason [ProfileSection] has one.
 */
enum class ProfileBannerShape(val storageValue: String, val displayName: String) {
    /**
     * The banner container takes the picture's own ratio, unclamped: a panorama
     * is a short header, a vertical upload is a tall one, and the shape on screen
     * is the shape that was uploaded.
     */
    ADAPT("adapt", "Adapt"),
    LANDSCAPE("landscape", "Landscape"),
    SQUARE("square", "Square"),
    PORTRAIT("portrait", "Portrait");

    /**
     * The width-to-height ratio this shape asks for.
     *
     * For [ADAPT] this is only the placeholder answered before the picture has
     * decoded; the drawn ratio comes from the picture itself (see
     * [ProfileBannerSizing.aspectFor]).
     */
    val aspect: Float
        get() = when (this) {
            ADAPT -> ProfileBannerSizing.LANDSCAPE
            LANDSCAPE -> ProfileBannerSizing.LANDSCAPE
            SQUARE -> ProfileBannerSizing.SQUARE
            PORTRAIT -> ProfileBannerSizing.PORTRAIT
        }

    companion object {
        val DEFAULT = ADAPT

        /** Unknown or missing storage is [DEFAULT], never an error. */
        fun fromStorage(value: String?): ProfileBannerShape =
            entries.firstOrNull { it.storageValue == value } ?: DEFAULT
    }
}

/**
 * How tall the profile banner is, from the shape and the picture it is drawing.
 *
 * Pure, and in the domain layer, because it is the whole of the "adapt to the
 * banner" decision: the composable measures a width and an image, and this answers
 * with a height.
 *
 * ## Why there are no clamps any more
 *
 * This object used to clamp the adaptive ratio to 0.72..2.4 and the height to
 * 200..640dp, on the theory that a header must stay a usable shape. In practice
 * the common case - an ordinary 4:1 AniList banner - was coerced to 2.4:1 and
 * then floored to exactly 200dp at every phone width, which is a fixed height
 * wearing an adaptive costume: Adapt changed nothing for the pictures most
 * profiles actually have, and silently cropped both ends of the size range.
 * The reader who picks Adapt is asking for the picture's own proportions;
 * the presets are the answer for readers who want a bounded shape instead.
 * Height is therefore `width / aspect` for every shape, at every width, and
 * the only fallback left is [FALLBACK_HEIGHT_DP] for the frame where the width
 * or the ratio is not measured yet.
 */
object ProfileBannerSizing {

    /** 16:9, the shape most banners are uploaded at and the one the presets name. */
    const val LANDSCAPE = 16f / 9f
    const val SQUARE = 1f
    /** 4:5 - a portrait crop, the shape a phone photograph of cover art usually is. */
    const val PORTRAIT = 4f / 5f

    /**
     * The height answered while the width or the ratio is unmeasured - the first
     * frame, before layout knows the column or the picture has decoded. It is a
     * landscape banner on a phone width, chosen so the placeholder frame is
     * already header-shaped; it is never applied to a measured picture.
     */
    const val FALLBACK_HEIGHT_DP = 200f

    /**
     * The ratio to draw [shape] at, given the picture's own pixel size.
     *
     * [ADAPT] answers with the picture's decoded ratio exactly as measured - a
     * 4000x1000 upload draws at 4:1, a 1000x4000 at 1:4. [imageWidth] and
     * [imageHeight] may be zero before the image loads, and may be NaN for a
     * format whose intrinsic size the painter does not know - both answer with
     * the landscape ratio, which is the "nothing measured yet" shape rather
     * than a divide that would poison the layout.
     */
    fun aspectFor(
        shape: ProfileBannerShape,
        imageWidth: Float = 0f,
        imageHeight: Float = 0f
    ): Float {
        if (shape != ProfileBannerShape.ADAPT) return shape.aspect
        if (imageWidth <= 0f || imageHeight <= 0f) return LANDSCAPE
        val measured = imageWidth / imageHeight
        if (!measured.isFinite() || measured <= 0f) return LANDSCAPE
        return measured
    }

    /**
     * The banner's height in dp for a container [widthDp] wide at [aspect].
     *
     * Deliberately unclamped: the container must be exactly `width / aspect` or
     * the drawn ratio depends on the width it happens to be measured at - the
     * SQUARE preset stop being square on a small screen was that bug's earlier
     * form. An unmeasured width or ratio answers [FALLBACK_HEIGHT_DP].
     */
    fun heightDp(widthDp: Float, aspect: Float): Float {
        if (widthDp <= 0f || !widthDp.isFinite()) return FALLBACK_HEIGHT_DP
        if (aspect <= 0f || !aspect.isFinite()) return FALLBACK_HEIGHT_DP
        return widthDp / aspect
    }
}
