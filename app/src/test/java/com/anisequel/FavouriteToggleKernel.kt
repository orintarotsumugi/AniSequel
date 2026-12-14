package com.anisequel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The press guard of `DetailFavouriteState`, with no Compose runtime in the way.
 *
 * ## Why a copy exists at all
 *
 * A unit test on the JVM cannot observe the one property this guard exists for.
 * `isBusy` used to be a snapshot state written only inside the request coroutine,
 * and a `launch` that starts on an immediate dispatcher - the main thread, which
 * every `rememberCoroutineScope()` uses - runs on the caller's thread: past the
 * request if it never suspends, and back out of its `finally` if it does. Two taps
 * on one frame then read `isBusy == false` twice and sent two writes, one favourite
 * and one unfavourite. `runTest` cannot reproduce it: its `StandardTestDispatcher`
 * never runs a coroutine on the caller's thread.
 *
 * Here the request is a plain suspend lambda, `launch` is the synchronous run the
 * test asks for, and the taps are two calls in a row - so the window is simply
 * "between the two calls", which is exactly the frame.
 *
 * It is a copy, so it is a test of the rule and not of the class: [favouriteGuard]
 * below is what both ask - the real class's call to it, and the fact that it reads
 * a field the press itself sets, are pinned by `FavouriteToggleTest` instead.
 */
internal class FavouriteToggleKernel {

    private var pending by mutableStateOf<Boolean?>(null)

    var isBusy by mutableStateOf(false)
        private set

    private var inFlight = false

    fun current(serverSays: Boolean?): Boolean? = pending ?: serverSays

    /**
     * Runs [request] on the calling thread, the way an immediate dispatcher runs a
     * launch that does not suspend.
     */
    fun toggle(
        serverSays: Boolean?,
        request: (Boolean) -> Result<Unit>,
        onError: (String) -> Unit = {}
    ) {
        if (!favouriteGuard(inFlight = inFlight, serverSays = current(serverSays))) return
        val target = !(current(serverSays) ?: return)
        pending = target
        isBusy = true
        inFlight = true
        try {
            request(target).onFailure { failure ->
                pending = null
                onError(failure.message ?: "Could not update your AniList favourites.")
            }
        } finally {
            inFlight = false
            isBusy = false
        }
    }
}

/**
 * "May this press start a write": the one rule the kernel, the real class and this
 * file's test share.
 *
 * Both conditions are read synchronously on the caller's thread, and the refusal is
 * synchronous - an unknown state is never inverted, and a press while a request is
 * out is dropped rather than queued.
 */
internal fun favouriteGuard(inFlight: Boolean, serverSays: Boolean?): Boolean =
    !inFlight && serverSays != null

// --------------------------------------------------------------------- guards

/**
 * The real class refuses on the field this fills, read from the caller's thread.
 *
 * The kernel above tests the rule on two presses it can run back to back. This pins
 * that `DetailFavouriteState` asks the same rule, with the same field, before it
 * creates the coroutine - not `isBusy`, which is a snapshot state and a read the
 * request itself invalidates. The test sets the field itself; only a press can set
 * it in the app, so setting it here is not a shortcut past the behaviour under test.
 */
fun DetailFavouriteState.pressedMeanwhile(): Boolean = this.inFlight
