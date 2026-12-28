package com.anisequel.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.formatLabelOf
import com.anisequel.domain.usecase.WrapUpLifetimeStats
import com.anisequel.domain.usecase.WrapUpLibraryHighlights
import com.anisequel.domain.usecase.WrapUpOtakuLevel
import com.anisequel.domain.usecase.WrapUpPeriodRecap
import com.anisequel.domain.usecase.WrapUpPeriodType
import com.anisequel.domain.usecase.WrapUpTitle
import com.anisequel.domain.usecase.chapterCountLabel
import com.anisequel.domain.usecase.episodeCountLabel
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.WavyProgressBar
import com.anisequel.ui.theme.asExpressiveDisplay
import coil.compose.AsyncImage

internal fun WrapUpTitle.metaLine(): String {
    // formatLabelOf(null) defaults to "TV", which is right for a picker but
    // wrong on a recap row: it turned an unknown format into a claim that the
    // title was a TV series. Omit it when AniList did not supply one. Manga
    // formats use the manga labels (Manhwa, Manhua...) instead.
    val format = format?.takeIf { it.isNotBlank() }?.let { formatLabelOf(it, isManga = isManga) }
    val progress = if (isManga) {
        when {
            chaptersRead > 0 && totalChapters != null ->
                "$chaptersRead / ${chapterCountLabel(totalChapters)}"
            chaptersRead > 0 -> chapterCountLabel(chaptersRead)
            totalChapters != null -> chapterCountLabel(totalChapters)
            else -> null
        }
    } else {
        when {
            watchedEpisodes > 0 && totalEpisodes != null ->
                "$watchedEpisodes / ${episodeCountLabel(totalEpisodes)}"
            watchedEpisodes > 0 -> episodeCountLabel(watchedEpisodes)
            totalEpisodes != null -> episodeCountLabel(totalEpisodes)
            else -> null
        }
    }
    return listOfNotNull(format, progress, completedLabel).joinToString(" • ")
}

internal fun titleScore(score: Double?): String? =
    score?.takeIf { it > 0.0 }?.let { formatMeanScore(it) }

/**
 * The summary line above the completed titles.
 *
 * The recap's completedEpisodes value was already computed for every period
 * but no card printed it, so the one number that tells the reader how much
 * they finished in the period stayed invisible.
 */
internal fun completedEpisodesSummary(recap: WrapUpPeriodRecap): String? {
    if (recap.completedEpisodes <= 0) return null
    return "${episodeCountLabel(recap.completedEpisodes)} in completed titles"
}

internal fun completedChaptersSummary(recap: WrapUpPeriodRecap): String? {
    if (recap.completedChapters <= 0) return null
    return "${chapterCountLabel(recap.completedChapters)} in completed manga"
}

@Composable
private fun WrapUpTitleCover(
    coverUrl: String?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(width = 40.dp, height = 56.dp)
            .clip(ExpressiveShapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) {
        if (coverUrl != null) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = AppVectorIcons.SourceBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun WrapUpTitleRow(
    title: WrapUpTitle,
    accent: Color,
    modifier: Modifier = Modifier,
    rank: Int? = null,
    subtitle: String = title.metaLine(),
    trailing: String? = titleScore(title.score)
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (rank != null) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(ExpressiveShapes.pill)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = rank.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
        }
        WrapUpTitleCover(coverUrl = title.coverUrl)
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = accent
            )
        }
    }
}

