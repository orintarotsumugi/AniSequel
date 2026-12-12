package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.anisequel.data.model.posterColor
import com.anisequel.data.model.progressTotalUnits
import com.anisequel.data.model.typeLabelFor
import com.anisequel.domain.franchise.WatchGraphEdge
import com.anisequel.domain.franchise.franchiseSeasons
import com.anisequel.domain.franchise.franchiseSideRelations
import com.anisequel.domain.list.ListStatuses
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.ScoreBadge
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.cards.toCoverColorOrNull
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import java.util.Locale

/**
 * The franchise section: the seasons as their own card, the rest as one row.
 *
 * ## Two cards, two questions
 *
 * A reader comes down here for one of two things: "what comes next" - the
 * prequels and sequels, in the order they air - or "what else belongs to this
 * title" - side stories, spin-offs, alternative versions and the source work.
 * The card used to answer both in one stack of category rows, so a franchise
 * with three sequels and one special drew the special between the sequels and
 * the sequel under a heading two screens down.
 *
 * Now the seasons are separated: their own card, one full-width cover per
 * season, the relation on a pill and a caption that says which way it sits
 * ("Watch before" / "Up next"). Everything else is one sideways row of posters,
 * each tile carrying its own relation pill - no category chips, no headings, no
 * watch-order block under it.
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
internal fun FranchiseSeasonsCard(
    media: MediaNode,
    onOpen: (MediaNode) -> Unit,
    modifier: Modifier = Modifier,
    related: List<WatchGraphEdge> = emptyList()
) {
    val seasons = remember(media, related) { franchiseSeasons(media, related) }
    if (seasons.isEmpty()) return
    InfoCard(
        modifier = modifier.testTag("franchise_seasons_card"),
        title = "Seasons",
        icon = AppVectorIcons.FranchiseBranch,
        trailing = {
            Text(
                text = seasons.size.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            seasons.forEach { edge ->
                SeasonCardRow(subject = media, edge = edge, onOpen = onOpen)
            }
        }
    }
}

/**
 * One prequel or sequel as a wide cover card.
 *
 * The cover is the identity and the scrim carries the words, because a season
 * is recognised by its artwork before its name. The caption is the season's
 * position, not its AniList relation word alone: "Watch before" and "Up next"
 * are the two things a reader asks of a spine, and the pill above still says
 * PREQUEL or SEQUEL for anyone who wants AniList's own term. The arrow repeats
 * the direction in the shape the reference client uses, mirrored for a prequel.
 */
@Composable
private fun SeasonCardRow(
    subject: MediaNode,
    edge: MediaRelationEdge,
    onOpen: (MediaNode) -> Unit
) {
    val node = edge.node
    val isPrequel = edge.relationType.equals("PREQUEL", ignoreCase = true)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(138.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(
                node.posterColor.toCoverColorOrNull()
                    ?: MaterialTheme.colorScheme.surfaceContainerHighest
            )
            .bouncyPress(pressedScale = 0.98f)
            .clickable(role = Role.Button, onClickLabel = "Open ${node.displayName}") {
                onOpen(node)
            }
            .testTag("franchise_season_${node.id}")
    ) {
        AsyncImage(
            model = cardPosterUrl(node),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // The scrim always runs to black rather than to the theme surface: it
        // sits on artwork, and a surface-tinted scrim over a dark cover made the
        // title unreadable on exactly the posters that needed it most.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.10f),
                        0.45f to Color.Black.copy(alpha = 0.30f),
                        1f to Color.Black.copy(alpha = 0.86f)
                    )
                )
        )
        Surface(
            shape = ExpressiveShapes.pill,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                text = edge.typeLabelFor(subject).uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
            )
        }
        Surface(
            shape = ExpressiveShapes.pill,
            color = Color.Black.copy(alpha = 0.42f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .size(30.dp)
        ) {
            Icon(
                imageVector = AppVectorIcons.ChevronRight,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
                    .graphicsLayer { if (isPrequel) rotationZ = 180f }
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            node.userProgressLine()?.let { standing ->
                Text(
                    text = standing,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("franchise_season_status_${node.id}")
                )
            }
            Text(
                text = node.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = edge.metaLabel,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (isPrequel) "Watch before" else "Up next",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primaryContainer,
                maxLines = 1
            )
        }
    }
}

/**
 * The rest of the franchise as one sideways row of poster tiles.
 *
 * One row, mixed categories, each tile labelled by its own relation pill: the
 * season card has already taken the spine out, so a shelf per category here is
 * the stack that made the card grow with whatever a franchise happened to have.
 * The count in the header is the number of tiles, because that is what the row
 * holds.
 */
@Composable
internal fun FranchiseRelationshipsCard(
    media: MediaNode,
    onOpen: (MediaNode) -> Unit,
    modifier: Modifier = Modifier,
    related: List<WatchGraphEdge> = emptyList()
) {
    val relations = remember(media, related) { franchiseSideRelations(media, related) }
    InfoCard(
        modifier = modifier.testTag("franchise_card"),
        title = if (media.isManga) "Relations" else "Franchise relationships",
        icon = AppVectorIcons.FranchiseBranch,
        trailing = {
            Text(
                text = relations.size.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    ) {
        if (relations.isEmpty()) {
            Text(
                text = "AniList lists no side material for this title yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(end = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("franchise_relations_row")
            ) {
                items(
                    items = relations,
                    key = { edge -> "franchise_${edge.node.id}_${edge.relationType}" }
                ) { edge ->
                    FranchiseRelationTile(subject = media, edge = edge, onOpen = onOpen)
                }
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
            .width(108.dp)
            .bouncyPress(pressedScale = 0.97f)
            .clickable(role = Role.Button, onClickLabel = "Open ${node.displayName}") {
                onOpen(node)
            }
            .testTag("franchise_relation_${node.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(144.dp)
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
                    text = edge.typeLabelFor(subject).uppercase(Locale.ROOT),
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
