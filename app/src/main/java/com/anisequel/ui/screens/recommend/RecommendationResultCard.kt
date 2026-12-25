package com.anisequel.ui.screens.recommend

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import com.anisequel.domain.recommend.RecommendationResult
import com.anisequel.domain.recommend.RecommendationText
import com.anisequel.ui.components.cards.PosterPlaceholder
import com.anisequel.ui.viewmodel.QuickAddStatus
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * One recommendation: art, the numbers that earned it, and why.
 *
 * The match percentage is the engine's own figure, and the shared genres/tags
 * printed underneath are the exact lists it was computed from — the card cannot
 * say "95% match" over an empty explanation, because every ranked row shares
 * at least one measured trait (a genre when the target has genres, otherwise a
 * tag).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecommendationResultCard(
    result: RecommendationResult,
    planningStatus: QuickAddStatus,
    onOpen: () -> Unit,
    onAddToPlanning: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val anime = result.anime

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ExpressiveShapes.ExtraLargeCorner))
            .clickable(onClick = onOpen)
            .testTag("recommendation_result"),
        shape = RoundedCornerShape(ExpressiveShapes.ExtraLargeCorner),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    modifier = Modifier
                        .width(84.dp)
                        .height(120.dp)
                        .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
                ) {
                    PosterPlaceholder(
                        title = anime.displayTitle,
                        modifier = Modifier.fillMaxSize()
                    )
                    AsyncImage(
                        model = anime.poster(),
                        contentDescription = anime.displayTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = anime.displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(7.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MatchPill(percentage = result.percentage)
                        anime.libraryStatus?.let { status ->
                            TraitChip(text = libraryLabel(status), emphasised = true)
                        }
                    }
                    Spacer(modifier = Modifier.height(7.dp))
                    Text(
                        text = metaLine(result),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = result.explanation,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (result.similarity.sharedGenres.isNotEmpty() || result.sharedTags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    result.similarity.sharedGenres.take(4).forEach { genre ->
                        TraitChip(text = genre, emphasised = true)
                    }
                    // Only the tags that are *shared*: an unshared tag here would
                    // be a reason that was not actually used in the score.
                    result.sharedTags.take(3).forEach { tag ->
                        TraitChip(text = tag, emphasised = false)
                    }
                }
            }

            if (onAddToPlanning != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.weight(1f))
                    val onList = !anime.libraryStatus.isNullOrBlank()
                    TextButton(
                        onClick = onAddToPlanning,
                        enabled = !onList &&
                            !planningStatus.isAddingToPlanning &&
                            !planningStatus.isAddedToPlanning,
                        modifier = Modifier.testTag("recommendation_add_planning")
                    ) {
                        Text(
                            when {
                                onList -> libraryLabel(anime.libraryStatus)
                                planningStatus.isAddedToPlanning -> "In Planning"
                                planningStatus.isAddingToPlanning -> "Adding…"
                                else -> "Add to Planning"
                            }
                        )
                    }
                }
            }

            planningStatus.error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun MatchPill(percentage: Double) {
    Surface(
        shape = ExpressiveShapes.full,
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Text(
            text = "${RecommendationText.formatPercentage(percentage)} match",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun TraitChip(text: String, emphasised: Boolean) {
    val container = if (emphasised) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val content = if (emphasised) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .clip(ExpressiveShapes.full)
            .background(container)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            maxLines = 1
        )
    }
}

/** AniList's enum as the label a reader would use on their own list. */
private fun libraryLabel(status: String?): String = when (status?.uppercase()) {
    "CURRENT" -> "Watching"
    "COMPLETED" -> "Completed"
    "PLANNING" -> "Planning"
    "PAUSED" -> "Paused"
    "DROPPED" -> "Dropped"
    "REPEATING" -> "Rewatching"
    else -> "On your list"
}

/** "TV · 24 eps · 84" — only the parts the row actually has. */
private fun metaLine(result: RecommendationResult): String {
    val anime = result.anime
    val parts = buildList {
        anime.type?.takeIf { it.isNotBlank() }?.let { add(it.uppercase()) }
        anime.episodes?.let { add("$it eps") }
        anime.score?.let { add("${it.toInt()} score") }
        anime.seasonYear?.let { add(it.toString()) }
    }
    return if (parts.isEmpty()) "Anime" else parts.joinToString(" · ")
}
