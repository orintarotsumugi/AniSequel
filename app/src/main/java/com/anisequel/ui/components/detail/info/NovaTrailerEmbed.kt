package com.anisequel.ui.components.detail.info

import android.content.Context
import android.graphics.Color as AndroidColor
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.FrameLayout
import android.webkit.ConsoleMessage
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogWindowProvider
import com.anisequel.ui.components.openExternalUrlOrCopy
import com.anisequel.ui.theme.LocalImmersiveMode
import com.anisequel.ui.theme.applyImmersiveMode
import java.util.Locale

/**
 * The player view, and the one place that decides when it may be seen.
 *
 * ## Why a WebView and not a native player
 *
 * AniList hands the app a YouTube **id**, not a stream. The YouTube Android Player API
 * that used to play one was withdrawn, and what is left is either YouTube's own embed (a
 * web page) or a stream extractor - a dependency whose whole job is to break when YouTube
 * changes, fetching content the API did not license this app to serve. The embed is the
 * same answer the rest of the app already gives for a live SVG card: the one leaf of
 * Chromium that does the job nothing else can, contained. It is also why this is the one
 * `WebView` in the app with JavaScript enabled: the player *is* a web app, and without
 * scripting the embed is a black rectangle. Everything a document could do with that is
 * closed off instead - the page is a fixed wrapper holding one player, the only hosts it
 * may load are YouTube's, and a navigation that is not the player's own pages is
 * cancelled here.
 *
 * ## Why visibility changes, not alpha
 *
 * A `WebView` is a real Android view in Compose's interop layer. Applying alpha or
 * scale compositing around its video surface can leave audio and player chrome
 * visible while the video plane is black. The view therefore stays fully opaque and
 * switches visibility discretely: it starts `INVISIBLE` and becomes `VISIBLE` only
 * when there is a first image to show - YouTube's poster, or the player's own state -
 * or when the reveal watchdog decides a slow load has to show something. The Compose
 * loading ring sits above it only while it is invisible, rather than trying to fade
 * through a native video surface. Playback is requested only after that switch: the
 * embed loads without `autoplay=1`, and the factory sends `playVideo()` on the frame
 * after the view is shown, so the page is never asked to play into a hidden WebView. The
 * view is also left on the platform's default layer; see the layer comment below.
 *
 * ## The protocol: console in, script out
 *
 * Events come *out* of the page as console lines, because a `JavascriptInterface` is a
 * callable surface exposed to a frame this app does not control, and all this needs is
 * for one string to arrive. Commands and readings go *in* through
 * `evaluateJavascript`, which is a one-shot call the page cannot reach back through.
 *
 * `snapshot()` returns `[position, duration, state]` as a JSON array
 * (`evaluateJavascript` hands back the value serialised, and an array needs no
 * un-escaping; a string would arrive double-quoted and escaped) and the viewer polls it
 * while playing.
 *
 * ## What was wrong before this version
 *
 * The page used to be a wrapper document holding a plain `<iframe>`, and the IFrame API
 * was pointed at that iframe by id. That cannot work: the API refuses to attach to a
 * frame that lives on another origin (`youtube-nocookie.com`), so `onReady` never fired.
 * Every trailer therefore sat on the spinner until the reveal watchdog showed an
 * INVISIBLE view - a black, silent frame - and the failure watchdog then replaced it with
 * "YouTube did not answer in time". Nothing about the id, the network or the origin was
 * at fault; the player and the page speaking to it were never in the same frame. The
 * document now lets the IFrame API *create* the player, which is the only supported way
 * for a page this app wrote to command a YouTube player: see [novaTrailerEmbedHtml].
 */
