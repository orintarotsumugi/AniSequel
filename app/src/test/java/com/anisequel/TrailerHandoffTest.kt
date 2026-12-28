package com.anisequel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The trailer plays in the app through the Dantotsu-derived WebView document.
 *
 * The card and the Extras row both open NovaTrailerPlayer for a real YouTube
 * id; a trailer from another service still becomes a Google search. The player
 * keeps the video plane visible and unlayered, loads after layout, uses an
 * app-owned HTTPS origin, and keeps the external escape hatch.
 */
class TrailerHandoffTest {

    private val root: File = generateSequence(File(".").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    private fun source(path: String): String = File(root, path).readText()
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""(?m)^\s*//[^\n]*"""), "")

    @Test
    fun `the trailer entry points open the in-app player`() {
        val card = source(
            "app/src/main/java/com/anisequel/ui/components/detail/info/NovaTrailerCard.kt"
        )
        val extras = source(
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoExtrasCard.kt"
        )

        assertTrue(
            "the trailer card must open the in-app player",
            card.contains("NovaTrailerPlayer(")
        )
        assertTrue(
            "the Extras row must open the in-app player",
            extras.contains("NovaTrailerPlayer(")
        )
        assertTrue(
            "the trailer id must still be validated before it becomes a URL",
            card.contains("TrailerResolver.videoId(")
        )
        assertTrue(
            "the Extras row must validate the id too",
            extras.contains("TrailerResolver.videoId(")
        )
        assertTrue(
            "the card must keep the Google fallback for non-YouTube trailers",
            card.contains("openTrailerExternally(")
        )
        assertTrue(
            "the Extras row must keep the Google fallback",
            extras.contains("openTrailerExternally(")
        )
    }

    @Test
    fun `the player hosts the reference document without compositing the video view`() {
        val player = source(
            "app/src/main/java/com/anisequel/ui/components/detail/info/NovaTrailerPlayer.kt"
        )
        val html = source(
            "app/src/main/java/com/anisequel/ui/components/detail/info/trailer/NovaTrailerHtml.kt"
        )

        assertTrue("the player uses the reference embed document", player.contains("novaTrailerPlayerHtml("))
        assertTrue("the embed is the youtube-nocookie iframe", html.contains("youtube-nocookie.com/embed/"))
        assertTrue("playback stays inline on phones", html.contains("playsinline=1"))
        assertTrue("the host can pause the iframe", html.contains("enablejsapi=1"))
        assertTrue("the document is loaded under a non-YouTube app origin", player.contains("https://com.aistudio.anisequel.app/"))
        assertTrue("the WebView is visible before it loads", player.contains("visibility = View.VISIBLE"))
        assertTrue("the WebView is never faded", player.contains("alpha = 1f"))
        assertFalse("the WebView must not be hidden", player.contains("View.INVISIBLE"))
        assertFalse("no forced layer on the video plane", player.contains("setLayerType("))
        assertFalse(
            "no clip or graphics layer may wrap the video view",
            player.contains("clip(") || player.contains("graphicsLayer")
        )
        assertTrue("the page waits for layout", player.contains("loadNovaTrailerWhenSized("))
        assertTrue("mixed content is refused", player.contains("MIXED_CONTENT_NEVER_ALLOW"))
        assertTrue("file access is off", player.contains("allowFileAccess = false"))
        assertTrue("content access is off", player.contains("allowContentAccess = false"))
        assertTrue("the dialog is opaque", player.contains("setFormat(PixelFormat.OPAQUE)"))
        assertTrue("the escape hatch stays", player.contains("openTrailerExternally("))
    }
}
