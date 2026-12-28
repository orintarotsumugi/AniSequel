/*
 * Contains Wrap-Up UI originally written for AniSequel. The busiest-weekday
 * line, busiest-month line and open-ended streak labels added on 2026-12-26
 * are adapted behaviour from AniSync (https://github.com/Marco-9456/AniSync)
 * by Marco-9456 / Mohammed.Aldakhil (https://github.com/Marco-9456), licensed
 * under the GNU General Public License v3.0. Upstream references:
 * ActivityInsights.kt and RecapStory.kt. See THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.ui.screens.profile

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.usecase.ActivityWrapUp
import com.anisequel.domain.usecase.WrapUpBar
import com.anisequel.domain.usecase.busiestMonthSummary
import com.anisequel.domain.usecase.busiestWeekdaySummary
import com.anisequel.domain.usecase.WrapUpFact
import com.anisequel.domain.usecase.WrapUpFactIcon
import com.anisequel.domain.usecase.WrapUpLifetimeStats
import com.anisequel.domain.usecase.WrapUpPeriodRecap
import com.anisequel.domain.usecase.WrapUpPeriodType
import com.anisequel.domain.usecase.WrapUpSelection
import com.anisequel.domain.usecase.dayCountLabel
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.AnimatedCounterText
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressivePolygonSegmentedBar
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.components.expressive.HeroMotionScope
import com.anisequel.ui.components.expressive.SegmentedOption
import com.anisequel.ui.components.expressive.WavyProgressBar
import com.anisequel.ui.components.expressive.rememberHeroArrivalScale
import com.anisequel.ui.theme.asExpressiveDisplay
import com.anisequel.ui.theme.asExpressiveEmphasis
import kotlin.math.min
import kotlin.math.roundToInt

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
    val index = types.indexOf(selectedType).takeIf { it >= 0 } ?: types.lastIndex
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
        contentPadding = PaddingValues(horizontal = 16.dp),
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
    val accent = chartSlotColor(0)
    val secondary = chartSlotColor(3)
    Card(
        onClick = onClick,
        modifier = modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth(),
        shape = ExpressiveShapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.12f),
                            secondary.copy(alpha = 0.04f)
                        )
                    )
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(wrapUpIconShape(1))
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
                        "Persona, timelines, top formats and milestones"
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
    // The Wrap-Up headline is the other hero moment beside Home's greeting:
    // its arrival gets the louder hero spring while the fact tiles and lists
    // around it stay on the quiet standard tokens.
    HeroMotionScope {
        WrapUpHeroCardContent(recap = recap, modifier = modifier)
    }
}

@Composable
private fun WrapUpHeroCardContent(
    recap: WrapUpPeriodRecap,
    modifier: Modifier = Modifier
) {
    val accent = chartSlotColor(0)
    val accent2 = chartSlotColor(3)
    // Rounded, matching the fact tile and the exported card. This used to
    // truncate with toInt(), so 2/3 of a month read 66% here and 67% below.
    val percent = (recap.consistency * 100f).coerceIn(0f, 100f).roundToInt()
    val arrival = rememberHeroArrivalScale(recap.title)
    Card(
        modifier = modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .graphicsLayer {
                scaleX = arrival.value
                scaleY = arrival.value
            },
        shape = ExpressiveShapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Decorative polygons stay on fixed squares; see ExpressiveShapes.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(150.dp)
                    .clip(wrapUpIconShape(1))
                    .background(accent.copy(alpha = 0.12f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(80.dp)
                    .clip(wrapUpIconShape(2))
                    .background(accent2.copy(alpha = 0.08f))
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.14f),
                                accent2.copy(alpha = 0.05f)
                            )
                        )
                    )
                    .padding(24.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = recap.title,
                            style = MaterialTheme.typography.headlineSmall.asExpressiveEmphasis(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = recap.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(wrapUpIconShape(0))
                            .background(accent.copy(alpha = 0.20f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.Trophy,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    AnimatedCounterText(
                        count = recap.totalChanges,
                        style = MaterialTheme.typography.displayLarge.asExpressiveDisplay(),
                        color = accent,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (recap.totalChanges == 1) "list change" else "list changes",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    WrapUpStatPill(
                        label = "Active days",
                        value = recap.activeDays.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    WrapUpStatPill(
                        label = "Longest streak",
                        value = dayCountLabel(recap.longestStreak, recap.longestStreakOpenEnded),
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
                        text = "$percent%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                WavyProgressBar(
                    progress = { recap.consistency.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }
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
            .clip(ExpressiveShapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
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
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        var slot = 0
        facts.chunked(2).forEach { rowFacts ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowFacts.forEach { fact ->
                    WrapUpFactTile(
                        fact = fact,
                        accentSlot = slot,
                        modifier = Modifier.weight(1f)
                    )
                    slot += 1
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
    accentSlot: Int,
    modifier: Modifier = Modifier
) {
    val accent = chartSlotColor(accentSlot)
    Card(
        modifier = modifier,
        shape = ExpressiveShapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.16f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(accent.copy(alpha = 0.08f), Color.Transparent)
                    )
                )
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(wrapUpIconShape(accentSlot))
                        .background(accent.copy(alpha = 0.20f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = factIcon(fact.icon),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = fact.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = fact.value,
                style = MaterialTheme.typography.titleLarge,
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
    val insight = busiestWeekdaySummary(recap)
    val accent = chartSlotColor(2)
    WrapUpCard(
        title = "Weekly rhythm",
        icon = AppVectorIcons.Calendar,
        modifier = modifier,
        accentSlot = 2,
        trailing = recap.weekdays.maxByOrNull { it.activeDays }?.let { day ->
            if (day.activeDays > 0) "${day.fullLabel}s" else null
        },
        description = "Which weekdays you log the most activity on in this period. " +
            "Each bar counts active days, and the busiest weekday is tinted."
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            recap.weekdays.forEach { day ->
                val fraction = if (max > 0) day.activeDays.toFloat() / max else 0f
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = day.label.take(3),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.width(42.dp)
                    )
                    WrapUpAnimatedBar(
                        fraction = fraction,
                        color = if (fraction >= 1f && max > 0) chartSlotColor(0) else accent,
                        modifier = Modifier
                            .weight(1f)
                            .height(14.dp),
                        label = "wrapup_weekday_${day.dayOfWeek.name}"
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = day.activeDays.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(32.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End
                    )
                }
            }
            if (insight != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = insight,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * The amount on the tallest timeline bucket.
 *
 * The card's trailing pill used to print busiestAmount, which is a single
 * day's count, beside bars that are week/month/year sums - so the label said
 * "Peak 4" while the tinted column was 12. The bucket sum is the value the
 * chart actually shows.
 */
