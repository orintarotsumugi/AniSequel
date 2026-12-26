package com.anisequel.ui.screens.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.anisequel.domain.usecase.ActivityWrapUp
import com.anisequel.domain.usecase.WrapUpPeriodRecap
import com.anisequel.domain.usecase.WrapUpSelection
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.theme.DialogImmersiveEffect

/** The number of pages in the Wrap-Up walk. */
internal const val WRAP_UP_TOUR_STEP_COUNT = 4

private data class WrapUpTourPage(
    val label: String,
    val title: String,
    val body: String,
    val icon: ImageVector
)

private val WrapUpTourPages = listOf(
    WrapUpTourPage(
        label = "Recap",
        title = "Your Wrap-Up at a glance",
        body = "Switch between month, year and all time. The hero card and facts show active days, " +
            "streaks, consistency and how the period compares with the one before.",
        icon = AppVectorIcons.Calendar
    ),
    WrapUpTourPage(
        label = "Completed",
        title = "Anime and manga completions, with covers",
        body = "Each period lists completed anime alongside completed manga. Rows carry covers, " +
            "episode or chapter progress and your score, and manga cards count the chapters you finished.",
        icon = AppVectorIcons.SourceBook
    ),
    WrapUpTourPage(
        label = "Favourites",
        title = "Most watched anime and most read manga",
        body = "See what you spent the most time on, your top genres, formats and scores. " +
            "Anime and manga keep separate cards so each list stays clear.",
        icon = AppVectorIcons.Trending
    ),
    WrapUpTourPage(
        label = "Export",
        title = "Share the recap as an image",
        body = "The export button in the top bar builds a 1080 × 1920 PNG of the selected period, " +
            "ready to save to Pictures or share. Pick a background template and toggle which sections " +
            "are included, then replay this tour any time from the info button.",
        icon = AppVectorIcons.Export
    )
)

/** Fraction of the track filled for [step], pinned inside the walk's range. */
internal fun wrapUpTourProgress(step: Int): Float {
    val clamped = step.coerceIn(0, WRAP_UP_TOUR_STEP_COUNT - 1)
    return (clamped + 1).toFloat() / WRAP_UP_TOUR_STEP_COUNT
}

/**
 * The step-by-step Wrap-Up tour.
 *
 * Shown once after the first successful Wrap-Up load and replayable from the top
 * bar. Each page draws the real Wrap-Up cards for the reader's data behind the
 * copy, so the walk explains the screen it sits on rather than a mock-up.
 */
@Composable
internal fun WrapUpOnboardingDialog(
    wrapUp: ActivityWrapUp,
    selection: WrapUpSelection,
    username: String?,
    onDismiss: () -> Unit,
    onFinished: () -> Unit
) {
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    val step = stepIndex.coerceIn(0, WRAP_UP_TOUR_STEP_COUNT - 1)
    val isLast = step == WRAP_UP_TOUR_STEP_COUNT - 1
    val previewRecap = remember(wrapUp, selection) {
        val selected = wrapUp.recap(selection)
        if (selected.completedTitles.isNotEmpty() || selected.completedMangaTitles.isNotEmpty()) {
            selected
        } else {
            wrapUp.recap(WrapUpSelection.allTime)
        }
    }
    Dialog(
        // Back walks to the previous page, and only closes the tour at the first
        // page. The tour is informational, so closing it marks it as seen.
        onDismissRequest = {
            if (stepIndex > 0) stepIndex -= 1 else onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        DialogImmersiveEffect()
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("wrapup_tour_dialog"),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                WrapUpTourHeader(onSkip = onDismiss)
                WrapUpTourProgress(step)
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        // Directional scale and fade only: draw-phase effects, so
                        // the page beneath the preview is measured once per step.
                        val forward = targetState >= initialState
                        val enter = scaleIn(
                            animationSpec = ExpressiveMotion.SettleSpatial,
                            initialScale = if (forward) 0.97f else 0.99f
                        ) + fadeIn(animationSpec = ExpressiveMotion.FastEffects)
                        val exit = scaleOut(
                            animationSpec = ExpressiveMotion.SettleSpatial,
                            targetScale = if (forward) 0.99f else 0.97f
                        ) + fadeOut(animationSpec = ExpressiveMotion.FastEffects)
                        enter togetherWith exit using null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    label = "wrapup_tour_step"
                ) { index ->
                    WrapUpTourPageContent(
                        index = index,
                        wrapUp = wrapUp,
                        previewRecap = previewRecap,
                        selection = selection,
                        username = username
                    )
                }
                WrapUpTourFooter(
                    isFirst = step == 0,
                    isLast = isLast,
                    onBack = { if (stepIndex > 0) stepIndex -= 1 },
                    onContinue = {
                        if (isLast) {
                            onFinished()
                        } else {
                            stepIndex = (stepIndex + 1).coerceAtMost(WRAP_UP_TOUR_STEP_COUNT - 1)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun WrapUpTourHeader(onSkip: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = ProfileMaxContentWidth)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppVectorIcons.AnimeSparkle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Wrap-Up tour",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onSkip,
                modifier = Modifier.testTag("wrapup_tour_skip")
            ) {
                Text("Skip")
            }
        }
    }
}

/**
 * Capsule progress track, one page fuller per step.
 *
 * The animated value is read inside graphicsLayer so a spring frame invalidates
 * only the draw pass, never the page measured beneath it.
 */
@Composable
private fun WrapUpTourProgress(step: Int) {
    val progress = animateFloatAsState(
        targetValue = wrapUpTourProgress(step),
        animationSpec = ExpressiveMotion.SettleSpatial,
        label = "wrapup_tour_progress"
    )
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = ProfileMaxContentWidth)
                .fillMaxWidth()
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = (step + 1).toFloat(),
                        range = 1f..WRAP_UP_TOUR_STEP_COUNT.toFloat()
                    )
                }
                .padding(horizontal = 20.dp)
                .height(5.dp)
                .clip(ExpressiveShapes.pill)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        scaleX = progress.value.coerceIn(0f, 1f)
                    }
                    .clip(ExpressiveShapes.pill)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.tertiary
                            )
                        )
                    )
            )
        }
    }
}

