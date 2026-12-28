package com.anisequel.data.repository

import android.util.Log
import com.anisequel.data.diagnostics.DiagnosticsSession
import com.anisequel.data.model.AccountOptionsPatch
import com.anisequel.data.model.ActivityLikeState
import com.anisequel.data.model.AniListAccountOptions
import com.anisequel.data.model.ActivityDetail
import com.anisequel.data.model.ActivityFeedData
import com.anisequel.data.model.PersonKind
import com.anisequel.data.model.StaffProfile
import com.anisequel.data.model.CharacterProfile
import com.anisequel.data.model.EntityPreview
import com.anisequel.data.model.EntityPreviewKey
import com.anisequel.data.model.FavouriteSubject
import com.anisequel.data.model.ActivityReply
import com.anisequel.data.model.ActivityReplyWindow
import com.anisequel.data.model.FollowRelationship
import com.anisequel.data.model.FollowUser
import com.anisequel.data.model.FollowUserList
import com.anisequel.data.model.GraphQLRequest
import com.anisequel.data.model.GraphQLResponse
import com.anisequel.data.model.MessageNode
import com.anisequel.data.model.ProfileActivity
import com.anisequel.data.model.FuzzyDate
import com.anisequel.data.model.MediaCover
import com.anisequel.data.model.MediaCoverKey
import com.anisequel.data.model.MediaEntryEdit
import com.anisequel.data.model.MediaFriend
import com.anisequel.data.model.MediaListCollection
import com.anisequel.data.model.MediaListOptions
import com.anisequel.data.model.MediaName
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRecommendationPage
import com.anisequel.data.model.MediaSearchType
import com.anisequel.data.model.NotificationNode
import com.anisequel.data.model.NotificationPage
import com.anisequel.data.model.NotificationPersonNode
import com.anisequel.data.model.NotificationsData
import com.anisequel.data.model.ReceivedMessagesData
import com.anisequel.data.model.SentMessagesData
import com.anisequel.data.model.SimpleMediaListEntry
import com.anisequel.data.model.StudioNode
import com.anisequel.data.model.THREAD_COMMENTS_PER_PAGE
import com.anisequel.data.model.ThreadCommentPage
import com.anisequel.data.model.ThreadNode
import com.anisequel.data.model.UserActivityPage
import com.anisequel.data.model.UserMessagesPage
import com.anisequel.data.model.UserOverview
import com.anisequel.data.model.ViewerOptions
import com.anisequel.data.model.ViewerProfile
import com.anisequel.data.model.sortedForDisplay
import com.anisequel.data.model.toMediaFriend
import com.anisequel.domain.notifications.ActivityNotification
import com.anisequel.domain.recommend.RecommendationCandidateRequest
import com.anisequel.domain.notifications.AiringNotification
import com.anisequel.domain.notifications.CharacterSubmissionNotification
import com.anisequel.domain.notifications.FollowNotification
import com.anisequel.domain.notifications.InboxNotification
import com.anisequel.domain.notifications.MediaUpdateNotification
import com.anisequel.domain.notifications.MessageNotification
import com.anisequel.domain.notifications.NotificationActor
import com.anisequel.domain.notifications.NotificationKind
import com.anisequel.domain.notifications.NotificationThread
import com.anisequel.domain.notifications.NotificationComment
import com.anisequel.domain.notifications.NotificationMedia
import com.anisequel.domain.notifications.StaffSubmissionNotification
import com.anisequel.domain.notifications.SubmissionNotification
import com.anisequel.domain.notifications.ThreadNotification
import com.anisequel.domain.notifications.UnknownNotification
import com.anisequel.data.network.AniListApiService
import com.anisequel.data.network.AniListErrorKind
import com.anisequel.data.network.AniListException
import com.anisequel.data.network.ApiReachability
import com.anisequel.data.network.ApiStatusSnapshot
import com.anisequel.data.network.toReachability
import com.anisequel.data.network.aniListHttpError
import com.anisequel.data.network.GraphQLQueries
import com.anisequel.data.network.parseAniListErrorBody
import com.anisequel.data.network.readCapped
import com.anisequel.data.network.RequestCoalescer
import com.anisequel.data.network.SystemNotices
import com.anisequel.data.network.toAniListException
import com.squareup.moshi.JsonDataException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.HttpException
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * ## This file is over the 700-line ceiling, on purpose
 *
 * `AGENTS.md` says to keep files under 700 lines and split by responsibility.
 * This one is exempt.
 *
 * It is one responsibility: **how this app talks to AniList over time**. The
 * caches, the coalescer, the rate-limit errors and the namespace-keyed detail
 * cache are not features that happen to share a file - they are one mechanism,
 * and they interact. The detail cache is keyed on `(type, id)` precisely because
 * `anime/1` and `manga/1` are two different entries; the coalescer exists because
 * two screens can ask for the same title in the same frame; both live here
 * because a split would mean deciding which one owns the other's invariants, and
 * that decision would be wrong half the time.
 *
 * The same rule as `DashboardViewModel`, which `AGENTS.md` already records as an
 * exception for exactly this reason: the recompute pipeline shares about a dozen
 * private fields, and splitting it means passing state around or making it
 * `internal`, and both make the invariants worse rather than better.
 *
 * The caches now have a second tier. [SnapshotStore], in its own file, writes
 * what would otherwise be forgotten the moment the process dies - which is a
 * different mechanism with different failure modes (a half-written file, a file
 * from another release, a device whose clock jumped), so it lives where its
 * rules can be read on their own. What stays here is the policy: which answers
 * are worth keeping, for how long, and what a mutation invalidates.
 *
 * What is worth doing here is not a split but a test: the cache-cap eviction and
 * the coalescer's double-request collapse are both behaviour nothing currently
 * pins.
 */

/**
 * Matches the `mutation` keyword of a GraphQL document.
 *
 * Anchored so a `mutation` appearing inside a string or comment in a *query*
 * cannot flip the classification.
 */
private val MUTATION_PATTERN = Regex("""^\s*mutation\b""")

/**
 * The most cover links one GraphQL document may carry.
 *
 * AniList rejects a document over its complexity limit with HTTP 400 for the
 * whole document, and covers are the one request whose failure is deliberately
 * invisible - a missing cover leaves the card on its placeholder, with nothing on
 * screen to say why. A bio can link a dozen titles and a "hall of fame" can link
 * fifty; before this cap they were all aliases in one document, so one refusal
 * left every poster in the bio permanently blank.
 *
 * The cap is not what keeps the request cheap any more. Since AniList began
 * charging each alias against the rate limit, the batch asks for one
 * `Page.media(id_in:)` field rather than one alias per link, so a batch costs a
 * single request whatever its size and the cap only bounds the damage of a
 * refusal to the cards that shared the document.
 */
internal const val MAX_COVER_BATCH_KEYS = 10

/**
 * Rows requested per activity page.
 *
 * Passed to the query as `$perPage` rather than written into the document, so
 * the requested size and the fallback used when a response omits `pageInfo`
 * cannot drift apart: a constant that quietly disagreed with the document would
 * read a full page as short, or a short one as full.
 */
private const val ACTIVITY_PAGE_SIZE = 25

/**
 * Rows requested per message page.
 *
 * The same size as [ACTIVITY_PAGE_SIZE], but a separate constant: an inbox is
 * read in bursts and could reasonably ask for more rows than a feed that draws
 * full cards, and tying the two together would make that change a change to the
 * feed as well.
 */
private const val MESSAGE_PAGE_SIZE = 25

/**
 * Rows requested per notification page.
 *
 * Kept separate from [MESSAGE_PAGE_SIZE] even while the two numbers agree: the
 * inbox query is heavier than a message page (every union fragment, an actor and
 * often a title), and tuning one should not silently change the other's request
 * cost.
 */
private const val NOTIFICATION_PAGE_SIZE = 25

/** Logcat tag for the cover batches. One line, warning level, never a UI message. */
private const val COVER_LOG_TAG = "AniSequelCovers"

/**
 * The most entity links one preview document may carry.
 *
 * Equal to `GraphQLQueries.ENTITY_PREVIEW_PAGE_SIZE` by construction rather than
 * by a second constant: that value is the `perPage` the document asks for, and a
 * batch larger than it would be silently truncated by AniList. A favourites hall
 * that links twenty characters therefore spends one request, not twenty.
 */
private const val ENTITY_BATCH_KEYS = GraphQLQueries.ENTITY_PREVIEW_PAGE_SIZE

/** Logcat tag for the entity-preview batches, for the same reason as [COVER_LOG_TAG]. */
private const val ENTITY_LOG_TAG = "AniSequelPreviews"

/** Logcat tag for the heart's write: a confirmation that could not be cached. */
private const val FAVOURITE_LOG_TAG = "AniSequelFavourites"

/**
 * Logcat tag for refused inbox pages.
 *
 * The inbox is the one screen whose failure used to be indistinguishable from an
 * empty account, so its refusals get a line of their own rather than sharing the
 * general network log.
 */
private const val INBOX_LOG_TAG = "AniSequelInbox"

/**
 * The most pages any one paged cache may hold.
 *
 * Every paged cache in this repository expires on the reader's refresh interval,
 * but expiry is only checked when the *same key* is looked up again. A reader who
 * pages twenty-five titles deep, opens a dozen profiles and never returns to the
 * first page never asks for those keys again, so nothing ever released them: the
 * maps grew for the whole session, and the symptom was a hitch while flinging a
 * list that had been smooth a screen earlier. This is the ceiling that makes the
 * cache stop being unbounded.
 *
 * Forty pages is about a thousand rows of activity or messages held at once, which
 * is more than a reader can scroll back to inside the TTL window; anything past it
 * is a page they have effectively left.
 */
internal const val MAX_PAGED_CACHE_ENTRIES = 40

/**
 * The keys to drop so that a paged cache holds no more than [ceiling] entries.
 *
 * Expired entries go first - an answer outside the TTL is not a cached answer, it
 * is a wrong one kept around - and the oldest surviving stamps go after them, so
 * what stays is what the reader is most likely to scroll back into.
 *
 * Pure and `internal` for the same reason [mediaCoverBatches] is: the rule is the
 * thing that must not regress, and the maps it is applied to are private state.
 *
 * Generic in the key so the cover cache - which is keyed by [MediaCoverKey], not
 * by a page's string - can be trimmed by the same rule instead of growing a second
 * copy of it.
 */
internal fun <K> expiredThenOldestKeys(
    stamps: Map<K, Long>,
    nowMillis: Long,
    ttlMillis: Long,
    ceiling: Int
): List<K> {
    if (stamps.size <= ceiling) return emptyList()
    val (expired, fresh) = stamps.entries.partition {
        isCacheEntryExpired(nowMillis, it.value, ttlMillis)
    }
    if (expired.size >= stamps.size - ceiling) {
        return expired.map { it.key }
    }
    val needed = stamps.size - ceiling
    val oldestLive = fresh.sortedBy { it.value }.take(needed - expired.size).map { it.key }
    return expired.map { it.key } + oldestLive
}

/** [keys] split into documents of at most [MAX_COVER_BATCH_KEYS] links each. */
internal fun mediaCoverBatches(keys: List<MediaCoverKey>): List<List<MediaCoverKey>> =
    keys.chunked(MAX_COVER_BATCH_KEYS)

/**
 * The distinct ids one cover batch sends to `Page.media(id_in:)`.
 *
 * Distinct because the batch is not type-scoped: `anime/1` and `manga/1` are one
 * number, so sending it twice asks the server to look up the same id twice for a
 * list that cannot tell the two requests apart.
 */
internal fun mediaCoverBatchIds(keys: List<MediaCoverKey>): List<Int> =
    keys.map { it.id }.distinct()

/**
 * The covers a `Page.media(id_in:)` answer resolves for [batch], keyed by request.
 *
 * The id list cannot say which media namespace was asked for, so a batch that
 * wanted `anime/1` also receives `manga/1` when that id exists in both. Matching
 * the response back to the requested key is what keeps the two apart - without
 * it, a bio linking one of them would show the other's poster under the first's
 * card, which is the confident-wrong-answer failure [MediaCoverKey] exists to
 * prevent.
 *
 * Pure and `internal` for the same reason [mediaCoverBatches] is: the rule is
 * the thing that must not regress, and the network call around it is not what a
 * test should have to fake.
 */
internal fun mediaCoversFrom(
    batch: List<MediaCoverKey>,
    nodes: List<MediaNode>
): Map<MediaCoverKey, MediaCover> {
    val requested = batch.associateBy { it.graphqlType to it.id }
    val found = LinkedHashMap<MediaCoverKey, MediaCover>()
    nodes.forEach { node ->
        val type = node.type?.uppercase(Locale.ROOT) ?: return@forEach
        val key = requested[type to node.id] ?: return@forEach
        val url = node.coverImage?.bestUrl ?: return@forEach
        found[key] = MediaCover(url = url, title = node.title?.bestTitleOrNull)
    }
    return found
}

