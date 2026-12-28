package com.anisequel.ui.screens.profile

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.usecase.WrapUpArchetype
import com.anisequel.domain.usecase.WrapUpLifetimeStats
import com.anisequel.domain.usecase.WrapUpLibraryHighlights
import com.anisequel.domain.usecase.WrapUpMediaBalance
import com.anisequel.domain.usecase.WrapUpMilestone
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.WavyProgressBar
import com.anisequel.ui.theme.asExpressiveEmphasis
import kotlin.math.min

/** The persona card: one readable character derived from genres and habits. */
@Composable
internal fun WrapUpArchetypeCard(
    archetype: WrapUpArchetype,
    modifier: Modifier = Modifier
) {
    val accent = chartSlotColor(3)
    val secondary = chartSlotColor(0)
    Card(
        modifier = modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = ExpressiveShapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Fixed-square decorative shapes; RoundedPolygon tokens are authored
            // on a square perimeter and stretched otherwise.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(112.dp)
                    .clip(wrapUpIconShape(1))
                    .background(accent.copy(alpha = 0.10f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(72.dp)
                    .clip(wrapUpIconShape(2))
                    .background(secondary.copy(alpha = 0.08f))
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.14f),
                                secondary.copy(alpha = 0.05f)
                            )
                        )
                    )
                    .padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(wrapUpIconShape(3))
                            .background(accent.copy(alpha = 0.20f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.Star,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Your anime persona",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = archetype.title,
                            style = MaterialTheme.typography.headlineSmall.asExpressiveEmphasis(),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!archetype.genre.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .clip(ExpressiveShapes.pill)
                            .background(secondary.copy(alpha = 0.16f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.StatGenre,
                            contentDescription = null,
                            tint = secondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Top genre · ${archetype.genre}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = secondary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = archetype.blurb,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** The busiest completion month, Wrapped style. */
@Composable
internal fun WrapUpBestMonthCard(
    library: WrapUpLibraryHighlights,
    modifier: Modifier = Modifier
) {
    val best = library.bestCompletionMonth ?: return
    if (best.count <= 0) return
    val accent = chartSlotColor(5)
    WrapUpCard(
        title = "Best month",
        icon = AppVectorIcons.Calendar,
        modifier = modifier,
        accentSlot = 5,
        trailing = "${best.count} ${if (best.count == 1) "title" else "titles"}",
        description = "The calendar month in which you completed the most anime, " +
            "drawn from the completion dates on your list."
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(wrapUpIconShape(5))
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppVectorIcons.Trending,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = best.name,
                    style = MaterialTheme.typography.titleLarge.asExpressiveEmphasis(),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Your biggest completion month so far",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Top formats folded from an anime or manga list. */
@Composable
internal fun WrapUpFormatsCard(
    library: WrapUpLibraryHighlights,
    modifier: Modifier = Modifier,
    title: String = "Top formats",
    accentSlot: Int = 0
) {
    val formats = library.topFormats
    if (formats.isEmpty()) return
    val max = formats.maxOf { it.count }.coerceAtLeast(1)
    WrapUpCard(
        title = title,
        icon = AppVectorIcons.StatStatus,
        modifier = modifier,
        accentSlot = accentSlot,
        trailing = "Lifetime",
        description = "How your list splits across TV, movie, OVA, ONA, special and other " +
            "formats. The bar length shows each format's share of the entries with one."
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            formats.take(5).forEachIndexed { index, row ->
                WrapUpBreakdownRow(
                    label = row.name,
                    value = row.count.toString(),
                    fraction = row.count.toFloat() / max,
                    accent = chartSlotColor(index)
                )
            }
        }
    }
}

/** Milestones: up to three unlocked wins and the next goal. */
@Composable
internal fun WrapUpMilestonesCard(
    milestones: List<WrapUpMilestone>,
    unlockedCount: Int = milestones.count { it.unlocked },
    modifier: Modifier = Modifier
) {
    if (milestones.isEmpty()) return
    val accent = chartSlotColor(1)
    WrapUpCard(
        title = "Milestones",
        icon = AppVectorIcons.Trophy,
        modifier = modifier,
        accentSlot = 1,
        trailing = "$unlockedCount unlocked",
        description = "Real milestones calculated from your episodes, chapters, watch time " +
            "and streak. Unlocked wins are marked; the next goal shows its progress bar."
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            milestones.forEachIndexed { index, milestone ->
                val tint = if (milestone.unlocked) accent else MaterialTheme.colorScheme.onSurfaceVariant
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(wrapUpIconShape(index))
                            .background(tint.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (milestone.unlocked) {
                                AppVectorIcons.CheckCircle
                            } else {
                                AppVectorIcons.Schedule
                            },
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = milestone.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = milestone.detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!milestone.unlocked) {
                            Spacer(modifier = Modifier.height(4.dp))
                            WavyProgressBar(
                                progress = { milestone.progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp),
                                color = accent,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Relative bar weights for the anime/manga split, with a minimum visible slice.
 *
 * The card used to test animeShare > 0.001f and < 0.999f, which dropped a
 * nonzero minority slice - one anime among a thousand manga entries, or the
 * reverse - even though both counts were on screen. Presence now follows the
 * counts, and each present side keeps enough weight to stay visible.
 */
internal fun mediaBalanceSplitWeights(balance: WrapUpMediaBalance): Pair<Float, Float> {
    val hasAnime = balance.animeCount > 0
    val hasManga = balance.mangaCount > 0
    return when {
        hasAnime && hasManga -> {
            val share = balance.animeShare.coerceIn(0f, 1f)
            val animeWeight = share.coerceIn(MIN_MEDIA_SPLIT_WEIGHT, 1f - MIN_MEDIA_SPLIT_WEIGHT)
            animeWeight to 1f - animeWeight
        }
        hasAnime -> 1f to 0f
        hasManga -> 0f to 1f
        else -> 0f to 0f
    }
}

private const val MIN_MEDIA_SPLIT_WEIGHT = 0.04f

/**
 * The anime/manga split bar, animated in the draw phase.
 *
 * The old bar swapped two weighted Row children, so every frame of the spring
 * re-measured the row. A Canvas keeps the proportions in one draw call and
 * animates the split from the left edge so switching periods reads as the
 * balance shifting rather than two bars jumping to new widths.
 */
@Composable
private fun MediaBalanceSplitBar(
    animeWeight: Float,
    mangaWeight: Float,
    animeColor: Color,
    mangaColor: Color,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }
    val progress = animateFloatAsState(
        targetValue = if (revealed) animeWeight.coerceIn(0f, 1f) else 0f,
        animationSpec = ExpressiveMotion.DefaultSpatial,
        label = "wrapup_media_balance_split"
    )
    Canvas(modifier = modifier) {
        val height = size.height
        val trackRadius = CornerRadius(height / 2f, height / 2f)
        drawRoundRect(color = trackColor, cornerRadius = trackRadius)
        val showAnime = animeWeight > 0f
        val showManga = mangaWeight > 0f
        if (!showAnime && !showManga) return@Canvas
        val gap = if (showAnime && showManga) 2.dp.toPx() else 0f
        val usable = (size.width - gap).coerceAtLeast(0f)
        val animated = progress.value.coerceIn(0f, 1f)
        val animeShare = if (showAnime) animated else 0f
        val mangaShare = when {
            !showManga -> 0f
            !showAnime -> 1f
            else -> (1f - animated).coerceIn(0f, 1f)
        }
        val animeWidth = usable * animeShare
        val mangaWidth = usable * mangaShare
        if (animeWidth > 0f) {
            val radius = min(height, animeWidth) / 2f
            drawRoundRect(
                color = animeColor,
                size = Size(animeWidth, height),
                cornerRadius = CornerRadius(radius, radius)
            )
        }
        if (mangaWidth > 0f) {
            val radius = min(height, mangaWidth) / 2f
            drawRoundRect(
                color = mangaColor,
                topLeft = Offset(animeWidth + gap, 0f),
                size = Size(mangaWidth, height),
                cornerRadius = CornerRadius(radius, radius)
            )
        }
    }
}

/** Anime versus manga balance, with episodes and chapters side by side. */
@Composable
internal fun WrapUpMediaBalanceCard(
    balance: WrapUpMediaBalance,
    modifier: Modifier = Modifier
) {
    if (!balance.hasData) return
    val animeAccent = chartSlotColor(0)
    val mangaAccent = chartSlotColor(2)
    val (animeWeight, mangaWeight) = mediaBalanceSplitWeights(balance)
    val entriesLabel = if (balance.totalEntries == 1) "1 entry" else "${balance.totalEntries} entries"
    WrapUpCard(
        title = "Anime vs manga",
        icon = AppVectorIcons.StatGenre,
        modifier = modifier,
        accentSlot = 2,
        trailing = entriesLabel,
        description = "How your anime and manga libraries compare. The split bar shows entry " +
            "counts while the tiles below total episodes watched and chapters read."
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Only draw the split when there are list entries to split. Stats
            // can carry episode/chapter totals without any entries, and a
            // zero-entry balance used to render as a full manga bar.
            if (balance.hasEntries) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Anime ${balance.animeCount}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = animeAccent
                    )
                    Text(
                        text = "Manga ${balance.mangaCount}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = mangaAccent
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                MediaBalanceSplitBar(
                    animeWeight = animeWeight,
                    mangaWeight = mangaWeight,
                    animeColor = animeAccent,
                    mangaColor = mangaAccent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BalanceStat(
                    label = "Episodes",
                    value = balance.episodesWatched.toString(),
                    accent = animeAccent,
                    modifier = Modifier.weight(1f)
                )
                BalanceStat(
                    label = "Chapters",
                    value = balance.chaptersRead.toString(),
                    accent = mangaAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BalanceStat(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(ExpressiveShapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = accent
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Favourite studio, voice actor and release era in one compact spotlight. */
@Composable
internal fun WrapUpStudioSpotlightCard(
    lifetime: WrapUpLifetimeStats,
    modifier: Modifier = Modifier
) {
    val studio = lifetime.topStudio
    val voice = lifetime.topVoiceActor
    val startYear = lifetime.topStartYear
    if (studio == null && voice == null && startYear == null) return
    val accent = chartSlotColor(4)
    WrapUpCard(
        title = "Top studio, cast & era",
        icon = AppVectorIcons.ProfileStats,
        modifier = modifier,
        accentSlot = 4,
        trailing = "Leaders",
        description = "The single highest-ranked studio, voice actor and release era from " +
            "your AniList statistics - the leaders behind the full rankings further down."
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            studio?.let { row ->
                SpotlightTile(
                    label = "Studio",
                    value = row.name,
                    accent = accent,
                    shapeSlot = 0,
                    modifier = Modifier.weight(1f)
                )
            }
            voice?.let { row ->
                SpotlightTile(
                    label = "Voice actor",
                    value = row.name,
                    accent = chartSlotColor(1),
                    shapeSlot = 1,
                    modifier = Modifier.weight(1f)
                )
            }
            startYear?.let { row ->
                SpotlightTile(
                    label = "Release era",
                    value = row.name,
                    accent = chartSlotColor(2),
                    shapeSlot = 2,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SpotlightTile(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    shapeSlot: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(ExpressiveShapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(wrapUpIconShape(shapeSlot))
                .background(accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppVectorIcons.Star,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
