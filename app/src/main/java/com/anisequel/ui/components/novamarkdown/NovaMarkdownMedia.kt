package com.anisequel.ui.components.novamarkdown

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.size.Dimension
import coil.size.Size
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.ShimmerBox
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.rememberShimmerPhase
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.gifMediaCachePolicy
import com.anisequel.ui.components.openExternalUrlOrCopy
import com.anisequel.ui.components.detail.PersonPortraitViewer
import com.anisequel.ui.components.expressive.ExpressiveShapes

@Composable
internal fun NovaImageBlock(image: NovaBlock.Image) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = image.align.toContentAlignment()
    ) {
        NovaImageContent(
            url = image.url,
            alt = image.alt,
            targetUrl = image.targetUrl,
            width = image.width,
            height = image.height,
            block = true
        )
    }
}

/**
 * One picture inside a sentence or an icon row.
 *
 * It deliberately does not fill the width: a 50dp icon in a row of five has to
 * stay 50dp and sit beside the next one, not take a column of its own. The old
 * renderer wrapped every inline image in `fillMaxWidth`, which is why a social
 * row stacked vertically.
 */
@Composable
internal fun NovaInlinePicture(
    image: NovaInline.Image,
    targetUrl: String?
) {
    NovaImageContent(
        url = image.url,
        alt = image.alt,
        targetUrl = targetUrl,
        width = image.width,
        height = image.height,
        block = false
    )
}

/**
 * One image, whichever kind of source it has.
 *
 * Raster and GIF artwork goes through Coil. An SVG goes through
 * [NovaDynamicSvg], because AniList's live profile cards are not the flat SVG
 * `coil-svg` can draw: they nest `data:` images and embed WOFF2 fonts, and
 * AndroidSVG renders those as a blank card. The split is by URL, once, here.
 *
 * Every image is tappable. AniList opens the picture itself when the markup gives
 * it no target, and an image that looks like a picture but behaves like a
 * decoration is a broken link the reader cannot see.
 */
