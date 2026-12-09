package com.anisequel.data.model

import com.anisequel.domain.usecase.EpisodeSegment
import com.anisequel.domain.usecase.parseEpisodeRanges
import com.squareup.moshi.JsonClass

/**
 * The theme-song hierarchy, as AnimeThemes models it and as the title page
 * now keeps it.
 *
 * ## Why this is a hierarchy and the old model was not
 *
 * The previous model was one flat card — label, type, title, artist, one
 * video URL, one audio URL — and the mapper manufactured it by keeping the
 * *first* playable video any version offered and discarding the rest. That
 * made three visible lies at once: a show whose OP1 changed at episode 13
 * showed only the first version's song under OP1's name; a creditless cut
 * and a broadcast cut were indistinguishable because whichever the service
 * listed first won; and insert songs did not exist, because the mapper kept
 * only OP and ED. A reader who wanted the *second* version of a theme — the
 * one they actually watched — had no way to say so.
 *
 * So the model is the service's shape, kept whole:
 *
 * - [AnimeTheme] — OP1, ED2, IN1: kind, sequence, slug and the song credit.
 * - [ThemeVersion] — one broadcast run of that theme, with its own episode
 *   range, spoiler/NSFW flags and notes. OP1 v1 (episodes 1–12) and v2
 *   (13–24) are one theme and two versions.
 * - [ThemeVideoSource] — one video file of a version: resolution, creditless
 *   and overlap state, size, and its audio track when it has one.
 * - [ThemeAudioSource] — the audio-only file attached to a video.
 *
 * Everything the screen draws beyond this is derived here ([label],
 * [preferredVideo], episode parsing) so the choosing logic lives in one
 * place the tests pin, not in a composable.
 *
 * ## Where this comes from
 *
 * Not AniList. AniList GraphQL has no theme-song fields at all — not on
 * Media, not behind a relation — so this is fetched from AnimeThemes by
 * AniList id (see AnimeThemesApi), matched by its external-resource mapping
 * rather than by name.
 *
 * The classes carry Moshi codegen adapters because the repository's disk
 * cache ([com.anisequel.data.repository.SnapshotStore], the store every
 * other snapshot in the app uses) serializes this hierarchy as JSON. Body
 * properties below are computed, never stored.
 */

/** What kind of theme this is. AnimeThemes answers `OP`, `ED` or `IN`. */
enum class ThemeKind(val apiType: String, val shortLabel: String, val kindLabel: String) {
    OPENING("OP", "OP", "Opening"),
    ENDING("ED", "ED", "Ending"),
    INSERT("IN", "IN", "Insert song");

    companion object {
        fun fromApiType(raw: String?): ThemeKind? = entries.firstOrNull {
            it.apiType.equals(raw?.trim(), ignoreCase = true)
        }
    }
}

/** One credited performer. [group] is the band they belong to, when listed. */
@JsonClass(generateAdapter = true)
data class ThemeArtistCredit(
    val name: String,
    val group: String? = null
)

/** The song itself: its title and who performs it. */
@JsonClass(generateAdapter = true)
data class ThemeSongCredit(
    val title: String? = null,
    val artists: List<ThemeArtistCredit> = emptyList()
) {
    /** Every distinct performer on one line: "Linked Horizon, Kohmi Hirose". */
    val artistLine: String?
        get() = artists.map { it.name }
            .distinct()
            .joinToString(", ")
            .takeIf { it.isNotBlank() }
}

/** The audio-only track belonging to one video file, when the service has one. */
@JsonClass(generateAdapter = true)
data class ThemeAudioSource(
    val id: Int? = null,
    val link: String? = null,
    val mimetype: String? = null,
    val sizeBytes: Long? = null
) {
    val isPlayable: Boolean get() = !link.isNullOrBlank()
}

/**
 * One video file of a version.
 *
 * The flags are AnimeThemes' own vocabulary and the preferred-source rule
 * below is built from them: [creditless]/[noCredits] (the clean sequence,
 * no text over it), [overlap] (the broadcast cut that bleeds into the
 * scene before or after), [bluray] and [subbed]. [resolution] is vertical
 * pixels as the service reports it (1080, 720…), null when it does not say.
 *
 * Two of them are derivations since the service's schema moved: it
 * removed its `creditless` and `bluray` fields, so the clean cut arrives
 * only as [noCredits] (`nc`) and [bluray] is read from the source enum
 * (`BD`) by the mapper. [creditless] stays in the model because the
 * preferred-source rule and its tests speak it; nothing wires a second
 * spelling into it today.
 */
