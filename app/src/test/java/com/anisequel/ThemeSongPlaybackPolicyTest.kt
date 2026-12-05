package com.anisequel

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The theme dialog chooses its track on evidence, not on a failed first attempt.
 *
 * `MediaExtractor` and `MediaCodecList` only exist on a device, so the check itself
 * cannot run under the JVM suite. What is pinned here is the order that made the old
 * implementation reactive: the video stage is not composed until the probe has read a
 * track and found a decoder, and the probe stays optimistic when the header cannot be
 * read. The player's own `onError` fallback still covers the optimistic case, which is
 * why the probe must never turn an unreadable header into "audio only".
 */
class ThemeSongPlaybackPolicyTest {

    @Test
    fun `the dialog asks for a decoder before it draws the video stage`() {
        val probe = codeOnly(File(root, PROBE).readText())
        val dialog = codeOnly(File(root, DIALOG).readText())

        assertTrue("the probe must read the stream itself", probe.contains("MediaExtractor()"))
        assertTrue("the track says what it needs, not the URL", probe.contains("MediaFormat.KEY_MIME"))
        assertTrue("the platform codec list is the authority", probe.contains("MediaCodecList(MediaCodecList.ALL_CODECS)"))
        assertTrue("and the decoder is matched to this track", probe.contains("findDecoderForFormat(format)"))
        assertTrue("the extractor is released on every path", probe.contains("extractor.release()"))

        assertTrue("the dialog asks before it plays", dialog.contains("ThemeSongCodecProbe.canDecodeVideo(video)"))
        val checking = dialog.indexOf("if (checkingVideo) {")
        val video = dialog.indexOf("VideoStage(")
        assertTrue("the checking state comes first", checking >= 0 && checking < video)
        assertTrue("and the track switch waits for the answer", dialog.contains("&& !checkingVideo"))
    }

    @Test
    fun `an unreadable header stays optimistic and leaves the fallback alive`() {
        val probe = codeOnly(File(root, PROBE).readText())

        assertTrue("a failed probe is not a refused codec", probe.contains("catch (_: Exception) {") && probe.contains("true"))
        assertTrue("and cancellation is not swallowed as a success", probe.contains("catch (cancelled: CancellationException)"))
    }

    @Test
    fun `a stream is read once per session`() {
        val probe = codeOnly(File(root, PROBE).readText())
        val dialog = codeOnly(File(root, DIALOG).readText())

        assertTrue("the answer is kept for the life of the process", probe.contains("ConcurrentHashMap"))
        val cached = probe.indexOf("answers[url]")
        val extraction = probe.indexOf("MediaExtractor()")
        assertTrue("the answer is consulted before the header is read", cached in 0 until extraction)
        assertTrue("the dialog asks for a known answer before it draws a check", dialog.contains("cachedAnswer"))
    }

    @Test
    fun `a failed video hands the reader the audio track`() {
        val dialog = codeOnly(File(root, DIALOG).readText())
        val stageCall = dialog.substringAfter("ThemeSongPlayerStage(")
        val handler = stageCall.substringAfter("onVideoFailed = {").substringBefore("},")

        assertTrue(
            "the audio track is chosen without a second tap",
            handler.contains("onUseAudio(true)")
        )
    }

    private fun codeOnly(text: String): String =
        text.replace(Regex("/\\*[\\s\\S]*?\\*/"), "").replace(Regex("//[^\\n]*"), "")

    private val root: File = findProjectRoot()

    private fun findProjectRoot(): File {
        var directory = File("").absoluteFile
        while (!File(directory, "app/src/main/AndroidManifest.xml").isFile) {
            directory = directory.parentFile
                ?: error("Could not find the project root from ${File("").absoluteFile}")
        }
        return directory
    }

    private companion object {
        const val PROBE =
            "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongCodecProbe.kt"
        const val DIALOG =
            "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongPlayerDialog.kt"
    }
}