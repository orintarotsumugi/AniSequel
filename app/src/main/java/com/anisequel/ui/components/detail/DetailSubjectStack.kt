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

    fun pop(): Boolean {
        if (!canGoBack) return false
        pages.removeAt(pages.lastIndex)
        return true
    }
}
