package com.anisequel.ui.screens.profile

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.domain.usecase.ActivityWrapUp
import com.anisequel.domain.usecase.WrapUpPeriodType
import com.anisequel.domain.usecase.WrapUpSelection
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveEmptyOrb
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.icons.Icons
import com.anisequel.ui.components.icons.automirrored.filled.ArrowBack
import com.anisequel.ui.viewmodel.UserOverviewUiState
import com.anisequel.ui.viewmodel.UserOverviewViewModel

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

            is UserOverviewUiState.Success -> WrapUpContent(
                wrapUp = current.activityWrapUp,
                modifier = Modifier.padding(padding)
            )
        }
    }
}

@Composable
private fun WrapUpContent(
    wrapUp: ActivityWrapUp,
    modifier: Modifier = Modifier
) {
    val default = wrapUp.defaultSelection
    var selectedType by rememberSaveable { mutableStateOf(default.type) }
    var selectedYear by rememberSaveable { mutableIntStateOf(default.year ?: -1) }
    var selectedMonth by rememberSaveable { mutableIntStateOf(default.month ?: -1) }
    val selection = WrapUpSelection(
        type = selectedType,
        year = selectedYear.takeIf { it > 0 },
        month = selectedMonth.takeIf { it > 0 }
    )
    val recap = wrapUp.recap(selection)

    fun applySelection(next: WrapUpSelection) {
        selectedType = next.type
        selectedYear = next.year ?: -1
        selectedMonth = next.month ?: -1
    }

    if (!wrapUp.hasActivity) {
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
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("activity_wrapup_list"),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "wrapup_mode") {
            WrapUpModeBar(
                selectedType = selection.type,
                onSelect = { type ->
                    val next = when (type) {
                        WrapUpPeriodType.MONTH -> {
                            wrapUp.months.firstOrNull { it.selection == default }
                                ?.selection
                                ?: wrapUp.months.firstOrNull()?.selection
                        }

                        WrapUpPeriodType.YEAR -> {
                            wrapUp.years.firstOrNull()?.let { WrapUpSelection.year(it) }
                        }

                        WrapUpPeriodType.ALL_TIME -> WrapUpSelection.allTime
                    }
                    if (next != null) applySelection(next)
                }
            )
        }

        if (selection.type != WrapUpPeriodType.ALL_TIME) {
            item(key = "wrapup_periods_${selection.type}") {
                WrapUpPeriodChips(
                    wrapUp = wrapUp,
                    selection = selection,
                    onSelect = ::applySelection
                )
            }
        }

        item(key = "wrapup_recap") {
            AnimatedContent(
                targetState = recap,
                transitionSpec = {
                    fadeIn(animationSpec = ExpressiveMotion.FastEffects) togetherWith
                        fadeOut(animationSpec = ExpressiveMotion.FastEffects) using null
                },
                label = "wrapup_recap"
            ) { current ->
                Column(
                    modifier = Modifier
                        .widthIn(max = ProfileMaxContentWidth)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    WrapUpHeroCard(recap = current)
                    WrapUpFactsGrid(facts = current.facts)
                    WrapUpWeekdayCard(recap = current)
                    WrapUpTimelineCard(recap = current)
                }
            }
        }

        item(key = "wrapup_lifetime") {
            WrapUpLifetimeCard(lifetime = wrapUp.lifetime)
        }
    }
}
