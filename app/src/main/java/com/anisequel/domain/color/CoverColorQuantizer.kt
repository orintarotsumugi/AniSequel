package com.anisequel.domain.color

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Picks a Material theme seed out of a cover image.
 *
 * This is the same shape as Material You's image pipeline, without the heavy
 * quantizer: the pixels are binned into a 5-bit-per-channel histogram (M3's
 * `QuantizerMap`), and the bins are ranked with M3's `Score` rules. The scoring
 * is what makes the result look like a designer chose it:
 *
 *  - **Chroma is rewarded**, but with diminishing returns above 48. A tiny neon
 *    logo cannot outrank a large, genuinely coloured region on chroma alone.
 *  - **Hue is rewarded by neighbourhood, not by the exact degree.** Each bin's
 *    score counts the population within 15 degrees either side of its hue, so a
 *    gradient (which would otherwise split into ten low-population bins) is
 *    treated as one region.
 *  - **Greys and near-greys are dropped** below chroma 5, which is what stops a
 *    black-and-white cover from producing a grey app. When nothing survives,
 *    the caller falls back to AniList's own colour rather than inventing one.
 *
 * The output is deliberately a single seed rather than a set of four swatches:
 * the tonal-palette builder derives secondary, tertiary, surfaces and outlines
 * from one hue, so handing it a small secondary swatch would only make the
 * scheme internally inconsistent.
 */
object CoverColorQuantizer {

    private data class ColorCandidate(
        val hct: Hct,
        val population: Int
    )

    private const val TARGET_CHROMA = 48.0
    private const val WEIGHT_PROPORTION = 0.7
    private const val WEIGHT_CHROMA_ABOVE = 0.3
    private const val WEIGHT_CHROMA_BELOW = 0.1
    private const val CUTOFF_CHROMA = 5.0
    private const val CUTOFF_EXCITED_PROPORTION = 0.01

    /** A second hue is only worth drawing if it is genuinely coloured and not tiny. */
    private const val ACCENT_MIN_CHROMA = 24.0
    private const val ACCENT_MIN_SHARE = 0.004

    /** How far the accent's hue must sit from the seed's before it is a second colour. */
    private const val ACCENT_MIN_HUE_DISTANCE = 40.0

    /**
     * How close two scores must be before population decides which colour won.
     *
     * Scores are sums of proportions and chroma terms, so two genuinely different
     * colours can land within floating-point noise of each other. The seed already
     * treated those as ties; the accent compared the doubles exactly, which let
     * the last bit of a division decide the second hue - and therefore the
     * tertiary palette - for two covers that were the same picture.
     */
    private const val SCORE_TIE_EPSILON = 1e-7

    private const val HCT_CACHE_ENTRIES = 2048

