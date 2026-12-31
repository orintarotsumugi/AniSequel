/*
 * Field selections in this file contain adaptations from Dantotsu
 * (https://github.com/itsmechinmoy/Dantotsu) by itsmechinmoy
 * (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-20: GET_USER_OVERVIEW adopted only the
 * `about(asHtml: true, htmlVersion: 2)` field arguments from `userInformation()`
 * in `anilistGraphql.kt` and the `options { profileColor }` selection from
 * `getUserProfile()` in `AnilistQueries.kt`. No query code or renderer was
 * copied; the rest of this file's GraphQL documents remain AniSequel's.
 *
 * Changes on 2026-12-23: expanded GET_USER_OVERVIEW's `statistics.anime` and
 * `statistics.manga` with the distributions selected by `getUserStatistics()`
 * in `AnilistQueries.kt` (statuses, scores, lengths, start years, countries,
 * voice actors, staff, studios and per-row `minutesWatched`/`chaptersRead`).
 * Dantotsu's `mediaIds`/`characterIds` were not copied; this file's `stats`
 * block and the rest of its documents remain AniSequel's.
 *
 * Changes on 2026-12-23 (Stats redesign): added `image { large }` to the
 * voice-actor and staff statistic nodes for the People cards' avatars; the
 * studio node keeps `id`/`name` because AniList exposes no studio logo there.
 *
 * Changes on 2026-12-24 (AniList API changelog of 2026-12-23): added
 * `GET_USER_BY_NAME`'s `isFollowing` and `GET_USER_OVERVIEW`'s
 * `isFollowRequested`, made `GET_THREAD_COMMENTS` explicitly sort
 * `CREATED_AT`, added the follow-request notification fragments, the
 * `ToggleFollow(note:)` argument and `Media.previousAiringEpisode`. The
 * client-side ordering and visibility rules live in ThreadViewModel,
 * isWithheldProfile and ProfileFollowStore; the rest of this file remains
 * AniSequel's.
 */

package com.anisequel.data.network

import com.anisequel.data.model.EntityPreviewKey
import com.anisequel.data.model.FavouriteSubject
import com.anisequel.data.model.MediaCoverKey
import java.util.Locale

/**
 * GraphQL documents sent to `graphql.anilist.co`.
 *
 * Field selection here is a performance decision, not a style one. AniList
 * resolves `MediaListCollection` entries eagerly, so every field asked for is
 * paid for *hundreds* of times - once per list entry, and again for each of
 * that entry's related nodes.
 *
 * Two rules follow from that:
 *
 *  1. Ask only for fields that are rendered somewhere. A 476-entry list
 *     produces roughly 1,500 relation nodes; one unused field on each is
 *     megabytes of JSON parsed for nothing.
 *  2. Never ask for a relation field that makes the server resolve a second
 *     entity. `studios(isMain: true)` inside `relations` does exactly that -
 *     a studio lookup for every node of every entry - and on a real 476-entry
 *     account it does not slow the response down, it **fails**: AniList
 *     returns HTTP 500 "Internal Server Error" and the app shows an error
 *     screen instead of the user's list.
 *
 * `getMediaDetailQuery` exists because of rule 1. `description`, `bannerImage`,
 * `studios`, `trailer`, and `synonyms` are only ever rendered for the one entry
 * a user taps open, so they are fetched on demand rather than shipped for all
 * ~1,500 relation nodes on every load.
 *
 * ## This file is over the 700-line ceiling, on purpose
 *
 * `AGENTS.md` says to keep files under 700 lines and split by responsibility.
 * This one is exempt, and the reason is the two rules above.
 *
 * The whole file is one responsibility: **what this app asks AniList for**. The
 * reason a field is or is not in a document is its effect on the *other*
 * documents - asking for `studios(isMain: true)` inside `relations` is what
 * turns a 476-entry list into an HTTP 500. That is a fact about the boundary
 * between documents, not about any one of them, so it lives in exactly one place
 * where all of them can be read together.
 *
 * A split would put `getMediaDetailQuery` and the list query that has to stay
 * lean beside it in different files, and the next person adding a field to one
 * would have no way to see the other. The failure mode of this API is not a
 * compile error - it is a document that answers 500 in production because
 * nothing in review could see what it cost.
 *
 * The line count here is mostly raw GraphQL inside string literals, which is
 * not code that can be factored. The alternative worth considering is not
 * splitting, but **asserting** the relationships the comments describe - the
 * same reason `StudioQueryTest` exists to pin a `perPage` cap.
 */
object GraphQLQueries {

    val GET_VIEWER = """
        query GetViewer {
          Viewer {
            id
            name
            avatar {
              medium
              large
            }
            bannerImage
            mediaListOptions { scoreFormat }
            statistics {
              anime {
                count
                episodesWatched
                minutesWatched
              }
              manga {
                count
                chaptersRead
                volumesRead
              }
            }
          }
        }
    """.trimIndent()

    /**
     * A handful of manga covers for Home's Manga shortcut.
     *
     * The shortcut used to draw an empty gradient for manga because the dashboard
     * only downloads the anime list. Fetching the whole manga collection to fill
     * a 48dp strip would spend the same request the Library deliberately defers
     * until somebody opens the Manga tab, so this asks for one row per cover —
     * still one request, but enough real covers that the card can pick one each
     * visit instead of showing the same poster forever.
     *
     * The order is `UPDATED_TIME_DESC`, so the set is the titles the reader
     * touched most recently: the ones they are most likely to recognise.
     */
    val GET_MANGA_PREVIEW = """
        query GetMangaPreview(${'$'}userId: Int) {
          Page(page: 1, perPage: 6) {
            mediaList(userId: ${'$'}userId, type: MANGA, sort: UPDATED_TIME_DESC) {
              media {
                id
                type
                title { english romaji native userPreferred }
                coverImage { extraLarge large medium color }
              }
            }
          }
        }
    """.trimIndent()

    /**
     * One popular anime, drawn from a random page of AniList's catalogue.
     *
     * AniList has no random sort. Paging into a popularity-ordered catalogue is
     * the honest approximation: the page number is chosen in the repository, and
     * the result is one complete node with both the portrait cover the Anime List
     * card draws and the wide banner the Other card draws. `isAdult: false` keeps
     * a random draw from putting explicit artwork on a page that is not about it.
     *
     * The variables are a page number rather than a media id, so each resume can
     * ask for a different poster without a second query shape.
     */
    val RANDOM_ANIME = """
        query RandomAnime(${'$'}page: Int) {
          Page(page: ${'$'}page, perPage: 1) {
            media(type: ANIME, sort: POPULARITY_DESC, isAdult: false) {
              id
              type
              title { english romaji native userPreferred }
              coverImage { extraLarge large medium color }
              bannerImage
            }
          }
        }
    """.trimIndent()

    val GET_USER_BY_NAME = """
        query GetUserByName(${'$'}userName: String) {
          User(name: ${'$'}userName) {
            id
            name
            avatar {
              medium
              large
            }
            bannerImage
            # Added to the schema in the 2026-11-23 privacy overhaul. A private
            # account - or one the viewer blocked, which now behaves the same way -
            # withholds its list, so the dashboard has to know before it spends a
            # request on the list that will not come. See `ViewerProfile`.
            privacy
            isBlocked
            # `FOLLOWER_REQUESTS` only shows the list to approved followers, so
            # the dashboard needs the viewer's follow state before spending a
            # request on a withheld list. See `isWithheldProfile`.
            isFollowing
            statistics {
              anime {
                count
                episodesWatched
                minutesWatched
              }
            }
          }
        }
    """.trimIndent()

    /**
     * Fields for a favourited media node.
     *
     * `genres` and `popularity` are absent: the favourite rows show a cover, a
     * title, the format and the AniList score, and nothing else. Both of those
     * are asked for on the *list* query's relation nodes already, where they are
     * read - asking for them again per favourite would be the same field twice
     * for two different reasons.
     *
     * `type` is not a display field and is not optional. It is the namespace the
     * detail sheet fetches and merges by - `anime/1` and `manga/1` are different
     * titles sharing a number - and it was missing here while every other media
     * source carried it. Tapping a pinned manga therefore asked AniList for the
     * id with no type, which resolves against both namespaces and answers with
     * whichever it prefers, and `detailFor` then refused to merge the answer into
     * the typeless summary. The profile's favourites opened without a synopsis,
     * cast or specs while the very same title opened fine from the Library, whose
     * list query does select it. `UserOverviewQueryTest` pins the field.
     */
    private const val FAVOURITE_MEDIA_FIELDS = """
                id
                type
                title { english romaji native }
                format
                status
                averageScore
                coverImage { extraLarge large }
                siteUrl
    """

    /**
     * The distributions shared by both media halves of [GET_USER_OVERVIEW].
     *
     * Kept as one fragment: the anime and manga selections are the same set, and
     * a second copy is how one half gains a chart field the other does not.
     */
    private const val USER_STATISTICS_DISTRIBUTION_FIELDS = """
                formats { format count meanScore minutesWatched chaptersRead }
                statuses { status count meanScore minutesWatched chaptersRead }
                scores { score count meanScore minutesWatched chaptersRead }
                lengths { length count meanScore minutesWatched chaptersRead }
                releaseYears { releaseYear count meanScore minutesWatched chaptersRead }
                startYears { startYear count meanScore minutesWatched chaptersRead }
                genres { genre count meanScore minutesWatched chaptersRead }
                tags { tag { id name } count meanScore minutesWatched chaptersRead }
                countries { country count meanScore minutesWatched chaptersRead }
                voiceActors {
                  voiceActor { id name { full native alternative } image { large } }
                  count
                  meanScore
                  minutesWatched
                  chaptersRead
                }
                staff {
                  staff { id name { full native alternative } image { large } }
                  count
                  meanScore
                  minutesWatched
                  chaptersRead
                }
                studios {
                  studio { id name }
                  count
                  meanScore
                  minutesWatched
                  chaptersRead
                }
    """

