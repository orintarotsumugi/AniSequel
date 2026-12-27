package com.anisequel.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.domain.notices.RateLimitCooldown
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * The rate-limit notice in its two states.
 *
 * The expanded card is the full explanation with the live countdown and the
 * remaining-time wave. Tapping it does not throw the sentence away: it shrinks
 * into the compact clock pill that stays out of the reader's way. A second tap
 * on that pill hides the notice until the next episode. The two-step tap is the
 * point - a reader who wants the content underneath the toast can get it back
 * without losing the countdown, and a reader who is done with it can get rid of
 * it for good.
 *
 * The surfaces follow the joke toast: tonal container, hairline border, a pill
 * badge for the glyph and ExpressiveMotion press/arrival tokens rather than
 * bespoke tweens.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun RateLimitToastCard(
    remainingSeconds: Int,
    progress: Float,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "rate_limit_progress"
    )
    val shape = RoundedCornerShape(ExpressiveShapes.ExtraLargeCorner)
    val palette = rateLimitPalette()

    Surface(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onCollapse()
        },
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .testTag("rate_limit_toast"),
        shape = shape,
        color = palette.container,
        contentColor = palette.content,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(width = 1.dp, color = palette.border)
    ) {
        Column {
            Row(
                modifier = Modifier.padding(
                    start = 14.dp,
                    end = 18.dp,
                    top = 14.dp,
                    bottom = 10.dp
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = ExpressiveShapes.full,
                        color = palette.accent.copy(alpha = 0.16f),
                        contentColor = palette.accent
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppVectorIcons.Schedule,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.size(12.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .semantics(mergeDescendants = true) {
                            liveRegion = LiveRegionMode.Polite
                        }
                ) {
                    Text(
                        text = "Too many requests",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.content
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "AniList is holding new requests.\nThis retries on its own.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.content.copy(alpha = 0.86f)
                    )
                }
                Spacer(modifier = Modifier.size(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = RateLimitCooldown.formatClock(remainingSeconds),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = palette.content
                    )
                    Text(
                        text = "Tap to shrink",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.content.copy(alpha = 0.78f)
                    )
                }
            }
            LinearWavyProgressIndicator(
                progress = { animatedProgress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 10.dp)
                    .padding(horizontal = 16.dp)
                    .semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = progress,
                            range = 0f..1f
                        )
                    },
                color = palette.accent,
                trackColor = palette.accent.copy(alpha = 0.22f)
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

/**
 * The small persistent pill: just the clock and its glyph.
 *
 * It is intentionally narrow so the host's wrap-content dialog window can hug
 * it at the top corner, leaving the rest of the screen outside the window to
 * receive touches normally.
 */
@Composable
internal fun RateLimitCompactPill(
    remainingSeconds: Int,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val palette = rateLimitPalette()
    val clock = RateLimitCooldown.formatClock(remainingSeconds)
    val label = "Rate limit notice, $clock remaining. Tap to dismiss."

    Surface(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onDismiss()
        },
        modifier = modifier
            .widthIn(max = 240.dp)
            .semantics {
                contentDescription = label
                role = Role.Button
            }
            .testTag("rate_limit_toast_compact"),
        shape = ExpressiveShapes.full,
        color = palette.container,
        contentColor = palette.content,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(width = 1.dp, color = palette.border)
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = palette.accent.copy(alpha = 0.16f),
                contentColor = palette.accent
            ) {
                Box(
                    modifier = Modifier.padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Schedule,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                text = clock,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFeatureSettings = "tnum"
                ),
                fontWeight = FontWeight.SemiBold,
                color = palette.content
            )
        }
    }
}

private data class RateLimitPalette(
    val container: Color,
    val content: Color,
    val accent: Color,
    val border: Color
)

@Composable
private fun rateLimitPalette(): RateLimitPalette {
    val colors = MaterialTheme.colorScheme
    return RateLimitPalette(
        container = colors.tertiaryContainer,
        content = colors.onTertiaryContainer,
        accent = colors.tertiary,
        border = colors.outlineVariant.copy(alpha = 0.5f)
    )
}