@JsonClass(generateAdapter = true)
data class ThemeVideoSource(
    val id: Int? = null,
    val link: String? = null,
    val mimetype: String? = null,
    val resolution: Int? = null,
    val sizeBytes: Long? = null,
    val creditless: Boolean = false,
    val noCredits: Boolean = false,
    val overlap: Boolean = false,
    val bluray: Boolean = false,
    val subbed: Boolean = false,
    val lyrics: Boolean = false,
    val uncen: Boolean = false,
    val audio: ThemeAudioSource? = null
) {
    val isPlayable: Boolean get() = !link.isNullOrBlank()

    /** Creditless by either spelling the model has carried; the service answers only `nc` today. */
    val isCreditless: Boolean get() = creditless || noCredits

    /**
     * "1080p · Creditless · 24 MB" — the source row in the detail and the
     * picker. Null fields contribute nothing rather than printing "nullp".
     */
    val sourceLabel: String
        get() = buildList {
            resolution?.takeIf { it > 0 }?.let { add("${it}p") }
            if (isCreditless) add("Creditless")
            if (overlap) add("Overlap")
            if (bluray) add("Blu-ray")
            if (subbed) add("Subbed")
            sizeBytes?.takeIf { it > 0 }?.let { add(formatThemeFileSize(it)) }
        }.joinToString(" · ").ifBlank { "Video" }
}

/** "24 MB" / "1.4 GB" for a source row. Bytes that round away stay bytes. */
fun formatThemeFileSize(bytes: Long): String = when {
    // Under a kilobyte the integer division below printed "0 KB" - a size
    // of nothing for a file that demonstrably exists.
    bytes < 1_000 -> "$bytes B"
    bytes < 1_000_000 -> "${bytes / 1_000} KB"
    bytes < 1_000_000_000 -> "${bytes / 1_000_000} MB"
    else -> String.format(java.util.Locale.ROOT, "%.1f GB", bytes / 1_000_000_000f)
}

/**
 * One broadcast version of a theme: its episode run and its files.
 *
 * [episodes] is the service's raw text (`1-12`, `13-`); [parsedEpisodes] is
 * the parsed form every drawing reads, so coverage and labels agree.
 */
@JsonClass(generateAdapter = true)
data class ThemeVersion(
    val id: Int? = null,
    val version: Int? = null,
    val episodes: String? = null,
    val notes: String? = null,
    val spoiler: Boolean = false,
    val nsfw: Boolean = false,
    val videos: List<ThemeVideoSource> = emptyList()
) {
    val parsedEpisodes: List<EpisodeSegment> get() = parseEpisodeRanges(episodes)

    /** Files with an actual link, in the order the service listed them. */
    val playableVideos: List<ThemeVideoSource> get() = videos.filter { it.isPlayable }

    fun preferredVideo(): ThemeVideoSource? = preferredThemeVideo(playableVideos)

    /** "Version 2" — or just "Version" when the service gives no number. */
    val versionLabel: String
        get() = version?.let { "Version $it" } ?: "Version"
}

/**
 * The video a version should play when nobody chose.
 *
 * The order is the reader's, in the order they would rank the cuts:
 * creditless first (it is the sequence itself, without broadcast text),
 * then a normal non-overlapping cut over the overlapping one, then higher
 * resolution, then Blu-ray over a web source, then the larger file (the
 * better encode when the service measured both), and finally the service's
 * own id as a stable tie-break so the choice cannot flip between rebuilds
 * of the same answer. Unplayable entries never win.
 */
fun preferredThemeVideo(videos: List<ThemeVideoSource>): ThemeVideoSource? =
    videos.filter { it.isPlayable }.minWithOrNull(
        compareByDescending<ThemeVideoSource> { it.isCreditless }
            .thenByDescending { !it.overlap }
            .thenByDescending { it.resolution ?: -1 }
            .thenByDescending { it.bluray }
            .thenByDescending { it.sizeBytes ?: -1L }
            .thenBy { it.id ?: Int.MAX_VALUE }
    )

