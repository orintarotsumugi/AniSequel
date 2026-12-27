package com.anisequel.ui.screens.settings

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.domain.ui.ContinueRailStyle
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.screens.nova.NovaContinueCard

/**
 * A live miniature of the card each [ContinueRailStyle] draws on Home.
 *
 * Mounts [NovaContinueCard] itself rather than a diagram of it: every card
 * layout shares the rail's entry data and differs only in where the lines sit,
 * so a drawing would be a second copy free to promise a card Home never draws.
 * The card is mounted with its click off - the same quiet mode the other live
 * Settings previews use - so the sample neither springs under a thumb nor
 * duplicates Home's card test tag while both screens are composed.
 * The preview passes the first entry from [previewSourceEntries] and labels
 * the frame "sample covers" when the library was empty and the built-in
 * samples filled that slot.
 *
 * The frame height follows the chosen shape: the poster layouts are tall, the
 * wide and split cards are short. Rewriting the height from the style keeps the
 * Settings card from leaving half a screen of empty surface under Cinema or Split.
 */
@Composable
internal fun ContinueRailStylePreview(
    style: ContinueRailStyle,
    entries: List<MediaListEntryItem> = emptyList()
) {
    val sample = previewSourceEntries(entries).first()
    val frameHeight = when (style) {
        ContinueRailStyle.POSTER -> 292.dp
        ContinueRailStyle.INSIDE -> 214.dp
        ContinueRailStyle.WAVE -> 246.dp
        ContinueRailStyle.CINEMA -> 168.dp
        ContinueRailStyle.GLASS -> 214.dp
        ContinueRailStyle.SPLIT -> 140.dp
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Preview \u00b7 ${style.displayName}" +
                if (previewIsSample(entries)) " \u00b7 sample covers" else "",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(frameHeight)
                // One step below the enclosing SectionCard's extraLarge corners,
                // per the M3 guidance to vary radii when surfaces are nested.
                .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(12.dp)
                .testTag("continue_rail_style_preview")
        ) {
            Crossfade(
                targetState = style,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "continue_rail_style_preview_mode"
            ) { current ->
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopStart
                ) {
                    NovaContinueCard(
                        entry = sample,
                        style = current,
                        onOpen = {},
                        interactive = false
                    )
                }
            }
        }
    }
}
