/*
 * Adapted from Dantotsu (https://github.com/itsmechinmoy/Dantotsu) by
 * itsmechinmoy (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-23: added the statistic row shapes selected by
 * `getUserStatistics()` in `connections/anilist/AnilistQueries.kt` (statuses,
 * scores, lengths, start years, countries, voice actors, staff and studios) and
 * the per-row `minutesWatched`/`chaptersRead` fields for the Count/Time/Mean
 * Score view. AniSequel's existing models and nullability conventions were kept,
 * and Dantotsu's `mediaIds`/`characterIds` were deliberately omitted.
 *
 * Changes on 2026-12-23 (Stats redesign): `UserPersonNode` gained an optional
 * `image` so the People cards can show voice-actor and staff portraits; this is
 * an additive field on AniSequel's existing model, with no upstream code copied.
 */

package com.anisequel.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class GraphQLRequest(
    val query: String,
    val variables: Map<String, Any?> = emptyMap()
)

@JsonClass(generateAdapter = true)
data class GraphQLResponse<T>(
    val data: T?,
    val errors: List<GraphQLError>? = null
)

@JsonClass(generateAdapter = true)
data class GraphQLError(
    val message: String,
    val status: Int? = null,
    /**
     * Per-field validation messages AniList attaches to a rejected mutation:
     * `{"score": ["The score may not be greater than 100."]}`.
     *
     * The `message` of such an error is just the literal word "validation", so
     * without reading this map the reader is told nothing they can act on.
     */
    val validation: Map<String, List<String>>? = null
)

/**
 * The shape AniList uses for an **error** response body.
 *
 * AniList answers a GraphQL error with a non-2xx status *and* the same
 * `{"errors": [...]}` envelope it uses on success, so the body is the only place
 * the reason is written down. Retrofit never hands that body to a suspend
 * function whose return type is not `Response<T>`, though - it throws
 * `HttpException` first - so the repository has to parse this itself to find out
 * what AniList actually objected to.
 */
@JsonClass(generateAdapter = true)
data class AniListErrorEnvelope(
    val errors: List<GraphQLError>? = null
)

/**
 * The response to the reachability probe.
 *
 * `__typename` is a GraphQL meta-field every server answers, so the probe costs
 * no resolver work on AniList's side - it is the cheapest question that still
 * proves a real answer came back rather than a cached page or a proxy's login
 * screen. The value is read only to force Moshi to parse it; a null body with
 * no errors is treated as a malformed answer by the repository.
 */
@JsonClass(generateAdapter = true)
data class ApiStatusData(
    @Json(name = "__typename") val typeName: String?
)

@JsonClass(generateAdapter = true)
data class ViewerData(
    @Json(name = "Viewer") val viewer: ViewerProfile?
)

@JsonClass(generateAdapter = true)
data class UserByNameData(
    @Json(name = "User") val user: ViewerProfile?
)

@JsonClass(generateAdapter = true)
data class ViewerProfile(
    val id: Int,
    val name: String,
    val avatar: UserAvatar? = null,
    val bannerImage: String? = null,
    /**
     * AniList's `UserPrivacy`: `PUBLIC`, `SEMI_PUBLIC` or `PRIVATE`.
     *
     * The list and statistics are withheld on a private account - and, since
     * 2026-11-23, so is the data of an account the viewer blocked, which is why
     * [isBlocked] is read alongside it. A withheld profile is not an empty one,
     * and the dashboard must not paint its absence as "0 watched".
     */
    val privacy: String? = null,
    /** Whether the viewer (or the account) is blocking this profile. */
    val isBlocked: Boolean? = null,
    /**
     * Whether the viewer follows this profile.
     *
     * `GET_USER_BY_NAME` selects it so `FOLLOWER_REQUESTS` can be judged before
     * paying for a withheld list. Absent on payloads that do not ask for it;
     * treated as "not following", which withholds a follower-only profile.
     */
    val isFollowing: Boolean? = null,
    /** The scoring scale this account uses for its lists. */
    val mediaListOptions: MediaListOptions? = null,
    /** Server-side account preferences; filled by the account settings query. */
    val options: ViewerOptions? = null,
    val statistics: UserStatistics? = null
) {
    /** True when AniList will not answer this profile's list for the viewer. */
    val isPrivateProfile: Boolean
        get() = isWithheldProfile(
            privacy = privacy,
            isBlocked = isBlocked,
            isFollowing = isFollowing
        )
}

/**
 * Whether a profile's list and statistics are withheld from this viewer.
 *
 * A block behaves exactly like the "Private" setting after the 2026-11-23
 * privacy overhaul, so both are the same answer to the one question every reader
 * of this flag is really asking: can this screen show the person's list?
 *
 * AniList's 2026-12-23 schema added `UserPrivacy.FOLLOWER_REQUESTS`, which
 * exposes the list only to followers the owner has approved. That is withheld
 * unless the server says the viewer follows the account; a signed-out or
 * not-yet-following viewer sees nothing.
 */
internal fun isWithheldProfile(
    privacy: String?,
    isBlocked: Boolean?,
    isFollowing: Boolean? = null
): Boolean =
    isBlocked == true ||
        privacy.equals(PRIVATE_PRIVACY, ignoreCase = true) ||
        (privacy.equals(FOLLOWER_REQUESTS_PRIVACY, ignoreCase = true) && isFollowing != true)

/** AniList's `UserPrivacy.PRIVATE`, as the enum spells it. */
private const val PRIVATE_PRIVACY = "PRIVATE"

/** AniList's `UserPrivacy.FOLLOWER_REQUESTS`, as the enum spells it. */
private const val FOLLOWER_REQUESTS_PRIVACY = "FOLLOWER_REQUESTS"

@JsonClass(generateAdapter = true)
data class UserAvatar(
    val medium: String? = null,
    val large: String? = null
)

