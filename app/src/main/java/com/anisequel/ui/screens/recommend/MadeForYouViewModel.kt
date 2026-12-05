package com.anisequel.ui.screens.recommend

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.anisequel.data.repository.RecommendationPreferences
import com.anisequel.data.repository.RecommendationRepository
import com.anisequel.data.repository.RecommendationRepositoryAvailability
import com.anisequel.domain.recommend.RecommendationProfile
import com.anisequel.domain.recommend.RecommendationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Home's "Made for You" rail.
 *
 * It does not have its own Apply: it renders whatever profile the reader last
 * applied, so the rail and the recommendation screen cannot disagree about what
 * their taste is. That is also why it collects the preference flow and reloads on
 * every change: applying new preferences on the full screen updates Home without a
 * manual refresh, and without Home recomputing a ranking in composition.
 */
sealed interface MadeForYouUiState {
    /** No host was supplied (the demo dashboard), so the section is not drawn. */
    data object Hidden : MadeForYouUiState

    data object Loading : MadeForYouUiState

    data class Ready(
        val items: List<RecommendationResult>,
        /** The seed's title, or null for a taste-profile or library rail. */
        val targetTitle: String?,
        val total: Int,
        /** Where the rail came from, when that is more specific than "your taste". */
        val basis: String? = null
    ) : MadeForYouUiState

    /** The catalogue answered, but there is nothing to show yet. */
    data class Empty(val hasProfile: Boolean) : MadeForYouUiState

    /** AniList could not be reached, or the local profile could not be built. */
    data class Unavailable(val message: String, val configurationKey: String?) : MadeForYouUiState
}

class MadeForYouViewModel(
    private val repository: RecommendationRepository,
    private val preferences: RecommendationPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow<MadeForYouUiState>(MadeForYouUiState.Loading)
    val uiState: StateFlow<MadeForYouUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.profile.collectLatest { profile -> load(profile) }
        }
    }

    private suspend fun load(profile: RecommendationProfile) {
        val availability = repository.availability
        // The local implementation always answers Available; a demo or test
        // double may still use the old branch to say it serves nothing.
        if (availability is RecommendationRepositoryAvailability.NotConfigured) {
            _uiState.value = MadeForYouUiState.Unavailable(
                message = "This host has no recommendation source.",
                configurationKey = availability.configurationKey
            )
            return
        }
        if (!profile.hasTarget) {
            _uiState.value = MadeForYouUiState.Empty(hasProfile = false)
            return
        }

        // Keep the last rail on screen while a re-fetch runs: blanking to a
        // skeleton on every preference write made Home flicker after Apply.
        if (_uiState.value !is MadeForYouUiState.Ready) {
            _uiState.value = MadeForYouUiState.Loading
        }

        try {
            val page = repository.recommend(
                profile.toQuery(offset = 0).copy(
                    settings = profile.settings.copy(limit = TEASER_LIMIT)
                )
            )
            _uiState.value = if (page.items.isEmpty()) {
                MadeForYouUiState.Empty(hasProfile = true)
            } else {
                MadeForYouUiState.Ready(
                    items = page.items,
                    targetTitle = page.target.title,
                    total = page.total,
                    basis = page.target.basis
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            _uiState.value = MadeForYouUiState.Unavailable(
                message = errorText(error),
                configurationKey = null
            )
        }
    }

    companion object {
        /** Eight covers fills a rail on a phone without spending a full page. */
        const val TEASER_LIMIT = 8

        fun factory(
            repository: RecommendationRepository,
            preferences: RecommendationPreferences
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                MadeForYouViewModel(repository, preferences) as T
        }
    }
}
