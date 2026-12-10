package com.anisequel

import com.anisequel.data.model.AnimeTheme
import com.anisequel.data.model.ThemeKind
import com.anisequel.data.model.ThemeVersion
import com.anisequel.data.model.ThemeVideoSource
import com.anisequel.data.model.formatThemeFileSize
import com.anisequel.data.model.playbackSelection
import com.anisequel.data.model.preferredThemeVideo
import com.anisequel.data.model.resolveThemeKindFilter
import com.anisequel.data.model.sortedForDisplay
import com.anisequel.data.model.themeSongsSummary
import com.anisequel.data.network.ANIME_THEMES_GRAPHQL_URL
import com.anisequel.data.network.AnimeThemeArtistDto
import com.anisequel.data.network.AnimeThemeArtistNameDto
import com.anisequel.data.network.AnimeThemeAudioDto
import com.anisequel.data.network.AnimeThemeEntryGraphQlDto
import com.anisequel.data.network.AnimeThemeGraphQlDto
import com.anisequel.data.network.AnimeThemePerformanceDto
import com.anisequel.data.network.AnimeThemeSongGraphQlDto
import com.anisequel.data.network.AnimeThemeTitleDto
import com.anisequel.data.network.AnimeThemeVideoConnectionDto
import com.anisequel.data.network.AnimeThemeVideoGraphQlDto
import com.anisequel.data.network.AnimeThemesGraphQlAnimeDto
import com.anisequel.data.network.AnimeThemesGraphQlDataDto
import com.anisequel.data.network.AnimeThemesGraphQlErrorDto
import com.anisequel.data.network.AnimeThemesAnswer
import com.anisequel.data.network.AnimeThemesApi
import com.anisequel.data.network.AnimeThemesGraphQlResponse
import com.anisequel.data.network.PermanentAnimeThemesException
import com.anisequel.data.network.isOptionalSongError
import com.anisequel.data.network.parseAnimeThemesRetryAfter
import com.anisequel.data.network.AnimeThemesResourceConnectionDto
import com.anisequel.data.network.AnimeThemesResourceDto
import com.anisequel.data.network.hasAniListResource
import com.anisequel.data.network.themesFromGraphQl
import com.anisequel.data.network.toAnimeThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * The theme hierarchy, mapped from AnimeThemes' GraphQL.
 *
 * The rebuild's contract in tests: no version or source is discarded on
 * the way in (the old mapper kept the first playable video and dropped
 * the rest, which played OP1 v1's file under OP1's name forever), insert
 * songs exist, a GraphQL `errors` answer is a failure and never an empty
 * success an unsuspecting cache could store, and the preferred-source
 * rule chooses creditless/non-overlap/higher-resolution in that order.
 */
class ThemeSongsTest {

    @Test
    fun `a sub-kilobyte file is sized in bytes, not zero kilobytes`() {
        // Integer division under the KB branch printed "0 KB" for any file
        // under a kilobyte - a size of nothing for a file that exists.
        assertEquals("512 B", formatThemeFileSize(512))
        assertEquals("1 KB", formatThemeFileSize(1_500))
        assertEquals("24 MB", formatThemeFileSize(24_000_000))
    }

    private fun anime(
        vararg themes: AnimeThemeGraphQlDto,
        externalId: Int = 16498,
        site: String = "ANILIST"
    ) = AnimeThemesGraphQlAnimeDto(
        id = 99,
        slug = "shingeki-no-kyojin",
        resources = AnimeThemesResourceConnectionDto(
            nodes = listOf(AnimeThemesResourceDto(site = site, externalId = externalId))
        ),
        animethemes = themes.toList()
    )

    private fun graphQlTheme(
        type: String?,
        slug: String? = null,
        sequence: Int? = null,
        title: String? = null,
        artists: List<String> = emptyList(),
        entries: List<AnimeThemeEntryGraphQlDto> = listOf(
            AnimeThemeEntryGraphQlDto(
                episodes = "1-12",
                videos = AnimeThemeVideoConnectionDto(
                    nodes = listOf(AnimeThemeVideoGraphQlDto(link = "https://v/x.webm"))
                )
            )
        )
    ) = AnimeThemeGraphQlDto(
        id = 1,
        type = type,
        sequence = sequence,
        slug = slug,
        song = AnimeThemeSongGraphQlDto(
            title = title?.let { AnimeThemeTitleDto(romaji = it) },
            performances = artists.map { name ->
                AnimeThemePerformanceDto(
                    AnimeThemeArtistDto(AnimeThemeArtistNameDto(main = name))
                )
            }
        ),
        animethemeentries = entries
    )