    private val hctCache = object : LinkedHashMap<Int, Hct>(1024, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Hct>?): Boolean =
            size > HCT_CACHE_ENTRIES
    }

    private fun hctOf(argb: Int): Hct = synchronized(hctCache) {
        hctCache[argb] ?: Hct.fromInt(argb).also { hctCache[argb] = it }
    }

    /**
     * Builds the complete cover palette from one histogram pass.
     *
     * The old repository asked for the seed and accent separately; both calls
     * quantized the same pixel array into the same 5-bit histogram. A cover is
     * sampled only once, so keep that histogram and score both roles from it.
     *
     * The bins are also converted to HCT once, here. Each conversion is a full
     * CAM16 solve, and a 96px cover can hold four thousand distinct bins: the
     * seed pass used to convert every one, then the accent pass converted the same
     * four thousand again, on the IO thread, for every new title opened.
     */
    fun paletteFrom(pixels: IntArray): CoverPalette? {
        val candidates = colorCandidates(quantize(pixels))
        val winner = scoreCandidates(candidates) ?: return null
        val seed = centroidArgb(candidates, winner.hct.hue, CUTOFF_CHROMA) ?: winner.hct.argb
        return CoverPalette(
            seed = seed,
            accent = accentCandidate(candidates, seed)
        )
    }

    /** The most suitable theme seed in [pixels], or null if the image is grey. */
    fun seedFrom(pixels: IntArray): Int? {
        val candidates = colorCandidates(quantize(pixels))
        val winner = scoreCandidates(candidates) ?: return null
        return centroidArgb(candidates, winner.hct.hue, CUTOFF_CHROMA) ?: winner.hct.argb
    }

    /**
     * A second, distinct hue in [pixels] - the colour a gradient pairs with the seed.
     *
     * The seed's own scoring is not reused here: it is built to pick the *most
     * representative* colour, so running it twice would confidently return the same
     * hue. This pass rewards chroma instead of population, requires a real region
     * rather than a one-pixel logo, and rejects anything within
     * [ACCENT_MIN_HUE_DISTANCE] of [seed] - a two-colour gradient needs two colours,
     * and a cover with only one hue has no second colour to give.
     */
    fun accentFrom(pixels: IntArray, seed: Int? = null): Int? =
        accentCandidate(colorCandidates(quantize(pixels)), seed)

    /** [accentFrom] with a hand-built histogram, so the scoring can be tested. */
    fun accent(histogram: Map<Int, Int>, seed: Int? = null): Int? =
        accentCandidate(colorCandidates(histogram), seed)

    /**
     * The accent among [candidates] - already converted - or null if there is none.
     *
     * Split from the pixel entry point so the seed pass and the accent pass can
     * share one conversion of each bin; see [paletteFrom].
     */
    private fun accentCandidate(candidates: List<ColorCandidate>, seed: Int?): Int? {
        val total = candidates.sumOf { it.population.toLong() }
        if (total <= 0L) return null
        // A fallback seed (AniList's colour) is often a grey. Grey has no hue, so
        // filtering by its HCT hue would silently reject every accent near that
        // arbitrary number. Only apply the distance rule to a seed with a real hue.
        val seedHue = seed?.let { hctOf(it) }
            ?.takeIf { it.chroma >= CUTOFF_CHROMA }
            ?.hue

        val eligible = candidates.filter { candidate ->
            val hct = candidate.hct
            hct.chroma >= ACCENT_MIN_CHROMA &&
                (seedHue == null || hueDistance(hct.hue, seedHue) >= ACCENT_MIN_HUE_DISTANCE)
        }
        if (eligible.isEmpty()) return null

        val neighbourhood = neighbourhoodPopulations(eligible)

        var best: ColorCandidate? = null
        var bestScore = -1.0
        for (candidate in eligible) {
            val share = neighbourhood[hueBucket(candidate.hct.hue)].toDouble() / total.toDouble()
            if (share < ACCENT_MIN_SHARE) continue

            val score = candidate.hct.chroma * sqrt(share)
            if (isBetter(score, candidate, bestScore, best)) {
                bestScore = score
                best = candidate
            }
        }
        val winner = best ?: return null
        return centroidArgb(eligible, winner.hct.hue, ACCENT_MIN_CHROMA) ?: winner.hct.argb
    }

    private fun neighbourhoodPopulations(candidates: List<ColorCandidate>): IntArray {
        val huePopulation = IntArray(360)
        for (candidate in candidates) {
            huePopulation[hueBucket(candidate.hct.hue)] += candidate.population
        }
        val neighbourhood = IntArray(360)
        for (hue in huePopulation.indices) {
            var sum = 0
            for (neighbour in hue - 15..hue + 15) {
                sum += huePopulation[sanitizeDegreesInt(neighbour)]
            }
            neighbourhood[hue] = sum
        }
        return neighbourhood
    }

    /**
     * The population-weighted centroid of the neighbourhood around [centreHue].
     *
     * Averaged in HCT, not in sRGB. Averaging red, green and blue channels moves
     * hue and saturation along the sRGB cube's curved surface: a wide gradient
     * smeared across neighbouring hues came back desaturated and pulled toward
     * whichever channel was numerically large, so the seed could sit a visible
     * step off the colour the eye saw. Hue is averaged on the circle (a weighted
     * vector sum), which also makes the wrap at 0/360 correct; chroma and tone
     * are linear in HCT, where an average keeps its perceptual meaning.
     */
    private fun centroidArgb(
        candidates: List<ColorCandidate>,
        centreHue: Double,
        minChroma: Double
    ): Int? {
        var weight = 0L
        var hueX = 0.0
        var hueY = 0.0
        var chromaSum = 0.0
        var toneSum = 0.0
        for (candidate in candidates) {
            val hct = candidate.hct
            if (hct.chroma < minChroma) continue
            if (hueDistance(hct.hue, centreHue) > 15.0) continue
            val population = candidate.population.toLong()
            val radians = hct.hue * PI / 180.0
            weight += population
            hueX += cos(radians) * population
            hueY += sin(radians) * population
            chromaSum += hct.chroma * population
            toneSum += hct.tone * population
        }
        if (weight <= 0L) return null
        val meanChroma = chromaSum / weight
        val meanTone = toneSum / weight
        if (meanChroma <= 0.0) return ColorMath.argbFromTone(meanTone)
        val meanHue = ColorMath.sanitizeDegrees(atan2(hueY, hueX) * 180.0 / PI)
        return Hct.from(meanHue, meanChroma, meanTone).argb
    }

    /** The shortest arc between two hues, in degrees. */
    private fun hueDistance(a: Double, b: Double): Double {
        val difference = abs(a - b) % 360.0
        return if (difference > 180.0) 360.0 - difference else difference
    }

    /**
     * Bins opaque pixels into 5 bits per channel.
     *
     * Transparency is skipped rather than composited onto white: a PNG cover with
     * a transparent border would otherwise contribute a large white region that
     * is not part of the artwork.
     */
    fun quantize(pixels: IntArray): Map<Int, Int> {
        val histogram = HashMap<Int, Int>(pixels.size.coerceAtMost(4096))
        for (pixel in pixels) {
            // `ushr` fills with zeros, so the top byte is already 0..255.
            val alpha = pixel ushr 24
            if (alpha < 0x80) continue
            val red = (pixel shr 16) and 0xFF
            val green = (pixel shr 8) and 0xFF
            val blue = pixel and 0xFF

            // 5 bits hold the colour; the low 3 are filled from the top so the
            // bin's representative value sits in the middle of its range rather
            // than at its darkest corner.
            val r = red shr 3
            val g = green shr 3
            val b = blue shr 3
            val quantized = (0xFF shl 24) or
                (((r shl 3) or (r shr 2)) shl 16) or
                (((g shl 3) or (g shr 2)) shl 8) or
                ((b shl 3) or (b shr 2))

            histogram[quantized] = (histogram[quantized] ?: 0) + 1
        }
        return histogram
    }

    /**
     * Ranks a histogram and returns the best seed.
     *
     * A port of `Score.score`, reduced to the one colour the app needs. Kept
     * separate from [quantize] so the scoring can be tested with a hand-built
     * histogram instead of a bitmap.
     */
    fun score(histogram: Map<Int, Int>): Int? {
        val candidates = colorCandidates(histogram)
        val winner = scoreCandidates(candidates) ?: return null
        return centroidArgb(candidates, winner.hct.hue, CUTOFF_CHROMA) ?: winner.hct.argb
    }

    /** [score] among bins that are already converted. */
    private fun scoreCandidates(all: List<ColorCandidate>): ColorCandidate? {
        // Greys must not reach the hue population: HCT gives an achromatic bin an
        // arbitrary hue (usually 0), so a large black-and-white margin inflated
        // excited[0] and could hand the seed to a coloured region near red that
        // the artwork barely contained. The same chroma cutoff bestCandidate
        // applies now filters the input too, as Material's Score does.
        val candidates = all.filter { it.hct.chroma >= CUTOFF_CHROMA }
        val excitedProportion = excitedProportions(candidates) ?: return null
        return bestCandidate(candidates, excitedProportion)
    }

    private fun colorCandidates(histogram: Map<Int, Int>): List<ColorCandidate> =
        histogram.mapNotNull { (argb, population) ->
            if (population <= 0) return@mapNotNull null
            ColorCandidate(hctOf(argb), population)
        }

    /** Builds the M3 neighbourhood score without making candidate ranking stateful. */
    private fun excitedProportions(candidates: List<ColorCandidate>): DoubleArray? {
        if (candidates.isEmpty()) return null

        val huePopulation = IntArray(360)
        for (candidate in candidates) {
            huePopulation[hueBucket(candidate.hct.hue)] += candidate.population
        }
        val populationSum = huePopulation.sum().toDouble()
        if (populationSum <= 0.0) return null

        val excited = DoubleArray(360)
        for (hue in huePopulation.indices) {
            val proportion = huePopulation[hue] / populationSum
            if (proportion == 0.0) continue
            for (neighbour in hue - 15..hue + 15) {
                excited[sanitizeDegreesInt(neighbour)] += proportion
            }
        }
        return excited
    }

    private fun bestCandidate(
        candidates: List<ColorCandidate>,
        excitedProportion: DoubleArray
    ): ColorCandidate? {
        var best: ColorCandidate? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (candidate in candidates) {
            val hct = candidate.hct
            if (hct.chroma < CUTOFF_CHROMA) continue
            // The same bucket function that built the population. Rounding here
            // while building used floor meant a hue of 20.6 read the excitation
            // centred on 21 and could pick up a neighbour's population - a small
            // error at the cutoff that changed which of two close hues won.
            val proportion = excitedProportion[hueBucket(hct.hue)]
            if (proportion <= CUTOFF_EXCITED_PROPORTION) continue

            val score = scoreCandidate(hct, proportion)
            if (isBetter(score, candidate, bestScore, best)) {
                bestScore = score
                best = candidate
            }
        }
        return best
    }

    private fun scoreCandidate(hct: Hct, proportion: Double): Double {
        val proportionScore = proportion * 100.0 * WEIGHT_PROPORTION
        val chromaWeight = if (hct.chroma < TARGET_CHROMA) {
            WEIGHT_CHROMA_BELOW
        } else {
            WEIGHT_CHROMA_ABOVE
        }
        return proportionScore + (hct.chroma - TARGET_CHROMA) * chromaWeight
    }

    /**
     * Equal scores use population and ARGB, never HashMap iteration order.
     *
     * "Equal" means within [SCORE_TIE_EPSILON], in both directions. The previous
     * version let *any* strictly larger double win immediately - a difference in
     * the last bit was enough - and only applied the epsilon when the candidate
     * was slightly worse, so population could promote a colour that had scored
     * lower but never demote one that had scored higher by the same amount.
     */
    private fun isBetter(
        score: Double,
        candidate: ColorCandidate,
        bestScore: Double,
        best: ColorCandidate?
    ): Boolean {
        if (best == null) return true
        if (score > bestScore + SCORE_TIE_EPSILON) return true
        if (abs(score - bestScore) > SCORE_TIE_EPSILON) return false
        return candidate.population > best.population ||
            (candidate.population == best.population && candidate.hct.argb < best.hct.argb)
    }

    /** The 360-bucket a hue belongs to, used identically on write and on read. */
    private fun hueBucket(hue: Double): Int =
        floor(hue).toInt().let { sanitizeDegreesInt(it) }

    private fun sanitizeDegreesInt(degrees: Int): Int {
        var value = degrees % 360
        if (value < 0) value += 360
        return value
    }
}