@Suppress("SetJavaScriptEnabled", "OVERRIDE_DEPRECATION")
internal fun createNovaTrailerPlayer(
    context: Context,
    html: String,
    isDismissing: () -> Boolean,
    onReveal: () -> Unit,
    onEngineReady: () -> Unit,
    onSignal: (NovaTrailerSignal) -> Unit
): WebView {
    val webView = WebView(context)
    var revealed = false
    // The player exists, so playback may be asked for. That is not the same as having
    // a picture - the `Still` signal is - and the reveal does not wait for either.
    var ready = false
    // Swap the view to VISIBLE, which is the only reveal this file performs.
    //
    // This is not tied to anything the page says: every signal, and the reveal
    // watchdog, arrives *after* the view has been laid out and attached, which is what
    // `loadWhenShown` waited for, so the page is already being drawn inside an
    // INVISIBLE view. Hiding it until the page talks, and giving up on a page that is
    // slow to talk, is what put a spinner over a playing video; the ring now covers only
    // the moment before the first paint, and the picture is whatever Chromium has in
    // the view. (The old reveal was gated on `isShown`, which is false for an INVISIBLE
    // view - so the reveal could never have happened.) `alpha` is untouched: the view is
    // opaque, only its visibility changes.
    val showPlayer: () -> Unit = {
        if (!revealed && !isDismissing()) {
            revealed = true
            webView.visibility = View.VISIBLE
            onReveal()
        }
    }
    // Everything the page says is dropped once the window is on its way out: a state
    // change arriving mid-fade would repaint a panel the reader has already closed.
    val deliver: (NovaTrailerSignal) -> Unit = { signal ->
        when (signal) {
            is NovaTrailerSignal.Ready -> {
                ready = true
                onEngineReady()
                showPlayer()
                // Playback is asked for only after the switch above, on the frame that
                // carries it: starting the player while the WebView is still INVISIBLE
                // is the ordering this file exists to avoid - Chromium has no visible
                // view to attach the video surface to, so the page can run its audio
                // with no picture. The page has no `autoplay=1`, and its `onReady` does
                // not call `playVideo()`; this is the only place playback starts.
                webView.postOnAnimation {
                    if (!isDismissing()) playNovaTrailer(webView)
                }
            }
            // YouTube's own UI is in the frame, so there is something to look at even
            // before onReady: a refused video's error card, a consent prompt.
            is NovaTrailerSignal.StateChanged, NovaTrailerSignal.Still -> showPlayer()
            is NovaTrailerSignal.Failed -> Unit
        }
        if (!isDismissing()) onSignal(signal)
    }
    webView.apply {
        // Keep the native video surface opaque. The visibility switch above is the
        // only reveal mechanism; a fractional alpha can put the video through a
        // compositing layer and reproduce the audio-with-black-picture failure.
        alpha = 1f
        visibility = View.INVISIBLE
        setBackgroundColor(AndroidColor.BLACK)
        // The platform default layer, explicitly.
        //
        // This used to force LAYER_TYPE_HARDWARE for the same symptom: audio played,
        // the player chrome drew, and the picture stayed black. That layer did not
        // fix it - the picture is still black on WebView 159 beta with the layer in
        // place - and it is the configuration the current report is against. A
        // view-level hardware layer wraps Chromium's output in one render node,
        // while the video plane is composited on Chromium's own path; the page can
        // then draw normally with no video in it. Software is not the fallback: it
        // cannot hold a video surface at all, which is the same symptom from the
        // other side.
        //
        // Do not force a layer here again without a device trace that names the
        // missing layer: the platform default is the path Chromium's compositor is
        // tested on, and a layer workaround only moves the black rectangle to a
        // different WebView version. `NovaTrailerViewerTest` pins this configuration.
        setLayerType(View.LAYER_TYPE_NONE, null)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.loadsImagesAutomatically = true
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.mediaPlaybackRequiresUserGesture = false
        // Explicit, because the navigation rule depends on it: with no popup
        // window a `target="_blank"` link - which is what "Watch on YouTube" is -
        // is loaded in the frame that asked for it, so it reaches
        // `shouldOverrideUrlLoading` as a subframe navigation and the watch-page
        // check can send it out. With windows enabled and no `onCreateWindow`, the
        // same tap would do nothing at all.
        settings.setSupportMultipleWindows(false)
        settings.setSupportZoom(false)
        settings.builtInZoomControls = false
        settings.displayZoomControls = false
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        webChromeClient = NovaTrailerChromeClient(
            webView = this,
            onSignal = deliver
        )
        webViewClient = object : WebViewClient() {
            // There is deliberately no `onPageFinished` reveal: it fires for the
            // wrapper, i.e. for the HTML this app wrote, and not for the player.
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val target = request?.url?.toString()
                if (request != null && staysInNovaTrailer(target.orEmpty(), request.isForMainFrame)) {
                    return false
                }
                // Only a web page is worth opening elsewhere. The player's own
                // `about:blank` / `data:` frames are not links, and handing them to the
                // opener copied their URL to the clipboard and announced it.
                if (target != null && isNovaTrailerWebUrl(target)) {
                    openExternalUrlOrCopy(context, target)
                }
                return true
            }
            // A page that never arrives used to spin until the failure watchdog and then
            // blame YouTube for not answering. The main frame is the only frame read
            // here: the embed requests ads, posters and measurement beacons, and one of
            // those failing is not the trailer failing.
            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame != true || isDismissing()) return
                deliver(NovaTrailerSignal.Failed(NOVA_TRAILER_CODE_LOAD_FAILED))
            }

            override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse?
            ) {
                if (request?.isForMainFrame != true || isDismissing()) return
                deliver(NovaTrailerSignal.Failed(NOVA_TRAILER_CODE_LOAD_FAILED))
            }

            // Chromium killed the renderer under memory pressure. The view keeps its
            // last pixels while every script, including the wrapper's, is gone, so the
            // failure watchdog's 20 seconds would show a frozen frame. Returning true
            // also stops the platform terminating the whole app for it.
            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                if (!isDismissing()) {
                    deliver(NovaTrailerSignal.Failed(NOVA_TRAILER_CODE_RENDERER_GONE))
                }
                return true
            }
            // The deprecated `(WebView, String)` overload is gone rather
            // than suppressed: the platform stopped calling it in API 24
            // and `minSdk` is 31, so a second entry point to the same rule
            // could never fire.
        }
        // Not loaded here: a view built during composition has not been measured,
        // and this page's player is sized from the viewport - so a load that starts now
        // lays the wrapper out against a frame with no size, and YouTube's player takes
        // the picture's size from the frame it was given. It waits for a layout that has
        // one.
        //
        // The condition used to include `isShown`, which is false while the view is
        // INVISIBLE - so the page was never loaded until the reveal watchdog made it
        // visible *after* seven seconds, and on a device where the watchdog's reveal then
        // lost the race it was never loaded at all. An attached, laid-out view is all a
        // load needs; the visibility switch above gates *playback*, not the document.
        var loadPending = true
        fun loadWhenShown() {
            if (!loadPending || isDismissing()) return
            if (!webView.isAttachedToWindow) return
            if (webView.width <= 0 || webView.height <= 0) return
            loadPending = false
            webView.viewTreeObserver.removeLoadListener(loadListener)
            webView.loadDataWithBaseURL(
                NOVA_TRAILER_BASE_URL, html, "text/html", "UTF-8", null
            )
        }
        val loadListener = ViewTreeObserver.OnGlobalLayoutListener { loadWhenShown() }
        // A listener, not the nine-parameter `addOnLayoutChangeListener` lambda whose
        // argument list was easy to get wrong, and it is removed once the page is
        // loading so it cannot keep the view alive.
        viewTreeObserver.addOnGlobalLayoutListener(loadListener)
        post { loadWhenShown() }
    }
    // Two watchdogs, not one, because they answer different questions.
    //
    // The first is the last-resort reveal: a view whose page never says anything - no
    // WebView provider, a script the page declined to run - must stop being a spinner
    // eventually. Showing the surface at that point is right even on a slow network: the
    // reader sees YouTube's own loading state, or its error card, rather than a ring that
    // may be lying about what is happening.
    //
    // The second is the failure deadline. A player that never reports ready is a
    // player that will not play this video here, and the reader may only learn that from
    // the panel with a retry - a black frame and a spinner forever is the failure this
    // replaces. It is deliberately much later than the reveal, so a slow connection is
    // not mistaken for a broken one.
    val revealTimeout = Runnable { showPlayer() }
    val failureTimeout = Runnable {
        if (!ready && !isDismissing()) {
            onSignal(NovaTrailerSignal.Failed(NOVA_TRAILER_CODE_TIMEOUT))
        }
    }
    webView.postDelayed(revealTimeout, NOVA_TRAILER_REVEAL_TIMEOUT_MILLIS)
    webView.postDelayed(failureTimeout, NOVA_TRAILER_FAILURE_TIMEOUT_MILLIS)
    // A dialog can be closed before either fires, and releasing the player calls
    // `destroy()`. A callback still queued past that runs against a view the composition
    // has already thrown away, and holds the WebView - with the page it decoded and its
    // audio decoder - alive for the rest of the deadline. Removing them on detach is the
    // one hook that fires both for a close and for the rotation that recreates the dialog.
    webView.addOnAttachStateChangeListener(
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = Unit
            override fun onViewDetachedFromWindow(view: View) {
                view.removeCallbacks(revealTimeout)
                view.removeCallbacks(failureTimeout)
                view.removeOnAttachStateChangeListener(this)
            }
        }
    )
    return webView
}

