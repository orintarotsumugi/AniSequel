package com.anisequel.ui.screens.nextup

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaCoverImage
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.formatLabelOf
import com.anisequel.domain.discovery.DiscoveryCollection
import com.anisequel.domain.discovery.DiscoveryKey
import com.anisequel.domain.discovery.NextUpEntry
import com.anisequel.domain.discovery.DiscoveryMedia
import com.anisequel.domain.discovery.DiscoveryMediaType
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveSegmentedBar
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.nova.NovaSurface

/**
 * The three collections, in one place.
 *
 * A row opens the shared info page even when the title has left the Planning
 * list. The stored snapshot has enough to build a summary node, and the detail
 * host fills the rest in; deleting the row because AniList no longer calls the
 * title "Planning" would erase a decision the reader made here.
 */
@Composable
fun NextUpCollections(
    state: NextUpUiState,
    onSelectCollection: (DiscoveryCollection) -> Unit,
    onOpenDetail: (DiscoveryMedia) -> Unit,
    onRestore: (DiscoveryKey) -> Unit,
    onMove: (DiscoveryKey, DiscoveryCollection) -> Unit,
    onReorder: (DiscoveryKey, Int) -> Unit,
    onRequestReset: () -> Unit,
    onConfirmReset: () -> Unit,
    onCancelReset: () -> Unit,
    onOpenDeck: () -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val collection = state.collection
    val rows = state.collectionRows(collection)
    val counts = DiscoveryCollection.entries.associateWith {
        state.current.document.entries(it).size
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (state.initializing) {
            NextUpLoading(
                title = "Opening your collections",
                body = "Reading the ${state.selectedType.label.lowercase()} decisions saved " +
                    "on this device.",
                modifier = Modifier.weight(1f)
            )
            return@Column
        }

        ExpressiveSegmentedBar(
            options = DiscoveryCollection.entries.map { target ->
                val count = counts.getValue(target)
                if (count > 0) "${target.shortLabel} $count" else target.shortLabel
            },
            selectedIndex = DiscoveryCollection.entries.indexOf(collection),
            onSelect = { index -> onSelectCollection(DiscoveryCollection.entries[index]) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp)
        )

        if (collection == DiscoveryCollection.NOT_INTERESTED && rows.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kept on this device. Your AniList Planning list is unchanged.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onRequestReset) {
                    Text("Reset all")
                }
            }
        }

        if (rows.isEmpty()) {
            CollectionEmpty(
                collection = collection,
                onOpenDeck = onOpenDeck,
                onOpenPicker = onOpenPicker,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("next_up_collection_list"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = rows,
                    // LazyColumn saves this key in a Bundle. DiscoveryKey is a
                    // domain data class, so pass its Bundle-safe string form or
                    // opening a collection crashes on Android.
                    key = { it.entry.key.saveableKey },
                    contentType = { "next_up_collection_row" }
                ) { row ->
                    CollectionRow(
                        row = row,
                        collection = collection,
                        queueSize = rows.size,
                        onOpen = {
                            onOpenDetail(row.entry.toDiscoverySummary())
                        },
                        onRestore = { onRestore(row.entry.key) },
                        onMove = { target -> onMove(row.entry.key, target) },
                        onReorder = { offset -> onReorder(row.entry.key, offset) },
                        modifier = Modifier.animateItem(
                            placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                            fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                            fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                        )
                    )
                }
            }
        }
    }

    if (state.confirmResetRejected) {
        val count = state.current.document.notInterested.size
        AlertDialog(
            onDismissRequest = onCancelReset,
            title = { Text("Reset Not Interested?") },
            text = {
                Text(
                    "$count ${if (count == 1) "title returns" else "titles return"} to " +
                        "discovery. Saved and Next Queue are unchanged; nothing on AniList " +
                        "is touched."
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmReset) {
                    Text("Return to discovery")
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelReset) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun CollectionEmpty(
    collection: DiscoveryCollection,
    onOpenDeck: () -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (collection) {
        DiscoveryCollection.SAVED -> NextUpMessage(
            icon = AppVectorIcons.BookmarkAdd,
            title = "Nothing saved yet",
            body = "Swipe left on a card, or tap Save on a random pick, to keep it here " +
                "for later.",
            modifier = modifier,
            actionLabel = "Open the deck",
            onAction = onOpenDeck
        )

        DiscoveryCollection.QUEUE -> NextUpMessage(
            icon = AppVectorIcons.List,
            title = "Next Queue is empty",
            body = "Swipe up, or tap Next queue, to build the order you will actually " +
                "start with. Queue mode in the random picker follows this order.",
            modifier = modifier,
            actionLabel = "Open the deck",
            onAction = onOpenDeck,
            secondaryLabel = "Surprise me instead",
            onSecondary = onOpenPicker
        )

        DiscoveryCollection.NOT_INTERESTED -> NextUpMessage(
            icon = AppVectorIcons.Close,
            title = "No titles set aside",
            body = "Titles you swipe right on stay here instead of disappearing. Restore " +
                "one any time, or reset the whole list.",
            modifier = modifier
        )
    }
}

@Composable
private fun CollectionRow(
    row: NextUpCollectionRow,
    collection: DiscoveryCollection,
    queueSize: Int,
    onOpen: () -> Unit,
    onRestore: () -> Unit,
    onMove: (DiscoveryCollection) -> Unit,
    onReorder: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val media = row.entry.toDiscoverySummary()
    var menuOpen by remember(row.entry.key) { mutableStateOf(false) }

    NovaSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("next_up_collection_row")
            .clickable(onClickLabel = "Open details", onClick = onOpen),
        shape = RoundedCornerShape(ExpressiveShapes.ExtraLargeCorner)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NextUpCover(
                media = media,
                modifier = Modifier
                    .width(62.dp)
                    .height(90.dp),
                corner = ExpressiveShapes.MediumCorner
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = row.entry.metaLine(media.type),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (collection == DiscoveryCollection.QUEUE) {
                        Surface(
                            shape = ExpressiveShapes.pill,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = if (row.queuePosition == 1) {
                                    "Next"
                                } else {
                                    "#${row.queuePosition}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (!row.stillPlanning) {
                        Surface(
                            shape = ExpressiveShapes.pill,
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = "Not on Planning",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = AppVectorIcons.OverflowMenu,
                        contentDescription = "Actions for ${row.entry.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false }
                ) {
                    if (collection == DiscoveryCollection.QUEUE) {
                        DropdownMenuItem(
                            text = { Text("Move up") },
                            enabled = (row.queuePosition ?: 1) > 1,
                            onClick = {
                                menuOpen = false
                                onReorder(-1)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Move down") },
                            enabled = (row.queuePosition ?: queueSize) < queueSize,
                            onClick = {
                                menuOpen = false
                                onReorder(1)
                            }
                        )
                    }
                    if (collection != DiscoveryCollection.SAVED) {
                        DropdownMenuItem(
                            text = { Text("Save for later") },
                            onClick = {
                                menuOpen = false
                                onMove(DiscoveryCollection.SAVED)
                            }
                        )
                    }
                    if (collection != DiscoveryCollection.QUEUE) {
                        DropdownMenuItem(
                            text = { Text("Add to Next Queue") },
                            onClick = {
                                menuOpen = false
                                onMove(DiscoveryCollection.QUEUE)
                            }
                        )
                    }
                    if (collection != DiscoveryCollection.NOT_INTERESTED) {
                        DropdownMenuItem(
                            text = { Text("Not interested") },
                            onClick = {
                                menuOpen = false
                                onMove(DiscoveryCollection.NOT_INTERESTED)
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Return to discovery") },
                        onClick = {
                            menuOpen = false
                            onRestore()
                        }
                    )
                }
            }
        }
    }
}

/** A summary node good enough to open the shared info page and its detail fetch. */
private fun NextUpEntry.toDiscoverySummary(): DiscoveryMedia {
    val type = key.mediaType
    return DiscoveryMedia(
        key = key,
        node = MediaNode(
            id = key.mediaId,
            type = type.apiValue,
            title = MediaTitle(romaji = title),
            format = format,
            seasonYear = year,
            coverImage = MediaCoverImage(extraLarge = coverUrl, large = coverUrl)
        )
    )
}

private fun NextUpEntry.metaLine(type: DiscoveryMediaType): String = buildList {
    format?.let { add(formatLabelOf(it, isManga = type == DiscoveryMediaType.MANGA)) }
    year?.let { add(it.toString()) }
}.joinToString(" · ").ifBlank { "Planning" }

private val DiscoveryCollection.shortLabel: String
    get() = when (this) {
        DiscoveryCollection.SAVED -> "Saved"
        DiscoveryCollection.QUEUE -> "Queue"
        DiscoveryCollection.NOT_INTERESTED -> "Not interested"
    }
