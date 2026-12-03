package com.anisequel

import com.anisequel.data.model.themeSongsShowEndings
import com.anisequel.data.model.themeSongsSummary
import com.anisequel.data.network.AnimeThemeArtistDto
import com.anisequel.data.network.AnimeThemeArtistNameDto
import com.anisequel.data.network.AnimeThemeAudioDto
import com.anisequel.data.network.AnimeThemeDto
import com.anisequel.data.network.AnimeThemeEntryDto
import com.anisequel.data.network.AnimeThemeEntryGraphQlDto
import com.anisequel.data.network.AnimeThemeGraphQlDto
import com.anisequel.data.network.AnimeThemePerformanceDto
import com.anisequel.data.network.AnimeThemeSongDto
import com.anisequel.data.network.AnimeThemeSongGraphQlDto
import com.anisequel.data.network.AnimeThemeTitleDto
import com.anisequel.data.network.AnimeThemeVideoConnectionDto
import com.anisequel.data.network.AnimeThemeVideoDto
import com.anisequel.data.network.AnimeThemeVideoGraphQlDto
import com.anisequel.data.network.ANIME_THEMES_GRAPHQL_URL
import com.anisequel.data.network.AnimeThemesGraphQlAnimeDto
import com.anisequel.data.network.AnimeThemesResourceConnectionDto
import com.anisequel.data.network.AnimeThemesResourceDto
import com.anisequel.data.network.hasAniListResource
import com.anisequel.data.network.toDto
import com.anisequel.data.network.toThemeSongs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The anime title page's opening/ending row, mapped from AnimeThemes' GraphQL.
 *
 * The section is the only part of the page fed by a service other than AniList,
 * and the response has three shapes that bite in review rather than on a device:
 * a theme whose `sequence` is null while its slug is `OP1`, a theme that carries
 * several broadcast versions under one slug, and a theme whose entries have no
 * video at all. All three are ordinary in the fetched examples, so they are pinned
 * here where a network is not needed.
 */
class ThemeSongsTest {

    private fun theme(
        type: String?,
        slug: String? = null,
        sequence: Int? = null,
        title: String? = null,
        videos: List<String?> = listOf("https://v.animethemes.moe/x.webm")
    ) = AnimeThemeDto(
        type = type,
        slug = slug,
        sequence = sequence,
        song = title?.let { AnimeThemeSongDto(it) },
        animethemeentries = videos.map { AnimeThemeEntryDto(listOf(AnimeThemeVideoDto(it))) }
    )

    @Test
    fun `openings sort before endings and keep their own labels`() {
        val songs = listOf(
            theme("ED", slug = "ED1"),
            theme("OP", slug = "OP2"),
            theme("OP", slug = "OP1")
        ).toThemeSongs(fallbackArt = "cover")

        assertEquals(listOf("OP1", "OP2", "ED1"), songs.map { it.label })
        assertEquals(listOf(true, true, false), songs.map { it.isOpening })
    }

    @Test
    fun `a null sequence falls back to the slug, then to the type`() {
        // Documented as nullable, and the fetched examples include an ED whose
        // sequence is null while its slug is ED1.
        assertEquals(
            "ED1",
            listOf(theme("ED", slug = "ED1", sequence = null))
                .toThemeSongs(null).single().label
        )
        assertEquals(
            "OP2",
            listOf(theme("OP", sequence = 2))
                .toThemeSongs(null).single().label
        )
        assertEquals(
            "OP",
            listOf(theme("OP"))
                .toThemeSongs(null).single().label
        )
    }

    @Test
    fun `several versions of one theme are one card`() {
        val songs = listOf(
            theme("OP", slug = "OP1", videos = listOf("a.webm", "b.webm")),
            theme("OP", slug = "OP1", videos = listOf("c.webm"))
        ).toThemeSongs(null)

        assertEquals(1, songs.size)
        // The first playable video wins; the card has room for one.
        assertEquals("a.webm", songs.single().videoUrl)
    }

    @Test
    fun `a theme without a video is still listed`() {
        val song = theme("OP", slug = "OP1", title = "Guren no Yumiya", videos = listOf(null))
            .let { listOf(it).toThemeSongs(null).single() }

        assertNull(song.videoUrl)
        assertEquals("Guren no Yumiya", song.title)
    }

    @Test
    fun `anything that is not an opening or ending is dropped`() {
        assertEquals(
            emptyList<Any>(),
            listOf(theme("IN", slug = "IN1"), theme(null, slug = "OP9"))
                .toThemeSongs(null)
        )
    }

    @Test
    fun `the card art is the title's own, not the service's cover`() {
        val songs = listOf(theme("OP", slug = "OP1")).toThemeSongs("https://anilist/banner.jpg")

        assertEquals("https://anilist/banner.jpg", songs.single().artworkUrl)
    }

