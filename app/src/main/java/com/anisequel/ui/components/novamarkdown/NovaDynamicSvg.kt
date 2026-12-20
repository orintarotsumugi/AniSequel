package com.anisequel.ui.components.novamarkdown

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.anisequel.data.network.GifMediaSafetyInterceptor
import com.anisequel.data.network.isAnyGifProviderMediaUrl
import com.anisequel.data.repository.MotionStyle
import com.anisequel.ui.components.ShimmerBox
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.gifMediaCachePolicy
import com.anisequel.ui.components.rememberShimmerPhase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import okio.BufferedSource
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * NovaMarkdown's dynamic SVG card.
 *
 * ## Why this is a WebView and not Coil
 *
 * AniList profiles routinely embed live SVG cards - stat cards, signature
 * banners, "currently watching" strips - and those files are not the flat SVG
 * `coil-svg` can draw. They nest base64 `data:image/svg+xml` inside `<image>`,
 * embed WOFF2 fonts in `@font-face`, animate with CSS and use filters.
 * AndroidSVG (which Coil wraps) implements none of the embedded-font or nested
 * image parts, so those cards render as an empty frame. Dantotsu gets them right
 * because it renders the whole bio in a Chromium WebView; NovaMarkdown keeps the
 * document native and gives only this leaf to Chromium. The result is the same
 * rendering engine for the one content type that needs it, without turning a
 * theme-aware, accessible bio into an opaque web page.
 *
 * ## Why a WebView for some cards and a bitmap for the rest
 *
 * Chromium is the right engine and the wrong thing to keep in a `LazyColumn`: each
 * view is a renderer with its own surface, it repaints on every frame of an
 * animated card, and the list destroys and rebuilds it whenever the bio leaves the
 * viewport - so scrolling past three stat cards and back paid for three page loads,
 * on the main thread, in the middle of a fling. A static card is therefore drawn
 * once, captured to a bitmap ([captureNovaSvg]), and released; from then on it is
 * an `Image`, which costs a blit instead of a page.
 *
 * That capture is only honest for a picture that *is* one picture. These cards very
 * often animate themselves in - a bar growing from zero, a panel fading up, a strip
 * scrolling its text - and the frame the capture lands on is whatever the animation
 * was doing a quarter of a second in, which reads as a broken card. So a document
 * that animates ([novaSvgIsAnimated]) keeps a real renderer while it is on screen
 * and gives it up when it scrolls away; a static one keeps the bitmap. The same
 * fallback serves a reader who has switched the system's animations off, or who
 * chose [MotionStyle.INSTANT] in the app: nothing is moving for them, so the still
 * is the whole picture ([novaSvgCanBeCaptured]). The app setting has to be folded
 * in here because Chromium only reads the *system* animator flag; without it an
 * animated stat card kept scrolling under the one motion setting that says stop.
 *
 * ## What is not negotiable
 *
 * The WebView gets a sanitised SVG, JavaScript disabled, file and content access
 * disabled, mixed content refused, and every navigation cancelled. It is a
 * picture, not a browser: the tap belongs to the Compose card around it, and the
 * view is disabled so it cannot swallow a scroll or a tap meant for its parent.
 */

internal const val MAX_SVG_BYTES = 2L * 1024 * 1024

/**
 * The markup cache budget, in bytes of the `String` that is retained.
 *
 * Markup is kept only so a card can be re-rastered at a new width without another
 * request - it is never drawn. Twelve of these at the 2 MiB ceiling was 48 MiB of
 * UTF-16 heap; 8 MiB holds the whole of an ordinary bio several times over.
 */
private const val MAX_SVG_MARKUP_BYTES = 8 * 1024 * 1024

/**
 * The raster cache budget, in bytes of decoded bitmap.
 *
 * Sized against a phone: five typical cards at 1080x480 are about 10 MiB, so this
 * keeps a whole bio's worth on screen and a couple of screens beyond it. Bitmaps
 * live on the Java heap, so this is a budget the collector can act on rather than
 * an unbounded list of native allocations.
 */
private const val MAX_SVG_RASTER_BYTES = 32 * 1024 * 1024

private const val DEFAULT_SVG_ASPECT = 2f

private const val SVG_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"

private val SVG_SCRIPT = Regex("""<script\b[\s\S]*?(?:</script\s*>|$)""", RegexOption.IGNORE_CASE)
private val SVG_EVENT_ATTRIBUTE =
    Regex("""(?:\s|/)on[a-z]+\s*=\s*("[^"]*"|'[^']*'|[^\s>]+)""", RegexOption.IGNORE_CASE)
