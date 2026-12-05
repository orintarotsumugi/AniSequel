package com.anisequel.ui.components.detail.info.trailer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The player document and the navigation policy around it.
 *
 * The document is Dantotsu's `TrailerBannerHelper` page, so these pin what the port
 * kept: the IFrame API builds the player, the five arguments that make it a screen
 * rather than a second control surface, the loop, the ten-second fallback and the
 * bridge it reports through. They also pin the one thing the port changed - the
 * origin it is loaded under. It is loaded with `loadDataWithBaseURL` under
 * [NOVA_TRAILER_ORIGIN] because YouTube refuses the embed without a referrer (error
 * 153). The origin is not a YouTube host: saying it is YouTube makes the player treat
 * the embed as YouTube embedding itself, which came back as error 152 for every
 * trailer, and Dantotsu's own `youtube-nocookie.com` base URL is that same mistake.
 */
class TrailerEmbedPageTest {

    private val id = "dQw4w9WgXcQ"

    @Test
    fun `the ported document builds one player and gives it no controls of its own`() {
        val html = novaTrailerEmbedHtml(id)

        assertTrue(html.contains("https://www.youtube.com/iframe_api"))
        assertTrue(html.contains("new YT.Player('player'"))
        assertTrue(html.contains("host: 'https://www.youtube-nocookie.com'"))
        assertTrue(html.contains("videoId: '$id'"))
        // The app's transport is the only transport: YouTube's controls would put a
        // second pause button a thumb's width from the first, and `playsinline` keeps
        // the video in the hole instead of handing it to the system player.
        assertTrue(html.contains("controls: 0"))
        assertTrue(html.contains("playsinline: 1"))
        assertFalse(html.contains("controls: 1"))
        assertFalse(html.contains("/watch?v="))
        // One player element, and the API fills it.
        assertEquals(1, html.split("id=\"player\"").size - 1)
    }

    @Test
    fun `the ported document loops, autoplays muted and reports through the bridge`() {
        val html = novaTrailerEmbedHtml(id)

        // `loop` only loops a single video when it is given a playlist, so the id is
        // passed twice; the state-0 replay in the bridge is the other half.
        assertTrue(html.contains("loop: 1"))
        assertTrue(html.contains("playlist: '$id'"))
        assertTrue(html.contains("autoplay: 1"))
        assertTrue(html.contains("mute: 1"))
        assertTrue(html.contains("e.target.playVideo()"))

        assertTrue(html.contains("TrailerBridge.onReady"))
        assertTrue(html.contains("TrailerBridge.onStateChanged(e.data)"))
        // A missing error code is folded to 0 in the page: the bridge takes an Int,
        // and `undefined` is not one.
        assertTrue(html.contains("TrailerBridge.onError((e && e.data) || 0)"))
        // Dantotsu's ten-second fallback: an API that never arrives is a reported
        // failure, not a spinner that runs until the app's own deadline.
        assertTrue(html.contains("}, 10000);"))
    }

    @Test
    fun `the player fills its frame with a measured box, not a transform`() {
        val html = novaTrailerEmbedHtml(id)

        // The fill-crop used to be `translate(-50%,-50%) scale(1.12)` on the
        // iframe. On this cross-origin frame a transform is a compositing layer,
        // and the video plane is what goes missing from it: the page reported
        // ready, the audio ran, and the picture stayed black.
        assertFalse(html.contains("transform"))
        assertFalse(html.contains("scale("))
        // It is plain width/height arithmetic over the viewport instead, re-run
        // when the box changes and when the API replaces the #player div.
        assertTrue(html.contains("function layoutTrailerPlayer()"))
        assertTrue(html.contains("window.innerWidth"))
        assertTrue(html.contains("window.innerHeight"))
        assertTrue(html.contains("addEventListener('resize', layoutTrailerPlayer)"))
        assertEquals(
            "the initial layout plus the one after the API swaps in its iframe",
            2,
            html.split("layoutTrailerPlayer();").size - 1
        )
    }

    @Test
    fun `the commands the transport sends exist in the document`() {
        val html = novaTrailerEmbedHtml(id)

        assertTrue(html.contains("window.__trailerCmd = function"))
        assertTrue(html.contains("window.__trailerSnapshot = function"))
        // The four commands AniSequel's bar needs and Dantotsu's banner did not: a
        // toggle, a mute toggle, a seek and a reading.
        assertTrue(html.contains("'toggle'"))
        assertTrue(html.contains("'toggleMute'"))
        assertTrue(html.contains("'seekTo'"))
        assertTrue(html.contains("player.getCurrentTime()"))
        // The app's state machine counts BUFFERING as playing and draws the pause
        // glyph for it, so the page has to pause a buffering player too. Pausing
        // only on PLAYING made the button a no-op during a stall, which is exactly
        // when a reader reaches for it.
        assertTrue(html.contains("state === 1 || state === 3"))
    }

    @Test
    fun `the page is loaded under an https origin that is not YouTube`() {
        assertTrue(NOVA_TRAILER_ORIGIN.startsWith("https://"))
        assertFalse(NOVA_TRAILER_ORIGIN.contains("youtube"))
        assertEquals("$NOVA_TRAILER_ORIGIN/", NOVA_TRAILER_BASE_URL)
        // Dantotsu loads this same document under `https://www.youtube-nocookie.com`;
        // that is the error-152 origin, so the base URL is the one thing the port
        // takes from this app instead.
        assertFalse(NOVA_TRAILER_BASE_URL.contains("youtube"))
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
            "if(window.__trailerCmd){window.__trailerCmd('playVideo')}",
            novaTrailerCommand("'playVideo'")
        )
        assertEquals(
            "if(window.__trailerCmd){window.__trailerCmd('pauseVideo')}",
            NOVA_TRAILER_PAUSE_JS
        )
        // The page owns the player, so a command that arrives before it exists is a
        // no-op in the document rather than an exception the app has to catch.
        assertTrue(novaTrailerCommand("'toggle'").startsWith("if(window.__trailerCmd)"))
    }
}