@Composable
private fun NovaImageContent(
    url: String,
    alt: String?,
    targetUrl: String?,
    width: String?,
    height: String?,
    block: Boolean
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    remember(context.applicationContext) {
        configureNovaSvgDiskCache(context.applicationContext)
    }
    // Only a fallback for a container that reports no width at all (a
    // horizontally scrolling parent). The measured width below is the rule:
    // the rendered size and the decode budget are both derived from it, so
    // they cannot disagree, and neither is the device's screen width by
    // accident - a bio inside a sheet or a spoiler is narrower than the phone.
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val interactionSource = remember { MutableInteractionSource() }
    val tapUrl = targetUrl ?: url
    val sourceKind = remember(url) { novaImageSourceKind(url) }
    // Coil 2.7 has no data-URI fetcher. Decode a base64 raster off the main
    // thread so the renderer hands Coil bytes instead of a string it cannot
    // fetch; this is what keeps base64 GIFs in a bio animating through
    // ImageDecoderDecoder without decoding megabytes during composition.
    val isDataUri = remember(url) {
        url.trim().startsWith("data:image/", ignoreCase = true)
    }
    // Seed from the shared process cache so scrolling a comment back does not
    // decode the base64 again or hand Coil a new ByteArray (which was also a
    // memory-cache miss because the model's identity changed).
    val cachedDataUri = remember(url, isDataUri) {
        if (isDataUri) NovaMediaMemory.dataUri(url) else null
    }
    var dataUriBytes by remember(url) { mutableStateOf(cachedDataUri) }
    var dataUriReady by remember(url) {
        mutableStateOf(!isDataUri || cachedDataUri != null)
    }
    if (isDataUri && !dataUriReady) {
        LaunchedEffect(url) {
            dataUriBytes = loadNovaDataUriBytes(url)
            dataUriReady = true
        }
    }
    // Extensionless endpoints that are not known SVG hosts get exactly one
    // bounded probe. Its result is reused below, both for SVG markup and for
    // raster bytes handed to Coil, instead of downloading the URL twice. The
    // probe waits until the picture's slot is in the viewport, matching the SVG
    // load gate; composing a long bio used to probe every extensionless card
    // below the fold before the reader had scrolled to the first one.
    // Seed from the in-memory probe caches. Without this a reloaded row reset
    // `probeResult` to null, showed the pending plate and re-entered the
    // viewport gate even though the asset or raster bytes were already cached.
    val cachedProbe = remember(url, sourceKind) {
        if (sourceKind == NovaImageSourceKind.Probe) cachedNovaImageResult(url) else null
    }
    var probeResult by remember(url) { mutableStateOf<NovaImageLoadResult?>(cachedProbe) }
    var probeVisible by remember { mutableStateOf(false) }
    val rootView = LocalView.current.rootView
    if (sourceKind == NovaImageSourceKind.Probe && probeResult == null) {
        LaunchedEffect(url) {
            snapshotFlow { probeVisible }.first { it }
            probeResult = loadNovaImage(url)
        }
    }
    BoxWithConstraints(
        modifier = if (sourceKind == NovaImageSourceKind.Probe) {
            Modifier.onGloballyPositioned { coordinates ->
                probeVisible = coordinates.isNovaSvgOnScreen(rootView)
            }
        } else {
            Modifier
        }
    ) {
        val availableWidthDp = if (maxWidth != Dp.Infinity) {
            maxWidth.value.toInt().coerceAtLeast(1)
        } else {
            screenWidthDp
        }
        when (sourceKind) {
            NovaImageSourceKind.Svg -> NovaImageContentMeasured(
                url = url,
                alt = alt,
                width = width,
                height = height,
                tapUrl = tapUrl,
                isSvg = true,
                block = block,
                availableWidthDp = availableWidthDp,
                density = density,
                context = context,
                interactionSource = interactionSource
            )

            NovaImageSourceKind.Raster -> NovaImageContentMeasured(
                url = url,
                alt = alt,
                width = width,
                height = height,
                tapUrl = tapUrl,
                isSvg = false,
                block = block,
                availableWidthDp = availableWidthDp,
                density = density,
                context = context,
                interactionSource = interactionSource,
                rasterBytes = dataUriBytes,
                probePending = !dataUriReady
            )

            NovaImageSourceKind.Probe -> when (val result = probeResult) {
                null -> NovaImageContentMeasured(
                    url = url,
                    alt = alt,
                    width = width,
                    height = height,
                    tapUrl = tapUrl,
                    isSvg = false,
                    block = block,
                    availableWidthDp = availableWidthDp,
                    density = density,
                    context = context,
                    interactionSource = interactionSource,
                    probePending = true
                )

                is NovaImageLoadResult.Svg -> NovaImageContentMeasured(
                    url = url,
                    alt = alt,
                    width = width,
                    height = height,
                    tapUrl = tapUrl,
                    isSvg = true,
                    block = block,
                    availableWidthDp = availableWidthDp,
                    density = density,
                    context = context,
                    interactionSource = interactionSource,
                    svgAsset = result.asset
                )

                is NovaImageLoadResult.Raster -> NovaImageContentMeasured(
                    url = url,
                    alt = alt,
                    width = width,
                    height = height,
                    tapUrl = tapUrl,
                    isSvg = false,
                    block = block,
                    availableWidthDp = availableWidthDp,
                    density = density,
                    context = context,
                    interactionSource = interactionSource,
                    rasterBytes = result.bytes
                )

                is NovaImageLoadResult.Failed -> NovaImageContentMeasured(
                    url = url,
                    alt = alt,
                    width = width,
                    height = height,
                    tapUrl = tapUrl,
                    isSvg = false,
                    block = block,
                    availableWidthDp = availableWidthDp,
                    density = density,
                    context = context,
                    interactionSource = interactionSource
                )
            }
        }
    }
}

