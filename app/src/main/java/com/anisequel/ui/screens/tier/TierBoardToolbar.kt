package com.anisequel.ui.screens.tier

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.rememberVerdictColor
import com.anisequel.ui.components.expressive.rememberStateColor
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import kotlin.math.roundToInt

/**
 * The board's floating toolbars: undo/redo with export, and the zoom stepper.
 *
 * These were the bottom half of `TierBoardChrome`, which had grown past what one
 * file should hold once the lock and the export action joined them. They are
 * separate from the header and the empty states because they float over the
 * board and change at a different rate: a zoom step recomposes this file and
 * nothing above it.
 */

internal val TIER_CONTROLS_HEIGHT: Dp = 40.dp

/** The gap between that toolbar and the tray, or the screen edge when there is none. */
internal val TIER_CONTROLS_GAP: Dp = 12.dp

/**
 * The board's bottom-end toolbar: undo/redo beside the zoom stepper.
 *
 * At the bottom rather than in the app bar for two reasons. A drop is made with a
 * thumb near the bottom of the screen, so the control that takes it back belongs
 * within reach of the hand that made it; and the app bar already carries the
 * list's name, the filter and the tier editor, which is as many 48dp targets as a
 * 360dp bar holds without truncating the one piece of text that says which list
 * you are in.
 *
 * Undo and redo stay drawn when their stacks are empty, disabled rather than
 * hidden: a control that appears and disappears under a thumb is a control that
 * gets pressed by accident the moment it appears.
 */
@Composable
internal fun TierHistoryControls(
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onExport: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(ExpressiveShapes.pill)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompactTierButton(
            icon = AppVectorIcons.Undo,
            contentDescription = "Undo",
            enabled = canUndo,
            onClick = onUndo,
            modifier = Modifier.testTag("tier_undo_button")
        )
        CompactTierButton(
            icon = AppVectorIcons.Redo,
            contentDescription = "Redo",
            enabled = canRedo,
            onClick = onRedo,
            modifier = Modifier.testTag("tier_redo_button")
        )
        CompactTierButton(
            icon = AppVectorIcons.Export,
            contentDescription = "Export image",
            onClick = onExport,
            modifier = Modifier.testTag("tier_export_button")
        )
    }
}

/**
 * The spreadsheet zoom stepper: lock, out, the percentage, in.
 *
 * ## Why it is 36dp and not 48dp
 *
 * Seven controls sit in the two pills, which is 292dp including the gaps and the
 * end padding: four 36dp buttons, a 44dp readout and the two pills' own padding.
 * At the material minimum the pair would be over 400dp and would not fit a 360dp
 * screen beside the board at all. 36dp gives the board back the width while
 * keeping the whole target pressable. The lock is the exception to "small is
 * fine": it is the control that switches the board to view-only, so it is tinted
 * while it is on rather than being any larger than its neighbours.
 *
 * The percentage is a button as well as a readout, because the common case after
 * pinching to an unreadable zoom is "put it back to normal", and a tap on the
 * number is one gesture rather than counting presses. Pinch still works; this is
 * the discoverable, precise version of the same control.
 */
@Composable
internal fun TierZoomControls(
    zoom: TierZoomState,
    locked: Boolean,
    onToggleLock: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onResetZoom: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Read here rather than in the screen: a pinch moving the zoom should
    // recompose this 44dp readout, not the page that hosts the board.
    val zoomValue = zoom.value
    Row(
        modifier = modifier
            .clip(ExpressiveShapes.pill)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 2.dp)
            .testTag("tier_zoom_controls"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LockTierButton(
            locked = locked,
            onClick = onToggleLock,
            modifier = Modifier.testTag("tier_zoom_lock")
        )
        CompactTierButton(
            icon = AppVectorIcons.StepDown,
            contentDescription = "Zoom out",
            enabled = zoomValue > TIER_MIN_ZOOM,
            onClick = onZoomOut,
            modifier = Modifier.testTag("tier_zoom_out")
        )
        val resetSource = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .width(48.dp)
                .height(48.dp)
                .clip(ExpressiveShapes.full)
                .bouncyPress(pressedScale = 0.92f, interactionSource = resetSource)
                .clickable(
                    interactionSource = resetSource,
                    role = Role.Button,
                    onClickLabel = "Reset zoom to 100%",
                    onClick = onResetZoom
                )
                .semantics { contentDescription = "Reset zoom to 100%" }
                .testTag("tier_zoom_reset"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "${(zoomValue * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        CompactTierButton(
            icon = AppVectorIcons.StepUp,
            contentDescription = "Zoom in",
            enabled = zoomValue < TIER_MAX_ZOOM,
            onClick = onZoomIn,
            modifier = Modifier.testTag("tier_zoom_in")
        )
    }
}

