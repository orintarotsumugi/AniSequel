package com.anisequel

import com.anisequel.domain.tier.TierCandidate
import com.anisequel.domain.tier.TierFilter
import com.anisequel.domain.tier.TierMediaType
import com.anisequel.domain.tier.TierNewListScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the starting filter of a new tier list.
 *
 * The scope picker is the one place a filter is chosen for a list that does not
 * exist yet, so getting its polarity wrong would make a "Watching now" board open
 * with the watching titles hidden - the exact failure the hidden-status model is
 * meant to keep visible. These checks pin the statuses each choice keeps, that
 * the shelf is preserved, and that leftover facets from another board cannot leak
 * into the fresh one.
 */
class TierNewListScopeTest {

    private fun candidate(
        id: Int,
        status: String? = null,
        mediaType: TierMediaType = TierMediaType.ANIME
    ) = TierCandidate(
        mediaId = id,
        title = "Title $id",
        listStatus = status,
        mediaType = mediaType
    )

    @Test
    fun `in progress keeps only currently watching or reading titles`() {
        val anime = TierNewListScope.IN_PROGRESS.initialFilter(TierMediaType.ANIME)
        val manga = TierNewListScope.IN_PROGRESS.initialFilter(TierMediaType.MANGA)

        assertTrue(anime.allows(candidate(1, "CURRENT")))
        assertFalse(anime.allows(candidate(2, "PLANNING")))
        assertFalse(anime.allows(candidate(3, "COMPLETED")))
        assertFalse(anime.allows(candidate(4, "DROPPED")))

        assertTrue(manga.allows(candidate(1, "CURRENT", TierMediaType.MANGA)))
        assertFalse(manga.allows(candidate(2, "PLANNING", TierMediaType.MANGA)))
        assertEquals(TierMediaType.MANGA, manga.mediaType)
    }

    @Test
    fun `planning keeps only the planning list`() {
        val anime = TierNewListScope.PLANNING.initialFilter(TierMediaType.ANIME)

        assertTrue(anime.allows(candidate(1, "PLANNING")))
        assertFalse(anime.allows(candidate(2, "CURRENT")))
        assertFalse(anime.allows(candidate(3, "COMPLETED")))
        assertTrue(anime.hiddenListStatuses.contains("CURRENT"))
    }

    @Test
    fun `everything shows both current and planning`() {
        val filter = TierNewListScope.EVERYTHING.initialFilter(TierMediaType.ANIME)

        assertTrue(filter.hiddenListStatuses.isEmpty())
        assertTrue(filter.allows(candidate(1, "CURRENT")))
        assertTrue(filter.allows(candidate(2, "PLANNING")))
        assertTrue(filter.allows(candidate(3, "COMPLETED")))
    }

    @Test
    fun `a new scope starts from a fresh filter rather than the previous board`() {
        val previous = TierFilter.Default
            .forMediaType(TierMediaType.MANGA)
            .withQuery("titan")
            .withAiringStatusHidden("FINISHED", true)
            .withGenre("Action", true)
            .withStudiosEnabled(true)
            .withStudio("MAPPA", true)

        val fresh = TierNewListScope.IN_PROGRESS.initialFilter(TierMediaType.ANIME)

        assertFalse(previous == fresh)
        assertEquals("", fresh.query)
        assertTrue(fresh.genres.isEmpty())
        assertTrue(fresh.studios.isEmpty())
        assertFalse(fresh.studiosEnabled)
        assertTrue(fresh.hiddenAiringStatuses.isEmpty())
        assertEquals(TierMediaType.ANIME, fresh.mediaType)
    }

    @Test
    fun `scope filters keep the chosen shelf and reject the other pool`() {
        val animeFilter = TierNewListScope.PLANNING.initialFilter(TierMediaType.ANIME)
        val mangaFilter = TierNewListScope.PLANNING.initialFilter(TierMediaType.MANGA)

        assertTrue(animeFilter.allows(candidate(1, "PLANNING", TierMediaType.ANIME)))
        assertFalse(animeFilter.allows(candidate(1, "PLANNING", TierMediaType.MANGA)))
        assertTrue(mangaFilter.allows(candidate(1, "PLANNING", TierMediaType.MANGA)))
        assertFalse(mangaFilter.allows(candidate(1, "PLANNING", TierMediaType.ANIME)))
    }

    @Test
    fun `labels follow the media type and the options explain themselves`() {
        assertEquals("Watching now", TierNewListScope.IN_PROGRESS.label(TierMediaType.ANIME))
        assertEquals("Reading now", TierNewListScope.IN_PROGRESS.label(TierMediaType.MANGA))
        assertEquals("Plan to Watch", TierNewListScope.PLANNING.label(TierMediaType.ANIME))
        assertEquals("Plan to Read", TierNewListScope.PLANNING.label(TierMediaType.MANGA))
        assertEquals("Everything", TierNewListScope.EVERYTHING.label(TierMediaType.ANIME))

        assertTrue(
            TierNewListScope.IN_PROGRESS.description(TierMediaType.ANIME).contains("watching")
        )
        assertTrue(
            TierNewListScope.IN_PROGRESS.description(TierMediaType.MANGA).contains("reading")
        )
        assertTrue(
            TierNewListScope.EVERYTHING.description(TierMediaType.MANGA).contains("manga list")
        )
    }
}