/** Removes a global-layout listener, on a tree that may already have been torn down. */
private fun ViewTreeObserver.removeLoadListener(listener: ViewTreeObserver.OnGlobalLayoutListener) {
    if (isAlive) removeOnGlobalLayoutListener(listener)
}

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
 * turns it into the `Referer` header, which is the identification YouTube now
 * refuses embeds without (error 153). The player itself still loads from
 * youtube-nocookie.com: the origin names the *page*, the host names the *player*,
 * and they are not supposed to be the same value here.
 */
internal const val NOVA_TRAILER_ORIGIN = "https://com.aistudio.anisequel.app"
internal const val NOVA_TRAILER_BASE_URL = "$NOVA_TRAILER_ORIGIN/"

/**
 * The page's handle, and the script below that creates it. Both are names the page and
 * the app agree on; `NovaTrailerViewerTest` pins that agreement.
 */
internal const val NOVA_TRAILER_HANDLE = "window.anisequelTrailer"

/** The IFrame API reported that the player exists. Carries its duration. */
internal const val NOVA_TRAILER_READY_PREFIX = "anisequel:trailer-ready:"

/** Playback-state events forwarded from the IFrame API to Compose. */
private const val NOVA_TRAILER_STATE_PREFIX = "anisequel:trailer-state:"

/** The first frame, or the poster, is on screen. */
private const val NOVA_TRAILER_STILL_PREFIX = "anisequel:trailer-still:"

/**
 * A refusal: either the IFrame API's `onError` code, or one of the codes this app
 * raises for a player that never appeared or whose renderer was killed
 * ([NOVA_TRAILER_CODE_TIMEOUT], [NOVA_TRAILER_CODE_NO_PLAYER],
 * [NOVA_TRAILER_CODE_LOAD_FAILED], [NOVA_TRAILER_CODE_RENDERER_GONE]).
 *
 * Without this a refused video (101/150 owner blocked embeds, 100 removed, 153 a
 * missing referer) rendered YouTube's own "Video unavailable" card inside the 16:9
 * hole, with the controls live over it and no way out but the small link underneath.
 */
