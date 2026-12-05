package com.anisequel.domain.recommend

/**
 * The string conventions the recommendation rules share.
 *
 * AniList returns genres and tags in its own casing ("Sci-Fi", "Mahou Shoujo"),
 * while candidate and target may disagree about whitespace or case. Comparing
 * both sides through one normaliser is what makes those matches reliable, and
 * the same normaliser feeds the sequel title-word heuristic. Keeping it here
 * means a rule that runs on a JVM test needs no Android types.
 */
object RecommendationText {

    /** Python's bare `str.split()` collapses runs of whitespace; this does too. */
    private val WHITESPACE = Regex("\\s+")

    /** Case and surrounding whitespace are the only differences the reference ignores. */
    fun normalize(value: String): String = value.trim().lowercase()

    /** Normalises a list into a set, dropping blanks and exact duplicates. */
    fun normalizeAll(values: Iterable<String>): Set<String> {
        val normalized = LinkedHashSet<String>()
        for (value in values) {
            val candidate = normalize(value)
            if (candidate.isNotEmpty()) normalized.add(candidate)
        }
        return normalized
    }

    /**
     * The words the sequel heuristic compares.
     *
     * The reference takes `str(title).lower().split()`, so punctuation stays
     * attached to its word ("Leveling," is not "Leveling") and the comparison is
     * deliberately crude. Being stricter here would stop excluding titles the
     * reference excludes, which is a behaviour change, not a tidy-up.
     */
    fun titleWords(title: String?): Set<String> {
        if (title.isNullOrBlank()) return emptySet()
        return title.lowercase()
            .split(WHITESPACE)
            .filter { it.isNotEmpty() }
            .toSet()
    }

    /**
     * Rounds a percentage the way the reference prints it: one decimal place.
     *
     * The threshold in the engine is applied to the *unrounded* fraction, exactly
     * as `overall_similarity > 0.3` does, so a 30.04% match survives while the
     * card still says 30%.
     */
    fun roundPercentage(percentage: Double): Double =
        kotlin.math.round(percentage * 10.0) / 10.0

    /** "87.5%" / "75%", never "87.50000000000001%". */
    fun formatPercentage(percentage: Double): String {
        val rounded = roundPercentage(percentage)
        val whole = rounded.toLong()
        return if (rounded == whole.toDouble()) "$whole%" else "$rounded%"
    }
}
