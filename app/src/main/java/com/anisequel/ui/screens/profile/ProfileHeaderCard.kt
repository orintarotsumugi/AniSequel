/*
 * Adapted from Dantotsu (https://github.com/itsmechinmoy/Dantotsu) by
 * itsmechinmoy (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-20: adopted the profile banner's avatar fallback from
 * `ProfileHeader()` in `profile/ProfileActivity.kt` (upstream uses
 * `user.bannerImage ?: user.avatar?.medium`), its centre-crop presentation,
 * and the stable cached artwork behavior of `blurImage()` in `ImageUtils.kt`.
 * Kept AniSequel's measured adaptive banner height, anchored cover fit, drift,
 * parallax and scrim; the avatar fallback is cropped to the banner's landscape
 * shape rather than measured as a square upload, and cached painters replace
 * Glide's retained ImageView. The request keys, Coil caching and placeholder
 * wiring are AniSequel's.
 */

package com.anisequel.ui.screens.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.PannableBackdrop
import com.anisequel.ui.components.ProfileArtworkMemory
import com.anisequel.ui.components.SavedCopyPill
import com.anisequel.domain.profile.ProfileBannerAnchor
import com.anisequel.domain.profile.ProfileBannerShape
import com.anisequel.domain.profile.ProfileBannerSizing
import com.anisequel.domain.profile.ProfileRelationship
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.viewmodel.UserOverviewUiState
import java.time.Instant

/**
 * The banner, avatar, name, core stats and account join/update dates.
 *
 * ## What changed, and why
 *
 * The banner was 180dp with a scrim that faded to the page colour across its
 * whole height, so the artwork it exists to show was mostly hidden behind the
 * gradient meant to keep text legible over it. It became a fixed-height hero with
 * the scrim weighted to the bottom two-thirds: the top of the image reads as art,
 * the bottom reads as a surface for the identity line, and the two meet without
 * the hard band a single-stop gradient leaves.
 *
 * That fixed height is gone, and this paragraph used to defend it. It was 260, then
 * 320, and both numbers were right for the fraction of banners that happened to
 * share their ratio - which is the one thing a banner's owner never controls. The
 * height now comes from the picture (see [Banner] and [ProfileBannerShape]), and
 * what is left here is the rule: the banner is the reader's own artwork, so the
 * page makes room for it instead of cropping it to a shape the page chose.
 *
 * The avatar sits on the banner's bottom edge as a rounded squircle with a
 * surface ring *and* a hairline outline - the ring alone is invisible on a dark
 * banner with a dark theme, which is how the avatar used to lose its edge. The
 * join/update dates moved from plain rows into the same capsule treatment the
 * rest of the app uses for metadata, so the header has one visual language rather
 * than two.
 *
 * The two stat tiles keep their prominence but gain a coloured icon chip, so
 * Anime and Manga are distinguishable at a glance without reading the labels.
 */