private val SVG_JAVASCRIPT_URL = Regex(
    """\b(href|xlink:href|src)\s*=\s*(?:"[^"]*javascript:[^"]*"|'[^']*javascript:[^']*'|javascript:[^\s>]+)""",
    RegexOption.IGNORE_CASE,
)
private val SVG_IMPORT = Regex("""@import\b[^;]*;""", RegexOption.IGNORE_CASE)
private val SVG_FOREIGN_OBJECT = Regex(
    """<foreignObject\b[^>]*>[\s\S]*?(?:</foreignObject\s*>|$)""",
    RegexOption.IGNORE_CASE,
)
private val SVG_ACTIVE_TAG = Regex(
    """</?(iframe|object|embed|form|input|button|textarea|select|body|html)\b[^>]*>""",
    RegexOption.IGNORE_CASE,
)
private val SVG_VIEW_BOX = Regex("""(?<![\w-])viewBox\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
private val SVG_WIDTH = Regex("""(?<![\w-])width\s*=\s*["']?([0-9.]+)""", RegexOption.IGNORE_CASE)
private val SVG_HEIGHT = Regex("""(?<![\w-])height\s*=\s*["']?([0-9.]+)""", RegexOption.IGNORE_CASE)

internal data class NovaSvgAsset(
    val markup: String,
    val aspectRatio: Float,
    /**
     * Whether the document draws more than one picture over time.
     *
     * Carried on the asset rather than recomputed where it is used, because the
     * decision it feeds - capture this card, or keep a renderer for it - is made on
     * every recomposition of a scrolling list, and it is a scan of the whole markup.
     */
    val animated: Boolean
)

private sealed interface NovaSvgState {
    data object Loading : NovaSvgState
    data class Ready(val asset: NovaSvgAsset) : NovaSvgState
    data object Failed : NovaSvgState
}

/** Sanitised documents, keyed by URL. Read on the main thread, filled off it. */
private val svgMarkup = NovaByteCache<NovaSvgAsset>(MAX_SVG_MARKUP_BYTES) { it.markup.length * 2 }

/**
 * Captured cards, keyed by URL *and* slot size - see [novaSvgRasterKey].
 *
 * Written from the main thread only: the capture runs on the frame that finishes
 * the page load, which is where `LazyColumn` can hand the same raster straight back
 * on the next pass. The budget is what stops a long bio from pinning thirty
 * bitmaps for the life of the process.
 */
private val svgRasters = NovaByteCache<Bitmap>(MAX_SVG_RASTER_BYTES) { it.allocationByteCount }

/**
 * The process-wide disk cache, configured from the first Compose context that
 * asks for an image. Kept nullable so JVM tests and previews do not need an
 * Android context to exercise the fetch path.
 */
@Volatile
private var svgDiskCache: NovaSvgDiskCache? = null

private val svgDiskCacheLock = Any()

internal fun configureNovaSvgDiskCache(context: android.content.Context) {
    if (svgDiskCache != null) return
    synchronized(svgDiskCacheLock) {
        if (svgDiskCache == null) {
            val directory = java.io.File(
                context.applicationContext.noBackupFilesDir,
                NOVA_SVG_DISK_CACHE_DIRECTORY
            )
            svgDiskCache = NovaSvgDiskCache(directory)
        }
    }
}

/**
 * Bounded cache for the bytes of an ambiguous extensionless image that turned
 * out to be a raster.
 *
 * The probe already paid for the download; handing the same bytes to Coil
 * avoids fetching the URL a second time. It is deliberately small and only
 * holds probe results - extension-based rasters never touch it and stay on
 * Coil's normal URL pipeline. The bytes are untouched so animated GIF and WebP
 * still reach Coil's platform ImageDecoder instead of being flattened to a
 * still frame.
 */
private const val MAX_SVG_PROBE_RASTER_BYTES = 4 * 1024 * 1024
private data class NovaProbedRaster(val bytes: ByteArray, val mimeType: String?)

private val rasterProbeCache = NovaByteCache<NovaProbedRaster>(MAX_SVG_PROBE_RASTER_BYTES) {
    it.bytes.size
}

/** The outcome of one bounded image request. Failed results are never cached. */
internal sealed interface NovaImageLoadResult {
    data class Svg(val asset: NovaSvgAsset, val mimeType: String?) : NovaImageLoadResult
    data class Raster(val bytes: ByteArray?, val mimeType: String?) : NovaImageLoadResult
    data class Failed(val reason: String) : NovaImageLoadResult
}

/**
 * Loads already in flight, so two copies of one banner are one request.
 *
 * A bio that repeats a signature strip - or an author who splits the same card
 * across two paragraphs - used to download and sanitise it twice, concurrently, and
 * every byte of that happened while the reader was waiting for the card.
 */
private val svgInFlight = ConcurrentHashMap<String, Deferred<NovaImageLoadResult>>()

/**
 * A result already in memory for [url], without touching the network or disk.
 *
 * Used to seed composition state synchronously so scrolling a comment or bio
 * back does not flash a loading plate (or re-enter the probe gate) for bytes
 * that are already cached. Failures are deliberately not cached, so a failed
 * URL returns null here and is retried.
 */
internal fun cachedNovaImageResult(url: String): NovaImageLoadResult? {
    svgMarkup.get(url)?.let { return NovaImageLoadResult.Svg(it, null) }
    rasterProbeCache.get(url)?.let { return NovaImageLoadResult.Raster(it.bytes, it.mimeType) }
    return null
}

internal val svgClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", SVG_USER_AGENT)
                    .header("Accept", "image/svg+xml,image/*,*/*")
                    .build()
            )
        }
        // The probe path is separate from Coil's image client, so it needs the
        // same gate: an extensionless endpoint on a GIF provider's media host
        // must not redirect off that provider's documented hosts. Every other
        // host passes through untouched.
        .addNetworkInterceptor(GifMediaSafetyInterceptor)
        .build()
}

