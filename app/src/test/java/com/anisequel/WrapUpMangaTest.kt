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
import com.anisequel.ui.screens.profile.WRAP_UP_CAPTION_LIMIT
import com.anisequel.ui.screens.profile.WRAP_UP_DEFAULT_DIM
import com.anisequel.ui.screens.profile.WrapUpExportAccent
import com.anisequel.ui.screens.profile.WrapUpExportBackground
import com.anisequel.ui.screens.profile.WrapUpExportFormat
import com.anisequel.ui.screens.profile.WrapUpExportOptions
import com.anisequel.ui.screens.profile.WrapUpExportOptionsSaver
import com.anisequel.ui.screens.profile.WrapUpExportResolution
import com.anisequel.ui.screens.profile.WrapUpExportSection
import com.anisequel.ui.screens.profile.WrapUpExportTemplate
import com.anisequel.ui.screens.profile.WrapUpExportTone
import com.anisequel.ui.screens.profile.buildWrapUpShareCard
import com.anisequel.ui.screens.profile.buildWrapUpShareText
import com.anisequel.ui.screens.profile.completedChaptersSummary
import com.anisequel.ui.screens.profile.isSectionEnabled
import com.anisequel.ui.screens.profile.metaLine
import com.anisequel.ui.screens.profile.paletteFor
import com.anisequel.ui.screens.profile.withAccent
import com.anisequel.ui.screens.profile.withBackground
import com.anisequel.ui.screens.profile.withCaption
import com.anisequel.ui.screens.profile.withDim
import com.anisequel.ui.screens.profile.withFormat
import com.anisequel.ui.screens.profile.withSection
import com.anisequel.ui.screens.profile.withTone
import com.anisequel.ui.screens.profile.wrapUpProfileLink
import com.anisequel.ui.screens.profile.shouldAutoShowWrapUpTour
import com.anisequel.ui.screens.profile.wrapUpTourProgress
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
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
    fun `share card keeps exact covers and limits featured covers to three distinct URLs`() {
        val wrapUp = useCase(
            history = listOf(day(LocalDate.of(2026, 11, 2), 4)),
            collection = collection(),
            mangaCollection = collection(
                mangaEntry(
                    id = 101,
                    name = "No Cover",
                    completedYear = 2026,
                    completedMonth = 11,
                    completedDay = 5
                ),
                mangaEntry(
                    id = 102,
                    name = "Cover A",
                    coverUrl = "https://img.anilist.co/a.jpg",
                    completedYear = 2026,
                    completedMonth = 11,
                    completedDay = 4
                ),
                mangaEntry(
                    id = 103,
                    name = "Cover B",
                    coverUrl = "https://img.anilist.co/b.jpg",
                    completedYear = 2026,
                    completedMonth = 11,
                    completedDay = 3
                ),
                mangaEntry(
                    id = 104,
                    name = "Cover C",
                    coverUrl = "https://img.anilist.co/c.jpg",
                    completedYear = 2026,
                    completedMonth = 11,
                    completedDay = 2
                ),
                mangaEntry(
                    id = 105,
                    name = "Cover D",
                    coverUrl = "https://img.anilist.co/d.jpg",
                    completedYear = 2026,
                    completedMonth = 11,
                    completedDay = 1
                )
            ),
            today = today
        )
        val card = buildWrapUpShareCard(wrapUp, WrapUpSelection.month(2026, 11), "Rin")
        assertEquals(
            "https://img.anilist.co/a.jpg",
            card.topTitles.first { it.title == "Cover A" }.coverUrl
        )
        assertTrue(card.topTitles.any { it.coverUrl == null })
        assertEquals(3, card.covers.size)
        assertEquals(3, card.covers.mapNotNull { it.coverUrl }.distinct().size)
        assertTrue(card.covers.none { it.coverUrl.isNullOrBlank() })
        assertTrue(
            card.covers.all { cover -> card.topTitles.any { it.coverUrl == cover.coverUrl } }
        )
    }

    @Test
    fun `fallback share card keeps both anime and manga when neither completed in the period`() {
        val wrapUp = useCase(
            history = listOf(day(LocalDate.of(2026, 11, 2), 1)),
            collection = collection(
                animeEntry(1, "Anime Ongoing", progress = 4)
            ),
            mangaCollection = collection(
                mangaEntry(
                    id = 101,
                    name = "Manga Ongoing",
                    status = "CURRENT",
                    progress = 8,
                    chapters = 50
                )
            ),
            today = today
        )
        val card = buildWrapUpShareCard(wrapUp, WrapUpSelection.month(2026, 11), "Rin")
        assertEquals("Most watched & most read", card.topTitlesHeading)
        assertEquals(
            listOf("Anime Ongoing", "Manga Ongoing"),
            card.topTitles.map { it.title }
        )
    }

    @Test
    fun `fallback share card interleaves anime and manga instead of crowding manga out`() {
        val wrapUp = useCase(
            history = listOf(day(LocalDate.of(2026, 11, 2), 1)),
            collection = collection(
                animeEntry(1, "Anime Leader", progress = 50),
                animeEntry(2, "Anime Runner Up", progress = 30)
            ),
            mangaCollection = collection(
                mangaEntry(
                    id = 101,
                    name = "Manga Leader",
                    status = "CURRENT",
                    progress = 40,
                    chapters = 50
                )
            ),
            today = today
        )
        val card = buildWrapUpShareCard(wrapUp, WrapUpSelection.month(2026, 11), "Rin")
        assertEquals(
            listOf("Anime Leader", "Manga Leader", "Anime Runner Up"),
            card.topTitles.map { it.title }
        )
    }

    @Test
    fun `share card completion heading matches the medium`() {
        val mangaOnly = useCase(
            history = emptyList(),
            collection = collection(),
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
        val readCard = buildWrapUpShareCard(mangaOnly, WrapUpSelection.month(2026, 11), "Rin")
        assertEquals("Read in November 2026", readCard.topTitlesHeading)
        assertEquals(
            "Completed titles",
            buildWrapUpShareCard(mangaOnly, WrapUpSelection.allTime, "Rin").topTitlesHeading
        )

        val animeOnly = useCase(
            history = emptyList(),
            collection = collection(
                animeEntry(
                    id = 1,
                    name = "Anime Finish",
                    completedYear = 2026,
                    completedMonth = 11,
                    completedDay = 4
                )
            ),
            today = today
        )
        val watchedCard = buildWrapUpShareCard(animeOnly, WrapUpSelection.month(2026, 11), "Rin")
        assertEquals("Watched in November 2026", watchedCard.topTitlesHeading)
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
        assertEquals("Finished in November 2026", card.topTitlesHeading)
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
            listOf("AURORA", "MIDNIGHT", "SUNSET", "SAKURA", "NEON_GRID", "GILDED", "MANGA_INK", "FOREST"),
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
        assertTrue(sheet.contains("rememberWrapUpPreview(card, options, covers)"))
        assertTrue(sheet.contains("renderWrapUpBitmap(card, options, covers)"))
        assertTrue(sheet.contains("session.save(currentCard, currentBaseName, currentOptions)"))
        assertTrue(sheet.contains("session.share(currentCard, currentBaseName, currentOptions)"))

        val controls = source("app/src/main/java/com/anisequel/ui/screens/profile/WrapUpExportControls.kt")
        assertTrue(controls.contains("testTag(\"wrapup_export_controls\")"))
        assertTrue(controls.contains("testTag(\"wrapup_export_toggles\")"))
        assertTrue(controls.contains("testTag(\"wrapup_template_\${template.name.lowercase(Locale.ROOT)}\")"))
        assertTrue(controls.contains("testTag(tag)"))
        assertTrue(controls.contains("\"wrapup_custom_background_field\""))
        assertTrue(controls.contains("testTag(\"wrapup_section_order\")"))
        assertTrue(controls.contains("\"wrapup_toggle_header\""))
        WrapUpExportSection.entries.forEach { section ->
            assertTrue(
                section.testKey in setOf(
                    "stats", "spotlights", "rhythm", "titles", "top_rated",
                    "covers", "studios", "breakdowns", "highlights"
                )
            )
        }

        val renderer = source("app/src/main/java/com/anisequel/ui/screens/profile/WrapUpExportRenderer.kt")
        assertTrue(renderer.contains("options: WrapUpExportOptions = WrapUpExportOptions()"))
        assertTrue(renderer.contains("drawShareBackground("))
        assertTrue(renderer.contains("\"FEATURED COVERS\""))
        assertTrue(renderer.contains("options.orderedSections.forEach { section ->"))
        assertTrue(renderer.contains("if (!options.showFooter) return"))
        val sectionDispatch = source(
            "app/src/main/java/com/anisequel/ui/screens/profile/WrapUpExportSectionDispatch.kt"
        )
        assertTrue(sectionDispatch.contains("if (options.showStats && card.stats.isNotEmpty())"))
        assertTrue(sectionDispatch.contains("if (options.showSpotlights && card.spotlights.isNotEmpty())"))
        assertTrue(sectionDispatch.contains("options.showTitles &&"))
        assertTrue(sectionDispatch.contains("if (options.showBreakdowns && hasBreakdowns)"))
        assertTrue(sectionDispatch.contains("options.showRhythm && card.rhythm.isNotEmpty()"))
        assertTrue(sectionDispatch.contains("options.showTopRated && card.topRated.isNotEmpty()"))
        assertTrue(sectionDispatch.contains("options.showStudios && (card.studios.isNotEmpty() || card.tags.isNotEmpty())"))
        assertTrue(sheet.contains("rememberWrapUpCoverBitmaps(card, options)"))
        assertTrue(sheet.contains("loadWrapUpCoverBitmaps(context, card, options)"))
        val customControls = source(
            "app/src/main/java/com/anisequel/ui/screens/profile/WrapUpExportCustomizationControls.kt"
        )
        assertTrue(customControls.contains("fun WrapUpColorField("))
        assertTrue(customControls.contains("fun WrapUpOrderRow("))
        val layout = source("app/src/main/java/com/anisequel/ui/screens/profile/WrapUpExportLayout.kt")
        assertTrue(layout.contains("if (!options.showHighlights) return emptyList()"))
        assertTrue(layout.contains("if (!options.showRhythm || card.rhythm.isEmpty())"))
        assertTrue(layout.contains("if (!options.showTopRated || card.topRated.isEmpty())"))
        assertTrue(layout.contains("if (!options.showStudios || (card.studios.isEmpty() && card.tags.isEmpty()))"))
        assertTrue(layout.contains("options.orderedSections.forEach { section ->"))
        assertTrue(layout.contains("shareCoverSectionHeight"))
    }

    @Test
    fun `export studio formats tones and backgrounds keep their stated contracts`() {
        val defaults = WrapUpExportOptions()
        assertEquals(WrapUpExportFormat.STORY, defaults.format)
        assertEquals(WrapUpExportTone.DARK, defaults.tone)
        assertEquals(WrapUpExportBackground.MOTIF, defaults.background)
        assertEquals(WRAP_UP_DEFAULT_DIM, defaults.dim, 0.0001f)
        assertEquals("", defaults.caption)
        assertTrue(defaults.dimAllowed)

        assertEquals(listOf("STANDARD", "SQUARE", "PORTRAIT", "STORY"), WrapUpExportFormat.entries.map { it.name })
        assertEquals(null, WrapUpExportFormat.STANDARD.fixedHeight)
        assertEquals(1080, WrapUpExportFormat.SQUARE.fixedHeight)
        assertEquals(1350, WrapUpExportFormat.PORTRAIT.fixedHeight)
        assertEquals(1920, WrapUpExportFormat.STORY.fixedHeight)
        assertEquals(1080, WrapUpExportFormat.SQUARE.width)
        assertTrue(WrapUpExportFormat.SQUARE.pixelLabel.contains("1080 × 1080"))
        assertTrue(WrapUpExportFormat.STANDARD.pixelLabel.contains("auto height"))
        WrapUpExportFormat.entries.forEach { format ->
            assertTrue(format.label.isNotBlank())
            assertTrue(format.description.isNotBlank())
            assertTrue(format.aspectRatio > 0f)
        }

        WrapUpExportTemplate.entries.forEach { template ->
            assertEquals(template.palette, template.paletteFor(WrapUpExportTone.DARK))
            val black = template.paletteFor(WrapUpExportTone.PURE_BLACK)
            assertEquals(Color.Black, black.backgroundTop)
            assertEquals(Color.Black, black.backgroundBottom)
            val light = template.paletteFor(WrapUpExportTone.LIGHT)
            assertTrue(light.backgroundTop != template.palette.backgroundTop)
            assertTrue(light.onSurface != light.backgroundTop)
        }
        assertEquals(
            listOf("DARK", "LIGHT", "PURE_BLACK"),
            WrapUpExportTone.entries.map { it.name }
        )
        assertEquals(
            listOf("MOTIF", "GRADIENT", "SOLID", "CLEAR"),
            WrapUpExportBackground.entries.map { it.name }
        )
        assertFalse(WrapUpExportBackground.SOLID.let { defaults.copy(background = it).dimAllowed })
        assertFalse(WrapUpExportBackground.CLEAR.let { defaults.copy(background = it).dimAllowed })
        assertTrue(WrapUpExportBackground.GRADIENT.let { defaults.copy(background = it).dimAllowed })
    }

    @Test
    fun `export options couple clear to standard and clamp dim and caption`() {
        val defaults = WrapUpExportOptions()
        val cleared = defaults.withFormat(WrapUpExportFormat.SQUARE).withBackground(WrapUpExportBackground.CLEAR)
        assertEquals(WrapUpExportFormat.STANDARD, cleared.format)
        assertEquals(WrapUpExportBackground.CLEAR, cleared.background)
        // Leaving Standard cannot leave a transparent Clear card that is drawn as Solid.
        assertEquals(WrapUpExportBackground.MOTIF, cleared.withFormat(WrapUpExportFormat.PORTRAIT).background)
        assertEquals(WrapUpExportFormat.SQUARE, defaults.withFormat(WrapUpExportFormat.SQUARE).format)
        assertEquals(0f, defaults.withDim(-2f).dim, 0.0001f)
        assertEquals(1f, defaults.withDim(3f).dim, 0.0001f)
        val longCaption = "x".repeat(WRAP_UP_CAPTION_LIMIT + 20)
        val caption = defaults.withCaption(longCaption).caption
        assertEquals(WRAP_UP_CAPTION_LIMIT, caption.length)
        assertEquals(defaults, defaults.withTone(WrapUpExportTone.DARK))
        assertEquals(
            listOf("TEMPLATE", "SUNRISE", "OCEAN", "MONO"),
            WrapUpExportAccent.entries.map { it.name }
        )
        val base = WrapUpExportTemplate.AURORA.paletteFor(WrapUpExportTone.DARK)
        val sunrise = WrapUpExportTemplate.AURORA.paletteFor(
            WrapUpExportTone.DARK,
            WrapUpExportAccent.SUNRISE
        )
        assertEquals(base.backgroundTop, sunrise.backgroundTop)
        assertEquals(Color(0xFFFF7A59), sunrise.accent)
        assertEquals(Color(0xFFFFC857), sunrise.accentWarm)
        assertTrue(sunrise.accent != base.accent)
        val lightSunrise = WrapUpExportTemplate.AURORA.paletteFor(
            WrapUpExportTone.LIGHT,
            WrapUpExportAccent.SUNRISE
        )
        assertTrue(lightSunrise.accent != sunrise.accent)
        assertEquals(
            sunrise,
            defaults.withAccent(WrapUpExportAccent.SUNRISE).palette
        )
    }

    @Test
    fun `export options saver round trips studio fields and accepts the old six slot state`() {
        val updated = WrapUpExportOptions(
            template = WrapUpExportTemplate.SUNSET,
            format = WrapUpExportFormat.PORTRAIT,
            tone = WrapUpExportTone.LIGHT,
            accent = WrapUpExportAccent.OCEAN,
            background = WrapUpExportBackground.GRADIENT,
            dim = 0.65f,
            caption = "A good month",
            showStats = false,
            showSpotlights = true,
            showRhythm = false,
            showTitles = false,
            showTopRated = false,
            showStudios = false,
            showBreakdowns = true,
            showHighlights = false,
            resolution = WrapUpExportResolution.UHD_4K,
            showTitleCovers = false,
            showTopRatedCovers = false
        )
        val scope = SaverScope { true }
        // listSaver types its saved value as Any, so unwrap the string list
        // before reading the slot count and feeding restore().
        val saved = with(WrapUpExportOptionsSaver) { with(scope) { save(updated) } } as List<*>
        assertEquals(26, saved.size)
        assertEquals(updated, WrapUpExportOptionsSaver.restore(saved))

        val legacy = WrapUpExportOptionsSaver.restore(
            listOf("MIDNIGHT", "false", "true", "false", "false", "true")
        )!!
        assertEquals(WrapUpExportFormat.STORY, legacy.format)
        assertEquals(WrapUpExportTone.DARK, legacy.tone)
        assertEquals(WrapUpExportBackground.MOTIF, legacy.background)
        assertEquals(WRAP_UP_DEFAULT_DIM, legacy.dim, 0.0001f)
        assertEquals("", legacy.caption)
        assertEquals(WrapUpExportTemplate.MIDNIGHT, legacy.template)
        assertEquals(WrapUpExportAccent.TEMPLATE, legacy.accent)
        assertTrue(legacy.showRhythm)
        assertTrue(legacy.showTopRated)
        assertTrue(legacy.showStudios)
        assertFalse(legacy.showStats)

        // A corrupt state cannot leave Clear attached to a non-Standard size.
        val coerced = WrapUpExportOptionsSaver.restore(
            listOf(
                "AURORA", "true", "true", "true", "true", "true",
                "SQUARE", "LIGHT", "CLEAR", "0.4", "hi"
            )
        )!!
        assertEquals(WrapUpExportFormat.SQUARE, coerced.format)
        assertEquals(WrapUpExportBackground.MOTIF, coerced.background)
        assertEquals(WrapUpExportAccent.TEMPLATE, coerced.accent)
        assertTrue(coerced.showRhythm)
        assertTrue(coerced.showTopRated)
        assertTrue(coerced.showStudios)
    }

    @Test
    fun `export profile link and share text mirror the studio actions`() {
        assertEquals("https://anilist.co/user/Rin", wrapUpProfileLink(null, "Rin"))
        assertEquals("https://anilist.co/user/Rin", wrapUpProfileLink(null, "@Rin"))
        assertEquals("https://anilist.co/user/Rin", wrapUpProfileLink("  https://anilist.co/user/Rin  ", null))
        assertEquals(null, wrapUpProfileLink(null, null))
        assertEquals(null, wrapUpProfileLink(null, "   "))
        assertEquals(null, wrapUpProfileLink("  ", null))

        assertEquals("A good month\n\nhttps://anilist.co/user/Rin", buildWrapUpShareText(" A good month ", "https://anilist.co/user/Rin"))
        assertEquals("A good month", buildWrapUpShareText("A good month", null))
        assertEquals("https://anilist.co/user/Rin", buildWrapUpShareText("   ", "https://anilist.co/user/Rin"))
        assertEquals(null, buildWrapUpShareText("", null))
        assertEquals(null, buildWrapUpShareText("   ", "  "))
    }

    @Test
    fun `export sheet exposes studio pager actions and share text`() {
        val sheet = source("app/src/main/java/com/anisequel/ui/screens/profile/WrapUpExportSheet.kt")
        assertTrue(sheet.contains("HorizontalPager("))
        assertTrue(sheet.contains("rememberPagerState("))
        assertTrue(sheet.contains("animateScrollToPage("))
        assertTrue(sheet.contains("testTag(\"wrapup_template_pager\")"))
        assertTrue(sheet.contains("testTag(\"wrapup_template_dots\")"))
        assertTrue(sheet.contains("testTag(\"wrapup_reset_button\")"))
        assertTrue(sheet.contains("testTag(\"wrapup_copy_link_button\")"))
        assertTrue(sheet.contains("AppVectorIcons.CopyLink"))
        assertTrue(sheet.contains("ClipData.newPlainText"))
        assertTrue(sheet.contains("options.resolution.label"))
        assertTrue(sheet.contains("buildWrapUpShareText(options.caption, card.link)"))
        assertTrue(sheet.contains("rememberWrapUpPreview(card, options, covers)"))
        // The caption field opens the keyboard; the scrolling column has to
        // add IME padding or the action buttons stay hidden behind it.
        assertTrue(sheet.contains(".imePadding()"))
        assertTrue(sheet.contains("ExpressiveMotion.FastSpatialDp"))
        // The pager dots use the shared scalar-progress helper: animateColorAsState
        // on theme roles retargets every frame of the animated colour scheme.
        assertTrue(sheet.contains("rememberStateColor("))
        assertTrue(sheet.contains("ExpressiveMotion.FastEffects"))
        assertFalse(sheet.contains("ExpressiveMotion.FastColorEffects"))

        val controls = source("app/src/main/java/com/anisequel/ui/screens/profile/WrapUpExportControls.kt")
        assertTrue(controls.contains("testTag(\"wrapup_format_\${format.name.lowercase(Locale.ROOT)}\")"))
        assertTrue(controls.contains("testTag(\"wrapup_tone_bar\")"))
        assertTrue(controls.contains("testTag(\"wrapup_background_\${background.name.lowercase(Locale.ROOT)}\")"))
        assertTrue(controls.contains("testTag(\"wrapup_dim_slider\")"))
        assertTrue(controls.contains("testTag(\"wrapup_dim_value\")"))
        assertTrue(controls.contains("testTag(\"wrapup_caption_field\")"))
        assertTrue(controls.contains("testTag(\"wrapup_caption_counter\")"))
        assertTrue(controls.contains("testTag(\"wrapup_accent_bar\")"))
        assertTrue(controls.contains("rememberBoundSliderState(value = options.dim)"))

        val renderer = source("app/src/main/java/com/anisequel/ui/screens/profile/WrapUpExportRenderer.kt")
        assertTrue(renderer.contains("internal fun wrapUpExportHeight("))
        assertTrue(renderer.contains("WRAP_UP_STANDARD_CORNER"))
        assertTrue(renderer.contains("drawShareBackground("))
        val layout = source("app/src/main/java/com/anisequel/ui/screens/profile/WrapUpExportLayout.kt")
        assertTrue(layout.contains("WrapUpExportFormat.STANDARD"))
        assertTrue(layout.contains("options.caption"))

        val backdrop = source("app/src/main/java/com/anisequel/ui/screens/profile/WrapUpExportBackdrop.kt")
        assertTrue(backdrop.contains("WrapUpExportBackground.CLEAR"))
        assertTrue(backdrop.contains("WrapUpExportBackground.GRADIENT"))
        assertTrue(backdrop.contains("WrapUpExportBackground.SOLID"))
        assertTrue(backdrop.contains("shareDimmed("))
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

    @Test
    fun `wrap up uses expressive period popup and named provider sections`() {
        val screen = source("app/src/main/java/com/anisequel/ui/screens/profile/ActivityWrapUpScreen.kt")
        assertTrue(screen.contains("WrapUpPeriodPickerHost("))
        assertTrue(screen.contains("wrapUpProviderItems(wrapUp)"))
        assertTrue(screen.contains("wrapUpSection("))

        val picker = source("app/src/main/java/com/anisequel/ui/screens/profile/ActivityWrapUpPeriodPicker.kt")
        assertTrue(picker.contains("rememberFullHeightSheetState()"))
        assertTrue(picker.contains("ModalBottomSheet("))
        assertTrue(picker.contains("ExpressivePolygonSegmentedBar("))
        assertTrue(picker.contains("FlowRow("))
        assertTrue(picker.contains("testTag(\"wrapup_period_sheet\")"))
        assertFalse(picker.contains("rememberModalBottomSheetState"))

        val provider = source("app/src/main/java/com/anisequel/ui/screens/profile/ActivityWrapUpProviderComponents.kt")
        listOf(
            "topTags",
            "topReleaseYears",
            "topStudios",
            "topVoiceActors",
            "topStaff",
            "topCountries",
            "topStartYears"
        ).forEach { field -> assertTrue(provider.contains("lifetime.$field")) }
        assertTrue(provider.contains("description = description"))

        val shell = source("app/src/main/java/com/anisequel/ui/screens/profile/ActivityWrapUpShell.kt")
        assertTrue(shell.contains("description: String? = null"))
        assertTrue(shell.contains("if (!description.isNullOrBlank())"))
    }

    private fun source(path: String): String {
        var candidate = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (!File(candidate, "gradle.properties").isFile) {
            candidate = candidate.parentFile ?: error("could not locate project root")
        }
        return File(candidate, path).readText()
    }
}
