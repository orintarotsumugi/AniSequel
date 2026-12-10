package com.anisequel.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * The header's two count tiles: how many anime, how many manga.
 *
 * Split out of `ProfileHeaderCard` because the header file carries the banner,
 * the identity block and the collapsing motion - three jobs - while the tiles
 * are one small drawing with one job (say the number, report the tap). A tap
 * opens the list the tile counts; see `ProfileHeaderCard.onOpenCount` for who
 * answers it on which profile.
 */

@Composable
internal fun HeaderStat(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    /**
     * Opens the list this count counts, or null for an inert tile.
     *
     * The clickable [Card] overload is the whole affordance: it carries the
     * button role and the pressed state, where a bare `clickable` on the inert
     * card would need both repeated by hand.
     */
    onClick: (() -> Unit)? = null,
    testTag: String? = null
) {
    val colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    )
    val tagged = if (testTag != null) modifier.testTag(testTag) else modifier
    // Two Card overloads rather than one with enabled = onClick != null: a
    // disabled clickable Card mutes its container toward the disabled colours,
    // so the demo's inert tiles would fade for no reason the reader caused.
    // The plain Card is the tile's original drawing, byte for byte.
    if (onClick != null) {
        Card(
            modifier = tagged,
            onClick = onClick,
            shape = MaterialTheme.shapes.large,
            colors = colors,
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            border = CardDefaults.outlinedCardBorder()
        ) {
            HeaderStatRow(label = label, value = value, icon = icon)
        }
    } else {
        Card(
            modifier = tagged,
            shape = MaterialTheme.shapes.large,
            colors = colors,
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            border = CardDefaults.outlinedCardBorder()
        ) {
            HeaderStatRow(label = label, value = value, icon = icon)
        }
    }
}

@Composable
private fun HeaderStatRow(label: String, value: String, icon: ImageVector) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(MaterialTheme.shapes.medium)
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
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Start
                )
            }
        }
}
