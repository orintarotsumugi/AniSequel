package com.anisequel

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.SimpleMediaListEntry
import com.anisequel.ui.components.detail.info.userProgressLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The standing line the franchise tiles and the watch-order rows share:
 * the viewer's own amount, never discarded for want of an announced total.
 */
class FranchiseProgressLineTest {

    private fun node(
        id: Int = 1,
        type: String = "ANIME",
        status: String? = "CURRENT",
        progress: Int? = null,
        episodes: Int? = 12,
        chapters: Int? = null,
        volumes: Int? = null
    ) = MediaNode(
        id = id,
        type = type,
        title = MediaTitle(romaji = "Saga", english = "Saga"),
        format = if (type == "MANGA") "MANGA" else "TV",
        episodes = episodes,
        chapters = chapters,
        volumes = volumes,
        mediaListEntry = status?.let {
            SimpleMediaListEntry(status = it, progress = progress, mediaId = id)
        }
    )

    @Test
    fun `progress at a known total reads as an amount over its total`() {
        assertEquals("Watching · 5/12", node(progress = 5).userProgressLine())
    }

    @Test
    fun `progress with no announced total still reads as its amount`() {
        // An airing sequel AniList has not given an episode count: the old
        // reading dropped the 5 and printed "Watching" alone, telling the
        // reader they were nowhere when they were five episodes in.
        assertEquals("Watching · 5", node(progress = 5, episodes = null).userProgressLine())
        assertEquals("Watching · 5", node(progress = 5, episodes = 0).userProgressLine())
    }

    @Test
    fun `a manga amount is chapters over chapters, never volumes`() {
        assertEquals(
            "Reading · 147/147",
            node(type = "MANGA", progress = 147, episodes = null, chapters = 147, volumes = 14)
                .userProgressLine()
        )
        assertEquals(
            "Reading · 30",
            node(type = "MANGA", progress = 30, episodes = null, chapters = null, volumes = 3)
                .userProgressLine()
        )
    }

    @Test
    fun `no entry and no status both say nothing`() {
        assertNull(node(status = null, progress = 5).userProgressLine())
    }

    @Test
    fun `status alone reads without an amount`() {
        assertEquals("Plan to Watch", node(status = "PLANNING").userProgressLine())
    }
}
