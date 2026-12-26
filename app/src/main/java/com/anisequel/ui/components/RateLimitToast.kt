package com.anisequel.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.domain.notices.RateLimitCooldown
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * The rate-limit card itself.
 *
 * A tonal elevated surface with the clock in a circular badge, the two-line
 * explanation and the live `m:ss` countdown on the trailing edge, and the
 * remaining-time bar along the bottom. It is not tappable: the reader's only
 * action is to wait, and a dismiss affordance would let them hide the one
 * sentence that explains why every button is failing.
 *
 * The countdown is deliberately outside the polite live region. A screen reader
 * should hear the notice once, not be interrupted by the same sentence every
 * second; the progress bar carries its range separately.
 */
@Composable
internal fun RateLimitToastCard(
    remainingSeconds: Int,
    progress: Float,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "rate_limit_progress"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .testTag("rate_limit_toast"),
        shape = RoundedCornerShape(ExpressiveShapes.ExtraLargeCorner),
        color = colors.surfaceContainerHigh,
        contentColor = colors.onSurface,
        tonalElevation = 8.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(
            width = 1.dp,
            color = colors.outlineVariant.copy(alpha = 0.45f)
        )
    ) {
        Column {
            Row(
                modifier = Modifier.padding(
                    start = 16.dp,
                    end = 20.dp,
                    top = 16.dp,
                    bottom = 14.dp
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            color = colors.surfaceContainerHighest,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Schedule,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.size(14.dp))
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
                        color = colors.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "AniList is holding new requests.\n" +
                            "This retries on its own.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.size(12.dp))
                Text(
                    text = RateLimitCooldown.formatClock(remainingSeconds),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface
                )
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .padding(horizontal = 16.dp)
                    .semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = progress,
                            range = 0f..1f
                        )
                    }
            ) {
                val radius = size.height / 2f
                drawRoundRect(
                    color = colors.surfaceContainerHighest,
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = CornerRadius(radius, radius)
                )
                val fillWidth = size.width * animatedProgress.coerceIn(0f, 1f)
                if (fillWidth > 0f) {
                    drawRoundRect(
                        color = colors.primary,
                        topLeft = Offset.Zero,
                        size = Size(fillWidth, size.height),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