@Composable
fun ProfileHeaderCard(
    state: UserOverviewUiState.Success,
    modifier: Modifier = Modifier,
    maxWidth: Dp = ProfileMaxContentWidth,
    /** How tall the banner is; see [ProfileBannerShape]. */
    bannerShape: ProfileBannerShape = ProfileBannerShape.DEFAULT,
    /** Which side of a wider-than-the-card banner the header keeps; see [ProfileBannerAnchor]. */
    bannerAnchor: ProfileBannerAnchor = ProfileBannerAnchor.DEFAULT,
    /** Sweep the banner slowly sideways instead of holding one crop. */
    bannerDrift: Boolean = false,
    /**
     * How the viewer is connected to this person, for the badge beside the
     * identity chips.
     *
     * Passed in rather than read from [state] because the live relationship
     * during a follow toggle lives in the follow store: the snapshot that
     * opened the page would keep saying "Following" while the button had
     * already come back, which is the stale label this feature exists to
     * avoid. [ProfileRelationship.NONE] - own profile, signed out, demo -
     * draws nothing.
     */
    relationship: ProfileRelationship = ProfileRelationship.NONE,
    /**
     * How far the list under this header has scrolled, in pixels.
     *
     * A lambda rather than a value because it is read inside `graphicsLayer`:
     * the banner's parallax and the identity block's sweep are draw-phase
     * transforms, and a value would recompose the header - and its artwork, its
     * avatar request and its stat tiles - on every scrolled frame. Passed in
     * rather than read here because the header is one item of a list it does not
     * own; the tab's `LazyListState` is the only thing that knows the answer.
     *
     * Zero at rest and in every preview/test that does not care, which is why the
     * motion is invisible until the page is actually scrolled. See [collapse] and
     * the banner's `PARALLAX_*` constants for what the number does.
     */
    scrollOffset: () -> Float = { 0f },
    /**
     * The social action row (follow, message, contextual plus), drawn under the
     * identity meta row.
     *
     * A slot rather than fields because the row's contents need the follow store
     * and the message callback, neither of which belongs to a header whose other
     * jobs are the banner and the statistics; null on a profile with nobody to
     * act on (own profile, signed out, demo), which draws nothing.
     */
    socialActions: (@Composable () -> Unit)? = null,
    /**
     * A tap on either count tile, with the tile's media type.
     *
     * The tile is the fastest answer to "show me their anime" on the page - it
     * already says how many there are - so it opens the list it counts: the
     * borrowed List tab on somebody else's profile, the reader's own Library
     * page on their own. Decided by the caller, who owns both routes; the
     * header only draws the tile and reports the tap. Null leaves the tiles
     * inert rather than tappable-looking in a host with nowhere to go (the
     * demo has neither list to open).
     */
    onOpenCount: ((LibraryType) -> Unit)? = null
) {
    val context = LocalContext.current
    // The header's own height, in pixels, measured rather than assumed: the banner
    // takes its height from the picture (see `ProfileBannerSizing`), so the
    // fraction of the header that has scrolled out is only known after layout.
    // Written once per size change and read in the draw phase by both animations.
    var headerHeightPx by remember { mutableFloatStateOf(0f) }
    var headerWidthPx by remember { mutableFloatStateOf(0f) }
    // 0 when the header is at rest, 1 once its own height has scrolled away.
    val collapse: () -> Float = {
        val measured = headerHeightPx
        if (measured <= 0f) 0f else (scrollOffset() / measured).coerceIn(0f, 1f)
    }
    // The last stretch of the collapse, remapped to 0..1. The identity block is
    // below the banner, so by the time 55% of the header has gone it is at the top
    // of the viewport - which is where a sweep to the right is visible, and ends
    // just as the block itself leaves (see SWEEP_START).
    val sweep: () -> Float = {
        ((collapse() - SWEEP_START) / (1f - SWEEP_START)).coerceIn(0f, 1f)
    }
    // A width, not a fixed dp: the header is centered in a capped column on a
    // tablet, and a sweep measured in phone widths would stop halfway across it.
    val sweepShift: () -> Float = { sweep() * headerWidthPx * SWEEP_TRAVEL }
    // One request for one portrait, built once per URL rather than on every
    // recomposition.
    //
    // The header is recomposed by the banner's height animation, by the saved-copy
    // pill arriving and by every state publish, and a `model = "<url>"` hands Coil
    // a new request each time. It also had no opinion about the disk cache: a
    // portrait is the same picture on every open, and the entry has to outlive the
    // process to make a revisit free. The URL carries AniList's content hash, so a
    // changed portrait is a new key and stale bytes are unrepresentable.
    //
    // The crossfade is off and the last painter is kept in `ProfileArtworkMemory`:
    // the header is an item of a `LazyColumn` inside a tab `AnimatedContent`, so
    // switching tabs or scrolling it away disposes this composition. Re-entering
    // it used to start at Coil's empty state and fade the portrait in over 180ms
    // every time - the reload the reader noticed. The cached painter draws the
    // real portrait on frame one while Coil revalidates.
    val avatarUrl = state.avatarUrl?.takeIf { it.isNotBlank() }
    val avatarMemoryKey = avatarUrl?.let { "profile-avatar:$it" }
    val avatarRequest = remember(avatarUrl) {
        avatarUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .diskCacheKey("profile-avatar:$url")
                .diskCachePolicy(CachePolicy.ENABLED)
                .networkCachePolicy(CachePolicy.ENABLED)
                .crossfade(false)
                .build()
        }
    }
    val cachedAvatar = remember(avatarMemoryKey) {
        avatarMemoryKey?.let(ProfileArtworkMemory::painter)
    }
    val avatarFallbackPainter = rememberVectorPainter(AppVectorIcons.SequelJump)

    Column(
        modifier = modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth()
            .onSizeChanged {
                headerHeightPx = it.height.toFloat()
                headerWidthPx = it.width.toFloat()
            }
            .testTag("profile_header")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // Room for the half of the avatar that hangs below the banner, and
                // a little air before the username.
                .padding(bottom = 46.dp)
        ) {
            Banner(
                state = state,
                shape = bannerShape,
                anchor = bannerAnchor,
                drift = bannerDrift,
                scrollOffset = scrollOffset
            )

            AsyncImage(
                model = avatarRequest,
                contentDescription = "${state.username}'s Avatar",
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    // Nudged down so the avatar sits *on* the banner's bottom edge
                    // rather than flush inside it - the overlap is what ties the
                    // portrait to the art behind it instead of reading as two
                    // stacked blocks.
                    .offset(y = 22.dp)
                    .padding(start = 16.dp)
                    .size(92.dp)
                    // The portrait leaves with the identity block rather than
                    // staying pinned to a banner that is already sliding away. The
                    // layer is inside `size`, so the 92dp box is what moves; the
                    // banner behind it keeps its own parallax.
                    .graphicsLayer {
                        translationX = sweepShift()
                        alpha = 1f - sweep()
                    }
                    // Not on the corner scale, and deliberately so.
                    //
                    // The sweep that put every surface radius onto
                    // `ExpressiveShapes` walked this too and moved the avatar from
                    // 24dp to the scale's 28dp. That is the wrong kind of change:
                    // a portrait is not a card, and its radius is a proportion of
                    // its own 92dp box (24/92) rather than a step on a family. At
                    // 28 it reads as a different shape sitting on the banner
                    // rather than the same one sitting on it.
                    .clip(RoundedCornerShape(ExpressiveShapes.PillCorner))
                    .border(4.dp, MaterialTheme.colorScheme.surface, RoundedCornerShape(ExpressiveShapes.PillCorner))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(ExpressiveShapes.PillCorner))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentScale = ContentScale.Crop,
                placeholder = cachedAvatar ?: avatarFallbackPainter,
                error = avatarFallbackPainter,
                fallback = avatarFallbackPainter,
                onSuccess = { success ->
                    avatarMemoryKey?.let { key ->
                        ProfileArtworkMemory.remember(key, success.painter)
                    }
                }
            )
        }

        // The banner is the page's first surface and it bleeds to both edges,
        // exactly as the reference clients draw one: a 16dp gutter around a
        // picture the reader chose made it a card among cards. Everything that
        // identifies the account stays on the 16dp grid below it.
        //
        // The whole identity block leaves sideways as the header scrolls away -
        // the motion the reference client uses for its collapsed profile header,
        // where the name, avatar and counters sweep off to the right instead of
        // simply being scrolled under the bar. Here the block is inside the list's
        // header item, so the sweep is tied to the last stretch of the item's own
        // scroll (`sweep`) rather than to a pinned toolbar: it starts when the
        // block reaches the top of the viewport and finishes as it leaves, which
        // is the only part of the scroll where a horizontal exit can be seen at
        // all. Both reads are in the draw phase, so scrolling still never
        // recomposes the header.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = sweepShift()
                    alpha = 1f - sweep()
                }
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = state.username,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // Under the name rather than over the banner: it annotates the account,
        // not the artwork, and the banner is the one place on this page with
        // enough colour already. Always composed (and zero-height when hidden) so
        // a refresh that lands can animate it away instead of snapping the header
        // below it up by a row.
        SavedCopyPill(
            visible = state.isCached,
            modifier = Modifier.padding(top = 6.dp)
        )

        Spacer(modifier = Modifier.height(6.dp))

        IdentityMetaRow(state = state, relationship = relationship)

        if (socialActions != null) {
            Spacer(modifier = Modifier.height(12.dp))
            socialActions()
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HeaderStat(
                label = "Anime",
                value = state.animeCount.toString(),
                icon = AppVectorIcons.Tv,
                modifier = Modifier.weight(1f),
                onClick = onOpenCount?.let { handler -> { handler(LibraryType.ANIME) } },
                testTag = "profile_anime_count"
            )
            HeaderStat(
                label = "Manga",
                value = state.mangaCount.toString(),
                icon = AppVectorIcons.SourceBook,
                modifier = Modifier.weight(1f),
                onClick = onOpenCount?.let { handler -> { handler(LibraryType.MANGA) } },
                testTag = "profile_manga_count"
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        HeaderSummaryStrip(state = state)
        }
    }
}