/**
 * One theme of one anime: OP1 with every version it ever ran.
 *
 * [slug] is the service's own name for the theme (OP1, ED2, IN1-V2's parent
 * slug) and is preferred for [label] because sequence is nullable in the
 * service even when the slug carries the number. [sourceSlug] is the
 * *anime's* slug on AnimeThemes, kept so the attribution can link to the
 * exact catalogue page the data came from.
 */
@JsonClass(generateAdapter = true)
data class AnimeTheme(
    val id: Int? = null,
    val type: ThemeKind,
    val sequence: Int? = null,
    val slug: String? = null,
    val song: ThemeSongCredit = ThemeSongCredit(),
    val versions: List<ThemeVersion> = emptyList(),
    val sourceSlug: String? = null
) {
    /** OP1, ED2, IN1 — the badge on the card, and the theme's short name. */
    val label: String
        // ROOT: the slug is an identifier being shouted, not prose, and a
        // Turkish fold turns its I into a dotted capital no other label uses.
        get() = slug?.takeIf { it.isNotBlank() }?.uppercase(java.util.Locale.ROOT)
            ?: sequence?.let { type.shortLabel + it }
            ?: type.shortLabel

    val isOpening: Boolean get() = type == ThemeKind.OPENING
    val isEnding: Boolean get() = type == ThemeKind.ENDING
    val isInsert: Boolean get() = type == ThemeKind.INSERT

    /**
     * "Opening 1", "Insert song 2": what the badge means, in words.
     *
     * The sequence is read off [label] because that is where AnimeThemes
     * puts it reliably; inventing one from list position would number an
     * ending 1 as "Ending 3" when it follows two openings.
     */
    val kindLabel: String
        get() {
            val kind = type.kindLabel
            val sequence = label.filter { it.isDigit() }
            return if (sequence.isEmpty()) kind else "$kind $sequence"
        }

    /** The song title, when AnimeThemes has it. */
    val title: String? get() = song.title?.takeIf { it.isNotBlank() }

    /** Every credited performer on one line, duplicates removed. */
    val artistLine: String? get() = song.artistLine

    /** True when any playable source exists, in any version. */
    val isPlayable: Boolean get() = versions.any { it.playableVideos.isNotEmpty() }

    /** True when any version is marked a spoiler. A row-level caution, not a per-version one. */
    val hasSpoiler: Boolean get() = versions.any { it.spoiler }

    /** Every version's episode text, distinct, in broadcast order — one card line. */
    val episodesSummary: String?
        get() = versions.mapNotNull { it.episodes?.takeIf { text -> text.isNotBlank() } }
            .distinct()
            .joinToString(", ")
            .takeIf { it.isNotBlank() }

    /**
     * The version to open on: the first broadcast version that can actually
     * play, else the first version, else null. A theme with no versions has
     * nothing to choose between and the detail says so instead of inventing
     * a version 1.
     */
    val preferredVersion: ThemeVersion?
        get() = versions.firstOrNull { it.playableVideos.isNotEmpty() } ?: versions.firstOrNull()

    /** The default playback source: preferred version, its preferred video. */
    val preferredVideo: ThemeVideoSource? get() = preferredVersion?.preferredVideo()

    /**
     * The anime's page on AnimeThemes, for attribution. Null when the
     * service gave no slug — the site root is still the honest link then,
     * which [ANIMETHEMES_SITE_URL] covers.
     */
    val sourceUrl: String
        get() = sourceSlug?.takeIf { it.isNotBlank() }
            ?.let { "https://animethemes.moe/anime/$it" }
            ?: ANIMETHEMES_SITE_URL
}

/** The AnimeThemes site root — the attribution target when a title has no slug. */
const val ANIMETHEMES_SITE_URL = "https://animethemes.moe/"