@Composable
internal fun NovaDynamicSvg(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    /**
     * An asset an extensionless probe already fetched. Passing it here reuses
     * those bytes instead of making a second request just because the URL had
     * no `.svg` suffix when the card first composed.
     */
    preloadedAsset: NovaSvgAsset? = null
) {
    // Seed from the in-memory markup cache, not only from a probe hand-off.
    // Unloading a row disposes this `remember`; seeding only from
    // `preloadedAsset` meant a cached SVG still came back as Loading, waited
    // for the viewport and flashed its shimmer before the cached asset landed.
    var state by remember(url, preloadedAsset) {
        mutableStateOf<NovaSvgState>(
            preloadedAsset?.let { NovaSvgState.Ready(it) }
                ?: svgMarkup.get(url)?.let { NovaSvgState.Ready(it) }
                ?: NovaSvgState.Loading
        )
    }
    // Remember the card's shape for the next time this URL loads in this
    // process, so the waiting plate reserves the real height instead of
    // `DEFAULT_SVG_ASPECT`.
    val readyAsset = (state as? NovaSvgState.Ready)?.asset
    LaunchedEffect(url, readyAsset) {
        if (readyAsset != null) {
            NovaMediaMemory.rememberPlacement(url, readyAsset.aspectRatio)
        }
    }
    // Not keyed on the URL: visibility belongs to this layout slot, not to the
    // document in it. Keying it meant a different card reusing the slot started
    // false and waited for another layout callback - and when the bounds and
    // aspect ratio had not changed, that callback never came, so the new card
    // never asked for its SVG.
    var visible by remember { mutableStateOf(false) }
    val rootView = LocalView.current.rootView

    LaunchedEffect(url, preloadedAsset) {
        if (state is NovaSvgState.Ready) return@LaunchedEffect
        if (preloadedAsset != null) {
            state = NovaSvgState.Ready(preloadedAsset)
            return@LaunchedEffect
        }
        snapshotFlow { visible }.first { it }
        state = loadNovaSvg(url)?.let { NovaSvgState.Ready(it) } ?: NovaSvgState.Failed
    }

    Box(
        modifier = (if (contentDescription.isNullOrBlank()) {
            modifier
        } else {
            modifier.semantics { this.contentDescription = contentDescription }
        }).onGloballyPositioned { coordinates ->
            // Long bios compose their markdown blocks together. Fetching every
            // remote card at once delayed the first visible one and made a profile
            // start many decorative requests it might never scroll down to.
            visible = coordinates.isNovaSvgOnScreen(rootView)
        },
        contentAlignment = Alignment.Center
    ) {
        when (val current = state) {
            // The card that is coming, at the shape it will have. A spinner in
            // the same slot said "wait" without saying what for, and a spoiler
            // hiding an AniList card is exactly the case where the reader has just
            // asked to see a *picture* - so the waiting state is the picture's
            // plate, painted by the same skeleton every other screen uses
            // (`ShimmerBox`). The slot already reserved `DEFAULT_SVG_ASPECT`, so
            // nothing moves when the card arrives.
            NovaSvgState.Loading -> {
                // The fetch itself waits for [visible]; the plate must wait with it.
                // A card below the fold used to keep its own infinite shimmer running
                // while the download had not even been asked for, so a long bio paid
                // for a dozen sweeps nobody could see.
                val phase = if (visible) {
                    rememberShimmerPhase()
                } else {
                    remember { mutableFloatStateOf(0f) }
                }
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(NovaMediaMemory.placement(url) ?: DEFAULT_SVG_ASPECT),
                    shape = MaterialTheme.shapes.medium,
                    phase = phase
                )
            }

            is NovaSvgState.Ready -> NovaSvgArtwork(url = url, asset = current.asset)

            // A failed fetch is not an error page. Coil may still draw a flat SVG
            // that failed Chromium's stricter path; if it cannot, its own error
            // painter says so, which is the same treatment every other image gets.
            NovaSvgState.Failed -> {
                val context = LocalContext.current
                AsyncImage(
                    model = remember(context, url) {
                        ImageRequest.Builder(context)
                            .data(url)
                            // This fallback is still a bio image request; a
                            // provider URL must never start a durable disk copy.
                            .gifMediaCachePolicy(url)
                            .build()
                    },
                    contentDescription = contentDescription,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(NovaMediaMemory.placement(url) ?: DEFAULT_SVG_ASPECT),
                    contentScale = ContentScale.Fit
                )
            }
        }
    }
}

