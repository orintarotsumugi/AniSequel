package com.anisequel.ui.components.novamarkdown

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * The process-wide memory shared by comment and Markdown media.
 *
 * ## Why this exists next to the SVG caches
 *
 * A comment thread and a profile bio are both `LazyColumn`s of Markdown
 * documents. When a row scrolls out of the viewport Compose disposes its
 * `remember`ed state, and scrolling back re-enters it from scratch: the probe
 * gate ran again, the base64 payload was decoded again, and the image or SVG
 * placeholder went back to its default shape before the cached bytes came back
 * a frame later. The bytes were already in memory - the state holding them was
 * not.
 *
 * These caches are deliberately *memory only*, with the same policy the SVG
 * pipeline already documents:
 *
 *  - GIF-provider media still bypasses every durable cache; the data-URI cache
 *    holds decoded bytes for the process and the probe cache is unchanged.
 *  - Placement is just an aspect ratio per URL. It is tiny, bounded, and lets a
 *    reloaded picture reserve the shape it had before it unloaded instead of
 *    jumping from the landscape default to its real height.
 *  - Data-URI bytes are held in a byte-budgeted cache keyed by a hash of the
 *    URI, not by the URI itself, so a long base64 string is not pinned a second
 *    time just to look up its bytes.
 */
internal object NovaMediaMemory {

    /**
     * Cached aspect ratios, keyed by [novaMediaCacheKey].
     *
     * Weight is one Int-like slot each. Four bytes of value but the key is a URL,
     * so the budget is deliberately entry-sized rather than byte-honest: 512
     * placements is far more than a screen of media and the retained strings are
     * the URLs the document already holds.
     */
    private const val MAX_PLACEMENTS = 512
    private val placements = NovaByteCache<Float>(MAX_PLACEMENTS * 4) { 4 }

    /**
     * Decoded base64 data-URI payloads.
     *
     * A comment can embed several base64 GIFs; 8 MiB is a handful of payloads and
     * less than half the SVG raster budget. Weight is the decoded bytes only, and
     * the key is a SHA-256 digest, so the 2 MiB base64 string is not retained as a
     * second copy.
     */
    private const val MAX_DATA_URI_BYTES = 8 * 1024 * 1024
    private val dataUris = NovaByteCache<ByteArray>(MAX_DATA_URI_BYTES) { it.size }

    /** Aspect ratios are clamped to the same band [novaSvgAspect] uses. */
    private const val MIN_ASPECT = 0.05f
    private const val MAX_ASPECT = 20f

    fun placement(url: String): Float? = placements.get(novaMediaCacheKey(url))

    fun rememberPlacement(url: String, aspectRatio: Float) {
        if (!aspectRatio.isFinite() || aspectRatio <= 0f) return
        placements.put(
            novaMediaCacheKey(url),
            aspectRatio.coerceIn(MIN_ASPECT, MAX_ASPECT)
        )
    }

    fun dataUri(url: String): ByteArray? = dataUris.get(novaMediaCacheKey(url))

    fun rememberDataUri(url: String, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        dataUris.put(novaMediaCacheKey(url), bytes)
    }

    /** Test hook: forget everything so one test cannot grant another a hit. */
    @Synchronized
    fun clear() {
        placements.clear()
        dataUris.clear()
    }
}

/**
 * A bounded, stable key for a media URL.
 *
 * Ordinary URLs stay readable; a `data:` URI is hashed because its payload can be
 * two megabytes of base64 and using it as a map key would pin a second copy of
 * that string for the life of the cache entry.
 */
internal fun novaMediaCacheKey(url: String): String {
    val trimmed = url.trim()
    if (!trimmed.startsWith("data:", ignoreCase = true)) return trimmed
    return "data:" + novaSha256Hex(trimmed)
}

private fun novaSha256Hex(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
    val hex = CharArray(digest.size * 2)
    val digits = "0123456789abcdef"
    digest.forEachIndexed { index, byte ->
        val number = byte.toInt() and 0xff
        hex[index * 2] = digits[number ushr 4]
        hex[index * 2 + 1] = digits[number and 0x0f]
    }
    return String(hex)
}

/**
 * Process scope for shared media loads.
 *
 * The fetch behind [loadNovaImage] is shared by every card showing that URL, so
 * it must not be owned by the first card's composition: the caller that started
 * it can be disposed a frame later (a row scrolling off screen), and cancelling
 * the shared deferred at that point used to hand every other waiter a bogus
 * `Failed("not-started")` - or, with the new cancellation handling, cancel them
 * too. Running it here lets the bytes finish landing in the caches for the next
 * composition.
 */
internal val novaMediaLoadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * One in-flight fetch per URL, completed off any caller's lifecycle.
 *
 * `start` is lazy so the deferred is placed in the map before it can complete;
 * the completion hook removes it whether the fetch succeeds, fails or is
 * cancelled, so a later retry after an offline failure is not stuck behind a
 * completed entry.
 */
internal fun <T> sharedNovaMediaLoad(
    inFlight: ConcurrentHashMap<String, Deferred<T>>,
    key: String,
    block: suspend () -> T
): Deferred<T> {
    val fresh = novaMediaLoadScope.async(start = CoroutineStart.LAZY) { block() }
    val existing = inFlight.putIfAbsent(key, fresh)
    if (existing != null) {
        fresh.cancel()
        return existing
    }
    fresh.invokeOnCompletion { inFlight.remove(key, fresh) }
    fresh.start()
    return fresh
}

private val dataUriInFlight = ConcurrentHashMap<String, Deferred<ByteArray?>>()

/**
 * Decodes a base64 data-URI once per process and keeps the bytes.
 *
 * The same decoded array is reused by subsequent compositions, which matters
 * beyond the decode itself: Coil keys its memory cache on the model, and a fresh
 * `ByteArray` has a fresh identity, so re-decoding on every scroll was also a
 * memory-cache miss that restarted the GIF. A single-flight guard stops two
 * visible copies of the same base64 image decoding simultaneously.
 */
internal suspend fun loadNovaDataUriBytes(url: String): ByteArray? {
    val key = novaMediaCacheKey(url)
    NovaMediaMemory.dataUri(url)?.let { return it }
    val deferred = sharedNovaMediaLoad(dataUriInFlight, key) {
        val decoded = novaDataUriBytes(url)
        decoded?.let { NovaMediaMemory.rememberDataUri(url, it) }
        decoded
    }
    return deferred.await()
}
