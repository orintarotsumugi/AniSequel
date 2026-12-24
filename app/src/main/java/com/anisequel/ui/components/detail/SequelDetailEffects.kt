package com.anisequel.ui.components.detail

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.posterColor
import com.anisequel.data.model.posterUrl
import com.anisequel.data.repository.CoverColorRepository
import com.anisequel.data.repository.ThemePreferences
import com.anisequel.data.repository.ThemeSettings
import com.anisequel.domain.color.ArgbHex
import com.anisequel.domain.ui.PosterSource
import com.anisequel.domain.ui.SequelSeason
import com.anisequel.ui.components.cards.LocalBetterPosters
import com.anisequel.ui.components.cards.LocalPosterOverlays
import com.anisequel.ui.components.cards.LocalPosterSource
import com.anisequel.ui.components.cards.LocalPosterUniqueSeasons
import com.anisequel.ui.components.cards.posterLookupTitle
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.rememberIsResumed
import com.anisequel.ui.theme.CoverColors
import com.anisequel.ui.viewmodel.MediaDetailStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Extracts the on-screen cover's palette and, when the anime layer is on, writes
 * the page's colour from it.
 *
 * This used to be inline in [SequelDetailSheet] and read the preferences during
 * the first composition, before DataStore had loaded. A sheet opened in that
 * window saw the feature as off and never re-ran, which is why recolouring
 * appeared to work only sometimes. Keying on `isLoaded` keeps the effect inert
 * until the stored answer is real.
 *
 * The same seed is extracted even with the anime layer off: the hero's backdrop
 * and shadow use it whether or not the global recolour is enabled.
 */
@Composable
internal fun DetailPaletteEffect(
    subject: AnimeDetailSubject,
    media: MediaNode,
    themeSettings: ThemeSettings,
    themePreferences: ThemePreferences
) {
    val context = LocalContext.current
    val posterSource = LocalPosterSource.current
    val posterOverlays = LocalPosterOverlays.current
    val betterPosters = LocalBetterPosters.current
    val uniqueSeasons = LocalPosterUniqueSeasons.current

    LaunchedEffect(
        subject.media.namespaceKey,
        media.posterUrl,
        media.posterColor,
        betterPosters,
        posterSource,
        posterOverlays,
        uniqueSeasons,
        themeSettings.isLoaded,
        themeSettings.animeThemeEnabled,
        themeSettings.animeThemeRetainColor
    ) {
        if (!themeSettings.isLoaded) return@LaunchedEffect

        // The picture on screen, resolved the same way `cardPosterUrl` resolves it:
        // the same source, the same season rule, the same cache. A sequel season
        // keeps its own cover, so the sheet must not read a palette from a btttr
        // poster the grid is not drawing.
        val useBetterPoster = posterSource == PosterSource.BETTER_POSTERS &&
            !(uniqueSeasons && SequelSeason.isSequel(posterLookupTitle(media)))
        val shownPoster = if (useBetterPoster) {
            betterPosters?.posterUrl(
                subject.mediaId,
                posterOverlays,
                skipSequels = uniqueSeasons
            ) ?: media.posterUrl
        } else {
            media.posterUrl
        }
        val palette = CoverColorRepository.extractPalette(context, shownPoster)
        val seed = palette?.seed
        if (palette != null) {
            // Both keys, because the surfaces read different ones: the sheet knows
            // the resolved URL, and the hero still falls back to the AniList cover.
            CoverColors.put(shownPoster, palette.seed)
            CoverColors.put(media.posterUrl, palette.seed)
            palette.accent?.let { accent ->
                CoverColors.putAccent(shownPoster, accent)
                CoverColors.putAccent(media.posterUrl, accent)
            }
        }

        if (!themeSettings.animeThemeEnabled) return@LaunchedEffect

        // Most specific first: the cover's own pixels, then AniList's dominant
        // colour, then the brand. A grey cover produces no seed, and the page
        // should still recolour to something the reader recognises.
        //
        // AniList sends `coverColor` lowercase, and the quantizer writes uppercase;
        // the layer is normalised here so the sheet, the stored accent and the
        // retained marker are one spelling of the colour the reader is seeing.
        val posterHex = ArgbHex.normalize(media.posterColor)
        val colorHex = seed?.let { ArgbHex.format(it) }
            ?: posterHex
            ?: "#0057B7"
        // Retain means "keep what I am looking at", and the brand blue is not what
        // the reader is looking at: a title with neither a cover seed nor an
        // AniList colour used to persist that guess as the kept colour, replacing
        // the show they actually chose with a blue no title ever had. The guess
        // still previews while the sheet is open; it just does not claim the
        // accent, so closing the sheet leaves the previous kept colour in place.
        val keepsThisColor = seed != null || posterHex != null
        // The second hue is part of the same sample, so it follows the seed: when
        // the palette is null (AniList's dominant colour instead of pixels) there
        // is no second hue to claim, and a null here is what tells the preferences
        // to drop the previous title's accent rather than pair it with a new seed.
        val accentHex = palette?.accent?.let { ArgbHex.format(it) }

        themeWrite {
            themePreferences.applyAnimeColorLayer(
                colorHex = colorHex,
                retain = themeSettings.animeThemeRetainColor && keepsThisColor,
                accentHex = accentHex
            )
        }
    }
}

