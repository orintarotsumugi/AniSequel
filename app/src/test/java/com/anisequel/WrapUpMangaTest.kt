package com.anisequel

import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.graphics.Color
import com.anisequel.data.model.ActivityHistoryDay
import com.anisequel.data.model.AnimeStats
import com.anisequel.data.model.FuzzyDate
import com.anisequel.data.model.MangaStats
import com.anisequel.data.model.MediaCoverImage
import com.anisequel.data.model.MediaListCollection
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.MediaListGroup
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.domain.usecase.BuildActivityWrapUpUseCase
import com.anisequel.domain.usecase.WrapUpSelection
import com.anisequel.domain.usecase.WrapUpTitle
import com.anisequel.domain.usecase.chapterCountLabel
import com.anisequel.ui.screens.profile.WRAP_UP_TOUR_STEP_COUNT
import com.anisequel.ui.screens.profile.WrapUpExportOptions
import com.anisequel.ui.screens.profile.WrapUpExportOptionsSaver
import com.anisequel.ui.screens.profile.WrapUpExportSection
import com.anisequel.ui.screens.profile.WrapUpExportTemplate
import com.anisequel.ui.screens.profile.buildWrapUpShareCard
import com.anisequel.ui.screens.profile.completedChaptersSummary
import com.anisequel.ui.screens.profile.isSectionEnabled
import com.anisequel.ui.screens.profile.metaLine
import com.anisequel.ui.screens.profile.withSection
import com.anisequel.ui.screens.profile.shouldAutoShowWrapUpTour
import com.anisequel.ui.screens.profile.wrapUpTourProgress
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Manga support and the Wrap-Up onboarding tour, pinned without a device. */
class WrapUpMangaTest {

    private val useCase = BuildActivityWrapUpUseCase()
    private val today = LocalDate.of(2026, 12, 25)

    private fun day(date: LocalDate, amount: Int) = ActivityHistoryDay(
        date = date.atStartOfDay().toEpochSecond(ZoneOffset.UTC).toInt(),
        amount = amount,
        level = null
    )

    private fun animeEntry(
        id: Int,
        name: String,
        progress: Int = 12,
        episodes: Int = 12,
        completedYear: Int? = null,
        completedMonth: Int? = null,
        completedDay: Int? = null
    ) = MediaListEntryItem(
        status = "COMPLETED",
        score = 80.0,
        progress = progress,
        completedAt = if (completedYear != null) {
            FuzzyDate(year = completedYear, month = completedMonth, day = completedDay)
        } else {
            null
        },
        media = MediaNode(
            id = id,
            title = MediaTitle(english = name),
            format = "TV",
            type = "ANIME",
            episodes = episodes
        )
    )

    private fun mangaEntry(
        id: Int,
        name: String,
        status: String = "COMPLETED",
        score: Double? = 80.0,
        progress: Int? = 12,
        chapters: Int? = 12,
        volumes: Int? = null,
        format: String = "MANGA",
        coverUrl: String? = null,
        completedYear: Int? = null,
        completedMonth: Int? = null,
        completedDay: Int? = null
    ) = MediaListEntryItem(
        status = status,
        score = score,
        progress = progress,
        completedAt = if (completedYear != null) {
            FuzzyDate(year = completedYear, month = completedMonth, day = completedDay)
        } else {
            null
        },
        media = MediaNode(
            id = id,
            title = MediaTitle(english = name),
            format = format,
            type = "MANGA",
            chapters = chapters,
            volumes = volumes,
            coverImage = MediaCoverImage(extraLarge = coverUrl)
        )
    )

    private fun collection(vararg entries: MediaListEntryItem) = MediaListCollection(
        lists = listOf(
            MediaListGroup(
                name = "Completed",
                status = "COMPLETED",
                entries = entries.toList()
            )
        )
    )