/**
 * AniList's `UserStatisticTypes`: the per-medium breakdown of a user's list.
 *
 * The type is named `UserStatisticTypes` upstream and is reached as
 * `User.statistics`. It is modelled here under a shorter local name that already
 * existed, because `ViewerProfile.statistics` has pointed at it since the
 * dashboard first read a list count and renaming it would be churn for no
 * behaviour change.
 *
 * [manga] was added with the profile screen, which is the first thing to render
 * a manga list. `anime` and `manga` are the *same* upstream type
 * (`UserStatistics`), so the local `AnimeStats`/`MangaStats` split is only about
 * which fields each side carries: `episodesWatched` and `minutesWatched` are
 * anime-only in practice and `chaptersRead`/`volumesRead` manga-only, and AniList
 * reports zeros rather than nulls for the ones that do not apply.
 *
 * `meanScore` is read from here rather than from `stats.animeListScores` - two
 * sources for one number is how the Stats tab and the header card end up quoting
 * different values.
 *
 * The distributions used to be absent from this type, on the documented belief
 * that AniList answered them with `[]`. That is not true any more (re-checked
 * against the live API on 2026-10-22), and it has to be false in practice: the
 * four `stats.favoured*` fields the app used instead now answer HTTP 500 for the
 * whole document. See [com.anisequel.data.network.GraphQLQueries.GET_USER_OVERVIEW].
 * So `formats`, `releaseYears`, `genres` and `tags` live here now, and the profile
 * screen's charts are built from them.
 */
@JsonClass(generateAdapter = true)
data class UserStatistics(
    val anime: AnimeStats? = null,
    val manga: MangaStats? = null
)

/**
 * The statistics selections below follow Dantotsu's `getUserStatistics` query
 * (`statistics { anime { ... } manga { ... } }` in
 * `ani/dantotsu/connections/anilist/AnilistQueries.kt`) for the distributions it
 * exposes beyond formats/years/genres/tags: statuses, scores, lengths, start years,
 * countries, voice actors, staff and studios. The fields `minutesWatched` and
 * `chaptersRead` on every row back the Count / Hours-or-Chapters / Mean Score view
 * switcher, which Dantotsu's Stats screen applies to each chart.
 *
 * Dantotsu sorts these connections with `sort: ID`; the chart builder here sorts
 * each distribution itself (chronologically for years/scores/lengths, by value for
 * ranked lists), so the API ordering is deliberately not requested.
 *
 * See THIRD_PARTY_NOTICES.md for the attribution and change record.
 */
@JsonClass(generateAdapter = true)
data class AnimeStats(
    val count: Int? = null,
    val episodesWatched: Int? = null,
    val minutesWatched: Long? = null,
    /** AniList reports `Float`; Moshi reads a JSON number into a `Double`. */
    val meanScore: Double? = null,
    /**
     * Per-format tallies, replacing `stats.favouredFormats`.
     *
     * [UserFormatStatistic.count] is the entry count the old `amount` was, and it
     * is what the chart draws.
     */
    val formats: List<UserFormatStatistic>? = null,
    /** Per-release-year tallies, replacing `stats.favouredYears`. */
    val releaseYears: List<UserReleaseYearStatistic>? = null,
    /** Per-genre tallies, replacing `stats.favouredGenres`. */
    val genres: List<UserGenreStatistic>? = null,
    /** Per-tag tallies, replacing `stats.favouredTags`. */
    val tags: List<UserTagStatistic>? = null,
    val statuses: List<UserStatusStatistic>? = null,
    val scores: List<UserScoreStatistic>? = null,
    val lengths: List<UserLengthStatistic>? = null,
    val startYears: List<UserStartYearStatistic>? = null,
    val countries: List<UserCountryStatistic>? = null,
    val voiceActors: List<UserVoiceActorStatistic>? = null,
    val staff: List<UserStaffStatistic>? = null,
    val studios: List<UserStudioStatistic>? = null
)

/**
 * One row of `UserStatistics.formats`.
 *
 * `count` rather than `amount` is the API's own name here, unlike the deprecated
 * block's spelling; the mapping to the chart's `amount` happens once, in
 * `UserOverviewViewModel`.
 */
@JsonClass(generateAdapter = true)
data class UserFormatStatistic(
    /** `TV`, `MOVIE`, `OVA`, `ONA`, `SPECIAL`, `TV_SHORT`, `MUSIC` or null. */
    val format: String? = null,
    val count: Int? = null,
    val meanScore: Double? = null,
    val minutesWatched: Long? = null,
    val chaptersRead: Long? = null
)

@JsonClass(generateAdapter = true)
data class UserReleaseYearStatistic(
    val releaseYear: Int? = null,
    val count: Int? = null,
    val meanScore: Double? = null,
    val minutesWatched: Long? = null,
    val chaptersRead: Long? = null
)

@JsonClass(generateAdapter = true)
data class UserGenreStatistic(
    val genre: String? = null,
    val count: Int? = null,
    val meanScore: Double? = null,
    val minutesWatched: Long? = null,
    val chaptersRead: Long? = null
)

@JsonClass(generateAdapter = true)
data class UserTagStatistic(
    val tag: MediaTag? = null,
    val count: Int? = null,
    val meanScore: Double? = null,
    val minutesWatched: Long? = null,
    val chaptersRead: Long? = null
)

@JsonClass(generateAdapter = true)
data class UserStatusStatistic(
    val status: String? = null,
    val count: Int? = null,
    val meanScore: Double? = null,
    val minutesWatched: Long? = null,
    val chaptersRead: Long? = null
)

@JsonClass(generateAdapter = true)
data class UserScoreStatistic(
    val score: Int? = null,
    val count: Int? = null,
    val meanScore: Double? = null,
    val minutesWatched: Long? = null,
    val chaptersRead: Long? = null
)

@JsonClass(generateAdapter = true)
data class UserLengthStatistic(
    val length: String? = null,
    val count: Int? = null,
    val meanScore: Double? = null,
    val minutesWatched: Long? = null,
    val chaptersRead: Long? = null
)

@JsonClass(generateAdapter = true)
data class UserStartYearStatistic(
    val startYear: Int? = null,
    val count: Int? = null,
    val meanScore: Double? = null,
    val minutesWatched: Long? = null,
    val chaptersRead: Long? = null
)

@JsonClass(generateAdapter = true)
data class UserCountryStatistic(
    val country: String? = null,
    val count: Int? = null,
    val meanScore: Double? = null,
    val minutesWatched: Long? = null,
    val chaptersRead: Long? = null
)

/** A staff/voice-actor node inside a statistics row: id plus the shared name shape. */
@JsonClass(generateAdapter = true)
data class UserPersonNode(
    val id: Int? = null,
    val name: PersonName? = null,
    /** Portrait selected for the People section's avatar rows. */
    val image: MediaImage? = null
)

