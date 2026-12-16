package com.anisequel.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.anisequel.domain.list.ListStatuses
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.theme.AniSequelTheme

/**
 * Harmonised list-status tones, matching the airing chips' rule: each state
 * carries its own container, not one neutral grey for every row.
 */
@Composable
internal fun libraryStatusTone(status: String?): Pair<Color, Color> {
    val scheme = MaterialTheme.colorScheme
    val statusColors = AniSequelTheme.statusColors
    return when (ListStatuses.normalize(status)) {
        ListStatuses.CURRENT,
        ListStatuses.REPEATING -> statusColors.successContainer to statusColors.onSuccessContainer
        ListStatuses.PLANNING -> statusColors.infoContainer to statusColors.onInfoContainer
        ListStatuses.PAUSED -> statusColors.warningContainer to statusColors.onWarningContainer
        ListStatuses.DROPPED -> scheme.errorContainer to scheme.onErrorContainer
        else -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
    }
}

/** A thin capsule progress track for a Library row. */
@Composable
internal fun LibraryProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(ExpressiveShapes.pill)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(3.dp)
                .clip(ExpressiveShapes.pill)
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}
