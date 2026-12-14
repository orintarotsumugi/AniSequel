package com.anisequel.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.MotionStyle
import com.anisequel.domain.ui.RefreshAnimationStyle
import com.anisequel.domain.ui.RefreshGifSelection
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.refresh.INDICATOR_TRAVEL
import com.anisequel.ui.components.refresh.RefreshGifLoadState
import com.anisequel.ui.components.refresh.RefreshIndicator
import com.anisequel.ui.components.rememberIsResumed
import kotlinx.coroutines.delay

/**
 * A sample feed with the same pill the app's refreshable lists use.
 *
 * The stage waits until it is on screen before it runs, so a one-shot preview
 * cannot play below the fold and leave the reader with a still image. Leaving
 * the screen cancels the sequence and pauses a selected GIF; returning starts
 * a fresh pull. Replay is an explicit, accessible action rather than making the
 * whole sample card behave like an invisible button.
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
    var gifLoadState by remember(gifSelection) {
        mutableStateOf(
            if (gifSelection == null) RefreshGifLoadState.NO_SELECTION
            else RefreshGifLoadState.LOADING
        )
    }
    val resumed = rememberIsResumed()
    val instant = ExpressiveMotion.speed == MotionStyle.INSTANT
    val view = LocalView.current
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(style, run, resumed, instant, gifSelection, visible) {
        if (!resumed || !visible) return@LaunchedEffect
        refreshing = false
        phase = RefreshPreviewPhase.READY
        pull.snapTo(0f)
        delay(PREVIEW_REST_MILLIS)
        phase = RefreshPreviewPhase.PULLING
        if (instant) {
            pull.snapTo(1f)
            phase = RefreshPreviewPhase.REFRESHING
            refreshing = true
            delay(PREVIEW_REFRESH_MILLIS)
            phase = RefreshPreviewPhase.SETTLING
            refreshing = false
            pull.snapTo(0f)
        } else {
            // Release from a little past the threshold, like a finger that
            // has crossed the trigger, then hold the same detent a real pull uses.
            pull.animateTo(1f + PREVIEW_OVERSHOOT, ExpressiveMotion.DefaultSpatial)
            phase = RefreshPreviewPhase.REFRESHING
            refreshing = true
            pull.animateTo(1f, ExpressiveMotion.FastSpatial)
            delay(PREVIEW_REFRESH_MILLIS)
            phase = RefreshPreviewPhase.SETTLING
            refreshing = false
            pull.animateTo(0f, ExpressiveMotion.DefaultSpatial)
        }
        phase = RefreshPreviewPhase.READY
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInWindow()
                val windowHeight = view.height.toFloat()
                visible = coordinates.isAttached && windowHeight > 0f &&
                    bounds.bottom > 0f && bounds.top < windowHeight
            }
            .testTag("refresh_animation_preview")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LIVE PREVIEW",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "${style.displayName} · ${phase.label}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onReplayRequest,
                    modifier = Modifier.testTag("refresh_animation_replay")
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Refresh,
                        contentDescription = "Replay pull-to-refresh preview",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surface)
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
                        tint = MaterialTheme.colorScheme.primaryContainer
                    )
                    RefreshPreviewFeedRow(
                        title = "Witch Hat Atelier",
                        detail = "Chapter 42 · Manga",
                        icon = AppVectorIcons.SourceBook,
                        tint = MaterialTheme.colorScheme.tertiaryContainer
                    )
                    RefreshPreviewFeedRow(
                        title = "Your watchlist",
                        detail = "Sample list · no account data",
                        icon = AppVectorIcons.BookmarkDone,
                        tint = MaterialTheme.colorScheme.secondaryContainer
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

            if (style == RefreshAnimationStyle.CUSTOM_GIF) {
                Spacer(modifier = Modifier.height(10.dp))
                RefreshGifPreviewStatus(
                    state = gifLoadState,
                    onRetry = onGifRetryRequest
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Sample list · replay to watch pull, refresh, and settle",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun RefreshPreviewFeedRow(
    title: String,
    detail: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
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
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
    val description: String,
    val color: androidx.compose.ui.graphics.Color
)

private enum class RefreshPreviewPhase(val label: String) {
    READY("ready"),
    PULLING("pulling"),
    REFRESHING("refreshing"),
    SETTLING("settling")
}

private const val PREVIEW_OVERSHOOT = 0.22f
private const val PREVIEW_REST_MILLIS = 350L
private const val PREVIEW_REFRESH_MILLIS = 1_250L
