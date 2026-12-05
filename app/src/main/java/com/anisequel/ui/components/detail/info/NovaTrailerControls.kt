package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.detail.info.trailer.TrailerPlayerState
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress

/**
 * The buttons under the trailer, split from the stage they drive.
 *
 * The stage and the transport are different jobs: one owns the native surface and
 * the loading/refusal layers, and this file owns the taps. They change for
 * different reasons, and the viewer is under the size ceiling only because the
 * buttons live here.
 *
 * ## Why one dock instead of four circles
 *
 * The bar used to be four separate circles (56, 48, 48 and 44dp) with 20dp of air
 * between them: a primary action and three secondaries drawn as if they were
 * peers, floating on the video rather than belonging to it. Material
 * 3 Expressive groups controls that act on one thing into a single container, and
 * that is what this is - one capsule holding the whole transport, with the play
 * control wearing the emphasized ink and the three secondaries inside the same
 * container. The gaps are uniform (4dp inside the dock, 6dp of dock padding) and
 * every target is at least 44dp, so the bar reads as one object at any width
 * instead of as a row of buttons that happens to be centred.
 *
 * The capsule is [ExpressiveShapes.pill], not a stretched polygon: a rounded
 * rectangle computed with `percent = 50` is a true capsule at every size, and a
 * `RoundedPolygon` token would be an ellipse on a wide bar (AGENTS.md section 3).
 */
@Composable
internal fun NovaTrailerTransport(
    playback: TrailerPlayerState,
    enabled: Boolean,
    onToggle: () -> Unit,
    onToggleMute: () -> Unit,
    onRewind: () -> Unit,
    onForward: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = ExpressiveShapes.pill,
            color = Color.White.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
            modifier = Modifier.testTag("nova_trailer_transport")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NovaTrailerMuteButton(
                    enabled = enabled,
                    muted = playback.isMuted,
                    onClick = onToggleMute
                )
                NovaTrailerSkipButton(
                    label = "-10",
                    description = "Rewind 10 seconds",
                    testTag = "nova_trailer_rewind",
                    enabled = enabled,
                    onClick = onRewind
                )
                NovaTrailerPlayPauseButton(
                    enabled = enabled,
                    isPlaying = playback.isPlaying,
                    hasEnded = playback.hasEnded,
                    onClick = onToggle
                )
                NovaTrailerSkipButton(
                    label = "+10",
                    description = "Forward 10 seconds",
                    testTag = "nova_trailer_forward",
                    enabled = enabled,
                    onClick = onForward
                )
            }
        }
    }
}

@Composable
internal fun NovaTrailerSkipButton(
    label: String,
    description: String,
    testTag: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    NovaTrailerRoundButton(
        description = description,
        testTag = testTag,
        enabled = enabled,
        size = NOVA_TRAILER_SECONDARY_TARGET,
        container = Color.Transparent
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = if (enabled) 1f else 0.38f)
        )
    }
}

@Composable
internal fun NovaTrailerPlayPauseButton(
    enabled: Boolean,
    isPlaying: Boolean,
    hasEnded: Boolean,
    onClick: () -> Unit
) {
    val label = when {
        hasEnded -> "Replay the trailer"
        isPlaying -> "Pause trailer"
        else -> "Play trailer"
    }
    // The one filled control in the app's chrome, and the only glyph that is not
    // white: on a dark dock a filled white capsule is the primary action, which is
    // the hierarchy the old row of translucent circles could not express.
    NovaTrailerRoundButton(
        description = label,
        testTag = "nova_trailer_play_pause",
        enabled = enabled,
        size = NOVA_TRAILER_PRIMARY_TARGET,
        container = if (enabled) Color.White else Color.White.copy(alpha = 0.24f)
    ) {
        Icon(
            imageVector = if (isPlaying) AppVectorIcons.Pause else AppVectorIcons.Play,
            contentDescription = null,
            tint = if (enabled) Color.Black else Color.White.copy(alpha = 0.62f),
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
internal fun NovaTrailerMuteButton(
    enabled: Boolean,
    muted: Boolean,
    onClick: () -> Unit
) {
    val label = if (muted) "Unmute the trailer" else "Mute the trailer"
    NovaTrailerRoundButton(
        description = label,
        testTag = "nova_trailer_mute",
        enabled = enabled,
        size = NOVA_TRAILER_SECONDARY_TARGET,
        container = Color.Transparent
    ) {
        Icon(
            imageVector = if (muted) AppVectorIcons.VolumeOff else AppVectorIcons.VolumeUp,
            contentDescription = null,
            tint = Color.White.copy(alpha = if (enabled) 1f else 0.38f),
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * A chrome button over the video: a capsule, a 44dp target, and a press that moves.
 *
 * Shared by the dock and the header so the two never drift into different shapes,
 * tints or press feels - the header's close control and the dock's mute control are
 * the same object at the same size, which is what makes the chrome read as one
 * surface rather than as two toolbars.
 *
 * [container] is transparent inside the dock (the dock is already the container) and
 * tinted where a button stands alone over the video.
 */
@Composable
internal fun NovaTrailerRoundButton(
    description: String,
    testTag: String,
    enabled: Boolean,
    size: Dp,
    container: Color,
    icon: ImageVector? = null,
    content: @Composable () -> Unit = {}
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = ExpressiveShapes.pill,
        color = container,
        border = if (container == Color.Transparent) {
            null
        } else {
            BorderStroke(1.dp, Color.White.copy(alpha = if (enabled) 0.14f else 0.06f))
        },
        modifier = Modifier
            .size(size)
            .clip(ExpressiveShapes.pill)
            // The source is shared with `clickable`, so the scale comes from a tap
            // rather than from a finger that landed and then dragged off: a press
            // effect that fires on touch-down and returns on drag-off is a button
            // that springs at something the reader did not do.
            .bouncyPress(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = description,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (icon != null) {
                // The clickable above is the node that carries the label, so the
                // glyph is decorative: a description here is the same sentence
                // announced twice.
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = if (enabled) 1f else 0.38f),
                    modifier = Modifier.size(19.dp)
                )
            } else {
                content()
            }
        }
    }
}

/**
 * A capsule action with a label: the notice's two ways out, and the escape hatch
 * under a working trailer.
 *
 * [emphasized] is the filled white capsule with black ink - the same hierarchy the
 * play control uses, so "Watch on YouTube" reads as the action that always works
 * rather than as a second, equal choice beside a retry that may not.
 */
@Composable
internal fun NovaTrailerActionPill(
    label: String,
    testTag: String,
    icon: ImageVector?,
    emphasized: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = ExpressiveShapes.pill,
        color = if (emphasized) Color.White else Color.White.copy(alpha = 0.14f),
        border = if (emphasized) {
            null
        } else {
            BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
        },
        modifier = Modifier
            .clip(ExpressiveShapes.pill)
            .bouncyPress(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (emphasized) Color.Black else Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (emphasized) Color.Black else Color.White
            )
        }
    }
}

/** 44dp: the platform's minimum target, and the size of every secondary control. */
private val NOVA_TRAILER_SECONDARY_TARGET: Dp = 44.dp

/** 56dp: the play control is a size larger than the controls beside it, not a colour. */
private val NOVA_TRAILER_PRIMARY_TARGET: Dp = 56.dp