/**
 * The lock in the zoom stepper: the board's view-only switch.
 *
 * Its icon crossfades through a scale rather than swapping in one frame. The lock
 * is a mode with no other visible consequence until somebody touches a poster, so
 * the one moment it has to be legible is the moment it changes; a hard cut is
 * easy to miss under a thumb.
 *
 * Deliberately not a `CompactTierButton`: that takes an `ImageVector`, and an
 * animated image swap needs the composable that owns the transition.
 */
@Composable
private fun LockTierButton(
    locked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val container = rememberStateColor(
        active = locked,
        whenInactive = Color.Transparent,
        whenActive = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
        animationSpec = ExpressiveMotion.FastEffects,
        label = "tier_lock_container"
    )
    val tint = rememberStateColor(
        active = locked,
        whenInactive = MaterialTheme.colorScheme.onSurfaceVariant,
        whenActive = MaterialTheme.colorScheme.primary,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "tier_lock_tint"
    )

    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(ExpressiveShapes.full)
            // Press layer outside the fill; see `CompactTierButton`.
            .bouncyPress(pressedScale = 0.9f, interactionSource = interactionSource)
            .background(container)
            .clickable(
                interactionSource = interactionSource,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = locked,
            transitionSpec = {
                // `togetherWith` binds looser than `+`, so each enter/exit pair
                // groups without a parenthesis - the same shape the drag hint uses.
                scaleIn(
                    initialScale = 0.55f,
                    animationSpec = ExpressiveMotion.FastSpatial
                ) + fadeIn(ExpressiveMotion.FastEffects) togetherWith
                    scaleOut(
                        targetScale = 0.55f,
                        animationSpec = ExpressiveMotion.FastSpatial
                    ) + fadeOut(ExpressiveMotion.FastEffects)
            },
            label = "tier_lock_icon"
        ) { isLocked ->
            Icon(
                imageVector = if (isLocked) AppVectorIcons.Privacy else AppVectorIcons.LockOpen,
                contentDescription = if (isLocked) {
                    "Unlock the board"
                } else {
                    "Lock the board (view only)"
                },
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * One compact icon in the floating toolbars, on a 48dp target.
 *
 * The glyph stays 18dp inside the target so the toolbar keeps its visual
 * density, but the touch box never drops below the 48dp minimum - the old 36dp
 * box made these the easiest controls on the board to miss.
 */
@Composable
private fun CompactTierButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false
) {
    val tint = rememberVerdictColor(
        resolved = !enabled || selected,
        failed = !enabled,
        whenUnresolved = MaterialTheme.colorScheme.onSurfaceVariant,
        whenPassed = MaterialTheme.colorScheme.primary,
        whenFailed = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        animationSpec = ExpressiveMotion.FastEffects,
        label = "tier_tool_tint"
    )
    val container = rememberStateColor(
        active = selected,
        whenInactive = Color.Transparent,
        whenActive = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
        animationSpec = ExpressiveMotion.FastEffects,
        label = "tier_tool_container"
    )
    // The same press spring every other control on the screen has. These are the
    // smallest targets on the board and the ones a thumb lands on most often, so
    // a button that did not move under it read as disabled even when it was not.
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(ExpressiveShapes.full)
            // `bouncyPress` before the fill. A draw modifier written above the
            // `graphicsLayer` it holds paints at the unscaled size, so the
            // circular background would stay put while the glyph shrank - the
            // one arrangement that makes a press look broken rather than tactile.
            .bouncyPress(pressedScale = 0.9f, interactionSource = interactionSource)
            .background(container)
            .clickable(
                interactionSource = interactionSource,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}
