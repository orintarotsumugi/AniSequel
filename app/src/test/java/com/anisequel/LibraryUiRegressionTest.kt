package com.anisequel

import androidx.compose.ui.unit.dp
import com.anisequel.data.model.FuzzyDate
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.domain.library.LibraryAdvancedFilters
import com.anisequel.domain.library.filterLibraryAdvanced
import com.anisequel.domain.library.libraryReleaseYears
import com.anisequel.domain.library.releaseYearOf
import com.anisequel.domain.list.ListStatuses
import com.anisequel.domain.ui.LibraryViewMode
import com.anisequel.ui.screens.library.groupLibraryByStatus
import com.anisequel.ui.screens.library.libraryColumns
import com.anisequel.ui.screens.library.libraryFilterDraftDirty
import com.anisequel.ui.screens.library.libraryYearOptions
import com.anisequel.ui.screens.library.unclassifiedLibraryEntries
import com.anisequel.ui.screens.profile.LibrarySort
import com.anisequel.ui.screens.profile.sortLibrary
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression guards for the Library's filter sheet, view layout and animations.
 *
 * The pure helpers are pinned as behaviour; the composable wiring is pinned as
 * source because this source set has no Compose test runtime. Each guard names a
 * concrete failure that used to ship.
 */
class LibraryUiRegressionTest {

    @Test
    fun `a zero or negative season year falls through to the start date`() {
        assertEquals(
            2020,
            releaseYearOf(entry(id = 1, seasonYear = 0, startYear = 2020))
        )
        assertEquals(
            2018,
            releaseYearOf(entry(id = 2, seasonYear = -1, startYear = 2018))
        )
        assertNull(releaseYearOf(entry(id = 3, seasonYear = 0, startYear = 0)))
        assertEquals(
            listOf(2020, 2018),
            libraryReleaseYears(
                listOf(
                    entry(id = 1, seasonYear = 2020),
                    entry(id = 2, seasonYear = 0, startYear = 2018),
                    entry(id = 3, seasonYear = 0)
                )
            )
        )
    }

    @Test
    fun `the advanced year filter uses the shared release year`() {
        val entries = listOf(
            entry(id = 1, seasonYear = 0, startYear = 2024),
            entry(id = 2, seasonYear = 2024),
            entry(id = 3, seasonYear = 0)
        )

        val result = filterLibraryAdvanced(entries, LibraryAdvancedFilters(releaseYear = 2024))

        assertEquals(listOf(1, 2), result.map { it.media.id })
    }

    @Test
    fun `year options include Any and keep a selected year missing from the scope`() {
        assertEquals(
            listOf(null, 2024, 2020),
            libraryYearOptions(listOf(2024, 2020), selected = null)
        )
        assertEquals(
            listOf(null, 2019, 2024, 2020),
            libraryYearOptions(listOf(2024, 2020), selected = 2019)
        )
        assertEquals(
            listOf(null, 2024, 2020),
            libraryYearOptions(listOf(2024, 2020), selected = 2024)
        )
        assertEquals(
            listOf(null),
            libraryYearOptions(listOf(0, -4), selected = 0)
        )
    }

    @Test
    fun `the filter sheet reports an unapplied draft`() {
        val applied = LibraryAdvancedFilters(formats = setOf("TV"))
        assertFalse(
            libraryFilterDraftDirty(
                appliedFilters = applied,
                appliedSort = LibrarySort.UPDATED_AT,
                appliedAscending = false,
                draftFilters = applied.copy(),
                draftSort = LibrarySort.UPDATED_AT,
                draftAscending = false
            )
        )
        assertTrue(
            libraryFilterDraftDirty(
                appliedFilters = applied,
                appliedSort = LibrarySort.UPDATED_AT,
                appliedAscending = false,
                draftFilters = applied.copy(minScore = 80),
                draftSort = LibrarySort.UPDATED_AT,
                draftAscending = false
            )
        )
        assertTrue(
            libraryFilterDraftDirty(
                appliedFilters = applied,
                appliedSort = LibrarySort.UPDATED_AT,
                appliedAscending = false,
                draftFilters = applied,
                draftSort = LibrarySort.TITLE,
                draftAscending = true
            )
        )
    }

