package com.anisequel.ui.components.detail.info.trailer

import android.content.Context
import android.graphics.Color as AndroidColor
import android.view.View
import android.view.ViewTreeObserver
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
import com.anisequel.ui.components.openExternalUrlOrCopy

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
 * ## Console in, script out
 *
 * The page reports through `console.log`, which needs no `JavascriptInterface` and
 * exposes no callable surface to the iframe. Commands go in through
 * `evaluateJavascript`. [TrailerEmbedPage] owns the string protocol; this file owns
 * the clients and the load.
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

        webChromeClient = NovaTrailerChromeClient(
            isDismissing = isDismissing,
            isCurrentAttempt = isCurrentAttempt,
            onSignal = onSignal
        )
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
    // unlocks the transport.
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
 * The page's only channel out.
 *
 * YouTube's own console noise is passed to the platform logger; a line with this
 * app's prefix is parsed and delivered. There is no `JavascriptInterface` here for
 * the same reason: a bridge would give a frame this app does not control a callable
 * surface, and the page only needs to say one string.
 */
internal class NovaTrailerChromeClient(
    private val isDismissing: () -> Boolean,
    private val isCurrentAttempt: () -> Boolean,
    private val onSignal: (NovaTrailerSignal) -> Unit
) : WebChromeClient() {
    override fun onConsoleMessage(message: ConsoleMessage): Boolean {
        if (isDismissing() || !isCurrentAttempt()) return true
        val signal = parseNovaTrailerSignal(message.message())
            ?: return super.onConsoleMessage(message)
        onSignal(signal)
        return true
    }

    // A video page has no business asking this app for the camera or microphone.
    // The default is a denial too, but stating it here keeps the policy in one place.
    override fun onPermissionRequest(request: PermissionRequest) {
        request?.deny()
    }
}
