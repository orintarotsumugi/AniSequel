package com.anisequel.ui.components.detail.info.trailer

import java.net.URLEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The wrapper document and the navigation policy around it.
 *
 * The page is the only surface in the app that loads remote script and video, so its
 * arguments, its origin and where a tap is allowed to go are requirements, not
 * preferences. It is loaded with `loadDataWithBaseURL` under [NOVA_TRAILER_ORIGIN]
 * because YouTube refuses the embed without a referrer (error 153). The origin is not
 * a YouTube host: saying it is YouTube makes the player treat the embed as YouTube
 * embedding itself, which came back as error 152 for every trailer.
 */
class TrailerEmbedPageTest {

    private val id = "dQw4w9WgXcQ"

    @Test
    fun `the wrapper is one iframe with the app's transport driving it`() {
        val html = novaTrailerEmbedHtml(id)

        assertTrue(html.contains("https://www.youtube-nocookie.com/embed/$id"))
        assertTrue(html.contains("playsinline=1"))
        assertTrue(html.contains("fs=0"))
        assertTrue(html.contains("controls=0"))
        assertTrue(html.contains("enablejsapi=1"))
        assertTrue(html.contains("autoplay=0"))
        // The app's transport is the only transport. An autoplaying page would start
        // sound before the reader asked for it, and YouTube's own controls would put a
        // second pause button under the reader's thumb.
        assertFalse(html.contains("autoplay=1"))
        assertFalse(html.contains("/watch?v="))
        assertEquals(1, html.split("<iframe").size - 1)
        assertTrue(html.contains("https://www.youtube.com/iframe_api"))
    }

    @Test
    fun `the origin is an https host that is not YouTube`() {
        assertTrue(NOVA_TRAILER_ORIGIN.startsWith("https://"))
        assertFalse(NOVA_TRAILER_ORIGIN.contains("youtube"))
        assertEquals("$NOVA_TRAILER_ORIGIN/", NOVA_TRAILER_BASE_URL)

        val html = novaTrailerEmbedHtml(id)
        val encoded = URLEncoder.encode(NOVA_TRAILER_ORIGIN, Charsets.UTF_8.name())
        assertTrue(html.contains("origin=$encoded"))
        assertTrue(html.contains("widget_referrer=$encoded"))
    }

    @Test
    fun `anything that is not an eleven-character id produces no frame`() {
        val invalid = listOf("", "short", "$id" + "a", "x\" onload=\"alert(1)", "vidéo123456")

        for (candidate in invalid) {
            val html = novaTrailerEmbedHtml(candidate)
            assertFalse(candidate, html.contains("<iframe"))
            assertFalse(candidate, html.contains("youtube-nocookie.com/embed/"))
            assertFalse(candidate, html.contains("onload"))
        }
    }

    @Test
    fun `the only hosts the player may navigate to are YouTube's`() {
        assertTrue(isNovaTrailerHost("https://www.youtube.com/embed/x"))
        assertTrue(isNovaTrailerHost("https://www.youtube-nocookie.com/embed/x?autoplay=0"))
        assertTrue(isNovaTrailerHost("https://i.ytimg.com/vi/x/hqdefault.jpg"))
        assertTrue(isNovaTrailerHost("https://r4---sn-abc.googlevideo.com/videoplayback"))
        assertTrue(isNovaTrailerHost("https://www.youtube.com:443/embed/x"))
        assertTrue(isNovaTrailerHost("https://user@www.youtube.com/embed/x"))

        assertFalse(isNovaTrailerHost("https://example.com/youtube.com"))
        assertFalse(isNovaTrailerHost("https://youtube.com.example.net/embed/x"))
        assertFalse(isNovaTrailerHost("https://notyoutube.com/embed/x"))
        assertFalse(isNovaTrailerHost("http://www.youtube.com/embed/x"))
        assertFalse(isNovaTrailerHost(""))
    }

    @Test
    fun `only the player's subframe stays inside the WebView`() {
        // The player's own error card, consent interstitial and IFrame API pages are
        // subframes on YouTube, so they stay where the viewer can react to them.
        assertTrue(staysInNovaTrailer("https://www.youtube-nocookie.com/embed/$id", false))
        assertTrue(staysInNovaTrailer("https://www.youtube.com/embed/$id", false))
        assertTrue(staysInNovaTrailer("https://i.ytimg.com/vi/$id/hqdefault.jpg", false))

        // A link the reader chose is not the player: it opens outside the app.
        assertFalse(staysInNovaTrailer("https://www.youtube.com/watch?v=$id", true))
        assertFalse(staysInNovaTrailer("https://example.com/", false))
        // The button is a target=_blank link and this WebView has no popup window, so
        // the watch page arrives as a subframe; following it would replace the video
        // one layer down.
        assertFalse(staysInNovaTrailer("https://www.youtube.com/watch?v=$id", false))
        assertFalse(staysInNovaTrailer("https://m.youtube.com/watch?v=$id&t=4", false))
        assertFalse(staysInNovaTrailer("about:blank", false))
        assertFalse(staysInNovaTrailer("data:text/html,<p></p>", false))
    }

    @Test
    fun `the watch page is recognised separately from the embed`() {
        assertTrue(isNovaTrailerWatchPage("https://www.youtube.com/watch?v=$id"))
        assertTrue(isNovaTrailerWatchPage("https://youtube.com/watch?list=PL1&v=$id"))
        assertFalse(isNovaTrailerWatchPage("https://www.youtube-nocookie.com/embed/$id"))
        assertFalse(isNovaTrailerWatchPage("https://www.youtube.com/embed/$id"))
        assertFalse(isNovaTrailerWatchPage("https://www.youtube.com/shorts/$id"))
        assertFalse(isNovaTrailerWatchPage("https://example.com/watch?v=$id"))
    }

    @Test
    fun `only a web page is a link worth handing to another app`() {
        assertTrue(isNovaTrailerWebUrl("https://www.youtube.com/watch?v=$id"))
        assertTrue(isNovaTrailerWebUrl("HTTP://example.com/"))
        // The player's own ad and measurement scaffolding is not a link, and it used
        // to be copied to the reader's clipboard as one.
        assertFalse(isNovaTrailerWebUrl("about:blank"))
        assertFalse(isNovaTrailerWebUrl("data:text/html,<p></p>"))
        assertFalse(isNovaTrailerWebUrl("blob:https://www.youtube-nocookie.com/1"))
        assertFalse(isNovaTrailerWebUrl("javascript:alert(1)"))
        assertFalse(isNovaTrailerWebUrl(""))
    }

    @Test
    fun `commands are guarded and carry the id nowhere`() {
        assertEquals(
            "if(window.anisequelTrailer){window.anisequelTrailer.play()}",
            novaTrailerCall("play()")
        )
        assertEquals(
            "if(window.anisequelTrailer){window.anisequelTrailer.pause()}",
            NOVA_TRAILER_PAUSE_JS
        )
        // The page owns the player, so a command that arrives before it exists is a
        // no-op in the document rather than an exception the app has to catch.
        assertTrue(novaTrailerCall("toggle()").startsWith("if(window.anisequelTrailer)"))
    }
}
