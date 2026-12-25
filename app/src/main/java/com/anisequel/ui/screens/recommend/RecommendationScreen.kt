package com.anisequel.ui.screens.recommend

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.model.MediaCoverKey
import com.anisequel.data.repository.AniListRepository
import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.RecommendationMode
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.detail.EntryEditor
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.icons.Icons
import com.anisequel.ui.components.icons.automirrored.filled.ArrowBack
import com.anisequel.ui.navigation.mainBarClearance
import com.anisequel.ui.viewmodel.QuickAddStatus
import com.anisequel.ui.viewmodel.rememberPlanningAddHost
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * The recommendation destination: one page, top to bottom.
 *
 * Preferences, then Apply, then results — all inside one `LazyColumn`, so the
 * reader can change a filter and watch the list they already have until they press
 * Apply again. Results are a separate value from the draft (see
 * [RecommendationUiState]), which is what stops an un-applied chip from relabelling
 * numbers that were computed without it.
 *
 * The title sheet opened from a result is hosted *here*, following the same
 * pattern as a notification's media target: this page reached the title by id, and
 * the repository can fetch one by id. Nothing here writes to AniList directly —
 * "Add to Planning" is the app's existing planning host.
 */
@Composable
fun RecommendationScreen(
    viewModel: RecommendationViewModel,
    repository: AniListRepository?,
    entryEditor: EntryEditor?,
    onBack: () -> Unit,
    /**
     * Opens a studio's page from a previewed title's credits. Threaded to
     * [RecommendationMediaSheet], which used to leave the credit a dead tap.
     */
    onOpenStudio: (Int, String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val canWrite = entryEditor != null
    val planning = rememberPlanningAddHost(repository, canWrite = canWrite)
    val planningStatuses by planning.statuses.collectAsStateWithLifecycle()

    // Which result's title sheet is open, by AniList id. Saveable so a rotation
    // does not close the title the reader is on.
    var openMediaId by rememberSaveable { mutableStateOf<Int?>(null) }

    BackHandler(onBack = onBack)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("recommendation_screen")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = mainBarClearance() + 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header", contentType = "recommendation_header") {
                RecommendationHeader(
                    profileLabel = profileLabel(state),
                    onBack = onBack,
                    onReset = viewModel::resetAll
                )
            }

            state.notice?.let { notice ->
                item(key = "notice", contentType = "recommendation_state") {
                    RecommendationNotice(
                        message = notice,
                        onDismiss = viewModel::dismissNotice
                    )
                }
            }

            when (val dataset = state.dataset) {
                is RecommendationDatasetState.NotConfigured -> item(
                    key = "dataset_not_configured",
                    contentType = "recommendation_state"
                ) {
                    DatasetUnavailableCard(
                        title = "Recommendations are unavailable",
                        message = "This build has no recommendation repository wired in.",
                        configurationKey = dataset.configurationKey,
                        onRetry = null
                    )
                }

                is RecommendationDatasetState.Failed -> item(
                    key = "dataset_failed",
                    contentType = "recommendation_state"
                ) {
                    DatasetUnavailableCard(
                        title = "The filter list did not load",
                        message = dataset.message,
                        configurationKey = null,
                        onRetry = viewModel::retryDataset
                    )
                }

                is RecommendationDatasetState.Loading -> item(
                    key = "dataset_loading",
                    contentType = "recommendation_state"
                ) {
                    LoadingRow("Reading AniList's filters…")
                }

                is RecommendationDatasetState.Ready -> {
                    recommendationChoiceItems(
                        state = state,
                        options = state.options,
                        onModeSelected = viewModel::setMode,
                        onSearchQueryChange = viewModel::onSearchQueryChange,
                        onSelectSeed = viewModel::selectSeed,
                        onClearSeed = viewModel::clearSeed,
                        onToggleGenre = viewModel::toggleGenre,
                        onToggleExcludedGenre = viewModel::toggleExcludedGenre,
                        onClearGenres = viewModel::clearGenres,
                        onToggleTag = viewModel::toggleTag,
                        onToggleExcludedTag = viewModel::toggleExcludedTag,
                        onClearTags = viewModel::clearTags
                    )

                    recommendationNarrowingItems(
                        state = state,
                        options = state.options,
                        viewModel = viewModel
                    )

                    item(key = "apply", contentType = "recommendation_controls") {
                        ApplyBar(
                            applying = state.applying,
                            canApply = state.profile.hasTarget,
                            onApply = viewModel::apply
                        )
                    }

                    recommendationResultItems(
                        state = state,
                        planningStatuses = planningStatuses,
                        planningEnabled = canWrite && repository != null,
                        onOpenTitle = { id -> openMediaId = id },
                        onAddToPlanning = { anime ->
                            planning.onAddToPlanning(anime.toMediaNode())
                        },
                        onRetry = viewModel::retry,
                        onLoadMore = viewModel::loadMore
                    )
                }
            }
        }
    }

    // Both halves of the guard matter: without a repository there is nothing to
    // fetch the title with, and a sheet that could only ever show its own error
    // is worse than no sheet. The demo route passes null here.
    val mediaId = openMediaId
    if (mediaId != null && repository != null) {
        RecommendationMediaSheet(
            mediaId = mediaId,
            repository = repository,
            entryEditor = entryEditor,
            onOpenStudio = onOpenStudio,
            onDismiss = { openMediaId = null }
        )
    }
}

