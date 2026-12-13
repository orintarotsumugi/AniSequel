package com.anisequel.ui.components.refresh

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/**
 * Holds the pull that was made while a refresh was already running, and
 * hands it back once that refresh settles.
 *
 * The queue lives in the container; the replay has to run in a
 * `LaunchedEffect`, so this is the seam. An effect rather than a frame-loop
 * because it is one transition per refresh, not per frame.
 */
@Composable
internal fun RefreshPullReplay(
    queuedPulls: Int,
    isRefreshing: Boolean,
    onReplay: () -> Unit
) {
    val latestOnReplay by rememberUpdatedState(onReplay)
    val queued = queuedPulls > 0
    LaunchedEffect(queued, isRefreshing) {
        // Both halves matter. Without the queued pull there is nothing to
        // replay; without the settle, replaying would fire a second request
        // on top of the running one - exactly what the box refuses to do.
        if (queued && !isRefreshing) latestOnReplay()
    }
}