/**
 * The card itself: a live renderer if the card moves, a cached raster otherwise.
 *
 * The choice is [novaSvgCanBeCaptured]'s and is made on every pass, because it
 * depends on the system's animation setting as well as on the document - a reader
 * who turns animations off gets the still of a card that was live a moment ago.
 */
@Composable
private fun NovaSvgArtwork(url: String, asset: NovaSvgAsset) {
    val animatorsEnabled = ValueAnimator.areAnimatorsEnabled() &&
        ExpressiveMotion.speed != MotionStyle.INSTANT
    if (novaSvgCanBeCaptured(asset, animatorsEnabled)) {
        NovaSvgStillArtwork(url = url, asset = asset)
    } else {
        NovaSvgLiveArtwork(url = url, asset = asset)
    }
}

/**
 * The card as one picture: a cached raster if there is one, a WebView until there is.
 *
 * The slot is measured before the cache is consulted, because the raster is only
 * valid for the width it was captured at - a rotation lands here with a different
 * `slot` and a miss, which is what puts a WebView back on screen exactly once.
 */
@Composable
private fun NovaSvgStillArtwork(url: String, asset: NovaSvgAsset) {
    var slot by remember(url, asset) { mutableStateOf(IntSize.Zero) }
    var captured by remember(url, asset) { mutableStateOf<Pair<IntSize, Bitmap>?>(null) }
    var failedCaptureSize by remember(url, asset) { mutableStateOf<IntSize?>(null) }
    // Static cards used to mount a Chromium view as soon as their asset arrived,
    // even for a slot a LazyColumn had composed just outside the viewport. That
    // put renderers and captures behind every scroll. Wait for the slot to be on
    // screen, the same way the animated path does.
    var onScreen by remember { mutableStateOf(false) }
    val rootView = LocalView.current.rootView

    val raster = captured?.takeIf { it.first == slot }?.second
        ?: if (slot == IntSize.Zero) {
            null
        } else {
            svgRasters.get(novaSvgRasterKey(url, slot.width, slot.height))
        }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(asset.aspectRatio)
            .onSizeChanged { slot = it }
            .onGloballyPositioned { coordinates ->
                onScreen = coordinates.isNovaSvgOnScreen(rootView)
            }
    ) {
        if (raster != null) {
            NovaSvgRasterImage(bitmap = raster)
        } else if (slot == IntSize.Zero || !onScreen) {
            // onSizeChanged runs after this slot's first measure, and an off-screen
            // card should reserve its shape without creating a renderer or starting
            // a fallback image request.
            Box(Modifier.fillMaxSize())
        } else if (failedCaptureSize == slot) {
            // A WebView that cannot produce software pixels stayed alive forever,
            // repainting during every fling. Prefer Coil's SVG decoder after the
            // bounded capture attempts: simpler SVGs still render, and scrolling
            // no longer carries a Chromium surface that cannot be cached.
            val context = LocalContext.current
            AsyncImage(
                model = remember(context, url) {
                    ImageRequest.Builder(context)
                        .data(url)
                        .gifMediaCachePolicy(url)
                        .build()
                },
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        } else {
            // Slot size is part of the capture session. A resize needs fresh
            // attempts; a previously exhausted session left the new-size card as
            // a live WebView permanently.
            key(url, slot, asset) {
                NovaSvgWebView(
                    asset = asset,
                    url = url,
                    modifier = Modifier.fillMaxSize(),
                    onCaptured = { bitmap, width, height ->
                        val size = IntSize(width, height)
                        svgRasters.put(novaSvgRasterKey(url, width, height), bitmap)
                        captured = size to bitmap
                        failedCaptureSize = null
                    },
                    onCaptureFailed = {
                        debugNovaBio(
                            "svg=render-failed mode=static url=${novaLogSafeImageUrl(url)}"
                        )
                        failedCaptureSize = slot
                    }
                )
            }
        }
    }
}

