package com.anisequel.ui.screens.profile

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.anisequel.domain.usecase.ActivityWrapUp
import com.anisequel.domain.usecase.WrapUpLifetimeStats
import com.anisequel.domain.usecase.WrapUpNamedCount
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.theme.asExpressiveEmphasis

/**
 * Named section dividers and the extra provider-statistics cards.
 *
 * These cards read the real distributions already present in the profile's
 * AniList `UserStatistics` answer: tags, release years, studios, voice actors,
 * staff, countries and list-start years. Nothing here invents a value; a card is
 * simply omitted when its distribution has no positive rows.
 */

/** A large named divider that explains what the cards below it answer. */
@Composable
internal fun WrapUpSectionHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(width = 32.dp, height = 6.dp)
                    .clip(ExpressiveShapes.pill)
                    .background(chartSlotColor(0))
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.asExpressiveEmphasis(),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Adds a named, explained section header to a Wrap-Up LazyColumn. */
internal fun LazyListScope.wrapUpSection(
    key: String,
    title: String,
    subtitle: String
) {
    item(key = key) {
        WrapUpSectionHeader(title = title, subtitle = subtitle)
    }
}

/** All extra AniList statistics rankings, each in its own explained card. */
internal fun LazyListScope.wrapUpProviderItems(wrapUp: ActivityWrapUp) {
    val lifetime = wrapUp.lifetime
    if (!lifetime.hasProviderRankings) return
    wrapUpSection(
        key = "wrapup_section_provider",
        title = "More from AniList",
        subtitle = "Additional real distributions from your profile statistics, separated " +
            "by what they describe and ranked from the highest count down."
    )
    wrapUpProviderRank(
        key = "wrapup_provider_tags",
        title = "Top tags",
        description = "Community tags attached to the anime and manga on your lists. " +
            "Anime and manga rows are merged, so one repeated theme rises to the top.",
        icon = AppVectorIcons.Tag,
        rows = lifetime.topTags,
        accentSlot = 1
    )
    wrapUpProviderRank(
        key = "wrapup_provider_release_years",
        title = "Release eras",
        description = "Which release years dominate your lists, counted from AniList's " +
            "release-year distribution. This is when the titles came out, not when you watched them.",
        icon = AppVectorIcons.StatReleaseYear,
        rows = lifetime.topReleaseYears,
        accentSlot = 3
    )
    wrapUpProviderRank(
        key = "wrapup_provider_studios",
        title = "Favourite studios",
        description = "Studios credited across the anime and manga in your statistics. " +
            "Spelling variants are folded together before ranking so a studio does not split in two.",
        icon = AppVectorIcons.Studio,
        rows = lifetime.topStudios,
        accentSlot = 4
    )
    wrapUpProviderRank(
        key = "wrapup_provider_voice_actors",
        title = "Favourite voice actors",
        description = "Voice actors who appear most across your anime statistics. " +
            "AniList's placeholder \"Unknown\" row is left out so it cannot outrank a real performer.",
        icon = AppVectorIcons.Mic,
        rows = lifetime.topVoiceActors,
        accentSlot = 5
    )
    wrapUpProviderRank(
        key = "wrapup_provider_staff",
        title = "Creative staff",
        description = "Writers, composers, directors and other staff credited across your " +
            "lists, ranked by how many entries they worked on.",
        icon = AppVectorIcons.FavouriteStaff,
        rows = lifetime.topStaff,
        accentSlot = 0
    )
    wrapUpProviderRank(
        key = "wrapup_provider_countries",
        title = "Countries of origin",
        description = "Where your titles were produced, using AniList's country-of-origin " +
            "codes mapped to readable country names.",
        icon = AppVectorIcons.StatCountry,
        rows = lifetime.topCountries,
        accentSlot = 2
    )
    wrapUpProviderRank(
        key = "wrapup_provider_start_years",
        title = "List start years",
        description = "The years you added the most entries to your lists. This tracks when " +
            "you started watching or reading, rather than when the titles aired.",
        icon = AppVectorIcons.StatWatchYear,
        rows = lifetime.topStartYears,
        accentSlot = 6
    )
}

private val WrapUpLifetimeStats.hasProviderRankings: Boolean
    get() = topTags.isNotEmpty() ||
        topReleaseYears.isNotEmpty() ||
        topStudios.isNotEmpty() ||
        topVoiceActors.isNotEmpty() ||
        topStaff.isNotEmpty() ||
        topCountries.isNotEmpty() ||
        topStartYears.isNotEmpty()

private fun LazyListScope.wrapUpProviderRank(
    key: String,
    title: String,
    description: String,
    icon: ImageVector,
    rows: List<WrapUpNamedCount>,
    accentSlot: Int
) {
    if (rows.isEmpty()) return
    item(key = key) {
        WrapUpProviderRankCard(
            title = title,
            description = description,
            icon = icon,
            rows = rows,
            accentSlot = accentSlot
        )
    }
}

/** One ranked provider distribution, drawn with the shared expressive bars. */
@Composable
internal fun WrapUpProviderRankCard(
    title: String,
    description: String,
    icon: ImageVector,
    rows: List<WrapUpNamedCount>,
    accentSlot: Int,
    modifier: Modifier = Modifier
) {
    if (rows.isEmpty()) return
    val max = rows.maxOf { it.count }.coerceAtLeast(1)
    WrapUpCard(
        title = title,
        icon = icon,
        description = description,
        modifier = modifier,
        accentSlot = accentSlot,
        trailing = "Top ${rows.size}"
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            rows.forEachIndexed { index, row ->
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
