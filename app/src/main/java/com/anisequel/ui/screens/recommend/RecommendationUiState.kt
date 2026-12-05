package com.anisequel.ui.screens.recommend

import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.RecommendationFilterOptions
import com.anisequel.domain.recommend.RecommendationProfile
import com.anisequel.domain.recommend.RecommendationResult

/**
 * Whether the screen's filter vocabulary is ready.
 *
 * It is local now, so there is no "service not configured" state in a normal
 * build; the branch remains for a demo or test double that genuinely serves
 * nothing. The distinction still matters: "the vocabulary failed to load" is
 * retryable, while "nothing matched" is a filter change.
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
        /** The next local rank offset, one past the rows [items] came from. */
        val offset: Int,
        val loadingMore: Boolean = false,
        /** A truthful line describing the target, when the target has one. */
        val basis: String? = null,
        /** True when the visible rows were ranked from the viewer's library. */
        val fromLibrary: Boolean = false
    ) : RecommendationResultsState {
        val canLoadMore: Boolean get() = items.isNotEmpty() && offset < total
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