private const val NOVA_TRAILER_ERROR_PREFIX = "anisequel:trailer-error:"

/** The last-resort reveal: a player that never reports must not spin forever. */
private const val NOVA_TRAILER_REVEAL_TIMEOUT_MILLIS = 7000L

/** How long a player that never reports ready may stay in the loading state. */
private const val NOVA_TRAILER_FAILURE_TIMEOUT_MILLIS = 20000L

/**
 * One event from the wrapper page.
 *
 * A sealed type rather than three nullable fields on a lambda: the viewer has to react
 * to each of these differently - ready unlocks the clock, a first image reveals the
 * surface, a state change drives one glyph, a failure replaces the frame - and a bare
 * `(Int) -> Unit` with three callbacks is how the previous version ended up with five
 * `mutableStateOf` values that could disagree.
 *
 * State and picture are separate signals because they are separate facts. A player can
 * be playing while its iframe has not painted yet - readiness is not a picture - and it
 * can paint its poster while it is still unstarted, `-1` (nothing to drive, but
 * something to show). [Still] is YouTube's player saying it has its own UI up, which is
 * the first point in the page's life at which the frame is not black.
 */
internal sealed interface NovaTrailerSignal {
    /** The IFrame API's `onReady`. [durationSeconds] is 0 when the video has none. */
    data class Ready(val durationSeconds: Float) : NovaTrailerSignal

    /** `onStateChange`: -1 unstarted, 0 ended, 1 playing, 2 paused, 3 buffering, 5 cued. */
    data class StateChanged(val state: Int) : NovaTrailerSignal

    /** Something other than black is in the frame; the surface may be shown. */
    data object Still : NovaTrailerSignal

    /** `onError`, or one of this app's own codes. */
    data class Failed(val code: Int) : NovaTrailerSignal
}

/**
 * Reads one console line as a player event, or null for YouTube's own noise.
 *
 * Pure and separate from the [WebChromeClient] because this is the part that can be
 * wrong in ways a device would hide: a prefix that drifts, a payload that stops
 * parsing, a code that arrives as a float. The page and the viewer are on opposite
 * sides of a language boundary, and this is the only place that boundary is crossed.
 */
internal fun parseNovaTrailerSignal(message: String): NovaTrailerSignal? = when {
    message.startsWith(NOVA_TRAILER_READY_PREFIX) -> {
        // An empty payload is a real answer - the player exists but does not know its
        // duration yet - and the viewer can start on it. Anything else that does not
        // parse is not a signal: the `?: 0f` this used to end with turned a truncated
        // line or a page comment that happens to carry the prefix into "ready, zero
        // seconds long", which is a video that can only be replayed. `isFinite` for the
        // same reason: `"NaN".toFloatOrNull()` is NaN, not a null.
        val payload = message.removePrefix(NOVA_TRAILER_READY_PREFIX)
        val seconds = if (payload.isEmpty()) 0f else payload.toFloatOrNull()
        seconds?.takeIf { it.isFinite() }?.let { NovaTrailerSignal.Ready(it) }
    }
    message.startsWith(NOVA_TRAILER_STATE_PREFIX) -> message
        .removePrefix(NOVA_TRAILER_STATE_PREFIX)
        .toIntOrNull()
        ?.let { NovaTrailerSignal.StateChanged(it) }
    message.startsWith(NOVA_TRAILER_STILL_PREFIX) -> NovaTrailerSignal.Still
    message.startsWith(NOVA_TRAILER_ERROR_PREFIX) -> message
        .removePrefix(NOVA_TRAILER_ERROR_PREFIX)
        .toIntOrNull()
        ?.let { NovaTrailerSignal.Failed(it) }
    else -> null
}

/** One reading of the player: where it is, how long it is, what it is doing. */
internal data class NovaTrailerSnapshot(
    val positionSeconds: Float,
    val durationSeconds: Float,
    val state: Int
)

/**
 * Parses the JSON array `snapshot()` returns, or null when the page has no player yet.
 *
 * Hand-parsed rather than through `org.json`: the payload is three numbers this app
 * wrote, and a parser that accepts only that cannot be surprised by what a page
 * returns. `[-1,-1,-1]` is the page's "not ready" answer and reads as state -1.
 */
internal fun parseNovaTrailerSnapshot(raw: String?): NovaTrailerSnapshot? {
    val text = raw?.trim().orEmpty()
    if (!text.startsWith("[") || !text.endsWith("]")) return null
    val parts = text.substring(1, text.length - 1).split(',')
    if (parts.size != 3) return null
    val position = parts[0].trim().toFloatOrNull() ?: return null
    val duration = parts[1].trim().toFloatOrNull() ?: return null
    val state = parts[2].trim().toFloatOrNull()?.toInt() ?: return null
    // NaN and Infinity are valid Float conversions and not valid readings. A page that
    // answers with one would otherwise set the clock to a number no bar can draw.
    if (!position.isFinite() || !duration.isFinite()) return null
    return NovaTrailerSnapshot(position, duration, state)
}

