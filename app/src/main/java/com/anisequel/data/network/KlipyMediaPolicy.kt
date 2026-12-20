/*
 * Adapted from Dantotsu (https://github.com/itsmechinmoy/Dantotsu) by
 * itsmechinmoy (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-20: split KLIPY host/API validation out of the shared
 * policy; retained the documented static hosts and HTTPS-only checks; added
 * redirect refusal, credential-safe diagnostics, typed failures and animated-
 * only media paths.
 */

package com.anisequel.data.network

import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * The URL rules KLIPY's media responses are held to.
 *
 * ## Why this is a separate, pure file
 *
 * KLIPY documents three media hosts (`static.klipy.com`, `static1.klipy.com`
 * and `static2.klipy.com`) and returns the URLs it wants rendered. The renderer
 * must keep those strings byte-for-byte - re-hosting or independently caching
 * KLIPY media is not permitted without written approval, and rewriting a host is
 * a different URL as far as the provider is concerned. At the same time a
 * response URL is untrusted input: a typo, a compromised row or a redirect that
 * points somewhere else must not turn an `<img>` in a comment into a request to
 * an arbitrary host.
 *
 * The checks therefore validate without normalising. A caller stores the
 * original string it was given; this file only answers "is this already an
 * HTTPS URL on one of the documented media hosts?".
 */
internal val KLIPY_MEDIA_HOSTS: Set<String> = setOf(
    "static.klipy.com",
    "static1.klipy.com",
    "static2.klipy.com"
)

internal const val KLIPY_API_HOST: String = "api.klipy.com"

/** A media URL is accepted only as an absolute HTTPS address on a documented host. */
internal fun isKlipyMediaUrl(url: String): Boolean {
    if (url.isEmpty()) return false
    if (url.any { it.isWhitespace() || it.isISOControl() }) return false
    if (!url.startsWith("https://", ignoreCase = true)) return false
    val parsed = url.toHttpUrlOrNull() ?: return false
    if (!parsed.isHttps) return false
    if (parsed.port != 443) return false
    if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
    if (parsed.encodedPath.isEmpty() || parsed.encodedPath == "/") return false
    val host = parsed.host.lowercase(Locale.ROOT)
    // Animated files only. A KLIPY row can also carry JPEG and MP4 renditions;
    // accepting any path let a still or video URL pass as a comment embed, which
    // is the one thing every other GIF provider's policy already rejects. The
    // host and path checks stay separate from the extension check so a still
    // rendition is still recognisable to the cache policy via the allowStill path.
    return host in KLIPY_MEDIA_HOSTS && isAnimatedImagePath(url)
}

/**
 * Whether a response value is a root-relative path such as `/media/a.gif`.
 *
 * The API's documented responses use absolute URLs; a root-relative value is
 * deliberately *not* resolved against a guessed host. Resolving it would invent
 * a host and could silently turn a malformed row into a URL the provider never
 * served. Callers drop such rows and report the omission instead.
 */
internal fun isKlipyRootRelativeUrl(url: String): Boolean =
    url.startsWith("/") && !url.startsWith("//")

/** The search endpoint itself, and the only host its response may come from. */
internal fun isKlipyApiUrl(url: String): Boolean {
    if (url.any { it.isWhitespace() || it.isISOControl() }) return false
    if (!url.startsWith("https://", ignoreCase = true)) return false
    val parsed = url.toHttpUrlOrNull() ?: return false
    if (!parsed.isHttps) return false
    if (parsed.port != 443) return false
    if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
    return parsed.host.lowercase(Locale.ROOT) == KLIPY_API_HOST
}

/**
 * A diagnostics line that is safe to attach to a failure report.
 *
 * It deliberately carries no key, path segment, query string or Authorization
 * header: a KLIPY key lives in the URL path, so printing the request URL would
 * leak the credential into logs and crash reports. Only the status, content
 * type and host are useful for telling a bad key from an HTML error page.
 */
internal fun klipyDiagnostic(
    statusCode: Int?,
    contentType: String?,
    host: String?
): String = buildString {
    append("KLIPY diagnostic: status=")
    append(statusCode?.toString() ?: "none")
    append(", contentType=")
    append(contentType?.substringBefore(';')?.trim()?.takeIf { it.isNotEmpty() } ?: "none")
    append(", host=")
    append(host?.takeIf { it.isNotEmpty() } ?: "none")
}

/** Why a KLIPY search failed, in a type the picker and tests can distinguish. */
enum class KlipyFailureKind {
    EmptyKey,
    RejectedKey,
    RateLimited,
    HttpError,
    UnreadableResponse,
    Refused,
    UnexpectedContentType,
    UnsafeRedirect,
    Network
}

/**
 * A KLIPY failure with a machine-readable kind, a reader sentence, and a
 * diagnostics line that never contains the key or the query.
 *
 * [diagnostic] is for debug logs and bug reports: the key lives in the request
 * path, so the diagnostic records only the HTTP status, content type and host.
 */
class KlipySearchFailure(
    val kind: KlipyFailureKind,
    message: String,
    val diagnostic: String? = null
) : GifSearchFailure(message)
