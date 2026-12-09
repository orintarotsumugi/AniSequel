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
        val effect = scroll
            .substringAfter("LaunchedEffect(media.namespaceKey, media.type, attempt)")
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
    }
}