/**
 * Every command is guarded, because every command can arrive before the page has a
 * player: the close runs on the frame the reader taps it, a lifecycle stop can follow
 * the activity straight into the background, and either can land while the document
 * is still empty. `evaluateJavascript` against an empty document has nothing to call,
 * and the throw it raises is a console error in a page nobody is reading.
 */
internal fun novaTrailerCall(call: String): String = "if($NOVA_TRAILER_HANDLE){$NOVA_TRAILER_HANDLE.$call}"

/** The close and a lifecycle stop both ask for this, and neither wants a toggle. */
internal val NOVA_TRAILER_PAUSE_JS: String = novaTrailerCall("pause()")

private val NOVA_TRAILER_PLAY_JS: String = novaTrailerCall("play()")
private val NOVA_TRAILER_TOGGLE_JS: String = novaTrailerCall("toggle()")
private val NOVA_TRAILER_SNAPSHOT_JS: String = novaTrailerCall("snapshot()")

/** Runs one guarded command. A destroyed `WebView` cannot evaluate at all, hence the wrap. */
private fun sendNovaTrailerCommand(player: WebView, script: String) {
    runCatching { player.evaluateJavascript(script, null) }
}

internal fun playNovaTrailer(player: WebView) = sendNovaTrailerCommand(player, NOVA_TRAILER_PLAY_JS)

/**
 * Stops the embed's playback, wherever it is and whatever state it is in.
 *
 * A pause, never a toggle: the player may already be paused (or paused by the system)
 * when this is called, and a toggle would start it in exactly that case.
 */
internal fun pauseNovaTrailer(player: WebView) =
    sendNovaTrailerCommand(player, NOVA_TRAILER_PAUSE_JS)

internal fun toggleNovaTrailer(player: WebView) =
    sendNovaTrailerCommand(player, NOVA_TRAILER_TOGGLE_JS)

/**
 * Seeks to an absolute second. The page clamps to the video's own duration.
 *
 * Locale-pinned, because this number is spliced into a script: a device whose decimal
 * separator is a comma would otherwise send `seekTo(12,5)`, which is a call with two
 * arguments to a page that takes one.
 */
internal fun seekNovaTrailer(player: WebView, seconds: Float) {
    if (!seconds.isFinite()) return
    val value = String.format(Locale.US, "%.3f", seconds.coerceAtLeast(0f))
    sendNovaTrailerCommand(player, novaTrailerCall("seekTo($value)"))
}

/**
 * Asks the page where playback is, and hands the answer back if there is an answer.
 *
 * The callback runs on the main thread after the document has evaluated the script, so
 * a closed viewer simply never receives it. A page with no player answers `[-1,-1,-1]`
 * and [parseNovaTrailerSnapshot] passes that on; the session ignores a negative position.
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

/**
 * Hosts YouTube's full-screen video surface in the *dialog's* window.
 *
 * YouTube hands a full-screen request to `onShowCustomView` as a view, and the view has
 * to be attached somewhere. It used to be attached to `webView.rootView` - the
 * WindowManager's DecorView, not the dialog's content - so the full-screen player
 * appeared in the activity's window, *behind* the viewer dialog: a black screen, or the
 * trailer still sitting on top of a full-screen video playing under it. A `Box` on the
 * dialog's content is above the dialog's scrim and inside the window the reader is
 * looking at, which is the only placement that shows the picture where the reader tap
 * happened.
 *
 * The dialog's window also drops its dim and the system bars for the duration: a
 * full-screen video under a 94%-black scrim is dark, and the bars are the one thing a
 * full-screen player is not supposed to keep. Both are given back when YouTube reports
 * the video closed, and again if the viewer is dismissed while it is still up.
 */
@Composable
internal fun NovaTrailerFullScreen(controller: NovaTrailerChromeClient) {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window
    DisposableEffect(controller, window) {
        // The viewer zeroes the dim itself on the next frame (see `NovaTrailerDialog`),
        // so this is the value to hand back, not the platform's default.
        val previousDim = window?.attributes?.dimAmount ?: 0f
        val wasImmersive = LocalImmersiveMode.current
        controller.fullScreen = { full ->
            when {
                window == null -> Unit
                full -> {
                    window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
                    window.setDimAmount(0f)
                    window.applyImmersiveMode(true)
                }
                else -> {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
                    window.setDimAmount(previousDim)
                    // Back to what the reader chose before the viewer opened, which may
                    // be bars-visible - not always full screen.
                    window.applyImmersiveMode(wasImmersive)
                }
            }
        }
        onDispose {
            controller.fullScreen = null
            if (controller.isFullScreen) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
                window?.applyImmersiveMode(wasImmersive)
            }
        }
    }
    AndroidView(
        factory = { controller.host.container },
        modifier = Modifier
            .fillMaxSize()
            .testTag("nova_trailer_fullscreen")
    )
}

