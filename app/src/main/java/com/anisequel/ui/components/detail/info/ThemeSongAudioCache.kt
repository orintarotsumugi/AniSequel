package com.anisequel.ui.components.detail.info

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/*
 * The browser User-Agent, the HTTP/1.1 media-client decision and the
 * prefetch-through-OkHttp approach are adapted from AniSync
 * (https://github.com/Marco-9456/AniSync) by Marco-9456 / Mohammed.Aldakhil,
 * specifically `app/src/main/java/com/anisync/android/data/media/MediaHttp.kt`
 * (`MediaHttp.USER_AGENT` and `videoClient`). AniSync is licensed under the GNU
 * General Public License Version 3 (GPLv3); this file is distributed under those
 * terms. Changes: it is a narrow Android cache downloader for AnimeThemes audio,
 * not a Media3/ExoPlayer data source; AniSequel fetches one track, rejects HTTP
 * errors and HTML answers, writes a SHA-256-named `.part` atomically into its
 * private cache, supports coroutine cancellation and hands the local file to the
 * platform `MediaPlayer`. See `THIRD_PARTY_NOTICES.md`.
 */

/**
 * Fetches one AnimeThemes audio track through OkHttp and keeps it in the app's
 * private cache, so the platform `MediaPlayer` plays a local file instead of
 * making its own HTTP request.
 *
 * ## Why the platform player no longer opens the URL directly
 *
 * AnimeThemes' media host refuses a request with no `User-Agent` (the CDN
 * answers 403), and the framework `MediaPlayer` owns its HTTP stack: there is
 * no supported way to give it the browser User-Agent the reference players use.
 * AniSync's media client solves the same problem by putting OkHttp in front of
 * playback with a browser UA. Here the same idea is applied to the one file this
 * player needs: fetch with our own client, verify the answer is a successful
 * non-HTML response, write it to cache, and hand `MediaPlayer` the local path.
 *
 * The second win is the cache itself. A theme is a few megabytes and is often
 * replayed; the next open reads the file from disk, so seeking and replaying do
 * not go back to the CDN.
 */
internal object ThemeSongAudioCache {

    /** A current Chrome-on-Android identity; the CDN rejects an absent UA. */
    internal const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    private const val CACHE_DIR = "theme_audio"

    private val audioExtensions = setOf("ogg", "opus", "mp3", "m4a", "aac", "wav", "flac")

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            // HTTP/1.1 avoids CDN edge resets on long media reads, matching the
            // transport decision in AniSync's media client.
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /** The cached audio file for [url], downloading it once if needed. */
    internal suspend fun fileFor(context: Context, url: String): File =
        fileFor(url, File(context.applicationContext.cacheDir, CACHE_DIR), client)

    /**
     * The testable core: the same fetch/cache rules against an injected directory
     * and client. Suspending and cancellable so closing the player stops a download
     * that is still in flight instead of leaving OkHttp writing after dispose.
     */
    internal suspend fun fileFor(
        url: String,
        directory: File,
        httpClient: OkHttpClient = client
    ): File {
        val target = File(directory, audioCacheFileName(url))
        val part = File(directory, "${target.name}.part")
        if (withContext(Dispatchers.IO) { prepareCache(directory, part, target) }) return target
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "audio/*,*/*;q=0.8")
            .build()
        return downloadToCache(request, httpClient, part, target)
    }

    /** Creates the cache directory, clears a stale prefix, and reports a cache hit. */
    private fun prepareCache(directory: File, part: File, target: File): Boolean {
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create the theme audio cache directory")
        }
        // A previous failed transfer leaves only an unverified prefix. It is
        // thrown away; a finished target with bytes is the only cache hit.
        if (part.exists()) part.delete()
        return target.isFile && target.length() > 0L
    }

    private suspend fun downloadToCache(
        request: Request,
        httpClient: OkHttpClient,
        part: File,
        target: File
    ): File = suspendCancellableCoroutine { continuation ->
        val httpCall = httpClient.newCall(request)
        continuation.invokeOnCancellation { httpCall.cancel() }
        if (!continuation.isActive) return@suspendCancellableCoroutine
        httpCall.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                part.delete()
                if (continuation.isActive) continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { answer ->
                    if (!continuation.isActive) {
                        part.delete()
                        return
                    }
                    try {
                        val file = saveResponse(answer, part, target)
                        if (!continuation.isActive) {
                            part.delete()
                            return
                        }
                        continuation.resume(file)
                    } catch (failure: Exception) {
                        part.delete()
                        if (continuation.isActive) continuation.resumeWithException(failure)
                    }
                }
            }
        })
    }

    /** Validates the answer, writes the `.part` file, and moves it into place. */
    private fun saveResponse(answer: Response, part: File, target: File): File {
        if (!answer.isSuccessful) {
            throw IOException("AnimeThemes audio answered HTTP ${answer.code}")
        }
        val contentType = answer.header("Content-Type").orEmpty()
        if (contentType.startsWith("text/html", ignoreCase = true)) {
            throw IOException("AnimeThemes audio answered with a page instead of audio")
        }
        val body = answer.body
            ?: throw IOException("AnimeThemes audio answered with no body")
        part.outputStream().use { output ->
            body.byteStream().copyTo(output)
        }
        if (part.length() <= 0L) {
            throw IOException("AnimeThemes audio was empty")
        }
        moveIntoPlace(part, target)
        return target
    }

    /**
     * Puts the completed `.part` file at its final name. A second download for
     * the same URL may have finished the same cache entry first, so a target that
     * already has bytes wins instead of being overwritten by a slower copy.
     */
    private fun moveIntoPlace(part: File, target: File) {
        if (part.renameTo(target)) return
        if (target.isFile && target.length() > 0L) {
            part.delete()
            return
        }
        target.delete()
        if (!part.renameTo(target)) {
            try {
                part.copyTo(target, overwrite = true)
            } catch (failure: Exception) {
                target.delete()
                throw failure
            }
            part.delete()
        }
    }

    /**
     * A stable filename for [url]. The hash keeps two themes with the same file
     * name apart; the extension is kept because some decoders and file pickers
     * use it as a hint, and the CDN's query token never leaks into the name.
     */
    internal fun audioCacheFileName(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray(Charsets.UTF_8))
        val hash = digest.joinToString("") { byte -> "%02x".format(byte) }
        val path = url.substringBefore('?').substringBefore('#')
        val extension = path.substringAfterLast('/', "")
            .substringAfterLast('.', "")
            .lowercase(Locale.ROOT)
            .takeIf { it in audioExtensions }
            ?: "ogg"
        return "$hash.$extension"
    }
}
