package com.anisequel.ui.screens.recommend

import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.RecommendationFilterOptions
import com.anisequel.domain.recommend.RecommendationProfile
import com.anisequel.domain.recommend.RecommendationResult

/**
 * Whether the screen has a dataset to ask.
 *
 * Separate from the results so the page can tell "this build has no dataset
 * service" (a configuration fact, with the key to set in the message) from "the
 * request failed" (retryable) and from "nothing matched" (change a filter). The
 * three used to be one error string in most apps, which is why they read the
 * same to a user who can only act on one of them.
 */
sealed interface RecommendationDatasetState {
    data object Loading : RecommendationDatasetState
    data object Ready : RecommendationDatasetState
    data class NotConfigured(val configurationKey: String) : RecommendationDatasetState
    data class Failed(val message: String) : RecommendationDatasetState
}

/** The seed type-ahead's own state, so its spinner cannot be mistaken for Apply's. */
sealed interface RecommendationSeedSearchState {
    data object Idle : RecommendationSeedSearchState
    data object Searching : RecommendationSeedSearchState
    data class Results(val items: List<DatasetAnime>) : RecommendationSeedSearchState
    data object Empty : RecommendationSeedSearchState
    data class Failed(val message: String) : RecommendationSeedSearchState
}

sealed interface RecommendationResultsState {
    data object Initial : RecommendationResultsState
    data object Loading : RecommendationResultsState

    data class Success(
        val items: List<RecommendationResult>,
        val total: Int,
        /** The server-side offset of [items], so the next page asks for the right slice. */
        val offset: Int,
        val loadingMore: Boolean = false,
        val datasetVersion: String? = null
    ) : RecommendationResultsState {
        val canLoadMore: Boolean get() = offset + items.size < total
    }

    data class Empty(val message: String) : RecommendationResultsState
    data class Failed(val message: String) : RecommendationResultsState
}

/**
 * The recommendation screen's whole state.
 *
 * The draft the reader is editing is [profile]; the applied results are
 * [results]. They are deliberately separate values so editing a chip cannot
 * relabel results that were computed from the previous profile.
 */
data class RecommendationUiState(
    val dataset: RecommendationDatasetState = RecommendationDatasetState.Loading,
    val options: RecommendationFilterOptions = RecommendationFilterOptions.Empty,
    val profile: RecommendationProfile = RecommendationProfile(),
    /** False until the stored profile has been read, so the page does not flash defaults. */
    val restored: Boolean = false,
    val searchQuery: String = "",
    val seedSearch: RecommendationSeedSearchState = RecommendationSeedSearchState.Idle,
    /** Non-null while the seed handed over by a title page is being fetched. */
    val loadingSeedId: Int? = null,
    val applying: Boolean = false,
    val results: RecommendationResultsState = RecommendationResultsState.Initial,
    /** A one-shot sentence for a rule the reader broke (no target, not configured). */
    val notice: String? = null
)
