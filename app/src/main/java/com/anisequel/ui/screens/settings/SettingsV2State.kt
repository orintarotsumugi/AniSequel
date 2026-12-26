package com.anisequel.ui.screens.settings

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf

/**
 * Whether Settings is drawing the new layout instead of the classic one.
 *
 * The two layouts are deliberately separate roots: classic stays byte-for-byte
 * where the existing tests and screenshots expect it, and every v2-only behaviour
 * reads this local instead of forking a page. Off by default.
 */
internal val LocalSettingsV2 = compositionLocalOf { false }

/**
 * Current values for shelf rows in the new layout, keyed by the row's test tag.
 *
 * The classic Settings screen already passes hub values through
 * [SettingsSummaries]. The v2 layout also answers the rows one level below a
 * page, from the same preference instances the pages write through, without
 * making every shelf collect its own flow.
 */
internal val LocalSettingsV2RowValues = compositionLocalOf<Map<String, String>> { emptyMap() }

/**
 * Anchors for the cards a studio page can scroll to.
 *
 * A studio page keeps its existing single scroll; this registry only remembers
 * each [SectionCard]'s requester by its title so the pinned index can ask the
 * scroll parent to bring that card into view.
 */
internal val LocalSettingsV2Anchors = compositionLocalOf<SettingsV2AnchorRegistry?> { null }

internal class SettingsV2AnchorRegistry {
    val anchors = mutableStateMapOf<String, BringIntoViewRequester>()

    fun register(title: String, requester: BringIntoViewRequester) {
        anchors[title] = requester
    }

    fun unregister(title: String, requester: BringIntoViewRequester) {
        if (anchors[title] === requester) {
            anchors.remove(title)
        }
    }

    fun requesterFor(title: String): BringIntoViewRequester? = anchors[title]
}
