package com.anisequel.domain.usecase

import com.anisequel.data.model.formatLabelOf
import java.time.YearMonth
import java.util.Locale

/**
 * The Wrapped-inspired story cards that sit on top of the core recap arithmetic.
 *
 * Everything here is pure so the cards can be pinned by JVM tests without a
 * device: the UI only maps these strings and numbers to rows and shapes.
 */

/** A viewer personality derived from the genres and habits already on the profile. */
data class WrapUpArchetype(
    val title: String,
    val blurb: String,
    /** The genre that drove the pick, when one was available. */
    val genre: String? = null
)

/** One achievement or next goal shown on the Milestones card. */
data class WrapUpMilestone(
    val id: String,
    val title: String,
    val detail: String,
    val unlocked: Boolean,
    /** 0f..1f progress toward the threshold, always 1f when unlocked. */
    val progress: Float
)

/** Anime-versus-manga split for the balance card. */
data class WrapUpMediaBalance(
    val animeCount: Int,
    val mangaCount: Int,
    val episodesWatched: Int,
    val chaptersRead: Long
) {
    val totalEntries: Int get() = animeCount + mangaCount
    /** Share of listed entries that are anime, 0f..1f. */
    val animeShare: Float
        get() = if (totalEntries > 0) animeCount.toFloat() / totalEntries else 0f
    val hasData: Boolean get() = totalEntries > 0 || episodesWatched > 0 || chaptersRead > 0L
    /** Whether the anime/manga split itself can be drawn; zero entries must not
     * become a full manga bar just because episode or chapter totals exist. */
    val hasEntries: Boolean get() = totalEntries > 0
}

/** The viewer's dominant genre mapped to a readable Wrapped-style persona. */
internal fun buildArchetype(
    topGenres: List<WrapUpNamedCount>,
    completionRate: Float?,
    animeCount: Int,
    mangaCount: Int
): WrapUpArchetype {
    val top = topGenres.firstOrNull()
    val genre = top?.name?.trim()?.takeIf { it.isNotEmpty() }
    val key = genre?.lowercase(Locale.ROOT).orEmpty()
    val personas = listOf(
        listOf("action", "adventure") to WrapUpArchetype(
            title = "Shonen Trailblazer",
            blurb = "Big fights, bigger watchlists - you go where the momentum is."
        ),
        listOf("romance") to WrapUpArchetype(
            title = "Heartstring Curator",
            blurb = "You know the exact episode where it all falls into place."
        ),
        listOf("comedy") to WrapUpArchetype(
            title = "Comedy Connoisseur",
            blurb = "If a show can make you laugh once, it earns the whole season."
        ),
        listOf("drama") to WrapUpArchetype(
            title = "Drama Devotee",
            blurb = "Quiet scenes and long endings are where you feel right at home."
        ),
        listOf("fantasy", "sci-fi", "supernatural") to WrapUpArchetype(
            title = "World Builder",
            blurb = "Give you a rulebook worth breaking and you are in for the lore."
        ),
        listOf("slice of life") to WrapUpArchetype(
            title = "Comfort Watcher",
            blurb = "Low stakes, warm lighting, and a cast that feels like friends."
        ),
        listOf("mystery", "suspense", "psychological") to WrapUpArchetype(
            title = "Mystery Unmasker",
            blurb = "You are one episode ahead of everyone else in the watch party."
        ),
        listOf("horror") to WrapUpArchetype(
            title = "Midnight Thrill Seeker",
            blurb = "Lights off, headphones on - the scarier the better."
        ),
        listOf("sports") to WrapUpArchetype(
            title = "Underdog Believer",
            blurb = "You never count a team out until the final whistle."
        ),
        listOf("music") to WrapUpArchetype(
            title = "Stage Dreamer",
            blurb = "You can hum the opening before the first frame even lands."
        ),
        listOf("mecha") to WrapUpArchetype(
            title = "Mecha Mechanic",
            blurb = "Big machines, bigger ideals, and a soft spot for a good launch sequence."
        )
    )
    val matched = personas.firstOrNull { (keywords, _) -> keywords.any { it == key } }?.second
    val resolved = matched ?: when {
        completionRate != null && completionRate >= 0.8f -> WrapUpArchetype(
            title = "Completionist",
            blurb = "You finish what you start - the backlog does not stand a chance."
        )
        topGenres.size >= 4 -> WrapUpArchetype(
            title = "Eclectic Explorer",
            blurb = "No single lane holds you for long, and the range shows."
        )
        mangaCount > animeCount && mangaCount > 0 -> WrapUpArchetype(
            title = "Manga Marauder",
            blurb = "Panels and page turns are your favourite way to stay in the story."
        )
        animeCount > 0 -> WrapUpArchetype(
            title = "Seasonal Explorer",
            blurb = "You follow the pulse of each season and always find a gem."
        )
        else -> WrapUpArchetype(
            title = "Newcomer",
            blurb = "Every list starts somewhere - your next favourite is one tap away."
        )
    }
    return if (genre != null && resolved.genre == null) resolved.copy(genre = genre) else resolved
}

