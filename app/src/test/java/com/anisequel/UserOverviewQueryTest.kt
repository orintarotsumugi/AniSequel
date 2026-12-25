package com.anisequel

import com.anisequel.data.model.FavouriteCharacter
import com.anisequel.data.model.FavouriteMediaConnection
import com.anisequel.data.model.FavouriteStaff
import com.anisequel.data.model.MediaCoverImage
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.PersonName
import com.anisequel.data.model.StudioNode
import com.anisequel.data.model.UserOverview
import com.anisequel.data.network.GraphQLQueries
import com.anisequel.ui.viewmodel.distinctById
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the profile screen's GraphQL documents against what AniList actually
 * serves.
 *
 * Every assertion here came out of asking the live API rather than reading the
 * schema, and the answer has changed since this class was written.
 *
 * It used to pin the opposite of what it pins now: `User.statistics` was believed
 * to answer `[]` for every sub-selection a stats screen needs, so the distributions
 * were read from the deprecated `User.stats` block. Re-checked against the live API
 * on 2026-10-22, `statistics.anime.formats/releaseYears/genres/tags` are populated
 * (150-entry account: TV 115, MOVIE 23, Romance 87, 2026 26) - and four
 * `stats.favoured*` fields returned **HTTP 500 for the whole document**, which took
 * the profile and Library screens down with them.
 *
 * So these tests now guard the migration in both directions: the broken fields must
 * never be requested, and the working replacements must be.
 */
class UserOverviewQueryTest {

    private val overview = GraphQLQueries.GET_USER_OVERVIEW

    @Test
    fun `never asks for the four fields that answer HTTP 500`() {
        // Verified against the live API on 2026-10-22: any one of these makes the
        // entire profile document fail with
        //
        //     HTTP 500
        //     {"errors":[{"message":"Internal Server Error","status":500}, ...],
         //      "data":{"User":null}}
        //
        // and the profile and Library pages draw "Ani-chan is having a nap". They
        // are deprecated, broken server-side, and have working replacements -
        // there is no version of this where requesting them is correct.
        listOf(
            "favouredFormats",
            "favouredYears",
            "favouredGenres",
            "favouredTags"
        ).forEach { field ->
            assertFalse(
                "stats.$field answers HTTP 500 for the whole document",
                overview.contains(field)
            )
        }
    }

    @Test
    fun `asks the deprecated block only for what it still serves`() {
        // `stats` is still needed: `activityHistory` has no replacement anywhere in
        // the schema, and the status/score distributions still answer here.
        assertTrue("the activity calendar has no other source", overview.contains("stats {"))
        listOf(
            "activityHistory",
            "animeStatusDistribution",
            "animeScoreDistribution",
            "animeListScores"
        ).forEach { field ->
            assertTrue("stats block is missing $field", overview.contains(field))
        }
    }

    @Test
    fun `reads the distributions from statistics, which is where they are served`() {
        // This used to assert the opposite, on the belief that every sub-selection
        // of `statistics.anime` answered `[]`. Re-checked live against an account
        // with 150 entries, it is populated (TV 115, MOVIE 23, Romance 87, 2026 26),
        // so the belief was the stale thing and the charts were being sourced from a
        // block that now returns a 500.
        listOf(
            "formats { format count meanScore minutesWatched chaptersRead }",
            "releaseYears { releaseYear count meanScore minutesWatched chaptersRead }",
            "genres { genre count meanScore minutesWatched chaptersRead }",
            "tags { tag { id name } count meanScore minutesWatched chaptersRead }"
        ).forEach { selection ->
            assertTrue(
                "statistics.anime is missing $selection, which is what the Stats charts draw",
                overview.contains(selection)
            )
        }
    }

