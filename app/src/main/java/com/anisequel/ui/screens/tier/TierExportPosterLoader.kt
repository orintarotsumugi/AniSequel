package com.anisequel.ui.screens.tier

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import com.anisequel.domain.tier.TierCandidate
import com.anisequel.domain.tier.TierItemBox
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Fetches one batch of posters and returns only the ones that decoded.
 *
 * A missing poster is a tile with its fill colour and a readable caption, which is
 * what the SVG exporter does too. The batch cap is what keeps a 300-title board
 * from opening 300 connections against a CDN at once, and the catch is per
 * poster: one 404 must not fail the whole image.
 */
internal suspend fun loadPosterBatch(
    context: Context,
    items: List<TierItemBox>,
    candidateById: Map<Int, TierCandidate>,
    scale: Float,
    crop: Boolean = false
): Map<Int, Bitmap> {
    val requests = items.mapNotNull { box ->
        val url = candidateById[box.mediaId]?.coverUrl ?: return@mapNotNull null
        Triple(
            box.mediaId,
            url,
            (box.width * scale).roundToInt().coerceAtLeast(1) to
                (box.posterHeight * scale).roundToInt().coerceAtLeast(1)
        )
    }
    val loaded = HashMap<Int, Bitmap>(requests.size)
    try {
        coroutineScope {
            requests.forEach { (mediaId, url, size) ->
                launch(Dispatchers.IO) {
                    val bitmap = loadExportPoster(
                        context = context,
                        url = url,
                        widthPx = size.first,
                        heightPx = size.second,
                        // CROP tiles need the cover decoded across the whole
                        // tile; Coil's default FIT leaves the overflowing axis
                        // smaller, so the renderer would upscale it again.
                        scale = if (crop) Scale.FILL else Scale.FIT
                    ) ?: return@launch
                    // A completed sibling's bitmap would otherwise be dropped
                    // without a reference when cancellation unwinds the scope.
                    synchronized(loaded) { loaded[mediaId] = bitmap }
                }
            }
        }
    } catch (failure: Throwable) {
        synchronized(loaded) {
            loaded.values.forEach { if (!it.isRecycled) it.recycle() }
            loaded.clear()
        }
        throw failure
    }
    return loaded
}

/**
 * One poster at its drawn size.
 *
 * `memoryCachePolicy(DISABLED)` is what makes the batch's `recycle()` safe. Every
 * cover in a board appears once, so the memory cache would never serve a hit
 * during an export; it would only keep a second copy of each bitmap alive after
 * the batch had been drawn. With the cache off, the result belongs to this
 * request alone and can be freed as soon as the pixels are on the canvas.
 */
internal suspend fun loadExportPoster(
    context: Context,
    url: String,
    widthPx: Int,
    heightPx: Int,
    scale: Scale = Scale.FIT
): Bitmap? = try {
    val request = ImageRequest.Builder(context)
        .data(url)
        .size(widthPx, heightPx)
        .scale(scale)
        .allowHardware(false)
        .memoryCachePolicy(CachePolicy.DISABLED)
        .build()
    when (val result = context.imageLoader.execute(request)) {
        is SuccessResult -> result.drawable.toExportBitmap()
        else -> null
    }
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (_: Exception) {
    null
}

internal fun Drawable.toExportBitmap(): Bitmap? {
    val source = if (this is BitmapDrawable) {
        bitmap
    } else {
        try {
            toBitmap()
        } catch (_: Exception) {
            null
        }
    } ?: return null
    return if (source.config == Bitmap.Config.HARDWARE) {
        source.copy(Bitmap.Config.ARGB_8888, false)
    } else {
        source
    }
}
