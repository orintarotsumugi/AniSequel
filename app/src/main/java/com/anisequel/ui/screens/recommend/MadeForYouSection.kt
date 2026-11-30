package com.anisequel.ui.screens.recommend

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.ui.MadeForYouStyle
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.theme.LocalMadeForYouStyle

/**
 * Home's compact recommendation rail.
 *
 * Three actions, because the questions are different: "See all" wants what the
 * reader already asked for, "Customize" wants to change it, and the close button
 * wants the shelf gone. See All and Customize land on the same destination — See
 * All applies the stored profile on the way in, Customize opens on the preference
 * panel — so there is one recommendation implementation behind both.
 *
 * A single small horizontal rail, never a second feed. Nova Home picks one of
 * [MadeForYouStyle]'s compact shapes; classic Home keeps the shipped one. It sits
 * at the bottom of Nova Home by default, below the missed sequels, so a page of
 * discovery cannot push the list the reader opened Home for off the screen.
 */
@Composable
fun MadeForYouSection(
    state: MadeForYouUiState,
    onSeeAll: () -> Unit,
    onCustomize: () -> Unit,
    onOpenTitle: (DatasetAnime) -> Unit,
    /**
     * Hides the rail from Home and remembers it.
     *
     * Null on hosts that cannot write the preference (the demo), so a control that
     * would do nothing is not drawn. See [com.anisequel.ui.theme.LocalShowRecommendationRail].
     */
    onHide: (() -> Unit)? = null,
    /**
     * A fixed card shape, or null to follow the Nova Home preference.
     *
     * Classic Home passes [MadeForYouStyle.COMPACT] on purpose: the style picker
     * lives under Interface > Nova Home sections, so it must not silently reshape
     * the classic layout the reader kept.
     */
    style: MadeForYouStyle? = null,
    modifier: Modifier = Modifier
) {
    if (state is MadeForYouUiState.Hidden) return
    val resolvedStyle = style ?: LocalMadeForYouStyle.current

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Made for You",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitleFor(state),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (state is MadeForYouUiState.Ready) {
                TextButton(
                    onClick = onSeeAll,
                    modifier = Modifier.testTag("made_for_you_see_all")
                ) {
                    Text("See all")
                }
            }
            TextButton(
                onClick = onCustomize,
                modifier = Modifier.testTag("made_for_you_customize")
            ) {
                Text("Customize")
            }
            // The collapsing control sits at the far right of the rail it hides, so
            // the tap is on the shelf being dismissed rather than in Settings.
            onHide?.let { hide ->
                IconButton(
                    onClick = hide,
                    modifier = Modifier.testTag("made_for_you_hide")
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Close,
                        contentDescription = "Hide recommendations"
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        when (state) {
            is MadeForYouUiState.Hidden -> Unit

            is MadeForYouUiState.Loading -> MadeForYouPlaceholders(style = resolvedStyle)

            is MadeForYouUiState.Ready -> MadeForYouRail(
                results = state.items,
                style = resolvedStyle,
                onOpenTitle = onOpenTitle
            )

            is MadeForYouUiState.Empty -> MadeForYouNote(
                title = if (state.hasProfile) {
                    "No matches yet"
                } else {
                    "Tell us what you like"
                },
                body = if (state.hasProfile) {
                    "Nothing in AniList's catalogue clears the current floors. Open Customize and widen them."
                } else {
                    "Pick a few genres, a favourite anime, or your AniList library, and recommendations appear here."
                },
                actionLabel = "Set preferences",
                onAction = onCustomize
            )

            is MadeForYouUiState.Unavailable -> MadeForYouNote(
                title = "Recommendations could not load",
                body = state.configurationKey?.let { key -> "${state.message} ($key)" }
                    ?: state.message,
                actionLabel = "Review preferences",
                onAction = onCustomize
            )
        }
    }
}

private fun subtitleFor(state: MadeForYouUiState): String = when (state) {
    is MadeForYouUiState.Ready -> state.targetTitle?.let { "Because you like $it" }
        ?: state.basis
        ?: "From your taste profile"

    is MadeForYouUiState.Loading -> "Ranking on this device…"
    is MadeForYouUiState.Empty -> "Personalised picks from AniList's catalogue"
    // A signed-out library, an empty list and a network failure all land in
    // Unavailable; the body names the actual one. A subtitle that always blamed
    // the network was wrong for two of the three.
    is MadeForYouUiState.Unavailable -> "Could not load this shelf"
    is MadeForYouUiState.Hidden -> ""
}

@Composable
private fun MadeForYouNote(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .testTag("made_for_you_note"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}
