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
import androidx.compose.ui.unit.dp
import com.anisequel.domain.recommend.RecommendationFilterCategory
import com.anisequel.domain.recommend.RecommendationFilterOptions
import com.anisequel.domain.recommend.RecommendationSort

/**
 * The narrowing and tuning half of the recommendation page.
 *
 * Every option comes from [RecommendationFilterOptions] — the values the dataset
 * says it holds — so nothing here can offer "Movie" to a catalogue with no films,
 * or a year that has no rows. The `source` and `data source` sections are
 * separate cards and separate fields, because they are separate columns: one is
 * the title's original material, the other the provider that collected the row.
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
                    testTagPrefix = "recommendation_type"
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
                    testTagPrefix = "recommendation_source"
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
                    testTagPrefix = "recommendation_season"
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
                subtitle = "Production studios the dataset records for a title.",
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
                    testTagPrefix = "recommendation_status"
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
                    testTagPrefix = "recommendation_country"
                )
            }
        }
    }

    if (options.ratings.isNotEmpty()) {
        item(key = "ratings", contentType = "recommendation_controls") {
            RecommendationSectionCard(
                title = "Age rating",
                subtitle = "The dataset's own rating band. Adult-only titles are never returned.",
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
            subtitle = "The match score itself is always genres 60% + tags 40%; these decide how many clear it."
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
                    modifier = Modifier.testTag("recommendation_exclude_sequels")
                )
            }
        }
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
