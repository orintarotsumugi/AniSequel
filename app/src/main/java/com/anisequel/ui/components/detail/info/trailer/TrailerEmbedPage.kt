package com.anisequel.ui.components.detail.info.trailer

import android.webkit.WebView
import com.anisequel.domain.trailer.TrailerResolver
import java.net.URI
import java.util.Locale

/*
 * Ported from Dantotsu `ani.dantotsu.media.TrailerBannerHelper` (commit ce43dee),
 * © the Dantotsu contributors, licensed under the Unabandon Public License 1.0
 * (GPLv3 plus the public-source requirement). Reused with the author's permission;
 * see THIRD-PARTY-NOTICES.md. The comments that are Dantotsu's own - the fill-crop
 * wrapper, the 10-second fallback, the loop - are kept with the code they explain.
 *
 * Kept from AniSequel: the app-owned origin below, the navigation policy, and the
 * transport commands AniSequel's bar needs and Dantotsu's banner did not.
 */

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
 * embeds without (error 153). The player itself still loads from
 * youtube-nocookie.com: the origin names the page, the host names the player, and
 * they are not supposed to be the same value here.
 *
 * This is the one place the port deliberately differs from Dantotsu, which loads
 * this same document `withBaseURL("https://www.youtube-nocookie.com")`. That base
 * URL is the error-152 failure above, reproduced and recorded in this app's own
 * history at 2.8.4, so the page is kept and only its origin is changed.
 */
internal const val NOVA_TRAILER_ORIGIN = "https://com.aistudio.anisequel.app"
internal const val NOVA_TRAILER_BASE_URL = "$NOVA_TRAILER_ORIGIN/"

/**
 * Dantotsu's player document, adapted to this app's frame and transport.
 *
 * The frame is filled rather than letterboxed: `#player` covers the viewport with
 * a 16:9 box and is then over-scanned by 12%, so a 16:9 embed that YouTube renders
 * with its own bars still covers the Compose frame edge to edge instead of showing
 * black bands inside a black surface. That crop used to be a CSS
 * `transform: translate(-50%,-50%) scale(1.12)` on the absolutely positioned
 * iframe, and a transform on this frame is a compositing layer: the page reported
 * ready, the sound ran, and the video plane never attached, which is the black
 * picture this player is supposed to have removed. The crop is measured in
 * [NOVA_TRAILER_LAYOUT_SCRIPT] now - width, height and a centred offset, no
 * transform - so there is no layer for Chromium to lose the picture on.
 * `pointer-events: none` is what makes the over-scan safe: the document is a
 * screen, not a control surface, and every tap belongs to the app's transport
 * below it.
 *
 * The player is created by the IFrame API rather than as an `<iframe>` element:
 * that is how Dantotsu builds it, and it is why the three events the app acts on
 * arrive on one object instead of through a frame this app cannot reach.
 *
 * `onReady` mutes and starts the trailer on its own. That is the ported lifecycle:
 * a trailer banner that waits to be unmuted is a banner showing a frozen poster,
 * and browsers refuse an unmuted autoplay anyway. The app's mute button is the way
 * out, and the first snapshot brings the page's real mute flag back.
 *
 * `loop: 1` on its own does not loop a single video - YouTube only honours it with
 * a `playlist` - so the id is passed twice, and the state-0 replay a layer up is the
 * belt to that braces. Dantotsu calls it a seamless Netflix-style loop, and both
 * halves are needed to get one.
 *
 * `onError` carries `e.data` through `|| 0` because the API is not obliged to name an
 * error code on every path: a missing code reaches the bridge as 0, which the failure
 * panel already reads as its generic sentence, instead of crossing into Kotlin as an
 * argument the interface cannot convert.
 *
 * The one addition is [novaTrailerCommand]: AniSequel's transport has a seek bar,
 * a -10s/+10s pair and a toggle, and Dantotsu's banner only ever needed
 * play/pause/mute. The command function grew optional arguments and the document
 * grew `__trailerSnapshot` so the slider can read a position; the player setup
 * itself is Dantotsu's.
 *
 * The id is validated by [TrailerResolver.isVideoId] before it is interpolated,
 * and stripped of anything else: it is an eleven-character ASCII token, none of
 * whose characters can close the attribute or the script tag it lands in.
 */
