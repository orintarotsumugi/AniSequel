package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.anisequel.data.model.MediaNode
import com.anisequel.data.repository.InfoBackdropBlur
import com.anisequel.data.repository.InfoBackdropSource
import com.anisequel.data.repository.InfoBackdropTint
import com.anisequel.data.repository.ThemePreferences
import com.anisequel.data.repository.ThemeSettings
import com.anisequel.ui.theme.LocalSetWatchOrderEnabled
import com.anisequel.ui.theme.LocalWatchOrderEnabled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The title page's appearance editor, opened over the page it edits.
 *
 * Kept out of the page itself because it is the one overlay whose job is not the
 * page: every chip writes a preference the page reads straight back, so the sheet
 * behind the overlay is the live preview rather than a copy of it. That also keeps
 * five preference writes out of a function that is already the page's whole
 * composition.
 */
@Composable
internal fun DetailAppearanceLayer(
    media: MediaNode,
    preferences: ThemePreferences,
    settings: ThemeSettings,
    scope: CoroutineScope,
    onClose: () -> Unit
) {
    // The watch-order switch is a page preference, not an appearance one, but
    // this is the surface the reader opens to change what the page draws. It
    // reads and writes the same composition local the capsule used to own, so
    // the franchise card and the bottom bar answer the flip in the same frame.
    val watchOrderEnabled = LocalWatchOrderEnabled.current
    val setWatchOrderEnabled = LocalSetWatchOrderEnabled.current
    InfoAppearanceEditor(
        media = media,
        source = settings.infoBackdropSource,
        blur = settings.infoBackdropBlur,
        tint = settings.infoBackdropTint,
        showWatchTime = settings.showInfoWatchTime,
        onSelectSource = { chosen ->
            scope.launch { preferences.setInfoBackdropSource(chosen) }
        },
        onSelectBlur = { chosen ->
            scope.launch { preferences.setInfoBackdropBlur(chosen) }
        },
        onSelectTint = { chosen ->
            scope.launch { preferences.setInfoBackdropTint(chosen) }
        },
        onShowWatchTimeChange = { show ->
            scope.launch { preferences.setShowInfoWatchTime(show) }
        },
        watchOrderEnabled = watchOrderEnabled,
        onWatchOrderEnabledChange = setWatchOrderEnabled,
        onReset = {
            scope.launch {
                preferences.setInfoBackdropSource(InfoBackdropSource.DEFAULT)
                preferences.setInfoBackdropBlur(InfoBackdropBlur.DEFAULT)
                preferences.setInfoBackdropTint(InfoBackdropTint.DEFAULT)
                preferences.setShowInfoWatchTime(true)
            }
        },
        onClose = onClose,
        modifier = Modifier.fillMaxSize()
    )
}