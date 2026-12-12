package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRelationEdge
import com.anisequel.data.model.displayName
import com.anisequel.data.model.isManga
import com.anisequel.data.model.metaLabel
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.posterColor
import com.anisequel.data.model.progressTotalUnits
import com.anisequel.data.model.typeLabelFor
import com.anisequel.domain.franchise.FranchiseGroup
import com.anisequel.domain.franchise.WatchGraphEdge
import com.anisequel.domain.franchise.buildWatchOrder
import com.anisequel.domain.franchise.franchiseGroups
import com.anisequel.domain.list.ListStatuses
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.ScoreBadge
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.cards.toCoverColorOrNull
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.theme.LocalSetWatchOrderEnabled

/**
 * The two franchise cards: who this title belongs with, and how to watch them.
 *
 * One feature, two cards with separate jobs - the relationships card answers
 * "what exists around this title", grouped by the relation AniList declares;
 * the watch-order card answers "in what order, and how far through it am I",
 * and is the route to the dedicated page. They are separate surfaces rather
 * than one card with two headings because a reader who wants the ordering
 * should not have to scroll a cast of side stories to reach it, and a reader
 * browsing alternatives should not be handed a sequence number.
 *
 * Both read only the subject's own edges. The bounded expansion and the alias
 * search live behind the watch-order page's loader, so neither card costs the
 * info page a request - the page that opens the order pays for the order.
 */
@Composable
internal fun FranchiseRelationshipsCard(
    media: MediaNode,
    onOpen: (MediaNode) -> Unit,
    onOpenWatchOrder: (() -> Unit)?,
    modifier: Modifier = Modifier,
    watchOrderEnabled: Boolean = true
) {
    val groups = remember(media) { franchiseGroups(media) }
    val anime = !media.isManga
    val setWatchOrderEnabled = LocalSetWatchOrderEnabled.current
    InfoCard(
        modifier = modifier.testTag("franchise_card"),
        title = if (anime) "Franchise relationships" else "Franchise & adaptations",
        icon = AppVectorIcons.FranchiseBranch,
        trailing = {
            Text(
                text = groups.sumOf { it.edges.size }.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    ) {
        if (groups.isEmpty()) {
            Text(
                text = "AniList lists no prequels, sequels or side material for " +
                    "this title yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            groups.forEach { group ->
                FranchiseGroupRow(subject = media, group = group, onOpen = onOpen)
            }
        }
        // The route to the watch-order page, present only while that section
        // is on. Its hide switches live in the nav bar and on the watch-order
        // page itself; when
        // the section is off, this card is the way back, so the foot of the
        // card says the section is hidden and offers the eye that shows it
        // again - a turned-off section must never be a one-way door the
        // reader has to go hunting through settings to reopen.
        if (onOpenWatchOrder != null) {
            TextButton(
                onClick = onOpenWatchOrder,
                modifier = Modifier
                    .align(Alignment.End)
                    .testTag("franchise_open_watch_order")
            ) {
                Icon(
                    imageVector = AppVectorIcons.List,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (anime) "Open watch order" else "Open reading order")
            }
        } else if (!watchOrderEnabled) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.End)
            ) {
                Icon(
                    imageVector = AppVectorIcons.Visibility,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (anime) "Watch order hidden" else "Reading order hidden",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = { setWatchOrderEnabled(true) },
                    modifier = Modifier.testTag("franchise_show_watch_order")
                ) {
                    Text("Show")
                }
            }
        }
    }
}

/**
 * One category: its label, then its titles as a horizontal poster rail.
 *
 * Horizontal, like every other shelf on this page: the cover is the
 * identity of a relation, and a rail of covers reads at a glance in a way
 * a stack of text rows does not - the vertical list this replaced spent a
 * full-width card per entry and still truncated the same titles. The
 * group label stays above the rail so the category (sequels, side
 * stories, adaptations) remains scannable without opening anything, and
 * the parts past the first screen sit behind a sideways scroll the
 * rail's own cut-off poster advertises. Empty groups never arrive.
 */
@Composable
private fun FranchiseGroupRow(
    subject: MediaNode,
    group: FranchiseGroup,
    onOpen: (MediaNode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = group.category.label.uppercase(java.util.Locale.ROOT),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("franchise_group_${group.category.name}")
        )
        // Keyed on the title: following a tile swaps the subject under this
        // same composition slot, and an unkeyed rail would carry the old
        // title's sideways scroll position onto the new title's rails -
        // opening exactly where the reader never scrolled.
        key(subject.namespaceKey, group.category.name) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(end = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("franchise_group_row_${group.category.name}")
            ) {
                items(
                    items = group.edges,
                    key = { edge -> "franchise_${edge.node.id}_${edge.relationType}" }
                ) { edge ->
                    FranchiseRelationTile(subject = subject, edge = edge, onOpen = onOpen)
                }
            }
        }
    }
}

