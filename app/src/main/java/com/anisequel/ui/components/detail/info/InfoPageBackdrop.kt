package com.anisequel.ui.components.detail.info

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Dimension
import coil.size.Size as CoilSize
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.namespaceKey
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.data.repository.InfoBackdropBlur
import com.anisequel.data.repository.InfoBackdropSource
import com.anisequel.data.repository.InfoBackdropTint
import com.anisequel.ui.components.cards.unseamedCover
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.theme.CoverColors
import com.anisequel.ui.theme.DynamicThemeBuilder
import com.anisequel.ui.theme.LocalAppDarkTheme

/**
 * The artwork behind the whole Info page, under the cards.
 *
 * ## Why this is not the hero's backdrop
 *
 * The hero already draws its own full-bleed artwork and hands it over to the page
 * with a gradient that ends on `surface`. Below that, the page was a flat container
 * colour - the title's art stopped at the first card and the rest of the scroll was
 * grey. This draws the *same* image full-screen behind the list instead, so the
 * colour is still there further down the page; the hand-off below decides where it
 * is allowed to show through.
 *
 * ## Why the hand-off is anchored to the hero, not to the window
 *
 * The fade from `surface` to the artwork used to be a fixed fraction of the
 * viewport (`surface` at 0, transparent at 42%). That is approximately the hero's
 * height only on a phone at rest, and the "approximately" is the bug. The hero is
 * a measured item that scrolls; the fraction was a fixed line across the window.
 * By the hero's bottom edge the fade was already almost transparent, so the 16dp
 * item gap under it - and the top of the first card - showed the artwork at nearly
 * full strength beneath a hero whose own scrim had just landed on opaque
 * `surface`.
 *
 * The scale mismatch made it worse. This layer draws the banner with
 * `ContentScale.Crop` into a full-window box, while the hero crops the same banner
 * into its 340dp box, so the "continuation" below the hero was the same picture at
 * a very different zoom - a second, closer view of the scene. That is the cut
 * between the artwork and the page that readers kept reporting, and matching the
 * two gradients could never fix it because the two images were never the same
 * picture on screen.
 *
 * [heroBottom] is the hero's real laid-out edge, read from the list's own layout in
 * the draw phase. The mask is opaque `surface` at that line and fades the artwork
 * in over [HERO_HANDOFF_FADE] of the content below it, so the page's background is
 * the colour the hero ends on exactly where the two meet, and the artwork arrives
 * under the first card instead of in the edge above it. Both the hero and this
 * line are measured from the list, so the relationship holds at every scroll
 * position and every font scale; there is no viewport fraction or assumed hero
 * height left to drift.
 *
 * ## Why the cards still read
 *
 * The cards are `surfaceContainer` at 86% alpha: they are meant to sit on the app's
 * background, not on a photograph. Two things keep the page legible without turning
 * the backdrop off. The blur (see [InfoBackdropBlur]) removes the high-frequency
 * detail that competes with text, and the scrim below is the scheme's own `surface`
 * at increasing alpha - the same role the page body uses, so a light theme gets a
 * light wash and a dark theme a dark one, instead of one hard-coded black overlay.
 * The edges are a little lighter than the old 30%-88% ramp so the hero's art still
 * shows through near the top while the dense lower cards keep the extra contrast.
 *
 * ## The parallax
 *
 * [collapse] is read inside `graphicsLayer`, so the drift is a draw-phase transform.
 * The backdrop is *behind* the scrolling list rather than part of it; moving it a
 * little against the scroll is what tells the reader there is depth under the page
 * instead of a screenshot pinned to the window.
 */
