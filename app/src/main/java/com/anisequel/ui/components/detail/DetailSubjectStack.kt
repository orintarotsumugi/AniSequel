package com.anisequel.ui.components.detail

import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.ViewModel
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
 *
 * ## Pages opened from a person sheet
 *
 * A title tapped in a person's appearances row is marked [fromPerson]. Back from
 * that page is an undo of the appearance tap: it should restore the person sheet
 * the reader was on, over the title that person was opened from. The marker stays
 * on the page across its own detail refresh - the fetch answers the same page -
 * and is dropped when that page is popped. [currentFromPerson] lets the detail
 * window make that decision before the generic [canGoBack] branch.
 */
internal class DetailSubjectStack(initial: AnimeDetailSubject) {

    private data class Page(
        val subject: AnimeDetailSubject,
        val fromPerson: Boolean = false
    )

    private val pages = mutableStateListOf(Page(initial))

    val current: AnimeDetailSubject get() = pages.last().subject

    /** Whether the top page was opened by tapping an appearance on a person sheet. */
    val currentFromPerson: Boolean get() = pages.last().fromPerson

    val canGoBack: Boolean get() = pages.size > 1

    fun push(page: AnimeDetailSubject) {
        pages.add(Page(page, fromPerson = false))
    }

    fun replaceCurrent(page: AnimeDetailSubject) {
        val index = pages.lastIndex
        if (pages[index].subject.media.namespaceKey == page.media.namespaceKey) {
            // Keeping the origin marker matters: the detail fetch answering this
            // page must not make Back forget that it came from a person sheet.
            pages[index] = pages[index].copy(subject = page)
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
    fun adoptExternal(page: AnimeDetailSubject, fromPerson: Boolean = false) {
        if (page.media.namespaceKey == current.media.namespaceKey) {
            // A refresh of the page already on top keeps its own origin. The
            // host's subject is also re-adopted when returning from a pushed
            // route, and a relation above an appearance page must not suddenly
            // claim to be that appearance just because the origin key is still
            // set underneath it.
            val index = pages.lastIndex
            pages[index] = pages[index].copy(subject = page)
        } else {
            pages.add(Page(page, fromPerson = fromPerson))
        }
    }

    fun pop(): Boolean {
        if (!canGoBack) return false
        pages.removeAt(pages.lastIndex)
        return true
    }
}

/**
 * Keeps a detail window's [DetailSubjectStack] alive while another destination
 * covers its host.
 *
 * `SequelDetailSheet` is a dialog owned by whichever screen opened it, and
 * `NavHost` disposes the covered destination's composition. Plain `remember`
 * lost the nested pages on any pushed route - a studio credit, a friend's
 * profile - so coming back to a relation or a person-appearance page made Back
 * close the whole window instead of stepping through the history. The
 * destination's `NavBackStackEntry` retains its ViewModel for the round trip,
 * which is the same mechanism `rememberDetailSelection` uses for the selected
 * title.
 */
internal class DetailSubjectStackViewModel : ViewModel() {
    private var stack: DetailSubjectStack? = null

    fun stackFor(subject: AnimeDetailSubject): DetailSubjectStack =
        stack ?: DetailSubjectStack(subject).also { stack = it }

    fun clear() {
        stack = null
    }
}
