/*
 * Loads the real AniList cover art used by the Wrap-Up export. The cover rows
 * and the featured-cover section follow AniSync's recap card collage and top
 * rows (https://github.com/Marco-9456/AniSync) by Marco-9456 / Mohammed.Aldakhil,
 * licensed under the GNU General Public License v3.0, upstream
 * presentation/share/cards/RecapTemplates.kt and CardCollage.kt. The loader is
 * AniSequel's own Coil-based bitmap loader so preview, Save and Share all draw
 * the same decoded covers. See THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.ui.screens.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private const val WRAP_UP_COVER_LIMIT = 12
private const val WRAP_UP_COVER_WIDTH = 600
private const val WRAP_UP_COVER_HEIGHT = 840

/**
 * Fetches every distinct cover the enabled parts of the card can draw, keyed
 * by URL.
 *
 * A missing or failed cover is simply absent from the map; the renderer then
 * draws the template-coloured frame with the title underneath. URLs are filtered
 * before any request is made so a hidden featured-cover section or a row with
 * thumbnails switched off costs neither a network call nor a bitmap. The memory
 * cache is disabled because each batch owns its bitmaps; Save and Share recycle
 * theirs once the render has returned, the same rule the Tier exporter uses.
 * Requested pixels scale with [options]' resolution so 4K covers stay sharp.
 */
internal suspend fun loadWrapUpCoverBitmaps(
    context: Context,
    card: WrapUpShareCard,
    options: WrapUpExportOptions = WrapUpExportOptions()
): Map<String, Bitmap> {
    val urls = buildList {
        if (options.showCovers && card.covers.isNotEmpty()) {
            card.covers.take(3).forEach { it.coverUrl?.let(::add) }
        }
        if (options.showTitles && options.showTitleCovers && card.topTitles.isNotEmpty()) {
            card.topTitles.take(4).forEach { it.coverUrl?.let(::add) }
        }
        if (options.showTopRated && options.showTopRatedCovers && card.topRated.isNotEmpty()) {
            card.topRated.take(4).forEach { it.coverUrl?.let(::add) }
        }
    }.filter { it.isNotBlank() }.distinct().take(WRAP_UP_COVER_LIMIT)
    if (urls.isEmpty()) return emptyMap()
    val loaded = HashMap<String, Bitmap>(urls.size)
    val width = (WRAP_UP_COVER_WIDTH * options.resolution.scale).toInt()
    val height = (WRAP_UP_COVER_HEIGHT * options.resolution.scale).toInt()
    try {
        coroutineScope {
            urls.forEach { url ->
                launch(Dispatchers.IO) {
                    val bitmap = loadWrapUpCover(context, url, width, height) ?: return@launch
                    synchronized(loaded) { loaded[url] = bitmap }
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

private suspend fun loadWrapUpCover(
    context: Context,
    url: String,
    width: Int,
    height: Int
): Bitmap? = try {
    val request = ImageRequest.Builder(context)
        .data(url)
        .size(width, height)
        .scale(Scale.FIT)
        .allowHardware(false)
        .memoryCachePolicy(CachePolicy.DISABLED)
        .build()
    when (val result = context.imageLoader.execute(request)) {
        is SuccessResult -> result.drawable.toCoverBitmap()
        else -> null
    }
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (_: Exception) {
    null
}

private fun Drawable.toCoverBitmap(): Bitmap? {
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

private class WrapUpCoverHolder {
    var disposed: Boolean = false
    var covers: Map<String, Bitmap> = emptyMap()

    fun replace(next: Map<String, Bitmap>) {
        // Drop the old map without recycling: the preview render runs on
        // Dispatchers.Default and cannot be interrupted mid-draw, so recycling
        // here can free pixels a finishing frame is still reading. GC reclaims
        // the unreferenced batch instead. Save/Share own and recycle their batch.
        covers = next
    }

    fun release() {
        disposed = true
        covers = emptyMap()
    }
}

/**
 * Keeps decoded covers for the preview and drops them when the card changes or
 * the sheet leaves composition. Covers are a preview optimisation only; Save
 * and Share load and recycle their own batch so a preview bitmap is never
 * shared with an export.
 */
@Composable
internal fun rememberWrapUpCoverBitmaps(
    card: WrapUpShareCard,
    options: WrapUpExportOptions = WrapUpExportOptions()
): Map<String, Bitmap> {
    val context = LocalContext.current
    val holder = remember(card) { WrapUpCoverHolder() }
    DisposableEffect(holder) {
        onDispose { holder.release() }
    }
    val previewOptions = remember(options) {
        options.copy(resolution = WrapUpExportResolution.FULL_HD)
    }
    var covers by remember(card) { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    LaunchedEffect(card, holder, previewOptions) {
        val loaded = try {
            loadWrapUpCoverBitmaps(context, card, previewOptions)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Throwable) {
            emptyMap()
        }
        if (holder.disposed) {
            // The batch never reached the composition, so nothing can be
            // drawing it and recycling is safe.
            loaded.values.forEach { if (!it.isRecycled) it.recycle() }
        } else {
            holder.replace(loaded)
            covers = holder.covers
        }
    }
    return covers
}
