package com.anisequel

import com.anisequel.domain.links.AniListLink
import com.anisequel.ui.navigation.routeForAniListLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The AniList URL forms that stay inside the app.
 *
 * A Markdown bio, comment or activity post is full of links to AniList's own
 * pages. Those used to leave for the browser even though every one of them has
 * an in-app destination. The parser is the line between "route this" and "hand
 * it to the browser"; accepting another host or a malformed id here would send a
 * link to the wrong page, and rejecting a real form sends the reader back out
 * of the app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AniListLinkTest {

    @Test
    fun `anime and manga links carry their own media type`() {
        assertEquals(
            AniListLink.Media(154587, "ANIME"),
            AniListLink.parse("https://anilist.co/anime/154587")
        )
        assertEquals(
            AniListLink.Media(30002, "MANGA"),
            AniListLink.parse("https://www.anilist.co/manga/30002/")
        )
        assertEquals(
            AniListLink.Media(21, "ANIME"),
            AniListLink.parse("http://anilist.co/anime/21/Some-Slug?foo=bar#top")
        )
    }

    @Test
    fun `people, studios and users are parsed too`() {
        assertEquals(AniListLink.Staff(1), AniListLink.parse("/staff/1"))
        assertEquals(AniListLink.Character(2), AniListLink.parse("anilist.co/character/2"))
        assertEquals(AniListLink.Studio(3), AniListLink.parse("https://anilist.co/studio/3/x"))
        assertEquals(AniListLink.User("alice_1"), AniListLink.parse("/user/alice_1"))
    }

    @Test
    fun `non-AniList hosts, unknown paths and bad ids are declined`() {
        assertNull(AniListLink.parse("https://example.com/anime/1"))
        assertNull(AniListLink.parse("https://notanilist.co/anime/1"))
        assertNull(AniListLink.parse("https://anilist.co/anime/0"))
        assertNull(AniListLink.parse("https://anilist.co/anime/abc"))
        assertNull(AniListLink.parse("https://anilist.co/unknown/1"))
        assertNull(AniListLink.parse("https://anilist.co/user/"))
        assertNull(AniListLink.parse("https://anilist.co/user/a/b"))
        assertNull(AniListLink.parse("https://anilist.co/user/bad name"))
        assertNull(AniListLink.parse("ftp://anilist.co/anime/1"))
        assertNull(AniListLink.parse("   "))
    }

    @Test
    fun `each parsed link maps to its in-app destination`() {
        assertEquals(
            "notifications/media/154587?type=ANIME",
            routeForAniListLink(AniListLink.Media(154587, "ANIME"))
        )
        assertEquals(
            "notifications/media/30002?type=MANGA",
            routeForAniListLink(AniListLink.Media(30002, "MANGA"))
        )
        assertEquals(
            "person/character/2?name=",
            routeForAniListLink(AniListLink.Character(2))
        )
        assertEquals(
            "person/staff/1?name=",
            routeForAniListLink(AniListLink.Staff(1))
        )
        assertEquals(
            "studio/3?name=",
            routeForAniListLink(AniListLink.Studio(3))
        )
        assertEquals(
            "profile_user/alice_1",
            routeForAniListLink(AniListLink.User("alice_1"))
        )
    }
}
