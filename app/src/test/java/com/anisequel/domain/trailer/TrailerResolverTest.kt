package com.anisequel.domain.trailer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The one conversion from an AniList trailer field to a YouTube id.
 *
 * Every case here is a shape a real feed has produced or a lookalike that would have
 * been accepted by a looser check. The resolver is the only place this mapping exists;
 * a second regex in the card, the viewer or the wrapper page is how they drift apart.
 */
class TrailerResolverTest {

    private val id = "dQw4w9WgXcQ"

    @Test
    fun `a bare id is accepted only for YouTube`() {
        assertEquals(id, TrailerResolver.videoId(id, "youtube"))
        assertEquals(id, TrailerResolver.videoId(" $id ", null))
        assertEquals(id, TrailerResolver.videoId(id, ""))
        assertNull(TrailerResolver.videoId(id, "vimeo"))
        assertNull(TrailerResolver.videoId(id, "soundcloud"))
    }

    @Test
    fun `every documented YouTube link shape resolves to the id`() {
        val links = listOf(
            "https://www.youtube.com/watch?v=$id",
            "https://youtube.com/watch?v=$id&t=42",
            "https://m.youtube.com/watch?list=PL1&v=$id",
            "https://music.youtube.com/watch?v=$id",
            "https://youtu.be/$id?t=30",
            "https://www.youtu.be/$id",
            "https://www.youtube.com/embed/$id?start=3",
            "https://www.youtube-nocookie.com/embed/$id",
            "https://www.youtube.com/shorts/$id",
            "https://www.youtube.com/live/$id",
            "https://www.youtube.com/v/$id",
            "https://www.youtube.com/e/$id",
            "https://www.youtube.com:443/watch?v=$id"
        )

        for (link in links) {
            assertEquals(link, id, TrailerResolver.videoId(link, "youtube"))
        }
    }

    @Test
    fun `a form-encoded query value is decoded before it is validated`() {
        assertEquals(id, TrailerResolver.videoId("https://www.youtube.com/watch?v=%64Qw4w9WgXcQ", "youtube"))
    }

    @Test
    fun `an explicit YouTube URL survives a site that is not YouTube`() {
        // The id belongs to another service but the URL itself is evidence. This is
        // the case the old site check got half right: it trusted the URL and then
        // handed a 20-character path segment to YouTube.
        assertEquals(id, TrailerResolver.videoId("https://youtu.be/$id", "vimeo"))
    }

    @Test
    fun `lookalikes, user-info and insecure links are rejected`() {
        val links = listOf(
            "https://youtube.com.example.net/watch?v=$id",
            "https://notyoutube.com/watch?v=$id",
            "https://example.com/youtube.com/watch?v=$id",
            "https://user@www.youtube.com/watch?v=$id",
            "http://www.youtube.com/watch?v=$id",
            "https://www.youtube.com/playlist?list=PL1",
            "https://www.youtube.com/watch?v=$id&v=aaaaaaaaaaa",
            "",
            "   "
        )

        for (link in links) {
            assertNull(link, TrailerResolver.videoId(link, "youtube"))
        }
    }

    @Test
    fun `the id alphabet is ASCII and exactly eleven characters`() {
        assertTrue(TrailerResolver.isVideoId(id))
        assertTrue(TrailerResolver.isVideoId("abcDEF012-_"))
        assertFalse(TrailerResolver.isVideoId("short"))
        assertFalse(TrailerResolver.isVideoId(id + "a"))
        assertFalse(TrailerResolver.isVideoId("$id/"))
        assertFalse(TrailerResolver.isVideoId("vidéo123456"))
        assertFalse(TrailerResolver.isVideoId("<script>"))
        assertFalse(TrailerResolver.isVideoId(""))
    }

    @Test
    fun `canonical links are built only from a real id`() {
        assertEquals("https://www.youtube.com/watch?v=$id", TrailerResolver.watchUrl(id))
        assertEquals("https://www.youtube.com/", TrailerResolver.watchUrl("not-an-id"))
        assertEquals("https://img.youtube.com/vi/$id/hqdefault.jpg", TrailerResolver.thumbnailUrl(id))
        assertEquals("", TrailerResolver.thumbnailUrl("not-an-id"))
    }

    @Test
    fun `the Google fallback is a search, encoded so the query cannot break the URL`() {
        assertEquals(
            "https://www.google.com/search?q=Frieren+official+trailer",
            TrailerResolver.googleSearchUrl("Frieren official trailer")
        )
        assertEquals(
            "https://www.google.com/search?q=a%26b%3Dc",
            TrailerResolver.googleSearchUrl("a&b=c")
        )
        // The fallback must not be a YouTube address: a search is the answer when
        // there is no video, and the two links are never interchangeable.
        assertFalse(TrailerResolver.googleSearchUrl(id).contains("youtube"))
    }
}