/**
 * The card while it animates: a real renderer, mounted only while it is on screen.
 *
 * Two costs come back with it, and both are bounded rather than paid everywhere:
 * only documents that actually animate take this path, and the `WebView` exists
 * only while the card is inside the window. Scrolling it away disposes the view -
 * `AndroidView`'s `onRelease` destroys the renderer - and scrolling back loads it
 * again, which restarts the animation instead of resuming it. That is the honest
 * half of the trade: a restarted loop is invisible next to a card that froze on its
 * own first frame, and the alternative is a renderer per card in a list that may
 * hold thirty.
 */
@Composable
private fun NovaSvgLiveArtwork(url: String, asset: NovaSvgAsset) {
    // Same reason as [NovaDynamicSvg]: the slot is on screen, whichever card is
    // in it. Keying this on the URL would blank a live card whose replacement
    // happened to have the same bounds.
    var onScreen by remember { mutableStateOf(false) }
    val rootView = LocalView.current.rootView

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(asset.aspectRatio)
            .onGloballyPositioned { coordinates ->
                onScreen = coordinates.isNovaSvgOnScreen(rootView)
            }
    ) {
        if (onScreen) {
            key(url, asset) {
                // No capture callbacks: this card is never replaced by a frame.
                NovaSvgWebView(
                    asset = asset,
                    url = url,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

/**
 * Whether a card overlaps the window at all.
 *
 * `isAttached` matters as much as the bounds: a layout in a disposed composition
 * still reports the coordinates it last had, and a card that has left the tree must
 * not keep a renderer alive on the strength of a stale rectangle.
 */
internal fun LayoutCoordinates.isNovaSvgOnScreen(rootView: View): Boolean {
    if (!isAttached) return false
    val bounds = boundsInWindow()
    return novaSvgViewportOverlaps(
        left = bounds.left,
        top = bounds.top,
        right = bounds.right,
        bottom = bounds.bottom,
        viewportWidth = rootView.width.toFloat(),
        viewportHeight = rootView.height.toFloat()
    )
}

/**
 * Whether a laid-out rectangle overlaps the viewport.
 *
 * Split out from [isNovaSvgOnScreen] so the edge cases - a card immediately
 * above or below the fold, a zero-sized placeholder, a view not laid out yet -
 * are ordinary unit-testable geometry instead of a Compose frame.
 */
internal fun novaSvgViewportOverlaps(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    viewportWidth: Float,
    viewportHeight: Float
): Boolean {
    if (viewportWidth <= 0f || viewportHeight <= 0f) return false
    if (right <= left || bottom <= top) return false
    return right > 0f && bottom > 0f &&
        left < viewportWidth && top < viewportHeight
}

@Composable
private fun NovaSvgRasterImage(bitmap: Bitmap) {
    // Wrapped once per bitmap rather than per frame: `asImageBitmap` allocates, and
    // this is called from a composable that sits in a scrolling list.
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    Image(
        bitmap = image,
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        modifier = Modifier.fillMaxSize()
    )
}

@Suppress("DEPRECATION")
@Composable
private fun NovaSvgWebView(
    asset: NovaSvgAsset,
    url: String,
    modifier: Modifier,
    /**
     * Request the card be captured and released. Null for a card that animates: its
     * whole point is the frames after this one, so a capture would be the bug.
     */
    onCaptured: ((bitmap: Bitmap, width: Int, height: Int) -> Unit)? = null,
    onCaptureFailed: (() -> Unit)? = null
) {
    val html = remember(asset) { novaSvgHtml(asset.markup) }
    val captured = rememberUpdatedState(onCaptured)
    val failed = rememberUpdatedState(onCaptureFailed)
    // Keyed on the URL and asset: a session that has spent its capture attempts
    // on one card must not be inherited by the next one, or that card would
    // never be captured.
    val session = remember(url, asset) { NovaSvgCaptureSession() }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(AndroidColor.TRANSPARENT)
                settings.javaScriptEnabled = false
                settings.domStorageEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.loadsImagesAutomatically = true
                settings.blockNetworkImage = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.setSupportZoom(false)
                settings.builtInZoomControls = false
                settings.displayZoomControls = false
                settings.mediaPlaybackRequiresUserGesture = true
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                isFocusable = false
                isClickable = false
                // A disabled view does not consume touch, so the Compose card's
                // tap and the LazyColumn's scroll reach their owner. CSS/SMIL
                // animation still runs; it does not need input.
                isEnabled = false
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, finishedUrl: String?) {
                        val card = view
                        // The capture hands back the pixels and the caller swaps
                        // this view for them, which is what releases Chromium. A
                        // card that was never asked to be captured - an animated
                        // one - simply keeps rendering.
                        val onCaptured = captured.value ?: return
                        session.schedule(
                            view = card,
                            onCaptured = { bitmap ->
                                onCaptured(bitmap, card.width, card.height)
                            },
                            onExhausted = { failed.value?.invoke() }
                        )
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean = true
                    // The deprecated `shouldOverrideUrlLoading(WebView, String)`
                    // override is deliberately absent, not forgotten: the platform
                    // stopped calling it in API 24, and this app's floor is 31, so
                    // the copy that used to sit here was a branch that could never
                    // run - it only produced an OVERRIDE_DEPRECATION warning.
                }
                tag = url
                loadDataWithBaseURL("https://anilist.co/", html, "text/html", "UTF-8", null)
            }
        },
        update = { view ->
            if (view.tag != url) {
                view.tag = url
                view.loadDataWithBaseURL("https://anilist.co/", html, "text/html", "UTF-8", null)
            }
        },
        onRelease = { view ->
            // The order matters: a capture scheduled for the next frame must not
            // touch a destroyed WebView, and a page still loading must be stopped
            // before the view it is loading into goes away.
            session.released = true
            view.stopLoading()
            view.destroy()
        }
    )
}

