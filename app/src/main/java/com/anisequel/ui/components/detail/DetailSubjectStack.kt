package com.anisequel.ui.components.detail

import androidx.compose.runtime.mutableStateListOf
import com.anisequel.data.model.namespaceKey

/**
 * The pages one detail window has shown, newest last.
 *
 * A relation replaces the page rather than stacking a second dialog. That is still
 * true, but replacing used to erase the page underneath: Back from a relation closed
 * the whole window and threw the reader out to whatever screen had opened the first
 * title. This keeps the pages the window replaced, so its one Back handler can unwind
 * them before it closes.
 *
 * [replaceCurrent] only updates the page it already knows about. A host keeps
 * rendering its own selected subject, and a response for a page the reader has already
 * backed out of must not push that page forward again.
 *
 * [adoptExternal] is the other half of that contract, for the one subject change
 * that is a deliberate reselection rather than a response: a tap on a title in a
 * person's "Appears in" / "Worked on" list. The host answers it by pointing its
 * selected subject at the new title, and with [replaceCurrent] alone the stack
 * silently kept the old page - the person sheet closed (the host closes it
 * first, by design) and the tapped title never opened, on every host screen.
 * Adopting pushes the new page, so Back from it returns to the title whose cast
 * or crew the reader came from, exactly like a relation hop. The late-response
 * case stays safe without a retired-page list: popping a page tells the host to
 * select the page underneath (`onOpenMedia` in the sheet's Back branch, which
 * every host wires to its own selection), so a slow response for the popped
 * page never changes the host's subject back - it only refreshes a page that is
 * still on the stack, through the same-namespace branch.
 */
internal class DetailSubjectStack(initial: AnimeDetailSubject) {

    private val pages = mutableStateListOf(initial)

    val current: AnimeDetailSubject get() = pages.last()

    val canGoBack: Boolean get() = pages.size > 1

    fun push(page: AnimeDetailSubject) {
        pages.add(page)
    }

    fun replaceCurrent(page: AnimeDetailSubject) {
        val index = pages.lastIndex
        if (pages[index].media.namespaceKey == page.media.namespaceKey) {
            pages[index] = page
        }
    }

    /**
     * Adopts a subject the host selected outside this window's own navigation.
     *
     * Same namespace as the page on top is a refresh of that page (a summary
     * becoming its fetched detail), so it replaces in place. Any other namespace
     * is a new selection - the person sheet's appearance tap is the one that
     * arrives this way - and it pushes, so the page underneath stays reachable
     * by Back instead of being kept *instead of* the tapped one.
     */
    fun adoptExternal(page: AnimeDetailSubject) {
        if (page.media.namespaceKey == current.media.namespaceKey) {
            replaceCurrent(page)
        } else {
            push(page)
        }
    }

    fun pop(): Boolean {
        if (!canGoBack) return false
        pages.removeAt(pages.lastIndex)
        return true
    }
}