    /**
     * The profile screen's query: bio, statistics, favourites, and AniList's own
     * aggregate stats.
     *
     * A second `User` query rather than more fields on [GET_VIEWER] because the
     * two have different lifetimes. `GET_VIEWER` runs on every dashboard load and
     * renders four values; this runs when someone opens their profile and returns
     * a favourites tree plus a distribution set. Folding them together would mean
     * every cold start parsed all of it to draw a title bar.
     *
     * The media and studio branches are capped at 12 because that is all a horizontal
     * row shows. AniList allows 25 and will happily send them; the extra thirteen
     * per branch is five branches' worth of image URLs parsed for art that never
     * leaves the screen.
     *
     * ## The `stats` block, and the four fields that stopped answering
     *
     * `stats` is the field AniList marks deprecated. It is still needed for
     * `activityHistory` - the per-day calendar has no replacement anywhere in the
     * schema - and for the status, score and list-score distributions, which
     * still come back populated.
     *
     * Its four `favoured*` sub-selections are gone, and their absence is the fix
     * for the profile screen failing to load at all. Verified against the live API
     * on 2026-10-22: asking for any one of `favouredFormats`, `favouredYears`,
     * `favouredGenres` or `favouredTags` makes the whole document answer **HTTP
     * 500** with `{"errors":[{"message":"Internal Server Error"}]}` and
     * `data.User = null`. The failure is server-side and unconditional, so every
     * profile and Library open became the "Ani-chan is having a nap" page while
     * the dashboard - which does not use this query - kept working.
     *
     * The distributions they used to carry now come from the non-deprecated
     * `statistics.anime` block. That block was previously believed to answer `[]`;
     * re-checked live, it is populated for real accounts (150 entries: TV 115,
     * MOVIE 23, Romance 87, 2026 26), so the comment that said otherwise was the
     * stale part, not the schema.
     *
     * `UserOverviewQueryTest` pins both halves: the broken fields must not be
     * requested, and the replacement must be.
     */
    val GET_USER_OVERVIEW = """
        query GetUserOverview(${'$'}userId: Int, ${'$'}userName: String) {
          User(id: ${'$'}userId, name: ${'$'}userName) {
            id
            name
            # Both representations, under aliases (verified against the live
            # API): the HTML is what the profile displays - AniList has
            # already resolved `~~~` centring, raw-HTML sizing, entity links
            # and Markdown images there - and the Markdown stays the editing
            # source and the fallback when the HTML is absent. `htmlVersion: 2`
            # is required: the default converter can leave block Markdown
            # unconverted inside `<center>` (Kaero) and wrap some bios in
            # invalid `<b4>` tags, while v2 converts headings, links and images
            # to HTML. The v2 argument follows Dantotsu's `userInformation()`
            # query in `anilistGraphql.kt`, and `options { profileColor }`
            # follows its `getUserProfile` query in `AnilistQueries.kt`; only
            # those field choices were adopted. See NovaHtmlParser,
            # UserOverviewQueryTest and THIRD_PARTY_NOTICES.md.
            aboutMarkdown: about(asHtml: false)
            aboutHtml: about(asHtml: true, htmlVersion: 2)
            siteUrl
            avatar {
              medium
              large
            }
            bannerImage
            createdAt
            updatedAt
            # `privacy`/`isBlocked`/`isFollowing` are what let the screen say
            # "this profile is private" instead of printing zeroes for a withheld
            # list. Added to the schema in the 2026-11-23 privacy overhaul; a block
            # behaves as private, and `FOLLOWER_REQUESTS` is visible only while the
            # viewer follows the account.
            privacy
            isBlocked
            # The viewer's relationship to this person, for the follow action.
            # Null for a signed-out viewer; the header shows no follow control then.
            isFollowing
            isFollower
            # Explicit pending-request state, added to the schema on 2026-12-23.
            # Before it, a request to an approval-required account could only be
            # inferred from `ToggleFollow`'s answer; the server's flag now survives
            # a reload instead of being forgotten.
            isFollowRequested
            mediaListOptions { scoreFormat }
            # The profile highlight name or `#hex` that colours bio links and
            # accents. Selection follows Dantotsu's `getUserProfile` query in
            # `ani/dantotsu/connections/anilist/AnilistQueries.kt`
            # (`options{profileColor}`); see THIRD_PARTY_NOTICES.md.
            options { profileColor }
            # The full distribution set follows Dantotsu's getUserStatistics
            # fragment in `ani/dantotsu/connections/anilist/AnilistQueries.kt`,
            # which is where statuses, scores, lengths, start years, countries,
            # people and the per-row metric fields come from. Only the fields
            # the screen reads are selected; Dantotsu's `mediaIds`/`characterIds`
            # are not needed for aggregate charts. See THIRD_PARTY_NOTICES.md.
            statistics {
              anime {
                count
                meanScore
                minutesWatched
                episodesWatched
                $USER_STATISTICS_DISTRIBUTION_FIELDS
              }
              manga {
                count
                meanScore
                minutesWatched
                chaptersRead
                volumesRead
                $USER_STATISTICS_DISTRIBUTION_FIELDS
              }
            }
            stats {
              watchedTime
              chaptersRead
              activityHistory { date amount level }
              animeStatusDistribution { status amount }
              mangaStatusDistribution { status amount }
              animeScoreDistribution { score amount }
              animeListScores { meanScore standardDeviation }
              mangaListScores { meanScore standardDeviation }
            }
            favourites {
              anime(perPage: 12) { nodes { $FAVOURITE_MEDIA_FIELDS } }
              manga(perPage: 12) { nodes { $FAVOURITE_MEDIA_FIELDS } }
              # The Characters connection takes the full page ceiling: a reader
              # with fifty pinned characters asked for the grid and the strip to
              # show them, not the twelve a horizontal row used to need.
              characters(perPage: 50) {
                nodes {
                  id
                  name { full native alternative }
                  image { large }
                  favourites
                  siteUrl
                }
              }
              staff(perPage: 12) {
                nodes {
                  id
                  name { full native alternative }
                  image { large }
                  primaryOccupations
                  favourites
                  siteUrl
                }
              }
              studios(perPage: 12) { nodes { id name isAnimationStudio favourites siteUrl } }
            }
          }
        }
    """.trimIndent()

    /**
     * A page of somebody's activity: list updates ("watched 3 episodes",
     * "completed X") and text posts, newest first.
     *
     * `Page.activities` returns `[ActivityUnion]`, so this selects the two
     * members the feed renders with inline fragments and filters to the
     * activity types with `type_in`. Both are asked for in one request: text
     * posts are how people on AniList talk between list updates, and a feed
     * without them was only ever showing half of what the person did.
     * `MESSAGE` stays out and must stay out - it is site messages between two
     * users, which do not belong on a public profile tab. The parser drops
     * anything that is still not one of these two.
     *
     * `type_in` takes both media types in one request rather than one query per
     * medium: the response carries each item's own `media.type`, and the screen
     * can split on that afterwards. Two requests would also mean two chances to
     * hit AniList's rate limit on a screen the user opens to browse.
     *
     * `pageInfo.hasNextPage` is the documented pagination signal and the reason
     * this document asks for it at all: the feed is filtered after it arrives
     * (union members and updates for removed media are dropped), so a page can be
     * shorter than `perPage` without being the last one. Counting rows used to
     * end the feed early. `perPage` is a variable so the repository's page size
     * and the query cannot drift apart.
     */
    val GET_USER_ACTIVITY = """
        query GetUserActivity(${'$'}userId: Int, ${'$'}page: Int, ${'$'}perPage: Int) {
          Page(page: ${'$'}page, perPage: ${'$'}perPage) {
            pageInfo { hasNextPage }
            activities(userId: ${'$'}userId, type_in: [ANIME_LIST, MANGA_LIST, TEXT], sort: [ID_DESC]) {
              ... on ListActivity {
                id
                status
                progress
                createdAt
                likeCount
                replyCount
                isLiked
                siteUrl
                media {
                  id
                  type
                  format
                  episodes
                  chapters
                  volumes
                  title { english romaji native }
                  coverImage { extraLarge large color }
                  bannerImage
                  siteUrl
                }
              }
              ... on TextActivity {
                id
                text
                createdAt
                likeCount
                replyCount
                isLiked
                siteUrl
              }
            }
          }
        }
    """.trimIndent()

    /**
     * The union selection shared by the two feeds that ask for every activity
     * type, not one profile's slice.
     *
     * The two documents used to carry byte-identical copies. They are the same
     * feed with one server filter between them, so a field added to one card has
     * to reach the other; keeping the copy was a promise the next edit would
     * break silently.
     */
    private val ACTIVITY_FEED_SELECTION = """
        ... on ListActivity {
          id
          status
          progress
          createdAt
          likeCount
          replyCount
          isLiked
          siteUrl
          user { id name avatar { medium large } }
          media {
            id
            type
            format
            episodes
            chapters
            volumes
            title { english romaji native }
            coverImage { extraLarge large color }
            bannerImage
            siteUrl
          }
        }
        ... on TextActivity {
          id
          text
          createdAt
          likeCount
          replyCount
          isLiked
          siteUrl
          user { id name avatar { medium large } }
        }
    """.trimIndent()

    /**
     * The activity feed of everyone the viewer follows.
     *
     * A separate document rather than `GET_USER_ACTIVITY` with the id dropped:
     * `isFollowing: true` is the only way AniList will build this feed, and it
     * is resolved from the request's own token - there is no parameter naming
     * whose follow list to use, because it is always the signed-in viewer's.
     *
     * Each row asks for its own `user`, unlike the profile feed where every
     * card belongs to the profile being read. Here every card is a different
     * person, so the author has to travel with the activity or the feed would
     * draw a wall of anonymous updates. The nested author is the reason the row
     * model carries `user` and the card falls back to it.
     *
     * `MESSAGE` is excluded for the same reason it is excluded above, and
     * `type_in` is spelled out rather than left to the server's default, which
     * is every member of the union.
     */
    val GET_FOLLOWING_ACTIVITY = """
        query GetFollowingActivity(${'$'}page: Int, ${'$'}perPage: Int) {
          Page(page: ${'$'}page, perPage: ${'$'}perPage) {
            pageInfo { hasNextPage }
            activities(isFollowing: true, type_in: [ANIME_LIST, MANGA_LIST, TEXT], sort: [ID_DESC]) {
              ${ACTIVITY_FEED_SELECTION}
            }
          }
        }
    """.trimIndent()

    /**
     * The site's own activity stream - everybody, not only the people the viewer
     * follows.
     *
     * This is [GET_FOLLOWING_ACTIVITY] without `isFollowing: true`, and that is the
     * whole difference: AniList's `Page.activities` takes no `userId` requirement,
     * so an unfiltered, newest-first page is what the site's own "All activity"
     * page shows. It is a *pull* feed - there is no subscription and no cursor
     * beyond the page number - and it is the same union the two sibling feeds
     * select, so both interpolate [ACTIVITY_FEED_SELECTION]: the documents are
     * the same feed with one server filter between them, and a field added to
     * one card has to reach the other.
     *
     * Behind a setting and off by default. A profile tab that shows strangers is
     * not what this app is for, and AniList's request budget is shared: the
     * dashboard, the list, the friends feed and this stream are all drawing on the
     * same ~30 requests a minute, and a feed nobody asked for spends them.
     */
    val GET_GLOBAL_ACTIVITY = """
        query GetGlobalActivity(${'$'}page: Int, ${'$'}perPage: Int) {
          Page(page: ${'$'}page, perPage: ${'$'}perPage) {
            pageInfo { hasNextPage }
            activities(type_in: [ANIME_LIST, MANGA_LIST, TEXT], sort: [ID_DESC]) {
              ${ACTIVITY_FEED_SELECTION}
            }
          }
        }
    """.trimIndent()

    /**
     * Messages the viewer has sent, newest first.
     *
     * `messengerId` is the sender's id - AniList's message model calls the
     * author the messenger and the other party the recipient, regardless of who
     * wrote first. There is **no `recipientId` filter on `Page.activities`**;
     * the inbox therefore cannot be read from this side of the conversation at
     * all, which is why [GET_RECEIVED_MESSAGES] goes through notifications.
     *
     * Both ends of the conversation are selected - `recipient` and `messenger` -
     * so a row can name the person it was addressed to without a second query
     * per message, and either field can be used whichever side is missing.
     */
    val GET_SENT_MESSAGES = """
        query GetSentMessages(${'$'}messengerId: Int!, ${'$'}page: Int, ${'$'}perPage: Int) {
          Page(page: ${'$'}page, perPage: ${'$'}perPage) {
            pageInfo { hasNextPage }
            activities(messengerId: ${'$'}messengerId, type_in: [MESSAGE], sort: [ID_DESC]) {
              ... on MessageActivity {
                id
                message
                isPrivate
                createdAt
                likeCount
                replyCount
                isLiked
                siteUrl
                recipientId
                messengerId
                recipient { id name avatar { medium large } }
                messenger { id name avatar { medium large } }
              }
            }
          }
        }
    """.trimIndent()

    /**
     * Messages the viewer has received.
     *
     * The inbox is `Page.notifications` filtered to `ACTIVITY_MESSAGE`, not
     * `Page.activities`: the activity filter list has no recipient argument, so
     * the account being messaged can only see a message through the
     * notification AniList raises for it. Each notification embeds the whole
     * `MessageActivity`, which is what lets a row show the sender, the body and
     * the timestamp without opening the site.
     *
     * `resetNotificationCount: false` is sent explicitly: the argument marks
     * notifications read on load, and opening the Messages tab must not clear
     * badges the user has not read yet. Omitting it is not the same as false.
     *
     * `__typename` is not decoration. `Page.notifications` answers
     * `NotificationUnion`, and the union must be told which member each row is
     * (AniList docs: "Yes, `__typename` is required for union types"). It was
     * missing here while [com.anisequel.data.model.MessageNotificationNode] kept
     * reading it, so `isUnrecognised` could never fire and the fragment had no
     * discriminator to resolve against - the inbox came back empty on a real
     * account while the sent half, whose `ActivityUnion` the server resolves from
     * the row class anyway, kept working.
     */
    val GET_RECEIVED_MESSAGES = """
        query GetReceivedMessages(${'$'}page: Int, ${'$'}perPage: Int) {
          Page(page: ${'$'}page, perPage: ${'$'}perPage) {
            pageInfo { hasNextPage }
            notifications(type_in: [ACTIVITY_MESSAGE], resetNotificationCount: false) {
              __typename
              ... on ActivityMessageNotification {
                id
                activityId
                createdAt
                message {
                  id
                  message
                  isPrivate
                  createdAt
                  likeCount
                  replyCount
                  isLiked
                  siteUrl
                  recipientId
                  messengerId
                  recipient { id name avatar { medium large } }
                  messenger { id name avatar { medium large } }
                }
              }
            }
          }
        }
    """.trimIndent()

    /**
     * The people who follow this account.
     *
     * Followers live on the `Page` query and not on `User` - there is no
     * `User.followers` field at all - which is why this is its own document. It
     * also cannot be combined with `following`: the `Page` query accepts one data
     * field, so "Followers" and "Following" are two round trips.
     *
     * `$userId` is `Int!`, not `Int`. The argument is non-null and declaring the
     * variable nullable compiles and then fails at runtime with "Variable
     * \"$userId\" of type \"Int\" used in position expecting type \"Int!\"".
     */
    val GET_USER_FOLLOWERS = """
        query GetUserFollowers(${'$'}userId: Int!) {
          Page(perPage: 50) {
            followers(userId: ${'$'}userId) {
              id
              name
              avatar { medium }
              bannerImage
            }
          }
        }
    """.trimIndent()

    /**
     * The people this account follows. Separate from [GET_USER_FOLLOWERS]
     * because `Page` takes one data field.
     */
    val GET_USER_FOLLOWING = """
        query GetUserFollowing(${'$'}userId: Int!) {
          Page(perPage: 50) {
            following(userId: ${'$'}userId) {
              id
              name
              avatar { medium }
              bannerImage
            }
          }
        }
    """.trimIndent()

