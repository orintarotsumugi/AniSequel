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
     * The banner container follows the picture's own ratio, softened at the
     * extremes: a panorama is a short header and a vertical upload is a tall
     * one, but neither becomes a sliver or a tower, because past the knees the
     * ratio is compressed instead of passed through (see
     * [ProfileBannerSizing.adaptedHeightDp]). This is the default, so every
     * profile adapts on its own picture without the reader picking anything.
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
 * ## Why the bounds are soft, in log space, and only for Adapt
 *
 * This object has now been wrong twice, in opposite directions. The first
 * version hard-clamped the adaptive ratio to 0.72..2.4 and the height to
 * 200..640dp: the common case, an ordinary 4:1 AniList banner, was coerced to
 * 2.4:1 and floored to exactly 200dp at every phone width - a fixed height
 * wearing an adaptive costume, unchanged for the pictures most profiles have.
 * The second version removed every clamp, which traded the costume for the
 * extremes: that same 4:1 banner became a 90dp sliver the avatar hung off,
 * and a 1:4 vertical upload became a 2,560dp tower on a tablet - the shape
 * was honest and the page was unusable.
 *
 * Adapt's answer now is a soft knee, applied twice and always in log space so
 * a ratio and its reciprocal are treated symmetrically: inside the knees the
 * picture's own ratio passes through untouched (a 16:9 at 360dp is exactly
 * 202.5dp tall, as it always was); past a knee, the *excess* in log space is
 * compressed rather than cut or kept. There is no cliff where one more pixel
 * of upload height flips the crop, no fixed height in disguise - a 6:1
 * panorama is still wider and shorter than a 4:1 one, just diminishingly so -
 * and no upload can become a sliver or a tower, because the second knee
 * bounds the height itself as a fraction of the width it is drawn in.
 *
 * The presets stay exact on purpose: a reader who picks Square is asking for
 * a square at every width, and height is `width / aspect` for them with no
 * knees at all (see [heightDp]). The only other fallback left is
 * [FALLBACK_HEIGHT_DP], for the frame where the width is not measured yet.
 */
object ProfileBannerSizing {

    /** 16:9, the shape most banners are uploaded at and the one the presets name. */
    const val LANDSCAPE = 16f / 9f
    const val SQUARE = 1f
    /** 4:5 - a portrait crop, the shape a phone photograph of cover art usually is. */
    const val PORTRAIT = 4f / 5f

    /**
     * The widest and tallest ratios Adapt passes through untouched.
     *
     * 3:1 is above every ordinary banner (AniList's own uploads run near 4:1
     * at the very widest) and 4:5 is the portrait preset's ratio - past either,
     * the excess is compressed, never cut, so a wider upload is still drawn
     * wider. See the object KDoc for why the knee is soft.
     */
    const val ADAPT_MAX_ASPECT = 3f
    const val ADAPT_MIN_ASPECT = PORTRAIT

    /**
     * How much of the log-space excess past an aspect knee survives.
     *
     * 0.22 keeps the ordering obvious - 4:1 draws wider than 3:1, 1:4 taller
     * than 4:5 - while making the extremes asymptotal: a 21:9 upload and a
     * 6:1 upload land within a few dp of each other instead of one being
     * twice the other's sliver.
     */
    const val ADAPT_ASPECT_COMPRESSION = 0.22f

    /**
     * The height Adapt aims to stay between, as a fraction of the drawn width.
     *
     * Fractions rather than dp: a phone and a tablet get the same *proportioned*
     * header, where an absolute 200..640dp window made the phone's banner a
     * tower it had to scroll past and the tablet's a postage stamp. The bounds
     * are knees, not walls - see [ADAPT_HEIGHT_COMPRESSION].
     */
    const val ADAPT_MIN_HEIGHT_FRACTION = 0.34f
    const val ADAPT_MAX_HEIGHT_FRACTION = 1.15f