class AniListRepositoryImpl(
    private val apiService: AniListApiService,
    /**
     * How long a completed list response may be reused, in milliseconds.
     *
     * A supplier rather than a value because the user can change it from
     * Settings, and the cache has to agree with that choice rather than hold a
     * second, private opinion about staleness. It used to be a `const val` here
     * set to an hour, with nothing anywhere else that could express the same
     * decision - so "always refresh on open" could only ever have meant "always
     * get the cached hour back", which is the bug [RefreshInterval] exists to fix.
     *
     * Called per lookup, not per construction, so a setting changed in Settings
     * applies to the very next load. The default keeps the previous behaviour
     * for the call sites that have no store to read (the demo dashboard).
     */
    private val listCacheTtlMillis: () -> Long = { RefreshInterval.DEFAULT.staleAfterMillis },

    /**
     * The disk half of these caches, or null for an in-memory-only repository.
     *
     * Null by default so a test that only cares about the network paths - and
     * the call sites that never had a store to read - keep exactly the
     * behaviour they had before there was a disk tier.
     */
    private val snapshots: SnapshotStore? = null,

    /**
     * The clock every cache reads, injectable so the windows can be tested at
     * their edges without sleeping.
     *
     * One clock for the whole class, deliberately: the memory caches and the
     * snapshots are stamped from the same reading, so "how old is this answer",
     * "has it expired", and "which snapshot is newest when the store has to
     * evict" are all answered from one timeline.
     */
    private val nowMillis: () -> Long = System::currentTimeMillis
) : AniListRepository {

    /**
     * Internal rather than private for one caller: [StartupWarmup] prefetches the
     * two snapshot kinds a launch reads before it has a repository to ask - the
     * kinds are named here rather than there, so the warm read cannot spell a file
     * name this class does not write. Nothing else outside this file may use it.
     */
    internal companion object {
        /**
         * Soft bound on the in-memory detail cache. One node per opened card
         * is held for the lifetime of the VM; without a ceiling, opening a
         * lot of cards keeps their full cast/studio trees resident.
         */
        const val MAX_DETAIL_CACHE_NODES = 128

        /**
         * The most recommendation edges AniList accepts in one request.
         *
         * The connection documents 25 (the root `Page` allows 50, which is where
         * a copied constant would come from). Asking for more is a 400, so the
         * repository clamps rather than trusting the row's page size.
         */
        const val MAX_RECOMMENDATIONS_PER_PAGE = 25

        /**
         * Soft cap on cached cover URLs.
         *
         * Far larger than [MAX_DETAIL_CACHE_NODES] because a cover URL is a string
         * rather than a full media node with a cast and studio tree, and because
         * bios link to each other - the same handful of hall-of-fame titles
         * recurs across profiles, so a small cache here would miss constantly.
         */
        const val MAX_COVER_CACHE_ENTRIES = 512

        /**
         * Soft cap on cached entity previews.
         *
         * Same order as [MAX_COVER_CACHE_ENTRIES], for the same reason: a name and
         * a portrait URL are a few dozen bytes, and the same hall-of-fame cast
         * recurs across profiles.
         */
        const val MAX_ENTITY_PREVIEW_CACHE_ENTRIES = 512

        /**
         * How long the reachability probe may take before it is declared a
         * non-answer. See [checkApiReachability] for why this is local to the
         * probe rather than an OkHttp timeout.
         */
        const val API_PROBE_TIMEOUT_MILLIS = 8_000L

        /**
         * Above this, a successful probe is reported as [ApiReachability.SLOW]
         * rather than ONLINE.
         *
         * AniList's normal round trip from a phone is a few hundred
         * milliseconds. Two and a half seconds is not "slow-ish" - it is the
         * server visibly labouring, and telling the reader that is more useful
         * than a green tick that hides an impending timeout.
         */
        const val API_SLOW_PROBE_MILLIS = 2_500L

        /**
         * How many chunks of a large list the walk will chase before it gives up.
         *
         * A runaway guard, not a truncation point: the walk follows AniList's own
         * `hasNextChunk` and stops when the server says there is nothing left.
         * Reaching this ceiling means the account is bigger than one load can
         * assemble, and [fetchFullMediaListCollection] reports that as a failure.
         * It used to be a literal `currentChunk <= 10` in the loop condition,
         * which cut every list past five thousand entries down to its first ten
         * chunks and returned the remains as a success - both callers cache a
         * success for the refresh interval, so the only symptom was sequels near
         * the tail that never appeared and never went away.
         */
        const val MAX_LIST_CHUNKS = 40

        /**
         * How many 50-entry pages the Next Up walk will fetch before failing.
         *
         * Planning lists are the smallest of the four AniList states for almost
         * every account; 2,000 entries is a runaway guard, not a product limit.
         * Reaching it fails the read rather than returning the first 2,000 as a
         * success, for the same reason [MAX_LIST_CHUNKS] does: a truncated pool
         * looks exactly like an account that removed those titles.
         */
        const val MAX_PLANNING_PAGES = 40

        /** AniList's maximum page size for the `Page.mediaList` connection. */
        const val PLANNING_PAGE_SIZE = 50

        /**
         * AniList's `MediaType` enum names, as the GraphQL variables carry them.
         *
         * Strings rather than an enum because these travel into a query variable
         * map, and a locally-declared enum would have to be kept in step with the
         * server's - two lists of the same names, with no compiler help when the
         * server adds one.
         */
        const val LIST_TYPE_ANIME = "ANIME"
        const val LIST_TYPE_MANGA = "MANGA"

        /**
         * The [MediaCoverKey] type used for a detail fetched with no media type.
         *
         * AniList's `MediaType` enum has only ANIME and MANGA, so this placeholder
         * is deliberately outside the real vocabulary: the parser can never produce
         * it, and an untyped cache entry can never answer a typed lookup.
         */
        const val UNSPECIFIED_MEDIA_TYPE = "UNSPECIFIED"

        /**
         * Snapshot kinds: one file per kind, under the store's directory.
         *
         * Named on this side because they are this class's judgement about what is
         * worth keeping, not the store's: the store knows how to write a bounded,
         * versioned, atomic file, and nothing about AniList.
         */
        const val SNAPSHOT_LIST = "list"
        const val SNAPSHOT_OVERVIEW = "overview"
        const val SNAPSHOT_VIEWER = "viewer"
        const val SNAPSHOT_DETAIL = "detail"
        const val SNAPSHOT_COVER = "cover"

        /**
         * Followers and following lists, one entry per profile and side.
         *
         * Kept as its own kind rather than folded into [SNAPSHOT_OVERVIEW]
         * because it answers a different screen and is invalidated by a
         * different set of writes: a follow toggle drops all of it, while a
         * profile refresh only rewrites the overview entry.
         */
        const val SNAPSHOT_SOCIAL = "social"

        /** The only key under [SNAPSHOT_VIEWER]: the signed-in viewer's own profile. */
        const val SNAPSHOT_VIEWER_KEY = "viewer"

        /**
         * How long the signed-in viewer's own profile may be reused.
         *
         * Thirty minutes, fixed, and deliberately **not** [listCacheTtlMillis].
         * The list's window is a user setting because the list is about noticing
         * what they finished watching; this is the request the app made *before*
         * it could even name the account, on every launch, including the ones
         * where it was killed in the browser during sign-in and immediately
         * reopened. Nobody's username, avatar or score totals change between two
         * launches a minute apart, and half an hour is a window in which a real
         * change still arrives while the user is holding the phone.
         */
        const val VIEWER_PROFILE_WINDOW_MILLIS = 30 * 60 * 1000L

        /**
         * How old a saved copy may be and still be drawn instead of a failure page.
         *
         * Thirty days, not "forever". A list that is a month old is still this
         * account's list and infinitely more useful than a screen saying AniList is
         * asleep; a list from two years ago is a different season of somebody's
         * life and would quietly claim they had not added anything since. Past this
         * the snapshot is treated as absent and the error page is the honest
         * answer.
         */
        const val STALE_FALLBACK_WINDOW_MILLIS = 30L * 24 * 60 * 60 * 1000L

        /**
         * How long a title's fetched facts may be reused, by the title's own
         * release status.
         *
         * A flat window was wrong in both directions. A finished show's synopsis,
         * cast and studios do not change, yet it was re-bought every day; a
         * currently-airing show's next-episode countdown and score move hourly,
         * yet it was held for the same day. The status is already in the detail
         * the app fetched, so it can choose:
         *
         *  - **RELEASING** (3h): the countdown and score are moving now.
         *  - **NOT_YET_RELEASED** (6h): announcements and air dates change on
         *    the scale of a day, not a week.
         *  - **FINISHED / CANCELLED** (3d): the synopsis, cast and studios are
         *    settled, so this is the window that decides how often a finished
         *    title costs a request at all. It was seven days, on the argument
         *    that nothing in the record moves - which is not quite true: the
         *    synopsis is settled, but the score, popularity, favourites and
         *    rankings keep drifting, and a week-stale score beside a live one on
         *    the profile reads as a bug. Three days buys the caching the payload
         *    deserves without letting the numbers freeze for a week.
         *  - everything else, including an absent status: a day, as before.
         *
         * The airing countdown is a second, independent override: see
         * [isDetailStale]. A cached `nextAiringEpisode` whose `airingAt` has
         * passed is provably out of date regardless of how young the record is,
         * because it describes an episode that has now aired.
         */
        const val DETAIL_RELEASING_WINDOW_MILLIS = 3 * 60 * 60 * 1000L
        const val DETAIL_NOT_YET_RELEASED_WINDOW_MILLIS = 6 * 60 * 60 * 1000L
        const val DETAIL_FINISHED_WINDOW_MILLIS = 3 * 24 * 60 * 60 * 1000L
        const val DETAIL_DEFAULT_WINDOW_MILLIS = 24 * 60 * 60 * 1000L

        /**
         * The longest window any status may have.
         *
         * The disk read uses this as its TTL because the status - and therefore
         * the real window - is inside the payload. Reading with the longest
         * window and then checking [isDetailStale] against the parsed node keeps
         * the policy in one place instead of asking the store to parse first.
         */
        const val DETAIL_MAX_WINDOW_MILLIS = DETAIL_FINISHED_WINDOW_MILLIS

        /**
         * A [MediaCoverKey] as the store's flat string.
         *
         * `graphqlType` rather than `type` so the namespace is spelled the one way
         * everywhere: two spellings of `anime` would be two snapshot entries, and
         * the memory cache keyed on `(type, id)` would then answer from one while
         * the disk held the other. The separator cannot collide because the type
         * is a fixed enum name.
         */
        fun snapshotKey(key: MediaCoverKey): String = "${key.graphqlType}:${key.id}"
    }

    /**
     * Identical read queries that arrive while one is already running share its
     * response instead of each issuing their own POST.
     *
     * This is the one form of request de-duplication available on a POST-only,
     * no-cache-header API: rotating the device or re-entering the app used to
     * fire the same multi-megabyte `MediaListCollection` twice in quick
     * succession, spending two of AniList's ~30 requests a minute to learn
     * nothing new the second time.
     *
     * Keyed on operation + variables, so the list query and the detail query
     * never collide.
     */
    private val readCoalescer = RequestCoalescer<String>()

    /**
     * Fetched detail nodes, keyed on [MediaCoverKey] rather than a bare id.
     *
     * AniList ids are unique per media namespace, not globally, so `anime/1` and
     * `manga/1` are two different entries sharing a number. Keyed on the id alone
     * this cache served whichever of the two was fetched first to *both* callers -
     * a manga's detail sheet rendering an anime's synopsis and cast - which reads
     * as "this title has no relations" rather than as a bug. Keyed the same way as
     * [coverCache], deliberately.
     *
     * An entry fetched with no type at all lands under [UNSPECIFIED_MEDIA_TYPE], so
     * it cannot be served to a caller that asked for a specific namespace.
     *
     * The timestamp is what lets a day-old entry be refused. Before there was a
     * disk tier this map lasted exactly as long as the process, so an entry could
     * not outlive the launch that fetched it; now that the same answer can be
     * read back tomorrow, the memory and the file have to agree on the window -
     * see [detailWindowMillis].
     */
    private val detailCache = ConcurrentHashMap<MediaCoverKey, CachedDetail>()

    private class CachedDetail(val node: MediaNode, val storedAtMillis: Long)

    /**
     * Character and staff profiles, keyed on the **kind** as well as the id.
     *
     * A second namespace with the same collision as [detailCache]: `Character(1)` is
     * Spike Spiegel and `Staff(1)` is somebody else entirely, so a bare-id cache
     * would serve one person's face on the other's page.
     *
     * Bounded because a cast is twenty-five cards long and a reader can open every
     * one; each entry holds a description and up to twelve covers. The cap matches
     * [MAX_DETAIL_CACHE_NODES] for the same reason - past it, the cheapest correct
     * thing is to refetch rather than to keep reasoning about what is stale.
     */
    private val personProfileCache =
        ConcurrentHashMap<Pair<PersonKind, Int>, Any>()

    /**
     * Types [personProfileCache] holds, split so the two reads are type-safe rather
     * than an unchecked cast at the call site.
     */
    private fun cachedCharacter(id: Int): CharacterProfile? =
        personProfileCache[PersonKind.CHARACTER to id] as? CharacterProfile

    private fun cachedStaff(id: Int): StaffProfile? =
        personProfileCache[PersonKind.STAFF to id] as? StaffProfile

    /**
     * Media key to cover, for the markdown preview cards.
     *
     * Separate from [detailCache] because the two are asked for at completely
     * different moments and want opposite lifetimes: a detail node is fetched when
     * a person taps one card and is worth keeping, whereas covers arrive a dozen
     * at a time just to decorate a bio and are cheap to re-fetch if dropped.
     *
     * Keyed on [MediaCoverKey] rather than a bare id so `anime/1` and `manga/1` -
     * which are different shows - do not overwrite each other in here. Keyed on an
     * id, this cache would serve one of the two posters for both cards
     * indefinitely, not just for the length of one request.
     *
     * Stamped because the disk tier can answer for a bio reopened tomorrow; see
     * [detailWindowMillis] for the same refuse-it-when-old rule.
     */
    private val coverCache = ConcurrentHashMap<MediaCoverKey, CachedCover>()

    private class CachedCover(val cover: MediaCover, val storedAtMillis: Long)

    /**
     * Character, staff and studio previews, keyed by their own kind and id.
     *
     * Not cleared on sign-out with the list and profile caches: a public name and
     * portrait carry no session, and clearing them would only make the next
     * account's first bio re-spend the requests. Keyed on [EntityPreviewKey]
     * because a character and a staff member can share a numeric id and are two
     * different people - the same namespace collision the media caches guard.
     */
    private val entityPreviewCache = ConcurrentHashMap<EntityPreviewKey, EntityPreview>()

    /**
     * Completed list responses, kept briefly so re-entering the app does not
     * re-buy the same multi-megabyte answer.
     *
     * [readCoalescer] already stops two *simultaneous* identical queries from
     * both being sent, but it does nothing for the common case of one finishing
     * before the next is asked for. AniList allows roughly 30 requests a
     * minute, and this query is the single most expensive one the app makes, so
     * leaving it uncached meant rotating the device or leaving and returning
     * could spend two of those on identical data - and hit the limit exactly
     * when someone was already having a bad time.
     *
     * Deliberately bounded. The whole point of the list is to notice what the
     * user has finished watching, and that changes; an unbounded cache would
     * show a stale gap list that quietly refused to update. The window is the
     * user's [RefreshInterval] - half an hour by default, and never longer than
     * the longest choice they can pick - which is what makes a manual refresh
     * the way to force a re-fetch and, separately, returning to the app enough
     * of a reason to look for one.
     *
     * (This comment used to say "five minutes", and `clearDetailCache` repeated
     * it. The constant was an hour in both cases, so the prose was the only
     * thing wrong - but a reader trusting it would have reasoned about the
     * wrong staleness window entirely.)
     *
     * Keyed on the user, not on the query, so one account's list can never be
     * served to another.
     */
    private val listCache = ConcurrentHashMap<String, CachedList>()

    private class CachedList(val collection: MediaListCollection, val storedAtMillis: Long)

    /**
     * Completed Next Up walks, keyed by account and media type.
     *
     * Memory only. The planning query carries a synopsis and every tag per
     * entry, which is exactly the payload [SnapshotStore]'s 4 MB-per-kind cap is
     * not sized for, and the read is cheap enough to repeat on a cold launch.
     * A decision never changes AniList - only the local collections - so this
     * cache is invalidated by account mutations, not by a swipe.
     */
    private val planningCache = ConcurrentHashMap<String, CachedPlanning>()

    private class CachedPlanning(val items: List<MediaNode>, val storedAtMillis: Long)

    /**
     * Bumped whenever a mutation invalidates [listCache].
     *
     * A non-forced fetch that starts before a mutation can finish after it and
     * would otherwise write its pre-mutation copy straight back over the cleared
     * cache - so the very next `getUserAnimeList` no longer sees the entry the
     * mutation just added, and the dashboard's "already planned" gap reappears.
     * A fetch captures this value before it starts and only stores when it is
     * unchanged, which turns the racing write into a miss instead of a stale hit.
     *
     * An `AtomicInteger` rather than `@Volatile private var`: `++` on a volatile is
     * a read and a write with a gap between them, and two mutations that overlap in
     * that gap - a quick-add landing while the editor's save is still on the wire,
     * both on their own IO dispatchers - bump the same number and record one
     * invalidation. The fetch that started before *both* then matches the epoch it
     * read, and writes a list from before the writes back over the cleared cache.
     * Which is the exact failure the counter exists to make a miss.
     */
    private val listEpoch = AtomicInteger(0)

    /**
     * Account generation for caches that only [clearDetailCache] invalidates.
     *
     * A viewer, overview, detail, friends or inbox fetch that was started for
     * the previous session can finish after sign-out. Checking this epoch
     * before the write keeps that answer out of the cleared cache and off disk.
     */
    private val sessionEpoch = AtomicInteger(0)

    /** Bumped whenever a follow toggle invalidates follower/following lists. */
    private val socialEpoch = AtomicInteger(0)

    /** Bumped whenever an activity mutation or sign-out drops activity feeds. */
    private val activityEpoch = AtomicInteger(0)

    /**
     * Serializes epoch-checked cache and snapshot writes with the invalidations
     * that bump the epochs. Without this a clear could run between the check and
     * the write, which is the exact resurrection the epochs are meant to stop.
     */
    private val cacheIoLock = Mutex()

    /**
     * Makes "compare the epoch, then write the cache" one step.
     *
     * The two were separate: a Planning write could invalidate between the check
     * and the assignment, and the fetch that started before the write would put
     * its stale list straight back into the cleared cache.
     */
    private val cacheWriteLock = Any()

    /**
     * What [AniListRepository.listMutationVersion] publishes.
     *
     * Bumped beside [listEpoch] rather than derived from it, because the epoch is
     * a private reconciliation counter for racing fetches and this is a public
     * "a write happened" signal for screens that already loaded their data. They
     * move together today; they are not the same question.
     */
    private val _listMutationVersion = MutableStateFlow(0L)

    override val listMutationVersion: StateFlow<Long> = _listMutationVersion.asStateFlow()

    /**
     * The confirmed favourite flags of this session, keyed by media namespace.
     *
     * A separate map from [detailCache] because a reader of this one is asking "what
     * did the last write say", while [detailCache] is asked "what does this title
     * look like". They are published together, but only this one survives being
     * applied twice: re-applying a flag to a node that already carries it is a
     * no-op, which is what makes the store's collector idempotent.
     */
    private val _favouriteStates = MutableStateFlow<Map<MediaCoverKey, Boolean>>(emptyMap())

    override val favouriteStates: StateFlow<Map<MediaCoverKey, Boolean>> =
        _favouriteStates.asStateFlow()

    /**
     * The signed-in viewer's own profile, on a fixed window.
     *
     * The one answer every launch used to buy before it could draw anything:
     * `DashboardViewModel` cannot ask for a list without the viewer's id, and the
     * widget and the Settings header cannot name the account without the name -
     * so a cold start spent a request on data that had not changed since the last
     * one, before it could show a single row.
     *
     * Kept apart from [overviewCache] because the two are different answers and
     * different windows: `getUserOverview` is the profile screen's bio and
     * favourites for anyone, scanned or signed in, and follows the list's
     * user-chosen window; this one is fixed at
     * [VIEWER_PROFILE_WINDOW_MILLIS].
     *
     * Visible across dispatchers rather than synchronised: a fetch completes on
     * whichever dispatcher Retrofit used and the next read is on main. One
     * reference assignment is all it takes, so visibility is enough here - unlike
     * [listEpoch], which has to be atomic because every bump reads it first.
     */
    @Volatile
    private var viewerCache: CachedViewer? = null

    /**
     * A few covers per viewer, including a cached empty list for an account with
     * no manga.
     *
     * Small enough not to need eviction: this is one page of nodes per signed-in
     * account, and the map is a session-scoped answer to a strip on Home rather
     * than a page's data. An empty value is kept because "this account has no
     * manga" is a fact worth not re-asking for on every refresh.
     */
    private val mangaPreviewCache = ConcurrentHashMap<Int, List<MediaNode>>()

    /**
     * The tag vocabulary, once per process. Read-only public data, and the
     * narrowing sheet reopens far more often than AniList adds a tag.
     */
    @Volatile
    private var recommendationTagCache: List<String>? = null

    private class CachedViewer(val profile: ViewerProfile, val storedAtMillis: Long)

    /**
     * Profile responses, on the same window and the same reasoning as
     * [listCache]: coming back to the profile within the user's chosen refresh
     * interval should not spend another of AniList's ~30 requests a minute.
     *
     * Kept apart from [listCache] rather than folded into it because the two hold
     * different types, and the dashboard already asks for a list far more often
     * than anything asks for a profile - sharing one map would mean the profile
     * fetch evicted the list the dashboard is about to reuse.
     */
    private val overviewCache = ConcurrentHashMap<String, CachedOverview>()

    /**
     * Cache entries whose missing `aboutHtml` was already given one refresh
     * attempt, keyed by the entry's original timestamp.
     *
     * Old snapshots were written before `aboutHtml` existed, so their `about`
     * remains usable Markdown but display falls back to it. Those profiles get
     * one fetch to fill the HTML; marking the attempt prevents a server answer
     * that still omits `aboutHtml` (or an offline refresh) from retrying on every
     * open. A newer write changes the timestamp and is eligible again.
     */
    private val overviewHtmlRefreshAttempts = ConcurrentHashMap<String, Long>()

    private class CachedOverview(val overview: UserOverview, val storedAtMillis: Long)

    /**
     * Activity pages and follower lists, keyed by user.
     *
     * Kept apart from [overviewCache] for the same reason the profile itself is:
     * the Social tab is a second request the Overview tab does not make, and
     * re-fetching fifty avatars because the bio was refetched would spend
     * AniList's budget for a list that cannot have changed in that window.
     */
    private val activityCache = ConcurrentHashMap<String, CachedValue<UserActivityPage>>()
    private val followersCache = ConcurrentHashMap<String, CachedValue<List<FollowUser>>>()
    private val followingCache = ConcurrentHashMap<String, CachedValue<List<FollowUser>>>()

    /**
     * The viewer's own friends feed, keyed by page alone.
     *
     * Viewer-scoped rather than per-user: `isFollowing` resolves to whoever the
     * request's token belongs to, so there is no id in the key that could keep
     * two accounts apart. That is safe only because `clearDetailCache()` drops
     * this map on sign-out - it is followers-only data and the next account must
     * not inherit it. Kept apart from [activityCache] so opening one feed does
     * not throw away the other's pages; both share the same TTL.
     */
    private val followingActivityCache =
        ConcurrentHashMap<String, CachedValue<UserActivityPage>>()

    /**
     * Pages of the site-wide stream. Its own map, because a key that names only a
     * page number would collide the two feeds the moment they shared one - and both
     * are cleared together on a write, since they carry the same activity rows and a
     * like must not disagree with itself depending on which tab was opened last.
     */
    private val globalActivityCache =
        ConcurrentHashMap<String, CachedValue<UserActivityPage>>()

    /**
     * Sent and received messages, kept per source.
     *
     * Two documents with two cursors: the sent list pages through
     * `Page.activities`, the received list through `Page.notifications`, and a
     * page numbered 2 in one says nothing about page 2 in the other. One cache
     * would need a source in its key anyway, so two maps make the separation
     * impossible to get wrong.
     */
    private val sentMessagesCache =
        ConcurrentHashMap<String, CachedValue<UserMessagesPage>>()
    private val receivedMessagesCache =
        ConcurrentHashMap<String, CachedValue<UserMessagesPage>>()

    /**
     * Notification inbox pages.
     *
     * Viewer-only like [receivedMessagesCache]: the request carries no account
     * id, so the keys cannot keep two accounts apart. `clearDetailCache()` is the
     * entire boundary.
     */
    private val notificationsCache =
        ConcurrentHashMap<String, CachedValue<NotificationPage>>()

    /**
     * Which notification page generation the cache keys belong to.
     *
     * A refresh changes what page one contains, and a page-two request that
     * started before the refresh may finish after it. Clearing the map alone is
     * not enough: that late response would put the old page two back under the
     * key the next load-more uses, leaving the seam the refresh exists to close.
     * Bumping the epoch moves every later read to a new key space, so the stale
     * write lands on a key nobody reads.
     */
    private val notificationCacheEpoch = AtomicInteger(0)

    /**
     * Which sent-page generation the cache belongs to.
     *
     * Sending a message changes page one, and a page fetch that started before
     * the send can finish after the clear. Without an epoch that late response
     * would write the pre-send page back into the map the next load reads.
     * Bumped and cleared together under [cacheIoLock] in [sendMessage] and on
     * sign-out, so the two cannot race.
     */
    private val sentMessagesEpoch = AtomicInteger(0)

    /**
     * Followed users' entries per title, keyed by namespace and id.
     *
     * Namespaced for the same reason [detailCache] is: `anime/1` and `manga/1` are
     * different titles sharing a number, so a key of `media:1:friends` would serve
     * a manga's readers out of the anime's entries. The window is the same
     * `listCacheTtlMillis` as every other cached read - a friend's progress moves
     * slowly, and re-asking on every open of the same title is a request the
     * budget cannot afford.
     */
    private val friendsCache = ConcurrentHashMap<String, CachedValue<List<MediaFriend>>>()

    /**
     * One cached answer, whatever its shape - a page, or a list of users.
     *
     * This held `List<T>` until 1.6.0, which is why the activity feed could not
     * cache its own answer: a `UserActivityPage` is a page *and* AniList's
     * `hasNextPage`, and caching only the rows threw the pagination answer away,
     * so a cached page would have ended the feed wherever the cache happened to
     * stop. Keeping `T` lets the page be cached whole and lets the follower lists
     * stay lists, without two caches and two copies of the TTL rule.
     */
    private class CachedValue<T>(val value: T, val storedAtMillis: Long)

    /**
     * A cached read that is not a media list.
     *
     * Same window and same reasoning as [cachedList]; separate because the key and
     * the payload differ. `listCacheTtlMillis` is read per lookup, so a refresh
     * interval changed in Settings applies to the very next request rather than to
     * whatever was in force when this repository was built.
     */
    private fun <T> cachedValue(cache: ConcurrentHashMap<String, CachedValue<T>>, key: String): T? {
        val entry = cache[key] ?: return null
        if (isCacheEntryExpired(nowMillis(), entry.storedAtMillis, listCacheTtlMillis())) {
            cache.remove(key)
            return null
        }
        return entry.value
    }

    private suspend fun <T> storeActivityValue(
        cache: ConcurrentHashMap<String, CachedValue<T>>,
        key: String,
        value: T,
        epoch: Int
    ) {
        cacheIoLock.withLock {
            if (activityEpoch.get() != epoch) return@withLock
            synchronized(cacheWriteLock) { storeValue(cache, key, value) }
        }
    }

    private suspend fun <T> storeSessionValue(
        cache: ConcurrentHashMap<String, CachedValue<T>>,
        key: String,
        value: T,
        epoch: Int
    ) {
        cacheIoLock.withLock {
            if (sessionEpoch.get() != epoch) return@withLock
            synchronized(cacheWriteLock) { storeValue(cache, key, value) }
        }
    }

    private suspend fun <T> storeSocialValue(
        cache: ConcurrentHashMap<String, CachedValue<T>>,
        key: String,
        value: T,
        epoch: Int
    ) {
        cacheIoLock.withLock {
            if (socialEpoch.get() != epoch) return@withLock
            synchronized(cacheWriteLock) { storeValue(cache, key, value) }
        }
    }

    private suspend fun <T> storeSentValue(
        cache: ConcurrentHashMap<String, CachedValue<T>>,
        key: String,
        value: T,
        epoch: Int
    ) {
        cacheIoLock.withLock {
            if (sentMessagesEpoch.get() != epoch) return@withLock
            synchronized(cacheWriteLock) { storeValue(cache, key, value) }
        }
    }

    private suspend fun invalidateActivityCaches(
        clearActivity: Boolean = true,
        clearFollowing: Boolean = true,
        clearGlobal: Boolean = true
    ) {
        cacheIoLock.withLock {
            synchronized(cacheWriteLock) {
                activityEpoch.incrementAndGet()
                if (clearActivity) activityCache.clear()
                if (clearFollowing) followingActivityCache.clear()
                if (clearGlobal) globalActivityCache.clear()
            }
        }
    }

    private fun <T> storeValue(
        cache: ConcurrentHashMap<String, CachedValue<T>>,
        key: String,
        value: T,
        storedAtMillis: Long = nowMillis()
    ) {
        cache[key] = CachedValue(value, storedAtMillis)
        // Checked before the stamps are read, not after: the eviction pass walks
        // every entry in the map, and a cache that is under its ceiling is the
        // ordinary case. Paying an O(n) copy per cached page to decide "no" is how
        // the fix for one kind of frame hitch makes another.
        if (cache.size > MAX_PAGED_CACHE_ENTRIES) {
            val drop = expiredThenOldestKeys(
                stamps = cache.entries.associate { (k, entry) -> k to entry.storedAtMillis },
                nowMillis = nowMillis(),
                ttlMillis = listCacheTtlMillis(),
                ceiling = MAX_PAGED_CACHE_ENTRIES
            )
            drop.forEach(cache::remove)
        }
    }

    private fun cachedOverview(key: String): UserOverview? {
        val entry = overviewCache[key] ?: return null
        val ttl = listCacheTtlMillis()
        if (isCacheEntryExpired(nowMillis(), entry.storedAtMillis, ttl)) {
            overviewCache.remove(key)
            overviewHtmlRefreshAttempts.remove(key)
            return null
        }
        return entry.overview
    }

    /**
     * The profile held for [key]: memory first, then [snapshots].
     *
     * A snapshot goes into memory stamped with its **own** time, never with now.
     * Stamping a read as a write is how a cache stops expiring - the entry would
     * be renewed by every lookup, so a profile fetched last week would keep
     * answering as long as somebody opened the screen now and then.
     *
     * The disk read happens once per key per process in practice: a hit lands in
     * [overviewCache] above, so the second caller of the same profile is a map
     * lookup again.
     */
    private suspend fun knownOverview(key: String): UserOverview? {
        val listEpochAtStart = listEpoch.get()
        val socialEpochAtStart = socialEpoch.get()
        cachedOverview(key)?.let { cached ->
            // A write landed between the epoch read and the memory lookup; the
            // cached profile may be the pre-write one, so report a miss.
            return if (
                listEpoch.get() == listEpochAtStart && socialEpoch.get() == socialEpochAtStart
            ) cached else null
        }
        val stored = snapshots?.read(
            kind = SNAPSHOT_OVERVIEW,
            key = key,
            type = UserOverview::class.java,
            ttlMillis = listCacheTtlMillis()
        ) ?: return null
        val accepted = cacheIoLock.withLock {
            if (listEpoch.get() != listEpochAtStart || socialEpoch.get() != socialEpochAtStart) {
                false
            } else {
                overviewCache[key] = CachedOverview(stored.value, stored.storedAtMillis)
                true
            }
        }
        return if (accepted) stored.value else null
    }

    private fun cachedList(key: String): MediaListCollection? {
        val entry = listCache[key] ?: return null
        val ttl = listCacheTtlMillis()
        if (isCacheEntryExpired(nowMillis(), entry.storedAtMillis, ttl)) {
            listCache.remove(key)
            return null
        }
        return entry.collection
    }

    /**
     * The list held for [key], on the same terms as [knownOverview].
     *
     * This is the call that makes "close the app and open it again" cost nothing:
     * a list snapshotted twenty minutes ago is served from disk, keeps its
     * original timestamp, and the freshness watch upstream decides from *that*
     * whether another fetch is due.
     */
    private suspend fun knownList(key: String): MediaListCollection? {
        val epoch = listEpoch.get()
        cachedList(key)?.let { cached ->
            // A write landed between the epoch read and the memory lookup; the
            // cached collection may be the pre-write one, so report a miss.
            return if (epoch == listEpoch.get()) cached else null
        }
        val stored = snapshots?.read(
            kind = SNAPSHOT_LIST,
            key = key,
            type = MediaListCollection::class.java,
            ttlMillis = listCacheTtlMillis()
        ) ?: return null
        val accepted = synchronized(cacheWriteLock) {
            if (epoch == listEpoch.get()) {
                listCache[key] = CachedList(stored.value, stored.storedAtMillis)
                true
            } else {
                false
            }
        }
        // A write landed while the snapshot was being read. Writing it into the
        // freshly cleared cache would resurrect the pre-write list that
        // invalidateLists() just dropped.
        if (!accepted) return null
        return stored.value
    }

    /**
     * Stores [collection] for [key] in both tiers, from one clock reading.
     *
     * One reading on purpose: a launch that follows must not be able to decide
     * the answer is older - or younger - than the launch that fetched it did.
     */
    private suspend fun storeList(
        key: String,
        collection: MediaListCollection,
        epoch: Int
    ) {
        val storedAt = nowMillis()
        cacheIoLock.withLock {
            if (epoch != listEpoch.get()) return@withLock
            synchronized(cacheWriteLock) {
                listCache[key] = CachedList(collection, storedAt)
            }
            // The snapshot write shares cacheIoLock with invalidateLists(), so
            // a clear cannot run between the epoch check and the disk write and
            // let the pre-mutation list be resurrected on disk.
            snapshots?.write(SNAPSHOT_LIST, key, MediaListCollection::class.java, collection, storedAt)
        }
    }

    /**
     * Drops everything a list write has made stale, in both tiers.
     *
     * Called by every mutation. The epoch bump plus [listCache].clear() is what it
     * always did; the snapshot has to go with them, or the next lookup would read
     * the pre-mutation list straight back off disk and the very thing the
     * invalidation exists to prevent would be served to the dashboard.
     *
     * It also has to reach three caches it used to leave alone:
     *
     *  - [detailCache], because a detail node carries the viewer's
     *    `mediaListEntry`. A title added to Planning from one screen was served
     *    from the cache to the next screen with no entry at all, so its title page
     *    offered to add it *again*. The disk tier is repaired against the list
     *    when it is read, so dropping the memory tier is enough.
     *  - [activityCache], because the feed now has the entry the write created.
     *    Leaving it is what made "added to Planning" invisible on the Activity
     *    tab until the profile was reopened.
     *  - [overviewCache] and its snapshot: the profile's stats total a list that
     *    just changed, and a progress edit moves them.
     *
     * [_listMutationVersion] is what tells a screen that already loaded its data -
     * the Activity feed, in particular - to fetch again; the caches above only
     * help the next screen that asks.
     */
    private suspend fun invalidateLists() {
        cacheIoLock.withLock {
            synchronized(cacheWriteLock) {
                listEpoch.incrementAndGet()
                activityEpoch.incrementAndGet()
                listCache.clear()
                // A Planning add or removal changes this answer, and the type's whole
                // pool is the input to every deck. Clearing it here keeps the feature
                // from offering a title the reader just added to Planning.
                planningCache.clear()
                detailCache.clear()
                activityCache.clear()
                overviewCache.clear()
                overviewHtmlRefreshAttempts.clear()
            }
            snapshots?.removeKind(SNAPSHOT_LIST)
            snapshots?.removeKind(SNAPSHOT_OVERVIEW)
            _listMutationVersion.update { it + 1 }
        }
    }

    /**
     * The signed-in viewer, answered from [viewerCache] or disk when it is fresh.
     *
     * Everything that has to know *who* is signed in goes through here - the
     * dashboard needs the id before it can ask for a list, the widget and the
     * Settings header need the name - so this is the one call whose caching shows
     * on every cold start rather than only on a screen the user reopens.
     *
     * A note for callers using it as a *token check*: it can answer without a
     * request, so it can vouch for a session AniList has since refused.
     * `AuthViewModel.saveToken` clears the caches before it leans on this;
     * nothing else should treat it as proof that a token works.
     */
    override suspend fun getViewer(): Result<ViewerProfile> {
        knownViewer()?.let { return Result.success(it) }
        val epoch = sessionEpoch.get()
        return execute(GraphQLRequest(query = GraphQLQueries.GET_VIEWER), apiService::getViewer)
            .mapRequire { response ->
                val profile = response.viewer.require("Viewer data not found")
                storeViewer(profile, epoch)
                profile
            }
    }

    /**
     * One tiny query, classified by the same [execute] every real request uses.
     *
     * ## Why it cannot just check `isConnected`
     *
     * A connected Wi-Fi radio proves nothing about AniList: captive portals,
     * DNS failures, a blocked host and a 500 all have a perfectly healthy
     * socket underneath them. This asks the actual API and reports what the
     * actual API did, which is the only definition of "reachable" the status
     * card is allowed to use.
     *
     * ## Why the timeout is here rather than on the OkHttp client
     *
     * The app's client is configured for real list queries - generous read
     * timeouts so a 476-entry account can finish. A probe that inherits those
     * would leave "Checking..." on screen for half a minute, which reads as a
     * frozen app. Eight seconds is long past any healthy round trip and short
     * enough that the dialog can still be cancelled by a human.
     *
     * `withTimeoutOrNull` rather than `withTimeout`: the timeout cancels
     * [execute]'s coroutine, and [execute] deliberately rethrows cancellation,
     * so a raw timeout would propagate as a cancellation of the *caller*.
     * Returning null keeps the distinction between "AniList said no" and "we
     * stopped waiting" explicit.
     */
    override suspend fun checkApiReachability(): ApiStatusSnapshot {
        val startedAt = nowMillis()
        val result = withTimeoutOrNull(API_PROBE_TIMEOUT_MILLIS) {
            execute(GraphQLRequest(query = GraphQLQueries.API_STATUS), apiService::ping)
        }
        val elapsed = nowMillis() - startedAt
        if (result == null) {
            return ApiStatusSnapshot(reachability = ApiReachability.NO_ANSWER)
        }
        return result.fold(
            onSuccess = {
                ApiStatusSnapshot(
                    reachability = if (elapsed >= API_SLOW_PROBE_MILLIS) {
                        ApiReachability.SLOW
                    } else {
                        ApiReachability.ONLINE
                    },
                    latencyMillis = elapsed
                )
            },
            onFailure = { error ->
                ApiStatusSnapshot(reachability = (error as? AniListException)?.kind.toReachability())
            }
        )
    }

    /** Memory half of [knownViewer]; see [VIEWER_PROFILE_WINDOW_MILLIS]. */
    private fun cachedViewer(): ViewerProfile? {
        val entry = viewerCache ?: return null
        if (isCacheEntryExpired(nowMillis(), entry.storedAtMillis, VIEWER_PROFILE_WINDOW_MILLIS)) {
            viewerCache = null
            return null
        }
        return entry.profile
    }

    private suspend fun knownViewer(): ViewerProfile? {
        val epoch = sessionEpoch.get()
        cachedViewer()?.let { cached ->
            // Sign-out may have landed between the epoch read and the memory
            // lookup; never hand back the previous account's viewer.
            return if (sessionEpoch.get() == epoch) cached else null
        }
        val stored = snapshots?.read(
            kind = SNAPSHOT_VIEWER,
            key = SNAPSHOT_VIEWER_KEY,
            type = ViewerProfile::class.java,
            ttlMillis = VIEWER_PROFILE_WINDOW_MILLIS
        ) ?: return null
        val accepted = cacheIoLock.withLock {
            if (sessionEpoch.get() != epoch) {
                false
            } else {
                viewerCache = CachedViewer(stored.value, stored.storedAtMillis)
                true
            }
        }
        return if (accepted) stored.value else null
    }

    /**
     * The viewer from memory at any age, for [lastKnownViewer].
     *
     * Deliberately not [cachedViewer]: that one treats an old entry as absent, and
     * the whole point here is to answer with it anyway. The timestamp is kept, so
     * the freshness watch upstream can still tell how old the copy is.
     */
    private fun viewerAnyAge(): ViewerProfile? = viewerCache?.profile

    override suspend fun lastKnownViewer(): ViewerProfile? {
        val epoch = sessionEpoch.get()
        viewerAnyAge()?.let { cached ->
            return if (sessionEpoch.get() == epoch) cached else null
        }
        val stored = snapshots?.read(
            kind = SNAPSHOT_VIEWER,
            key = SNAPSHOT_VIEWER_KEY,
            type = ViewerProfile::class.java,
            ttlMillis = STALE_FALLBACK_WINDOW_MILLIS
        ) ?: return null
        val accepted = cacheIoLock.withLock {
            if (sessionEpoch.get() != epoch) {
                false
            } else {
                viewerCache = CachedViewer(stored.value, stored.storedAtMillis)
                true
            }
        }
        return if (accepted) stored.value else null
    }

    override suspend fun lastKnownOverview(userId: Int?, userName: String?): UserOverview? {
        val key = overviewCacheKey(userId, userName)
        val listEpochAtStart = listEpoch.get()
        val socialEpochAtStart = socialEpoch.get()
        overviewCache[key]?.let { cached ->
            return if (
                listEpoch.get() == listEpochAtStart && socialEpoch.get() == socialEpochAtStart
            ) cached.overview else null
        }
        val stored = snapshots?.read(
            kind = SNAPSHOT_OVERVIEW,
            key = key,
            type = UserOverview::class.java,
            ttlMillis = STALE_FALLBACK_WINDOW_MILLIS
        ) ?: return null
        val accepted = cacheIoLock.withLock {
            if (listEpoch.get() != listEpochAtStart || socialEpoch.get() != socialEpochAtStart) {
                false
            } else {
                overviewCache[key] = CachedOverview(stored.value, stored.storedAtMillis)
                true
            }
        }
        return if (accepted) stored.value else null
    }

    override suspend fun lastKnownAnimeList(userId: Int): MediaListCollection? =
        lastKnownList("user:$userId")

    override suspend fun lastKnownAnimeListByUsername(userName: String): MediaListCollection? =
        lastKnownList("userName:${userName.trim().lowercase(Locale.ROOT)}")

    /**
     * The list held for [key], however old - the one read that ignores the window.
     *
     * The memory tier is consulted first because a fetch that has already happened
     * this session is fresher than the file, and because the file read parses the
     * whole multi-megabyte payload. Either way the entry keeps its own timestamp,
     * so nothing here extends a cache's life.
     */
    private suspend fun lastKnownList(key: String): MediaListCollection? {
        val epoch = listEpoch.get()
        listCache[key]?.let { cached ->
            return if (epoch == listEpoch.get()) cached.collection else null
        }
        val stored = snapshots?.read(
            kind = SNAPSHOT_LIST,
            key = key,
            type = MediaListCollection::class.java,
            ttlMillis = STALE_FALLBACK_WINDOW_MILLIS
        ) ?: return null
        val accepted = synchronized(cacheWriteLock) {
            if (epoch == listEpoch.get()) {
                listCache[key] = CachedList(stored.value, stored.storedAtMillis)
                true
            } else {
                false
            }
        }
        // A write landed while the snapshot was being read. Returning it anyway
        // would hand the caller a pre-write collection - and the ViewModel would
        // paint that fallback even though the cache had already moved on.
        if (!accepted) return null
        return stored.value
    }

    private suspend fun storeViewer(profile: ViewerProfile, epoch: Int) {
        val storedAt = nowMillis()
        cacheIoLock.withLock {
            if (sessionEpoch.get() != epoch) return@withLock
            viewerCache = CachedViewer(profile, storedAt)
            snapshots?.write(SNAPSHOT_VIEWER, SNAPSHOT_VIEWER_KEY, ViewerProfile::class.java, profile, storedAt)
        }
    }

    override suspend fun getUserByName(userName: String): Result<ViewerProfile> {
        val name = userName.trim()
        return execute(
            GraphQLRequest(
                query = GraphQLQueries.GET_USER_BY_NAME,
                variables = mapOf("userName" to name)
            ),
            apiService::getUserByName
        ).mapRequire { it.user.require("No AniList user called \"$name\".") }
    }

    /**
     * Reads the account settings fresh.
     *
     * Deliberately not answered from [viewerCache]: the cached viewer is 30 minutes
     * old and carries only the fields the dashboard needs, while this screen is
     * where the server's current choices are edited. Entering Settings after
     * changing a preference on the AniList website must show the website's value.
     */
    override suspend fun getAccountOptions(): Result<AniListAccountOptions> =
        execute(
            GraphQLRequest(query = GraphQLQueries.GET_ACCOUNT_OPTIONS),
            apiService::getAccountOptions
        ).mapRequire { data ->
            val payload = data.viewer.require("No AniList account settings were returned.")
            AniListAccountOptions.from(payload.options, payload.mediaListOptions)
        }

    /**
     * Writes a partial `UpdateUser` and folds the returned options into the cached
     * viewer.
     *
     * The mutation answers with the full options selection rather than echoing the
     * request, so the screen can treat that answer as truth. Display-affecting
     * fields also drop the cached lists/details/overview because their contents
     * reflect the old scoring format, title language or adult-visibility choice.
     */
    override suspend fun updateAccountOptions(
        patch: AccountOptionsPatch
    ): Result<AniListAccountOptions> {
        val epoch = sessionEpoch.get()
        val result = execute(
            GraphQLRequest(
                query = GraphQLQueries.UPDATE_ACCOUNT_OPTIONS,
                variables = accountOptionsVariables(patch)
            ),
            apiService::updateAccountOptions
        ).mapRequire { data ->
            data.user.require("No response from the account settings update.")
        }
        result.getOrNull()?.let { payload ->
            if (sessionEpoch.get() == epoch) {
                knownViewer()?.let { existing ->
                    storeViewer(
                        existing.withAccountOptions(payload.options, payload.mediaListOptions),
                        epoch
                    )
                }
            }
            if (patch.affectsDisplayedData()) {
                invalidateLists()
            }
        }
        return result.map { payload ->
            AniListAccountOptions.from(payload.options, payload.mediaListOptions)
        }
    }

    private fun accountOptionsVariables(patch: AccountOptionsPatch): Map<String, Any?> {
        val variables = LinkedHashMap<String, Any?>()
        patch.displayAdultContent?.let { variables["displayAdultContent"] = it }
        patch.includeAdultContentInSearch?.let { variables["includeAdultContentInSearch"] = it }
        patch.includeAdultContentInQuickSearch?.let {
            variables["includeAdultContentInQuickSearch"] = it
        }
        patch.displayAdultActivities?.let { variables["displayAdultActivities"] = it }
        patch.airingNotifications?.let { variables["airingNotifications"] = it }
        patch.restrictMessagesToFollowing?.let {
            variables["restrictMessagesToFollowing"] = it
        }
        patch.titleLanguage?.let { variables["titleLanguage"] = it }
        patch.staffNameLanguage?.let { variables["staffNameLanguage"] = it }
        patch.scoreFormat?.let { variables["scoreFormat"] = it }
        patch.rowOrder?.let { variables["rowOrder"] = it }
        patch.profileColor?.let { variables["profileColor"] = it }
        patch.activityMergeTime?.let { variables["activityMergeTime"] = it }
        patch.disabledListActivity?.let { statuses ->
            variables["disabledListActivity"] = statuses.map { (status, disabled) ->
                mapOf("disabled" to disabled, "type" to status.apiValue)
            }
        }
        return variables
    }

    private fun ViewerProfile.withAccountOptions(
        options: ViewerOptions?,
        mediaListOptions: MediaListOptions?
    ): ViewerProfile = copy(
        options = options ?: this.options,
        mediaListOptions = if (mediaListOptions != null) {
            (this.mediaListOptions ?: MediaListOptions()).copy(
                scoreFormat = mediaListOptions.scoreFormat ?: this.mediaListOptions?.scoreFormat,
                rowOrder = mediaListOptions.rowOrder ?: this.mediaListOptions?.rowOrder
            )
        } else {
            this.mediaListOptions
        }
    )

    override suspend fun getUserAnimeList(
        userId: Int,
        forceRefresh: Boolean
    ): Result<MediaListCollection> {
        val key = "user:$userId"
        if (!forceRefresh) knownList(key)?.let { return Result.success(it) }

        val epoch = listEpoch.get()
        return fetchFullMediaListCollection(userId = userId, userName = null)
            .rejectUnexpectedEmpty(key)
            .onSuccess { storeList(key, it, epoch) }
    }

    override suspend fun getRecommendationLibrary(userId: Int): Result<MediaListCollection> =
        fetchFullMediaListCollection(
            userId = userId,
            userName = null,
            queryOverride = GraphQLQueries.GET_RECOMMENDATION_LIBRARY
        )

    override suspend fun getPlanningMedia(
        userId: Int,
        mediaType: String,
        forceRefresh: Boolean
    ): Result<List<MediaNode>> {
        val type = mediaType.uppercase(Locale.ROOT)
        if (userId <= 0 || (type != LIST_TYPE_ANIME && type != LIST_TYPE_MANGA)) {
            return Result.failure(
                AniListException(
                    AniListErrorKind.INVALID_REQUEST,
                    "Next Up needs a viewer and an anime or manga media type."
                )
            )
        }
        val key = "planning:$userId:$type"
        if (!forceRefresh) {
            cachedPlanning(key)?.let { return Result.success(it) }
        }

        val epoch = listEpoch.get()
        return fetchPlanningPages(userId = userId, type = type)
            .onSuccess { items ->
                // Same reconciliation rule as the full-list cache: a fetch that
                // started before a Planning write must not repopulate the cache
                // with its pre-write answer.
                synchronized(cacheWriteLock) {
                    if (epoch == listEpoch.get()) {
                        planningCache[key] = CachedPlanning(items, nowMillis())
                    }
                }
            }
    }

    /**
     * Walks every `Page.mediaList` page, or fails.
     *
     * Sequential rather than parallel: AniList's rate limiter counts each Page
     * separately, and firing forty pages at once turns a routine read into a
     * burst rejection. The walk stops on the server's own `hasNextPage`.
     */
    private suspend fun fetchPlanningPages(
        userId: Int,
        type: String
    ): Result<List<MediaNode>> {
        val found = LinkedHashMap<Int, MediaNode>()
        var page = 1
        while (true) {
            val response = execute(
                GraphQLRequest(
                    query = GraphQLQueries.GET_NEXT_UP_PLANNING,
                    variables = mapOf(
                        "userId" to userId,
                        "type" to type,
                        "page" to page,
                        "perPage" to PLANNING_PAGE_SIZE
                    )
                ),
                apiService::getNextUpPlanning
            ).getOrElse { failure -> return Result.failure(failure) }

            val connection = response.page ?: return Result.failure(
                AniListException(
                    AniListErrorKind.MALFORMED_RESPONSE,
                    "AniList returned no Planning page."
                )
            )
            connection.mediaList.orEmpty().forEach { item ->
                val node = item.media
                // An id collision across types is impossible here because the
                // query is typed, but a duplicate can still arrive if an entry
                // is moved between custom lists mid-walk. First answer wins, so
                // the deck cannot contain the same card twice.
                if (node.id > 0) found.putIfAbsent(node.id, node)
            }

            // Missing pageInfo is not "the end". Treating it as one would return
            // the first page as though it were the whole Planning list, which is
            // the partial-success shape this walk exists to avoid.
            val pageInfo = connection.pageInfo ?: return Result.failure(
                AniListException(
                    AniListErrorKind.MALFORMED_RESPONSE,
                    "AniList returned a Planning page without page information."
                )
            )
            val hasNext = pageInfo.hasNextPage ?: return Result.failure(
                AniListException(
                    AniListErrorKind.MALFORMED_RESPONSE,
                    "AniList returned a Planning page without a next-page flag."
                )
            )
            if (!hasNext) {
                return Result.success(found.values.toList())
            }
            if (page >= MAX_PLANNING_PAGES) {
                return Result.failure(
                    AniListException(
                        AniListErrorKind.MALFORMED_RESPONSE,
                        "Your Planning list is too large to load in one pass. " +
                            "Try again after refreshing your AniList list."
                    )
                )
            }
            page += 1
        }
    }

    private fun cachedPlanning(key: String): List<MediaNode>? {
        val entry = planningCache[key] ?: return null
        if (isCacheEntryExpired(nowMillis(), entry.storedAtMillis, listCacheTtlMillis())) {
            planningCache.remove(key)
            return null
        }
        return entry.items
    }

    /**
     * The user's manga list, cached under its own key.
     *
     * Separate from [getUserAnimeList] because AniList's `MediaType` is a filter on
     * the same query rather than a different resource, so the two results never
     * overlap - sharing a cache key would let whichever list loaded last answer for
     * the other, and the Library page would silently show anime under a Manga filter.
     *
     * Not fetched when a profile opens. The anime list already is, because the Stats
     * tab tallies it, so manga is the one half the app did not already have on hand;
     * fetching it eagerly would spend a request - and AniList is currently degraded
     * to 30 per minute - on a list half the profile never looks at.
     */
    /**
     * The catalogue search. No cache: a query nobody has typed before is the
     * common case, and the repository's other caches are keyed by person rather
     * than by text.
     */
    override suspend fun searchMedia(
        query: String,
        type: MediaSearchType?
    ): Result<List<MediaNode>> {
        val term = query.trim()
        if (term.isEmpty()) return Result.success(emptyList())

        // Omitted rather than sent as null when the caller wants both halves:
        // AniList treats an absent `type` as "no filter", and a null variable in
        // a `MediaType` position is the same request with a needless chance for a
        // serializer to disagree about how the absence is spelled.
        val variables = buildMap<String, Any> {
            put("search", term)
            if (type != null) put("type", type.apiValue)
        }

        return execute(
            GraphQLRequest(query = GraphQLQueries.SEARCH_MEDIA, variables = variables),
            apiService::searchMedia
        ).map { data -> data.page?.media.orEmpty() }
    }

    override suspend fun recommendationCandidates(
        request: RecommendationCandidateRequest
    ): Result<List<MediaNode>> {
        // Omitted rather than sent as null when a plan does not use a filter.
        // AniList treats an absent argument as no filter, and a null list has
        // the same meaning with one more chance for a serializer to disagree.
        val variables = buildMap<String, Any> {
            put("page", request.page)
            put("perPage", request.perPage)
            if (request.genres.isNotEmpty()) put("genres", request.genres)
            if (request.tags.isNotEmpty()) put("tags", request.tags)
            if (request.formats.isNotEmpty()) put("formats", request.formats)
            request.seasonYear?.let { put("seasonYear", it) }
            request.season?.let { put("season", it) }
            request.source?.let { put("source", it) }
            request.country?.let { put("countryOfOrigin", it) }
            put("sort", listOf(request.sort.apiValue))
        }
        return execute(
            GraphQLRequest(
                query = GraphQLQueries.RECOMMENDATION_CANDIDATES,
                variables = variables
            ),
            apiService::recommendationCandidates
        ).map { data -> data.page?.media.orEmpty() }
    }

    override suspend fun recommendationTagOptions(): Result<List<String>> {
        recommendationTagCache?.let { return Result.success(it) }
        return execute(
            GraphQLRequest(query = GraphQLQueries.RECOMMENDATION_TAGS),
            apiService::recommendationTags
        ).map { data ->
            val names = data.tags
                .asSequence()
                .filterNot { it.isAdult }
                .sortedByDescending { it.rank ?: 0 }
                .map { it.name.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .toList()
            recommendationTagCache = names
            names
        }
    }

    override suspend fun getRandomAnimeArtwork(): Result<MediaNode?> {
        // AniList has no random sort. A page in the first forty of a
        // popularity-ordered catalogue is the cheap approximation: far enough in
        // that the draw is not the same handful of front-page titles, and well
        // inside the 50-page default so an empty page is not a normal answer.
        val page = kotlin.random.Random.nextInt(1, 41)
        return execute(
            GraphQLRequest(
                query = GraphQLQueries.RANDOM_ANIME,
                variables = mapOf("page" to page)
            ),
            apiService::getRandomAnime
        ).map { data -> data.page?.media?.firstOrNull() }
    }

    override suspend fun getUserMangaPreviews(userId: Int): Result<List<MediaNode>> {
        val readEpoch = sessionEpoch.get()
        mangaPreviewCache[userId]?.let { cached ->
            if (sessionEpoch.get() == readEpoch) return Result.success(cached)
        }
        val epoch = sessionEpoch.get()
        return execute(
            GraphQLRequest(
                query = GraphQLQueries.GET_MANGA_PREVIEW,
                variables = mapOf("userId" to userId)
            ),
            apiService::getMangaPreview
        ).map { data ->
            data.page?.mediaList.orEmpty().mapNotNull { entry -> entry.media }
        }.onSuccess { previews ->
            cacheIoLock.withLock {
                if (sessionEpoch.get() != epoch) return@withLock
                synchronized(cacheWriteLock) { mangaPreviewCache[userId] = previews }
            }
        }
    }

    override suspend fun getUserMangaList(
        userId: Int,
        forceRefresh: Boolean
    ): Result<MediaListCollection> {
        val key = "user:$userId:manga"
        if (!forceRefresh) knownList(key)?.let { return Result.success(it) }

        val epoch = listEpoch.get()
        return fetchFullMediaListCollection(userId = userId, userName = null, listType = LIST_TYPE_MANGA)
            .rejectUnexpectedEmpty(key)
            .onSuccess { storeList(key, it, epoch) }
    }

    override suspend fun getUserAnimeListByUsername(
        userName: String,
        forceRefresh: Boolean
    ): Result<MediaListCollection> {
        // Locale.ROOT, not the device locale: a cache key must be the same
        // string for the same username on every device. Under a Turkish locale
        // `"I".lowercase()` is `"ı"`, so a username containing an I would miss
        // the cache written on another device and fetch the whole list again.
        val key = "userName:${userName.trim().lowercase(java.util.Locale.ROOT)}"
        if (!forceRefresh) knownList(key)?.let { return Result.success(it) }

        val epoch = listEpoch.get()
        return fetchFullMediaListCollection(userId = null, userName = userName.trim())
            .rejectUnexpectedEmpty(key)
            .onSuccess { storeList(key, it, epoch) }
    }

    /**
     * Refuses an empty list that would replace a populated one.
     *
     * AniList's throttling and its edge failures both answer a list query with
     * a well-formed collection containing no entries. Storing that is how a 429
     * becomes "the user deleted everything": the dashboard's snapshot is
     * replaced by an empty account, every sequel disappears, and the next launch
     * serves the emptiness from disk too. An empty answer is still a valid
     * answer for an account that has never tracked anything, so it is only
     * refused when this repository already holds a populated list under the same
     * key - including an expired one, because expiry is a reason to re-fetch,
     * not evidence that the list is empty.
     *
     * Only the list this process is *holding* counts. A disk snapshot is not
     * proof: a fresh launch that is answered "empty" may be a reader who removed
     * their last title, and that answer has to be allowed to land. What the
     * guard is against is a throttled answer replacing a list the app is already
     * reading in this session, and that is exactly the case a fresh launch is
     * not in.
     */
    private suspend fun Result<MediaListCollection>.rejectUnexpectedEmpty(
        key: String
    ): Result<MediaListCollection> {
        val response = getOrElse { return this }
        if (!response.isEmptyCollection()) return this

        val previous = listCache[key]?.collection ?: return this

        if (previous.isEmptyCollection()) return this

        return Result.failure(
            AniListException(
                kind = AniListErrorKind.UNKNOWN,
                message = "AniList returned an empty list even though yours has entries. " +
                    "Nothing was replaced - try again in a moment."
            )
        )
    }

    private fun MediaListCollection.isEmptyCollection(): Boolean =
        lists.orEmpty().all { it.entries.isNullOrEmpty() }

    /**
     * Fetches complete MediaListCollection, supporting AniList chunking for large lists.
     *
     * [listType] is the GraphQL `MediaType` enum name. It is a parameter rather
     * than a hardcoded `ANIME` because the Library page needs the manga half of the
     * same list, and a second copy of this method would be a second copy of the
     * chunk merge below - which is the part with real invariants in it.
     */
    private suspend fun fetchFullMediaListCollection(
        userId: Int?,
        userName: String?,
        listType: String = LIST_TYPE_ANIME,
        queryOverride: String? = null
    ): Result<MediaListCollection> {
        val query = queryOverride ?: if (listType == LIST_TYPE_MANGA) {
            GraphQLQueries.GET_USER_MANGA_LIST
        } else {
            GraphQLQueries.GET_USER_ANIME_LIST
        }

        val initialVars = mutableMapOf<String, Any?>()
        if (userId != null) initialVars["userId"] = userId
        if (userName != null) initialVars["userName"] = userName
        initialVars["chunk"] = 1
        initialVars["type"] = listType

        val firstResult = execute(
            GraphQLRequest(
                query = query,
                variables = initialVars
            ),
            apiService::getMediaListCollection
        ).mapRequire { it.collection.require("Media list collection is empty") }

        val firstCollection = firstResult.getOrElse { return Result.failure(it) }
        if (firstCollection.hasNextChunk != true) {
            return Result.success(firstCollection)
        }

        // Multi-chunk list merge for accounts spanning multiple chunks
        val allLists = firstCollection.lists?.map { it.copy(entries = it.entries?.toMutableList()) }?.toMutableList()
            ?: mutableListOf()
        var currentChunk = 2
        var hasNext = true

        while (hasNext && currentChunk <= MAX_LIST_CHUNKS) {
            val chunkVars = mutableMapOf<String, Any?>()
            if (userId != null) chunkVars["userId"] = userId
            if (userName != null) chunkVars["userName"] = userName
            chunkVars["chunk"] = currentChunk
            // `type` is declared non-null on the query, so a chunk that omitted it
            // would be rejected outright - which would fail the whole walk and, by
            // the contract above, fail the *first* page's success too. An account
            // large enough to need chunk two would simply have had no list.
            chunkVars["type"] = listType

            val nextResult = execute(
                GraphQLRequest(
                    query = query,
                    variables = chunkVars
                ),
                apiService::getMediaListCollection
            ).mapRequire { it.collection.require("Media list collection chunk $currentChunk is empty") }

            // A later chunk that fails must fail the whole walk. Swallowing it
            // (`?: break`) merged whatever arrived before the failure into a
            // shorter list and returned it as `Result.success`, so both callers
            // cached a silently truncated account as if it were complete. The
            // first chunk already refuses to degrade; this is the same contract
            // for every chunk after it.
            val nextCollection = nextResult.getOrElse { return Result.failure(it) }
            val nextLists = nextCollection.lists.orEmpty()

            nextLists.forEach { nextGroup ->
                // AniList splits one list across chunk boundaries, so the merge
                // key is the list's name. The old condition also matched on
                // status, which was the wrong axis: two different *custom* lists
                // sharing a status (for example both pointing at the same
                // standard status) got their entries welded together here,
                // silently renumbering both every fetch.
                val existingGroupIndex = allLists.indexOfFirst {
                    it.name != null && it.name.equals(nextGroup.name, ignoreCase = true)
                }
                if (existingGroupIndex >= 0) {
                    val existingGroup = allLists[existingGroupIndex]
                    val mergedEntries = (existingGroup.entries ?: emptyList()) + (nextGroup.entries ?: emptyList())
                    allLists[existingGroupIndex] = existingGroup.copy(entries = mergedEntries)
                } else {
                    allLists.add(nextGroup)
                }
            }

            hasNext = nextCollection.hasNextChunk == true
            currentChunk++
        }

        // A walk that stopped because it ran out of ceiling, while the server still
        // had chunks to give, is an *incomplete* list. Returning it as a success is
        // what used to happen at chunk ten: the callers cache a success for the
        // refresh interval, so the missing tail looked identical to a complete
        // account and stayed that way until the cache expired. A reader is better
        // served by "it did not load" than by an account quietly missing its end.
        if (hasNext) {
            return Result.failure(
                AniListException(
                    kind = AniListErrorKind.UNKNOWN,
                    message = "This AniList list is too large for AniSequel to load in one go."
                )
            )
        }

        return Result.success(MediaListCollection(lists = allLists, hasNextChunk = false))
    }

    /**
     * The heavy per-entry fields, fetched for the one entry the user opens.
     *
     * Keeping these out of the list query is what stops AniList returning HTTP
     * 500 for large accounts, and it means opening a card no longer re-parses
     * 1,500 nodes' worth of synopses. The query itself is the full display
     * record - see [GraphQLQueries.getMediaDetailQuery] - because the profile feed
     * and the arriving section open entries the list query only summarised.
     */
    override suspend fun getMediaDetail(mediaId: Int, mediaType: String?): Result<MediaNode> {
        // Keyed by namespace *and* id, never by id alone. AniList media ids are not
        // unique across `anime/` and `manga/`, so a bare-id cache handed the manga's
        // caller the anime's record whenever the two happened to share an id - the
        // same collision [MediaCoverKey] documents for covers. `UNSPECIFIED` is the
        // bucket for callers that genuinely have no type, so an untyped fetch and a
        // typed one cannot collide either.
        val cacheKey = MediaCoverKey(mediaType ?: UNSPECIFIED_MEDIA_TYPE, mediaId)
        knownDetail(cacheKey)?.let { return Result.success(it) }
        val listEpochAtStart = listEpoch.get()
        return execute(
            GraphQLRequest(
                query = GraphQLQueries.getMediaDetailQuery(mediaType),
                variables = buildMap {
                    put("id", mediaId)
                    mediaType?.let { put("type", it.uppercase(Locale.ROOT)) }
                }
            ),
            apiService::getMediaDetail
        ).mapRequire {
            val node = it.media.require("That entry is no longer available on AniList.")
            storeDetail(cacheKey, node, listEpochAtStart)
            node
        }
    }

    override suspend fun getMediaRelationGraph(
        mediaType: String,
        mediaIds: List<Int>
    ): Result<List<MediaNode>> {
        if (mediaIds.isEmpty()) return Result.success(emptyList())
        val type = mediaType.uppercase(Locale.ROOT)
        val requested = mediaIds.distinct()
        val byId = LinkedHashMap<Int, MediaNode>()
        for (batch in requested.chunked(GraphQLQueries.RELATION_GRAPH_PAGE_SIZE)) {
            val result = execute(
                GraphQLRequest(
                    query = GraphQLQueries.getMediaRelationGraphQuery(),
                    variables = mapOf(
                        "ids" to batch,
                        "type" to type
                    )
                ),
                apiService::getMediaRelationGraph
            )
            if (result.isFailure) {
                return Result.failure(
                    result.exceptionOrNull() ?: IllegalStateException("Relation graph failed")
                )
            }
            val rows = result.getOrThrow().page?.media.orEmpty()
            val requestedIds = batch.toSet()
            rows.forEach { node ->
                if (node.id in requestedIds) byId[node.id] = node
            }
        }
        return Result.success(requested.mapNotNull { byId[it] })
    }

    override suspend fun getMediaRecommendations(
        mediaId: Int,
        mediaType: String?,
        page: Int,
        perPage: Int
    ): Result<MediaRecommendationPage> = execute(
        GraphQLRequest(
            query = GraphQLQueries.getMediaRecommendationsQuery(),
            variables = buildMap {
                put("id", mediaId)
                mediaType?.let { put("type", it.uppercase(Locale.ROOT)) }
                put("page", page.coerceAtLeast(1))
                // 25 is the documented ceiling on this connection; asking for
                // more is a 400, not a short page.
                put("perPage", perPage.coerceIn(1, MAX_RECOMMENDATIONS_PER_PAGE))
            }
        ),
        apiService::getMediaRecommendations
    ).mapRequire {
        val connection = it.media?.recommendations
        MediaRecommendationPage(
            recommendations = connection?.nodes.orEmpty(),
            hasNextPage = connection?.pageInfo?.hasNextPage == true
        )
    }

    /** Memory half of [knownDetail], on the status-keyed window below. */
    private fun cachedDetail(key: MediaCoverKey): MediaNode? {
        val entry = detailCache[key] ?: return null
        if (isDetailStale(entry.node, entry.storedAtMillis)) {
            detailCache.remove(key)
            return null
        }
        return entry.node
    }

    /**
     * The window [node]'s own status earns, in milliseconds.
     *
     * `uppercase(Locale.ROOT)` rather than the device locale for the same reason
     * the list cache key uses it: status names are API tokens, not display text,
     * and a Turkish locale would turn `RELEASING`'s `I` into a dotless one.
     */
    private fun detailWindowMillis(node: MediaNode): Long =
        when (node.status?.uppercase(Locale.ROOT)) {
            "RELEASING" -> DETAIL_RELEASING_WINDOW_MILLIS
            "NOT_YET_RELEASED" -> DETAIL_NOT_YET_RELEASED_WINDOW_MILLIS
            "FINISHED", "CANCELLED" -> DETAIL_FINISHED_WINDOW_MILLIS
            else -> DETAIL_DEFAULT_WINDOW_MILLIS
        }

    /**
     * Whether a cached detail is stale, by either clock that applies.
     *
     * The age check is the status-keyed window. The countdown check is the one
     * that cannot be expressed as a TTL: an episode that was an hour away when
     * the record was written has aired since, so the record's "next episode" is
     * already wrong even though its window has barely started. `airingAt` is
     * seconds, the app's clock is milliseconds.
     */
    private fun isDetailStale(node: MediaNode, storedAtMillis: Long): Boolean {
        if (isCacheEntryExpired(nowMillis(), storedAtMillis, detailWindowMillis(node))) return true
        // An explicit next airing that has passed makes the record provably wrong.
        node.nextAiringEpisode?.airingAt?.let { airingAtSeconds ->
            if (nowMillis() >= airingAtSeconds * 1000L) return true
        }
        // The schedule-only case. A record whose next airing exists only in
        // `airingSchedule` - a currently airing show whose length AniList has not
        // announced - has no `nextAiringEpisode` for the check above to expire, so
        // it used to sit there for the rest of its window while the last slot it
        // described aired, and the countdown it could produce ran out to nothing.
        // Only an *exhausted* schedule is stale: while a future slot remains, the
        // record still answers correctly and is not worth re-buying.
        val slots = node.airingSchedule?.nodes.orEmpty().mapNotNull { it.airingAt }
        val lastSlot = slots.maxOrNull() ?: return false
        return lastSlot * 1000L <= nowMillis()
    }

    /**
     * The detail held for [key]: memory first, then [snapshots].
     *
     * This is what makes reopening the app and tapping a title cost nothing. The
     * synopsis, cast, studios, release year and relations the sheet draws are
     * already on disk, written by a launch that had them on screen. Past the
     * status-keyed window, or past the cached episode's airing time, the fetch
     * happens again - so the fields that do move are refreshed while settled ones
     * are not re-bought on every launch in between. What comes off disk is passed
     * through [repairedViewerEntry] first, because its viewer-scoped entry may be
     * old.
     *
     * The store is read with [DETAIL_MAX_WINDOW_MILLIS] and the real window is
     * checked after parsing, because the status that chooses it lives inside the
     * payload. A node past its own window is refused here rather than deleted:
     * the next successful fetch overwrites it, and deleting would cost a file
     * rewrite on a read.
     */
    private suspend fun knownDetail(key: MediaCoverKey): MediaNode? {
        val epoch = listEpoch.get()
        cachedDetail(key)?.let { cached ->
            // A list mutation may have dropped detailCache between the epoch
            // read and the lookup; the node may carry a pre-mutation entry.
            return if (listEpoch.get() == epoch) cached else null
        }
        val stored = snapshots?.read(
            kind = SNAPSHOT_DETAIL,
            key = snapshotKey(key),
            type = MediaNode::class.java,
            ttlMillis = DETAIL_MAX_WINDOW_MILLIS
        ) ?: return null
        if (isDetailStale(stored.value, stored.storedAtMillis)) return null
        val node = repairedViewerEntry(stored.value, key)
        val accepted = cacheIoLock.withLock {
            if (listEpoch.get() != epoch) {
                false
            } else {
                synchronized(cacheWriteLock) { detailCache[key] = CachedDetail(node, stored.storedAtMillis) }
                true
            }
        }
        return if (accepted) node else null
    }

    /**
     * A snapshot's viewer-scoped field, corrected against the list in hand.
     *
     * The entry is the one part of a detail node that belongs to the viewer
     * rather than to the title, and the one part that keeps moving while the
     * title sits still - so a snapshot written yesterday carries yesterday's
     * progress, and serving it raw would put a stale number in the sheet while
     * the row behind it draws today's. Everything else in the node - synopsis,
     * cast, studios, release year, relations - is the same answer it was, which
     * is why the node is worth keeping at all.
     *
     * The viewer's own list is the authority whenever it is in hand: present in
     * it, the entry is replaced with the list's copy; absent from it, the title
     * is not on their list any more (it was deleted) and the snapshot's old
     * entry is dropped rather than drawn as tracked. When no list is in hand
     * there is nothing better to say, so the snapshot's own entry is left
     * alone - it is still the progress the user last set, one launch behind
     * rather than missing.
     *
     * Only the viewer's **own** list is consulted, and by id: a scanned
     * profile's list holds *that person's* progress on the same title, and "you
     * are six episodes in" versus "they are six episodes in" is the entire
     * reason this reads the signed-in id off [viewerCache] rather than taking
     * the first list it can find.
     */
    private suspend fun repairedViewerEntry(node: MediaNode, key: MediaCoverKey): MediaNode {
        // The memory cache, never a fetch: a title being opened is not a reason
        // to spend a request on the viewer's profile, and the dashboard has
        // already put it there on every launch that reaches a sheet.
        val viewerId = cachedViewer()?.id ?: return node
        val lists = viewerListsInHand(viewerId, key.graphqlType)
        if (lists.isEmpty()) return node

        val entry = lists.firstNotNullOfOrNull { collection ->
            collection.lists.orEmpty()
                .flatMap { it.entries.orEmpty() }
                .firstNotNullOfOrNull { item ->
                    if (item.media.id != key.id) {
                        null
                    } else {
                        SimpleMediaListEntry(
                            id = item.id,
                            status = item.status,
                            mediaId = item.media.id,
                            progress = item.progress,
                            score = item.score
                        )
                    }
                }
        }
        // An untyped open can be a title whose list this app has not fetched, so
        // "not in the list I hold" is not "not on their list" there.
        if (entry == null && key.type == UNSPECIFIED_MEDIA_TYPE) return node
        return node.copy(mediaListEntry = entry)
    }

    /** The viewer's own lists for [type] that are already in hand, anime first. */
    private suspend fun viewerListsInHand(viewerId: Int, type: String): List<MediaListCollection> {
        val keys = when (type) {
            LIST_TYPE_MANGA -> listOf("user:$viewerId:manga")
            LIST_TYPE_ANIME -> listOf("user:$viewerId")
            else -> listOf("user:$viewerId", "user:$viewerId:manga")
        }
        return keys.mapNotNull { key -> cachedList(key) ?: knownList(key) }
    }

    private suspend fun storeDetail(key: MediaCoverKey, node: MediaNode, epoch: Int) {
        val storedAt = nowMillis()
        cacheIoLock.withLock {
            if (listEpoch.get() != epoch) return@withLock
            synchronized(cacheWriteLock) {
                if (detailCache.size >= MAX_DETAIL_CACHE_NODES) {
                    // Soft cap: falling back to a fresh fetch on the next open
                    // is cheaper than holding every full cast/studio tree the
                    // user has ever tapped.
                    detailCache.clear()
                }
                detailCache[key] = CachedDetail(node, storedAt)
            }
            // The viewer's entry goes into the snapshot too, rather than being
            // stripped: it is the fallback for a launch that has no list in hand to
            // correct it from. Reading it back goes through [repairedViewerEntry],
            // which prefers the live list whenever there is one.
            snapshots?.write(SNAPSHOT_DETAIL, snapshotKey(key), MediaNode::class.java, node, storedAt)
        }
    }

    /**
     * One page of a studio's work.
     *
     * Deliberately **not** cached, unlike [getMediaDetail]. That cache exists
     * because the same title is opened repeatedly and its cast is expensive; a
     * studio page is paged through once in a sitting and then abandoned, and pages
     * of it would accumulate in memory to answer a question nobody asks twice in a
     * session. The coalescer still deduplicates a double tap on the same studio,
     * which is the burst that actually happens.
     *
     * `perPage` is [STUDIO_PAGE_SIZE] and not a caller's choice: it is AniList's
     * documented maximum on this connection, and a larger value fails the whole
     * document with a 400 rather than trimming the page.
     */
    override suspend fun getStudio(studioId: Int, page: Int): Result<StudioNode> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.getStudioQuery(),
                variables = mapOf(
                    "id" to studioId,
                    "page" to page.coerceAtLeast(1),
                    "perPage" to STUDIO_PAGE_SIZE
                )
            ),
            apiService::getStudio
        ).mapRequire {
            it.studio.require("That studio is no longer on AniList.")
        }

    override suspend fun getMediaCovers(
        keys: List<MediaCoverKey>
    ): Result<Map<MediaCoverKey, MediaCover>> {
        if (keys.isEmpty()) return Result.success(emptyMap())

        // Already-known covers are answered without touching the network. This is
        // the common case for a profile the reader has already opened once, and
        // it is what stops a re-open from spending a request at all.
        val resolved = LinkedHashMap<MediaCoverKey, MediaCover>()
        val missing = mutableListOf<MediaCoverKey>()
        // Distinct on the *key*, not the id. `anilist.co/anime/1` and
        // `anilist.co/manga/1` are two different shows that happen to share an id,
        // and deduplicating on the id would fetch one and show it on both cards.
        keys.distinct().forEach { key ->
            val known = knownCover(key)
            if (known != null) resolved[key] = known else missing += key
        }
        if (missing.isEmpty()) return Result.success(resolved)

        // One `Page.media(id_in:)` connection per batch, read back by the
        // (type, id) pair the response carries. The ids alone cannot say which
        // namespace was asked for - an id that exists as both anime and manga
        // comes back twice - so the answer is matched against the keys this batch
        // actually requested. Batches rather than one document: see
        // [MAX_COVER_BATCH_KEYS].
        val fresh = LinkedHashMap<MediaCoverKey, MediaCover>()
        var anyAccepted = false
        var firstFailure: Throwable? = null

        mediaCoverBatches(missing).forEach { batch ->
            execute(
                GraphQLRequest(
                    query = GraphQLQueries.getMediaCoversQuery(batch),
                    variables = mapOf("ids" to mediaCoverBatchIds(batch))
                ),
                apiService::getMediaCovers
            ).fold(
                onSuccess = { data ->
                    anyAccepted = true
                    // The id list is not type-scoped, so the answer is matched
                    // back to the keys this batch asked for. See
                    // [mediaCoversFrom] for the collision it prevents.
                    val covers = mediaCoversFrom(batch, data.media?.media.orEmpty())
                    fresh.putAll(covers)
                    resolved.putAll(covers)
                },
                onFailure = { error ->
                    if (firstFailure == null) firstFailure = error
                    // A warning rather than an error banner: the reader cannot act
                    // on "AniList refused a cover batch", and the cards are already
                    // handling the absence. The line exists so the next occurrence
                    // is diagnosable from logcat instead of merely quiet.
                    Log.w(
                        COVER_LOG_TAG,
                        "AniList refused a cover batch of ${batch.size}",
                        error
                    )
                    DiagnosticsSession.recordWarning(
                        "AniList covers",
                        "Refused a cover batch of ${batch.size}",
                        error
                    )
                }
            )
        }

        // One store call for the whole response: covers are the one cache the app
        // fills a dozen entries at a time, and a rewrite per entry would serialize
        // this kind a dozen times for one bio.
        storeCovers(fresh)
        // A media with no cover is absent from the answer rather than an error: the
        // caller draws a placeholder, and one missing poster must not blank the
        // other eleven cards beside it. A partial answer is therefore a success -
        // only a response where every batch was refused is reported as a failure.
        val failure = firstFailure
        return if (!anyAccepted && failure != null) {
            Result.failure(failure)
        } else {
            Result.success(resolved)
        }
    }

    override suspend fun getEntityPreviews(
        keys: List<EntityPreviewKey>
    ): Result<Map<EntityPreviewKey, EntityPreview>> {
        if (keys.isEmpty()) return Result.success(emptyMap())

        val resolved = LinkedHashMap<EntityPreviewKey, EntityPreview>()
        val missing = mutableListOf<EntityPreviewKey>()
        keys.distinct().forEach { key ->
            // A key this request cannot answer for is dropped rather than sent:
            // asking the character root for a media id would draw a stranger's
            // portrait on the card, and an unknown type would fail the document.
            if (key.graphqlType !in EntityPreviewKey.SUPPORTED_TYPES) return@forEach
            val known = entityPreviewCache[key]
            if (known != null) resolved[key] = known else missing += key
        }
        if (missing.isEmpty()) return Result.success(resolved)

        var anyAccepted = false
        var firstFailure: Throwable? = null

        missing.chunked(ENTITY_BATCH_KEYS).forEach { batch ->
            // One root per type, so twenty characters cost one field and one
            // variable rather than twenty aliases.
            val groups = batch.groupBy { it.graphqlType }
            val variables = buildMap<String, Any> {
                groups.forEach { (type, group) ->
                    put(GraphQLQueries.entityPreviewVariable(type), group.map { it.id })
                }
            }
            execute(
                GraphQLRequest(
                    query = GraphQLQueries.getEntityPreviewsQuery(groups.keys),
                    variables = variables
                ),
                apiService::getEntityPreviews
            ).fold(
                onSuccess = { pages ->
                    anyAccepted = true
                    groups.forEach { (type, group) ->
                        val found: Map<Int, EntityPreview> = when (type) {
                            "CHARACTER" -> pages.characters?.characters.orEmpty()
                                .associate { profile ->
                                    profile.id to EntityPreview(
                                        name = profile.name?.previewName(),
                                        imageUrl = profile.image?.bestUrl
                                    )
                                }

                            "STAFF" -> pages.staff?.staff.orEmpty()
                                .associate { profile ->
                                    profile.id to EntityPreview(
                                        name = profile.name?.previewName(),
                                        imageUrl = profile.image?.bestUrl
                                    )
                                }

                            // A studio has no portrait on AniList, and a novel
                            // with no id is not a row this batch can match.
                            "STUDIO" -> pages.studios?.studios.orEmpty()
                                .mapNotNull { studio ->
                                    studio.id?.let { it to EntityPreview(name = studio.name) }
                                }
                                .toMap()

                            else -> emptyMap()
                        }
                        group.forEach { key ->
                            val preview = found[key.id] ?: return@forEach
                            if (entityPreviewCache.size >= MAX_ENTITY_PREVIEW_CACHE_ENTRIES) {
                                entityPreviewCache.clear()
                            }
                            entityPreviewCache[key] = preview
                            resolved[key] = preview
                        }
                    }
                },
                onFailure = { error ->
                    if (firstFailure == null) firstFailure = error
                    // Silent on screen, like the cover batches: a missing preview
                    // leaves the card with its label and type icon, which is a
                    // complete card. The line exists for logcat.
                    Log.w(
                        ENTITY_LOG_TAG,
                        "AniList refused an entity preview batch of ${batch.size}",
                        error
                    )
                    DiagnosticsSession.recordWarning(
                        "AniList previews",
                        "Refused an entity preview batch of ${batch.size}",
                        error
                    )
                }
            )
        }

        // Same contract as the covers: a partial answer is a success, because each
        // card is independently useful; only a wholly refused document is a
        // failure the caller can retry.
        val failure = firstFailure
        return if (!anyAccepted && failure != null) {
            Result.failure(failure)
        } else {
            Result.success(resolved)
        }
    }

    /** The name a preview card draws: AniList's full form, then native, then an alias. */
    private fun MediaName.previewName(): String? =
        full?.takeIf { it.isNotBlank() }
            ?: native?.takeIf { it.isNotBlank() }
            ?: alternative?.firstOrNull { it.isNotBlank() }

    /** Memory half of [knownCover], on the list's window. */
    private fun cachedCover(key: MediaCoverKey): MediaCover? {
        val entry = coverCache[key] ?: return null
        if (isCacheEntryExpired(nowMillis(), entry.storedAtMillis, listCacheTtlMillis())) {
            coverCache.remove(key)
            return null
        }
        return entry.cover
    }

    /**
     * The cover held for [key]: memory first, then [snapshots].
     *
     * A URL and a title are a few hundred bytes, and the *image* behind them is
     * already on disk in Coil's cache - so a bio reopened the next day draws its
     * posters from two files that are both still there, with no request for
     * either. The window follows the list's, since this is fetched as decoration
     * for a profile that itself follows that window.
     */
    private suspend fun knownCover(key: MediaCoverKey): MediaCover? {
        cachedCover(key)?.let { return it }
        val stored = snapshots?.read(
            kind = SNAPSHOT_COVER,
            key = snapshotKey(key),
            type = MediaCover::class.java,
            ttlMillis = listCacheTtlMillis()
        ) ?: return null
        coverCache[key] = CachedCover(stored.value, stored.storedAtMillis)
        return stored.value
    }

    /**
     * Makes room in [coverCache] for [adding] more entries by dropping the least
     * useful ones, not all of them.
     *
     * The cache used to `clear()` itself the moment it reached its ceiling. One
     * bio with a dozen links on top of a wall of previews was enough to trip it,
     * and every profile opened after that re-asked for posters whose URLs were
     * still sitting in the snapshot file - the exact repeat request this cache
     * exists to prevent, caused by the cache itself. Expired entries go first,
     * then the oldest live ones, which is the rule the paged caches already use:
     * what stays is what the reader is most likely to come back to.
     */
    private fun trimCoverCache(adding: Int = 1) {
        val ceiling = MAX_COVER_CACHE_ENTRIES - adding
        if (coverCache.size <= ceiling) return
        val drop = expiredThenOldestKeys(
            stamps = coverCache.entries.associate { (key, entry) -> key to entry.storedAtMillis },
            nowMillis = nowMillis(),
            ttlMillis = listCacheTtlMillis(),
            ceiling = ceiling
        )
        drop.forEach(coverCache::remove)
    }

    private suspend fun storeCovers(covers: Map<MediaCoverKey, MediaCover>) {
        if (covers.isEmpty()) return
        val storedAt = nowMillis()
        // Room for the whole batch before it lands, so one profile's bio cannot
        // overshoot the ceiling by the size of that batch.
        trimCoverCache(adding = covers.size)
        covers.forEach { (key, cover) -> coverCache[key] = CachedCover(cover, storedAt) }
        snapshots?.writeAll(
            kind = SNAPSHOT_COVER,
            values = covers.entries.associate { snapshotKey(it.key) to it.value },
            type = MediaCover::class.java,
            storedAtMillis = storedAt
        )
    }

    override suspend fun addToPlanning(mediaId: Int): Result<SimpleMediaListEntry> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.ADD_TO_PLANNING,
                variables = mapOf("mediaId" to mediaId)
            ),
            apiService::saveMediaListEntry
        ).mapRequire { it.entry.require("No response from planning mutation") }
            // The completed list has one more "planned" entry than the copy
            // this add just made. Both cache keys (`user:` for the signed-in
            // query, `userName:` for the public one) can be holding the
            // same franchise's entry as "missed", so the safest correct move
            // is dropping them rather than discovering the gap entry it
            // added still shows as a missed sequel on the next list recompute.
            // Bumping the epoch first also invalidates any fetch already in
            // flight, so it cannot repopulate the cache with the pre-add list.
            .onSuccess {
                invalidateLists()
            }

    override suspend fun addToWatching(mediaId: Int): Result<SimpleMediaListEntry> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.ADD_TO_WATCHING,
                variables = mapOf("mediaId" to mediaId)
            ),
            apiService::saveMediaListEntry
        ).mapRequire { it.entry.require("No response from watching mutation") }
            .onSuccess {
                invalidateLists()
            }

    /**
     * Reads the viewer's entry, and the account's score format with it.
     *
     * The format is attached to the entry rather than returned separately so the
     * editor has one object to build its form from - see
     * [SimpleMediaListEntry.scoreFormat]. It is also what makes a title with *no*
     * entry yet draw the right slider: the empty entry below still carries the
     * format, so a hundred-point account creating an entry for the first time
     * gets a 0-100 control instead of the old 0-10 guess.
     *
     * `userId` is always sent. AniList does not infer the user from the bearer
     * token for `MediaList` - a query with only `mediaId` answers the wrong or
     * no entry - so when the caller has no id it is resolved from the cached
     * viewer, or from `getViewer()` when the cache is empty.
     */
    override suspend fun getMediaListEntry(
        mediaId: Int,
        userId: Int?
    ): Result<SimpleMediaListEntry> {
        val resolvedUserId = userId ?: knownViewer()?.id ?: run {
            val viewer = getViewer().getOrElse { return Result.failure(it) }
            viewer.id
        }
        return execute(
            GraphQLRequest(
                query = GraphQLQueries.GET_MEDIA_LIST_ENTRY,
                variables = mapOf(
                    "mediaId" to mediaId,
                    "userId" to resolvedUserId
                )
            ),
            apiService::getMediaListEntry
        ).map { data ->
            val scoreFormat = data.viewer?.mediaListOptions?.scoreFormat
            (data.entry ?: SimpleMediaListEntry(mediaId = mediaId)).copy(scoreFormat = scoreFormat)
        }
    }

    override suspend fun saveMediaListEntry(edit: MediaEntryEdit): Result<SimpleMediaListEntry> {
        return execute(
            GraphQLRequest(
                query = GraphQLQueries.SAVE_MEDIA_LIST_ENTRY,
                variables = edit.toSaveVariables()
            ),
            apiService::saveMediaListEntry
        ).mapRequire { it.entry.require("No response from the entry mutation") }
            .onSuccess {
                // The cached list now holds the pre-edit entry. Dropping it is what
                // makes the dashboard's own counts and the Library row agree with
                // the form the user just saved, rather than the copy from before.
                invalidateLists()
            }
    }

    override suspend fun deleteMediaListEntry(entryId: Int): Result<Unit> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.DELETE_MEDIA_LIST_ENTRY,
                variables = mapOf("id" to entryId)
            ),
            apiService::deleteMediaListEntry
        ).map { }
            .onSuccess {
                invalidateLists()
            }

    /**
     * Favourites one title, or removes it, and repairs the two caches that carry the
     * old answer.
     *
     * ## Why the new state comes from the caller
     *
     * `favourite` is the state the user asked for, and a successful call confirms
     * it. The mutation's payload is a page of the viewer's favourite connections and
     * is never read: a title added past that page's end is absent from it, so
     * inferring the result from membership clears a heart that was just filled. That
     * was the snap-back AniSync shipped and had to fix; the fix is to stop asking the
     * payload a question it cannot answer.
     *
     * ## Why nothing is invalidated
     *
     * A favourite is not a list edit. [invalidateLists] would drop the viewer's whole
     * list, the profile overview and every cached detail node to force a re-read of
     * data this call did not change - and the re-read could arrive before AniList's
     * own copy caught up, which is the read-after-write trap. Only the one node and
     * one flag are touched.
     *
     * A failure changes nothing at all: the caller restores what it showed, and the
     * caches keep the state the server still has.
     */
    override suspend fun setFavourite(
        mediaId: Int,
        mediaType: String?,
        favourite: Boolean
    ): Result<Unit> {
        // `MANGA` decides the argument, and an absent type is read as anime - the
        // same rule `namespaceKey` applies everywhere else. The title page only
        // offers the control once the detail has supplied a type, so this is a guard
        // for a caller that did not, not the normal path.
        return favouriteAndPatch(favouriteSubject(mediaType), mediaId) {
            patchFavourite(mediaId, mediaType, favourite)
        }.publishFavourite(mediaType, mediaId, favourite)
    }

    /**
     * Favourites a character, a creator or a studio, and repairs the profile cache.
     *
     * One mutation for all five subjects - AniList's `ToggleFavourite` takes whichever
     * id it is given and rejects a call that names two - so [sendFavourite] is the one
     * place the document is built, and the three callers differ only in what they do
     * with the confirmation.
     *
     * A person's confirmed flag is written into [personProfileCache] because that is
     * the copy the sheet is re-opened with: without it the next open inside the cache
     * window draws the heart from before the write. A studio's node is held by its own
     * ViewModel, which patches its own copy - this cache never holds one.
     */
    override suspend fun setEntityFavourite(
        subject: FavouriteSubject,
        id: Int,
        favourite: Boolean
    ): Result<Unit> = favouriteAndPatch(subject, id) {
        patchEntityFavourite(subject, id, favourite)
    }

    /**
     * One successful toggle, then whatever caches carry the old answer.
     *
     * ## Why the published flag is precise without knowing the namespaces
     *
     * The mutation is one document for five subjects, and this repository holds the
     * response type for one of them: `ToggleFavouriteData`, never a `T`, because a
     * title's payload is not what any caller reads. So the call is made for a
     * `MediaNode`, a type that is certainly not `ToggleFavouriteData` and so pulls
     * nothing out of the answer - the document already asks for no field of it -
     * while a double that serves `toggleFavourite` can still record the request.
     *
     * ## Why a failed patch still succeeds
     *
     * The write reached AniList. A local snapshot that could not be rewritten means
     * the next read refetches; reporting the whole toggle as failed would roll the
     * heart back over a call that worked and send the reader to try again.
     */
    private suspend fun favouriteAndPatch(
        subject: FavouriteSubject,
        id: Int,
        patch: suspend () -> Unit
    ): Result<Unit> {
        val sent = execute(
            GraphQLRequest(
                query = GraphQLQueries.toggleFavouriteQuery(subject),
                variables = mapOf("mediaId" to id)
            ),
            apiService::toggleFavourite
        ).map { }
        if (sent.isSuccess) {
            try {
                patch()
            } catch (cancellation: CancellationException) {
                // A cancelled request is not a cache failure; swallowing it here would
                // keep the coroutine alive after its scope was torn down.
                throw cancellation
            } catch (error: Exception) {
                Log.w(FAVOURITE_LOG_TAG, "Could not rewrite a cached favourite flag", error)
            }
        }
        return sent
    }

    /**
     * The [MediaCoverKey] the stores hold a title's node by, from a caller's type.
     *
     * The caller's own type is the key - [MediaCoverKey] uppercases it - and a null
     * falls back to [UNSPECIFIED_MEDIA_TYPE], which is the bucket `getMediaDetail`
     * and [patchFavourite] use for a caller that did not know the type. The request
     * still treats null as anime, through [favouriteSubject]; keying it as `ANIME`
     * here would publish a flag under a key no untyped detail was ever stored under.
     */
    private fun favouriteNamespace(mediaType: String?, mediaId: Int): MediaCoverKey =
        MediaCoverKey(mediaType ?: UNSPECIFIED_MEDIA_TYPE, mediaId)

    /**
     * [FavouriteSubject.MANGA] for a manga, [FavouriteSubject.ANIME] for everything
     * else.
     *
     * The one place a caller's `mediaType` string becomes a mutation argument, so
     * the cache key and the request cannot disagree about which namespace an
     * untyped id belongs to.
     */
    private fun favouriteSubject(mediaType: String?): FavouriteSubject =
        if (mediaType.equals(LIST_TYPE_MANGA, ignoreCase = true)) {
            FavouriteSubject.MANGA
        } else {
            FavouriteSubject.ANIME
        }

    /**
     * The flag a confirmed write put on this title, as the store's collector reads it.
     *
     * The namespace and the flag are both derived here, from the values the write
     * already had, and published only once [sent] has succeeded. It used to be
     * published from a lambda inside `onSuccess`, typed `Nothing` and therefore never
     * run: the write reached AniList, the node received the flag, and every store
     * kept the pre-write state.
     */
    private fun Result<Unit>.publishFavourite(
        mediaType: String?,
        mediaId: Int,
        favourite: Boolean
    ): Result<Unit> {
        if (isSuccess) {
            val key = favouriteNamespace(mediaType, mediaId)
            _favouriteStates.update { it + (key to favourite) }
        }
        return this
    }

    /**
     * Writes a confirmed person favourite into the cached profile.
     *
     * Only the two person subjects are cached here: a title's flag lives on its detail
     * node ([patchFavourite] owns that one) and a studio's on its page's state. The
     * knowledge is kept beside the cache rather than in one map per kind because the
     * cache's key already carries the kind - `Character(1)` and `Staff(1)` are two
     * different people.
     */
    private fun patchEntityFavourite(subject: FavouriteSubject, id: Int, favourite: Boolean) {
        val key = when (subject) {
            FavouriteSubject.CHARACTER -> PersonKind.CHARACTER to id
            FavouriteSubject.STAFF -> PersonKind.STAFF to id
            // A title and a studio are answered elsewhere; see this function's KDoc.
            FavouriteSubject.ANIME, FavouriteSubject.MANGA, FavouriteSubject.STUDIO -> return
        }
        when (val cached = personProfileCache[key]) {
            is CharacterProfile -> personProfileCache[key] = cached.copy(isFavourite = favourite)
            is StaffProfile -> personProfileCache[key] = cached.copy(isFavourite = favourite)
            // Evicted, or a profile no one has opened: the next read fetches it and
            // AniList answers the flag the write just set.
            else -> Unit
        }
    }

    /**
     * Writes one confirmed flag into the cache entry the page will be served from.
     *
     * The memory entry and its snapshot are both patched, keeping the original
     * timestamp: the node's age has not changed, only one field that belongs to the
     * viewer. Rewriting with a fresh stamp would extend the window of the title's
     * *public* facts too, so a synopsis and a score would stop being refreshed
     * because a heart was tapped.
     */
    private suspend fun patchFavourite(mediaId: Int, mediaType: String?, favourite: Boolean) {
        val key = MediaCoverKey(mediaType ?: UNSPECIFIED_MEDIA_TYPE, mediaId)
        detailCache[key]?.let { entry ->
            val node = entry.node.copy(isFavourite = favourite)
            detailCache[key] = CachedDetail(node, entry.storedAtMillis)
            snapshots?.write(
                SNAPSHOT_DETAIL,
                snapshotKey(key),
                MediaNode::class.java,
                node,
                entry.storedAtMillis
            )
        }
        // Published even when the node is not cached: the sheet's own store may hold
        // a node this cache has already evicted, and the flag is cheap to carry.
        _favouriteStates.update { it + (key to favourite) }
    }

    /**
     * Keyed on whichever identifier the caller supplied, so the signed-in
     * profile and a scanned public one get separate entries - and so a
     * username that has been renamed cannot serve the old account's bio.
     */
    private fun overviewCacheKey(userId: Int?, userName: String?): String = when {
        userId != null -> "user:$userId"
        else -> "userName:${userName.orEmpty().trim()}"
    }

    override suspend fun getUserOverview(
        userId: Int?,
        userName: String?,
        forceRefresh: Boolean
    ): Result<UserOverview> {
        val key = overviewCacheKey(userId, userName)
        if (!forceRefresh) {
            knownOverview(key)?.let { cached ->
                if (!needsOverviewHtmlRefresh(key, cached)) {
                    return Result.success(cached)
                }
                val cachedAt = overviewCache[key]?.storedAtMillis ?: nowMillis()
                overviewHtmlRefreshAttempts[key] = cachedAt
                val refreshed = fetchOverviewFromNetwork(userId, userName, key)
                // Offline or a transient failure keeps the usable Markdown on
                // screen instead of turning the profile into an error page.
                return if (refreshed.isSuccess) refreshed else Result.success(cached)
            }
        }
        return fetchOverviewFromNetwork(userId, userName, key)
    }

    /**
     * Only a non-empty cached bio with no HTML gets migrated.
     *
     * A profile with no bio at all does not need a request: there is no
     * Markdown for HTML to draw differently, and refreshing every empty profile
     * would defeat the cache. Repeated opens of the same stale entry are stopped
     * by [overviewHtmlRefreshAttempts].
     */
    private fun needsOverviewHtmlRefresh(key: String, cached: UserOverview): Boolean {
        if (!cached.aboutHtml.isNullOrBlank()) return false
        if (cached.about.isNullOrBlank()) return false
        val cachedAt = overviewCache[key]?.storedAtMillis ?: return true
        return overviewHtmlRefreshAttempts[key] != cachedAt
    }

    private suspend fun fetchOverviewFromNetwork(
        userId: Int?,
        userName: String?,
        key: String
    ): Result<UserOverview> {
        val listEpochAtStart = listEpoch.get()
        val socialEpochAtStart = socialEpoch.get()
        return execute(
            GraphQLRequest(
                query = GraphQLQueries.GET_USER_OVERVIEW,
                variables = mapOf(
                    "userId" to userId,
                    "userName" to userName?.trim()
                )
            ),
            apiService::getUserOverview
        ).mapRequire { data ->
            val overview = data.user.require(
                userName?.let { "No AniList user called \"$it\"." }
                    ?: "AniList returned no profile for this account."
            )
            storeOverview(key, overview, listEpochAtStart, socialEpochAtStart)
            overview
        }
    }

    private suspend fun storeOverview(
        key: String,
        overview: UserOverview,
        listEpochAtStart: Int,
        socialEpochAtStart: Int
    ) {
        val storedAt = nowMillis()
        cacheIoLock.withLock {
            if (listEpoch.get() != listEpochAtStart || socialEpoch.get() != socialEpochAtStart) {
                return@withLock
            }
            synchronized(cacheWriteLock) {
                overviewCache[key] = CachedOverview(overview, storedAt)
                // A response that still has no HTML (or an empty bio) must not trigger
                // another refresh on the very next open of the same cached entry.
                if (overview.aboutHtml.isNullOrBlank() && !overview.about.isNullOrBlank()) {
                    overviewHtmlRefreshAttempts[key] = storedAt
                } else {
                    overviewHtmlRefreshAttempts.remove(key)
                }
            }
            snapshots?.write(SNAPSHOT_OVERVIEW, key, UserOverview::class.java, overview, storedAt)
        }
    }

    override fun getDemoProfile(): ViewerProfile = DemoDataProvider.getDemoViewer()

    override fun getDemoAnimeList(): MediaListCollection = DemoDataProvider.getDemoMediaList()

    override fun getDemoUserOverview(): UserOverview = DemoProfileProvider.getDemoUserOverview()

    override fun getDemoUserActivity(): List<ProfileActivity> = DemoProfileProvider.getDemoActivity()

    override fun getDemoFollowers(): List<FollowUser> = DemoProfileProvider.getDemoFollowers()

    override fun getDemoFollowing(): List<FollowUser> = DemoProfileProvider.getDemoFollowing()

    override fun getDemoFollowingActivity(): List<ProfileActivity> =
        DemoProfileProvider.getDemoFollowingActivity()

    override fun getDemoMessages(): List<MessageNode> = DemoProfileProvider.getDemoMessages()

    override suspend fun getUserActivity(
        userId: Int,
        page: Int,
        forceRefresh: Boolean
    ): Result<UserActivityPage> {
        val key = "user:$userId:page:$page"
        if (!forceRefresh) {
            val readEpoch = activityEpoch.get()
            cachedValue(activityCache, key)?.let { cached ->
                if (activityEpoch.get() == readEpoch) return Result.success(cached)
            }
        }

        val epoch = activityEpoch.get()
        return execute(
            GraphQLRequest(
                query = GraphQLQueries.GET_USER_ACTIVITY,
                variables = mapOf(
                    "userId" to userId,
                    "page" to page,
                    "perPage" to ACTIVITY_PAGE_SIZE
                )
            ),
            apiService::getUserActivity
        ).map { data ->
            val feedPage = parseActivityFeed(data)
            storeActivityValue(activityCache, key, feedPage, epoch)
            feedPage
        }
    }

    override suspend fun getFollowingActivity(
        page: Int,
        forceRefresh: Boolean
    ): Result<UserActivityPage> {
        val key = "following:page:$page"
        if (!forceRefresh) {
            val readEpoch = activityEpoch.get()
            cachedValue(followingActivityCache, key)?.let { cached ->
                if (activityEpoch.get() == readEpoch) return Result.success(cached)
            }
        }

        val epoch = activityEpoch.get()
        return execute(
            GraphQLRequest(
                query = GraphQLQueries.GET_FOLLOWING_ACTIVITY,
                variables = mapOf(
                    "page" to page,
                    "perPage" to ACTIVITY_PAGE_SIZE
                )
            ),
            apiService::getFollowingActivity
        ).map { data ->
            val feedPage = parseActivityFeed(data)
            storeActivityValue(followingActivityCache, key, feedPage, epoch)
            feedPage
        }
    }

    override suspend fun getGlobalActivity(
        page: Int,
        forceRefresh: Boolean
    ): Result<UserActivityPage> {
        val key = "global:page:$page"
        if (!forceRefresh) {
            val readEpoch = activityEpoch.get()
            cachedValue(globalActivityCache, key)?.let { cached ->
                if (activityEpoch.get() == readEpoch) return Result.success(cached)
            }
        }

        val epoch = activityEpoch.get()
        return execute(
            GraphQLRequest(
                query = GraphQLQueries.GET_GLOBAL_ACTIVITY,
                variables = mapOf(
                    "page" to page,
                    "perPage" to ACTIVITY_PAGE_SIZE
                )
            ),
            apiService::getGlobalActivity
        ).map { data ->
            val feedPage = parseActivityFeed(data)
            storeActivityValue(globalActivityCache, key, feedPage, epoch)
            feedPage
        }
    }


    override suspend fun getSentMessages(
        messengerId: Int,
        page: Int,
        forceRefresh: Boolean
    ): Result<UserMessagesPage> {
        // The sender id stays in the key even though it is the viewer's own:
        // `clearDetailCache()` is the real account boundary, and a key that
        // cannot be served to the wrong account is the cheaper second line of it.
        val key = "sent:$messengerId:page:$page"
        if (!forceRefresh) {
            val readEpoch = sentMessagesEpoch.get()
            cachedValue(sentMessagesCache, key)?.let { cached ->
                if (sentMessagesEpoch.get() == readEpoch) return Result.success(cached)
            }
        }
        val epoch = sentMessagesEpoch.get()

        return execute(
            GraphQLRequest(
                query = GraphQLQueries.GET_SENT_MESSAGES,
                variables = mapOf(
                    "messengerId" to messengerId,
                    "page" to page,
                    "perPage" to MESSAGE_PAGE_SIZE
                )
            ),
            apiService::getSentMessages
        ).map { data ->
            val pageResult = parseSentMessages(data)
            storeSentValue(sentMessagesCache, key, pageResult, epoch)
            pageResult
        }
    }

    override suspend fun getReceivedMessages(
        page: Int,
        forceRefresh: Boolean
    ): Result<UserMessagesPage> {
        // No account in this key because there is no account *in the request*:
        // notifications resolve from the token. Sign-out clearing this map is
        // what keeps the next account from reading this inbox; see
        // `clearDetailCache()`.
        val key = "received:page:$page"
        if (!forceRefresh) {
            val readEpoch = sessionEpoch.get()
            cachedValue(receivedMessagesCache, key)?.let { cached ->
                if (sessionEpoch.get() == readEpoch) return Result.success(cached)
            }
        }

        val epoch = sessionEpoch.get()
        return execute(
            GraphQLRequest(
                query = GraphQLQueries.GET_RECEIVED_MESSAGES,
                variables = mapOf(
                    "page" to page,
                    "perPage" to MESSAGE_PAGE_SIZE
                )
            ),
            apiService::getReceivedMessages
        ).map { data ->
            val pageResult = parseReceivedMessages(data)
            storeSessionValue(receivedMessagesCache, key, pageResult, epoch)
            pageResult
        }
    }

    override suspend fun getNotifications(
        page: Int,
        forceRefresh: Boolean
    ): Result<NotificationPage> {
        if (forceRefresh) {
            // A refresh changes what page one contains. Keeping page two from
            // before the refresh leaves a hole at the seam: one new row pushes
            // the old page-one tail onto page two, but the cached page two starts
            // after it. Every page is refetched after a pull so the walk is
            // contiguous, and page one still caches the result below.
            notificationCacheEpoch.incrementAndGet()
            notificationsCache.clear()
        }
        val key = "notifications:${notificationCacheEpoch.get()}:page:$page"
        if (!forceRefresh) cachedValue(notificationsCache, key)?.let { return Result.success(it) }

        val data = execute(
            GraphQLRequest(
                query = GraphQLQueries.GET_NOTIFICATIONS,
                variables = mapOf(
                    "page" to page,
                    "perPage" to NOTIFICATION_PAGE_SIZE
                )
            ),
            apiService::getNotifications
        ).getOrElse { failure ->
            logInboxFailure(page, forceRefresh, failure)
            return Result.failure(failure)
        }

        // Not `Result.map`. Its transform rethrows what it throws - the trap
        // `mapRequire` documents - and this transform runs *outside*
        // `execute`'s classifiers, so a mapping fault escaped this method as a
        // thrown exception. The view model folds the answer inside a `launch`
        // with no handler, so that fault killed the coroutine with `loading`
        // still true: a skeleton with no error, no retry and nothing in the log.
        // A page that cannot be mapped is a classified failure now.
        val pageResult = try {
            parseNotifications(data)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val failure = AniListException(
                kind = AniListErrorKind.MALFORMED_RESPONSE,
                message = "AniList sent a notification page this version of the app couldn't read. " +
                        "Update AniSequel, or try again in a moment.",
                cause = e
            )
            logInboxFailure(page, forceRefresh, failure)
            return Result.failure(failure)
        }
        storeValue(notificationsCache, key, pageResult)
        return Result.success(pageResult)
    }

    /**
     * One structured line per refused inbox page.
     *
     * Enough to tell the failure categories apart from logcat - the kind, the
     * page, whether the page cache was bypassed - and nothing else: a
     * notification payload carries account names, message bodies and ids, and a
     * log is not a place any of them belongs.
     */
    private fun logInboxFailure(page: Int, forceRefresh: Boolean, failure: Throwable) {
        val kind = (failure as? AniListException)?.kind ?: AniListErrorKind.UNKNOWN
        Log.w(
            INBOX_LOG_TAG,
            "Notification page $page refused: $kind (forceRefresh=$forceRefresh)",
            failure
        )
        DiagnosticsSession.recordWarning(
            "AniList inbox",
            "Notification page $page refused: $kind",
            failure
        )
    }

    override suspend fun getUserFollowers(userId: Int, forceRefresh: Boolean): Result<List<FollowUser>> =
        followList(userId, forceRefresh, followersCache, "followers") { request ->
            execute(request, apiService::getUserFollowers).map { data ->
                data.page?.followers.orEmpty()
            }
        }

    override suspend fun getUserFollowing(userId: Int, forceRefresh: Boolean): Result<List<FollowUser>> =
        followList(userId, forceRefresh, followingCache, "following") { request ->
            execute(request, apiService::getUserFollowing).map { data ->
                data.page?.following.orEmpty()
            }
        }

    private suspend fun followList(
        userId: Int,
        forceRefresh: Boolean,
        cache: ConcurrentHashMap<String, CachedValue<List<FollowUser>>>,
        which: String,
        fetch: suspend (GraphQLRequest) -> Result<List<FollowUser>>
    ): Result<List<FollowUser>> {
        val key = "user:$userId:$which"
        if (!forceRefresh) {
            val memoryEpoch = socialEpoch.get()
            cachedValue(cache, key)?.let { cached ->
                if (socialEpoch.get() == memoryEpoch) return Result.success(cached)
            }
            // A hit on disk keeps its original timestamp in memory, exactly as
            // the overview snapshot does: renewing it on every read would make
            // the TTL a function of how often the screen was opened rather than
            // of how old the answer is.
            val readEpoch = socialEpoch.get()
            val stored = snapshots?.read(
                kind = SNAPSHOT_SOCIAL,
                key = key,
                type = FollowUserList::class.java,
                ttlMillis = listCacheTtlMillis()
            )
            if (stored != null) {
                val accepted = cacheIoLock.withLock {
                    if (socialEpoch.get() != readEpoch) {
                        false
                    } else {
                        synchronized(cacheWriteLock) {
                            cache[key] = CachedValue(stored.value.users, stored.storedAtMillis)
                        }
                        true
                    }
                }
                if (accepted) return Result.success(stored.value.users)
            }
        }

        val query = when (which) {
            "followers" -> GraphQLQueries.GET_USER_FOLLOWERS
            else -> GraphQLQueries.GET_USER_FOLLOWING
        }
        val epoch = socialEpoch.get()
        return fetch(GraphQLRequest(query = query, variables = mapOf("userId" to userId)))
            // Duplicate ids are not hypothetical: AniList has been observed to
            // answer with the same account twice across a page boundary, and
            // the grid keys its rows by id - a duplicate key crashes the lazy
            // list instead of drawing the person once. Keeping the first copy
            // preserves the server's order.
            .map { users -> users.distinctBy { it.id } }
            .onSuccess { users ->
                val storedAt = nowMillis()
                cacheIoLock.withLock {
                    if (socialEpoch.get() != epoch) return@withLock
                    synchronized(cacheWriteLock) { storeValue(cache, key, users, storedAt) }
                    snapshots?.write(
                        kind = SNAPSHOT_SOCIAL,
                        key = key,
                        type = FollowUserList::class.java,
                        value = FollowUserList(users),
                        storedAtMillis = storedAt
                    )
                }
            }
    }

    override suspend fun getMediaFriends(
        mediaId: Int,
        mediaType: String?,
        forceRefresh: Boolean
    ): Result<List<MediaFriend>> {
        val type = mediaType?.uppercase(Locale.ROOT)
        val key = "media:${type ?: UNSPECIFIED_MEDIA_TYPE}:$mediaId:friends"
        if (!forceRefresh) {
            val readEpoch = socialEpoch.get()
            cachedValue(friendsCache, key)?.let { cached ->
                if (socialEpoch.get() == readEpoch) return Result.success(cached)
            }
        }

        val epoch = socialEpoch.get()
        return execute(
            GraphQLRequest(
                query = GraphQLQueries.getMediaFriendsQuery(type),
                variables = buildMap {
                    put("mediaId", mediaId)
                    type?.let { put("type", it) }
                }
            ),
            apiService::getMediaFriends
        ).map { data ->
            // Filtered, mapped and sorted here rather than in the card: the same
            // title opened twice must come back in the same order, and the cached
            // answer is the one the second open reads.
            //
            // `distinctBy` is load-bearing, not tidying: the friends row keys its
            // `LazyRow` on `userId`, and AniList can answer with the same user
            // twice when they hold two entries for one title - a duplicate key
            // crashes the list ("Key was already used") rather than drawing twice.
            data.page?.mediaList.orEmpty()
                .mapNotNull { it.toMediaFriend() }
                .distinctBy { it.userId }
                .sortedForDisplay()
        }.onSuccess { storeSocialValue(friendsCache, key, it, epoch) }
    }

    override suspend fun getActivityReplies(activityId: Int): Result<List<ActivityReply>> =
        getActivityDetail(activityId).map { detail -> detail?.replies.orEmpty() }

    override suspend fun getActivityDetail(activityId: Int): Result<ActivityDetail?> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.GET_ACTIVITY_REPLIES,
                variables = mapOf("activityId" to activityId)
            ),
            apiService::getActivityReplies
        ).map { data ->
            // A member the fragment did not match comes back with no selected
            // fields, and an id that no longer exists as null. Both are an empty
            // thread: the sheet opens and says there are no comments, rather than
            // refusing to open at all.
            data.activity
        }

    override suspend fun getThread(threadId: Int): Result<ThreadNode> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.GET_THREAD,
                variables = mapOf("threadId" to threadId)
            ),
            apiService::getThread
        ).mapRequire { data ->
            data.thread.require("That thread is no longer available on AniList.")
        }

    override suspend fun getThreadComments(
        threadId: Int,
        page: Int
    ): Result<ThreadCommentPage> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.GET_THREAD_COMMENTS,
                variables = mapOf(
                    "threadId" to threadId,
                    "page" to page,
                    "perPage" to THREAD_COMMENTS_PER_PAGE
                )
            ),
            apiService::getThreadComments
        ).mapRequire { data ->
            val payload = data.page
            ThreadCommentPage(
                comments = payload?.threadComments.orEmpty(),
                hasMore = payload?.pageInfo?.hasNextPage == true
            )
        }

    override suspend fun getActivityLikes(activityId: Int): Result<List<FollowUser>> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.GET_ACTIVITY_LIKES,
                variables = mapOf("activityId" to activityId)
            ),
            apiService::getActivityLikes
        ).map { data ->
            // The same reduction as the replies fetch: a member the fragment did
            // not match comes back with no selected fields, and a retired id as
            // null. Both are "nobody to show", not a failure, so the sheet still
            // opens and says so.
            data.activity?.likes.orEmpty()
        }

    override suspend fun getActivityReplyWindow(
        activityId: Int,
        page: Int,
        perPage: Int
    ): Result<ActivityReplyWindow> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.GET_ACTIVITY_REPLY_WINDOW,
                variables = mapOf(
                    "activityId" to activityId,
                    "page" to page,
                    "perPage" to perPage
                )
            ),
            apiService::getActivityReplyWindow
        ).map { data ->
            // A retired activity id answers the aliased `Activity` node as null and
            // the page as an empty window; both read as "no comments", which opens
            // the sheet on an empty thread rather than failing it. The distinct is
            // for the sheet's own `key = { it.id }` on a LazyColumn: duplicate keys
            // crash the list, and a page boundary that shifts under a concurrent
            // post is the one way two copies of one reply can reach a list.
            ActivityReplyWindow(
                replies = data.window?.activityReplies.orEmpty().distinctBy { it.id },
                replyCount = data.activity?.replyCount ?: 0,
                page = page
            )
        }

    override suspend fun getActivityReplyLikers(replyId: Int): Result<List<FollowUser>> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.GET_ACTIVITY_REPLY_LIKERS,
                variables = mapOf("replyId" to replyId)
            ),
            apiService::getActivityReplyLikers
        ).map { data ->
            // The same reduction as the activity's likers: a reply that no longer
            // exists answers null, and that is "nobody to show", not a failure.
            data.reply?.likes.orEmpty()
        }

    override suspend fun toggleActivityLike(activityId: Int): Result<ActivityLikeState> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.TOGGLE_ACTIVITY_LIKE,
                variables = mapOf("activityId" to activityId)
            ),
            apiService::toggleActivityLike
        ).mapRequire { data ->
            val likeable = data.likeable.require("No response from the like mutation")
            ActivityLikeState(
                isLiked = likeable.isLiked == true,
                likeCount = likeable.likeCount ?: 0
            )
        }.onSuccess {
            // The cached feed pages still carry the pre-toggle like state and
            // count. Dropping them is cheaper than patching each page in place,
            // and it is what stops a re-entry showing a like the user has undone.
            // The friends feed caches the same rows under its own keys and has
            // to go with them, or the same activity would disagree with itself
            // depending on which tab was opened second.
            invalidateActivityCaches()
        }

    override suspend fun toggleActivityReplyLike(replyId: Int): Result<ActivityLikeState> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.TOGGLE_REPLY_LIKE,
                variables = mapOf("replyId" to replyId)
            ),
            apiService::toggleActivityReplyLike
        ).mapRequire { data ->
            // The same reduction as the activity toggle: `ToggleLikeV2` answers with a
            // union and nothing else if the member did not match, and a null count is
            // "zero", not a question.
            val likeable = data.likeable.require("No response from the reply like mutation")
            ActivityLikeState(
                isLiked = likeable.isLiked == true,
                likeCount = likeable.likeCount ?: 0
            )
        }
        // No cache to drop, deliberately. The activity toggle clears `activityCache`
        // because the feed rows carry the pre-toggle state. A reply lives only inside
        // the open comment sheet, and that sheet is rebuilt from its own state -
        // clearing the feed here would cost a re-download to fix nothing.

    override suspend fun postActivityReply(activityId: Int, text: String): Result<ActivityReply> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.SAVE_ACTIVITY_REPLY,
                variables = mapOf("activityId" to activityId, "text" to text)
            ),
            apiService::saveActivityReply
        ).mapRequire { it.reply.require("No response from the reply mutation") }
            .onSuccess {
                // The feed's `replyCount` is now one short of the truth, so the
                // same cache drop the like does applies here - on both feeds,
                // which carry the same activity under different keys.
                invalidateActivityCaches()
            }

    override suspend fun postTextActivity(text: String): Result<ProfileActivity> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.SAVE_TEXT_ACTIVITY,
                variables = mapOf("text" to text)
            ),
            apiService::saveTextActivity
        ).mapRequire { it.activity.require("No response from the activity mutation") }
            .onSuccess {
                // The profile feed's first page is now one row short of the truth.
                // The site-wide feed carries the same new post, so its cached pages
                // are dropped too. The friends feed is deliberately left alone: it
                // lists people the viewer follows, and the viewer is not one of them.
                invalidateActivityCaches(clearFollowing = false)
            }

    override suspend fun toggleFollow(
        userId: Int,
        note: String?
    ): Result<FollowRelationship> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.TOGGLE_FOLLOW,
                variables = mapOf(
                    "userId" to userId,
                    "note" to note
                )
            ),
            apiService::toggleFollow
        ).mapRequire { data ->
            val user = data.user.require("No response from the follow mutation")
            user.copy(
                isFollowing = user.isFollowing ?: false,
                isFollower = user.isFollower ?: false
            )
        }.onSuccess {
            // Everything that answers from the old relationship is now stale: the
            // following feed (which lists this person's activity only while the
            // follow holds), the follower/following lists on their profile, the
            // per-title friends lists (which show who among the viewer's friends
            // tracks that title), and the cached overview carrying the old flags.
            // Dropping all of them is cheaper than patching each, and is what
            // stops a re-entry showing a follow the reader just removed or a
            // friends row for someone who is no longer followed.
            cacheIoLock.withLock {
                synchronized(cacheWriteLock) {
                    socialEpoch.incrementAndGet()
                    activityEpoch.incrementAndGet()
                    followingActivityCache.clear()
                    followersCache.clear()
                    followingCache.clear()
                    friendsCache.clear()
                    overviewCache.clear()
                    overviewHtmlRefreshAttempts.clear()
                }
                // The disk tier answers the same read and would otherwise serve
                // the pre-toggle lists back on the next launch, or on a memory
                // miss after this clear.
                snapshots?.removeKind(SNAPSHOT_SOCIAL)
                snapshots?.removeKind(SNAPSHOT_OVERVIEW)
            }
        }

    override suspend fun sendMessage(
        recipientId: Int,
        text: String,
        isPrivate: Boolean
    ): Result<Int> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.SAVE_ACTIVITY_MESSAGE,
                variables = mapOf(
                    "recipientId" to recipientId,
                    "message" to text,
                    "private" to isPrivate
                )
            ),
            apiService::saveActivityMessage
        ).mapRequire { it.message?.id ?: error("No response from the message mutation") }
            .onSuccess {
                // The sent inbox's first page is now one message short of the
                // truth. Dropping the cache is cheaper than patching a page whose
                // window may have moved, and it is what keeps a re-entry from
                // hiding the message that was just sent. The epoch bump makes a
                // sent-page fetch that started before the send a no-op on store.
                cacheIoLock.withLock {
                    synchronized(cacheWriteLock) {
                        sentMessagesEpoch.incrementAndGet()
                        sentMessagesCache.clear()
                    }
                }
            }

    override suspend fun editActivityReply(
        replyId: Int,
        activityId: Int,
        text: String
    ): Result<ActivityReply> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.EDIT_ACTIVITY_REPLY,
                variables = mapOf("id" to replyId, "activityId" to activityId, "text" to text)
            ),
            apiService::saveActivityReply
        ).mapRequire { it.reply.require("No response from the reply mutation") }
        // No cache to drop. A feed page carries the reply's *count*, never its
        // text, and an edit cannot change the count - the same argument
        // `toggleActivityReplyLike` makes for leaving `activityCache` alone.

    override suspend fun deleteActivityReply(replyId: Int): Result<Unit> =
        execute(
            GraphQLRequest(
                query = GraphQLQueries.DELETE_ACTIVITY_REPLY,
                variables = mapOf("id" to replyId)
            ),
            apiService::deleteActivityReply
        ).mapRequire { data ->
            // `deleted` is the server's answer, and it is the only confirmation
            // this mutation gives. It used to be discarded, so a resolver that
            // answered `deleted: false` - an id that had already gone, or a reply
            // the account does not own - still arrived here as a success and the
            // sheet removed a row that was never deleted. The reader then reopened
            // the thread and found the comment back, which reads as a broken
            // Delete rather than as an answer the app ignored.
            if (data.deleted?.deleted != true) {
                throw AniListException(
                    kind = AniListErrorKind.UNKNOWN,
                    message = "AniList did not delete that comment."
                )
            }
        }.onSuccess {
                // The cached pages carry the pre-delete reply count, and unlike a
                // like there is no toggle back: dropping them is cheaper than
                // patching each page in place and is what stops a re-entry
                // showing a count for a comment that no longer exists. Both
                // feeds hold the same activity, so both are dropped.
                invalidateActivityCaches()
            }

    /**
     * One character, for their profile sheet.
     *
     * Cached per id, because a reader walking a cast opens several and AniList allows
     * 30 requests a minute: going back and forth between two characters would
     * otherwise spend the budget on a screen already in hand.
     *
     * The cache key carries the [PersonKind] as well as the id. AniList's `Character`
     * and `Staff` are independent id namespaces - the same argument `MediaCoverKey`
     * makes for `anime/1` versus `manga/1` - so a bare id cache would hand a
     * director's sheet to the character who shares their number.
     */
    override suspend fun getCharacterProfile(characterId: Int): Result<CharacterProfile> {
        cachedCharacter(characterId)?.let { return Result.success(it) }
        return execute(
            GraphQLRequest(
                query = GraphQLQueries.getCharacterProfileQuery(),
                variables = mapOf("id" to characterId)
            ),
            apiService::getCharacterProfile
        ).mapRequire { data ->
            data.character.require("That character is no longer available on AniList.")
                .also {
                    if (personProfileCache.size >= MAX_DETAIL_CACHE_NODES) personProfileCache.clear()
                    personProfileCache[PersonKind.CHARACTER to characterId] = it
                }
        }
    }

    /** One staff member. Cached on the same terms as [getCharacterProfile]. */
    override suspend fun getStaffProfile(staffId: Int): Result<StaffProfile> {
        cachedStaff(staffId)?.let { return Result.success(it) }
        return execute(
            GraphQLRequest(
                query = GraphQLQueries.getStaffProfileQuery(),
                variables = mapOf("id" to staffId)
            ),
            apiService::getStaffProfile
        ).mapRequire { data ->
            data.staff.require("That person is no longer available on AniList.")
                .also {
                    if (personProfileCache.size >= MAX_DETAIL_CACHE_NODES) personProfileCache.clear()
                    personProfileCache[PersonKind.STAFF to staffId] = it
                }
        }
    }

    override suspend fun clearDetailCache() {
        cacheIoLock.withLock {
            synchronized(cacheWriteLock) {
                // Every account-scoped fetch in flight is invalidated by these
                // epoch bumps, so none of them can write the previous session's
                // data back after the maps below are cleared.
                listEpoch.incrementAndGet()
                sessionEpoch.incrementAndGet()
                socialEpoch.incrementAndGet()
                activityEpoch.incrementAndGet()
                detailCache.clear()
                // A profile is public data, but this cache is the size of a cast walk, and
                // the next account opened should not inherit the last one's.
                personProfileCache.clear()
                // The viewer's own profile is the one answer the next launch would read
                // before anything else, so it goes first here - a 30-minute window is a
                // window for the *same* person, not a grace period for the next one.
                viewerCache = null
                // The list is per-person data, so it has to go when the session does.
                // A TTL alone would leave another person's finished list sitting in
                // memory for up to an hour after sign-out.
                listCache.clear()
                mangaPreviewCache.clear()
                // Same reasoning for the profile, and it matters more here: the bio and
                // the favourites are the most identifying thing the app holds about
                // anyone, and a public-profile scan is exactly how someone else's ends
                // up in this process.
                overviewCache.clear()
                overviewHtmlRefreshAttempts.clear()
                // As are the activity feed and the follower lists, which are just as
                // personal and are fetched for other people too. The friends cache is the
                // same data one step further in: it holds which of the viewer's friends
                // have a title on their list, which is friends-only information and must
                // not survive a sign-out - it was simply missed here when it was added.
                activityCache.clear()
                followersCache.clear()
                followingCache.clear()
                friendsCache.clear()
                // One account's favourite flags must not be applied to the next account's
                // cached nodes. They are viewer-scoped data in exactly the same way the list
                // is, and the store that folds them into its nodes outlives this clear.
                _favouriteStates.value = emptyMap()

                // The friends feed and the inbox are viewer-only reads: both resolve from
                // the token rather than from an id in the URL, so unlike every cache
                // above their keys cannot keep two accounts apart on their own. Clearing
                // here is the entire account boundary for them.
                followingActivityCache.clear()
                globalActivityCache.clear()
                // An in-flight sent or received page fetch must not land after
                // this clear; the epochs below make that write a no-op.
                sentMessagesEpoch.incrementAndGet()
                sentMessagesCache.clear()
                receivedMessagesCache.clear()
                // An inbox page request that started before sign-out can finish after
                // this clears the map. The epoch move is what keeps the previous
                // account response from landing under the next account cache key.
                notificationCacheEpoch.incrementAndGet()
                notificationsCache.clear()
            }
            // And the same again for the disk tier. This is the half that outlives
            // the process: without this, signing out would clear what the app is
            // holding and leave the list, the bio, the viewer's record and the
            // progress inside every snapshotted detail node in the cache directory
            // for the next account - and unlike the maps above, nothing about the
            // process ending would ever take them away.
            snapshots?.clear()
        }
    }

    /**
     * One call, every failure classified.
     *
     * Failures used to reach the UI as whatever Retrofit or the socket produced -
     * "HTTP 429 Client Error", "Unable to resolve host", a GraphQL message - and
     * the screen guessed what to offer from the wording. Wording is not a
     * contract, so the classification happens here, once.
     */
    private suspend fun <T : Any> execute(
        request: GraphQLRequest,
        call: suspend (GraphQLRequest) -> GraphQLResponse<T>
    ): Result<T> {
        return try {
            val response = if (isReadOnly(request)) {
                readCoalescer.coalesce(coalescingKey(request)) { call(request) }
            } else {
                call(request)
            }
            response.errors?.firstOrNull()?.let { throw it.toAniListException() }
            // A 200 whose payload is absent *and* whose errors array has nothing to
            // read is AniList answering one of its own GraphQL failures without the
            // reason in the body. Classified MALFORMED_RESPONSE rather than the
            // NOT_FOUND this used to be - that claimed the user or media did not
            // exist, which is a fact about AniList nobody ever stated - and rather
            // than INVALID_REQUEST, which would blame a query AniList did not
            // complain about. The throw is caught below, so callers still get a
            // `Result.failure`; a null payload must never reach a screen as an
            // empty success.
            Result.success(
                response.data ?: throw AniListException(
                    kind = AniListErrorKind.MALFORMED_RESPONSE,
                    message = "AniList sent an empty answer to this request. Try again in a moment."
                )
            )
        } catch (e: HttpException) {
            Result.failure(e.toAniListException())
        } catch (e: AniListException) {
            Result.failure(e)
        } catch (e: IOException) {
            // Every read and write that cannot leave the device lands here, and
            // it is the one place an offline failure is classified - so the
            // app-wide notice is raised exactly once per episode, deduplicated in
            // [SystemNotices]. A screen that has no connection surface of its own
            // (a sheet, a background paging request) would otherwise fail with a
            // dead spinner and no "there is no network".
            SystemNotices.report(SystemNotices.Notice.Offline)
            Result.failure(
                AniListException(
                    kind = AniListErrorKind.OFFLINE,
                    message = "Can't reach AniList. Check your connection and try again.",
                    cause = e
                )
            )
        } catch (e: JsonDataException) {
            // A response we cannot parse is neither an auth problem nor a
            // network blip, and the raw Moshi message is unusable to a reader:
            //
            //   "Expected an int but was WINTER at path
            //    $.data.MediaListCollection.lists[0].entries[1]....node.season"
            //
            // That is what the error screen was showing. It names no field a
            // user knows about and offers no way forward, so it gets a plain
            // sentence here. The cause is kept for logcat.
            Result.failure(
                AniListException(
                    kind = AniListErrorKind.MALFORMED_RESPONSE,
                    message = "AniList sent data this version of the app couldn't read. " +
                            "Update AniSequel, or try again in a moment.",
                    cause = e
                )
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Cancellation must propagate: treating it as failure reports a
            // bogus error and leaves the structured-concurrency tree alive.
            throw e
        } catch (e: Exception) {
            Result.failure(
                AniListException(
                    kind = AniListErrorKind.UNKNOWN,
                    message = e.message ?: "Something went wrong talking to AniList.",
                    cause = e
                )
            )
        }
    }

    /**
     * A node AniList did not send, as the not-found failure the call site names.
     *
     * It throws, so it is only total under [mapRequire]; see that function for
     * what happens - and what used to happen - under a bare `Result.map`.
     */
    private fun <T : Any> T?.require(message: String): T =
        this ?: throw AniListException(AniListErrorKind.NOT_FOUND, message)

    /**
     * [Result.map] for every transform that rejects a null payload through [require].
     *
     * `Result.map` rethrows anything its transform throws - that is its documented
     * contract, and `mapCatching` is the variant that catches - so
     * `data.staff.require(...)` used to leave the repository as a thrown
     * [AniListException] rather than the `Result.failure` it names. The callers
     * fold the result inside a `launch` with no exception handler, so an absent
     * node did not draw the call site's sentence ("That person is no longer
     * available on AniList."); it killed the coroutine that was going to draw
     * anything at all.
     *
     * Only [AniListException] is caught, deliberately: cancellation must still
     * propagate - [execute] rethrows it for the same reason - and a bug in a
     * transform is not an answer from AniList.
     */
    private inline fun <T : Any, R> Result<T>.mapRequire(transform: (T) -> R): Result<R> {
        val value = getOrElse { return Result.failure(it) }
        return try {
            Result.success(transform(value))
        } catch (e: AniListException) {
            Result.failure(e)
        }
    }

    /**
     * Reads only. A mutation must never be shared: collapsing two
     * `SaveMediaListEntry` calls into one would silently drop a write the user
     * asked for.
     *
     * This was `MUTATION_PATTERN.containsMatchIn(...)` with no negation, so it
     * answered `true` for mutations and `false` for queries - exactly backwards.
     * The consequences were both real and both invisible:
     *
     *  - Two concurrent "Add to Planning" taps collapsed into one write, and the
     *    second entry the user asked for was silently never saved.
     *  - Reads were never coalesced at all, so the whole feature - and the
     *    request budget it exists to protect - was doing nothing.
     */
    private fun isReadOnly(request: GraphQLRequest): Boolean =
        !MUTATION_PATTERN.containsMatchIn(request.query)

    /**
     * The cache key.
     *
     * Variables are part of it because the list and detail queries share an
     * operation name shape but not their arguments; coalescing them would hand
     * one user's request another's response.
     */
    private fun coalescingKey(request: GraphQLRequest): String =
        buildString {
            append(request.query)
            append('|')
            // Sorted so two logically identical variable maps always produce the
            // same key regardless of insertion order.
            request.variables.entries.sortedBy { it.key }.forEach { (key, value) ->
                append(key).append('=').append(value).append(';')
            }
            // A mutation clears every list-derived cache and bumps the epoch. A
            // read issued after it must not join a pre-mutation request still in
            // flight, or it would be handed the stale collection and store it
            // under the new epoch. The epoch is part of the key for every read
            // (detail and overview too) because each of them can carry a list
            // entry that the invalidation just removed.
            append("|epoch=").append(listEpoch.get())
        }

    /**
     * Classifies a failed HTTP call, reading the reason out of the body.
     *
     * AniList answers a rejected token with HTTP 400 and
     * `{"errors":[{"message":"Invalid token","status":400}]}` - the same status
     * it uses for a malformed query. Retrofit discards that body before the
     * repository ever sees it, so it is read here; without it every dead session
     * looked like an unknown error and the dashboard offered a Retry button that
     * could never succeed instead of "Sign in again".
     */
    private fun HttpException.toAniListException(): AniListException =
        aniListHttpError(
            code = code(),
            retryAfterSeconds = response()?.headers()?.get("Retry-After")?.toIntOrNull(),
            cause = this,
            reportedError = parseAniListErrorBody(
                response()?.errorBody()?.readCapped()
            )?.errors?.firstOrNull()
        )
}

