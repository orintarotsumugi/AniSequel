package com.anisequel

import com.anisequel.data.model.ActivityHistoryDay
import com.anisequel.data.model.AnimeStats
import com.anisequel.data.model.FuzzyDate
import com.anisequel.data.model.MangaStats
import com.anisequel.data.model.MediaListCollection
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.MediaListGroup
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.domain.usecase.BuildActivityWrapUpUseCase
import com.anisequel.domain.usecase.WrapUpFactIcon
import com.anisequel.domain.usecase.WrapUpLifetimeStats
import com.anisequel.domain.usecase.WrapUpMediaBalance
import com.anisequel.domain.usecase.WrapUpSelection
import com.anisequel.domain.usecase.WrapUpTitle
import com.anisequel.domain.usecase.countUnlockedMilestones
import com.anisequel.domain.usecase.dayCountLabel
import com.anisequel.domain.usecase.episodeCountLabel
import com.anisequel.domain.usecase.mediaBalance
import com.anisequel.domain.usecase.milestones
import com.anisequel.domain.usecase.unlockedMilestoneCount
import com.anisequel.ui.screens.profile.buildWrapUpShareCard
import com.anisequel.ui.screens.profile.completedEpisodesSummary
import com.anisequel.ui.screens.profile.mediaBalanceSplitWeights
import com.anisequel.ui.screens.profile.metaLine
import com.anisequel.ui.screens.profile.timelinePeakAmount
import com.anisequel.ui.screens.profile.wrapUpDefaultAdoption
import com.anisequel.ui.screens.profile.wrapUpExportBaseName
import com.anisequel.ui.screens.profile.wrapUpLifetimeItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/** Regression pins for the Wrap-Up audit fixes. */
class ActivityWrapUpRegressionTest {

    private val useCase = BuildActivityWrapUpUseCase()
    private val today = LocalDate.of(2026, 12, 25)

    private fun day(date: LocalDate, amount: Int) = ActivityHistoryDay(
        date = date.atStartOfDay().toEpochSecond(ZoneOffset.UTC).toInt(),
        amount = amount,
        level = null
    )

