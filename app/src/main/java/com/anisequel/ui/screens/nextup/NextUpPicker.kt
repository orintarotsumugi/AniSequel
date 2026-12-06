package com.anisequel.ui.screens.nextup

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.domain.discovery.DiscoveryCollection
import com.anisequel.domain.discovery.DiscoveryMedia
import com.anisequel.domain.discovery.DiscoveryPickMode
import com.anisequel.domain.discovery.DiscoveryPickSource
import com.anisequel.domain.discovery.DiscoveryPickStatus
import com.anisequel.domain.discovery.FilterSuggestion
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
import com.anisequel.ui.components.expressive.ExpressiveSegmentedBar

/**
 * "Surprise me" and "Next in queue" share one card and one set of actions.
 *
 * The two modes are a promise about *where* the next title comes from, so the
 * chosen card carries its source. In queue mode the card is already in Next
 * Queue - that is what the mode means - so the actions stay available to move it,
 * and the card says where it currently lives rather than pretending it is undecided.
 */
@Composable
fun NextUpPicker(
    state: NextUpUiState,
    onPick: () -> Unit,
    onRestart: () -> Unit,
    onSetMode: (DiscoveryPickMode) -> Unit,
    onDecide: (DiscoveryMedia, DiscoveryCollection) -> Unit,
    onOpenDetail: (DiscoveryMedia) -> Unit,
    onOpenFilters: () -> Unit,
    onClearFilters: () -> Unit,
    onOpenCollections: (DiscoveryCollection) -> Unit,
    onApplySuggestion: (FilterSuggestion) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val current = state.current
    val pick = current.pick
    val decidedCollection = pick?.let { media -> state.collectionName(media.key) }

    Column(modifier = modifier.fillMaxSize()) {
        PickerModeHeader(state.pickMode)
        ExpressiveSegmentedBar(
            options = DiscoveryPickMode.entries.map { it.label },
            selectedIndex = DiscoveryPickMode.entries.indexOf(state.pickMode),
            onSelect = { index -> onSetMode(DiscoveryPickMode.entries[index]) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 8.dp)
        )
        if (state.filterSummary.isNotEmpty()) {
            ActiveFilterSummary(
                summaries = state.filterSummary,
                onOpenFilters = onOpenFilters
            )
        }
        if (current.loaded) {
            current.error?.let { message ->
                NextUpRefreshFailure(
                    message = message,
                    onRetry = onRetry,
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
            }
        }

        when {
            !current.loaded && current.loading -> NextUpLoading(
                title = "Finding your next ${state.selectedType.label.lowercase()}",
                body = "Reading every title in Planning. Nothing is skipped or invented.",
                modifier = Modifier.weight(1f)
            )
            current.error != null && !current.loaded -> NextUpMessage(
                icon = AppVectorIcons.Warning,
                title = "Couldn't load your Planning list",
                body = current.error,
                modifier = Modifier.weight(1f),
                actionLabel = "Try again",
                onAction = onRetry
            )

            !current.loaded -> NextUpLoading(
                title = "Finding your next ${state.selectedType.label.lowercase()}",
                body = "Reading every title in Planning. Nothing is skipped or invented.",
                modifier = Modifier.weight(1f)
            )
            current.pool.isEmpty() -> NextUpMessage(
                icon = AppVectorIcons.BookmarkAdd,
                title = "Nothing planned yet",
                body = "Add ${state.selectedType.label.lowercase()} to Planning on AniList " +
                    "and they will be eligible here.",
                modifier = Modifier.weight(1f),
                actionLabel = "Refresh",
                onAction = onRetry
            )

            state.matchingPool.isEmpty() && state.activeFilterCount > 0 ->
                NextUpNoMatches(
                    suggestions = current.suggestions,
                    summaries = state.filterSummary,
                    poolSize = current.pool.size,
                    onApplySuggestion = onApplySuggestion,
                    onOpenFilters = onOpenFilters,
                    onClearFilters = onClearFilters,
                    modifier = Modifier.weight(1f)
                )

            pick != null -> PickerResult(
                state = state,
                pick = pick,
                decidedCollection = decidedCollection,
                onDecide = onDecide,
                onOpenDetail = onOpenDetail,
                onPick = onPick,
                modifier = Modifier.weight(1f)
            )

            else -> PickerPrompt(
                state = state,
                onPick = onPick,
                onRestart = onRestart,
                onSetMode = onSetMode,
                onOpenFilters = onOpenFilters,
                onOpenCollections = onOpenCollections,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PickerModeHeader(mode: DiscoveryPickMode) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (mode == DiscoveryPickMode.NEXT_IN_QUEUE) {
                "Following your queue order"
            } else {
                "Uniformly random from Planning"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Text(
                text = if (mode == DiscoveryPickMode.NEXT_IN_QUEUE) {
                    "Queue mode"
                } else {
                    "Surprise mode"
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun PickerResult(
    state: NextUpUiState,
    pick: DiscoveryMedia,
    decidedCollection: DiscoveryCollection?,
    onDecide: (DiscoveryMedia, DiscoveryCollection) -> Unit,
    onOpenDetail: (DiscoveryMedia) -> Unit,
    onPick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (state.current.pickSource == DiscoveryPickSource.QUEUE) {
                    "From Next Queue"
                } else {
                    "Surprise pick"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            if (decidedCollection != null) {
                Text(
                    text = "· in ${decidedCollection.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        val entry = remember(pick.key) { Animatable(0f) }
        LaunchedEffect(pick.key) {
            entry.animateTo(1f, ExpressiveMotion.BouncySpatial)
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .graphicsLayer {
                    alpha = entry.value
                    scaleX = 0.94f + entry.value * 0.06f
                    scaleY = 0.94f + entry.value * 0.06f
                }
        ) {
            DiscoveryCard(
                media = pick,
                facts = state.adapter.facts(pick),
                onClick = { onOpenDetail(pick) },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("next_up_picker_card")
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (decidedCollection != null) {
            Text(
                text = "Already in ${decidedCollection.label}. Choosing another " +
                    "collection moves it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
            )
        }
        DeckActions(
            title = pick.title,
            enabled = true,
            onSave = { onDecide(pick, DiscoveryCollection.SAVED) },
            onQueue = { onDecide(pick, DiscoveryCollection.QUEUE) },
            onReject = { onDecide(pick, DiscoveryCollection.NOT_INTERESTED) }
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressivePrimaryButton(
                text = if (state.pickMode == DiscoveryPickMode.NEXT_IN_QUEUE) {
                    "Next in queue"
                } else {
                    "Pick another"
                },
                onClick = onPick,
                icon = AppVectorIcons.Refresh,
                modifier = Modifier.weight(1f),
                testTag = "next_up_pick_button"
            )
            Text(
                text = if (decidedCollection != null) "In a collection" else "Undecided",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun PickerPrompt(
    state: NextUpUiState,
    onPick: () -> Unit,
    onRestart: () -> Unit,
    onSetMode: (DiscoveryPickMode) -> Unit,
    onOpenFilters: () -> Unit,
    onOpenCollections: (DiscoveryCollection) -> Unit,
    modifier: Modifier = Modifier
) {
    val status = state.current.pickStatus
    val title = when (status) {
        DiscoveryPickStatus.EMPTY_QUEUE -> "Your Next Queue is empty"
        DiscoveryPickStatus.EXHAUSTED -> "You've picked everything"
        DiscoveryPickStatus.EMPTY -> "Nothing left to pick"
        else -> "Let Next Up choose"
    }
    val body = when (status) {
        DiscoveryPickStatus.EMPTY_QUEUE ->
            "Queue mode only draws from Next Queue, and it has no entries yet. " +
                "Switch to Surprise Me, or queue a title from the deck."

        DiscoveryPickStatus.EXHAUSTED ->
            "Every eligible title has already been picked this session, or your active " +
                "filters hide the rest. Start over or loosen a filter."

        DiscoveryPickStatus.EMPTY ->
            "Every title that passes your filters is already in Saved, Next Queue or " +
                "Not Interested."

        else -> "Surprise Me draws uniformly at random. Next in Queue follows the order " +
            "you set in Next Queue. Neither deals a title twice until the session is reset."
    }

    NextUpMessage(
        icon = when (status) {
            DiscoveryPickStatus.EMPTY_QUEUE -> AppVectorIcons.List
            DiscoveryPickStatus.EXHAUSTED -> AppVectorIcons.CheckCircle
            else -> AppVectorIcons.AnimeSparkle
        },
        title = title,
        body = body,
        modifier = modifier,
        actionLabel = when (status) {
            DiscoveryPickStatus.EMPTY_QUEUE -> "Switch to Surprise Me"
            DiscoveryPickStatus.EXHAUSTED -> "Start over"
            // "Pick for me" here used to re-run a pick that was guaranteed to
            // return EMPTY again. The filters are the narrowing that can be
            // undone; when there are none, the collections are where the titles
            // went and where they can be restored from.
            DiscoveryPickStatus.EMPTY -> if (state.activeFilterCount > 0) {
                "Edit filters"
            } else {
                "Open Saved"
            }

            else -> "Pick for me"
        },
        onAction = when (status) {
            DiscoveryPickStatus.EMPTY_QUEUE -> {
                {
                    onSetMode(DiscoveryPickMode.SURPRISE_ME)
                    onPick()
                }
            }

            DiscoveryPickStatus.EXHAUSTED -> onRestart
            DiscoveryPickStatus.EMPTY -> if (state.activeFilterCount > 0) {
                onOpenFilters
            } else {
                { onOpenCollections(DiscoveryCollection.SAVED) }
            }

            else -> onPick
        },
        secondaryLabel = when (status) {
            DiscoveryPickStatus.EMPTY_QUEUE -> "Open Next Queue"
            DiscoveryPickStatus.EXHAUSTED -> "Edit filters"
            DiscoveryPickStatus.EMPTY -> if (state.activeFilterCount > 0) {
                "Open Saved"
            } else {
                "Not Interested"
            }

            else -> null
        },
        onSecondary = when (status) {
            DiscoveryPickStatus.EMPTY_QUEUE -> {
                { onOpenCollections(DiscoveryCollection.QUEUE) }
            }

            DiscoveryPickStatus.EXHAUSTED -> onOpenFilters
            DiscoveryPickStatus.EMPTY -> if (state.activeFilterCount > 0) {
                { onOpenCollections(DiscoveryCollection.SAVED) }
            } else {
                { onOpenCollections(DiscoveryCollection.NOT_INTERESTED) }
            }

            else -> null
        }
    )
}
