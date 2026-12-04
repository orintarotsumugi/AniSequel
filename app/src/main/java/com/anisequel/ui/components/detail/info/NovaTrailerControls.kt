package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.detail.info.trailer.TrailerPlayerState

/**
 * The buttons under the trailer, split from the stage they drive.
 *
 * The stage and the transport are different jobs: one owns the native surface and
 * the loading/refusal layers, and this file owns the taps. They change for
 * different reasons, and the viewer is under the size ceiling only because the
 * buttons live here.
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
        horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NovaTrailerSkipButton(
            label = "−10s",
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
            label = "+10s",
            description = "Forward 10 seconds",
            testTag = "nova_trailer_forward",
            enabled = enabled,
            onClick = onForward
        )
 NovaTrailerMuteButton(
 enabled = enabled,
 muted = playback.isMuted,
 onClick = onToggleMute
 )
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
    Surface(
        shape = CircleShape,
        color = Color.White.copy(alpha = if (enabled) 0.14f else 0.06f),
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = description,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = if (enabled) 1f else 0.38f)
            )
        }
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
    Surface(
        shape = CircleShape,
        color = Color.White.copy(alpha = if (enabled) 0.2f else 0.08f),
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick
            )
            .testTag("nova_trailer_play_pause")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isPlaying) AppVectorIcons.Pause else AppVectorIcons.Play,
                contentDescription = label,
                tint = Color.White.copy(alpha = if (enabled) 1f else 0.38f),
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
internal fun NovaTrailerMuteButton(
 enabled: Boolean,
 muted: Boolean,
 onClick: () -> Unit
) {
 val label = if (muted) "Unmute the trailer" else "Mute the trailer"
 Surface(
 shape = CircleShape,
 color = Color.White.copy(alpha = if (enabled) 0.14f else 0.06f),
 modifier = Modifier
 .size(44.dp)
 .clip(CircleShape)
 .clickable(
 enabled = enabled,
 role = Role.Button,
 onClickLabel = label,
 onClick = onClick
 )
 .testTag("nova_trailer_mute")
 ) {
 Box(contentAlignment = Alignment.Center) {
 Icon(
 imageVector = if (muted) AppVectorIcons.VolumeOff else AppVectorIcons.VolumeUp,
 contentDescription = label,
 tint = Color.White.copy(alpha = if (enabled) 1f else 0.38f),
 modifier = Modifier.size(20.dp)
 )
 }
 }
}
