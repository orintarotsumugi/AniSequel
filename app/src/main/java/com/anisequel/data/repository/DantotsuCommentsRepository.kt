package com.anisequel.data.repository

import android.content.Context
import com.anisequel.data.model.DantotsuComment
import com.anisequel.data.model.DantotsuCommentPage
import com.anisequel.data.model.DantotsuReplyNotification
import com.anisequel.data.model.DantotsuUser
import com.anisequel.data.model.toDomain
import com.anisequel.data.network.DantotsuCommentsApi
import com.anisequel.data.network.DantotsuCommentsClient
import com.anisequel.data.network.DantotsuCommentsException
import com.anisequel.domain.comments.CommentSortOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Response

/**
 * Single process-scoped repository for Dantotsu Comment DB (`https://api.dantotsu.app`).
 *
 * Exchanges the user's AniList OAuth token for a 6-day Dantotsu comment token, caches it
 * encrypted on disk, re-verifies once per launch via `GET /user`, and automatically refreshes
 * on 401 or AniList account changes.
 */
class DantotsuCommentsRepository(
    private val sessionStore: DantotsuSessionStorage,
    private val authRepository: AuthRepository,
    private val api: DantotsuCommentsApi = DantotsuCommentsClient.api,
    private val nowMillis: () -> Long = { System.currentTimeMillis() }
) {
    constructor(context: Context, authRepository: AuthRepository) : this(
        sessionStore = DantotsuCommentsSessionStore(context.applicationContext),
        authRepository = authRepository
    )

    private val authMutex = Mutex()

    @Volatile
    private var activeSession: CachedDantotsuSession? = null

    @Volatile
    private var verifiedThisLaunch = false

    private val _currentUser = MutableStateFlow<DantotsuUser?>(null)
    val currentUser: StateFlow<DantotsuUser?> = _currentUser.asStateFlow()

    val rulesAcceptedFlow: Flow<Boolean> get() = sessionStore.rulesAcceptedFlow

    suspend fun hasAcceptedRules(): Boolean = sessionStore.hasAcceptedRules()

    suspend fun acceptRules() {
        sessionStore.setRulesAccepted(true)
    }

    suspend fun clearSession() {
        authMutex.withLock {
            activeSession = null
            verifiedThisLaunch = false
            _currentUser.value = null
            sessionStore.clearSession()
        }
    }

    /**
     * Ensures a valid Dantotsu comment session when an AniList OAuth token is available.
     *
     * Returns null when the user is signed out (reads still work anonymously; mutations require
     * authentication).
     */
    suspend fun ensureSession(forceRefresh: Boolean = false): CachedDantotsuSession? =
        authMutex.withLock {
            // Re-read the AniList token while holding the mutex: clearSession() also
            // takes this lock, so sign-out cannot slip between a check made outside
            // it and a new Dantotsu session authenticated with the revoked token.
            val anilistToken = authRepository.getAccessToken()?.takeIf { it.isNotBlank() }
            if (anilistToken == null) {
                activeSession = null
                verifiedThisLaunch = false
                _currentUser.value = null
                sessionStore.clearSession()
                return@withLock null
            }
            val anilistHash = DantotsuCommentsSessionStore.tokenHash(anilistToken)
            val current = activeSession ?: sessionStore.readSession()?.also {
                activeSession = it
                _currentUser.value = it.user
            }
            val now = nowMillis()
            val fresh = current != null &&
                current.anilistTokenHash == anilistHash &&
                now - current.issuedAtMillis < SESSION_LIFETIME_MILLIS

            if (!forceRefresh && fresh) {
                if (verifiedThisLaunch) {
                    return@withLock current
                }
                val verifyRes = api.getUser(current.authToken)
                if (verifyRes.isSuccessful) {
                    val user = verifyRes.body()?.user?.toDomain() ?: current.user
                    val updated = current.copy(user = user)
                    activeSession = updated
                    _currentUser.value = user
                    verifiedThisLaunch = true
                    sessionStore.saveSession(updated)
                    return@withLock updated
                }
                if (verifyRes.code() != 401) {
                    // Transient server/rate-limit failure: keep the cached session rather than
                    // hammering /authenticate unnecessarily.
                    _currentUser.value = current.user
                    return@withLock current
                }
            }

            // Re-authenticate with the AniList OAuth token.
            val authResponse = api.authenticate(anilistToken)
            if (!authResponse.isSuccessful) {
                throw parseResponseError(authResponse)
            }
            val body = authResponse.body()
                ?: throw DantotsuCommentsException(500, "Empty authentication response")
            val user = body.user.toDomain()
            val created = CachedDantotsuSession(
                authToken = body.authToken,
                anilistTokenHash = anilistHash,
                issuedAtMillis = nowMillis(),
                user = user
            )
            activeSession = created
            verifiedThisLaunch = true
            _currentUser.value = user
            sessionStore.saveSession(created)
            created
        }

    private suspend fun optionalAuthHeader(): String? {
        val cached = activeSession?.authToken
        if (cached != null) return cached
        return try {
            ensureSession()?.authToken
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun <T> withAuthenticatedCall(
        block: suspend (CachedDantotsuSession) -> Response<T>
    ): T {
        var session = ensureSession()
            ?: throw DantotsuCommentsException(401, "Sign in with AniList to participate in comments.")
        var response = block(session)
        if (response.code() == 401) {
            session = ensureSession(forceRefresh = true)
                ?: throw DantotsuCommentsException(401, "Sign in with AniList to participate in comments.")
            response = block(session)
        }
        if (!response.isSuccessful) {
            throw parseResponseError(response)
        }
        return response.body()
            ?: throw DantotsuCommentsException(500, "Empty response from Dantotsu Comment DB")
    }

    private suspend fun withAuthenticatedUnit(
        block: suspend (CachedDantotsuSession) -> Response<*>
    ) {
        var session = ensureSession()
            ?: throw DantotsuCommentsException(401, "Sign in with AniList to participate in comments.")
        var response = block(session)
        if (response.code() == 401) {
            session = ensureSession(forceRefresh = true)
                ?: throw DantotsuCommentsException(401, "Sign in with AniList to participate in comments.")
            response = block(session)
        }
        if (!response.isSuccessful) {
            throw parseResponseError(response)
        }
    }

    /**
     * A read with the viewer's token when there is one, and the same one-shot 401
     * refresh the mutations use.
     *
     * Reads were the only calls that never retried. A cached session can be
     * revoked before its six-day clock runs out - a sign-in elsewhere, a server
     * cleanup - and then the thread answered "unauthorized" until the app was
     * restarted, while posting would have refreshed and succeeded. Reads still
     * work anonymously, so a failed refresh is not an error in itself: the first
     * 401 is what gets reported.
     */
    private suspend fun <T> withOptionalSessionCall(
        block: suspend (String?) -> Response<T>
    ): Response<T> {
        var response = block(optionalAuthHeader())
        if (response.code() == 401) {
            // A cancelled read must stay cancelled: swallowing CancellationException
            // here would send the retry the caller already walked away from.
            val refreshed = try {
                ensureSession(forceRefresh = true)?.authToken
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (refreshed != null) response = block(refreshed)
        }
        return response
    }

    suspend fun getComments(
        mediaId: Int,
        page: Int = 1,
        tag: Int? = null,
        sort: CommentSortOrder = CommentSortOrder.NEWEST
    ): DantotsuCommentPage {
        val response = withOptionalSessionCall { token ->
            api.getComments(
                mediaId = mediaId,
                page = page,
                tag = tag,
                sort = sort.apiValue,
                authToken = token
            )
        }
        if (response.code() == 404) {
            return DantotsuCommentPage(emptyList(), 1)
        }
        if (!response.isSuccessful) {
            throw parseResponseError(response)
        }
        val body = response.body() ?: return DantotsuCommentPage(emptyList(), 1)
        return DantotsuCommentPage(
            comments = body.comments.map { it.toDomain() },
            totalPages = body.totalPages.coerceAtLeast(1)
        )
    }

    suspend fun getReplies(
        parentCommentId: Int,
        page: Int = 1
    ): DantotsuCommentPage {
        val response = withOptionalSessionCall { token ->
            api.getReplies(
                parentId = parentCommentId,
                page = page,
                authToken = token
            )
        }
        if (response.code() == 404) {
            return DantotsuCommentPage(emptyList(), 1)
        }
        if (!response.isSuccessful) {
            throw parseResponseError(response)
        }
        val body = response.body() ?: return DantotsuCommentPage(emptyList(), 1)
        return DantotsuCommentPage(
            comments = body.comments.map { it.toDomain() },
            totalPages = body.totalPages.coerceAtLeast(1)
        )
    }

    /**
     * Fetches up to [maxPages] of replies with the documented 150-200ms inter-request throttle.
     */
    suspend fun getAllReplies(
        parentCommentId: Int,
        maxPages: Int = 10
    ): List<DantotsuComment> {
        val first = getReplies(parentCommentId, page = 1)
        if (first.totalPages <= 1) return first.comments
        val all = first.comments.toMutableList()
        val limit = first.totalPages.coerceAtMost(maxPages)
        for (p in 2..limit) {
            delay(INTER_REQUEST_THROTTLE_MS)
            val next = getReplies(parentCommentId, page = p)
            all.addAll(next.comments)
        }
        return all
    }

    suspend fun getSingleComment(commentId: Int): DantotsuComment? {
        val response = withOptionalSessionCall { token ->
            api.getSingleComment(commentId = commentId, authToken = token)
        }
        if (response.code() == 404) return null
        if (!response.isSuccessful) throw parseResponseError(response)
        return response.body()?.toDomain()
    }

    suspend fun postComment(
        mediaId: Int,
        content: String,
        tag: Int? = null,
        parentCommentId: Int? = null
    ): DantotsuComment {
        val me = ensureSession()?.user
        val dto = withAuthenticatedCall { session ->
            api.postComment(
                authToken = session.authToken,
                userId = session.user.userId,
                mediaId = mediaId,
                content = content,
                tag = tag,
                parentCommentId = parentCommentId
            )
        }
        return dto.toDomain(fallbackAuthor = _currentUser.value ?: me)
    }

    suspend fun vote(commentId: Int, voteType: Int) {
        withAuthenticatedUnit { session ->
            api.vote(
                authToken = session.authToken,
                commentId = commentId,
                voteType = voteType
            )
        }
    }

    suspend fun editComment(commentId: Int, content: String) {
        withAuthenticatedUnit { session ->
            api.editComment(
                authToken = session.authToken,
                commentId = commentId,
                content = content
            )
        }
    }

    suspend fun deleteComment(commentId: Int) {
        withAuthenticatedUnit { session ->
            api.deleteComment(
                authToken = session.authToken,
                commentId = commentId
            )
        }
    }

    suspend fun reportComment(
        comment: DantotsuComment,
        mediaTitle: String
    ) {
        withAuthenticatedUnit { session ->
            api.reportComment(
                authToken = session.authToken,
                commentId = comment.id,
                username = comment.username,
                mediaName = mediaTitle,
                reporter = session.user.username.ifBlank { "unknown" },
                reportedId = comment.userId
            )
        }
    }

    suspend fun getReplyNotifications(): List<DantotsuReplyNotification> {
        val response = withAuthenticatedCall { session ->
            api.getNotifications(authToken = session.authToken)
        }
        return response.notifications.map { dto ->
            DantotsuReplyNotification(
                notificationId = dto.notificationId,
                type = dto.type,
                mediaId = dto.mediaId,
                commentId = dto.commentId,
                username = dto.username.orEmpty(),
                content = dto.content,
                mediaTitle = dto.mediaTitle
            )
        }
    }

    private fun parseResponseError(response: Response<*>): DantotsuCommentsException {
        val bodyText = runCatching { response.errorBody()?.string() }.getOrNull()
        return DantotsuCommentsClient.parseError(response.code(), bodyText)
    }

    companion object {
        private const val SESSION_LIFETIME_MILLIS = 6L * 24L * 60L * 60L * 1000L
        private const val INTER_REQUEST_THROTTLE_MS = 175L
    }
}