    @Test
    fun `openings endings and inserts sort by kind then sequence`() {
        val themes = anime(
            graphQlTheme("ED", slug = "ED1"),
            graphQlTheme("IN", slug = "IN2"),
            graphQlTheme("OP", slug = "OP10"),
            graphQlTheme("OP", slug = "OP2"),
            graphQlTheme("IN", slug = "IN1")
        ).toAnimeThemes()

        assertEquals(
            listOf("OP2", "OP10", "ED1", "IN1", "IN2"),
            themes.map { it.label }
        )
        assertEquals(
            listOf(
                ThemeKind.OPENING, ThemeKind.OPENING, ThemeKind.ENDING,
                ThemeKind.INSERT, ThemeKind.INSERT
            ),
            themes.map { it.type }
        )
    }

    @Test
    fun `a null sequence falls back to the slug, then to the type`() {
        assertEquals(
            "ED1",
            anime(graphQlTheme("ED", slug = "ED1", sequence = null))
                .toAnimeThemes().single().label
        )
        assertEquals(
            "OP2",
            anime(graphQlTheme("OP", sequence = 2)).toAnimeThemes().single().label
        )
        assertEquals(
            "OP",
            anime(graphQlTheme("OP")).toAnimeThemes().single().label
        )
    }

    @Test
    fun `every version and every source survives the mapping`() {
        val theme = anime(
            graphQlTheme(
                "OP", slug = "OP1",
                entries = listOf(
                    AnimeThemeEntryGraphQlDto(
                        id = 10, version = 1, episodes = "1-12",
                        videos = AnimeThemeVideoConnectionDto(
                            nodes = listOf(
                                AnimeThemeVideoGraphQlDto(
                                    id = 100, link = "https://v/v1-720.webm",
                                    resolution = 720,
                                    audio = AnimeThemeAudioDto(
                                        id = 200, link = "https://a/v1.ogg", size = 4_000_000L
                                    )
                                ),
                                AnimeThemeVideoGraphQlDto(
                                    id = 101, link = "https://v/v1-1080nc.webm",
                                    resolution = 1080, nc = true, size = 25_000_000L
                                )
                            )
                        )
                    ),
                    AnimeThemeEntryGraphQlDto(
                        id = 11, version = 2, episodes = "13-", spoiler = true,
                        videos = AnimeThemeVideoConnectionDto(
                            nodes = listOf(
                                AnimeThemeVideoGraphQlDto(
                                    id = 102, link = "https://v/v2.webm", nc = true
                                )
                            )
                        )
                    )
                )
            )
        ).toAnimeThemes().single()

        assertEquals("shingeki-no-kyojin", theme.sourceSlug)
        assertEquals("https://animethemes.moe/anime/shingeki-no-kyojin", theme.sourceUrl)
        assertEquals(2, theme.versions.size)
        assertEquals(listOf(1, 2), theme.versions.map { it.version })
        assertEquals(listOf("1-12", "13-"), theme.versions.map { it.episodes })
        assertEquals(2, theme.versions[0].videos.size)
        assertEquals(720, theme.versions[0].videos[0].resolution)
        assertEquals("https://a/v1.ogg", theme.versions[0].videos[0].audio?.link)
        assertTrue(theme.versions[0].videos[1].isCreditless)
        assertTrue(theme.versions[1].spoiler)
        assertTrue(theme.hasSpoiler)
    }

    @Test
    fun `duplicate performers are credited once`() {
        val theme = anime(
            graphQlTheme("ED", slug = "ED1", artists = listOf("LiSA", "LiSA", "  "))
        ).toAnimeThemes().single()

        assertEquals(listOf("LiSA"), theme.song.artists.map { it.name })
        assertEquals("LiSA", theme.artistLine)
    }

