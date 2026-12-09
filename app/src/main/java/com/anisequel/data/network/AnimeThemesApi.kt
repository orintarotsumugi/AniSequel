package com.anisequel.data.network

import com.anisequel.data.model.AnimeTheme
import com.anisequel.data.model.ThemeArtistCredit
import com.anisequel.data.model.ThemeAudioSource
import com.anisequel.data.model.ThemeKind
import com.anisequel.data.model.ThemeSongCredit
import com.anisequel.data.model.ThemeVersion
import com.anisequel.data.model.ThemeVideoSource
import com.anisequel.data.model.sortedForDisplay
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * AnimeThemes.moe's public GraphQL API, read for one title's themes.
 *
 * Open so a test can subclass [themes] and count the requests a title makes:
 * the question "was a failed request cached as no themes" is about calls, and
 * the only honest way to ask it is with an API that answers on cue instead of
 * a network.
 *
 * ## Why AniSequel talks to a second service at all
 *
 * It does so for exactly one section. AniList GraphQL has **no theme-song
 * data** — there is no openings field, no themes field, nothing on Media and
 * nothing a relation could reach — so a page that shows OP/ED/IN entries
 * cannot get them from the API the rest of the app is built on. AnimeThemes
 * is the community database for that data and its API is public, key-free
 * and matched to AniList ids.
 *
 * ## Why GraphQL and not the JSON:API
 *
 * The JSON:API (`api.animethemes.moe`) is deprecated and documents its own
 * removal. It also returned the nested relationships this feature now keeps
 * — versions, per-video nc/resolution/overlap/source state, per-video
 * audio — spread across includes, while the GraphQL document asks for
 * exactly those fields in one POST. That was the finding when this client
 * was first built; it stands, and this rebuild keeps the endpoint while
 * fixing what the first mapper threw away (see the model in ThemeSong.kt).
 *
 * ## Errors are not empty answers
 *
 * GraphQL reports failure two ways: an HTTP error, and a 200 whose body
 * carries an `errors` array and null data (a rejected query, a renamed
 * field, a rate limiter answering in-band). The first client read only
 * `data`, so a rejected query became an empty list — a *successful* empty
 * answer the repository then cached, hiding the rail for the whole window
 * and indistinguishable from "AnimeThemes has none here". [themesFromGraphQl]
 * now throws when the service answered with errors and no matching anime,
 * and HTTP failures throw too ([themes] retries the transient ones first).
 * Only a parsed answer with no matching candidate is a genuine empty.
 * Errors *beside* a candidate split by provability: inside a theme's
 * `song` subtree they cost only its credit line, so the answer stays
 * complete; anywhere else (or with no path to prove it) the answer is
 * [AnimeThemesAnswer.Partial] - shown, but never filed as authoritative.
 * Verified against the live endpoint in the 3.0.1 overhaul: the GraphQL
 * document still validates today and the JSON:API host answers plain
 * clients with a bot challenge, so the GraphQL choice stands (NOTES.md).
 *
 * ## What it is not allowed to do
 *
 * - **Never send the AniList token.** This is a third party. The client below
 *   is its own OkHttpClient with no interceptors, for the same reason
 *   WidgetCover and UpdateManager build theirs.
 * - **Never block the page.** Short timeouts, Dispatchers.IO, failures thrown
 *   to the repository. Retries are bounded twice over - attempts and one
 *   total budget for the whole call - and honour `Retry-After` in full
 *   (delta-seconds and HTTP-date): when the honest pause outlasts the
 *   remaining budget the call fails rather than retrying early. The old
 *   five-second cap on the pause did retry early, which is precisely how
 *   one client becomes load on a volunteer service.
 * - **Never invent a match.** `findAnimeByExternalSite` is asked for the
 *   AniList id, and the answer is still checked for an ANILIST resource
 *   carrying that id before a theme is returned.
 * - **Never scrape or rehost.** Only the direct file links the API returns
 *   are handed to the player and the platform downloader.
 */
/** The documented GraphQL endpoint. Not the deprecated JSON:API host. */
internal const val ANIME_THEMES_GRAPHQL_URL = "https://graphql.animethemes.moe/"

