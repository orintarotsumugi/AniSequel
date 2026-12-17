@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.anisequel.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.toShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.MotionStyle
import com.anisequel.domain.ui.RefreshAnimationStyle
import com.anisequel.domain.ui.RefreshGifSelection
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.rememberStateColor
import com.anisequel.ui.components.refresh.INDICATOR_TRAVEL
import com.anisequel.ui.components.refresh.REFRESH_PREVIEW_MILLIS
import com.anisequel.ui.components.refresh.RefreshGifLoadState
import com.anisequel.ui.components.refresh.RefreshIndicator
import com.anisequel.ui.components.rememberIsResumed
import com.anisequel.ui.theme.AniSequelTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The live stage: a sample list wearing the same pill every refreshable page
 * draws.
 *
 * ## It is a real preview, not a looping animation
 *
 * The stage is the actual [RefreshIndicator] and the actual figure renderer,
 * so what plays here is what every list draws. On top of the one-shot replay
 * the reader can drag the sample list down with a finger: the pill follows
 * the drag exactly as it does over a real list, waits at the threshold, and
 * releasing past it runs the same refreshing leg. Both routes go through the
 * same state, so the preview cannot promise a gesture the real container does
 * not make.
 *
 * ## What the shape work is doing here
 *
 * The stage is built from the Material 3 Expressive shape set rather than from
 * inlined corner radii: the card is `shapes.extraLarge`, the sample rows are
 * the theme's own `medium` and `large` steps, the phase labels are capsules
 * ([MaterialTheme.shapes.extraLarge]), and the header's tile is the fixed 40dp
 * square Material's own [MaterialShapes.Gem] is drawn in.
 * Polygons stay on squares for the reason `ExpressiveShapes` records: a
 * `RoundedPolygon` is authored on a square perimeter, so a wide surface drawn
 * from one is a stretched ellipse, not a rounded panel.
 *
 * ## It must not restart while the reader scrolls
 *
 * The stage is only allowed to play while it is on screen, and the check that
 * answers that runs on every layout pass - which, inside a scrolling column, is
 * every frame of a scroll. It therefore writes its state **only when the answer
 * changes**: a snapshot write per frame would restart the sequence (the write is
 * an effect key) and the pill would snap back to rest under the finger.
 *
 * Leaving the screen cancels the sequence and pauses a selected GIF; returning
 * starts a fresh pull. Replay is an explicit, accessible action rather than
 * making the whole sample card behave like an invisible button.
 */