    @Test
    fun `manga titles carry covers chapter progress and recap counts`() {
        val wrapUp = useCase(
            history = listOf(day(LocalDate.of(2026, 11, 2), 3)),
            collection = collection(
                animeEntry(1, "Anime Finish", completedYear = 2026, completedMonth = 11, completedDay = 4)
            ),
            mangaCollection = collection(
                mangaEntry(
                    id = 101,
                    name = "Manga Finish",
                    progress = 24,
                    chapters = 24,
                    volumes = 3,
                    coverUrl = "https://img.example/manga.jpg",
                    completedYear = 2026,
                    completedMonth = 11,
                    completedDay = 12
                ),
                mangaEntry(
                    id = 102,
                    name = "Reading Now",
                    status = "CURRENT",
                    progress = 5,
                    chapters = 50,
                    format = "MANHWA",
                    coverUrl = "https://img.example/reading.jpg"
                )
            ),
            today = today
        )

        val manga = wrapUp.mangaLibrary
        assertEquals(1, manga.completedCount)
        assertEquals(listOf("Manga Finish"), manga.completedTitles.map { it.title })
        assertEquals(listOf("Manga Finish", "Reading Now"), manga.mostWatched.map { it.title })
        val current = manga.mostWatched.first { it.title == "Reading Now" }
        assertEquals("https://img.example/reading.jpg", current.coverUrl)
        assertTrue(current.isManga)
        assertEquals(5, current.chaptersRead)
        assertEquals(50, current.totalChapters)
        assertEquals("Manhwa • 5 / 50 chapters", current.metaLine())
        assertEquals(
            listOf("Manga", "Manhwa"),
            manga.topFormats.map { it.name }
        )

        val recap = wrapUp.recap(WrapUpSelection.month(2026, 11))
        assertEquals(1, recap.completedCount)
        assertEquals(listOf("Anime Finish"), recap.completedTitles.map { it.title })
        assertEquals(1, recap.completedMangaCount)
        assertEquals(listOf("Manga Finish"), recap.completedMangaTitles.map { it.title })
        assertEquals(24, recap.completedChapters)
        assertEquals("24 chapters in completed manga", completedChaptersSummary(recap))
        val completedManga = recap.completedMangaTitles.single()
        assertEquals("https://img.example/manga.jpg", completedManga.coverUrl)
        assertEquals(24, completedManga.chaptersRead)
        assertEquals(24, completedManga.totalChapters)
        assertEquals(3, completedManga.totalVolumes)
        assertTrue(completedManga.isManga)
    }

    @Test
    fun `chapter labels pluralize and manga meta lines stay manga`() {
        assertEquals("1 chapter", chapterCountLabel(1))
        assertEquals("0 chapters", chapterCountLabel(0))
        assertEquals("2 chapters", chapterCountLabel(2))
        assertEquals(
            "Manga • 5 chapters",
            WrapUpTitle(
                mediaId = 1,
                title = "Manga Row",
                format = "MANGA",
                isManga = true,
                chaptersRead = 5,
                totalChapters = null
            ).metaLine()
        )
    }

    @Test
    fun `manga only profile has activity and lifetime fallbacks`() {
        val wrapUp = useCase(
            history = emptyList(),
            animeStats = AnimeStats(count = 0, episodesWatched = 0, meanScore = 0.0),
            mangaStats = MangaStats(count = 0, chaptersRead = 0L, volumesRead = 0L, meanScore = 0.0),
            collection = collection(),
            mangaCollection = collection(
                mangaEntry(
                    id = 1,
                    name = "Solo",
                    progress = 0,
                    chapters = 12,
                    volumes = 2,
                    score = 80.0,
                    completedYear = 2026,
                    completedMonth = 10
                ),
                mangaEntry(
                    id = 2,
                    name = "Ongoing",
                    status = "CURRENT",
                    progress = 40,
                    chapters = 100,
                    score = 60.0
                )
            ),
            today = today
        )

        assertTrue(wrapUp.hasActivity)
        assertEquals(2, wrapUp.lifetime.mangaCount)
        assertEquals(52L, wrapUp.lifetime.chaptersRead)
        assertEquals(2L, wrapUp.lifetime.volumesRead)
        assertEquals(70.0, wrapUp.lifetime.mangaMeanScore!!, 0.0001)
        assertEquals(70.0, wrapUp.mangaLibrary.averageScore!!, 0.0001)

        val card = buildWrapUpShareCard(wrapUp, WrapUpSelection.allTime, "Rin")
        assertEquals("Completed titles", card.topTitlesHeading)
        assertEquals(listOf("Solo"), card.topTitles.map { it.title })
        assertEquals("1", card.stats.first { it.label == "Completed" }.value)
        assertTrue(card.lifetimeLine.orEmpty().contains("mean score 7/10"))
        assertEquals(listOf("Manga"), card.formats.map { it.label })

        val fallback = buildWrapUpShareCard(wrapUp, WrapUpSelection.month(2026, 12), "Rin")
        assertEquals("Most read manga", fallback.topTitlesHeading)
        assertEquals(listOf("Ongoing", "Solo"), fallback.topTitles.map { it.title })
    }

