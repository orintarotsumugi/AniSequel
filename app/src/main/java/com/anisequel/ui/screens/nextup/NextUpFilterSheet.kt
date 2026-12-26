package com.anisequel.ui.screens.nextup

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.domain.discovery.ChoiceFilterSpec
import com.anisequel.domain.discovery.DateFilterSpec
import com.anisequel.domain.discovery.DiscoveryFilterControl
import com.anisequel.domain.discovery.DiscoveryFilterGroup
import com.anisequel.domain.discovery.DiscoveryFilterId
import com.anisequel.domain.discovery.DiscoveryFilterSpec
import com.anisequel.domain.discovery.DiscoveryFilterState
import com.anisequel.domain.discovery.DiscoveryMedia
import com.anisequel.domain.discovery.DiscoveryMediaType
import com.anisequel.domain.discovery.GenreMatchMode
import com.anisequel.domain.discovery.RangeFilterSpec
import com.anisequel.domain.discovery.formatDiscoveryDate
import com.anisequel.domain.discovery.matching
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.rememberBoundSliderState
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
import com.anisequel.ui.components.expressive.ExpressiveSegmentedBar
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * The filter sheet edits a draft; nothing reaches the deck until Apply.
 *
 * That is not ceremony. Every rule here can empty the pool, and the deck is the
 * only thing that can say *why* it emptied. Applying on each tap would rebuild
 * the card stack and its suggestion list several times while the reader is
 * still choosing, then leave them on a "no results" panel for a selection they
 * were about to finish.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NextUpFilterSheet(
    mediaType: DiscoveryMediaType,
    pool: List<DiscoveryMedia>,
    active: DiscoveryFilterState,
    specs: List<DiscoveryFilterSpec>,
    sheetState: SheetState,
    onApply: (DiscoveryFilterState) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draft by remember(mediaType) { mutableStateOf(active) }
    var matchCount by remember(mediaType) {
        mutableIntStateOf(pool.matching(active, specs).size)
    }
    LaunchedEffect(draft, pool, specs) {
        // A slider can emit dozens of drafts per second. Filtering two thousand
        // titles synchronously in composition made the sheet stutter; the count
        // now runs off the main thread and a newer draft cancels the old count.
        matchCount = withContext(Dispatchers.Default) {
            pool.matching(draft, specs).size
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier.testTag("next_up_filter_sheet"),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Filter ${mediaType.label}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "$matchCount of ${pool.size} planned title" +
                            if (pool.size == 1) "" else "s",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!draft.isEmpty || draft.includeUnknown) {
                        TextButton(
                            onClick = { draft = DiscoveryFilterState() },
                            modifier = Modifier.testTag("next_up_filter_reset")
                        ) {
                            Text("Reset")
                        }
                    }
                    TextButton(onClick = { onApply(normalize(draft, pool, specs)) }) {
                        Text("Apply")
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                DiscoveryFilterGroup.entries.forEach { group ->
                    val groupSpecs = specs.filter { it.group == group }
                    if (groupSpecs.isEmpty()) return@forEach
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = group.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    groupSpecs.forEach { spec ->
                        when (spec) {
                            is ChoiceFilterSpec -> ChoiceSpecSection(
                                spec = spec,
                                pool = pool,
                                draft = draft,
                                onDraft = { draft = it }
                            )

                            is RangeFilterSpec -> RangeSpecSection(
                                spec = spec,
                                pool = pool,
                                draft = draft,
                                onDraft = { draft = it }
                            )

                            is DateFilterSpec -> DateSpecSection(
                                spec = spec,
                                pool = pool,
                                draft = draft,
                                onDraft = { draft = it }
                            )

                            else -> Unit
                        }
                    }
                }

                if (specs.any { it.control != DiscoveryFilterControl.CHOICES }) {
                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Include missing data",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Titles without a score, count or complete date pass " +
                                    "the range filters instead of disappearing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = draft.includeUnknown,
                            onCheckedChange = {
                                draft = draft.copy(includeUnknown = it)
                            },
                            modifier = Modifier
                                .semantics { contentDescription = "Include missing data" }
                                .testTag("next_up_include_unknown")
                        )
                    }
                }

            }
            Spacer(modifier = Modifier.height(8.dp))
            // Pinned outside the scroll: on a phone with a long filter list the
            // old action sat below the fold, so a selection could be made and
            // never applied.
            ExpressivePrimaryButton(
                text = if (matchCount == 1) "Show 1 title" else "Show $matchCount titles",
                onClick = { onApply(normalize(draft, pool, specs)) },
                modifier = Modifier.fillMaxWidth(),
                testTag = "next_up_apply_filters"
            )
            Spacer(
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .height(8.dp)
            )
        }
    }
}

