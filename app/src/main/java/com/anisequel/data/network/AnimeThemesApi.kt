package com.anisequel.data.network

import com.anisequel.data.model.ThemeSong
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * AnimeThemes.moe public GraphQL API, read for one title's openings and endings.
 *
 * Open so a test can subclass [themes] and count the requests a title makes: the
 * question "was a failed request cached as no themes" is about calls, and the only
 * honest way to ask it is with an API that answers on cue instead of a network.
 *
 * ## Why AniSequel talks to a second service at all
 *
 * It does so for exactly one section. AniList GraphQL has **no theme-song data** -
 * there is no openings field, no themes field, nothing on Media and nothing a
 * relation could reach - so a page that shows OP/ED entries cannot get them from
 * the API the rest of the app is built on. AnimeThemes is the community database
 * for that data and its API is public, key-free and matched to AniList ids.
 *
 * ## Why GraphQL and not the JSON:API
 *
 * The JSON:API is deprecated and documents its own removal. It also returned one
 * nullable sequence and one list of videos per theme, while the data the page now
 * needs - a performer, an audio track and the external-resource mapping that
 * proves the anime is the right one - is spread across nested includes. The
 * GraphQL document asks for exactly those fields in one POST, so the section
 * parses the shape the service documents as current.
 *
 * ## What it is not allowed to do
 *
 * - **Never send the AniList token.** This is a third party. The client below is
 *   its own OkHttpClient with no interceptors, for the same reason WidgetCover
 *   and UpdateManager build theirs.
 * - **Never block the page.** The request has short timeouts, runs on
 *   Dispatchers.IO, and a failure is thrown to the repository that asked. A title
 *   page that waited on a third party would trade a section for the whole screen.
 *   The exception is deliberate: an empty list is a real answer - the service has
 *   no themes for this id - and returning it for a timeout too made a dead request
 *   indistinguishable from a settled one, including to the cache in
 *   [com.anisequel.data.repository.ThemeSongsRepository].
 * - **Never invent a match.** findAnimeByExternalSite is asked for the AniList
 *   id, and the answer is still checked for an ANILIST resource carrying that id
 *   before a song is returned. A service-side mapping change then loses the
 *   section rather than printing another show's themes under this one.
 */
/** The documented GraphQL endpoint. Not the retired JSON:API host. */
internal const val ANIME_THEMES_GRAPHQL_URL = "https://graphql.animethemes.moe/"