    @Test
    fun `a theme without a video is still listed and unplayable`() {
        val theme = anime(
            graphQlTheme(
                "OP", slug = "OP1", title = "Guren no Yumiya",
                entries = listOf(
                    AnimeThemeEntryGraphQlDto(
                        videos = AnimeThemeVideoConnectionDto(
                            nodes = listOf(AnimeThemeVideoGraphQlDto(link = null))
                        )
                    )
                )
            )
        ).toAnimeThemes().single()

        assertFalse(theme.isPlayable)
        assertEquals("Guren no Yumiya", theme.title)
        assertNull(theme.preferredVideo)
    }

    @Test
    fun `unknown and missing theme types are dropped, inserts are not`() {
        val themes = anime(
            graphQlTheme("BZ", slug = "BZ1"),
            graphQlTheme(null, slug = "OP9"),
            graphQlTheme("IN", slug = "IN1")
        ).toAnimeThemes()

        assertEquals(listOf("IN1"), themes.map { it.label })
    }

    @Test
    fun `missing relationships map to empty, never crash`() {
        val theme = anime(
            AnimeThemeGraphQlDto(id = 5, type = "OP", slug = "OP1")
        ).toAnimeThemes().single()

        assertTrue(theme.versions.isEmpty())
        assertEquals(emptyList<String>(), theme.song.artists.map { it.name })
        assertFalse(theme.isPlayable)
    }

    @Test
    fun `the header counts openings endings and inserts separately`() {
        val themes = anime(
            graphQlTheme("OP", slug = "OP1"),
            graphQlTheme("OP", slug = "OP2"),
            graphQlTheme("ED", slug = "ED1"),
            graphQlTheme("IN", slug = "IN1")
        ).toAnimeThemes()

        assertEquals("2 openings · 1 ending · 1 insert", themes.themeSongsSummary())
        assertEquals("1 opening", themes.take(1).themeSongsSummary())
    }

    @Test
    fun `the filter follows the themes that survived a refresh`() {
        val both = anime(graphQlTheme("OP", slug = "OP1"), graphQlTheme("ED", slug = "ED1"))
            .toAnimeThemes()
        val openingsOnly = anime(graphQlTheme("OP", slug = "OP1")).toAnimeThemes()

        assertEquals(ThemeKind.ENDING, resolveThemeKindFilter(ThemeKind.ENDING, both))
        assertNull(resolveThemeKindFilter(null, both))
        // A refresh can empty the kind the reader had up; the choice
        // resolves to a kind that still has themes instead of an empty rail.
        assertEquals(
            ThemeKind.OPENING,
            resolveThemeKindFilter(ThemeKind.ENDING, openingsOnly)
        )
        assertEquals(
            ThemeKind.OPENING,
            resolveThemeKindFilter(ThemeKind.INSERT, openingsOnly)
        )
    }

    @Test
    fun `the GraphQL endpoint is the documented one`() {
        assertEquals("https://graphql.animethemes.moe/", ANIME_THEMES_GRAPHQL_URL)
    }

    /**
     * A rejected GraphQL query answers HTTP 200 with `errors` and null
     * data. Reading that as an empty list — the old behaviour — filed a
     * schema break under "this anime has no themes" in the cache.
     */
    @Test
    fun `a GraphQL errors answer is a failure, not an empty success`() {
        val rejected = AnimeThemesGraphQlResponse(
            data = null,
            errors = listOf(AnimeThemesGraphQlErrorDto(message = "Field 'slug' doesn't exist"))
        )

        val failure = assertThrows(IOException::class.java) {
            themesFromGraphQl(rejected, anilistId = 16498)
        }
        assertTrue(failure.message.orEmpty().contains("slug"))
    }

    @Test
    fun `a genuine empty answer stays empty`() {
        assertEquals(
            AnimeThemesAnswer.Complete(emptyList()),
            themesFromGraphQl(AnimeThemesGraphQlResponse(data = AnimeThemesGraphQlDataDto()), 1)
        )
        assertEquals(
            AnimeThemesAnswer.Complete(emptyList()),
            themesFromGraphQl(
                AnimeThemesGraphQlResponse(
                    data = AnimeThemesGraphQlDataDto(anime = listOf(anime()))
                ),
                16498
            )
        )
    }

