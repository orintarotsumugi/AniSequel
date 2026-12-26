package com.anisequel.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.domain.library.LibraryAdvancedFilters
import com.anisequel.domain.library.libraryFormatOptions
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.screens.profile.LibraryFilter
import com.anisequel.ui.screens.profile.LibrarySort
import com.anisequel.ui.screens.profile.selectSort

/** Saveable form of the advanced filter draft, so rotation does not drop it. */
internal val LibraryAdvancedFiltersSaver: Saver<LibraryAdvancedFilters, Any> = mapSaver(
    save = { filters ->
        mapOf(
            "formats" to filters.formats.toList(),
            "genres" to filters.genres.toList(),
            "minScore" to filters.minScore,
            "releaseYear" to filters.releaseYear,
            "onlyFavourites" to filters.onlyFavourites
        )
    },
    restore = { map ->
        LibraryAdvancedFilters(
            formats = stringSetFrom(map["formats"]),
            genres = stringSetFrom(map["genres"]),
            minScore = map["minScore"] as? Int,
            releaseYear = map["releaseYear"] as? Int,
            onlyFavourites = map["onlyFavourites"] as? Boolean ?: false
        )
    }
)

private fun stringSetFrom(value: Any?): Set<String> =
    (value as? List<*>)?.filterIsInstance<String>()?.toSet().orEmpty()

private val DefaultLibraryFilters = LibraryAdvancedFilters()
private val DefaultLibrarySort = LibrarySort.UPDATED_AT
private const val DefaultLibrarySortAscending = false
private const val GenrePreviewCount = 12

/** Whether the sheet's draft differs from what is already applied. */
internal fun libraryFilterDraftDirty(
    appliedFilters: LibraryAdvancedFilters,
    appliedSort: LibrarySort,
    appliedAscending: Boolean,
    draftFilters: LibraryAdvancedFilters,
    draftSort: LibrarySort,
    draftAscending: Boolean
): Boolean = draftFilters != appliedFilters ||
    draftSort != appliedSort ||
    draftAscending != appliedAscending

/**
 * Year choices for the picker: Any, then the selected year even when it is no
 * longer present in the current scope, then the available years newest-first.
 */
internal fun libraryYearOptions(years: List<Int>, selected: Int?): List<Int?> {
    val options = mutableListOf<Int?>(null)
    if (selected != null && selected > 0 && selected !in years) options.add(selected)
    years.forEach { year ->
        if (year > 0 && year !in options) options.add(year)
    }
    return options
}