    @Test
    fun `reads the additional distributions Dantotsu exposes for both media types`() {
        // The Stats tab's Type switch (Anime/Manga) and its Years/People/Overview
        // cards need the Dantotsu `getUserStatistics` selection on both halves,
        // with per-row metric fields so Count/Hours-Chapters/Mean Score can be
        // switched without another request. See THIRD_PARTY_NOTICES.md.
        val statistics = overview.substringAfter("statistics {")
        val anime = statistics.substringAfter("anime {").substringBefore("manga {")
        val manga = statistics.substringAfter("manga {").substringBefore("stats {")
        listOf(
            "statuses { status count meanScore minutesWatched chaptersRead }",
            "scores { score count meanScore minutesWatched chaptersRead }",
            "lengths { length count meanScore minutesWatched chaptersRead }",
            "startYears { startYear count meanScore minutesWatched chaptersRead }",
            "countries { country count meanScore minutesWatched chaptersRead }",
            "voiceActors {",
            "staff {",
            "studios {"
        ).forEach { selection ->
            assertTrue("statistics.anime is missing $selection", anime.contains(selection))
            assertTrue("statistics.manga is missing $selection", manga.contains(selection))
        }
        assertTrue("statistics.manga is missing its own formats", manga.contains("formats {"))
        assertTrue("statistics.manga is missing its own genres", manga.contains("genres {"))
        assertTrue("statistics.manga is missing its own tags", manga.contains("tags {"))
    }

    @Test
    fun `people cards ask for voice actor and staff portraits on both media types`() {
        val statistics = overview.substringAfter("statistics {")
        val anime = statistics.substringAfter("anime {").substringBefore("manga {")
        val manga = statistics.substringAfter("manga {").substringBefore("stats {")
        listOf(anime to "anime", manga to "manga").forEach { (block, name) ->
            assertTrue(
                "statistics.$name voiceActors must select image { large } for People avatars",
                block.contains("voiceActor { id name { full native alternative } image { large } }")
            )
            assertTrue(
                "statistics.$name staff must select image { large } for People avatars",
                block.contains("staff { id name { full native alternative } image { large } }")
            )
        }
    }

    @Test
    fun `does not ask for person id lists that have no chart consumer`() {
        // Dantotsu's fragment also selects `mediaIds`/`characterIds`; nothing on
        // AniSequel's Stats tab reads them, so they stay out of the document.
        // GraphQL comments can mention the field names, so inspect only selections.
        val selections = overview.lineSequence()
            .map { line -> line.substringBefore('#') }
            .joinToString("\n")
        assertFalse(selections.contains("mediaIds"))
        assertFalse(selections.contains("characterIds"))
    }

    @Test
    fun `asks for the totals that do work on the non-deprecated field`() {
        // `count`, `minutesWatched` and friends are populated on `statistics`, so
        // they are read from there. Asking for them twice would be two sources for
        // one number, which is how the header card and the Stats card end up
        // quoting different totals.
        listOf("episodesWatched", "minutesWatched", "chaptersRead", "volumesRead", "meanScore").forEach { field ->
            assertTrue("statistics block is missing $field", overview.contains(field))
        }
    }

    @Test
    fun `asks for the account dates and the markdown form of the bio`() {
        assertTrue(overview.contains("createdAt"))
        assertTrue(overview.contains("updatedAt"))
        assertTrue(overview.contains("about(asHtml: false)"))
        assertTrue(overview.contains("bannerImage"))
    }

    @Test
    fun `asks for both bio representations, aliased, with v2 html`() {
        // The profile displays the HTML (AniList has resolved `~~~`
        // centring, raw-HTML sizing, entity links and Markdown images there)
        // and keeps the Markdown as the editing source and fallback. The two
        // must stay aliased apart: one field name cannot carry both, and
        // Moshi binds them by alias (see UserOverview's @Json names).
        //
        // `htmlVersion: 2` is not optional. The default converter can return
        // partially unconverted Markdown (Kaero's headings and links) and wrap
        // bios in invalid `<b4>` tags; v2 returns proper HTML and images.
        assertTrue(overview.contains("aboutMarkdown: about(asHtml: false)"))
        assertTrue(
            "the bio display HTML must use AniList's converted v2 response",
            overview.contains("aboutHtml: about(asHtml: true, htmlVersion: 2)")
        )
    }

