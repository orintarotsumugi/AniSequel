package com.anisequel.data.network

import com.anisequel.domain.gif.GifProvider
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * GIF search, from whichever provider the reader has chosen.
 *
 * ## The provider set, and why it is this one (November 2026)
 *
 * - **Safebooru** is the tag index and the substitution fallback. It is asked for
 *   `animated_gif` at `rating:safe`, its catalogue is anime, and it needs no
 *   account. See [SafebooruGifs] and [booruTiers] for how a sentence becomes three
 *   tag spellings one search is asked as.
 * - **nekos.best** is a keyless index. It is small and reaction-shaped
 *   (`hug`, `pat`, `wave`), and it needs a User-Agent that names the app. See
 *   [NekosBestGifs].
 * - **Gifukai** is the default: keyless, anime-only, hand-picked and safe by
 *   construction, one random reaction scene per ask on its action endpoints. A
 *   search gathers several draws into one grid, and a query that names no action -
 *   an anime or character name - is handed to Klipy, which answers on the app's
 *   bundled key; the answer carries a note saying which index gave it. See
 *   [GifukaiGifs].
 * - **Klipy** is the general catalogue behind it: a key in the path,
 *   page-numbered results, and `file.hd` / `file.sm` copies. It answers on the
 *   app's own key - see below - and a reader's pasted key replaces that one. See
 *   [KlipyGifs].
 * - **GIPHY** is the name everyone expects. Every new key is a beta key capped at
 *   100 calls an hour, its dimensions are JSON **strings**, and its terms forbid
 *   mixing its results into a grid with another provider's. See [GiphyGifs].
 * - **Tenor** is kept for an install that already saved a key, but its public API
 *   was retired in 2026, so it is no longer the default and its failures say so.
 *
 * ## One key is bundled, and that is a decision with a cost
 *
 * When Tenor's API retired, no key was bundled: the anonymous default (Safebooru)
 * was what let somebody search without handing over a credential, and a committed
 * key is one rate limit shared by every install plus a secret in a public
 * repository.
 *
 * Klipy becoming the default changed that balance: a default that cannot answer
 * is a trap the app fell into exactly once, with a retired Tenor, and either the
 * default asks the reader for a credential or the app carries one. Klipy's key is
 * free, the bundled one is a search quota and nothing else, and the reader's own
 * key still wins when one is saved. The tradeoff stands and is recorded in
 * [BundledGifKeys].
 *
 * Gifukai taking over as the default dissolved the tradeoff rather than adding to
 * it: the default is now keyless by construction (like Safebooru and nekos.best),
 * and the bundled Klipy key is no longer load-bearing for it - it is what keeps
 * Klipy, still the general catalogue the default's refusal sends readers to,
 * answering without a credential. Both symptoms of the shared key - a decompiled
 * key, a faster-spending quota - surface as Klipy's own failure sentences, never
 * as a silent empty grid.
 *
 * ## What was measured and rejected
 *
 * Recorded so the next reader does not spend an afternoon re-discovering them:
 *
 * - **Gelbooru** DAPI: HTTP 401 for every anonymous shape; it now needs an
 *   account-issued `api_key` plus `user_id`.
 * - **Rule34**: HTTP 403 with a CAPTCHA page for any user agent.
 * - **Danbooru** `posts.json`: answers 200 anonymously and its CDN hotlinks fine,
 *   but the anonymous search is capped at **two tags per request**, and its default
 *   result set includes deleted and `q`-rated posts.
 * - **Wikimedia Commons**: `mimetype:image/gif` / `filetype:gif` searches return
 *   `totalhits: 0` - MIME search is switched off at the API level.
 * - **Openverse**: responds slowly, caps anonymous callers at 20 a minute, and has
 *   no anime reaction-GIF catalogue.
 * - **DuckDuckGo's** image endpoint: a bot challenge.
 * - **Konachan.net**: technically the best fit of the ones tried - `/post.json` with no
 *   key, `animated order:score` answering 24 rows of which 23 were `.gif`, all rated
 *   `s` - and it was written, registered and tested before being reverted. It is out
 *   because it is the *filtered instance of a site whose whole catalogue is that site's
 *   explicit content*, and the `rating` field is assigned by the same community that
 *   uploads to it. Safebooru is a safe-only board by construction; this one is a policy
 *   on top of something else, and a picker that posts into a public AniList comment
 *   thread should not be relying on a per-post flag to tell the two apart. **The rule
 *   this leaves: an index is eligible when what it hosts is safe, not when it has a
 *   field that claims so.**
 * - **Konachan.com**, and every other `danbooru`-engine board with an unrestricted
 *   instance: same reason, stated before anyone re-derives it from the API shape.
 *
 * ## Never the AniList token
 *
 * Every client is its own [OkHttpClient] with no interceptors, the same rule
 * [AnimeThemesApi] and [CatboxApi] record: the shared client attaches the reader's
 * bearer token to everything, and a GIF index has no business holding it.
 */
