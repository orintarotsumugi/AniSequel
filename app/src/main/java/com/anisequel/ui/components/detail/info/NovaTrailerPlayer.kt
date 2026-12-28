package com.anisequel.ui.components.detail.info

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewTreeObserver
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.anisequel.domain.trailer.TrailerResolver
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.detail.info.trailer.novaTrailerPlayerHtml
import com.anisequel.ui.components.rememberIsResumed

/*
 * Adapted from Dantotsu (https://github.com/itsmechinmoy/Dantotsu) by
 * itsmechinmoy (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-28: adapted the WebView setup from
 * `TrailerBannerHelper.loadTrailer()` in
 * `ani/dantotsu/media/TrailerBannerHelper.kt` and the inline WebView host
 * from `TrailerSection()` in `ani/dantotsu/media/MediaInfoSections.kt`.
 * Kept JavaScript/DOM storage, wide viewport, overview mode and
 * gesture-free media playback; kept blocking navigation away from the embed.
 * Changed it into a Compose dialog that hosts the reference's iframe document,
 * loads only after layout has a real size, keeps the WebView visible and on
 * the platform default layer (no clip, fade or transform around the video
 * plane), uses an app-owned HTTPS base URL so YouTube sees a non-YouTube
 * referrer/origin (the reference loads under youtube-nocookie.com, which is
 * the 152/153 refusal recorded in AniSequel's history), disallows mixed
 * content and file/content access, pauses playback when the app leaves the
 * foreground, and shows retry and "Open on YouTube" escapes on load failure.
 */

/**
 * The in-app YouTube trailer player, opened from the trailer card and Extras row.
 *
 * The document is Dantotsu's YouTube-nocookie iframe; the controls are
 * YouTube's own (`controls=1` in the embed), so this file only owns the
 * window, the WebView policy and the two actions YouTube cannot: closing the
 * player and opening the same video in the YouTube app when the embed fails.
 */