@JsonClass(generateAdapter = true)
data class UserVoiceActorStatistic(
    val voiceActor: UserPersonNode? = null,
    val count: Int? = null,
    val meanScore: Double? = null,
    val minutesWatched: Long? = null,
    val chaptersRead: Long? = null
)

@JsonClass(generateAdapter = true)
data class UserStaffStatistic(
    val staff: UserPersonNode? = null,
    val count: Int? = null,
    val meanScore: Double? = null,
    val minutesWatched: Long? = null,
    val chaptersRead: Long? = null
)

@JsonClass(generateAdapter = true)
data class UserStudioStatistic(
    val studio: StudioNode? = null,
    val count: Int? = null,
    val meanScore: Double? = null,
    val minutesWatched: Long? = null,
    val chaptersRead: Long? = null
)

@JsonClass(generateAdapter = true)
data class MangaStats(
    val count: Int? = null,
    val chaptersRead: Long? = null,
    val volumesRead: Long? = null,
    val meanScore: Double? = null,
    val formats: List<UserFormatStatistic>? = null,
    val releaseYears: List<UserReleaseYearStatistic>? = null,
    val genres: List<UserGenreStatistic>? = null,
    val tags: List<UserTagStatistic>? = null,
    val statuses: List<UserStatusStatistic>? = null,
    val scores: List<UserScoreStatistic>? = null,
    val lengths: List<UserLengthStatistic>? = null,
    val startYears: List<UserStartYearStatistic>? = null,
    val countries: List<UserCountryStatistic>? = null,
    val voiceActors: List<UserVoiceActorStatistic>? = null,
    val staff: List<UserStaffStatistic>? = null,
    val studios: List<UserStudioStatistic>? = null
)

@JsonClass(generateAdapter = true)
data class MediaListCollectionData(
    @Json(name = "MediaListCollection") val collection: MediaListCollection?
)

/** Payload of the on-demand detail query for a single media. */
@JsonClass(generateAdapter = true)
data class MediaDetailData(
    @Json(name = "Media") val media: MediaNode? = null
)

/**
 * Payload of the batched relation-graph query: one media page whose nodes each
 * carry their own `relations` connection.
 *
 * Separate from [MediaCoversData] because the watch order needs the relations,
 * season facts and list entries alongside the title, even though both wrap a
 * single `Page.media` connection. A connection rather than aliased roots also
 * keeps one deleted id from costing the whole batch a 404.
 */
@JsonClass(generateAdapter = true)
data class MediaRelationGraphPage(
    val media: List<MediaNode>? = null
)

@JsonClass(generateAdapter = true)
data class MediaRelationGraphData(
    @Json(name = "Page") val page: MediaRelationGraphPage? = null
)

/**
 * Payload of the paged recommendation query.
 *
 * A separate name from [MediaDetailData] even though the JSON shape is the same
 * root: one is "the whole title page", the other is "the next twelve edges of
 * one connection", and a caller that swapped them would compile and then fetch
 * an entire detail response to append a row.
 */
@JsonClass(generateAdapter = true)
data class MediaRecommendationsData(
    @Json(name = "Media") val media: MediaNode? = null
)

/**
 * Payload of the studio query: one studio, with one page of its work.
 *
 * `Studio` and not `Page`, because AniList's `Page.media` has no `studioId`
 * argument at all - the studio's own `media` connection is the only documented way
 * to ask "everything this studio made". See [GraphQLQueries.getStudioQuery].
 */
@JsonClass(generateAdapter = true)
data class StudioData(
    @Json(name = "Studio") val studio: StudioNode? = null
)

