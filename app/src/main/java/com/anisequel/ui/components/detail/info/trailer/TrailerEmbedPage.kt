package com.anisequel.ui.components.detail.info.trailer

import android.webkit.WebView
import com.anisequel.domain.trailer.TrailerResolver
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

/**
 * The origin the wrapper page is loaded under, and the one the player is told it
 * is embedded in.
 *
 * This must not be a YouTube host. The player identifies its embedder by the
 * page's origin, and a page whose origin is `https://www.youtube.com` is read as
 * YouTube embedding itself: every trailer came back as error 152, "This video is
 * unavailable", before a frame played. That was the whole trailer library, not one
 * bad id. The app id is a real `https://` origin, is unique to this caller, and is
 * the identifier Google documents for a WebView embed - `loadDataWithBaseURL`
 * turns it into the `Referer` header, which is the identification YouTube refuses
 * embeds without (error 153). The iframe itself still loads from
 * youtube-nocookie.com: the origin names the page, the host names the player, and
 * they are not supposed to be the same value here.
 */
internal const val NOVA_TRAILER_ORIGIN = "https://com.aistudio.anisequel.app"
internal const val NOVA_TRAILER_BASE_URL = "$NOVA_TRAILER_ORIGIN/"

private val NOVA_TRAILER_ORIGIN_QUERY: String =
    URLEncoder.encode(NOVA_TRAILER_ORIGIN, Charsets.UTF_8.name())

/**
 * The one wrapper page this app loads into a trailer WebView.
 *
 * The iframe is created by the document rather than by the API: the page starts
 * fetching the player while the API script is still on its way, and the API binds
 * to the existing element instead of rebuilding it. That ordering is what keeps a
 * cold open from spending the first seconds on a blank black frame.
 *
 * `playsinline=1` keeps the video inside the frame instead of handing it to the
 * system player. `controls=0` is deliberate: the app owns play, pause, mute, seek
 * and fullscreen below the frame, and leaving YouTube's controls on would put two
 * pause buttons a thumb's width apart. `fs=0` for the same reason - the app's
 * fullscreen is a Compose layout and must not be replaced by a second native
 * surface. There is no `autoplay=1`: the reader starts the trailer, and the
 * visible WebView means a programmatic play call lands on a view that can attach a
 * video plane.
 *
 * The id is validated, not escaped: it is an eleven-character ASCII token, none of
 * whose characters can close the attribute or the tag it is interpolated into.
 */
internal fun novaTrailerEmbedHtml(videoId: String): String {
    if (!TrailerResolver.isVideoId(videoId)) {
        // An empty document rather than an escaped string: the card only offers a
        // viewer for an id it just resolved, so this is the malformed case, and the
        // escape hatch in the viewer is where the reader goes next.
        return "<!doctype html><html><head><style>html,body{margin:0;background:#000}</style></head><body></body></html>"
    }

    return buildString {
        append("<!doctype html><html><head>")
        // The page knows the hosts it is about to need before it parses the
        // iframe, so a trailer that used to start on a cold DNS and TLS
        // handshake starts on the connection instead. `crossorigin` because the
        // requests are credential-less: without it the preconnect opens a pool
        // the player does not use.
        append("<link rel='preconnect' href='https://www.youtube-nocookie.com' crossorigin>")
        append("<link rel='preconnect' href='https://www.youtube.com' crossorigin>")
        append("<link rel='preconnect' href='https://i.ytimg.com' crossorigin>")
        append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1\">")
        append("<meta name=\"referrer\" content=\"strict-origin-when-cross-origin\">")
        append("<style>")
        append("html,body{margin:0;padding:0;background:#000;height:100%;overflow:hidden;}")
        append("iframe{display:block;width:100%;height:100%;border:0;}")
        append("</style></head><body>")
        append("<iframe id=\"p\" title=\"AniSequel trailer\" src=\"https://www.youtube-nocookie.com/embed/")
        append(videoId)
        append("?playsinline=1&rel=0&modestbranding=1&fs=0&controls=0&autoplay=0&mute=0")
        append("&enablejsapi=1&origin=")
        append(NOVA_TRAILER_ORIGIN_QUERY)
        // The widget referrer is the same origin by definition; the embed API
        // takes it separately, and it is the value the player uses for
        // attribution when the page is not a public site.
        append("&widget_referrer=")
        append(NOVA_TRAILER_ORIGIN_QUERY)
        append("\"")
        // `strict-origin-when-cross-origin` is the policy YouTube documents and
        // the one a browser sends by default. It still sends only the origin
        // cross-origin, which is all YouTube needs.
        append(" referrerpolicy=\"strict-origin-when-cross-origin\"")
        append(" allow=\"autoplay; encrypted-media; picture-in-picture\"")
        append(" frameborder=\"0\"></iframe>")
        append("<script>")
        append(NOVA_TRAILER_WRAPPER_JS)
        append("</script>")
        append("</body></html>")
    }
}

