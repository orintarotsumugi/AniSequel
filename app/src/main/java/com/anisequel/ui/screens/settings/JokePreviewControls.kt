package com.anisequel.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.JokePreferences
import com.anisequel.domain.jokes.JokeSettings
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.JokePreviewBus
import com.anisequel.ui.components.expressive.ExpressiveMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The Settings hub's preview and reset pair, split out of the joke tab so that
 * file stays under the project's size ceiling.
 *
 * The preview deliberately ignores the master switch and page scope: a reader
 * deciding whether to enable jokes must be able to see the pill they are
 * choosing. Reset keeps saved lines because those are the reader's collection
 * rather than a setting, and the copy says so.
 */
@Composable
internal fun PreviewAndReset(
    settings: JokeSettings,
    scope: CoroutineScope,
    preferences: JokePreferences
) {
    SettingsButton(
        text = "Preview a joke",
        onClick = { JokePreviewBus.requestPreview() },
        icon = AppVectorIcons.Comment,
        variant = SettingsButtonVariant.Tonal,
        fillWidth = true,
        testTag = "joke_preview_button"
    )
    Text(
        text = "The preview uses the edge, dwell and tones above, even while jokes are off. " +
            "A golden draw keeps its longer 20-second time.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp)
    )

    // Same entry as the Theme and Library reset rows: the pair appears with a
    // spring expansion instead of shoving the page's footer down on one frame.
    AnimatedVisibility(
        visible = settings != JokeSettings(),
        enter = fadeIn(animationSpec = ExpressiveMotion.FastEffects) +
            expandVertically(animationSpec = ExpressiveMotion.FastSpatialSize),
        exit = fadeOut(animationSpec = ExpressiveMotion.FastEffects) +
            shrinkVertically(animationSpec = ExpressiveMotion.FastSpatialSize)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SettingsButton(
                text = "Reset joke settings",
                onClick = { scope.launch { preferences.reset() } },
                icon = AppVectorIcons.Restore,
                variant = SettingsButtonVariant.Outlined,
                fillWidth = true,
                testTag = "reset_jokes_button"
            )
            Text(
                text = "Saved lines are kept: they are yours, not a setting.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}