@Composable
internal fun RefreshAnimationPreview(
    style: RefreshAnimationStyle,
    run: Int,
    onReplayRequest: () -> Unit,
    customGifScale: Float? = null,
    gifSelection: RefreshGifSelection? = null,
    customGifRetryKey: Int = 0,
    onGifRetryRequest: () -> Unit = {}
) {
    val pull = remember(style) { Animatable(0f) }
    var refreshing by remember(style) { mutableStateOf(false) }
    var phase by remember(style) { mutableStateOf(RefreshPreviewPhase.READY) }
    // True while the one-shot auto-play owns the pill. Drag is disabled during
    // it, and re-enabled once the stage settles, so the two drivers never
    // fight over the same Animatable.
    var autoPlaying by remember(style) { mutableStateOf(false) }
    // Keyed on the retry as well as the selection: a retry re-resolves the same
    // file, so a state remembered on the selection alone kept showing "could
    // not load" and its Retry button while the new attempt was already running.
    var gifLoadState by remember(gifSelection, customGifRetryKey) {
        mutableStateOf(
            if (gifSelection == null) RefreshGifLoadState.NO_SELECTION
            else RefreshGifLoadState.LOADING
        )
    }
    val resumed = rememberIsResumed()
    val instant = ExpressiveMotion.speed == MotionStyle.INSTANT
    val view = LocalView.current
    var visible by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val dragThresholdPx = with(LocalDensity.current) { PREVIEW_PULL_DP.toPx() }

    LaunchedEffect(style, run, resumed, instant, gifSelection, visible) {
        if (!resumed || !visible) return@LaunchedEffect
        autoPlaying = true
        try {
            playPreviewSequence(
                pull = pull,
                instant = instant,
                setRefreshing = { refreshing = it },
                setPhase = { phase = it }
            )
        } finally {
            // Cancellation happens on scroll-out, backgrounding or a re-keyed
            // replay. Without resetting here the stage kept `refreshing = true`
            // and the mid-run phase, so the first frame after returning drew a
            // refresh that was no longer running under the wrong rail label.
            refreshing = false
            phase = RefreshPreviewPhase.READY
            autoPlaying = false
        }
    }

    val canDrag = !autoPlaying && !refreshing && resumed
    val dragState = rememberDraggableState { delta ->
        if (canDrag) {
            val next = (pull.value + delta / dragThresholdPx)
                .coerceIn(0f, 1f + PREVIEW_OVERSHOOT)
            // Animatable's mutators are suspending; a snap is the right move
            // for a finger-driven value - each drag delta replaces the last.
            scope.launch { pull.snapTo(next) }
        }
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = scheme.surfaceContainerHigh,
        // The emphasis rung, not an outline at an alpha: a settings divider is
        // read on a light card, where `outlineVariant` at 0.4 is about 1.4:1 and
        // looks like no line at all. `SettingsWiringTest` pins this.
        border = BorderStroke(1.dp, AniSequelTheme.emphasis.divider),
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInWindow()
                val onScreen = coordinates.isAttached && view.height > 0 &&
                    bounds.bottom > 0f && bounds.top < view.height.toFloat()
                // Written only on a crossing: see the note above the composable.
                if (onScreen != visible) visible = onScreen
            }
            .testTag("refresh_animation_preview")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            StageHeader(
                style = style,
                phase = phase,
                onReplayRequest = onReplayRequest
            )

            Spacer(modifier = Modifier.height(12.dp))
            PhaseRail(phase = phase)

            Spacer(modifier = Modifier.height(12.dp))
            // The stage itself: a list's own top edge, and the pill emerging
            // from it exactly as it does over a real list. Dragging it down
            // drives the pill with a real finger; the stage notes say so.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(scheme.surface)
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Vertical,
                        enabled = canDrag,
                        onDragStarted = { _ ->
                            if (phase == RefreshPreviewPhase.READY ||
                                phase == RefreshPreviewPhase.SETTLING
                            ) {
                                phase = RefreshPreviewPhase.PULLING
                            }
                        },
                        onDragStopped = { _ ->
                            finishPreviewDrag(
                                pull = pull,
                                setRefreshing = { refreshing = it },
                                setPhase = { phase = it }
                            )
                        }
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("refresh_animation_stage"),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // This headroom is the indicator's actual travel. At the
                    // threshold its pill rests here, above the list's first row.
                    Spacer(modifier = Modifier.height(INDICATOR_TRAVEL))
                    RefreshPreviewFeedRow(
                        title = "Frieren: Beyond Journey's End",
                        detail = "Episode 18 · Updated today",
                        icon = AppVectorIcons.Movie,
                        tint = scheme.primaryContainer
                    )
                    RefreshPreviewFeedRow(
                        title = "Witch Hat Atelier",
                        detail = "Chapter 42 · Manga",
                        icon = AppVectorIcons.SourceBook,
                        tint = scheme.tertiaryContainer
                    )
                    RefreshPreviewFeedRow(
                        title = "Your watchlist",
                        detail = "Sample list · no account data",
                        icon = AppVectorIcons.BookmarkDone,
                        tint = scheme.secondaryContainer
                    )
                }
                RefreshIndicator(
                    style = style,
                    progress = { pull.value },
                    isRefreshing = refreshing,
                    travel = INDICATOR_TRAVEL,
                    customGifScale = customGifScale,
                    customGifRetryKey = customGifRetryKey,
                    customGifPlaybackEnabled = visible && resumed,
                    onCustomGifLoadState = { gifLoadState = it },
                    modifier = Modifier.testTag("refresh_animation_pill")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            if (style == RefreshAnimationStyle.CUSTOM_GIF) {
                RefreshGifPreviewStatus(
                    state = gifLoadState,
                    onRetry = onGifRetryRequest
                )
            } else {
                StageNote(
                    icon = AppVectorIcons.Info,
                    text = "Drag the sample list down, or tap replay, to watch pull, refresh and settle."
                )
            }
        }
    }
}

