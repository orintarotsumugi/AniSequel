package com.anisequel

import com.anisequel.data.model.EntityPreview
import com.anisequel.data.model.EntityPreviewKey
import com.anisequel.data.model.MediaCover
import com.anisequel.data.model.MediaCoverKey
import com.anisequel.ui.components.novamarkdown.NovaCoverMemory
import com.anisequel.ui.components.novamarkdown.NovaMediaMemory
import com.anisequel.ui.components.novamarkdown.loadNovaDataUriBytes
import com.anisequel.ui.components.novamarkdown.novaMediaCacheKey
import com.anisequel.ui.components.novamarkdown.sharedNovaMediaLoad
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The process memory that makes a comment or bio reload draw what it had before.
 *
 * A `LazyColumn` disposes a row's `remember`ed state when it scrolls out. The
 * bytes and shapes were already cached, but the composition lost the handles to
 * them: scrolling back re-decoded base64, re-ran the viewport gate, and reset the
 * loading plate to its landscape default. These tests pin the cache rules - the
 * bounded placement map, the hashed data-URI key, the cancellation-safe shared
 * load - and the wiring that seeds composition state from them.
 */
class NovaMediaCacheTest {

    @After
    fun tearDown() {
        NovaMediaMemory.clear()
        NovaCoverMemory.clear()
    }

    @Test
    fun `a remembered placement is returned and clamped`() {
        val normal = "https://probe.example/placement-normal.png"
        NovaMediaMemory.rememberPlacement(normal, 16f / 9f)
        assertEquals(16f / 9f, NovaMediaMemory.placement(normal)!!, 0.001f)

        val wide = "https://probe.example/placement-wide.png"
        NovaMediaMemory.rememberPlacement(wide, 1_000f)
        assertEquals("an extreme ratio cannot reserve an unbounded slot", 20f, NovaMediaMemory.placement(wide)!!, 0.001f)

        val tall = "https://probe.example/placement-tall.png"
        NovaMediaMemory.rememberPlacement(tall, 0.0001f)
        assertEquals(0.05f, NovaMediaMemory.placement(tall)!!, 0.001f)
    }

    @Test
    fun `an invalid placement is ignored rather than cached`() {
        val url = "https://probe.example/placement-invalid.png"
        NovaMediaMemory.rememberPlacement(url, 0f)
        NovaMediaMemory.rememberPlacement(url, -2f)
        NovaMediaMemory.rememberPlacement(url, Float.NaN)
        NovaMediaMemory.rememberPlacement(url, Float.POSITIVE_INFINITY)
        assertNull("zero, negative and non-finite ratios are not a shape", NovaMediaMemory.placement(url))
    }

    @Test
    fun `a data uri key is hashed instead of retaining the base64 payload`() {
        val url = "data:image/png;base64,iVBORw0KGgo="
        val key = novaMediaCacheKey(url)
        assertTrue(key.startsWith("data:"))
        assertFalse("the base64 payload must not be retained as the key", key.contains("iVBORw0KGgo"))
        assertEquals("the same uri always hashes to the same key", key, novaMediaCacheKey(" $url "))
        assertNotEquals(
            "different payloads must not share a cache slot",
            key,
            novaMediaCacheKey("data:image/png;base64,iVBORw0KGgoB")
        )
    }

    @Test
    fun `a data uri decodes once and reuses the same byte array`() = runBlocking {
        val url = "data:image/png;base64,iVBORw0KGgo="
        assertNull(NovaMediaMemory.dataUri(url))

        val first = loadNovaDataUriBytes(url)
        assertNotNull(first)
        val second = loadNovaDataUriBytes(url)

        // Coil keys its memory cache on the model, and a fresh ByteArray has a
        // fresh identity - re-decoding every scroll also restarted the GIF.
        assertSame("the decoded bytes must be shared across loads", first, second)
        assertSame("composition seeding reads the same cached array", first, NovaMediaMemory.dataUri(url))
    }