@JsonClass(generateAdapter = true)
data class MediaListCollection(
    val lists: List<MediaListGroup>? = null,
    val hasNextChunk: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class MediaListGroup(
    val name: String? = null,
    val status: String? = null,
    val entries: List<MediaListEntryItem>? = null
)

@JsonClass(generateAdapter = true)
data class MediaListEntryItem(
    val id: Int? = null,
    val status: String? = null,
    val score: Double? = null,
    val progress: Int? = null,
    /**
     * When *the viewer* marked this entry finished, not when it aired.
     *
     * The list query asks for it; `id` and `score` are still modelled but no
     * longer requested, because fixtures and older cached responses carry them
     * and Moshi leaves an unasked-for field null rather than failing.
     */
    val completedAt: FuzzyDate? = null,
    /**
     * When the viewer last touched this entry, as a Unix timestamp in seconds.
     *
     * This is the only real recency signal an AniList list entry carries: the
     * collection arrives grouped by list *status*, with no date on the entry and
     * no sort argument on the query, which is why "List order" cannot honestly be
     * called "Recent". `updatedAt` is what AniList itself orders by, and it is
     * what the Library's "Recently updated" sort reads - "you last updated this
     * title on ...".
     */
    val updatedAt: Int? = null,
    val media: MediaNode
)

@JsonClass(generateAdapter = true)
data class MediaNode(
    val id: Int,
    val title: MediaTitle? = null,
    val format: String? = null,
    /**
     * `ANIME` or `MANGA`.
     *
     * The activity feed asks for it to label an item "Watched" or "Read" - the
     * same status means different things for the two media types and the feed
     * cannot tell them apart without it. The media list query asks for it so the
     * Library page can filter by the media's own type instead of guessing from
     * the list an entry arrived in.
     *
     * The profile's favourites ask for it too, and there it is load-bearing rather
     * than cosmetic: the detail sheet fetches and merges by media namespace, so a
     * typeless favourite fired an untyped `Media(id:)` - ambiguous across
     * `anime/` and `manga/` - and `detailFor` then refused to merge the answer, so
     * the pinned titles opened with no synopsis at all. See `detailFor` and
     * `FAVOURITE_MEDIA_FIELDS`.
     */
    val type: String? = null,
    /**
     * `JP`, `KR`, `CN` or `US`.
     *
     * Requested only by the list query, for the profile screen's country
     * distribution. AniList reports this nowhere in its aggregate statistics, so
     * the entry is the only place it can come from.
     */
    val countryOfOrigin: String? = null,
    val status: String? = null,
    val episodes: Int? = null,
    val chapters: Int? = null,
    val volumes: Int? = null,
    /**
     * AniList's airing season: `WINTER`, `SPRING`, `SUMMER` or `FALL`.
     *
     * A **string**, not a number. This was declared `Int?` on the assumption
     * that it was the "season number within the franchise", which is not a
     * field AniList exposes at all. The list query asks for `season`, the
     * server answers `"WINTER"`, and Moshi - correctly - refuses to read an
     * enum string as an int:
     *
     *     Expected an int but was WINTER at path
     *     $.data.MediaListCollection.lists[0].entries[1].media.relations.edges[2].node.season
     *
     * That threw out of the *only* call that fetches the user's list, so the
     * app could not render anything for anyone whose list contained such an
     * entry. The type has to match what the server actually sends.
     */
    val season: String? = null,
    /** The year of [season]. AniList reports these separately, not combined. */
    val seasonYear: Int? = null,
    val averageScore: Int? = null,
    val popularity: Int? = null,
    val description: String? = null,
    val genres: List<String>? = null,
    val siteUrl: String? = null,
    val bannerImage: String? = null,
    val startDate: FuzzyDate? = null,
    /**
     * When the title finished airing/publishing, when AniList knows.
     *
     * Detail query only, and fuzzy like [startDate]: a finished show usually has a
     * full date, an upcoming one has nothing. The Info page paired its "Started"
     * fact with nothing at all, so a completed series could not say when it ended
     * without the reader opening AniList's own page.
     */
    val endDate: FuzzyDate? = null,
    val coverImage: MediaCoverImage? = null,
    val studios: StudioConnection? = null,
    val relations: MediaRelations? = null,
    val mediaListEntry: SimpleMediaListEntry? = null,
    val nextAiringEpisode: NextAiringEpisode? = null,
    /**
     * The episode that aired most recently, from the 2026-12-23 schema.
     *
     * Detail query only. `nextAiringEpisode` says nothing after the final
     * episode has aired; this gives the last aired slot the same pair of fields
     * without parsing the schedule connection. Declared beside the next-airing
     * field so the two stay one shape.
     */
    val previousAiringEpisode: NextAiringEpisode? = null,
    /**
     * The episodes that have not aired yet, from AniList's own schedule.
     *
     * Only the detail query asks for this. [nextAiringEpisode] is documented as
     * *the next* one, and it is null for a show whose length AniList has not
     * announced even while its weekly slot is known - the "airing, no episode
     * count" case the Info page used to render as nothing at all. The docs promise
     * that *future* airing data is present and accurate ("we only aim to guarantee
     * that FUTURE airing data is present"), which is exactly this call's filter:
     * `notYetAired: true`.
     */
    val airingSchedule: AiringScheduleConnection? = null,
    val source: String? = null,
    val duration: Int? = null,
    val trailer: MediaTrailer? = null,
    /**
     * Streaming, social and reference links, as AniList files them.
     *
     * Detail query only. The card that draws them filters to `STREAMING`; the
     * rest are kept in the model rather than dropped at parse time so a future
     * social row does not need a second query.
     */
    val externalLinks: List<MediaExternalLink>? = null,
    val synonyms: List<String>? = null,
    val meanScore: Int? = null,
    val rankings: List<MediaRanking>? = null,
    val tags: List<MediaTag>? = null,
    /**
     * The cast, each edge carrying the Japanese voice actor for that character.
     *
     * Only the detail query asks for it. It is deliberately not on the list
     * query: a cast is up to twelve more people with two portraits each, and the
     * list query runs for every entry on the dashboard.
     */
    val characters: MediaCharacterConnection? = null,
    /** The crew, headlined by the director and the original creator. Detail query only. */
    val staff: MediaStaffConnection? = null,
    /**
     * How many AniList users have this title in their favourites.
     *
     * Detail query only: it is one number on the Nova title page's stats strip and
     * nothing on the list query reads it. Declared at the end of the constructor
     * rather than beside [popularity] so it cannot shift the positional arguments
     * of a fixture built before this field existed. AniList computes it
     * server-side; there is no local list to count.
     */
    val favourites: Int? = null,
    /** Aggregate public statistics returned by AniList for this title. */
    val stats: MediaStats? = null,
    /**
     * AniList's adult flag. The recommendation candidate and dedicated
     * recommendation-library queries ask for it so the engine can enforce its
     * unconditional exclusion even when a response is replayed from the disk
     * cache. Absent means false, which is also what an older cached response
     * written before this field existed means.
     */
    val isAdult: Boolean = false,
    /**
     * AniList's own user-submitted recommendations for this title.
     *
     * Detail query only. The Nova page's recommendation row is built from this
     * connection, not from the local engine's taste profile: it is the
     * Recommendation connection AniList shows under a title, so the row is about
     * the title in front of the reader and works for manga as well as anime. The
     * edge carries a [MediaNode], the same shape [MediaRelations] already uses; it
     * is only ever parsed from the detail query, which selects the few fields the
     * row draws.
     */
    val recommendations: MediaRecommendationConnection? = null,
    /**
     * Whether the **signed-in viewer** has this title in their favourites.
     *
     * Deliberately nullable, and deliberately not defaulted to `false`: a media
     * node built from the list query, a relation edge or a cached summary was
     * never asked for this field, and "nobody asked" is not "not a favourite".
     * The title page draws its heart only when this is non-null, so an unknown
     * state cannot be shown as an empty one and the toggle cannot invert the
     * wrong value.
     *
     * Viewer-scoped, unlike [favourites] (how many accounts have it). It is
     * requested by the detail query only - see `MEDIA_DETAIL_FIELDS` - because it
     * is the one field on this node whose answer is per-account.
     */
    val isFavourite: Boolean? = null,
    /**
     * AniList's refusal flag for this title's favourite action (adult content on a
     * restricted session, for example).
     *
     * Null or false means the toggle may be offered. When it is true the heart is
     * drawn disabled rather than sent and rejected: the failure would look like a
     * network problem and change nothing.
     */
    val isFavouriteBlocked: Boolean? = null
) {
    /**
     * Overlay of the lazily-fetched detail onto this node.
     *
     * The list query deliberately leaves `description` and `bannerImage` unset,
     * so those arrive later in a much smaller response. It now asks for
     * `studios` as well, because the tier board's studio filter reads a credit
     * from every entry; the detail answer is still the richer one and wins when
     * it has an edge list. Null fields in [detail] must not erase what the list
     * query already found - that is what this merge is for.
     */
    fun withDetail(detail: MediaNode): MediaNode = copy(
        // Carried, not ignored. The detail query did not select `title` at all until
        // it had to, so this line is the other half of that fix: a summary node
        // built from a source that carries no title (an activity row's media, a
        // widget's fixture) used to stay "Unknown Title" through the merge even
        // once the answer was in hand. `?:` keeps whatever this node already had.
        title = detail.title ?: title,
        // Carried, because `detailFor` accepts a summary whose own type is unknown:
        // a node fetched from a query that did not select `type` used to merge every
        // other field and still arrive without the one the sheet branches on, so a
        // manga opened as an anime - episode count where chapters belong.
        type = detail.type ?: type,
        description = detail.description ?: description,
        bannerImage = detail.bannerImage ?: bannerImage,
        // The summary's own facts, for the same reason as `title`.
        //
        // A node opened from an activity row carries a few fields and no more,
        // and this merge used to copy only the *rich* blocks - cast, staff,
        // relations - while dropping the plain scalars the detail answer had also
        // fetched. So the page opened with its full cast and "Episodes TBA",
        // "Unknown" status, no start date and no score, from a response that
        // contained all of them. Null still never erases: the list query's answer
        // wins wherever the detail response says nothing.
        format = detail.format ?: format,
        status = detail.status ?: status,
        episodes = detail.episodes ?: episodes,
        chapters = detail.chapters ?: chapters,
        volumes = detail.volumes ?: volumes,
        countryOfOrigin = detail.countryOfOrigin ?: countryOfOrigin,
        averageScore = detail.averageScore ?: averageScore,
        popularity = detail.popularity ?: popularity,
        favourites = detail.favourites ?: favourites,
        stats = detail.stats ?: stats,
        season = detail.season ?: season,
        seasonYear = detail.seasonYear ?: seasonYear,
        siteUrl = detail.siteUrl ?: siteUrl,
        genres = detail.genres ?: genres,
        startDate = detail.startDate ?: startDate,
        endDate = detail.endDate ?: endDate,
        nextAiringEpisode = detail.nextAiringEpisode ?: nextAiringEpisode,
        previousAiringEpisode = detail.previousAiringEpisode ?: previousAiringEpisode,
        airingSchedule = detail.airingSchedule ?: airingSchedule,
        studios = detail.studios ?: studios,
        source = detail.source ?: source,
        duration = detail.duration ?: duration,
        trailer = detail.trailer ?: trailer,
        externalLinks = detail.externalLinks ?: externalLinks,
        synonyms = detail.synonyms ?: synonyms,
        meanScore = detail.meanScore ?: meanScore,
        rankings = detail.rankings ?: rankings,
        tags = detail.tags ?: tags,
        isAdult = isAdult || detail.isAdult,
        // Viewer state, and the detail answer is the only source that carries it:
        // a summary's null must not erase a flag the sheet already has (a relation
        // hop re-merges the page it came from), and an unknown flag stays unknown
        // rather than being read as "not a favourite".
        isFavourite = detail.isFavourite ?: isFavourite,
        isFavouriteBlocked = detail.isFavouriteBlocked ?: isFavouriteBlocked,
        characters = detail.characters ?: characters,
        staff = detail.staff ?: staff,
        relations = detail.relations ?: relations,
        recommendations = detail.recommendations ?: recommendations,
        // The one field where the summary wins rather than the detail. Left
        // uncopied, this dropped the status on a title opened from a list (the
        // list query keeps it on the entry, not the media) and the Info page
        // offered Add to Planning on a completed show. See [mergeListEntry].
        mediaListEntry = mergeListEntry(mediaListEntry, detail.mediaListEntry),
        // Field-wise, and `extraLarge` is the field this was missing.
        //
        // It used to copy `detail.coverImage.large` and nothing else, so a node whose
        // own cover carried only the size its own row needed - a profile appearance
        // built from `coverImage { large }`, an arriving summary - kept drawing that
        // 230px-wide `large` in the detail hero even though the detail response had
        // just handed over the 460px `extraLarge`. The covers that arrived by a
        // thinner route were the only ones that showed it, which is why it survived:
        // a list node already had `extraLarge`, and a node that has it keeps it.
        coverImage = when {
            detail.coverImage == null -> coverImage
            coverImage == null -> detail.coverImage
            else -> coverImage.copy(
                extraLarge = detail.coverImage.extraLarge ?: coverImage.extraLarge,
                large = detail.coverImage.large ?: coverImage.large,
                medium = detail.coverImage.medium ?: coverImage.medium,
                color = detail.coverImage.color ?: coverImage.color
            )
        }
    )
}

@JsonClass(generateAdapter = true)
data class MediaRecommendationConnection(
    /**
     * Whether AniList has another page of recommendations.
     *
     * The detail query asks for this alongside its first twelve edges, so the
     * row knows whether reaching its end is the end of the list or the start of
     * another request. Absent on the first release that shipped the row, and on
     * any response that did not ask for it, which reads as "no more" rather than
     * as an endless retry loop.
     */
    val pageInfo: PageInfo? = null,
    val nodes: List<MediaRecommendation>? = null
)

/** One AniList recommendation edge: the vote count and the media it recommends. */
@JsonClass(generateAdapter = true)
data class MediaRecommendation(
    val rating: Int? = null,
    val mediaRecommendation: MediaNode? = null
)

/**
 * One page of recommendation edges, with the flag that decides whether to ask again.
 *
 * The edges stay raw rather than pre-filtered: the row drops the current title,
 * the other namespace and adult entries, and doing that here would make the
 * repository know a page's namespace rule. [hasNextPage] is AniList's own flag,
 * not "did this page come back full" - a page can be full and still be the last.
 */
data class MediaRecommendationPage(
    val recommendations: List<MediaRecommendation> = emptyList(),
    val hasNextPage: Boolean = false
)

@JsonClass(generateAdapter = true)
data class MediaStats(
    val scoreDistribution: List<MediaScoreAmount>? = null,
    val statusDistribution: List<MediaStatusAmount>? = null
)

@JsonClass(generateAdapter = true)
data class MediaScoreAmount(val score: Int? = null, val amount: Int? = null)

@JsonClass(generateAdapter = true)
data class MediaStatusAmount(val status: String? = null, val amount: Int? = null)

@JsonClass(generateAdapter = true)
data class MediaRanking(
    val id: Int? = null,
    val rank: Int? = null,
    val type: String? = null,
    val context: String? = null,
    val year: Int? = null,
    val season: String? = null,
    val allTime: Boolean? = null,
    val format: String? = null
)

@JsonClass(generateAdapter = true)
data class MediaTag(
    val id: Int? = null,
    val name: String? = null,
    val rank: Int? = null,
    val isMediaSpoiler: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class MediaTrailer(
    val id: String? = null,
    val site: String? = null,
    val thumbnail: String? = null
)

/**
 * One of AniList's external links for a title.
 *
 * [type] is the discriminator that matters: `STREAMING`, `SOCIAL` or `INFO`.
 * AniList files Netflix, Crunchyroll and a fan wiki in the same list, so a card
 * that drew every link as "where to watch" would offer a Facebook page as a
 * place to watch the show. [site] is the service's own name ("Crunchyroll"),
 * which is the label; [url] is where the tap goes.
 */
@JsonClass(generateAdapter = true)
data class MediaExternalLink(
    val id: Int? = null,
    val url: String? = null,
    val site: String? = null,
    val type: String? = null
)

/**
 * The studios credited on a media.
 *
 * Carries **both** shapes, because AniList answers both and they are not
 * interchangeable. `nodes` is the flat list several queries ask for and the shape
 * every existing derivation reads; `edges` is the only one that says whether a
 * studio was *main* or supporting, which is what lets the title page separate the
 * animation studio from the publishers that share the field. A `Studio` can be
 * either - AniList does not distinguish them in this connection - so the flag, not
 * the name, is what the page sorts on.
 *
 * `nodes` stays **first**, and that is not cosmetic: several callers - both demo
 * providers and two test fixtures - build this with a positional
 * `StudioConnection(listOf(...))`, and putting the new field in front of the old one
 * silently re-typed those arguments as edges. A field order is an API of its own.
 */
@JsonClass(generateAdapter = true)
data class StudioConnection(
    val nodes: List<StudioNode>? = null,
    val edges: List<StudioEdge>? = null
)

/** One credit: which studio, and whether the title was primarily theirs. */
@JsonClass(generateAdapter = true)
data class StudioEdge(
    val isMain: Boolean? = null,
    val node: StudioNode? = null
)

@JsonClass(generateAdapter = true)
data class StudioNode(
    val id: Int? = null,
    val name: String? = null,
    /**
     * Whether this is an animation studio, as opposed to a publisher or a
     * producer. The favourites query reads it to tell a manga house from an anime
     * one in the same row, and the studio page reads it to say which of the two it
     * is looking at.
     */
    val isAnimationStudio: Boolean? = null,
    /** How many AniList users have this studio in their favourites. Studio page only. */
    val favourites: Int? = null,
    /**
     * Whether the signed-in viewer has this studio in their favourites.
     *
     * Viewer-scoped, unlike [favourites], and requested by the studio query alone.
     * Null means the answer is unknown - a summary node, or a session that cannot
     * write - and the page draws the heart disabled rather than as an empty one.
     */
    val isFavourite: Boolean? = null,
    val siteUrl: String? = null,
    /**
     * One page of this studio's work, newest first.
     *
     * On [StudioNode] rather than beside it because the studio query answers with
     * the studio as its root field, so there is nowhere else for the page to live.
     * Every other query that selects a studio leaves this null. See
     * [com.anisequel.domain.studio.StudioYearShelf] for how a page of these becomes
     * the year shelves the screen draws.
     */
    val media: StudioMediaConnection? = null
)

/**
 * A page of a studio's titles.
 *
 * No `pageInfo`: pagination here is decided by whether a full page came back,
 * which is how the activity feed already asks for its next one - see
 * `UserActivityViewModel.loadNextPage`. A `pageInfo` nobody reads is a field
 * AniList has to resolve on every request.
 */
@JsonClass(generateAdapter = true)
data class StudioMediaConnection(
    val nodes: List<MediaNode>? = null
)

@JsonClass(generateAdapter = true)
data class MediaTitle(
    val romaji: String? = null,
    val english: String? = null,
    val native: String? = null,
    val userPreferred: String? = null
) {
    val displayTitle: String
        get() = english?.takeIf { it.isNotBlank() }
            ?: userPreferred?.takeIf { it.isNotBlank() }
            ?: romaji?.takeIf { it.isNotBlank() }
            // Blank-checked like the three above it: a node whose only spelling is an
            // empty `native` rendered an empty title, where [bestTitleOrNull] already
            // answered null for the same node.
            ?: native?.takeIf { it.isNotBlank() }
            ?: "Unknown Title"

    /**
     * The same preference order, but null instead of `"Unknown Title"`.
     *
     * [displayTitle]'s placeholder is right for a list row - an entry with no
     * title at all still occupies a slot and needs *something* - and wrong for
     * the bio's preview cards. Those are only ever built for a media AniList
     * resolved, so a card whose title reads "Unknown Title" has learned nothing
     * and should fall back to what the URL gave it instead.
     */
    val bestTitleOrNull: String?
        get() = english?.takeIf { it.isNotBlank() }
            ?: userPreferred?.takeIf { it.isNotBlank() }
            ?: romaji?.takeIf { it.isNotBlank() }
            ?: native?.takeIf { it.isNotBlank() }
}

@JsonClass(generateAdapter = true)
data class MediaCoverImage(
    val medium: String? = null,
    val large: String? = null,
    val extraLarge: String? = null,
    val color: String? = null
) {
    val bestUrl: String?
        get() = extraLarge ?: large ?: medium

    /**
     * The art for a slot that cannot show more than `medium`.
     *
     * Not a downgrade in quality: AniList's `medium` is already around 210x300, and
     * the relation banner that reads this is 22dp across - about 66 device pixels.
     * `extraLarge` is eight times the bytes for pixels no screen at that size can
     * place, and a dashboard row spends one of these per card on every scroll. The
     * fallbacks stay in the same order so a response that omits the smaller size
     * still draws something.
     */
    val smallSlotUrl: String?
        get() = medium ?: large ?: extraLarge
}

@JsonClass(generateAdapter = true)
data class FuzzyDate(
    val year: Int? = null,
    val month: Int? = null,
    val day: Int? = null
) {
    /**
     * "Apr 5, 2023", "Apr 2023" or "2023" - never "2023-04".
     *
     * AniList dates are *fuzzy*: a date can carry only a year, or a month and a
     * year. The old formatter printed the raw ISO shape, which read as data rather
     * than as a date - and a month with no day printed as "2023-04", which looks
     * like a day of "00" rather than like a month. Spelling the month is what lets
     * "Apr 2023" and "Apr 5, 2023" read as the two different facts they are.
     */
    val formatted: String
        get() {
            val monthName = month?.takeIf { it in 1..12 }?.let { MONTH_NAMES[it - 1] }
            // The day gets the month's guard: AniList can carry a 0 or an
            // out-of-range day component, and printing it made "Apr 0, 2023"
            // out of a month-precision date - the same lie the month guard
            // exists to stop, one field over.
            val usableDay = day?.takeIf { it in 1..31 }
            // The year gets the same guard for the same reason: a 0 year is
            // AniList's absent component, and printing it verbatim read "0".
            val usableYear = year?.takeIf { it > 0 }
            return when {
                usableYear != null && monthName != null && usableDay != null -> "$monthName $usableDay, $usableYear"
                usableYear != null && monthName != null -> "$monthName $usableYear"
                usableYear != null -> "$usableYear"
                else -> "TBA"
            }
        }
}

private val MONTH_NAMES = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
)

@JsonClass(generateAdapter = true)
data class NextAiringEpisode(
    val episode: Int? = null,
    val airingAt: Long? = null
)

/**
 * One entry of a media's airing schedule.
 *
 * The API also returns `id`, `timeUntilAiring` and `mediaId`; only these two are
 * asked for. `timeUntilAiring` is deliberately not used - it is the answer on
 * AniList's clock at the moment of the query, and it goes stale in a cached node,
 * where `airingAt` can always be compared to the device's.
 */
@JsonClass(generateAdapter = true)
data class AiringSchedule(
    val episode: Int? = null,
    val airingAt: Long? = null
)

@JsonClass(generateAdapter = true)
data class AiringScheduleConnection(
    val nodes: List<AiringSchedule>? = null
)

@JsonClass(generateAdapter = true)
data class MediaRelations(
    val edges: List<MediaRelationEdge>? = null
)

@JsonClass(generateAdapter = true)
data class MediaRelationEdge(
    val relationType: String? = null,
    val node: MediaNode
)

/**
 * The `characters` connection of a media.
 *
 * `edges` rather than `nodes` because the voice actor hangs off the *pairing*:
 * AniList returns the same character with a different actor per language, so
 * only the edge can say "this actor plays this character".
 */
@JsonClass(generateAdapter = true)
data class MediaCharacterConnection(
    val edges: List<MediaCharacterEdge>? = null
)

@JsonClass(generateAdapter = true)
data class MediaCharacterEdge(
    /** `MAIN`, `SUPPORTING` or `BACKGROUND`. */
    val role: String? = null,
    val node: MediaCharacter? = null,
    /**
     * The Japanese cast for this character, in AniList's own order.
     *
     * Modelled on the edge, where the API puts it, rather than on
     * [MediaCharacter] - a character does not have one actor, it has one per
     * language, and the row the Info page draws is a character *played by* an
     * actor, which is exactly one edge.
     */
    val voiceActors: List<MediaStaff>? = null
)

@JsonClass(generateAdapter = true)
data class MediaCharacter(
    val id: Int? = null,
    val name: MediaName? = null,
    val image: MediaImage? = null,
    /**
     * How many AniList users have this character in their favourites.
     *
     * The one number that says whether a character is well known, and the reason the
     * character card can be a control rather than a caption - it is the same field the
     * studio page leads with. Null on a source that never asked for it.
     */
    val favourites: Int? = null,
    /** The character's own page on AniList, where the rest of its details live. */
    val siteUrl: String? = null,
    /**
     * AniList's own gender string: `Male`, `Female`, `Non-binary`, or null.
     *
     * A string and not an enum because AniList reports a *description* rather than a
     * closed set — it has values like `Non-Binary` and `N/A`, and a new one would
     * make the whole document fail rather than render one unfamiliar word. See the note
     * on `MediaNode.statusLabel` for the same reasoning applied to an enum.
     */
    val gender: String? = null,
    /**
     * Free text, not a number.
     *
     * "27" on most characters and not an int; Faye Valentine's is
     * "23 (Physical), 77 (Actual)" and Edward's changes across the series, so this is
     * printed as written rather than parsed. Parsing it into an `Int?` is exactly the
     * mistake `MediaNode.season` documents, where Moshi refused to read an enum string
     * as an int and threw out of the *only* call that fetches the list.
     */
    val age: String? = null,
    /**
     * The character's own AniList description, as markdown-with-HTML-glue.
     *
     * Fetched so a character is not a dead end, and deliberately **not** rendered on
     * the card: the detail query asks for the whole cast and twenty-five descriptions
     * is a wall of text in a horizontal row. It is here for the same reason a studio's
     * filmography is fetched but not drawn on its credit chip.
     */
    val description: String? = null
)

/** The `staff` connection of a media. */
@JsonClass(generateAdapter = true)
data class MediaStaffConnection(
    val edges: List<MediaStaffEdge>? = null
)

@JsonClass(generateAdapter = true)
data class MediaStaffEdge(
    /** The position, as AniList spells it - "Chief Director", "Original Creator". */
    val role: String? = null,
    val node: MediaStaff? = null
)

/** A person. The same type serves a voice actor and a crew member. */
@JsonClass(generateAdapter = true)
data class MediaStaff(
    val id: Int? = null,
    val name: MediaName? = null,
    val image: MediaImage? = null
)

/** AniList's `CharacterName`/`StaffName`: full, plus native script. */
@JsonClass(generateAdapter = true)
data class MediaName(
    val full: String? = null,
    val native: String? = null,
    /**
     * Other names the character is known by, for a character only.
     *
     * Spike Spiegel carries "Spike Spike" and "Swimming Bird"; the staff and the
     * character both use this type, and a staff member has no alternatives, so the
     * default is null rather than an empty list — Moshi leaves an unasked-for field
     * null, and a staff row must not gain an empty "Alternative names" section for a
     * field that was never asked for.
     */
    val alternative: List<String>? = null
)

/** AniList's `CharacterImage`/`StaffImage`. */
@JsonClass(generateAdapter = true)
data class MediaImage(
    val large: String? = null,
    val medium: String? = null
) {
    val bestUrl: String? get() = large?.takeIf { it.isNotBlank() } ?: medium?.takeIf { it.isNotBlank() }
}

@JsonClass(generateAdapter = true)
data class SimpleMediaListEntry(
    val id: Int? = null,
    val status: String? = null,
    val mediaId: Int? = null,
    /** Episodes watched. Lets a card say "you're 4 episodes in" rather than only "not on your list". */
    val progress: Int? = null,
    /**
     * Volumes read, for a manga entry.
     *
     * Null for anime, where the field does not apply. AniList answers it as null
     * rather than 0, which is why the editor's stepper hides itself rather than
     * showing a volume count of zero on a show.
     */
    val progressVolumes: Int? = null,
    val score: Double? = null,
    /**
     * Whether the entry is hidden from the public profile.
     *
     * `private` is a Kotlin modifier keyword, so the property is `isPrivate` and
     * the wire name is pinned with `@Json`. Reading a JSON `private` into a field
     * literally named `private` is not expressible, which is why the annotation
     * is load-bearing rather than cosmetic.
     */
    @Json(name = "private") val isPrivate: Boolean? = null,
    val notes: String? = null,
    val startedAt: FuzzyDate? = null,
    val completedAt: FuzzyDate? = null,
    /**
     * The account's score format, as `POINT_10`, `POINT_100`, and so on.
     *
     * The only field here that is not a property of the *entry*: `MediaList` has
     * no score format, it belongs to `Viewer.mediaListOptions`. It is carried on
     * this type because the entry query asks for both in one request and the
     * editor needs one object to build its form from - without it the score
     * slider has to guess its scale from the value, which is how a hundred-point
     * entry scored 8 was given a ten-point slider.
     *
     * Null wherever the value was not asked for: every `mediaListEntry` nested in
     * a media node, and the save mutation's response, which has no `Viewer`.
     * [com.anisequel.ui.components.detail.scoreScaleFor] is the fallback for
     * those, not a failure.
     */
    val scoreFormat: String? = null
)

@JsonClass(generateAdapter = true)
data class SaveMediaListEntryData(
    @Json(name = "SaveMediaListEntry") val entry: SimpleMediaListEntry?
)

/**
 * The answer to `ToggleFavourite`.
 *
 * The mutation's real payload is a `Favorites` object holding the viewer's
 * favourite **connections**, and it is not read here on purpose. AniList's
 * connections are paginated and the mutation returns a page of them; deriving
 * "is this title now a favourite" from membership in that page is how a heart
 * snaps back to empty after a successful add (a title added past the page's tail
 * is absent from the answer). The document therefore asks for `__typename` only -
 * a meta field, so no connection is fetched - and the caller treats a successful
 * call as confirmation of the toggle it sent.
 *
 * `__typename` is read only to force Moshi to parse a non-empty object; the value
 * itself is unused.
 */
@JsonClass(generateAdapter = true)
data class ToggleFavouriteData(
    @Json(name = "ToggleFavourite") val favourite: ToggleFavouritePayload? = null
)

@JsonClass(generateAdapter = true)
data class ToggleFavouritePayload(
    @Json(name = "__typename") val typeName: String? = null
)

@JsonClass(generateAdapter = true)
data class MediaListEntryData(
    @Json(name = "MediaList") val entry: SimpleMediaListEntry?,
    /**
     * The account's list options, asked for beside the entry.
     *
     * Not a convenience: the score control cannot be drawn correctly without the
     * format (see [SimpleMediaListEntry.scoreFormat]), and a second query for one
     * enum would spend one of AniList's ~30 requests a minute to learn something
     * the entry request can carry for free.
     */
    @Json(name = "Viewer") val viewer: ViewerListOptions? = null
)

/** The slice of `Viewer` the entry query needs: how this account scores titles. */
@JsonClass(generateAdapter = true)
data class ViewerListOptions(
    val mediaListOptions: MediaListOptions? = null
)

@JsonClass(generateAdapter = true)
data class MediaListOptions(
    val scoreFormat: String? = null,
    val rowOrder: String? = null
)

/**
 * The object both delete mutations answer with.
 *
 * `DeleteMediaListEntry` and `DeleteActivityReply` return AniList's shared
 * `Deleted` type, and it is an OBJECT with one `Boolean` field - confirmed with
 * `__type(name: "Deleted")` against the live schema rather than inferred from
 * the name. The two delete payloads used to flatten it into a bare
 * `deleted: Boolean?`, which decodes to nothing: Moshi refuses the object with
 * `Expected a boolean but was BEGIN_OBJECT`, `execute` classifies that as a
 * parse failure, and a delete the server has already performed is reported to
 * the caller as a failed call.
 *
 * Neither caller reads the value - they drop the row they asked to remove - but
 * the shape has to be right because the decode happens before anything else.
 */
@JsonClass(generateAdapter = true)
data class Deleted(val deleted: Boolean? = null)

@JsonClass(generateAdapter = true)
data class DeleteMediaListEntryData(
    @Json(name = "DeleteMediaListEntry") val deleted: Deleted? = null
)

/**
 * One edit to the viewer's list entry, as the editor tab hands it to the
 * repository.
 *
 * A type rather than a long parameter list because the mutation has ten
 * arguments and every one of them is optional in a different sense: a null
 * [status] means "do not change it" to AniList, whereas a null [startedAt] means
 * "clear the date". Passing the whole edit keeps that decision in one place
 * instead of at a call site that has to remember which nulls it is allowed to
 * send.
 *
 * The date fields are [FuzzyDate] - AniList's own input shape - so a partial date
 * (`year` but no `month`) is expressible. Reusing the read model rather than a
 * second `FuzzyDateInput` class means the shape written is provably the shape
 * read back.
 */
data class MediaEntryEdit(
    val mediaId: Int,
    val status: String? = null,
    val progress: Int? = null,
    val progressVolumes: Int? = null,
    val score: Double? = null,
    val startedAt: FuzzyDate? = null,
    val completedAt: FuzzyDate? = null,
    val isPrivate: Boolean? = null,
    /**
     * The private note on the entry.
     *
     * Null means "this caller does not edit notes", so the argument is omitted and
     * AniList leaves the stored note alone. The editor always passes a value -
     * including the empty string, which is how a note is cleared; omitting the
     * argument would leave the old note in place and read as the field ignoring
     * the edit.
     */
    val notes: String? = null
)