/**
 * One activity response reduced to the rows the feed can draw, and the honest
 * answer about whether another page exists.
 *
 * Shared by the profile feed and the friends feed: the two queries select the
 * same fragments and differ only in *whose* activities the server picks, so the
 * filtering and the pagination rule have to be identical or the two tabs would
 * end at different rows for the same account.
 *
 * `isUnrecognised` is the union member this feed does not render. The query asks
 * for list updates and text posts, but the filter is a `type_in` argument, not a
 * guarantee, and anything else arriving here parses into an activity with no
 * media, status or text. Dropping those means a blank card is never rendered; a
 * text post has no media by definition, so it must not be caught by the media
 * check.
 *
 * `hasNextPage` is AniList's own answer first, because the filtering above is
 * exactly why a page's row count cannot be trusted as "is this the end". The
 * fallback only exists for a response that did not carry `pageInfo` at all, and
 * it asks the unfiltered count so it stays as honest as it can be.
 */
private fun parseActivityFeed(data: ActivityFeedData): UserActivityPage {
    val raw = data.page?.activities.orEmpty()
    val activities = raw.filterNot { it.isUnrecognised || (!it.isTextPost && it.media == null) }
    val hasMore = data.page?.pageInfo?.hasNextPage ?: (raw.size >= ACTIVITY_PAGE_SIZE)
    return UserActivityPage(activities = activities, hasMore = hasMore)
}

