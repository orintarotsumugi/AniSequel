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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.components.expressive.bouncyPress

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
 * ## One category at a time
 *
 * The categories used to be stacked: a heading, a rail, another heading, another
 * rail - a card that grew by the height of every group a franchise happened to
 * have, and pushed the watch order below a shelf nobody had asked to read first.
 * They are a chip rail now, one chip per category, with the chosen category's
 * posters underneath. The chips say what the card holds, and the card's height
 * stops depending on how many of them there are.
 *
 * ## Where the edges come from
 *
 * [related] is the bounded expansion the info page loads beside the subject:
 * the subject's own edges plus one level of its franchise neighbours' pages. The
 * card used to read only the subject's edges, so a side story AniList files
 * against season one was absent from season three's page - "does not get the
 * side stories" - even though the watch-order page, which pays for the same
 * walk, knew about it. The loader stays optional: a preview or a sheet with no
 * repository passes nothing and the card draws what the subject already carries.
 */
@Composable
internal fun FranchiseRelationshipsCard(
    media: MediaNode,
    onOpen: (MediaNode) -> Unit,
    onOpenWatchOrder: (() -> Unit)?,
    modifier: Modifier = Modifier,
    related: List<WatchGraphEdge> = emptyList()
) {
    val groups = remember(media, related) { franchiseGroups(media, related) }
    val anime = !media.isManga
    // The chosen category is remembered per title: following a relation swaps
    // the subject under this same card, and a shared selection would open the
    // next title on the previous title's category.
    var chosen by rememberSaveable(media.namespaceKey) { mutableStateOf<String?>(null) }
    val active = groups.firstOrNull { it.category.name == chosen } ?: groups.firstOrNull()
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
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("franchise_category_chips")
            ) {
                items(items = groups, key = { it.category.name }) { group ->
                    ExpressiveStateChip(
                        label = group.category.label,
                        selected = group.category == active?.category,
                        onClick = { chosen = group.category.name },
                        minTouchTargetHeight = 48.dp,
                        role = Role.RadioButton,
                        onClickLabel = "Show ${group.category.label.lowercase()}",
                        modifier = Modifier.testTag("franchise_group_${group.category.name}")
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            active?.let { group ->
                FranchisePosterRail(subject = media, group = group, onOpen = onOpen)
            }
        }
        // The route to the watch-order page, present only while that section
        // is on. Its switch lives on the Details editing page now, with the
        // rest of the page's own settings, rather than in this card's foot.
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
        }
    }
}

/**
 * One category's titles as a horizontal poster rail.
 *
 * Horizontal, like every other shelf on this page: the cover is the identity of a
 * relation, and a rail of covers reads at a glance in a way a stack of text rows
 * does not. The category is named by the chip above it, so the rail carries no
 * second heading of its own.
 */
@Composable
private fun FranchisePosterRail(
    subject: MediaNode,
    group: FranchiseGroup,
    onOpen: (MediaNode) -> Unit
) {
    // Keyed on the title: following a tile swaps the subject under this same
    // composition slot, and an unkeyed rail would carry the old title's
    // sideways scroll position onto the new title's rail - opening exactly
    // where the reader never scrolled.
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

/**
 * One relation as a poster tile: cover, relation pill, title, the facts line
 * AniList declares, and the reader's own standing on the entry.
 *
 * The pill rides on the cover at rail-tile width, where the full word
 * ("SIDE STORY", "ADAPTATION") fits beside the artwork instead of being
 * ellipsised to "SIDE..." on a thumbnail. The standing line comes from the
 * relation node's mediaListEntry, which the detail query already pays for on
 * every edge; no entry (or no sign-in) says nothing rather than claiming "not
 * on your list" for an account never asked.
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
