package com.anisequel.ui.screens.library

import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.domain.list.ListStatusOption
import com.anisequel.domain.list.ListStatuses

/**
 * The status groups the Library draws, in AniList's own status order.
 *
 * Shared by the Library's grouped rows, grouped covers and the profile's
 * grouped layouts. Walking the list and inventing a heading per token would
 * reorder the page between refreshes, so every surface walks
 * [ListStatuses.options] instead.
 */
internal fun groupLibraryByStatus(
    visible: List<MediaListEntryItem>
): List<Pair<ListStatusOption, List<MediaListEntryItem>>> =
    ListStatuses.options.mapNotNull { option ->
        val entries = visible.filter { entry ->
            ListStatuses.normalize(entry.status) == option.apiValue
        }
        if (entries.isEmpty()) null else option to entries
    }

/** Entries whose status this build cannot classify, drawn under one trailing heading. */
internal fun unclassifiedLibraryEntries(
    visible: List<MediaListEntryItem>
): List<MediaListEntryItem> =
    visible.filter { entry -> ListStatuses.normalize(entry.status) == null }