/**
 * Sent messages as a page of drawable rows.
 *
 * A message whose body is gone - deleted on the site while its activity row
 * survived - is dropped rather than drawn as an empty bubble, the same rule the
 * activity feed applies to union members it cannot render. `hasMore` keeps the
 * feed's two-tier rule: the server's answer first, the unfiltered row count only
 * when the response carried no `pageInfo`.
 */
private fun parseSentMessages(data: SentMessagesData): UserMessagesPage {
    val raw = data.page?.activities.orEmpty()
    val messages = raw.filter { it.hasBody }
    val hasMore = data.page?.pageInfo?.hasNextPage ?: (raw.size >= MESSAGE_PAGE_SIZE)
    return UserMessagesPage(messages = messages, hasMore = hasMore)
}

/**
 * Received messages, unwrapped from their notifications.
 *
 * `ActivityMessageNotification` embeds the whole `MessageActivity` under
 * `message`, so the row the inbox draws is that field, not the notification.
 * A notification with no message (a retired activity, or a member the fragment
 * did not match) is dropped for the same reason as above. The count for the
 * pagination fallback is the raw *notification* count - the only number this
 * response actually carries.
 */
private fun parseReceivedMessages(data: ReceivedMessagesData): UserMessagesPage {
    val raw = data.page?.notifications.orEmpty()
    val messages = raw
        .asSequence()
        .filterNot { it.isUnrecognised }
        .mapNotNull { notification ->
            val message = notification.message ?: return@mapNotNull null
            // The notification's own timestamp is the fallback, and it is not
            // cosmetic. `ActivityMessageNotification.createdAt` and the embedded
            // `MessageActivity.createdAt` are the same moment in practice, but only
            // one of them is guaranteed - and a received row with a null time sorted
            // to the bottom of the merged inbox (behind every sent message, however
            // old) and printed no age at all. The notification is the envelope, so
            // its timestamp is the honest stand-in for the envelope's contents.
            if (message.createdAt == null && notification.createdAt != null) {
                message.copy(createdAt = notification.createdAt)
            } else {
                message
            }
        }
        .filter { it.hasBody }
        .toList()
    val hasMore = data.page?.pageInfo?.hasNextPage ?: (raw.size >= MESSAGE_PAGE_SIZE)
    return UserMessagesPage(messages = messages, hasMore = hasMore)
}