@Composable
internal fun NovaTrailerPlayer(
    videoId: String,
    title: String,
    fallbackUrl: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val playable = remember(videoId) { TrailerResolver.isVideoId(videoId) }
    var attempt by remember(videoId) { mutableStateOf(0) }
    var loading by remember(videoId, attempt) { mutableStateOf(true) }
    var failed by remember(videoId, attempt) { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val resumed = rememberIsResumed()
    val externalUrl = remember(videoId, fallbackUrl) {
        fallbackUrl.takeIf { it.isNotBlank() } ?: TrailerResolver.watchUrl(videoId)
    }
    val close: () -> Unit = {
        webView?.let(::pauseNovaTrailerVideo)
        onDismiss()
    }

    // A dialog is not a destination: without this, audio from the iframe kept
    // playing behind the home screen. Playback is paused when the activity
    // pauses; returning to the app resumes the WebView but does not force the
    // video to restart if the reader had paused it.
    LaunchedEffect(webView, resumed) {
        val view = webView ?: return@LaunchedEffect
        if (resumed) resumeNovaTrailerView(view) else pauseNovaTrailerVideo(view)
    }

    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = true,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogView = LocalView.current
        LaunchedEffect(dialogView) {
            val window = (dialogView.parent as? DialogWindowProvider)?.window
                ?: return@LaunchedEffect
            window.setDimAmount(0f)
            // Opaque black is not decoration: a translucent window can leave a
            // cross-origin video plane without a surface to attach to.
            window.setBackgroundDrawable(ColorDrawable(AndroidColor.BLACK))
            window.setFormat(PixelFormat.OPAQUE)
            WindowCompat.setDecorFitsSystemWindows(window, false)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("nova_trailer_player")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = close,
                        modifier = Modifier.testTag("nova_trailer_close")
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.Close,
                            contentDescription = "Close trailer",
                            tint = Color.White
                        )
                    }
                }

                if (playable && !failed) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .background(Color.Black)
                            .testTag("nova_trailer_stage")
                    ) {
                        key(attempt) {
                            AndroidView(
                                factory = { ctx ->
                                    createNovaTrailerWebView(
                                        context = ctx,
                                        html = novaTrailerPlayerHtml(videoId),
                                        onFinished = {
                                            loading = false
                                        },
                                        onFailure = {
                                            loading = false
                                            failed = true
                                        }
                                    ).also { view ->
                                        webView = view
                                    }
                                },
                                onRelease = { view ->
                                    releaseNovaTrailerWebView(view)
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        if (loading) {
                            ExpressiveLoadingIndicator(
                                color = Color.White,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(32.dp)
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (playable) {
                                "The trailer could not play here."
                            } else {
                                "This trailer is not a YouTube video."
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (playable) {
                                "Try again, or open it in YouTube."
                            } else {
                                "Open YouTube or search for the official trailer."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center
                        )
                        if (playable) {
                            TextButton(
                                onClick = {
                                    loading = true
                                    failed = false
                                    attempt += 1
                                }
                            ) {
                                Icon(
                                    imageVector = AppVectorIcons.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Try again",
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        }
                    }
                }

                TextButton(
                    onClick = {
                        webView?.let(::pauseNovaTrailerVideo)
                        openTrailerExternally(
                            context = context,
                            url = externalUrl,
                            query = "$title official trailer"
                        )
                        onDismiss()
                    },
                    modifier = Modifier
                        .padding(bottom = 8.dp)
                        .testTag("nova_trailer_open_youtube")
                ) {
                    Icon(
                        imageVector = AppVectorIcons.YouTube,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (playable) "Open on YouTube" else "Find on YouTube",
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }
    }
}

/**
 * App-owned origin for the wrapper document.
 *
 * Dantotsu loads its document under `https://www.youtube-nocookie.com`;
 * AniSequel's own history (2.8.4) recorded that a YouTube-host origin makes
 * the embed answer 152/"unavailable", and no referrer answers 153. A real
 * unique HTTPS origin gives the page a referrer and identifies the embedder.
 */
private const val NOVA_TRAILER_BASE_URL = "https://com.aistudio.anisequel.app/"

private const val NOVA_TRAILER_PAUSE_SCRIPT =
    "(function(){var f=document.querySelector('iframe');" +
        "if(f&&f.contentWindow){f.contentWindow.postMessage(" +
        "JSON.stringify({event:'command',func:'pauseVideo',args:''})," +
        "'https://www.youtube-nocookie.com');}})()"

@SuppressLint("SetJavaScriptEnabled")
@Suppress("DEPRECATION")
private fun createNovaTrailerWebView(
    context: Context,
    html: String,
    onFinished: () -> Unit,
    onFailure: () -> Unit
): WebView {
    val web = WebView(context)
    web.apply {
        // Visible from creation and never alpha-composited: a hidden or faded
        // WebView can run the audio while the video plane has no surface.
        alpha = 1f
        visibility = View.VISIBLE
        setBackgroundColor(AndroidColor.BLACK)
        overScrollMode = View.OVER_SCROLL_NEVER
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false

        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            loadsImagesAutomatically = true
            useWideViewPort = true
            loadWithOverviewMode = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            mediaPlaybackRequiresUserGesture = false
            setSupportMultipleWindows(false)
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
        }

        webChromeClient = WebChromeClient()
        webViewClient = object : WebViewClient() {
            // The embed is the whole destination; a tap on YouTube's own logo
            // or a link must not navigate this WebView away from the player.
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean = true

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                onFinished()
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame != true) return
                onFailure()
            }

            override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse?
            ) {
                if (request?.isForMainFrame != true) return
                onFailure()
            }

            // Returning false lets Android kill the app with the dead renderer;
            // a trailer failure must be a retry panel instead.
            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                onFailure()
                return true
            }
        }
    }
    loadNovaTrailerWhenSized(web, html)
    return web
}

/**
 * Loads the document only once the view is attached, shown and measured.
 *
 * The page sizes its iframe in percentages of the viewport, so a load against
 * width 0 is a frame YouTube cannot fill. The view stays visible throughout;
 * only the page waits for layout.
 */
private fun loadNovaTrailerWhenSized(web: WebView, html: String) {
    var loaded = false
    var layoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null

    fun removeLayoutListener() {
        val observer = web.viewTreeObserver
        layoutListener?.let { listener ->
            if (observer.isAlive) observer.removeOnGlobalLayoutListener(listener)
        }
        layoutListener = null
    }

    fun tryLoad() {
        if (loaded) return
        if (!web.isAttachedToWindow || !web.isShown) return
        if (web.width <= 0 || web.height <= 0) return
        loaded = true
        removeLayoutListener()
        web.loadDataWithBaseURL(
            NOVA_TRAILER_BASE_URL,
            html,
            "text/html",
            "utf-8",
            null
        )
    }

    val listener = ViewTreeObserver.OnGlobalLayoutListener { tryLoad() }
    layoutListener = listener
    web.viewTreeObserver.addOnGlobalLayoutListener(listener)
    web.addOnAttachStateChangeListener(
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) {
                view.post { tryLoad() }
            }

            override fun onViewDetachedFromWindow(view: View) {
                removeLayoutListener()
                view.removeOnAttachStateChangeListener(this)
            }
        }
    )
    web.post { tryLoad() }
}

private fun pauseNovaTrailerVideo(web: WebView) {
    runCatching {
        web.evaluateJavascript(NOVA_TRAILER_PAUSE_SCRIPT) { web.onPause() }
    }
}

private fun resumeNovaTrailerView(web: WebView) {
    runCatching { web.onResume() }
}

private fun releaseNovaTrailerWebView(web: WebView) {
    runCatching {
        web.onPause()
        web.stopLoading()
        web.loadUrl("about:blank")
        web.removeAllViews()
        web.destroy()
    }
}
