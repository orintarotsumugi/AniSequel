package com.anisequel.ui.components.detail.info.trailer

import android.content.Context
import android.graphics.Color as AndroidColor
import android.view.View
import android.view.ViewTreeObserver
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.anisequel.ui.components.openExternalUrlOrCopy

/*
 * The bridge and the WebView settings block are ported from Dantotsu
 * `ani.dantotsu.media.TrailerBannerHelper` (commit ce43dee), © the Dantotsu
 * contributors, licensed under the Unabandon Public License 1.0 (GPLv3 plus the
 * public-source requirement). Reused with the author's permission; see
 * THIRD-PARTY-NOTICES.md. The state-0 replay is Dantotsu's, kept with the loop it
 * belongs to.
 *
 * Kept from AniSequel: the navigation policy, the load gate and the failure codes.
 */

/**
 * Builds the one WebView the trailer viewer owns, with the security policy and the
 * load ordering in one place.
 *
 * ## Visible from the first attached frame
 *
 * The view is created `VISIBLE` and is never alpha-composited, clipped or scaled.
 * That is the central fix: a WebView that is `INVISIBLE` while it builds its player
 * can run the audio while Chromium has no displayed surface to attach the video
 * plane to, which is the reported black picture. The loading state is a Compose
 * overlay drawn above an already-visible view, not a hidden view waited on.
 *
 * ## The load waits for a size, not for a reveal
 *
 * `loadDataWithBaseURL` is called on the first layout with a non-zero size. A view
 * built during composition has not been measured, and this page sizes its iframe in
 * percentages of the viewport, so loading it before layout would give the embed a
 * frame with no size. The view stays visible throughout; only the page waits.
 *
 * ## Bridge in, script out
 *
 * The page reports through the `TrailerBridge` interface, which is Dantotsu's
 * channel and is kept with their document: `onReady`, `onStateChanged` and
 * `onError` are the three events the IFrame API raises, and a bridge method is the
 * shortest path from that event to the reducer. The interface is added to this one
 * `WebView` - a view this app built and loaded a document it wrote - before the
 * page is loaded, and removed again on release. Commands go the other way through
 * `evaluateJavascript`, which the page cannot call back through.
 *
 * It replaces a `console.log` protocol that used to be parsed out of the console.
 * That channel was never Dantotsu's, needed a parser on both sides of the language
 * boundary, and could not carry a value with a fractional part safely; the bridge
 * hands over the number JS actually produced.
 *
 * One Dantotsu setting is deliberately not carried over: they allow mixed content
 * (`MIXED_CONTENT_ALWAYS_ALLOW`) and this app does not. The document, the API
 * script and the embed are all `https`, so nothing in this page needs an `http`
 * subresource, and the permissive mode would only widen what a page the app does
 * not control may load.
 */
internal fun createNovaTrailerPlayer(
    context: Context,
    videoId: String,
    isDismissing: () -> Boolean,
    isCurrentAttempt: () -> Boolean,
    onSignal: (NovaTrailerSignal) -> Unit,
    onTransportFailure: (Int) -> Unit
): WebView {
    val webView = WebView(context)
    val html = novaTrailerEmbedHtml(videoId)
    webView.apply {
        // A native video view cannot be faded without compositing the video plane.
        // Visibility and alpha are pinned to the values that let Chromium draw it:
        // the old `alpha` animation and `graphicsLayer` wrapper were the layer the
        // picture disappeared into.
        alpha = 1f
        visibility = View.VISIBLE
        setBackgroundColor(AndroidColor.BLACK)

        // The player is a web app and cannot run without scripting. It needs DOM
        // storage for its own state, and it needs to start playback from the app's
        // native transport button rather than from a gesture inside the iframe.
        // Everything a document could otherwise reach is closed below.
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.allowFileAccessFromFileURLs = false
        settings.allowUniversalAccessFromFileURLs = false
        settings.loadsImagesAutomatically = true
        // Dantotsu's own pair: the document sizes its player from the viewport, so
        // the view has to report a real wide viewport and a page that fits it.
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.mediaPlaybackRequiresUserGesture = false
        settings.setSupportMultipleWindows(false)
        settings.setSupportZoom(false)
        settings.builtInZoomControls = false
        settings.displayZoomControls = false

        // A renderer under memory pressure must not be the first thing Android is
        // allowed to drop while this view is on screen: it keeps its last pixels
        // and every script is gone. `false` also means "do not waive when hidden",
        // which matters because the dialog can be covered by a rotation animation.
        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER

        // Before the load: the document's first event is `onReady` from a script
        // that runs as it parses, and an interface added afterwards would be a
        // function this page has already called and found missing.
        addJavascriptInterface(
            TrailerBridge(
                webView = webView,
                isDismissing = isDismissing,
                isCurrentAttempt = isCurrentAttempt,
                onSignal = onSignal
            ),
            TRAILER_BRIDGE_NAME
        )
        webChromeClient = NovaTrailerChromeClient()
        webViewClient = NovaTrailerWebViewClient(
            context = context,
            isDismissing = isDismissing,
            isCurrentAttempt = isCurrentAttempt,
            onTransportFailure = onTransportFailure
        )
        installNovaTrailerLoadGate(
            webView = webView,
            html = html,
            isDismissing = isDismissing,
            isCurrentAttempt = isCurrentAttempt
        )
    }
    return webView
}