/**
 * The notification inbox page, mapped and de-duplicated.
 *
 * Duplicate ids are possible when a notification targets content that moved
 * between pages while the reader was scrolling, and AniList has been seen to
 * repeat a row at a page boundary. The first occurrence after the newest-first
 * sort wins; a second copy must not become a second card, and must not be able
 * to restore an unread dot after its twin was opened.
 *
 * The sort is defensive rather than structural: AniList sends newest first, but
 * the id watermark that backs the local read state assumes descending ids, and
 * one unsorted response would make every older row look new again. A missing
 * timestamp sorts last within its id order instead of crashing the page.
 */
internal fun parseNotifications(data: NotificationsData): NotificationPage {
    val raw = data.page?.notifications.orEmpty()
    val notifications = raw
        .asSequence()
        .mapNotNull { it.toInboxNotification() }
        .sortedWith(
            compareByDescending<InboxNotification> { it.createdAt ?: 0 }
                .thenByDescending { it.id }
        )
        .distinctBy { it.id }
        .toList()
    val hasMore = data.page?.pageInfo?.hasNextPage ?: (raw.size >= NOTIFICATION_PAGE_SIZE)
    return NotificationPage(
        notifications = notifications,
        hasMore = hasMore,
        serverUnreadCount = data.viewer?.unreadNotificationCount
    )
}

