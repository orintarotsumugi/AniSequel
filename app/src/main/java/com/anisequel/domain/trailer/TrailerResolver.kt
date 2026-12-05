package com.anisequel.domain.trailer

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/**
 * The one place an AniList trailer becomes an address this app can hand out.
 *
 * AniList's trailer object is normally { id: "dQw4w9WgXcQ", site: "youtube" }, but
 * the value is not guaranteed to be a bare id: a source can hand over a watch link,
 * a short link or an embed link, and the previous validator accepted any 1..20
 * character string as an id. That turned "https://example.com" into a URL with a
 * slash in it, produced a page YouTube could not load, and left the reader with a
 * black frame. The resolver is deliberately strict: only a real YouTube video id
 * survives, and only from a host YouTube actually serves.
 *
 * It is a plain JVM object with no Android imports because this is the part of the
 * trailer that should be testable without an emulator - and because the trailer card
 * and the Extras row have to give the same answer about what the tap will open. A
 * second regex in either of them is how the two drift apart.
 */
internal object TrailerResolver {

    /** Every YouTube video id is eleven URL-safe characters. */
    private const val VIDEO_ID_LENGTH = 11

    /**
     * The hosts that carry the video. `youtu.be` is a short link, not a watch page.
     *
     * `youtube.com` and its `www`, `m` and `music` subdomains are the documented
     * watch-page forms. `youtube-nocookie.com` is the privacy-preserving player host
     * YouTube serves; a copied embed link can name it too.
     */
    private val YOUTUBE_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtube-nocookie.com",
        "www.youtube-nocookie.com"
    )

    /** Link hosts that are a video id in their path rather than in `?v=`. */
    private val PATH_ID_ROOTS = setOf("embed", "shorts", "live", "v", "e")

    /**
     * Reads a trailer id, accepting either the bare id AniList usually sends or a
     * supported YouTube URL.
     *
     * The `site` field says which service the id belongs to. When it says anything
     * other than `youtube`, a bare id is not trusted: it belongs to some other
     * service, and opening it as a YouTube video would play the wrong one.
     * An explicit YouTube URL is still resolved, because the URL itself is evidence.
     */
    fun videoId(rawIdOrUrl: String?, site: String?): String? {
        val raw = rawIdOrUrl?.trim().orEmpty()
        if (raw.isEmpty()) return null

        val declaredSite = site?.trim().orEmpty()
        val youtubeSite = declaredSite.isEmpty() ||
            declaredSite.equals("youtube", ignoreCase = true)

        if (isVideoId(raw)) return if (youtubeSite) raw else null
        // A bare id is not evidence of anything: it belongs to the service the feed
        // named. An explicit YouTube URL is evidence of itself, so it is still
        // resolved when the site field disagrees or is missing.
        return idFromUrl(raw)
    }

    /**
     * Whether [candidate] could be a video id YouTube issued.
     *
     * The alphabet is spelled out instead of `Char.isLetterOrDigit`, which is Unicode:
     * "vidéo" is a letter sequence to Kotlin and not a video to YouTube. Keeping the
     * check to ASCII is also the security property: the id is interpolated into a URL
     * path and query, and none of these characters can add another segment, key or
     * value to it.
     */
    fun isVideoId(candidate: String): Boolean =
        candidate.length == VIDEO_ID_LENGTH && candidate.all {
            it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' || it == '-'
        }

    /** The canonical watch page, used by both trailer entry points. */
    fun watchUrl(videoId: String): String =
        if (isVideoId(videoId)) "https://www.youtube.com/watch?v=$videoId" else
            "https://www.youtube.com/"

    /** The poster YouTube publishes for a video, at the card's 16:9 crop. */
    fun thumbnailUrl(videoId: String): String =
        if (isVideoId(videoId)) "https://img.youtube.com/vi/$videoId/hqdefault.jpg" else ""

    /**
     * The search that stands in for a trailer there is no video for.
     *
     * The card and the extras row both end here when AniList's trailer is not
     * YouTube's, or when no app on the device will open the video. A Google search
     * is the one answer that cannot fail for the same reason twice; `+` for a space
     * is what a query string is allowed to carry, so the URL is safe to hand to any
     * browser or to put on the clipboard unchanged.
     */
    fun googleSearchUrl(query: String): String {
        val encoded = URLEncoder.encode(query.trim(), Charsets.UTF_8.name())
        return "https://www.google.com/search?q=$encoded"
    }

    private fun idFromUrl(raw: String): String? {
        val uri = runCatching { URI(raw) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        // A YouTube host in user-info is not the host being opened.
        if (uri.rawUserInfo != null) return null

        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        if (host == "youtu.be" || host == "www.youtu.be") {
            return singlePathSegment(uri.path)?.takeIf(::isVideoId)
        }
        if (host !in YOUTUBE_HOSTS) return null

        val segments = pathSegments(uri.path)
        if (segments.size == 1 && segments[0].equals("watch", ignoreCase = true)) {
            return queryVideoId(uri.rawQuery)
        }
        if (segments.size != 2) return null
        val root = segments[0].lowercase(Locale.ROOT)
        if (root !in PATH_ID_ROOTS) return null
        return segments[1].takeIf(::isVideoId)
    }

    /** The only path shape `youtu.be` allows is a bare id. */
    private fun singlePathSegment(path: String?): String? {
        val segments = pathSegments(path)
        return segments.singleOrNull()
    }

    private fun pathSegments(path: String?): List<String> =
        path.orEmpty().split('/').filter { it.isNotBlank() }

    /**
     * The first `v` query value.
     *
     * Query values are form-encoded, so `%2D` is a hyphen before it is an id. A
     * second `v` is ignored rather than guessed between: a URL with two ids is
     * ambiguous, and the card and the Extras row would not agree about which one the
     * tap opens.
     */
    private fun queryVideoId(rawQuery: String?): String? {
        val query = rawQuery ?: return null
        var found: String? = null
        for (pair in query.split('&')) {
            val key = pair.substringBefore('=', "")
            if (key != "v") continue
            val value = pair.substringAfter('=', "")
            val decoded = runCatching {
                URLDecoder.decode(value, Charsets.UTF_8.name())
            }.getOrNull() ?: return null
            if (!isVideoId(decoded)) return null
            if (found != null) return null
            found = decoded
        }
        return found
    }
}
