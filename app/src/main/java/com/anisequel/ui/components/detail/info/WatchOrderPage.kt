package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.background
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.anisequel.data.model.lengthLabel
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.progressTotalUnits
import com.anisequel.data.model.seasonLabel
import com.anisequel.domain.franchise.WatchEntry
import com.anisequel.domain.franchise.WatchGraphEdge
import com.anisequel.domain.franchise.WatchOrderMode
import com.anisequel.domain.franchise.buildWatchOrder
import com.anisequel.domain.franchise.isCompletedEntry
import com.anisequel.domain.franchise.watchCompletionEdit
import com.anisequel.data.model.SimpleMediaListEntry
import com.anisequel.ui.components.detail.EntryEditor
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.theme.LocalSetWatchOrderEnabled
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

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
    entryEditor: EntryEditor? = null,
    immersive: Boolean = false,
    bottomContentPadding: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    var mode by rememberSaveable(subject.namespaceKey) {
        mutableStateOf(WatchOrderMode.RECOMMENDED)
    }
    var filter by rememberSaveable(subject.namespaceKey) {
        mutableStateOf(WatchOrderFilter.ALL)
    }
    val (data, failed) = rememberWatchOrderLoad(subject)
    val ticks = rememberWatchTicks(subject, entryEditor)
    val order = data?.let { loaded ->
        buildWatchOrder(
            loaded.subject.tickedCopy(ticks.tickedKeys),
            loaded.graphEdges.map { graph ->
                WatchGraphEdge(
                    graph.owner.tickedCopy(ticks.tickedKeys),
                    graph.edge.copy(node = graph.edge.node.tickedCopy(ticks.tickedKeys))
                )
            },
            loaded.unconfirmed,
            mode
        )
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
                // The section's own hide switch, on the page it hides: it
                // used to live in the detail capsule among the navigation
                // destinations, where a settings toggle sat dressed as a
                // tab and gave no hint what it acted on. Here the context
                // is the section itself; turning it off closes this page
                // and takes the destination and summary card with it. The
                // Details editing page carries the same switch, which is
                // where it is turned back on.
                val setWatchOrderEnabled = LocalSetWatchOrderEnabled.current
                IconButton(
                    onClick = {
                        setWatchOrderEnabled(false)
                        onClose()
                    },
                    modifier = Modifier.testTag("watch_order_hide_toggle")
                ) {
                    Icon(
                        imageVector = AppVectorIcons.VisibilityOff,
                        contentDescription = "Hide watch order section"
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
                        filter = filter,
                        onFilterChange = { filter = it },
                        entries = order.entries,
                        unconfirmed = order.unconfirmed,
                        completedCount = order.completedCount,
                        fraction = order.fraction,
                        failed = failed,
                        tickError = ticks.error,
                        canTick = entryEditor != null,
                        tickingKeys = ticks.tickingKeys,
                        onTick = ticks.onTick,
                        onOpenMedia = onOpenMedia,
                        bottomContentPadding = bottomContentPadding,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * One reading of the order: everything, or one kind of entry.
 *
 * Categories are the facts the sequence itself carries - where an entry
 * sits against this title (prequels are whatever the verified order
 * places before it), what format AniList files it under (movies, OVAs
 * and ONAs, specials), and whether the order actually places it (side
 * stories are the entries the builder could not place with certainty).
 * Filtering only subsets the displayed sequence; the order, its numbers
 * and its completed count are the full sequence's, in every view.
 */
internal enum class WatchOrderFilter(val label: String) {
    ALL("All"),
    PREQUELS("Prequels"),
    MOVIES("Movies"),
    OVAS("OVAs & ONAs"),
    SPECIALS("Specials"),
    SIDE_STORIES("Side stories");

    fun matches(entry: WatchEntry, index: Int, subjectIndex: Int): Boolean = when (this) {
        ALL -> true
        PREQUELS -> subjectIndex >= 0 && index < subjectIndex
        MOVIES -> entry.node.formatMatches("MOVIE")
        OVAS -> entry.node.formatMatches("OVA", "ONA")
        SPECIALS -> entry.node.formatMatches("SPECIAL")
        SIDE_STORIES -> !entry.certain && !entry.isSubject
    }

    /** Unconfirmed titles carry a format but no relation, so only format filters can match them. */
    fun matchesNode(node: MediaNode): Boolean = when (this) {
        ALL -> true
        MOVIES -> node.formatMatches("MOVIE")
        OVAS -> node.formatMatches("OVA", "ONA")
        SPECIALS -> node.formatMatches("SPECIAL")
        PREQUELS, SIDE_STORIES -> false
    }
}

internal fun MediaNode.formatMatches(vararg formats: String): Boolean =
    formats.any { format.equals(it, ignoreCase = true) }

/** The filter chips and, while one is active, how much of the order it is showing. */
@Composable
private fun WatchOrderFilterRow(
    filter: WatchOrderFilter,
    onFilterChange: (WatchOrderFilter) -> Unit,
    shownCount: Int,
    totalCount: Int
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(end = 4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(
                items = WatchOrderFilter.entries,
                key = { it.name }
            ) { option ->
                ExpressiveStateChip(
                    label = option.label,
                    selected = option == filter,
                    onClick = { onFilterChange(option) },
                    minTouchTargetHeight = 44.dp,
                    role = Role.RadioButton,
                    onClickLabel = "Show ${option.label.lowercase()} in the order",
                    modifier = Modifier.testTag("watch_order_filter_${option.name.lowercase()}")
                )
            }
        }
        if (filter != WatchOrderFilter.ALL) {
            Text(
                text = "$shownCount of $totalCount shown",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("watch_order_filter_count")
            )
        }
    }
}


/** The page header: subject, progress, order switch, filter chips and the tick hint. */
@Composable
private fun WatchOrderHeader(
    subject: MediaNode,
    mode: WatchOrderMode,
    onModeChange: (WatchOrderMode) -> Unit,
    filter: WatchOrderFilter,
    onFilterChange: (WatchOrderFilter) -> Unit,
    entriesSize: Int,
    completedCount: Int,
    fraction: Float,
    shownCount: Int,
    failed: Boolean,
    tickError: String?,
    canTick: Boolean
) {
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
                    text = if (entriesSize > 1) {
                        "$completedCount of $entriesSize finished · " +
                            "${entriesSize - completedCount} to go"
                    } else {
                        "Only this title is verified so far"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (entriesSize > 1) {
            WavyProgressBar(
                progress = fraction,
                height = 18.dp,
                entranceKey = subject.namespaceKey,
                modifier = Modifier
                    .fillMaxWidth()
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
        if (entriesSize > 1) {
            WatchOrderFilterRow(
                filter = filter,
                onFilterChange = onFilterChange,
                shownCount = shownCount,
                totalCount = entriesSize
            )
        }
        if (tickError != null) {
            Text(
                text = tickError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("watch_order_tick_error")
            )
        } else if (!canTick && entriesSize > 1) {
            Text(
                text = "Sign in to swipe an entry as watched.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WatchOrderBody(
    subject: MediaNode,
    mode: WatchOrderMode,
    onModeChange: (WatchOrderMode) -> Unit,
    filter: WatchOrderFilter,
    onFilterChange: (WatchOrderFilter) -> Unit,
    entries: List<WatchEntry>,
    unconfirmed: List<MediaNode>,
    completedCount: Int,
    fraction: Float,
    failed: Boolean,
    tickError: String?,
    canTick: Boolean,
    tickingKeys: Set<String>,
    onTick: (MediaNode) -> Unit,
    onOpenMedia: (MediaNode) -> Unit,
    bottomContentPadding: Dp,
    modifier: Modifier = Modifier
) {
    // Filtering is a reading aid over the verified sequence, never a second
    // ordering: entries keep their full-sequence numbers when subsetted, so
    // "the third entry" is the third entry in every view of the order.
    val subjectIndex = entries.indexOfFirst { it.isSubject }
    val visibleEntries = entries.withIndex().filter { (index, entry) ->
        filter.matches(entry, index, subjectIndex)
    }
    val visibleUnconfirmed = unconfirmed.filter { filter.matchesNode(it) }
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
            WatchOrderHeader(
                subject = subject,
                mode = mode,
                onModeChange = onModeChange,
                filter = filter,
                onFilterChange = onFilterChange,
                entriesSize = entries.size,
                completedCount = completedCount,
                fraction = fraction,
                shownCount = visibleEntries.size,
                failed = failed,
                tickError = tickError,
                canTick = canTick
            )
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

        if (entries.isNotEmpty() && visibleEntries.isEmpty()) {
            item(key = "wo_filter_empty", contentType = "wo_empty") {
                Text(
                    text = "No ${filter.label.lowercase()} in this order.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(vertical = 24.dp)
                        .testTag("watch_order_filter_empty")
                )
            }
        }

        items(
            items = visibleEntries,
            key = { (index, entry) -> "wo_${entry.node.id}_${entry.node.type.orEmpty()}_$index" },
            contentType = { "watch_entry" }
        ) { (index, entry) ->
            WatchEntryRow(
                position = index + 1,
                entry = entry,
                onTickDone = if (canTick && !isCompletedEntry(entry.node)) {
                    { onTick(entry.node) }
                } else {
                    null
                },
                tickInFlight = entry.node.namespaceKey in tickingKeys,
                onOpen = { onOpenMedia(entry.node) }
            )
        }

        if (visibleUnconfirmed.isNotEmpty()) {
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
                items = visibleUnconfirmed,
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
    unconfirmed: Boolean = false,
    onTickDone: (() -> Unit)? = null,
    tickInFlight: Boolean = false
) {
    val node = entry.node
    val listEntry = node.mediaListEntry
    val completed = isCompletedEntry(node)
    // The tick check springs in when the entry lands as watched - by a swipe
    // just now or by the list already saying so. Draw-phase scale only: the
    // row keeps its slot while the check settles.
    val checkScale by animateFloatAsState(
        targetValue = if (completed) 1f else 0.6f,
        animationSpec = com.anisequel.ui.components.expressive.ExpressiveMotion.FastSpatial,
        label = "watch_entry_check"
    )
    val haptic = LocalHapticFeedback.current
    val swipeScope = rememberCoroutineScope()
    val swipeOffset = remember(node.namespaceKey) { Animatable(0f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val tickThresholdPx = with(density) { 96.dp.toPx() }
    // Keyed on the entry, not the lambda (a fresh lambda per recomposition
    // would restart the detector mid-drag exactly when the tick lands); the
    // current callback is read through updated state instead.
    val currentTick by androidx.compose.runtime.rememberUpdatedState(onTickDone)
    val swipeModifier = if (onTickDone != null) {
        Modifier.pointerInput(node.namespaceKey) {
            detectHorizontalDragGestures(
                onDragStart = { swipeScope.launch { swipeOffset.stop() } },
                onHorizontalDrag = { change, dragAmount ->
                    change.consume()
                    swipeScope.launch {
                        swipeOffset.snapTo(
                            (swipeOffset.value + dragAmount).coerceIn(0f, tickThresholdPx * 1.5f)
                        )
                    }
                },
                onDragEnd = {
                    if (swipeOffset.value > tickThresholdPx) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentTick?.invoke()
                    }
                    swipeScope.launch {
                        swipeOffset.animateTo(
                            0f,
                            com.anisequel.ui.components.expressive.ExpressiveMotion.FastSpatial
                        )
                    }
                },
                onDragCancel = {
                    swipeScope.launch {
                        swipeOffset.animateTo(
                            0f,
                            com.anisequel.ui.components.expressive.ExpressiveMotion.FastSpatial
                        )
                    }
                }
            )
        }
    } else {
        Modifier
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        // What the swipe reveals: the check and the tint, growing with the
        // finger. Read in the draw phase, so a drag invalidates this layer
        // and nothing else on the page.
        if (onTickDone != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .graphicsLayer {
                        alpha = (swipeOffset.value / tickThresholdPx).coerceIn(0f, 1f)
                    }
                    .padding(start = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Icon(
                    imageVector = AppVectorIcons.CheckCircle,
                    contentDescription = "Watched",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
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
                .graphicsLayer { translationX = swipeOffset.value }
                .then(swipeModifier)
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
                    // The viewer's standing, only when an entry was actually
                    // asked about: signed out, the row says nothing rather
                    // than claiming every entry is unlisted. While a swipe
                    // tick is in flight the line says so instead of the old
                    // standing, so the row never claims a state the save has
                    // not confirmed yet.
                    if (tickInFlight) {
                        Text(
                            text = "Marking watched…",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (listEntry?.status != null) {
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
                if (completed) {
                    Icon(
                        imageVector = AppVectorIcons.CheckCircle,
                        contentDescription = "Watched",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = checkScale
                                scaleY = checkScale
                            }
                            .testTag("watch_entry_done_${node.id}")
                    )
                    Spacer(modifier = Modifier.width(4.dp))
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
}

/** Format · length · year · season, as one quiet line; missing facts simply absent. */
private fun MediaNode.watchMetaLine(): String {
    val year = seasonYear ?: startDate?.year
    return listOfNotNull(
        formatLabel,
        lengthLabel,
        year?.toString(),
        seasonLabel?.takeIf { it.isNotBlank() }
    ).joinToString(" · ")
}

/**
 * The relation line under an entry's meta.
 *
 * A direct edge shows AniList's own word ("Parent" for the work a side story
 * belongs to). An indirect one shows the provenance sentence instead, naming
 * the season whose page declared it: "Sequel to Saga III", never a bare
 * "Sequel" that would read as the opened title's immediate sequel. The
 * category label is the grouping, shown only when no edge named this entry.
 * Unconfirmed rows carry none of it - the section heading already says what
 * they are.
 */
private fun watchRelationLabels(entry: WatchEntry, unconfirmed: Boolean): List<String> =
    buildList {
        if (unconfirmed) return@buildList
        if (entry.relationOwner != null) {
            entry.relationProvenance?.let { add(it) }
                ?: entry.relationLabel?.let { add(it) }
        } else {
            entry.relationLabel?.let { add(it) }
                ?: entry.relationToSubject?.let { add(it.label) }
        }
        if (entry.isSubject) add("This title")
        if (!entry.certain && !entry.isSubject) {
            add("Optional · position not established")
        } else if (!entry.certain) {
            add("Position not established")
        }
    }

/** Status plus progress, when the viewer has an entry on this title. */
private fun MediaNode.watchStatusLine(): String = userProgressLine().orEmpty()

/** The subject's loaded graph and whether that load failed, for the page. */
private data class WatchTicks(
    val tickedKeys: Set<String>,
    val tickingKeys: Set<String>,
    val error: String?,
    val onTick: (MediaNode) -> Unit
)

/**
 * The swipe-tick state for one title's page.
 *
 * Entries ticked by swiping. The saved entry is the truth; this set is only
 * the optimistic half - it makes the row, its standing and the header bar
 * move in the same frame the swipe lands, instead of waiting for a reload
 * that may never come while the page stays open. A failed save never joins
 * the set. Extracted from the page body, whose complexity this state was
 * spending.
 */
@Composable
private fun rememberWatchTicks(
    subject: MediaNode,
    entryEditor: EntryEditor?
): WatchTicks {
    var tickedKeys by remember(subject.namespaceKey) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var tickingKeys by remember(subject.namespaceKey) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var tickError by remember(subject.namespaceKey) { mutableStateOf<String?>(null) }
    val tickScope = rememberCoroutineScope()
    fun tickNode(node: MediaNode) {
        val editor = entryEditor ?: return
        val key = node.namespaceKey
        if (key in tickingKeys || key in tickedKeys) return
        tickScope.launch {
            tickingKeys += key
            try {
                val result = editor.save(watchCompletionEdit(node))
                if (result.isSuccess) {
                    tickedKeys += key
                    tickError = null
                } else {
                    tickError = "Couldn't mark ${node.displayName} as watched."
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                tickError = "Couldn't mark ${node.displayName} as watched."
            } finally {
                tickingKeys -= key
            }
        }
    }
    return WatchTicks(tickedKeys, tickingKeys, tickError, ::tickNode)
}

/**
 * The subject's graph, loaded once per title; the subject's own edges when
 * the loader is absent (previews) or the load failed - the detail query
 * already paid for them, and an empty page over a franchise the reader can
 * see on the info page would be a worse answer than the shorter verified one.
 */
@Composable
private fun rememberWatchOrderLoad(
    subject: MediaNode
): Pair<WatchOrderData?, Boolean> {
    val loader = LocalWatchOrderLoader.current
    var data by remember(subject.namespaceKey) {
        mutableStateOf<WatchOrderData?>(null)
    }
    var failed by remember(subject.namespaceKey) { mutableStateOf(false) }
    LaunchedEffect(subject.namespaceKey, loader) {
        data = null
        failed = false
        if (loader == null) {
            data = subjectGraph(subject)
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
        if (data == null) {
            data = subjectGraph(subject)
        }
    }
    return data to failed
}

/** The verified graph the subject's own page already paid for. */
private fun subjectGraph(subject: MediaNode): WatchOrderData = WatchOrderData(
    subject = subject,
    graphEdges = subject.relations?.edges.orEmpty()
        .map { WatchGraphEdge(subject, it) }
)

/** [this] as it reads once it has been ticked from the watch-order page. */
private fun MediaNode.tickedCopy(tickedKeys: Set<String>): MediaNode {
    if (namespaceKey !in tickedKeys) return this
    // Chapters for a manga, episodes for anime: the units its entry counts.
    // A volumes total here wrote a chapter progress the size of a shelf.
    val total = progressTotalUnits
    return copy(
        mediaListEntry = SimpleMediaListEntry(
            status = "COMPLETED",
            progress = total,
            mediaId = id
        )
    )
}