/**
 * The sanitised document for [url], from the cache, from a request, or from the
 * request already made for an identical card.
 */
internal suspend fun loadNovaSvg(
    url: String,
    client: OkHttpClient = svgClient
): NovaSvgAsset? = (loadNovaImage(url, client) as? NovaImageLoadResult.Svg)?.asset

/**
 * One bounded fetch for any URL that might be an SVG, with result reuse.
 *
 * A successful SVG is stored in the in-memory markup cache and in the bounded
 * disk cache; an ambiguous raster's bytes are kept in a small probe cache so
 * Coil can decode them without a second network call. A failed response or an
 * oversized/malformed SVG is never put in any cache, so a later scroll can
 * retry instead of pinning an error.
 */
internal suspend fun loadNovaImage(
    url: String,
    client: OkHttpClient = svgClient,
    diskCache: NovaSvgDiskCache? = svgDiskCache
): NovaImageLoadResult {
    cachedNovaImageResult(url)?.let { return it }
    // KLIPY's terms and GIPHY's integration rules forbid durable copies of
    // provider media, the same reason Coil requests for them disable the disk
    // cache. An extensionless provider endpoint probed here must not read or
    // write the SVG disk cache either; in-memory reuse stays for the process.
    val durableCache = diskCache.takeUnless { isAnyGifProviderMediaUrl(url) }
    // The shared load lives on [novaMediaLoadScope] rather than in this
    // caller's coroutine. This function used to place a `CompletableDeferred`
    // in `svgInFlight` and complete it in a `finally` block: when a row
    // unloaded and cancelled its `LaunchedEffect`, that finally published
    // `Failed("not-started")` to every other card waiting on the same URL and
    // left the real download orphaned. The shared scope lets the bytes finish
    // and land in the caches; a cancelled waiter simply stops waiting.
    return sharedNovaMediaLoad(svgInFlight, url) {
        loadNovaImageShared(url, client, durableCache)
    }.await()
}

private suspend fun loadNovaImageShared(
    url: String,
    client: OkHttpClient,
    durableCache: NovaSvgDiskCache?
): NovaImageLoadResult = withContext(Dispatchers.IO) {
    // Another caller may have completed and filled the cache between the
    // outer lookup and this shared block starting.
    cachedNovaImageResult(url)?.let { return@withContext it }
    durableCache?.get(url)?.let { cached ->
        svgMarkup.put(url, cached)
        return@withContext NovaImageLoadResult.Svg(cached, null)
    }
    val fetched = fetchNovaImage(url, client)
    when (fetched) {
        is NovaImageLoadResult.Svg -> {
            svgMarkup.put(url, fetched.asset)
            durableCache?.put(url, fetched.asset)
        }
        is NovaImageLoadResult.Raster -> fetched.bytes?.let { bytes ->
            rasterProbeCache.put(url, NovaProbedRaster(bytes, fetched.mimeType))
        }
        is NovaImageLoadResult.Failed -> {
            debugNovaBio(
                "svg=load-failed reason=${fetched.reason} " +
                    "url=${novaLogSafeImageUrl(url)}"
            )
        }
    }
    fetched
}

/** Normalises `image/svg+xml; charset=utf-8` to its lower-case MIME type. */
internal fun normalizeNovaContentType(contentType: String?): String? {
    val mime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
    return mime?.takeIf { it.isNotEmpty() }
}