/**
 * One union member, or null when the payload has no id at all.
 *
 * An id is the only safe identity for the local read state: a member without
 * one cannot be marked read or de-duplicated, so dropping it is better than
 * drawing a row that comes back unread forever.
 *
 * That null is not a hole this build can close by asking. `NotificationUnion`
 * has no common interface, so a member with no `... on <Type>` fragment in
 * `GET_NOTIFICATIONS` answers `__typename` alone - there is no field to select
 * an id from. Every documented member has a fragment, which is why a new type
 * shows up as [UnknownNotification] only when its id is somehow present, and
 * anything else is a genuinely unaddressable row. Keep the fragments complete;
 * widening the id selection is not possible.
 */
internal fun NotificationNode.toInboxNotification(): InboxNotification? {
    val notificationId = id ?: return null
    if (notificationId <= 0) return null
    val kind = type.toNotificationKind() ?: typename.toTypenameKind()
    val actor = user?.toNotificationActor()
    val mediaValue = media?.toNotificationMedia()

    return when {
        typename == "AiringNotification" || kind == NotificationKind.AIRING ->
            AiringNotification(
                id = notificationId,
                createdAt = createdAt,
                episode = episode,
                media = mediaValue,
                contexts = contexts.orEmpty(),
                animeId = animeId
            )

        kind in FOLLOW_KINDS || typename in FOLLOW_TYPENAMES ->
            FollowNotification(
                id = notificationId,
                createdAt = createdAt,
                actor = actor,
                context = context,
                kind = kind ?: NotificationKind.FOLLOWING,
                userId = userId,
                note = note,
                pending = pending
            )

        typename == "ActivityMessageNotification" || kind == NotificationKind.ACTIVITY_MESSAGE ->
            MessageNotification(
                id = notificationId,
                createdAt = createdAt,
                actor = actor,
                activityId = activityId ?: message?.id,
                peerId = actor?.id ?: message?.messengerId,
                peerName = actor?.name ?: message?.messenger?.name,
                body = message?.message,
                context = context
            )

        typename == "StaffSubmissionUpdateNotification" ||
            kind == NotificationKind.STAFF_SUBMISSION_UPDATE ->
            StaffSubmissionNotification(
                id = notificationId,
                createdAt = createdAt,
                actor = staff?.toNotificationActor("Staff"),
                staffId = staff?.id,
                status = status,
                notes = notes,
                contexts = contexts.orEmpty()
            )

        typename == "CharacterSubmissionUpdateNotification" ||
            kind == NotificationKind.CHARACTER_SUBMISSION_UPDATE ->
            CharacterSubmissionNotification(
                id = notificationId,
                createdAt = createdAt,
                actor = character?.toNotificationActor("Character"),
                characterId = character?.id,
                status = status,
                notes = notes,
                contexts = contexts.orEmpty()
            )

        kind == NotificationKind.MEDIA_SUBMISSION_UPDATE ||
            typename == "MediaSubmissionUpdateNotification" ->
            SubmissionNotification(
                id = notificationId,
                createdAt = createdAt,
                media = mediaValue,
                submittedTitle = submittedTitle,
                status = status,
                notes = notes,
                contexts = contexts.orEmpty()
            )

        kind in MEDIA_CHANGE_KINDS || typename in MEDIA_CHANGE_TYPENAMES ->
            MediaUpdateNotification(
                id = notificationId,
                kind = kind ?: NotificationKind.MEDIA_DATA_CHANGE,
                createdAt = createdAt,
                media = mediaValue,
                reason = reason,
                deletedTitles = deletedMediaTitles.orEmpty() + listOfNotNull(deletedMediaTitle),
                context = context
            )

        (kind != null && kind.isThreadKind()) || typename in THREAD_TYPENAMES ->
            ThreadNotification(
                id = notificationId,
                kind = kind ?: NotificationKind.THREAD_COMMENT_REPLY,
                createdAt = createdAt,
                actor = actor,
                thread = thread?.let { NotificationThread(it.id, it.title, it.siteUrl) },
                comment = comment?.let {
                    NotificationComment(
                        id = it.id,
                        text = it.comment,
                        url = it.siteUrl,
                        createdAt = it.createdAt,
                        author = it.user?.toNotificationActor()
                    )
                },
                context = context,
                commentId = comment?.id ?: commentId
            )

        (kind != null && kind.isActivityKind()) || typename in ACTIVITY_TYPENAMES ->
            ActivityNotification(
                id = notificationId,
                kind = kind ?: NotificationKind.ACTIVITY_LIKE,
                createdAt = createdAt,
                actor = actor,
                activityId = activityId ?: activity?.id,
                context = context,
                activityText = activity?.text,
                activityUrl = activity?.siteUrl,
                media = mediaValue ?: activity?.media?.toNotificationMedia()
            )

        else -> UnknownNotification(
            id = notificationId,
            createdAt = createdAt,
            typename = typename,
            type = type,
            context = context
        )
    }
}

