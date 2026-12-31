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
import com.anisequel.domain.ui.ProgressBarStyle
import com.anisequel.ui.theme.LocalProgressBarStyle
import com.anisequel.ui.theme.LocalSetProgressBarStyle
import com.anisequel.ui.theme.LocalSetWatchOrderEnabled
import com.anisequel.ui.theme.LocalWatchOrderEnabled

/**
 * The title page's appearance editor, opened over the page it edits.
 *
 * Kept out of the page itself because it is the one overlay whose job is not the
 * page: every chip writes a preference the page reads straight back, so the sheet
 * behind the overlay is the live preview rather than a copy of it. That also keeps
 * the preference writes out of a function that is already the page's whole
 * composition. The progress-bar style is the one shared interface preference in
 * this editor; it still writes through the app-wide setter so the picker inside
 * a progress card and this editor stay on the same value.
 */
@Composable
internal fun DetailAppearanceLayer(
    media: MediaNode,
    preferences: ThemePreferences,
    settings: ThemeSettings,
    onClose: () -> Unit
) {
    val showWatchOrder = LocalWatchOrderEnabled.current
    val setWatchOrderEnabled = LocalSetWatchOrderEnabled.current
    val progressStyle = LocalProgressBarStyle.current
    val setProgressBarStyle = LocalSetProgressBarStyle.current
    InfoAppearanceEditor(
        media = media,
        source = settings.infoBackdropSource,
        blur = settings.infoBackdropBlur,
        tint = settings.infoBackdropTint,
        progressStyle = progressStyle,
        showWatchTime = settings.showInfoWatchTime,
        showWatchOrder = showWatchOrder,
        onSelectSource = { chosen ->
            preferences.writeInfoAppearance(source = chosen)
        },
        onSelectBlur = { chosen ->
            preferences.writeInfoAppearance(blur = chosen)
        },
        onSelectTint = { chosen ->
            preferences.writeInfoAppearance(tint = chosen)
        },
        onSelectProgressStyle = setProgressBarStyle,
        onShowWatchTimeChange = { show ->
            preferences.writeInfoAppearance(showWatchTime = show)
        },
        onShowWatchOrderChange = { shown ->
            setWatchOrderEnabled(shown)
        },
        onReset = {
            preferences.writeInfoAppearance(
                source = InfoBackdropSource.DEFAULT,
                blur = InfoBackdropBlur.DEFAULT,
                tint = InfoBackdropTint.DEFAULT,
                showWatchTime = true
            )
            setWatchOrderEnabled(true)
            setProgressBarStyle(ProgressBarStyle.DEFAULT)
        },
        onClose = onClose,
        modifier = Modifier.fillMaxSize()
    )
}