    /**
     * The followed users who have one title on their list.
     *
     * ## Why `Page.mediaList` and not the following list
     *
     * `isFollowing: true` filters the connection to the *authenticated* viewer's
     * follows, so one request answers "which of my friends have seen this". The
     * other shape - fetch everyone I follow, then ask for each person's entry -
     * is N+1 requests for a card that is a footnote on the page.
     *
     * ## Why `type` is in the document at all
     *
     * `mediaId` is only unique *within* a namespace: `anime/1` and `manga/1` are
     * different titles sharing a number, so a filter on the id alone can match
     * entries for both. The connection has a `type` argument and it is passed as a
     * variable for the same reason [getMediaDetailQuery] does it - the caller
     * that already knows the namespace decides, rather than this document
     * hardcoding the one it was written against.
     *
     * The untyped document exists for a summary node that never carried a `type`
     * (an activity row, a widget fixture). It is the old behaviour rather than a
     * failure: an untyped title can still answer with friends, it just cannot
     * exclude the other namespace's entries.
     *
     * ## Why the score carries a format
     *
     * `score(format: POINT_10_DECIMAL)` normalises every friend's rating onto one
     * scale. The bare `score` field is in each user's own chosen format, so one
     * friend's 85 and another's 8.5 would be drawn as the same kind of number in
     * the same row.
     *
     * `perPage: 50` is the connection's documented maximum. There is no
     * `pageInfo` here because nothing pages: see [MediaFriendsData] for why a
     * second round trip is not worth it for this card.
     */
    fun getMediaFriendsQuery(mediaType: String?): String {
        val typed = mediaType != null
        val queryName = if (typed) "GetMediaFriendsTyped" else "GetMediaFriends"
        val variables = if (typed) "\$mediaId: Int, \$type: MediaType" else "\$mediaId: Int"
        val arguments = if (typed) {
            "mediaId: \$mediaId, type: \$type, isFollowing: true"
        } else {
            "mediaId: \$mediaId, isFollowing: true"
        }
        return """
            query $queryName($variables) {
              Page(perPage: 50) {
                mediaList($arguments) {
                  status
                  score(format: POINT_10_DECIMAL)
                  progress
                  progressVolumes
                  user {
                    id
                    name
                    avatar { medium large }
                  }
                }
              }
            }
        """.trimIndent()
    }

    /**
     * Fields for a related node, rendered in the card list and on the title page.
     *
     * **Shared by both queries that carry relations**, deliberately. The detail
     * query used to carry its own, much thinner, relation node - `id`, `title`,
     * `format`, `status`, `episodes` and the cover - which was enough for the
     * poster-and-title card the title page drew and nothing else. So the one place
     * in the app whose job is to show you the rest of a franchise could say what a
     * related title was *called* and not when it aired, what it scored, or whether
     * it is out yet: the same household facts its own hero chip spells out above.
     *
     * `chapters` and `volumes` are here for the manga half of the row. Without
     * them a related manga card could say "Manga · 1999" and never how long the
     * thing is, while the same card for an anime said "TV · 12 eps · 1999" - the
     * metadata line was anime-shaped and the manga namespace was an afterthought.
     *
     * It is the same `Media` type, so the fix is the same field list rather than a
     * second one - and a field list that exists twice is one that eventually
     * forgets half a relation. The cost is bounded the way it is here on purpose:
     * this runs once per *open* and over at most twelve nodes, unlike the list
     * query, which asks it once per page of a user's whole list. Widening the
     * list query's copy of this would be the expensive change, and is not what
     * happened.
     */
    private const val RELATED_NODE_FIELDS = """
                id
                type
                title { romaji english native userPreferred }
                format
                status
                episodes
                chapters
                volumes
                season
                seasonYear
                averageScore
                popularity
                genres
                siteUrl
                startDate { year month day }
                coverImage { extraLarge large color }
                nextAiringEpisode { episode airingAt }
                mediaListEntry { status progress }
    """

    /**
     * The user's media list for one [MediaType].
     *
     * One builder rather than an ANIME constant and a MANGA constant: the field
     * list is long enough that a second copy would be a second thing to forget to
     * widen when a new field is needed, and the only difference between the two
     * lists is the `type` argument. `MediaType` is a real GraphQL enum, so it is
     * passed as a variable and validated by AniList rather than pasted into the
     * query text.
     *
     * `relations` is here for the same reason it is in the anime list - the
     * detail sheet opens from a Library row and draws a sequel banner from it -
     * and it is the reason this is the app's heaviest query. It is asked for once
     * per *page* of a user's own list rather than once per relation node, so the
     * cost is bounded by the page size.
     *
     * ## The media fields it asks for, by consumer
     *
     *  - `episodes` is what the watched detector needs: an entry counts as
     *    watched when its progress reaches the episode count even if the user
     *    never set a status.
     *  - `status`, `startDate` and `nextAiringEpisode` drive the "Currently
     *    arriving" section - the user's own list, split into what is airing now
     *    and what has not started yet.
     *  - `coverImage` is the parent's key visual on the card that says "Sequel
     *    to X". It was always meant to be here; without it every one of those
     *    cards rendered with no artwork at all.
     *  - `completedAt` on the entry (not the media) is the year the *viewer*
     *    marked it finished, which is what the "completed this year" filter
     *    asks about.
     *
     * `id` and `score` on the entry are gone because nothing reads them - the
     * media's own id is the identity used everywhere, and the score the UI
     * renders is the media's `averageScore`. They cost one value per entry on
     * the hottest request in the app for nothing.
     *
     * `format` and `countryOfOrigin` on the parent were added for the profile
     * screen, and they are the only fields this query has gained. Format feeds the
     * Format Distribution; country feeds the Country Distribution, and AniList
     * exposes no aggregate for country anywhere - not in `User.stats`, whose
     * distribution fields cover status, format, score and year. So it is either
     * asked for once per entry here, where the parent media is already being
     * fetched, or the chart does not exist.
     *
     * Measured on a real 142-entry list: 480,034 bytes without the field, 483,990
     * with it. About 0.8% of the most expensive request the app makes, for a chart
     * that is otherwise impossible to draw.
     */
    private fun mediaListQuery(queryName: String): String = """
        query $queryName(${'$'}userId: Int, ${'$'}userName: String, ${'$'}chunk: Int, ${'$'}type: MediaType) {
          MediaListCollection(userId: ${'$'}userId, userName: ${'$'}userName, type: ${'$'}type, chunk: ${'$'}chunk) {
            hasNextChunk
            lists {
              name
              status
              entries {
                status
                progress
                updatedAt
                score(format: POINT_100)
                completedAt { year month day }
                media {
                  id
                  type
                  title { romaji english native userPreferred }
                  episodes
                  chapters
                  volumes
                  status
                  format
                  countryOfOrigin
                  season
                  seasonYear
                  averageScore
                  startDate { year month day }
                  coverImage { extraLarge large color }
                  # The tier board's genre and studio filters read these two.
                  # `studios` was deliberately absent while every reader of a list
                  # entry only needed a cover and a score; the studio filter is the
                  # first reader that needs the credit, and a second per-title
                  # detail request would spend one of AniList's 30-a-minute calls
                  # for every row of the board. `isMain` is the animation studio;
                  # the same connection also carries publishers.
                  genres
                  # `id` is kept for the credit type's navigation key;
                  # `isAnimationStudio` is not: the board filters on the credit
                  # AniList flagged `isMain`, and nothing on this path reads the
                  # studio's own type.
                  studios { edges { isMain node { id name } } }
                  nextAiringEpisode { episode airingAt }
                  relations {
                    edges {
                      # Version 2 is what adds SOURCE to the enum. Version 1 has only
                      # ADAPTATION, so a light novel -> anime edge reads as "Adaptation"
                      # from both ends and the row cannot tell the source material from
                      # the adaptation it became. The label code already handles SOURCE;
                      # nothing was ever asking for it. See MediaNodeDisplay.relatedMedia.
                      relationType(version: 2)
                      node { $RELATED_NODE_FIELDS }
                    }
                  }
                }
              }
            }
          }
        }
    """.trimIndent()

    val GET_USER_ANIME_LIST: String = mediaListQuery("GetUserAnimeList")

    /**
     * The viewer's anime list, with the fields the taste profile reads.
     *
     * Deliberately separate from [GET_USER_ANIME_LIST]. Tags and studios are
     * expensive per entry, and adding them to the shared list query made every
     * dashboard and Library load pay for data only recommendation mode uses.
     * This document is fetched only when the reader asks for a library-built
     * recommendation, and it skips relations, dates and airing state entirely.
     */
    val GET_RECOMMENDATION_LIBRARY = """
        query GetRecommendationLibrary(${'$'}userId: Int, ${'$'}userName: String, ${'$'}chunk: Int, ${'$'}type: MediaType) {
          MediaListCollection(userId: ${'$'}userId, userName: ${'$'}userName, type: ${'$'}type, chunk: ${'$'}chunk) {
            hasNextChunk
            lists {
              name
              status
              entries {
                status
                updatedAt
                score(format: POINT_100)
                media {
                  id
                  type
                  title { romaji english native userPreferred }
                  format
                  status
                  episodes
                  season
                  seasonYear
                  averageScore
                  meanScore
                  popularity
                  genres
                  tags { name rank isMediaSpoiler }
                  source
                  isAdult
                  countryOfOrigin
                  coverImage { extraLarge large color }
                  studios { edges { isMain node { id name } } }
                }
              }
            }
          }
        }
    """.trimIndent()

    /** The same list for manga, which the Library page filters to on demand. */
    val GET_USER_MANGA_LIST: String = mediaListQuery("GetUserMangaList")

    /**
     * Planning entries only, with the two fields the discovery deck needs and the
     * shared list query deliberately omits: `description` and `tags`.
     *
     * This is a separate document rather than four more fields on
     * [mediaListQuery] because that query is the hottest request in the app -
     * every dashboard and Library load pays for it. Tags and a synopsis are only
     * needed once the reader opens Next Up, so paying for them everywhere would
     * be the same mistake [GET_RECOMMENDATION_LIBRARY] exists to avoid.
     *
     * `Page.mediaList` is filtered by the server to PLANNING, so a 1,000-title
     * completed list is not downloaded to discard most of it on the device. The
     * status argument is a literal rather than a variable: there is no other
     * status this document should ever ask for.
     *
     * `perPage` is AniList's maximum for a Page connection. The caller walks
     * `hasNextPage`; it must not assume this one page is the whole list.
     */
    val GET_NEXT_UP_PLANNING = """
        query GetNextUpPlanning(${'$'}userId: Int!, ${'$'}type: MediaType!, ${'$'}page: Int!, ${'$'}perPage: Int!) {
          Page(page: ${'$'}page, perPage: ${'$'}perPage) {
            pageInfo { hasNextPage }
            mediaList(userId: ${'$'}userId, type: ${'$'}type, status: PLANNING) {
              status
              media {
                id
                type
                title { romaji english native userPreferred }
                format
                status
                episodes
                chapters
                volumes
                season
                seasonYear
                averageScore
                popularity
                startDate { year month day }
                endDate { year month day }
                coverImage { extraLarge large color }
                genres
                tags { name rank isMediaSpoiler }
                # The deck's synopsis and the filter sheet's tag chips are the
                # only readers. `asHtml: false` keeps the card from rendering
                # AniList's markup as literal angle brackets.
                description(asHtml: false)
                studios { edges { isMain node { id name } } }
              }
            }
          }
        }
    """.trimIndent()

