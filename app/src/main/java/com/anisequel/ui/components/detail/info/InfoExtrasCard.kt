package com.anisequel.ui.components.detail.info

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.displayName
import com.anisequel.data.model.isManga
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.pageUrl
import com.anisequel.data.model.posterUrl
import com.anisequel.domain.trailer.TrailerResolver
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.detail.saveCoverToGallery
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.liveChartUrl
import com.anisequel.ui.components.openExternalUrlOrCopy
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The things the page can do with this title, rather than tell you about it.
 *
 * Every row is an action the app really performs - the artwork opens, the trailer
 * opens, the link is copied, the chooser opens. The reference's Extras card is the
 * same idea and this is where the Info page stops being a reimplementation of it: an
 * "Episodes" row or a "Comments" row would be a control that leads nowhere, and the
 * honest version of that card for *this* app is the things it can actually do.
 *
 * **Copy link** is the row that was missing. Sharing a title hands it to whichever app
 * the chooser resolves to and then forgets it; copying the link is what the other half
 * of the readers want - to paste it into a note, a chat they are already in, or a
 * browser - and there was no way to get the URL out of the app at all.
 */
@Composable
fun InfoExtrasCard(
    media: MediaNode,
    onOpenCover: () -> Unit,
    onOpenPoster: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    InfoCard(
        modifier = modifier.testTag("info_extras_card"),
        title = "Extras",
        icon = AppVectorIcons.Star
    ) {
        if (onOpenPoster != null) {
            InfoExtraRow(
                icon = AppVectorIcons.Export,
                title = "Create a poster",
                subtitle = "Choose a theme, size and what this title shows",
                onClick = onOpenPoster
            )
        }

        // The artwork viewer tries every source the app knows about, including a
        // BetterPosters render when that art is chosen, so a title with no AniList
        // cover is not the same thing as a title with nothing to open.
        if (media.posterUrl != null || media.bannerImage != null) {
            ExtraArtworkRows(media = media, onOpenCover = onOpenCover)
        }

        if (media.trailer != null) {
            ExtraTrailerRow(media = media)
        }

        // Anime only: LiveChart tracks airing anime, so its search answers
        // nothing useful for a manga and offering the row there would be a link
        // that fails to do what its label promises. No API is called - LiveChart
        // publishes none - so this opens the site's own title search; see
        // `liveChartUrl`.
        if (!media.isManga) {
            InfoExtraRow(
                icon = AppVectorIcons.CalendarClock,
                title = "Find it on LiveChart",
                subtitle = "Airing schedule, countdowns and streams",
                onClick = { openExternalUrlOrCopy(context, media.liveChartUrl) }
            )
        }

        CopyLinkRow(title = media.displayName, url = media.pageUrl)

        InfoExtraRow(
            icon = AppVectorIcons.ActivitySend,
            title = "Share",
            subtitle = "Send this title to someone",
            onClick = {
                runCatching {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "${media.displayName}\n${media.pageUrl}")
                    }
                    context.startActivity(Intent.createChooser(send, null))
                }
            }
        )
    }
}

/**
 * The artwork pair: look at it, or keep it.
 *
 * Owns its two states (`savingPoster`, `posterSaved`) because nothing outside these rows reads
 * them, and the card above only decides whether there is any artwork to talk about.
 * Extracted from [InfoExtrasCard] for that reason, and because the download row's
 * tap is a coroutine with two early exits and a confirmation window - which is a job
 * of its own, not a line in a card of unrelated actions.
 */
@Composable
private fun ExtraArtworkRows(
    media: MediaNode,
    onOpenCover: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var savingPoster by remember(media.namespaceKey) { mutableStateOf(false) }
    var posterSaved by remember(media.namespaceKey) { mutableStateOf(false) }
    val posterToSave = cardPosterUrl(media) ?: media.posterUrl

    InfoExtraRow(
        icon = AppVectorIcons.FullscreenExpand,
        title = "Full artwork",
        subtitle = "The poster and every other image, on its own",
        onClick = onOpenCover
    )

    InfoExtraRow(
        icon = AppVectorIcons.Download,
        title = if (posterSaved) "Poster saved" else if (savingPoster) "Saving poster…" else "Download poster",
        subtitle = "Save the best available artwork to your gallery",
        onClick = {
            if (savingPoster) return@InfoExtraRow
            val url = posterToSave
            if (url == null) return@InfoExtraRow
            savingPoster = true
            scope.launch {
                val ok = saveCoverToGallery(
                    context = context,
                    coverUrl = url,
                    title = media.displayName
                )
                savingPoster = false
                posterSaved = ok
                if (ok) {
                    delay(COPY_CONFIRMATION_MILLIS)
                    posterSaved = false
                }
            }
        }
    )
}

