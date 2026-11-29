package com.anisequel.ui.components.detail.info

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.displayName
import com.anisequel.data.model.formatLabel
import com.anisequel.data.model.isManga
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.pageUrl
import com.anisequel.data.model.posterColor
import com.anisequel.data.model.posterUrl
import com.anisequel.data.model.statusLabel
import com.anisequel.data.model.studioCredits
import com.anisequel.data.repository.InfoBackdropSource
import com.anisequel.data.repository.InfoBackdropTint
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.detail.HERO_POSTER_BORDER_WIDTH
import com.anisequel.ui.components.detail.HERO_POSTER_ELEVATION
import com.anisequel.ui.components.detail.LocalDetailCoverReveal
import com.anisequel.ui.components.detail.LocalDetailCoverTarget
import com.anisequel.ui.components.openExternalUrlOrCopy
import com.anisequel.ui.components.cards.PosterPlaceholder
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.cards.toCoverColorOrNull
import com.anisequel.ui.components.cards.unseamedCover
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.expressiveHoldGesture
import com.anisequel.ui.theme.CoverColors
import com.anisequel.ui.theme.DynamicThemeBuilder
import com.anisequel.ui.theme.LocalAppDarkTheme
import com.anisequel.ui.theme.LocalImmersiveMode
import com.anisequel.ui.theme.asHeroTitle
import com.anisequel.ui.theme.immersiveDisplayInsets
import kotlinx.coroutines.delay

