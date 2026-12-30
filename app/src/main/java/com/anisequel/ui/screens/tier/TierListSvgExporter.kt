package com.anisequel.ui.screens.tier

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import com.anisequel.domain.tier.TierAssignment
import com.anisequel.domain.tier.TierCandidate
import com.anisequel.domain.tier.TierDefinition
import coil.size.Scale
import com.anisequel.domain.tier.TierDisplay
import com.anisequel.domain.tier.TierListSvg
import com.anisequel.domain.tier.TierPosterFit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * Renders a tier board as one self-contained SVG document.
 *
 * The PNG exporter is the picture of the board; this is the document itself -
 * text stays text and the file is sharp at any size, which is what
 * [TierListSvg] was written for before anything in the UI called it. Laying out
 * goes through the same [planTierExport] the PNG render uses, dressed tiers and
 * palette included, so the two formats export the same board in the same style
 * and differ only in raster versus vector.
 *
 * ## Posters are fetched one at a time and embedded
 *
 * [TierListSvg.write] takes the posters already assembled as `data:` URIs, and
 * the assembled strings are the file: a few hundred titles is tens of megabytes
 * of base64 that has to exist somewhere before the document can be written.
 * Fetching in parallel batches the way the PNG path does would hold a batch of
 * decoded bitmaps beside the strings already kept, for a format whose whole
 * point is a file somebody opens later - the wait is worth less than the heap.
 * So: one poster at a time, JPEG-encoded (a photographic cover at SVG scale
 * does not need PNG's lossless bytes), base64 kept, bitmap recycled. A poster
 * that fails to load embeds nothing and its tile draws the fill with the caption
 * still legible - the same answer the PNG exporter gives a 404.
 *
 * The decode size is twice the tile's layout size, capped: an SVG tile is
 * 72 units and the document is usually viewed well above that, but embedding a
 * full-resolution cover per title would make the file an order of magnitude
 * larger for detail a 144px-wide tile cannot show at any sane zoom.
 */
internal suspend fun renderTierListSvg(
    context: Context,
    listName: String,
    tiers: List<TierDefinition>,
    assignment: TierAssignment,
    candidates: List<TierCandidate>,
    display: TierDisplay,
    titleOptions: TierExportTitleOptions = TierExportTitleOptions(),
    style: TierExportStyleOptions = TierExportStyleOptions(),
    onProgress: suspend (Float) -> Unit = {}
): String? = withContext(Dispatchers.Default) {
    onProgress(0f)
    val plan = planTierExport(
        listName = listName,
        tiers = tiers,
        assignment = assignment,
        candidates = candidates,
        display = display,
        titleOptions = titleOptions,
        style = style
    ) ?: return@withContext null
    onProgress(EXPORT_PROGRESS_LAYOUT)

    val candidateById = candidates.associateBy { it.mediaId }
    val boxes = plan.layout.items
    val total = boxes.size.coerceAtLeast(1)
    val embedded = HashMap<Int, String>(boxes.size)
    var done = 0
    for (box in boxes) {
        val url = candidateById[box.mediaId]?.coverUrl
        if (!url.isNullOrBlank()) {
            val bitmap = loadExportPoster(
                context = context,
                url = url,
                widthPx = (box.width * SVG_POSTER_SCALE).roundToInt().coerceIn(1, SVG_POSTER_MAX_PX),
                heightPx = (box.posterHeight * SVG_POSTER_SCALE).roundToInt()
                    .coerceIn(1, SVG_POSTER_MAX_PX),
                scale = if (display.posterFit == TierPosterFit.FIT) Scale.FIT else Scale.FILL
            )
            if (bitmap != null) {
                try {
                    bitmap.toJpegDataUri()?.let { embedded[box.mediaId] = it }
                } finally {
                    bitmap.recycle()
                }
            }
        }
        done += 1
        onProgress(EXPORT_PROGRESS_LAYOUT + done.toFloat() / total * (1f - EXPORT_PROGRESS_LAYOUT))
    }

    try {
        TierListSvg.write(
            layout = plan.layout,
            tiers = plan.tiers,
            candidates = candidates,
            embeddedPosters = embedded,
            palette = plan.palette,
            display = display,
            // The heading choices the PNG painter has always honoured. The
            // writer used to receive none of them, so an SVG export drew a
            // fixed heading even when the reader had hidden or restyled it -
            // the one format that ignored the sheet's own controls.
            showHeading = titleOptions.showTitle,
            headingFontFamily = titleOptions.font.family,
            headingScale = titleOptions.size.scale,
            headingCentered = titleOptions.align == TierExportTitleAlign.CENTER,
            headingHeight = titleOptions.headerHeight,
            backgroundMode = plan.backgroundMode,
            backgroundStrength = plan.backgroundStrength
        )
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Throwable) {
        null
    }
}

/** How far above the layout size an embedded poster is decoded. */
private const val SVG_POSTER_SCALE = 2f

/** The largest side an embedded poster is decoded at, in pixels. */
private const val SVG_POSTER_MAX_PX = 512

/**
 * This bitmap as a `data:image/jpeg;base64,...` URI, or null if it will not encode.
 *
 * JPEG rather than PNG: the covers are photographs, and at tile size the
 * difference between the two is invisible while the files differ by roughly
 * five to one - which is the whole size of the document being written.
 */
private fun Bitmap.toJpegDataUri(): String? {
    val bytes = ByteArrayOutputStream()
    val encoded = compress(Bitmap.CompressFormat.JPEG, SVG_JPEG_QUALITY, bytes)
    if (!encoded) return null
    return "data:image/jpeg;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
}

private const val SVG_JPEG_QUALITY = 82
