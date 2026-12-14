package com.anisequel.ui.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.launch

/**
 * The state for a sheet that opens to full height without stopping half-way.
 *
 * ## Why this exists as a function
 *
 * Material3 moved the bottom sheet onto `SheetState` and replaced
 * `rememberModalBottomSheetState(skipPartiallyExpanded = true)` with
 * `rememberBottomSheetState`, where the same instruction is no longer a boolean about one
 * stop but *the set of stops the sheet may settle in* - `Hidden` and `Expanded`, with
 * `PartiallyExpanded` left out. Every sheet in this app wants exactly that set: they are
 * all opened by a tap on a card or a filter chip, they all measure their own content, and
 * a half-open stop is a scrollable area with a clipped bottom row, which is the one thing
 * [rememberSheetFlingGuard] exists to keep from fighting. Ten call sites is also ten
 * chances to spell `setOf(...)` slightly differently, and a sheet that silently gains a
 * partial stop looks like a layout bug rather than a state bug.
 *
 * ## Why the initial value is `Hidden`
 *
 * A modal sheet's composable is entered and left with the flag that opens it, so the state
 * is what the open and dismiss animations run against - there is no resting half-state to
 * start in. `Hidden` is also what the deprecated helper passed, so this changes nothing
 * about the first frame: the sheet still animates up from off-screen, it does not appear
 * already settled and then jump.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun rememberFullHeightSheetState(): SheetState = rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
)

/**
 * The dismissal a boolean-gated sheet host should wire to its sheet's close actions.
 *
 * ## Why a swipe already worked and an Apply button did not
 *
 * A `ModalBottomSheet` animates its own exit only while it stays composed and its
 * state travels to [SheetValue.Hidden] - which is what a swipe or a scrim tap does
 * before `onDismissRequest` fires. Every host in this app instead gates the sheet on a
 * boolean (`if (filterOpen) { … }`), and the programmatic closes - Apply, a close
 * glyph, a successful post - just flipped that boolean. The sheet left composition on
 * that frame, window and all, so the reader saw the sheet cut to the page underneath
 * with no exit at all: the one motion in the app that was a teleport. Routing those
 * closes through [SheetState.hide] first, and only then flipping the boolean, gives
 * every path the same exit the swipe already had.
 *
 * ## Why this guards, and why the guard resets before the callback
 *
 * A double tap on Apply used to flip the boolean twice (harmless, because `false`
 * twice is `false`); against an animation it would launch two hides. The guard makes
 * the second tap a no-op while the first is still travelling. It resets *before*
 * [onDismissed] runs, not after: the callback unmounts the sheet, and a guard left set
 * would still be set when the same host reopened the sheet an hour later and silently
 * refused to close it.
 *
 * The swipe path funnels through here too when a host wires one callback to both
 * `onDismissRequest` and its buttons, so the already-hidden check matters:
 * Material has finished the exit by the time it asks, and re-hiding would only replay
 * nothing for a frame. That check reads *both* values: the settled value still
 * says Hidden while the opening animation is travelling (it flips only when
 * the sheet lands), so checking only `currentValue` skipped the hide for a
 * close tapped during the entrance and unmounted the sheet mid-open; and the
 * target alone says Hidden while a swipe settle is still travelling down, so
 * checking only it skipped the hide for a button tapped during that settle
 * and unmounted likewise. Either value non-Hidden means the sheet is
 * visibly somewhere and must be asked to leave. A hide that fails for any
 * reason - cancelled by the host leaving composition, or refused by the
 * sheet state - still reports the dismissal: the sheet is going away either
 * way, and swallowing the callback would leave the host's boolean claiming a
 * sheet that is no longer there (and the guard latched, refusing every
 * later dismissal too).
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun rememberSheetDismissal(
    sheetState: SheetState,
    onDismissed: () -> Unit
): () -> Unit {
    val scope = rememberCoroutineScope()
    val currentOnDismissed by rememberUpdatedState(onDismissed)
    val hiding = remember(sheetState) { mutableStateOf(false) }
    return remember(sheetState, scope) {
        {
            if (!hiding.value) {
                hiding.value = true
                scope.launch {
                    try {
                        if (sheetState.currentValue != SheetValue.Hidden ||
                            sheetState.targetValue != SheetValue.Hidden
                        ) {
                            sheetState.hide()
                        }
                    } catch (_: Exception) {
                        // The host left composition mid-hide, or the sheet state
                        // refused the animation. Either way the sheet is going
                        // away; fall through and report, and reset the guard.
                    }
                    hiding.value = false
                    currentOnDismissed()
                }
            }
        }
    }
}