/**
 * The advanced filter sheet behind the new Library's filter button.
 *
 * The screenshot the reader asked for has two jobs in one sheet: choose an order,
 * then narrow the list. Keeping them together means a search that returns "Jujutsu
 * Kaisen" eleven times can be reduced to the season they meant without closing one
 * sheet to open another, and Reset can undo both in one tap.
 *
 * Drafts are local. A sheet that writes every chip straight through repaints a
 * 300-entry grid on each tap and has no cancel; Apply is what makes the draft
 * cheap, and Reset becomes a real control rather than a button that has already
 * happened by the time it is drawn.
 *
 * Each section is its own composable for the reason the Library split its chrome
 * from its cards: a section is one question with one answer shape, and the sheet
 * itself is only the draft, the scroll and the two buttons.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryFilterSheet(
    sheetState: SheetState,
    filters: LibraryAdvancedFilters,
    sort: LibrarySort,
    ascending: Boolean,
    years: List<Int>,
    genres: List<String>,
    statusFilter: LibraryFilter = LibraryFilter.ALL,
    onApply: (LibraryAdvancedFilters, LibrarySort, Boolean) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusFavourites = statusFilter == LibraryFilter.FAVOURITES
    val initialDraft = if (statusFavourites) {
        filters.copy(onlyFavourites = false)
    } else {
        filters
    }
    var draft by rememberSaveable(
        filters,
        statusFilter,
        stateSaver = LibraryAdvancedFiltersSaver
    ) { mutableStateOf(initialDraft) }
    var draftSortName by rememberSaveable(sort) { mutableStateOf(sort.name) }
    val draftSort = LibrarySort.entries.firstOrNull { it.name == draftSortName } ?: sort
    var draftAscending by rememberSaveable(ascending) { mutableStateOf(ascending) }
    val dirty = libraryFilterDraftDirty(
        appliedFilters = filters,
        appliedSort = sort,
        appliedAscending = ascending,
        draftFilters = draft,
        draftSort = draftSort,
        draftAscending = draftAscending
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Filters",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Sort, then narrow this list",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (dirty) {
                    Text(
                        text = if (draft.activeCount > 0) {
                            "${draft.activeCount} active · not applied"
                        } else {
                            "Not applied"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else if (draft.isActive) {
                    Text(
                        text = "${draft.activeCount} active",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
                SortSection(
                    sort = draftSort,
                    ascending = draftAscending,
                    onSortChange = { nextSort, nextAscending ->
                        draftSortName = nextSort.name
                        draftAscending = nextAscending
                    }
                )

                FilterDivider()
                FormatSection(draft = draft, onDraftChange = { draft = it })

                if (years.isNotEmpty()) {
                    FilterDivider()
                    YearSection(
                        years = years,
                        selected = draft.releaseYear,
                        onSelect = { year -> draft = draft.copy(releaseYear = year) }
                    )
                }

                FilterDivider()
                ScoreSection(
                    selected = draft.minScore,
                    onSelect = { score -> draft = draft.copy(minScore = score) }
                )

                if (genres.isNotEmpty()) {
                    FilterDivider()
                    GenreSection(genres = genres, draft = draft, onDraftChange = { draft = it })
                }

                FilterDivider()
                FavouritesRow(
                    checked = if (statusFavourites) false else draft.onlyFavourites,
                    enabled = !statusFavourites,
                    statusFavourites = statusFavourites,
                    onCheckedChange = { draft = draft.copy(onlyFavourites = it) }
                )
                Spacer(modifier = Modifier.height(20.dp))
            }

            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        draft = DefaultLibraryFilters
                        draftSortName = DefaultLibrarySort.name
                        draftAscending = DefaultLibrarySortAscending
                    },
                    shape = ExpressiveShapes.pill,
                    modifier = Modifier.weight(0.42f)
                ) {
                    Text("Reset")
                }
                Button(
                    onClick = {
                        val applied = if (statusFavourites) {
                            draft.copy(onlyFavourites = false)
                        } else {
                            draft
                        }
                        onApply(applied, draftSort, draftAscending)
                    },
                    shape = ExpressiveShapes.pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.weight(0.58f)
                ) {
                    Text(
                        text = "Apply filters",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SortSection(
    sort: LibrarySort,
    ascending: Boolean,
    onSortChange: (LibrarySort, Boolean) -> Unit
) {
    FilterSectionLabel("Sort")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LibrarySort.entries.forEach { option ->
            ExpressiveStateChip(
                label = option.label,
                selected = sort == option,
                onClick = {
                    val next = selectSort(option)
                    onSortChange(next.first, next.second)
                },
                minTouchTargetHeight = 38.dp,
                role = Role.RadioButton
            )
        }
    }
    if (sort.isDirectional) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExpressiveStateChip(
                label = "Ascending ↑",
                selected = ascending,
                onClick = { onSortChange(sort, true) },
                minTouchTargetHeight = 38.dp,
                role = Role.RadioButton
            )
            ExpressiveStateChip(
                label = "Descending ↓",
                selected = !ascending,
                onClick = { onSortChange(sort, false) },
                minTouchTargetHeight = 38.dp,
                role = Role.RadioButton
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormatSection(
    draft: LibraryAdvancedFilters,
    onDraftChange: (LibraryAdvancedFilters) -> Unit
) {
    FilterSectionLabel("Format")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        libraryFormatOptions.forEach { (key, label) ->
            val selected = key in draft.formats
            ExpressiveStateChip(
                label = label,
                selected = selected,
                onClick = {
                    onDraftChange(
                        draft.copy(
                            formats = if (selected) draft.formats - key else draft.formats + key
                        )
                    )
                },
                minTouchTargetHeight = 38.dp
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YearSection(
    years: List<Int>,
    selected: Int?,
    onSelect: (Int?) -> Unit
) {
    FilterSectionLabel("Release year")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        libraryYearOptions(years, selected).forEach { year ->
            ExpressiveStateChip(
                label = year?.toString() ?: "Any",
                selected = selected == year,
                onClick = { onSelect(year) },
                minTouchTargetHeight = 38.dp,
                role = Role.RadioButton
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScoreSection(
    selected: Int?,
    onSelect: (Int?) -> Unit
) {
    FilterSectionLabel("Minimum score")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(null to "Any", 60 to "60+", 70 to "70+", 80 to "80+", 90 to "90+")
            .forEach { (score, label) ->
                ExpressiveStateChip(
                    label = label,
                    selected = selected == score,
                    onClick = { onSelect(score) },
                    minTouchTargetHeight = 38.dp,
                    role = Role.RadioButton
                )
            }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenreSection(
    genres: List<String>,
    draft: LibraryAdvancedFilters,
    onDraftChange: (LibraryAdvancedFilters) -> Unit
) {
    var expanded by rememberSaveable(genres) { mutableStateOf(false) }
    val visibleGenres = if (expanded) {
        genres
    } else {
        val preview = genres.take(GenrePreviewCount).toMutableList()
        genres.forEach { genre ->
            if (genre in draft.genres && genre !in preview) preview.add(genre)
        }
        preview
    }
    FilterSectionLabel("Genres")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        visibleGenres.forEach { genre ->
            val selected = genre in draft.genres
            ExpressiveStateChip(
                label = genre,
                selected = selected,
                onClick = {
                    onDraftChange(
                        draft.copy(
                            genres = if (selected) draft.genres - genre else draft.genres + genre
                        )
                    )
                },
                minTouchTargetHeight = 38.dp
            )
        }
    }
    if (genres.size > GenrePreviewCount) {
        TextButton(onClick = { expanded = !expanded }) {
            Text(
                if (expanded) {
                    "Show fewer genres"
                } else {
                    "Show all ${genres.size} genres"
                }
            )
        }
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "Titles carrying any of the genres you pick.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun FavouritesRow(
    checked: Boolean,
    enabled: Boolean,
    statusFavourites: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Favourites only",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (statusFavourites) {
                    "The Favourites status pill is already narrowing this list."
                } else {
                    "Keep the titles you pinned on AniList."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = "Favourites only" }
        )
    }
}

@Composable
private fun FilterSectionLabel(text: String) {
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = text.uppercase(java.util.Locale.ROOT),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun FilterDivider() {
    Spacer(modifier = Modifier.height(16.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}
