package com.anisequel.ui.components.refresh

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.domain.ui.RefreshAnimationStyle
import com.anisequel.ui.theme.AniSequelTheme
import com.anisequel.ui.theme.LocalRefreshAnimationStyle

/**
 * The app's one pull-to-refresh container.
 *
 * Every refreshable page used to hand `PullToRefreshBox` its stock indicator,
 * which is why a personalization setting had nowhere to land: four call
 * sites, four chances for one of them to be missed. They now call this, and
 * the indicator inside is the reader's [LocalRefreshAnimationStyle] - the
 * pick in Settings applies to the next pull on any of those pages, with no
 * restart and no per-screen wiring to forget.
 *
 * The gesture, threshold and refresh plumbing are still Material's
 * `PullToRefreshBox`: nested scrolling, the settle at the threshold and the
 * hand-back when the refresh finishes are unchanged, because only the
 * *drawing* of the indicator is custom. A decorative reimplementation of the
 * gesture would be a second refresh system beside the real one - the failure
 * this wrapper exists to prevent. The one thing added on top reads a gesture
 * the box deliberately ignores (below); it does not produce a pull of its own.
 *
 * ## A pull during a refresh is remembered, not dropped
 *
 * `PullToRefreshBox` ignores a pull while `isRefreshing` is true - its
 * nested-scroll node consumes nothing, so the pull travels no distance, the
 * indicator never appears and `onRefresh` is not called. That half is right:
 * a second request on top of the first is the rate limit the freshness
 * watches exist to avoid. What is not right is that the reader cannot tell
 * the gesture was ignored. The active-refresh pages here can run for the
 * length of a chunked list download, so a reader who pulls again a second
 * into one gets no request, no indicator and no acknowledgement.
 *
 * Because the box never calls back in that state, the *gesture* is caught
 * here with a nested-scroll catcher in front of the box: a downward drag on
 * an already-refreshing list latches a replay, and it fires once the refresh
 * settles. The replay is the screen's own refresh, so a screen that keeps its
 * own cooldown still enforces it; this only stops the gesture being lost.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AniSequelPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val style = LocalRefreshAnimationStyle.current
    val state = rememberPullToRefreshState()
    val currentOnRefresh by rememberUpdatedState(onRefresh)
    // Any pull above zero means "one queued", so only the first pull of a
    // refresh is counted: a reader who pulls three times while one refresh
    // runs wants the list re-read once, not three requests queued behind it.
    var queuedPull by remember { mutableIntStateOf(0) }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { currentOnRefresh() },
        state = state,
        // Only while refreshing: in every other state the box handles the
        // pull itself, and latching it here as well would fire it twice. It
        // goes outermost rather than beside the box's own connection so it
        // still sees a drag the content's gesture detector consumes first.
        modifier = modifier.then(
            if (enabled && isRefreshing) {
                Modifier.pullWhileRefreshing { if (queuedPull == 0) queuedPull = 1 }
            } else {
                Modifier
            }
        ),
        enabled = enabled,
        indicator = {
            RefreshIndicator(
                style = style,
                progress = { state.distanceFraction },
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter)
            )
            RefreshPullReplay(
                queuedPulls = queuedPull,
                isRefreshing = isRefreshing,
                onReplay = {
                    queuedPull = 0
                    currentOnRefresh()
                }
            )
        },
        content = content
    )
}

/**
 * The pill the figure rides in - the app's indicator and the Settings
 * stage's, drawn by one routine.
 *
 * The Settings stage used to draw its own copy of this pill, and the copy
 * had drifted: a shallower travel, a different easing for the figure and no
 * detent spring, so the preview promised a ride the lists did not have
 * (and the lists had a jump the preview could not show). Both hosts call
 * this now; only the progress source differs, and it arrives as a lambda
 * read in the draw phase so neither host recomposes per frame.
 *
 * `progress` is the finger's share of the threshold: 0 at rest, 1 at the
 * trigger, past 1 on an eager pull or inside the detent. [refreshing] pins
 * the content at the threshold pose, so the figure does not lurch back to a
 * half-pulled shape the moment the release lands.
 *
 * The travel is [travel] tall rather than the stock indicator's 56dp, so the
 * pill emerges from the list's own top edge - the behaviour a pull-to-refresh
 * indicator is expected to have in this app. The previous value parked the
 * pill 56dp down, inside the first card, which on Home put it over the
 * greeting and on the Library over the first row of posters.
 */