    /**
     * Errors beside a candidate are split by provability. The live
     * service's validation errors carry no `path` (verified in the 3.0.1
     * overhaul), so they cannot be proven optional and the answer is
     * partial. An error whose path runs into a theme's `song` subtree
     * costs only that credit line - the answer stays complete.
     */
    @Test
    fun `errors beside a candidate split into partial unless provably optional`() {
        val withThemes = AnimeThemesGraphQlDataDto(
            anime = listOf(anime(graphQlTheme("OP", slug = "OP1")))
        )

        val pathless = themesFromGraphQl(
            AnimeThemesGraphQlResponse(
                data = withThemes,
                errors = listOf(AnimeThemesGraphQlErrorDto(message = "partial"))
            ),
            16498
        )
        val partial = pathless as AnimeThemesAnswer.Partial
        assertEquals(listOf("OP1"), partial.themes.map { it.label })
        assertEquals(listOf("partial"), partial.errorMessages)

        val songPath = listOf<Any?>("findAnimeByExternalSite", 0, "animethemes", 0, "song", "title")
        val songOnly = themesFromGraphQl(
            AnimeThemesGraphQlResponse(
                data = withThemes,
                errors = listOf(
                    AnimeThemesGraphQlErrorDto(message = "credit resolver", path = songPath)
                )
            ),
            16498
        )
        assertEquals(
            listOf("OP1"),
            (songOnly as AnimeThemesAnswer.Complete).themes.map { it.label }
        )

        // A path into the version lists may have swallowed themes: not optional.
        val entryPath = listOf<Any?>(
            "findAnimeByExternalSite", 0, "animethemes", 0, "animethemeentries"
        )
        assertTrue(
            themesFromGraphQl(
                AnimeThemesGraphQlResponse(
                    data = withThemes,
                    errors = listOf(AnimeThemesGraphQlErrorDto(message = "x", path = entryPath))
                ),
                16498
            ) is AnimeThemesAnswer.Partial
        )
        assertTrue(AnimeThemesGraphQlErrorDto(path = songPath).isOptionalSongError())
        assertFalse(AnimeThemesGraphQlErrorDto(path = entryPath).isOptionalSongError())
        assertFalse(AnimeThemesGraphQlErrorDto().isOptionalSongError())
    }

    @Test
    fun `an errors answer with no candidate is a permanent failure`() {
        val failure = assertThrows(PermanentAnimeThemesException::class.java) {
            themesFromGraphQl(
                AnimeThemesGraphQlResponse(
                    data = null,
                    errors = listOf(AnimeThemesGraphQlErrorDto(message = "Cannot query field"))
                ),
                16498
            )
        }
        assertTrue(failure.message.orEmpty().contains("Cannot query field"))
    }

    /**
     * The service can answer with a title of a different namespace under
     * the same id. The resource mapping is the only field that disproves
     * it, so an answer without a matching ANILIST resource is discarded —
     * and thanks to the errors rule above, still an honest empty, not a
     * failure: the mapping simply is not there.
     */
    @Test
    fun `a candidate without the AniList resource never becomes a theme`() {
        val wrongSite = AnimeThemesGraphQlAnimeDto(
            id = 7,
            resources = AnimeThemesResourceConnectionDto(
                nodes = listOf(AnimeThemesResourceDto(site = "MAL", externalId = 7))
            ),
            animethemes = listOf(graphQlTheme("OP", slug = "OP1"))
        )
        val wrongId = AnimeThemesGraphQlAnimeDto(
            id = 7,
            resources = AnimeThemesResourceConnectionDto(
                nodes = listOf(AnimeThemesResourceDto(site = "ANILIST", externalId = 8))
            ),
            animethemes = listOf(graphQlTheme("OP", slug = "OP1"))
        )

        assertFalse(wrongSite.hasAniListResource(7))
        assertFalse(wrongId.hasAniListResource(7))
        assertTrue(anime().hasAniListResource(16498))
        assertEquals(
            AnimeThemesAnswer.Complete(emptyList()),
            themesFromGraphQl(
                AnimeThemesGraphQlResponse(
                    data = AnimeThemesGraphQlDataDto(anime = listOf(wrongSite, wrongId))
                ),
                7
            )
        )
    }