private fun installNovaTrailerLoadGate(
    webView: WebView,
    html: String,
    isDismissing: () -> Boolean,
    isCurrentAttempt: () -> Boolean
) {
    // The page starts loading on the first layout that has a size. A dialog can
    // be composed before its window is attached, and this page sizes the iframe
    // from the viewport: a load against width 0 is a frame YouTube cannot fill.
    var loadPending = true
    var layoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null
    fun loadWhenVisible() {
        if (!loadPending || isDismissing() || !isCurrentAttempt()) return
        if (!webView.isAttachedToWindow || !webView.isShown) return
        if (webView.width <= 0 || webView.height <= 0) return
        loadPending = false
        layoutListener?.let { listener ->
            val observer = webView.viewTreeObserver
            if (observer.isAlive) observer.removeOnGlobalLayoutListener(listener)
        }
        webView.loadDataWithBaseURL(
            NOVA_TRAILER_BASE_URL,
            html,
            "text/html",
            "UTF-8",
            null
        )
    }

    val listener = ViewTreeObserver.OnGlobalLayoutListener { loadWhenVisible() }
    layoutListener = listener
    webView.viewTreeObserver.addOnGlobalLayoutListener(listener)
    webView.addOnAttachStateChangeListener(
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) {
                view.post { loadWhenVisible() }
            }

            override fun onViewDetachedFromWindow(view: View) {
                layoutListener?.let { listener ->
                    val observer = view.viewTreeObserver
                    if (observer.isAlive) observer.removeOnGlobalLayoutListener(listener)
                }
                view.removeOnAttachStateChangeListener(this)
            }
        }
    )
    webView.post { loadWhenVisible() }
}