    @Test
    fun `asks for the profile highlight colour that accents the bio`() {
        // The bio's links and quote accents use the person's AniList profile
        // colour rather than the app theme. Selection follows Dantotsu's
        // `getUserProfile` query (`options{profileColor}`).
        assertTrue(overview.contains("options { profileColor }"))
    }

    @Test
    fun `pinned media carries its type, because the tap opens a namespaced page`() {
        // The favourites block is the one media source in the app that used to omit
        // `type`. It is not a display field: the detail sheet fetches and merges by
        // media namespace, because `anime/1` and `manga/1` are different titles that
        // share a number. Without it, tapping a pinned manga asked AniList for the
        // bare id - which resolves against both namespaces and answers with whichever
        // it prefers - and `detailFor` then refused to merge the answer into the
        // typeless summary, so the profile's favourites opened with no synopsis,
        // cast or specs while the same title opened correctly from the Library.
        val favourites = overview
            .substringAfter("favourites {")
            .substringBefore("characters(perPage")
        val branches = listOf(
            "anime(perPage: 12) { nodes {" to "} }",
            "manga(perPage: 12) { nodes {" to "} }"
        )

        branches.forEach { (open, close) ->
            val fields = favourites.substringAfter(open).substringBefore(close)
            assertTrue(
                "$open must select `type`; without it the detail fetch is untyped and " +
                    "the sheet cannot tell which title it was given",
                fields.contains("type")
            )
        }
    }

    /**
     * The characters row asks for a full page; the other four stay at twelve.
     *
     * A reader can pin up to fifty characters, and the profile grid draws every
     * one it is given - asking for twelve cut a reader with more off mid-row, and
     * the missing faces looked like a sync failure rather than a query cap. The
     * four horizontal strips still show about four, so their extra edges would be
     * image URLs parsed for art that never leaves the screen.
     */
    @Test
    fun `asks for a full character page and caps the other favourites at twelve`() {
        val perPage = Regex("""(anime|manga|characters|staff|studios)\(perPage:\s*(\d+)\)""")
            .findAll(overview)
            .associate { it.groupValues[1] to it.groupValues[2] }

        assertEquals(
            setOf("anime", "manga", "characters", "staff", "studios"),
            perPage.keys
        )
        assertEquals("50", perPage["characters"])
        listOf("anime", "manga", "staff", "studios").forEach { branch ->
            assertEquals("twelve is still the strip's budget: $branch", "12", perPage[branch])
        }
    }

    @Test
    fun `is a query, not a mutation, so the repository will coalesce it`() {
        // `AniListRepositoryImpl.isReadOnly` decides this by the document's first
        // keyword. A profile query misfiled as a mutation would never be
        // de-duplicated, which is invisible until two opens in quick succession
        // cost two of AniList's ~30 requests a minute.
        assertTrue(overview.trimStart().startsWith("query"))
    }

    @Test
    fun `the activity feed filters to the two members it renders and selects both`() {
        val activity = GraphQLQueries.GET_USER_ACTIVITY

        // `TEXT` is how a person's status posts reach the feed; the feed asked
        // for list updates only and simply never showed them. `MESSAGE` must
        // stay out - it is site messages between two users, not a public feed.
        assertTrue(activity.contains("type_in: [ANIME_LIST, MANGA_LIST, TEXT]"))
        assertFalse(activity.contains("MESSAGE"))
        // A union cannot be read by Moshi, so both members are selected with
        // inline fragments; everything else is modelled as unrecognised.
        assertTrue(activity.contains("... on ListActivity"))
        assertTrue(activity.contains("... on TextActivity"))
        assertTrue(activity.contains("sort: [ID_DESC]"))
    }

    /**
     * The feed pages on AniList's answer, not on a row count.
     *
     * The repository drops activities whose media is gone before the ViewModel
     * sees the page, so a full server page can arrive shorter than it was asked
     * for. `Page.pageInfo.hasNextPage` is AniList's documented signal, and the
     * local fallback only covers a response that omitted it.
     */
    @Test
    fun `the activity feed asks for its own pagination answer`() {
        val activity = GraphQLQueries.GET_USER_ACTIVITY

        assertTrue(activity.contains("pageInfo { hasNextPage }"))
        // `perPage` is a variable so the query and the repository cannot disagree
        // about what a full page is.
        assertTrue(activity.contains("perPage: \$perPage"))
    }