/**
 * The `WebChromeClient`: the full-screen surface, and no channel.
 *
 * Playback is reported through the console rather than through a JavaScript interface: a
 * bridge is a callable surface exposed to a frame this app does not control, and all
 * this needs is for one string to arrive.
 */
@Suppress("OVERRIDE_DEPRECATION")
internal class NovaTrailerChromeClient(
    private val webView: WebView,
    private val onSignal: (NovaTrailerSignal) -> Unit
) : WebChromeClient() {
    private val host = CustomViewHost(webView.context)

    /**
     * Whether YouTube's full-screen video is showing.
     *
     * Compose state, not a plain flag: the container has to be composed into the dialog
     * when the request lands, and the request arrives from the page on a frame no
     * composition is running for.
     */
    internal var isFullScreen by mutableStateOf(false)
        private set

    /** Told when the full-screen window has to change; installed by [NovaTrailerFullScreen]. */
    internal var fullScreen: ((Boolean) -> Unit)? = null

    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
        if (!host.show(view)) {
            callback.onCustomViewHidden()
            return
        }
        host.callback = callback
        fullScreen?.invoke(true)
        isFullScreen = true
    }

    override fun onHideCustomView() = hideCustomView()

    override fun onConsoleMessage(message: ConsoleMessage): Boolean {
        val signal = parseNovaTrailerSignal(message.message())
            ?: return super.onConsoleMessage(message)
        onSignal(signal)
        return true
    }

    // A video page has no business asking for the camera or the microphone.
    override fun onPermissionRequest(request: PermissionRequest) {
        request.deny()
    }

    /**
     * Takes the full-screen video down and tells YouTube it went.
     *
     * Idempotent, which is what makes it safe from three callers: the platform
     * (`onHideCustomView`), the viewer's release path before the `WebView` is destroyed,
     * and the close - a full-screen video whose callback is never answered stays a black
     * window until the process dies.
     */
    fun hideCustomView() {
        val callback = host.hide() ?: return
        isFullScreen = false
        fullScreen?.invoke(false)
        callback.onCustomViewHidden()
    }
}

/**
 * Where a custom view goes: a plain frame the viewer puts in the dialog.
 *
 * A class rather than state on the chrome client because `onShowCustomView` and the
 * composable are on opposite sides of the AndroidView boundary, and the frame has to
 * exist before the first request can land in it.
 */
internal class CustomViewHost(context: Context) {
    internal val container = FrameLayout(context).apply {
        visibility = View.GONE
        setBackgroundColor(AndroidColor.BLACK)
    }

    internal var callback: WebChromeClient.CustomViewCallback? = null

