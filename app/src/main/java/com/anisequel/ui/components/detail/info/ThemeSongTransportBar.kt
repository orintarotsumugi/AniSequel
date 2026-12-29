package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.WavyTrackSlider
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.rememberBoundSliderState
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.delay

/**
 * The one transport both theme stages draw, over the picture in the theatre and
 * under it in the sheet.
 *
 * Split out of [ThemeSongPlaybackStages] when the theatre's chrome started hiding:
 * the stages answer "which engine is playing", this file answers "what a control
 * looks like", and the stage file was over the size ceiling with both in it.
 *
 * [onInteraction] is how the theatre's chrome learns that a control was touched.
 * Without it the auto-hide timer counts from the moment the chrome appeared, so a
 * reader dragging the timeline at the three-second mark would have the bar fade out
 * from under their thumb. The callback restarts that timer; the sheet passes
 * nothing, because its controls never hide.
 *
 * ## The slider follows a draft only while it is dragged
 *
 * The thumb is what the finger says and the seek is committed on release, so a slow
 * CDN cannot fight the drag. It is the bound slider state rather than the retired
 * value-first form, for the reason recorded in `BoundSliderState`: a state object
 * that only reads its initial value stops following the player, and this one is
 * rewritten every 400 ms.
 *
 * ## The buttons are a vocabulary, not three pictures
 *
 * The two skips and the play glyph are drawn at sizes a thumb can hit, and the
 * labels say "theme", not "video", so a screen reader is not told the wrong thing
 * is playing.
 *
 * ## Tonal on the sheet, white on the picture
 *
 * The portrait sheet draws this bar on a tonal surface, so it takes its colours
 * from the Material scheme and its timeline is the app's wave. The theatre draws
 * it over a video scrim where the scheme's dark roles would vanish, so `tonal =
 * false` keeps the white-on-picture palette. The two layouts share one bar; only
 * the palette is chosen here.
 */
