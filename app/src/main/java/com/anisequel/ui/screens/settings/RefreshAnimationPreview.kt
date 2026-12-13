package com.anisequel.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.MotionStyle
import com.anisequel.domain.ui.RefreshAnimationStyle
import com.anisequel.domain.ui.RefreshGifSelection
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.refresh.INDICATOR_TRAVEL
import com.anisequel.ui.components.refresh.RefreshIndicator
import com.anisequel.ui.components.rememberIsResumed
import kotlinx.coroutines.delay

/**
 * One stage that plays pull, refresh and settle for [style], by running the
 * *real* indicator rather than a copy of it.
 *
 * ## The failure this replaces
 *
 * The old stage drew its own pill and its own travel: a 28dp ride where a
 * list has a 48dp one, its own fade, its own easing for the figure, and no
 * overshoot past the threshold at all. So the sample could look right while
 * the thing it was sampling looked different - the pill sat somewhere the
 * real one never sat, and the real one dropped a further finger's width on
 * release that the stage never showed. A preview that is a parallel
 * implementation is a second figure to keep in step, and they had already
 * drifted.
 *
 * Now the stage mounts [RefreshIndicator] - the same composable a pull on
 * any list mounts - and drives it with the same kind of value: a progress
 * function, 0 to past 1. Travel, overshoot, fade, scale and every figure's
 * own motion are the ones the lists use, because they are the same code.
 * The only thing the stage adds is the finger: an [Animatable] where a list
 * has the box's `distanceFraction`.
 *
 * ## Why the stage is padded by the pill's travel
 *
 * The indicator parks itself a travel *above* its resting place at progress
 * 0 - it is translated up by its own height, so on a list the first frame of
 * a pull puts its top edge at the list's top edge. On a stage the resting
 * place is the top of the stage box, so the parked pill is a travel above
 * it. Without that headroom in the card the pill would be drawn over the
 * card's own title, and with any other amount it would sit somewhere a list
 * does not put it. The skeleton rows start one travel into the box for the
 * same reason: at progress 1 the pill covers exactly that gap, which is
 * where a list's first row is while the refresh holds the pill at the line.
 *
 * ## Why the sequence is pull-over-threshold, overshoot, settle
 *
 * A real release happens with the finger *past* the threshold, so the stage
 * pulls past it too and lets the progress fall back to exactly 1 - the pose
 * a refresh pins. Ending at 0 in one step would show a drop a release does
 * not have, and ending at 1 without passing through the overshoot would hide
 * the one moment the pull is most satisfying.
 *
 * The refresh flag is raised *before* that settle, not after it. It is what
 * swaps the figure from its still branch to its spinning one, and raising it
 * after the spring meant the release played out on a figure that had not
 * started moving and then snapped into the spin.
 *
 * Under [MotionStyle.INSTANT] there is no travel to show, so the stage steps
 * through the poses at a readable pace instead of pretending a spring ran -
 * the same still answer the loading indicator gives that style.
 */
@Composable
internal fun RefreshAnimationPreview(
    style: RefreshAnimationStyle,
    run: Int,
    onReplayRequest: () -> Unit,
    customGifScale: Float? = null,
    /**
     * The GIF selection the stage should play, as a replay key.
     *
     * Picking a GIF while the style is already CUSTOM_GIF changes only the
     * selection, not the style the effect was keyed on, so a replay fired at
     * tap time started on the previous figure and nothing restarted it when
     * the new selection landed. Keying the effect on the selection too makes
     * the landing itself the replay.
     */
    gifSelection: RefreshGifSelection? = null
) {
    val pull = remember(style) { Animatable(0f) }
    var refreshing by remember(style) { mutableStateOf(false) }
    val resumed = rememberIsResumed()
    val instant = ExpressiveMotion.speed == MotionStyle.INSTANT

    LaunchedEffect(style, run, resumed, instant, gifSelection) {
        if (!resumed) return@LaunchedEffect
        // No `finally` resetting the driver: this effect is cancelled either
        // when the card leaves the composition - whose state dies with it -
        // or when style, run, resumed or the motion style changes, and every
        // one of those starts the next effect at the snapTo below. A suspending
        // `snapTo` in a `finally` would be called on a coroutine that is already
        // cancelled and throw instead of tidying anything.
        refreshing = false
        pull.snapTo(0f)
        if (instant) {
            delay(PREVIEW_REST_MILLIS)
            pull.snapTo(1f)
            refreshing = true
            delay(PREVIEW_REFRESH_MILLIS)
            refreshing = false
            pull.snapTo(0f)
        } else {
            // Pull past the threshold, the way a finger leaves it.
            pull.animateTo(1f + PREVIEW_OVERSHOOT, ExpressiveMotion.DefaultSpatial)
            // The release: the figure starts its spin, and the pill springs
            // back to the threshold the refresh holds.
            refreshing = true
            pull.animateTo(1f, ExpressiveMotion.FastSpatial)
            delay(PREVIEW_REFRESH_MILLIS)
            refreshing = false
            pull.animateTo(0f, ExpressiveMotion.DefaultSpatial)
        }
    }

    // The real indicator at its real size: the ride the reader watches here
    // is the ride their lists give them.
    val skeleton = MaterialTheme.colorScheme.surfaceContainerHighest
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClickLabel = "Replay the ${style.displayName} preview") {
                onReplayRequest()
            }
            .testTag("refresh_animation_preview")
    ) {
        Column(
            // The parked pill's travel plus a margin: at progress 0 the pill
            // is translated up by its own height, so the stage has to start a
            // travel below the card's first row for it to stay inside the card.
            modifier = Modifier.padding(
                start = 16.dp,
                end = 16.dp,
                top = INDICATOR_TRAVEL + PREVIEW_TOP_MARGIN,
                bottom = 14.dp
            ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("refresh_animation_stage"),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // The gap the pill covers at the threshold, so the pill
                    // never sits on top of a skeleton row it has not caught
                    // up with. It also gives the stage its height: the pill
                    // is a child of the box, cannot be taller than the rows
                    // below it, and so cannot clip the overshoot.
                    Spacer(modifier = Modifier.height(INDICATOR_TRAVEL))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .height(12.dp)
                            .clip(ExpressiveShapes.pill)
                            .background(skeleton)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.52f)
                            .height(12.dp)
                            .clip(ExpressiveShapes.pill)
                            .background(skeleton)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Tap to watch ${style.displayName} again — " +
                                "this is the pill every list pulls",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                // Last, so the pill draws over the rows the way an indicator
                // draws over a list, and aligned to the box's top - where the
                // pill rests at progress 1. No translation of our own: the
                // indicator already moves itself by its travel fraction.
                RefreshIndicator(
                    style = style,
                    progress = { pull.value },
                    isRefreshing = refreshing,
                    travel = INDICATOR_TRAVEL,
                    customGifScale = customGifScale,
                    modifier = Modifier.testTag("refresh_animation_pill")
                )
            }
        }
    }
}

/** How far past the threshold the stage's finger goes before it lets go. */
private const val PREVIEW_OVERSHOOT = 0.22f

private val PREVIEW_TOP_MARGIN = 8.dp
private const val PREVIEW_REST_MILLIS = 350L
private const val PREVIEW_REFRESH_MILLIS = 1_250L