    @Test
    fun `the header counts openings and endings separately`() {
        val songs = listOf(
            theme("OP", slug = "OP1"),
            theme("OP", slug = "OP2"),
            theme("ED", slug = "ED1"),
            theme("ED", slug = "ED2")
        ).toThemeSongs(null)

        assertEquals("2 openings · 2 endings", songs.themeSongsSummary())
        assertEquals("1 opening", songs.take(1).themeSongsSummary())
        assertEquals("1 ending", songs.drop(2).take(1).themeSongsSummary())
 }

 @Test
 fun `the tab follows the themes that survived a refresh`() {
 val both = listOf(
 theme("OP", slug = "OP1"),
 theme("ED", slug = "ED1")
 ).toThemeSongs(null)
 val openingsOnly = listOf(theme("OP", slug = "OP1")).toThemeSongs(null)
 val endingsOnly = listOf(theme("ED", slug = "ED1")).toThemeSongs(null)

 assertFalse(both.themeSongsShowEndings(selectedEndings = false))
 assertTrue(both.themeSongsShowEndings(selectedEndings = true))
 // A refresh can empty the side the reader had up. The flag is a
 // preference, not a promise, so the rail resolves back to the side that
 // still has cards instead of drawing an empty row under an Endings chip.
 assertFalse(openingsOnly.themeSongsShowEndings(selectedEndings = true))
 assertTrue(endingsOnly.themeSongsShowEndings(selectedEndings = false))
 }

 @Test
 fun `the GraphQL endpoint is the documented one`() {
 assertEquals("https://graphql.animethemes.moe/", ANIME_THEMES_GRAPHQL_URL)
 }

 /**
  * The GraphQL shape is the one the request now reads. Its performer, audio and
  * episode fields are what the card and the player draw, and the JSON:API model
  * never had any of them - so the mapping is pinned here rather than by a
  * network test.
  */
 @Test
 fun `the GraphQL mapper keeps the artist, audio and episode range`() {
 val anime = AnimeThemesGraphQlAnimeDto(
 id = 16498,
 resources = AnimeThemesResourceConnectionDto(
 nodes = listOf(AnimeThemesResourceDto(site = "ANILIST", externalId = 16498))
 ),
 animethemes = listOf(
 AnimeThemeGraphQlDto(
 id = 1,
 type = "ED",
 sequence = 1,
 slug = "ED1",
 song = AnimeThemeSongGraphQlDto(
 title = AnimeThemeTitleDto(romaji = "Utsukushiki Zankoku na Sekai"),
 performances = listOf(
 AnimeThemePerformanceDto(
 artist = AnimeThemeArtistDto(
 name = AnimeThemeArtistNameDto(main = "Youko Hikasa")
 )
 )
 )
 ),
 animethemeentries = listOf(
 AnimeThemeEntryGraphQlDto(
 episodes = "1-13",
 spoiler = true,
 videos = AnimeThemeVideoConnectionDto(
 nodes = listOf(
 AnimeThemeVideoGraphQlDto(
 link = "https://v.animethemes.moe/x.webm",
 audio = AnimeThemeAudioDto(link = "https://a.animethemes.moe/x.ogg")
 )
 )
 )
 )
 )
 )
 )
 )

 val song = anime.animethemes.orEmpty().map { it.toDto() }.toThemeSongs("cover").single()

 assertEquals("Youko Hikasa", song.artist)
 assertEquals("https://a.animethemes.moe/x.ogg", song.audioUrl)
 assertEquals("1-13", song.episodes)
 assertTrue(song.spoiler)
 }

 /**
  * The service can answer with a title of a different namespace under the same
  * id. The resource mapping is the only field that disproves it, so an answer
  * without a matching ANILIST resource must never become a card.
  */
 @Test
 fun `the mapper refuses a candidate whose AniList resource does not match`() {
 val wrongSite = AnimeThemesGraphQlAnimeDto(
 id = 7,
 resources = AnimeThemesResourceConnectionDto(
 nodes = listOf(AnimeThemesResourceDto(site = "MAL", externalId = 7))
 )
 )
 val wrongId = AnimeThemesGraphQlAnimeDto(
 id = 7,
 resources = AnimeThemesResourceConnectionDto(
 nodes = listOf(AnimeThemesResourceDto(site = "ANILIST", externalId = 8))
 )
 )
 val right = AnimeThemesGraphQlAnimeDto(
 id = 7,
 resources = AnimeThemesResourceConnectionDto(
 nodes = listOf(
 AnimeThemesResourceDto(site = "MAL", externalId = 7),
 AnimeThemesResourceDto(site = "ANILIST", externalId = 7)
 )
 )
 )

 assertFalse(wrongSite.hasAniListResource(7))
 assertFalse(wrongId.hasAniListResource(7))
 assertTrue(right.hasAniListResource(7))
 }
    }