internal fun novaTrailerEmbedHtml(videoId: String): String {
    if (!TrailerResolver.isVideoId(videoId)) {
        // An empty document rather than an escaped string: the card only offers a
        // viewer for an id it just resolved, so this is the malformed case, and the
        // escape hatch in the viewer is where the reader goes next.
        return "<!doctype html><html><head><style>html,body{margin:0;background:#000}</style></head><body></body></html>"
    }

    val safeId = videoId.replace(Regex("[^a-zA-Z0-9_-]"), "")
    return """
<!DOCTYPE html>
<html>
<head>
  <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no">
  <style>
    * { margin: 0; padding: 0; box-sizing: border-box; }
    html, body { width: 100%; height: 100%; background: #000; overflow: hidden; }
    .wrap { position: relative; width: 100%; height: 100%; overflow: hidden; }
    #player, .wrap iframe {
      position: absolute;
      top: 0; left: 0;
      width: 100%; height: 100%;
      border: 0;
      pointer-events: none;
    }
  </style>
</head>
<body>
  <div class="wrap"><div id="player"></div></div>
  <script src="https://www.youtube.com/iframe_api"></script>
  <script>
    $NOVA_TRAILER_LAYOUT_SCRIPT
    var player = null;
    window.__trailerCmd = function (fn, arg, arg2) {
      try {
        if (!player) { return; }
        if (fn === 'toggle') {
          // 1 is playing and 3 is buffering. The app's state machine counts both as
          // playing, so it draws the pause glyph for both - a toggle that paused
          // only on 1 turned that glyph into a no-op during a stall, which is the
          // one moment a reader reaches for it.
          var state = player.getPlayerState() | 0;
          if (state === 1 || state === 3) { player.pauseVideo(); } else { player.playVideo(); }
          return;
        }
        if (fn === 'toggleMute') {
          if (player.isMuted()) { player.unMute(); } else { player.mute(); }
          return;
        }
        if (fn === 'seekTo') {
          player.seekTo(Math.max(0, arg), arg2 === true);
          return;
        }
        if (typeof player[fn] === 'function') { player[fn](arg, arg2); }
      } catch (e) {}
    };
    window.__trailerSnapshot = function () {
      try {
        if (!player) { return [0, 0, -1, false]; }
        return [
          player.getCurrentTime() || 0,
          player.getDuration() || 0,
          player.getPlayerState() | 0,
          !!player.isMuted()
        ];
      } catch (e) { return [0, 0, -1, false]; }
    };
    function onYouTubeIframeAPIReady() {
      try {
        player = new YT.Player('player', {
          host: 'https://www.youtube-nocookie.com',
          videoId: '$safeId',
          playerVars: {
            autoplay: 1,
            mute: 1,
            controls: 0,
            playsinline: 1,
            rel: 0,
            modestbranding: 1,
            iv_load_policy: 3,
            loop: 1,
            playlist: '$safeId'
          },
          events: {
            onReady: function (e) {
              try {
                player = e.target;
                // The API has just replaced the #player div with its iframe, so
                // the box measured while the document parsed has to be applied to
                // the element that actually holds the video.
                layoutTrailerPlayer();
                e.target.mute();
                e.target.playVideo();
                TrailerBridge.onReady(e.target.getDuration() || 0);
              } catch (err) { TrailerBridge.onError(-2); }
            },
            onStateChange: function (e) { TrailerBridge.onStateChanged(e.data); },
            onError: function (e) { TrailerBridge.onError((e && e.data) || 0); }
          }
        });
      } catch (e) { TrailerBridge.onError(-2); }
    }
    setTimeout(function () {
      if (!player) { TrailerBridge.onError(-2); }
    }, 10000);
  </script>
</body>
</html>
""".trimIndent()
}

/**
 * Fills the frame by measuring the player's box, never by transforming it.
 *
 * This is the fill-crop Dantotsu's page did with `translate(-50%,-50%)
 * scale(1.12)` on the iframe. On this cross-origin frame a transform is a
 * compositing layer, and the failure that produces is the one NOTES.md records:
 * the IFrame API reports ready, the audio starts, and the video plane never
 * attaches - a black picture with working sound. The crop is kept because it is
 * what hides YouTube's own letterbox bars inside a 16:9 hole, but it is plain
 * arithmetic on the element now: cover the viewport with a 16:9 rectangle, add
 * the same 12%, and centre it with `left`/`top`.
 *
 * `onReady` calls it again because the API replaces the `#player` div with its
 * iframe, and the replacement does not inherit the div's inline box. The resize
 * listener does the same for a rotation or a fullscreen toggle, both of which
 * change the viewport this document is given.
 */
internal val NOVA_TRAILER_LAYOUT_SCRIPT: String = """
    var TRAILER_BLEED = 1.12;
    function layoutTrailerPlayer() {
      var el = document.querySelector('.wrap iframe') || document.getElementById('player');
      if (!el) { return; }
      var w = window.innerWidth || 0;
      var h = window.innerHeight || 0;
      if (w <= 0 || h <= 0) { return; }
      // Cover: whichever of the width- and height-limited 16:9 boxes is larger.
      var width = Math.max(w, h * 16 / 9) * TRAILER_BLEED;
      var height = Math.max(h, w * 9 / 16) * TRAILER_BLEED;
      el.style.width = width + 'px';
      el.style.height = height + 'px';
      el.style.left = ((w - width) / 2) + 'px';
      el.style.top = ((h - height) / 2) + 'px';
      el.style.pointerEvents = 'none';
    }
    window.addEventListener('resize', layoutTrailerPlayer);
    layoutTrailerPlayer();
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

/**
 * Dantotsu's command entry point: the page's own `window.__trailerCmd`, called by
 * name so the app never has to know which methods the IFrame API exposes.
 *
 * Guarded because a command can arrive before the page has a player: the close runs
 * on the frame the reader taps it, a lifecycle stop can follow the activity straight
 * into the background, and either can land while the document is still empty.
 * `evaluateJavascript` against an empty document has nothing to call, and the throw
 * it raises is a console error in a page nobody is reading.
 */
internal fun novaTrailerCommand(arguments: String): String =
    "if(window.__trailerCmd){window.__trailerCmd($arguments)}"

/** The close and a lifecycle stop both ask for this, and neither wants a toggle. */
internal val NOVA_TRAILER_PAUSE_JS: String = novaTrailerCommand("'pauseVideo'")

private val NOVA_TRAILER_PLAY_JS: String = novaTrailerCommand("'playVideo'")
private val NOVA_TRAILER_TOGGLE_JS: String = novaTrailerCommand("'toggle'")
private val NOVA_TRAILER_TOGGLE_MUTE_JS: String = novaTrailerCommand("'toggleMute'")

/** The page's only reading of itself; four values, parsed by the reducer's own reader. */
private val NOVA_TRAILER_SNAPSHOT_JS: String =
    "if(window.__trailerSnapshot){window.__trailerSnapshot()}"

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
    sendNovaTrailerCommand(player, novaTrailerCommand("'seekTo',$value,true"))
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
