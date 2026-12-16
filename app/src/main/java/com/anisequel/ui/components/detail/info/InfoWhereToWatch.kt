package com.anisequel.ui.components.detail.info

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaExternalLink
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.openExternalUrlOrCopy

/**
 * The services AniList says carry this title.
 *
 * ## Why this is its own card rather than a row in Extras
 *
 * Extras is the things the page can *do* with a title - open the artwork, share
 * the link. This is a fact about where the title is legally available, and it
 * belongs above the synopsis where a reader deciding what to watch next will see
 * it. Extras sits at the bottom of the page and is read after the decision.
 *
 * ## Why the tiles are tonal, not service logos
 *
 * A logo per service would mean bundling or fetching a dozen brand marks, and the
 * app has a vectors-only rule. Each service is a Material 3 tonal tile with a
 * leading play or reading icon in its own colour vessel and a trailing outbound
 * arrow, so the action reads at a glance without inventing brand art. The tap
 * uses the shared [openExternalUrlOrCopy], so a service with no browser to
 * answer it still leaves the URL on the clipboard instead of doing nothing.
 *
 * The list can grow or shrink while a nested page swaps title, so the card
 * springs its height through [animateContentSize] instead of jumping.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InfoWhereToWatchCard(
    links: List<MediaExternalLink>,
    modifier: Modifier = Modifier,
    /**
     * Manga links are reading services, not streaming services. The same AniList
     * field carries both, so the card has to say which question it is answering -
     * "Where to Watch" over a MangaDex tile was the page telling a reader the
     * wrong verb about their own medium.
     */
    isManga: Boolean = false
) {
    val available = remember(links) {
        links.filter { !it.site.isNullOrBlank() && !it.url.isNullOrBlank() }
    }
    if (available.isEmpty()) return

    val context = LocalContext.current

    InfoCard(
        modifier = modifier
            .animateContentSize(animationSpec = ExpressiveMotion.FastSpatialSize)
            .testTag("info_streaming_card"),
        title = if (isManga) "Where to Read" else "Where to Watch",
        icon = if (isManga) AppVectorIcons.SourceBook else AppVectorIcons.Play,
        trailing = {
            Text(
                text = available.size.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    ) {
        Text(
            text = if (isManga) {
                "Reading services AniList has linked for this title. What opens depends on your region."
            } else {
                "Streaming services AniList has linked for this title. What opens depends on your region."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            available.forEach { link ->
                val site = link.site.orEmpty()
                InfoLinkTile(
                    label = site,
                    onClick = { openExternalUrlOrCopy(context, link.url.orEmpty()) },
                    leadingIcon = if (isManga) {
                        AppVectorIcons.SourceBook
                    } else {
                        AppVectorIcons.Play
                    },
                    trailingIcon = AppVectorIcons.OpenInNew,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    leadingContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    leadingIconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.testTag("streaming_link_$site")
                )
            }
        }
    }
}
