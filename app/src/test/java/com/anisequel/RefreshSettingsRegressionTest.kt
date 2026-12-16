package com.anisequel

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Source-level guards for the pull-to-refresh settings remake and its loading
 * fixes. None of these screens can be composed in the plain JVM test set, so
 * each bug is pinned as the line that would disappear if it regressed.
 */
class RefreshSettingsRegressionTest {
    private val main = File(findRoot(), "app/src/main/java/com/anisequel")

    private fun source(path: String): String = File(main, path).readText()

    private fun code(path: String): String = Regex("/[*][\\s\\S]*?[*]/")
        .replace(source(path)) { "" }
        .lineSequence()
        .map { it.substringBefore("//") }
        .joinToString("\n")

    @Test
    fun `refresh settings and figures use Material 3 shapes`() {
        val section = code("ui/screens/settings/RefreshAnimationSection.kt")
        val preview = code("ui/screens/settings/RefreshAnimationPreview.kt")
        val chip = code("ui/screens/settings/SettingsChoiceChip.kt")
        val renderer = code("ui/components/refresh/RefreshAnimationRenderer.kt")

        assertFalse("refresh settings still use custom ExpressiveShapes", section.contains("ExpressiveShapes"))
        assertFalse("refresh preview still uses custom ExpressiveShapes", preview.contains("ExpressiveShapes"))
        assertFalse("choice chip still uses custom ExpressiveShapes", chip.contains("ExpressiveShapes"))
        assertTrue(section.contains("MaterialShapes.Gem.toShape()"))
        assertTrue(preview.contains("MaterialShapes.Gem.toShape()"))
        assertTrue(section.contains("MaterialTheme.shapes.extraLarge"))
        assertTrue(preview.contains("MaterialTheme.shapes.extraLarge"))
        assertTrue(chip.contains("MaterialTheme.shapes.extraLarge"))
        assertTrue(renderer.contains("RefreshAnimationStyle.CLAMSHELL -> Morph(MaterialShapes.ClamShell"))
        assertTrue(renderer.contains("RefreshAnimationStyle.GHOST -> Morph(MaterialShapes.Ghostish"))
        assertTrue(renderer.contains("RefreshAnimationStyle.BUN -> Morph(MaterialShapes.Bun"))
        assertTrue(renderer.contains("RefreshAnimationStyle.PUFFY -> Morph(MaterialShapes.Puffy"))
        assertTrue(renderer.contains("RefreshAnimationStyle.FAN -> Morph(MaterialShapes.Fan"))
        assertTrue(renderer.contains("RefreshAnimationStyle.ARCH -> Morph(MaterialShapes.Arch"))
        assertFalse("the removed pixel figures are back", renderer.contains("PIXEL_CAT"))
        assertFalse("hand-drawn pixel grid file is back", File(main, "ui/components/refresh/RefreshPixelFigures.kt").exists())
    }

    @Test
    fun `gif panel stays mounted while its snapshot loads and does not show a false status`() {
        val section = code("ui/screens/settings/RefreshAnimationSection.kt")
        assertFalse("panel is conditionally hidden while loading again", section.contains("if (!showGifControls) return"))
        assertTrue(section.contains("var snapshotLoaded by remember"))
        assertTrue(section.contains("snapshotLoaded = true"))
        assertTrue(section.contains("if (!snapshotLoaded)"))
        assertTrue(section.contains("Checking your saved GIFs"))
        assertTrue(
            "re-importing the same selection must bump the renderer retry key",
            section.contains("onGifReload = { gifRetryKey++ }")
        )
        assertTrue(section.contains("onGifReload()"))
    }

    @Test
    fun `style pick is not clobbered by a preference write echo`() {
        val section = code("ui/screens/settings/RefreshAnimationSection.kt")
        assertTrue(section.contains("var pendingStyle by remember"))
        assertTrue(section.contains("LaunchedEffect(stored, pendingStyle)"))
        assertTrue(section.contains("if (pendingStyle == null) selected = stored"))
        assertTrue(section.contains("var styleWriteToken by remember"))
        assertTrue(section.contains("val writeToken = ++styleWriteToken"))
        assertTrue(
            "an older write must not clear the pending guard for a newer tap",
            section.contains("if (styleWriteToken == writeToken)")
        )
        assertFalse("selected is keyed on stored again", section.contains("remember(stored) { mutableStateOf(stored) }"))
        assertFalse(
            "a pick equal to the stale stored value must still be written",
            section.contains("if (style != stored) {")
        )
    }

    @Test
    fun `scale slider draft is not reset by a preference write echo`() {
        val section = code("ui/screens/settings/RefreshAnimationSection.kt")
        assertTrue(section.contains("var pendingScale by remember"))
        assertTrue(section.contains("LaunchedEffect(settings.refreshGifScale, pendingScale)"))
        assertTrue(section.contains("if (!pendingScale) scaleDraft = RefreshGifScale.clamp(settings.refreshGifScale)"))
        assertTrue(section.contains("pendingScale = true"))
        assertTrue(section.contains("val settled = scaleDraft"))
        assertTrue(section.contains("var scaleWriteToken by remember"))
        assertTrue(section.contains("var scaleDraftRevision by remember"))
        assertTrue(section.contains("scaleDraftRevision++"))
        assertTrue(section.contains("val revision = scaleDraftRevision"))
        assertTrue(
            "an older scale write must not release the pending guard while a newer drag is live",
            section.contains(
                "if (scaleWriteToken == writeToken && scaleDraftRevision == revision)"
            )
        )
    }

    @Test
    fun `preview cancellation resets refreshing and the phase rail`() {
        val preview = code("ui/screens/settings/RefreshAnimationPreview.kt")
        assertTrue("preview effect has no finally cleanup", preview.contains("} finally {"))
        val tail = preview.substringAfter("} finally {").substringBefore("}\n    }\n", "")
        assertTrue("cancelled preview leaves refreshing true", tail.contains("refreshing = false"))
        assertTrue("cancelled preview leaves a stale phase", tail.contains("phase = RefreshPreviewPhase.READY"))
    }

    @Test
    fun `removing the selected imported gif returns to the Morph style`() {
        val section = code("ui/screens/settings/RefreshAnimationSection.kt")
        val deleteBlock = section.substringAfter("CustomRefreshGifStore.deleteImported(context)").substringBefore("onPreviewReplay()")
        assertTrue(
            "deleting the active GIF leaves My GIF selected with no GIF",
            deleteBlock.contains("setRefreshAnimationStyle(") &&
                deleteBlock.contains("RefreshAnimationStyle.MORPH")
        )
        assertTrue("removing a GIF must also reload the renderer", deleteBlock.contains("onGifReload()"))
    }

    private fun findRoot(): File {
        var candidate = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (!File(candidate, "gradle.properties").isFile) {
            candidate = candidate.parentFile ?: error("could not find project root")
        }
        return candidate
    }
}