interface GifSearchApi {
    /**
     * Which index this picker is searching, in the words a reader would use.
     *
     * Asked for because the panel's hints are provider-specific and its results
     * are not the app's answer: a reader who is told to "try fewer words" should
     * also be able to see *whose* catalogue is being shallow. Blank means an
     * index the app does not name, and a picker then says just "a GIF index".
     */
    val providerName: String get() = ""

    /**
     * The sentence shown when this index is answering *instead of* the one the
     * reader chose.
     *
     * Null for every client that is answering because it was asked to. Set only on
     * the anonymous fallback, because a substitution that is not said out loud is
     * the reader searching Klipy, getting Safebooru's catalogue, and no way to find
     * out that the difference was a key they never saved. The picker's placeholder
     * names the index, which says *what*; this says *why* and where to fix it.
     */
    val substitutionNote: String? get() = null

    /**
     * Whether an empty answer is a gap in this provider's catalogue rather than a
     * miss.
     *
     * A booru matches tags, not sentences, so an obscure phrase can legitimately
     * return nothing - and the reader deserves the sentence that says what the index
     * can still be asked for rather than a grid that looks broken. A tagged catalogue
     * like Tenor's has no such hole, so it does not get the explanation.
     */
    val catalogueIsNarrow: Boolean get() = false

    /**
     * Whether asking the same query again draws a different answer.
     *
     * True only for an index whose answer is a random draw rather than a ranked
     * page - Gifukai's action endpoints re-roll on every ask. The picker offers its
     * "shuffle for a fresh set" row on exactly those answers: on a paged or ranked
     * index the same query returns the same first page, and a shuffle button there
     * would redraw the tiles it already drew.
     */
    val rerollable: Boolean get() = false

    /**
     * The sentence under an empty grid.
     *
     * It lives on the provider because the useful advice is specific to the index
     * that came back empty: a booru needs "name one tag", nekos.best needs "try a
     * reaction", and a keyed general index needs neither. The picker used to build
     * the booru sentence itself, which meant the second keyless provider got the
     * booru's explanation of a failure it does not have.
     */
    fun emptyHint(query: String): String = "Nothing found for \"$query\"."

    /**
     * One page of results for [query].
     *
     * [cursor] is whatever the previous page said to ask for next - a zero-based
     * post index for Safebooru, a `pos` token for Tenor - which is why it is a
     * string and not an int: the providers do not page the same way and neither
     * should have to pretend to. Null asks for the first page.
     *
     * A blank query is not a search: the caller is expected not to ask, and
     * implementations answer an empty page rather than an error, so a picker that
     * has not typed anything yet draws its placeholder instead of a failure.
     */
    suspend fun search(query: String, cursor: String? = null): Result<GifPage>
}

/**
 * One page of GIFs.
 *
 * [gridUrl] is what the picker draws (the small copy, animated whenever the provider
 * has an animation small enough for a tile); [embedUrl] is what the
 * comment gets, because the URL a reader pastes into a comment has to be the file
 * itself, at full size, not the thumbnail a search index uses to save bandwidth.
 */