/**
 * The results half, split out for the same reason as the two panels: the page owns
 * its states, this owns what each one draws.
 */
private fun androidx.compose.foundation.lazy.LazyListScope.recommendationResultItems(
    state: RecommendationUiState,
    planningStatuses: Map<MediaCoverKey, QuickAddStatus>,
    planningEnabled: Boolean,
    onOpenTitle: (Int) -> Unit,
    onAddToPlanning: (DatasetAnime) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit
) {
    when (val results = state.results) {
        is RecommendationResultsState.Initial -> item(
            key = "results_initial",
            contentType = "recommendation_state"
        ) {
            RecommendationSectionCard(
                title = "Nothing applied yet",
                subtitle = "Pick preferences above, then press Apply to rank AniList's catalogue " +
                    "against them on this device."
            ) { }
        }

        is RecommendationResultsState.Loading -> item(
            key = "results_loading",
            contentType = "recommendation_state"
        ) {
            LoadingRow("Ranking candidates on this device…")
        }

        is RecommendationResultsState.Failed -> item(
            key = "results_failed",
            contentType = "recommendation_state"
        ) {
            RecommendationSectionCard(
                title = "That request failed",
                subtitle = results.message
            ) {
                TextButton(onClick = onRetry, modifier = Modifier.testTag("recommendation_retry")) {
                    Text("Try again")
                }
            }
        }

        is RecommendationResultsState.Empty -> item(
            key = "results_empty",
            contentType = "recommendation_state"
        ) {
            RecommendationSectionCard(
                title = "No matches",
                subtitle = results.message
            ) { }
        }

        is RecommendationResultsState.Success -> {
            item(key = "results_header", contentType = "recommendation_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            // `offset` is the next rank offset, so it is the
                            // number of rows already accumulated across pages.
                            // Summing the current page's item count printed 10
                            // after loading 20.
                            text = "Showing ${results.offset.coerceAtMost(results.total)} of ${results.total} matches",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = results.basis
                                ?: "Ranked on this device from AniList's catalogue",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            items(
                items = results.items,
                key = { result -> "recommendation_${result.anime.id}" },
                contentType = { "recommendation_result" }
            ) { result ->
                RecommendationResultCard(
                    result = result,
                    planningStatus = planningStatuses[result.anime.planningKey()] ?: QuickAddStatus(),
                    onOpen = { onOpenTitle(result.anime.id) },
                    // A signed-out session gets no button rather than one that can
                    // only report a failure: the planning host says it cannot write.
                    onAddToPlanning = if (planningEnabled) {
                        { onAddToPlanning(result.anime) }
                    } else {
                        null
                    },
                    // Placement fade for appended pages: without it a load-more
                    // popped a screenful of new rows in at full strength.
                    modifier = Modifier
                        .animateItem(
                            placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                            fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                            fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                        )
                        .padding(horizontal = 20.dp)
                )
            }

            if (results.canLoadMore) {
                item(key = "results_load_more", contentType = "recommendation_state") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        OutlinedButton(
                            onClick = onLoadMore,
                            enabled = !results.loadingMore,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("recommendation_load_more")
                        ) {
                            if (results.loadingMore) {
                                ExpressiveLoadingIndicator(modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Loading…")
                            } else {
                                Text("Load more")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendationHeader(
    profileLabel: String,
    onBack: () -> Unit,
    onReset: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back"
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Recommendations",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = profileLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(
            onClick = onReset,
            modifier = Modifier.testTag("recommendation_reset_all")
        ) {
            Text("Reset all")
        }
    }
}

private fun profileLabel(state: RecommendationUiState): String {
    // Once results are on screen the header describes what produced them, not
    // the draft. Editing a seed or a genre after Apply must not relabel rows that
    // were ranked against the previous profile.
    (state.results as? RecommendationResultsState.Success)?.basis?.let { return it }

    val profile = state.profile
    return when {
        profile.mode == RecommendationMode.SEED && profile.seed != null ->
            "Like ${profile.seed.displayTitle}"

        profile.mode == RecommendationMode.LIBRARY ->
            "From your AniList library"

        profile.genres.isNotEmpty() || profile.tags.isNotEmpty() ->
            "From your taste profile"

        else -> "Personalised picks from AniList's catalogue"
    }
}

@Composable
private fun ApplyBar(
    applying: Boolean,
    canApply: Boolean,
    onApply: () -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
        Button(
            onClick = onApply,
            // A second press while the first is in flight is a duplicate request
            // that would race its own answer, so the button is held.
            enabled = !applying,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("recommendation_apply")
        ) {
            if (applying) {
                ExpressiveLoadingIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text("Finding matches…")
            } else {
                Text("Apply & recommend")
            }
        }
        if (!canApply) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Choose an anime, or at least one genre or tag.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LoadingRow(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ExpressiveLoadingIndicator(modifier = Modifier.size(22.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RecommendationNotice(message: String, onDismiss: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = AppVectorIcons.Close,
                    contentDescription = "Dismiss",
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

@Composable
private fun DatasetUnavailableCard(
    title: String,
    message: String,
    configurationKey: String?,
    onRetry: (() -> Unit)?
) {
    RecommendationSectionCard(
        title = title,
        subtitle = message
    ) {
        if (configurationKey != null) {
            Surface(
                shape = RoundedCornerShape(ExpressiveShapes.MediumCorner),
                color = MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                Text(
                    text = configurationKey,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        if (onRetry != null) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = onRetry) { Text("Try again") }
        }
    }
}