    @Test
    fun `the preferred source is creditless, then non-overlapping, then resolution`() {
        fun video(
            id: Int, link: String, resolution: Int? = null,
            creditless: Boolean = false, overlap: Boolean = false, bluray: Boolean = false
        ) = ThemeVideoSource(
            id = id, link = link, resolution = resolution,
            creditless = creditless, overlap = overlap, bluray = bluray
        )

        // Creditless wins even at lower resolution.
        assertEquals(
            "nc",
            preferredThemeVideo(
                listOf(video(1, "hd", 1080), video(2, "nc", 720, creditless = true))
            )?.link
        )
        // A normal cut wins over an overlapping one at the same creditless state.
        assertEquals(
            "normal",
            preferredThemeVideo(
                listOf(video(1, "overlap", 1080, overlap = true), video(2, "normal", 720))
            )?.link
        )
        // Then resolution, then the service id as the stable tie-break.
        assertEquals(
            "1080",
            preferredThemeVideo(listOf(video(1, "720", 720), video(2, "1080", 1080)))?.link
        )
        assertEquals(
            "first",
            preferredThemeVideo(listOf(video(3, "second"), video(1, "first")))?.link
        )
        // Unplayable entries never win.
        assertNull(preferredThemeVideo(listOf(video(1, ""), video(2, "  "))))
    }

    @Test
    fun `a selection carries the chosen version source and its audio`() {
        val v1 = ThemeVersion(
            id = 10, version = 1, episodes = "1-12",
            videos = listOf(
                ThemeVideoSource(
                    id = 100, link = "https://v/720.webm", resolution = 720,
                    audio = com.anisequel.data.model.ThemeAudioSource(
                        link = "https://a/song.ogg"
                    )
                )
            )
        )
        val v2 = ThemeVersion(
            id = 11, version = 2, episodes = "13-",
            videos = listOf(ThemeVideoSource(id = 101, link = "https://v/v2.webm"))
        )
        val theme = AnimeTheme(
            type = ThemeKind.OPENING, slug = "OP1",
            versions = listOf(v1, v2)
        )

        val second = theme.playbackSelection(v2, artworkUrl = "https://art/x.jpg")
        assertEquals("https://v/v2.webm", second.videoUrl)
        assertEquals("13-", second.episodesLabel)
        assertNull(second.audioUrl)
        assertEquals("https://art/x.jpg", second.artworkUrl)

        val firstAudio = theme.playbackSelection(v1, audioOnly = true)
        assertEquals("https://a/song.ogg", firstAudio.audioUrl)
        assertTrue(firstAudio.audioOnly)

        // Audio-only for a video with no track stays video: no fabricated option.
        assertFalse(theme.playbackSelection(v2, audioOnly = true).audioOnly)
    }

    @Test
    fun `sortedForDisplay is stable across kinds on domain values`() {
        val themes = listOf(
            AnimeTheme(type = ThemeKind.INSERT, slug = "IN1"),
            AnimeTheme(type = ThemeKind.OPENING, slug = "OP1")
        )
        assertEquals(listOf("OP1", "IN1"), themes.sortedForDisplay().map { it.label })
    }

    // ---- the service's current schema --------------------------------------

    /**
     * The drift that hid every theme: the service removed `creditless` and
     * `bluray` from `Video` and made `overlap` an enum, so the old query
     * failed validation on every request and the old DTO threw parsing the
     * enum it expected as a Boolean. These are the spellings it answers
     * today (verified against the live schema), mapped onto the flags the
     * preferred-source rule reads.
     */
    @Test
    fun `the overlap enum and the source enum map onto the model flags`() {
        val theme = anime(
            AnimeThemeGraphQlDto(
                id = 1, type = "OP", sequence = 1, slug = "OP1",
                animethemeentries = listOf(
                    AnimeThemeEntryGraphQlDto(
                        id = 10, version = 1,
                        videos = AnimeThemeVideoConnectionDto(
                            nodes = listOf(
                                AnimeThemeVideoGraphQlDto(
                                    id = 100, link = "https://v/bd.webm",
                                    overlap = "TRANS", source = "BD"
                                ),
                                AnimeThemeVideoGraphQlDto(
                                    id = 101, link = "https://v/dvd.webm",
                                    overlap = "NONE", source = "DVD"
                                ),
                                AnimeThemeVideoGraphQlDto(
                                    id = 102, link = "https://v/web.webm",
                                    overlap = "OVER", source = "WEB"
                                )
                            )
                        )
                    )
                )
            )
        ).toAnimeThemes().single()

        val videos = theme.versions.single().videos
        assertTrue(videos[0].overlap)
        assertTrue(videos[0].bluray)
        assertFalse(videos[1].overlap)
        assertFalse(videos[1].bluray)
        assertTrue(videos[2].overlap)
        assertFalse(videos[2].bluray)
    }

