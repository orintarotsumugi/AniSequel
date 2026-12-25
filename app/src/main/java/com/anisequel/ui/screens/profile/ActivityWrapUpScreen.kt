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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
 * distributions are both in the profile answer itself.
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
    val title = when (val current = state) {
        is UserOverviewUiState.Success -> "${current.username} Wrap-Up"
        else -> titleHint?.takeIf { it.isNotBlank() }?.let { "$it Wrap-Up" } ?: "Wrap-Up"
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("activity_wrapup_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        when (val current = state) {
            is UserOverviewUiState.Loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                ExpressiveLoadingIndicator()
            }

            is UserOverviewUiState.Error -> ProfileErrorView(
                message = current.message,
                kind = current.kind,
                canRetry = current.canRetry,
                isAuthError = current.isAuthError,
                onRetry = { viewModel.load() },
                onSignInAgain = onSignInAgain,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            )

            is UserOverviewUiState.Success -> {
                // The per-title cards need the anime list, which a borrowed
                // profile does not download with the overview. Ask once the
                // profile has answered; the ViewModel guards repeats and already
                // has the list on the viewer's own profile and the demo.
                LaunchedEffect(current.userId) {
                    viewModel.loadAnimeLibrary()
                }
                WrapUpContent(
                    profileKey = current.userId,
                    wrapUp = current.activityWrapUp,
                    username = current.username,
                    isLibraryLoading = current.isLibraryLoading,
                    libraryError = current.libraryError,
                    isDemoMode = current.isDemoMode,
                    onRetryLibrary = { viewModel.loadAnimeLibrary(forceRefresh = true) },
                    modifier = Modifier.padding(padding)
                )
            }
        }
    }
}