/**
 * The script that turns the frame into something the app can command.
 *
 * Three things are load-bearing:
 *
 * - **`onReady` reports the duration but does not play.** The transport is only
 *   unlocked by the IFrame API's own ready event, not by the wrapper document
 *   existing. Starting here would also start playback before the reader asked for
 *   it, which the app deliberately does not do.
 * - **Every command is guarded.** A command can arrive between the document
 *   existing and the player existing, and an exception there would be a console
 *   error in a page nobody is reading.
 * - **`snapshot()` returns a JSON array.** `evaluateJavascript` serialises its
 *   result, so an array arrives as `[position, duration, state, muted]` with
 *   nothing to unescape. A string would arrive double-quoted and escaped.
 *
 * The API script is inserted with an `onerror` hook: a network that refuses
 * `youtube.com/iframe_api` used to leave the spinner running until the failure
 * watchdog. Here it is a reported failure.
 */
private val NOVA_TRAILER_WRAPPER_JS = """
(function () {
"use strict";
var player = null;
var ready = false;
function say(line) { try { console.log(line); } catch (e) {} }
function report(kind, value) { say("anisequel:trailer-" + kind + ":" + value); }
function state() { try { return player ? (player.getPlayerState() | 0) : -1; } catch (e) { return -1; } }
function duration() { try { return player ? (player.getDuration() || 0) : 0; } catch (e) { return 0; } }
function now() { try { return player ? (player.getCurrentTime() || 0) : 0; } catch (e) { return 0; } }
function muted() { try { return player ? !!player.isMuted() : false; } catch (e) { return false; } }
function seek(seconds) {
  try {
    if (!player || !isFinite(seconds)) { return; }
    var end = duration();
    var target = Math.max(0, seconds);
    if (end > 0) { target = Math.min(end, target); }
    player.seekTo(target, true);
  } catch (e) {}
}
window.anisequelTrailer = {
  player: null,
  play: function () { try { if (player) { player.playVideo(); } } catch (e) {} },
  pause: function () { try { if (player) { player.pauseVideo(); } } catch (e) {} },
  toggle: function () {
    try {
      if (!player) { return; }
      if (state() === 1) { player.pauseVideo(); } else { player.playVideo(); }
    } catch (e) {}
  },
  toggleMute: function () {
    try {
      if (!player) { return; }
      if (player.isMuted()) { player.unMute(); } else { player.mute(); }
    } catch (e) {}
  },
  seekTo: function (seconds) { seek(seconds); },
  seekBy: function (offset) { seek(now() + offset); },
  snapshot: function () {
    var position = now();
    var end = duration();
    if (!isFinite(position)) { position = 0; }
    if (!isFinite(end)) { end = 0; }
    return [position, end, state(), muted()];
  }
};
window.onYouTubeIframeAPIReady = function () {
  if (!window.YT || !window.YT.Player) { report("error", -2); return; }
  if (window.__anisequelPlayerCreated) { return; }
  window.__anisequelPlayerCreated = true;
  try {
    new YT.Player("p", {
      events: {
        onReady: function (event) {
          if (ready) { return; }
          ready = true;
          player = event.target;
          window.anisequelTrailer.player = player;
          report("ready", duration());
        },
        onStateChange: function (event) { report("state", event.data); },
        onError: function (event) { report("error", event.data); }
      }
    });
  } catch (e) { report("error", -2); }
};
var api = document.createElement("script");
api.src = "https://www.youtube.com/iframe_api";
api.onerror = function () { report("error", -2); };
var first = document.getElementsByTagName("script")[0];
first.parentNode.insertBefore(api, first);
})();
""".trimIndent()

/** The hosts the player frame is allowed to load. */
private val NOVA_TRAILER_HOSTS = setOf(
    "youtube.com",
    "youtube-nocookie.com",
    "ytimg.com",
    "googlevideo.com"
)

/**
 * Whether [url] belongs to the embed rather than to the web at large.
 *
 * The host is matched through `URI`, not string slicing, so a port or a lookalike
 * hostname cannot pass. Matching the authority whole meant
 * `https://www.youtube.com:443/embed/x` read as the host `youtube.com:443`, which is
 * not YouTube by this rule - so a navigation the player needed was handed to a
 * browser mid-playback. User-info does not change the host `URI` reports: a
 * `youtube.com@evil.example` page is `evil.example`, and a `user@youtube.com` page is
 * still YouTube, so it belongs to the player. The dot is anchored on both ends:
 * `youtube.com.example.net` is not YouTube, and neither is `notyoutube.com`.
 */
internal fun isNovaTrailerHost(url: String): Boolean {
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    val host = uri.host?.lowercase(Locale.ROOT) ?: return false
    return NOVA_TRAILER_HOSTS.any { host == it || host.endsWith(".$it") }
}

/**
 * Whether [url] is a page worth handing to another app: an `http(s)` document.
 *
 * Everything else a player navigates to is its own scaffolding - `about:blank` for
 * an ad slot, `data:` or `blob:` for a measurement frame. Those used to reach the
 * shared opener too, so each one wrote its URL onto the reader's clipboard and
 * showed the "nothing here can open that link" toast - about a link no reader chose,
 * while the trailer was still playing.
 */
