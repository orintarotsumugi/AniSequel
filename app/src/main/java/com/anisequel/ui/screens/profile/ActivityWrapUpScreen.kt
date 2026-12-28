package com.anisequel.ui.screens.profile

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.repository.OnboardingPreferences
import com.anisequel.domain.usecase.ActivityWrapUp
import com.anisequel.domain.usecase.WrapUpPeriodType
import com.anisequel.domain.usecase.WrapUpSelection
import com.anisequel.domain.usecase.archetype
import com.anisequel.domain.usecase.mediaBalance
import com.anisequel.domain.usecase.milestones
import com.anisequel.domain.usecase.unlockedMilestoneCount
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveEmptyOrb
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.icons.Icons
import com.anisequel.ui.components.icons.automirrored.filled.ArrowBack
import com.anisequel.ui.viewmodel.UserOverviewUiState
import com.anisequel.ui.viewmodel.UserOverviewViewModel
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The Wrap-Up page: a monthly, yearly and all-time recap of the activity
 * history the profile already loads.
 *
 * ## Why a separate route
 *
 * The Activity tab's contribution calendar answers "what did I do recently" and
 * is unchanged. A wrap-up is a different job - it turns the same per-day history
 * into totals, streaks, weekday rhythm and a comparison against the period
 * before, and gives the reader a clear place to celebrate a finished month. The
 * entry card under the calendar opens this page; the page itself explains which
 * slice of history it is showing and lets the reader pick another.
 *
 * ## Data
 *
 * [viewModel] is the same overview ViewModel the profile uses, built with
 * isOwnProfile = false so a stranger's profile opened here does not start the
 * expensive full-list download. The activity history and the lifetime
 * distributions are both in the profile answer itself. Both the anime and manga
 * lists are requested here; the manga half is skipped in the demo because the
 * demo fixture has no manga list and asking for one only reports an error.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityWrapUpScreen(
    viewModel: UserOverviewViewModel,
    titleHint: String? = null,
    onNavigateBack: () -> Unit,
    onSignInAgain: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isLoadingManga by viewModel.isLoadingManga.collectAsStateWithLifecycle()
    val mangaError by viewModel.mangaError.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val onboardingPreferences = remember(context.applicationContext) {
        OnboardingPreferences(context.applicationContext)
    }
    val tourCompleted: Boolean? by remember(onboardingPreferences) {
        onboardingPreferences.wrapUpTourCompleted.map<Boolean, Boolean?> { it }
    }.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()

    val success = state as? UserOverviewUiState.Success
    val title = wrapUpTitle(state, titleHint)

    val profileKey = success?.userId ?: 0
    val wrapUp = success?.activityWrapUp ?: ActivityWrapUp.Empty
    val default = wrapUp.defaultSelection

    // Keyed on the profile, never on defaultSelection. Keying on the default
    // reset every field whenever the anime list arrived and moved the default,
    // clobbering a period the reader had already picked while it loaded. The
    // effect below adopts a new default only until the first pick.
    val selectionState = rememberSaveable(profileKey, saver = WrapUpSelectionState.Saver) {
        WrapUpSelectionState(
            initialType = default.type,
            initialYear = default.year ?: -1,
            initialMonth = default.month ?: -1
        )
    }
    var exportOpen by rememberSaveable(profileKey) { mutableStateOf(false) }
    var tourOpen by rememberSaveable(profileKey) { mutableStateOf(false) }
    var tourAutoShown by rememberSaveable(profileKey) { mutableStateOf(false) }

    LaunchedEffect(default) {
        wrapUpDefaultAdoption(selectionState.hasUserSelection, default)?.let { next ->
            selectionState.adoptDefault(next)
        }
    }

    val selection = selectionState.selection
    val hasActivity = success?.activityWrapUp?.hasActivity == true
    LaunchedEffect(profileKey, tourCompleted, hasActivity) {
        if (!tourAutoShown && shouldAutoShowWrapUpTour(tourCompleted, hasActivity)) {
            tourAutoShown = true
            tourOpen = true
        }
    }

    fun closeTour() {
        tourOpen = false
        scope.launch {
            try {
                onboardingPreferences.setWrapUpTourCompleted(true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The tour is already closed; failing to save only means it can
                // offer itself again on the next open.
            }
        }
    }

    val showLibraryLoading = success != null && success.isLibraryLoading && !success.isDemoMode
    val showMangaLibraryLoading = success != null && isLoadingManga && !success.isDemoMode
    val canExport = success != null &&
        success.activityWrapUp.hasActivity &&
        !showLibraryLoading &&
        !showMangaLibraryLoading

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("activity_wrapup_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            WrapUpTopBar(
                title = title,
                showActions = success != null,
                canExport = canExport,
                onNavigateBack = onNavigateBack,
                onOpenTour = { tourOpen = true },
                onOpenExport = { exportOpen = true }
            )
        }
    ) { padding ->
        WrapUpStateContent(
            state = state,
            viewModel = viewModel,
            selection = selection,
            selectionState = selectionState,
            isLoadingManga = isLoadingManga,
            mangaError = mangaError,
            onSignInAgain = onSignInAgain,
            modifier = Modifier.padding(padding)
        )
    }

    WrapUpExportOverlay(
        visible = exportOpen,
        success = success,
        selection = selection,
        onDismiss = { exportOpen = false },
        onResult = { message ->
            Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
        }
    )

    WrapUpTourOverlay(
        visible = tourOpen,
        success = success,
        selection = selection,
        onDismiss = ::closeTour
    )
}

