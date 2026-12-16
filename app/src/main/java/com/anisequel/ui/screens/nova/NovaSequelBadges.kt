package com.anisequel.ui.screens.nova

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MissedSequel
import com.anisequel.data.model.scoreLabel
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.SequelStatusChip
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * The two badges a missed sequel carries over its artwork: its airing state in
 * the app's harmonised status palette and its community score. Both are skipped
 * when the payload has no answer, so "Unknown" or "N/A" never invents a badge.
 */
@Composable
internal fun SequelArtBadges(
    sequel: MissedSequel,
    modifier: Modifier = Modifier
) {
    val status = sequel.sequelMedia.status?.takeIf { it.isNotBlank() }
    val score = (sequel.meanScore ?: sequel.sequelMedia.scoreLabel)
        .takeIf { it.isNotBlank() && it != "N/A" }
    if (status == null && score == null) return
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (status != null) {
            SequelStatusChip(status = status)
        }
        if (score != null) {
            SequelScoreBadge(score = score)
        }
    }
}

/** The score capsule anchored on a cover, matching the dashboard poster cell. */
@Composable
internal fun SequelScoreBadge(
    score: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(ExpressiveShapes.pill)
            .background(Color.Black.copy(alpha = 0.68f))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = AppVectorIcons.Star,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(10.dp)
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = score,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1
        )
    }
}
