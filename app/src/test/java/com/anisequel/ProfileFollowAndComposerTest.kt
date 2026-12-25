package com.anisequel

import com.anisequel.data.model.FollowRelationship
import com.anisequel.data.model.GraphQLResponse
import com.anisequel.data.model.ProfileActivity
import com.anisequel.data.model.ToggleFollowData
import com.anisequel.data.network.FlexibleStringAdapter
import com.anisequel.data.network.GraphQLQueries
import com.anisequel.data.repository.AniListRepository
import com.anisequel.domain.usecase.ContentLimits
import com.anisequel.domain.usecase.ContentLimits.ReplyVerdict
import com.anisequel.ui.viewmodel.ActivityComposerStore
import com.anisequel.ui.viewmodel.ProfileFollowStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The social writes' guard rails: the follow toggle cannot fire before its
 * confirmation (AniList's mutation flips both ways, so a doubled call undoes the
 * first), a failed toggle gives the relationship back, and the activity composer
 * keeps a dismissed draft without ever offering a posted one again.
 *
 * These pin the stores, not the composables: the confirmation dialog and the
 * sheets are drawn from this state, and a store that spent the mutation early or
 * twice would make the pixels irrelevant.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileFollowTest {

    /** A follow server that flips, counts, and can be told to fail. */
    private class FollowRepository(
        var following: Boolean = false,
        var follower: Boolean = false
    ) : AniListRepository by UnsupportedRepository {
        var calls = 0
        var failure: Throwable? = null
        var lastNote: String? = null
        var requested: Boolean? = null

        override suspend fun toggleFollow(
            userId: Int,
            note: String?
        ): Result<FollowRelationship> {
            calls++
            lastNote = note
            failure?.let { return Result.failure(it) }
            following = !following
            return Result.success(
                FollowRelationship(
                    id = userId,
                    isFollowing = following,
                    isFollower = follower,
                    isFollowRequested = requested
                )
            )
        }
    }

    private fun CoroutineScope.followStore(
        repository: FollowRepository,
        viewerId: Int? = 1,
        isDemo: Boolean = false
    ) = ProfileFollowStore(
        repository = repository,
        scope = this,
        viewerId = viewerId,
        isDemo = isDemo
    )

    @Test
    fun `no request is spent before the confirmation`() = runTest {
        val repository = FollowRepository()
        val store = followStore(repository)
        store.seed(userId = 2, isFollowing = false, isFollower = false)

        // A confirm with nothing armed is not a shortcut past the dialog.
        store.confirmToggle()
        advanceUntilIdle()

        assertEquals(0, repository.calls)
        assertFalse(store.state.value.isFollowing)
    }

    @Test
    fun `confirming executes once and adopts the server relationship`() = runTest {
        val repository = FollowRepository(follower = true)
        val store = followStore(repository)
        store.seed(userId = 2, isFollowing = false, isFollower = true)

        store.setConfirming(true)
        assertEquals(0, repository.calls)
        assertTrue(store.state.value.confirming)

        store.confirmToggle()
        // The second tap lands while the first is in flight: ToggleFollow flips
        // both ways, so letting it through would undo the follow just made.
        store.confirmToggle()
        advanceUntilIdle()

        assertEquals(1, repository.calls)
        val state = store.state.value
        assertTrue(state.isFollowing)
        assertTrue(state.isFollower)
        assertTrue("a followed-back follow is mutual, not just following", state.isMutual)
        assertFalse(state.isPending)
        assertFalse(state.confirming)
    }

    @Test
    fun `unfollowing goes through the same confirmation`() = runTest {
        val repository = FollowRepository(following = true)
        val store = followStore(repository)
        store.seed(userId = 2, isFollowing = true, isFollower = false)

        store.setConfirming(true)
        store.confirmToggle()
        advanceUntilIdle()

        assertEquals(1, repository.calls)
        assertFalse(store.state.value.isFollowing)
    }

    @Test
    fun `a follow the server does not set is a pending request, and tapping again withdraws it`() =
        runTest {
            // An approval-required account: ToggleFollow files a request and
            // answers isFollowing=false. The fake starts "following" so its
            // flip lands on false - the private-account answer.
            val repository = FollowRepository(following = true)
            val store = followStore(repository)
            store.seed(userId = 2, isFollowing = false, isFollower = false)

            store.setConfirming(true)
            store.confirmToggle()
            advanceUntilIdle()

            var state = store.state.value
            assertFalse(
                "a pending request must not report following - the badge would " +
                    "claim a follow AniList never granted",
                state.isFollowing
            )
            assertTrue(
                "the server not setting the flag after a follow tap is the " +
                    "request being filed",
                state.followRequested
            )

            // A refresh still reporting not-following keeps the request:
            // the flags alone would downgrade it to no relationship.
            store.seed(userId = 2, isFollowing = false, isFollower = true)
            state = store.state.value
            assertTrue(state.followRequested)
            assertTrue(state.isFollower)

            // Tapping again withdraws the request (the same ToggleFollow).
            store.setConfirming(true)
            store.confirmToggle()
            advanceUntilIdle()

            state = store.state.value
            assertFalse(
                "the withdrawal tap must clear the request, not re-file it",
                state.followRequested
            )
        }

    @Test
    fun `a failed toggle restores the previous relationship`() = runTest {
        val repository = FollowRepository().apply {
            failure = IllegalStateException("the socket closed")
        }
        val store = followStore(repository)
        store.seed(userId = 2, isFollowing = false, isFollower = true)

        store.setConfirming(true)
        store.confirmToggle()
        advanceUntilIdle()

        val state = store.state.value
        assertFalse(state.isFollowing)
        assertTrue(state.isFollower)
        assertFalse(state.isPending)
        assertEquals("the socket closed", state.error)
    }

    @Test
    fun `following yourself, signed out and in the demo are all refused`() = runTest {
        val repository = FollowRepository()

        val self = followStore(repository, viewerId = 2)
        self.seed(userId = 2, isFollowing = false, isFollower = false)
        self.setConfirming(true)
        self.confirmToggle()

        val signedOut = followStore(repository, viewerId = null)
        signedOut.seed(userId = 2, isFollowing = false, isFollower = false)
        signedOut.setConfirming(true)
        signedOut.confirmToggle()

        val demo = followStore(repository, isDemo = true)
        demo.seed(userId = 2, isFollowing = false, isFollower = false)
        demo.setConfirming(true)
        demo.confirmToggle()

        advanceUntilIdle()
        assertEquals(0, repository.calls)
    }

    @Test
    fun `one way following is not mutual, and seeding a new person disarms`() = runTest {
        val repository = FollowRepository()
        val store = followStore(repository)
        store.seed(userId = 2, isFollowing = true, isFollower = false)
        assertFalse(store.state.value.isMutual)

        store.setConfirming(true)
        // Opening somebody else must not leave a confirmation armed against them
        // with the previous person's name still on the dialog's terms.
        store.seed(userId = 3, isFollowing = false, isFollower = true)
        assertFalse(store.state.value.confirming)
        assertEquals(3, store.state.value.userId)
    }

    @Test
    fun `the server pending flag survives seeding and replaces the old inference`() = runTest {
        val repository = FollowRepository()
        val store = followStore(repository)
        store.seed(
            userId = 2,
            isFollowing = false,
            isFollower = false,
            isFollowRequested = true
        )
        assertTrue(store.state.value.followRequested)

        // An explicit false from the server clears a remembered request.
        store.seed(
            userId = 2,
            isFollowing = false,
            isFollower = false,
            isFollowRequested = false
        )
        assertFalse(store.state.value.followRequested)
    }

    @Test
    fun `a follow request note is forwarded with the toggle`() = runTest {
        val repository = FollowRepository()
        val store = followStore(repository)
        store.seed(
            userId = 2,
            isFollowing = false,
            isFollower = false,
            isFollowRequested = false
        )
        store.setConfirming(true)
        store.confirmToggle("please let me in")
        advanceUntilIdle()

        assertEquals("please let me in", repository.lastNote)
        assertTrue(store.state.value.isFollowing)
    }

    @Test
    fun `the server requested flag wins over the toggle inference`() = runTest {
        val repository = FollowRepository(following = true).apply { requested = true }
        val store = followStore(repository)
        store.seed(userId = 2, isFollowing = false, isFollower = false)

        store.setConfirming(true)
        store.confirmToggle()
        advanceUntilIdle()

        assertFalse(store.state.value.isFollowing)
        assertTrue(store.state.value.followRequested)
        assertTrue(GraphQLQueries.TOGGLE_FOLLOW.contains("isFollowRequested"))
    }

    @Test
    fun `a follow-request note is clipped to AniList's 400-character ceiling`() {
        val note = "x".repeat(ContentLimits.FOLLOW_REQUEST_NOTE_MAX + 10)
        assertEquals(
            ContentLimits.FOLLOW_REQUEST_NOTE_MAX,
            ContentLimits.clipFollowRequestNote(note).length
        )
        val emoji = "x".repeat(ContentLimits.FOLLOW_REQUEST_NOTE_MAX - 1) + "\uD83D\uDE00"
        val clipped = ContentLimits.clipFollowRequestNote(emoji)
        // The emoji straddles the ceiling, so the clip drops the whole code
        // point: one char under the cap and never a lone high surrogate.
        assertEquals(ContentLimits.FOLLOW_REQUEST_NOTE_MAX - 1, clipped.length)
        assertFalse(clipped.last().isHighSurrogate())
    }

    @Test
    fun `the toggle document carries the note and both relationship flags`() {
        assertTrue(GraphQLQueries.TOGGLE_FOLLOW.contains("ToggleFollow(userId:"))
        assertTrue(GraphQLQueries.TOGGLE_FOLLOW.contains("note:"))
        assertTrue(GraphQLQueries.TOGGLE_FOLLOW.contains("isFollowing"))
        assertTrue(GraphQLQueries.TOGGLE_FOLLOW.contains("isFollower"))
        assertTrue(GraphQLQueries.TOGGLE_FOLLOW.contains("isFollowRequested"))
        assertTrue(GraphQLQueries.GET_USER_OVERVIEW.contains("isFollowing"))
        assertTrue(GraphQLQueries.GET_USER_OVERVIEW.contains("isFollower"))
        assertTrue(GraphQLQueries.GET_USER_OVERVIEW.contains("isFollowRequested"))
        assertTrue(GraphQLQueries.GET_USER_BY_NAME.contains("isFollowing"))
    }

    @Test
    fun `the toggle response parses both directions`() {
        val moshi = Moshi.Builder()
            .add(String::class.java, FlexibleStringAdapter)
            .build()
        val type = Types.newParameterizedType(GraphQLResponse::class.java, ToggleFollowData::class.java)
        val parsed = moshi.adapter<GraphQLResponse<ToggleFollowData>>(type)
            .fromJson("""{"data":{"ToggleFollow":{"id":2,"isFollowing":true,"isFollower":false,"isFollowRequested":false}}}""")!!
        // The !! pair on this first line is load-bearing: it smart-casts
        // `data`/`user` for the two assertions below, which is why they
        // need (and warn about) no !! of their own.
        assertEquals(2, parsed.data!!.user!!.id)
        assertEquals(true, parsed.data.user.isFollowing)
        assertEquals(false, parsed.data.user.isFollower)
        assertEquals(false, parsed.data.user.isFollowRequested)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ActivityComposerDraftTest {

    private class PostRepository : AniListRepository by UnsupportedRepository {
        var calls = 0
        var failure: Throwable? = null

        override suspend fun postTextActivity(text: String): Result<ProfileActivity> {
            calls++
            failure?.let { return Result.failure(it) }
            return Result.success(ProfileActivity(id = 77, text = text))
        }
    }

    private fun CoroutineScope.composerStore(
        repository: PostRepository,
        enabled: Boolean = true,
        posted: MutableList<ProfileActivity> = mutableListOf()
    ) = ActivityComposerStore(
        repository = repository,
        scope = this,
        enabled = enabled,
        onPosted = { posted.add(it) }
    )

    @Test
    fun `a dismissed draft comes back on the next open`() = runTest {
        val store = composerStore(PostRepository())
        store.open()
        store.updateDraft("half a thought about the finale")
        store.dismiss()
        assertNull(store.state.value)

        store.open()
        assertEquals("half a thought about the finale", store.state.value!!.text)
    }

    @Test
    fun `a posted draft is not offered again`() = runTest {
        val repository = PostRepository()
        val posted = mutableListOf<ProfileActivity>()
        val store = composerStore(repository, posted = posted)
        store.open()
        store.updateDraft("a complete thought")
        store.post()
        advanceUntilIdle()

        assertEquals(1, posted.size)
        assertNull(store.state.value)

        store.open()
        assertEquals("", store.state.value!!.text)
    }

    @Test
    fun `a second post while one is in flight spends no second request`() = runTest {
        val repository = PostRepository()
        val store = composerStore(repository)
        store.open()
        store.updateDraft("a complete thought")

        store.post()
        store.post()
        advanceUntilIdle()

        assertEquals(1, repository.calls)
    }

    @Test
    fun `a failed post keeps the draft and the reason`() = runTest {
        val repository = PostRepository().apply {
            failure = IllegalStateException("AniList is having a nap")
        }
        val store = composerStore(repository)
        store.open()
        store.updateDraft("a complete thought")
        store.post()
        advanceUntilIdle()

        val state = store.state.value!!
        assertEquals("a complete thought", state.text)
        assertEquals("AniList is having a nap", state.error)
    }

    @Test
    fun `a disabled feed cannot open the composer at all`() = runTest {
        val store = composerStore(PostRepository(), enabled = false)
        store.open()
        assertNull(store.state.value)
    }
}

class MessageWindowLimitsTest {

    @Test
    fun `a one-character message is too short, a two-character one is sendable`() {
        assertEquals(
            ReplyVerdict.TooShort,
            ContentLimits.checkComposer("x", ContentLimits.MESSAGE_MIN, ContentLimits.MESSAGE_MAX)
        )
        assertEquals(
            ReplyVerdict.Valid,
            ContentLimits.checkComposer("ok", ContentLimits.MESSAGE_MIN, ContentLimits.MESSAGE_MAX)
        )
        assertEquals(
            ReplyVerdict.Blank,
            ContentLimits.checkComposer("   ", ContentLimits.MESSAGE_MIN, ContentLimits.MESSAGE_MAX)
        )
    }

    @Test
    fun `the message window matches the live SaveMessageActivity ceiling`() {
        val atCap = "x".repeat(ContentLimits.MESSAGE_MAX)
        assertEquals(ReplyVerdict.Valid, ContentLimits.checkComposer(atCap, ContentLimits.MESSAGE_MIN, ContentLimits.MESSAGE_MAX))
        assertEquals(
            ReplyVerdict.TooLong,
            ContentLimits.checkComposer(atCap + "x", ContentLimits.MESSAGE_MIN, ContentLimits.MESSAGE_MAX)
        )
        assertEquals(ContentLimits.MESSAGE_MAX, ContentLimits.clipTo(atCap + "xxx", ContentLimits.MESSAGE_MAX).length)
    }

    @Test
    fun `the generic window reproduces the reply window exactly`() {
        // The shared composer's verdicts feed the comment bar for comments too;
        // parameterising the window must not move a single reply verdict.
        for (text in listOf("", " ", "a", "ok", "x".repeat(ContentLimits.REPLY_MAX), "x".repeat(ContentLimits.REPLY_MAX + 1))) {
            assertEquals(
                ContentLimits.checkReply(text),
                ContentLimits.checkComposer(text, ContentLimits.REPLY_MIN, ContentLimits.REPLY_MAX)
            )
        }
    }
}
