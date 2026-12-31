package com.anisequel.ui.components.novamarkdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.anisequel.ui.components.openExternalUrlOrCopy
import com.anisequel.ui.theme.LocalAniListLinkOpener

/**
 * The click handler for every link in rendered Markdown.
 *
 * AniList entity links (anime, manga, staff, character, studio and user) are
 * offered to the app's own navigation first. Anything it does not recognise -
 * another host, a non-AniList scheme, a malformed path - takes the existing
 * external-open/copy path unchanged.
 */
@Composable
internal fun rememberNovaLinkClick(): (String) -> Unit {
    val context = LocalContext.current
    val openAniListLink = LocalAniListLinkOpener.current
    return remember(context, openAniListLink) {
        { url ->
            if (!openAniListLink(url)) {
                openExternalUrlOrCopy(context, url)
            }
        }
    }
}