private fun wrapUpTitle(state: UserOverviewUiState, titleHint: String?): String =
    when (state) {
        is UserOverviewUiState.Success -> "${state.username} Wrap-Up"
        else -> titleHint?.takeIf { it.isNotBlank() }?.let { "$it Wrap-Up" } ?: "Wrap-Up"
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WrapUpTopBar(
    title: String,
    showActions: Boolean,
    canExport: Boolean,
    onNavigateBack: () -> Unit,
    onOpenTour: () -> Unit,
    onOpenExport: () -> Unit
) {
    TopAppBar(
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = {
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier
                    .testTag("wrapup_back_button")
                    .bouncyPress(pressedScale = 0.9f)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back"
                )
            }
        },
        actions = {
            if (showActions) {
                IconButton(
                    onClick = onOpenTour,
                    modifier = Modifier
                        .testTag("wrapup_tour_button")
                        .bouncyPress(pressedScale = 0.9f)
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Info,
                        contentDescription = "Wrap-Up tour"
                    )
                }
                IconButton(
                    onClick = onOpenExport,
                    enabled = canExport,
                    modifier = Modifier
                        .testTag("wrapup_export_button")
                        .bouncyPress(pressedScale = 0.9f)
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Export,
                        contentDescription = "Export image"
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
        )
    )
}