/** New formats folded from the list, highest count first. */
internal fun buildFormatBreakdown(titles: List<WrapUpTitle>): List<WrapUpNamedCount> =
    titles
        .mapNotNull { title ->
            title.format?.takeIf { it.isNotBlank() }
                ?.let { formatLabelOf(it, isManga = title.isManga) }
        }
        .groupingBy { it }
        .eachCount()
        .map { (name, count) -> WrapUpNamedCount(name = name, count = count) }
        .sortedWith(
            compareByDescending<WrapUpNamedCount> { it.count }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        )

/**
 * The month with the most completions, newest month winning a tie.
 *
 * Future-dated completions are ignored for the same reason the recaps ignore
 * them: a date after today is not a month you have lived through yet.
 */
internal fun buildBestCompletionMonth(
    titles: List<WrapUpTitle>,
    today: java.time.LocalDate
): WrapUpNamedCount? {
    val current = YearMonth.from(today)
    val grouped = LinkedHashMap<YearMonth, Int>()
    titles.forEach { title ->
        if (!title.isDatedCompletion()) return@forEach
        val year = title.completedYear ?: return@forEach
        val month = title.completedMonth ?: return@forEach
        val ym = runCatching { YearMonth.of(year, month) }.getOrNull() ?: return@forEach
        if (ym.isAfter(current) || completionAfterToday(title, today)) return@forEach
        grouped[ym] = (grouped[ym] ?: 0) + 1
    }
    val best = grouped.entries.maxWithOrNull(
        compareBy<Map.Entry<YearMonth, Int>> { it.value }
            .thenBy { it.key }
    ) ?: return null
    return WrapUpNamedCount(
        name = "${fullMonthName(best.key.monthValue)} ${best.key.year}",
        count = best.value
    )
}

private fun WrapUpTitle.isDatedCompletion(): Boolean =
    isCompleted || completedYear != null

internal fun completionAfterToday(title: WrapUpTitle, today: java.time.LocalDate): Boolean {
    val year = title.completedYear ?: return false
    if (year > today.year) return true
    if (year < today.year) return false
    val month = title.completedMonth ?: return false
    if (month > today.monthValue) return true
    if (month < today.monthValue) return false
    val day = title.completedDay ?: return false
    return day > today.dayOfMonth
}

/** Convenience accessors the Wrap-Up cards read without rebuilding them. */
val ActivityWrapUp.archetype: WrapUpArchetype
    get() = buildArchetype(
        topGenres = lifetime.topGenres,
        completionRate = lifetime.completionRate,
        animeCount = lifetime.animeCount,
        mangaCount = lifetime.mangaCount
    )

val ActivityWrapUp.milestones: List<WrapUpMilestone>
    get() = buildMilestones(this)

val ActivityWrapUp.mediaBalance: WrapUpMediaBalance
    get() = buildMediaBalance(lifetime)

