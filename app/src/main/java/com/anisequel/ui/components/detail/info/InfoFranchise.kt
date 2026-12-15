package com.anisequel.ui.components.detail.info

import androidx.compose.animation.animateContentSize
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
import com.anisequel.data.model.displayName
import com.anisequel.data.model.formatLabel
import com.anisequel.data.model.isManga
import com.anisequel.data.model.lengthLabel
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.posterColor
import com.anisequel.data.model.progressTotalUnits
import com.anisequel.ui.components.detail.detailCoverPressOrigin
import com.anisequel.data.model.statusLabel
import com.anisequel.domain.franchise.FranchiseRelation
import com.anisequel.domain.franchise.SeasonPosition
import com.anisequel.domain.franchise.WatchEntry
import com.anisequel.domain.franchise.WatchGraphEdge
import com.anisequel.domain.franchise.franchiseSideRelations
import com.anisequel.domain.franchise.immediateSeasons
import com.anisequel.domain.list.ListStatuses
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.ScoreBadge
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.cards.toCoverColorOrNull
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import java.util.Locale

/**
 * The franchise section: the immediate seasons as their own card, the rest as
 * one row.
 *
 * ## Two cards, two questions
 *
 * A reader comes down here for one of two things: "which season comes directly
 * before, which directly after" - or "what else belongs to this title" - side
 * stories, spin-offs, alternative versions and the source work. The seasons
 * card used to draw the whole verified spine, so a fourth season two links away
 * was presented as the second season's next thing to watch. It now draws at most
 * two rows - one previous and one next when both exist, otherwise two on the
 * available side - and the extended sequence remains the watch-order page's job,
 * with the rest of the franchise staying in the relationships row. When the
 * relation graph finishes loading after first paint, the card resizes with a
 * spring instead of snapping its neighbour list into place.
 *
 * Everything else is one sideways row of posters, each tile carrying its own
 * relation pill - no category chips, no headings, no watch-order block under it.
 *
 * ## Where the edges come from
 *
 * [related] is the bounded spine expansion the info page loads beside the
 * subject: the subject's own edges plus the pages of the verified season
 * neighbours, walked breadth first for a few fetches. The card used to read
 * only the subject's edges, so a side story AniList files against season one
 * was absent from season three's page even though the watch-order page knew
 * about it. The loader stays optional: a preview or a sheet with no repository
 * passes nothing and the card draws what the subject already carries.
 */