@Composable
internal fun ThemeSongTransportBar(
    playback: ThemeSongPlaybackState,
    onToggle: () -> Unit,
    onSeek: (Float) -> Unit,
    onInteraction: () -> Unit = {},
    tonal: Boolean = false,
    modifier: Modifier = Modifier
) {
    var scrubSeconds by remember { mutableStateOf<Float?>(null) }
    // Where the last finished scrub asked the player to go, held until the player
    // reports arriving. Clearing the draft on release snapped the thumb and the
    // clock back to the pre-seek position for up to one 400ms tick, then jumped
    // forward when the seek landed - a seek that looked like it had failed
    // and then thought better of it. The hold expires on its own: a seek the
    // player refuses (a slow CDN, a paused view) must not pin the display at a
    // place playback never reached.
    var heldSeekSeconds by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(heldSeekSeconds) {
        if (heldSeekSeconds == null) return@LaunchedEffect
        delay(THEME_SONG_SEEK_HOLD_MILLIS)
        heldSeekSeconds = null
    }
    val end = playback.durationSeconds
    val limit = if (end > 0f) end else 1f
    val heldSeek = heldSeekSeconds?.takeIf { target ->
        abs(playback.positionSeconds - target) > THEME_SONG_SEEK_SETTLE_SECONDS
    }
    val shown = (scrubSeconds ?: heldSeek ?: playback.positionSeconds).coerceIn(0f, limit)
    val enabled = playback.isReady
    val palette = rememberThemeSongPalette()
    val scheme = palette.scheme
    val timeColor = if (tonal) scheme.onSurfaceVariant else Color.White.copy(alpha = 0.82f)
    val inactiveWave = if (tonal) scheme.outlineVariant else Color.White.copy(alpha = 0.24f)
    val activeWave = when {
        !playback.seekEnabled -> if (tonal) scheme.outlineVariant else Color.White.copy(alpha = 0.38f)
        tonal -> scheme.primary
        else -> Color.White
    }

    Column(
        modifier = modifier.testTag("theme_player_transport"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = formatThemeSongTime(shown),
                style = MaterialTheme.typography.labelSmall,
                color = timeColor,
                // A fixed lane on both clocks: a digit arriving would otherwise
                // shift the track under the reader's thumb.
                modifier = Modifier.width(THEME_SONG_TIME_LANE)
            )
            WavyTrackSlider(
                state = rememberBoundSliderState(value = shown, trackRange = 0f..limit),
                onValueChange = {
                    onInteraction()
                    scrubSeconds = it
                },
                onValueChangeFinished = {
                    val target = scrubSeconds
                    if (target != null) {
                        onSeek(target)
                        heldSeekSeconds = target
                    }
                    scrubSeconds = null
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("theme_player_timeline"),
                enabled = playback.seekEnabled,
                activeColor = activeWave,
                inactiveColor = inactiveWave,
                trackHeight = 36.dp
            )
            Text(
                text = if (end > 0f) formatThemeSongTime(end) else "--:--",
                style = MaterialTheme.typography.labelSmall,
                color = timeColor,
                textAlign = TextAlign.End,
                modifier = Modifier.width(THEME_SONG_TIME_LANE)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ThemeTransportSkip(
                label = "−10s",
                description = "Rewind 10 seconds",
                testTag = "theme_player_rewind",
                enabled = enabled,
                tonal = tonal,
                onClick = {
                    onInteraction()
                    onSeek(playback.positionSeconds - THEME_SONG_SKIP_SECONDS)
                }
            )
            ThemeTransportPlayPause(
                enabled = enabled,
                isPlaying = playback.isPlaying,
                hasEnded = playback.hasEnded,
                tonal = tonal,
                onClick = {
                    onInteraction()
                    onToggle()
                }
            )
            ThemeTransportSkip(
                label = "+10s",
                description = "Forward 10 seconds",
                testTag = "theme_player_forward",
                enabled = enabled,
                tonal = tonal,
                onClick = {
                    onInteraction()
                    onSeek(playback.positionSeconds + THEME_SONG_SKIP_SECONDS)
                }
            )
        }
    }
}

@Composable
private fun ThemeTransportSkip(
    label: String,
    description: String,
    testTag: String,
    enabled: Boolean,
    tonal: Boolean,
    onClick: () -> Unit
) {
    val palette = rememberThemeSongPalette()
    val scheme = palette.scheme
    val interactionSource = remember { MutableInteractionSource() }
    val container = when {
        tonal -> palette.glass
        enabled -> Color.White.copy(alpha = 0.14f)
        else -> Color.White.copy(alpha = 0.06f)
    }
    val content = when {
        tonal && enabled -> scheme.onSurface
        tonal -> scheme.onSurface.copy(alpha = 0.38f)
        enabled -> Color.White
        else -> Color.White.copy(alpha = 0.38f)
    }
    Box(
        modifier = Modifier
            .size(44.dp)
            .bouncyPress(pressedScale = 0.86f, interactionSource = interactionSource)
            .clip(CircleShape)
            .background(container)
            .then(
                if (tonal) {
                    Modifier.border(1.dp, palette.glassBorder, CircleShape)
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = description,
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = content
        )
    }
}

@Composable
private fun ThemeTransportPlayPause(
    enabled: Boolean,
    isPlaying: Boolean,
    hasEnded: Boolean,
    tonal: Boolean,
    onClick: () -> Unit
) {
    val palette = rememberThemeSongPalette()
    val scheme = palette.scheme
    val interactionSource = remember { MutableInteractionSource() }
    val label = when {
        hasEnded -> "Replay the theme"
        isPlaying -> "Pause the theme"
        else -> "Play the theme"
    }
    val content = when {
        tonal && enabled -> scheme.onPrimary
        tonal -> scheme.onSurface.copy(alpha = 0.38f)
        enabled -> Color.White
        else -> Color.White.copy(alpha = 0.38f)
    }
    Box(
        modifier = Modifier
            .size(56.dp)
            .bouncyPress(pressedScale = 0.88f, interactionSource = interactionSource)
            .clip(CircleShape)
            .then(
                when {
                    // Enabled play/pause rides the cover seed into its second hue;
                    // every stop sits on the same tone rung as primary, so the
                    // onPrimary glyph keeps the contrast pair Material guarantees.
                    tonal && enabled -> Modifier.background(palette.playBrush, CircleShape)
                    tonal -> Modifier.background(scheme.surfaceContainerHighest, CircleShape)
                    enabled -> Modifier.background(Color.White.copy(alpha = 0.20f), CircleShape)
                    else -> Modifier.background(Color.White.copy(alpha = 0.08f), CircleShape)
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick
            )
            .testTag("theme_player_toggle"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            // Not [AppVectorIcons.Pause]: that glyph is `PauseCircle`, a filled
            // disc, and this button is already a disc - the two circles inside
            // one another read as a ring around a ring instead of a pause mark.
            imageVector = if (isPlaying) AppVectorIcons.PlaybackPause else AppVectorIcons.Play,
            contentDescription = label,
            tint = content,
            modifier = Modifier.size(28.dp)
        )
    }
}

/** One lane for each clock, so the track does not move while a digit changes. */
private val THEME_SONG_TIME_LANE = 44.dp

/**
 * "1:04" and "1:02:03", with the hours dropped when there are none.
 *
 * A locale-pinned format: the reader's locale decides digit groups, and a Hindi
 * locale renders `%d` as Devanagari digits - correct for a date and wrong for a
 * transport clock that has to line up under a slider on every device. A negative or
 * non-finite value is "0:00".
 *
 * It used to live in the trailer player and be imported from there. The trailer
 * player is gone; the clock has to stay, so the formatter moved to its only caller.
 */
private fun formatThemeSongTime(seconds: Float): String {
    if (!seconds.isFinite() || seconds <= 0f) return "0:00"
    val total = seconds.toInt()
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val remainder = total % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, remainder)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, remainder)
    }
}

/**
 * How long the theatre's chrome stays up after the last interaction.
 *
 * Long enough to find the pause button without the bar vanishing mid-press, short
 * enough that a six-second theme is mostly picture. The timer lives in the dialog,
 * which owns the visibility state; the number lives here, beside the callback that
 * restarts it.
 */
internal const val THEME_SONG_CHROME_TIMEOUT_MILLIS = 3_200L

/**
 * How long a finished scrub is displayed at its target while the player catches up.
 *
 * Longer than the stages' 400ms sync tick, so a landed seek replaces the hold with
 * the player's own report instead of the timeout; short enough that a refused seek
 * stops showing a place playback never reached within a breath or two.
 */
private const val THEME_SONG_SEEK_HOLD_MILLIS = 1_200L

/**
 * How close the reported position must be to a held seek before the hold lets go.
 *
 * The stages sync every 400ms and a decoder lands where it lands, so the tolerance
 * is about one tick of travel rather than an exact frame.
 */
private const val THEME_SONG_SEEK_SETTLE_SECONDS = 0.5f
