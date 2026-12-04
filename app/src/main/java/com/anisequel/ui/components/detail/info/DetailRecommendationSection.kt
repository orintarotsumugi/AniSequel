package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.displayName
import com.anisequel.data.model.isManga
import com.anisequel.data.model.posterUrl
import com.anisequel.ui.components.cards.PosterPlaceholder

/**
 * AniList's own user-submitted recommendations on a Nova title page.
 *
 * One row, for both anime and manga. It used to be one of three shelves: two
 * local rails ("Recommended for you" and "Similar to this anime") came from the
 * local recommendation pipeline, and this API row sat below them. The local rails
 * only spoke anime, repeated the same idea under longer names, and cost two requests every
 * time a title page opened. AniList's Recommendation connection is already about
 * the title in front of the reader, works for manga too, and rides on the detail
 * response that the page already fetched.
 *
 * The heading is deliberately short: "Recommendation", with the title's own type
 * below it. Hidden entirely when the connection is empty, because a heading over
 * a blank rail promises something the page does not have.
 */
@Composable
internal fun DetailRecommendationSection(
    media: MediaNode,
    onOpenTitle: (MediaNode) -> Unit,
    modifier: Modifier = Modifier
) {
    val items = remember(media.id, media.isManga, media.recommendations) {
        media.aniListRecommendations()
    }
    if (items.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        DetailRecommendationRail(
            title = "Recommendation",
            subtitle = if (media.isManga) "Similar to this manga" else "Similar to this anime",
            entries = items,
            key = { it.id }
        ) { node ->
            RecommendationCard(
                media = node,
                onClick = { onOpenTitle(node) }
            )
        }
    }
}

@Composable
private fun <T> DetailRecommendationRail(
    title: String,
    subtitle: String,
    entries: List<T>,
    key: (T) -> Any,
    card: @Composable (T) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detail_recommendation_${title.lowercase().replace(' ', '_')}")
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 0.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(entries, key = key) { entry ->
                card(entry)
            }
        }
    }
}

/**
 * The poster's radius, and only the poster's.
 *
 * This used to be 14.dp on the whole column. On a 108.dp card that made the
 * artwork read as a capsule, and the outer clip cut the second title line at
 * the bottom corners even though the line sat below the picture. The artwork
 * keeps a normal poster edge; the title is left unclipped.
 */
private val RecommendationPosterShape = RoundedCornerShape(10.dp)

@Composable
private fun RecommendationCard(
    media: MediaNode,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(108.dp)
            .clickable(onClick = onClick)
            .testTag("detail_anilist_recommendation_card")
    ) {
        Box(
            modifier = Modifier
                .width(108.dp)
                .height(154.dp)
                .clip(RecommendationPosterShape)
        ) {
            PosterPlaceholder(title = media.displayName, modifier = Modifier.fillMaxSize())
            AsyncImage(
                model = media.posterUrl,
                contentDescription = media.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = media.displayName,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            // A hair of inset keeps the first and last glyphs off the card's
            // edge, where the old rounded clip was shaving them.
            modifier = Modifier.padding(horizontal = 1.dp)
        )
    }
}

/**
 * The AniList connection, reduced to the posters the row can open.
 *
 * AniList can recommend a manga from an anime, or the same title back to itself;
 * neither belongs in the row. The row follows the title's namespace: an anime
 * page keeps anime edges, a manga page keeps manga edges. The rating is AniList's
 * aggregate user rating for the edge, so sorting by it puts the strongest
 * recommendations first. Adult entries are dropped without consulting a setting:
 * this row is drawn on a title page, where the same unconditional filter already
 * applies to relations and the local candidate pool.
 */
internal fun MediaNode.aniListRecommendations(): List<MediaNode> {
    val wantedType = if (isManga) "MANGA" else "ANIME"
    return recommendations?.nodes.orEmpty()
        .sortedByDescending { it.rating ?: 0 }
        .mapNotNull { it.mediaRecommendation }
        .filter { recommendation ->
            recommendation.id > 0 &&
                recommendation.id != id &&
                recommendation.type.equals(wantedType, ignoreCase = true) &&
                !recommendation.isAdult
        }
        .distinctBy { it.id }
        .take(ANILIST_DETAIL_LIMIT)
}

private const val ANILIST_DETAIL_LIMIT = 12