/**
 * The three derived numbers: episodes, time watched and mean score.
 *
 * Deliberately a strip rather than three more tiles. The two tiles above answer
 * "how many lists", which is a fact about the account; these answer "how much
 * did it amount to", which is a fact about the person's time - so they are one
 * quieter row rather than three more boxes competing with the head of the page.
 * The values go through the same formatters the Stats tab uses, so a header that
 * says "1d 5h" and a chart that says "1d 5h" are the same computation.
 */
@Composable
private fun HeaderSummaryStrip(state: UserOverviewUiState.Success) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SummaryCell(
                value = state.episodesWatched.toString(),
                label = "Episodes",
                modifier = Modifier.weight(1f)
            )
            SummaryDivider()
            SummaryCell(
                value = formatWatchTime(state.minutesWatched),
                label = "Time",
                modifier = Modifier.weight(1f)
            )
            SummaryDivider()
            SummaryCell(
                value = state.meanScore?.takeIf { it > 0.0 }?.let { formatMeanScore(it) } ?: "-",
                label = "Mean Score",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SummaryCell(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SummaryDivider() {
    Box(
        modifier = Modifier
            .height(28.dp)
            .width(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

/**
 * The banner artwork with its scrim, sized to the picture it is drawing.
 *
 * ## Why the height is measured rather than a constant
 *
 * It was one fixed height for every profile, which is right for exactly the
 * pictures that happen to share its ratio. AniList hands over whatever its owner
 * uploaded - a 16:9 key visual, a 4:1 panorama, a vertical illustration - and a
 * fixed box crops the first two to their middle band and the third to a slice. The
 * banner now asks [ProfileBannerSizing] how tall to be, and the answer is the
 * picture's own ratio exactly - no floor, no ceiling (see the sizing object's
 * KDoc for why the old clamps made Adapt a fixed height in disguise).
 *
 * The measurement comes from [PannableBackdrop] (`onImageSize`), because that is
 * the component holding the decoded painter. Until it arrives - and for the
 * gradient fallback, which has no picture at all - the height is the landscape
 * ratio, so the first frame is a header rather than a collapsed strip, and the
 * settle from that to a portrait banner is the first of the header's two
 * animations.
 *
 * The other is the crop. A banner wider than the card is cropped by the cover fit,
 * and which part survives used to be decided by the transform's centre origin -
 * the reader's choice in the layout sheet now moves it (see [ProfileBannerAnchor]),
 * on [ExpressiveMotion.SettleSpatial] so the artwork slides rather than jumps.
 */
@Composable
private fun Banner(
    state: UserOverviewUiState.Success,
    shape: ProfileBannerShape,
    anchor: ProfileBannerAnchor,
    drift: Boolean,
    /** How far the list has scrolled, in pixels; see [ProfileHeaderCard]. */
    scrollOffset: () -> Float,
    modifier: Modifier = Modifier
) {
    val banner = state.bannerUrl?.takeIf { it.isNotBlank() }
    val avatar = state.avatarUrl?.takeIf { it.isNotBlank() }
    // Dantotsu's profile header draws the avatar in the banner slot when the
    // account has not uploaded a banner (`user.bannerImage ?: user.avatar?.medium`).
    // AniSequel used to show only the gradient for those accounts, which made a
    // profile with a portrait but no banner look unfinished next to the reference.
    //
    // The fallback is still a *banner* slot, so it is cropped rather than measured
    // as a square upload: its sizing stays at the shape's ratio (landscape under
    // Adapt) instead of turning the header into a page-wide square.
    val artwork = banner ?: avatar
    val avatarFallback = banner == null && artwork != null
    // Keyed on the URL: a different picture is a different measurement, and reusing
    // the last one drew a portrait banner at the previous landscape height for the
    // frame before its own size landed.
    //
    // The remembered size is the second half of the same idea. The measurement only
    // arrives with the decoded picture, so without it every open - including one
    // whose banner was already on disk - laid the header out at the landscape
    // placeholder and animated to the real height a frame later. A revisit should
    // not have to re-measure a picture it has drawn before.
    var imageSize by remember(artwork) {
        mutableStateOf(
            if (avatarFallback) Size.Zero else BannerAspectMemory.of(artwork) ?: Size.Zero
        )
    }
    val context = LocalContext.current
    val bannerMemoryKey = artwork?.let { "profile-banner:$it" }
    // Same reasoning as the avatar's request: one stable object per URL, and an
    // explicit disk key so the artwork survives the process. A 5MB animated banner
    // is exactly the download a profile should never repeat. Crossfade is off and
    // the last painter is remembered for the same tab-switch/list-recycling reason
    // as the avatar, and Dantotsu's banner is likewise cached and redrawn from its
    // retained view rather than faded in on every visit.
    val bannerRequest = remember(artwork) {
        artwork?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .diskCacheKey("profile-banner:$url")
                .diskCachePolicy(CachePolicy.ENABLED)
                .networkCachePolicy(CachePolicy.ENABLED)
                .crossfade(false)
                .build()
        }
    }
    val cachedBanner = remember(bannerMemoryKey) {
        bannerMemoryKey?.let(ProfileArtworkMemory::painter)
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // The drawn height, knees and all: Adapt softens the picture's ratio
        // and then its height against this width, so a panorama stops short of
        // a sliver and a vertical upload short of a tower without either
        // landing on a fixed height. The presets come back exact.
        val targetHeight = ProfileBannerSizing.adaptedHeightDp(
            shape = shape,
            widthDp = maxWidth.value,
            imageWidth = imageSize.width,
            imageHeight = imageSize.height
        ).dp
        // Spring physics, and `FastSpatialDp` rather than a literal: this is a
        // layout adaptation the reader did not ask for, so it has to feel like the
        // picture settling into place, not like a settings control responding.
        val height by animateDpAsState(
            targetValue = targetHeight,
            animationSpec = ExpressiveMotion.FastSpatialDp,
            label = "profile_banner_height"
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(
                    RoundedCornerShape(
                        bottomStart = ExpressiveShapes.LargeCorner,
                        bottomEnd = ExpressiveShapes.LargeCorner
                    )
                )
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            // The themed base is drawn for *every* profile, not only the ones with no
            // banner URL.
            //
            // Two kinds of account used to fall through to nothing: one with no banner
            // at all, and - the case a `if (banner != null)` cannot see - one whose
            // banner URL exists but will not load. The second left a flat
            // `surfaceContainerHigh` rectangle where the picture should be, which looks
            // less like "no artwork" than like a broken image. Painting the gradient and
            // the sparkle underneath means a failed load reveals a designed header, and
            // a successful one covers it completely.
            BannerFallback()

            if (bannerRequest != null) {
                // The anchor is animated rather than snapped: the picture is the
                // page's largest thing, and a crop that jumps between three
                // positions reads as a broken layout, while a slide reads as the
                // artwork being moved - which is what the setting does.
                //
                // Drift moves the *target* to the centre instead of overriding the
                // anchor afterwards: the sweep is drawn around the anchor, so a side
                // left in place would push the middle of every period onto that edge
                // and spend half of it clamped there - and switching drift on would
                // snap the picture sideways before it ever started moving. Aiming the
                // spring at the centre slides the crop in and back out again.
                //
                // Read in the draw phase by the backdrop (see its `anchor`), so this
                // spring never recomposes the header while it runs.
                val anchorFraction = animateFloatAsState(
                    targetValue = if (drift) 0.5f else anchor.fraction,
                    animationSpec = ExpressiveMotion.SettleSpatial,
                    label = "profile_banner_anchor"
                )
                PannableBackdrop(
                    model = bannerRequest,
                    contentDescription = "Profile Banner",
                    placeholder = cachedBanner,
                    initialImageSize = if (avatarFallback) Size.Zero else imageSize,
                    drift = drift,
                    anchor = { anchorFraction.value },
                    onImageSize = { measured ->
                        if (!avatarFallback) {
                            imageSize = measured
                            BannerAspectMemory.remember(artwork, measured)
                        }
                    },
                    onImageLoaded = { painter ->
                        bannerMemoryKey?.let { key ->
                            ProfileArtworkMemory.remember(key, painter)
                        }
                    },
                    // The artwork lags the page and grows just enough to keep
                    // covering the box it is being pulled out of - the same
                    // bargain the title page's hero makes, and the reason the
                    // banner reads as a picture the page moves over rather than
                    // a sticker scrolling with it.
                    //
                    // Read in the draw phase: the list can scroll at 120Hz over
                    // an image the layout has not touched. The zoom is derived
                    // from the lag rather than animated separately, so the top
                    // edge of the picture stays pinned to the top of the box at
                    // every scroll position: scaling by `1 + 2*lag/height` about
                    // the centre lifts the top edge by exactly `lag`, and the
                    // translation puts it back. No gap can open, and there is no
                    // second number to drift out of step with the first.
                    modifier = Modifier.graphicsLayer {
                        val boxHeight = size.height
                        if (boxHeight > 0f) {
                            val lag = (scrollOffset() * PARALLAX_FOLLOW)
                                .coerceIn(0f, boxHeight * PARALLAX_MAX_LAG)
                            translationY = lag
                            val zoom = 1f + 2f * lag / boxHeight
                            scaleX = zoom
                            scaleY = zoom
                        }
                    }
                )
                // Weighted toward the bottom so the artwork stays visible at the top
                // while the identity line below has a surface to sit on.
                //
                // The stops are `Copy` of black at a *low* alpha above the midpoint
                // rather than the previous 0.10/0.28: a scrim that darkens a banner the
                // reader can now drag sideways darkens whichever part of the picture is
                // currently on screen, so a heavy one darkens different artwork
                // depending on where they stopped scrolling.
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.06f),
                                0.40f to Color.Transparent,
                                0.72f to Color.Black.copy(alpha = 0.22f),
                                1.0f to MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                            )
                        )
                )
            }
        }
    }
}