/**
 * The Info page's hero: the artwork, behind its own title.
 *
 * ## Why the first frame is the key visual and the banner arrives after it
 *
 * The dashboard's list query does not fetch `bannerImage`, so a hero that waited
 * for a banner started as a flat grey slab for every sheet opened from the
 * dashboard. The key visual is always in hand - it is the artwork the reader just
 * tapped - so it is drawn first and the banner dissolves in over it when the
 * detail response lands. [InfoHeroBackdrop] owns that crossfade.
 *
 * The sheet used to lead with the banner alone, with the title lockup over a dark
 * scrim, and a banner cropped into a hero can compete with the title sitting on
 * top of it. That is why the scrim below is weighted for sharp art rather than
 * for the banner: whichever of the two is on screen, the lockup has its own
 * gradient to sit on.
 *
 * ## Why the artwork is sharp and the scrim does the work
 *
 * It used to be blurred at 26dp, on the reasoning - still recorded on the old
 * constant - that a sharp key visual puts its own lettering and faces behind the
 * title lockup and the two fight. That reasoning was sound and the treatment was
 * still wrong, because 26dp of blur is not a scrim: it is the artwork redrawn as
 * an impression of itself. A hero is the one place a reader decides what a title
 * looks like, and the poster's own artwork is the thing worth showing them.
 *
 * So the blur is gone and the legibility it was buying moved into the gradient
 * below, which is weighted for sharp art and can be read in one place. The
 * `ProfileActivityCard` backdrop keeps its blur, and the difference is deliberate:
 * that is a 64dp wash behind a title on a card, where the art is a colour hint and
 * never the subject.
 *
 * ## The collapse
 *
 * [collapse] is read inside the `graphicsLayer` lambda, so the parallax is a
 * draw-phase transform: the page can scroll at 120Hz over an image the layout has
 * not touched. It is a function rather than a value because a value would
 * recompose the hero - and every sibling in the list - on every scrolled frame.
 *
 * Three things move against each other as it collapses, all of them from that one
 * number:
 *
 * - the backdrop *lags* the page and grows, so it keeps covering the box it is
 *   being pulled out of;
 * - the lockup *leads* it, and the two fades hand the page over to the cards
 *   underneath - the artwork recedes and the docked bar arrives carrying the
 *   title the lockup was showing. They are deliberately different fades: the
 *   backdrop keeps a floor, because it is what is left of the artwork once the
 *   title has gone and a hero that faded to nothing would leave a bare band of
 *   container colour for the last 140dp of its own height; the lockup goes all
 *   the way out, because by then the bar at the top of the screen is
 *   *displaying its title*, and two titles is one too many;
 * - the lockup settles onto the artwork on arrival ([sectionReveal] index zero,
 *   the page's own entrance), because the backdrop is already drawn: this is
 *   content landing on a picture, not a picture appearing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InfoHero(
    media: MediaNode,
    relationLabel: String?,
    collapse: () -> Float,
    /**
     * Opens the full-screen artwork, carrying the poster's window bounds.
     *
     * The rectangle is what lets the viewer grow out of the picture the reader
     * actually tapped. It is nullable because the poster can be measured before
     * its first layout pass - a tap cannot land before that, but the callback is
     * also reachable from semantics, which can.
     */
    onOpenCover: (Rect?) -> Unit,
    onClose: () -> Unit,
    /**
     * Opens the page for one of this title's studios.
     *
     * The chip on the lockup is tappable for the same reason the ones in the
     * Details card are: the studio a show is by is the one credit people follow,
     * and this is the first place it is drawn.
     */
    onOpenStudio: (Int, String?) -> Unit = { _, _ -> },
    /** Which artwork the hero draws: the banner, the cover, or the cover as a fallback. */
    backdropSource: InfoBackdropSource = InfoBackdropSource.DEFAULT,
    /** Natural or tinted; the same choice the page below the hero draws with. */
    tint: InfoBackdropTint = InfoBackdropTint.DEFAULT,
    /**
     * Opens the in-page appearance editor, or null on a host that cannot write
     * one. Null removes the palette button rather than drawing one that does
     * nothing, which is the rule the studio credits follow.
     */
    onOpenAppearance: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val immersive = LocalImmersiveMode.current
    // The poster's bounds at the last layout pass. Captured here rather than in
    // the page because this is where the rectangle exists; the page only needs it
    // long enough to hand to the viewer.
    var posterBounds by remember(media.namespaceKey) { mutableStateOf<Rect?>(null) }
    val coverReveal = LocalDetailCoverReveal.current
    val coverTarget = LocalDetailCoverTarget.current
    val posterShape = MaterialTheme.shapes.medium
    // One value for the stroke and for what the flight records, so the copy cannot
    // land with a frame the hero is not drawing.
    val posterBorder = Color.White.copy(alpha = 0.22f)
    val openCover: () -> Unit = { onOpenCover(posterBounds) }
    // Long-pressing the title is the shortcut to the one thing people do with a
    // title on this page: take it somewhere else. The full name sheet with its
    // four copy buttons is still the discoverable path; this is the one gesture
    // a reader who already knows the title tries first.
    // Keyed on the type as well as the id: a relation can cross the anime/manga
    // boundary, where `anime/7` and `manga/7` are different titles, and the
    // adjacent `posterBounds` below is keyed the same way. Id alone let a
    // confirmation still on screen from the title the reader left appear over the
    // one they just opened.
    var titleCopied by remember(media.namespaceKey) { mutableStateOf(false) }
    // `expressiveHoldGesture`'s `pointerInput(Unit)` keeps the first lambda it saw,
    // and the sheet can swap the list node for the detail node under a live hero -
    // so the title is read through a state rather than captured.
    val currentTitle = rememberUpdatedState(media.displayName)
    LaunchedEffect(titleCopied) {
        if (!titleCopied) return@LaunchedEffect
        delay(COPY_CONFIRMATION_MILLIS)
        titleCopied = false
    }
    // The extracted seed first. It is read from the pixels the reader is looking
    // at, and it is the same colour the theme is built from - so the hero's
    // backdrop, the shadow around the cover and the buttons below cannot be three
    // different readings of the same artwork. AniList's own field is the fallback
    // for the frames before the decode lands, and for a cover that cannot be read.
    //
    // Both are put through `accentColor`, which is the tone the *scheme* uses for
    // `primary`. Drawing the raw pixel instead made the agreement worse than the
    // mismatch it was meant to avoid: a night-sky cover scores a near-black bin, so
    // its shadow and placeholder were invisible on a dark sheet, and a snow cover
    // flashed white behind the poster for the frames before it loaded. Same hue,
    // same chroma, a tone that is always the colour the buttons are.
    //
    // `CoverColors.color` is read *outside* the `remember` on purpose: it is
    // snapshot state, so the hero must recompose when the extraction lands. The
    // conversion itself - an HCT conversion and a palette sample - is what is
    // memoised, because the hero recomposes several times inside one open and the
    // seed only changes once.
    // The poster the page draws, resolved once: the lockup's cover and the blurred
    // backdrop behind it have to be the same picture, or the tint is sampled from
    // one artwork and laid under another. Resolved *before* the seed now, because
    // the seed is read from this picture - the BetterPosters art when the reader
    // chose it, the AniList cover otherwise.
    val poster = cardPosterUrl(media)

    val coverSeed = CoverColors.color(poster)
        ?: CoverColors.color(media.posterUrl)
        ?: media.posterColor.toCoverColorOrNull()
    // The app's resolved mode, not the phone's: the theme can be forced to Light or
    // Dark, and `accentColor` picks tone 40 or 80 from this flag. Asking the phone
    // meant a reader who forced Dark on a light phone got the light tone behind a
    // dark hero - the mismatch this accent pipeline exists to prevent.
    val dark = LocalAppDarkTheme.current
    val coverFallback = MaterialTheme.colorScheme.surfaceContainerHigh
    val coverColor = remember(coverSeed, dark, coverFallback) {
        coverSeed?.let {
            DynamicThemeBuilder.accentColor(it, dark = dark)
        } ?: coverFallback
    }
    // The artwork's second colour: the vibrancy pass in the quantizer picks a
    // distinct hue from the same pixels, and this is it in the scheme's tone. A
    // gradient between it and the primary seed gives the hero depth without
    // inventing a colour the poster does not contain; a cover with only one hue
    // falls back to the seed itself, so the gradient is flat rather than borrowed.
    val accentSeed = CoverColors.accent(poster) ?: CoverColors.accent(media.posterUrl)
    val coverAccent = remember(accentSeed, dark, coverColor) {
        accentSeed?.let {
            DynamicThemeBuilder.accentColor(it, dark = dark)
        } ?: coverColor
    }
    val surface = MaterialTheme.colorScheme.surface
    // The box behind the full-bleed artwork. The accent at full strength is right
    // for the small poster and its shadow, and wrong here: tone 80 in a dark sheet
    // is a light panel, so the frames before the poster decodes flashed white at
    // 340dp. Held back toward the sheet's own surface, it is still the show's
    // colour and still a colour you can look at.
    val heroBackdrop = Brush.verticalGradient(
        listOf(
            lerp(surface, coverColor, BACKDROP_TINT),
            lerp(surface, coverAccent, BACKDROP_TINT * 0.72f)
        )
    )
    // The banner when there is one, the key visual before that.
    //
    // The sheet used to draw the key visual twice - as the lockup's cover and again
    // full-bleed behind it - and never showed the banner AniList actually stores as
    // a backdrop. The old `bannerImage ?: posterUrl` was reverted because the
    // summary node has no banner, so the artwork swapped mid-entrance the moment
    // the detail landed. The crossfade in [InfoHeroBackdrop] makes that swap a
    // dissolve instead, and both images are drawn full-bleed from their top edge -
    // see that file for the sizing bug that used to keep either from drawing at
    // all.
    //
    // The backdrop setting owns this choice too: a reader who asked the page to
    // draw the cover should not still meet the banner at the top of it. `OFF`
    // deliberately falls back to the cover rather than leaving the hero empty -
    // it switches off the *page* wash, not the title's artwork.
    val banner = media.bannerImage
        ?.takeIf { backdropSource == InfoBackdropSource.BANNER && it.isNotBlank() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            // `heightIn`, not `height`: the hero is a fixed 340dp of artwork on a
            // phone, but a reader at a 200% font scale needs the lockup to grow
            // past it rather than have its title clipped. The artwork is a
            // background, so letting the box grow with the text is free.
            .heightIn(min = HERO_HEIGHT)
            .background(heroBackdrop)
    ) {
        InfoHeroBackdrop(
            banner = banner,
            posterUrl = poster,
            collapse = collapse
        )

        // The same tint as the page under it, on the same side of the scrim. A
        // hero that stayed natural above a tinted page read as two different
        // titles stitched together at the first card.
        if (tint == InfoBackdropTint.TINTED) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
            )
        }

        // The whole backdrop is the tap target for the full-screen artwork.
        //
        // Until now only the 116dp poster answered a tap, so anywhere else in these
        // 340dp of image did nothing - while this file's own comment promised the
        // full picture was "one tap away". Drawn here, before the scrim and the
        // lockup, so the poster's hold-and-tap and the title's copy gesture are
        // nearer the finger and keep their regions; this layer only claims the
        // artwork itself. No ripple: it would ink a rectangle over the banner the
        // sheet is showing, and the label is what tells a screen reader what the
        // region does.
        val backdropInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(
                    interactionSource = backdropInteraction,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = "Open the full-screen artwork",
                    onClick = openCover
                )
        )

        // The page runs under the status bar now, so the top of the artwork has to
        // carry the system icons. This is a separate, short scrim rather than a
        // stronger stop on the one below: darkening the whole top fifth to fix one
        // 24dp band would turn the banner into a tinted panel.
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.38f),
                        0.12f to Color.Transparent
                    )
                )
        )

        // Ends on `surface`, not on black: the hero has to hand over to the page
        // body without a visible seam, and the page's own container is `surface`.
        //
        // Weighted for artwork that is **sharp**. This scrim used to be written for
        // a blurred backdrop and was far too light for a sharp one: the top stop was
        // fully transparent, so the poster's own lettering and faces - the very
        // things the blur had been there to remove - sat directly under the title
        // lockup and fought every glyph in it. The blur is gone (see the KDoc on
        // this function) so the legibility work moves here, where it costs nothing
        // and can be read: top-weighted enough to sit under the artwork, strong at
        // the bottom where the lockup and its chips are drawn.
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.10f),
                        0.30f to Color.Black.copy(alpha = 0.22f),
                        0.58f to Color.Black.copy(alpha = 0.52f),
                        0.82f to Color.Black.copy(alpha = 0.74f),
                        // Opaque surface, always. The old hand-off tried to match
                        // the page backdrop's 0.30 wash, but the two draw the same
                        // banner at different scales - matching alpha cannot match
                        // the pixels, so the boundary was still a visible line. The
                        // first card below now owns that edge: the hero lands on
                        // the page's own surface and the card begins the UI.
                        1f to surface
                    )
                )
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                // In immersive mode the system reports no status inset. The
                // artwork stays edge-to-edge, while the action capsule gets a
                // cutout-safe breathing room of its own.
                .immersiveDisplayInsets(immersive)
                .padding(12.dp)
        ) {
            Surface(
                shape = ExpressiveShapes.pill,
                color = Color.Black.copy(alpha = 0.42f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                shadowElevation = 8.dp,
                modifier = Modifier.testTag("detail_hero_actions")
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Searching the open web, not just AniList: the question the
                    // hero answers is "what is this", and the answer can live in a
                    // wiki, a review or a news post. DuckDuckGo rather than Google
                    // because it needs no app account to be opened.
                    HeroIconButton(
                        icon = AppVectorIcons.Search,
                        label = "Search the web",
                        onClick = {
                            val kind = if (media.isManga) "manga" else "anime"
                            val query = media.title?.displayTitle.orEmpty().ifBlank {
                                media.id.toString()
                            }
                            openExternalUrlOrCopy(
                                context,
                                "https://duckduckgo.com/?q=" + Uri.encode("$query $kind")
                            )
                        }
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(Color.White.copy(alpha = 0.18f))
                    )
                    HeroIconButton(
                        icon = AppVectorIcons.OpenInBrowser,
                        label = "Open on AniList",
                        // Through the shared opener, not a bare `startActivity` in
                        // a `runCatching`: a device with no browser used to make
                        // this tap do nothing at all, silently.
                        onClick = {
                            openExternalUrlOrCopy(context, media.pageUrl)
                        }
                    )
                    if (onOpenAppearance != null) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(22.dp)
                                .background(Color.White.copy(alpha = 0.18f))
                        )
                        HeroIconButton(
                            icon = AppVectorIcons.SectionAppearance,
                            label = "Page appearance",
                            onClick = onOpenAppearance
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(Color.White.copy(alpha = 0.18f))
                    )
                    HeroIconButton(
                        icon = AppVectorIcons.Close,
                        label = "Close",
                        onClick = onClose
                    )
                }
            }
        }

        // The confirmation floats over the artwork instead of taking a row in the
        // lockup: a layout that moved when a copy landed would shift the chips
        // under the reader's thumb for the whole acknowledgement window.
        AnimatedVisibility(
            visible = titleCopied,
            enter = fadeIn(animationSpec = ExpressiveMotion.FastEffects) +
                slideInVertically(animationSpec = ExpressiveMotion.FastSpatialOffset) { -it / 2 },
            exit = fadeOut(animationSpec = ExpressiveMotion.FastEffects) +
                slideOutVertically(animationSpec = ExpressiveMotion.FastSpatialOffset) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopStart)
                .immersiveDisplayInsets(immersive)
                .padding(12.dp)
        ) {
            TitleCopiedPill()
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp)
                .sectionReveal(0, entranceKey = media.namespaceKey)
                .graphicsLayer {
                    val scroll = collapse()
                    // Up, while the backdrop goes down: the two halves of the hero
                    // moving opposite ways at different speeds is what makes it
                    // read as two depths rather than one flat picture sliding by.
                    translationY = -scroll * LOCKUP_LIFT.toPx()
                    // No-op until the docked bar is on its way in, then out over the
                    // next 60dp of scroll. Fading it from the first pixel instead
                    // would put the poster at half strength while it is still the
                    // only thing on screen. The window is shared with the bar's own
                    // threshold - see `InfoMotion.kt`.
                    val handoff = ((scroll - LOCKUP_FADE_FROM) / (LOCKUP_FADE_TO - LOCKUP_FADE_FROM))
                        .coerceIn(0f, 1f)
                    alpha = 1f - handoff
                },
            verticalAlignment = Alignment.Bottom
        ) {
            Box(
                modifier = Modifier
                    .width(116.dp)
                    .height(174.dp)
                    // The page's poster steps aside while the copy is in flight -
                    // the two are the same picture at the same rectangle, so the
                    // hand-off is a swap between identical pixels. Read in the draw
                    // phase so a flight does not recompose the hero.
                    .graphicsLayer { alpha = coverReveal() }
                    .shadow(
                        elevation = HERO_POSTER_ELEVATION,
                        shape = posterShape,
                        ambientColor = coverColor,
                        spotColor = Color.Black
                    )
                    .clip(posterShape)
                    .border(HERO_POSTER_BORDER_WIDTH, posterBorder, posterShape)
                    .background(coverColor)
                    // The rectangle the viewer expands out of. `boundsInWindow`
                    // rather than `boundsInRoot` because the Info page lives in
                    // the sheet's own window, and the viewer is a dialog in
                    // another one; window coordinates are the closest shared
                    // frame the two have.
                    .onGloballyPositioned {
                        val rect = it.boundsInWindow()
                        posterBounds = rect
                        // Where the copy lands. Plain fields in the holder, not
                        // state: this runs on every scroll frame.
                        coverTarget?.record(
                            rect,
                            posterShape,
                            coverColor,
                            HERO_POSTER_ELEVATION,
                            posterBorder,
                            HERO_POSTER_BORDER_WIDTH
                        )
                    }
                    .expressiveHoldGesture(onHold = openCover, onClick = openCover)
                    // The hold gesture is a raw `pointerInput`, which TalkBack
                    // cannot reach at all: the poster was the only way to open the
                    // full artwork and it was invisible to a screen reader. The
                    // button role and the click action give it the two things a
                    // pointer gives it - it is a control, and tapping it opens
                    // something.
                    .semantics {
                        role = Role.Button
                        contentDescription = media.displayName
                        onClick(label = "View full artwork") {
                            openCover()
                            true
                        }
                    }
                    .testTag("detail_hero_poster")
            ) {
                // The same first frame a card has: a cold open used to show the flat
                // cover colour here until the poster decoded, which read as a missing
                // picture rather than a loading one. Behind the artwork, so it is also
                // the answer when the request never resolves.
                PosterPlaceholder(
                    title = media.displayName,
                    tint = coverColor,
                    modifier = Modifier.matchParentSize()
                )
                AsyncImage(
                    // The Info page's poster is a card like any other: when the reader
                    // chose btttr's rendered art, the picture they tapped and the
                    // picture the grid draws are the same picture.
                    model = poster,
                    // The box above carries the title as its description; a
                    // description here too would announce the poster twice.
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .unseamedCover()
                )
                // Decorative. The poster (and the backdrop behind it) are the
                // clickable things and the poster carries the title as its
                // `contentDescription`, so this badge was a second
                // element for a reader using a screen reader to reach - announcing
                // "Hold to expand" for a control whose actual action is a tap, over
                // a poster that already said what it was.
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                ) {
                    Icon(
                        imageVector = AppVectorIcons.FullscreenExpand,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .padding(4.dp)
                            .size(14.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = media.displayName,
                    style = MaterialTheme.typography.headlineSmall.asHeroTitle(),
                    // The artwork behind is sharp now, so the title carries its own
                    // shadow rather than relying on the gradient alone. One shadow on
                    // one short block of text: it is what keeps a white
                    // `headlineSmall` legible over a pale poster *without*
                    // darkening the whole hero, which is what pushing the gradient
                    // harder would have done.
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .shadow(
                            elevation = 6.dp,
                            shape = RectangleShape,
                            ambientColor = Color.Black,
                            spotColor = Color.Black
                        )
                        // The hold gesture, not `combinedClickable`: the title is a
                        // line of text in a scrolling hero, and a tap ripple on it
                        // would promise an action a tap does not have. The hold
                        // plays the same haptic as every other hold in the app.
                        .expressiveHoldGesture(
                            onHold = {
                                copyTitle(context, currentTitle.value)
                                titleCopied = true
                            }
                        )
                        // The hold is a `pointerInput`, which TalkBack cannot
                        // perform; the long-click action is what gives a screen
                        // reader the same copy - the same pairing as the poster's
                        // semantics above.
                        .semantics {
                            onLongClick(label = "Copy title") {
                                copyTitle(context, media.displayName)
                                titleCopied = true
                                true
                            }
                        }
                        .testTag("detail_hero_title")
                )

                Spacer(modifier = Modifier.height(10.dp))

                HeroChips(
                    media = media,
                    relationLabel = relationLabel,
                    onOpenStudio = onOpenStudio
                )
            }
        }
    }
}