/**
 * One relation as a poster tile: cover, relation pill, title, the facts
 * line AniList declares, and the reader's own standing on the entry.
 *
 * The pill rides on the cover at rail-tile width, where the full word
 * ("SIDE STORY", "ADAPTATION") fits beside the artwork instead of being
 * ellipsised to "SIDE..." on a thumbnail. The standing line comes from
 * the relation node's mediaListEntry, which the detail query already
 * pays for on every edge; no entry (or no sign-in) says nothing rather
 * than claiming "not on your list" for an account never asked.
 */
@Composable
private fun FranchiseRelationTile(
    subject: MediaNode,
    edge: MediaRelationEdge,
    onOpen: (MediaNode) -> Unit
) {
    val node = edge.node
    Column(
        modifier = Modifier
            .width(104.dp)
            .bouncyPress(pressedScale = 0.97f)
            .clickable(role = Role.Button, onClickLabel = "Open ${node.displayName}") {
                onOpen(node)
            }
            .testTag("franchise_relation_${node.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(139.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(
                    node.posterColor.toCoverColorOrNull()
                        ?: MaterialTheme.colorScheme.surfaceContainerHighest
                )
        ) {
            AsyncImage(
                model = cardPosterUrl(node),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Surface(
                shape = ExpressiveShapes.pill,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
            ) {
                Text(
                    text = edge.typeLabelFor(subject).uppercase(java.util.Locale.ROOT),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            node.averageScore?.let { score ->
                ScoreBadge(
                    score = score,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = node.displayName,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.heightIn(min = 34.dp)
        )
        Text(
            text = edge.metaLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        node.userProgressLine()?.let { standing ->
            Text(
                text = standing,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("franchise_status_${node.id}")
            )
        }
    }
}


/**
 * The watch-order card: the sequence at a glance, and the way into the page.
 *
 * Summarised from the subject's direct edges only - the page's bounded
 * expansion can lengthen the sequence, and this card says so by counting what
 * is verified here rather than promising the fuller total. Progress is the
 * builder's own completed reading, so the card and the page cannot disagree
 * about how far through the franchise the reader is.
 */
@Composable
internal fun WatchOrderSummaryCard(
    media: MediaNode,
    onOpenWatchOrder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val order = remember(media) {
        buildWatchOrder(
            subject = media,
            graphEdges = media.relations?.edges.orEmpty().map { WatchGraphEdge(media, it) }
        )
    }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("watch_order_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = AppVectorIcons.List,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (media.isManga) "Reading order" else "Watch order",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (order.totalCount > 1) {
                            "${order.completedCount} of ${order.totalCount} finished"
                        } else {
                            "No connected sequence found yet"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (order.totalCount > 1) {
                    Text(
                        text = "${(order.fraction * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (order.totalCount > 1) {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { order.fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .testTag("watch_order_progress")
                )
                Text(
                    text = "Recommended viewing order, verified from AniList's " +
                        "own relationships. Side stories are marked optional inside.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = onOpenWatchOrder,
                modifier = Modifier
                    .align(Alignment.End)
                    .testTag("watch_order_open")
            ) {
                Text(if (media.isManga) "Open reading order" else "Open watch order")
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = AppVectorIcons.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * The viewer's standing on this title as one line - "Watching · 12/24",
 * "Watching · 12", "Completed" - or null when there is no entry to read.
 *
 * The amount is never dropped for want of a total: an airing sequel whose
 * episode count AniList has not announced still has a watched count, and
 * the old reading ("Watching" alone, the number discarded with the missing
 * denominator) was the franchise card and the watch order disagreeing with
 * the reader about how far through a show they were. The total is
 * [progressTotalUnits] - chapters for a manga,
 * never volumes, because volumes are what the work measures, not what the
 * entry counts. Signed-out or unlisted says nothing: claiming "not on your
 * list" for an account that was never asked is the other wrong answer.
 */
internal fun MediaNode.userProgressLine(): String? {
    val entry = mediaListEntry ?: return null
    val status = entry.status ?: return null
    val amount = entry.progress?.let { progress ->
        val total = progressTotalUnits
        if (total != null) "${progress.coerceAtMost(total)}/$total" else progress.toString()
    }
    return listOfNotNull(ListStatuses.label(status, isManga), amount).joinToString(" · ")
}