/**
 * The one-shot pull-refresh-settle sequence the stage plays on replay.
 *
 * Extracted from the composable so the stage's own body stays a layout: the
 * sequence has enough branches (instant motion, a mid-run replay, the detent)
 * that inlining it pushed the composable past CodeFactor's complexity limit.
 */
private suspend fun playPreviewSequence(
    pull: Animatable<Float, AnimationVector1D>,
    instant: Boolean,
    setRefreshing: (Boolean) -> Unit,
    setPhase: (RefreshPreviewPhase) -> Unit
) {
    setRefreshing(false)
    setPhase(RefreshPreviewPhase.READY)
    // Settle to rest rather than snapping there. A replay tapped while the
    // stage was mid-refresh used to jump the pill to rest in one frame:
    // the pill disappeared from under the figure and the new run started
    // from nothing, which reads as a flicker rather than as a replay.
    if (pull.value > 0f) {
        pull.animateTo(0f, ExpressiveMotion.FastSpatial)
    } else {
        pull.snapTo(0f)
    }
    delay(PREVIEW_REST_MILLIS)
    setPhase(RefreshPreviewPhase.PULLING)
    if (instant) {
        pull.snapTo(1f)
        setPhase(RefreshPreviewPhase.REFRESHING)
        setRefreshing(true)
        delay(REFRESH_PREVIEW_MILLIS)
        setPhase(RefreshPreviewPhase.SETTLING)
        setRefreshing(false)
        pull.animateTo(0f, ExpressiveMotion.DefaultSpatial)
    } else {
        // Release from a little past the threshold, like a finger that
        // has crossed the trigger, then hold the same detent a real pull uses.
        pull.animateTo(1f + PREVIEW_OVERSHOOT, ExpressiveMotion.DefaultSpatial)
        setPhase(RefreshPreviewPhase.REFRESHING)
        pull.animateTo(1f, ExpressiveMotion.FastSpatial)
        // The clock is started *after* the detent settles, so its one loop
        // is exactly the refreshing leg. Starting it first put the settle
        // inside the loop and ended the preview part-way through a turn.
        setRefreshing(true)
        delay(REFRESH_PREVIEW_MILLIS)
        setPhase(RefreshPreviewPhase.SETTLING)
        setRefreshing(false)
        pull.animateTo(0f, ExpressiveMotion.DefaultSpatial)
    }
    setPhase(RefreshPreviewPhase.READY)
}

/** The release half of a finger drag on the stage: refresh past the line, else settle. */
private suspend fun finishPreviewDrag(
    pull: Animatable<Float, AnimationVector1D>,
    setRefreshing: (Boolean) -> Unit,
    setPhase: (RefreshPreviewPhase) -> Unit
) {
    if (pull.value >= 1f) {
        setPhase(RefreshPreviewPhase.REFRESHING)
        pull.animateTo(1f, ExpressiveMotion.FastSpatial)
        setRefreshing(true)
        delay(REFRESH_PREVIEW_MILLIS)
        setPhase(RefreshPreviewPhase.SETTLING)
        setRefreshing(false)
        pull.animateTo(0f, ExpressiveMotion.DefaultSpatial)
        setPhase(RefreshPreviewPhase.READY)
    } else {
        setPhase(RefreshPreviewPhase.SETTLING)
        pull.animateTo(0f, ExpressiveMotion.FastSpatial)
        setPhase(RefreshPreviewPhase.READY)
    }
}

/**
 * The stage's title bar: a gem tile, what is playing, and the replay action.
 *
 * The tile is the one decorative Material shape on this surface, and it is
 * drawn on the fixed 40dp square that makes a `RoundedPolygon` legitimate.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StageHeader(
    style: RefreshAnimationStyle,
    phase: RefreshPreviewPhase,
    onReplayRequest: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(MaterialShapes.Gem.toShape())
                .background(scheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppVectorIcons.Refresh,
                contentDescription = null,
                tint = scheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "LIVE PREVIEW",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = style.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
        }
        IconButton(
            onClick = onReplayRequest,
            shapes = settingsIconButtonShapes(),
            modifier = Modifier.testTag("refresh_animation_replay")
        ) {
            Icon(
                imageVector = AppVectorIcons.Refresh,
                contentDescription = "Replay pull-to-refresh preview",
                tint = scheme.primary
            )
        }
    }
    // The phase is stated once, in words, where a screen reader reaches it
    // without having to read the rail's three capsules in order.
    Text(
        text = "Now ${phase.label}",
        style = MaterialTheme.typography.labelSmall,
        color = scheme.onSurfaceVariant
    )
}

/**
 * Pull, refresh, settle - as three capsules from the one shape token that may
 * outline a wide, short control.
 *
 * The rail is the stage's legend: the same three words the release notes use,
 * shown against the moment the pill is in. Colour is the only state, on the
 * shared `rememberStateColor` helper, so a phase change eases rather than the
 * label appearing on a fill the scheme never designed.
 */
