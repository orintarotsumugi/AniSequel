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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.RecommendationResult
import com.anisequel.domain.recommend.RecommendationText
import com.anisequel.domain.ui.MadeForYouStyle
import com.anisequel.ui.components.ShimmerBox
import com.anisequel.ui.components.cards.PosterImage
import com.anisequel.ui.components.cards.PosterPlaceholder
import com.anisequel.ui.components.rememberShimmerPhase
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * The three small shapes of the Home recommendation rail.
 *
 * Kept apart from [MadeForYouSection] so the header actions are not tangled with
 * the card geometry. Every shape is small on purpose: the rail sits below the
 * sequel feed, and a full poster or a wide banner here would turn a discovery
 * shortcut into a second page.
 */
@Composable
internal fun MadeForYouRail(
    results: List<RecommendationResult>,
    style: MadeForYouStyle,
    onOpenTitle: (DatasetAnime) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .testTag("made_for_you_rail")
            .fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(results, key = { it.anime.id }) { result ->
            MadeForYouCard(
                result = result,
                style = style,
                onClick = { onOpenTitle(result.anime) }
            )
        }
    }
}

@Composable
private fun MadeForYouCard(
    result: RecommendationResult,
    style: MadeForYouStyle,
    onClick: () -> Unit
) {
    when (style) {
        MadeForYouStyle.ROWS -> MadeForYouRowCard(result = result, onClick = onClick)
        MadeForYouStyle.COMPACT -> MadeForYouPosterCard(
            result = result,
            width = 96.dp,
            height = 136.dp,
            titleLines = 2,
            showsMeta = true,
            onClick = onClick
        )
        MadeForYouStyle.MINI -> MadeForYouPosterCard(
            result = result,
            width = 72.dp,
            height = 102.dp,
            titleLines = 2,
            showsMeta = false,
            onClick = onClick
        )
    }
}

@Composable
private fun MadeForYouPosterCard(
    result: RecommendationResult,
    width: Dp,
    height: Dp,
    titleLines: Int,
    showsMeta: Boolean,
    onClick: () -> Unit
) {
    val anime = result.anime
    Column(
        modifier = Modifier
            .width(width)
            .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
            .clickable(onClick = onClick)
            .testTag("made_for_you_card")
    ) {
        Box(
            modifier = Modifier
                .width(width)
                .height(height)
                .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
        ) {
            PosterPlaceholder(title = anime.displayTitle, modifier = Modifier.fillMaxSize())
            anime.poster()?.let { url ->
                PosterImage(
                    url = url,
                    contentDescription = anime.displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            MatchBadge(
                percentage = result.percentage,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = anime.displayTitle,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = titleLines,
            overflow = TextOverflow.Ellipsis
        )
        if (showsMeta) {
            Text(
                text = recommendationMeta(result),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MadeForYouRowCard(
    result: RecommendationResult,
    onClick: () -> Unit
) {
    val anime = result.anime
    Row(
        modifier = Modifier
            .width(208.dp)
            .height(84.dp)
            .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(6.dp)
            .testTag("made_for_you_card"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(54.dp)
                .height(72.dp)
                .clip(RoundedCornerShape(ExpressiveShapes.SmallCorner))
        ) {
            PosterPlaceholder(title = anime.displayTitle, modifier = Modifier.fillMaxSize())
            anime.poster()?.let { url ->
                PosterImage(
                    url = url,
                    contentDescription = anime.displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            MatchBadge(
                percentage = result.percentage,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(3.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = anime.displayTitle,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = recommendationMeta(result),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MatchBadge(
    percentage: Double,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(ExpressiveShapes.full)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = RecommendationText.formatPercentage(percentage),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
internal fun MadeForYouPlaceholders(
    style: MadeForYouStyle,
    // Hoisted by Home's page skeleton so the rail shares its single clock;
    // a standalone Loading shelf gets its own driver through the default.
    phase: State<Float> = rememberShimmerPhase()
) {
    // These placeholders used to be flat colour boxes with no shimmer at all, so
    // the recommendations looked frozen while the rest of Home waited correctly.
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        userScrollEnabled = false
    ) {
        items(if (style == MadeForYouStyle.ROWS) 2 else 4) {
            when (style) {
                MadeForYouStyle.ROWS -> Row(
                    modifier = Modifier
                        .width(208.dp)
                        .height(84.dp)
                        .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ShimmerBox(
                        modifier = Modifier
                            .width(54.dp)
                            .height(72.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.SmallCorner),
                        phase = phase
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .height(11.dp),
                            shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                            phase = phase
                        )
                        Spacer(Modifier.height(4.dp))
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .height(11.dp),
                            shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                            phase = phase
                        )
                        Spacer(Modifier.height(6.dp))
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth(0.52f)
                                .height(9.dp),
                            shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                            phase = phase
                        )
                    }
                }

                MadeForYouStyle.COMPACT -> Column(modifier = Modifier.width(96.dp)) {
                    ShimmerBox(
                        modifier = Modifier
                            .width(96.dp)
                            .height(136.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
                        phase = phase
                    )
                    Spacer(Modifier.height(5.dp))
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .height(12.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                        phase = phase
                    )
                    Spacer(Modifier.height(4.dp))
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.74f)
                            .height(12.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                        phase = phase
                    )
                    Spacer(Modifier.height(3.dp))
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.56f)
                            .height(10.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                        phase = phase
                    )
                }

                MadeForYouStyle.MINI -> Column(modifier = Modifier.width(72.dp)) {
                    ShimmerBox(
                        modifier = Modifier
                            .width(72.dp)
                            .height(102.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
                        phase = phase
                    )
                    Spacer(Modifier.height(5.dp))
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .height(10.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                        phase = phase
                    )
                    Spacer(Modifier.height(4.dp))
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height(10.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                        phase = phase
                    )
                }
            }
        }
    }
}

private fun recommendationMeta(result: RecommendationResult): String {
    val anime = result.anime
    val score = anime.score?.let { "${it.toInt()} score" }
    val genre = result.similarity.sharedGenres.firstOrNull()
    return listOfNotNull(score, genre).joinToString(" · ").ifEmpty { "Anime" }
}
