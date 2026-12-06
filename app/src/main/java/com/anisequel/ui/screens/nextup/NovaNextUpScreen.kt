package com.anisequel.ui.screens.nextup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.model.MediaNode
import com.anisequel.data.repository.AniListRepository
import com.anisequel.domain.discovery.DiscoveryCollection
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.detail.EntryEditor
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.nova.NovaBackdrop
import com.anisequel.ui.components.nova.NovaSectionHeading
import com.anisequel.ui.components.nova.NovaSurface
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.viewmodel.MediaDetailHost

/**
 * Next Up: a deck, a random picker and three collections over the signed-in
 * viewer's own Planning list.
 *
 * The page owns no discovery rules. It reads [NextUpUiState], which is derived
 * by the shared engine, and calls back into the one ViewModel. Anime and manga
 * therefore differ only in the adapter behind the state and the facts on a card:
 * there is no second deck, picker, filter sheet or persistence path.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaNextUpScreen(
    viewModel: NextUpViewModel,
    repository: AniListRepository?,
    detailHost: MediaDetailHost,
    entryEditor: EntryEditor?,
    canWrite: Boolean,
    onBack: () -> Unit,
    onOpenStudio: (Int, String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filterSheetState = rememberFullHeightSheetState()
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var detailMedia by remember { mutableStateOf<MediaNode?>(null) }

    val leaveSection = {
        viewModel.backToHome()
    }
    BackHandler(enabled = state.section != NextUpSection.HOME) { leaveSection() }

    NovaBackdrop(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                NextUpHeader(
                    title = if (state.section == NextUpSection.HOME) "Next Up" else state.section.title,
                    subtitle = if (state.section == NextUpSection.HOME) {
                        "${state.selectedType.label} Planning · powered by your own list"
                    } else {
                        state.selectedType.label
                    },
                    onBack = {
                        if (state.section == NextUpSection.HOME) onBack() else leaveSection()
                    },
                    backDescription = if (state.section == NextUpSection.HOME) {
                        "Back to Others"
                    } else {
                        "Back to Next Up"
                    },
                    trailing = {
                        NextUpFilterButton(
                            activeCount = state.activeFilterCount,
                            onClick = { showFilters = true }
                        )
                    }
                )
                NextUpTypeSwitcher(
                    selected = state.selectedType,
                    onSelect = viewModel::selectType
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("next_up_${state.section.name.lowercase()}")
                ) {
                    when (state.section) {
                        NextUpSection.HOME -> NextUpHome(
                            state = state,
                            onOpenDeck = viewModel::openDeck,
                            onOpenPicker = viewModel::openPicker,
                            onOpenCollections = viewModel::openCollections,
                            onOpenDetail = { detailMedia = it.node },
                            onRefresh = viewModel::refresh,
                            onOpenFilters = { showFilters = true }
                        )

                        NextUpSection.DECK -> NextUpDeck(
                            state = state,
                            onDecide = viewModel::decide,
                            onUndo = viewModel::undo,
                            onOpenFilters = { showFilters = true },
                            onOpenDetail = { detailMedia = it.node },
                            onOpenCollections = viewModel::openCollections,
                            onApplySuggestion = viewModel::applySuggestion,
                            onClearFilters = viewModel::clearFilters,
                            onRetry = viewModel::refresh
                        )

                        NextUpSection.PICKER -> NextUpPicker(
                            state = state,
                            onPick = viewModel::pick,
                            onRestart = viewModel::restartPicker,
                            onSetMode = viewModel::setPickMode,
                            onDecide = viewModel::decide,
                            onOpenDetail = { detailMedia = it.node },
                            onOpenFilters = { showFilters = true },
                            onClearFilters = viewModel::clearFilters,
                            onOpenCollections = viewModel::openCollections,
                            onApplySuggestion = viewModel::applySuggestion,
                            onRetry = viewModel::refresh
                        )

                        NextUpSection.COLLECTIONS -> NextUpCollections(
                            state = state,
                            onSelectCollection = viewModel::selectCollection,
                            onOpenDetail = { detailMedia = it.node },
                            onRestore = viewModel::restore,
                            onMove = viewModel::move,
                            onReorder = viewModel::reorderQueue,
                            onRequestReset = viewModel::requestResetNotInterested,
                            onConfirmReset = viewModel::confirmResetNotInterested,
                            onCancelReset = viewModel::cancelResetNotInterested,
                            onOpenDeck = viewModel::openDeck,
                            onOpenPicker = viewModel::openPicker
                        )
                    }
                }

                Spacer(
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .height(8.dp)
                )
            }

            state.notice?.let { notice ->
                NextUpNoticeBar(
                    notice = notice,
                    onUndo = viewModel::undo,
                    onDismiss = viewModel::dismissNotice,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        // Sit above the deck/picker action row. At the very
                        // bottom the bar covered the buttons the reader needs
                        // next, so a decision temporarily hid its own follow-up.
                        .padding(bottom = 88.dp)
                )
            }

            if (showFilters) {
                NextUpFilterSheet(
                    mediaType = state.selectedType,
                    pool = state.current.pool,
                    active = state.filters,
                    specs = state.specs,
                    sheetState = filterSheetState,
                    onApply = {
                        viewModel.applyFilters(it)
                        showFilters = false
                    },
                    onDismiss = { showFilters = false }
                )
            }
        }
    }

    NextUpMediaDetail(
        media = detailMedia,
        repository = repository,
        detailHost = detailHost,
        entryEditor = entryEditor,
        canWrite = canWrite,
        onDismiss = { detailMedia = null },
        onOpenMedia = { detailMedia = it },
        onOpenStudio = onOpenStudio
    )
}

@Composable
private fun NextUpHome(
    state: NextUpUiState,
    onOpenDeck: () -> Unit,
    onOpenPicker: () -> Unit,
    onOpenCollections: (DiscoveryCollection) -> Unit,
    onOpenDetail: (com.anisequel.domain.discovery.DiscoveryMedia) -> Unit,
    onRefresh: () -> Unit,
    onOpenFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    val current = state.current
    when {
        state.initializing -> Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            ExpressiveLoadingIndicator(
                modifier = Modifier.size(30.dp),
                color = MaterialTheme.colorScheme.primary
            )
        }

        !current.loaded && current.loading -> Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            ExpressiveLoadingIndicator(
                modifier = Modifier.size(30.dp),
                color = MaterialTheme.colorScheme.primary
            )
        }

        // A failed refresh keeps the loaded pool. Only a load with nothing on
        // screen gets the full error page; otherwise the deck below would vanish
        // and take the offline collections with it.
        current.error != null && !current.loaded -> Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            NextUpMessage(
                icon = AppVectorIcons.Warning,
                title = "Couldn't load your Planning list",
                body = if (hasLocalDecisions(current)) {
                    "${current.error}\n\nYour Saved, Queue and Not Interested " +
                        "decisions are still on this device."
                } else {
                    current.error
                },
                modifier = Modifier.fillMaxWidth(),
                actionLabel = "Try again",
                onAction = onRefresh
            )
            if (hasLocalDecisions(current)) {
                CollectionShortcuts(
                    state = state,
                    onOpenCollections = onOpenCollections,
                    title = "Your collections"
                )
            }
        }

        !current.loaded -> NextUpMessage(
            icon = AppVectorIcons.BookmarkAdd,
            title = "Nothing planned yet",
            body = "Add ${state.selectedType.label.lowercase()} to Planning on AniList. " +
                "Next Up only draws from that list; it never invents a recommendation.",
            modifier = modifier.fillMaxSize(),
            actionLabel = "Check again",
            onAction = onRefresh
        )

        else -> Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 64.dp)
        ) {
            current.error?.let { message ->
                NextUpRefreshFailure(message = message, onRetry = onRefresh)
            }
            HeroCard(
                state = state,
                onOpenDeck = onOpenDeck,
                onOpenPicker = onOpenPicker
            )

            val next = state.nextInQueue
            if (next != null) {
                Spacer(modifier = Modifier.height(12.dp))
                NextUpQueuePreview(
                    media = next,
                    onClick = { onOpenDetail(next) },
                    onOpenQueue = { onOpenCollections(DiscoveryCollection.QUEUE) }
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            CollectionShortcuts(
                state = state,
                onOpenCollections = onOpenCollections,
                title = "Collections"
            )

            Spacer(modifier = Modifier.height(18.dp))
            NovaSectionHeading(title = "Narrow the deck")
            Spacer(modifier = Modifier.height(8.dp))
            FiltersCard(
                activeCount = state.activeFilterCount,
                matching = state.matchingPool.size,
                planned = current.pool.size,
                onOpenFilters = onOpenFilters
            )

            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "Swipe decisions and collections are saved on this device, per " +
                    "AniList account, and never edit your Planning list. The shared info " +
                    "page still offers the usual AniList actions.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun HeroCard(
    state: NextUpUiState,
    onOpenDeck: () -> Unit,
    onOpenPicker: () -> Unit
) {
    val current = state.current
    val decided = state.decided.size
    NovaSurface(
        shape = RoundedCornerShape(30.dp),
        tonalElevation = true,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "NEXT UP",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Pick what's next.",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${current.pool.size} ${state.selectedType.label.lowercase()} planned · " +
                    "${state.eligible.size} still undecided",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatPill(value = current.pool.size.toString(), label = "Planned")
                StatPill(value = state.eligible.size.toString(), label = "In play")
                StatPill(value = decided.toString(), label = "Decided")
            }
            Spacer(modifier = Modifier.height(18.dp))
            ExpressivePrimaryButton(
                text = "Start the deck",
                onClick = onOpenDeck,
                modifier = Modifier.fillMaxWidth(),
                testTag = "next_up_start_deck"
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ExpressiveShapes.pill)
                    .clickable(onClick = onOpenPicker)
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = AppVectorIcons.AnimeSparkle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Surprise me instead",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun StatPill(value: String, label: String) {
    Column(
        modifier = Modifier
            .clip(ExpressiveShapes.pill)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun NextUpQueuePreview(
    media: com.anisequel.domain.discovery.DiscoveryMedia,
    onClick: () -> Unit,
    onOpenQueue: () -> Unit
) {
    NovaSurface(
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Open details", onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NextUpCover(
                media = media,
                modifier = Modifier.width(48.dp).height(66.dp),
                corner = 12.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "NEXT IN QUEUE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = media.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "View queue",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(ExpressiveShapes.pill)
                    .clickable(onClick = onOpenQueue)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
    }
}

private fun hasLocalDecisions(current: NextUpTypeUi): Boolean =
    current.document.saved.isNotEmpty() ||
        current.document.queue.isNotEmpty() ||
        current.document.notInterested.isNotEmpty()

/**
 * The three local collections.
 *
 * Kept outside the successful-load branch: an offline cold start used to replace
 * the whole page with an error panel, hiding decisions that were already on disk
 * and making the only way back to them a successful network read.
 */
