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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.anisequel.data.model.posterUrl
import com.anisequel.data.repository.RecommendationRepositoryAvailability
import com.anisequel.domain.recommend.RecommendationFilters
import com.anisequel.domain.recommend.RecommendationMode
import com.anisequel.domain.recommend.RecommendationQuery
import com.anisequel.domain.recommend.RecommendationResult
import com.anisequel.domain.recommend.RecommendationText
import com.anisequel.ui.components.cards.PosterPlaceholder
import com.anisequel.ui.screens.recommend.LocalRecommendationServices
import com.anisequel.ui.screens.recommend.RecommendationServices
import com.anisequel.ui.screens.recommend.poster
import com.anisequel.ui.screens.recommend.toMediaNode
import kotlinx.coroutines.CancellationException

/**
 * The recommendation shelves on a Nova title page.
 *
 * The first two are local: one is seeded from the title, the other is the saved
 * taste profile. The last is AniList's own user-submitted Recommendation
 * connection for this title, so it is about the title in front of the reader
 * rather than the viewer's library. All of them sit above Extras because that is
 * the last informational card, and a recommendation is the next action rather
 * than another fact about the title.
 *
 * Hidden completely when every source returns nothing. A heading over an empty
 * rail is worse than no section: it promises recommendations and then shows a
 * blank strip. The local requests are AniList reads too; a transport failure
 * drops one shelf rather than the whole card. The AniList shelf does not depend
 * on [LocalRecommendationServices], so it still shows when the local pipeline is
 * unavailable (signed out, for example).
 */
@Composable
internal fun DetailRecommendationSection(
    media: MediaNode,
    onOpenTitle: (MediaNode) -> Unit,
    onFindSimilar: ((MediaNode) -> Unit)?,
    modifier: Modifier = Modifier
) {
    // This shelf's catalogue path is anime-only. A manga title's id belongs to a
    // different namespace, so seeding it would silently recommend an anime that
    // happens to share a number. The AniList connection is filtered to anime for
    // the same reason.
    if (media.type != null && !media.type.equals("ANIME", ignoreCase = true)) return

    val aniListItems = remember(media.id, media.recommendations) {
        media.aniListRecommendations()
    }
    val services = LocalRecommendationServices.current
    var data by remember(media.id) { mutableStateOf<DetailRecommendationData?>(null) }

    LaunchedEffect(media.id, services) {
        data = services?.let { loadDetailRecommendations(it, media) }
    }

    val loaded = data
    if (aniListItems.isEmpty() &&
        loaded?.forYou.isNullOrEmpty() &&
        loaded?.similar.isNullOrEmpty()
    ) {
        return
    }

    DetailRecommendationShelves(
        media = media,
        data = loaded,
        aniListItems = aniListItems,
        onOpenTitle = onOpenTitle,
        onFindSimilar = onFindSimilar,
        modifier = modifier
    )
}