    internal fun show(view: View): Boolean {
        if (container.childCount > 0) return false
        container.addView(
            view,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        container.visibility = View.VISIBLE
        return true
    }

    internal fun hide(): WebChromeClient.CustomViewCallback? {
        val removed = callback ?: return null
        callback = null
        container.removeAllViews()
        container.visibility = View.GONE
        return removed
    }
}

/** The hosts the player frame is allowed to load. */
private val NOVA_TRAILER_HOSTS = listOf("youtube.com", "youtube-nocookie.com", "ytimg.com", "googlevideo.com")

/**
 * Whether [url] belongs to the embed rather than to the web at large.
 *
 * The authority is matched without its port and without user-info. Matching it whole
 * meant `https://www.youtube.com:443/embed/x` read as the host `youtube.com:443`, which
 * is not YouTube by this rule - so a navigation the player needed was handed to a
 * browser mid-playback. The dot is anchored on both ends: `youtube.com.example.net`
 * is not YouTube, and neither is a bare `notyoutube.com`.
 */
internal fun isNovaTrailerHost(url: String): Boolean {
    val authority = url.substringAfter("://", "")
        .substringBefore('/')
        .substringBefore('?')
        .substringBefore('#')
    // `Locale.ROOT`: a Turkish phone lowercases I to a dotless i, so an upper-case
    // host YouTube itself would accept stopped matching here and the navigation the
    // player needed was handed to a browser mid-playback.
    val host = authority.substringAfterLast('@').substringBefore(':').lowercase(Locale.ROOT)
    if (host.isEmpty()) return false
    return NOVA_TRAILER_HOSTS.any { host == it || host.endsWith(".$it") }
}

/**
 * Whether [url] is a page worth handing to another app: an `http(s)` document.
 *
 * Everything else a player navigates to is its own scaffolding - `about:blank` for an
 * ad slot, `data:` or `blob:` for a measurement frame. Those used to reach the shared
 * opener too, so each one wrote its URL onto the reader's clipboard and showed the
 * "nothing here can open that link, so it is copied instead" toast - about a link no
 * reader chose, and while the trailer was still playing.
 */
internal fun isNovaTrailerWebUrl(url: String): Boolean =
    url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

/**
 * Whether [url] is YouTube's watch page rather than the player's own document.
 *
 * The player only ever lives at `youtube(-nocookie).com/embed/...`; the watch page is
 * what a link resolves to. It is a separate question from [staysInNovaTrailer]'s frame
 * test because the reported link is a `target="_blank"` one: this view has no popup
 * window, so the navigation arrives *inside the iframe* - a subframe by
 * `isForMainFrame` - and the frame rule alone followed it, putting the watch page in
 * the 16:9 hole anyway.
 */
internal fun isNovaTrailerWatchPage(url: String): Boolean {
    if (!isNovaTrailerHost(url)) return false
    val path = url.substringAfter("://", "")
        .substringAfter('/', "")
        .substringBefore('?')
        .substringBefore('#')
        .trim('/')
    return path.equals("watch", ignoreCase = true)
}

/**
 * Whether a navigation belongs to the player and may stay inside its `WebView`.
 *
 * It has to be the player's own document: a **subframe**, on YouTube's hosts, that is
 * not the watch page. Each of those three conditions is a way this went wrong.
 *
 *  - A **subframe** is the player itself - its error card, a consent interstitial, the
 *    IFrame API's own pages. Nothing inside the embed works if those are not followed.
 *  - A **main frame** is somewhere the reader chose to go: "Watch on YouTube" on a
 *    refused video, the channel name, an ad. Following one replaced the video with the
 *    watch page inside a 16:9 hole that has no back button - the reported dead link.
 *  - A subframe **watch page** is that same reader choice arriving one layer lower. The
 *    button is a `target="_blank"` link and this view has no popup window, so the
 *    navigation happens in the iframe and passes the frame test; see
 *    [isNovaTrailerWatchPage].
 */
internal fun staysInNovaTrailer(url: String, isForMainFrame: Boolean): Boolean =
    !isForMainFrame && isNovaTrailerHost(url) && !isNovaTrailerWatchPage(url)

/**
 * Whether [id] is a YouTube video id and therefore safe to put in a page.
 *
 * The alphabet is written out rather than taken from `Char.isLetterOrDigit`, which is
 * Unicode: "vidéo" is a letter sequence to Kotlin and not a video to YouTube, so it
 * passed here, produced a frame the embed could not load, and opened the viewer on a
 * black rectangle instead of the browser - the exact dead end this check exists to
 * avoid. ASCII is also the whole security property: none of these characters can
 * close the attribute or the tag the id is interpolated into.
 */
internal fun isNovaTrailerId(id: String): Boolean =
    id.isNotEmpty() && id.length <= 20 && id.all {
        it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' || it == '-'
    }

/**
 * The wrapper page: one player, filling it, and nothing else.
 *
 * The player is **created by the IFrame API** (`new YT.Player(element)`) rather than
 * written as an `<iframe>` and bound by id. That is not a style choice: the API refuses
 * to attach to a frame that lives on another origin, and the old document's
 * `<iframe src="https://www.youtube-nocookie.com/embed/...">` with `new YT.Player("p")`
 * is exactly that - so `onReady` never fired, the app never learned the player existed,
 * and the viewer either sat on its ring until the 20-second watchdog replaced it with
 * "YouTube did not answer in time" or revealed a WebView with nothing painted in it:
 * no picture, no sound, on every trailer. When the API creates the frame itself it owns
 * it, and the three events the app acts on arrive on one object.
 *
 * `playsinline` is what keeps the video inside the frame instead of handing it to
 * the system's fullscreen player, `rel=0` stops the embed offering other videos on
 * top of the trailer once it ends, and `modestbranding` drops the badge that sits
 * over the picture. There is no `autoplay=1`: the view is INVISIBLE while the player
 * is being built, and a page that starts itself would play into a hidden surface -
 * see `createNovaTrailerPlayer`.
 *
 * `origin`, `enablejsapi` and `widget_referrer` move from the iframe's query string to
 * `playerVars`, because there is no query string any more; the values are the same ones
 * YouTube's embed checks read. The origin must stay the app's own: see
 * [NOVA_TRAILER_ORIGIN].
 *
 * The id is validated rather than escaped: AniList's ids are `[A-Za-z0-9_-]`, and
 * anything else is not a trailer. That is what keeps a malformed payload from
 * becoming markup in a page with JavaScript on.
 */
internal fun novaTrailerEmbedHtml(videoId: String): String {
    val safeId = if (isNovaTrailerId(videoId)) videoId else ""
    if (safeId.isEmpty()) {
        // An empty document rather than an escaped string: the card only offers a
        // viewer for an id it just read, so this is the malformed case, and the escape
        // hatch in the viewer is where the reader goes next.
        return "<!doctype html><html><head><style>html,body{margin:0;background:#000}</style></head><body></body></html>"
    }
    return buildString {
        append("<!doctype html><html><head>")
        append("<meta charset=\"utf-8\">")
        append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1\">")
        // A wide viewport so the player is laid out at the frame's width rather than
        // Chromium's default 980px desktop layout squeezed in - the embed takes the
        // picture's size from the frame it was given, and the app's 16:9 hole is the
        // picture.
        append("<style>")
        append("html,body{margin:0;padding:0;background:#000;width:100%;height:100%;")
        append("overflow:hidden;overscroll-behavior:none;}")
        append("#p,iframe{display:block;width:100%;height:100%;border:0;background:#000;}")
        append("</style></head><body>")
        append("<div id=\"p\"></div>")
        append("<script>")
        append(NOVA_TRAILER_WRAPPER_JS)
        append("</script>")
        append("</body></html>")
    }
}

