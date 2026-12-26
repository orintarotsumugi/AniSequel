package com.anisequel.ui.screens.recommend

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.anisequel.domain.recommend.RecommendationFilterCategory
import com.anisequel.domain.recommend.RecommendationFilterOptions
import com.anisequel.domain.recommend.RecommendationMode
import com.anisequel.domain.recommend.RecommendationSort

/**
 * The narrowing and tuning half of the recommendation page.
 *
 * Every option comes from [RecommendationFilterOptions], which the local
 * repository fills from AniList's fixed genre set and its tag collection. Empty
 * categories are not drawn: a chip that cannot filter anything is a control that
 * promises to do nothing. `source` and `data source` remain separate: one is the
 * title's original material, the other the provider that collected the row.
 */
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.recommendationNarrowingItems(
    state: RecommendationUiState,
    options: RecommendationFilterOptions,
    viewModel: RecommendationViewModel
) {
    val filters = state.profile.filters

    if (options.types.isNotEmpty()) {
        item(key = "types", contentType = "recommendation_controls") {
            RecommendationSectionCard(
                title = "Format",
                subtitle = "Any selected format matches.",
                onClear = filters.types.takeIf { it.isNotEmpty() }?.let {
                    { viewModel.clearCategory(RecommendationFilterCategory.TYPES) }
                }
            ) {
                RecommendationChipGroup(
                    options = options.types,
                    selected = filters.types,
                    onToggle = viewModel::toggleType,
                    testTagPrefix = "recommendation_type",
                    labelFor = ::recommendationEnumLabel
                )
            }
        }
    }

    if (options.sources.isNotEmpty()) {
        item(key = "sources", contentType = "recommendation_controls") {
            RecommendationSectionCard(
                title = "Source material",
                subtitle = "What the title was adapted from — manga, light novel, an original work.",
                onClear = filters.sources.takeIf { it.isNotEmpty() }?.let {
                    { viewModel.clearCategory(RecommendationFilterCategory.SOURCES) }
                }
            ) {
                RecommendationChipGroup(
                    options = options.sources,
                    selected = filters.sources,
                    onToggle = viewModel::toggleSource,
                    testTagPrefix = "recommendation_source",
                    labelFor = ::recommendationEnumLabel
                )
            }
        }
    }

    if (options.seasons.isNotEmpty()) {
        item(key = "seasons", contentType = "recommendation_controls") {
            RecommendationSectionCard(
                title = "Season",
                onClear = filters.seasons.takeIf { it.isNotEmpty() }?.let {
                    { viewModel.clearCategory(RecommendationFilterCategory.SEASONS) }
                }
            ) {
                RecommendationChipGroup(
                    options = options.seasons,
                    selected = filters.seasons,
                    onToggle = viewModel::toggleSeason,
                    testTagPrefix = "recommendation_season",
                    labelFor = ::recommendationEnumLabel
                )
            }
        }
    }

    if (options.years.isNotEmpty()) {
        item(key = "years", contentType = "recommendation_controls") {
            RecommendationSectionCard(
                title = "Year",
                subtitle = "Newest first. Any selected year matches.",
                onClear = filters.years.takeIf { it.isNotEmpty() }?.let {
                    { viewModel.clearCategory(RecommendationFilterCategory.YEARS) }
                }
            ) {
                RecommendationChipGroup(
                    options = options.years.take(MAX_VISIBLE_YEARS).map { it.toString() },
                    selected = filters.years.map { it.toString() }.toSet(),
                    onToggle = { value -> value.toIntOrNull()?.let(viewModel::toggleYear) },
                    testTagPrefix = "recommendation_year"
                )
                if (options.years.size > MAX_VISIBLE_YEARS) {
                    SectionNote("Showing the ${MAX_VISIBLE_YEARS} newest of ${options.years.size} years.")
                }
            }
        }
    }

    if (options.studios.isNotEmpty()) {
        item(key = "studios", contentType = "recommendation_controls") {
            SearchableChipSection(
                title = "Studio",
                subtitle = "Production studios AniList records for a title.",
                allOptions = options.studios,
                selected = filters.studios,
                excluded = emptySet(),
                onToggle = viewModel::toggleStudio,
                onToggleExcluded = { },
                onClear = { viewModel.clearCategory(RecommendationFilterCategory.STUDIOS) },
                searchHint = "Search studios",
                testTagPrefix = "recommendation_studio",
                showExclusion = false
            )
        }
    }

    if (options.statuses.isNotEmpty()) {
        item(key = "statuses", contentType = "recommendation_controls") {
            RecommendationSectionCard(
                title = "Airing status",
                onClear = filters.statuses.takeIf { it.isNotEmpty() }?.let {
                    { viewModel.clearCategory(RecommendationFilterCategory.STATUSES) }
                }
            ) {
                RecommendationChipGroup(
                    options = options.statuses,
                    selected = filters.statuses,
                    onToggle = viewModel::toggleStatus,
                    testTagPrefix = "recommendation_status",
                    labelFor = ::recommendationEnumLabel
                )
            }
        }
    }

    if (options.countries.isNotEmpty()) {
        item(key = "countries", contentType = "recommendation_controls") {
            RecommendationSectionCard(
                title = "Country of origin",
                onClear = filters.countries.takeIf { it.isNotEmpty() }?.let {
                    { viewModel.clearCategory(RecommendationFilterCategory.COUNTRIES) }
                }
            ) {
                RecommendationChipGroup(
                    options = options.countries,
                    selected = filters.countries,
                    onToggle = viewModel::toggleCountry,
                    testTagPrefix = "recommendation_country",
                    labelFor = ::recommendationCountryLabel
                )
            }
        }
    }

    if (options.ratings.isNotEmpty()) {
        item(key = "ratings", contentType = "recommendation_controls") {
            RecommendationSectionCard(
                title = "Age rating",
                subtitle = "AniList's rating band. Adult-only titles are never returned.",
                onClear = filters.ratings.takeIf { it.isNotEmpty() }?.let {
                    { viewModel.clearCategory(RecommendationFilterCategory.RATINGS) }
                }
            ) {
                RecommendationChipGroup(
                    options = options.ratings,
                    selected = filters.ratings,
                    onToggle = viewModel::toggleRating,
                    testTagPrefix = "recommendation_rating"
                )
            }
        }
    }

    if (options.dataSources.isNotEmpty()) {
        item(key = "data_sources", contentType = "recommendation_controls") {
            RecommendationSectionCard(
                title = "Data provider",
                subtitle = "Which service collected the row. Not the same as source material.",
                onClear = filters.dataSources.takeIf { it.isNotEmpty() }?.let {
                    { viewModel.clearCategory(RecommendationFilterCategory.DATA_SOURCES) }
                }
            ) {
                RecommendationChipGroup(
                    options = options.dataSources,
                    selected = filters.dataSources,
                    onToggle = viewModel::toggleDataSource,
                    testTagPrefix = "recommendation_data_source"
                )
            }
        }
    }

    item(key = "popularity", contentType = "recommendation_controls") {
        RecommendationSectionCard(
            title = "Popularity",
            subtitle = "A floor on how many users track the title.",
            onClear = filters.minPopularity?.let {
                { viewModel.clearCategory(RecommendationFilterCategory.POPULARITY) }
            }
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                POPULARITY_FLOORS.forEach { (label, value) ->
                    FilterChip(
                        selected = filters.minPopularity == value,
                        onClick = { viewModel.setMinPopularity(value) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("recommendation_popularity_${value ?: "any"}")
                    )
                }
            }
        }
    }

    item(key = "tuning", contentType = "recommendation_controls") {
        RecommendationSectionCard(
            title = "Result tuning",
            subtitle = "The match percentage is measured locally from genres and tags; these decide " +
                "how many titles clear the floor and in what order."
        ) {
            TuningRow(
                title = "Minimum score",
                options = MIN_SCORE_OPTIONS.map { (label, value) -> label to (state.profile.settings.minScore == value) },
                onSelect = { index -> viewModel.setMinScore(MIN_SCORE_OPTIONS[index].second) },
                testTagPrefix = "recommendation_min_score"
            )

            Spacer(modifier = Modifier.height(10.dp))
            TuningRow(
                title = "Minimum match",
                options = MIN_SIMILARITY_OPTIONS.map { (label, value) ->
                    label to (state.profile.settings.minSimilarityPercentage == value)
                },
                onSelect = { index -> viewModel.setMinSimilarity(MIN_SIMILARITY_OPTIONS[index].second) },
                testTagPrefix = "recommendation_min_similarity"
            )

            Spacer(modifier = Modifier.height(10.dp))
            TuningRow(
                title = "How many",
                options = RESULT_COUNT_OPTIONS.map { count ->
                    count.toString() to (state.profile.settings.limit == count)
                },
                onSelect = { index -> viewModel.setLimit(RESULT_COUNT_OPTIONS[index]) },
                testTagPrefix = "recommendation_limit"
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Sort by",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecommendationSort.entries.forEach { sort ->
                    FilterChip(
                        selected = state.profile.settings.sort == sort,
                        onClick = { viewModel.setSort(sort) },
                        label = { Text(sort.label) },
                        modifier = Modifier.testTag("recommendation_sort_${sort.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Hide likely sequels and franchise entries",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                )
                Switch(
                    checked = state.profile.settings.excludeSequels,
                    onCheckedChange = { viewModel.toggleExcludeSequels() },
                    modifier = Modifier
                        .semantics {
                            contentDescription = "Hide likely sequels and franchise entries"
                        }
                        .testTag("recommendation_exclude_sequels")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            TuningSwitch(
                title = "Hide titles already on my AniList list",
                checked = state.profile.settings.excludeLibrary,
                onToggle = viewModel::toggleExcludeLibrary,
                testTag = "recommendation_exclude_library"
            )

            // Diversifying is a library-only reorder: seed and taste rankings
            // are already ordered by the trait match the reader asked for, and
            // the engine does not apply the diversity pass outside library mode.
            // Showing a switch that cannot change those rows would be a lie.
            if (state.profile.mode == RecommendationMode.LIBRARY) {
                Spacer(modifier = Modifier.height(10.dp))
                TuningSwitch(
                    title = "Spread library picks across different clusters",
                    checked = state.profile.settings.diversify,
                    onToggle = viewModel::toggleDiversify,
                    testTag = "recommendation_diversify"
                )
            }
        }
    }
}

@Composable
private fun TuningSwitch(
    title: String,
    checked: Boolean,
    onToggle: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            modifier = Modifier
                .semantics { contentDescription = title }
                .testTag(testTag)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TuningRow(
    title: String,
    options: List<Pair<String, Boolean>>,
    onSelect: (Int) -> Unit,
    testTagPrefix: String
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { index, (label, selected) ->
            FilterChip(
                selected = selected,
                onClick = { onSelect(index) },
                label = { Text(label) },
                modifier = Modifier.testTag("${testTagPrefix}_$index")
            )
        }
    }
}

/** AniList enum to a chip label; the value itself stays untouched. */
private fun recommendationEnumLabel(value: String): String =
    value.split('_').joinToString(" ") { part ->
        // Preserve the media acronyms readers already know, but title-case
        // short words too: a 3-letter rule printed "Not YET Released".
        if (part in ENUM_ACRONYMS) part else part.lowercase().replaceFirstChar { it.titlecase() }
    }

private val ENUM_ACRONYMS = setOf("TV", "OVA", "ONA")

/** The four AniList country codes this catalogue asks about, spelled out. */
private fun recommendationCountryLabel(code: String): String = when (code.uppercase()) {
    "JP" -> "Japan"
    "CN" -> "China"
    "KR" -> "South Korea"
    "TW" -> "Taiwan"
    else -> code
}

private const val MAX_VISIBLE_YEARS = 24

private val POPULARITY_FLOORS = listOf(
    "Any" to null,
    "10k+" to 10_000,
    "50k+" to 50_000,
    "100k+" to 100_000
)

private val MIN_SCORE_OPTIONS = listOf(
    "Any" to 0.0,
    "60+" to 60.0,
    "70+" to 70.0,
    "80+" to 80.0
)

private val MIN_SIMILARITY_OPTIONS = listOf(
    "Any" to 0.0,
    "30%" to 30.0,
    "50%" to 50.0,
    "70%" to 70.0
)

private val RESULT_COUNT_OPTIONS = listOf(10, 20, 30)