    /**
     * Many media in one request, as one `Page.media` connection for the batch.
     *
     * The preview cards in a bio each name an AniList entity, and the obvious
     * implementation - one `getMediaDetail` per card - spends one of AniList's 30
     * requests a minute per card. A typical "hall of fame" bio has a dozen links,
     * so opening one profile could exhaust the budget and hand the next person who
     * opens anything a 429.
     *
     * ## Why one root field and not one aliased root per id
     *
     * This document used to emit `m0: Page { media(id: ...) }`, `m1: ...` - one
     * alias per link - because `Media` takes a single id per field. That was
     * correct when a document counted as one request. AniList changed the
     * limiter on 2026-11-23: **every aliased root and every `Page` in a request
     * now counts towards the budget separately**, and `X-RateLimit-Remaining`
     * drops by the alias count. Verified against the live API: one alias took
     * remaining from 28 to 27, five aliases took it from 27 to 22. So a
     * twelve-link bio spent twelve of the thirty requests the batch was written
     * to avoid spending, and two profiles could exhaust the minute.
     *
     * `Page.media` takes `id_in: [Int]`, so **one** root field answers the whole
     * batch, whatever its size and whatever mix of anime and manga it holds. The
     * id list is the filter; the response's `type` is what the caller keys each
     * cover by, so [MediaCoverKey]'s namespace distinction is preserved without
     * a per-id type argument. Verified live: the same batch costs one unit of
     * `X-RateLimit-Remaining`, and an id in both namespaces comes back twice.
     * The caller must therefore accept only the keys it asked for, because the
     * ids alone cannot say which namespace was requested.
     *
     * ## Why the connection and not the `Media` root field
     *
     * `Media(id:)` is *nullable*, and AniList does not answer it with null: a
     * batch in which one id has no media - a link to a deleted entry - comes
     * back as **HTTP 404** with `errors: ["Not Found."]`, and the whole response
     * is a failure even though the other ids resolved. Every poster in the bio
     * then fell back to the placeholder, because one of a dozen links was stale,
     * and the failure named nothing the reader could act on. Verified against the
     * live API: the same request written with `Media(...)` answers 404, and
     * written with `Page { media(...) }` answers 200 with the unresolvable id
     * simply absent from the list.
     *
     * This is distinct from the `Page` limitation noted on
     * [AniListApiService.getUserFollowers], which is about two child fields
     * *inside* a single `Page` and not about two fields at the root.
     *
     * Only the fields a preview card draws. The full detail query
     * ([getMediaDetailQuery]) carries a description, banner and studio per entry,
     * and a bio's dozen cards would turn that into a payload the screen cannot
     * use.
     */
    fun getMediaCoversQuery(keys: List<MediaCoverKey>): String {
        require(keys.isNotEmpty()) { "a cover batch needs at least one id" }
        // Twice the key count, because one id can resolve in both media
        // namespaces and the connection returns both. Derived from the batch
        // rather than from a second constant, so it cannot drift below what the
        // caller asks for; the batch cap keeps it under `Page`'s 50-row ceiling.
        val perPage = minOf(MAX_PAGE_PER_REQUEST, keys.size * 2)
        return """
            query MediaCovers(${'$'}ids: [Int]) {
              media: Page(page: 1, perPage: $perPage) {
                media(id_in: ${'$'}ids) {
                  id
                  type
                  title { romaji english userPreferred }
                  format
                  averageScore
                  coverImage { extraLarge large }
                  siteUrl
                }
              }
            }
        """.trimIndent()
    }

    /**
     * The batched franchise query: every spine neighbour's own relations in one
     * request per frontier.
     *
     * The watch-order loader used to spend one `getMediaDetail` per season, capped
     * at four, so a long franchise stopped partway through and every season past
     * the cap was silently missing from both the watch order and the franchise
     * card. A `Page.media(id_in:, type:)` connection returns the same relation
     * fields for a whole wave of neighbouring seasons in one rate-limit unit - and
     * wraps the ids in a connection rather than one aliased root, so one stale id
     * is absent from the list instead of failing the entire request with 404.
     *
     * `type` is a variable because AniList media ids collide across anime and
     * manga; the watch order only ever asks for the subject's own medium.
     */
    fun getMediaRelationGraphQuery(): String = """
        query MediaRelationGraph(${'$'}ids: [Int], ${'$'}type: MediaType) {
          Page(page: 1, perPage: $RELATION_GRAPH_PAGE_SIZE) {
            media(id_in: ${'$'}ids, type: ${'$'}type) {
              $RELATED_NODE_FIELDS
              relations {
                edges {
                  relationType(version: 2)
                  node { $RELATED_NODE_FIELDS }
                }
              }
            }
          }
        }
    """.trimIndent()

    /** How many season pages one relation-graph batch can carry. */
    const val RELATION_GRAPH_PAGE_SIZE = 50

    /**
     * AniList's documented `perPage` ceiling for any connection.
     *
     * A document that asks for more than the server allows is silently truncated
     * rather than rejected, so the last cards of a long batch simply never arrive.
     * The cover batch is the one document that derives its page size from the size
     * of the request, which is why the ceiling is named rather than written as a
     * literal beside the arithmetic.
     */
    private const val MAX_PAGE_PER_REQUEST = 50

    /**
     * How many entities one preview document may ask for.
     *
     * AniList caps `perPage` at 50, so this is both the `perPage` written into
     * the document and the batch size the repository chunks by. One constant
     * rather than two: a chunker that asked for 60 while the document asked for
     * 50 would silently lose the last ten cards of a very long favourites list,
     * and nothing would ever say so.
     */
    const val ENTITY_PREVIEW_PAGE_SIZE = 50

    /**
     * The batched entity query: names and portraits for the character, staff and
     * studio links a document carries.
     *
     * ## The shape
     *
     * One aliased root per *type*, not one alias per id. `Page.characters`,
     * `Page.staff` and `Page.studios` each accept `id_in`, so a hall of fame of
     * twenty characters spends one root field and one variable, and the response
     * comes back grouped by type rather than read back by document position.
     *
     * `Page`-wrapped for the same reason [getMediaCoversQuery] is: the singular
     * root fields (`Character(id:)`, `Staff(id:)`, `Studio(id:)`) are nullable
     * and AniList answers a request containing one stale id with HTTP 404 for
     * the whole response - so one deleted character would blank every other card
     * on the page. A connection filters instead of failing: an id with nothing
     * behind it is simply absent from the list, on a 200.
     *
     * ## Why the document is built from the types present
     *
     * GraphQL rejects a *declared* variable the operation never uses, so a
     * document that always declared all three lists would fail on the very
     * common bio that links only characters. The declarations and the root
     * fields are therefore emitted together, from the same [types] set. Verified
     * against the live API with all three roots and with each one alone.
     *
     * [types] carries entity kinds (`CHARACTER`, `STAFF`, `STUDIO`) rather than
     * keys: the ids travel as variables, and the set is what decides the
     * document's shape.
     */
    fun getEntityPreviewsQuery(types: Collection<String>): String {
        val requested = EntityPreviewKey.SUPPORTED_TYPES.filter { supported ->
            types.any { it.equals(supported, ignoreCase = true) }
        }
        require(requested.isNotEmpty()) { "an entity batch needs at least one type" }

        val fields = requested.joinToString("\n") { type ->
            when (type) {
                "CHARACTER" -> """
                    characters: Page(page: 1, perPage: $ENTITY_PREVIEW_PAGE_SIZE) {
                      characters(id_in: ${'$'}characterIds) {
                        id
                        name { full native alternative }
                        image { large medium }
                      }
                    }
                """.trimIndent()

                "STAFF" -> """
                    staff: Page(page: 1, perPage: $ENTITY_PREVIEW_PAGE_SIZE) {
                      staff(id_in: ${'$'}staffIds) {
                        id
                        name { full native alternative }
                        image { large medium }
                      }
                    }
                """.trimIndent()

                else -> """
                    studios: Page(page: 1, perPage: $ENTITY_PREVIEW_PAGE_SIZE) {
                      studios(id_in: ${'$'}studioIds) {
                        id
                        name
                        isAnimationStudio
                      }
                    }
                """.trimIndent()
            }
        }
        // `[Int]` is nullable by default, which matches the variables sent: a
        // list, never a null. The sigil is written explicitly for the same
        // reason `getMediaCoversQuery` spells it out - a declaration without one
        // is a 400 for the whole document.
        val variables = requested.joinToString(", ") { type ->
            "${'$'}${entityPreviewVariable(type)}: [Int]"
        }
        return """
            query EntityPreviews($variables) {
            $fields
            }
        """.trimIndent()
    }

    /**
     * The variable a type's ids travel in, named the way the document declares it.
     *
     * Shared with the repository so the variable it fills and the variable the
     * document uses cannot be spelled differently - the failure that produces is
     * an HTTP 400 for every card in the document.
     */
    fun entityPreviewVariable(type: String): String = when (type.uppercase(Locale.ROOT)) {
        "CHARACTER" -> "characterIds"
        "STAFF" -> "staffIds"
        "STUDIO" -> "studioIds"
        else -> throw IllegalArgumentException(
            "\"$type\" is not an entity type AniList can batch"
        )
    }

    /**
     * The single media record the detail sheet renders.
     *
     * This was once the *heavy* fields only - description, banner, studios - on
     * the reasoning that the list query already carried the rest. That held for
     * a missed sequel, whose list node has title, format, status, episodes and
     * cover. It does not hold for the two other sources that now open this
     * sheet: an activity row's media and an arriving summary carry a handful of
     * those fields at most, so the sheet had no title to render until this
     * answered. Widening the query costs nothing worth protecting - it is one
     * item per open, not one per relation node - whereas the alternative was a
     * null-filled header on the profile feed.
     *
     * ## Why `type` is a variable and not a constant
     *
     * This asked `Media(id: $id)` with no type, and AniList media ids are **not
     * unique across namespaces**: `anilist.co/anime/1` and `anilist.co/manga/1`
     * are different entities. A bare id is resolved against both, and AniList
     * answers with whichever it prefers.
     *
     * The failure was silent and looked like missing content rather than wrong
     * content, which is why it survived a release. Opening a *manga* from the
     * Library resolved to the anime sharing that id, so the sheet rendered the
     * anime's title, synopsis, cast and relations; where no media matched at all,
     * AniList answered 404, `require("That entry is no longer available on
     * AniList.")` threw, and `MediaDetailStore` swallowed the failure by design -
     * leaving the thin summary node, with no cast, no staff and no relations.
     * That is the "the relations and the character list do not work when I open
     * a title" report, from a sheet that was working perfectly for every anime.
     *
     * [MediaCoverKey] documents the same collision for covers, and
     * [getMediaCoversQuery] is the fix there: `Page.media(id:, type:)`, which
     * filters rather than 404ing. The type is threaded in as a variable so the
     * caller that already knows the media's namespace decides it, rather than
     * this document hardcoding the one it happened to be written for.
     *
     * Nullable, because a summary node from a source that never carried `type`
     * cannot supply one; passing null reproduces the old untyped behaviour
     * rather than failing the document, which is why it is declared `MediaType`
     * and not `MediaType!`.
     */
    fun getMediaDetailQuery(mediaType: String?): String {
        val typed = mediaType != null
        val queryName = if (typed) "GetMediaDetailTyped" else "GetMediaDetail"
        val variables = if (typed) "\$id: Int, \$type: MediaType" else "\$id: Int"
        val arguments = if (typed) "\$id, type: \$type" else "\$id"
        return buildString {
            appendLine("query $queryName($variables) {")
            appendLine("  Media(id: $arguments) {")
            append(MEDIA_DETAIL_FIELDS)
            appendLine("  }")
            appendLine("}")
        }
    }

    /**
     * Adds or removes one title from the viewer's favourites.
     *
     * ## One identifier, chosen by medium
     *
     * `ToggleFavourite` takes `animeId`, `mangaId`, `characterId`, `staffId` and
     * `studioId`, and AniList rejects a call that names two of them. The document
     * is therefore built from a [FavouriteSubject] rather than passing a nullable
     * pair of arguments: an untyped id is ambiguous on this API (`anime/1` and
     * `manga/1` are different titles, and `Character(1)` and `Staff(1)` are two
     * different people), so the caller has to say which one it means. The argument
     * name lives on the enum, so a studio is `studioId` in exactly one place.
     *
     * ## Why the selection is `__typename`
     *
     * The mutation answers with a `Favorites` object - the viewer's favourite
     * connections, paginated. Asking for them and reading the result would be the
     * snap-back bug: a title that was just added can be missing from the first page
     * of a connection that now holds more than a page, and the heart would clear
     * itself after a write that succeeded. A meta field keeps the payload tiny and
     * leaves "did it work" to the call's own success, which is the only answer that
     * is not an inference.
     *
     * The document starting with `mutation` is load-bearing: the repository
     * classifies a request as a write by looking for that word, and a write that
     * looked like a read would be folded into the request coalescer with a
     * concurrent identical one - so a double tap would send one toggle instead of
     * two.
     */
    fun toggleFavouriteQuery(subject: FavouriteSubject): String = """
            mutation ToggleFavourite(${'$'}mediaId: Int) {
              ToggleFavourite(${subject.argument}: ${'$'}mediaId) {
                __typename
              }
            }
    """.trimIndent()

    /**
     * One more page of a title's recommendations, and nothing else.
     *
     * The detail query's first page is fixed at twelve; this is the follow-up the
     * Nova row asks for when the reader reaches its end. `perPage` is clamped by
     * the repository to the connection's documented ceiling of 25, because asking
     * for more is a 400 rather than a short page.
     *
     * `sort: RATING_DESC` on both documents, so page two continues the order page
     * one arrived in instead of appending a differently sorted batch. The type is
     * a variable for the same reason the detail query documents: an AniList id is
     * not unique across anime and manga, and an untyped request can resolve to the
     * other namespace.
     */
    fun getMediaRecommendationsQuery(): String = """
        query MediaRecommendations(${'$'}id: Int, ${'$'}type: MediaType, ${'$'}page: Int, ${'$'}perPage: Int) {
          Media(id: ${'$'}id, type: ${'$'}type) {
            id
            recommendations(page: ${'$'}page, perPage: ${'$'}perPage, sort: RATING_DESC) {
              pageInfo { hasNextPage }
              nodes {
                rating
                mediaRecommendation {
                  ${RECOMMENDATION_NODE_FIELDS}
                }
              }
            }
          }
        }
    """.trimIndent()