data class GifResult(
    val id: String,
    val embedUrl: String,
    val gridUrl: String,
    val title: String?,
    val width: Int?,
    val height: Int?
)

data class GifPage(
    val results: List<GifResult>,
    val next: String? = null,
    val totalCount: Int? = null,
    /**
     * A sentence the picker shows above these results, when the answer needs one.
     *
     * Set by a provider that handed the query to another index: Gifukai answers
     * reaction words and sends names to Klipy, and a substitution that is not said
     * out loud is the reader searching one catalogue and getting another's tiles
     * with no way to find out. Null for an answer the chosen index gave itself.
     */
    val note: String? = null
)

/**
 * A GIF search that did not succeed, with the reason in the reader's terms.
 *
 * The three failure shapes a picker can meet - rate limited, refused, unreadable
 * answer - are worth separating from each other only in that the first tells the
 * reader to wait and the others tell them the provider itself is the problem. Each
 * is one sentence, because the panel has to show it under a search field.
 */
open class GifSearchFailure(message: String) : IOException(message)

/** Tenor v2, with the reader's own key. */
class TenorGifs(
    private val apiKey: String,
    private val client: OkHttpClient = SafebooruGifs.defaultClient(),
    moshi: Moshi = NetworkClient.json
) : GifSearchApi {

    override val providerName: String get() = "Tenor"

    private val adapter = moshi.adapter(TenorResponse::class.java)

    private val redirectSafeClient: OkHttpClient by lazy { client.withoutRedirects() }

    override suspend fun search(query: String, cursor: String?): Result<GifPage> =
        withContext(Dispatchers.IO) {
            val term = query.trim()
            if (term.isEmpty()) return@withContext Result.success(GifPage(emptyList()))
            if (apiKey.isBlank()) {
                return@withContext Result.failure(
                    GifSearchFailure("No Tenor key is saved. Add one in Settings, or leave it blank to search Safebooru.")
                )
            }

            val built = runCatching {
                ENDPOINT.toHttpUrl().newBuilder()
                    .addQueryParameter("q", term)
                    .addQueryParameter("key", apiKey.trim())
                    // v2 authenticates with `key` alone; `client_key` is the v1
                    // identifier and is ignored here. It is sent anyway because a
                    // proxy or a gateway that still speaks v1 then has the app name
                    // instead of an anonymous caller.
                    .addQueryParameter("client_key", CLIENT_KEY)
                    .addQueryParameter("limit", PAGE_SIZE.toString())
                    // Only the formats the picker actually uses. Requesting all of
                    // them makes every response several times bigger for tiles that
                    // are never drawn, and `nanogif` is the 90px copy that keeps a
                    // slow connection scrolling instead of stalled.
                    .addQueryParameter("media_filter", "gif,tinygif,nanogif,previewgif")
                    .addQueryParameter("contentfilter", CONTENT_FILTER)
                    .addQueryParameter("locale", LOCALE)
                    .apply { cursor?.let { addQueryParameter("pos", it) } }
                    .build()
            }
            val request = built.getOrNull()?.let {
                Request.Builder().url(it).header("Accept", "application/json").build()
            } ?: return@withContext Result.failure(GifSearchFailure("That search could not be built."))

            try {
                redirectSafeClient.newCall(request).execute().use { response ->
                    if (response.code in 300..399 ||
                        !isGifProviderApiUrl(GifProvider.TENOR, response.request.url.toString())
                    ) {
                        return@withContext Result.failure(
                            GifSearchFailure("Tenor redirected somewhere this app will not fetch.")
                        )
                    }
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            GifSearchFailure(
                                when (response.code) {
                                    400, 401, 403, 404 -> "Tenor refused the saved key. Tenor's public API was retired in 2026, so a key may no longer be accepted; try Klipy or GIPHY in Settings."
                                    429 -> "Tenor is limiting requests. Wait a minute, then try again."
                                    else -> "Tenor is not answering right now (HTTP ${response.code})."
                                }
                            )
                        )
                    }
                    if (!isJsonContentType(response.header("Content-Type"))) {
                        return@withContext Result.failure(
                            GifSearchFailure("Tenor did not answer with JSON. Try again in a moment.")
                        )
                    }
                    val body = response.body?.string().orEmpty()
                    val parsed = runCatching { adapter.fromJson(body) }.getOrNull()
                        ?: return@withContext Result.failure(
                            GifSearchFailure("Tenor answered with something unreadable.")
                        )
                    Result.success(parsed.toGifPage())
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(GifSearchFailure("Could not reach Tenor."))
            }
        }

    companion object {
        private const val ENDPOINT = "https://tenor.googleapis.com/v2/search"

        /**
         * Tenor's content filter, fixed rather than chosen.
         *
         * `medium` is the level a comment thread on AniList is at: enough of the
         * catalogue to be useful, without the app deciding on the reader's behalf
         * that they want everything. Making it a setting would be a second list of
         * names for one dropdown.
         */
        private const val CONTENT_FILTER = "medium"
        private const val PAGE_SIZE = 20

        /** The v1 app identifier, harmless on v2 and useful to a v1 gateway. */
        private const val CLIENT_KEY = "anisequel"

        /** The picker's copy is English; the catalogue still answers other languages. */
        private const val LOCALE = "en_US"
    }
}