@Composable
internal fun RefreshIndicator(
    style: RefreshAnimationStyle,
    progress: () -> Float,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
    travel: Dp = INDICATOR_TRAVEL,
    customGifScale: Float? = null,
    customGifRetryKey: Int = 0,
    customGifPlaybackEnabled: Boolean = true,
    onCustomGifLoadState: ((RefreshGifLoadState) -> Unit)? = null
) {
    val travelPx = with(LocalDensity.current) { travel.toPx() }
    Box(
        modifier = modifier
            .graphicsLayer {
                val fraction = progress().coerceIn(0f, 1.2f)
                // Alpha ramps over the first quarter of the pull and then
                // stays: an indicator that fades in and out again while the
                // finger is still moving reads as flicker. The detent
                // overshoot past 1 is held at full opacity.
                alpha = when {
                    isRefreshing -> 1f
                    fraction <= 0f -> 0f
                    fraction < 0.25f -> fraction / 0.25f
                    else -> 1f
                }
                // Past the threshold the pill overshoots a little rather than
                // travelling the whole way; it is already "here" once it can
                // be released. Capped so an eager pull cannot fling it down
                // the page - MAX_OVERSHOOT is a fraction of the travel.
                val shown = fraction.coerceAtMost(1f + MAX_OVERSHOOT)
                translationY = (shown - 1f) * travelPx
                val settle = 0.82f + 0.18f * fraction.coerceIn(0f, 1f)
                scaleX = settle
                scaleY = settle
            }
            .size(INDICATOR_SIZE.dp)
            // A hairline ring instead of a 4dp shadow.
            //
            // The shadow was a per-pill elevation layer under a layer that
            // translates and scales on every frame of a pull, so it was
            // re-rasterised at a new subpixel offset each frame - and inside
            // the clipped list the stage sits in, that read as the pill's edge
            // shimmering as it travelled. The ring is drawn with the pill's own
            // bounds, needs no offscreen pass, and separates the pill from the
            // content behind it with the same contrast the shadow was there for.
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                width = 1.dp,
                color = AniSequelTheme.emphasis.divider,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        RefreshAnimationRenderer(
            style = style,
            progress = { if (isRefreshing) 1f else progress() },
            refreshing = { isRefreshing },
            modifier = Modifier.size(FIGURE_SIZE.dp),
            customGifScale = customGifScale,
            customGifRetryKey = customGifRetryKey,
            customGifPlaybackEnabled = customGifPlaybackEnabled,
            onCustomGifLoadState = onCustomGifLoadState
        )
    }
}

/** The stock indicator's footprint, kept so pages keep their geometry. */
private const val INDICATOR_SIZE = 48
private const val FIGURE_SIZE = 36

/**
 * How far above its resting place the pill parks at fraction 0.
 *
 * Equal to the pill's own diameter, so the pill sits exactly its own height
 * above the threshold point and the first frame of a pull is the pill's top
 * edge at the list's top edge. Anything larger parks it *inside* the list -
 * the reported overlap - and anything smaller makes it pop out of place.
 *
 * A `Dp` rather than an `Int`: it is the default of the `travel` parameter,
 * and an `Int` there is an initializer type mismatch, not a number to convert
 * at each caller.
 */
// Internal rather than private: the Settings stage is the one other host, and
// it pads itself by this travel. A hand-copied 48dp there was correct only by
// coincidence of the day it was written; one constant keeps the stage's
// resting place the same number the lists use.
internal val INDICATOR_TRAVEL = 48.dp

/** How far past the threshold, as a share of the travel, an eager pull may drag the pill. */
private const val MAX_OVERSHOOT = 0.3f