    @Test
    fun `grouping follows AniList status order and keeps unknown statuses under Other`() {
        val entries = listOf(
            entry(id = 1, status = "completed"),
            entry(id = 2, status = "current"),
            entry(id = 3, status = "future_status"),
            entry(id = 4, status = "planning")
        )

        val grouped = groupLibraryByStatus(entries)
        val expectedOptions = ListStatuses.options.filter { option ->
            entries.any { ListStatuses.normalize(it.status) == option.apiValue }
        }

        assertEquals(expectedOptions, grouped.map { it.first })
        assertEquals(
            listOf(2, 1, 4),
            grouped.flatMap { it.second }.map { it.media.id }
        )
        assertEquals(
            listOf(3),
            unclassifiedLibraryEntries(entries).map { it.media.id }
        )
    }

    @Test
    fun `blank titles sort last in both directions`() {
        val entries = listOf(
            entry(id = 1, title = "Beta"),
            entry(id = 2, title = null),
            entry(id = 3, title = "Alpha"),
            entry(id = 4, title = "  ")
        )

        assertEquals(
            listOf(3, 1, 2, 4),
            sortLibrary(entries, LibrarySort.TITLE, ascending = true).map { it.media.id }
        )
        assertEquals(
            listOf(1, 3, 2, 4),
            sortLibrary(entries, LibrarySort.TITLE, ascending = false).map { it.media.id }
        )
    }

    @Test
    fun `grid columns subtract the actual horizontal padding`() {
        // Fixed-count modes stay fixed whatever the padding.
        assertEquals(3, libraryColumns(LibraryViewMode.GRID, width = 200.dp, horizontalPadding = 200.dp))

        // Compact narrows once its padding is counted: 4 cells fit at 320dp with
        // no inset but not with the page's 32dp.
        assertEquals(4, libraryColumns(LibraryViewMode.COMPACT, width = 320.dp, horizontalPadding = 0.dp))
        assertEquals(3, libraryColumns(LibraryViewMode.COMPACT, width = 320.dp, horizontalPadding = 32.dp))

        // Narrow split-screen windows floor at one readable cover, not three.
        assertEquals(1, libraryColumns(LibraryViewMode.SHELF, width = 120.dp, horizontalPadding = 32.dp))
    }

    @Test
    fun `the filter sheet and chrome keep their saveable state and semantics`() {
        val sheet = codeOnly(ui("screens/library/LibraryFilterSheet.kt"))
        assertTrue(
            sheet.contains("stateSaver = LibraryAdvancedFiltersSaver")
        )
        assertTrue(
            "sort and direction drafts must survive rotation",
            sheet.contains("var draftSortName by rememberSaveable(sort)") &&
                sheet.contains("var draftAscending by rememberSaveable(ascending)")
        )
        assertTrue(
            "single-choice filter groups must announce radio buttons",
            sheet.contains("role = Role.RadioButton")
        )
        assertTrue(
            "Any must be an explicit year option",
            sheet.contains("libraryYearOptions(years, selected)")
        )
        assertTrue(
            "the duplicate favourites toggle must be disabled under the status pill",
            sheet.contains("enabled = !statusFavourites")
        )
        assertTrue(
            "long genre lists must collapse behind a show-all control",
            sheet.contains("Show all ") && sheet.contains("GenrePreviewCount")
        )

        val chrome = codeOnly(ui("screens/library/NovaLibraryChrome.kt"))
        assertTrue(
            "search and filter buttons must announce their current action",
            chrome.contains("if (searchOpen) \"Close search\" else \"Search this list\"") &&
                chrome.contains("Filter and sort this list, \$activeFilterCount active")
        )
        assertTrue(
            "known empty buckets show zero while unknown counts stay a dash",
            chrome.contains("count == null -> \"0\"")
        )
        assertTrue(
            "the loading type chip keeps its label and announces loading instead",
            chrome.contains("if (loading) stateDescription = \"Loading\"")
        )
        assertFalse(
            "the filter pill lost its touch ripple again",
            chrome.contains("indication = null,\n                role = Role.RadioButton")
        )
    }