    // ---- the retry loop, over a fake wire ----------------------------------

    /** A client whose every call is answered by [respond], counting as it goes. */
    private fun flakyClient(
        calls: AtomicInteger,
        respond: (Int) -> Response
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain -> respond(calls.incrementAndGet()) }
        .build()

    private fun respond(
        code: Int,
        body: String,
        retryAfter: String? = null
    ): Response = Response.Builder()
        .request(Request.Builder().url("https://graphql.animethemes.moe/").build())
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("test")
        .body(body.toResponseBody("application/json".toMediaType()))
        .apply { retryAfter?.let { header("Retry-After", it) } }
        .build()

    private val emptyAnswer = """{"data":{"findAnimeByExternalSite":[]}}"""

    private fun completeEmpty(answer: AnimeThemesAnswer): Boolean =
        (answer as? AnimeThemesAnswer.Complete)?.themes?.isEmpty() == true

    @Test
    fun `a transient 500 is retried until the service answers`() = runBlocking {
        val calls = AtomicInteger(0)
        val api = AnimeThemesApi(
            client = flakyClient(calls) { n ->
                if (n < 3) respond(500, "boom") else respond(200, emptyAnswer)
            }
        )

        assertTrue(completeEmpty(api.themes(21)))
        assertEquals(3, calls.get())
    }

    /**
     * The retry that never ran: an unreadable body throws Moshi's
     * `JsonDataException`, a RuntimeException the IOException catch did
     * not see, so one malformed answer ended the request - and the
     * reader's Retry button, which re-asks the same way. Wrapped as an
     * IOException it takes the same retry path as a 500.
     */
    @Test
    fun `unreadable JSON is retried instead of escaping the loop`() = runBlocking {
        val calls = AtomicInteger(0)
        val api = AnimeThemesApi(
            client = flakyClient(calls) { n ->
                if (n == 1) respond(200, """{"data":42}""") else respond(200, emptyAnswer)
            }
        )

        assertTrue(completeEmpty(api.themes(21)))
        assertEquals(2, calls.get())
    }

    /**
     * A permanent answer is asked once. The old loop retried validation
     * failures three times - the document was rejected, and asking the
     * same rejected question at a volunteer service only proved it twice
     * more. A non-429 4xx is the same shape: the request itself is wrong.
     */
    @Test
    fun `a GraphQL validation error is not retried`() = runBlocking {
        val calls = AtomicInteger(0)
        val api = AnimeThemesApi(
            client = flakyClient(calls) {
                respond(200, """{"errors":[{"message":"Cannot query field x"}]}""")
            }
        )

        assertThrows(PermanentAnimeThemesException::class.java) {
            runBlocking { api.themes(21) }
        }
        assertEquals(1, calls.get())
    }

    @Test
    fun `a permanent 4xx is not retried`() = runBlocking {
        val calls = AtomicInteger(0)
        val api = AnimeThemesApi(
            client = flakyClient(calls) { respond(400, "bad request") }
        )

        assertThrows(PermanentAnimeThemesException::class.java) {
            runBlocking { api.themes(21) }
        }
        assertEquals(1, calls.get())
    }