@Composable
internal fun FranchiseSeasonsCard(
    media: MediaNode,
    onOpen: (MediaNode) -> Unit,
    modifier: Modifier = Modifier,
    related: List<WatchGraphEdge> = emptyList()
) {
    val seasons = remember(media, related) { immediateSeasons(media, related) }
    // Only direct neighbours belong here. No verified previous and no verified
    // next is not a card with an empty heading; it is no card at all.
    if (!seasons.hasAny) return
    val count = seasons.previous.size + seasons.next.size
    InfoCard(
        modifier = modifier
            .animateContentSize(animationSpec = ExpressiveMotion.FastSpatialSize)
            .testTag("franchise_seasons_card"),
        title = if (media.isManga) "Reading sequence" else "Seasons",
        icon = AppVectorIcons.FranchiseBranch,
        trailing = {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            seasons.previous.forEachIndexed { index, entry ->
                SeasonCardRow(
                    entry = entry,
                    position = if (index == 0) {
                        SeasonPosition.PREVIOUS
                    } else {
                        SeasonPosition.ALSO_PREVIOUS
                    },
                    onOpen = onOpen
                )
            }
            seasons.next.forEachIndexed { index, entry ->
                SeasonCardRow(
                    entry = entry,
                    position = if (index == 0) {
                        SeasonPosition.NEXT
                    } else {
                        SeasonPosition.ALSO_NEXT
                    },
                    onOpen = onOpen
                )
            }
            if (seasons.ambiguous) {
                Text(
                    text = if (seasons.hiddenCount > 0) {
                        "AniList lists more direct neighbours here than the two " +
                            "rows can show, and the verified spine cannot order " +
                            "them. The closest two are shown; the rest stay in " +
                            "franchise relationships."
                    } else {
                        "AniList lists more than one direct neighbour here and " +
                            "the verified spine cannot order them, so both are shown."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("franchise_season_ambiguity")
                )
            }
        }
    }
}

/**
 * One immediate season neighbour as a wide cover card.
 *
 * The cover is the identity and the scrim carries the words, because a season
 * is recognised by its artwork before its name. The caption is the position -
 * "Previous season" or "Next season" - never a transitive descendant dressed up
 * as the next thing to watch. The pill still carries AniList's relation word
 * from the subject's side, and an indirect neighbour names the page that
 * declared the edge.
 */
@Composable
private fun SeasonCardRow(
    entry: WatchEntry,
    position: SeasonPosition,
    onOpen: (MediaNode) -> Unit
) {
    val node = entry.node
    val pill = entry.relationLabel ?: entry.relationToSubject?.label ?: "Related"
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(138.dp)
            // The season card opens the neighbour's title page, so the pressed
            // cover is the flight's origin.
            .detailCoverPressOrigin(cardPosterUrl(node), MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .background(
                node.posterColor.toCoverColorOrNull()
                    ?: MaterialTheme.colorScheme.surfaceContainerHighest
            )
            .bouncyPress(pressedScale = 0.98f)
            .clickable(role = Role.Button, onClickLabel = "Open ${node.displayName}") {
                onOpen(node)
            }
            .testTag("franchise_season_${node.namespaceKey}")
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
                text = pill.uppercase(Locale.ROOT),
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
                    .graphicsLayer {
                        if (position == SeasonPosition.PREVIOUS ||
                            position == SeasonPosition.ALSO_PREVIOUS
                        ) {
                            rotationZ = 180f
                        }
                    }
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
                    modifier = Modifier.testTag("franchise_season_status_${node.namespaceKey}")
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
                text = node.franchiseMetaLabel,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            entry.relationProvenance?.let { provenance ->
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = provenance,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.86f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("franchise_season_provenance_${node.namespaceKey}")
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = position.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primaryContainer,
                maxLines = 1,
                modifier = Modifier.testTag("franchise_season_position_${node.namespaceKey}")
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
        modifier = modifier
            .animateContentSize(animationSpec = ExpressiveMotion.FastSpatialSize)
            .testTag("franchise_card"),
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
                text = "AniList lists no other franchise connections for this title yet.",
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
                    // The relation type is part of the identity: one title can
                    // be both a SUMMARY and a COMPILATION of the same season,
                    // and those are two facts, not one tile. A key without it
                    // made LazyRow throw on the duplicate.
                    key = { relation ->
                        "franchise_${relation.node.namespaceKey}_" +
                            "${relation.relationType ?: relation.category.name}_" +
                            relation.owner.namespaceKey
                    }
                ) { relation ->
                    FranchiseRelationTile(subject = media, relation = relation, onOpen = onOpen)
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
    relation: FranchiseRelation,
    onOpen: (MediaNode) -> Unit
) {
    val node = relation.node
    val provenance = relation.provenanceLabel(subject)
    val alsoListed = relation.otherOwners
    Column(
        modifier = Modifier
            .width(108.dp)
            .bouncyPress(pressedScale = 0.97f)
            .clickable(role = Role.Button, onClickLabel = "Open ${node.displayName}") {
                onOpen(node)
            }
            .testTag("franchise_relation_${node.namespaceKey}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(144.dp)
                // The relation tile opens the neighbour's title page, so the
                // pressed cover is the flight's origin.
                .detailCoverPressOrigin(cardPosterUrl(node), MaterialTheme.shapes.medium)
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
                    text = relation.labelFor(subject).uppercase(Locale.ROOT),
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
            text = node.franchiseMetaLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        provenance?.let { reason ->
            Text(
                text = reason,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("franchise_provenance_${node.namespaceKey}")
            )
        }
        if (alsoListed.isNotEmpty()) {
            Text(
                text = "Also listed by ${alsoListed.first().displayName}" +
                    if (alsoListed.size > 1) " +${alsoListed.size - 1}" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("franchise_also_${node.namespaceKey}")
            )
        }
        node.userProgressLine()?.let { standing ->
            Text(
                text = standing,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("franchise_status_${node.namespaceKey}")
            )
        }
    }
}

/**
 * Format · length · year · status, as one quiet line; missing facts simply absent.
 *
 * The same facts [com.anisequel.data.model.metaLabel] draws on a relation edge,
 * stated for the bare node the season card carries. Status is shown only when
 * it is news - a finished title's status is the least interesting thing about
 * it, while an unstarted sequel is exactly what the row should say.
 */
private val MediaNode.franchiseMetaLabel: String
    get() {
        val parts = buildList {
            add(formatLabel)
            lengthLabel?.let(::add)
            (seasonYear ?: startDate?.year)?.let { add(it.toString()) }
            val status = statusLabel
            if (status != "Finished" && status != "Unknown") add(status)
        }
        return parts.joinToString(" · ")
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