@Composable
private fun CollectionShortcuts(
    state: NextUpUiState,
    onOpenCollections: (DiscoveryCollection) -> Unit,
    title: String,
    modifier: Modifier = Modifier
) {
    val document = state.current.document
    Column(modifier = modifier) {
        NovaSectionHeading(
            title = title,
            count = document.saved.size + document.queue.size + document.notInterested.size
        )
        Spacer(modifier = Modifier.height(8.dp))
        CollectionShortcut(
            icon = AppVectorIcons.BookmarkAdd,
            title = "Saved for later",
            subtitle = "Kept, not queued",
            count = document.saved.size,
            onClick = { onOpenCollections(DiscoveryCollection.SAVED) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        CollectionShortcut(
            icon = AppVectorIcons.List,
            title = "Next Queue",
            subtitle = "The order you'll start in",
            count = document.queue.size,
            onClick = { onOpenCollections(DiscoveryCollection.QUEUE) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        CollectionShortcut(
            icon = AppVectorIcons.Close,
            title = "Not Interested",
            subtitle = "Set aside, never deleted",
            count = document.notInterested.size,
            onClick = { onOpenCollections(DiscoveryCollection.NOT_INTERESTED) }
        )
    }
}

@Composable
private fun CollectionShortcut(
    icon: ImageVector,
    title: String,
    subtitle: String,
    count: Int,
    onClick: () -> Unit
) {
    NovaSurface(
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(
                imageVector = AppVectorIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun FiltersCard(
    activeCount: Int,
    matching: Int,
    planned: Int,
    onOpenFilters: () -> Unit
) {
    NovaSurface(
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenFilters)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (activeCount > 0) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppVectorIcons.Filter,
                    contentDescription = null,
                    tint = if (activeCount > 0) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (activeCount == 0) "No filters" else "$activeCount active filters",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (activeCount == 0) {
                        "All $planned planned titles are in play"
                    } else {
                        "$matching of $planned planned titles match"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = AppVectorIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private val NextUpSection.title: String
    get() = when (this) {
        NextUpSection.HOME -> "Next Up"
        NextUpSection.DECK -> "Discovery deck"
        NextUpSection.PICKER -> "Random picker"
        NextUpSection.COLLECTIONS -> "Collections"
    }