@Composable
internal fun InfoPageBackdrop(
    media: MediaNode,
    source: InfoBackdropSource,
    blur: InfoBackdropBlur,
    tint: InfoBackdropTint = InfoBackdropTint.DEFAULT,
    collapse: () -> Float,
    /**
     * The hero's bottom edge in viewport pixels; `POSITIVE_INFINITY` before the
     * list has measured anything, and `NEGATIVE_INFINITY` once item zero has
     * scrolled out of it. Read inside the draw phase, like [collapse]: it changes
     * on every scrolled frame, and a value read in composition would recompose
     * the backdrop for the whole scroll.
     */
    heroBottom: () -> Float,
    modifier: Modifier = Modifier
) {
    val chosenPoster = cardPosterUrl(media)
    val artwork = when (source) {
        InfoBackdropSource.BANNER -> media.bannerImage?.takeIf { it.isNotBlank() }
            ?: chosenPoster
        InfoBackdropSource.COVER -> chosenPoster
        InfoBackdropSource.OFF -> null
    }
    val surface = MaterialTheme.colorScheme.surface
    // Animated rather than switched: the three radii are far enough apart that a
    // snap reads as the image being replaced, and the blur is one of the settings
    // a reader tries both ways. `SettleSpatialDp`, not `FastSpatialDp`: a blur is
    // not a position, and a bouncy spring towards a *smaller* radius overshoots
    // below zero, where Compose has no radius to draw. The coerce is the hard
    // floor for the same reason, and both keep the motion style reachable.
    // The State, not the delegated value: the radius is read inside the artwork's
    // `graphicsLayer` below, in the draw phase. Reading it here recomposed the
    // whole backdrop - Crossfade, image request and all - on every frame of the
    // spring, to change one render effect.
    val radius = animateDpAsState(
        targetValue = blur.radiusDp.dp,
        animationSpec = ExpressiveMotion.SettleSpatialDp,
        label = "info_backdrop_blur"
    )

    // How wide the backdrop is allowed to decode - see [backdropDecodeWidthPx].
    //
    // The *display's* width, read synchronously from the resources, rather than a
    // measured box or `LocalWindowInfo`: the sheet is a full-screen dialog, so the
    // display is the box, and both of the alternatives can report zero on the first
    // composition - which would mean no cap on the frame that matters, a second
    // decode at the capped size the moment the size arrived, and a page that paid
    // twice for the artwork it is trying to draw once.
    val context = LocalContext.current
    val displayWidthPx = context.resources.displayMetrics.widthPixels
    val decodeWidthPx = backdropDecodeWidthPx(displayWidthPx, blur)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(surface)
            .testTag("info_page_backdrop")
    ) {
        if (artwork != null) {
            // Keyed on the title so the crossfade only covers the same title's
            // artwork improving (AniList cover -> banner). Unkeyed, a relation hop
            // or a Back crossfaded the previous title's backdrop under the new
            // page's instant content - a ghost of the other show's art - and kept
            // two full-screen bitmaps live through the swap.
            key(media.namespaceKey) {
                Crossfade(
                    targetState = artwork,
                    animationSpec = ExpressiveMotion.FastEffects,
                    label = "info_page_backdrop_artwork",
                    modifier = Modifier.fillMaxSize()
                ) { active ->
                    AsyncImage(
                        model = remember(active, decodeWidthPx, context) {
                            // A `String` when there is no cap, so the no-blur path is the
                            // same request Coil built before this existed.
                            decodeWidthPx?.let { width ->
                                ImageRequest.Builder(context)
                                    .data(active)
                                    // Width only: Coil scales the height to keep the
                                    // artwork's aspect, which is what stops the
                                    // `ContentScale.Crop` below from squashing faces.
                                    .size(CoilSize(width, Dimension.Undefined))
                                    .build()
                            } ?: active
                        },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        // Top-anchored for the same reason as the hero: a wide banner's
                        // useful pixels are its top edge, and a centred crop cuts the
                        // same faces twice.
                        alignment = Alignment.TopCenter,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val scroll = collapse()
                                // A gentle drift, not the hero's full travel: this is
                                // already behind the whole page, and moving it as far as
                                // the hero does would expose the surface at its bottom
                                // edge during a long scroll. The scale grows with the
                                // shift: at 1.01 the top over-cover of a full-screen
                                // box is a few pixels against a 38dp shift, so the
                                // flat surface showed as a band along the top edge
                                // once the hero had collapsed; see `parallaxCoverScale`.
                                val shift = scroll * BACKDROP_PARALLAX.toPx()
                                translationY = shift
                                val coverScale =
                                    parallaxCoverScale(BACKDROP_SCALE, shift, size.height)
                                scaleX = coverScale
                                scaleY = coverScale
                                // Crisp is radius 0: no render effect, so "off" costs
                                // no offscreen layer - the same rule `Modifier.blur`
                                // needed a branch for, kept here by leaving the effect
                                // unset. The coerce is the floor the spring can
                                // overshoot through on its way to a smaller radius.
                                val blurRadius = radius.value.coerceAtLeast(0.dp).toPx()
                                renderEffect = if (blurRadius > 0f) {
                                    BlurEffect(blurRadius, blurRadius, TileMode.Clamp)
                                } else {
                                    null
                                }
                            }
                            .unseamedCover()
                    )
                }
            }

            // The theme's colour, under the legibility scrim. Tinted is a wash of
            // the scheme's primary over the artwork, which is what makes a brown
            // or grey key visual belong to the app rather than to its own poster;
            // natural leaves the pixels alone. It sits *below* the scrim so the
            // cards' text is still read against `surface`, not against pigment.
            if (tint == InfoBackdropTint.TINTED) {
                // The poster's own colour when the session has read it, not only
                // the brand's primary: this is the wash that makes the page belong
                // to the artwork, and it now follows BetterPosters art too.
                val dark = LocalAppDarkTheme.current
                val wash = CoverColors.color(chosenPoster)?.let {
                    DynamicThemeBuilder.accentColor(it, dark = dark)
                } ?: MaterialTheme.colorScheme.primary
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // A slow top-to-bottom falloff instead of a flat 18% film:
                        // the tint is strongest where the hero's art is still the
                        // subject and recedes under the denser surface scrim below,
                        // so the page keeps the title's colour without going muddy.
                        .background(
                            Brush.verticalGradient(
                                0f to wash.copy(alpha = 0.24f),
                                0.55f to wash.copy(alpha = 0.16f),
                                1f to wash.copy(alpha = 0.08f)
                            )
                        )
                        .testTag("info_page_backdrop_tint")
                )
            }

            // The hand-off from the hero - see the KDoc. Drawn in the draw phase
            // rather than composed as a brush because [heroBottom] changes on
            // every scrolled frame; that invalidates this draw without
            // recomposing the backdrop, the same bargain the parallax makes.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val top = heroBottom()
                        val fade = HERO_HANDOFF_FADE.toPx()
                        // First frame: the hero is drawn but the list has not
                        // measured its items yet, so there is no edge to anchor
                        // to. Stay on surface rather than showing the artwork
                        // through the gap for the frame before it arrives.
                        if (top == Float.POSITIVE_INFINITY) {
                            drawRect(surface)
                            return@drawBehind
                        }
                        // The list stops reporting item zero the moment its last
                        // pixel leaves the viewport, so the measured edge would
                        // jump from 0 to "gone" and the artwork would pop on at
                        // the top of the page. Fading the hand-off out across the
                        // hero's last fade-length of travel - the same distance it
                        // covers below itself - gets it to zero before the item is
                        // disposed, so the artwork arrives as the header leaves
                        // instead of appearing all at once once it is gone.
                        val strength = if (top == Float.NEGATIVE_INFINITY) {
                            0f
                        } else {
                            (top / fade).coerceIn(0f, 1f)
                        }
                        if (strength <= 0f) return@drawBehind
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to surface.copy(alpha = strength),
                                1f to surface.copy(alpha = 0f),
                                startY = top,
                                endY = top + fade
                            )
                        )
                    }
            )

            // The legibility layer. Weighted from light at the top - where the hero
            // has already painted its own scrim - to heavier where the page's dense
            // cards are. `surface`, not black: see the KDoc.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to surface.copy(alpha = 0.24f),
                            0.35f to surface.copy(alpha = 0.58f),
                            1f to surface.copy(alpha = 0.86f)
                        )
                    )
            )
        }
    }
}

