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
 *    filling in as ANIME restarted the fetch for the same namespace;
 *  - the Extras copy row, the meta rows sheet and its title copy rows kept their
 *    state unkeyed inside constant-keyed list items, so a relation hop carried
 *    the previous title's confirmation or open sheet across;
 *  - the hero's compact overflow menu kept its open flag unkeyed, so the menu
 *    stayed open over the next title's actions.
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
    private val extras = source(
        "app/src/main/java/com/anisequel/ui/components/detail/info/InfoExtrasCard.kt"
    )
    private val metaRows = source(
        "app/src/main/java/com/anisequel/ui/components/detail/info/InfoMetaRowsSection.kt"
    )
    private val hero = source(
        "app/src/main/java/com/anisequel/ui/components/detail/info/NovaInfoHero.kt"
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

    @Test
    fun `the extras copy row resets its confirmation when the link changes`() {
        assertTrue(
            "the copy confirmation must follow the title and link, not the " +
                "constant Extras item slot",
            extras.contains("var copied by remember(title, url)") &&
                extras.contains("var copyTick by remember(title, url)")
        )
        assertFalse(
            "an unkeyed copy flag would show Link copied on the next relation hop",
            extras.contains("var copied by remember {") ||
                extras.contains("var copyTick by remember {")
        )
    }

    @Test
    fun `the meta rows sheet and title copy rows follow the title and row identity`() {
        assertTrue(
            "the open sheet must reset when the namespace changes",
            metaRows.contains("var open by remember(media.namespaceKey)")
        )
        assertTrue(
            "a refreshed title can drop or reorder names, so each title row needs " +
                "its own key rather than its list position",
            metaRows.contains("key(label, value) {")
        )
        assertTrue(
            "each title row's copy state lives inside that keyed group",
            metaRows.substringAfter("rows.forEach { (label, value) ->")
                .substringBefore("\n    }")
                .contains("TitleRow(label = label, value = value, border = border)")
        )
    }

    @Test
    fun `the hero copies the AniList link instead of searching the web`() {
        assertTrue(
            "the hero no longer offers the copy-link action",
            hero.contains("onCopyLink") &&
                hero.contains("copyAniListLink(context, currentPageUrl.value)") &&
                hero.contains("AppVectorIcons.CopyLink")
        )
        assertFalse(
            "the old web-search action is still wired into the hero",
            hero.contains("Search the web") ||
                hero.contains("webSearchUrl") ||
                hero.contains("onSearch")
        )
    }

    @Test
    fun `the hero overflow menu resets when the title changes`() {
        assertTrue(
            "the hero must pass the media namespace into its top controls",
            hero.contains("menuKey = media.namespaceKey")
        )
        assertTrue(
            "the compact overflow menu must key its open flag on the title",
            hero.contains("var menuOpen by remember(menuKey) { mutableStateOf(false) }")
        )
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