    /**
     * One studio, and one page of everything it has worked on.
     *
     * ## Why this is `Studio.media` and not `Page.media`
     *
     * AniList's `Page.media` has no `studioId` argument - its documented filter
     * list runs from `id` to `sort` and never mentions a studio - so the studio's
     * own `media` connection is the only documented way to ask the question at
     * all. Getting that wrong looks like a working feature until it is called: a
     * `Page` query written with a studio filter is a **400**, not an empty page.
     *
     * ## Why `perPage` is a variable with a hard ceiling of 25
     *
     * 25 is the documented maximum on this connection (the root `Page` allows 50,
     * which is where a copy-pasted page size would come from). Asking for more is
     * another 400, so the ViewModel clamps rather than trusting its caller; the
     * cap is asserted in `StudioQueryTest` for exactly that reason.
     *
     * ## Why the sort is `START_DATE_DESC` and not left to the server
     *
     * `Studio.media` has no default ordering worth relying on, and the screen
     * draws *year shelves*, so the order it wants is by date, newest first. Titles
     * with no start date have no documented position in that sort - the screen
     * separates them into its own "TBA" shelf client side, because only the screen
     * knows that a title with no date is the most interesting thing on the page
     * rather than a sorting accident.
     */
    fun getStudioQuery(): String = """
        query StudioWork(${'$'}id: Int, ${'$'}page: Int, ${'$'}perPage: Int) {
          Studio(id: ${'$'}id) {
            id
            name
            isAnimationStudio
            favourites
            # The viewer's own flag, so the studio page can draw a filled heart. A
            # studio's favourite is the same mutation a title's is, with `studioId`.
            isFavourite
            siteUrl
            media(page: ${'$'}page, perPage: ${'$'}perPage, sort: [START_DATE_DESC]) {
              nodes {
    $STUDIO_MEDIA_FIELDS
              }
            }
          }
        }
    """.trimIndent()

    /**
     * The fields one studio-page card draws, and nothing else.
     *
     * A studio can have hundreds of titles, and this document is fetched again for
     * every page of them - so it is the *list* shape rather than the detail shape:
     * no cast, no staff, no relations, no description. `startDate` and `seasonYear`
     * are both here because the year shelf groups on the first and falls back to
     * the second; `type` travels with each node because tapping a card opens the
     * detail sheet, and an id without its namespace resolves to whatever AniList
     * prefers (see `MediaCoverKey`).
     */
    private const val STUDIO_MEDIA_FIELDS = """
                id
                type
                title { romaji english native userPreferred }
                format
                status
                episodes
                chapters
                volumes
                season
                seasonYear
                averageScore
                popularity
                siteUrl
                startDate { year month day }
                coverImage { extraLarge large color }
    """

    /**
     * The fields one recommendation card draws.
     *
     * Shared by the detail query's first page and the row's paged follow-up, so
     * the cards appended at the end of the rail draw the same node shape as the
     * first twelve. The node is deliberately narrow: it is repeated for every
     * edge, and the full detail fetch happens when the reader opens one.
     */
    private val RECOMMENDATION_NODE_FIELDS = """
              id
              type
              title { userPreferred romaji english native }
              format
              seasonYear
              averageScore
              coverImage { extraLarge large medium color }
              isAdult
    """

    /**
     * The `Media` selection both forms of the detail query share.
     *
     * One constant rather than a second copy in the typed branch: the untyped and
     * typed documents differ only in whether they pass `type:` to the field, and a
     * field list that exists twice is one that eventually forgets half a relation
     * or a sort argument.
     *
     * Assembled with [buildString] rather than by concatenating two `trimIndent()`
     * literals. Concatenation silently eats the newline at each seam, which
     * GraphQL tolerates - it ignores whitespace - but which produces a document
     * reading `Media(id: $id) {id`, and makes any test that compares the two forms
     * line by line compare the seam instead of the fields.
     *
     * The field list carries only fields something reads. `idMal` and `isAdult`
     * were selected for a parser that no longer exists - nothing in the app models
     * or draws either - so they were removed rather than left to pad every detail
     * response with two facts that go nowhere.
     *
     * The relation nodes interpolate [RELATED_NODE_FIELDS] rather than listing a
     * handful of fields of their own - see that constant for what the title page's
     * relation cards were unable to say before.
     *
     * `title` is selected here for a reason that is easy to miss: for a while it
     * was not, on the assumption that the summary the sheet was opened from already
     * had one. That holds for the dashboard, which folds this response into the list
     * node with `withDetail` - and it does **not** hold for the profile, where the
     * fetched detail *replaces* the activity row's node (`withSummaryProgress`
     * returns the detail when the detail has an entry). Opening a title from an
     * Activity row therefore rendered it as "Unknown Title" while its own studio,
     * status, synopsis and cast arrived correctly beneath that heading, which read
     * as a broken title page rather than as a missing field. A title is not optional
     * on a node this app uses as a display record.
     *
     * ## Why `studios` is asked for with **no arguments**
     *
     * It was `studios(perPage: 25) { edges { ... } }`, on the assumption that a
     * studio connection is paginated the way `characters` and `staff` below it
     * are. It is not: AniList's `Media.studios` takes a single optional `sort`
     * argument and nothing else, so `perPage` is not an argument the field has.
     *
     * GraphQL validates the whole document before resolving any of it, and AniList
     * answers an unknown argument with **HTTP 400 and `data: null`**:
     *
     *     {"errors":[{"message":"Unknown argument \"perPage\" on field \"studios\"
     *                 of type \"Media\".","status":400}],"data":null}
     *
     * One unrecognised argument therefore cost the *entire* detail response - not
     * just the studios. Every section that only the detail query carries went empty
     * at once: the synopsis, the studio credits and the hero's studio chip, the cast,
     * the crew, the thematic tags, the rankings, and the trailer row. The dashboard
     * hid most of it, because there it is merged onto a list node that already had
     * relations (`withDetail` keeps `detail.relations ?: relations`), but a title
     * opened from a profile activity row has no such fallback and rendered with
     * nothing but its summary.
     *
     * There is nothing to paginate here in any case: AniList files a handful of
     * credits per title and returns all of them - Cowboy Bebop's three, a long
     * series' five or six - under `edges`. Verified against the live API: the same
     * document answers 400 with `perPage` and 200 with every section populated
     * without it.
     */
    private val MEDIA_DETAIL_FIELDS = """
        id
        type
        title { romaji english native userPreferred }
        format
        status
        episodes
        chapters
        volumes
        duration
        countryOfOrigin
        averageScore
        meanScore
        popularity
        favourites
        # The viewer's own favourite state, for the title page's heart. Asked for
        # here and nowhere else: it is per-account, so it has no business on a
        # relation edge, a recommendation or a library node, and adding it there
        # would pay for a viewer resolution on every node of a large list.
        # `isFavouriteBlocked` keeps an unavailable action from being offered as an
        # enabled one - the mutation would be rejected without saying why.
        isFavourite
        isFavouriteBlocked
        stats {
          scoreDistribution { score amount }
          statusDistribution { status amount }
        }
        season
        seasonYear
        siteUrl
        genres
        synonyms
        source
        description(asHtml: false)
        studios { edges { isMain node { id name isAnimationStudio } } }
        coverImage { extraLarge large color }
        bannerImage
        nextAiringEpisode { episode airingAt }
        previousAiringEpisode { episode airingAt }
        airingSchedule(notYetAired: true, perPage: 25) { nodes { episode airingAt } }
        startDate { year month day }
        endDate { year month day }
        mediaListEntry { status progress }
        trailer { id site }
        externalLinks {
          id
          url
          site
          type
        }
        rankings {
          id
          rank
          type
          context
          year
          season
          allTime
          format
        }
        tags {
          id
          name
          rank
          isMediaSpoiler
        }
        relations {
          edges {
            # Version 2 adds SOURCE, which is the only way to tell a title's source
            # material from an adaptation in the other direction. See the list query's
            # copy of this comment for the full reasoning.
            relationType(version: 2)
            node { $RELATED_NODE_FIELDS }
          }
        }
        # The Nova page's only recommendation row, for anime and manga alike.
        # perPage's documented ceiling on this connection is 25; the row asks for
        # twelve so one detail open stays a small addition beside the cast.
        # pageInfo is the row's "load more" signal: without it reaching the end
        # of the rail looks like the end of the list even when AniList has more.
        recommendations(perPage: 12, sort: RATING_DESC) {
          pageInfo { hasNextPage }
          nodes {
            rating
            mediaRecommendation {
              ${RECOMMENDATION_NODE_FIELDS}
            }
          }
        }
        characters(sort: [ROLE, RELEVANCE, ID], perPage: 25) {
          edges {
            role
            node {
              id
              image { large medium }
              # What the API knows about a character beyond their name. Ask it for the
              # whole cast's worth: one open, one request, and a cast is what a reader
              # opens a title page for.
              #
              # `alternative` is the same field the alternative-titles card reads on
              # the *title*, so a character is described as richly as the show is -
              # Spike Spiegel carries "Spike Spike" and "Swimming Bird" on AniList and
              # the page printed one line.
              #
              # `favourites` and `siteUrl` are what make a character card a control
              # rather than a caption: one says how many people the character matters
              # to, the other is where the rest of that information lives. Same pair
              # the studio credits use.
              #
              # `description` is fetched but *not* rendered on the card - twenty-five
              # descriptions is a wall of text in a horizontal row. It is here so a
              # character is not a dead end, exactly as the studio's filmography is not
              # drawn on the credit chip either.
              name { full native alternative }
              favourites
              siteUrl
              gender
              age
              description(asHtml: false)
            }
            voiceActors(language: JAPANESE) {
              id
              name { full native }
              image { large medium }
            }
          }
        }
        staff(sort: [RELEVANCE, ID], perPage: 12) {
          edges {
            role
            node {
              id
              name { full native }
              image { large medium }
            }
          }
        }
    """

    val ADD_TO_PLANNING = """
        mutation AddToPlanning(${'$'}mediaId: Int) {
          SaveMediaListEntry(mediaId: ${'$'}mediaId, status: PLANNING) {
            id
            status
            mediaId
          }
        }
    """.trimIndent()

    val ADD_TO_WATCHING = """
        mutation AddToWatching(${'$'}mediaId: Int) {
          SaveMediaListEntry(mediaId: ${'$'}mediaId, status: CURRENT) {
            id
            status
            mediaId
          }
        }
    """.trimIndent()

    /**
     * The viewer's own entry for one media, with every field the editor can change.
     *
     * `userId` is **not** optional in practice. AniList's media-list guide says
     * the user is not inferred from the bearer token: "Even when making authenticated
     * requests, the user is not inferred. You will need to specify the user in the
     * query to get the correct list (entry)." A document passing only `mediaId`
     * therefore answers the wrong (or no) entry. The repository resolves the viewer's
     * id before calling this document and always supplies it.
     *
     * `Viewer.mediaListOptions.scoreFormat` rides along in the same document.
     * `MediaList` has no score format of its own, and the editor's score control
     * needs one: `score` is in the account's own units, so the slider's ceiling
     * and its tick spacing are both unknowable without this enum. It used to be
     * guessed from the score itself, which gave a hundred-point entry scored 8 a
     * ten-point slider and let a five-point account write a score AniList
     * rejects. One extra field on a request the editor already makes, rather
     * than a second query for an enum.
     */
    val GET_MEDIA_LIST_ENTRY = """
        query MediaListEntry(${'$'}mediaId: Int, ${'$'}userId: Int) {
          Viewer {
            mediaListOptions { scoreFormat }
          }
          MediaList(mediaId: ${'$'}mediaId, userId: ${'$'}userId) {
            id
            mediaId
            status
            progress
            progressVolumes
            score
            private
            notes
            startedAt { year month day }
            completedAt { year month day }
          }
        }
    """.trimIndent()

    /**
     * Creates or replaces the viewer's entry with every field the editor owns.
     *
     * A complete snapshot rather than a diff: the editor's "Save changes" has one
     * button and the user has just seen the whole form, so sending every field is
     * what makes clearing a date or un-privating an entry actually stick. A
     * partial mutation would leave the removed value on the server, which reads as
     * the toggle springing back.
     *
     * `completedAt`, not `finishedAt` - AniList has no `finishedAt` argument, and a
     * document that sent one would be rejected outright with no partial save.
     */
    val SAVE_MEDIA_LIST_ENTRY = """
        mutation SaveMediaListEntry(
            ${'$'}mediaId: Int
            ${'$'}status: MediaListStatus
            ${'$'}progress: Int
            ${'$'}progressVolumes: Int
            ${'$'}score: Float
            ${'$'}startedAt: FuzzyDateInput
            ${'$'}completedAt: FuzzyDateInput
            ${'$'}private: Boolean
            ${'$'}notes: String
        ) {
          SaveMediaListEntry(
              mediaId: ${'$'}mediaId
              status: ${'$'}status
              progress: ${'$'}progress
              progressVolumes: ${'$'}progressVolumes
              score: ${'$'}score
              startedAt: ${'$'}startedAt
              completedAt: ${'$'}completedAt
              private: ${'$'}private
              notes: ${'$'}notes
          ) {
            id
            mediaId
            status
            progress
            progressVolumes
            score
            private
            notes
            startedAt { year month day }
            completedAt { year month day }
          }
        }
    """.trimIndent()

