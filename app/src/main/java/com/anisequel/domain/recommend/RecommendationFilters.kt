package com.anisequel.domain.recommend

/**
 * One narrowing category, for the "Clear" action beside its heading.
 *
 * A named category rather than a lambda per section: the screen can then say
 * `Clear` next to Format and mean *only* Format, instead of clearing every filter
 * and calling it a tidy-up.
 */
enum class RecommendationFilterCategory {
    TYPES,
    SOURCES,
    SEASONS,
    YEARS,
    STUDIOS,
    STATUSES,
    COUNTRIES,
    RATINGS,
    DATA_SOURCES,
    POPULARITY
}

/**
 * Everything the reader narrowed the dataset by, before similarity is measured.
 *
 * ## Matching rules
 *
 * Within one category the selections are OR-ed ("Action **or** Comedy"), and
 * between categories they are AND-ed ("an Action-or-Comedy TV series from
 * 2020"). That is the rule the filter sheet states in its subtitles, so the
 * object that enforces it is the one place a reader could catch it disagreeing.
 *
 * Exclusions are separate sets rather than a flag on an included value: a tag can
 * be required in one profile and forbidden in the next, and a single
 * `Set<Pair<String, Boolean>>` would make "include Action" and "exclude Action"
 * mutually exclusive in the same profile.
 *
 * ## Adult content is not here
 *
 * There is deliberately no `includeAdult`. The reference function defaults
 * `include_adult=True`; AniSequel does not carry that default, so the exclusion
 * belongs to [RecommendationEngine] where no caller can switch it off.
 *
 * Case and surrounding whitespace are ignored, matching the dataset's own
 * normalisation.
 */
data class RecommendationFilters(
    val includeGenres: Set<String> = emptySet(),
    val excludeGenres: Set<String> = emptySet(),
    val includeTags: Set<String> = emptySet(),
    val excludeTags: Set<String> = emptySet(),
    val types: Set<String> = emptySet(),
    /** Source *material*: MANGA, LIGHT_NOVEL, ORIGINAL… */
    val sources: Set<String> = emptySet(),
    val seasons: Set<String> = emptySet(),
    val years: Set<Int> = emptySet(),
    val studios: Set<String> = emptySet(),
    val statuses: Set<String> = emptySet(),
    val countries: Set<String> = emptySet(),
    val ratings: Set<String> = emptySet(),
    /** Which provider collected the row (`data_source`), not its source material. */
    val dataSources: Set<String> = emptySet(),
    /** Floor on the dataset's 0–100 score. Null leaves it to the settings' floor. */
    val minScore: Double? = null,
    val minPopularity: Int? = null,
    val maxPopularity: Int? = null
) {

    /** Whether anything is narrowing the dataset at all. */
    val isActive: Boolean
        get() = includeGenres.isNotEmpty() || excludeGenres.isNotEmpty() ||
            includeTags.isNotEmpty() || excludeTags.isNotEmpty() ||
            types.isNotEmpty() || sources.isNotEmpty() || seasons.isNotEmpty() ||
            years.isNotEmpty() || studios.isNotEmpty() || statuses.isNotEmpty() ||
            countries.isNotEmpty() || ratings.isNotEmpty() || dataSources.isNotEmpty() ||
            minScore != null || minPopularity != null || maxPopularity != null

    /** Every category back to "no opinion". */
    fun cleared(): RecommendationFilters = RecommendationFilters()

    /** Clears exactly one category, leaving the rest of the profile alone. */
    fun cleared(category: RecommendationFilterCategory): RecommendationFilters = when (category) {
        RecommendationFilterCategory.TYPES -> copy(types = emptySet())
        RecommendationFilterCategory.SOURCES -> copy(sources = emptySet())
        RecommendationFilterCategory.SEASONS -> copy(seasons = emptySet())
        RecommendationFilterCategory.YEARS -> copy(years = emptySet())
        RecommendationFilterCategory.STUDIOS -> copy(studios = emptySet())
        RecommendationFilterCategory.STATUSES -> copy(statuses = emptySet())
        RecommendationFilterCategory.COUNTRIES -> copy(countries = emptySet())
        RecommendationFilterCategory.RATINGS -> copy(ratings = emptySet())
        RecommendationFilterCategory.DATA_SOURCES -> copy(dataSources = emptySet())
        RecommendationFilterCategory.POPULARITY -> copy(minPopularity = null, maxPopularity = null)
    }

    /**
     * Whether one dataset row survives every category.
     *
     * A field the row does not carry fails a category that asks about it: a title
     * with no studio recorded is not a match for "Studio: MAPPA". The alternative
     * — treating a missing value as a wildcard — would make filters quietly stop
     * filtering on exactly the sparsest rows.
     */
    fun matches(anime: DatasetAnime): Boolean =
        matchesGenres(anime) &&
            matchesTags(anime) &&
            matchesColumns(anime) &&
            matchesDetails(anime)

    /** An included genre must be present when any is selected; an excluded one must not. */
    private fun matchesGenres(anime: DatasetAnime): Boolean {
        val row = RecommendationText.normalizeAll(anime.genres)
        if (includeGenres.isNotEmpty() && includeGenres.none { RecommendationText.normalize(it) in row }) {
            return false
        }
        return excludeGenres.none { RecommendationText.normalize(it) in row }
    }

    /** The same rule for tags, kept separate so "Action" and "Isekai" cannot mix. */
    private fun matchesTags(anime: DatasetAnime): Boolean {
        val row = RecommendationText.normalizeAll(anime.tags)
        if (includeTags.isNotEmpty() && includeTags.none { RecommendationText.normalize(it) in row }) {
            return false
        }
        return excludeTags.none { RecommendationText.normalize(it) in row }
    }

    /** The seven scalar columns, each an "any of these" selection. */
    private fun matchesColumns(anime: DatasetAnime): Boolean {
        if (!matchesAny(types, anime.type)) return false
        if (!matchesAny(sources, anime.source)) return false
        if (!matchesAny(seasons, anime.season)) return false
        if (!matchesAny(statuses, anime.status)) return false
        if (!matchesAny(countries, anime.countryOfOrigin)) return false
        if (!matchesAny(ratings, anime.rating)) return false
        return matchesAny(dataSources, anime.dataSource)
    }

    /** The year and studio selections, then the two score floors. */
    private fun matchesDetails(anime: DatasetAnime): Boolean {
        if (years.isNotEmpty() && anime.seasonYear !in years) return false

        if (studios.isNotEmpty()) {
            val rowStudios = RecommendationText.normalizeAll(anime.studios)
            if (studios.none { RecommendationText.normalize(it) in rowStudios }) return false
        }

        val score = anime.score ?: 0.0
        if (minScore != null && score < minScore) return false

        return matchesPopularity(anime)
    }

    /** An unstated bound is no bound; a row with no popularity counts as zero. */
    private fun matchesPopularity(anime: DatasetAnime): Boolean {
        if (minPopularity == null && maxPopularity == null) return true
        val popularity = anime.popularity ?: 0
        val aboveFloor = minPopularity == null || popularity >= minPopularity
        val belowCeiling = maxPopularity == null || popularity <= maxPopularity
        return aboveFloor && belowCeiling
    }

    /** Empty selection means "any"; otherwise the row's value must be one of them. */
    private fun matchesAny(selection: Set<String>, value: String?): Boolean {
        if (selection.isEmpty()) return true
        if (value.isNullOrBlank()) return false
        return selection.any { it.equals(value, ignoreCase = true) }
    }
}
