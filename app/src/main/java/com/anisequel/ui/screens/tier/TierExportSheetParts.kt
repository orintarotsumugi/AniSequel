package com.anisequel.ui.screens.tier

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.domain.tier.TierExportTheme
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.WavyProgressBar
import kotlin.math.roundToInt

/**
 * The export sheet's read-only summaries and empty/error states, split out of
 * `TierBoardExportSheet` so the sheet file stays under the 900-line ceiling
 * while the contract strings (Save, Share, name field, real preview) stay in
 * the sheet where the source tests pin them.
 */

/**
 * The sheet's opening: a board mark, the promise, and three compact pills that
 * say what is about to be made. The pills are informational, not controls, so
 * they stay out of the accessibility focus order.
 */
@Composable
internal fun TierExportIntro(
    titleCount: Int,
    format: TierExportFormat,
    theme: TierExportTheme
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppVectorIcons.TierBoard,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Export tier list",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Every tier and ranked poster in one file, not just what " +
                    "fits on screen. Filters and board settings are kept.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    Spacer(modifier = Modifier.height(12.dp))
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TierExportMetaPill(
            text = "$titleCount ${if (titleCount == 1) "title" else "titles"}",
            icon = AppVectorIcons.TierBoard
        )
        TierExportMetaPill(
            text = if (format == TierExportFormat.PNG) "PNG image" else "SVG vector",
            icon = if (format == TierExportFormat.PNG) {
                AppVectorIcons.Export
            } else {
                AppVectorIcons.TextCode
            }
        )
        TierExportMetaPill(
            text = theme.displayName,
            icon = AppVectorIcons.SectionAppearance
        )
    }
}

@Composable
private fun TierExportMetaPill(text: String, icon: ImageVector) {
    Row(
        modifier = Modifier
            .clip(ExpressiveShapes.pill)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * One titled card of the export sheet. The icon tile and the title/supporting
 * pair are the same on every card so the long form reads as a sequence of
 * choices rather than a wall of chips.
 */
@Composable
internal fun TierExportSection(
    icon: ImageVector,
    title: String,
    supporting: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(ExpressiveShapes.ExtraLargeCorner)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f),
                shape = shape
            )
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(ExpressiveShapes.MediumCorner))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        content()
    }
}

/** The last failure, if there was one, in the sheet rather than in a snackbar. */
@Composable
internal fun TierExportError(message: String?) {
    if (message == null) return
    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
    )
}

/**
 * The render's progress, while it is running.
 *
 * A determinate wave rather than the button's spinner: the renderer knows exactly
 * how many tiles it has drawn, and "42%" is an answer where an indeterminate bar
 * is only an apology. The bar is the same width as the buttons below it, so the
 * sheet does not jump sideways when it appears.
 */
@Composable
internal fun TierExportProgress(progress: Float, format: TierExportFormat) {
    Spacer(modifier = Modifier.height(14.dp))
    Column(modifier = Modifier.testTag("tier_export_progress")) {
        WavyProgressBar(
            progress = { progress },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (format == TierExportFormat.SVG) {
                "Rendering the SVG... ${(progress * 100).roundToInt()}%"
            } else {
                "Rendering the image... ${(progress * 100).roundToInt()}%"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Why there is nothing to export - which depends on what the filters, the
 * library and the ranking each did.
 *
 * The cases are tried in the order that makes the previous one impossible:
 * nothing ranked; every placement filtered out; the library itself empty (the
 * shapes are still loading); otherwise the ranked titles are not in the library
 * any more - possibly some of them merely filtered out on top of that.
 */
@Composable
internal fun TierExportEmptyHint(
    ranked: Int,
    visibleRanked: Int,
    librarySize: Int
) {
    val scopeHidden = ranked > visibleRanked
    val message = when {
        ranked == 0 -> "Rank at least one title before exporting."
        visibleRanked == 0 ->
            "No ranked title is visible with the current filters. " +
                "Clear one to include it in the image."
        // The board keeps the slots for these placements - which is why the
        // assignment is not empty - but an export has no poster to draw for
        // them. With an empty library the titles have not arrived yet, and
        // "rank a title" would be advice to redo work that is already done.
        librarySize == 0 ->
            "Your library has not loaded yet, so there are no posters to draw. " +
                "The export will work once it does."
        scopeHidden ->
            "Some ranked titles are hidden by the current filters, and the rest " +
                "are no longer in your library. Clear a filter to check."
        else ->
            "The ranked titles are no longer in your library, so there are no " +
                "posters to draw. Rank a title you still have."
    }
    Spacer(modifier = Modifier.height(20.dp))
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