internal fun timelinePeakAmount(recap: WrapUpPeriodRecap): Int? =
    recap.bars.maxOfOrNull { it.changes }?.takeIf { it > 0 }

/** Timeline of activity buckets: weeks, months or years depending on the mode. */
@Composable
internal fun WrapUpTimelineCard(
    recap: WrapUpPeriodRecap,
    modifier: Modifier = Modifier
) {
    if (recap.bars.isEmpty()) return
    val max = recap.bars.maxOfOrNull { it.changes } ?: 0
    val many = recap.bars.size > 8
    val insight = busiestMonthSummary(recap)
    val accent = chartSlotColor(3)
    WrapUpCard(
        title = "Activity timeline",
        icon = AppVectorIcons.StatScore,
        modifier = modifier,
        accentSlot = 3,
        trailing = timelinePeakAmount(recap)?.let { "Peak $it" },
        description = "Your logged activity across the period's buckets - weeks for a month, " +
            "months for a year, and years for all time. The tallest bar is the peak."
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (many) Modifier.horizontalScroll(rememberScrollState()) else Modifier
                    )
                    .height(200.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                recap.bars.forEach { bar ->
                    WrapUpTimelineBar(
                        bar = bar,
                        max = max,
                        accent = accent,
                        modifier = if (many) Modifier.width(34.dp) else Modifier.weight(1f)
                    )
                }
            }
            if (insight != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = insight,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * A vertical pill column whose height animates in the draw phase.
 *
 * Split from [WrapUpTimelineBar] so the bar can stay a plain Canvas: animating
 * `fillMaxHeight` used to re-measure every column in the row on every frame.
 */
@Composable
private fun WrapUpVerticalBar(
    fraction: Float,
    color: Color,
    label: String,
    modifier: Modifier = Modifier
) {
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }
    val progress = animateFloatAsState(
        targetValue = if (revealed) fraction.coerceIn(0f, 1f) else 0f,
        animationSpec = ExpressiveMotion.DefaultSpatial,
        label = label
    )
    Canvas(modifier = modifier) {
        val value = progress.value.coerceIn(0f, 1f)
        if (value <= 0f) return@Canvas
        val barHeight = size.height * value.coerceAtLeast(0.05f).coerceAtMost(1f)
        val radius = min(size.width, barHeight) / 2f
        drawRoundRect(
            color = color,
            topLeft = Offset(0f, size.height - barHeight),
            size = Size(size.width, barHeight),
            cornerRadius = CornerRadius(radius, radius)
        )
    }
}

@Composable
private fun WrapUpTimelineBar(
    bar: WrapUpBar,
    max: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val rawFraction = if (max > 0) bar.changes.toFloat() / max else 0f
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            // A zero bucket used to draw a 3% stub, which made empty months
            // look like they had activity. Draw nothing unless changes > 0.
            if (bar.changes > 0) {
                WrapUpVerticalBar(
                    fraction = rawFraction,
                    color = if (bar.highlight) chartSlotColor(0) else accent.copy(alpha = 0.55f),
                    label = "wrapup_bar_${bar.label}",
                    modifier = Modifier.fillMaxSize()
                )
            }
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

/**
 * The tiles shown on the Lifetime highlights card.
 *
 * A profile can have anime/manga entries without any episode, minute or score
 * totals yet (stats often load after the list). The old card only collected
 * watch-measure tiles, returned before drawing, and hid the only lifetime data
 * the profile had. Fall back to the entry counts in that case.
 */
internal fun wrapUpLifetimeItems(lifetime: WrapUpLifetimeStats): List<Pair<String, String>> {
    val measures = buildList {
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
        if (lifetime.activeDays > 0) {
            add("Total active days" to lifetime.activeDays.toString())
        }
        if (lifetime.longestStreak > 0) {
            add(
                "Longest streak ever" to dayCountLabel(
                    lifetime.longestStreak,
                    lifetime.longestStreakOpenEnded
                )
            )
        }
    }
    if (measures.isNotEmpty()) return measures
    return buildList {
        if (lifetime.animeCount > 0) add("Anime entries" to lifetime.animeCount.toString())
        if (lifetime.mangaCount > 0) add("Manga entries" to lifetime.mangaCount.toString())
    }
}

/** Lifetime totals and top distributions from the profile statistics. */
@Composable
internal fun WrapUpLifetimeCard(
    lifetime: WrapUpLifetimeStats,
    modifier: Modifier = Modifier
) {
    val items = wrapUpLifetimeItems(lifetime)
    if (items.isEmpty()) return
    WrapUpCard(
        title = "Lifetime highlights",
        icon = AppVectorIcons.Trophy,
        modifier = modifier,
        accentSlot = 4,
        trailing = "${lifetime.animeCount} anime · ${lifetime.mangaCount} manga",
        description = "Your all-time totals from the list history and AniList profile " +
            "statistics: watch time, chapters, scores, active days and longest streak."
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
                    row.forEachIndexed { index, (label, value) ->
                        LifetimeTile(
                            label = label,
                            value = value,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LifetimeTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(ExpressiveShapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
