package com.anisequel.ui.components.detail.info

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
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
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.STREAMING_LINK_TYPE
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.openExternalUrlOrCopy
import java.util.Locale

/**
 * The title's official links: the site, the social accounts, the reference pages.
 *
 * ## Why the streaming links are not here
 *
 * They already have a card of their own - "Where to Watch" - and it is ordered
 * differently on purpose: that card answers "where can I watch this", this one
 * answers "where else does this exist". Listing Crunchyroll in both made the page
 * look like it had two copies of the same section, which is exactly the duplicate
 * the reference avoids.
 *
 * A link with no site name or no URL is dropped rather than drawn as a blank tile:
 * AniList's `externalLinks` is community-editable, and a tile that opens nothing is
 * worse than one fewer tile.
 *
 * ## Material 3 shell
 *
 * This used to be an accent heading with naked chips directly on the backdrop,
 * which made it read like a leftover utility strip next to the tonal cards around
 * it. It now uses the same [InfoCard] shell and [InfoLinkTile] gesture as Where to
 * Watch, with `surfaceContainerHigh` tiles and a quieter leading arrow so the two
 * outbound sections feel related without looking identical.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InfoExternalLinksSection(
    media: MediaNode,
    modifier: Modifier = Modifier
) {
    // Memoised like the page's other derived lists: these are walks over the
    // node's link payload, and the page recomposes several times per open.
    val links = remember(media) {
        media.externalLinks.orEmpty()
            .filter { !it.site.isNullOrBlank() && !it.url.isNullOrBlank() }
            .filterNot { it.type.equals(STREAMING_LINK_TYPE, ignoreCase = true) }
            .distinctBy { (it.site + it.url).lowercase(Locale.ROOT) }
    }
    if (links.isEmpty()) return

    val context = LocalContext.current

    InfoCard(
        modifier = modifier
            .animateContentSize(animationSpec = ExpressiveMotion.FastSpatialSize)
            .testTag("info_external_links_section"),
        title = "External Links",
        icon = AppVectorIcons.OpenInNew,
        trailing = {
            Text(
                text = links.size.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    ) {
        Text(
            text = "Official pages, social profiles and reference sites AniList has linked for this title.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            links.forEach { link ->
                val site = link.site.orEmpty()
                InfoLinkTile(
                    label = site,
                    onClick = { openExternalUrlOrCopy(context, link.url.orEmpty()) },
                    leadingIcon = AppVectorIcons.OpenInNew,
                    trailingIcon = AppVectorIcons.ChevronRight,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    leadingContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    leadingIconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.testTag("external_link_$site")
                )
            }
        }
    }
}
