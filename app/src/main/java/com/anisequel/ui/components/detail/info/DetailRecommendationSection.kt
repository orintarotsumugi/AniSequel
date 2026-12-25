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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRecommendation
import com.anisequel.data.model.displayName
import com.anisequel.data.model.isManga
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.posterUrl
import com.anisequel.ui.components.cards.PosterPlaceholder
import com.anisequel.ui.components.detail.detailCoverPressOrigin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import com.anisequel.ui.components.expressive.ExpressiveShapes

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
    modifier: Modifier = Modifier,
    scope: CoroutineScope = rememberCoroutineScope()
) {
    val loader = LocalDetailRecommendationLoader.current
    val memory = LocalDetailRecommendationPagingMemory.current
    val namespace = media.namespaceKey
    val recommendations = media.recommendations
    val firstPage = remember(namespace, recommendations) {
        media.aniListRecommendations()
    }
    // Paging state lives in a bounded per-namespace memory above this
    // LazyColumn item. Remembered here, it died whenever the row scrolled out
    // of the viewport and reset again when a detail refresh replaced the
    // connection, so every return to the row asked for page two from scratch.
    // Keying the memory by namespace still keeps ANIME_1 and MANGA_1 apart.
    val pagingState = remember(namespace, memory) {
        memory?.stateFor(namespace) ?: DetailRecommendationPagingState()
    }
    val extraPages = pagingState.extraPages
    val hasNextPage = pagingState.hasNextPage
    val isLoadingMore = pagingState.isLoadingMore
    val loadFailed = pagingState.loadFailed

    LaunchedEffect(pagingState, recommendations) {
        if (recommendations != null) {
            pagingState.seed(recommendations.pageInfo?.hasNextPage == true)
        }
    }

    // Per title, like the page list: the rail was remembered once for the
    // lifetime of the dialog, so a relation hop opened the next title's
    // Recommendation row at the previous title's horizontal scroll offset - and
    // near the end that offset could immediately request page two of the new
    // title's recommendations.
    val listState = key(namespace) { rememberLazyListState() }
    val items = (firstPage + extraPages).distinctBy { it.id }
    val nearEnd by remember(listState) {
        derivedStateOf {
            val layout = listState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            lastVisible >= layout.totalItemsCount - 2
        }
    }

    suspend fun loadNextPage() {
        val activeLoader = loader ?: return
        if (!pagingState.beginLoad()) return
        try {
            activeLoader.load(media.id, media.type, pagingState.nextPage)
                .onSuccess { page ->
                    pagingState.append(
                        media.aniListRecommendationNodes(page.recommendations),
                        page.hasNextPage
                    )
                }
                .onFailure { pagingState.fail() }
        } finally {
            // Also runs when the page scope is cancelled: a stranded
            // isLoadingMore would leave the end card spinning for the session.
            pagingState.finishLoad()
        }
    }

    // One request per arrival at the end, not a poll: snapshotFlow emits when
    // the last visible index changes, and the effect restarts only after a page
    // has been appended. A failure keeps the end card's retry button instead.
    // The load is launched in the page-level scope, not the effect's: this row
    // is a LazyColumn item, so scrolling it off-screen disposes the effect
    // while a page request is still on the wire, and cancelling that request
    // was the other way pages restarted at page one.
    LaunchedEffect(loader, scope, pagingState, namespace, media.type, items.size, hasNextPage) {
        if (loader == null || !hasNextPage) return@LaunchedEffect
        snapshotFlow { nearEnd }
            .filter { it }
            .collect { scope.launch { loadNextPage() } }
    }

    if (items.isEmpty() && (loader == null || !hasNextPage)) return

    Column(modifier = modifier.fillMaxWidth()) {
        DetailRecommendationRail(
            title = "Recommendation",
            subtitle = if (media.isManga) "Similar to this manga" else "Similar to this anime",
            entries = items,
            listState = listState,
            key = { it.id },
            footer = recommendationFooter(
                loader = loader,
                hasNextPage = hasNextPage,
                isLoadingMore = isLoadingMore,
                loadFailed = loadFailed,
                onLoadMore = { scope.launch { loadNextPage() } }
            )
        ) { node ->
            RecommendationCard(
                media = node,
                onClick = { onOpenTitle(node) }
            )
        }
    }
}