internal fun isNovaSvgContentType(contentType: String?): Boolean =
    normalizeNovaContentType(contentType) == "image/svg+xml"

private fun isNovaRasterContentType(mime: String?): Boolean =
    mime != null && mime.startsWith("image/") && mime != "image/svg+xml"

/**
 * Whether raw bytes begin with an SVG document rather than a raster or an HTML
 * wrapper. XML declarations, comments and a doctype may precede the root.
 */
internal fun novaSvgLooksLikeDocument(bytes: ByteArray): Boolean {
    if (bytes.isEmpty()) return false
    val limit = minOf(bytes.size, 4096)
    for (i in 0 until limit) {
        val value = bytes[i].toInt() and 0xff
        if (value == 0) return false
        if (value < 0x09 || value in 0x0E..0x1F) return false
    }
    var text = String(bytes, 0, limit, Charsets.UTF_8).removePrefix("\uFEFF").trimStart()
    if (!text.startsWith("<")) return false
    while (true) {
        text = text.trimStart()
        when {
            text.startsWith("<?") -> {
                val end = text.indexOf("?>")
                if (end < 0) return false
                text = text.substring(end + 2)
            }
            text.startsWith("<!--") -> {
                val end = text.indexOf("-->")
                if (end < 0) return false
                text = text.substring(end + 3)
            }
            text.startsWith("<!DOCTYPE", ignoreCase = true) -> {
                val end = text.indexOf('>')
                if (end < 0) return false
                text = text.substring(end + 1)
            }
            else -> break
        }
    }
    if (!text.startsWith("<svg", ignoreCase = true)) return false
    return text.length == 4 || text[4].isWhitespace() || text[4] == '>' || text[4] == '/'
}

/**
 * Turns response bytes into a sanitised asset, or null when this is not a
 * usable SVG. The body check is what keeps a mislabelled PNG or a malformed
 * response from being treated as a document.
 */
internal fun decodeNovaSvgAsset(
    bytes: ByteArray,
    contentType: String?
): NovaSvgAsset? {
    val mime = normalizeNovaContentType(contentType)
    if (isNovaRasterContentType(mime)) return null
    if (!novaSvgLooksLikeDocument(bytes)) return null
    val text = bytes.toString(Charsets.UTF_8)
    val sanitized = sanitizeNovaSvg(text) ?: return null
    return NovaSvgAsset(
        markup = sanitized,
        aspectRatio = novaSvgAspect(sanitized),
        animated = novaSvgIsAnimated(sanitized)
    )
}

internal fun fetchNovaImage(
    url: String,
    client: OkHttpClient = svgClient
): NovaImageLoadResult = try {
    val request = Request.Builder().url(url).get().build()
    client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
            NovaImageLoadResult.Failed("http-${response.code}")
        } else {
            handleNovaImageResponse(url, response)
        }
    }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    // A blocked host, a timeout and an offline device are the same answer here:
    // the card falls back to the image path. Logging a stack trace for a
    // decorative banner would drown the failures that matter.
    NovaImageLoadResult.Failed("network")
}

private fun handleNovaImageResponse(url: String, response: Response): NovaImageLoadResult {
    val contentType = response.header("Content-Type")
    val mime = normalizeNovaContentType(contentType)
    val body = response.body ?: return NovaImageLoadResult.Failed("empty-body")
    if (body.contentLength() > MAX_SVG_BYTES) return novaOversizeResult(mime)
    val bytes = readNovaImageBytes(body.source()) ?: return novaOversizeResult(mime)
    return classifyNovaImageBytes(url, bytes, contentType, mime)
}

private fun novaOversizeResult(mime: String?): NovaImageLoadResult =
    if (isNovaRasterContentType(mime)) {
        NovaImageLoadResult.Raster(null, mime)
    } else {
        NovaImageLoadResult.Failed("oversize")
    }

private fun readNovaImageBytes(source: BufferedSource): ByteArray? {
    val buffer = Buffer()
    var total = 0L
    while (true) {
        val read = source.read(buffer, 8192L)
        if (read <= 0L) break
        total += read
        if (total > MAX_SVG_BYTES) return null
    }
    return buffer.readByteArray()
}

