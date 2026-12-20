package com.anisequel

import com.anisequel.ui.components.novamarkdown.NovaImageLoadResult
import com.anisequel.ui.components.novamarkdown.NovaSvgAsset
import com.anisequel.ui.components.novamarkdown.NovaSvgDiskCache
import com.anisequel.ui.components.novamarkdown.loadNovaImage
import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The on-disk half of the SVG cache.
 *
 * The in-memory caches already make one scroll cheap; this is what survives a
 * process death, an Activity recreation or a cache eviction. The failure it
 * prevents is silent: reopening the app refetched every banner and rebuilt every
 * static card in Chromium because only memory held the documents.
 */
class NovaSvgDiskCacheTest {

    private lateinit var directory: File

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("nova-svg-cache-test").toFile()
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    private fun asset(markup: String = "<svg viewBox=\"0 0 600 200\"><text>Hello</text></svg>"): NovaSvgAsset =
        NovaSvgAsset(markup = markup, aspectRatio = 3f, animated = false)

    @Test
    fun `a stored svg survives a new cache instance`() {
        val url = "https://probe.example/persisted.svg"
        val first = NovaSvgDiskCache(directory)
        first.put(url, asset())

        val second = NovaSvgDiskCache(directory)
        val loaded = second.get(url)

        assertNotNull("a fresh cache instance must reuse what the previous one wrote", loaded)
        assertEquals(3f, loaded!!.aspectRatio, 0.001f)
        assertTrue(loaded.markup.contains("<text>Hello</text>"))
        assertFalse(loaded.animated)
    }

    @Test
    fun `an expired entry is dropped and reported missing`() {
        var now = 1_000_000L
        val cache = NovaSvgDiskCache(
            directory = directory,
            ttlMillis = 1_000L,
            now = { now }
        )
        val url = "https://probe.example/expiring.svg"
        cache.put(url, asset())

        now += 500L
        assertNotNull("an entry inside its freshness window is served", cache.get(url))

        now += 1_000L
        assertNull("an entry past its freshness window is a miss", cache.get(url))
        assertEquals("the stale file is removed rather than left to grow", 0L, cache.totalBytes())
    }

    @Test
    fun `old entries are evicted when the byte budget is exceeded`() {
        var now = 10_000L
        val markup = "<svg>" + "x".repeat(200) + "</svg>"
        val cache = NovaSvgDiskCache(
            directory = directory,
            maxBytes = 500L,
            now = { now }
        )
        val a = "https://probe.example/a.svg"
        val b = "https://probe.example/b.svg"
        val c = "https://probe.example/c.svg"

        // Whole-second steps: filesystem mtimes used for eviction can lose the
        // sub-second part, and the eviction order has to be deterministic.
        now += 60_000L
        cache.put(a, asset(markup))
        now += 60_000L
        cache.put(b, asset(markup))
        now += 60_000L
        cache.put(c, asset(markup))

        assertNull("the oldest entry should have been pruned", cache.get(a))
        assertNotNull(cache.get(b))
        assertNotNull(cache.get(c))
        assertTrue("the cache must stay under its bound", cache.totalBytes() <= 500L)
    }

    @Test
    fun `a corrupt cache file is ignored and removed`() {
        val url = "https://probe.example/corrupt.svg"
        val cache = NovaSvgDiskCache(directory)
        cache.put(url, asset())
        val file = directory.listFiles()!!.single()
        file.writeText("not an svg document")

        assertNull("an unreadable entry must fall back to fetching", cache.get(url))
        assertFalse("the corrupt file must not be kept", file.exists())
    }

    @Test
    fun `a disk hit serves the svg without a network request`() = runBlocking {
        val url = "https://probe.example/disk-hit-${UUID.randomUUID()}"
        val cache = NovaSvgDiskCache(directory)
        cache.put(url, asset())
        val calls = AtomicInteger()

        val result = loadNovaImage(
            url = url,
            client = client(calls = calls),
            diskCache = cache
        )

        assertTrue(result is NovaImageLoadResult.Svg)
        assertEquals("the cached SVG must not hit the network", 0, calls.get())
    }

    @Test
    fun `a fetched svg is written to disk for the next process`() = runBlocking {
        val url = "https://probe.example/disk-write-${UUID.randomUUID()}"
        val cache = NovaSvgDiskCache(directory)
        val calls = AtomicInteger()
        val body = """
            <svg xmlns="http://www.w3.org/2000/svg" width="600" height="200">
              <text>Hello</text>
            </svg>
        """.trimIndent().toByteArray()

        val result = loadNovaImage(
            url = url,
            client = client(body = body, contentType = "image/svg+xml", calls = calls),
            diskCache = cache
        )

        assertTrue(result is NovaImageLoadResult.Svg)
        assertEquals(1, calls.get())
        val persisted = NovaSvgDiskCache(directory)
        val loaded = persisted.get(url)
        assertNotNull("the fetched document must survive a new cache instance", loaded)
        assertTrue(loaded!!.markup.contains("<text>Hello</text>"))
    }

    @Test
    fun `a future-dated entry is treated as stale`() {
        val url = "https://probe.example/future-clock.svg"
        val writer = NovaSvgDiskCache(
            directory = directory,
            ttlMillis = 1_000L,
            now = { 2_000_000L }
        )
        writer.put(url, asset())

        // Moving the clock backwards (or restoring a backup from a device whose
        // clock was ahead) used to make `now - fetchedAt` negative, so the entry
        // never expired. Treating the future timestamp as untrustworthy fixes it.
        val reader = NovaSvgDiskCache(
            directory = directory,
            ttlMillis = 1_000L,
            now = { 1_000_000L }
        )
        assertNull("an entry stamped in the future must not be served", reader.get(url))
        assertEquals("the untrusted file is removed", 0L, reader.totalBytes())
    }

    @Test
    fun `leftover temp files are cleared and reaped on write`() {
        val url = "https://probe.example/temp-cleanup.svg"
        val cache = NovaSvgDiskCache(
            directory = directory,
            ttlMillis = 1_000L,
            now = { 5_000_000L }
        )
        cache.put(url, asset())
        val leftover = File(directory, "leftover.svgc.123.tmp").apply {
            writeText("partial")
            setLastModified(1_000_000L)
        }
        assertTrue(leftover.isFile)

        cache.put("https://probe.example/another.svg", asset())
        assertFalse("a stale interrupted write is reaped while writing", leftover.exists())

        val manual = File(directory, "manual.svgc.456.tmp").apply { writeText("partial") }
        assertTrue(manual.isFile)
        cache.clear()
        assertFalse("clear() must also remove partial documents", manual.exists())
        assertEquals("no cache or temp files remain", 0, directory.listFiles()!!.size)
    }

    private fun client(
        body: ByteArray = "<svg></svg>".toByteArray(),
        contentType: String? = "image/svg+xml",
        calls: AtomicInteger = AtomicInteger()
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            calls.incrementAndGet()
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .apply { contentType?.let { header("Content-Type", it) } }
                .body(body.toResponseBody(contentType?.toMediaTypeOrNull()))
                .build()
        }
        .build()
}