/**
 * The trailer row: one tap out of the app, or a search when there is no video.
 *
 * This row used to open the in-app viewer. The viewer is gone - a cross-origin
 * video plane can report ready, run its audio and never paint, and that is not a
 * failure a reader should be asked to retry - so the row hands the video to
 * YouTube instead. An id AniList did not issue as YouTube's becomes a Google
 * search for the title rather than a player that cannot play it; the subtitle
 * says which of the two the tap will do.
 */
@Composable
private fun ExtraTrailerRow(media: MediaNode) {
    val context = LocalContext.current
    val trailer = media.trailer ?: return
    val videoId = TrailerResolver.videoId(trailer.id, trailer.site)

    InfoExtraRow(
        icon = AppVectorIcons.Trailer,
        title = "Watch the trailer",
        subtitle = if (videoId != null) "Opens on YouTube" else "Searches on Google",
        onClick = {
            openTrailerExternally(
                context = context,
                url = videoId?.let(TrailerResolver::watchUrl),
                query = "${media.displayName} official trailer"
            )
        }
    )
}

/**
 * One tap to put this title's AniList link on the clipboard, and one honest signal
 * that it landed.
 *
 * ## Why the row confirms at all
 *
 * Android only started drawing its own "Copied" toast in Android 13, and this app's
 * floor is Android 12 - so on the oldest devices it still supports, a copy with no
 * feedback is a tap that appears to do nothing. The confirmation is the row itself
 * changing, which works on every version and costs no dependency.
 *
 * ## Why the copy is not a `LocalClipboardManager`
 *
 * Compose's own clipboard is a deprecated-in-flight API mid-rename, and this row only
 * needs a plain-text clip; `ClipboardManager.setPrimaryClip` is the platform contract
 * and cannot break under a Compose upgrade. `as?` rather than a cast because a
 * clipboard is a service a device could theoretically not publish, and a copy row
 * that crashes the title page is worse than one that does nothing.
 *
 * The `LaunchedEffect` is keyed on the tap counter rather than on `copied` or on
 * the row being composed, so the acknowledgement starts when the tap happens and
 * a second tap restarts the window instead of leaving the row stuck on
 * "Link copied" - or, keyed on the boolean alone, quietly cutting it short.
 */
@Composable
private fun CopyLinkRow(
    title: String,
    url: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // The Extras card is one list item with a constant key, so Compose keeps this
    // slot alive when the page hops to a related title. Keying on the link it
    // copied means the new title starts silent instead of inheriting the previous
    // title's "Link copied" confirmation.
    var copied by remember(title, url) { mutableStateOf(false) }
    // Keyed on the *tap*, not on `copied`. Writing `true` again while the
    // acknowledgement is already showing changes no state, so a `copied`-keyed
    // effect never restarts and a second tap truncates the window instead of
    // restarting it - the claim this row's own comment makes. A counter changes
    // on every copy, and restarting the effect is what restarting the window is.
    var copyTick by remember(title, url) { mutableIntStateOf(0) }

    LaunchedEffect(copyTick) {
        if (copyTick == 0) return@LaunchedEffect
        copied = true
        delay(COPY_CONFIRMATION_MILLIS)
        copied = false
    }

    // A crossfade rather than a swap: the row's icon, heading and subtitle all change
    // together, and replacing three strings in one frame reads as a different row
    // appearing. Both halves are the same height, so nothing below them moves.
    AnimatedContent(
        targetState = copied,
        transitionSpec = {
            fadeIn(animationSpec = ExpressiveMotion.FastEffects) togetherWith
                fadeOut(animationSpec = ExpressiveMotion.FastEffects) using null
        },
        label = "copy_link_confirmation",
        modifier = modifier
    ) { confirmed ->
        InfoExtraRow(
            icon = if (confirmed) AppVectorIcons.CheckCircle else AppVectorIcons.CopyLink,
            title = if (confirmed) "Link copied" else "Copy link",
            subtitle = if (confirmed) {
                "Paste it anywhere"
            } else {
                "Keep the AniList link to hand"
            },
            onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText(title, url))
                copyTick++
            }
        )
    }
}

/**
 * How long a copy control acknowledges a tap before it returns to being a control.
 *
 * Shared with the title sheet's copy buttons rather than duplicated: the two are
 * the same interaction, and two windows that drifted apart would make one of them
 * read as broken.
 */
internal const val COPY_CONFIRMATION_MILLIS = 1800L

@Composable
private fun InfoExtraRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    // One source for the press spring and the click: with the spring after the
    // click and on its own fallback pointer node, the row ran two competing
    // gesture pipelines, and an accessibility click moved neither.
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.medium)
            .bouncyPress(
                pressedScale = 0.98f,
                interactionSource = interactionSource
            )
            .clickable(
                interactionSource = interactionSource,
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .padding(9.dp)
                    .size(18.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Icon(
            imageVector = AppVectorIcons.SequelArrow,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}