private fun FollowUser.toNotificationActor() = NotificationActor(
    id = id,
    name = name,
    avatarUrl = avatar?.large ?: avatar?.medium
)

/**
 * A staff or character submission's subject, as a display actor.
 *
 * The submission members have no `user`: the person in the row is the entry that
 * was submitted, and there is no display name on the notification itself. The
 * card draws [NotificationActor] faces, so this is the one shape both display
 * paths understand. A name the server withheld falls back to the entry kind
 * rather than to the word "Unknown", which the shared [PersonName] would say.
 */
private fun NotificationPersonNode.toNotificationActor(fallbackName: String) = NotificationActor(
    id = id,
    name = name?.full?.takeIf(String::isNotBlank)
        ?: name?.native?.takeIf(String::isNotBlank)
        ?: name?.alternative?.firstOrNull { it.isNotBlank() }
        ?: fallbackName,
    avatarUrl = image?.large ?: image?.medium
)

private val FOLLOW_KINDS = setOf(
    NotificationKind.FOLLOWING,
    NotificationKind.FOLLOW_REQUEST,
    NotificationKind.FOLLOW_REQUEST_ACCEPTED
)

private val FOLLOW_TYPENAMES = setOf(
    "FollowingNotification",
    "FollowRequestNotification",
    "FollowRequestAcceptedNotification"
)

