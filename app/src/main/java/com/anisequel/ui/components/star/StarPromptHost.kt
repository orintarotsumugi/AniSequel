package com.anisequel.ui.components.star

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.repository.StarPromptPreferences
import com.anisequel.domain.usecase.STAR_PROMPT_USAGE_THRESHOLD_MS
import com.anisequel.domain.usecase.starPromptDue
import com.anisequel.ui.components.openExternalUrlOrCopy
import com.anisequel.ui.components.rememberIsResumed
import com.anisequel.ui.screens.settings.GITHUB_REPOSITORY_URL
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The "star AniSequel on GitHub" prompt, mounted once at the app root.
 *
 * ## When it appears
 *
 * After ten minutes of foreground use, counted across pauses within one launch:
 * the elapsed stretch is added whenever the app leaves the foreground, so a
 * reader who checks a notification and comes back does not restart the wait.
 * The timer is deliberately in composition memory, not on disk; leaving the
 * sheet with "Not now" means the ask may return on a later launch that reaches
 * ten minutes again, while "Never show again" writes [StarPromptPreferences]
 * and silences it across launches.
 *
 * ## Why [enabled] is a parameter
 *
 * The host is mounted under the app lock so its timer survives a lock round
 * trip, and a modal sheet is its own window that would draw over the lock
 * screen (or over an update drawer). The parent drops [enabled] while either
 * surface is up, and the sheet is not composed until it is true again.
 *
 * ## Starring counts as an answer
 *
 * Opening the repository is the reader doing what the prompt asked. The sheet
 * records that it has been answered so the next launch does not ask again;
 * "Not now" is the only path that leaves it eligible for a later launch.
 */
@Composable
fun StarPromptHost(
    preferences: StarPromptPreferences,
    enabled: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val resumed = rememberIsResumed()
    val dismissed by preferences.dismissed.collectAsStateWithLifecycle(initialValue = null)

    // Survives a rotation. The accumulated time is what makes a rotation
    // mid-wait harmless instead of starting the ten minutes over, and the
    // "asked this launch" flag keeps a dismissed sheet from reopening on the
    // next frame after the configuration change.
    var accumulatedMs by rememberSaveable { mutableLongStateOf(0L) }
    var promptedThisRun by rememberSaveable { mutableStateOf(false) }
    var showPrompt by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(enabled, resumed, dismissed, promptedThisRun) {
        if (!enabled || !resumed || dismissed != false || promptedThisRun) return@LaunchedEffect

        val remaining = STAR_PROMPT_USAGE_THRESHOLD_MS - accumulatedMs
        if (remaining > 0L) {
            val startedAt = SystemClock.elapsedRealtime()
            try {
                delay(remaining)
            } finally {
                // Runs on completion, on pause and on cancellation. Adding the
                // elapsed stretch here is what lets a pause and resume continue
                // from the same total instead of resetting the wait.
                accumulatedMs += (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0L)
            }
        }

        if (starPromptDue(
                accumulatedForegroundMs = accumulatedMs,
                dismissedForGood = false,
                promptedThisRun = promptedThisRun
            )
        ) {
            promptedThisRun = true
            showPrompt = true
        }
    }

    if (showPrompt && enabled) {
        StarPromptSheet(
            onStar = {
                openExternalUrlOrCopy(context, GITHUB_REPOSITORY_URL)
                scope.launch { preferences.setDismissed(true) }
            },
            onNeverShowAgain = {
                scope.launch { preferences.setDismissed(true) }
            },
            onDismissed = { showPrompt = false }
        )
    }
}