@Composable
private fun WrapUpContent(
    profileKey: Int,
    wrapUp: ActivityWrapUp,
    username: String?,
    isLibraryLoading: Boolean,
    libraryError: String?,
    isDemoMode: Boolean,
    onRetryLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val default = wrapUp.defaultSelection
    // Keyed on the profile, never on defaultSelection. Keying on the default
    // reset every field whenever the anime list arrived and moved the default,
    // clobbering a period the reader had already picked while it loaded. A
    // LaunchedEffect below adopts a new default only until the first pick.
    var selectedType by rememberSaveable(profileKey) { mutableStateOf(default.type) }
    var selectedYear by rememberSaveable(profileKey) { mutableIntStateOf(default.year ?: -1) }
    var selectedMonth by rememberSaveable(profileKey) { mutableIntStateOf(default.month ?: -1) }
    // The last month and year the reader actually looked at. Without these,
    // switching Month -> Year -> Month dropped the month on the way through
    // Year and snapped back to the default month.
    var lastMonthYear by rememberSaveable(profileKey) { mutableIntStateOf(default.year ?: -1) }
    var lastMonth by rememberSaveable(profileKey) { mutableIntStateOf(default.month ?: -1) }
    var lastYear by rememberSaveable(profileKey) { mutableIntStateOf(default.year ?: -1) }
    var hasUserSelection by rememberSaveable(profileKey) { mutableStateOf(false) }

    fun adoptDefaultSelection(next: WrapUpSelection) {
        selectedType = next.type
        selectedYear = next.year ?: -1
        selectedMonth = next.month ?: -1
        if (next.year != null) {
            if (next.type == WrapUpPeriodType.MONTH) lastMonthYear = next.year
            // The default is the fallback for Year mode too, so keep last year
            // in step with it while the reader has not chosen otherwise.
            lastYear = next.year
        }
        if (next.type == WrapUpPeriodType.MONTH && next.month != null) {
            lastMonth = next.month
        }
    }

    LaunchedEffect(default) {
        wrapUpDefaultAdoption(hasUserSelection, default)?.let { next ->
            adoptDefaultSelection(next)
        }
    }

    fun applySelection(next: WrapUpSelection) {
        hasUserSelection = true
        selectedType = next.type
        selectedYear = next.year ?: -1
        selectedMonth = next.month ?: -1
        if (next.type == WrapUpPeriodType.MONTH) {
            if (next.year != null) lastMonthYear = next.year
            if (next.month != null) lastMonth = next.month
        }
        // Only a Year selection is what "last year" means. Recording a month's
        // year here clobbered a Year the reader had just looked at (Year 2024 ->
        // Month Nov 2026 -> Year snapped forward to 2026).
        if (next.type == WrapUpPeriodType.YEAR && next.year != null) {
            lastYear = next.year
        }
    }

    when {
        !wrapUp.hasActivity && isLibraryLoading && !isDemoMode -> {
            WrapUpLoading(modifier = modifier)
            return
        }

        !wrapUp.hasActivity && libraryError != null && !isDemoMode -> {
            WrapUpLibraryError(
                libraryError = libraryError,
                onRetryLibrary = onRetryLibrary,
                modifier = modifier
            )
            return
        }

        !wrapUp.hasActivity -> {
            WrapUpEmpty(modifier = modifier)
            return
        }
    }

    val selection = WrapUpSelection(
        type = selectedType,
        year = selectedYear.takeIf { it > 0 },
        month = selectedMonth.takeIf { it > 0 }
    )
    WrapUpList(
        wrapUp = wrapUp,
        username = username,
        selection = selection,
        isLibraryLoading = isLibraryLoading,
        libraryError = libraryError,
        isDemoMode = isDemoMode,
        onRetryLibrary = onRetryLibrary,
        onSelectType = { type ->
            nextWrapUpSelection(type, wrapUp, default, lastMonthYear, lastMonth, lastYear)
                ?.let(::applySelection)
        },
        onSelectSelection = ::applySelection,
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
    username: String?,
    selection: WrapUpSelection,
    isLibraryLoading: Boolean,
    libraryError: String?,
    isDemoMode: Boolean,
    onRetryLibrary: () -> Unit,
    onSelectType: (WrapUpPeriodType) -> Unit,
    onSelectSelection: (WrapUpSelection) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var exportOpen by rememberSaveable { mutableStateOf(false) }
    val showLibraryLoading = isLibraryLoading && !isDemoMode
    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("activity_wrapup_list"),
            contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (wrapUp.months.isNotEmpty() || wrapUp.years.isNotEmpty()) {
                item(key = "wrapup_mode") {
                    WrapUpModeBar(
                        selectedType = selection.type,
                        hasMonths = wrapUp.months.isNotEmpty(),
                        hasYears = wrapUp.years.isNotEmpty(),
                        onSelect = onSelectType
                    )
                }
            }

            if (selection.type != WrapUpPeriodType.ALL_TIME) {
                item(key = "wrapup_periods_${selection.type}") {
                    WrapUpPeriodChips(
                        wrapUp = wrapUp,
                        selection = selection,
                        onSelect = onSelectSelection
                    )
                }
            }

            item(key = "wrapup_export") {
                Row(
                    modifier = Modifier
                        .widthIn(max = ProfileMaxContentWidth)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    FilledTonalButton(
                        onClick = { exportOpen = true },
                        // Exporting while the list is still arriving wrote a card
                        // claiming "0 completed" with no titles. Wait for it.
                        enabled = !showLibraryLoading,
                        shape = com.anisequel.ui.components.expressive.ExpressiveShapes.pill,
                        modifier = Modifier.testTag("wrapup_export_button")
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.Export,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Export image")
                    }
                }
            }

            if (showLibraryLoading || libraryError != null) {
                item(key = "wrapup_library_note") {
                    WrapUpLibraryStatusNote(
                        busy = libraryError == null,
                        message = wrapUpLibraryNoteMessage(libraryError),
                        onRetry = onRetryLibrary
                    )
                }
            }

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
                        WrapUpWeekdayCard(recap = current)
                        WrapUpTimelineCard(recap = current)
                    }
                }
            }

            item(key = "wrapup_archetype") {
                WrapUpArchetypeCard(archetype = wrapUp.archetype)
            }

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

            if (wrapUp.library.mostWatched.isNotEmpty()) {
                item(key = "wrapup_most_watched") {
                    WrapUpMostWatchedCard(library = wrapUp.library)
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

            if (wrapUp.lifetime.listStatuses.isNotEmpty()) {
                item(key = "wrapup_statuses") {
                    WrapUpStatusCard(lifetime = wrapUp.lifetime)
                }
            }

            if (wrapUp.library.averageScore != null || wrapUp.library.topRated.isNotEmpty()) {
                item(key = "wrapup_scores") {
                    WrapUpScoreCard(library = wrapUp.library)
                }
            }

            if (wrapUp.library.scoreBands.isNotEmpty()) {
                item(key = "wrapup_score_bands") {
                    WrapUpScoreDistributionCard(library = wrapUp.library)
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
        if (exportOpen) {
            val shareCard = buildWrapUpShareCard(wrapUp, selection, username)
            WrapUpExportSheet(
                card = shareCard,
                baseName = wrapUpExportBaseName(shareCard),
                onDismiss = { exportOpen = false },
                onResult = { message ->
                    Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
                }
            )
        }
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
    modifier: Modifier = Modifier
) {
    val reason = libraryError.trim().trimEnd('.')
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ExpressiveEmptyOrb(icon = AppVectorIcons.Warning)
        Text(
            text = "Couldn't load this anime list",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 16.dp),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = if (reason.isNotEmpty()) {
                "$reason. Wrap-Up needs the list for completed titles, scores and most watched."
            } else {
                "Wrap-Up needs the list for completed titles, scores and most watched."
            },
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
            text = "Update a listing or finish an episode, and your monthly recaps will appear here.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 6.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
