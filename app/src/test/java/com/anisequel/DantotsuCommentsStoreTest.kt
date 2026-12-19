package com.anisequel

import com.anisequel.data.model.DantotsuAuthResponse
import com.anisequel.data.model.DantotsuCommentDto
import com.anisequel.data.model.DantotsuCommentsPageResponse
import com.anisequel.data.model.DantotsuNotificationsResponse
import com.anisequel.data.model.DantotsuUserDto
import com.anisequel.data.model.DantotsuUserResponse
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.SimpleMediaListEntry
import com.anisequel.data.network.DantotsuCommentsApi
import com.anisequel.data.repository.AuthRepository
import com.anisequel.data.repository.CachedDantotsuSession
import com.anisequel.data.repository.DantotsuCommentsRepository
import com.anisequel.data.repository.DantotsuSessionStorage
import com.anisequel.ui.viewmodel.DantotsuCommentsStore
import com.anisequel.ui.viewmodel.DantotsuPostOutcome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class DantotsuCommentsStoreTest {

    private class InMemorySessionStorage : DantotsuSessionStorage {
        private var session: CachedDantotsuSession? = null
        private val rulesFlow = MutableStateFlow(false)

        override val rulesAcceptedFlow: Flow<Boolean> = rulesFlow
        override suspend fun hasAcceptedRules(): Boolean = rulesFlow.value
        override suspend fun setRulesAccepted(accepted: Boolean) {
            rulesFlow.value = accepted
        }
        override suspend fun readSession(): CachedDantotsuSession? = session
        override suspend fun saveSession(session: CachedDantotsuSession) {
            this.session = session
        }
        override suspend fun clearSession() {
            session = null
        }
    }

    private class FakeAuthRepository(initialToken: String?) : AuthRepository {
        private val tokenFlow = MutableStateFlow(initialToken)
        override val accessTokenFlow: Flow<String?> = tokenFlow
        override val clientIdFlow: Flow<String> = MutableStateFlow("52542")
        override fun cachedAccessToken(): String? = tokenFlow.value
        override suspend fun saveAccessToken(token: String) {
            tokenFlow.value = token
        }
        override suspend fun saveClientId(clientId: String) = Unit
        override suspend fun clearAccessToken() {
            tokenFlow.value = null
        }
        override suspend fun getAccessToken(): String? = tokenFlow.value
        override suspend fun getClientId(): String = "52542"
    }

    private class FakeDantotsuCommentsApi : DantotsuCommentsApi {
        var lastPostedTag: Int? = null
        var lastPostedParentId: Int? = null
        var postGate: CompletableDeferred<Unit>? = null
        var editGate: CompletableDeferred<Unit>? = null
        var postCalls = 0
        var editCalls = 0
        var failNextVote = false
        /** Holds page 2 so a test can cancel a pagination call in flight. */
        var pageTwoGate: CompletableDeferred<Unit>? = null
        var commentsResponse = DantotsuCommentsPageResponse(
            comments = listOf(
                DantotsuCommentDto(
                    commentId = 10,
                    userId = "999",
                    mediaId = 16498,
                    content = "First!",
                    timestamp = "2026-01-01T00:00:00.000Z",
                    upvotes = 4,
                    downvotes = 1,
                    userVoteType = 0,
                    username = "Levi"
                )
            ),
            totalPages = 1
        )

        override suspend fun authenticate(anilistToken: String): Response<DantotsuAuthResponse> =
            Response.success(
                DantotsuAuthResponse(
                    authToken = "dantotsu-jwt",
                    user = DantotsuUserDto(userId = "123", username = "Eren")
                )
            )

        override suspend fun getUser(authToken: String): Response<DantotsuUserResponse> =
            Response.success(
                DantotsuUserResponse(
                    user = DantotsuUserDto(userId = "123", username = "Eren")
                )
            )

        override suspend fun getComments(
            mediaId: Int,
            page: Int,
            tag: Int?,
            sort: String?,
            authToken: String?
        ): Response<DantotsuCommentsPageResponse> {
            if (page == 2) pageTwoGate?.await()
            return Response.success(commentsResponse)
        }

        override suspend fun getReplies(
            parentId: Int,
            page: Int,
            authToken: String?
        ): Response<DantotsuCommentsPageResponse> =
            Response.success(DantotsuCommentsPageResponse(emptyList(), 1))

        override suspend fun getSingleComment(
            commentId: Int,
            authToken: String?
        ): Response<DantotsuCommentDto> = Response.error(404, "".toResponseBody("application/json".toMediaType()))

        override suspend fun postComment(
            authToken: String,
            userId: String,
            mediaId: Int,
            content: String,
            tag: Int?,
            parentCommentId: Int?
        ): Response<DantotsuCommentDto> {
            postCalls++
            postGate?.await()
            lastPostedTag = tag
            lastPostedParentId = parentCommentId
            return Response.success(
                DantotsuCommentDto(
                    commentId = 55,
                    userId = userId,
                    mediaId = mediaId,
                    parentCommentId = parentCommentId,
                    content = content,
                    timestamp = "2026-01-02T00:00:00.000Z",
                    tag = tag
                )
            )
        }

        override suspend fun vote(
            authToken: String,
            commentId: Int,
            voteType: Int
        ): Response<ResponseBody> {
            return if (failNextVote) {
                Response.error(500, """{"message":"Server error"}""".toResponseBody("application/json".toMediaType()))
            } else {
                Response.success("".toResponseBody("text/plain".toMediaType()))
            }
        }

        override suspend fun editComment(
            authToken: String,
            commentId: Int,
            content: String
        ): Response<ResponseBody> {
            editCalls++
            editGate?.await()
            return Response.success("".toResponseBody("text/plain".toMediaType()))
        }

        override suspend fun deleteComment(
            authToken: String,
            commentId: Int
        ): Response<ResponseBody> = Response.success("".toResponseBody("text/plain".toMediaType()))

        override suspend fun reportComment(
            authToken: String,
            commentId: Int,
            username: String,
            mediaName: String,
            reporter: String,
            reportedId: String
        ): Response<ResponseBody> = Response.success("".toResponseBody("text/plain".toMediaType()))

        override suspend fun getNotifications(authToken: String): Response<DantotsuNotificationsResponse> =
            Response.success(DantotsuNotificationsResponse(emptyList()))
    }

    private fun buildRepo(api: FakeDantotsuCommentsApi): DantotsuCommentsRepository =
        DantotsuCommentsRepository(
            sessionStore = InMemorySessionStorage(),
            authRepository = FakeAuthRepository("anilist-oauth-token"),
            api = api
        )

    @Test
    fun `posting top-level comment automatically attaches progress tag without prompting`() = runTest {
        val api = FakeDantotsuCommentsApi()
        val repo = buildRepo(api)
        val media = MediaNode(
            id = 16498,
            type = "ANIME",
            status = "FINISHED",
            episodes = 25,
            mediaListEntry = SimpleMediaListEntry(status = "CURRENT", progress = 8)
        )

        val commentsStore = DantotsuCommentsStore(
            repository = repo,
            scope = backgroundScope,
            initialMedia = media,
            isDemo = false,
            lazyStart = false
        )
        runCurrent()

        assertEquals(8, commentsStore.state.value.autoTag)
        assertEquals(8, commentsStore.state.value.composerTag)

        // First submission requires one-time rules acceptance.
        val firstAttempt = commentsStore.submitComment("Amazing episode!")
        assertEquals(DantotsuPostOutcome.NeedsRulesAcceptance, firstAttempt)

        commentsStore.acceptRules()
        val secondAttempt = commentsStore.submitComment("Amazing episode!")
        assertEquals(DantotsuPostOutcome.Posted, secondAttempt)
        assertEquals(8, api.lastPostedTag)
        assertEquals(null, api.lastPostedParentId)
        assertEquals(55, commentsStore.state.value.nodes.first().comment.id)
    }

    @Test
    fun `a second submit while a post is in flight is refused`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val api = FakeDantotsuCommentsApi().apply { postGate = gate }
        val repo = buildRepo(api)
        val media = MediaNode(id = 16498, type = "ANIME", status = "FINISHED", episodes = 25)
        val commentsStore = DantotsuCommentsStore(
            repository = repo,
            scope = backgroundScope,
            initialMedia = media,
            isDemo = false,
            lazyStart = false
        )
        runCurrent()
        commentsStore.acceptRules()

        var first: DantotsuPostOutcome? = null
        val job = launch { first = commentsStore.submitComment("First post") }
        runCurrent()
        assertTrue("the post should be in flight", commentsStore.state.value.isPosting)

        val second = commentsStore.submitComment("Second post")
        assertEquals("a double tap must not send a second post", DantotsuPostOutcome.Failed, second)
        assertEquals(1, api.postCalls)

        gate.complete(Unit)
        runCurrent()
        assertTrue(job.isCompleted)
        assertEquals(DantotsuPostOutcome.Posted, first)
        assertEquals(1, api.postCalls)
    }

    @Test
    fun `a second edit while an edit is in flight is refused`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val api = FakeDantotsuCommentsApi().apply { editGate = gate }
        val repo = buildRepo(api)
        val media = MediaNode(id = 16498, type = "ANIME", status = "FINISHED", episodes = 25)
        val commentsStore = DantotsuCommentsStore(
            repository = repo,
            scope = backgroundScope,
            initialMedia = media,
            isDemo = false,
            lazyStart = false
        )
        runCurrent()

        var first: Boolean? = null
        val job = launch { first = commentsStore.editComment(10, "Updated") }
        runCurrent()
        assertTrue("the edit should be in flight", commentsStore.state.value.isPosting)

        assertEquals(false, commentsStore.editComment(10, "Again"))
        assertEquals(1, api.editCalls)

        gate.complete(Unit)
        runCurrent()
        assertTrue(job.isCompleted)
        assertEquals(true, first)
        assertEquals(1, api.editCalls)
    }

    @Test
    fun `failed vote rolls back optimistic score`() = runTest {
        val api = FakeDantotsuCommentsApi().apply { failNextVote = true }
        val repo = buildRepo(api)
        val media = MediaNode(id = 16498, type = "ANIME", status = "FINISHED", episodes = 25)

        val commentsStore = DantotsuCommentsStore(
            repository = repo,
            scope = backgroundScope,
            initialMedia = media,
            isDemo = false,
            lazyStart = false
        )
        runCurrent()

        commentsStore.vote(commentId = 10, tappedVote = 1)
        runCurrent()

        val comment = commentsStore.state.value.nodes.single().comment
        assertEquals(4, comment.upvotes)
        assertEquals(0, comment.userVoteType)
        assertTrue(commentsStore.state.value.statusMessage != null)
    }

    @Test
    fun `refresh clears the pagination spinner of the load more it cancels`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val api = FakeDantotsuCommentsApi().apply {
            pageTwoGate = gate
            commentsResponse = commentsResponse.copy(totalPages = 2)
        }
        val repo = buildRepo(api)
        val media = MediaNode(id = 16498, type = "ANIME", status = "FINISHED", episodes = 25)
        val commentsStore = DantotsuCommentsStore(
            repository = repo,
            scope = backgroundScope,
            initialMedia = media,
            isDemo = false,
            lazyStart = false
        )
        runCurrent()
        assertEquals(2, commentsStore.state.value.totalPages)

        commentsStore.loadMore()
        runCurrent()
        assertTrue(commentsStore.state.value.isLoadingMore)

        commentsStore.refresh()
        runCurrent()

        // Cancellation rethrows before loadMore's own catch can clear the flag;
        // the incoming first-page request owns the state and must clear it.
        assertFalse(commentsStore.state.value.isLoadingMore)
        assertTrue(commentsStore.state.value.nodes.isNotEmpty())
        gate.cancel()
    }
}