@Composable
private fun WrapUpTourPageContent(
    index: Int,
    wrapUp: ActivityWrapUp,
    previewRecap: WrapUpPeriodRecap,
    selection: WrapUpSelection,
    username: String?
) {
    val page = WrapUpTourPages[index.coerceIn(0, WrapUpTourPages.lastIndex)]
    val pageScroll = rememberSaveable(index, saver = ScrollState.Saver) { ScrollState(0) }
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = ProfileMaxContentWidth)
                .verticalScroll(pageScroll)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = page.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = "${index + 1} of $WRAP_UP_TOUR_STEP_COUNT · ${page.label}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = page.title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = page.body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(20.dp))
            when (index) {
                0 -> WrapUpHeroCard(recap = previewRecap)
                1 -> WrapUpTourCompletedPreview(recap = previewRecap)
                2 -> WrapUpTourFavouritesPreview(wrapUp = wrapUp)
                else -> WrapUpTourExportPreview(
                    wrapUp = wrapUp,
                    selection = selection,
                    username = username
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun WrapUpTourCompletedPreview(recap: WrapUpPeriodRecap) {
    if (recap.completedTitles.isEmpty() && recap.completedMangaTitles.isEmpty()) {
        WrapUpTourPlaceholder(
            title = "Completed titles",
            icon = AppVectorIcons.SourceBook,
            text = "Finish an anime or manga on your list and it appears here with its cover, progress and score."
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        WrapUpCompletedCard(recap = recap)
        WrapUpMangaCompletedCard(recap = recap)
    }
}

@Composable
private fun WrapUpTourFavouritesPreview(wrapUp: ActivityWrapUp) {
    val animeCard = wrapUp.library.mostWatched.isNotEmpty() || wrapUp.library.topFormats.isNotEmpty()
    val mangaCard = wrapUp.mangaLibrary.mostWatched.isNotEmpty() || wrapUp.mangaLibrary.topFormats.isNotEmpty()
    if (!animeCard && !mangaCard) {
        WrapUpTourPlaceholder(
            title = "Most watched and most read",
            icon = AppVectorIcons.Trending,
            text = "Your longest anime watches and manga reads appear here once your lists load."
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (wrapUp.library.mostWatched.isNotEmpty()) {
            WrapUpMostWatchedCard(library = wrapUp.library)
        } else if (wrapUp.library.topFormats.isNotEmpty()) {
            WrapUpFormatsCard(library = wrapUp.library)
        }
        if (wrapUp.mangaLibrary.mostWatched.isNotEmpty()) {
            WrapUpMostReadMangaCard(library = wrapUp.mangaLibrary)
        } else if (wrapUp.mangaLibrary.topFormats.isNotEmpty()) {
            WrapUpFormatsCard(
                library = wrapUp.mangaLibrary,
                title = "Top manga formats",
                accentSlot = 2
            )
        }
    }
}

@Composable
private fun WrapUpTourExportPreview(
    wrapUp: ActivityWrapUp,
    selection: WrapUpSelection,
    username: String?
) {
    val card = buildWrapUpShareCard(wrapUp, selection, username)
    WrapUpCard(
        title = "Shareable recap image",
        icon = AppVectorIcons.Export,
        trailing = "1080 × 1920",
        accentSlot = 4
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "A PNG of ${card.periodTitle} with your headline stats, top titles and " +
                    "highlights. Choose a background template and toggle sections in the export sheet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            card.stats.take(4).forEach { stat ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stat.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stat.value,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun WrapUpTourPlaceholder(
    title: String,
    icon: ImageVector,
    text: String
) {
    WrapUpCard(
        title = title,
        icon = icon,
        accentSlot = 3
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun WrapUpTourFooter(
    isFirst: Boolean,
    isLast: Boolean,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = ProfileMaxContentWidth)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isFirst) {
                Spacer(modifier = Modifier.weight(1f))
            } else {
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .bouncyPress(pressedScale = 0.96f)
                        .testTag("wrapup_tour_back")
                ) {
                    Text("Back")
                }
            }
            ExpressivePrimaryButton(
                text = if (isLast) "Finish" else "Next",
                onClick = onContinue,
                modifier = Modifier.weight(1.4f),
                icon = if (isLast) AppVectorIcons.CheckCircle else AppVectorIcons.SequelArrow,
                testTag = if (isLast) "wrapup_tour_finish" else "wrapup_tour_next"
            )
        }
    }
}
