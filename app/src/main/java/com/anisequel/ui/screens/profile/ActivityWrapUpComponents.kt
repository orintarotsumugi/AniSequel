package com.anisequel.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.usecase.ActivityWrapUp
import com.anisequel.domain.usecase.WrapUpFact
import com.anisequel.domain.usecase.WrapUpFactIcon
import com.anisequel.domain.usecase.WrapUpLifetimeStats
import com.anisequel.domain.usecase.WrapUpPeriodRecap
import com.anisequel.domain.usecase.WrapUpPeriodType
import com.anisequel.domain.usecase.WrapUpSelection
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressivePolygonSegmentedBar
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.components.expressive.SegmentedOption

/** Maps a fact tile's semantic icon family to the app's vector set. */
private fun factIcon(icon: WrapUpFactIcon): ImageVector = when (icon) {
    WrapUpFactIcon.CALENDAR -> AppVectorIcons.Calendar
    WrapUpFactIcon.CONSISTENCY -> AppVectorIcons.CheckCircle
    WrapUpFactIcon.STREAK -> AppVectorIcons.Trending
    WrapUpFactIcon.BUSIEST -> AppVectorIcons.Star
    WrapUpFactIcon.PACE -> AppVectorIcons.Schedule
    WrapUpFactIcon.COMPARISON -> AppVectorIcons.ProfileStats
}

/** The mode switch: monthly recap, yearly recap, or the whole history. */
@Composable
internal fun WrapUpModeBar(
    selectedType: WrapUpPeriodType,
    hasMonths: Boolean,
    hasYears: Boolean,
    onSelect: (WrapUpPeriodType) -> Unit,
    modifier: Modifier = Modifier
) {
    // Only offer a mode that has something to show. The old bar always drew
    // Month and Year even when the history held no months or years, so tapping
    // Year highlighted nothing and looked like a dead control.
    val types = buildList {
        if (hasMonths) add(WrapUpPeriodType.MONTH)
        if (hasYears) add(WrapUpPeriodType.YEAR)
        add(WrapUpPeriodType.ALL_TIME)
    }
    if (types.size <= 1) return
    val options = types.map { type ->
        when (type) {
            WrapUpPeriodType.MONTH -> SegmentedOption(label = "Month", icon = AppVectorIcons.Calendar)
            WrapUpPeriodType.YEAR -> SegmentedOption(label = "Year", icon = AppVectorIcons.StatReleaseYear)
            WrapUpPeriodType.ALL_TIME -> SegmentedOption(label = "All time", icon = AppVectorIcons.Trophy)
        }
    }
    val index = types.indexOf(selectedType).coerceAtLeast(0)
    ExpressivePolygonSegmentedBar(
        options = options,
        selectedIndex = index,
        onSelect = { selectedIndex ->
            types.getOrNull(selectedIndex)?.let(onSelect)
        },
        modifier = modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    )
}

/** Pickable months or years for the current mode. */
@Composable
internal fun WrapUpPeriodChips(
    wrapUp: ActivityWrapUp,
    selection: WrapUpSelection,
    onSelect: (WrapUpSelection) -> Unit,
    modifier: Modifier = Modifier
) {
    val options: List<Pair<WrapUpSelection, String>> = when (selection.type) {
        WrapUpPeriodType.MONTH -> wrapUp.months.map { it.selection to it.label }
        WrapUpPeriodType.YEAR -> wrapUp.years.map { WrapUpSelection.year(it) to it.toString() }
        WrapUpPeriodType.ALL_TIME -> emptyList()
    }
    if (options.isEmpty()) return
    LazyRow(
        modifier = modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(options, key = { it.first.toString() }) { (itemSelection, label) ->
            ExpressiveStateChip(
                label = label,
                selected = itemSelection == selection,
                onClick = { onSelect(itemSelection) },
                minTouchTargetHeight = 40.dp,
                role = Role.RadioButton
            )
        }
    }
}

/** The entry card under the Activity History calendar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WrapUpEntryCard(
    wrapUp: ActivityWrapUp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.tertiary
    Card(
        onClick = onClick,
        modifier = modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(ExpressiveShapes.pill)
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
                    text = "Your Wrap-Up",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (wrapUp.hasActivity) {
                        "Fun facts and streaks from your activity history"
                    } else {
                        "Recap your activity once you have some history"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = AppVectorIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** The big headline card: total changes, active days and consistency. */
