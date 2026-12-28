package com.anisequel

import com.anisequel.ui.components.detail.info.ThemeSongAudioCache
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The theme audio downloader, which is the fix for the silent audio track.
 *
 * AnimeThemes' media host answers 403 to a request with no User-Agent, and the
 * framework MediaPlayer cannot set one. The cache fetches through OkHttp with a
 * browser UA and hands the player a local file, so these tests pin the three
 * parts that make that work: the UA actually sent, a successful audio response
 * landing under one stable cache file and being reused, and an error/HTML answer
 * never becoming a cached "track".
 */
class ThemeSongAudioCacheTest {

    private val testDir: File = Files.createTempDirectory("theme-audio-test").toFile()

    @After
    fun tearDown() {
        testDir.deleteRecursively()
    }

    @Test
    fun `cache filenames keep the audio extension and separate query variants`() {
        val first = ThemeSongAudioCache.audioCacheFileName(
            "https://cdn.animethemes.moe/audio/Show-OP1.ogg?token=one"
        )
        val second = ThemeSongAudioCache.audioCacheFileName(
            "https://cdn.animethemes.moe/audio/Show-OP1.ogg?token=two"
        )
        val unknown = ThemeSongAudioCache.audioCacheFileName(
            "https://cdn.animethemes.moe/stream?id=7"
        )

        assertNotEquals("a rotating query token must not share a cache entry", first, second)
        assertTrue(first.endsWith(".ogg"))
        assertEquals("the hash is a full SHA-256 hex digest", 64, first.substringBefore('.').length)
        assertTrue("unknown extensions fall back to the format AnimeThemes serves", unknown.endsWith(".ogg"))
        assertFalse("the query token must not leak into the cache filename", first.contains("token"))
    }

    @Test
    fun `a successful fetch sends the browser User-Agent and is reused from cache`() = runBlocking {
        val seenUserAgents = mutableListOf<String?>()
        val client = OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .addInterceptor { chain ->
                val request = chain.request()
                seenUserAgents += request.header("User-Agent")
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", "audio/ogg")
                    .body("OggS-fake-track".toResponseBody("audio/ogg".toMediaType()))
                    .build()
            }
            .build()
        val url = "https://cdn.animethemes.moe/audio/Show-OP1.ogg?token=temporary"

        val file = ThemeSongAudioCache.fileFor(url, testDir, client)
        val again = ThemeSongAudioCache.fileFor(url, testDir, client)

        assertEquals(file, again)
        assertEquals("OggS-fake-track", file.readText())
        assertEquals("the second open is a cache hit, not a second download", 1, seenUserAgents.size)
        assertEquals(ThemeSongAudioCache.USER_AGENT, seenUserAgents.single())
        assertTrue(
            "the UA is a real browser identity, not OkHttp's default",
            seenUserAgents.single()?.contains("Chrome/124") == true
        )
        assertFalse("no partial file is left behind", File(testDir, "${file.name}.part").exists())
    }

    @Test
    fun `an HTTP error is not cached`() = runBlocking {
        val client = OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(403)
                    .message("Forbidden")
                    .header("Content-Type", "text/html")
                    .body("<html>denied</html>".toResponseBody("text/html".toMediaType()))
                    .build()
            }
            .build()
        val url = "https://cdn.animethemes.moe/audio/Show-ED1.ogg"
        val target = File(testDir, ThemeSongAudioCache.audioCacheFileName(url))

        try {
            ThemeSongAudioCache.fileFor(url, testDir, client)
            fail("a 403 must not be handed to MediaPlayer as a track")
        } catch (_: IOException) {
            // expected
        }
        assertFalse("an error response must not become a cache hit", target.exists())
        assertFalse(File(testDir, "${target.name}.part").exists())
    }

    @Test
    fun `an HTML answer is rejected instead of being played as audio`() = runBlocking {
        val client = OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", "text/html; charset=utf-8")
                    .body("<html>not audio</html>".toResponseBody("text/html".toMediaType()))
                    .build()
            }
            .build()
        val url = "https://cdn.animethemes.moe/audio/Show-ED2.ogg"
        val target = File(testDir, ThemeSongAudioCache.audioCacheFileName(url))

        try {
            ThemeSongAudioCache.fileFor(url, testDir, client)
            fail("an HTML page is not an audio track")
        } catch (_: IOException) {
            // expected
        }
        assertFalse(target.exists())
    }

    @Test
    fun `audio stage fetches the cached file and the media engine opens its local path`() {
        val stages = source(STAGES)
        val engine = source(ENGINE)
        val audio = stages.substringAfter("internal fun ThemeSongAudioStage(")

        assertTrue(
            "the audio stage fetches through the cache before constructing the player",
            audio.contains("ThemeSongAudioCache.fileFor(context, url)") &&
                audio.indexOf("ThemeSongAudioCache.fileFor(context, url)") < audio.indexOf("openThemeSongAudio(")
        )
        assertTrue("the stage hands the cached file, not the URL, to the player", audio.contains("file = file"))
        assertTrue(
            "the media engine opens the local file",
            engine.contains("setDataSource(file.absolutePath)") &&
                !engine.contains("setDataSource(url)")
        )
    }

    private fun source(path: String): String =
        File(findProjectRoot(), path).readText().replace(Regex("/\\*[\\s\\S]*?\\*/"), "")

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
        const val ENGINE =
            "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongMediaEngine.kt"
    }
}