    /**
     * `Retry-After` is honoured in full - both HTTP forms - and never
     * shortened to fit an arbitrary cap. The old five-second cap retried
     * *earlier* than the service asked, which is how one client becomes
     * load. When the honest pause outlasts the whole request budget the
     * call fails instead of retrying early.
     */
    @Test
    fun `a Retry-After in seconds is waited out`() = runBlocking {
        val calls = AtomicInteger(0)
        val api = AnimeThemesApi(
            client = flakyClient(calls) { n ->
                if (n == 1) respond(429, "slow down", retryAfter = "1")
                else respond(200, emptyAnswer)
            }
        )

        val startedAt = System.currentTimeMillis()
        assertTrue(completeEmpty(api.themes(21)))
        val elapsed = System.currentTimeMillis() - startedAt
        assertEquals(2, calls.get())
        assertTrue("the pause was honoured, not capped away (was ${elapsed}ms)", elapsed >= 900L)
    }

    @Test
    fun `a Retry-After in HTTP-date form is waited out`() = runBlocking {
        val calls = AtomicInteger(0)
        val whenAsked = System.currentTimeMillis() + 2_000L
        val date = java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.format(
            java.time.ZonedDateTime.ofInstant(
                java.time.Instant.ofEpochMilli(whenAsked), java.time.ZoneOffset.UTC
            )
        )
        val api = AnimeThemesApi(
            client = flakyClient(calls) { n ->
                if (n == 1) respond(429, "slow down", retryAfter = date)
                else respond(200, emptyAnswer)
            }
        )

        assertTrue(completeEmpty(api.themes(21)))
        assertEquals(2, calls.get())
    }

    @Test
    fun `a Retry-After beyond the request budget fails instead of retrying early`() = runBlocking {
        val calls = AtomicInteger(0)
        val api = AnimeThemesApi(
            client = flakyClient(calls) { respond(429, "slow down", retryAfter = "120") }
        )

        val failure = assertThrows(IOException::class.java) {
            runBlocking { api.themes(21) }
        }
        assertFalse(failure is PermanentAnimeThemesException)
        assertEquals("asked once, refused to come back early", 1, calls.get())
    }

    @Test
    fun `a 429 without Retry-After still retries on backoff`() = runBlocking {
        val calls = AtomicInteger(0)
        val api = AnimeThemesApi(
            client = flakyClient(calls) { n ->
                if (n == 1) respond(429, "slow down") else respond(200, emptyAnswer)
            }
        )

        assertTrue(completeEmpty(api.themes(21)))
        assertEquals(2, calls.get())
    }

    /** Leaving the page mid-pause stops the call; it does not retry into the void. */
    @Test
    fun `cancellation during the backoff pause propagates`() = runBlocking {
        val calls = AtomicInteger(0)
        val api = AnimeThemesApi(
            client = flakyClient(calls) { n ->
                if (n == 1) respond(500, "boom") else respond(200, emptyAnswer)
            }
        )

        val pending = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default)
            .async { api.themes(21) }
        kotlinx.coroutines.delay(150L)
        pending.cancel()
        assertThrows(kotlinx.coroutines.CancellationException::class.java) {
            runBlocking { pending.await() }
        }
        assertEquals(1, calls.get())
    }

    @Test
    fun `Retry-After parses seconds, HTTP-date and nonsense`() {
        val now = 1_700_000_000_000L
        assertEquals(120_000L, parseAnimeThemesRetryAfter("120", now))
        assertEquals(0L, parseAnimeThemesRetryAfter("-5", now))
        assertEquals(null, parseAnimeThemesRetryAfter(null, now))
        assertEquals(null, parseAnimeThemesRetryAfter("  ", now))
        assertEquals(null, parseAnimeThemesRetryAfter("eventually", now))

        val future = java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.format(
            java.time.ZonedDateTime.ofInstant(
                java.time.Instant.ofEpochMilli(now + 60_000L), java.time.ZoneOffset.UTC
            )
        )
        val parsed = parseAnimeThemesRetryAfter(future, now)
        assertTrue("a date 60s out pauses about a minute (was $parsed)", parsed in 55_000L..60_000L)

        val past = java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.format(
            java.time.ZonedDateTime.ofInstant(
                java.time.Instant.ofEpochMilli(now - 60_000L), java.time.ZoneOffset.UTC
            )
        )
        assertEquals(0L, parseAnimeThemesRetryAfter(past, now))
    }
}
