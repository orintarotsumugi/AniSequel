package com.anisequel.ui.components.refresh

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.channels.Channel

/**
 * Offers a static body's drags to the pull-to-refresh container above it.
 *
 * ## The failure this fixes
 *
 * `PullToRefreshBox` claims a pull through nested scrolling, and a nested
 * scroll only exists if something inside the box is scrollable. The
 * Library's "Nothing in this list yet", its "Couldn't load this list" note
 * and its resolving skeleton are static - nothing dispatches a pull - so the
 * gesture was dead on exactly the states that most want a retry, next to a
 * Home screen where the same gesture works. That reads as the refresh being
 * broken rather than as three states missing a scroller.
 *
 * ## What it does
 *
 * Every drag frame is handed to a [NestedScrollDispatcher] as *available*
 * offset with nothing consumed - the shape a scroller pinned at its top
 * produces when the finger pulls down, and the same shape it produces with
 * a negative offset when the finger is pushed back up. The container's own
 * connection consumes it, moves the indicator, and keeps deciding the
 * threshold, the settle and the release. Nothing about the pull is
 * reimplemented here.
 *
 * ## It has to be applied *inside* the box
 *
 * The dispatcher talks to its nearest nested-scroll **ancestor**, and that
 * ancestor is found through the modifier node chain. Applied to the box's
 * own `modifier`, this would be an ancestor of the pull connection, and
 * every dispatched frame would travel past it to whatever scrolls the screen
 * behind - the pull would still do nothing. It goes on a wrapper around the
 * body, which is a descendant of the box, so the pull connection is the
 * nearest ancestor and hears the drag.
 *
 * ## Why it needs a connection of its own
 *
 * A [NestedScrollDispatcher] only learns its parent when it is attached with
 * `Modifier.nestedScroll(connection, dispatcher)`. Without that node the
 * dispatcher's parent is null and `dispatchPostScroll` quietly returns
 * `Offset.Zero`: the gesture would be read, forwarded into nowhere, and the
 * pull would stay dead with no error anywhere. The connection itself is a
 * no-op - this modifier is not a scroller, it only anchors the dispatcher.
 *
 * ## Where it must not go
 *
 * Only on a body that cannot scroll. A list dispatches a real nested scroll
 * of its own, and a second source beside it would count every pull twice.
 * The pointer handler is an ancestor of the box's nested-scroll modifier, so
 * a drag that the body's own gesture consumed never reaches it - the
 * list-shaped states are protected even if a host ever put this in front of
 * one by mistake.
 */
@Composable
fun Modifier.pullFromStaticBody(): Modifier {
    val dispatcher = remember { NestedScrollDispatcher() }
    val gestures = remember { Channel<PullGesture>(capacity = Channel.UNLIMITED) }

    // The gesture is read here and dispatched here rather than inside the
    // pointer callback: the release is a suspending call and the drag
    // callback is not one.
    LaunchedEffect(dispatcher) {
        for (gesture in gestures) {
            when (gesture) {
                is PullGesture.Drag -> dispatcher.dispatchPostScroll(
                    consumed = Offset.Zero,
                    available = Offset(0f, gesture.dy),
                    source = NestedScrollSource.UserInput
                )
                // The release. `PullToRefreshBox` decides on the pre-fling
                // pass whether the pull it has been shown passed its
                // threshold, and that call is what can fire `onRefresh`.
                PullGesture.End -> dispatcher.dispatchPreFling(Velocity.Zero)
            }
        }
    }

    return this
        .nestedScroll(connection = StaticBodyPullAnchor, dispatcher = dispatcher)
        .pointerInput(dispatcher) {
            detectVerticalDragGestures(
                onDragEnd = { gestures.trySend(PullGesture.End) },
                onDragCancel = { gestures.trySend(PullGesture.End) },
                onVerticalDrag = { _, dy ->
                    // Both directions, so a pull that is pushed back before
                    // the finger lifts is cancelled the way one on a real
                    // list is. Dropping the upward frames would leave the
                    // indicator at the far point the finger had reached
                    // and release it as a refresh the reader had withdrawn.
                    if (dy != 0f) gestures.trySend(PullGesture.Drag(dy))
                }
            )
        }
}

/** The no-op connection that anchors a [NestedScrollDispatcher] to the chain. */
private object StaticBodyPullAnchor : NestedScrollConnection

private sealed interface PullGesture {
    data class Drag(val dy: Float) : PullGesture
    data object End : PullGesture
}
