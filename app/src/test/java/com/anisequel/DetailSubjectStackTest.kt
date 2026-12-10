package com.anisequel

import com.anisequel.data.model.MediaNode
import com.anisequel.ui.components.detail.AnimeDetailSubject
import com.anisequel.ui.components.detail.DetailSubjectStack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The detail window's Back stack.
 *
 * The window still replaces one page with the next; what it must not do is forget
 * the page it replaced. Before this stack, opening a relation from a title and
 * pressing Back closed the whole window, because the only subject the host held
 * was the relation's.
 */
class DetailSubjectStackTest {

    private fun page(id: Int, type: String = "ANIME", synopsis: String? = null) =
        AnimeDetailSubject.Media(MediaNode(id = id, type = type, description = synopsis))

    @Test
    fun `back returns to the page before the relation`() {
        val first = page(1)
        val second = page(2)
        val stack = DetailSubjectStack(first)

        stack.push(second)

        assertEquals(second, stack.current)
        assertTrue(stack.canGoBack)
        assertTrue(stack.pop())
        assertEquals(first, stack.current)
        assertFalse(stack.pop())
        assertFalse(stack.canGoBack)
    }

    @Test
    fun `a slow response for a page already backed out of cannot reopen it`() {
        val first = page(1)
        val secondSummary = page(2)
        val secondFull = page(2, synopsis = "The full page finally arrived")
        val stack = DetailSubjectStack(first)

        stack.push(secondSummary)
        stack.replaceCurrent(secondFull)
        assertEquals(secondFull, stack.current)

        stack.pop()
        // The host still has the relation selected while the reader is looking at
        // the page underneath, so its late detail response arrives now. It must
        // update only the page with the same namespace - and that page is not on
        // top any more.
        stack.replaceCurrent(secondFull)

        assertEquals(first, stack.current)
        assertFalse(stack.canGoBack)
    }

    @Test
    fun `a host reselection adopts the tapped page instead of keeping the old one`() {
        // The person-sheet hop: the host closes the person page and points its
        // selection at the tapped appearance, which reaches this window as a
        // subject change. With replace-only adoption the stack kept the title
        // underneath, so the person page closed and nothing opened.
        val first = page(1)
        val tapped = page(2)
        val stack = DetailSubjectStack(first)

        stack.adoptExternal(tapped)

        assertEquals(tapped, stack.current)
        assertTrue(stack.canGoBack)
        assertTrue(stack.pop())
        assertEquals(first, stack.current)
    }

    @Test
    fun `adopting the page already on top refreshes it in place`() {
        // A summary becoming its fetched detail: same namespace, and it must not
        // grow a second page for Back to land on.
        val summary = page(2)
        val full = page(2, synopsis = "The full page finally arrived")
        val stack = DetailSubjectStack(page(1))

        stack.adoptExternal(summary)
        stack.adoptExternal(full)

        assertEquals(full, stack.current)
        assertTrue(stack.pop())
        assertEquals(page(1), stack.current)
    }

    @Test
    fun `an adopted manga is a separate page from the anime with its id`() {
        val anime = page(7, type = "ANIME")
        val manga = page(7, type = "MANGA")
        val stack = DetailSubjectStack(anime)

        stack.adoptExternal(manga)

        assertEquals(manga, stack.current)
        assertTrue(stack.canGoBack)
    }

    @Test
    fun `an anime and a manga with the same id are separate pages`() {
        val anime = page(7, type = "ANIME")
        val manga = page(7, type = "MANGA")
        val stack = DetailSubjectStack(anime)

        stack.replaceCurrent(manga)

        assertEquals(anime, stack.current)
    }
}
