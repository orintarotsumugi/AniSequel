package com.anisequel

import com.anisequel.domain.ui.PosterSource
import com.anisequel.domain.ui.posterSourceSwitchPrompt
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The switch dialog names both ends of the change.
 *
 * The shipped copy said "Clear saved AniList covers?" no matter which way the
 * reader had switched, so moving from BetterPosters to AniList still offered to
 * clear the source they had just left. These assertions pin the two directions,
 * not the exact prose: the title has to name the source being cleared, and the
 * body has to name both the source left and the source chosen.
 */
class PosterSourceSwitchPromptTest {

    @Test
    fun `leaving BetterPosters names BetterPosters and the AniList destination`() {
        val prompt = posterSourceSwitchPrompt(
            from = PosterSource.BETTER_POSTERS,
            to = PosterSource.ANILIST
        )

        assertTrue(prompt.title.contains("BetterPosters"))
        assertFalse(prompt.title.contains("AniList"))
        assertTrue(prompt.body.contains("from BetterPosters to AniList"))
        assertTrue(prompt.body.contains("reload with AniList artwork"))
    }

    @Test
    fun `leaving AniList names AniList and the BetterPosters destination`() {
        val prompt = posterSourceSwitchPrompt(
            from = PosterSource.ANILIST,
            to = PosterSource.BETTER_POSTERS
        )

        assertTrue(prompt.title.contains("AniList"))
        assertFalse(prompt.title.contains("BetterPosters"))
        assertTrue(prompt.body.contains("from AniList to BetterPosters"))
        assertTrue(prompt.body.contains("reload with BetterPosters artwork"))
    }
}