private fun classifyNovaImageBytes(
    url: String,
    bytes: ByteArray,
    contentType: String?,
    mime: String?
): NovaImageLoadResult {
    // Content wins over a mislabelled Content-Type: a server that serves an SVG
    // as image/png must still reach the SVG renderer, and a PNG body never
    // passes the document check.
    if (novaSvgLooksLikeDocument(bytes)) {
        val asset = decodeNovaSvgAsset(bytes, null)
        if (asset != null) {
            val reason = when {
                isNovaSvgContentType(contentType) -> "mime"
                novaImageSourceKind(url) == NovaImageSourceKind.Svg -> "url"
                else -> "content"
            }
            debugNovaBio(
                "svg=identified reason=$reason mime=${mime ?: "unknown"} " +
                    "url=${novaLogSafeImageUrl(url)}"
            )
            return NovaImageLoadResult.Svg(asset, mime)
        }
    }
    if (isNovaRasterContentType(mime)) {
        return NovaImageLoadResult.Raster(bytes, mime)
    }
    if (isNovaSvgContentType(contentType)) {
        debugNovaBio(
            "svg=malformed mime=${mime ?: "unknown"} " +
                "url=${novaLogSafeImageUrl(url)}"
        )
        return NovaImageLoadResult.Failed("malformed-svg")
    }
    return NovaImageLoadResult.Raster(bytes, mime)
}

/**
 * The SVG document, and nothing that can act.
 *
 * A remote SVG is HTML's sibling: it can carry `<script>`, `onload` handlers and
 * `javascript:` hrefs. JavaScript is disabled in the WebView as well, but
 * sanitising here means a future caller cannot lose that protection by rendering
 * the same markup somewhere else. The document is cut from the first `<svg>` to
 * the last `</svg>` so an XML prolog or a wrapper page does not become the
 * document body.
 */
internal fun sanitizeNovaSvg(source: String): String? {
    val start = source.indexOf("<svg", ignoreCase = true)
    if (start < 0) return null
    val end = source.lastIndexOf("</svg>", ignoreCase = true)
    // An unclosed root is not a document we can hand to Chromium; rejecting it
    // here also keeps malformed responses out of the markup cache.
    if (end <= start) return null
    var svg = source.substring(start, end + 6)

    svg = SVG_SCRIPT.replace(svg, "")
    svg = SVG_EVENT_ATTRIBUTE.replace(svg, "")
    svg = SVG_JAVASCRIPT_URL.replace(svg, "")
    svg = SVG_IMPORT.replace(svg, "")
    svg = SVG_FOREIGN_OBJECT.replace(svg, "")
    svg = SVG_ACTIVE_TAG.replace(svg, "")
    return svg
}

/**
 * The aspect ratio the SVG asks for, so layout reserves the right height before
 * Chromium paints.
 *
 * `viewBox` wins over `width`/`height`: a card is usually written
 * `width="100%" viewBox="0 0 1200 630"`, and the percentage says nothing about
 * shape. The result is clamped to a sane portrait-to-landscape band so a
 * malformed `viewBox` cannot reserve a 40-screen-tall card.
 */
internal fun novaSvgAspect(markup: String): Float {
    val root = novaSvgRootTag(markup) ?: return DEFAULT_SVG_ASPECT
    val viewBox = SVG_VIEW_BOX.find(root)?.groupValues?.get(1)
    if (viewBox != null) {
        val values = viewBox.trim().split(Regex("""[\s,]+""")).mapNotNull { it.toFloatOrNull() }
        if (values.size == 4 && values[2].isFinite() && values[3].isFinite() &&
            values[2] > 0f && values[3] > 0f
        ) {
            return (values[2] / values[3]).coerceIn(0.35f, 4f)
        }
    }
    val width = SVG_WIDTH.find(root)?.groupValues?.get(1)?.toFloatOrNull()
    val height = SVG_HEIGHT.find(root)?.groupValues?.get(1)?.toFloatOrNull()
    if (width != null && height != null && width.isFinite() && height.isFinite() &&
        width > 0f && height > 0f
    ) {
        return (width / height).coerceIn(0.35f, 4f)
    }
    return DEFAULT_SVG_ASPECT
}

/** The opening `<svg …>` tag, quote-aware so a `>` inside an attribute cannot cut it. */
private fun novaSvgRootTag(markup: String): String? {
    val start = markup.indexOf("<svg", ignoreCase = true)
    if (start < 0) return null
    val end = findNovaHtmlTagEnd(markup, start)
    if (end < 0) return null
    return markup.substring(start, end + 1)
}

/**
 * A transparent page whose only child is the SVG.
 *
 * `width:100%` and `height:auto` let the SVG scale to the Compose slot instead of
 * its authored pixel width; `overflow:hidden` stops a stray element from drawing
 * a scrollbar inside a card that is not scrollable.
 */
private fun novaSvgHtml(svg: String): String = buildString {
    append("<!doctype html><html><head>")
    append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1\">")
    append("<style>")
    append("html,body{margin:0;padding:0;background:transparent;overflow:hidden;}")
    append("svg{display:block;width:100%;height:auto;max-width:100%;}")
    append("img{max-width:100%;height:auto;}")
    append("</style></head><body>")
    append(svg)
    append("</body></html>")
}
