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
import java.util.concurrent.TimeUnit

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
 *
 * ## What it is not allowed to do
 *
 * - **Never send the AniList token.** This is a third party. The client below
 *   is its own OkHttpClient with no interceptors, for the same reason
 *   WidgetCover and UpdateManager build theirs.
 * - **Never block the page.** Short timeouts, Dispatchers.IO, failures thrown
 *   to the repository. Retries are bounded (see [MAX_ATTEMPTS]) and honour
 *   `Retry-After` when the service sends it, capped so a hostile or broken
 *   header cannot park a title page for a minute.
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
    moshi: Moshi = NetworkClient.json
) {

    private val responseAdapter = moshi.adapter(AnimeThemesGraphQlResponse::class.java)
    private val requestAdapter = moshi.adapter(AnimeThemesGraphQlRequest::class.java)

    /**
     * The themes for [anilistId], with every version and source preserved.
     *
     * Retries transient failures (connection errors, HTTP 429 and 5xx) up to
     * [MAX_ATTEMPTS] total attempts, waiting `Retry-After` when the service
     * sends it (capped at [MAX_RETRY_AFTER_MILLIS]) and a short doubling
     * backoff otherwise. A 4xx other than 429 is not retried: the request
     * itself is wrong and asking again buys the same answer. Cancellation
     * always propagates — leaving the title page is not a failure to retry.
     *
     * @throws IOException on a persistent HTTP failure, an unreadable body,
     *   or a GraphQL `errors` answer with no matching anime. Never returns
     *   an empty list for those: empty means the service answered and has
     *   no themes under this AniList id.
     */
    open suspend fun themes(anilistId: Int): List<AnimeTheme> =
        withContext(Dispatchers.IO) {
            val body = requestAdapter.toJson(
                AnimeThemesGraphQlRequest(
                    query = THEMES_QUERY,
                    variables = AnimeThemesVariables(id = listOf(anilistId))
                )
            )
            var attempt = 0
            while (true) {
                attempt++
                var retryAfterMillis: Long? = null
                try {
                    val request = Request.Builder()
                        .url(ANIME_THEMES_GRAPHQL_URL)
                        .header("Accept", "application/json")
                        .header("Content-Type", "application/json")
                        .post(body.toRequestBody(JSON_MEDIA_TYPE))
                        .build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            val retryable = response.code == 429 || response.code >= 500
                            if (retryable && attempt < MAX_ATTEMPTS) {
                                retryAfterMillis = response.retryAfterMillis()
                            } else {
                                throw IOException("AnimeThemes answered HTTP ${response.code}")
                            }
                        } else {
                            val payload = response.body?.string()
                                ?: throw IOException("AnimeThemes answered with no body")
                            val parsed = try {
                                responseAdapter.fromJson(payload)
                            } catch (unreadable: JsonDataException) {
                                // A body Moshi cannot read: truncated by a
                                // flaky link, or a field whose type drifted
                                // (the service's `overlap` became an enum
                                // string this client first expected as a
                                // Boolean). JsonDataException is a
                                // RuntimeException, so unwrapped it escaped
                                // the IOException catch below and the retry
                                // loop never ran - the failure the reader
                                // saw as "Retry does nothing". Wrapped, a
                                // transient unreadable answer is retried
                                // like any other transient failure.
                                throw IOException(
                                    "AnimeThemes answered with unreadable JSON",
                                    unreadable
                                )
                            } ?: throw IOException("AnimeThemes answered with no JSON object")
                            return@withContext themesFromGraphQl(parsed, anilistId)
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: IOException) {
                    if (attempt >= MAX_ATTEMPTS) throw failure
                    delayRetry(attempt, null)
                    continue
                }
                // Reached only when a retryable HTTP answer set the pause:
                // the success path returned above and failures threw or
                // continued. The pause honours Retry-After when sent.
                delayRetry(attempt, retryAfterMillis)
            }
            // Unreachable: the loop above only leaves through the
            // `return@withContext` on a parsed answer or a throw. It is
            // here because a `while (true)` block has type Unit, so without
            // a final expression this lambda reads as returning Unit (the
            // compile error that shipped once, not a style preference).
            throw IOException("AnimeThemes retry loop ended without an answer")
        }

    /**
     * One retry pause: the service's `Retry-After` when it sent a usable one
     * (capped), else 500ms doubling per attempt. Suspends so a cancelled
     * caller stops between attempts instead of after them.
     */
    private suspend fun delayRetry(attempt: Int, retryAfterMillis: Long?) {
        val wait = retryAfterMillis?.coerceIn(0, MAX_RETRY_AFTER_MILLIS)
            ?: (RETRY_BASE_MILLIS shl attempt - 1).coerceAtMost(MAX_RETRY_AFTER_MILLIS)
        if (wait > 0) delay(wait)
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /** Total attempts including the first: one try, two retries. */
        const val MAX_ATTEMPTS = 3

        /** First backoff; each later attempt doubles it (500ms, 1000ms). */
        const val RETRY_BASE_MILLIS = 500L

        /** No single pause waits longer than this, whatever the header says. */
        const val MAX_RETRY_AFTER_MILLIS = 5_000L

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

    /** `Retry-After` in the delta-seconds form, or null when absent/unparsable. */
    private fun okhttp3.Response.retryAfterMillis(): Long? =
        header("Retry-After")?.trim()?.toLongOrNull()?.times(1_000L)
}

/**
 * Parses one GraphQL answer into themes for [anilistId].
 *
 * Pure and separate from the request, because this is the part with edge
 * cases a JVM test can pin without a network: a rejected query (errors, no
 * data), a candidate whose AniList resource does not match, missing
 * relationships, and the full theme → version → video hierarchy.
 *
 * @throws IOException when the answer carries GraphQL errors and no
 *   candidate matches [anilistId]. An answer with errors *and* a matching
 *   candidate still parses — partial data beats none — but a bare error
 *   body must never read as "this anime has no themes".
 */
internal fun themesFromGraphQl(
    parsed: AnimeThemesGraphQlResponse,
    anilistId: Int
): List<AnimeTheme> {
    val candidate = parsed.data?.anime.orEmpty()
        .firstOrNull { it.hasAniListResource(anilistId) }
    if (candidate == null) {
        val errors = parsed.errors.orEmpty()
            .mapNotNull { it.message?.takeIf(String::isNotBlank) }
        if (errors.isNotEmpty()) {
            throw IOException(
                "AnimeThemes GraphQL errors: ${errors.joinToString("; ").take(240)}"
            )
        }
        return emptyList()
    }
    return candidate.toAnimeThemes()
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
    val message: String? = null
)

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
