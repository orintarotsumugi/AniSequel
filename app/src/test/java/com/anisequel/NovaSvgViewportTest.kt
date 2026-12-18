package com.anisequel

import com.anisequel.ui.components.novamarkdown.novaSvgViewportOverlaps
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Whether a bio card is actually in the window, and the two places that decision
 * gates work.
 *
 * A long bio composes its markdown blocks together. Static SVG cards used to
 * mount a Chromium view as soon as their asset arrived, and extensionless image
 * probes started a network request on composition, so every card below the fold
 * paid for a renderer or a download nobody had scrolled to. The viewport test is
 * pure geometry; the source checks pin that both paths actually consult it.
 */
class NovaSvgViewportTest {

    @Test
    fun `a card overlapping the viewport counts as on screen`() {
        assertTrue(
            novaSvgViewportOverlaps(
                left = 0f, top = 0f, right = 100f, bottom = 100f,
                viewportWidth = 1080f, viewportHeight = 1920f
            )
        )
        assertTrue(
            "a card half above the fold is still visible",
            novaSvgViewportOverlaps(
                left = 0f, top = -50f, right = 100f, bottom = 50f,
                viewportWidth = 1080f, viewportHeight = 1920f
            )
        )
    }

    @Test
    fun `cards fully outside the viewport are not on screen`() {
        assertFalse(
            "above the viewport",
            novaSvgViewportOverlaps(0f, -200f, 100f, -1f, 1080f, 1920f)
        )
        assertFalse(
            "below the viewport",
            novaSvgViewportOverlaps(0f, 1921f, 100f, 2100f, 1080f, 1920f)
        )
        assertFalse(
            "left of the viewport",
            novaSvgViewportOverlaps(-200f, 0f, -1f, 100f, 1080f, 1920f)
        )
        assertFalse(
            "right of the viewport",
            novaSvgViewportOverlaps(1081f, 0f, 1200f, 100f, 1080f, 1920f)
        )
    }

    @Test
    fun `an unmeasured slot or viewport is not on screen`() {
        assertFalse(
            "zero-sized slot before measurement",
            novaSvgViewportOverlaps(10f, 10f, 10f, 10f, 1080f, 1920f)
        )
        assertFalse(
            "view not laid out yet",
            novaSvgViewportOverlaps(0f, 0f, 100f, 100f, 0f, 0f)
        )
    }

    @Test
    fun `a static card waits for the viewport before creating a renderer`() {
        val still = source("ui/components/novamarkdown/NovaDynamicSvg.kt")
            .substringAfter("private fun NovaSvgStillArtwork")
            .substringBefore("private fun NovaSvgLiveArtwork")

        assertTrue(
            "the static capture path must observe its global position",
            still.contains("onGloballyPositioned")
        )
        assertTrue(
            "the static capture path must use the shared viewport test",
            still.contains("isNovaSvgOnScreen")
        )
        assertTrue(
            "an off-screen static card must not mount a WebView",
            still.contains("!onScreen")
        )
        assertTrue(
            "the static card must be gated before the WebView branch",
            still.indexOf("!onScreen") < still.indexOf("NovaSvgWebView(")
        )
    }

    @Test
    fun `an extensionless probe waits for the viewport before fetching`() {
        val media = source("ui/components/novamarkdown/NovaMarkdownMedia.kt")
        val probe = media.substringAfter("var probeResult")
            .substringBefore("BoxWithConstraints")

        assertTrue(
            "the probe must wait for the slot to be visible",
            probe.contains("snapshotFlow { probeVisible }.first { it }")
        )
        assertTrue(
            "the image container must observe its global position",
            media.contains("isNovaSvgOnScreen")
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