@Composable
private fun DetailRecommendationShelves(
    media: MediaNode,
    data: DetailRecommendationData?,
    aniListItems: List<MediaNode>,
    onOpenTitle: (MediaNode) -> Unit,
    onFindSimilar: ((MediaNode) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val local = data
    Column(modifier = modifier.fillMaxWidth()) {
        if (local != null && local.forYou.isNotEmpty()) {
            DetailRecommendationRail(
                title = "Recommended for you",
                subtitle = if (local.forYouFromLibrary) {
                    "From the scores and tags in your AniList library"
                } else {
                    "Based on the taste you saved"
                },
                entries = local.forYou,
                key = { it.anime.id },
                onSeeAll = null
            ) { result ->
                DetailRecommendationCard(
                    result = result,
                    onClick = { onOpenTitle(result.anime.toMediaNode()) }
                )
            }
        }
        if (local != null && local.similar.isNotEmpty()) {
            if (local.forYou.isNotEmpty()) Spacer(modifier = Modifier.height(14.dp))
            DetailRecommendationRail(
                title = "Similar to this anime",
                subtitle = "Same genres and tags as ${media.displayName}",
                entries = local.similar,
                key = { it.anime.id },
                onSeeAll = onFindSimilar?.let { open -> { open(media) } }
            ) { result ->
                DetailRecommendationCard(
                    result = result,
                    onClick = { onOpenTitle(result.anime.toMediaNode()) }
                )
            }
        }
        if (aniListItems.isNotEmpty()) {
            if (local?.forYou?.isNotEmpty() == true || local?.similar?.isNotEmpty() == true) {
                Spacer(modifier = Modifier.height(14.dp))
            }
            DetailRecommendationRail(
                title = "AniList viewers recommend",
                subtitle = "From AniList's recommendations for ${media.displayName}",
                entries = aniListItems,
                key = { it.id },
                onSeeAll = null
            ) { node ->
                AniListRecommendationCard(
                    media = node,
                    onClick = { onOpenTitle(node) }
                )
            }
        }
    }
}

/**
 * Loads both shelves outside the composable body.
 *
 * Both requests share a profile, and either can fail without taking the other
 * shelf down. Keeping the catches here leaves composition readable and stops a
 * single failed request from becoming a blank title page.
 */
private suspend fun loadDetailRecommendations(
    services: RecommendationServices,
    media: MediaNode
): DetailRecommendationData? {
    if (services.repository.availability !is RecommendationRepositoryAvailability.Available) {
        return null
    }
    val profile = recommendationCall { services.preferences.load() } ?: return null

    val similar = recommendationCall {
        services.repository.recommend(
            RecommendationQuery(
                seedAnimeId = media.id,
                settings = profile.settings.copy(limit = DETAIL_LIMIT),
                // Browse filters belong to the recommendation page; a title
                // "more like this" should not vanish because the reader once
                // narrowed Home to one season or studio.
                filters = RecommendationFilters()
            )
        )
    }?.items.orEmpty().filterNot { it.anime.id == media.id }

    val forYouFromLibrary = profile.mode == RecommendationMode.LIBRARY
    val forYou = if (profile.mode != RecommendationMode.SEED && profile.hasTarget) {
        recommendationCall {
            services.repository.recommend(
                profile.toQuery(offset = 0).copy(
                    settings = profile.settings.copy(limit = DETAIL_LIMIT)
                )
            )
        }?.items.orEmpty().filterNot { result ->
            result.anime.id == media.id || similar.any { it.anime.id == result.anime.id }
        }
    } else {
        emptyList()
    }

    return DetailRecommendationData(
        forYou = forYou,
        similar = similar,
        forYouFromLibrary = forYouFromLibrary
    )
}

/**
 * Runs a recommendation request and turns a transport failure into a missing
 * shelf, while still letting cancellation through.
 */
private suspend fun <T> recommendationCall(block: suspend () -> T): T? =
    try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

private data class DetailRecommendationData(
    val forYou: List<RecommendationResult>,
    val similar: List<RecommendationResult>,
    val forYouFromLibrary: Boolean
)

@Composable
private fun <T> DetailRecommendationRail(
    title: String,
    subtitle: String,
    entries: List<T>,
    key: (T) -> Any,
    onSeeAll: (() -> Unit)?,
    card: @Composable (T) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detail_recommendation_${title.lowercase().replace(' ', '_')}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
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
            }
            if (onSeeAll != null) {
                TextButton(onClick = onSeeAll) {
                    Text("See all")
                }
            }
        }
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

@Composable
private fun DetailRecommendationCard(
    result: RecommendationResult,
    onClick: () -> Unit
) {
    val anime = result.anime
    Column(
        modifier = Modifier
            .width(108.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("detail_recommendation_card")
    ) {
        Box(
            modifier = Modifier
                .width(108.dp)
                .height(154.dp)
                .clip(RoundedCornerShape(14.dp))
        ) {
            PosterPlaceholder(title = anime.displayTitle, modifier = Modifier.fillMaxSize())
            AsyncImage(
                model = anime.poster(),
                contentDescription = anime.displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = RecommendationText.formatPercentage(result.percentage),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = anime.displayTitle,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AniListRecommendationCard(
    media: MediaNode,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(108.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("detail_anilist_recommendation_card")
    ) {
        Box(
            modifier = Modifier
                .width(108.dp)
                .height(154.dp)
                .clip(RoundedCornerShape(14.dp))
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
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * The AniList connection, reduced to the posters the row can open.
 *
 * AniList can recommend a manga from an anime, or the same title back to itself;
 * neither belongs in an anime row. The rating is AniList's aggregate user
 * rating for the edge, so sorting by it puts the strongest recommendations first.
 * Adult entries are dropped without consulting a setting: this row is drawn on a
 * title page, where the same unconditional filter already applies to the local
 * candidate pool.
 */
internal fun MediaNode.aniListRecommendations(): List<MediaNode> =
    recommendations?.nodes.orEmpty()
        .sortedByDescending { it.rating ?: 0 }
        .mapNotNull { it.mediaRecommendation }
        .filter { recommendation ->
            recommendation.id > 0 &&
                recommendation.id != id &&
                recommendation.type.equals("ANIME", ignoreCase = true) &&
                !recommendation.isAdult
        }
        .distinctBy { it.id }
        .take(ANILIST_DETAIL_LIMIT)

private const val DETAIL_LIMIT = 6
private const val ANILIST_DETAIL_LIMIT = 12
