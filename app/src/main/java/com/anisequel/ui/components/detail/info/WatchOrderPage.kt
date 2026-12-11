package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.displayName
import com.anisequel.data.model.formatLabel
import com.anisequel.data.model.isManga
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.seasonLabel
import com.anisequel.domain.franchise.WatchEntry
import com.anisequel.domain.franchise.WatchGraphEdge
import com.anisequel.domain.franchise.WatchOrderMode
import com.anisequel.domain.franchise.buildWatchOrder
import com.anisequel.domain.list.ListStatuses
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.components.expressive.bouncyPress
import kotlinx.coroutines.CancellationException

/**
 * The dedicated watch-order page: the verified sequence for this franchise.
 *
 * A destination of the detail page, not a section of the info page - it composes
 * over Info the way Comments does, with its own header, order switch and loading,
 * and the capsule beneath it owns the way back. Tapping an entry opens that
 * title through the sheet's existing subject replacement (the same hop a
 * relation card makes), which is also where its list entry is edited: there is
 * deliberately no second editor here.
 *
 * The default mode is [WatchOrderMode.RECOMMENDED] every time the page is keyed
 * to a new title; the reader's switch is remembered per title, never carried
 * silently onto the next franchise.
 */
@Composable
internal fun WatchOrderPage(
    subject: MediaNode,
    onOpenMedia: (MediaNode) -> Unit,
    onClose: () -> Unit,
    immersive: Boolean = false,
    bottomContentPadding: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val loader = LocalWatchOrderLoader.current
    var mode by rememberSaveable(subject.namespaceKey) {
        mutableStateOf(WatchOrderMode.RECOMMENDED)
    }
    var data by remember(subject.namespaceKey) {
        mutableStateOf<WatchOrderData?>(null)
    }
    var failed by remember(subject.namespaceKey) { mutableStateOf(false) }
    LaunchedEffect(subject.namespaceKey, loader) {
        data = null
        failed = false
        if (loader == null) {
            data = WatchOrderData(
                subject = subject,
                graphEdges = subject.relations?.edges.orEmpty()
                    .map { WatchGraphEdge(subject, it) }
            )
            return@LaunchedEffect
        }
        try {
            loader.load(subject)
                .onSuccess { data = it }
                .onFailure { failed = true }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Throwable) {
            failed = true
        }
        // A load that failed or found nothing still leaves the page with the
        // subject's own edges to sequence - the detail query already paid for
        // them, and an empty page over a franchise the reader can see on the
        // info page would be a worse answer than the shorter verified one.
        if (data == null) {
            data = WatchOrderData(
                subject = subject,
                graphEdges = subject.relations?.edges.orEmpty()
                    .map { WatchGraphEdge(subject, it) }
            )
        }
    }

    val order = data?.let { loaded ->
        buildWatchOrder(loaded.subject, loaded.graphEdges, loaded.unconfirmed, mode)
    }

    Surface(
        modifier = modifier.fillMaxSize().testTag("watch_order_page"),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = AppVectorIcons.Close,
                        contentDescription = "Close watch order"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (subject.isManga) "Reading order" else "Watch order",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = subject.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            when {
                order == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ExpressiveLoadingIndicator(modifier = Modifier.size(32.dp))
                            Text(
                                text = "Working out the order…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                else -> {
                    WatchOrderBody(
                        subject = subject,
                        mode = mode,
                        onModeChange = { mode = it },
                        entries = order.entries,
                        unconfirmed = order.unconfirmed,
                        completedCount = order.completedCount,
                        fraction = order.fraction,
                        failed = failed,
                        onOpenMedia = onOpenMedia,
                        bottomContentPadding = bottomContentPadding,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun WatchOrderBody(
    subject: MediaNode,
    mode: WatchOrderMode,
    onModeChange: (WatchOrderMode) -> Unit,
    entries: List<WatchEntry>,
    unconfirmed: List<MediaNode>,
    completedCount: Int,
    fraction: Float,
    failed: Boolean,
    onOpenMedia: (MediaNode) -> Unit,
    bottomContentPadding: Dp,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("watch_order_list"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 8.dp,
            bottom = bottomContentPadding
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "wo_header", contentType = "wo_header") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = cardPosterUrl(subject),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(52.dp)
                            .height(70.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = subject.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (entries.size > 1) {
                                "$completedCount of ${entries.size} finished · " +
                                    "${entries.size - completedCount} to go"
                            } else {
                                "Only this title is verified so far"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (entries.size > 1) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .testTag("watch_order_page_progress")
                    )
                }
                if (failed) {
                    Text(
                        text = "Some of this order could not be refreshed just now - " +
                            "what is verified is still shown.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WatchOrderMode.entries.forEach { option ->
                        ExpressiveStateChip(
                            label = option.label,
                            selected = option == mode,
                            onClick = { onModeChange(option) },
                            modifier = Modifier.weight(1f),
                            minTouchTargetHeight = 44.dp,
                            role = Role.RadioButton,
                            onClickLabel = "Show ${option.label.lowercase()}",
                        )
                    }
                }
                Text(
                    text = if (mode == WatchOrderMode.RECOMMENDED) {
                        "Built from AniList's own sequel and prequel links. " +
                            "Entries marked optional are not placed by a link."
                        } else {
                            "Oldest first, by AniList's start dates."
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (entries.isEmpty()) {
            item(key = "wo_empty", contentType = "wo_empty") {
                Text(
                    text = "No verified sequence for this title yet. AniList may " +
                        "simply not have linked it to its neighbours.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
        }

        itemsIndexed(
            items = entries,
            key = { _, entry -> "wo_${entry.node.id}_${entry.node.type.orEmpty()}" },
            contentType = { _, _ -> "watch_entry" }
        ) { index, entry ->
            WatchEntryRow(
                position = index + 1,
                entry = entry,
                onOpen = { onOpenMedia(entry.node) }
            )
        }

        if (unconfirmed.isNotEmpty()) {
            item(key = "wo_unconfirmed_heading", contentType = "wo_note") {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Possibly related — not verified",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Found by title search. AniList does not link " +
                            "these to this franchise, so they are not in the order " +
                            "above - open one to judge for yourself.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            itemsIndexed(
                items = unconfirmed,
                key = { _, node -> "wo_unconfirmed_${node.id}_${node.type.orEmpty()}" },
                contentType = { _, _ -> "watch_unconfirmed" }
            ) { _, node ->
                WatchEntryRow(
                    position = null,
                    entry = WatchEntry(
                        node = node,
                        relationToSubject = null,
                        isSubject = false,
                        certain = false
                    ),
                    // Unverified is not "optional": the heading above already
                    // says these are unconfirmed, and repeating the uncertain-
                    // position label the spine's side entries carry would blur
                    // the one distinction the section exists to make.
                    unconfirmed = true,
                    onOpen = { onOpenMedia(node) }
                )
            }
        }
    }
}

@Composable
private fun WatchEntryRow(
    position: Int?,
    entry: WatchEntry,
    onOpen: () -> Unit,
    unconfirmed: Boolean = false
) {
    val node = entry.node
    val listEntry = node.mediaListEntry
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (entry.isSubject) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f)
        },
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .bouncyPress(pressedScale = 0.98f)
            .clickable(role = Role.Button, onClick = onOpen)
            .testTag("watch_entry_${node.id}")
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (position != null) {
                Text(
                    text = position.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .width(32.dp)
                        .testTag("watch_entry_position_${node.id}")
                )
            }
            AsyncImage(
                model = cardPosterUrl(node),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(52.dp)
                    .height(70.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = node.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = node.watchMetaLine(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val relationLabels = watchRelationLabels(entry, unconfirmed)
                if (relationLabels.isNotEmpty()) {
                    Text(
                        text = relationLabels.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                // The viewer's standing, only when an entry was actually asked
                // about: signed out, the row says nothing rather than claiming
                // every entry is unlisted.
                if (listEntry?.status != null) {
                    Text(
                        text = node.watchStatusLine(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("watch_entry_status_${node.id}")
                    )
                }
            }
            Icon(
                imageVector = AppVectorIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** Format · year · season, as one quiet line; missing facts simply absent. */
private fun MediaNode.watchMetaLine(): String {
    val year = seasonYear ?: startDate?.year
    return listOfNotNull(
        formatLabel,
        year?.toString(),
        seasonLabel?.takeIf { it.isNotBlank() }
    ).joinToString(" · ")
}

/**
 * The relation line under an entry's meta.
 *
 * AniList's own words for the edge first ("Parent" for the work a side story
 * belongs to, which groups under Other on the card); the category label is the
 * grouping, shown only when no direct edge named this entry. Unconfirmed rows
 * carry none of it - the section heading already says what they are.
 */
private fun watchRelationLabels(entry: WatchEntry, unconfirmed: Boolean): List<String> =
    buildList {
        if (unconfirmed) return@buildList
        entry.relationLabel?.let { add(it) }
            ?: entry.relationToSubject?.let { add(it.label) }
        if (entry.isSubject) add("This title")
        if (!entry.certain && !entry.isSubject) {
            add("Optional · position not established")
        } else if (!entry.certain && entry.isSubject) {
            add("Position not established")
        }
    }

/** Status plus progress, when the viewer has an entry on this title. */
private fun MediaNode.watchStatusLine(): String {
    val entry = mediaListEntry
    val total = if (isManga) chapters ?: volumes else episodes
    val progress = entry?.progress?.let { done ->
        if (total != null && total > 0) " · $done/$total" else ""
    }.orEmpty()
    return ListStatuses.label(entry?.status, isManga) + progress
}