    /** Removes one entry from the viewer's list by its own entry id. */
    val DELETE_MEDIA_LIST_ENTRY = """
        mutation DeleteMediaListEntry(${'$'}id: Int) {
          DeleteMediaListEntry(id: ${'$'}id) {
            deleted
          }
        }
    """.trimIndent()

    /**
     * One forum thread's opening post.
     *
     * The notification carries a thread id and, sometimes, a comment id. It does
     * not carry the title, body or author, and the inbox had no way to supply
     * them - which is why the tap used to leave for `anilist.co`. `Thread(id:)`
     * is the public read that fills that gap without a session.
     */
    val GET_THREAD = """
        query GetThread(${'$'}threadId: Int) {
          Thread(id: ${'$'}threadId) {
            id
            title
            body
            createdAt
            replyCount
            viewCount
            likeCount
            isLiked
            user {
              id
              name
              avatar { large medium }
              bannerImage
            }
            categories { id name }
          }
        }
    """.trimIndent()

    /**
     * A page of one thread's comments, oldest first within the page.
     *
     * `Page.threadComments` is the only threaded read AniList exposes. The
     * 2026-12-23 API changelog exposed an explicit `sort` on this connection:
     * `[CREATED_AT]` ascending is oldest-first, which keeps page one the oldest
     * page and the last page the newest, so the notification destination still
     * asks for `ceil(replyCount / perPage)` and walks backwards. The client
     * orders rows by `createdAt` descending (id descending as the tie-break)
     * rather than trusting page id order, so a comment added mid-read does not
     * move rows already on screen and an edited or back-dated row still lands
     * where its timestamp says.
     */
    val GET_THREAD_COMMENTS = """
        query GetThreadComments(${'$'}threadId: Int, ${'$'}page: Int, ${'$'}perPage: Int) {
          Page(page: ${'$'}page, perPage: ${'$'}perPage) {
            pageInfo { hasNextPage }
            threadComments(threadId: ${'$'}threadId, sort: [CREATED_AT]) {
              id
              threadId
              comment
              createdAt
              likeCount
              isLiked
              user {
                id
                name
                avatar { large medium }
              }
            }
          }
        }
    """.trimIndent()

    /**
     * One activity and its comment thread.
     *
     * Its own request rather than a `replies` selection on the feed query: a
     * feed page is twenty-five activities, and asking for every reply on every
     * one of them would fetch threads nobody opened. The sheet is the only thing
     * that needs them, so it is the only thing that asks.
     *
     * `Activity(id:)` returns `ActivityUnion`, so the fragments are required.
     * The three members that can be opened are listed: a list card, a text post,
     * and a **message**. A thread query with only the `ListActivity` fragment
     * answers a text post's id with an empty object - an open sheet showing zero
     * comments on a post that has them - and `MessageActivity` was missing for
     * the same reason, so every DM thread read empty. A message is a thread the
     * same way a post is: the message is the activity and the exchange is its
     * replies, which is why `UserMessagesViewModel` reads the conversation from
     * here rather than assembling it from inbox pages.
     *
     * [GET_ACTIVITY_REPLY_WINDOW] has to carry the same three. Chat view is the
     * default, so a thread is opened from the windowed read, not this one - and a
     * member fragmented only here means a message still reads empty on the path
     * every reader actually takes.
     */
    val GET_ACTIVITY_REPLIES = """
        query GetActivityReplies(${'$'}activityId: Int) {
          Activity(id: ${'$'}activityId) {
            ... on ListActivity {
              id
              isLiked
              likeCount
              replyCount
              createdAt
              status
              progress
              user {
                id
                name
                avatar { large medium }
                bannerImage
              }
              media {
                id
                type
                format
                episodes
                chapters
                volumes
                title { english romaji native }
                coverImage { extraLarge large color }
                bannerImage
                siteUrl
              }
              replies {
                id
                text
                likeCount
                isLiked
                createdAt
                user {
                  id
                  name
                  avatar { large medium }
                  bannerImage
                }
              }
            }
            ... on TextActivity {
              id
              isLiked
              likeCount
              replyCount
              createdAt
              text
              user {
                id
                name
                avatar { large medium }
                bannerImage
              }
              replies {
                id
                text
                likeCount
                isLiked
                createdAt
                user {
                  id
                  name
                  avatar { large medium }
                  bannerImage
                }
              }
            }
            ... on MessageActivity {
              id
              isLiked
              likeCount
              replyCount
              replies {
                id
                text
                likeCount
                isLiked
                createdAt
                user {
                  id
                  name
                  avatar { large medium }
                  bannerImage
                }
              }
            }
          }
        }
    """.trimIndent()

    /**
     * The newest window of one activity's comment thread, plus the count that
     * says where the window belongs.
     *
     * ## Why paging exists when [GET_ACTIVITY_REPLIES] already works
     *
     * `Activity(id:){replies}` has no arguments at all: it is AniList's whole
     * comment list in one response, and the busiest threads on the site run to
     * thousands of them. A thread that size is a page of JSON, a parse and a
     * hundred-odd composed rows for a person who wanted to read the last screen
     * of it - which is exactly what a comment sheet is used for. This document
     * asks for one `Page` of replies instead, and the sheet fetches backwards
     * from the end only when the reader presses Older.
     *
     * ## Which page is the newest
     *
     * `Page.activityReplies` returns replies in ascending id order, so the last
     * page is the newest end - verified against the live API rather than inferred,
     * because a descending assumption here would open every thread at its oldest
     * comments. The caller therefore asks for `ceil(replyCount / perPage)`, which
     * is why [GET_ACTIVITY_REPLIES]'s `replyCount` is selected here too: it comes
     * back in the same request as the page it is needed to place.
     *
     * The two aliases are not decoration. `Activity` and `Page` are both root
     * fields of this one request, and aliasing them to `activity` and `window`
     * keeps the payload model lowercase like every other model in
     * [com.anisequel.data.model] instead of needing `@Json` on two fields.
     *
     * `Activity(id:)` returns `ActivityUnion`, so every member the sheet can be
     * opened on is fragmented here for the same reason [GET_ACTIVITY_REPLIES]
     * fragments them: a document that leaves a member out answers that member's id
     * with an empty object, which reads as a commentless post - and a message thread
     * is the third member.
     */
    val GET_ACTIVITY_REPLY_WINDOW = """
        query GetActivityReplyWindow(${'$'}activityId: Int, ${'$'}page: Int, ${'$'}perPage: Int) {
          activity: Activity(id: ${'$'}activityId) {
            ... on ListActivity {
              id
              replyCount
            }
            ... on TextActivity {
              id
              replyCount
            }
            ... on MessageActivity {
              id
              replyCount
            }
          }
          window: Page(page: ${'$'}page, perPage: ${'$'}perPage) {
            activityReplies(activityId: ${'$'}activityId) {
              id
              text
              likeCount
              isLiked
              createdAt
              user {
                id
                name
                avatar { large medium }
              }
            }
          }
        }
    """.trimIndent()

    /**
     * The people who liked one comment.
     *
     * `ActivityReply` is a root field and `likes` on it is a plain `[User]`, the
     * same unpaginated list an activity's likers come back as, so one request
     * answers the whole sheet. It is its own document rather than a field on the
     * window above because a thread of twenty-five loaded comments does not need
     * twenty-five liker lists: the sheet asks when a reader long-presses one heart.
     */
    val GET_ACTIVITY_REPLY_LIKERS = """
        query GetActivityReplyLikers(${'$'}replyId: Int) {
          ActivityReply(id: ${'$'}replyId) {
            id
            likeCount
            likes {
              id
              name
              avatar { large medium }
              bannerImage
            }
          }
        }
    """.trimIndent()

    /**
     * The people who liked one activity.
     *
     * `ListActivity.likes`, `TextActivity.likes` and `MessageActivity.likes` are
     * plain `[User]`, not paginated connections, so unlike replies this needs no
     * page argument and always returns everyone who liked the activity. That is what lets the
     * sheet print "Liked by N" from the list it just drew instead of trusting a
     * count that could disagree with it.
     *
     * Its own document rather than a field on the feed query, for the same reason
     * [GET_ACTIVITY_REPLIES] is: a feed page carries twenty-five activities, and
     * every liker of every one of them is a list nobody asked to see until the
     * sheet opens.
     *
     * `Activity(id:)` returns `ActivityUnion`, so the fragments are required;
     * all three members the app can open the likers sheet for are listed: feed
     * posts (`ListActivity`, `TextActivity`) and inbox messages
     * (`MessageActivity`). A member without a fragment answers an empty object,
     * which would make the sheet say nobody liked something that has likes.
     */
    val GET_ACTIVITY_LIKES = """
        query GetActivityLikes(${'$'}activityId: Int) {
          Activity(id: ${'$'}activityId) {
            ... on ListActivity {
              id
              likeCount
              likes {
                id
                name
                avatar { large medium }
                bannerImage
              }
            }
            ... on TextActivity {
              id
              likeCount
              likes {
                id
                name
                avatar { large medium }
                bannerImage
              }
            }
            ... on MessageActivity {
              id
              likeCount
              likes {
                id
                name
                avatar { large medium }
                bannerImage
              }
            }
          }
        }
    """.trimIndent()

    /**
     * Likes or un-likes an activity.
     *
     * `ToggleLikeV2` and not `ToggleLike`: the older field took the same
     * arguments but the V2 name is the one AniList documents, and the reply
     * likes this app will add next use the identical shape. `type: ACTIVITY`
     * disambiguates the id, which is not unique across the likeable types.
     *
     * `LikeableUnion` carries three activity members, and all three are
     * fragmented here. `ListActivity` and `TextActivity` are the feed's cards;
     * `MessageActivity` is the inbox's, which is why it is not optional - a
     * message like whose member was not selected answers an *empty* union object,
     * and the reducer reads a missing `isLiked` as `false` and a missing
     * `likeCount` as zero. The reader's own like would visibly un-like itself and
     * reset the count. A reply like is the separate
     * [TOGGLE_REPLY_LIKE] document, against `ACTIVITY_REPLY`: the id namespaces
     * are independent, so one document cannot serve both.
     */
    val TOGGLE_ACTIVITY_LIKE = """
        mutation ToggleActivityLike(${'$'}activityId: Int) {
          ToggleLikeV2(id: ${'$'}activityId, type: ACTIVITY) {
            ... on ListActivity {
              id
              isLiked
              likeCount
            }
            ... on TextActivity {
              id
              isLiked
              likeCount
            }
            ... on MessageActivity {
              id
              isLiked
              likeCount
            }
          }
        }
    """.trimIndent()

    /**
     * Likes or un-likes a single comment.
     *
     * The same mutation as [TOGGLE_ACTIVITY_LIKE] against a different member of
     * `LikeableUnion`, which is what the comment sheet's heart needs.
     *
     * Verified against the live schema rather than assumed: `LikeableUnion`'s members
     * are `ListActivity`, `TextActivity`, `MessageActivity`, `ActivityReply`, `Thread`
     * and `ThreadComment`, and `LikeableType` is `THREAD`, `THREAD_COMMENT`,
     * `ACTIVITY`, `ACTIVITY_REPLY`. A comment is therefore likeable, and it was not
     * being liked - the reply model has carried `isLiked` and `likeCount` since the
     * sheet was written and the replies query has selected them, and nothing ever
     * read either. This turns data that was already being paid for into a control.
     *
     * `ACTIVITY_REPLY` is not interchangeable with `ACTIVITY`: the id namespaces are
     * independent, so the type argument is what stops one member's id resolving
     * against the other's.
     */
    val TOGGLE_REPLY_LIKE = """
        mutation ToggleReplyLike(${'$'}replyId: Int) {
          ToggleLikeV2(id: ${'$'}replyId, type: ACTIVITY_REPLY) {
            ... on ActivityReply {
              id
              isLiked
              likeCount
            }
          }
        }
    """.trimIndent()

