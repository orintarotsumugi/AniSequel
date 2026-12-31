package com.anisequel.ui.components.detail.info

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRecommendationPage
import com.anisequel.data.repository.AniListRepository

/**
 * Fetches one more page of a title's AniList recommendations.
 *
 * The Nova row lives deep inside the info page and is deliberately not passed a
 * repository: the page is a drawing of the facts it was given, and threading a
 * data client through eight sheet call sites would put a request in every
 * preview. A composition local is the same pattern the markdown cover loaders
 * use - one provider at the app root, null everywhere else - so the row can ask
 * for page two without every host knowing that paging exists.
 */
fun interface DetailRecommendationLoader {
    suspend fun load(
        mediaId: Int,
        mediaType: String?,
        page: Int
    ): Result<MediaRecommendationPage>
}

/** Null outside the signed-in app graph, where there is no repository to ask. */
val LocalDetailRecommendationLoader = staticCompositionLocalOf<DetailRecommendationLoader?> { null }

/**
 * Paging state for one title's recommendation row, keyed by namespace.
 *
 * It lives outside the row because the row is a `LazyColumn` item: scrolling it
 * out of the viewport disposes the composable, and the old `remember` paging
 * state and `extraPages` went with it. Every scroll back to the row started at
 * page one again. Keeping the object per namespace also means a detail refresh
 * that replaces `media.recommendations` does not throw away pages already
 * appended, while `ANIME_1` and `MANGA_1` still never share a row.
 */
internal class DetailRecommendationPagingState {
    var extraPages by mutableStateOf<List<MediaNode>>(emptyList())
        private set

    var nextPage by mutableIntStateOf(2)
        private set

    var hasNextPage by mutableStateOf(false)
        private set

    var seeded by mutableStateOf(false)
        private set

    var isLoadingMore by mutableStateOf(false)
        private set

    var loadFailed by mutableStateOf(false)
        private set

    /**
     * Records the first page's server flag once, when the detail first carries a
     * recommendations connection. Later refreshes of the same title must not wipe
     * a row that has already paged past it.
     */
    fun seed(hasNextPage: Boolean) {
        if (!seeded) {
            this.hasNextPage = hasNextPage
            seeded = true
            return
        }
        // A summary node's connection can arrive with hasNextPage=false and the
        // detail fill later replace it with a real second page. Until the row has
        // actually appended a page, the latest first-page flag is still the
        // authoritative one. Once pages exist, a refresh must not undo paging.
        if (extraPages.isEmpty() && !isLoadingMore) {
            this.hasNextPage = hasNextPage
            if (!hasNextPage) loadFailed = false
        }
    }

    /** Claims the single in-flight paging slot; false if one is already running or none remains. */
    fun beginLoad(): Boolean {
        if (isLoadingMore || !seeded || !hasNextPage) return false
        isLoadingMore = true
        loadFailed = false
        return true
    }

    fun append(nodes: List<MediaNode>, hasNextPage: Boolean) {
        extraPages = (extraPages + nodes).distinctBy { it.id }
        nextPage += 1
        this.hasNextPage = hasNextPage
    }

    fun fail() {
        loadFailed = true
    }

    /** Always called from `finally`, including cancellation, so a scope teardown cannot strand the row. */
    fun finishLoad() {
        isLoadingMore = false
    }
}

/**
 * Bounded session memory of recommendation paging states, keyed by namespace.
 *
 * Bounded for the same reason the detail store is: a long session must not keep
 * every row's appended pages forever. Thirty-two titles is far more than one
 * detail sheet can keep open, and the LRU order keeps the title the reader is
 * returning to.
 */
internal class DetailRecommendationPagingMemory(
    private val maxEntries: Int = MAX_ENTRIES
) {
    private val states = object : LinkedHashMap<String, DetailRecommendationPagingState>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, DetailRecommendationPagingState>?
        ): Boolean = size > maxEntries
    }

    fun stateFor(namespace: String): DetailRecommendationPagingState =
        states[namespace] ?: DetailRecommendationPagingState().also { states[namespace] = it }

    internal companion object {
        const val MAX_ENTRIES = 32
    }
}

/** Null in previews and offline hosts; the signed-in graph supplies one shared memory. */
internal val LocalDetailRecommendationPagingMemory =
    staticCompositionLocalOf<DetailRecommendationPagingMemory?> { null }

/** The one adapter from [AniListRepository] to the row's loader contract. */
internal fun detailRecommendationLoader(repository: AniListRepository): DetailRecommendationLoader =
    DetailRecommendationLoader { mediaId, mediaType, page ->
        repository.getMediaRecommendations(mediaId, mediaType, page, RECOMMENDATIONS_PER_PAGE)
    }

/**
 * Twelve, matching the first page the detail query already paid for.
 *
 * A larger follow-up would append a visibly different amount than the row was
 * designed around, and the connection's ceiling is 25 - not a number this row
 * should spend on a horizontal scroll.
 */
internal const val RECOMMENDATIONS_PER_PAGE = 12
