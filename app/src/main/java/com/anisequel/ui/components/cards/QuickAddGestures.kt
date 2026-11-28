package com.anisequel.ui.components.cards

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import com.anisequel.ui.components.expressive.ExpressiveMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Tap to plan, hold to watch, swipe sideways for watching too.
 *
 * ## Why this is its own file
 *
 * It is the gesture half of `QuickAddPlanningButton`, and the two halves change for
 * different reasons: the button's face is layout and colour, this is pointer handling
 * and the hold's clock. The button file was over the project's size ceiling with both
 * in it, and every fix to the gestures landed in a 700-line file whose other subject
 * was what a card looks like.
 *
 * ## The state that is not composition state
 *
 * `holdJob` and the "a hold already committed" flag live here, inside the pointer
 * coroutine, rather than in composition: no frame reads either one. The flag is not
 * cosmetic - the hold handler snaps the fill back to 0f when it completes, so without
 * it the release after a completed hold looks like a quick tap and the same title gets
 * written to Planning immediately after Watching.
 *
 * ## Keyed on the title
 *
 * Both pointer loops are keyed on `mediaId` as well as on their own settings. The
 * callbacks arrive through `rememberUpdatedState` at the call site, but a block that
 * survives a different title also keeps its drag and hold state; restarting here is
 * what makes a recycled row start the gesture it is showing rather than the one it
 * used to show.
 */
internal fun Modifier.quickAddGestures(
    mediaId: Int,
    holdEnabled: Boolean,
    swipeEnabled: Boolean,
    holdDurationMs: Long,
    swipeThresholdPx: Float,
    holdProgress: Animatable<Float, AnimationVector1D>,
    dragOffset: Animatable<Float, AnimationVector1D>,
    haptic: HapticFeedback,
    coroutineScope: CoroutineScope,
    onHoldingChange: (Boolean) -> Unit,
    onAddToPlanning: () -> Unit,
    onAddToWatching: () -> Unit
): Modifier {
    // The two gestures are installed independently, and the hold's whole clock
    // lives inside the pointer coroutine that owns it.
    //
    // It used to open with `if (!holdEnabled) return this`, so a reader who
    // switched the hold off - or a card that passes `holdEnabled = false` while a
    // write is in flight - lost the swipe as well. The setting says "one tap adds,
    // a hold does not"; the early return turned two settings into one switch.
    //
    // The hold job was also launched into the *screen's* scope. A pointer gesture
    // that is cancelled - the row reused for another title, the page left, the
    // hold duration changed under it - cancels this coroutine but not one started
    // somewhere else, so the three-second clock outlived the gesture and then
    // fired `onAddToWatching()` for a title the reader had already left, or a row
    // that no longer showed it. And because cancellation is not a release,
    // `tryAwaitRelease` threw before `onHoldingChange(false)` ran: the button stayed
    // at its pressed scale with the fill frozen at whatever fraction it had
    // reached, and only a fresh press cleared it.
    val tapAndHold = if (!holdEnabled) {
        Modifier
    } else {
        Modifier.pointerInput(mediaId, holdDurationMs) {
            // Named in full because this function's own `coroutineScope`
            // parameter shadows the builder that creates a scope here.
            kotlinx.coroutines.coroutineScope {
                var holdJob: Job? = null
                // The release's settle, tracked for the same reason the hold is:
                // an `animateTo(0f)` still queued from the last tap would take the
                // mutex *after* the next press had started its fill, cancel it and
                // throw the progress back to zero under the finger.
                var settleJob: Job? = null
                var holdCommitted = false
                try {
                    detectTapGestures(
                        onPress = {
                            onHoldingChange(true)
                            holdCommitted = false
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                            holdJob?.cancel()
                            settleJob?.cancel()
                            holdJob = launch {
                                holdProgress.snapTo(0f)
                                holdProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(
                                        durationMillis = holdDurationMs.toInt(),
                                        easing = LinearEasing
                                    )
                                )
                                // Hold reached 100% -> Trigger watching!
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onHoldingChange(false)
                                holdCommitted = true
                                onAddToWatching()
                                holdProgress.snapTo(0f)
                            }

                            val released = tryAwaitRelease()

                            if (released) {
                                // User released before hold finished
                                val elapsedFraction = holdProgress.value
                                holdJob?.cancel()
                                settleJob?.cancel()
                                settleJob = launch {
                                    holdProgress.animateTo(0f, ExpressiveMotion.FastEffects)
                                }

                                // Quick tap -> Add to Planning. Only when the hold did not
                                // already commit: see `holdCommitted` above.
                                if (elapsedFraction < 0.25f && !holdCommitted) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onAddToPlanning()
                                }
                            } else {
                                holdJob?.cancel()
                                holdProgress.snapTo(0f)
                            }
                            onHoldingChange(false)
                        }
                    )
                } finally {
                    // The gesture ended without its release - cancellation, or the
                    // node leaving composition. Cancelling the hold here is what
                    // stops a committed tap from arriving after the row is gone;
                    // answering the press state is what stops the button being
                    // drawn pressed forever.
                    holdJob?.cancel()
                    onHoldingChange(false)
                }
            }
        }
    }

    val swipe = if (swipeEnabled) {
        Modifier.pointerInput(mediaId) {
            // The snaps of this gesture, so the settle can end them.
            //
            // Each drag event used to `launch { snapTo(...) }` into the screen's
            // scope and the settle launched into the same scope after it, so both
            // fought over `Animatable`'s mutator: a snap still queued when the
            // finger left could start *after* `animateTo(0f)` had begun, cancel the
            // settle and throw the fill back out. The bar was seen to jump right and
            // then slide left on a cancelled swipe. The queue is cancelled here
            // before the settle exists, so no snap outlives its own gesture.
            val pendingSnaps = ArrayDeque<Job>()
            var dragTarget = 0f
            detectDragGestures(
                onDragStart = { dragTarget = 0f },
                onDragEnd = {
                    pendingSnaps.forEach { it.cancel() }
                    pendingSnaps.clear()
                    coroutineScope.launch {
                        // Snap to the finger's last position before the spring: a
                        // cancelled trailing snap would otherwise leave the fill a
                        // few pixels short of where the reader let go.
                        dragOffset.snapTo(dragTarget)
                        if (dragTarget >= swipeThresholdPx) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAddToWatching()
                        }
                        // `FastEffects`, not `PressSpatial`: the settle must not
                        // overshoot. A bouncy spring on a horizontal offset travels
                        // past zero on the way back, so the fill slid a few dp to
                        // the left of its own clip and showed the container behind
                        // it for the last frames of every cancelled swipe.
                        dragOffset.animateTo(0f, ExpressiveMotion.FastEffects)
                    }
                },
                onDragCancel = {
                    pendingSnaps.forEach { it.cancel() }
                    pendingSnaps.clear()
                    coroutineScope.launch {
                        dragOffset.snapTo(dragTarget)
                        dragOffset.animateTo(0f, ExpressiveMotion.FastEffects)
                    }
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    dragTarget = (dragTarget + dragAmount.x)
                        .coerceIn(0f, swipeThresholdPx * 1.5f)
                    pendingSnaps.removeAll { it.isCompleted }
                    pendingSnaps.addLast(
                        coroutineScope.launch { dragOffset.snapTo(dragTarget) }
                    )
                }
            )
        }
    } else {
        Modifier
    }

    return this.then(tapAndHold).then(swipe)
}
