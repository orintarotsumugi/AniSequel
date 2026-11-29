package com.anisequel

import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.RecommendationEngine
import com.anisequel.domain.recommend.RecommendationFilters
import com.anisequel.domain.recommend.RecommendationSettings
import com.anisequel.domain.recommend.RecommendationSort
import com.anisequel.domain.recommend.RecommendationTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The reference rule, pinned.
 *
 * Every case is a sentence from `get_similar_anime()` in the dataset project's
 * `src/tools.py`: the 60/40 weighting, the shared-genre gate, the strict 30%
 * floor, the score floor of 60, the two-shared-title-words sequel heuristic, and
 * the seed exclusion. The adult case is the one deliberate difference: the
 * reference defaults to including them and this engine never does.
 */
class RecommendationEngineTest {

    private val engine = RecommendationEngine()

    private fun anime(
        id: Int,
        title: String,
        genres: List<String> = listOf("Action"),
        tags: List<String> = emptyList(),
        score: Double? = 80.0,
        isAdult: Boolean = false,
        type: String = "TV",
        popularity: Int = 10_000,
        studios: List<String> = emptyList(),
        source: String? = "MANGA",
        year: Int = 2020
    ) = DatasetAnime(
        id = id,
        title = title,
        genres = genres,
        tags = tags,
        score = score,
        isAdult = isAdult,
        type = type,
        popularity = popularity,
        studios = studios,
        source = source,
        seasonYear = year
    )

    private fun target(
        id: Int? = null,
        genres: List<String> = listOf("Action", "Fantasy"),
        tags: List<String> = listOf("Magic", "Dungeon"),
        title: String? = null
    ) = RecommendationTarget(seedAnimeId = id, title = title, genres = genres, tags = tags)

    @Test
    fun `genre similarity is weighted sixty percent and tags forty`() {
        val candidate = anime(1, "Other Show", genres = listOf("action", "fantasy"), tags = listOf("Magic"))

        val result = engine.rank(target(), listOf(candidate)).single()

        // 2/2 genres (1.0 * 0.6) + 1/2 tags (0.5 * 0.4) = 0.8
        assertEquals(1.0, result.similarity.genreSimilarity, 0.0001)
        assertEquals(0.5, result.similarity.tagSimilarity, 0.0001)
        assertEquals(0.8, result.similarity.overall, 0.0001)
        assertEquals(80.0, result.percentage, 0.0001)
    }

    @Test
    fun `a candidate matching only every genre scores sixty percent`() {
        val candidate = anime(1, "Genres Only", genres = listOf("Action", "Fantasy"), tags = listOf("Unrelated"))

        val result = engine.rank(target(), listOf(candidate)).single()

        assertEquals(0.6, result.similarity.overall, 0.0001)
    }

    @Test
    fun `a target with no tags still ranks on genres alone`() {
        val candidate = anime(1, "Genres Only", genres = listOf("Action", "Fantasy"), tags = listOf("Magic"))

        val result = engine.rank(target(tags = emptyList()), listOf(candidate)).single()

        assertEquals(0.0, result.similarity.tagSimilarity, 0.0001)
        assertEquals(0.6, result.similarity.overall, 0.0001)
    }

    @Test
    fun `a target with no genres and no tags produces nothing`() {
        val candidate = anime(1, "Anything", genres = listOf("Action"), tags = listOf("Magic"))

        assertTrue(engine.rank(target(genres = emptyList(), tags = emptyList()), listOf(candidate)).isEmpty())
    }

    @Test
    fun `a shared genre is required even when every tag matches`() {
        val candidate = anime(
            id = 1,
            title = "Tag Twin",
            genres = listOf("Comedy"),
            tags = listOf("Magic", "Dungeon")
        )

        assertTrue(engine.rank(target(), listOf(candidate)).isEmpty())
    }

    @Test
    fun `exactly thirty percent is rejected because the reference uses a strict compare`() {
        // 1 of 2 genres (0.5 * 0.6 = 0.3) and no shared tags.
        val candidate = anime(1, "Half Genre", genres = listOf("Action", "Comedy"))

        val results = engine.rank(target(tags = emptyList()), listOf(candidate))

        assertTrue("0.30 is not > 0.30", results.isEmpty())
    }

    @Test
    fun `just above thirty percent is kept`() {
        // 1 of 2 genres plus 1 of 10 tags: 0.3 + 0.04 = 0.34.
        val candidate = anime(
            id = 1,
            title = "Slightly Better",
            genres = listOf("Action", "Comedy"),
            tags = listOf("Magic")
        )
        val tenTags = listOf("Magic") + (1..9).map { "Tag $it" }

        val results = engine.rank(target(tags = tenTags), listOf(candidate))

        assertEquals(1, results.size)
        assertEquals(34.0, results.single().percentage, 0.0001)
    }

    @Test
    fun `the minimum score defaults to sixty`() {
        val strong = listOf("Action", "Fantasy")
        val strongTags = listOf("Magic", "Dungeon")
        val tooLow = anime(1, "Below", genres = strong, tags = strongTags, score = 59.9)
        val atFloor = anime(2, "At Floor", genres = strong, tags = strongTags, score = 60.0)

        val results = engine.rank(target(), listOf(tooLow, atFloor))

        assertEquals(listOf("At Floor"), results.map { it.anime.title })
    }

    @Test
    fun `a missing score counts as zero and is filtered out`() {
        val unscored = anime(1, "Unscored", score = null)

        assertTrue(engine.rank(target(), listOf(unscored)).isEmpty())
    }

    @Test
    fun `the seed itself is never recommended`() {
        val seed = anime(42, "The Seed", genres = listOf("Action", "Fantasy"), tags = listOf("Magic", "Dungeon"))

        assertTrue(engine.rank(target(id = 42), listOf(seed)).isEmpty())
    }

