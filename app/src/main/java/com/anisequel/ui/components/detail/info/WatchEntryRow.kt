package com.anisequel.ui.components.detail.info

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.SimpleMediaListEntry
import com.anisequel.data.model.displayName
import com.anisequel.data.model.formatLabel
import com.anisequel.data.model.isManga
import com.anisequel.data.model.lengthLabel
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.seasonLabel
import com.anisequel.domain.franchise.WatchEntry
import com.anisequel.domain.franchise.isCompletedEntry
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.detail.detailCoverPressOrigin
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.bouncyPress
import kotlinx.coroutines.launch

/**
 * One row of the viewing sequence: poster, facts, relation provenance, and the
 * viewer's own progress.
 *
 * Swiping right reveals the completion affordance and asks for confirmation;
 * the save is never sent on the drag end itself. Tapping the row opens the
 * title, which stays the path to edit anything other than "I finished this".
 */
@Composable
internal fun WatchEntryRow(
    position: Int?,
    entry: WatchEntry,
    onOpen: () -> Unit,
    unconfirmed: Boolean = false,
    onTickRequest: (() -> Unit)? = null,
    tickInFlight: Boolean = false
) {
    val node = entry.node
    val listEntry = node.mediaListEntry
    val completed = isCompletedEntry(node)
    val read = node.isManga
    val doneLabel = if (read) "Read" else "Watched"
    // The tick check springs in when the entry lands as finished - by an
    // accepted swipe or by the list already saying so. Draw-phase scale only:
    // the row keeps its slot while the check settles.
    val checkScale: State<Float> = animateFloatAsState(
        targetValue = if (completed) 1f else 0.6f,
        animationSpec = ExpressiveMotion.FastSpatial,
        label = "watch_entry_check"
    )
    val haptic = LocalHapticFeedback.current
    val swipeScope = rememberCoroutineScope()
    val swipeOffset = remember(node.namespaceKey) { Animatable(0f) }
    val density = LocalDensity.current
    val tickThresholdPx = with(density) { 96.dp.toPx() }
    // Keyed on the entry, not the lambda (a fresh lambda per recomposition
    // would restart the detector mid-drag exactly when the tick lands); the
    // current callback is read through updated state instead.
    val currentTick by rememberUpdatedState(onTickRequest)
    val swipeEnabled = onTickRequest != null && !tickInFlight
    val swipeModifier = if (swipeEnabled) {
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
                        swipeOffset.animateTo(0f, ExpressiveMotion.FastSpatial)
                    }
                },
                onDragCancel = {
                    swipeScope.launch {
                        swipeOffset.animateTo(0f, ExpressiveMotion.FastSpatial)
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
        if (swipeEnabled) {
            SwipeCompletionReveal(
                swipeOffset = swipeOffset,
                tickThresholdPx = tickThresholdPx,
                doneLabel = doneLabel
            )
        }
        Surface(
            shape = MaterialTheme.shapes.large,
            color = if (entry.isSubject) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f)
            },
            border = BorderStroke(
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
                        // The row opens the entry's title page, so the pressed
                        // poster is the flight's origin.
                        .detailCoverPressOrigin(cardPosterUrl(node), MaterialTheme.shapes.medium)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                )
                Spacer(modifier = Modifier.width(12.dp))
                WatchEntryDetails(
                    entry = entry,
                    listEntry = listEntry,
                    read = read,
                    unconfirmed = unconfirmed,
                    tickInFlight = tickInFlight
                )
                if (completed) {
                    Icon(
                        imageVector = AppVectorIcons.CheckCircle,
                        contentDescription = doneLabel,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = checkScale.value
                                scaleY = checkScale.value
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

@Composable
private fun BoxScope.SwipeCompletionReveal(
    swipeOffset: Animatable<Float, *>,
    tickThresholdPx: Float,
    doneLabel: String
) {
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
            contentDescription = "Confirm $doneLabel",
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
private fun RowScope.WatchEntryDetails(
    entry: WatchEntry,
    listEntry: SimpleMediaListEntry?,
    read: Boolean,
    unconfirmed: Boolean,
    tickInFlight: Boolean
) {
    val node = entry.node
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
        // about: signed out, the row says nothing rather than claiming every
        // entry is unlisted. While a save is in flight the line says so
        // instead of the old standing, so the row never claims a state the
        // save has not confirmed yet.
        if (tickInFlight) {
            Text(
                text = if (read) "Marking read…" else "Marking watched…",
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
