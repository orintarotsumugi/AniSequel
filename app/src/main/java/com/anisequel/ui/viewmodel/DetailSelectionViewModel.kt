package com.anisequel.ui.viewmodel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.anisequel.data.model.MediaNode

/**
 * The title a destination has open in the detail sheet.
 *
 * The sheet is a Dialog owned by whichever screen opened it, and the friends row
 * on that sheet pushes a *profile route* over the screen. Passing a destination
 * through `NavHost` disposes the covered composition, and the host's selected
 * title used to be plain `remember` state: backing out of the profile recreated
 * the host with no selection and dropped the reader on Home instead of the
 * anime or manga they were reading. The destination's `NavBackStackEntry` stays
 * on the back stack while the profile is above it, so a ViewModel scoped to that
 * entry keeps the selected [MediaNode] alive for the round trip - and survives a
 * rotation for free, without putting the whole node in a saved-state Bundle.
 */
class DetailSelectionViewModel : ViewModel() {
    private val selections = mutableMapOf<Any?, MutableState<MediaNode?>>()

    fun stateFor(key: Any?): MutableState<MediaNode?> =
        selections.getOrPut(key) { mutableStateOf(null) }
}

/**
 * The host screen's selected title, retained across navigation to a pushed route.
 *
 * Pass a [key] when one destination can show titles for different subjects (the
 * studio page keys by studio id): changing the key starts with a clean selection,
 * matching the `remember(key)` this replaces. Do not hold this in a screen that
 * is not a navigation destination - an Activity-scoped ViewModel would outlive
 * the screen and reopen a title on the next visit.
 */
@Composable
fun rememberDetailSelection(key: Any? = Unit): MutableState<MediaNode?> {
    val viewModel: DetailSelectionViewModel = viewModel()
    return remember(viewModel, key) { viewModel.stateFor(key) }
}
