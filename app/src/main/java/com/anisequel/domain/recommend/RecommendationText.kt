package com.anisequel.domain.recommend

/**
 * The dataset's string conventions, in one place.
 *
 * The reference implementation (`src/tools.py` in `LeoRigasaki/Anime-dataset`)
 * stores genres and tags as a single delimited column, lowercases both sides
 * before comparing them, and counts shared *title words* to decide whether two
 * entries are the same franchise. Each of those is reproduced here so the engine
 * compares what the reference compares, and so the rules live somewhere a test
 * can reach without a CSV or a network call.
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
     * Reads one genre/tag column.
     *
     * The dataset writes these semicolon-separated from AniList and
     * comma-separated in the older MyAnimeList exports, and `_parse_genres`
     * picks the separator by which character is present. A value holding both
     * is split on the semicolon, which is also what the reference does.
     */
    fun parseList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val separator = if (raw.contains(';')) ';' else ','
        return raw.split(separator)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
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
