package com.anisequel.ui.components.detail.info

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.InfoBackdropBlur
import com.anisequel.data.repository.InfoBackdropSource
import com.anisequel.data.repository.InfoBackdropTint

/**
 * Draws the one title page every route opens.
 *
 * It used to switch between the shipped card stack and Nova from a Settings
 * preference. That switch is gone: the same title opened from Home, a
 * notification, a profile or a studio is now the same page, because a reader
 * who saw two different layouts for one show had no way to tell which one held
 * the facts or where the entry controls lived. [InfoPageArgs] is unchanged, so
 * the sheet still builds one argument value rather than two calls that drift.
 */
@Composable
internal fun InfoPageHost(
    args: InfoPageArgs,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    bottomContentPadding: Dp = 24.dp,
    onOpenAppearance: (() -> Unit)? = null,
    infoBackdropSource: InfoBackdropSource = InfoBackdropSource.DEFAULT,
    infoBackdropBlur: InfoBackdropBlur = InfoBackdropBlur.DEFAULT,
    infoBackdropTint: InfoBackdropTint = InfoBackdropTint.DEFAULT,
    showInfoWatchTime: Boolean = true
) {
    // Hoisted out of the LazyColumn item that draws the recommendation row:
    // scrolling that item off-screen disposes the section, and a page request
    // launched in the item's own scope was cancelled on the way out.
    val recommendationScope = rememberCoroutineScope()
    NovaInfoPage(
        args = args,
        modifier = modifier,
        listState = listState,
        bottomContentPadding = bottomContentPadding,
        onOpenAppearance = onOpenAppearance,
        infoBackdropSource = infoBackdropSource,
        infoBackdropBlur = infoBackdropBlur,
        infoBackdropTint = infoBackdropTint,
        showInfoWatchTime = showInfoWatchTime,
        // The recommendation row is part of the reading order above Extras.
        recommendationSection = { sectionModifier ->
            DetailRecommendationSection(
                media = args.subject.media,
                onOpenTitle = { node -> args.onOpenMedia(node) },
                modifier = sectionModifier,
                scope = recommendationScope
            )
        }
    )
}
