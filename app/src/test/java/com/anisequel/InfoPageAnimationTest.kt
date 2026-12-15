package com.anisequel

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The info page's animation wiring, in the source.
 *
 * None of these defects show up in a JVM test - they are effect keys, draw-phase
 * reads and crossfade layers - so they are pinned at the source, like
 * [ThemeSongsLoadingTest] pins the rail's fetch keys. Each assertion names the
 * failure it exists to keep out:
 *
 * - the detail sheet's version crossfade drew the *settled* version in both
 *   layers, because the content read captured state instead of its target;
 * - the browser's two crossfade layers shared one list state, so the incoming
 *   filtered list inherited the outgoing one's scroll index;
 * - the backdrop and the appearance preview read their animated blur radius in
 *   composition, recomposing the artwork subtree on every spring frame;
 * - a retry with nothing cached left the failure panel up, because the waiting
 *   rail was gated on the first attempt only;
 * - the page's cover seed was keyed on the media alone, so a poster resolving
 *   late never re-tinted the page;
 * - the player stages polled their players every tick after the track ended.
 */
class InfoPageAnimationTest {

    @Test
    fun `the version crossfade draws the version it is transitioning to`() {
        val sheet = codeOnly(source(SHEET))
        assertTrue(
            "each layer resolves its own version from the transition target",
            sheet.contains("versionKey(it) == targetKey")
        )
        assertTrue(
            "the layers are not clipped to the outgoing size mid-fade",
            sheet.contains("SizeTransform(clip = false)")
        )
    }

    @Test
    fun `the browser gives each filter its own list state`() {
        val browser = codeOnly(source(BROWSER))
        assertTrue(
            "the list state lives inside the branch, keyed on the filter",
            browser.contains("key(activeFilter) { rememberLazyListState() }")
        )
        assertFalse(
            "one state above the crossfade is shared by both layers",
            browser.contains("val listState = rememberLazyListState()\n\n    ModalBottomSheet")
        )
    }

    @Test
    fun `the blur radius is read in the draw phase`() {
        for (path in listOf(BACKDROP, EDITOR)) {
            val code = codeOnly(source(path))
            assertFalse(
                "$path reads the radius into a composition-time modifier",
                code.contains("Modifier.blur(")
            )
            assertTrue(
                "$path applies the blur as a layer render effect",
                code.contains("BlurEffect(blurRadius")
            )
        }
    }

    @Test
    fun `a retry with nothing cached waits like a first attempt`() {
        val scroll = codeOnly(source(SCROLL))
        assertFalse(
            "gating the waiting rail on attempt zero strands a retry on the failure panel",
            scroll.contains("attempt == 0")
        )
    }

    @Test
    fun `the backdrop crossfades only within one title`() {
        val backdrop = codeOnly(source(BACKDROP))
        assertTrue(
            "the backdrop crossfade is not reset per title, so a relation hop " +
                "crossfades the previous title's artwork under the new page and " +
                "keeps both full-screen bitmaps live",
            backdrop.contains("key(media.namespaceKey)") &&
                backdrop.contains("Crossfade(")
        )
    }

    @Test
    fun `the page palette does not spring across a title hop`() {
        val page = codeOnly(source(PAGE))
        assertTrue(
            "the 48-role colour scheme is animated across subjects again, so every " +
                "relation hop and every Back recomposes the page painting a mixed " +
                "palette while content has already swapped",
            page.contains("key(media.namespaceKey)") &&
                page.contains("rememberAnimatedColorScheme(correctedScheme)")
        )
    }

    @Test
    fun `the cover seed follows the poster it was read from`() {
        val page = codeOnly(source(PAGE))
        assertTrue(
            "a poster resolving late re-seeds the page tint",
            page.contains("remember(media, poster)")
        )
    }

    @Test
    fun `the stages stop polling a finished track`() {
        val stages = codeOnly(source(STAGES))
        val polls = "LaunchedEffect(url, playback.hasEnded)"
        assertTrue(
            "both stages key their poll on the track being finished",
            stages.split(polls).size - 1 >= 2
        )
    }

    @Test
    fun `a finished scrub holds its target until the player lands`() {
        val transport = codeOnly(source(TRANSPORT))
        assertTrue(
            "releasing the thumb must not snap back to the pre-seek position",
            transport.contains("heldSeekSeconds")
        )
    }

    @Test
    fun `the stat drawer imports no delegation it never uses`() {
        val drawer = source(DRAWER)
        assertFalse(
            "an unused getValue import hides the next real one",
            drawer.contains("import androidx.compose.runtime.getValue")
        )
    }

    private fun codeOnly(text: String): String =
        text.replace(Regex("/\\*[\\s\\S]*?\\*/"), "").replace(Regex("//[^\\n]*"), "")

    private fun source(path: String): String = File(findProjectRoot(), path).readText()

    private fun findProjectRoot(): File {
        var directory = File("").absoluteFile
        while (!File(directory, "gradle.properties").isFile) {
            directory = directory.parentFile
                ?: error("Could not find the project root from ${File("").absoluteFile}")
        }
        return directory
    }

    private companion object {
        const val SHEET =
            "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongDetailSheet.kt"
        const val BROWSER =
            "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongsBrowser.kt"
        const val BACKDROP =
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoPageBackdrop.kt"
        const val EDITOR =
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoAppearanceEditor.kt"
        const val SCROLL =
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoScroll.kt"
        const val PAGE =
            "app/src/main/java/com/anisequel/ui/components/detail/info/NovaInfoPage.kt"
        const val STAGES =
            "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongPlaybackStages.kt"
        const val TRANSPORT =
            "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongTransportBar.kt"
        const val DRAWER =
            "app/src/main/java/com/anisequel/ui/components/detail/info/NovaStatDrawer.kt"
    }
}
