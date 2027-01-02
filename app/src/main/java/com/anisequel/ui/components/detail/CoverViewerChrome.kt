package com.anisequel.ui.components.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.formatLabel
import com.anisequel.data.model.statusLabel
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.theme.LocalImmersiveMode
import com.anisequel.ui.theme.immersiveDisplayInsets

/**
 * The viewer's fixed furniture: the header row, the format chips, the save and
 * close controls.
 *
 * Split from `FullScreenCoverViewer` because it is the half that never touches
 * the zoom, the pager or the entrance geometry. It reads the *state* the viewer
 * owns - which source, which page, whether a save is in flight - and draws it;
 * that is a different reason to change from the window choreography next door.
 *
 * It also owns its own top edge: the gradient that keeps white-on-artwork legible
 * and the insets that keep the buttons off a cutout. The viewer below it no longer
 * pads the whole window, because the artwork is meant to run to the corners - so
 * the clearance has to live on the chrome that needs it.
 *
 * A save's lifecycle lives here too, because the button's glyph is its whole
 * acknowledgement: making the enum public to another package would invite a
 * second reader of a state that has exactly one display.
 */

/** The viewer's header: what the artwork is, and the two ways out of it. */
@Composable
internal fun CoverViewerHeader(
    media: MediaNode,
    saveState: CoverSaveState,
    source: CoverSource?,
    currentPage: Int,
    onDismiss: () -> Unit,
    startSave: () -> Unit
) {
    val imageCount = source?.images?.size ?: 0
    val onScreen = source?.images?.getOrNull(currentPage) != null
    Box(
        modifier = Modifier
            .fillMaxWidth()
            // Painted before the insets below, so the wash reaches the top edge of
            // the display and the status bar has something to sit on - a gradient
            // that started below the bar would leave the artwork bare exactly where
            // the clock is.
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.62f),
                    1f to Color.Transparent
                )
            )
            // With the bars hidden (and this window edge to edge, see the dialog's
            // `decorFitsSystemWindows`), `statusBarsPadding()` is zero and the
            // shared helper restores the cutout and a little breathing room; with
            // them showing, the real inset is what keeps the row clear of the clock.
            .then(Modifier.immersiveDisplayInsets(LocalImmersiveMode.current))
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        CoverViewerTopBar(
            media = media,
            canSave = onScreen,
            saveState = saveState,
            pageLabel = if (imageCount > 1) {
                "${currentPage + 1} / $imageCount"
            } else {
                null
            },
            // The overlay this render was actually drawn with, when there is one.
            // It replaces the hard-coded "HD" chip that used to sit here: that was
            // a promise nothing in the source list made - an AniList cover is as
            // large as AniList serves it - and it renamed a fact the sheet already
            // knew into a badge. A btttr page has a real variant to name, so the
            // chip is shown only when there is one.
            variantLabel = source?.images?.getOrNull(currentPage)?.variant,
            onSave = {
                if (onScreen && saveState != CoverSaveState.SAVING) startSave()
            },
            onDismiss = onDismiss
        )
    }
}

/**
 * The header's own row: the format chip, the counter, save and close.
 *
 * Presentation only - [CoverViewerHeader] above it decides *what* the counter says
 * and *whether* a save may run, so this file's rule holds: the row draws what it
 * is handed.
 */
@Composable
private fun CoverViewerTopBar(
    media: MediaNode,
    canSave: Boolean,
    saveState: CoverSaveState,
    /** "2 / 4" while a multi-image gallery is selected, null for a single image. */
    pageLabel: String?,
    /** The btttr overlay on screen, or null for an AniList/LiveChart image. */
    variantLabel: String?,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    // One centred row with three anchored groups rather than a `SpaceBetween`
    // row: the counter is the only thing in the header whose position carries
    // meaning, and in a two-child row it drifted with the width of the format
    // chip - which is exactly the off-centre pill that was reported.
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.align(Alignment.CenterStart),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Glass, like the controls on the other side, rather than a saturated
            // scheme pill: the header sits on the artwork, and a bright container
            // was the loudest thing on a screen whose subject is the picture.
            Surface(
                shape = ExpressiveShapes.pill,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.78f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 4.dp
            ) {
                Text(
                    text = "${media.formatLabel} · ${media.statusLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                )
            }
            if (variantLabel != null) {
                Surface(
                    shape = ExpressiveShapes.pill,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    tonalElevation = 2.dp
                ) {
                    Text(
                        text = variantLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (pageLabel != null) {
            // `surfaceContainerHighest` on `onSurface` rather than black glass
            // with white text: both roles come from the scheme, so the counter is
            // readable in the light theme without a second hard-coded pair, and
            // it follows a wallpaper or a retained cover tint. The alpha keeps the
            // artwork visible through it over a bright banner.
            Surface(
                shape = ExpressiveShapes.pill,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.88f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.Center)
                    .testTag("cover_page_counter")
            ) {
                Text(
                    text = pageLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // The two round controls share one container role, so the save and the
        // close cannot drift into two different shades of glass. `onSurface`
        // content rather than white: over a pale banner, white-on-white was the
        // pair that disappeared.
        val buttonContainer = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.78f)
        val buttonContent = MaterialTheme.colorScheme.onSurface
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canSave) {
                IconButton(
                    onClick = onSave,
                    enabled = saveState != CoverSaveState.SAVING,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("cover_save_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(buttonContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        SaveButtonIcon(saveState, tint = buttonContent)
                    }
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(buttonContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Close,
                        contentDescription = "Close full screen",
                        tint = buttonContent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

/** The save button's glyph: the whole acknowledgement for one save. */
@Composable
private fun SaveButtonIcon(state: CoverSaveState, tint: Color) {
    when (state) {
        CoverSaveState.SAVING -> ExpressiveLoadingIndicator(
            modifier = Modifier.size(18.dp),
            color = tint
        )
        CoverSaveState.SAVED -> Icon(
            imageVector = AppVectorIcons.CheckCircle,
            contentDescription = "Cover saved to your gallery",
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        CoverSaveState.FAILED -> Icon(
            imageVector = AppVectorIcons.Warning,
            contentDescription = "Couldn't save the cover",
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        CoverSaveState.IDLE -> Icon(
            imageVector = AppVectorIcons.Download,
            contentDescription = "Save cover to your gallery",
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

/** One save's lifecycle: the button's glyph is the whole acknowledgement. */
internal enum class CoverSaveState { IDLE, SAVING, SAVED, FAILED }
