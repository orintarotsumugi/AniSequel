package com.anisequel.ui.components.star

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.anisequel.data.repository.StarPromptPreferences
import com.anisequel.ui.components.update.UpdateController
import com.anisequel.ui.components.update.UpdateUiState

/**
 * The app-root mount for the star request.
 *
 * Holds [StarPromptHost] behind the two surfaces that must outrank it. A modal
 * sheet is its own window, so the ask would draw over the app lock or over an
 * update drawer if it were left eligible while either is showing.
 *
 * The updater's state is read here rather than in MainActivity's content lambda
 * so a download progress tick recomposes only this tiny wrapper;
 * derivedStateOf reports a change only when the boolean itself flips.
 */
@Composable
fun StarPromptGate(
    updateController: UpdateController,
    locked: Boolean
) {
    val context = LocalContext.current
    val preferences = remember(context) { StarPromptPreferences(context) }
    val updateSurfaceShowing by remember(updateController) {
        derivedStateOf {
            when (updateController.state) {
                is UpdateUiState.Available,
                is UpdateUiState.Downloading,
                is UpdateUiState.ReadyToInstall,
                is UpdateUiState.NeedsInstallPermission -> true
                else -> false
            }
        }
    }
    StarPromptHost(
        preferences = preferences,
        enabled = !locked && !updateSurfaceShowing
    )
}
