package com.anisequel.ui.components.detail

import androidx.compose.runtime.mutableStateMapOf

/** The readable pages inside one title detail window. */
internal enum class DetailPageTab {
    INFO,
    WATCH_ORDER,
    COMMENTS
}

/**
 * The active detail page for each title the reader visits in one sheet.
 *
 * `rememberSaveable(titleKey)` resets when the key changes; it does not keep one
 * value per title. A relation hop therefore used to forget whether the title
 * underneath was on Comments or Watch Order. This state map gives anime and manga
 * their own slots, including when AniList reuses an id between the two.
 */
internal class DetailPageTabMemory {
    private val tabs = mutableStateMapOf<String, DetailPageTab>()

    fun selectedFor(titleKey: String): DetailPageTab =
        tabs[titleKey] ?: DetailPageTab.INFO

    fun select(titleKey: String, tab: DetailPageTab) {
        tabs[titleKey] = tab
    }
}

/** A later tab arrives from the right; moving back arrives from the left. */
internal fun detailTabDirection(from: DetailPageTab, to: DetailPageTab): Int =
    if (to.ordinal >= from.ordinal) 1 else -1
