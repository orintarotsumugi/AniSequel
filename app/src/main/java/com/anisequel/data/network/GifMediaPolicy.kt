/*
 * Adapted from Dantotsu (https://github.com/itsmechinmoy/Dantotsu) by
 * itsmechinmoy (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-20: generalized Dantotsu's KLIPY picker handling into a
 * shared policy for six GIF providers; added per-provider media/API host
 * tables and URL rules that reject non-HTTPS, credentialed, non-default-port,
 * root-relative, still-image and off-host redirect URLs; added
 * GifMediaSafetyInterceptor.
 */

package com.anisequel.data.network

import com.anisequel.domain.gif.GifProvider
import java.io.IOException
import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response

/**
 * The URL and response rules every GIF provider is held to.
 *
 * ## Why the rules exist outside KLIPY now
 *
 * KLIPY's media terms started this as a KLIPY-only check: never rewrite a URL
 * the provider returned, never invent a host from a relative path, and never
 * let an untrusted redirect turn a search or an image request into a request to
 * an arbitrary server. Those are properties of *every* third-party GIF feed, not
 * just KLIPY. Safebooru, Gifukai, nekos.best, GIPHY and Tenor all hand the app
 * URLs from their own JSON; a row from any of them can be malformed, a still
 * image where a GIF was expected, or a redirect off the provider's host. One
 * table keeps the six clients from slowly drifting apart.
 *
 * ## Validate, do not normalise
 *
 * A provider URL is kept byte-for-byte. This file only answers whether the
 * string is already an HTTPS URL on a documented host with a file path - it
 * never resolves, rewrites or re-hosts anything. A root-relative value is
 * therefore dropped rather than guessed against a host the provider never sent.
 * The animated-path check is what keeps a still JPEG or PNG from becoming a
 * result that looks like a GIF but never moves in a comment.
 */
internal val SAFEBOORU_MEDIA_HOSTS: Set<String> = setOf("safebooru.org")
internal val NEKOS_MEDIA_HOSTS: Set<String> = setOf("nekos.best")
internal val GIFUKAI_MEDIA_HOSTS: Set<String> = setOf("cdn.gifukai.com")
internal val GIPHY_MEDIA_HOSTS: Set<String> = setOf(
    "media.giphy.com",
    "media0.giphy.com",
    "media1.giphy.com",
    "media2.giphy.com",
    "media3.giphy.com",
    "media4.giphy.com",
    "i.giphy.com"
)
internal val TENOR_MEDIA_HOSTS: Set<String> = setOf(
    "media.tenor.com",
    "media1.tenor.com",
    "media2.tenor.com",
    "media3.tenor.com",
    "media4.tenor.com",
    "c.tenor.com"
)

internal fun mediaHostsForGifProvider(provider: GifProvider): Set<String> = when (provider) {
    GifProvider.SAFEBOORU -> SAFEBOORU_MEDIA_HOSTS
    GifProvider.NEKOS_BEST -> NEKOS_MEDIA_HOSTS
    GifProvider.GIFUKAI -> GIFUKAI_MEDIA_HOSTS
    GifProvider.GIPHY -> GIPHY_MEDIA_HOSTS
    GifProvider.TENOR -> TENOR_MEDIA_HOSTS
    GifProvider.KLIPY -> KLIPY_MEDIA_HOSTS
}

internal fun apiHostForGifProvider(provider: GifProvider): String = when (provider) {
    GifProvider.SAFEBOORU -> "safebooru.org"
    GifProvider.NEKOS_BEST -> "nekos.best"
    GifProvider.GIFUKAI -> "api.gifukai.com"
    GifProvider.GIPHY -> "api.giphy.com"
    GifProvider.TENOR -> "tenor.googleapis.com"
    GifProvider.KLIPY -> KLIPY_API_HOST
}

/**
 * Whether [url] is an absolute HTTPS address on one of [hosts] with a real path.
 *
 * The checks deliberately reject cleartext, non-default ports, embedded
 * credentials and whitespace/control characters: each is a way an accepted string
 * can reach something other than the provider's CDN. The original string is never
 * modified.
 */