private val ACTIVITY_TYPENAMES = setOf(
    "ActivityLikeNotification",
    "ActivityReplyNotification",
    "ActivityReplySubscribedNotification",
    "ActivityReplyLikeNotification",
    "ActivityMentionNotification"
)

private val THREAD_TYPENAMES = setOf(
    "ThreadLikeNotification",
    "ThreadCommentReplyNotification",
    "ThreadCommentSubscribedNotification",
    "ThreadCommentMentionNotification",
    "ThreadCommentLikeNotification"
)

private val MEDIA_CHANGE_TYPENAMES = setOf(
    "RelatedMediaAdditionNotification",
    "MediaDataChangeNotification",
    "MediaMergeNotification",
    "MediaDeletionNotification"
)

private val MEDIA_CHANGE_KINDS = setOf(
    NotificationKind.RELATED_MEDIA_ADDITION,
    NotificationKind.MEDIA_DATA_CHANGE,
    NotificationKind.MEDIA_MERGE,
    NotificationKind.MEDIA_DELETION
)

private fun NotificationKind.isThreadKind(): Boolean = when (this) {
    NotificationKind.THREAD_LIKE,
    NotificationKind.THREAD_COMMENT_LIKE,
    NotificationKind.THREAD_COMMENT_REPLY,
    NotificationKind.THREAD_COMMENT_SUBSCRIBED,
    NotificationKind.THREAD_COMMENT_MENTION -> true
    else -> false
}

private fun NotificationKind.isActivityKind(): Boolean = when (this) {
    NotificationKind.ACTIVITY_LIKE,
    NotificationKind.ACTIVITY_REPLY,
    NotificationKind.ACTIVITY_REPLY_LIKE,
    NotificationKind.ACTIVITY_REPLY_SUBSCRIBED,
    NotificationKind.ACTIVITY_MENTION -> true
    else -> false
}

/**
 * The NotificationType enum as a kind.
 *
 * The wire type field is the stable half of the pair: the typename names the
 * selection set and is always present here, but a proxy or a future member can
 * omit it, and the enum still says what happened. Unknown strings stay null so
 * the caller can fall back to the typename or the unknown row.
 */
private fun String?.toNotificationKind(): NotificationKind? = when (this?.uppercase(Locale.ROOT)) {
    "AIRING" -> NotificationKind.AIRING
    "ACTIVITY_LIKE" -> NotificationKind.ACTIVITY_LIKE
    "ACTIVITY_REPLY" -> NotificationKind.ACTIVITY_REPLY
    "ACTIVITY_REPLY_LIKE" -> NotificationKind.ACTIVITY_REPLY_LIKE
    "ACTIVITY_REPLY_SUBSCRIBED" -> NotificationKind.ACTIVITY_REPLY_SUBSCRIBED
    "ACTIVITY_MENTION" -> NotificationKind.ACTIVITY_MENTION
    "ACTIVITY_MESSAGE" -> NotificationKind.ACTIVITY_MESSAGE
    "THREAD_COMMENT_REPLY" -> NotificationKind.THREAD_COMMENT_REPLY
    // The wire enum is THREAD_SUBSCRIBED, not THREAD_COMMENT_SUBSCRIBED: the
    // object is `ThreadCommentSubscribedNotification` but its `type` is the
    // shorter name. The longer one is kept as an alias for a payload captured
    // under the old assumption - dropping it would turn those rows into the
    // unknown fallback.
    "THREAD_SUBSCRIBED" -> NotificationKind.THREAD_COMMENT_SUBSCRIBED
    "THREAD_COMMENT_SUBSCRIBED" -> NotificationKind.THREAD_COMMENT_SUBSCRIBED
    "THREAD_COMMENT_MENTION" -> NotificationKind.THREAD_COMMENT_MENTION
    "THREAD_LIKE" -> NotificationKind.THREAD_LIKE
    "THREAD_COMMENT_LIKE" -> NotificationKind.THREAD_COMMENT_LIKE
    "FOLLOWING" -> NotificationKind.FOLLOWING
    "FOLLOW_REQUEST" -> NotificationKind.FOLLOW_REQUEST
    "FOLLOW_REQUEST_ACCEPTED" -> NotificationKind.FOLLOW_REQUEST_ACCEPTED
    "RELATED_MEDIA_ADDITION" -> NotificationKind.RELATED_MEDIA_ADDITION
    "MEDIA_DATA_CHANGE" -> NotificationKind.MEDIA_DATA_CHANGE
    "MEDIA_MERGE" -> NotificationKind.MEDIA_MERGE
    "MEDIA_DELETION" -> NotificationKind.MEDIA_DELETION
    "MEDIA_SUBMISSION_UPDATE" -> NotificationKind.MEDIA_SUBMISSION_UPDATE
    "STAFF_SUBMISSION_UPDATE" -> NotificationKind.STAFF_SUBMISSION_UPDATE
    "CHARACTER_SUBMISSION_UPDATE" -> NotificationKind.CHARACTER_SUBMISSION_UPDATE
    else -> null
}

private fun String?.toTypenameKind(): NotificationKind? = when (this) {
    "AiringNotification" -> NotificationKind.AIRING
    "FollowingNotification" -> NotificationKind.FOLLOWING
    "FollowRequestNotification" -> NotificationKind.FOLLOW_REQUEST
    "FollowRequestAcceptedNotification" -> NotificationKind.FOLLOW_REQUEST_ACCEPTED
    "ActivityLikeNotification" -> NotificationKind.ACTIVITY_LIKE
    "ActivityReplyNotification" -> NotificationKind.ACTIVITY_REPLY
    "ActivityReplyLikeNotification" -> NotificationKind.ACTIVITY_REPLY_LIKE
    "ActivityReplySubscribedNotification" -> NotificationKind.ACTIVITY_REPLY_SUBSCRIBED
    "ActivityMentionNotification" -> NotificationKind.ACTIVITY_MENTION
    "ActivityMessageNotification" -> NotificationKind.ACTIVITY_MESSAGE
    "ThreadCommentReplyNotification" -> NotificationKind.THREAD_COMMENT_REPLY
    "ThreadCommentSubscribedNotification" -> NotificationKind.THREAD_COMMENT_SUBSCRIBED
    "ThreadCommentMentionNotification" -> NotificationKind.THREAD_COMMENT_MENTION
    "ThreadLikeNotification" -> NotificationKind.THREAD_LIKE
    "ThreadCommentLikeNotification" -> NotificationKind.THREAD_COMMENT_LIKE
    "RelatedMediaAdditionNotification" -> NotificationKind.RELATED_MEDIA_ADDITION
    "MediaDataChangeNotification" -> NotificationKind.MEDIA_DATA_CHANGE
    "MediaMergeNotification" -> NotificationKind.MEDIA_MERGE
    "MediaDeletionNotification" -> NotificationKind.MEDIA_DELETION
    "MediaSubmissionUpdateNotification" -> NotificationKind.MEDIA_SUBMISSION_UPDATE
    "StaffSubmissionUpdateNotification" -> NotificationKind.STAFF_SUBMISSION_UPDATE
    "CharacterSubmissionUpdateNotification" -> NotificationKind.CHARACTER_SUBMISSION_UPDATE
    else -> null
}

private fun MediaNode.toNotificationMedia(): NotificationMedia? {
    val display = title?.let {
        it.english?.takeIf(String::isNotBlank)
            ?: it.romaji?.takeIf(String::isNotBlank)
            ?: it.native?.takeIf(String::isNotBlank)
    }
    return NotificationMedia(
        id = id,
        title = display,
        coverUrl = coverImage?.bestUrl,
        type = type
    )
}

/**
 * The variables for [GraphQLQueries.SAVE_MEDIA_LIST_ENTRY].
 *
 * Top-level and `internal` rather than a private member, so the one rule it
 * encodes - which arguments may be absent - is testable. That rule is not a
 * style choice: AniList's own input validator rejects an explicit null for all
 * three numeric arguments, and the failure is a write that never happens.
 *
 * ## Why every field is sent, except the one that is not
 *
 * The editor's Save is a whole snapshot of the form, so an omitted value would be
 * an edit the user made and the server never heard about - a cleared finish date
 * that reappears, or a private toggle that springs back. That part is deliberate.
 *
 * `progress`, `score` and `progressVolumes` are the exception, and they were the
 * bug: sent as null, AniList answers **HTTP 400** with
 *
 *     "errors": [{"validation": {"progressVolumes":
 *                  ["The progress volumes must be an integer."]}}]
 *
 * and no part of the entry is saved. Verified against the live API:
 * `progressVolumes: 0` validates, `progressVolumes: null` does not, and omitting
 * the argument entirely validates too.
 *
 *  - **progress and score default to 0 rather than null.** The form always shows
 *    a value for both, so an untouched control means zero episodes and no score,
 *    and sending that is the snapshot the button promises.
 *  - **progressVolumes is omitted when there is none.** The form has no volume
 *    control: a manga's loaded value is carried through untouched, and an anime
 *    (where AniList answers null, not 0) leaves the argument off - which keeps
 *    the server's value. Sending it as null made every save on an *anime* fail,
 *    because an anime entry has no volume count at all.
 *
 * The dates are always sent, and that is the one place a null is meaningful:
 * it is how AniList clears a date, and the row's X depends on it.
 *
 * The private flag is sent as a boolean, never as null. It is not a *clearing*
 * control the way the dates are - the toggle always holds a value the user can
 * see and change - so an unset flag is an entry that is not private, and `false`
 * is the truth about it. The editor cannot actually build a null here
 * (`EntryDraft.isPrivate` is a plain `Boolean`), but this function is the thing
 * that encodes which arguments may be absent, and an explicit null for a boolean
 * argument is the same class of 400 that used to drop every anime save. Defaulting
 * it here means the next caller cannot reintroduce that by forgetting the field.
 */
internal fun MediaEntryEdit.toSaveVariables(): Map<String, Any?> = buildMap {
    put("mediaId", mediaId)
    put("status", status)
    put("progress", progress ?: 0)
    progressVolumes?.let { put("progressVolumes", it) }
    put("score", score ?: 0.0)
    put("startedAt", startedAt?.toVariables())
    put("completedAt", completedAt?.toVariables())
    put("private", isPrivate ?: false)
    // Omitted rather than sent as null when the caller does not edit notes: a null
    // argument is a no-op on AniList, while "" is the explicit clear the editor's
    // empty field means.
    notes?.let { put("notes", it) }
}

/**
 * A [FuzzyDate] as the `FuzzyDateInput` object AniList expects, or null.
 *
 * A null field inside is deliberate: AniList's input type has three nullable
 * integers, and a year with no day is a real date to it - the same partial date
 * `FuzzyDate` already models on the read side.
 *
 * Plain maps rather than the `FuzzyDate` model itself: these travel through the
 * generic `Map<String, Any?>` variable bag, whose value adapter is the
 * runtime-type one, and a hand-built map of primitives is the one shape Moshi
 * serialises without having to resolve a second adapter mid-request.
 */
internal fun FuzzyDate.toVariables(): Map<String, Int?> = mapOf(
    "year" to year,
    "month" to month,
    "day" to day
)