@Composable
private fun NovaImageContentMeasured(
    url: String,
    alt: String?,
    width: String?,
    height: String?,
    tapUrl: String,
    isSvg: Boolean,
    block: Boolean,
    availableWidthDp: Int,
    density: Density,
    context: android.content.Context,
    interactionSource: MutableInteractionSource,
    svgAsset: NovaSvgAsset? = null,
    rasterBytes: ByteArray? = null,
    probePending: Boolean = false
) {
    // No background behind the picture. AniList's social links are transparent
    // PNGs, and painting a container behind every image drew a dark rounded card
    // around each icon - five boxes where the author uploaded five logos.
    val maxHeightDp = LocalNovaRenderScope.current.maxImageHeightDp
    val mediaModifier = novaImageSizeModifier(width, height, block, availableWidthDp, maxHeightDp)
        .clip(MaterialTheme.shapes.medium)

    // A declared size is also a decode budget. Without this, five 50dp icons are
    // decoded at whatever the source file happens to be - the social art on the
    // profiles that exposed this bug is several times the 50x60 it is drawn at.
    // The budget comes from the measured container width - the same number the
    // size modifier lays the picture out against - so a percentage or a
    // size-less image is decoded at the width it will actually be drawn at, in
    // this sheet, card or spoiler, not at the width of the phone. Coil
    // downsamples to the request but never upscales past the source, so
    // budgeting the available width cannot enlarge a small file: it only stops
    // a huge one being decoded at full resolution. SVGs go through the WebView
    // below, so there is no Coil request to size.
    val model = remember(
        context,
        url,
        width,
        height,
        density,
        availableWidthDp,
        maxHeightDp,
        rasterBytes
    ) {
        if (isSvg) return@remember url

        val (decodeWidthDp, decodeHeightDp) =
            novaImageDecodeDp(width, height, availableWidthDp, maxHeightDp)
        ImageRequest.Builder(context)
            // An extensionless raster probe already downloaded these bytes;
            // Coil still does the decoding, animation and drawing as usual.
            .data(rasterBytes ?: url)
            .gifMediaCachePolicy(url)
            // A slow CDN should fade the artwork in rather than pop it over the
            // placeholder; this adds no extra request.
            .crossfade(true)
            .apply {
                if (decodeWidthDp != null || decodeHeightDp != null) {
                    size(
                        Size(
                            decodeWidthDp.toDecodeDimension(density),
                            decodeHeightDp.toDecodeDimension(density)
                        )
                    )
                }
            }
            .build()
    }

    // Tapping an unlinked picture opens the app's existing full-screen image
    // viewer rather than handing the URL to a browser. A linked image still opens
    // the link the author gave it; the viewer always receives the original image
    // URL, never a downsampled or thumbnail copy.
    var showViewer by remember(url) { mutableStateOf(false) }
    if (showViewer) {
        PersonPortraitViewer(
            url = url,
            name = alt,
            onDismiss = { showViewer = false }
        )
    }

    val fillsBox = block || novaImageWidthPercent(width) != null
    // The aspect this URL had the last time it was measured in this process.
    // The loading plate uses it so a reloaded GIF or photo keeps its old height
    // instead of snapping from the landscape default to the real artwork.
    val rememberedAspect = NovaMediaMemory.placement(url)
    // Raster artwork is measured at its decoded size, which the decode budget
    // above already tied to the box it will sit in; filling again would undo
    // the intrinsic sizing of a size-less block image. An SVG has no decoded
    // bitmap to measure, so its slot fills the box the size modifier reserved.
    val contentModifier = if (isSvg) Modifier.fillMaxWidth() else Modifier

    Box(
        modifier = mediaModifier
            // The waiting plate is one shape and the artwork is another, so the
            // difference is a size change rather than a redraw. Settling it on the
            // layout spring is what stops a spoiler's picture from snapping the
            // text under it down the page the instant the bytes land.
            .animateContentSize(animationSpec = ExpressiveMotion.FastSpatialSize)
            .bouncyPress(interactionSource = interactionSource)
            .clickable(interactionSource = interactionSource) {
                if (tapUrl == url) {
                    showViewer = true
                } else {
                    openExternalUrlOrCopy(context, tapUrl)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (probePending) {
            NovaImagePending(fillsBox = fillsBox, aspectRatio = rememberedAspect)
        } else if (isSvg) {
            NovaDynamicSvg(
                url = url,
                contentDescription = alt,
                modifier = contentModifier,
                preloadedAsset = svgAsset
            )
        } else {
            // The app's ImageLoader registers ImageDecoderDecoder, so GIF and
            // animated WebP assets - including extensionless probes handed over
            // as bytes - keep animating here instead of flattening to one frame.
            SubcomposeAsyncImage(
                model = model,
                contentDescription = alt ?: "Markdown image",
                modifier = contentModifier,
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.Medium,
                // A picture that has not arrived, and one that never will, are
                // drawn small. `placeholder`/`error` painters were stretched to
                // the box by `contentScale = Fit`, so a wide block image that
                // failed drew a full-bleed warning triangle the size of the
                // artwork it was standing in for - and a bio's whole page became
                // a warning sign because one GIF was missing.
                loading = {
                    NovaImagePending(fillsBox = fillsBox, aspectRatio = rememberedAspect)
                },
                error = { NovaImageUnavailable() },
                onSuccess = { success ->
                    recordNovaRasterPlacement(url, success.result.drawable)
                }
            )
        }
    }
}

/**
 * Where the picture will be, while it is on its way.
 *
 * ## Why a block image gets a plate and an icon does not
 *
 * A block image is the whole point of the block: a spoiler that is hiding a
 * screenshot or a card. Its placeholder used to be a 28dp spinner, which on an
 * image with no declared height *was* the box - so a revealed spoiler showed a
 * dot, then a full-width picture, and the article under it jumped. The plate is
 * the app's own skeleton (see [ShimmerBox]) at a landscape shape, so the wait
 * looks like the artwork arriving rather than like the page failing to draw.
 *
 * An inline picture is usually a 50dp icon or a logo in a row of them, and the
 * container deliberately paints nothing behind a loaded one (AniList's social
 * art is transparent). A shimmering plate there would draw a box around an icon
 * that is about to become transparent, so the small gated spinner stays: it says
 * "not yet" without claiming a shape the picture will not have, and it stops
 * with the Activity like every other loader in the app.
 */
@Composable
private fun NovaImagePending(fillsBox: Boolean, aspectRatio: Float? = null) {
    if (!fillsBox) {
        ExpressiveLoadingIndicator(
            modifier = Modifier.size(28.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        )
        return
    }
    // The block is inside the markdown column, which composes the whole article.
    // Its plate therefore outlived the viewport and kept a shimmer transition
    // running for a picture nobody had scrolled to. The fetch is still Coil's; only
    // the sweep waits for the block to be on screen.
    val hostView = LocalView.current
    var visible by remember { mutableStateOf(false) }
    // A remembered placement wins when there is one; the landscape default is
    // still what a first-ever load uses. The literal call stays here because
    // the placeholder regression test pins it.
    val plateModifier = if (aspectRatio != null) {
        Modifier.fillMaxWidth().aspectRatio(aspectRatio)
    } else {
        Modifier.fillMaxWidth().aspectRatio(NOVA_IMAGE_PENDING_ASPECT)
    }
    Box(
        modifier = plateModifier
            .onGloballyPositioned { coordinates ->
                if (!coordinates.isAttached || hostView.width <= 0 || hostView.height <= 0) {
                    if (visible) visible = false
                    return@onGloballyPositioned
                }
                val bounds = coordinates.boundsInWindow()
                val next = bounds.right > 0f &&
                    bounds.left < hostView.width &&
                    bounds.bottom > 0f &&
                    bounds.top < hostView.height
                if (visible != next) visible = next
            }
    ) {
        val phase = if (visible) {
            rememberShimmerPhase()
        } else {
            remember { mutableFloatStateOf(0f) }
        }
        ShimmerBox(
            modifier = Modifier.fillMaxSize(),
            shape = MaterialTheme.shapes.medium,
            phase = phase
        )
    }
}

/**
 * The shape a block image's placeholder takes while its bytes are on the wire.
 *
 * Landscape, because that is what a bio's block images almost always are - a
 * banner, a screenshot, an AniList card - and a plate that is too *tall* would
 * shrink the page back up as it loads, which is the jump this is here to avoid.
 */
private const val NOVA_IMAGE_PENDING_ASPECT = 16f / 10f

/**
 * The honest state for an image that will not load: a sentence, not a triangle.
 *
 * It is deliberately the size of a line of text. The block's box already reserved
 * the artwork's dimensions, so an error that filled it drew the biggest thing on
 * the page over the smallest amount of information - a warning sign about a
 * missing decoration. The tap still opens the picture's own URL, which is the one
 * thing a reader can still do with it.
 */
@Composable
private fun NovaImageUnavailable(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f))
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("nova_markdown_image_unavailable")
    ) {
        Icon(
            imageVector = AppVectorIcons.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = "Couldn't load this image",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Remembers a decoded picture's shape so a reload reserves the same slot.
 *
 * The drawable's intrinsic size is the source artwork's aspect ratio, which is
 * the number the block actually took once Coil laid it out. Recording it here
 * is what lets [NovaImagePending] use the real shape on the next composition.
 */
private fun recordNovaRasterPlacement(url: String, drawable: android.graphics.drawable.Drawable?) {
    if (drawable == null) return
    val width = drawable.intrinsicWidth
    val height = drawable.intrinsicHeight
    if (width > 0 && height > 0) {
        NovaMediaMemory.rememberPlacement(url, width.toFloat() / height.toFloat())
    }
}

/** An undefined budget tells Coil to fit whichever dimension the view leaves free. */
private fun Int?.toDecodeDimension(density: Density): Dimension =
    this?.let { with(density) { it.dp.roundToPx() } }?.let(::Dimension)
        ?: Size.ORIGINAL.width

/**
 * The box an image occupies, before its own content is drawn.
 *
 * A declared percentage takes that share of the measured container; a
 * declared width takes that many dp, still coerced by the parent's
 * constraints. With no declared width the picture keeps the file's own size
 * in both cases - a block image is capped at the container width but not
 * enlarged to it, and an inline one keeps the intrinsic size that lets an
 * icon row measure several pictures on one line. This used to fill the
 * column for every block image, so a 200px strip in a 400dp column was drawn
 * 400dp wide and upscaled; Dartotsu's renderer and Dantotsu's `max-width:
 * 100%` both cap instead of stretch, which is what this now does.
 * [availableWidthDp] is that measured container width - the same number the
 * decode budget in [novaImageDecodeDp] is derived from.
 */
private fun novaImageSizeModifier(
    width: String?,
    height: String?,
    block: Boolean,
    availableWidthDp: Int,
    maxHeightDp: Int? = null
): Modifier {
    val heightLimit = maxHeightDp?.takeIf { it > 0 }
        ?.coerceAtMost(NOVA_MAX_IMAGE_HEIGHT_DP)
        ?: NOVA_MAX_IMAGE_HEIGHT_DP
    var modifier = Modifier.heightIn(max = heightLimit.dp)
    val fraction = novaImageWidthPercent(width)
    val widthDp = novaImageWidthDp(width)
    when {
        fraction != null -> modifier = modifier.fillMaxWidth(fraction)
        widthDp != null -> modifier = modifier.width(widthDp.dp)
        block -> modifier = modifier.widthIn(max = availableWidthDp.dp)
    }
    novaImageHeightDp(height)?.let { modifier = modifier.height(it.coerceAtMost(heightLimit).dp) }
    return modifier
}

/**
 * The video embed: a poster frame with a play badge, not a line of text about a video.
 *
 * ## Why this is a card and not the row it was
 *
 * `youtube(id)` and `webm(url)` used to draw a small outlined row - a play glyph, the
 * words "Watch on YouTube" and the URL - for what is the most visual thing a bio can
 * contain. A reader scrolling a profile saw a link where the author had posted a
 * video, and the poster frame was never shown at all.
 *
 * Dantotsu's AniMarkdown draws this as a 16:9 `.yt-embed` (its WebView widget: the
 * `hqdefault` frame, a red play badge, `object-fit: cover`) and that shape is the part
 * worth having here: the frame is the video's own artwork, so the card is recognisable
 * before it is read. The interactive part of Dantotsu's widget - swapping an `<iframe>`
 * in on tap - has no counterpart in a Compose bio that opens links, so a tap opens the
 * video the way every other embed in this renderer does.
 *
 * A `webm`/`mp4` clip has no poster frame to ask a service for, so it gets the same
 * card without the artwork: a dark 16:9 plate, the same badge, and the clip's own file
 * name under it.
 */
@Composable
internal fun NovaVideo(video: NovaBlock.Video) {
    // The card is intentionally full width - a centered 16:9 player is still
    // 16:9 at column width - but the alignment is consumed here rather than
    // dropped, so a centered or right-aligned embed follows the same rule as
    // every other block instead of silently ignoring its `~~~`.
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = video.align.toContentAlignment()
    ) {
        NovaVideoCard(video)
    }
}

@Composable
private fun NovaVideoCard(video: NovaBlock.Video) {
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }
    val thumbnail = novaYouTubeThumbnail(video.url)
    val caption = if (video.youtube) "Watch on YouTube" else "Watch this clip"
    val detail = if (video.youtube) {
        novaVideoHost(video.url)
    } else {
        video.url.substringAfterLast('/').substringBefore('?').ifBlank { video.url }
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = CardDefaults.outlinedCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            // The clip is for the press indication, not for the card: `clickable` is on
            // this node, outside the `Surface`, so its ripple would paint over square
            // corners - the shape the card is not.
            .clip(MaterialTheme.shapes.medium)
            .bouncyPress(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                // The whole card is one target, and a screen reader has to be told
                // what it does: the play badge and the caption are drawn, not spoken.
                onClickLabel = "Open the video"
            ) {
                openExternalUrlOrCopy(context, video.url)
            }
            .testTag("nova_video_embed")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(MEDIA_EMBED_ASPECT)
                    .background(
                        if (thumbnail != null) Color.Black
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnail != null) {
                    AsyncImage(
                        model = remember(context, thumbnail) {
                            ImageRequest.Builder(context)
                                .data(thumbnail)
                                // A poster is a placeholder for a link, not artwork the
                                // reader is looking at; a slow CDN should not pop it in.
                                .crossfade(true)
                                .build()
                        },
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        // `Crop` is what makes `hqdefault` usable: the frame is 4:3 with
                        // black bars above and below the picture, and the bars are what
                        // the card is not allowed to show.
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.Medium
                    )
                }

                // No second glyph on a poster-less plate: the badge already says
                // "video", and a file-type icon behind it drew two shapes in the same
                // centre. The clip's file name is in the caption under the plate.
                MediaEmbedPlayBadge()
            }

            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = AppVectorIcons.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/** A 16:9 plate for a video embed, the shape every player and Dantotsu's widget use. */
private const val MEDIA_EMBED_ASPECT = 16f / 9f

/**
 * The play badge over a poster: a red rounded plate with a white triangle.
 *
 * Red because that is the cue that makes the surface read as a video rather than as a
 * picture with a link under it, and drawn as its own composable so the poster and the
 * poster-less clip card wear the identical badge.
 */
@Composable
private fun MediaEmbedPlayBadge() {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ExpressiveShapes.MediumCorner))
            .background(Color(0xD9F22B2B))
            .size(width = 56.dp, height = 38.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = AppVectorIcons.Play,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(22.dp)
        )
    }
}