open class AnimeThemesApi(
    private val client: OkHttpClient = defaultClient(),
    moshi: Moshi = NetworkClient.json
) {

    private val responseAdapter = moshi.adapter(AnimeThemesGraphQlResponse::class.java)
    private val requestAdapter = moshi.adapter(AnimeThemesGraphQlRequest::class.java)

    /**
     * The themes for [anilistId], with [artworkUrl] used as each card's art.
     *
     * The API video entries carry no thumbnail, and its only images are the
     * anime covers - a row of six cards all showing the same poster would be
     * noise. The page hands in the title's own banner/cover instead, which at
     * least matches the page the cards sit on; the artwork is decorative and
     * the badge and song title carry the meaning.
     */
    open suspend fun themes(anilistId: Int, artworkUrl: String?): List<ThemeSong> =
        withContext(Dispatchers.IO) {
            val body = requestAdapter.toJson(
                AnimeThemesGraphQlRequest(
                    query = THEMES_QUERY,
                    variables = AnimeThemesVariables(id = listOf(anilistId))
                )
            )
            val request = Request.Builder()
                .url(ANIME_THEMES_GRAPHQL_URL)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .post(body.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("AnimeThemes answered HTTP ${response.code}")
                }
                val payload = response.body?.string()
                    ?: throw IOException("AnimeThemes answered with no body")
                val parsed = responseAdapter.fromJson(payload)
                    ?: throw IOException("AnimeThemes answered with no JSON object")
                // A candidate whose resource mapping does not carry this
                // exact AniList id is not this title, however similar its
                // name looks. The section is optional, so no match is the
                // only honest answer, and it is a *successful* empty answer:
                // the repository may cache it and the rail may say so.
                parsed.data?.anime.orEmpty()
                    .firstOrNull { it.hasAniListResource(anilistId) }
                    ?.animethemes.orEmpty()
                    .map { it.toDto() }
                    .toThemeSongs(artworkUrl)
            }
        }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /**
         * The document the section needs, and nothing else.
         *
         * resources is not decoration: it is the AniList-to-AnimeThemes mapping
         * that makes the match safe, and the mapper refuses an answer without it.
         * animethemeentries.videos.audio is the optional audio track - most
         * themes have one, some do not, and the card has to be able to tell those
         * apart rather than play a guessed file.
         */
        const val THEMES_QUERY = """
            query AniSequelAnimeThemes(${'$'}id: [Int!]) {
              findAnimeByExternalSite(site: ANILIST, id: ${'$'}id) {
                id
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
                    videos {
                      nodes {
                        id
                        link
                        mimetype
                        audio {
                          id
                          link
                          mimetype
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
 * One AnimeThemes anime, converted to the row model.
 *
 * The **resource mapping is the match**, not the title. AniList ids are not
 * globally unique - anime/7 and manga/7 are different titles - and a title
 * string is localized, romanised and re-spelled by every contributor. The
 * service's own mapping from an AniList id is the only identifier here that cannot
 * mean two shows, so an answer without it is discarded before any card is drawn.
 */
internal fun AnimeThemesGraphQlAnimeDto.hasAniListResource(anilistId: Int): Boolean =
    resources?.nodes.orEmpty().any { resource ->
        resource.site.equals("ANILIST", ignoreCase = true) &&
            resource.externalId == anilistId
    }

/**
 * Pure, and separate from the request, because this is the part with edge cases:
 * a theme with no song, a version with no video, a theme with several broadcast
 * versions, and a performer list that may be empty. A JVM test can pin all of
 * them without a network.
 */
internal fun AnimeThemeGraphQlDto.toDto(): AnimeThemeDto = AnimeThemeDto(
    type = type,
    sequence = sequence,
    slug = slug,
    song = AnimeThemeSongDto(
        title = song?.title?.romaji?.takeIf { it.isNotBlank() }
            ?: song?.title?.native?.takeIf { it.isNotBlank() },
        artist = song?.performances.orEmpty()
            .mapNotNull { it.artist?.name?.main?.takeIf { name -> name.isNotBlank() } }
            .distinct()
            .joinToString(", ")
            .takeIf { it.isNotBlank() }
    ),
    animethemeentries = animethemeentries.orEmpty().map { entry ->
        AnimeThemeEntryDto(
            videos = entry.videos?.nodes.orEmpty().map { video ->
                AnimeThemeVideoDto(
                    link = video.link,
                    audioUrl = video.audio?.link?.takeIf { it.isNotBlank() }
                )
            },
            episodes = entry.episodes,
            spoiler = entry.spoiler
        )
    }
)

/**
 * The themes of one AnimeThemes anime, ordered the way the row reads.
 *
 * - The **slug** is preferred for the badge: sequence is documented as
 *   nullable and the fetched examples include a theme whose slug is ED1 while
 *   its sequence is null.
 * - A theme with no playable video is still listed. The song is information;
 *   the card play control simply does nothing without a URL.
 * - Openings sort before endings, then by their own label, so the row reads
 *   OP1, OP2, ED1 rather than in whatever order the service answered.
 * - **One card per label**: an OP with several broadcast versions is several
 *   entries under one slug, and three copies of OP1 is not three themes. The
 *   first playable video wins; audio is kept alongside it.
 */
internal fun List<AnimeThemeDto>.toThemeSongs(fallbackArt: String?): List<ThemeSong> =
    mapNotNull { theme ->
        val type = theme.type?.uppercase(Locale.ROOT)?.takeIf { it == "OP" || it == "ED" }
            ?: return@mapNotNull null
        val label = theme.slug?.takeIf { it.isNotBlank() }?.uppercase(Locale.ROOT)
            ?: theme.sequence?.let { type + it }
            ?: type
        val entries = theme.animethemeentries.orEmpty()
        val video = entries
            .asSequence()
            .flatMap { entry -> entry.videos.orEmpty().asSequence() }
            .mapNotNull { it.link?.takeIf(String::isNotBlank) }
            .firstOrNull()
        val audio = entries
            .asSequence()
            .flatMap { entry -> entry.videos.orEmpty().asSequence() }
            .mapNotNull { it.audioUrl?.takeIf(String::isNotBlank) }
            .firstOrNull()
        ThemeSong(
            label = label,
            type = type,
            title = theme.song?.title?.takeIf { it.isNotBlank() },
            artist = theme.song?.artist?.takeIf { it.isNotBlank() },
            videoUrl = video,
            audioUrl = audio,
            artworkUrl = fallbackArt,
            episodes = entries.mapNotNull { it.episodes?.takeIf(String::isNotBlank) }
                .distinct()
                .joinToString(", ")
                .takeIf { it.isNotBlank() },
            spoiler = entries.any { it.spoiler }
        )
    }
        // One card per theme: an OP with several broadcast versions is several
        // entries under one slug, and three copies of OP1 is not three themes.
        .distinctBy { it.label }
        .sortedWith(
            compareBy(
                { if (it.isOpening) 0 else 1 },
                { it.sequenceNumber() },
                { it.label }
            )
        )

/** OP2 sorts by 2, not by the string "OP2", so OP10 stays after OP2. */
private fun ThemeSong.sequenceNumber(): Int =
    label.takeLastWhile(Char::isDigit).toIntOrNull() ?: Int.MAX_VALUE

@JsonClass(generateAdapter = true)
internal data class AnimeThemesGraphQlRequest(
    val query: String,
    val variables: AnimeThemesVariables
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemesVariables(val id: List<Int>)

@JsonClass(generateAdapter = true)
internal data class AnimeThemesGraphQlResponse(
    val data: AnimeThemesGraphQlDataDto? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemesGraphQlDataDto(
    @Json(name = "findAnimeByExternalSite")
    val anime: List<AnimeThemesGraphQlAnimeDto>? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemesGraphQlAnimeDto(
    val id: Int? = null,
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
    val audio: AnimeThemeAudioDto? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemeAudioDto(
    val id: Int? = null,
    val link: String? = null,
    val mimetype: String? = null
)

/**
 * The JSON:API shapes, kept because the mapper above is their model and the
 * round-trip tests build them directly. The request no longer reads this host.
 */
@JsonClass(generateAdapter = true)
internal data class AnimeThemesResponse(
    val anime: List<AnimeThemesAnimeDto>? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemesAnimeDto(
    val name: String? = null,
    val animethemes: List<AnimeThemeDto>? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemeDto(
    val type: String? = null,
    val sequence: Int? = null,
    val slug: String? = null,
    val song: AnimeThemeSongDto? = null,
    @Json(name = "animethemeentries") val animethemeentries: List<AnimeThemeEntryDto>? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemeSongDto(
    val title: String? = null,
    val artist: String? = null
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemeEntryDto(
    val videos: List<AnimeThemeVideoDto>? = null,
    val episodes: String? = null,
    val spoiler: Boolean = false
)

@JsonClass(generateAdapter = true)
internal data class AnimeThemeVideoDto(
    val link: String? = null,
    val audioUrl: String? = null
)