@Composable
private fun WrapUpStateContent(
    state: UserOverviewUiState,
    viewModel: UserOverviewViewModel,
    selection: WrapUpSelection,
    selectionState: WrapUpSelectionState,
    isLoadingManga: Boolean,
    mangaError: String?,
    onSignInAgain: () -> Unit,
    modifier: Modifier
) {
    when (state) {
        is UserOverviewUiState.Loading -> Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            ExpressiveLoadingIndicator()
        }

        is UserOverviewUiState.Error -> ProfileErrorView(
            message = state.message,
            kind = state.kind,
            canRetry = state.canRetry,
            isAuthError = state.isAuthError,
            onRetry = { viewModel.load() },
            onSignInAgain = onSignInAgain,
            modifier = modifier.fillMaxSize()
        )

        is UserOverviewUiState.Success -> {
            // The per-title cards need both lists, which a borrowed profile
            // does not download with the overview. Ask once the profile has
            // answered; the ViewModel guards repeats and already has the
            // anime list on the viewer's own profile and the demo. The demo
            // has no manga list to read, so asking for one is skipped.
            LaunchedEffect(state.userId, state.isDemoMode) {
                viewModel.loadAnimeLibrary()
                if (!state.isDemoMode) {
                    viewModel.loadMangaLibrary()
                }
            }
            WrapUpContent(
                wrapUp = state.activityWrapUp,
                selection = selection,
                isLibraryLoading = state.isLibraryLoading,
                libraryError = state.libraryError,
                isMangaLibraryLoading = isLoadingManga,
                mangaError = mangaError,
                isDemoMode = state.isDemoMode,
                onRetryLibrary = { viewModel.loadAnimeLibrary(forceRefresh = true) },
                onRetryManga = { viewModel.loadMangaLibrary(forceRefresh = true) },
                onSelectType = { type ->
                    nextWrapUpSelection(
                        type = type,
                        wrapUp = state.activityWrapUp,
                        default = state.activityWrapUp.defaultSelection,
                        lastMonthYear = selectionState.lastMonthYear,
                        lastMonth = selectionState.lastMonth,
                        lastYear = selectionState.lastYear
                    )?.let(selectionState::apply)
                },
                onSelectSelection = selectionState::apply,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun WrapUpExportOverlay(
    visible: Boolean,
    success: UserOverviewUiState.Success?,
    selection: WrapUpSelection,
    onDismiss: () -> Unit,
    onResult: (String) -> Unit
) {
    if (visible && success != null && success.activityWrapUp.hasActivity) {
        val shareCard = buildWrapUpShareCard(
            wrapUp = success.activityWrapUp,
            selection = selection,
            username = success.username,
            profileLink = success.siteUrl
        )
        WrapUpExportSheet(
            card = shareCard,
            baseName = wrapUpExportBaseName(shareCard),
            onDismiss = onDismiss,
            onResult = onResult
        )
    }
}

@Composable
private fun WrapUpTourOverlay(
    visible: Boolean,
    success: UserOverviewUiState.Success?,
    selection: WrapUpSelection,
    onDismiss: () -> Unit
) {
    if (visible && success != null) {
        WrapUpOnboardingDialog(
            wrapUp = success.activityWrapUp,
            selection = selection,
            username = success.username,
            onDismiss = onDismiss,
            onFinished = onDismiss
        )
    }
}

/**
 * Whether the Wrap-Up walk should open by itself.
 *
 * [tourCompleted] stays null until the stored flag has been read, so the tour
 * does not flash open before the preference says it was already seen.
 */
internal fun shouldAutoShowWrapUpTour(
    tourCompleted: Boolean?,
    hasActivity: Boolean
): Boolean = tourCompleted == false && hasActivity

@Composable
private fun WrapUpContent(
    wrapUp: ActivityWrapUp,
    selection: WrapUpSelection,
    isLibraryLoading: Boolean,
    libraryError: String?,
    isMangaLibraryLoading: Boolean,
    mangaError: String?,
    isDemoMode: Boolean,
    onRetryLibrary: () -> Unit,
    onRetryManga: () -> Unit,
    onSelectType: (WrapUpPeriodType) -> Unit,
    onSelectSelection: (WrapUpSelection) -> Unit,
    modifier: Modifier = Modifier
) {
    val showLibraryLoading = isLibraryLoading && !isDemoMode
    val libraryProblem = libraryError.takeIf { !isDemoMode }
    val showMangaLibraryLoading = isMangaLibraryLoading && !isDemoMode
    val mangaProblem = mangaError.takeIf { !isDemoMode }

    when {
        !wrapUp.hasActivity && (showLibraryLoading || showMangaLibraryLoading) -> {
            WrapUpLoading(modifier = modifier)
            return
        }

        !wrapUp.hasActivity && libraryProblem != null -> {
            WrapUpLibraryError(
                libraryError = libraryProblem,
                onRetryLibrary = onRetryLibrary,
                modifier = modifier
            )
            return
        }

        !wrapUp.hasActivity && mangaProblem != null -> {
            WrapUpLibraryError(
                libraryError = mangaProblem,
                onRetryLibrary = onRetryManga,
                modifier = modifier,
                isManga = true
            )
            return
        }

        !wrapUp.hasActivity -> {
            WrapUpEmpty(modifier = modifier)
            return
        }
    }

    WrapUpList(
        wrapUp = wrapUp,
        selection = selection,
        isLibraryLoading = isLibraryLoading,
        libraryError = libraryError,
        isMangaLibraryLoading = isMangaLibraryLoading,
        mangaError = mangaError,
        isDemoMode = isDemoMode,
        onRetryLibrary = onRetryLibrary,
        onRetryManga = onRetryManga,
        onSelectType = onSelectType,
        onSelectSelection = onSelectSelection,
        modifier = modifier
    )
}

/** The default to adopt while the reader has not picked a period yet. */
internal fun wrapUpDefaultAdoption(
    hasUserSelection: Boolean,
    default: WrapUpSelection
): WrapUpSelection? = if (hasUserSelection) null else default

private fun nextWrapUpSelection(
    type: WrapUpPeriodType,
    wrapUp: ActivityWrapUp,
    default: WrapUpSelection,
    lastMonthYear: Int,
    lastMonth: Int,
    lastYear: Int
): WrapUpSelection? = when (type) {
    WrapUpPeriodType.MONTH -> {
        val remembered = wrapUp.months.firstOrNull {
            it.year == lastMonthYear && it.month == lastMonth
        }
        remembered?.selection
            ?: wrapUp.months.firstOrNull { it.selection == default }?.selection
            ?: wrapUp.months.firstOrNull()?.selection
    }

    WrapUpPeriodType.YEAR -> {
        wrapUp.years.firstOrNull { it == lastYear }
            ?.let { WrapUpSelection.year(it) }
            ?: wrapUp.years.firstOrNull()?.let { WrapUpSelection.year(it) }
    }

    WrapUpPeriodType.ALL_TIME -> WrapUpSelection.allTime
}

@Composable
private fun WrapUpList(
    wrapUp: ActivityWrapUp,
    selection: WrapUpSelection,
    isLibraryLoading: Boolean,
    libraryError: String?,
    isMangaLibraryLoading: Boolean,
    mangaError: String?,
    isDemoMode: Boolean,
    onRetryLibrary: () -> Unit,
    onRetryManga: () -> Unit,
    onSelectType: (WrapUpPeriodType) -> Unit,
    onSelectSelection: (WrapUpSelection) -> Unit,
    modifier: Modifier = Modifier
) {
    val showLibraryLoading = isLibraryLoading && !isDemoMode
    val libraryProblem = libraryError.takeIf { !isDemoMode }
    val showMangaLibraryLoading = isMangaLibraryLoading && !isDemoMode
    val mangaProblem = mangaError.takeIf { !isDemoMode }
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("activity_wrapup_list"),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "wrapup_period_picker") {
            WrapUpPeriodPickerHost(
                wrapUp = wrapUp,
                selection = selection,
                onSelectType = onSelectType,
                onSelectSelection = onSelectSelection
            )
        }

        if (showLibraryLoading || libraryProblem != null) {
            item(key = "wrapup_library_note") {
                WrapUpLibraryStatusNote(
                    busy = libraryProblem == null,
                    message = wrapUpLibraryNoteMessage(libraryProblem),
                    onRetry = onRetryLibrary
                )
            }
        }

        if (showMangaLibraryLoading || mangaProblem != null) {
            item(key = "wrapup_manga_library_note") {
                WrapUpLibraryStatusNote(
                    busy = mangaProblem == null,
                    message = wrapUpMangaLibraryNoteMessage(mangaProblem),
                    onRetry = onRetryManga
                )
            }
        }

        wrapUpSection(
            key = "wrapup_section_period",
            title = "Period recap",
            subtitle = "Totals, active days, weekday rhythm and timeline for the period you picked."
        )

        item(key = "wrapup_recap") {
            // Key on the selection, not the recap object: when the anime
            // list arrives the recap changes without the reader changing
            // period, and re-running the crossfade blanked the whole block
            // mid-scroll. Period changes still animate.
            AnimatedContent(
                targetState = selection,
                transitionSpec = {
                    fadeIn(animationSpec = ExpressiveMotion.FastEffects) togetherWith
                        fadeOut(animationSpec = ExpressiveMotion.FastEffects) using null
                },
                label = "wrapup_recap"
            ) { shownSelection ->
                val current = wrapUp.recap(shownSelection)
                Column(
                    modifier = Modifier
                        .widthIn(max = ProfileMaxContentWidth)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    WrapUpHeroCard(recap = current)
                    WrapUpFactsGrid(facts = current.facts)
                    WrapUpCompletedCard(recap = current)
                    WrapUpMangaCompletedCard(recap = current)
                    WrapUpWeekdayCard(recap = current)
                    WrapUpTimelineCard(recap = current)
                }
            }
        }

        wrapUpSection(
            key = "wrapup_section_story",
            title = "Profile story & highlights",
            subtitle = "Your persona, milestones, media balance, favourites and title lists " +
                "built from your real list data."
        )

        item(key = "wrapup_archetype") {
            WrapUpArchetypeCard(archetype = wrapUp.archetype)
        }

        wrapUpInsightItems(wrapUp)
        wrapUpLibraryItems(wrapUp)
        wrapUpProviderItems(wrapUp)
        wrapUpSection(
            key = "wrapup_section_totals",
            title = "Scores & lifetime totals",
            subtitle = "Rating patterns, watch-time tier and all-time totals from your AniList profile."
        )
        wrapUpClosingItems(wrapUp)
    }
}

private fun LazyListScope.wrapUpInsightItems(wrapUp: ActivityWrapUp) {
    if (wrapUp.library.bestCompletionMonth != null) {
        item(key = "wrapup_best_month") {
            WrapUpBestMonthCard(library = wrapUp.library)
        }
    }

    if (wrapUp.milestones.isNotEmpty()) {
        item(key = "wrapup_milestones") {
            WrapUpMilestonesCard(
                milestones = wrapUp.milestones,
                unlockedCount = wrapUp.unlockedMilestoneCount
            )
        }
    }

    if (wrapUp.mediaBalance.hasData) {
        item(key = "wrapup_balance") {
            WrapUpMediaBalanceCard(balance = wrapUp.mediaBalance)
        }
    }

    if (wrapUp.lifetime.topStudio != null ||
        wrapUp.lifetime.topVoiceActor != null ||
        wrapUp.lifetime.topStartYear != null
    ) {
        item(key = "wrapup_studio_spotlight") {
            WrapUpStudioSpotlightCard(lifetime = wrapUp.lifetime)
        }
    }
}

private fun LazyListScope.wrapUpLibraryItems(wrapUp: ActivityWrapUp) {
    if (wrapUp.library.mostWatched.isNotEmpty()) {
        item(key = "wrapup_most_watched") {
            WrapUpMostWatchedCard(library = wrapUp.library)
        }
    }

    if (wrapUp.mangaLibrary.mostWatched.isNotEmpty()) {
        item(key = "wrapup_most_read_manga") {
            WrapUpMostReadMangaCard(library = wrapUp.mangaLibrary)
        }
    }

    if (wrapUp.lifetime.topGenres.isNotEmpty()) {
        item(key = "wrapup_genres") {
            WrapUpGenresCard(lifetime = wrapUp.lifetime)
        }
    }

    if (wrapUp.library.topFormats.isNotEmpty()) {
        item(key = "wrapup_formats") {
            WrapUpFormatsCard(library = wrapUp.library)
        }
    }

    if (wrapUp.mangaLibrary.topFormats.isNotEmpty()) {
        item(key = "wrapup_manga_formats") {
            WrapUpFormatsCard(
                library = wrapUp.mangaLibrary,
                title = "Top manga formats",
                accentSlot = 2
            )
        }
    }

    if (wrapUp.lifetime.listStatuses.isNotEmpty()) {
        item(key = "wrapup_statuses") {
            WrapUpStatusCard(lifetime = wrapUp.lifetime)
        }
    }
}

private fun LazyListScope.wrapUpClosingItems(wrapUp: ActivityWrapUp) {
    if (wrapUp.library.averageScore != null || wrapUp.library.topRated.isNotEmpty()) {
        item(key = "wrapup_scores") {
            WrapUpScoreCard(library = wrapUp.library)
        }
    }

    if (wrapUp.mangaLibrary.averageScore != null || wrapUp.mangaLibrary.topRated.isNotEmpty()) {
        item(key = "wrapup_manga_scores") {
            WrapUpScoreCard(
                library = wrapUp.mangaLibrary,
                title = "Manga score snapshot",
                averageLabel = "average manga score",
                accentSlot = 5
            )
        }
    }

    if (wrapUp.library.scoreBands.isNotEmpty()) {
        item(key = "wrapup_score_bands") {
            WrapUpScoreDistributionCard(library = wrapUp.library)
        }
    }

    if (wrapUp.mangaLibrary.scoreBands.isNotEmpty()) {
        item(key = "wrapup_manga_score_bands") {
            WrapUpScoreDistributionCard(
                library = wrapUp.mangaLibrary,
                title = "Manga score distribution",
                accentSlot = 5
            )
        }
    }

    item(key = "wrapup_otaku") {
        WrapUpOtakuLevelCard(
            lifetime = wrapUp.lifetime,
            level = wrapUp.otakuLevel
        )
    }

    item(key = "wrapup_lifetime") {
        WrapUpLifetimeCard(lifetime = wrapUp.lifetime)
    }
}

/**
 * A filesystem-safe base name: period titles can contain spaces and punctuation.
 *
 * Lowercasing with Locale.ROOT (not the device locale) keeps "All Time" stable
 * on Turkish devices, where lowercase() produces a dotless i that the exporter's
 * ASCII filter strips into "all-t-me".
 */
internal fun wrapUpExportBaseName(card: WrapUpShareCard): String {
    val slug = card.periodTitle.lowercase(Locale.ROOT)
        .map { character -> if (character.isLetterOrDigit()) character else '-' }
        .joinToString("")
        .split('-')
        .filter { it.isNotEmpty() }
        .joinToString("-")
    return "anisequel-wrapup-" + slug.ifEmpty { "summary" }
}

private fun wrapUpLibraryNoteMessage(libraryError: String?): String {
    if (libraryError == null) {
        return "Loading this anime list - most watched, scores and completed titles are on their way."
    }
    val reason = libraryError.trim().trimEnd('.')
    return if (reason.isNotEmpty()) {
        "Couldn't load this anime list - $reason. History and lifetime highlights are still complete."
    } else {
        "Couldn't load this anime list. History and lifetime highlights are still complete."
    }
}

private fun wrapUpMangaLibraryNoteMessage(mangaError: String?): String {
    if (mangaError == null) {
        return "Loading this manga list - most read, chapters and completed manga are on their way."
    }
    val reason = mangaError.trim().trimEnd('.')
    return if (reason.isNotEmpty()) {
        "Couldn't load this manga list - $reason. Anime highlights are still complete."
    } else {
        "Couldn't load this manga list. Anime highlights are still complete."
    }
}

@Composable
private fun WrapUpLoading(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        ExpressiveLoadingIndicator()
    }
}

@Composable
private fun WrapUpLibraryError(
    libraryError: String,
    onRetryLibrary: () -> Unit,
    modifier: Modifier = Modifier,
    isManga: Boolean = false
) {
    val reason = libraryError.trim().trimEnd('.')
    val heading = if (isManga) "Couldn't load this manga list" else "Couldn't load this anime list"
    val needs = if (isManga) {
        "Wrap-Up needs the manga list for completed manga, scores and most read."
    } else {
        "Wrap-Up needs the list for completed titles, scores and most watched."
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ExpressiveEmptyOrb(icon = AppVectorIcons.Warning)
        Text(
            text = heading,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 16.dp),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = if (reason.isNotEmpty()) "$reason. $needs" else needs,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 6.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(
            onClick = onRetryLibrary,
            modifier = Modifier.padding(top = 8.dp)
        ) {
            Text(
                text = "Retry",
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun WrapUpEmpty(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ExpressiveEmptyOrb(icon = AppVectorIcons.Calendar)
        Text(
            text = "No activity to wrap up yet",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 16.dp),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Update a listing or finish an episode or chapter, and your anime " +
                "and manga recaps for the month, year and all time will appear here.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 6.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