@Composable
private fun PhaseRail(phase: RefreshPreviewPhase) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PhaseCapsule(
            label = "Pull",
            active = phase == RefreshPreviewPhase.PULLING,
            modifier = Modifier.weight(1f)
        )
        PhaseCapsule(
            label = "Refresh",
            active = phase == RefreshPreviewPhase.REFRESHING,
            modifier = Modifier.weight(1f)
        )
        PhaseCapsule(
            label = "Settle",
            active = phase == RefreshPreviewPhase.SETTLING,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PhaseCapsule(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val container = rememberStateColor(
        active = active,
        whenInactive = scheme.surfaceContainerLow,
        whenActive = scheme.primaryContainer,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "refresh_phase_container"
    )
    val content = rememberStateColor(
        active = active,
        whenInactive = scheme.onSurfaceVariant,
        whenActive = scheme.onPrimaryContainer,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "refresh_phase_content"
    )
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        color = container
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelSmall,
            color = content,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun StageNote(icon: ImageVector, text: String) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RefreshPreviewFeedRow(
    title: String,
    detail: String,
    icon: ImageVector,
    tint: Color
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(scheme.surfaceContainerLow)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(width = 38.dp, height = 46.dp),
            shape = MaterialTheme.shapes.small,
            color = tint
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = scheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurface,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RefreshGifPreviewStatus(
    state: RefreshGifLoadState,
    onRetry: () -> Unit
) {
    val (icon, label, description, color) = when (state) {
        RefreshGifLoadState.NO_SELECTION -> StatusContent(
            icon = AppVectorIcons.Info,
            label = "No GIF selected",
            description = "Add a GIF or choose one below to preview it.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        RefreshGifLoadState.LOADING -> StatusContent(
            icon = AppVectorIcons.Refresh,
            label = "Loading GIF",
            description = "The Morph figure stays visible until the first frame is ready.",
            color = MaterialTheme.colorScheme.primary
        )
        RefreshGifLoadState.READY -> StatusContent(
            icon = AppVectorIcons.CheckCircle,
            label = "GIF ready",
            description = "Playing inside the same refresh pill used by your lists.",
            color = MaterialTheme.colorScheme.primary
        )
        RefreshGifLoadState.PAUSED -> StatusContent(
            icon = AppVectorIcons.Pause,
            label = "GIF paused",
            description = "It pauses with Instant motion, in the background, or off screen.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        RefreshGifLoadState.FAILED -> StatusContent(
            icon = AppVectorIcons.Warning,
            label = "GIF could not load",
            description = "The Morph figure is still available. Check the file and retry.",
            color = MaterialTheme.colorScheme.error
        )
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = color)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (state == RefreshGifLoadState.FAILED) {
                Spacer(modifier = Modifier.width(8.dp))
                SettingsButton(
                    text = "Retry",
                    icon = AppVectorIcons.Refresh,
                    variant = SettingsButtonVariant.Tonal,
                    onClick = onRetry,
                    testTag = "refresh_gif_retry"
                )
            }
        }
    }
}

private data class StatusContent(
    val icon: ImageVector,
    val label: String,
    val description: String,
    val color: Color
)

private enum class RefreshPreviewPhase(val label: String) {
    READY("ready"),
    PULLING("pulling"),
    REFRESHING("refreshing"),
    SETTLING("settling")
}

private const val PREVIEW_OVERSHOOT = 0.22f
private const val PREVIEW_REST_MILLIS = 350L

/** Finger travel that spans the pull threshold, in dp, for the drag preview. */
private val PREVIEW_PULL_DP = 120.dp
