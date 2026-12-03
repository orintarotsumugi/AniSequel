package com.anisequel.ui.components.detail.info

import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
 */
internal object ThemeSongCodecProbe {
    suspend fun canDecodeVideo(url: String): Boolean = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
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