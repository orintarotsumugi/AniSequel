package com.anisequel.ui.poster

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import com.anisequel.ui.poster.render.PosterArtwork
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

internal sealed interface PosterArtworkState {
    data object Loading : PosterArtworkState
    data class Ready(val artwork: PosterArtwork) : PosterArtworkState
}

/**
 * Loads the two pictures a poster can use, once, and keeps them for both preview
 * and export.
 *
 * ## Why this is not an `AsyncImage`
 *
 * The renderer needs pixels, not a composable: the export is a bitmap drawn at
 * the requested resolution, and a screen capture of a preview is the one thing
 * this feature must not do. Coil's request is executed here and the decoded
 * result is handed to the same draw function the preview uses. The same object
 * then serves the export, so the picture cannot change between looking and saving.
 *
 * ## Why `allowHardware(false)`
 *
 * A hardware bitmap cannot be read back for `Bitmap.compress` on every device.
 * The preview would work and the save would fail at the last step, with a stack
 * trace the reader never sees. Software bitmaps cost a little more memory and are
 * the only format that can go all the way to a PNG.
 *
 * ## Why the size is capped at 2048
 *
 * AniList's covers are around 1000px and banners around 1900px. Asking for
 * `ORIGINAL` would decode a 4K source for a poster that never draws it larger than
 * the frame, and the memory is better spent on the output bitmap. A 2K source is
 * enough for every preset and still scales cleanly to a custom 4K poster.
 */
@Composable
internal fun rememberPosterArtwork(
    coverUrl: String?,
    bannerUrl: String?
): PosterArtworkState {
    val context = LocalContext.current
    // `.value`, because the return type is the artwork, not the `State` holding
    // it. Returning the `State` is what the compiler caught here; what a reader
    // catching it a version later would see is a poster that never finishes
    // loading, since every `is PosterArtworkState.Ready` test would be false.
    return produceState(
        initialValue = if (coverUrl == null && bannerUrl == null) {
            PosterArtworkState.Ready(PosterArtwork())
        } else {
            PosterArtworkState.Loading
        },
        key1 = coverUrl,
        key2 = bannerUrl
    ) {
        if (coverUrl == null && bannerUrl == null) return@produceState
        // `produceState` remembers its value without the keys, so a new URL
        // restarts the load but leaves the *old* artwork marked Ready: the poster
        // kept the previous cover until the new one arrived, and Export was
        // enabled the whole time. Back to Loading first, then fetch.
        value = PosterArtworkState.Loading
        value = withContext(Dispatchers.IO) {
            // Both pictures at once: the cover and the banner are independent
            // requests, and loading them one after the other put the slower
            // one's latency in front of a poster that only needs either.
            val artwork = coroutineScope {
                val cover = async { loadPosterBitmap(context, coverUrl) }
                val banner = async {
                    if (bannerUrl == coverUrl) cover.await() else loadPosterBitmap(context, bannerUrl)
                }
                PosterArtwork(cover = cover.await(), banner = banner.await())
            }
            PosterArtworkState.Ready(artwork)
        }
    }.value
}

private suspend fun loadPosterBitmap(
    context: android.content.Context,
    url: String?
): ImageBitmap? {
    if (url.isNullOrBlank()) return null
    return runCatching {
        val request = ImageRequest.Builder(context)
            .data(url)
            .allowHardware(false)
            .size(2048)
            .build()
        val result = context.imageLoader.execute(request)
        // androidx.core's Drawable.toBitmap, with both dimensions spelled out: the
        // bare call reads the intrinsic size through the same extension, and the
        // import that resolves it is exactly the one this file needs.
        (result as? SuccessResult)?.drawable?.let { drawable ->
            drawable.toBitmap(drawable.intrinsicWidth, drawable.intrinsicHeight)
        }?.asImageBitmap()
    }.getOrNull()
}