internal fun isApprovedHttpsHostUrl(url: String, hosts: Set<String>): Boolean {
    if (url.isEmpty()) return false
    if (url.any { it.isWhitespace() || it.isISOControl() }) return false
    if (!url.startsWith("https://", ignoreCase = true)) return false
    val parsed = url.toHttpUrlOrNull() ?: return false
    if (!parsed.isHttps) return false
    if (parsed.port != 443) return false
    if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
    if (parsed.encodedPath.isEmpty() || parsed.encodedPath == "/") return false
    return parsed.host.lowercase(Locale.ROOT) in hosts
}

/** Whether the URL's path names an animated image format this app renders. */
internal fun isAnimatedImagePath(url: String): Boolean {
    val parsed = url.toHttpUrlOrNull() ?: return false
    val path = parsed.encodedPath.lowercase(Locale.ROOT)
    return path.endsWith(".gif") || path.endsWith(".webp") || path.endsWith(".apng")
}

/**
 * Whether [url] is a valid media URL for [provider].
 *
 * [allowStill] is only for a grid thumbnail - Safebooru's preview is a JPEG and
 * is never the embed. Attachments and comment embeds pass the default, so a
 * provider that answers a still image where a GIF was asked for loses the row
 * instead of posting a frozen frame.
 */
internal fun isGifProviderMediaUrl(
    provider: GifProvider,
    url: String,
    allowStill: Boolean = false
): Boolean {
    if (provider == GifProvider.KLIPY) {
        return if (allowStill) {
            isApprovedHttpsHostUrl(url, KLIPY_MEDIA_HOSTS)
        } else {
            isKlipyMediaUrl(url)
        }
    }
    if (!isApprovedHttpsHostUrl(url, mediaHostsForGifProvider(provider))) return false
    return allowStill || isAnimatedImagePath(url)
}

/** Whether [url] is a media URL for any GIF provider the app renders. */
internal fun isAnyGifProviderMediaUrl(url: String): Boolean =
    GifProvider.entries.any { provider -> isGifProviderMediaUrl(provider, url, allowStill = true) }

/** Whether [url] is the search endpoint host for [provider], not a redirect target. */
internal fun isGifProviderApiUrl(provider: GifProvider, url: String): Boolean {
    if (provider == GifProvider.KLIPY) return isKlipyApiUrl(url)
    return isApprovedHttpsHostUrl(url, setOf(apiHostForGifProvider(provider)))
}

/** A client copy that never follows a search redirect, so credentials stay on the provider host. */
internal fun OkHttpClient.withoutRedirects(): OkHttpClient = newBuilder()
    .followRedirects(false)
    .followSslRedirects(false)
    .build()

/** Whether a response Content-Type is JSON (parameters allowed; absent is tolerated). */
internal fun isJsonContentType(header: String?): Boolean {
    val normalized = header
        ?.substringBefore(';')
        ?.trim()
        ?.lowercase(Locale.ROOT)
        ?: return true
    if (normalized.isEmpty()) return true
    return normalized == "application/json" || normalized.endsWith("+json")
}

/**
 * Stops a GIF-provider media redirect from crossing to a host the provider did not
 * document.
 *
 * This mirrors the search-client rule at the image layer. Coil uses a separate
 * OkHttp client with no AniList credentials, but a `302` on a provider CDN could
 * still turn an `<img>` in a comment into a request to an arbitrary host. OkHttp
 * follows redirects before an application interceptor sees the response, so only
 * a network interceptor can catch each hop; every other host (AniList covers,
 * profile art) passes through untouched. A redirect inside the same provider's
 * documented media hosts is allowed.
 */
internal object GifMediaSafetyInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val host = request.url.host.lowercase(Locale.ROOT)
        val provider = GifProvider.entries.firstOrNull {
            host in mediaHostsForGifProvider(it)
        } ?: return chain.proceed(request)
        if (!request.url.isHttps) {
            throw IOException("GIF provider media must be fetched over HTTPS.")
        }
        val response = chain.proceed(request)
        if (response.code !in 300..399) return response
        val location = response.header("Location")
        val target = location?.let { request.url.resolve(it) }
        if (target == null || !isGifProviderMediaUrl(provider, target.toString())) {
            response.close()
            throw IOException("GIF provider media redirected outside the approved ${provider.displayName} hosts.")
        }
        return response
    }
}
