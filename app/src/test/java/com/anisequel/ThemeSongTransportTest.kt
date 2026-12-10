package com.anisequel

import com.anisequel.ui.components.detail.info.THEME_SONG_SKIP_SECONDS
import com.anisequel.ui.components.detail.info.ThemeSongPlaybackState
import com.anisequel.ui.components.detail.info.themeSongMillisToSeconds
import com.anisequel.ui.components.detail.info.themeSongSeekTarget
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The theme player's transport, which is the part of that surface a JVM can actually
 * hold accountable.
 *
 * The failure being replaced is not a crash: the video stage attached a platform
 * `MediaController` and the audio stage drew one play button, so a reader could pause
 * a theme but not scrub it, and the two tracks of the same song offered different
 * controls. Neither stage had a lifecycle either - a dialog is not a destination, so
 * the track kept sounding behind the home screen.
 *
 * [ThemeSongPlaybackState] is a plain object over snapshot state, so the ordering
 * rules (prepare before seek, a first-frame zero is not a length, the end is
 * replayable) can be pinned here instead of on a phone. The rest is source pins,
 * because whether a `VideoView` is given a `MediaController` is not a value.
 */
class ThemeSongTransportTest {

    @Test
    fun `a track with no length keeps the transport locked`() {
        val playback = ThemeSongPlaybackState()

        assertFalse("nothing has answered yet", playback.isReady)
        assertFalse("a seek bar with no length means nothing", playback.seekEnabled)
        assertFalse(playback.isPlaying)
        assertEquals(0f, playback.positionSeconds, 0f)

        // The first reading after setVideoURI is 0/0/false on every device.
        playback.sync(positionMillis = 0, durationMillis = 0, playing = false)
        assertFalse("a zero duration is not a prepared source", playback.seekEnabled)
        assertEquals(0f, playback.durationSeconds, 0f)
    }

    @Test
    fun `prepare unlocks a length, and the position follows the player`() {
        val playback = ThemeSongPlaybackState()

        playback.onPrepared(durationMillis = 89_500)
        assertTrue(playback.isReady)
        assertTrue("a length is what unlocks seeking", playback.seekEnabled)
        assertEquals(89.5f, playback.durationSeconds, 0.001f)

        playback.sync(positionMillis = 12_000, durationMillis = 89_500, playing = true)
        assertEquals(12f, playback.positionSeconds, 0.001f)
        assertTrue(playback.isPlaying)
    }

    @Test
    fun `the player's first frames cannot erase a known length`() {
        val playback = ThemeSongPlaybackState()
        playback.onPrepared(durationMillis = 90_000)

        // Some decoders answer 0 for duration for the first frames after a prepare.
        playback.sync(positionMillis = 400, durationMillis = 0, playing = true)

        assertEquals("a zero is not a new length", 90f, playback.durationSeconds, 0.001f)
        assertTrue(playback.seekEnabled)
    }

    @Test
    fun `the end of the track is a replay, not a stop`() {
        val playback = ThemeSongPlaybackState()
        playback.onPrepared(durationMillis = 89_000)
        playback.sync(positionMillis = 88_900, durationMillis = 89_000, playing = true)

        assertTrue("the last quarter second still counts as finished", playback.hasEnded)

        playback.onCompleted()
        assertFalse(playback.isPlaying)
        assertEquals("the thumb rests at the end", 89f, playback.positionSeconds, 0.001f)
        assertTrue(playback.hasEnded)
    }

    @Test
    fun `a draft outside the track lands on it`() {
        assertEquals(0f, themeSongSeekTarget(-3f, 60f), 0f)
        assertEquals(60f, themeSongSeekTarget(61f, 60f), 0f)
        assertEquals(12f, themeSongSeekTarget(12f, 60f), 0f)
        assertEquals("an unknown length is only a floor at zero", 12f, themeSongSeekTarget(12f, 0f), 0f)
        assertEquals("a non-finite draft is the start", 0f, themeSongSeekTarget(Float.NaN, 60f), 0f)
    }

    @Test
    fun `rewinding past the start stops at the start`() {
        val playback = ThemeSongPlaybackState()
        playback.onPrepared(durationMillis = 60_000)
        playback.sync(positionMillis = 4_000, durationMillis = 60_000, playing = true)

        val target = themeSongSeekTarget(
            playback.positionSeconds - THEME_SONG_SKIP_SECONDS,
            playback.durationSeconds
        )

        assertEquals(0f, target, 0f)
        assertEquals("a skip is ten seconds", 10f, THEME_SONG_SKIP_SECONDS, 0f)
    }

