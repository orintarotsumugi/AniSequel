package com.anisequel.ui.components

import coil.request.CachePolicy
import coil.request.ImageRequest
import com.anisequel.data.network.isAnyGifProviderMediaUrl

/**
 * Keeps GIF-provider media out of the app's persistent image cache.
 *
 * KLIPY's terms forbid independent durable copies without written approval, and
 * GIPHY's integration rules say the same: do not cache or store copies of GIPHY's
 * media assets or media URLs. The disk cache is a durable copy in app storage, so
 * media from any of the app's GIF providers bypasses it; the in-memory decoded
 * cache stays on so an animation does not restart on every recomposition. Covers
 * and every unrelated host are untouched.
 *
 * The check uses the same provider host allow-list as the API mappers
 * ([com.anisequel.data.network.isAnyGifProviderMediaUrl]); anything a mapper
 * rejected never reaches an ImageRequest in the first place.
 */
internal fun ImageRequest.Builder.gifMediaCachePolicy(url: String?): ImageRequest.Builder {
    if (url != null && isAnyGifProviderMediaUrl(url)) {
        diskCachePolicy(CachePolicy.DISABLED)
    }
    return this
}
