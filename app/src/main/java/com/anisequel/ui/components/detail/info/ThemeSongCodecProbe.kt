package com.anisequel.ui.components.detail.info

import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import com.anisequel.data.network.RequestCoalescer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
 * ## One probe per stream, even at the same moment
 *
 * The cache above covers *sequential* replays. Two first-time checks for
 * the same URL at the same moment - the dialog opening while another
 * surface asks - used to race past the cache check and read the header
 * twice: the check and the store were two separate steps with a network
 * read between them. In-flight probes now share through
 * [RequestCoalescer], the coalescer the AniList fetches already use, so
 * the second caller awaits the first's read instead of issuing its own.
 *
 * The probe itself is also timed ([PROBE_TIMEOUT_MILLIS]). A CDN that
 * accepts the connection and never answers the header read otherwise
 * parks the dialog's checking phase on a blocking `setDataSource` that
 * coroutine cancellation cannot interrupt - the IO thread is stuck in
 * native code, and the timeout frees the *caller* even though the thread
 * finishes (or not) in the background. A timed-out probe answers
 * optimistically (`true`, the same as every other unread) and is *not*
 * cached: a slow network is not a codec verdict, and the next open
 * retries the read instead of remembering an interruption.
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

    private val inFlight = RequestCoalescer<String>()

    /**
     * How long one header read may park the checking phase. Generations
     * longer than a healthy CDN's answer (tens of milliseconds), short
     * enough that a hung one reads as "checking failed, trying video"
     * instead of an endless spinner.
     */
    private const val PROBE_TIMEOUT_MILLIS = 10_000L

    /** The answer already known for [url], or null when this stream has not been read. */
    fun cachedAnswer(url: String): Boolean? = answers[url]

    suspend fun canDecodeVideo(url: String): Boolean {
        answers[url]?.let { return it }
        return inFlight.coalesce(url) {
            // A follower that waited for a leader whose answer landed in
            // the cache meanwhile still runs this block only if it became
            // the leader itself; the recheck covers the gap between the
            // outer check and claiming the slot.
            answers[url]?.let { return@coalesce it }
            val probed = withTimeoutOrNull(PROBE_TIMEOUT_MILLIS) {
                withContext(Dispatchers.IO) { probe(url) }
            }
            // Only a completed probe is a verdict worth keeping. A timeout
            // answers optimistically for this caller and is forgotten, so
            // the next open on a recovered network probes properly.
            probed?.also { answers[url] = it } ?: true
        }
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