    /**
     * How much of the log-space excess past a height knee survives: a 1:4
     * upload still draws taller than a 4:5 one, but at 360dp wide it settles
     * near 460dp instead of the 1,440dp its ratio asks for - most of the
     * picture shown, none of the page surrendered to it.
     */
    const val ADAPT_HEIGHT_COMPRESSION = 0.30f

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
     * The presets answer with their own exact ratio and ignore the picture.
     * [ProfileBannerShape.ADAPT] answers with the picture's decoded ratio run
     * through the aspect knee - untouched between [ADAPT_MIN_ASPECT] and
     * [ADAPT_MAX_ASPECT], compressed past them - so 3:2 draws at 3:2 and 4:1
     * draws a little narrower than 4:1 rather than at a clamped 3:1.
     * [imageWidth] and [imageHeight] may be zero before the image loads, and
     * may be NaN for a format whose intrinsic size the painter does not know -
     * both answer with the landscape ratio, which is the "nothing measured
     * yet" shape rather than a divide that would poison the layout.
     *
     * Height needs the width as well - the height knee is a fraction of it -
     * so the header asks [adaptedHeightDp] for the drawn height and this
     * stays the width-free half of the same rule.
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
        return softBoundedAspect(measured)
    }

    /**
     * The height in dp Adapt actually draws, at a container [widthDp] wide.
     *
     * The presets are exact - `width / aspect`, through [heightDp], at every
     * width. Adapt starts from the picture's softened ratio and then softens
     * the height itself against the width fractions, which is the second knee
     * and the one that keeps a vertical upload from taking the whole screen:
     * inside both knees the answer is the picture's own `width / aspect` to
     * the dp, and past them it bends instead of breaking. An unmeasured width
     * answers [FALLBACK_HEIGHT_DP], as [heightDp] does.
     */
    fun adaptedHeightDp(
        shape: ProfileBannerShape,
        widthDp: Float,
        imageWidth: Float = 0f,
        imageHeight: Float = 0f
    ): Float {
        if (widthDp <= 0f || !widthDp.isFinite()) return FALLBACK_HEIGHT_DP
        val aspect = aspectFor(shape, imageWidth, imageHeight)
        val raw = heightDp(widthDp, aspect)
        if (shape != ProfileBannerShape.ADAPT) return raw
        val minHeight = widthDp * ADAPT_MIN_HEIGHT_FRACTION
        val maxHeight = widthDp * ADAPT_MAX_HEIGHT_FRACTION
        return softBoundedHeight(rawHeight = raw, minHeight = minHeight, maxHeight = maxHeight)
    }

    /**
     * The picture's ratio with the aspect knees applied: identity inside
     * [[ADAPT_MIN_ASPECT], [ADAPT_MAX_ASPECT]], log-compressed outside.
     * Continuous at both knees by construction - the compression multiplies
     * only the excess, which is zero at the knee itself.
     */
    private fun softBoundedAspect(measured: Float): Float {
        val softened = softClampLog(
            value = kotlin.math.ln(measured),
            minLog = kotlin.math.ln(ADAPT_MIN_ASPECT),
            maxLog = kotlin.math.ln(ADAPT_MAX_ASPECT),
            compression = ADAPT_ASPECT_COMPRESSION
        )
        return kotlin.math.exp(softened)
    }

    /** The height twin of [softBoundedAspect], against the width fractions. */
    private fun softBoundedHeight(rawHeight: Float, minHeight: Float, maxHeight: Float): Float {
        val softened = softClampLog(
            value = kotlin.math.ln(rawHeight),
            minLog = kotlin.math.ln(minHeight),
            maxLog = kotlin.math.ln(maxHeight),
            compression = ADAPT_HEIGHT_COMPRESSION
        )
        return kotlin.math.exp(softened)
    }

    /**
     * Identity inside `[minLog, maxLog]`; past either end, the knee plus the
     * excess scaled by [compression]. In log space because a ratio of 4 and
     * a ratio of 1/4 are the same distance from square, and a height twice
     * the cap should bend the same way a height half the floor does.
     */
    private fun softClampLog(
        value: Float,
        minLog: Float,
        maxLog: Float,
        compression: Float
    ): Float = when {
        value < minLog -> minLog + (value - minLog) * compression
        value > maxLog -> maxLog + (value - maxLog) * compression
        else -> value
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