    @Test
    fun `milliseconds are seconds, and the player's not-yet answers are zero`() {
        assertEquals(0f, themeSongMillisToSeconds(0), 0f)
        assertEquals(0f, themeSongMillisToSeconds(-1), 0f)
        assertEquals(1.5f, themeSongMillisToSeconds(1_500), 0.001f)
    }

    @Test
    fun `one transport drives both stages, and it is not the platform's`() {
        val stages = codeOnly(source(STAGES))
        val transport = codeOnly(source(TRANSPORT))
        val video = functionBody(stages, "internal fun ThemeSongVideoStage(")
        val audio = functionBody(stages, "internal fun ThemeSongAudioStage(")

        // The bar moved into ThemeSongVideoTransportOverlay when the stage was
        // split for complexity; the requirement - the picture gets a timeline -
        // did not change, so the pin follows the bar rather than the old body.
        assertTrue(
            "the picture gets a timeline",
            video.contains("ThemeSongVideoTransportOverlay(") &&
                functionBody(stages, "private fun BoxScope.ThemeSongVideoTransportOverlay(")
                    .contains("ThemeSongTransportBar(")
        )
        assertTrue("and so does the sound", audio.contains("ThemeSongTransportBar("))
        assertFalse(
            "the platform controller is the surface this replaces",
            stages.contains("MediaController")
        )
        assertTrue(
            "one play glyph, and it is the app's",
            transport.contains("theme_player_toggle")
        )
        assertTrue("the timeline is seekable", transport.contains("theme_player_timeline"))
        assertTrue(
            "the theatre's chrome is told when a control is touched, so it cannot " +
                "fade out from under a thumb",
            transport.contains("onInteraction()")
        )
    }

    @Test
    fun `the stages pause with the screen and release their player`() {
        val stages = codeOnly(source(STAGES))
        val video = functionBody(stages, "internal fun ThemeSongVideoStage(")
        val audio = functionBody(stages, "internal fun ThemeSongAudioStage(")

        assertTrue("a paused screen pauses the video", video.contains("LaunchedEffect(paused)"))
        assertTrue("and stops the sound", audio.contains("LaunchedEffect(paused)"))
        assertTrue("the video lets go of its decoder", video.contains("stopPlayback()"))
        // The stop-then-release pair moved to releaseThemeSongAudio when the
        // player's construction was split out of the stage. The requirement did
        // not change, so the pin follows the pair rather than the old inline
        // copy: the stage has to hand its own player to that release path.
        val release = functionBody(stages, "private fun releaseThemeSongAudio(")
        assertTrue("the audio player is stopped before it is released", release.contains("mediaPlayer.stop()"))
        assertTrue("the audio player is released", release.contains("mediaPlayer.release()"))
        assertTrue(
            "the stage releases the player it built",
            audio.contains("releaseThemeSongAudio(mediaPlayer)")
        )
        assertTrue(
            "a track switch disposes the previous session rather than stacking one",
            audio.contains("DisposableEffect(url)")
        )
        assertTrue("the video session is keyed the same way", video.contains("DisposableEffect(url)"))
    }

    @Test
    fun `the dialog reads the activity lifecycle and hands it to the stage`() {
        val dialog = codeOnly(source(DIALOG))

        assertTrue(
            "a dialog window can stay resumed while the app is gone",
            dialog.contains("rememberIsResumed()")
        )
        assertTrue(dialog.contains("allowPlayback = resumed"))
        assertTrue("the stage is told, it does not guess", dialog.contains("paused = !allowPlayback"))
        assertTrue(dialog.contains("paused = paused"))
        assertTrue(
            "the player spells out which half of the show is playing",
            dialog.contains("themeLabel = selection.kindLabel")
        )
    }

    private fun functionBody(source: String, signature: String): String {
        val start = source.indexOf(signature)
        assertTrue("missing $signature", start >= 0)
        // The body is not the first `{` after the name: the stage signatures carry
        // `= {}` defaults for their chrome callbacks, and the old helper used to
        // return that empty lambda as if it were the body.
        val params = source.indexOf('(', start)
        var parens = 0
        var afterParams = params
        while (afterParams < source.length) {
            when (source[afterParams]) {
                '(' -> parens++
                ')' -> {
                    parens--
                    if (parens == 0) break
                }
            }
            afterParams++
        }
        val bodyStart = source.indexOf('{', afterParams)
        assertTrue("missing body for $signature", bodyStart >= 0)
        var depth = 0
        for (index in bodyStart until source.length) {
            when (source[index]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return source.substring(bodyStart, index + 1)
                }
            }
        }
        error("unterminated $signature")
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
        const val STAGES =
            "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongPlaybackStages.kt"
        const val DIALOG =
            "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongPlayerDialog.kt"
        const val TRANSPORT =
            "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongTransportBar.kt"
    }
}
