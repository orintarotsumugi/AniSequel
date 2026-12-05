package com.anisequel.ui.screens.recommend

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.anisequel.data.repository.RecommendationNotConfiguredException
import com.anisequel.data.repository.RecommendationPreferences
import com.anisequel.data.repository.RecommendationRepository
import com.anisequel.data.repository.RecommendationRepositoryAvailability
import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.RecommendationFilterCategory
import com.anisequel.domain.recommend.RecommendationFilters
import com.anisequel.domain.recommend.RecommendationMode
import com.anisequel.domain.recommend.RecommendationProfile
import com.anisequel.domain.recommend.RecommendationSettings
import com.anisequel.domain.recommend.RecommendationSort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

/**
 * Drives the recommendation destination.
 *
 * Everything expensive happens here or below it: the seed search is debounced and
 * cancellable, Apply cancels a previous Apply, and the ranking itself runs in the
 * repository (which calls the pure engine) — nothing is filtered or scored in a
 * composition.
 *
 * The screen is reachable two ways: bare (from Home's "Customize") and with a seed
 * id (from a title page's "Find Similar Anime"). A seed id wins over the stored
 * profile, because the reader just asked about *that* title; with no id, the
 * profile they last applied comes back.
 */
class RecommendationViewModel(
    private val repository: RecommendationRepository,
    private val preferences: RecommendationPreferences,
    private val initialSeedId: Int?,
    /** True when the destination was opened by "See all", which means "show me results". */
    private val autoApply: Boolean = false
) : ViewModel() {

    private val _uiState = MutableStateFlow(RecommendationUiState())
    val uiState: StateFlow<RecommendationUiState> = _uiState.asStateFlow()

    /**
     * The profile the visible results were built from.
     *
     * The screen's profile is a draft: editing a chip after Apply is allowed and
     * must not relabel the results. Paging used that draft, so a reader who changed
     * a genre and scrolled could append a page ranked against preferences the
     * visible rows were never ranked against.
     */
    private var appliedProfile: RecommendationProfile? = null
    private var searchJob: Job? = null
    private var applyJob: Job? = null
    private var loadMoreJob: Job? = null

    /**
     * Drops work that belongs to a profile the reader has just left.
     *
     * Cancellation is cooperative: a request that already returned can still be
     * queued to update state. [appliedProfile] is the generation check those
     * continuations read, so a mode or seed change can never have the previous
     * request paint its rows over the new form.
     */
    private fun cancelInFlight() {
        searchJob?.cancel()
        applyJob?.cancel()
        loadMoreJob?.cancel()
        appliedProfile = null
        // Clearing the seed marker is what makes a late seed response harmless:
        // the continuation checks it before painting, so a mode or seed change
        // cannot be overwritten by the title the reader just left.
        _uiState.update { it.copy(applying = false, loadingSeedId = null) }
    }

    init {
        viewModelScope.launch {
            val stored = preferences.load()
            _uiState.update { it.copy(profile = stored, restored = true) }
            loadOptions()

            val seedId = initialSeedId
            if (seedId != null && seedId > 0) {
                loadSeed(seedId)
            }
            // After the seed has landed, so "See all" from a title page applies the
            // profile the reader is looking at rather than the empty one from a
            // frame earlier. Customize passes false and stays on the form.
            if (autoApply) apply()
        }
    }

    // ---- filter vocabulary -------------------------------------------------------

    private suspend fun loadOptions() {
        when (val availability = repository.availability) {
            is RecommendationRepositoryAvailability.NotConfigured -> _uiState.update {
                it.copy(dataset = RecommendationDatasetState.NotConfigured(availability.configurationKey))
            }

            RecommendationRepositoryAvailability.Available -> {
                _uiState.update { it.copy(dataset = RecommendationDatasetState.Loading) }
                try {
                    val options = repository.filterOptions()
                    _uiState.update {
                        it.copy(dataset = RecommendationDatasetState.Ready, options = options)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    _uiState.update {
                        it.copy(dataset = RecommendationDatasetState.Failed(errorText(error)))
                    }
                }
            }
        }
    }

    fun retryDataset() {
        viewModelScope.launch { loadOptions() }
    }

    // ---- the seed ----------------------------------------------------------------

    /**
     * Fetches the seed's row from AniList.
     *
     * The recommendation engine and the seed now read one vocabulary: the same
     * GraphQL fields the title page shows. There is no second dataset whose
     * "Sci-Fi" might mean a different string.
     */
    private suspend fun loadSeed(animeId: Int) {
        cancelInFlight()
        _uiState.update { it.copy(loadingSeedId = animeId, notice = null) }
        try {
            val anime = repository.seed(animeId)
            if (_uiState.value.loadingSeedId != animeId) return
            val profile = _uiState.value.profile.copy(mode = RecommendationMode.SEED, seed = anime)
            _uiState.update {
                it.copy(
                    profile = profile,
                    loadingSeedId = null,
                    results = RecommendationResultsState.Initial,
                    searchQuery = "",
                    seedSearch = RecommendationSeedSearchState.Idle
                )
            }
            saveQuietly(profile)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (_uiState.value.loadingSeedId != animeId) return
            _uiState.update { it.copy(loadingSeedId = null, notice = errorText(error)) }
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(seedSearch = RecommendationSeedSearchState.Idle) }
            return
        }
        searchJob = viewModelScope.launch {
            // Typing a title is a burst of keystrokes; one request after the pause
            // is the difference between one call and a call per letter.
            delay(SEARCH_DEBOUNCE_MILLIS)
            _uiState.update { it.copy(seedSearch = RecommendationSeedSearchState.Searching) }
            try {
                val results = repository.searchSeeds(query)
                // The request can finish after another keystroke cancelled this
                // job but before its continuation ran. Only the query that is
                // still in the box may draw its answer.
                if (_uiState.value.searchQuery != query) return@launch
                _uiState.update {
                    it.copy(
                        seedSearch = if (results.isEmpty()) {
                            RecommendationSeedSearchState.Empty
                        } else {
                            RecommendationSeedSearchState.Results(results)
                        }
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (_uiState.value.searchQuery != query) return@launch
                _uiState.update {
                    it.copy(seedSearch = RecommendationSeedSearchState.Failed(errorText(error)))
                }
            }
        }
    }

    fun selectSeed(anime: DatasetAnime) {
        searchJob?.cancel()
        cancelInFlight()
        val profile = _uiState.value.profile.copy(mode = RecommendationMode.SEED, seed = anime)
        _uiState.update {
            it.copy(
                profile = profile,
                searchQuery = "",
                seedSearch = RecommendationSeedSearchState.Idle,
                results = RecommendationResultsState.Initial
            )
        }
        persist(profile)
    }

    fun clearSeed() {
        cancelInFlight()
        val profile = _uiState.value.profile.copy(seed = null, mode = RecommendationMode.TASTE)
        _uiState.update {
            it.copy(profile = profile, results = RecommendationResultsState.Initial)
        }
        persist(profile)
    }

    fun setMode(mode: RecommendationMode) {
        cancelInFlight()
        val profile = _uiState.value.profile.copy(mode = mode)
        _uiState.update { it.copy(profile = profile, results = RecommendationResultsState.Initial) }
        persist(profile)
    }

    // ---- genres and tags ---------------------------------------------------------

    fun toggleGenre(genre: String) = updateProfile { profile ->
        profile.copy(
            genres = profile.genres.toggle(genre),
            // A value cannot be both required and forbidden; choosing it here
            // takes it out of the exclude set rather than leaving a profile that
            // matches nothing.
            excludedGenres = profile.excludedGenres - genre
        )
    }

    fun toggleExcludedGenre(genre: String) = updateProfile { profile ->
        profile.copy(
            excludedGenres = profile.excludedGenres.toggle(genre),
            genres = profile.genres - genre
        )
    }

    fun toggleTag(tag: String) = updateProfile { profile ->
        profile.copy(tags = profile.tags.toggle(tag), excludedTags = profile.excludedTags - tag)
    }

    fun toggleExcludedTag(tag: String) = updateProfile { profile ->
        profile.copy(excludedTags = profile.excludedTags.toggle(tag), tags = profile.tags - tag)
    }

    fun clearGenres() = updateProfile { it.copy(genres = emptySet(), excludedGenres = emptySet()) }

    fun clearTags() = updateProfile { it.copy(tags = emptySet(), excludedTags = emptySet()) }

    // ---- narrowing categories ----------------------------------------------------

    fun toggleType(value: String) = updateFilters { it.copy(types = it.types.toggle(value)) }
    fun toggleSource(value: String) = updateFilters { it.copy(sources = it.sources.toggle(value)) }
    fun toggleSeason(value: String) = updateFilters { it.copy(seasons = it.seasons.toggle(value)) }
    fun toggleYear(value: Int) = updateFilters { it.copy(years = it.years.toggle(value)) }
    fun toggleStudio(value: String) = updateFilters { it.copy(studios = it.studios.toggle(value)) }
    fun toggleStatus(value: String) = updateFilters { it.copy(statuses = it.statuses.toggle(value)) }
    fun toggleCountry(value: String) = updateFilters { it.copy(countries = it.countries.toggle(value)) }
    fun toggleRating(value: String) = updateFilters { it.copy(ratings = it.ratings.toggle(value)) }
    fun toggleDataSource(value: String) = updateFilters { it.copy(dataSources = it.dataSources.toggle(value)) }

    fun setMinPopularity(minimum: Int?) = updateFilters { it.copy(minPopularity = minimum) }

    fun clearNarrowing() = updateFilters { RecommendationFilters() }

    /** Clears one narrowing category, not the whole profile. */
    fun clearCategory(category: RecommendationFilterCategory) =
        updateFilters { it.cleared(category) }

    // ---- settings ----------------------------------------------------------------

    fun setMinScore(minimum: Double) = updateSettings { it.copy(minScore = minimum) }
    fun setMinSimilarity(minimum: Double) = updateSettings { it.copy(minSimilarityPercentage = minimum) }
    fun setLimit(limit: Int) = updateSettings { it.copy(limit = limit) }
    fun setSort(sort: RecommendationSort) = updateSettings { it.copy(sort = sort) }
    fun toggleExcludeSequels() = updateSettings { it.copy(excludeSequels = !it.excludeSequels) }
    fun toggleExcludeLibrary() = updateSettings { it.copy(excludeLibrary = !it.excludeLibrary) }
    fun toggleDiversify() = updateSettings { it.copy(diversify = !it.diversify) }

    // ---- requests ----------------------------------------------------------------

    fun apply() {
        val state = _uiState.value
        if (state.applying) return

        if (state.dataset is RecommendationDatasetState.NotConfigured) {
            _uiState.update { it.copy(notice = notConfiguredNotice(state.dataset)) }
            return
        }
        val profile = state.profile
        if (!profile.hasTarget) {
            _uiState.update { it.copy(notice = missingTargetNotice(profile)) }
            return
        }

        appliedProfile = profile
        applyJob?.cancel()
        // A page already in flight belongs to the old ranking. Letting it land
        // after this one would append rows scored against the previous profile.
        loadMoreJob?.cancel()
        applyJob = viewModelScope.launch {
            _uiState.update {
                it.copy(applying = true, results = RecommendationResultsState.Loading, notice = null)
            }
            try {
                val page = repository.recommend(profile.toQuery(offset = 0))
                _uiState.update { state ->
                    // Same generation rule as paging. Cancellation is
                    // cooperative, so a response that arrives just after a mode
                    // change must not put its rows over the new form.
                    if (appliedProfile !== profile) return@update state
                    state.copy(
                        applying = false,
                        results = page.toResultsState(),
                        notice = null
                    )
                }
                if (appliedProfile === profile) saveQuietly(profile)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { state ->
                    if (appliedProfile !== profile) return@update state
                    state.copy(
                        applying = false,
                        results = RecommendationResultsState.Failed(errorText(error))
                    )
                }
            }
        }
    }

    fun loadMore() {
        val current = _uiState.value.results as? RecommendationResultsState.Success ?: return
        if (current.loadingMore || !current.canLoadMore) return
        // The applied profile is the generation token. If a new Apply or a mode
        // change replaced it while this page was in flight, the continuation must
        // not merge rows into the new ranking.
        val profile = appliedProfile ?: return
        // The repository already advanced this past the rows it returned. Adding
        // `items.size` again would skip that many ranked rows between pages.
        val nextOffset = current.offset

        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            _uiState.update {
                it.copy(results = current.copy(loadingMore = true))
            }
            try {
                val page = repository.recommend(profile.toQuery(offset = nextOffset))
                _uiState.update { state ->
                    if (appliedProfile !== profile) return@update state
                    val existing = state.results as? RecommendationResultsState.Success ?: return@update state
                    val merged = (existing.items + page.items).distinctBy { it.anime.id }
                    // An empty page can still report a non-zero total if the
                    // catalogue changed between requests. Advancing to that total
                    // stops "Load more" from asking for the same empty slice again.
                    val offset = if (page.items.isEmpty()) page.total else page.nextOffset
                    state.copy(
                        results = existing.copy(
                            items = merged,
                            total = page.total.coerceAtLeast(merged.size),
                            offset = offset,
                            loadingMore = false,
                            basis = page.target.basis ?: existing.basis,
                            fromLibrary = page.target.fromLibrary
                        )
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { state ->
                    if (appliedProfile !== profile) return@update state
                    val existing = state.results as? RecommendationResultsState.Success ?: return@update state
                    // The rows already on screen stay. The notice explains why the
                    // next page did not arrive instead of silently re-enabling a
                    // button that just failed.
                    state.copy(
                        results = existing.copy(loadingMore = false),
                        notice = errorText(error)
                    )
                }
            }
        }
    }

    fun retry() = apply()

    // ---- reset -------------------------------------------------------------------

    /** Every choice back to the shipped defaults, and the stored copy forgotten. */
    fun resetAll() {
        appliedProfile = null
        searchJob?.cancel()
        applyJob?.cancel()
        loadMoreJob?.cancel()
        _uiState.update {
            it.copy(
                profile = RecommendationProfile(),
                searchQuery = "",
                seedSearch = RecommendationSeedSearchState.Idle,
                results = RecommendationResultsState.Initial,
                applying = false,
                // A seed fetch runs inside init rather than a stored job, so
                // this marker is its cancellation guard. Leaving it set let a
                // late seed response replace the reset profile.
                loadingSeedId = null,
                notice = null
            )
        }
        viewModelScope.launch { clearQuietly() }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    // ---- plumbing ----------------------------------------------------------------

    private fun updateProfile(transform: (RecommendationProfile) -> RecommendationProfile) {
        _uiState.update { it.copy(profile = transform(it.profile)) }
    }

    private fun updateFilters(transform: (RecommendationFilters) -> RecommendationFilters) {
        _uiState.update { it.copy(profile = it.profile.copy(filters = transform(it.profile.filters))) }
    }

    private fun updateSettings(transform: (RecommendationSettings) -> RecommendationSettings) {
        _uiState.update {
            it.copy(profile = it.profile.copy(settings = transform(it.profile.settings).sanitized()))
        }
    }

    /**
     * Writes the draft beside a change that already applied a result.
     *
     * Picking a seed is not Preview — it decides what the next Apply measures —
     * so it is worth remembering even before the reader presses Apply.
     */
    private fun persist(profile: RecommendationProfile) {
        viewModelScope.launch { saveQuietly(profile) }
    }

    /**
     * A preferences write is not the recommendation. DataStore can fail on a
     * full or read-only disk, and letting that exception escape this scope would
     * crash the screen after a ranking that succeeded; catching it here keeps
     * the rows and leaves the next launch on the previous draft.
     */
    private suspend fun saveQuietly(profile: RecommendationProfile) {
        try {
            preferences.save(profile)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Nothing actionable: the results are already on screen.
        }
    }

    private suspend fun clearQuietly() {
        try {
            preferences.clear()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Same boundary as [saveQuietly].
        }
    }

    private fun missingTargetNotice(profile: RecommendationProfile): String =
        when (profile.mode) {
            RecommendationMode.SEED ->
                "Choose an anime to base the recommendations on, or switch to By my taste."

            RecommendationMode.LIBRARY ->
                "Sign in with AniList so your library can be read on this device."

            RecommendationMode.TASTE ->
                "Pick at least one genre or tag to describe your taste."
        }

    private fun notConfiguredNotice(dataset: RecommendationDatasetState): String =
        (dataset as? RecommendationDatasetState.NotConfigured)?.let {
            "Recommendations are unavailable in this build (${it.configurationKey})."
        } ?: "Recommendations are unavailable in this build."

    companion object {
        private const val SEARCH_DEBOUNCE_MILLIS = 320L

        fun factory(
            repository: RecommendationRepository,
            preferences: RecommendationPreferences,
            seedAnimeId: Int? = null,
            autoApply: Boolean = false
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                RecommendationViewModel(repository, preferences, seedAnimeId, autoApply) as T
        }
    }
}

/** The message a failed request earns. Never a stack trace, never a false success. */
internal fun errorText(error: Throwable): String = when (error) {
    is RecommendationNotConfiguredException ->
        error.message ?: "Recommendations are unavailable in this build."

    is HttpException -> when (error.code()) {
        404 -> "AniList has no record for that request."
        429 -> "AniList is rate-limiting requests. Try again in a minute."
        in 500..599 -> "AniList is having trouble right now. Try again shortly."
        else -> "AniList answered HTTP ${error.code()}."
    }

    is IOException ->
        "Could not reach AniList. Check your connection and try again."

    else -> error.message?.takeIf { it.isNotBlank() }
        ?: "The recommendation request failed."
}

private fun com.anisequel.domain.recommend.RecommendationPage.toResultsState(): RecommendationResultsState =
    if (items.isEmpty()) {
        RecommendationResultsState.Empty(
            "No titles in AniList's catalogue match these preferences. Try widening a filter or lowering the match floor."
        )
    } else {
        RecommendationResultsState.Success(
            items = items,
            total = total.coerceAtLeast(items.size),
            offset = nextOffset,
            basis = target.basis,
            fromLibrary = target.fromLibrary
        )
    }

private fun <T> Set<T>.toggle(value: T): Set<T> =
    if (contains(value)) this - value else this + value
