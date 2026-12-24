package com.anisequel

import com.anisequel.ui.components.detail.info.InfoCoverViewerState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * State keyed on the wrong thing on the Nova info page.
 *
 * These are source assertions because there is no JVM Compose renderer here, and
 * each names a bug that compiles and looks unremarkable:
 *
 *  - the franchise graph remembered its edges on the namespace alone, so a
 *    detail refresh replacing the relations left the old franchise on screen;
 *  - the cover viewer kept its visible flag, origin rectangle and corner in three
 *    separate `remember(media.namespaceKey)` calls rather than one per-namespace
 *    state object whose dismissal clears all three together;
 *  - `DetailRefreshEffect` keyed on the raw media type, so a summary's null type
 *    filling in as ANIME restarted the fetch for the same namespace.
 */
class NovaInfoStateKeyingTest {

    private val root = findProjectRoot()

    private fun source(path: String): String = File(root, path).readText()
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    private val nova = source(
        "app/src/main/java/com/anisequel/ui/components/detail/info/NovaInfoPage.kt"
    )
    private val effects = source(
        "app/src/main/java/com/anisequel/ui/components/detail/SequelDetailEffects.kt"
    )
    private val sheet = source(
        "app/src/main/java/com/anisequel/ui/components/detail/SequelDetailSheet.kt"
    )

    @Test
    fun `the franchise graph resets when relations or namespace change`() {
        assertTrue(
            nova.contains("remember(media.namespaceKey, media.relations)")
        )
        assertTrue(
            nova.contains("LaunchedEffect(media.namespaceKey, media.relations, loader)")
        )
        val graph = nova.substringAfter("private fun rememberFranchiseGraph(")
            .substringBefore("internal class InfoCoverViewerState")
        assertTrue(
            "a host without a loader must clear stale edges, not return early with them",
            graph.contains("edges = emptyList()") &&
                graph.contains("val active = loader ?: return@LaunchedEffect")
        )
    }

    @Test
    fun `the cover viewer resets its visibility origin and corner together per title`() {
        assertTrue(
            nova.contains("val coverViewer = remember(media.namespaceKey) { InfoCoverViewerState() }")
        )
        assertTrue(nova.contains("onDismiss = coverViewer::dismiss"))
        assertFalse(
            "separate remembered flags could leave a stale rectangle behind",
            nova.contains("var showCover by remember(media.namespaceKey)")
        )
        val state = InfoCoverViewerState()
        state.open(origin = null, cornerPx = 12f)
        assertTrue(state.visible)
        assertTrue(state.cornerPx == 12f)
        state.dismiss()
        assertFalse(state.visible)
        assertNull(state.origin)
        assertNull(state.cornerPx)
    }

    @Test
    fun `detail refresh is keyed on the namespace rather than the raw type`() {
        assertTrue(
            effects.contains("mediaKey: String") &&
                effects.contains("LaunchedEffect(mediaId, mediaKey, resumed)")
        )
        assertFalse(
            "keying on the raw type refetched when a summary filled in ANIME",
            effects.contains("LaunchedEffect(mediaId, mediaType, resumed)")
        )
        assertTrue(sheet.contains("mediaKey = shownSubject.media.namespaceKey"))
    }

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }
}
