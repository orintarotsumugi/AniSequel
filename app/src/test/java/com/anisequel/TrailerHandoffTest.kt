package com.anisequel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The trailer is a hand-off, not a player.
 *
 * The in-app viewer was deleted in 2.8.9 after it could not guarantee a painted frame:
 * a cross-origin video plane could report ready, play its audio and stay black. That is
 * a requirement, not an implementation detail - a later change that reintroduces a
 * `WebView` "just for the trailer" brings back the JavaScript-on surface and the same
 * class of failure with it. This test pins the shape of the answer: the card and the
 * Extras row both use the shared hand-off, the video is tried in the YouTube app first,
 * a browser second, and a Google search is the last answer.
 *
 * It reads source rather than a screen because a `WebView`'s video plane cannot be
 * asserted from a JVM test; what the app is *given* can be.
 */
class TrailerHandoffTest {

    private val root: File = generateSequence(File(".").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    private fun source(path: String): String = File(root, path).readText()
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    @Test
    fun `the trailer entry points do not embed a web view`() {
        val card = source(
            "app/src/main/java/com/anisequel/ui/components/detail/info/NovaTrailerCard.kt"
        )
        val extras = source(
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoExtrasCard.kt"
        )

        assertTrue(
            "the trailer card must use the shared hand-off",
            card.contains("openTrailerExternally(")
        )
        assertTrue(
            "the Extras row must use the shared hand-off",
            extras.contains("openTrailerExternally(")
        )
        assertTrue(
            "the trailer id must still be validated before it becomes a URL",
            card.contains("TrailerResolver.videoId(")
        )
        assertFalse(
            "the trailer card must not host a WebView: the in-app trailer player is gone",
            card.contains("AndroidView(") || card.contains("WebView")
        )
        assertFalse(
            "the Extras card must not open a trailer viewer",
            extras.contains("NovaTrailerViewer")
        )
    }

    @Test
    fun `YouTube is tried first, a browser second, and Google last`() {
        val card = source(
            "app/src/main/java/com/anisequel/ui/components/detail/info/NovaTrailerCard.kt"
        )
        val youtube = card.indexOf("YOUTUBE_APP_PACKAGE)")
        val browser = card.indexOf("openExternalUrl(context, url)")
        val google = card.indexOf("TrailerResolver.googleSearchUrl(query)")

        assertTrue("the hand-off must name the YouTube package", youtube >= 0)
        assertTrue("a browser must be the second attempt", browser > youtube)
        assertTrue("a Google search must be the last answer", google > browser)
    }

    @Test
    fun `the trailer play action is centred without a start padding`() {
        val card = source(
            "app/src/main/java/com/anisequel/ui/components/detail/info/NovaTrailerCard.kt"
        )

        assertTrue(
            "the trailer card must use the centred PlayAction glyph in its play disc",
            card.contains("AppVectorIcons.PlayAction")
        )
        assertFalse(
            "the old start padding widened the icon box and pushed the play glyph off centre",
            card.contains("padding(start = if (videoId != null)")
        )
    }
}