/**
 * Loads the detail and its friends, then keeps the open title fresh while the
 * window is resumed.
 *
 * The ticker stops with the window. A sheet left open behind another app is still
 * composed, and this loop used to keep requesting every ten minutes for a page
 * nobody could see. The first load is deliberately not gated: the page needs its
 * answer the moment it comes back.
 */
@Composable
internal fun DetailRefreshEffect(
    mediaId: Int,
    mediaType: String?,
    mediaKey: String,
    onLoadDetail: (Int, String?) -> Unit,
    onLoadFriends: (Int, String?) -> Unit
) {
    val resumed = rememberIsResumed()
    // The key is the namespace, not the raw type: a thin summary opens with no
    // type and the detail fills in ANIME, but both are the same ANIME_id
    // namespace in the store. Keying on the raw type re-ran this effect on that
    // fill and sent a second detail and friends request for a title whose first
    // answer was already in flight. A null -> MANGA fill still changes the
    // namespace and refetches the manga, as it must.
    LaunchedEffect(mediaId, mediaKey, resumed) {
        onLoadDetail(mediaId, mediaType)
        onLoadFriends(mediaId, mediaType)
        if (!resumed) return@LaunchedEffect

        while (true) {
            delay(MediaDetailStore.DETAIL_REFRESH_INTERVAL_MILLIS)
            onLoadDetail(mediaId, mediaType)
            // The friends row refreshes on the same beat. It used to be loaded once
            // for the life of the page: the loop behind this line refreshed the
            // synopsis beside it, so a page left open showed a live detail over a
            // friends card frozen at whatever it said when the sheet opened - and a
            // friend who started the show while the reader was looking at it never
            // appeared, even though this effect's own doc claimed the page stayed
            // fresh.
            onLoadFriends(mediaId, mediaType)
        }
    }
}

/** The entry overlay's open state and drag settle, hoisted out of the sheet. */
internal class DetailEntrySheetMotion(
    val show: Boolean,
    val onShowChange: (Boolean) -> Unit,
    val offset: Animatable<Float, AnimationVector1D>,
    val dragging: Boolean,
    val onDraggingChange: (Boolean) -> Unit,
    /**
     * The drag's live position, as a read rather than a value.
     *
     * It was a plain `Float` parameter, and a `pointerInput` handler only restarts
     * when its *keys* change - not when one of the values it closed over changes. The
     * handler therefore kept the fraction it was built with (1, the closed sheet) for
     * the whole gesture: every drag event added its delta to 1 and clamped to 1, and
     * the first `moved` pixel of a drag snapped the sheet shut. A lambda reads the
     * live state from inside the handler, and - because nothing in composition reads
     * it any more - the drag invalidates the draw phase only instead of recomposing
     * the page on every frame.
     */
    val dragFraction: () -> Float,
    val onDragFractionChange: (Float) -> Unit,
    val close: () -> Unit
)

/**
 * Owns the entry overlay's slide. Kept beside [SequelDetailSheet] rather than
 * inside it so the sheet's own composition is the page and the effects, not the
 * overlay's pointer state as well.
 */
@Composable
internal fun rememberDetailEntrySheetMotion(
    mediaId: Int,
    // The namespace, not the raw type: an anime summary fills its type from null
    // to ANIME after this overlay may already be open, and keying on the raw type
    // closed the sheet and reset a drag under the reader's hand.
    mediaKey: String,
    entryEditor: EntryEditor?,
    editState: EntryEditState,
    scope: CoroutineScope
): DetailEntrySheetMotion {
    var showEntrySheet by rememberSaveable(mediaKey) { mutableStateOf(false) }
    val sheetOffset = remember(mediaKey) { Animatable(1f) }
    var sheetDragging by remember(mediaKey) { mutableStateOf(false) }
    var dragFraction by remember(mediaKey) { mutableFloatStateOf(1f) }

    val close: () -> Unit = {
        scope.launch {
            sheetOffset.animateTo(1f, ExpressiveMotion.SettleSpatial)
            showEntrySheet = false
        }
    }
    LaunchedEffect(showEntrySheet) {
        if (showEntrySheet) {
            // Opened at full height, not a peek: the form is longer than a peek
            // suggests, and a sheet that stopped at 60% hid every field below Score
            // behind a scroll nothing advertised.
            sheetDragging = false
            sheetOffset.snapTo(1f)
            sheetOffset.animateTo(0f, ExpressiveMotion.DefaultSpatial)
        } else {
            sheetDragging = false
            sheetOffset.snapTo(1f)
        }
    }

    // Opening My Entry is also the moment to retry an entry load that never landed.
    // `load` is a no-op once a draft exists, so this cannot spend a second request
    // on a healthy form.
    LaunchedEffect(showEntrySheet, mediaId, mediaKey, entryEditor) {
        if (showEntrySheet && entryEditor != null && editState.loadError != null) {
            editState.load(entryEditor, mediaId)
        }
    }

    val readDragFraction: () -> Float = remember(mediaId, mediaKey) { { dragFraction } }

    return DetailEntrySheetMotion(
        show = showEntrySheet,
        onShowChange = { showEntrySheet = it },
        offset = sheetOffset,
        dragging = sheetDragging,
        onDraggingChange = { sheetDragging = it },
        dragFraction = readDragFraction,
        onDragFractionChange = { dragFraction = it },
        close = close
    )
}