/**
 * What a player opens with: one version, one chosen source, and the facts
 * the dialog already knows how to show.
 *
 * This is the seam between the hierarchy and the existing player, which
 * was built for one video URL and one audio URL and is deliberately not a
 * general playback engine (see ThemeSongPlayerDialog). The detail sheet
 * builds it from the reader's version/source picks; the section's quick
 * play builds it from [AnimeTheme.preferredVersion] and
 * [ThemeVersion.preferredVideo]. The dialog never learns about versions.
 *
 * [audioUrl] is the chosen video's own audio track. There is no separate
 * audio choice: AnimeThemes attaches audio to a video file, so offering an
 * audio toggle for a video that has none would be a control that cannot
 * work, and the dialog already hides its switch in exactly that case.
 */
data class ThemePlaybackSelection(
    val themeLabel: String,
    val kindLabel: String,
    val title: String?,
    val artistLine: String?,
    val episodesLabel: String?,
    val spoiler: Boolean,
    val artworkUrl: String?,
    val videoUrl: String?,
    val audioUrl: String?,
    val audioOnly: Boolean = false
) {
    val isPlayable: Boolean get() = !videoUrl.isNullOrBlank() || !audioUrl.isNullOrBlank()
}

/**
 * The selection for [version]'s [video] (or its preferred video when null).
 * Audio-only when [audioOnly] and the video carries a track — the reader's
 * explicit switch in the detail, never a default.
 */
fun AnimeTheme.playbackSelection(
    version: ThemeVersion,
    video: ThemeVideoSource? = null,
    artworkUrl: String? = null,
    audioOnly: Boolean = false
): ThemePlaybackSelection {
    val chosen = video ?: version.preferredVideo()
    return ThemePlaybackSelection(
        themeLabel = label,
        kindLabel = kindLabel,
        title = title,
        artistLine = artistLine,
        episodesLabel = version.episodes?.takeIf { it.isNotBlank() } ?: episodesSummary,
        spoiler = version.spoiler,
        artworkUrl = artworkUrl,
        videoUrl = chosen?.link?.takeIf { it.isNotBlank() },
        audioUrl = chosen?.audio?.link?.takeIf { it.isNotBlank() },
        audioOnly = audioOnly && chosen?.audio?.isPlayable == true
    )
}

/**
 * The header second line: "2 openings · 1 ending · 3 inserts".
 *
 * Insert counts are themes, not versions — a theme with two broadcast runs
 * is still one insert song in the show.
 */
fun List<AnimeTheme>.themeSongsSummary(): String {
    val openings = count { it.isOpening }
    val endings = count { it.isEnding }
    val inserts = count { it.isInsert }
    val parts = buildList {
        if (openings > 0) add(if (openings == 1) "1 opening" else "$openings openings")
        if (endings > 0) add(if (endings == 1) "1 ending" else "$endings endings")
        if (inserts > 0) add(if (inserts == 1) "1 insert" else "$inserts inserts")
    }
    return parts.joinToString(" · ")
}

/**
 * The themes in one filter, in card order.
 *
 * Sorting lives here rather than in the mapper or the composable because
 * the rail and the browsing screen must read in the same order: openings,
 * endings, inserts; sequence within a kind (OP10 after OP2, so the sort
 * reads the number out of the label); label last as the stable tie-break.
 */
fun List<AnimeTheme>.sortedForDisplay(): List<AnimeTheme> =
    sortedWith(
        compareBy(
            { it.type.ordinal },
            { it.label.filter(Char::isDigit).toIntOrNull() ?: Int.MAX_VALUE },
            { it.label }
        )
    )

/**
 * Which filter a saved choice resolves to against the list that exists.
 *
 * The choice is a preference, not a promise: a refresh can take every
 * ending away under a reader who had Endings up. Returning the first kind
 * that has themes keeps the tab alive instead of drawing an empty rail
 * with the answer one chip away. Null (All) always resolves to itself.
 */
fun resolveThemeKindFilter(selected: ThemeKind?, themes: List<AnimeTheme>): ThemeKind? {
    if (selected == null) return null
    if (themes.any { it.type == selected }) return selected
    return ThemeKind.entries.firstOrNull { kind -> themes.any { it.type == kind } }
}

/** The themes of one kind, or every theme for `ALL` (null selected). */
fun List<AnimeTheme>.ofKind(kind: ThemeKind?): List<AnimeTheme> =
    if (kind == null) this else filter { it.type == kind }