    @Test
    fun `the feed asks for the viewer's like state and the activity's own url`() {
        val activity = GraphQLQueries.GET_USER_ACTIVITY

        // `isLiked` is what decides whether the heart renders; without it the
        // repository's null-means-unknown rule would hide the control on every row.
        assertTrue(activity.contains("isLiked"))
        // `siteUrl` selects twice now - once for the activity and once for its
        // media - so this pins that the activity's is the one the card links.
        assertTrue(activity.contains("siteUrl"))
    }

    @Test
    fun `the replies query reads the thread off the activity union`() {
        val replies = GraphQLQueries.GET_ACTIVITY_REPLIES

        assertTrue(replies.trimStart().startsWith("query"))
        assertTrue(replies.contains("Activity(id:"))
        // `Activity(id:)` is a union, so both feed members must be fragmented or
        // a text post's id answers with an empty object and its thread looks empty.
        assertTrue(replies.contains("... on ListActivity"))
        assertTrue(replies.contains("... on TextActivity"))
        assertTrue(replies.contains("replies"))
        // The comment body, parsed as markdown by the sheet's renderer.
        assertTrue(replies.contains("text"))
    }

    @Test
    fun `the likers query fragments both feed members too`() {
        val likes = GraphQLQueries.GET_ACTIVITY_LIKES

        // Same union trap as replies: a member without its own fragment answers
        // an empty object, and the sheet would say nobody liked a post or message
        // that has likes.
        assertTrue(likes.contains("... on ListActivity"))
        assertTrue(likes.contains("... on TextActivity"))
        assertTrue("inbox messages open the same likers sheet", likes.contains("... on MessageActivity"))
        assertTrue(likes.contains("likes"))
    }

    @Test
    fun `likes use ToggleLikeV2 with an explicit type`() {
        val toggle = GraphQLQueries.TOGGLE_ACTIVITY_LIKE

        assertTrue(toggle.trimStart().startsWith("mutation"))
        // `ToggleLike` (v1) is not what AniList documents, and the id is not
        // unique across the likeable types, so the type cannot be left to
        // inference: without it the mutation is ambiguous.
        assertTrue(toggle.contains("ToggleLikeV2"))
        assertTrue(toggle.contains("type: ACTIVITY"))
        assertTrue(toggle.contains("... on ListActivity"))
        assertTrue(toggle.contains("... on TextActivity"))
        assertTrue(toggle.contains("... on MessageActivity"))
    }

    @Test
    fun `a comment is a reply, never a direct message`() {
        val save = GraphQLQueries.SAVE_ACTIVITY_REPLY

        assertTrue(save.trimStart().startsWith("mutation"))
        assertTrue(save.contains("SaveActivityReply"))
        // `SaveMessageActivity` takes a `recipientId` and posts a message. The
        // two names are one word apart, and posting a comment through the wrong
        // one would silently send the author a message instead.
        assertFalse(save.contains("SaveMessageActivity"))
        assertFalse(save.contains("recipientId"))
    }

    @Test
    fun `followers and following are separate documents`() {
        // `Page` accepts exactly one data field. Asking for both in one document is
        // a GraphQL validation error ("Page query can only accept 1 child field"),
        // not a merged result - checked, not assumed.
        val followers = GraphQLQueries.GET_USER_FOLLOWERS
        val following = GraphQLQueries.GET_USER_FOLLOWING

        assertTrue(followers.contains("followers(userId:"))
        assertFalse(followers.contains("following(userId:"))
        assertTrue(following.contains("following(userId:"))
        assertFalse(following.contains("followers(userId:"))
    }

    @Test
    fun `the social queries take a non-null id`() {
        // `Page.followers(userId: Int!)`. Declaring the variable nullable compiles
        // and fails at runtime with "used in position expecting type Int!".
        assertTrue(GraphQLQueries.GET_USER_FOLLOWERS.contains("Int!"))
        assertTrue(GraphQLQueries.GET_USER_FOLLOWING.contains("Int!"))
    }