open class AnimeThemesApi(
    private val client: OkHttpClient = defaultClient(),
    moshi: Moshi = NetworkClient.json,
    /** Injectable clock so the retry budget is testable without sleeping. */
    private val nowMillis: () -> Long = System::currentTimeMillis,
    /** Jitter for self-chosen backoffs, injectable so a test can pin the pause. */
    private val backoffJitterMillis: () -> Long = { Random.nextLong(0L, JITTER_SPREAD_MILLIS) },
    /**
     * One report per [themes] call, for the diagnostics counters. Carries no
     * title id and no content - attempts, status, bytes and durations only.
     */
    private val reportFetch: (AnimeThemesFetchReport) -> Unit = {}
) {

    private val responseAdapter = moshi.adapter(AnimeThemesGraphQlResponse::class.java)
    private val requestAdapter = moshi.adapter(AnimeThemesGraphQlRequest::class.java)

    /**
     * The themes for [anilistId], with every version and source preserved,
     * classified by completeness - see [AnimeThemesAnswer].
     *
     * Retries transient failures (connection errors, HTTP 429 and 5xx, an
     * unreadable body) up to [MAX_ATTEMPTS] total attempts inside one total
     * budget ([TOTAL_BUDGET_MILLIS]): the title page must never sit in its
     * loading rail for as long as three full timeouts plus pauses. The pause
     * before a retry is the service's `Retry-After` when it sent a usable
     * one - honoured in full, never shortened to fit an arbitrary cap - or a
     * doubling backoff with jitter otherwise. When the required pause would
     * outlast the remaining budget the call stops and throws instead of
     * retrying early: a recoverable failure now beats a silent early retry
     * against a service that just told us when to come back.
     *
     * Permanent failures are never retried: a 4xx other than 429 means the
     * request itself is wrong, and a GraphQL `errors` answer with no
     * matching anime means the document no longer validates - asking the
     * same question twice more buys the same answer. Those throw
     * [PermanentAnimeThemesException] on the first attempt.
     *
     * Cancellation always propagates. One budget, not a fresh timeout per
     * attempt, is what bounds the worst case a page can be kept waiting.
     *
     * @throws PermanentAnimeThemesException on a permanent HTTP failure or a
     *   GraphQL errors answer with no matching anime.
     * @throws IOException on a transient failure that outlasted the budget
     *   or the attempts. Never returns a partial or empty answer for those:
     *   empty means the service answered and has no themes under this id.
     */
    open suspend fun themes(anilistId: Int): AnimeThemesAnswer =
        withContext(Dispatchers.IO) {
            val body = requestAdapter.toJson(
                AnimeThemesGraphQlRequest(
                    query = THEMES_QUERY,
                    variables = AnimeThemesVariables(id = listOf(anilistId))
                )
            )
            val startedAt = nowMillis()
            val deadline = startedAt + TOTAL_BUDGET_MILLIS
            var attempt = 0
            var lastHttpCode: Int? = null
            var lastResponseBytes = 0
            try {
                while (true) {
                    attempt++
                    val answer = try {
                        executeOnce(body, anilistId).also { outcome ->
                            lastHttpCode = outcome.httpCode
                            lastResponseBytes = outcome.bytes
                        }.answer
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (permanent: PermanentAnimeThemesException) {
                        throw permanent
                    } catch (transient: TransientAnimeThemesException) {
                        lastHttpCode = transient.httpCode ?: lastHttpCode
                        if (attempt >= MAX_ATTEMPTS) throw transient.failure
                        val waitMillis = transient.retryAfterMillis
                            ?: backoffMillis(attempt)
                        val remaining = deadline - nowMillis()
                        if (waitMillis > remaining) {
                            throw IOException(
                                "AnimeThemes asked for a ${waitMillis}ms pause with " +
                                    "${remaining}ms of the request budget left",
                                transient.failure
                            )
                        }
                        if (waitMillis > 0) delay(waitMillis)
                        continue
                    }
                    reportFetch(
                        AnimeThemesFetchReport(
                            outcome = if (answer is AnimeThemesAnswer.Partial) {
                                AnimeThemesFetchOutcome.PARTIAL
                            } else {
                                AnimeThemesFetchOutcome.COMPLETE
                            },
                            attempts = attempt,
                            httpCode = lastHttpCode,
                            responseBytes = lastResponseBytes,
                            durationMillis = nowMillis() - startedAt
                        )
                    )
                    return@withContext answer
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (permanent: PermanentAnimeThemesException) {
                reportFetch(
                    AnimeThemesFetchReport(
                        outcome = AnimeThemesFetchOutcome.FAILED_PERMANENT,
                        attempts = attempt,
                        httpCode = lastHttpCode,
                        responseBytes = lastResponseBytes,
                        durationMillis = nowMillis() - startedAt
                    )
                )
                throw permanent
            } catch (failure: IOException) {
                reportFetch(
                    AnimeThemesFetchReport(
                        outcome = AnimeThemesFetchOutcome.FAILED_TRANSIENT,
                        attempts = attempt,
                        httpCode = lastHttpCode,
                        responseBytes = lastResponseBytes,
                        durationMillis = nowMillis() - startedAt
                    )
                )
                throw failure
            }
            // Unreachable: the loop only leaves through the return on a
            // parsed answer or a throw. It is here because a `while (true)`
            // block has type Unit, so without a final expression this lambda
            // reads as returning Unit (the compile error that shipped once,
            // not a style preference).
            throw IOException("AnimeThemes retry loop ended without an answer")
        }

    /** One attempt's parsed answer plus the wire facts diagnostics need. */
    private class AttemptOutcome(
        val answer: AnimeThemesAnswer,
        val httpCode: Int,
        val bytes: Int
    )

    /**
     * One HTTP attempt. Transient trouble (network failure, 429/5xx, a body
     * that cannot be read) throws [TransientAnimeThemesException]; permanent
     * trouble (other 4xx, a GraphQL errors answer) throws
     * [PermanentAnimeThemesException]. The distinction is the retry policy:
     * only the first kind is ever asked twice.
     */
    private fun executeOnce(body: String, anilistId: Int): AttemptOutcome {
        val request = Request.Builder()
            .url(ANIME_THEMES_GRAPHQL_URL)
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val response = try {
            client.newCall(request).execute()
        } catch (failure: IOException) {
            throw TransientAnimeThemesException(failure)
        }
        response.use {
            if (!it.isSuccessful) {
                val code = it.code
                if (code == 429 || code >= 500) {
                    throw TransientAnimeThemesException(
                        IOException("AnimeThemes answered HTTP $code"),
                        retryAfterMillis = parseAnimeThemesRetryAfter(
                            it.header("Retry-After"), nowMillis()
                        ),
                        httpCode = code
                    )
                }
                throw PermanentAnimeThemesException("AnimeThemes answered HTTP $code")
            }
            val payload = it.body?.string()
                ?: throw TransientAnimeThemesException(
                    IOException("AnimeThemes answered with no body")
                )
            val parsed = try {
                responseAdapter.fromJson(payload)
            } catch (unreadable: JsonDataException) {
                // A body Moshi cannot read: truncated by a flaky link, or a
                // field whose type drifted (the service's `overlap` became
                // an enum string this client first expected as a Boolean).
                // JsonDataException is a RuntimeException, so unwrapped it
                // escaped the IOException catch and the retry loop never
                // ran - the failure the reader saw as "Retry does nothing".
                // Wrapped, a transient unreadable answer is retried like
                // any other transient failure.
                throw TransientAnimeThemesException(
                    IOException("AnimeThemes answered with unreadable JSON", unreadable)
                )
            } ?: throw TransientAnimeThemesException(
                IOException("AnimeThemes answered with no JSON object")
            )
            return AttemptOutcome(
                answer = themesFromGraphQl(parsed, anilistId),
                httpCode = it.code,
                bytes = payload.length
            )
        }
    }

    /** Doubling self-chosen backoff (500ms, 1000ms) plus jitter. */
    private fun backoffMillis(attempt: Int): Long {
        val base = RETRY_BASE_MILLIS shl (attempt - 1)
        return base + backoffJitterMillis().coerceAtLeast(0L)
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /** Total attempts including the first: one try, two retries. */
        const val MAX_ATTEMPTS = 3

        /** First backoff before jitter; doubles per attempt (500ms, 1000ms). */
        const val RETRY_BASE_MILLIS = 500L

        /** Jitter spread added to a self-chosen backoff: 0..120ms. */
        const val JITTER_SPREAD_MILLIS = 120L

        /**
         * The whole call - attempts and pauses together - may not outlast
         * this. Thirty seconds is generations longer than the ~1-2s a
         * healthy answer takes, and short enough that a title page never
         * waits on one section for half a minute.
         */
        const val TOTAL_BUDGET_MILLIS = 30_000L

        /**
         * The document the feature needs, and nothing else.
         *
         * `resources` is not decoration: it is the AniList-to-AnimeThemes
         * mapping that makes the match safe, and the mapper refuses an
         * answer without it. The video flags (nc, the `overlap` and
         * `source` enums, resolution, size, subbed, lyrics, uncen) are
         * the documented video attributes the preferred-source rule is
         * built from; every version and every video is kept, which is
         * the whole point of the rebuild. `audio` hangs off its video,
         * as the service models it.
         *
         * The enums are the current schema, verified by introspection
         * after the service removed the fields this document used to
         * ask for: there is no `creditless` or `bluray` on `Video` any
         * more (`nc` is the clean-cut spelling now, and Blu-ray is
         * `source: BD`), and `overlap` is a `VideoOverlap` enum
         * (`NONE`/`TRANS`/`OVER`), not a Boolean. The old document
         * failed GraphQL validation on *every* request - two
         * "Cannot query field" errors, null data, an [IOException]
         * after three attempts - so no title ever loaded its themes
         * and the rail's Retry re-asked the same rejected question. A
         * schema this client does not track breaks the feature exactly
         * this way; when the rail fails everywhere at once, suspect
         * the document before the service.
         */
        const val THEMES_QUERY = """
            query AniSequelAnimeThemes(${'$'}id: [Int!]) {
              findAnimeByExternalSite(site: ANILIST, id: ${'$'}id) {
                id
                slug
                resources {
                  nodes {
                    site
                    externalId
                  }
                }
                animethemes {
                  id
                  type
                  sequence
                  slug
                  song {
                    title {
                      romaji
                      native
                    }
                    performances {
                      artist {
                        name {
                          main
                        }
                      }
                    }
                  }
                  animethemeentries {
                    id
                    version
                    spoiler
                    nsfw
                    episodes
                    notes
                    videos {
                      nodes {
                        id
                        link
                        mimetype
                        size
                        resolution
                        overlap
                        nc
                        source
                        subbed
                        lyrics
                        uncen
                        audio {
                          id
                          link
                          mimetype
                          size
                        }
                      }
                    }
                  }
                }
              }
            }
        """

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

}

/**
 * Parses one GraphQL answer into themes for [anilistId], classified by
 * completeness. Pure and separate from the request, because this is the
 * part with edge cases a JVM test can pin without a network: a rejected
 * query (errors, no data), a candidate whose AniList resource does not
 * match, missing relationships, and the full theme → version → video
 * hierarchy.
 *
 * @throws PermanentAnimeThemesException when the answer carries GraphQL
 *   errors and no candidate matches [anilistId]: the document was rejected
 *   or a required resolver failed, which is a permanent failure, not an
 *   empty answer and not worth three identical retries. An answer with
 *   errors *and* a matching candidate parses as [AnimeThemesAnswer.Partial]
 *   (or [AnimeThemesAnswer.Complete] when every error provably touches
 *   only a theme's `song` credit subtree - see [isOptionalSongError]).
 */
internal fun themesFromGraphQl(
    parsed: AnimeThemesGraphQlResponse,
    anilistId: Int
): AnimeThemesAnswer {
    val candidate = parsed.data?.anime.orEmpty()
        .firstOrNull { it.hasAniListResource(anilistId) }
    val errors = parsed.errors.orEmpty()
    if (candidate == null) {
        if (errors.isNotEmpty()) {
            val messages = errors
                .mapNotNull { it.message?.takeIf(String::isNotBlank) }
            throw PermanentAnimeThemesException(
                "AnimeThemes GraphQL errors: ${messages.joinToString("; ").take(240)}"
            )
        }
        return AnimeThemesAnswer.Complete(emptyList())
    }
    val themes = candidate.toAnimeThemes()
    return if (errors.isEmpty() || errors.all { it.isOptionalSongError() }) {
        AnimeThemesAnswer.Complete(themes)
    } else {
        AnimeThemesAnswer.Partial(
            themes = themes,
            errorMessages = errors
                .mapNotNull { it.message?.takeIf(String::isNotBlank) }
                .take(MAX_ERROR_MESSAGES_KEPT)
        )
    }
}

private const val MAX_ERROR_MESSAGES_KEPT = 4

/**
 * Whether this GraphQL error provably touches only optional metadata: its
 * `path` runs `findAnimeByExternalSite.<i>.animethemes.<j>.song...`, the
 * credit subtree a theme survives without (the card falls back to no
 * title/artist rather than no theme). A missing or shorter path proves
 * nothing and is not optional - the service's own validation errors carry
 * locations and no path at all (verified against the live endpoint during
 * the 3.0.1 overhaul), which is exactly the case that must stay
 * partial-or-permanent rather than be waved through as complete.
 */
internal fun AnimeThemesGraphQlErrorDto.isOptionalSongError(): Boolean {
    val path = path ?: return false
    return path.size >= 5 &&
        path[0] == "findAnimeByExternalSite" &&
        path[2] == "animethemes" &&
        path[4] == "song"
}

/**
 * A `Retry-After` header as a pause in milliseconds, or null when absent
 * or unparsable. Both HTTP forms are honoured: delta-seconds (`120`) and
 * the HTTP-date (`Wed, 21 Oct 2015 07:28:00 GMT`), measured from
 * [nowMillis]. A date in the past is "retry now" (0), never negative.
 *
 * The old client parsed seconds only and then capped the pause at five
 * seconds - retrying *earlier* than the service asked, precisely the
 * behaviour that turns one patient client into load. The cap is gone;
 * [AnimeThemesApi] instead refuses to retry at all when the honest pause
 * outlasts its total budget.
 */
internal fun parseAnimeThemesRetryAfter(header: String?, nowMillis: Long): Long? {
    val raw = header?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    raw.toLongOrNull()?.let { seconds ->
        return seconds.coerceAtLeast(0L) * 1_000L
    }
    val instant = try {
        ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME)
    } catch (unparsable: Exception) {
        return null
    }
    return (instant.toInstant().toEpochMilli() - nowMillis).coerceAtLeast(0L)
}

/**
 * One matching AnimeThemes anime, converted to the domain hierarchy.
 *
 * - A theme whose type is not OP/ED/IN is dropped: the service's vocabulary
 *   is those three, and an unrecognized value is a schema change to notice,
 *   not a kind to guess at.
 * - Every version and every video is kept, in service order. Choosing among
 *   them is [com.anisequel.data.model.preferredThemeVideo]'s job, applied at
 *   playback time — the mapper must not discard a source the reader might
 *   pick, which is what flattened OP1 v1-over-v2 into wrongness before.
 * - Performers are de-duplicated by name (the service lists a group and its
 *   members separately); the first spelling wins.
 * - Episodes stay the service's raw text on the version; parsing is
 *   [com.anisequel.domain.usecase.parseEpisodeRanges]' job.
 */
internal fun AnimeThemesGraphQlAnimeDto.toAnimeThemes(): List<AnimeTheme> =
    animethemes.orEmpty().mapNotNull { theme ->
        val kind = ThemeKind.fromApiType(theme.type) ?: return@mapNotNull null
        val artists = theme.song?.performances.orEmpty()
            .mapNotNull { performance ->
                performance.artist?.name?.main?.takeIf { it.isNotBlank() }
            }
            .distinct()
            .map { ThemeArtistCredit(name = it) }
        AnimeTheme(
            id = theme.id,
            type = kind,
            sequence = theme.sequence,
            slug = theme.slug,
            song = ThemeSongCredit(
                title = theme.song?.title?.romaji?.takeIf { it.isNotBlank() }
                    ?: theme.song?.title?.native?.takeIf { it.isNotBlank() },
                artists = artists
            ),
            versions = theme.animethemeentries.orEmpty().map { entry ->
                ThemeVersion(
                    id = entry.id,
                    version = entry.version,
                    episodes = entry.episodes?.takeIf { it.isNotBlank() },
                    notes = entry.notes?.takeIf { it.isNotBlank() },
                    spoiler = entry.spoiler,
                    nsfw = entry.nsfw,
                    videos = entry.videos?.nodes.orEmpty().map { video ->
                        ThemeVideoSource(
                            id = video.id,
                            link = video.link?.takeIf { it.isNotBlank() },
                            mimetype = video.mimetype,
                            resolution = video.resolution,
                            sizeBytes = video.size,
                            // `creditless` on the model stays false: the
                            // service spells that cut only `nc` now, and
                            // `isCreditless` reads either spelling.
                            noCredits = video.nc,
                            overlap = video.overlap.isOverlap(),
                            bluray = video.source.equals("BD", ignoreCase = true),
                            subbed = video.subbed,
                            lyrics = video.lyrics,
                            uncen = video.uncen,
                            audio = video.audio?.let { audio ->
                                ThemeAudioSource(
                                    id = audio.id,
                                    link = audio.link?.takeIf { it.isNotBlank() },
                                    mimetype = audio.mimetype,
                                    sizeBytes = audio.size
                                )
                            }
                        )
                    }
                )
            },
            sourceSlug = slug
        )
    }.sortedForDisplay()

/**
 * Whether the service's overlap enum means this cut bleeds into its
 * neighbours. `NONE` is the only value that does not; `TRANS` crossfades
 * into the scene and `OVER` runs over it - both are the broadcast cut
 * the preferred-source rule ranks below a clean one.
 */
private fun String?.isOverlap(): Boolean =
    this != null && !equals("NONE", ignoreCase = true)

/**
 * The **resource mapping is the match**, not the title. AniList ids are not
 * globally unique — anime/7 and manga/7 are different titles — and a title
 * string is localized and re-spelled by every contributor. The service's own
 * mapping from an AniList id is the only identifier here that cannot mean
 * two shows, so an answer without it is discarded before any card is drawn.
 */
internal fun AnimeThemesGraphQlAnimeDto.hasAniListResource(anilistId: Int): Boolean =
    resources?.nodes.orEmpty().any { resource ->
        resource.site.equals("ANILIST", ignoreCase = true) &&
            resource.externalId == anilistId
    }

@JsonClass(generateAdapter = true)
internal data class AnimeThemesGraphQlRequest(
    val query: String,
    val variables: AnimeThemesVariables
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemesVariables(val id: List<Int>)

@JsonClass(generateAdapter = true)
internal data class AnimeThemesGraphQlResponse(
    val data: AnimeThemesGraphQlDataDto? = null,
    val errors: List<AnimeThemesGraphQlErrorDto>? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemesGraphQlErrorDto(
    val message: String? = null,
    /**
     * The response path the error belongs to, when the service sends one
     * (field names and list indexes). Present on resolver errors; absent
     * on validation errors - which is itself information, see
     * [isOptionalSongError].
     */
    val path: List<Any?>? = null
)

/**
 * What one request to the service produced, by completeness.
 *
 * - [Complete] - the service answered for this AniList id and every part
 *   of the answer that matters arrived. A complete empty list is a real
 *   answer ("listed, with no themes").
 * - [Partial] - a matching candidate arrived *with* errors the client
 *   cannot prove optional. The themes are usable and shown, but the
 *   answer may be missing themes the errors swallowed, so it is never
 *   filed in the cache as the truth for seven days.
 *
 * Failure is not a third case: it throws (see `themes`).
 */
sealed interface AnimeThemesAnswer {
    data class Complete(val themes: List<AnimeTheme>) : AnimeThemesAnswer
    data class Partial(
        val themes: List<AnimeTheme>,
        val errorMessages: List<String>
    ) : AnimeThemesAnswer
}

/** How a [AnimeThemesApi.themes] call ended, for diagnostics. */
enum class AnimeThemesFetchOutcome {
    COMPLETE,
    PARTIAL,
    FAILED_PERMANENT,
    FAILED_TRANSIENT
}

/**
 * One call's wire facts. No title id, no content: attempts, the last HTTP
 * status, the last response size and how long the call took including
 * retries - the numbers that say whether loading got faster.
 */
data class AnimeThemesFetchReport(
    val outcome: AnimeThemesFetchOutcome,
    val attempts: Int,
    val httpCode: Int?,
    val responseBytes: Int,
    val durationMillis: Long
)

/**
 * A failure asking again cannot fix: a non-429 4xx, or a GraphQL errors
 * answer with no matching anime. Thrown on the first attempt; the old
 * loop retried validation failures three times, re-asking a rejected
 * question at a volunteer service.
 */
class PermanentAnimeThemesException(
    message: String,
    cause: Throwable? = null
) : IOException(message, cause)

/**
 * A failure worth retrying inside the budget, carrying the pause the
 * service asked for when it sent one. Internal to the retry loop; callers
 * only ever see the plain [IOException] it wraps.
 */
private class TransientAnimeThemesException(
    val failure: IOException,
    val retryAfterMillis: Long? = null,
    val httpCode: Int? = null
) : IOException(failure)

@JsonClass(generateAdapter = true)
internal data class AnimeThemesGraphQlDataDto(
    @Json(name = "findAnimeByExternalSite")
    val anime: List<AnimeThemesGraphQlAnimeDto>? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemesGraphQlAnimeDto(
    val id: Int? = null,
    val slug: String? = null,
    val resources: AnimeThemesResourceConnectionDto? = null,
    val animethemes: List<AnimeThemeGraphQlDto>? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemesResourceConnectionDto(
    val nodes: List<AnimeThemesResourceDto>? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemesResourceDto(
    val site: String? = null,
    val externalId: Int? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemeGraphQlDto(
    val id: Int? = null,
    val type: String? = null,
    val sequence: Int? = null,
    val slug: String? = null,
    val song: AnimeThemeSongGraphQlDto? = null,
    val animethemeentries: List<AnimeThemeEntryGraphQlDto>? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemeSongGraphQlDto(
    val title: AnimeThemeTitleDto? = null,
    val performances: List<AnimeThemePerformanceDto>? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemeTitleDto(
    val romaji: String? = null,
    val native: String? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemePerformanceDto(
    val artist: AnimeThemeArtistDto? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemeArtistDto(
    val name: AnimeThemeArtistNameDto? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemeArtistNameDto(
    val main: String? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemeEntryGraphQlDto(
    val id: Int? = null,
    val version: Int? = null,
    val spoiler: Boolean = false,
    val nsfw: Boolean = false,
    val episodes: String? = null,
    val notes: String? = null,
    val videos: AnimeThemeVideoConnectionDto? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemeVideoConnectionDto(
    val nodes: List<AnimeThemeVideoGraphQlDto>? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemeVideoGraphQlDto(
    val id: Int? = null,
    val link: String? = null,
    val mimetype: String? = null,
    val size: Long? = null,
    val resolution: Int? = null,
    /**
     * The service's overlap enum (`NONE`/`TRANS`/`OVER`), not a Boolean:
     * modelling it as one made Moshi throw on every answer that carried
     * a video. [isOverlap] is the only reader.
     */
    val overlap: String? = null,
    val nc: Boolean = false,
    /** The service's source enum (`BD`, `DVD`, `WEB`, ...); Blu-ray is `BD`. */
    val source: String? = null,
    val subbed: Boolean = false,
    val lyrics: Boolean = false,
    val uncen: Boolean = false,
    val audio: AnimeThemeAudioDto? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemeAudioDto(
    val id: Int? = null,
    val link: String? = null,
    val mimetype: String? = null,
    val size: Long? = null
)