    @Test
    fun `combined recap counts anime and manga completions separately and in totals`() {
        val wrapUp = useCase(
            history = listOf(day(LocalDate.of(2026, 11, 2), 1)),
            collection = collection(
                animeEntry(1, "Anime Finish", completedYear = 2026, completedMonth = 11, completedDay = 4)
            ),
            mangaCollection = collection(
                mangaEntry(
                    id = 101,
                    name = "Manga Finish",
                    progress = 24,
                    chapters = 24,
                    completedYear = 2026,
                    completedMonth = 11,
                    completedDay = 12
                )
            ),
            today = today
        )

        val recap = wrapUp.recap(WrapUpSelection.month(2026, 11))
        assertEquals(1, recap.completedCount)
        assertEquals(1, recap.completedMangaCount)
        assertEquals(12, recap.completedEpisodes)
        assertEquals(24, recap.completedChapters)
        assertEquals(
            WrapUpSelection.month(2026, 11),
            wrapUp.defaultSelection
        )

        val card = buildWrapUpShareCard(wrapUp, WrapUpSelection.month(2026, 11), "Rin")
        assertEquals("Watched in November 2026", card.topTitlesHeading)
        // Newest completion first regardless of medium: the manga finished on
        // the 12th must lead the anime finished on the 4th.
        assertEquals(listOf("Manga Finish", "Anime Finish"), card.topTitles.map { it.title })
        assertEquals("2", card.stats.first { it.label == "Completed" }.value)
        assertEquals(
            listOf("Manga" to "1", "TV" to "1"),
            card.formats.map { it.label to it.value }
        )
        assertEquals(
            "Best month · 2 titles" to "November 2026",
            card.spotlights.first { it.label.startsWith("Best month") }.let { it.label to it.value }
        )
    }

    @Test
    fun `export options default to the full aurora card and toggle one section at a time`() {
        val defaults = WrapUpExportOptions()
        assertEquals(WrapUpExportTemplate.AURORA, defaults.template)
        WrapUpExportSection.entries.forEach { section ->
            assertTrue(defaults.isSectionEnabled(section))
        }

        var options = defaults
        WrapUpExportSection.entries.forEach { section ->
            options = options.withSection(section, false)
            assertFalse(options.isSectionEnabled(section))
            WrapUpExportSection.entries
                .filter { it != section }
                .forEach { other -> assertTrue(options.isSectionEnabled(other)) }
            options = options.withSection(section, true)
            assertTrue(options.isSectionEnabled(section))
        }
        assertEquals(defaults, options)

        val themed = defaults.copy(template = WrapUpExportTemplate.SAKURA)
            .withSection(WrapUpExportSection.TITLES, false)
        val saverScope = SaverScope { true }
        val saved = with(WrapUpExportOptionsSaver) {
            with(saverScope) { save(themed) }
        }
        assertEquals(themed, WrapUpExportOptionsSaver.restore(saved!!))
        assertEquals(
            defaults,
            WrapUpExportOptionsSaver.restore(listOf("UNKNOWN", "true", "true", "true", "true", "true"))
        )
        assertEquals(
            WrapUpExportOptions(
                template = WrapUpExportTemplate.MIDNIGHT,
                showStats = false,
                showSpotlights = true,
                showTitles = false,
                showBreakdowns = false,
                showHighlights = true
            ),
            WrapUpExportOptionsSaver.restore(
                listOf("MIDNIGHT", "false", "true", "false", "false", "true")
            )
        )
    }

    @Test
    fun `export templates have distinct palettes and labels`() {
        assertEquals(
            listOf("AURORA", "MIDNIGHT", "SUNSET", "SAKURA"),
            WrapUpExportTemplate.entries.map { it.name }
        )
        WrapUpExportTemplate.entries.forEach { template ->
            assertTrue(template.label.isNotBlank())
            assertTrue(template.description.isNotBlank())
        }
        val palettes = WrapUpExportTemplate.entries.map { it.palette }
        assertEquals(palettes.size, palettes.distinct().size)
        // Aurora keeps the original exported card colours exactly.
        assertEquals(Color(0xFF161226), WrapUpExportTemplate.AURORA.palette.backgroundTop)
        assertEquals(Color(0xFF2A1A3D), WrapUpExportTemplate.AURORA.palette.backgroundBottom)
    }