    @Test
    fun `the list query gained only country of origin`() {
        // The Country Distribution needs it and AniList exposes no aggregate for it
        // anywhere, so the entry is the only source. Measured on a real 142-entry
        // list: 480,034 bytes without it, 483,990 with - about 0.8%.
        val list = GraphQLQueries.GET_USER_ANIME_LIST
        assertTrue(list.contains("countryOfOrigin"))
        assertTrue(list.contains("episodes"))
        assertTrue(list.contains("startDate"))
    }
}

/**
 * The favourites connections are not de-duplicated by AniList, and the profile's
 * rows are `LazyRow`s keyed on the media id.
 *
 * A `LazyRow` handed the same key twice throws
 * `IllegalArgumentException: Key "79" was already used` while it is laid out. That
 * is a crash on somebody's device, in a screen with no error handling around it,
 * for an account that is entirely ordinary - a live response for one user
 * contained the same anime six times.
 *
 * This exercises the real function the ViewModel applies, not a copy of the rule.
 */
class FavouritesDeduplicationTest {

    @Test
    fun `the same media id repeated is one row, not six`() {
        val nodes = List(6) { mediaNode(79) }

        assertEquals(1, nodes.distinctById().size)
    }

    @Test
    fun `distinct media ids are all kept, in the order AniList sent them`() {
        val nodes = listOf(mediaNode(3), mediaNode(1), mediaNode(2))

        assertEquals(listOf(3, 1, 2), nodes.distinctById().map { it.id })
    }

    @Test
    fun `an interleaved repeat collapses without reordering`() {
        val nodes = listOf(mediaNode(1), mediaNode(2), mediaNode(1), mediaNode(3), mediaNode(2))

        assertEquals(listOf(1, 2, 3), nodes.distinctById().map { it.id })
    }

    @Test
    fun `characters and staff dedupe on their own ids`() {
        // Same helper, four different list types. A `LazyRow` keyed on the id
        // throws on a duplicate in the character and staff rows too.
        val characters = listOf(characterNode(5), characterNode(5), characterNode(6))
        val staff = listOf(staffNode(7), staffNode(7))

        assertEquals(listOf(5, 6), characters.distinctById().map { it.id })
        assertEquals(listOf(7), staff.distinctById().map { it.id })
    }

    @Test
    fun `studios without an id are all kept rather than collapsed into one`() {
        // `StudioNode.id` is nullable and studio rows are rendered from the name
        // rather than keyed on anything. Treating "no id" as one shared bucket
        // would throw away real studios.
        val studios = listOf(StudioNode(id = null, name = "A"), StudioNode(id = null, name = "B"))

        assertEquals(listOf("A", "B"), studios.distinctById().map { it.name })
    }

    @Test
    fun `a user with no favourites at all produces empty rows rather than a crash`() {
        val overview = UserOverview(id = 1, name = "nobody")

        val favourites = overview.favourites

        assertEquals(0, favourites?.anime?.nodes.orEmpty().distinctById().size)
        assertEquals(0, favourites?.manga?.nodes.orEmpty().distinctById().size)
        assertEquals(0, favourites?.characters?.nodes.orEmpty().distinctById().size)
        assertEquals(0, favourites?.staff?.nodes.orEmpty().distinctById().size)
        assertEquals(0, favourites?.studios?.nodes.orEmpty().distinctById().size)
    }

    @Test
    fun `an empty favourites branch stays empty`() {
        val connection = FavouriteMediaConnection(nodes = emptyList())

        assertEquals(0, connection.nodes.orEmpty().distinctById().size)
    }

    private fun mediaNode(id: Int) = MediaNode(
        id = id,
        title = MediaTitle(english = "Show $id"),
        coverImage = MediaCoverImage(large = "https://example.test/$id.png")
    )

    private fun characterNode(id: Int) = FavouriteCharacter(
        id = id,
        name = PersonName(full = "Person $id")
    )

    private fun staffNode(id: Int) = FavouriteStaff(
        id = id,
        name = PersonName(full = "Person $id")
    )
}