/** Completed or finished titles whose completion date falls in the selected period. */
@Composable
internal fun WrapUpCompletedCard(
    recap: WrapUpPeriodRecap,
    modifier: Modifier = Modifier
) {
    if (recap.completedCount <= 0 || recap.completedTitles.isEmpty()) return
    val accent = chartSlotColor(0)
    val heading = when (recap.selection.type) {
        WrapUpPeriodType.MONTH -> "Watched in ${recap.title}"
        WrapUpPeriodType.YEAR -> "Watched in ${recap.selection.year ?: recap.title}"
        WrapUpPeriodType.ALL_TIME -> "Completed titles"
    }
    WrapUpCard(
        title = heading,
        icon = AppVectorIcons.CheckCircle,
        modifier = modifier,
        accentSlot = 0,
        trailing = "${recap.completedCount} ${if (recap.completedCount == 1) "title" else "titles"}",
        description = "Anime you finished in this period, taken from the completion dates " +
            "on your list. Episode totals appear above the newest titles."
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            completedEpisodesSummary(recap)?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            recap.completedTitles.forEach { title ->
                WrapUpTitleRow(title = title, accent = accent)
            }
            if (recap.completedCount > recap.completedTitles.size) {
                Text(
                    text = "Newest ${recap.completedTitles.size} of ${recap.completedCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

/** Completed manga whose completion date falls in the selected period. */
@Composable
internal fun WrapUpMangaCompletedCard(
    recap: WrapUpPeriodRecap,
    modifier: Modifier = Modifier
) {
    if (recap.completedMangaCount <= 0 || recap.completedMangaTitles.isEmpty()) return
    val accent = chartSlotColor(2)
    val heading = when (recap.selection.type) {
        WrapUpPeriodType.MONTH -> "Read in ${recap.title}"
        WrapUpPeriodType.YEAR -> "Read in ${recap.selection.year ?: recap.title}"
        WrapUpPeriodType.ALL_TIME -> "Completed manga"
    }
    WrapUpCard(
        title = heading,
        icon = AppVectorIcons.SourceBook,
        modifier = modifier,
        accentSlot = 2,
        trailing = "${recap.completedMangaCount} ${if (recap.completedMangaCount == 1) "title" else "titles"}",
        description = "Manga you finished in this period, taken from the completion dates " +
            "on your list. Chapter totals appear above the newest titles."
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            completedChaptersSummary(recap)?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            recap.completedMangaTitles.forEach { title ->
                WrapUpTitleRow(title = title, accent = accent)
            }
            if (recap.completedMangaCount > recap.completedMangaTitles.size) {
                Text(
                    text = "Newest ${recap.completedMangaTitles.size} of ${recap.completedMangaCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

/** The list's longest watches by episode count. */
@Composable
internal fun WrapUpMostWatchedCard(
    library: WrapUpLibraryHighlights,
    modifier: Modifier = Modifier
) {
    if (library.mostWatched.isEmpty()) return
    val accent = chartSlotColor(3)
    WrapUpCard(
        title = "Most watched anime",
        icon = AppVectorIcons.Trending,
        modifier = modifier,
        accentSlot = 3,
        trailing = library.completedCount
            .takeIf { it > 0 }
            ?.let { "$it completed" },
        description = "The anime on your list with the most episodes watched, ranked from " +
            "the top. Progress comes from your saved list entries."
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            library.mostWatched.forEachIndexed { index, title ->
                WrapUpTitleRow(
                    title = title,
                    accent = accent,
                    rank = index + 1
                )
            }
        }
    }
}

/** The manga list's longest reads by chapter count. */
@Composable
internal fun WrapUpMostReadMangaCard(
    library: WrapUpLibraryHighlights,
    modifier: Modifier = Modifier
) {
    if (library.mostWatched.isEmpty()) return
    val accent = chartSlotColor(2)
    WrapUpCard(
        title = "Most read manga",
        icon = AppVectorIcons.SourceBook,
        modifier = modifier,
        accentSlot = 2,
        trailing = library.completedCount
            .takeIf { it > 0 }
            ?.let { "$it completed" },
        description = "The manga on your list with the most chapters read, ranked from the " +
            "top. Progress comes from your saved list entries."
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            library.mostWatched.forEachIndexed { index, title ->
                WrapUpTitleRow(
                    title = title,
                    accent = accent,
                    rank = index + 1
                )
            }
        }
    }
}

/** Lifetime average score and the list's highest-rated titles. */
@Composable
internal fun WrapUpScoreCard(
    library: WrapUpLibraryHighlights,
    modifier: Modifier = Modifier,
    title: String = "Score snapshot",
    averageLabel: String = "average anime score",
    fallbackLabel: String = "from your AniList score stats",
    accentSlot: Int = 4
) {
    val average = library.averageScore?.takeIf { it > 0.0 }
    if (average == null && library.topRated.isEmpty()) return
    val accent = chartSlotColor(accentSlot)
    WrapUpCard(
        title = title,
        icon = AppVectorIcons.Star,
        modifier = modifier,
        accentSlot = accentSlot,
        trailing = library.scoredCount
            .takeIf { it > 0 }
            ?.let { "$it scored" },
        description = "Your average score across scored entries, followed by the " +
            "highest-rated titles on the list."
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (average != null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = formatMeanScore(average),
                        style = MaterialTheme.typography.headlineMedium.asExpressiveDisplay(),
                        color = accent
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (library.scoredCount > 0) {
                            averageLabel
                        } else {
                            fallbackLabel
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }
            if (library.topRated.isNotEmpty()) {
                if (average != null) Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Top rated",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                library.topRated.forEachIndexed { index, title ->
                    WrapUpTitleRow(
                        title = title,
                        accent = accent,
                        rank = index + 1
                    )
                }
            }
        }
    }
}

/** The watch-hours tier card. */
@Composable
internal fun WrapUpOtakuLevelCard(
    lifetime: WrapUpLifetimeStats,
    level: WrapUpOtakuLevel,
    modifier: Modifier = Modifier
) {
    // No watch time means no tier to celebrate; a zero-minute profile used to
    // get a Level 1 "Newcomer" card with an empty progress bar.
    if (!lifetime.hasWatchTime) return
    val accent = chartSlotColor(5)
    WrapUpCard(
        title = "Otaku level",
        icon = AppVectorIcons.Trophy,
        modifier = modifier,
        accentSlot = 5,
        trailing = "Level ${level.rank}",
        description = "Your watch-time tier, calculated from the minutes in your AniList " +
            "statistics. The bar tracks progress toward the next tier."
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(wrapUpIconShape(5))
                        .background(accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Trophy,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = level.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = level.blurb,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${formatWatchTime(lifetime.minutesWatched)} watched",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val nextTitle = level.nextTitle
                val nextFloor = level.nextHoursFloor
                Text(
                    text = if (nextTitle != null && nextFloor != null) {
                        val remaining = (nextFloor - level.watchHours).coerceAtLeast(1)
                        "${remaining}h to $nextTitle"
                    } else {
                        "Top tier reached"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            WavyProgressBar(
                progress = { level.progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        }
    }
}

/** Loading or failure note for the list-derived cards. */
@Composable
internal fun WrapUpLibraryStatusNote(
    busy: Boolean,
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(ExpressiveShapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (busy) {
            ExpressiveLoadingIndicator(
                modifier = Modifier.size(18.dp),
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            Icon(
                imageVector = AppVectorIcons.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        if (!busy) {
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(onClick = onRetry) {
                Text(
                    text = "Retry",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