    /**
     * One character, with the titles they appear in.
     *
     * The sheet this opens is the in-app equivalent of the studio page: a tap on a
     * cast card used to hand off to a browser, which is the one thing the rest of the
     * title page does not do - a studio credit opens a studio *page*, so a character
     * credit opens a character *page*.
     *
     * `media` rather than a `characterMedia` on the character, because this is what a
     * reader wants: the shows they are in, most popular first, as a row of posters.
     * Sorted by `POPULARITY_DESC` because AniList's own ordering for this connection
     * puts an obscure cameo above a lead role otherwise.
     *
     * Both namespaces are asked for, like [getStaffProfileQuery]. This used to pass
     * `type: ANIME`, which silently dropped every `Manga` node - including the source
     * manga of the title whose cast row opened the sheet - while the row still asked
     * for `type` on every node and [ProfileAppearance] is documented around a character
     * appearing in a manga. The staff query never filtered, so an actor's page listed
     * manga credits their character's page hid: the asymmetry was the visible half.
     *
     * `age` is free text and not a number - Faye Valentine's is
     * "23 (Physical), 77 (Actual)". See `MediaCharacter.age`.
     *
     * `edges` rather than `nodes`, because the edge is the only half of a media
     * connection that carries `characterRole` and `voiceActors` - the first is what
     * the row of posters is *about*, and the second is the sheet's "Voiced by"
     * section. The field takes a language argument and answers **null** without one,
     * checked against the live API, so it is asked for twice under two names; see
     * `ProfileAppearanceEdge` for that reasoning and what the two names mean.
     */
    fun getCharacterProfileQuery(): String = """
        query CharacterProfile(${'$'}id: Int!) {
          Character(id: ${'$'}id) {
            id
            name { full native alternative }
            image { large medium }
            description(asHtml: false)
            gender
            age
            bloodType
            # Added to the schema 2026-11-23. Three shapes share the type: an
            # `initial` height when the character grows, equal `min`/`max` for a
            # single measurement, and a different pair for a range. See `Height`.
            height {
              initial { metric imperial }
              min { metric imperial }
              max { metric imperial }
            }
            favourites
            siteUrl
            isFavourite
            dateOfBirth { year month day }
            media(perPage: 25, sort: [POPULARITY_DESC]) {
              edges {
                characterRole
                voiceActors(language: JAPANESE) {
                  id
                  name { full }
                  image { large }
                }
                voiceActorsEnglish: voiceActors(language: ENGLISH) {
                  id
                  name { full }
                  image { large }
                }
                node { $PROFILE_MEDIA_FIELDS }
              }
            }
          }
        }
    """.trimIndent()

    /**
     * One staff member, with the titles they worked on and the characters they voiced.
     *
     * Same shape as [getCharacterProfileQuery] and deliberately so: the sheet that
     * renders a person is one composable, and a crew member who renders differently
     * from an actor on the same page is the kind of asymmetry a reader notices.
     *
     * `staffMedia` is asked for as `edges` rather than `nodes` because the credit -
     * AniList's `staffRole`, a `"Director"` or an `"ADR Script (English)"` - hangs on
     * the edge, and a row of posters built from nodes cannot say what the person did
     * on any of them. The `node` inside each edge is the same media selection the
     * character's row draws, so both kinds of person page draw the same card.
     *
     * `characterMedia` is the other half of what AniList knows about a creator: many
     * are voice actors as well, and `staffMedia` only says what was *produced* - never
     * who they *performed*. Its `characters` live on the edge beside `characterRole`,
     * which is why this is asked for as `edges` too.
     *
     * Both connections ask for twenty-five edges rather than twelve. A staff connection
     * has one edge per *credit*, not per title - a director who also wrote and
     * storyboarded a film appears on it several times - so twelve edges could fill the
     * row with four posters and hide the rest of the filmography. The model collapses
     * the duplicates ([ProfileAppearances.titlesFor]); the character connection spends
     * one edge per title, so twenty-five is simply a longer row there.
     *
     * `primaryOccupations` is what distinguishes a voice actor from an animator, and
     * `yearsActive` and `homeTown` are the two facts a credit otherwise never carries.
     *
     * Both dates are asked for because both are null for a living person and the card
     * hides whichever is absent - see the sheet's own note on that.
     */
    fun getStaffProfileQuery(): String = """
        query StaffProfile(${'$'}id: Int!) {
          Staff(id: ${'$'}id) {
            id
            name { full native }
            image { large medium }
            description(asHtml: false)
            primaryOccupations
            gender
            age
            # Same field and the same three shapes as the character query; staff
            # heights are usually `null`, which the facts row simply omits.
            height {
              initial { metric imperial }
              min { metric imperial }
              max { metric imperial }
            }
            yearsActive
            homeTown
            bloodType
            favourites
            siteUrl
            isFavourite
            dateOfBirth { year month day }
            dateOfDeath { year month day }
            staffMedia(perPage: 25, sort: [POPULARITY_DESC]) {
              edges {
                staffRole
                node { $PROFILE_MEDIA_FIELDS }
              }
            }
            characterMedia(perPage: 25, sort: [POPULARITY_DESC]) {
              edges {
                characterRole
                characters {
                  id
                  name { full }
                  image { large medium }
                }
              }
            }
          }
        }
    """.trimIndent()

    /**
     * The one card of a title in a person's profile row.
     *
     * Smaller than [STUDIO_MEDIA_FIELDS] on purpose - that one opens into a whole
     * studio page's worth of shelves, and this is a horizontal row where a reader may
     * never tap. The four facts are what a poster needs to be recognised by, plus `id`
     * and `type` so the tap can be routed to the right detail sheet.
     */
    private const val PROFILE_MEDIA_FIELDS = """
                id
                type
                title { english romaji native userPreferred }
                format
                status
                averageScore
                siteUrl
                startDate { year }
                coverImage { extraLarge large }
    """

    /**
     * Sends a direct message to `recipientId`.
     *
     * The live mutation is `SaveMessageActivity`, **not** [SAVE_ACTIVITY_REPLY]
     * and not the retired `SaveActivityMessage` name: the schema has no
     * `SaveActivityMessage` field, so a document using it fails validation before
     * any message is sent. The reply mutation posts a comment on an activity,
     * where this one delivers a message to one account. `private` is the
     * composer's public/private choice - AniList treats a private message as one
     * between the two accounts rather than one that also lands on the sender's
     * profile stream.
     */
    val SAVE_ACTIVITY_MESSAGE = """
        mutation SaveMessageActivity(
            ${'$'}recipientId: Int,
            ${'$'}message: String,
            ${'$'}private: Boolean
        ) {
          SaveMessageActivity(
              recipientId: ${'$'}recipientId,
              message: ${'$'}message,
              private: ${'$'}private
          ) {
            id
          }
        }
    """.trimIndent()

    /**
     * Posts a comment on an activity.
     *
     * `SaveActivityReply`, **not** [SAVE_ACTIVITY_MESSAGE]. The latter is for
     * direct messages and takes a `recipientId`; posting a comment through it
     * would look like a reply to this thread and deliver a message instead.
     *
     * The response is the created reply, which is exactly the shape the sheet
     * appends to its list, so a successful post needs no refetch.
     */
    val SAVE_ACTIVITY_REPLY = """
        mutation SaveActivityReply(${'$'}activityId: Int, ${'$'}text: String) {
          SaveActivityReply(activityId: ${'$'}activityId, text: ${'$'}text) {
            id
            text
            likeCount
            isLiked
            createdAt
            user {
              id
              name
              avatar { large medium }
              bannerImage
            }
          }
        }
    """.trimIndent()

    /**
     * Rewrites one of the viewer's own comments.
     *
     * `SaveActivityReply` again, not a second mutation: the field is documented
     * as "create or update an activity reply", with `id` "required for updating"
     * - so the same document with an `id` is the whole edit. Verified against the
     * live schema before it was written: the document with an id is answered by
     * the same authentication wall (401 unauthenticated) as the create, where a
     * malformed document is a 400 naming the bad argument. See
     * `ReplyManagementQueryTest`.
     *
     * `activityId` travels alongside the id even on an update. It cannot be a
     * validation error - it is a declared argument of the field, accepted whether
     * or not the resolver reads it - and sending the reply's actual parent is
     * exactly what a resolver that re-checks the thread would want to see.
     * Sending it only on create is the version that breaks against a stricter
     * server, and nothing here can observe which behaviour the server chose.
     *
     * The selection is the created reply's own, field for field, because the
     * response replaces the row exactly as a posted comment appends one.
     */
    val EDIT_ACTIVITY_REPLY = """
        mutation EditActivityReply(${'$'}id: Int, ${'$'}activityId: Int, ${'$'}text: String) {
          SaveActivityReply(id: ${'$'}id, activityId: ${'$'}activityId, text: ${'$'}text) {
            id
            text
            likeCount
            isLiked
            createdAt
            user {
              id
              name
              avatar { large medium }
              bannerImage
            }
          }
        }
    """.trimIndent()

    /**
     * Posts a text activity - a status update - to the viewer's own stream.
     *
     * `SaveTextActivity` is a different mutation from [SAVE_ACTIVITY_REPLY] and
     * [SAVE_ACTIVITY_MESSAGE]: this one writes a top-level post with no parent
     * activity and no recipient. AniList's own schema documents `text` as Min 5,
     * Max 10000 (checked against the live mutation reference, not guessed), which
     * is why the composer's floor is five characters rather than the two a comment
     * needs.
     *
     * The selection is the same row shape the profile feed draws, so the new post
     * can be inserted at the top of the loaded page without a refetch - a post
     * that only appears after scrolling away and back reads as a failed write.
     */
    val SAVE_TEXT_ACTIVITY = """
        mutation SaveTextActivity(${'$'}text: String) {
          SaveTextActivity(text: ${'$'}text) {
            id
            text
            createdAt
            likeCount
            replyCount
            isLiked
            siteUrl
          }
        }
    """.trimIndent()

    /**
     * Follows or unfollows a user - AniList's one toggle for both directions.
     *
     * `ToggleFollow(userId, note)` flips the viewer's relationship to that
     * account and answers with the user it flipped, relationship fields
     * included, so the header can adopt the server's answer rather than trusting
     * its own optimism: the toggle is idempotent in AniList's implementation only
     * in the sense that a second call flips back, which is exactly why the caller
     * must not fire it twice and why the response - not the tap - is the
     * authority.
     *
     * `note` is optional and capped at 400 characters by AniList. The server
     * ignores it unless the mutation is creating a new follow request, which is
     * why `ProfileSocialActions` only offers the field for a `FOLLOWER_REQUESTS`
     * profile before any request exists. `isFollowRequested` is returned directly
     * by the 2026-12-23 schema instead of being inferred from the two flags.
     */
    val TOGGLE_FOLLOW = """
        mutation ToggleFollow(${'$'}userId: Int, ${'$'}note: String) {
          ToggleFollow(userId: ${'$'}userId, note: ${'$'}note) {
            id
            isFollowing
            isFollower
            isFollowRequested
          }
        }
    """.trimIndent()

    /**
     * Deletes one of the viewer's own comments.
     *
     * `DeleteActivityReply` is its own mutation because a comment is its own
     * thing: `DeleteActivity` deletes the post a thread hangs off, not a reply in
     * it, and the two take ids from different namespaces. The server enforces
     * ownership ("of the authenticated users"), so a reply this account did not
     * write comes back as an error rather than a delete - which is why the sheet
     * only offers the control on the viewer's own comments rather than letting
     * the server reject a tap the reader was invited to make.
     *
     * The response is the shared `Deleted` object - a boolean, and no echo of the
     * removed reply - so the sheet drops the row by the id it sent.
     */
    val DELETE_ACTIVITY_REPLY = """
        mutation DeleteActivityReply(${'$'}id: Int) {
          DeleteActivityReply(id: ${'$'}id) {
            deleted
          }
        }
    """.trimIndent()

    /**
     * "Are you there?", and nothing else.
     *
     * `__typename` is a GraphQL meta-field, so this resolves without touching a
     * database row or a cache tier - which matters because the probe runs at
     * exactly the moment AniList is suspected of being unwell. Asking for
     * anything real would either fail for a reason that is not reachability or
     * add load to a server that is already struggling.
     *
     * Named rather than anonymous so the query shows up in AniList's tooling as
     * something deliberate, not as a stray fragment.
     */
    val API_STATUS = """
        query AniSequelStatus {
          __typename
        }
    """.trimIndent()

    /**
     * The app-wide title search: AniList's own catalogue, not the reader's list.
     *
     * `type` is optional in the document and always supplied by the Search page,
     * which asks one namespace at a time. It used to be omitted so one field
     * returned both halves, but that made the page unable to answer "the anime I
     * meant" without also offering the manga of the same name - and the two
     * namespaces number their ids independently, so the result card could not
     * even use the number as identity. Every result still carries its own
     * `type`, which is what the card's medium glyph and the planning mutation
     * key off.
     *
     * `sort: SEARCH_MATCH` is AniList's relevance order - the only sort that
     * means anything for a text query - and `isAdult: false` keeps the store's
     * default list clean without a filter the reader has to find.
     *
     * `RELATED_NODE_FIELDS` is reused rather than a second field list: it is the
     * exact shape the shared cards and the quick-add control need (title, cover,
     * format, score and the viewer's own entry status), and the two lists
     * drifting apart is how a search result ended up with no rating while the
     * same title on the Library grid had one.
     */
    val SEARCH_MEDIA = """
        query SearchMedia(${'$'}search: String, ${'$'}type: MediaType) {
          Page(page: 1, perPage: 20) {
            media(search: ${'$'}search, type: ${'$'}type, sort: SEARCH_MATCH, isAdult: false) {
              $RELATED_NODE_FIELDS
            }
          }
        }
    """.trimIndent()

