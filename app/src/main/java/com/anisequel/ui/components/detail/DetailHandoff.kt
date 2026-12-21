package com.anisequel.ui.components.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect

/**
 * Puts a title page's dialog away for the length of a pushed route, then brings
 * it back when the reader returns.
 *
 * ## Why not close the sheet
 *
 * `SequelDetailSheet` is a `Dialog`, so it is its own window. Pushing a studio,
 * the recommendation builder or a user profile behind it leaves the window in
 * front of the destination the reader just asked for. Closing the sheet first
 * fixes that window order and breaks Back: popping the pushed route lands on the
 * host with no title selected, so the reader is dropped on Home instead of the
 * Info page they came from.
 *
 * Keeping the selection and hiding only the window solves both halves. The
 * pushed route is visible while it is on top, and the host's retained selection
 * draws the same Info page again when the route is popped. The flag is cleared
 * in `LifecycleResumeEffect`, because the destination's back stack entry resumes
 * exactly when the pushed route leaves - the same signal the notification media
 * route has always used.
 */
@Stable
internal class DetailHandoff {
    var hidden by mutableStateOf(false)
        private set

    /** Hides the detail window before the caller pushes another route. */
    fun onNavigate() {
        hidden = true
    }

    internal fun clear() {
        hidden = false
    }
}

@Composable
internal fun rememberDetailHandoff(): DetailHandoff {
    val handoff = remember { DetailHandoff() }
    LifecycleResumeEffect(Unit) {
        handoff.clear()
        onPauseOrDispose { }
    }
    return handoff
}
