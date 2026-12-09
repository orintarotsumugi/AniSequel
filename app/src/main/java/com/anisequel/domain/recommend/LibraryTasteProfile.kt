package com.anisequel.domain.recommend

/** One weighted trait in a library-derived profile. */
data class TasteTrait(
    val name: String,
    /** 0..1, relative to the strongest trait in its category. */
    val weight: Double
)

/**
 * One title from the viewer's list, reduced to the signals the profile reads.
 *
 * [score] is AniList's POINT_100 score. [updatedAt] is a Unix timestamp and is
 * used only for a small recency boost; it is not a claim that the viewer finished
 * the title recently, only that they touched the entry.
 */
data class LibrarySignal(
    val anime: DatasetAnime,
    val status: String?,
    val score: Double?,
    val updatedAt: Int? = null
)

/**
 * A taste profile built on the device from an AniList library.
 *
 * This is deliberately a separate value from [RecommendationProfile]: the
 * latter is editable and persisted, while this is derived, disposable and
 * refreshable. Keeping the two apart means a library change cannot silently
 * rewrite the reader's saved manual choices.
 */
data class LibraryTasteProfile(
    val genres: List<TasteTrait>,
    val tags: List<TasteTrait>,
    val studios: List<TasteTrait>,
    val dislikedGenres: Set<String>,
    val dislikedTags: Set<String>,
    val libraryIds: Set<Int>,
    val consideredTitles: Int,
    val ratedTitles: Int
) {
    val isEmpty: Boolean get() = genres.isEmpty() && tags.isEmpty()

    fun toTarget(): RecommendationTarget = RecommendationTarget(
        genres = genres.map { it.name },
        tags = tags.map { it.name },
        genreWeights = genres.associate { RecommendationText.normalize(it.name) to it.weight },
        tagWeights = tags.associate { RecommendationText.normalize(it.name) to it.weight },
        studios = studios.map { it.name },
        basis = "From $consideredTitles " +
            (if (consideredTitles == 1) "title" else "titles") +
            " in your library",
        fromLibrary = true
    )
}

/**
 * Builds [LibraryTasteProfile] from the actual list entries the app already has.
 *
 * The rules are intentionally boring and inspectable:
 *
 *  * a high score is a strong positive, a low score is a weak negative;
 *  * a dropped entry is a negative regardless of score;
 *  * planning entries barely count, because wanting to watch something is not
 *    evidence of taste yet;
 *  * every genre, tag and main studio of a positive title contributes, with
 *    tags weighted slightly below genres and studios below both;
 *  * a trait only becomes an exclusion when it accumulates more negative than
 *    positive evidence, so one abandoned show cannot lock a whole genre out.
 *
 * No Android, network or clock is required; [nowSeconds] is injectable so the
 * recency rule is testable.
 */
