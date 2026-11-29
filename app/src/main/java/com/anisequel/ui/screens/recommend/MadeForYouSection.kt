package com.anisequel.ui.screens.recommend

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.RecommendationResult
import com.anisequel.domain.recommend.RecommendationText
import com.anisequel.ui.components.cards.PosterPlaceholder

/**
 * Home's compact recommendation rail.
 *
 * Two actions, because the two questions are different: "See all" wants what the
 * reader already asked for, and "Customize" wants to change it. Both land on the
 * same destination — See All applies the stored profile on the way in, Customize
 * opens on the preference panel — so there is one recommendation implementation
 * behind both.
 *
 * A single horizontal rail, never a second feed: this sits between the reader's
 * own shelves and the missed sequels, and a full page of recommendations there
 * would push the list they actually came for off the screen.
 */
@Composable
fun MadeForYouSection(
    state: MadeForYouUiState,
    onSeeAll: () -> Unit,
    onCustomize: () -> Unit,
    onOpenTitle: (DatasetAnime) -> Unit,
    modifier: Modifier = Modifier
) {
    if (state is MadeForYouUiState.Hidden) return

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
                    style = MaterialTheme.typography.titleLarge,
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
        }

        Spacer(modifier = Modifier.height(6.dp))

        when (state) {
            is MadeForYouUiState.Hidden -> Unit

            is MadeForYouUiState.Loading -> MadeForYouPlaceholders()

            is MadeForYouUiState.Ready -> LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("made_for_you_rail"),
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.items, key = { it.anime.id }) { result ->
                    MadeForYouCard(
                        result = result,
                        onClick = { onOpenTitle(result.anime) }
                    )
                }
            }

            is MadeForYouUiState.Empty -> MadeForYouNote(
                title = if (state.hasProfile) {
                    "No matches yet"
                } else {
                    "Tell us what you like"
                },
                body = if (state.hasProfile) {
                    "Your saved preferences match nothing in the dataset right now. Open Customize and widen them."
                } else {
                    "Pick a few genres or a favourite anime, and recommendations appear here."
                },
                actionLabel = "Set preferences",
                onAction = onCustomize
            )

            is MadeForYouUiState.Unavailable -> MadeForYouNote(
                title = "Recommendations are not connected",
                body = state.configurationKey?.let { key -> "${state.message} (Set $key.)" }
                    ?: state.message,
                actionLabel = "Learn more",
                onAction = onCustomize
            )
        }
    }
}

private fun subtitleFor(state: MadeForYouUiState): String = when (state) {
    is MadeForYouUiState.Ready -> state.targetTitle?.let { "Because you like $it" }
        ?: "From your taste profile"

    is MadeForYouUiState.Loading -> "Reading the dataset…"
    is MadeForYouUiState.Empty -> "Personalised picks from the anime dataset"
    is MadeForYouUiState.Unavailable -> "The dataset service is not configured"
    is MadeForYouUiState.Hidden -> ""
}

@Composable
private fun MadeForYouCard(
    result: RecommendationResult,
    onClick: () -> Unit
) {
    val anime = result.anime
    Column(
        modifier = Modifier
            .width(132.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("made_for_you_card")
    ) {
        Box(
            modifier = Modifier
                .width(132.dp)
                .height(188.dp)
                .clip(RoundedCornerShape(18.dp))
        ) {
            PosterPlaceholder(title = anime.displayTitle, modifier = Modifier.fillMaxSize())
            AsyncImage(
                model = anime.poster(),
                contentDescription = anime.displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = RecommendationText.formatPercentage(result.percentage),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = anime.displayTitle,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = recommendationMeta(result),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun recommendationMeta(result: RecommendationResult): String {
    val anime = result.anime
    val score = anime.score?.let { "${it.toInt()} score" }
    val genre = result.similarity.sharedGenres.firstOrNull()
    return listOfNotNull(score, genre).joinToString(" · ").ifEmpty { "Anime" }
}

@Composable
private fun MadeForYouPlaceholders() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .width(132.dp)
                    .height(188.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
            )
        }
    }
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