/**
 * How far the backdrop travels against a fully collapsed hero.
 *
 * Read as a fraction of the hero's collapse rather than of the whole page: the
 * page has no single length to normalise against (its items differ in height by an
 * order of magnitude), and the first 200dp are the stretch where the artwork is
 * still the subject rather than a wash.
 */
private val BACKDROP_PARALLAX = 38.dp

/**
 * One percent of over-cover, for the same rounding reason as the hero.
 *
 * `Crop` rounds its destination to whole pixels and can land a row short; the
 * missing row would show the plain surface along the top edge of a page that is
 * otherwise full of artwork.
 */
private const val BACKDROP_SCALE = 1.01f

/**
 * How far below the hero's edge the page's artwork takes over.
 *
 * Long enough that the artwork arrives under the content rather than at the seam
 * (the bug was a hard band in the 16dp item gap), and short enough that the page
 * is visibly the title's artwork by the time the first card has been read.
 */
private val HERO_HANDOFF_FADE = 200.dp

/**
 * The width, in pixels, the backdrop's artwork may decode at.
 *
 * ## What the full-size decode was costing
 *
 * The backdrop is a full-screen decoration under an 18dp blur and a scrim that runs
 * from 24% to 86% of `surface`. It was decoded at the panel's own resolution - on a
 * 1080x2400 phone that is a ~10MB bitmap held against a 1900px-wide source, and two
 * of them are live while the artwork crossfades from the AniList cover to the banner
 * the detail response brings. None of that detail can be seen: the blur removes it,
 * and the scrim lowers the contrast of what is left. What the pixels *do* cost is
 * real - the decode is on the frame the page opens on, and the bitmap competes for
 * the same heap percentage as the poster memory cache, so opening a page can evict
 * the covers the list behind it is about to draw again.
 *
 * The hero draws the same picture sharp, and it is untouched: this is the copy
 * nobody is looking at.
 *
 * ## Why the divisor follows the blur
 *
 * The three settings are not three tastes, they are three amounts of remaining
 * detail, so the honest cap is the one that matches them. Among them, `CRISP` is
 * the case that must not be capped at all - a sharp backdrop is the picture, and
 * half-resolution art under text is exactly the softness the reader turned the
 * blur off to avoid. It returns null, meaning "no cap": the request is the plain
 * URL, which is what the page asked Coil for before this existed.
 */
internal fun backdropDecodeWidthPx(containerWidthPx: Int, blur: InfoBackdropBlur): Int? {
    if (containerWidthPx <= 0) return null
    val divisor = when (blur) {
        InfoBackdropBlur.CRISP -> return null
        InfoBackdropBlur.SOFT -> 2
        InfoBackdropBlur.HEAVY -> 3
    }
    return (containerWidthPx / divisor).coerceAtLeast(1)
}
