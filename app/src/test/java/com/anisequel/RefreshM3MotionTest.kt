package com.anisequel

import com.anisequel.domain.ui.RefreshAnimationStyle
import com.anisequel.ui.components.refresh.FigureTempo
import com.anisequel.ui.components.refresh.REFRESH_GLOBAL_ROTATION_MILLIS
import com.anisequel.ui.components.refresh.REFRESH_MORPH_INTERVAL_MILLIS
import com.anisequel.ui.components.refresh.REFRESH_STEP_COUNT
import com.anisequel.ui.components.refresh.REFRESH_STEP_DEGREES
import com.anisequel.ui.components.refresh.figureTurns
import com.anisequel.ui.components.refresh.refreshFigureMotion
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pull-to-refresh spin is Material 3's loading-indicator motion, not a
 * private loop.
 *
 * These are the numbers from material3 1.5's own `LoadingIndicator`: a spring
 * morph every 650ms with `dampingRatio = 0.6`, `stiffness = 200`,
 * `visibilityThreshold = 0.1f`; a 90° quarter turn wound on whenever that
 * spring completes; and a continuous 4,666ms global rotation underneath.
 * Pinning them keeps a later "tidy up" from drifting back to an arbitrary
 * 1,250ms linear spin.
 */
class RefreshM3MotionTest {

    private val root = findProjectRoot()
    private val main = File(root, "app/src/main/java/com/anisequel")

    @Test
    fun `the timing matches Material 3's loading indicator`() {
        assertEquals(650L, REFRESH_MORPH_INTERVAL_MILLIS)
        assertEquals(4666L, REFRESH_GLOBAL_ROTATION_MILLIS)
        assertEquals(90f, REFRESH_STEP_DEGREES, 0f)
        assertEquals(4, REFRESH_STEP_COUNT)
    }

    /**
     * The spring's progress resets at the same instant the target angle
     * advances a quarter turn, so the total angle must not move across the
     * boundary. That is the one thing a stepping clock can get wrong: it
     * snapped a quarter turn every 650ms in the old code unless the two
     * halves were added as Material adds them.
     */
    @Test
    fun `the quarter turn step is continuous across a step boundary`() {
        val lastFrameOfFirstStep = refreshFigureMotion(
            pull = 1f,
            refreshing = true,
            pulseDegrees = 180f,
            step = 0,
            stepProgress = 1f,
            stepDegrees = 0f,
            globalDegrees = 30f
        )
        val firstFrameOfSecondStep = refreshFigureMotion(
            pull = 1f,
            refreshing = true,
            pulseDegrees = 180f,
            step = 1,
            stepProgress = 0f,
            stepDegrees = 90f,
            globalDegrees = 30f
        )
        assertEquals(
            figureTurns(lastFrameOfFirstStep, FigureTempo.MORPH),
            figureTurns(firstFrameOfSecondStep, FigureTempo.MORPH),
            0.0001f
        )
    }

    @Test
    fun `the global rotation completes one whole turn over the material duration`() {
        val start = refreshFigureMotion(
            pull = 1f,
            refreshing = true,
            pulseDegrees = 0f,
            step = 0,
            stepProgress = 0f,
            stepDegrees = 0f,
            globalDegrees = 0f
        )
        val wrapped = refreshFigureMotion(
            pull = 1f,
            refreshing = true,
            pulseDegrees = 0f,
            step = 0,
            stepProgress = 0f,
            stepDegrees = 0f,
            globalDegrees = 360f
        )
        assertEquals(
            1f,
            figureTurns(wrapped, FigureTempo.MORPH) - figureTurns(start, FigureTempo.MORPH),
            0.0001f
        )
    }

    @Test
    fun `every offered silhouette has a tempo and the custom gif has none`() {
        RefreshAnimationStyle.entries.forEach { style ->
            if (style == RefreshAnimationStyle.CUSTOM_GIF) {
                assertNull(FigureTempo.forStyle(style))
            } else {
                assertTrue("${style.name} must have a motion", FigureTempo.forStyle(style) != null)
            }
        }
    }

    /**
     * The renderer is the M3 clock, not just constants that happen to agree
     * with it: the spring has to be the library's damping, stiffness and
     * visibility threshold, and the quarter-turn step reset has to live
     * beside it.
     */
    @Test
    fun `the renderer runs Material's spring and step loop`() {
        val renderer = File(main, "ui/components/refresh/RefreshAnimationRenderer.kt").readText()
        val motion = File(main, "ui/components/expressive/ExpressiveMotion.kt").readText()
        // The literals live in the named ExpressiveMotion.RefreshMorphSpatial
        // token now; the renderer must reference that token rather than
        // spelling the spring out again.
        assertTrue(renderer.contains("ExpressiveMotion.RefreshMorphSpatial"))
        assertTrue(motion.contains("dampingRatio = 0.6f"))
        assertTrue(motion.contains("stiffness = 200f"))
        assertTrue(motion.contains("visibilityThreshold = 0.1f"))
        assertTrue(renderer.contains("REFRESH_MORPH_INTERVAL_MILLIS"))
        assertTrue(renderer.contains("REFRESH_GLOBAL_ROTATION_MILLIS"))
    }

    /**
     * The Settings stage takes a real drag, and the GIF panel shows the file
     * as soon as it is chosen instead of waiting for a replay.
     */
    @Test
    fun `the settings preview accepts a drag and previews the selected gif`() {
        val preview = File(main, "ui/screens/settings/RefreshAnimationPreview.kt").readText()
        val section = File(main, "ui/screens/settings/RefreshAnimationSection.kt").readText()
        val tile = File(main, "ui/components/refresh/RefreshGifPreview.kt").readText()
        assertTrue(preview.contains(".draggable("))
        assertTrue(preview.contains("rememberDraggableState"))
        assertTrue(section.contains("RefreshGifPreviewTile("))
        assertTrue(tile.contains("CustomRefreshGifStore.resolveFile"))
        assertTrue(tile.contains("AsyncImage("))
    }

    /**
     * The pixel figures and the drawn faces are gone. The old renderer carried
     * `eyeRadius` eyes and a smile on Sunny, and a separate pixel-grid file
     * for the cat, dog and ball; the requested look is Material's own shapes
     * without faces, so neither may come back.
     */
    @Test
    fun `the renderer draws Material shapes with no faces or pixel grids`() {
        val renderer = File(main, "ui/components/refresh/RefreshAnimationRenderer.kt").readText()
        assertFalse(
            "the pixel figure grids were removed with the cat, dog and ball",
            File(main, "ui/components/refresh/RefreshPixelFigures.kt").exists()
        )
        assertFalse("no drawn eyes on a shape", renderer.contains("eyeRadius"))
        assertFalse("no drawn smile on a shape", renderer.contains("sweepAngle = 130f"))
        assertTrue(
            "the silhouettes come from MaterialShapes",
            renderer.contains("MaterialShapes.Sunny") &&
                renderer.contains("MaterialShapes.ClamShell") &&
                renderer.contains("MaterialShapes.Ghostish")
        )
    }

    private fun findProjectRoot(): File {
        var candidate = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (!File(candidate, "gradle.properties").isFile) {
            candidate = candidate.parentFile ?: error("could not locate project root")
        }
        return candidate
    }
}