/**
 * The header's artwork when there is no picture to show.
 *
 * A gradient from the reader's own containers plus the sparkle mark, which is the
 * same language the empty states use. It sits *behind* the banner as well as in
 * place of it, so a broken URL does not punch a hole in the page.
 */
@Composable
private fun BannerFallback() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.90f),
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = AppVectorIcons.ProfilePerson,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
            modifier = Modifier.size(52.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdentityMetaRow(
    state: UserOverviewUiState.Success,
    relationship: ProfileRelationship
) {
    // The profile's minute tick, the same one the cards below use: read from the
    // wall clock inside the chip, "Updated 4m ago" froze for as long as the header
    // stayed composed and moved only on an unrelated recomposition.
    val now = Instant.ofEpochSecond(rememberNowEpochSecond())
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // The relationship leads the row: it is the one chip that answers a
        // question about *this viewer*, where the membership chip below
        // answers one about the account itself. In the FlowRow it wraps with
        // the rest instead of pushing a long username off the line.
        if (relationship.isShown) {
            RelationshipBadge(relationship = relationship)
        }
        MetaChip(
            icon = AppVectorIcons.Star,
            text = if (state.isDemoMode) "AniSequel Demo Profile" else "AniList Member",
            emphasised = true
        )
        state.updatedAt?.let {
            MetaChip(
                icon = AppVectorIcons.Schedule,
                text = "Updated ${formatRelativeSeconds(it, now)}"
            )
        }
        state.createdAt?.let {
            MetaChip(
                icon = AppVectorIcons.Calendar,
                text = "Joined ${formatJoinYear(it)}"
            )
        }
    }
}