/**
 * The script that turns the element into something the app can command.
 *
 * The API script is loaded first and creates the player in `onYouTubeIframeAPIReady`;
 * four things here are load-bearing:
 *
 *  - **`onReady` reports the duration but does not play.** It is sent on the console,
 *    and by the time it arrives the native factory has shown the view and started
 *    playback itself - starting here would be a second, unsequenced request. The native
 *    factory switches the view visible first and sends `playVideo()` on that frame, so
 *    playback never starts into a hidden surface. The command is idempotent.
 *  - **`onStateChange` and `onApiChange` both report a still image.** The first
 *    state YouTube reports for a visible player (unstarted, buffering, cued) and an
 *    `onApiChange` (the player's own scripts are up) are the earliest points at which
 *    the iframe has something other than black in it. `still` is reported once; the
 *    viewer reveals on it and the later states do not repeat it.
 *  - **Every command is guarded and wrapped.** A command can arrive between the
 *    document existing and the player existing, and an exception there would surface
 *    as a console error in a page nobody is reading.
 *  - **`snapshot()` returns an array, not a string.** `evaluateJavascript` serialises
 *    its result as JSON, so a string arrives double-quoted and escaped; an array of
 *    three numbers arrives as `[t,d,s]` and parses without a JSON reader.
 *
 * The API script is inserted with an `onerror` hook: a network that refuses
 * `youtube.com/iframe_api` used to leave the spinner running until the failure
 * watchdog, which reads exactly like a slow connection. Here it is a reported failure.
 */
private val NOVA_TRAILER_WRAPPER_JS = """
    (function () {
      "use strict";
      var player = null;
      var still = false;
      function say(line) { try { console.log(line); } catch (e) {} }
      function report(kind, value) { say("anisequel:trailer-" + kind + ":" + value); }
      function state() { try { return player ? (player.getPlayerState() | 0) : -1; } catch (e) { return -1; } }
      function duration() { try { return player ? (player.getDuration() || 0) : 0; } catch (e) { return 0; } }
      function now() { try { return player ? (player.getCurrentTime() || 0) : 0; } catch (e) { return 0; } }
      function markStill() {
        if (still) { return; }
        still = true;
        report("still", 1);
      }
      function seek(seconds) {
        try {
          if (!player) { return; }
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
            var state = player.getPlayerState() | 0;
            // 1 is playing and 3 is buffering, and the app's glyph draws pause for
            // both - a toggle that only paused on 1 was a no-op under the pause icon
            // during a stall, the one moment a reader reaches for it.
            if (state === 1 || state === 3) { player.pauseVideo(); } else { player.playVideo(); }
          } catch (e) {}
        },
        seekTo: function (seconds) { seek(seconds); },
        seekBy: function (offset) { seek(now() + offset); },
        snapshot: function () {
          if (!player) { return [0, 0, -1]; }
          var position = now();
          var end = duration();
          if (!isFinite(position)) { position = 0; }
          if (!isFinite(end)) { end = 0; }
          return [position, end, state()];
        }
      };
      window.onYouTubeIframeAPIReady = function () {
        if (!window.YT || !window.YT.Player) { report("error", -2); return; }
        try {
          player = new YT.Player("p", {
            host: "https://www.youtube-nocookie.com",
            videoId: "${SAFE_ID}",
            width: "100%",
            height: "100%",
            playerVars: {
              playsinline: 1,
              rel: 0,
              modestbranding: 1,
              fs: 1,
              enablejsapi: 1,
              origin: "${ORIGIN}",
              widget_referrer: "${ORIGIN}"
            },
            events: {
              onReady: function (event) {
                player = event.target;
                window.anisequelTrailer.player = player;
                report("ready", duration());
              },
              onStateChange: function (event) {
                markStill();
                report("state", event.data);
              },
              onApiChange: function () { markStill(); },
              onError: function (event) { report("error", event.data); }
            }
          });
        } catch (e) { report("error", -2); }
      };
      var api = document.createElement("script");
      api.src = "https://www.youtube.com/iframe_api";
      api.onerror = function () { report("error", -2); };
      document.head.appendChild(api);
      // The API's `onerror` above only fires when the script request itself fails. A
      // script that loads but never runs `onYouTubeIframeAPIReady` - a captive portal's
      // login page is the common one - used to wait for the 20-second watchdog. This is
      // the same answer, sooner, so the panel can offer a retry.
      setTimeout(function () {
        if (!player) { report("error", -2); }
      }, 12000);
    })();
""".trimIndent()
        .replace("\${SAFE_ID}", safeId)
        .replace("\${ORIGIN}", NOVA_TRAILER_ORIGIN)