/** Anime-versus-manga balance straight from the lifetime totals. */
internal fun buildMediaBalance(lifetime: WrapUpLifetimeStats): WrapUpMediaBalance =
    WrapUpMediaBalance(
        animeCount = lifetime.animeCount,
        mangaCount = lifetime.mangaCount,
        episodesWatched = lifetime.episodesWatched,
        chaptersRead = lifetime.chaptersRead
    )

/**
 * The nearest achievements plus the next goal to chase.
 *
 * Up to three unlocked milestones are kept (the first three in reading order)
 * and the locked milestone with the highest progress is offered as the next
 * target. Every number is formatted here so the card never has to decide what
 * a milestone means.
 */
internal fun buildMilestones(wrapUp: ActivityWrapUp): List<WrapUpMilestone> {
    val all = milestoneSpecs(wrapUp).map { spec ->
        val unlocked = spec.value >= spec.threshold
        WrapUpMilestone(
            id = spec.id,
            title = spec.title,
            detail = if (unlocked) {
                spec.unlockedDetail
            } else {
                "${spec.value.coerceAtLeast(0L)} / ${spec.threshold} ${spec.unit}"
            },
            unlocked = unlocked,
            progress = if (spec.threshold > 0L) {
                (spec.value.toFloat() / spec.threshold.toFloat()).coerceIn(0f, 1f)
            } else {
                1f
            }
        )
    }
    val unlocked = all.filter { it.unlocked }.take(3)
    val next = all.filterNot { it.unlocked }.maxByOrNull { it.progress }
    return unlocked + listOfNotNull(next)
}

/** Total unlocked milestones, including those the card does not show. */
internal fun countUnlockedMilestones(wrapUp: ActivityWrapUp): Int =
    milestoneSpecs(wrapUp).count { it.value >= it.threshold }

val ActivityWrapUp.unlockedMilestoneCount: Int
    get() = countUnlockedMilestones(this)

private fun milestoneSpecs(wrapUp: ActivityWrapUp): List<MilestoneSpec> {
    val lifetime = wrapUp.lifetime
    val completed = wrapUp.library.completedCount + wrapUp.mangaLibrary.completedCount
    val hours = lifetime.minutesWatched.coerceAtLeast(0L) / 60L
    return listOf(
        MilestoneSpec("episodes-100", "100 episodes", "100 episodes watched", lifetime.episodesWatched.toLong(), 100L, "episodes"),
        MilestoneSpec("episodes-500", "500 episodes", "500 episodes watched", lifetime.episodesWatched.toLong(), 500L, "episodes"),
        MilestoneSpec("episodes-1000", "1000 episodes", "1000 episodes watched", lifetime.episodesWatched.toLong(), 1000L, "episodes"),
        MilestoneSpec("hours-24", "Full day", "24 hours watched", hours, 24L, "hours"),
        MilestoneSpec("hours-100", "100 hours", "100 hours watched", hours, 100L, "hours"),
        MilestoneSpec("hours-500", "500 hours", "500 hours watched", hours, 500L, "hours"),
        MilestoneSpec("completed-10", "Perfect ten", "10 titles completed", completed.toLong(), 10L, "titles"),
        MilestoneSpec("completed-50", "Fifty finishes", "50 titles completed", completed.toLong(), 50L, "titles"),
        MilestoneSpec("completed-100", "Century of titles", "100 titles completed", completed.toLong(), 100L, "titles"),
        MilestoneSpec("streak-7", "Week warrior", "7-day streak", lifetime.longestStreak.toLong(), 7L, "days"),
        MilestoneSpec("streak-30", "Month of momentum", "30-day streak", lifetime.longestStreak.toLong(), 30L, "days"),
        MilestoneSpec("streak-100", "Hundred-day grind", "100-day streak", lifetime.longestStreak.toLong(), 100L, "days"),
        MilestoneSpec("chapters-1000", "Chapter chaser", "1000 chapters read", lifetime.chaptersRead.coerceAtLeast(0L), 1000L, "chapters")
    )
}

private data class MilestoneSpec(
    val id: String,
    val title: String,
    val unlockedDetail: String,
    val value: Long,
    val threshold: Long,
    val unit: String
)

private fun fullMonthName(month: Int): String =
    java.time.Month.of(month).name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) }