/**
 * One piece of header metadata as a capsule.
 *
 * The emphasised variant is the membership line, tinted with `primary` so the
 * identity reads before the dates - the same hierarchy the old stacked rows had,
 * without the two lines of vertical space they cost.
 */
@Composable
private fun MetaChip(
    icon: ImageVector,
    text: String,
    emphasised: Boolean = false
) {
    val container = if (emphasised) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = if (emphasised) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .clip(ExpressiveShapes.pill)
            .background(container)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * One relationship state as a capsule, in the MetaChip's visual language.
 *
 * Mutual is emphasised like the membership chip - it is the strongest thing
 * the header can say about the viewer - while the one-way states sit at the
 * row's resting tint, so the badge informs without outranking the username.
 * The label crossfades on change: a follow tap repainting the chip instantly
 * reads as a different control, while a fade reads as the same fact updating.
 */
@Composable
private fun RelationshipBadge(relationship: ProfileRelationship) {
    AnimatedContent(
        targetState = relationship,
        transitionSpec = {
            fadeIn(animationSpec = ExpressiveMotion.FastEffects) togetherWith
                fadeOut(animationSpec = ExpressiveMotion.FastEffects)
        },
        label = "profile_relationship_badge",
        modifier = Modifier.testTag("profile_relationship_badge")
    ) { current ->
        // Colours follow the state being drawn, not the target: during the
        // crossfade the outgoing chip keeps its own tint instead of flashing
        // the incoming one's behind a half-faded label.
        val container = when (current) {
            ProfileRelationship.MUTUAL -> MaterialTheme.colorScheme.primaryContainer
            ProfileRelationship.FOLLOWING -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        }
        val content = when (current) {
            ProfileRelationship.MUTUAL -> MaterialTheme.colorScheme.onPrimaryContainer
            ProfileRelationship.FOLLOWING -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        Text(
            text = current.displayName,
            style = MaterialTheme.typography.labelMedium,
            color = content,
            maxLines = 1,
            modifier = Modifier
                .clip(ExpressiveShapes.pill)
                .background(container)
                .padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

/**
 * Where in the header's collapse the identity block starts leaving to the right.
 *
 * The banner is above the block, so the block only reaches the top of the viewport
 * once roughly the banner's height of the header has gone. Starting the sweep
 * before that would move a row that is still halfway down the page; starting it
 * at 1.0 would draw it off screen, where nobody can see it. 0.55 - about where the
 * block's top meets the top of the viewport on an ordinary landscape banner - and
 * the last 0.45 of the collapse is the stretch the block spends as the top row.
 */
private const val SWEEP_START = 0.55f

/** How far across its own width the identity block travels by the end of the sweep. */
private const val SWEEP_TRAVEL = 0.55f

/**
 * How fast the banner artwork follows the scroll.
 *
 * 0.16 is a sixteenth of a pixel of lag per pixel scrolled, capped by
 * [PARALLAX_MAX_LAG] below. At 0.5 the picture would look welded to the screen; at
 * 0 it would simply scroll with the page, which is what the header already did.
 */
private const val PARALLAX_FOLLOW = 0.16f

/**
 * The largest fraction of the banner's own height the artwork can lag by.
 *
 * The zoom that keeps the box covered grows with the lag (`1 + 2 * lag / height`),
 * so this is also the cap on the crop the motion adds: 0.08 is a 16% zoom at the
 * end of the first half-screen of scroll, which is a depth cue rather than a
 * second animation competing with the drift. It also bounds the artwork's
 * horizontal crop, which a reader never chose and should not have to notice.
 */
private const val PARALLAX_MAX_LAG = 0.08f
