package com.anisequel

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Whether a bio card knows when it is actually in the window.
 *
 * A long bio is composed as one `LazyColumn` item, so scrolling moves that item's
 * parent rather than relaying out each child. `onGloballyPositioned` explicitly does
 * not promise a callback when a parent moves, which left cards below the fold stuck
 * at `visible = false` after they were scrolled into view - they never fetched their
 * SVG, never mounted a renderer, and never animated. Visibility tracking is the API
 * that observes the window through that scroll.
 *
 * These checks pin the modifier and the any-pixel threshold: the default
 * `minFractionVisible = 1f` would keep a card taller than the viewport - or one just
 * peeking in from the edge - from loading until it was entirely visible.
 */
class NovaSvgViewportTest {

    @Test
    fun `the SVG card, static capture, and live renderer track window visibility`() {
        val svg = source("ui/components/novamarkdown/NovaDynamicSvg.kt")
        val visibilityModifier = "onVisibilityChanged(minFractionVisible = 0f)"

        assertFalse(
            "parent movement during LazyColumn scroll does not trigger onGloballyPositioned",
            svg.contains("onGloballyPositioned")
        )
        assertTrue(
            "the fetch gate must wait for the card to enter the window",
            svg.contains("snapshotFlow { visible }.first { it }")
        )

        val still = svg.substringAfter("private fun NovaSvgStillArtwork")
            .substringBefore("private fun NovaSvgLiveArtwork")
        assertTrue(
            "a static card must observe window visibility, not global position",
            still.contains(visibilityModifier)
        )
        assertTrue(
            "an off-screen static card must not mount a WebView",
            still.contains("!onScreen")
        )
        assertTrue(
            "the static card must be gated before the WebView branch",
            still.indexOf("!onScreen") < still.indexOf("NovaSvgWebView(")
        )

        val live = svg.substringAfter("private fun NovaSvgLiveArtwork")
            .substringBefore("private fun NovaSvgRasterImage")
        assertTrue(
            "a live animated card must observe window visibility",
            live.contains(visibilityModifier)
        )
        assertTrue(
            "the live card must mount its renderer only while on screen",
            live.contains("if (onScreen)")
        )
    }

    @Test
    fun `probe and pending plate wait for window visibility`() {
        val media = source("ui/components/novamarkdown/NovaMarkdownMedia.kt")
        val visibilityModifier = "onVisibilityChanged(minFractionVisible = 0f)"
        val probe = media.substringAfter("var probeResult")
            .substringBefore("BoxWithConstraints")

        assertFalse(
            "LazyColumn scroll must not depend on stale global-position callbacks",
            media.contains("onGloballyPositioned")
        )
        assertTrue(
            "the probe must wait for the slot to be visible",
            probe.contains("snapshotFlow { probeVisible }.first { it }")
        )
        assertTrue(
            "the probe container must observe window visibility",
            media.contains(visibilityModifier)
        )

        val pending = media.substringAfter("private fun NovaImagePending")
            .substringBefore("private const val NOVA_IMAGE_PENDING_ASPECT")
        assertTrue(
            "the pending shimmer must stop when its slot leaves the window",
            pending.contains(visibilityModifier)
        )
        assertTrue(
            "the pending shimmer must still follow visibility state",
            pending.contains("if (visible)")
        )
    }

    private fun source(path: String): String {
        val root = generateSequence(File(System.getProperty("user.dir") ?: ".").absoluteFile) {
            it.parentFile
        }.first { File(it, "gradle.properties").isFile }
        return File(root, "app/src/main/java/com/anisequel/$path")
            .readText()
            .replace(Regex("""/\*[\s\S]*?\*/"""), "")
            .replace(Regex("""//[^\n]*"""), "")
    }
}
