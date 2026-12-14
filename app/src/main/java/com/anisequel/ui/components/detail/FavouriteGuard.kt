package com.anisequel.ui.components.detail

/**
 * "May this press start a write": the one rule the favourite toggle applies.
 *
 * Both conditions are read synchronously on the caller's thread, and the refusal is
 * synchronous - an unknown state is never inverted, and a press while a request is
 * out is dropped rather than queued.
 *
 * ## Why this is not private to the toggle
 *
 * `DetailFavouriteState` refuses on it, and `FavouriteToggleKernel` - the JVM copy
 * the unit tests press twice on one frame - asks the same function. A `runTest`
 * cannot reproduce the double-press window, because its `StandardTestDispatcher`
 * never runs a coroutine on the caller's thread; the kernel reproduces it without a
 * dispatcher, and sharing the rule is what keeps the kernel and the real class from
 * drifting.
 *
 * It lives beside the state that refuses on it, in `main`, because that class needs
 * it. It used to be declared in the test source set, which compiles against `main`
 * and not the other way round, so the app did not compile at all.
 */
internal fun favouriteGuard(inFlight: Boolean, serverSays: Boolean?): Boolean =
    !inFlight && serverSays != null