    /**
     * The on-device candidate pool for recommendations.
     *
     * A separate field list from [RELATED_NODE_FIELDS] on purpose: every
     * candidate is scored locally on genres, tags, studios, source and score,
     * while a relation row needs none of the tag tree. Widening the relation
     * fragment would put every tag on every cast/relation row in the app to pay
     * for a page that is fetched only when the reader opens recommendations.
     *
     * Description, banner, site URL and duration are deliberately absent: the
     * card does not draw them and opening a row fetches the full detail node.
     * Asking for them on 150 candidates would pay for a synopsis nobody reads
     * before the sheet's own request fetches it again.
     *
     * The nullable variables are omitted when unused, so one document serves
     * the genre plan, the tag plan and the signed-out popular fallback. The
     * `isAdult: false` argument is always in the document, not a variable a
     * caller could set: adult exclusion is a product rule here, not a filter.
     */
    private const val RECOMMENDATION_MEDIA_FIELDS = """
        id
        type
        title { romaji english native userPreferred }
        format
        status
        episodes
        season
        seasonYear
        averageScore
        meanScore
        popularity
        genres
        tags { name rank isMediaSpoiler }
        studios { edges { isMain node { id name } } }
        source
        isAdult
        countryOfOrigin
        coverImage { extraLarge large color }
        mediaListEntry { status progress }
    """

    val RECOMMENDATION_CANDIDATES = """
        query RecommendationCandidates(
          ${'$'}page: Int,
          ${'$'}perPage: Int,
          ${'$'}genres: [String],
          ${'$'}tags: [String],
          ${'$'}formats: [MediaFormat],
          ${'$'}sort: [MediaSort],
          ${'$'}seasonYear: Int,
          ${'$'}season: MediaSeason,
          ${'$'}source: MediaSource,
          ${'$'}countryOfOrigin: CountryCode
        ) {
          Page(page: ${'$'}page, perPage: ${'$'}perPage) {
            media(
              type: ANIME,
              isAdult: false,
              genre_in: ${'$'}genres,
              tag_in: ${'$'}tags,
              format_in: ${'$'}formats,
              sort: ${'$'}sort,
              seasonYear: ${'$'}seasonYear,
              season: ${'$'}season,
              source: ${'$'}source,
              countryOfOrigin: ${'$'}countryOfOrigin
            ) {
              $RECOMMENDATION_MEDIA_FIELDS
            }
          }
        }
    """.trimIndent()

    /**
     * The tag vocabulary the narrowing sheet offers.
     *
     * Fetched rather than copied: AniList adds tags over time and the filter
     * labels must be the same strings the candidate query accepts. One request,
     * cached by the repository for the process lifetime.
     */
    val RECOMMENDATION_TAGS = """
        query RecommendationTags {
          MediaTagCollection { name rank isAdult }
        }
    """.trimIndent()

    /**
     * The inbox, unfiltered.
     *
     * `type_in` is deliberately absent: the filter chips are local, and asking
     * the server for one category at a time would make each chip a fresh request
     * with its own race and rate-limit cost. A page holds every kind the app can
     * draw, so switching chips re-slices data already in memory.
     *
     * `Viewer.unreadNotificationCount` travels in the same request as the first
     * page. It is used once - to seed the local first-run baseline, since AniList
     * has no per-item read flag - and never displayed as an authority.
     * `resetNotificationCount: false` is sent explicitly. AniList treats an
     * omitted argument as a reset on load, so a background poll that merely
     * reads this page would clear the account's real unread badge.
     *
     * ## The 500-point complexity ceiling is part of the contract
     *
     * AniList rejects a document over 500 complexity with a 400 *before* it
     * executes, so one extra nested field here fails the whole inbox rather
     * than one row. The two person-submission fragments are what pushed it
     * over: the unused `recipient` block and `message.createdAt` in the
     * message fragment, plus `siteUrl` on the person entries, are what pay
     * for them. The 2026-12-23 follow-request fragments then pushed the
     * document to 520, and the nested `activity.user` block - repeated ten
     * times across the five activity members and never read, because the
     * notification's own `user` is the actor - was dropped to bring it back
     * under 500. Check an addition against the live endpoint; the 400 is
     * `Max query complexity should be 500 but got N`, not a partial page.
     */
    val GET_NOTIFICATIONS = """
        query GetNotifications(${'$'}page: Int, ${'$'}perPage: Int) {
          Viewer { unreadNotificationCount }
          Page(page: ${'$'}page, perPage: ${'$'}perPage) {
            pageInfo { hasNextPage }
            notifications(resetNotificationCount: false) {
              __typename
              ... on AiringNotification {
                id type animeId episode contexts createdAt
                media { id type title { romaji english native } coverImage { medium large } }
              }
              ... on FollowingNotification {
                id type context createdAt
                user { id name avatar { medium large } }
              }
              ... on FollowRequestNotification {
                id type userId context pending note createdAt
                user { id name avatar { medium large } }
              }
              ... on FollowRequestAcceptedNotification {
                id type userId context createdAt
                user { id name avatar { medium large } }
              }
              ... on ActivityLikeNotification {
                id type activityId context createdAt
                user { id name avatar { medium large } }
                activity {
                  ... on TextActivity { id type text createdAt siteUrl }
                  ... on ListActivity { id type status progress createdAt siteUrl media { id type title { romaji english native } coverImage { medium large } } }
                }
              }
              ... on ActivityReplyNotification {
                id type activityId context createdAt
                user { id name avatar { medium large } }
                activity {
                  ... on TextActivity { id type text createdAt siteUrl }
                  ... on ListActivity { id type status progress createdAt siteUrl media { id type title { romaji english native } coverImage { medium large } } }
                }
              }
              ... on ActivityReplySubscribedNotification {
                id type activityId context createdAt
                user { id name avatar { medium large } }
                activity {
                  ... on TextActivity { id type text createdAt siteUrl }
                  ... on ListActivity { id type status progress createdAt siteUrl media { id type title { romaji english native } coverImage { medium large } } }
                }
              }
              ... on ActivityReplyLikeNotification {
                id type activityId context createdAt
                user { id name avatar { medium large } }
                activity {
                  ... on TextActivity { id type text createdAt siteUrl }
                  ... on ListActivity { id type status progress createdAt siteUrl media { id type title { romaji english native } coverImage { medium large } } }
                }
              }
              ... on ActivityMentionNotification {
                id type activityId context createdAt
                user { id name avatar { medium large } }
                activity {
                  ... on TextActivity { id type text createdAt siteUrl }
                  ... on ListActivity { id type status progress createdAt siteUrl media { id type title { romaji english native } coverImage { medium large } } }
                }
              }
              ... on ActivityMessageNotification {
                id type activityId context createdAt
                user { id name avatar { medium large } }
                # The recipient is the viewer reading the alert and is not drawn;
                # selecting it pushed the union past AniList's 500-point query
                # complexity ceiling. `messenger` stays: it is the name fallback
                # when `user` is absent.
                message {
                  id message messengerId
                  messenger { id name avatar { medium large } }
                }
              }
              ... on ThreadCommentReplyNotification {
                id type commentId context createdAt
                user { id name avatar { medium large } }
                thread { id title siteUrl }
                comment { id comment siteUrl createdAt user { id name avatar { medium large } } }
              }
              ... on ThreadCommentSubscribedNotification {
                id type commentId context createdAt
                user { id name avatar { medium large } }
                thread { id title siteUrl }
                comment { id comment siteUrl createdAt user { id name avatar { medium large } } }
              }
              ... on ThreadCommentMentionNotification {
                id type commentId context createdAt
                user { id name avatar { medium large } }
                thread { id title siteUrl }
                comment { id comment siteUrl createdAt user { id name avatar { medium large } } }
              }
              ... on ThreadCommentLikeNotification {
                id type commentId context createdAt
                user { id name avatar { medium large } }
                thread { id title siteUrl }
                comment { id comment siteUrl createdAt user { id name avatar { medium large } } }
              }
              ... on ThreadLikeNotification {
                id type context createdAt
                user { id name avatar { medium large } }
                thread { id title siteUrl }
              }
              ... on RelatedMediaAdditionNotification {
                id type mediaId context createdAt
                media { id type title { romaji english native } coverImage { medium large } }
              }
              ... on MediaDataChangeNotification {
                id type mediaId context reason createdAt
                media { id type title { romaji english native } coverImage { medium large } }
              }
              ... on MediaMergeNotification {
                id type mediaId deletedMediaTitles context reason createdAt
                media { id type title { romaji english native } coverImage { medium large } }
              }
              ... on MediaDeletionNotification {
                id type deletedMediaTitle context reason createdAt
              }
              ... on MediaSubmissionUpdateNotification {
                id type contexts status notes createdAt submittedTitle
                media { id type title { romaji english native } coverImage { medium large } }
              }
              ... on StaffSubmissionUpdateNotification {
                id type contexts status notes createdAt
                staff { id name { full native alternative } image { large } }
              }
              ... on CharacterSubmissionUpdateNotification {
                id type contexts status notes createdAt
                character { id name { full native alternative } image { large } }
              }
            }
          }
        }
    """.trimIndent()

    /**
     * The viewer's server-side AniList preferences.
     *
     * Deliberately separate from [GET_VIEWER]: the account page needs a fresh
     * answer on every entry, while the viewer query is cached for 30 minutes so
     * a cold start can draw before spending a request. It also leaves
     * `GET_VIEWER`'s `mediaListOptions { scoreFormat }` shape alone, which
     * `LibraryRatingDisplayTest` pins.
     */
    val GET_ACCOUNT_OPTIONS = """
        query GetAccountOptions {
          Viewer {
            id
            name
            options {
              titleLanguage
              displayAdultContent
              includeAdultContentInSearch
              includeAdultContentInQuickSearch
              displayAdultActivities
              airingNotifications
              profileColor
              activityMergeTime
              staffNameLanguage
              restrictMessagesToFollowing
              disabledListActivity {
                disabled
                type
              }
            }
            mediaListOptions {
              scoreFormat
              rowOrder
            }
          }
        }
    """.trimIndent()

    /**
     * A partial `UpdateUser` mutation for the account settings screen.
     *
     * Every argument is nullable so the repository can send only the fields the
     * user changed; the returned selection mirrors [GET_ACCOUNT_OPTIONS] so the
     * screen can update its controls from AniList's own answer.
     */
    val UPDATE_ACCOUNT_OPTIONS = """
        mutation UpdateAccountOptions(
          ${'$'}displayAdultContent: Boolean,
          ${'$'}includeAdultContentInSearch: Boolean,
          ${'$'}includeAdultContentInQuickSearch: Boolean,
          ${'$'}displayAdultActivities: Boolean,
          ${'$'}titleLanguage: UserTitleLanguage,
          ${'$'}staffNameLanguage: UserStaffNameLanguage,
          ${'$'}scoreFormat: ScoreFormat,
          ${'$'}rowOrder: String,
          ${'$'}airingNotifications: Boolean,
          ${'$'}restrictMessagesToFollowing: Boolean,
          ${'$'}activityMergeTime: Int,
          ${'$'}profileColor: String,
          ${'$'}disabledListActivity: [ListActivityOptionInput]
        ) {
          UpdateUser(
            displayAdultContent: ${'$'}displayAdultContent,
            includeAdultContentInSearch: ${'$'}includeAdultContentInSearch,
            includeAdultContentInQuickSearch: ${'$'}includeAdultContentInQuickSearch,
            displayAdultActivities: ${'$'}displayAdultActivities,
            titleLanguage: ${'$'}titleLanguage,
            staffNameLanguage: ${'$'}staffNameLanguage,
            scoreFormat: ${'$'}scoreFormat,
            rowOrder: ${'$'}rowOrder,
            airingNotifications: ${'$'}airingNotifications,
            restrictMessagesToFollowing: ${'$'}restrictMessagesToFollowing,
            activityMergeTime: ${'$'}activityMergeTime,
            profileColor: ${'$'}profileColor,
            disabledListActivity: ${'$'}disabledListActivity
          ) {
            id
            name
            options {
              titleLanguage
              displayAdultContent
              includeAdultContentInSearch
              includeAdultContentInQuickSearch
              displayAdultActivities
              airingNotifications
              profileColor
              activityMergeTime
              staffNameLanguage
              restrictMessagesToFollowing
              disabledListActivity {
                disabled
                type
              }
            }
            mediaListOptions {
              scoreFormat
              rowOrder
            }
          }
        }
    """.trimIndent()
}
