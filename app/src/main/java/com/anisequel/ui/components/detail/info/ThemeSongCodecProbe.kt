package com.anisequel.ui.components.detail.info

import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Whether this device has a decoder for the video track in one AnimeThemes stream.
 *
 * The dialog used to learn this reactively: it started the video and offered the audio
 * track only after the player had already failed. On a device with no VP9 decoder that
 * is a black frame and a second tap, not a choice. The track itself is the only honest
 * input - a URL ending in `.webm` cannot say whether the stream is VP9 or AV1, and the
 * platform codec list changes from device to device. [MediaExtractor] reads the
 * container header, [MediaFormat] names its track, and [MediaCodecList] answers whether
 * anything can decode it.
 *
 * `setDataSource` fetches the header over the network, so this runs on IO and never on
 * the main thread. Unknown is optimistic: a probe that cannot finish - offline, a CDN
 * that refuses a range request, a header this platform cannot parse - returns `true`,
 * and the player's own `onError` fallback still catches a video the device then refuses.
 * Only a positive answer of "no video track" or "no decoder for this track" returns
 * `false`, and that is the one case worth choosing audio before playback starts.
 *
 * This is not a general media stack. It reads one URL, asks one question, and releases
 * the extractor on every path, including cancellation.
 *
 * ## One read per stream
 *
 * The answer is kept for the life of the process: a URL's video track and this
 * device's codec list do not change while the app is running. The question costs an
 * HTTP header read, and without the cache it was paid again every time a theme was
 * replayed - the dialog's "Checking..." phase, for an answer the app already had. The
 * negative answer is kept for the same reason: a device without a VP9 decoder should
 * not read the same header to learn that twice. The cache is bounded by the number of
 * themes a session opens, which is small, and a URL is an identity here: AnimeThemes
 * serves one file per link.
 */
internal object ThemeSongCodecProbe {

    private val answers = ConcurrentHashMap<String, Boolean>()

    /** The answer already known for [url], or null when this stream has not been read. */
    fun cachedAnswer(url: String): Boolean? = answers[url]

    suspend fun canDecodeVideo(url: String): Boolean {
        answers[url]?.let { return it }
        val answer = withContext(Dispatchers.IO) { probe(url) }
        answers[url] = answer
        return answer
    }

    private fun probe(url: String): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(url)
            (0 until extractor.trackCount).any { index ->
                val format = runCatching { extractor.getTrackFormat(index) }.getOrNull()
                    ?: return@any false
                val mime = format.getString(MediaFormat.KEY_MIME)
                    ?: return@any false
                mime.startsWith("video/") &&
                    MediaCodecList(MediaCodecList.ALL_CODECS)
                        .findDecoderForFormat(format) != null
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            true
        } finally {
            runCatching { extractor.release() }
        }
    }
}
