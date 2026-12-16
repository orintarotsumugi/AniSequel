package com.anisequel.ui.components.refresh

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.anisequel.data.repository.CustomRefreshGifStore
import com.anisequel.domain.ui.RefreshGifSelection
import com.anisequel.ui.components.AppVectorIcons
import java.io.File

/**
 * A small animated thumbnail of the selected refresh GIF.
 *
 * The Settings picker used to name the chosen GIF and describe it in words
 * while the only place it could be seen was the 36dp pill at the top of the
 * card - and adding a custom GIF gave no picture of it until the stage
 * replayed. This tile sits beside the status line, resolves the same file
 * through the same store the indicator resolves, and plays it for real.
 *
 * It is deliberately separate from [RefreshAnimationRenderer]'s custom-GIF
 * figure: that one draws inside the pill with the pull's scale and the
 * refresh clock; this one is a plain preview thumbnail. Both key Coil's cache
 * on the path, modification time and byte length so a re-imported GIF is
 * never served from the previous copy's cache entry.
 */
@Composable
internal fun RefreshGifPreviewTile(
    selection: RefreshGifSelection?,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    reloadKey: Int = 0
) {
    val context = LocalContext.current
    val resolved by produceState<File?>(
        null,
        selection,
        reloadKey
    ) {
        value = selection?.let { CustomRefreshGifStore.resolveFile(context, it) }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        val file = resolved
        if (file == null) {
            Icon(
                imageVector = AppVectorIcons.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.45f)
            )
        } else {
            val version = file.lastModified()
            val byteLength = file.length()
            val request = remember(file.absolutePath, version, byteLength) {
                ImageRequest.Builder(context)
                    .data(file)
                    .memoryCacheKey(
                        "refresh-gif-preview:${file.absolutePath}:$version:$byteLength"
                    )
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size)
            )
        }
    }
}