class LibraryTasteProfileBuilder(
    private val maxGenres: Int = 4,
    private val maxTags: Int = 6,
    private val maxStudios: Int = 3
) {

    fun build(
        signals: List<LibrarySignal>,
        nowSeconds: Long = System.currentTimeMillis() / 1000L
    ): LibraryTasteProfile {
        val genrePositive = LinkedHashMap<String, Double>()
        val genreNegative = LinkedHashMap<String, Double>()
        val tagPositive = LinkedHashMap<String, Double>()
        val tagNegative = LinkedHashMap<String, Double>()
        val studioPositive = LinkedHashMap<String, Double>()
        val displayNames = LinkedHashMap<String, String>()

        var rated = 0
        for (signal in signals) {
            val weight = signalWeight(signal, nowSeconds)
            // AniList writes zero for "not scored", not "scored zero". Counting it
            // as a rating gave an unscored completed title a negative vote.
            if ((signal.score ?: 0.0) > 0.0) rated++

            val genres = RecommendationText.normalizeAll(signal.anime.genres)
            val tags = RecommendationText.normalizeAll(signal.anime.tags)
            val studios = RecommendationText.normalizeAll(signal.anime.studios)
            rememberNames(displayNames, signal.anime.genres)
            rememberNames(displayNames, signal.anime.tags)
            rememberNames(displayNames, signal.anime.studios)

            when {
                weight > 0 -> {
                    addAll(genrePositive, genres, weight)
                    addAll(tagPositive, tags, weight * TAG_WEIGHT)
                    addAll(studioPositive, studios.take(1).toSet(), weight * STUDIO_WEIGHT)
                }

                weight < 0 -> {
                    addAll(genreNegative, genres, -weight)
                    addAll(tagNegative, tags, -weight * TAG_WEIGHT)
                }
            }
        }

        val genres = ranked(genrePositive, genreNegative, maxGenres, displayNames)
        val tags = ranked(tagPositive, tagNegative, maxTags, displayNames)
        val studios = ranked(studioPositive, emptyMap(), maxStudios, displayNames)

        return LibraryTasteProfile(
            genres = genres.traits,
            tags = tags.traits,
            studios = studios.traits,
            dislikedGenres = genres.disliked,
            dislikedTags = tags.disliked,
            libraryIds = signals.mapTo(LinkedHashSet()) { it.anime.id },
            consideredTitles = signals.size,
            ratedTitles = rated
        )
    }

    private fun ranked(
        positive: Map<String, Double>,
        negative: Map<String, Double>,
        limit: Int,
        displayNames: Map<String, String>
    ): RankedTraits {
        val disliked = negative.entries
            .filter { (name, amount) -> amount >= DISLIKE_THRESHOLD && (positive[name] ?: 0.0) < amount }
            .mapTo(LinkedHashSet()) { it.key }

        val net = positive.mapValues { (name, amount) ->
            amount - (negative[name] ?: 0.0) * NEGATIVE_DAMPING
        }.filter { (name, amount) -> amount > 0.0 && name !in disliked }
        val strongest = net.values.maxOrNull() ?: return RankedTraits(emptyList(), disliked)

        val traits = net.entries
            .sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
            .take(limit)
            .map { (name, amount) ->
                TasteTrait(
                    name = displayNames[name] ?: name,
                    weight = (amount / strongest).coerceIn(0.05, 1.0)
                )
            }
        return RankedTraits(traits, disliked)
    }

    private fun signalWeight(signal: LibrarySignal, nowSeconds: Long): Double {
        // ROOT: compared against AniList's own tokens below, and a Turkish
        // fold turns REPEATING's I dotted - the 0.8 weight silently became
        // the 0.2 fallthrough on those devices.
        val status = signal.status?.uppercase(java.util.Locale.ROOT)
        // Just under the 1.0 exclusion threshold on purpose: one abandoned
        // show is a mood, two are a pattern. At -1.4 a single DROPPED entry
        // excluded every genre it touched, which the threshold's own note says
        // should not happen.
        if (status == "DROPPED") return -DROPPED_WEIGHT

        // The list query asks for POINT_100, so 8 means eight, not eighty. The
        // old `<= 10 -> * 10` guess turned a genuinely low score into a high one.
        val score = signal.score?.takeIf { it > 0.0 }?.coerceAtMost(100.0)?.let { points ->
            when {
                points >= 85.0 -> 2.4
                points >= 75.0 -> 1.8
                points >= 65.0 -> 1.1
                points >= 55.0 -> 0.4
                else -> -0.9
            }
        }

        val statusWeight = when (status) {
            "COMPLETED" -> 0.9
            "CURRENT", "REPEATING" -> 0.8
            "PAUSED" -> 0.3
            "PLANNING" -> 0.05
            else -> 0.2
        }

        // A low score must survive its status. `maxOf` used to let COMPLETED's
        // +0.9 override a 40/100 and count a disliked show as a favourite.
        val base = if (score == null) statusWeight else score + statusWeight * STATUS_BONUS
        val boost = if (base > 0.0) recencyBoost(signal.updatedAt, nowSeconds) else 0.0
        return base + boost
    }

    private fun recencyBoost(updatedAt: Int?, nowSeconds: Long): Double {
        if (updatedAt == null || updatedAt <= 0) return 0.0
        val ageSeconds = nowSeconds - updatedAt.toLong()
        return when {
            ageSeconds < 0 -> 0.0
            ageSeconds <= NINETY_DAYS_SECONDS -> 0.20
            ageSeconds <= ONE_YEAR_SECONDS -> 0.08
            else -> 0.0
        }
    }

    private fun addAll(target: MutableMap<String, Double>, keys: Set<String>, amount: Double) {
        for (key in keys) target[key] = (target[key] ?: 0.0) + amount
    }

    /** Keeps AniList's own casing ("Sci-Fi", "Mahou Shoujo") for the chip label. */
    private fun rememberNames(displayNames: MutableMap<String, String>, values: Iterable<String>) {
        for (value in values) {
            val key = RecommendationText.normalize(value)
            if (key.isNotEmpty()) displayNames.putIfAbsent(key, value.trim())
        }
    }

    private data class RankedTraits(
        val traits: List<TasteTrait>,
        val disliked: Set<String>
    )

    private companion object {
        const val TAG_WEIGHT = 0.75
        const val STUDIO_WEIGHT = 0.35
        const val STATUS_BONUS = 0.25
        // Two DROPPED entries reach 1.9 and exclude a genre; one is 0.95 and
        // only dampens it. Keeping the threshold at 1.0 also means two low
        // scores still count as a dislike, which is what the old single-entry
        // -1.4 weight got wrong in the other direction.
        const val DROPPED_WEIGHT = 0.95
        const val DISLIKE_THRESHOLD = 1.0
        const val NEGATIVE_DAMPING = 0.55
        const val NINETY_DAYS_SECONDS = 90L * 24L * 60L * 60L
        const val ONE_YEAR_SECONDS = 365L * 24L * 60L * 60L
    }
}