    private fun listEntry(
        id: Int,
        name: String,
        score: Double? = null,
        status: String = "COMPLETED",
        progress: Int = 12,
        episodes: Int = 12,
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
            format = "TV",
            type = "ANIME",
            episodes = episodes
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
    fun `future period has no comparison fact`() {
        val wrapUp = useCase(
            history = listOf(day(LocalDate.of(2026, 11, 2), 4)),
            today = today
        )
        val recap = wrapUp.recap(WrapUpSelection.month(2027, 1))
        assertNull(recap.comparison)
        assertEquals("Not started yet", recap.subtitle)
        assertFalse(recap.facts.any { it.icon == WrapUpFactIcon.COMPARISON })
    }

    @Test
    fun `empty all time recap has no fake today range`() {
        val wrapUp = useCase(history = emptyList(), today = today)
        val recap = wrapUp.recap(WrapUpSelection.allTime)
        assertNull(recap.startDate)
        assertNull(recap.endDate)
        assertEquals(0, recap.daysInPeriod)
        assertEquals("No activity yet", recap.subtitle)
        assertTrue(recap.facts.none { it.value.contains("1 day") || it.detail.contains("of 1 day") })
        assertEquals(
            "No days to count",
            recap.facts.first { it.icon == WrapUpFactIcon.CALENDAR }.detail
        )
    }

    @Test
    fun `milestone total counts unlocked items beyond the visible three`() {
        val wrapUp = useCase(
            history = emptyList(),
            animeStats = AnimeStats(episodesWatched = 1200, minutesWatched = 24 * 60L),
            mangaStats = MangaStats(chaptersRead = 1000L),
            today = today
        )
        val shown = wrapUp.milestones
        // Three unlocked rows plus the next locked goal to chase.
        assertEquals(4, shown.size)
        assertEquals(3, shown.count { it.unlocked })
        assertEquals(1, shown.count { !it.unlocked })
        assertEquals(5, wrapUp.unlockedMilestoneCount)
        assertEquals(5, countUnlockedMilestones(wrapUp))
    }

    @Test
    fun `day count label pluralizes one day`() {
        assertEquals("1 day", dayCountLabel(1))
        assertEquals("0 days", dayCountLabel(0))
        assertEquals("2 days", dayCountLabel(2))
    }

    @Test
    fun `lifetime mean score falls back to list scores`() {
        val wrapUp = useCase(
            history = emptyList(),
            animeStats = AnimeStats(meanScore = 0.0),
            collection = collection(
                listEntry(1, "A", score = 80.0),
                listEntry(2, "B", score = 90.0),
                listEntry(3, "C", score = null)
            ),
            today = today
        )
        assertEquals(85.0, requireNotNull(wrapUp.lifetime.animeMeanScore), 0.001)
    }

    @Test
    fun `zero entry balance is not drawn as a manga split or spotlight`() {
        val wrapUp = useCase(
            history = emptyList(),
            animeStats = AnimeStats(count = 0, episodesWatched = 10),
            mangaStats = MangaStats(count = 0, chaptersRead = 5L),
            today = today
        )
        val balance = wrapUp.mediaBalance
        assertTrue(balance.hasData)
        assertFalse(balance.hasEntries)
        val card = buildWrapUpShareCard(
            wrapUp = wrapUp,
            selection = WrapUpSelection.allTime,
            username = "Rin"
        )
        assertFalse(card.spotlights.any { it.label == "Anime vs manga" })
    }

    @Test
    fun `share card lifetime line pluralizes one episode and chapter`() {
        val wrapUp = useCase(
            history = emptyList(),
            animeStats = AnimeStats(episodesWatched = 1, minutesWatched = 5L),
            mangaStats = MangaStats(chaptersRead = 1L),
            today = today
        )
        val card = buildWrapUpShareCard(
            wrapUp = wrapUp,
            selection = WrapUpSelection.allTime,
            username = "Rin"
        )
        val line = requireNotNull(card.lifetimeLine)
        assertTrue(line.contains("1 episode"))
        assertTrue(line.contains("1 chapter"))
        assertFalse(line.contains("1 episodes"))
        assertFalse(line.contains("1 chapters"))
    }

    @Test
    fun `meta line singularizes one episode`() {
        assertEquals(
            "TV • 1 ep",
            WrapUpTitle(
                mediaId = 1,
                title = "Single",
                format = "TV",
                watchedEpisodes = 1
            ).metaLine()
        )
        assertEquals(
            "TV • 1 ep",
            WrapUpTitle(
                mediaId = 2,
                title = "Total",
                format = "TV",
                totalEpisodes = 1
            ).metaLine()
        )
        assertEquals(
            "TV • 1 / 12 eps",
            WrapUpTitle(
                mediaId = 3,
                title = "Partial",
                format = "TV",
                watchedEpisodes = 1,
                totalEpisodes = 12
            ).metaLine()
        )
        assertEquals("12 eps", episodeCountLabel(12))
    }

    @Test
    fun `timeline peak label matches bucket sum not busiest day`() {
        val wrapUp = useCase(
            history = listOf(
                day(LocalDate.of(2026, 11, 2), 4),
                day(LocalDate.of(2026, 11, 3), 5)
            ),
            today = today
        )
        val recap = wrapUp.recap(WrapUpSelection.month(2026, 11))
        assertEquals(5, recap.busiestAmount)
        assertEquals(9, timelinePeakAmount(recap))
    }

    @Test
    fun `media balance keeps a tiny nonzero slice even with an extreme split`() {
        val animeMinor = mediaBalanceSplitWeights(
            WrapUpMediaBalance(
                animeCount = 1,
                mangaCount = 999,
                episodesWatched = 0,
                chaptersRead = 0L
            )
        )
        assertTrue(animeMinor.first >= 0.04f)
        assertTrue(animeMinor.second >= 0.04f)
        assertEquals(1f, animeMinor.first + animeMinor.second, 0.0001f)

        val mangaMinor = mediaBalanceSplitWeights(
            WrapUpMediaBalance(
                animeCount = 999,
                mangaCount = 1,
                episodesWatched = 0,
                chaptersRead = 0L
            )
        )
        assertTrue(mangaMinor.second >= 0.04f)

        val noEntries = mediaBalanceSplitWeights(
            WrapUpMediaBalance(
                animeCount = 0,
                mangaCount = 0,
                episodesWatched = 10,
                chaptersRead = 5L
            )
        )
        assertEquals(0f, noEntries.first)
        assertEquals(0f, noEntries.second)
    }

    @Test
    fun `all time recap keeps undated completed titles`() {
        val wrapUp = useCase(
            history = emptyList(),
            collection = collection(listEntry(1, "Undated Finish")),
            today = today
        )
        assertTrue(wrapUp.hasActivity)
        assertEquals(1, wrapUp.library.completedCount)
        assertNull(wrapUp.library.completedTitles.single().completedOn)

        val recap = wrapUp.recap(WrapUpSelection.allTime)
        assertNull(recap.startDate)
        assertEquals("No dated activity", recap.subtitle)
        assertEquals(1, recap.completedCount)
        assertEquals(listOf("Undated Finish"), recap.completedTitles.map { it.title })
        assertEquals(12, recap.completedEpisodes)
    }

    @Test
    fun `default selection is adopted only before the user picks a period`() {
        val nextDefault = WrapUpSelection.month(2026, 11)
        assertEquals(
            nextDefault,
            wrapUpDefaultAdoption(hasUserSelection = false, default = nextDefault)
        )
        assertNull(
            wrapUpDefaultAdoption(hasUserSelection = true, default = nextDefault)
        )
    }

    @Test
    fun `export base name is stable under a Turkish locale`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val wrapUp = useCase(history = emptyList(), today = today)
            val card = buildWrapUpShareCard(
                wrapUp = wrapUp,
                selection = WrapUpSelection.allTime,
                username = "Rin"
            )
            assertEquals("anisequel-wrapup-all-time", wrapUpExportBaseName(card))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun `completed card summary surfaces completed episodes`() {
        val wrapUp = useCase(
            history = emptyList(),
            collection = collection(
                listEntry(
                    1,
                    "First",
                    completedYear = 2026,
                    completedMonth = 11,
                    completedDay = 5
                ),
                listEntry(
                    2,
                    "Second",
                    completedYear = 2026,
                    completedMonth = 11,
                    completedDay = 20
                )
            ),
            today = today
        )
        val recap = wrapUp.recap(WrapUpSelection.month(2026, 11))
        assertEquals(24, recap.completedEpisodes)
        assertEquals("24 eps in completed titles", completedEpisodesSummary(recap))

        val none = useCase(history = emptyList(), today = today)
            .recap(WrapUpSelection.month(2026, 11))
        assertNull(completedEpisodesSummary(none))
    }

    @Test
    fun `lifetime card falls back to entry counts when no watch totals exist`() {
        val entriesOnly = wrapUpLifetimeItems(
            WrapUpLifetimeStats(animeCount = 4, mangaCount = 2)
        )
        assertEquals(
            listOf("Anime entries" to "4", "Manga entries" to "2"),
            entriesOnly
        )

        val withWatch = wrapUpLifetimeItems(
            WrapUpLifetimeStats(animeCount = 4, episodesWatched = 10)
        )
        assertEquals(listOf("Episodes watched" to "10"), withWatch)
    }

    @Test
    fun `zero watch time hides the otaku level`() {
        assertFalse(WrapUpLifetimeStats(animeCount = 5).hasWatchTime)
        assertTrue(WrapUpLifetimeStats(minutesWatched = 60L).hasWatchTime)

        val wrapUp = useCase(
            history = emptyList(),
            animeStats = AnimeStats(count = 5, episodesWatched = 0, minutesWatched = 0L),
            today = today
        )
        val card = buildWrapUpShareCard(
            wrapUp = wrapUp,
            selection = WrapUpSelection.allTime,
            username = "Rin"
        )
        assertNull(card.otakuLine)
    }
}