    @Test
    fun `the library card, progress and layout wiring matches the fixes`() {
        val cards = codeOnly(ui("screens/library/NovaLibraryCards.kt"))
        assertTrue(
            "poster progress and status must use the entry's own media type",
            cards.contains("val mediaIsManga = media.isManga") &&
                cards.contains("ListStatuses.label(entry.status, mediaIsManga)") &&
                !cards.contains("ListStatuses.label(entry.status, isManga)")
        )
        assertTrue(
            "hidden score captions skip the rating lookup",
            cards.contains("if (design.showScores) libraryRating(entry, ListOwner.MINE) else null")
        )
        assertTrue(
            "caption visibility follows the shared printsText rule",
            cards.contains("val captionVisible = showTitle && design.printsText")
        )
        assertTrue(
            "the grid and grouped lists share one status grouping walk",
            cards.contains("remember(visible) { groupLibraryByStatus(visible) }") &&
                cards.contains("remember(visible) { unclassifiedLibraryEntries(visible) }")
        )
        assertTrue(
            "grouped headings animate with their items",
            Regex("LibraryGroupHeading\\([\\s\\S]{0,320}modifier = Modifier\\.animateItem\\(")
                .containsMatchIn(cards)
        )
        assertTrue(
            "the grid subtracts its real 16dp side padding",
            cards.contains("horizontalPadding = 32.dp")
        )

        val layout = codeOnly(ui("screens/library/LibraryViewLayout.kt"))
        assertTrue(
            "the table hides its score column when scores are off",
            layout.contains("if (detailed && design.showScores)") &&
                layout.contains("if (design.showScores) {\n            Text(\n                text = \"Score\"")
        )

        val badges = codeOnly(ui("screens/library/NovaLibraryBadges.kt"))
        assertTrue(
            "the progress bar animates in the draw phase",
            badges.contains("animateFloatAsState(") &&
                badges.contains("graphicsLayer {") &&
                badges.contains("scaleX = animatedFraction")
        )

        val skeleton = codeOnly(ui("screens/library/LibrarySkeleton.kt"))
        assertTrue(
            "the skeleton uses the caller's actual side padding",
            skeleton.contains("horizontalPadding = startPadding * 2f")
        )

        val profile = codeOnly(ui("screens/profile/ProfileLibraryTab.kt"))
        assertTrue(
            "the profile grid measures its real horizontal padding",
            profile.contains("contentPadding.calculateStartPadding(layoutDirection)") &&
                profile.contains("contentPadding.calculateEndPadding(layoutDirection)")
        )
        assertFalse(
            "shared grouping replaced the profile's duplicate status walk",
            profile.contains("ListStatuses.options.mapNotNull { option ->")
        )
    }

    @Test
    fun `closing search clears the hidden query and choosing the same sort is a no-op`() {
        val screen = codeOnly(ui("screens/library/NovaLibraryScreen.kt"))
        assertTrue(
            "closing search must not leave a hidden query filtering the list",
            screen.contains("if (!open) query = \"\"")
        )
        assertTrue(
            "re-selecting the active sort must not trigger haptics or persistence",
            screen.contains("if (nextSort != sort || nextAscending != sortAscending)")
        )
        assertTrue(
            "choosing the Favourites pill clears the duplicate advanced toggle",
            screen.contains("if (chosen == LibraryFilter.FAVOURITES && advancedFilters.onlyFavourites)")
        )
        assertTrue(
            "advanced filters survive process recreation",
            screen.contains("stateSaver = LibraryAdvancedFiltersSaver")
        )
    }

    @Test
    fun `pulling the Library re-reads the manga half too`() {
        val screen = codeOnly(ui("screens/library/NovaLibraryScreen.kt"))
        assertTrue(
            "the manga type needs its own forced refresh callback",
            screen.contains("onRefreshManga: () -> Unit")
        )
        assertTrue(
            "pulling the Manga half must call the forced manga refresh",
            screen.contains("if (isManga) onRefreshManga()")
        )

        val library = codeOnly(ui("screens/library/LibraryScreen.kt"))
        assertTrue(
            "the Library page must wire a forced manga refresh",
            library.contains("onRefreshManga = {") &&
                library.contains("overviewViewModel.loadMangaLibrary(forceRefresh = true)")
        )
    }

    private fun entry(
        id: Int,
        status: String? = null,
        seasonYear: Int? = null,
        startYear: Int? = null,
        title: String? = "Entry $id"
    ) = MediaListEntryItem(
        status = status,
        media = MediaNode(
            id = id,
            type = "ANIME",
            title = title?.let { MediaTitle(english = it) },
            seasonYear = seasonYear,
            startDate = startYear?.let { FuzzyDate(year = it) }
        )
    )

    private fun ui(path: String): String =
        File(findProjectRoot(), "app/src/main/java/com/anisequel/ui/$path").readText()

    private fun codeOnly(source: String): String = source
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }
}
