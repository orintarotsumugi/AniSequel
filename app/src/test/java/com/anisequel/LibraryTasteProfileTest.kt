package com.anisequel

import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.LibrarySignal
import com.anisequel.domain.recommend.LibraryTasteProfileBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The library-side taste rules that are easy to get subtly wrong.
 *
 * These are the cases where an AniList value can look like another number:
 * zero is 'unscored', a POINT_100 score of 8 is not 80, and a completed show
 * with a low score is still a negative signal. The builder is pure, so these
 * run without Android or a network.
 */
class LibraryTasteProfileTest {

    private val builder = LibraryTasteProfileBuilder()

    private fun signal(
        id: Int,
        score: Double?,
        status: String = "COMPLETED",
        genres: List<String> = listOf("Action"),
        tags: List<String> = emptyList()
    ) = LibrarySignal(
        anime = DatasetAnime(id = id, title = "Title $id", genres = genres, tags = tags),
        status = status,
        score = score,
        updatedAt = 0
    )

    @Test
    fun `repeating entries weigh the same as current ones on a Turkish-locale device`() {
        // The status fold ran on the device locale and "REPEATING" gained a
        // dotted capital İ there, missing the 0.8 branch and falling to the
        // 0.2 fallthrough - rewatching titles counted a quarter as much.
        val previous = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr-TR"))
            // One build, two genres: trait weights are normalised against the
            // strongest, so a REPEATING title folded to the 0.2 fallthrough
            // would land at a quarter of the CURRENT title's weight.
            val profile = builder.build(
                listOf(
                    signal(1, score = null, status = "REPEATING", genres = listOf("Action")),
                    signal(2, score = null, status = "CURRENT", genres = listOf("Drama"))
                ),
                nowSeconds = 1_800_000_000L
            )
            val action = profile.genres.single { it.name == "Action" }.weight
            val drama = profile.genres.single { it.name == "Drama" }.weight
            assertEquals(action, drama, 0.0001)
        } finally {
            java.util.Locale.setDefault(previous)
        }
    }

    @Test
    fun `zero is unscored and does not become a negative rating`() {
        val profile = builder.build(listOf(signal(1, score = 0.0)), nowSeconds = 1_800_000_000L)

        assertEquals(0, profile.ratedTitles)
        assertTrue(profile.genres.any { it.name == "Action" })
        assertFalse("action" in profile.dislikedGenres)
    }

    @Test
    fun `a POINT_100 score of eight is low rather than eighty`() {
        val profile = builder.build(
            listOf(signal(1, score = 8.0), signal(2, score = 8.0)),
            nowSeconds = 1_800_000_000L
        )

        assertEquals(2, profile.ratedTitles)
        assertTrue("action" in profile.dislikedGenres)
        assertFalse(profile.genres.any { it.name == "Action" })
    }

    @Test
    fun `a completed title can still contribute a dislike`() {
        val profile = builder.build(
            listOf(signal(1, score = 40.0), signal(2, score = 40.0)),
            nowSeconds = 1_800_000_000L
        )

        assertTrue("action" in profile.dislikedGenres)
    }

    @Test
    fun `one dropped title is not enough to lock a genre out`() {
        val profile = builder.build(
            listOf(signal(1, score = 90.0, status = "DROPPED")),
            nowSeconds = 1_800_000_000L
        )

        // A dropped entry is negative evidence, but one mood should not erase
        // every title in its genre. Two are a pattern.
        assertFalse("action" in profile.dislikedGenres)
    }

    @Test
    fun `two dropped titles mark the trait disliked`() {
        val profile = builder.build(
            listOf(
                signal(1, score = 90.0, status = "DROPPED"),
                signal(2, score = 90.0, status = "DROPPED")
            ),
            nowSeconds = 1_800_000_000L
        )

        assertTrue("action" in profile.dislikedGenres)
    }

    @Test
    fun `display casing comes from the list entry, not the normaliser`() {
        val profile = builder.build(
            listOf(signal(1, score = 90.0, genres = listOf("Sci-Fi"))),
            nowSeconds = 1_800_000_000L
        )

        assertEquals("Sci-Fi", profile.genres.single().name)
    }
}