    @Test
    fun `two shared title words exclude a sequel`() {
        // A perfect genre and tag match, so only the sequel rule can explain its absence.
        val sequel = anime(
            id = 2,
            title = "Solo Leveling Season 2",
            genres = listOf("Action", "Fantasy"),
            tags = listOf("Magic", "Dungeon")
        )

        val results = engine.rank(target(title = "Solo Leveling"), listOf(sequel))

        assertTrue(results.isEmpty())
    }

    @Test
    fun `one shared title word does not exclude a title`() {
        val unrelated = anime(
            id = 2,
            title = "Leveling Off",
            genres = listOf("Action", "Fantasy"),
            tags = listOf("Magic", "Dungeon")
        )

        val results = engine.rank(target(title = "Solo Leveling"), listOf(unrelated))

        assertEquals(1, results.size)
    }

    @Test
    fun `the sequel heuristic can be switched off`() {
        val sequel = anime(
            id = 2,
            title = "Solo Leveling Season 2",
            genres = listOf("Action", "Fantasy"),
            tags = listOf("Magic", "Dungeon")
        )

        val results = engine.rank(
            target(title = "Solo Leveling"),
            listOf(sequel),
            settings = RecommendationSettings(excludeSequels = false)
        )

        assertEquals(1, results.size)
    }

    @Test
    fun `adult titles are excluded and there is no setting that includes them`() {
        val adult = anime(
            id = 1,
            title = "Perfect Match",
            genres = listOf("Action", "Fantasy"),
            tags = listOf("Magic", "Dungeon"),
            isAdult = true
        )
        val ordinary = anime(
            id = 2,
            title = "Ordinary Match",
            genres = listOf("Action", "Fantasy"),
            tags = listOf("Magic")
        )

        val results = engine.rank(target(), listOf(adult, ordinary))

        assertEquals(listOf(2), results.map { it.anime.id })
    }

    @Test
    fun `results are ordered by descending similarity`() {
        val strong = anime(1, "Strong", genres = listOf("Action", "Fantasy"), tags = listOf("Magic", "Dungeon"))
        val medium = anime(2, "Medium", genres = listOf("Action", "Fantasy"), tags = listOf("Magic"))
        val weak = anime(3, "Weak", genres = listOf("Action", "Romance"), tags = listOf("Magic"))

        val results = engine.rank(target(), listOf(weak, medium, strong))

        assertEquals(listOf("Strong", "Medium", "Weak"), results.map { it.anime.title })
        assertTrue(results[0].percentage > results[1].percentage)
        assertTrue(results[1].percentage > results[2].percentage)
    }

    @Test
    fun `the requested limit is respected`() {
        val candidates = (1..5).map {
            anime(
                id = it,
                title = "Show $it",
                genres = listOf("Action", "Fantasy"),
                tags = listOf("Magic", "Dungeon")
            )
        }

        val results = engine.rank(target(), candidates, settings = RecommendationSettings(limit = 2))

        assertEquals(2, results.size)
    }

    @Test
    fun `duplicate and differently cased names are normalised`() {
        val candidate = anime(
            id = 1,
            title = "Normalised",
            genres = listOf("  ACTION ", "action", "Fantasy"),
            tags = listOf("MAGIC", "Magic")
        )
        val duplicatedTarget = target(
            genres = listOf("Action", "action", "Fantasy"),
            tags = listOf("magic", "MAGIC ")
        )

        val result = engine.rank(duplicatedTarget, listOf(candidate)).single()

        // Three target genres collapse to two, so both shared genres are 2/2;
        // the duplicated tag is one value, shared.
        assertEquals(1.0, result.similarity.genreSimilarity, 0.0001)
        assertEquals(1.0, result.similarity.tagSimilarity, 0.0001)
        assertEquals(100.0, result.percentage, 0.0001)
    }

    @Test
    fun `sorting by score is applied after scoring`() {
        val bestMatch = anime(1, "Best Match", genres = listOf("Action", "Fantasy"), tags = listOf("Magic", "Dungeon"), score = 70.0)
        val higherScore = anime(2, "Higher Score", genres = listOf("Action", "Fantasy"), tags = listOf("Magic"), score = 95.0)

        val results = engine.rank(
            target(),
            listOf(bestMatch, higherScore),
            settings = RecommendationSettings(sort = RecommendationSort.SCORE)
        )

        assertEquals(listOf("Higher Score", "Best Match"), results.map { it.anime.title })

        // The order is the score's; the percentage stays the 60/40 measurement.
        assertEquals(80.0, results.first().percentage, 0.0001)
        // The percentage is still the untouched 60/40 figure.
        assertEquals(100.0, results.last().percentage, 0.0001)
    }

    @Test
    fun `filters narrow before similarity is measured`() {
        val strong = listOf("Action", "Fantasy")
        val strongTags = listOf("Magic", "Dungeon")
        val movie = anime(1, "A Movie", genres = strong, tags = strongTags, type = "MOVIE")
        val show = anime(2, "A Show", genres = strong, tags = strongTags, type = "TV")

        val results = engine.rank(
            target(),
            listOf(movie, show),
            filters = RecommendationFilters(types = setOf("MOVIE"))
        )

        assertEquals(listOf(1), results.map { it.anime.id })
    }

    @Test
    fun `every result carries an explanation built from its shared traits`() {
        val candidate = anime(1, "Explained", genres = listOf("Action"), tags = listOf("Magic"))

        val result = engine.rank(target(), listOf(candidate)).single()

        assertTrue(result.explanation.contains("action"))
        assertTrue(result.explanation.contains("magic"))
        assertFalse(result.explanation.isBlank())
    }
}
