package com.anisequel

import com.anisequel.data.model.MediaCoverImage
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.ui.screens.settings.previewEntry
import com.anisequel.ui.screens.settings.previewSamples
import com.anisequel.ui.screens.settings.previewTitle
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The settings previews draw a handful of covers (the dashboard hands them
 * three) into frames built for up to six slots. They used to cycle modulo
 * the list, so the Interface preview showed the first title twice in the
 * same frame - the doubled cover readers reported. These pin the fix:
 * no slot repeats another slot's title, and slots past the end are empty.
 */
class PreviewCoverSamplingTest {

    private fun entry(id: Int): MediaListEntryItem = MediaListEntryItem(
        id = id,
        media = MediaNode(
            id = id,
            title = MediaTitle(english = "Title $id", romaji = "Title $id", userPreferred = "Title $id"),
            coverImage = MediaCoverImage(color = "#5B8DEF")
        )
    )

    @Test
    fun `preview slots never repeat a title`() {
        val entries = listOf(entry(1), entry(2), entry(3))
        val slots = (0..5).map { previewEntry(entries, it) }
        assertEquals(listOf(1, 2, 3), slots.take(3).map { it?.media?.id })
        assertEquals(listOf(null, null, null), slots.drop(3))
        // The whole frame, start to finish, holds each title at most once.
        val drawn = slots.filterNotNull().map { it.media.id }
        assertEquals(drawn.distinct(), drawn)
    }

    @Test
    fun `sample entries fill the widest frame without repeating`() {
        val slots = (0..9).map { previewEntry(emptyList(), it) }
        assertTrue(slots.all { it != null })
        val ids = slots.filterNotNull().map { it.media.id }
        assertEquals(10, ids.distinct().size)
        assertNull(previewEntry(emptyList(), 10))
    }

    @Test
    fun `previewSamples still manufactures a full sample list`() {
        val six = previewSamples(6)
        assertEquals(6, six.size)
        assertEquals(6, six.map { it.media.id }.distinct().size)
        assertEquals(8, previewSamples(8).size)
    }

    @Test
    fun `a missing slot has no fake title`() {
        assertEquals("", previewTitle(null))
        assertEquals("Title 7", previewTitle(entry(7)))
    }

    /**
     * Every poster surface draws through the one measured, crossfading
     * cover path. The Library grid used to pass the bare URL string to
     * AsyncImage - no crossfade over its placeholder, no sized decode -
     * while the dashboard cell dissolved and the previews decoded
     * full-size covers into thumbnails.
     */
    @Test
    fun `every poster surface draws through PosterImage`() {
        val main = File(findProjectRoot(), "app/src/main/java/com/anisequel")
        val library = File(main, "ui/screens/library/NovaLibraryCards.kt").readText()
        assertTrue("library posters must use PosterImage", library.contains("PosterImage("))
        assertTrue(
            "library must not pass a bare URL string to AsyncImage",
            !library.contains("model = posterUrl")
        )
        val cell = File(main, "ui/components/cards/MediaPosterCell.kt").readText()
        assertTrue("the shared cell must use PosterImage", cell.contains("PosterImage("))
        val preview = File(main, "ui/screens/settings/PreviewSamples.kt").readText()
        assertTrue("the previews must use PosterImage", preview.contains("PosterImage("))
        val placeholder = File(main, "ui/components/cards/PosterPlaceholder.kt").readText()
        assertTrue("PosterImage must size its request", placeholder.contains(".size(sizePx.width, sizePx.height)"))
        assertTrue("PosterImage must crossfade", placeholder.contains(".crossfade(true)"))
    }

    private fun findProjectRoot(): File {
        var candidate = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (!File(candidate, "gradle.properties").isFile) {
            candidate = candidate.parentFile ?: error("could not locate project root")
        }
        return candidate
    }
}