    @Test
    fun `cancelling a waiter does not cancel or poison the shared load`() = runBlocking {
        val inFlight = ConcurrentHashMap<String, Deferred<String>>()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val shared = sharedNovaMediaLoad(inFlight, "cancel-test") {
            started.complete(Unit)
            release.await()
            "finished"
        }
        started.await()

        val waiter = launch {
            try {
                shared.await()
            } catch (_: CancellationException) {
                // The row scrolled away; the shared fetch must survive it.
            }
        }
        waiter.cancelAndJoin()

        assertTrue("a cancelled waiter must not remove the shared entry", inFlight.containsKey("cancel-test"))
        release.complete(Unit)
        assertEquals("finished", shared.await())
        assertFalse("completion removes the entry so a retry can start", inFlight.containsKey("cancel-test"))
    }

    @Test
    fun `a failed shared load is removed so the next attempt can retry`() = runBlocking {
        val inFlight = ConcurrentHashMap<String, Deferred<String>>()
        var attempts = 0
        val first = sharedNovaMediaLoad(inFlight, "retry-test") {
            attempts++
            error("offline")
        }
        assertTrue(runCatching { first.await() }.isFailure)
        assertFalse("a completed failure must not pin the slot", inFlight.containsKey("retry-test"))

        val second = sharedNovaMediaLoad(inFlight, "retry-test") {
            attempts++
            "ok"
        }
        assertEquals("ok", second.await())
        assertEquals(2, attempts)
    }

    @Test
    fun `cover and entity preview answers survive a reload`() {
        val mediaKey = MediaCoverKey("ANIME", 4_242)
        val cover = MediaCover(url = "https://img.example/cover.jpg", title = "A Title")
        NovaCoverMemory.putMediaCovers(mapOf(mediaKey to cover))
        assertEquals(
            "a reloaded Markdown document must draw the poster it already resolved",
            cover,
            NovaCoverMemory.mediaCover(MediaCoverKey("anime", 4_242))
        )

        val entityKey = EntityPreviewKey("CHARACTER", 77)
        val preview = EntityPreview(name = "Someone", imageUrl = "https://img.example/face.jpg")
        NovaCoverMemory.putEntityPreviews(mapOf(entityKey to preview))
        assertEquals(preview, NovaCoverMemory.entityPreview(entityKey))

        NovaCoverMemory.clear()
        assertNull(NovaCoverMemory.mediaCover(mediaKey))
        assertNull(NovaCoverMemory.entityPreview(entityKey))
    }

    @Test
    fun `composition state is seeded from the process caches`() {
        val svg = source("ui/components/novamarkdown/NovaDynamicSvg.kt")
        val media = source("ui/components/novamarkdown/NovaMarkdownMedia.kt")
        val covers = source("ui/components/novamarkdown/NovaMarkdownCovers.kt")

        assertTrue(
            "a cached SVG must start Ready instead of flashing a loading plate",
            svg.contains("svgMarkup.get(url)?.let { NovaSvgState.Ready(it) }")
        )
        assertTrue(
            "the SVG plate must reserve the remembered shape",
            svg.contains("aspectRatio(NovaMediaMemory.placement(url) ?: DEFAULT_SVG_ASPECT)")
        )
        assertTrue(
            "a cached probe result must seed the image before the viewport gate",
            media.contains("cachedNovaImageResult(url)")
        )
        assertTrue(
            "a cached data URI must seed the image before decoding again",
            media.contains("NovaMediaMemory.dataUri(url)")
        )
        assertTrue(
            "a measured raster must record its shape for the next reload",
            media.contains("recordNovaRasterPlacement(url, success.result.drawable)")
        )
        assertTrue(
            "media cover answers must be written to process memory",
            covers.contains("NovaCoverMemory.putMediaCovers(loaded)")
        )
        assertTrue(
            "entity preview answers must be written to process memory",
            covers.contains("NovaCoverMemory.putEntityPreviews(loaded)")
        )
        assertTrue(
            "a reloaded document must seed its covers from process memory",
            covers.contains("NovaCoverMemory.mediaCover(key)")
        )
        assertTrue(
            "a reloaded document must seed its previews from process memory",
            covers.contains("NovaCoverMemory.entityPreview(key)")
        )
    }

    private fun source(path: String): String = File(
        findProjectRoot(),
        "app/src/main/java/com/anisequel/$path"
    ).readText()
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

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