private val HERO_HEIGHT = 340.dp

/**
 * The lockup's fact chips.
 *
 * Extracted from [InfoHero] because these six conditionals are the bulk of its
 * branch count, and CodeFactor counts the hero's layout and scroll work already.
 * They are also the one part of the lockup that is pure "what does AniList know
 * about this title" - moving them keeps the hero about layout and this about the
 * facts.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroChips(
    media: MediaNode,
    relationLabel: String?,
    onOpenStudio: (Int, String?) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (relationLabel != null) {
            HeroChip(
                icon = AppVectorIcons.FranchiseBranch,
                label = relationLabel,
                accent = true
            )
        }
        // The medium, before the format. "TV" beside "AIRING" says how it is
        // packaged but not what it is, so a manga page and an anime page could
        // carry the same chips; this one names the catalogue half the title
        // belongs to, and uses the book glyph so the answer survives a glance.
        HeroChip(
            icon = if (media.isManga) AppVectorIcons.SourceBook else AppVectorIcons.Tv,
            label = if (media.isManga) "MANGA" else "ANIME"
        )
        // The main studio, when AniList flagged one. `studioCredits` sorts those
        // first and falls back to the flat list for the queries that carry no
        // edges - so this still headlines the animation studio on a node whose
        // studios arrived unordered.
        media.studioCredits.firstOrNull()?.let { studio ->
            HeroChip(
                icon = AppVectorIcons.Studio,
                label = studio.name,
                // Null id, null tap: a credit AniList gave no id for cannot be
                // opened, and a chip that looks tappable and is not is worse than
                // a plain one.
                onClick = studio.id?.let { id -> { onOpenStudio(id, studio.name) } }
            )
        }
        // The score is the number most people open a title to check. `averageScore`
        // is AniList's 0-100 mean, already a percentage, so it is not rescaled.
        //
        // `takeIf { it > 0 }` because AniList reports an unrated title as 0, and a
        // "0%" chip with a star beside it reads as a community verdict of zero on a
        // show nobody has scored - an announced title's most likely case. The
        // details grid and the Nova strip already suppress the zero; this was the
        // one surface on the page that did not.
        //
        // The number counts in rather than appearing at full value: see
        // [rememberCountingUp]. This is the one place on the page whose motion has to
        // recompose something - text cannot be transformed into a different text in
        // the draw phase - so it is a leaf chip and nothing around it reads the
        // counter.
        media.averageScore?.takeIf { it > 0 }?.let { score ->
            val counted = rememberCountingUp(score, entranceKey = media.namespaceKey)
            HeroChip(icon = AppVectorIcons.Star, label = "${counted.value}%")
        }
        // Gated on a real status. `statusLabel` answers "Unknown" for a null,
        // which is honest on the Details grid but reads as a fact in a chip:
        // "UNKNOWN" beside the score says the app looked and found nothing, when
        // the truth is that AniList did not send it.
        if (media.status != null) {
            HeroChip(
                icon = AppVectorIcons.Info,
                label = media.statusLabel.uppercase(java.util.Locale.ROOT)
            )
        }
        // A manga's format is usually the word MANGA, which the medium chip above
        // already says; a Novel or a One Shot still gets its own chip because
        // those add something.
        val mediumLabel = if (media.isManga) "MANGA" else "ANIME"
        // A null type is unresolved, not anime: `formatLabel` falls back to "TV"
        // and the medium label to "ANIME", so a manga summary with no type yet
        // drew a TV chip that changed to MANGA one response later.
        if (media.type != null &&
            (media.formatLabel.uppercase(java.util.Locale.ROOT) != mediumLabel || !media.isManga)
        ) {
            HeroChip(
                icon = when {
                    media.isManga -> AppVectorIcons.SourceBook
                    // Read off the raw field, not `formatLabel`: that is spelled
                    // for a reader ("TV Short"), so comparing it to "MOVIE" would
                    // silently never match and every movie would draw the TV icon.
                    media.format.equals("MOVIE", ignoreCase = true) -> AppVectorIcons.Movie
                    else -> AppVectorIcons.Tv
                },
                // Small caps, the way the other hero chips are set; `formatLabel`
                // spells the enum instead of printing `TV_SHORT`.
                label = media.formatLabel.uppercase(java.util.Locale.ROOT)
            )
        }
    }
}

/**
 * How far the hero's placeholder sits toward the show's colour.
 *
 * It governs the frames before the artwork decodes, the region under the banner
 * strip, and the wash the collapsing backdrop fades into. A full-strength
 * accent is a light panel in a dark sheet; none of it is the flat grey the hero
 * used to be, which is the one thing the cover colour was extracted to avoid.
 */
private const val BACKDROP_TINT = 0.45f

/** How far the lockup lifts *against* the page, on top of scrolling with it. */
private val LOCKUP_LIFT = 26.dp