@Composable
internal fun WrapUpHeroCard(
    recap: WrapUpPeriodRecap,
    modifier: Modifier = Modifier
) {
    val accent = chartSlotColor(0)
    val percent = (recap.consistency * 100f).coerceIn(0f, 100f)
    Card(
        modifier = modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.30f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Text(
                text = recap.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = recap.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = recap.totalChanges.toString(),
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (recap.totalChanges == 1) "list change" else "list changes",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WrapUpStatPill(
                    label = "Active days",
                    value = recap.activeDays.toString(),
                    modifier = Modifier.weight(1f)
                )
                WrapUpStatPill(
                    label = "Longest streak",
                    value = "${recap.longestStreak} ${if (recap.longestStreak == 1) "day" else "days"}",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Consistency",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${percent.toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { recap.consistency.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(ExpressiveShapes.pill),
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        }
    }
}

@Composable
private fun WrapUpStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Highlight tiles: active days, streak, busiest date, pace and comparison. */
@Composable
internal fun WrapUpFactsGrid(
    facts: List<WrapUpFact>,
    modifier: Modifier = Modifier
) {
    if (facts.isEmpty()) return
    Column(
        modifier = modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        facts.chunked(2).forEach { rowFacts ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowFacts.forEach { fact ->
                    WrapUpFactTile(fact = fact, modifier = Modifier.weight(1f))
                }
                if (rowFacts.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun WrapUpFactTile(
    fact: WrapUpFact,
    modifier: Modifier = Modifier
) {
    val accent = chartSlotColor(1)
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(ExpressiveShapes.pill)
                        .background(accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = factIcon(fact.icon),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = fact.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = fact.value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = fact.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Which weekdays the reader tends to be active on. */
@Composable
internal fun WrapUpWeekdayCard(
    recap: WrapUpPeriodRecap,
    modifier: Modifier = Modifier
) {
    val max = recap.weekdays.maxOfOrNull { it.activeDays } ?: 0
    ChartCard(
        title = "Weekly rhythm",
        icon = AppVectorIcons.Calendar,
        modifier = modifier,
        accentSlot = 2,
        trailing = recap.weekdays.maxByOrNull { it.activeDays }?.let { day ->
            if (day.activeDays > 0) "${day.fullLabel}s" else null
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            recap.weekdays.forEach { day ->
                val fraction = if (max > 0) day.activeDays.toFloat() / max else 0f
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = day.label.take(3),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(34.dp)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(ExpressiveShapes.pill)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    ) {
                        if (fraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction.coerceAtLeast(0.04f))
                                    .clip(ExpressiveShapes.pill)
                                    .background(chartSlotColor(2))
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = day.activeDays.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(28.dp)
                    )
                }
            }
        }
    }
}

/** Timeline of activity buckets: weeks, months or years depending on the mode. */
@Composable
internal fun WrapUpTimelineCard(
    recap: WrapUpPeriodRecap,
    modifier: Modifier = Modifier
) {
    if (recap.bars.isEmpty()) return
    val max = recap.bars.maxOfOrNull { it.changes } ?: 0
    ChartCard(
        title = "Activity timeline",
        icon = AppVectorIcons.StatScore,
        modifier = modifier,
        accentSlot = 3,
        trailing = if (recap.busiestDate != null) "Peak ${recap.busiestAmount}" else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            recap.bars.forEach { bar ->
                val fraction = if (max > 0) bar.changes.toFloat() / max else 0f
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(fraction.coerceAtLeast(0.03f))
                                .clip(ExpressiveShapes.pill)
                                .background(
                                    if (bar.highlight) {
                                        chartSlotColor(0)
                                    } else {
                                        chartSlotColor(3).copy(alpha = 0.55f)
                                    }
                                )
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = bar.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }
            }
        }
    }
}

/** Lifetime totals and top distributions from the profile statistics. */
@Composable
internal fun WrapUpLifetimeCard(
    lifetime: WrapUpLifetimeStats,
    modifier: Modifier = Modifier
) {
    val items = buildList {
        if (lifetime.episodesWatched > 0) {
            add("Episodes watched" to lifetime.episodesWatched.toString())
        }
        if (lifetime.minutesWatched > 0) {
            add("Watch time" to formatWatchTime(lifetime.minutesWatched))
        }
        if (lifetime.chaptersRead > 0) {
            add("Chapters read" to lifetime.chaptersRead.toString())
        }
        if (lifetime.volumesRead > 0) {
            add("Volumes read" to lifetime.volumesRead.toString())
        }
        lifetime.animeMeanScore?.let {
            add("Anime mean score" to formatMeanScore(it))
        }
        lifetime.mangaMeanScore?.let {
            add("Manga mean score" to formatMeanScore(it))
        }
        lifetime.topGenre?.let {
            add("Top genre" to "${it.name} (${it.count})")
        }
        lifetime.topStudio?.let {
            add("Top studio" to "${it.name} (${it.count})")
        }
        lifetime.topVoiceActor?.let {
            add("Top voice actor" to "${it.name} (${it.count})")
        }
        lifetime.topStartYear?.let {
            add("Top release year" to "${it.name} (${it.count})")
        }
        if (lifetime.activeDays > 0) {
            add("Total active days" to lifetime.activeDays.toString())
        }
        if (lifetime.longestStreak > 0) {
            add("Longest streak ever" to "${lifetime.longestStreak} days")
        }
    }
    if (items.isEmpty()) return
    ChartCard(
        title = "Lifetime highlights",
        icon = AppVectorIcons.Trophy,
        modifier = modifier,
        accentSlot = 4,
        trailing = "${lifetime.animeCount} anime · ${lifetime.mangaCount} manga"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { (label, value) ->
                        Column(modifier = Modifier.weight(1f)) {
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
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