/**
 * The end-of-row card, or no footer at all.
 *
 * Kept out of the section body so the section's own branching stays about the
 * list: whether the loader can page and whether the last request failed are
 * three booleans that used to sit inside the layout expression.
 */
private fun recommendationFooter(
    loader: DetailRecommendationLoader?,
    hasNextPage: Boolean,
    isLoadingMore: Boolean,
    loadFailed: Boolean,
    onLoadMore: () -> Unit
): (@Composable () -> Unit)? {
    val showFooter = loader != null && (hasNextPage || isLoadingMore || loadFailed)
    if (!showFooter) return null

    return {
        RecommendationMoreCard(
            isLoading = isLoadingMore,
            failed = loadFailed,
            onLoadMore = onLoadMore
        )
    }
}

@Composable
private fun <T> DetailRecommendationRail(
    title: String,
    subtitle: String,
    entries: List<T>,
    listState: LazyListState,
    key: (T) -> Any,
    footer: (@Composable () -> Unit)?,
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
            state = listState,
            contentPadding = PaddingValues(horizontal = 0.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(entries, key = key) { entry ->
                card(entry)
            }
            if (footer != null) {
                item(key = "detail_recommendation_more") {
                    footer()
                }
            }
        }
    }
}

/**
 * The end of the rail, which is also the retry.
 *
 * It is a card the size of a poster rather than a floating button so the row
 * does not change height when it appears, and so a tap target that was already
 * under the reader's thumb while scrolling is the one that loads the next page.
 * The auto-load above fires on the same arrival; this is for a failure and for
 * a reader who scrolls back to it deliberately.
 */
@Composable
private fun RecommendationMoreCard(
    isLoading: Boolean,
    failed: Boolean,
    onLoadMore: () -> Unit
) {
    Surface(
        onClick = onLoadMore,
        enabled = !isLoading,
        shape = RoundedCornerShape(ExpressiveShapes.MediumCorner),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier
            .width(108.dp)
            .height(154.dp)
            .testTag("detail_recommendation_more")
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                ExpressiveLoadingIndicator(modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.height(if (isLoading) 8.dp else 2.dp))
            Text(
                text = when {
                    isLoading -> "Loading"
                    failed -> "Try again"
                    else -> "Load more"
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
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
private val RecommendationPosterShape = RoundedCornerShape(ExpressiveShapes.SmallCorner)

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
                // The recommendation row opens another title page, so the pressed
                // poster is the flight's origin like every grid card.
                .detailCoverPressOrigin(media.posterUrl, RecommendationPosterShape)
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
internal fun MediaNode.aniListRecommendations(): List<MediaNode> =
    aniListRecommendationNodes(recommendations?.nodes.orEmpty())
        .take(ANILIST_DETAIL_LIMIT)

/**
 * Applies the row's namespace and safety rules to one page of raw edges.
 *
 * Shared with the paged follow-up so page two cannot append a manga to an anime
 * row, the title itself back to the row, or an adult entry the first page would
 * have dropped. Sorting each page by rating is intentional: with
 * `sort: RATING_DESC` on both requests the pages already arrive in order, and a
 * local sort repairs a response whose order changed between requests.
 */
internal fun MediaNode.aniListRecommendationNodes(
    edges: List<MediaRecommendation>
): List<MediaNode> {
    val wantedType = if (isManga) "MANGA" else "ANIME"
    return edges
        .sortedByDescending { it.rating ?: 0 }
        .mapNotNull { it.mediaRecommendation }
        .filter { recommendation ->
            recommendation.id > 0 &&
                recommendation.id != id &&
                recommendation.type.equals(wantedType, ignoreCase = true) &&
                !recommendation.isAdult
        }
        .distinctBy { it.id }
}

private const val ANILIST_DETAIL_LIMIT = 12
