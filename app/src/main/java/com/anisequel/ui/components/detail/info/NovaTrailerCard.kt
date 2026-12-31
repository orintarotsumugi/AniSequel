package com.anisequel.ui.components.detail.info

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.displayName
import com.anisequel.data.model.posterUrl
import com.anisequel.domain.trailer.TrailerResolver
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.unseamedCover
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.openExternalUrl
import com.anisequel.ui.components.openExternalUrlOrCopy

/**
 * The official trailer, and the one tap that leaves the app for it.
 *
 * ## Why there is no player here
 *
 * This card used to open an in-app viewer: a `WebView` around YouTube's IFrame API,
 * with its own controller, reducer, transport and failure cards. It was removed
 * because the one thing it could not guarantee was the picture. A cross-origin video
 * plane inside a Compose-composited native view can report `onReady`, run its audio
 * and never attach - the black frame the viewer's whole state machine was written
 * around. The fixes that removed the iframe's transform and waited for the first
 * PLAYING state made the page more correct without making the picture provable: it
 * still depended on Chromium's layer tree. YouTube's own app has the decoder, the
 * controls, the background rules and the reader's account; handing the video to it
 * is both less code and a better player.
 *
 * ## The tap never does nothing
 *
 * A YouTube id that AniList actually issued opens the video: the YouTube app first,
 * then any browser. A trailer with no YouTube id opens a Google search for the title
 * instead, which is where a reader goes when there is no video to play. See
 * [openTrailerExternally].
 */
@Composable
internal fun NovaTrailerCard(
    media: MediaNode,
    modifier: Modifier = Modifier
) {
    val trailer = media.trailer ?: return
    val videoId = TrailerResolver.videoId(trailer.id, trailer.site)
    // YouTube's poster is the one image the trailer object describes. The banner and
    // then the cover keep the card drawable when a source sends a trailer with no
    // playable id but a picture, so the Google fallback still has a button to tap.
    val thumbnail = videoId
        ?.let(TrailerResolver::thumbnailUrl)
        ?.takeIf { it.isNotBlank() }
        ?: trailer.thumbnail?.takeIf { it.isNotBlank() }
        ?: media.bannerImage?.takeIf { it.isNotBlank() }
        ?: media.posterUrl?.takeIf { it.isNotBlank() }
    val shape = MaterialTheme.shapes.large
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val playScale: State<Float> = animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = ExpressiveMotion.FastSpatial,
        label = "nova_trailer_play_scale"
    )
    val playContainer by animateColorAsState(
        targetValue = if (pressed) Color.Black.copy(alpha = 0.68f) else Color.Black.copy(alpha = 0.52f),
        animationSpec = ExpressiveMotion.FastColorEffects,
        label = "nova_trailer_play_container"
    )
    val scrimBottom by animateColorAsState(
        targetValue = if (pressed) Color.Black.copy(alpha = 0.82f) else Color.Black.copy(alpha = 0.76f),
        animationSpec = ExpressiveMotion.FastColorEffects,
        label = "nova_trailer_scrim"
    )
    val context = LocalContext.current
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .bouncyPress(pressedScale = 0.98f, interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                role = Role.Button,
                onClickLabel = if (videoId != null) {
                    "Open the official trailer on YouTube"
                } else {
                    "Search for the official trailer on Google"
                }
            ) {
                openTrailerExternally(
                    context = context,
                    url = videoId?.let(TrailerResolver::watchUrl),
                    query = "${media.displayName} official trailer"
                )
            }
            .testTag("nova_info_trailer_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        ) {
            if (thumbnail != null) {
                AsyncImage(
                    model = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .unseamedCover()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.05f),
                            0.55f to Color.Black.copy(alpha = 0.22f),
                            1f to scrimBottom
                        )
                    )
            )
            Surface(
                shape = CircleShape,
                color = playContainer,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.42f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(54.dp)
                    .graphicsLayer {
                        scaleX = playScale.value
                        scaleY = playScale.value
                    }
                    .testTag("nova_info_trailer_action")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        // A play glyph over a poster means "watch"; a search glyph
                        // means the trailer has no video here and the tap looks for
                        // one. The two are not the same promise.
                        imageVector = if (videoId != null) {
                            // A purpose-drawn Material-style triangle whose centroid is
                            // on the viewport's centre. The old PlayArrow plus a 3dp
                            // start padding widened its layout box and sat visibly off
                            // centre to the right in the circle.
                            AppVectorIcons.PlayAction
                        } else {
                            AppVectorIcons.Search
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (videoId != null) "Official trailer" else "Find the trailer",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = media.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** The YouTube app's package. A trailer goes there before it goes to a browser. */
private const val YOUTUBE_APP_PACKAGE = "com.google.android.youtube"

/**
 * Hands a trailer to YouTube, and to Google when there is no video to hand over.
 *
 * The YouTube app is tried first because it plays the video with its own controls,
 * its own background rules and the reader's account; a browser tab is the next best
 * player and the same video. The package is set on the intent rather than checked
 * beforehand, because the attempt is the check: `resolveActivity` on an implicit
 * `https` intent is filtered by package visibility, and a positive answer there is
 * not a promise that `startActivity` will find it.
 *
 * When [url] is null - AniList sent a trailer id that is not YouTube's - or when
 * neither the app nor a browser will take the video, [query] becomes a Google
 * search. That is the case the old viewer answered with a black frame and a failure
 * card; a search is the honest answer to "there is no video here".
 * [openExternalUrlOrCopy] keeps the search URL on the clipboard if the device has
 * nothing that can open Google either, so the tap still returns something.
 */
internal fun openTrailerExternally(
    context: Context,
    url: String?,
    query: String
) {
    if (url != null) {
        val youtube = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .setPackage(YOUTUBE_APP_PACKAGE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(youtube) }.isSuccess) return
        if (openExternalUrl(context, url)) return
    }
    openExternalUrlOrCopy(context, TrailerResolver.googleSearchUrl(query))
}
