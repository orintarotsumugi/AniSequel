package com.anisequel.ui.components.seasonal

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.anisequel.ui.components.rememberIsResumed

/**
 * The screen's refresh-rate facts, kept fresh while the app is open.
 *
 * The active rate is a system setting and the panel's mode list can change when
 * the system switches modes - including when this app asks for the high
 * frame-rate category after the reader picks Auto or a cap. A value cached once
 * at first composition went stale: the reader picked Auto or 120, the window
 * changed mode, and the cached reading kept resolving the old rate until the app
 * was restarted. Re-read on resume and on every display change, so the
 * frame-rate pills and the sky both follow the panel that is actually running.
 */
@Composable
fun rememberSeasonalScreen(): SeasonalScreen {
    val context = LocalContext.current
    val resumed = rememberIsResumed()
    var screen by remember { mutableStateOf(detectSeasonalScreen(context)) }

    LaunchedEffect(resumed) {
        screen = detectSeasonalScreen(context)
    }

    DisposableEffect(context) {
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                screen = detectSeasonalScreen(context)
            }
        }
        displayManager?.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        onDispose {
            displayManager?.unregisterDisplayListener(listener)
        }
    }

    return screen
}