    @Test
    fun `export sheet renderer and controls wire options and section tags`() {
        val sheet = source("app/src/main/java/com/anisequel/ui/screens/profile/WrapUpExportSheet.kt")
        assertTrue(sheet.contains("rememberSaveable(stateSaver = WrapUpExportOptionsSaver)"))
        assertTrue(sheet.contains("WrapUpExportControls("))
        assertTrue(sheet.contains("rememberWrapUpPreview(card, options)"))
        assertTrue(sheet.contains("renderWrapUpBitmap(card, options)"))
        assertTrue(sheet.contains("session.save(currentCard, currentBaseName, currentOptions)"))
        assertTrue(sheet.contains("session.share(currentCard, currentBaseName, currentOptions)"))

        val controls = source("app/src/main/java/com/anisequel/ui/screens/profile/WrapUpExportControls.kt")
        assertTrue(controls.contains("testTag(\"wrapup_export_controls\")"))
        assertTrue(controls.contains("testTag(\"wrapup_export_toggles\")"))
        assertTrue(controls.contains("testTag(\"wrapup_template_\${template.name.lowercase()}\")"))
        assertTrue(controls.contains("testTag(tag)"))
        WrapUpExportSection.entries.forEach { section ->
            assertTrue(section.testKey in setOf("stats", "spotlights", "titles", "breakdowns", "highlights"))
        }

        val renderer = source("app/src/main/java/com/anisequel/ui/screens/profile/WrapUpExportRenderer.kt")
        assertTrue(renderer.contains("options: WrapUpExportOptions = WrapUpExportOptions()"))
        assertTrue(renderer.contains("drawShareBackground(options.template)"))
        assertTrue(renderer.contains("if (options.showStats && card.stats.isNotEmpty())"))
        assertTrue(renderer.contains("if (options.showSpotlights && card.spotlights.isNotEmpty())"))
        assertTrue(renderer.contains("options.showTitles &&"))
        assertTrue(renderer.contains("if (options.showBreakdowns && hasBreakdowns)"))
        assertTrue(renderer.contains("showHighlights = options.showHighlights"))
    }

    @Test
    fun `tour progress and auto show gating`() {
        assertEquals(4, WRAP_UP_TOUR_STEP_COUNT)
        assertEquals(0.25f, wrapUpTourProgress(0), 0.0001f)
        assertEquals(0.5f, wrapUpTourProgress(1), 0.0001f)
        assertEquals(0.75f, wrapUpTourProgress(2), 0.0001f)
        assertEquals(1f, wrapUpTourProgress(3), 0.0001f)
        assertEquals(1f, wrapUpTourProgress(99), 0.0001f)
        assertEquals(0.25f, wrapUpTourProgress(-5), 0.0001f)

        assertFalse(shouldAutoShowWrapUpTour(tourCompleted = null, hasActivity = true))
        assertFalse(shouldAutoShowWrapUpTour(tourCompleted = true, hasActivity = true))
        assertFalse(shouldAutoShowWrapUpTour(tourCompleted = false, hasActivity = false))
        assertTrue(shouldAutoShowWrapUpTour(tourCompleted = false, hasActivity = true))
    }

    @Test
    fun `wrap up screen wires covers manga cards top bar actions and tour`() {
        val screen = source("app/src/main/java/com/anisequel/ui/screens/profile/ActivityWrapUpScreen.kt")
        assertTrue(screen.contains("testTag(\"wrapup_tour_button\")"))
        assertTrue(screen.contains("testTag(\"wrapup_export_button\")"))
        assertTrue(screen.contains("shouldAutoShowWrapUpTour(tourCompleted, hasActivity)"))
        assertTrue(screen.contains("viewModel.loadMangaLibrary()"))
        assertTrue(screen.contains("WrapUpMangaCompletedCard(recap = current)"))
        assertTrue(screen.contains("WrapUpMostReadMangaCard(library = wrapUp.mangaLibrary)"))

        val dialog = source("app/src/main/java/com/anisequel/ui/screens/profile/WrapUpOnboardingDialog.kt")
        assertTrue(dialog.contains("testTag(\"wrapup_tour_dialog\")"))
        assertTrue(dialog.contains("\"wrapup_tour_next\""))
        assertTrue(dialog.contains("\"wrapup_tour_finish\""))
        assertTrue(dialog.contains("val forward = targetState >= initialState"))

        val titles = source("app/src/main/java/com/anisequel/ui/screens/profile/ActivityWrapUpTitleComponents.kt")
        assertTrue(titles.contains("coverUrl = title.coverUrl"))
        assertTrue(titles.contains("AsyncImage("))
        assertTrue(titles.contains("chapterCountLabel"))

        val builder = source("app/src/main/java/com/anisequel/domain/usecase/BuildActivityWrapUpUseCase.kt")
        assertTrue(builder.contains("coverUrl = media.coverImage?.bestUrl"))
    }

    private fun source(path: String): String {
        var candidate = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (!File(candidate, "gradle.properties").isFile) {
            candidate = candidate.parentFile ?: error("could not locate project root")
        }
        return File(candidate, path).readText()
    }
}