@Composable
private fun ChoiceSpecSection(
    spec: ChoiceFilterSpec,
    pool: List<DiscoveryMedia>,
    draft: DiscoveryFilterState,
    onDraft: (DiscoveryFilterState) -> Unit
) {
    val selected = draft.choices(spec.id)
    val options = remember(pool, spec.id, selected) {
        (spec.options(pool) + selected).distinct()
    }
    if (options.isEmpty()) return

    Spacer(modifier = Modifier.height(12.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = spec.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        if (selected.isNotEmpty()) {
            TextButton(
                onClick = { onDraft(draft.withChoice(spec.id, emptySet())) },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 8.dp
                )
            ) {
                Text("Clear", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEach { option ->
            ExpressiveStateChip(
                label = spec.optionLabel(option),
                selected = option in selected,
                onClick = {
                    val next = if (option in selected) selected - option else selected + option
                    onDraft(draft.withChoice(spec.id, next))
                },
                minTouchTargetHeight = 48.dp,
                onClickLabel = if (option in selected) {
                    "Remove ${spec.optionLabel(option)}"
                } else {
                    "Add ${spec.optionLabel(option)}"
                }
            )
        }
    }

    if (spec.id == DiscoveryFilterId.GENRE && selected.size > 1) {
        Spacer(modifier = Modifier.height(6.dp))
        ExpressiveSegmentedBar(
            options = GenreMatchMode.entries.map { it.label },
            selectedIndex = GenreMatchMode.entries.indexOf(draft.genreMatch),
            onSelect = { index ->
                onDraft(draft.copy(genreMatch = GenreMatchMode.entries[index]))
            },
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = if (draft.genreMatch == GenreMatchMode.ALL) {
                "Every selected genre must be on the title."
            } else {
                "Any one of the selected genres is enough."
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun RangeSpecSection(
    spec: RangeFilterSpec,
    pool: List<DiscoveryMedia>,
    draft: DiscoveryFilterState,
    onDraft: (DiscoveryFilterState) -> Unit
) {
    val bounds = remember(pool, spec.id) { spec.bounds(pool) }
    if (bounds.isEmpty()) return
    val current = draft.range(spec.id) ?: bounds
    val low = current.first.coerceIn(bounds.first, bounds.last)
    val high = current.last.coerceIn(low, bounds.last)
    val span = bounds.last - bounds.first
    // Popularity spans can be in the millions. Material's Slider allocates a
    // tick per step and draws them all, so a huge span used to build a tick
    // array far larger than the screen. Wide ranges are continuous instead.
    val steps = when {
        span <= 1 -> 0
        span <= 500 -> span - 1
        else -> 0
    }

    Spacer(modifier = Modifier.height(14.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = spec.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = if (bounds.first == bounds.last) {
                "Only ${bounds.first}"
            } else {
                "$low–$high"
            },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
    if (bounds.first == bounds.last) return

    if (steps > 0) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Min",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp)
            )
            Slider(
                state = rememberBoundSliderState(
                    value = low.toFloat(),
                    steps = steps,
                    trackRange = bounds.first.toFloat()..bounds.last.toFloat()
                ),
                onValueChange = { value ->
                    val next = value.roundToInt().coerceAtMost(high)
                    onDraft(draft.withRange(spec.id, next..high))
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("next_up_${spec.id.name.lowercase()}_min")
                    .semantics {
                        contentDescription = "${spec.label} minimum"
                        stateDescription = low.toString()
                    }
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Max",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp)
            )
            Slider(
                state = rememberBoundSliderState(
                    value = high.toFloat(),
                    steps = steps,
                    trackRange = bounds.first.toFloat()..bounds.last.toFloat()
                ),
                onValueChange = { value ->
                    val next = value.roundToInt().coerceAtLeast(low)
                    onDraft(draft.withRange(spec.id, low..next))
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("next_up_${spec.id.name.lowercase()}_max")
                    .semantics {
                        contentDescription = "${spec.label} maximum"
                        stateDescription = high.toString()
                    }
            )
        }
    }
}

@Composable
private fun DateSpecSection(
    spec: DateFilterSpec,
    pool: List<DiscoveryMedia>,
    draft: DiscoveryFilterState,
    onDraft: (DiscoveryFilterState) -> Unit
) {
    val bounds = remember(pool, spec.id) { spec.bounds(pool) }
    if (bounds.isEmpty()) return
    val active = draft.range(spec.id)
    val lowerBound = spec.id == DiscoveryFilterId.START_DATE
    val selectedDay = active?.let { if (lowerBound) it.first else it.last }
    var editing by remember { mutableStateOf(false) }

    Spacer(modifier = Modifier.height(14.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = spec.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (lowerBound) {
                    "Keeps titles that begin on or after this date."
                } else {
                    "Keeps titles that finish on or before this date."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (active != null) {
            TextButton(
                onClick = { onDraft(draft.withRange(spec.id, null)) },
                modifier = Modifier.testTag("next_up_${spec.id.name.lowercase()}_clear")
            ) {
                Text("Clear")
            }
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    DateChoicePod(
        label = spec.label,
        testTag = "next_up_${spec.id.name.lowercase()}_pick",
        active = active != null,
        selectedDay = selectedDay,
        lowerBound = lowerBound,
        onClick = { editing = true }
    )

    if (editing) {
        NextUpDatePicker(
            title = spec.label,
            initialDay = selectedDay,
            bounds = bounds,
            onPicked = { picked ->
                onDraft(
                    draft.withRange(
                        spec.id,
                        nextUpDateRange(bounds = bounds, picked = picked, lowerBound = lowerBound)
                    )
                )
                editing = false
            },
            onDismiss = { editing = false }
        )
    }
}

/**
 * Kept separate from [DateSpecSection] so the sheet's overall date branch stays
 * readable; the pod alone owns the active/inactive colours and semantics.
 */
@Composable
private fun DateChoicePod(
    label: String,
    testTag: String,
    active: Boolean,
    selectedDay: Int?,
    lowerBound: Boolean,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val containerColor = if (active) scheme.primaryContainer else scheme.surfaceContainerHigh
    val contentColor = if (active) scheme.onPrimaryContainer else scheme.onSurfaceVariant
    val valueColor = if (active) scheme.onPrimaryContainer else scheme.onSurface
    val actionColor = if (active) scheme.onPrimaryContainer else scheme.primary
    Surface(
        shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
            .clickable(onClick = onClick)
            .testTag(testTag)
            .semantics {
                contentDescription = if (active) {
                    "Change ${label.lowercase()} date"
                } else {
                    "Choose ${label.lowercase()} date"
                }
                stateDescription = selectedDay?.let(::formatDiscoveryDate) ?: "Any date"
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = AppVectorIcons.Calendar,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (lowerBound) "From" else "Until",
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor
                )
                Text(
                    text = selectedDay?.let(::formatDiscoveryDate) ?: "Any date",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = valueColor
                )
            }
            Text(
                text = if (active) "Change" else "Choose",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = actionColor
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NextUpDatePicker(
    title: String,
    initialDay: Int?,
    bounds: IntRange,
    onPicked: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    // An unset filter opens on today but does not pre-select it: confirming a
    // date the reader never touched would silently exclude half the pool.
    val displayDay = (initialDay ?: LocalDate.now().toEpochDay().toInt()).coerceIn(bounds)
    val initialMillis = initialDay?.toLong()?.times(MILLIS_PER_DAY)
    val firstYear = LocalDate.ofEpochDay(bounds.first.toLong()).year
    val lastYear = LocalDate.ofEpochDay(bounds.last.toLong()).year
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialMillis,
        initialDisplayedMonthMillis = displayDay.toLong() * MILLIS_PER_DAY,
        yearRange = firstYear..lastYear,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                epochDayOf(utcTimeMillis) in bounds

            override fun isSelectableYear(year: Int): Boolean = year in firstYear..lastYear
        }
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { millis -> onPicked(epochDayOf(millis)) }
                },
                enabled = state.selectedDateMillis != null
            ) {
                Text("Use date")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DatePicker(
            state = state,
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp)
                )
            }
        )
    }
}

/**
 * Turns the one date the reader picked into the bound the filter actually stores.
 *
 * DatePicker's year range is coarse: a pool that starts in June still lets the
 * calendar page back to January. Clamping here is what keeps an "until" edge
 * before the pool's first date from becoming an inverted [IntRange].
 */
internal fun nextUpDateRange(bounds: IntRange, picked: Int, lowerBound: Boolean): IntRange {
    if (bounds.isEmpty()) return IntRange.EMPTY
    val day = picked.coerceIn(bounds)
    return if (lowerBound) day..bounds.last else bounds.first..day
}

private fun epochDayOf(utcTimeMillis: Long): Int =
    Instant.ofEpochMilli(utcTimeMillis)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .toEpochDay()
        .toInt()

private const val MILLIS_PER_DAY = 86_400_000L

/**
 * Drops a range that covers the pool's whole extent.
 *
 * A full-width range is not a filter, and storing it would put "Year 1962–2024"
 * in the active summary and count it as one of the rules that produced no
 * results - a constraint that excludes nothing, blamed for excluding everything.
 */
private fun normalize(
    draft: DiscoveryFilterState,
    pool: List<DiscoveryMedia>,
    specs: List<DiscoveryFilterSpec>
): DiscoveryFilterState {
    var result = draft
    specs.filter { it.control != DiscoveryFilterControl.CHOICES }.forEach { spec ->
        val range = result.range(spec.id) ?: return@forEach
        val bounds = spec.bounds(pool)
        if (!bounds.isEmpty() && range.first <= bounds.first && range.last >= bounds.last) {
            result = result.withRange(spec.id, null)
        }
    }
    return result
}