/** Tenor v2's search response. */
/**
 * Tenor's media map, flattened to the two URLs this app needs.
 *
 * `gif` is the embed, `tinygif` is the tile, and `previewgif` is the fallback for a
 * record that carries only the smallest copy. A result with no GIF URL at all is
 * dropped rather than embedded as a blank. Top-level and internal so a renamed
 * field shows up in a JVM test rather than as an empty grid in somebody's picker.
 */
internal fun TenorResponse.toGifPage(): GifPage {
    val rows = results.orEmpty().filterNotNull().mapNotNull { entry ->
        val formats = entry.mediaFormats ?: return@mapNotNull null
        val embedFormat = listOf(formats.gif, formats.tinygif, formats.nanoGif, formats.previewGif)
            .firstOrNull { format ->
                format?.url?.let { isGifProviderMediaUrl(GifProvider.TENOR, it) } == true
            } ?: return@mapNotNull null
        val embed = embedFormat.url ?: return@mapNotNull null
        val grid = listOf(formats.tinygif, formats.nanoGif, formats.previewGif)
            .firstNotNullOfOrNull { format ->
                format?.url?.takeIf { isGifProviderMediaUrl(GifProvider.TENOR, it) }
            } ?: embed
        val dims = embedFormat.dims
        GifResult(
            id = entry.id ?: embed,
            embedUrl = embed,
            gridUrl = grid,
            title = entry.title,
            width = dims?.getOrNull(0),
            height = dims?.getOrNull(1)
        )
    }
    // A blank `next` is Tenor's end of results; passing it back as `pos=` asked for
    // the first page again and appended it under itself.
    return GifPage(results = rows, next = next?.takeIf { rows.isNotEmpty() && it.isNotBlank() })
}

@JsonClass(generateAdapter = true)
internal data class TenorResponse(
    val results: List<TenorEntry?>? = null,
    val next: String? = null
)

@JsonClass(generateAdapter = true)
internal data class TenorEntry(
    val id: String? = null,
    val title: String? = null,
    @Json(name = "media_formats") val mediaFormats: TenorFormats? = null
)

@JsonClass(generateAdapter = true)
internal data class TenorFormats(
    val gif: TenorFormat? = null,
    val tinygif: TenorFormat? = null,
    @Json(name = "nanogif") val nanoGif: TenorFormat? = null,
    @Json(name = "previewgif") val previewGif: TenorFormat? = null
)

@JsonClass(generateAdapter = true)
internal data class TenorFormat(
    val url: String? = null,
    val dims: List<Int>? = null
)
