package com.anisequel.ui.components.detail.info

import androidx.compose.runtime.staticCompositionLocalOf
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