internal fun isNovaTrailerWebUrl(url: String): Boolean {
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    return uri.scheme.equals("https", ignoreCase = true) ||
        uri.scheme.equals("http", ignoreCase = true)
}

/**
 * Whether [url] is YouTube's watch page rather than the player's own document.
 *
 * The player only ever lives at `youtube(-nocookie).com/embed/...`; the watch page
 * is what a link resolves to. It is a separate question from [staysInNovaTrailer]'s
 * frame test because the reported link is a `target=\"_blank\"` one: this view has
 * no popup window, so the navigation arrives *inside the iframe* - a subframe by
 * `isForMainFrame` - and the frame rule alone would follow it, putting the watch
 * page in the 16:9 hole.
 */
internal fun isNovaTrailerWatchPage(url: String): Boolean {
    if (!isNovaTrailerHost(url)) return false
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
    return segments.size == 1 && segments[0].equals("watch", ignoreCase = true)
}

/**
 * Whether a navigation belongs to the player and may stay inside its `WebView`.
 *
 * It has to be the player's own document: a **subframe**, on YouTube's hosts, that
 * is not the watch page. Each of those three conditions is a way this went wrong.
 * A subframe is the player itself - its error card, a consent interstitial, the
 * IFrame API's own pages. A main frame is somewhere the reader chose to go;
 * following one replaced the video with the watch page inside a 16:9 hole with no
 * back button. A subframe watch page is that same choice arriving one layer lower,
 * because the button is a `target=\"_blank\"` link and this view has no popup.
 */
internal fun staysInNovaTrailer(url: String, isForMainFrame: Boolean): Boolean =
    !isForMainFrame && isNovaTrailerHost(url) && !isNovaTrailerWatchPage(url)

/** The page's handle, mirrored in the script above. */
private const val NOVA_TRAILER_HANDLE = "window.anisequelTrailer"

/**
 * A command is guarded because it can arrive before the page has a player: the
 * close runs on the frame the reader taps it, a lifecycle stop can follow the
 * activity straight into the background, and either can land while the document is
 * still empty. `evaluateJavascript` against an empty document has nothing to call,
 * and the throw it raises is a console error in a page nobody is reading.
 */
internal fun novaTrailerCall(call: String): String = "if($NOVA_TRAILER_HANDLE){$NOVA_TRAILER_HANDLE.$call}"

/** The close and a lifecycle stop both ask for this, and neither wants a toggle. */
internal val NOVA_TRAILER_PAUSE_JS: String = novaTrailerCall("pause()")

private val NOVA_TRAILER_PLAY_JS: String = novaTrailerCall("play()")
private val NOVA_TRAILER_TOGGLE_JS: String = novaTrailerCall("toggle()")
private val NOVA_TRAILER_TOGGLE_MUTE_JS: String = novaTrailerCall("toggleMute()")
private val NOVA_TRAILER_SNAPSHOT_JS: String = novaTrailerCall("snapshot()")

/** Runs one guarded command. A destroyed WebView cannot evaluate at all, hence the wrap. */
private fun sendNovaTrailerCommand(player: WebView, script: String) {
    runCatching { player.evaluateJavascript(script, null) }
}

internal fun playNovaTrailer(player: WebView) = sendNovaTrailerCommand(player, NOVA_TRAILER_PLAY_JS)

internal fun pauseNovaTrailer(player: WebView) = sendNovaTrailerCommand(player, NOVA_TRAILER_PAUSE_JS)

internal fun toggleNovaTrailer(player: WebView) = sendNovaTrailerCommand(player, NOVA_TRAILER_TOGGLE_JS)

internal fun toggleMuteNovaTrailer(player: WebView) =
    sendNovaTrailerCommand(player, NOVA_TRAILER_TOGGLE_MUTE_JS)

/** Seeks to an absolute second. The page clamps to the video's own duration. */
internal fun seekNovaTrailer(player: WebView, seconds: Float) {
    if (!seconds.isFinite()) return
    val value = String.format(Locale.US, "%.3f", seconds.coerceAtLeast(0f))
    sendNovaTrailerCommand(player, novaTrailerCall("seekTo($value)"))
}

/**
 * Asks the page where playback is, and hands the answer back if there is one.
 *
 * The callback runs on the main thread after the document has evaluated the script,
 * so a closed viewer simply never receives it. A page with no player answers
 * `[0,0,-1,false]` and the parser passes that on; the reducer ignores a negative
 * position.
 */
internal fun readNovaTrailerSnapshot(
    player: WebView,
    onSnapshot: (NovaTrailerSnapshot) -> Unit
) {
    runCatching {
        player.evaluateJavascript(NOVA_TRAILER_SNAPSHOT_JS) { raw ->
            parseNovaTrailerSnapshot(raw)?.let(onSnapshot)
        }
    }
}