private class NovaTrailerWebViewClient(
    private val context: Context,
    private val isDismissing: () -> Boolean,
    private val isCurrentAttempt: () -> Boolean,
    private val onTransportFailure: (Int) -> Unit
) : WebViewClient() {
    // There is deliberately no `onPageFinished` signal: it fires for the
    // wrapper document, not for the player, and treating it as ready is
    // what used to reveal a black frame. Only the IFrame API's own onReady
    // followed by a playing or buffering state unlocks the transport; the
    // iframe existing is not the picture existing.
    override fun onPageFinished(view: WebView?, url: String?) = Unit

    // Chromium killed the renderer under memory pressure. The view keeps
    // its last pixels while every script, including the wrapper's, is gone.
    // Reporting the crash turns a frozen frame into the retry panel; the
    // viewer unmounts the WebView, which destroys the dead process.
    override fun onRenderProcessGone(
        view: WebView?,
        detail: RenderProcessGoneDetail?
    ): Boolean {
        if (!isDismissing() && isCurrentAttempt()) {
            onTransportFailure(NOVA_TRAILER_CODE_RENDERER_GONE)
        }
        // True means the app handled it. Returning false makes the
        // platform terminate the process, which the reader sees as the
        // app closing when the trailer fills memory.
        return true
    }

    override fun shouldOverrideUrlLoading(
        view: WebView?,
        request: WebResourceRequest?
    ): Boolean {
        if (isDismissing() || !isCurrentAttempt()) return true
        val target = request?.url?.toString() ?: return false
        if (staysInNovaTrailer(target, request.isForMainFrame)) return false
        // Everything else leaves the frame. Only a web page is worth
        // handing to another app; the player's own `about:blank`, `data:`
        // and `blob:` scaffolding is not a link the reader chose.
        if (isNovaTrailerWebUrl(target)) {
            openExternalUrlOrCopy(context, target)
        }
        return true
    }

    // A page that never arrives used to leave the view invisible until the
    // watchdog and then blame YouTube for not answering. The main frame is
    // the only frame read here: the embed requests ads, posters and
    // measurement beacons, and one of those failing is not the trailer
    // failing.
    override fun onReceivedError(
        view: WebView?,
        request: WebResourceRequest?,
        error: WebResourceError?
    ) {
        if (request?.isForMainFrame != true) return
        if (isDismissing() || !isCurrentAttempt()) return
        onTransportFailure(NOVA_TRAILER_CODE_LOAD_FAILED)
    }

    override fun onReceivedHttpError(
        view: WebView?,
        request: WebResourceRequest?,
        errorResponse: WebResourceResponse?
    ) {
        if (request?.isForMainFrame != true) return
        if (isDismissing() || !isCurrentAttempt()) return
        onTransportFailure(NOVA_TRAILER_CODE_LOAD_FAILED)
    }
}

/**
 * The name the ported document calls; it is a literal in the page's script too.
 *
 * Internal, not private: the release path removes the interface by name, and a
 * second spelling of it there would compile and then quietly fail to remove
 * anything - the view would be destroyed with its channel still addable.
 */
internal const val TRAILER_BRIDGE_NAME = "TrailerBridge"

/**
 * Dantotsu's page-to-app channel, ported with its document.
 *
 * Three methods, all one-way, all reporting: a JavaScript interface is a callable
 * surface, so it exposes nothing but these. They are invoked from the page's own
 * script thread and post to the view before touching state, because the reducer is
 * read by the composition on the UI thread.
 *
 * The `state == 0` branch is Dantotsu's seamless loop: YouTube reports a finished
 * video, and the page is told to start it again in the same frame. The bridge
 * reports that as playing rather than as ended, so the app's transport never flips
 * to a replay glyph on a trailer that is already restarting.
 */
internal class TrailerBridge(
    private val webView: WebView,
    private val isDismissing: () -> Boolean,
    private val isCurrentAttempt: () -> Boolean,
    private val onSignal: (NovaTrailerSignal) -> Unit
) {
    @JavascriptInterface
    fun onReady(duration: Double) {
        webView.post {
            if (!isDismissing() && isCurrentAttempt()) {
                onSignal(NovaTrailerSignal.Ready(duration.toFloat()))
            }
        }
    }

    @JavascriptInterface
    fun onStateChanged(state: Int) {
        webView.post {
            if (isDismissing() || !isCurrentAttempt()) return@post
            if (state == NOVA_TRAILER_STATE_ENDED) {
                // Dantotsu's seamless loop, sent through the same guarded command
                // path as the transport: a replay that arrives after the view was
                // released must be a no-op, not an exception on a destroyed view.
                playNovaTrailer(webView)
                onSignal(NovaTrailerSignal.StateChanged(NOVA_TRAILER_STATE_PLAYING))
            } else {
                onSignal(NovaTrailerSignal.StateChanged(state))
            }
        }
    }

    @JavascriptInterface
    fun onError(code: Int) {
        webView.post {
            if (!isDismissing() && isCurrentAttempt()) {
                onSignal(NovaTrailerSignal.Failed(code))
            }
        }
    }
}

/**
 * The `WebChromeClient`: one policy, and no channel.
 *
 * Nothing here reports playback any more - the bridge does - so there is no console
 * override left to keep: its default hands a line to the platform logger, which is
 * exactly what YouTube's own noise needs. The permission denial is this app's own: a
 * video page has no business asking for the camera or microphone.
 */
internal class NovaTrailerChromeClient : WebChromeClient() {
    override fun onPermissionRequest(request: PermissionRequest) {
        request?.deny()
    }
}
