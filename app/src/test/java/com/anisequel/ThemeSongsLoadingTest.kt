package com.anisequel

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * How the theme surface waits, in the source.
 *
 * Two waits used to cost more than the answer was worth. The rail's fetch took the
 * page's artwork as an effect key, so the cover that arrives a frame after a summary
 * opening replaced itself with a banner and restarted a request the repository had
 * already answered from its cache - the skeleton flashed over a complete rail. The
 * player's codec check ran again on every open, so a theme the reader had played
 * once still showed "Checking this theme's video..." for a header the process had
 * already read.
 *
 * Both are invisible in a JVM test - one is a Compose effect key, the other is a
 * cache read - so they are pinned at the source, like [ThemeSongPlaybackPolicyTest]
 * pins the order of the probe.
 */
class ThemeSongsLoadingTest {

    private val scroll = codeOnly(source(SCROLL))
    private val dialog = codeOnly(source(DIALOG))

    @Test
    fun `a better banner repaints the rail instead of refetching it`() {
        assertTrue(
            "the rail's state has to carry the live artwork for the cards to repaint",
            scroll.contains("val artworkUrl: String?")
        )
        // The attempt key is the state object's intValue, read inside the keys:
        // the bare delegate (`attempt`) was captured by the retry lambda and
        // froze at its first value, so a retry after a relation hop relaunched
        // the effect the detail sheet had already cancelled - dead retry button.
        val effect = scroll
            .substringAfter("LaunchedEffect(media.namespaceKey, media.type, attemptState.intValue)")
            .substringBefore("load = ThemeSongsState.Loading")

        assertFalse(
            "keying the fetch on artwork restarts it for a repaint, and the rail " +
                "flashes its skeleton for a request that was already cached",
            effect.contains("artwork")
        )
        assertTrue(
            "the section still receives the live artwork beside the state, " +
                "so a better banner repaints the cards instead of refetching",
            scroll.contains("val artworkUrl: String?") &&
                scroll.contains("ThemeSongsUiState(") &&
                scroll.contains("artworkUrl = artwork")
        )
    }

    /**
     * The page read the cache once for the instant paint; the revalidation
     * load takes that snapshot instead of asking the repository to look
     * again and potentially disagree with the paint across a fill. And a
     * partial answer - themes arrived with errors that may have swallowed
     * more - is labelled incomplete in the heading, never dressed as the
     * complete list.
     */
    @Test
    fun `the page reads the cache once and labels a partial answer`() {
        val scroll = codeOnly(source(SCROLL))
        assertTrue(
            "the revalidation reuses the snapshot painted from",
            scroll.contains("knownCached = cached")
        )
        val section = codeOnly(source(SECTION))
        assertTrue(
            "the heading names an incomplete answer as incomplete",
            section.contains("load.isPartial") && section.contains("Incomplete")
        )
        assertTrue(
            "simultaneous first checks for one stream share one probe",
            codeOnly(source(PROBE)).contains("coalesce")
        )
    }

    @Test
    fun `a replay does not check a stream the process already read`() {
        assertTrue(
            "the dialog asks the probe's cache before it decides to check",
            dialog.contains("cachedAnswer")
        )
        assertTrue(
            "a known answer opens on that track instead of the checking stage",
            dialog.contains("knownVideoSupport == null")
        )
        assertTrue(
            "and a known negative answer opens on the audio track",
            dialog.contains("knownVideoSupport == false")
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
        const val SCROLL =
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoScroll.kt"
        const val DIALOG =
            "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongPlayerDialog.kt"
        const val SECTION =
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoThemeSongsSection.kt"
        const val PROBE =
            "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongCodecProbe.kt"
    }
}
