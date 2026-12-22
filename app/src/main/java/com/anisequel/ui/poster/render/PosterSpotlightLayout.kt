package com.anisequel.ui.poster.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.anisequel.domain.poster.PosterTheme

/**
 * SPOTLIGHT: the headline set over the picture.
 *
 * The one composition where the artwork is not a slot but the page. A scrim is what
 * makes it legible rather than the theme's palette: the type is white on a darkened
 * still regardless of the theme behind it, and the theme supplies the frame, the
 * rule and the accent the numbers are set in.
 *
 * The scrim's opacity is read from the *design* (the theme behind the spotlight), so
 * a Cinematic spotlight is a touch lighter than a Minimal one, but both are dark
 * enough for the headline.
 */
internal fun spotlight(scene: PosterScene, planner: PosterPlanner) {
    val kit = PosterLayoutKit(scene, planner)
    val palette = scene.palette
    scene.paper()

    val artRect = Rect(0f, 0f, scene.width, scene.height)
    val art = kit.showsArt
    if (art) spotlightArtwork(scene, kit, artRect)

    // White only over a real picture (and its scrim): over the placeholder tile
    // the paper is the theme's, and white type on it was invisible.
    val hasPicture = kit.hasArt(banner = true)
    val ink = if (hasPicture) Color.White else palette.ink
    val mutedInk = if (hasPicture) Color.White.copy(alpha = 0.78f) else palette.inkMuted
    val accent = palette.accent
    val left = scene.columnLeft
    val width = scene.columnWidth
    val bottom = scene.height - scene.margin

    if (kit.showsTitle) {
        // The kicker sits at the top of the frame, away from the headline it introduces.
        kit.kicker(left, scene.margin, width, text = scene.kickerText(), color = accent)
    }

    // The headline and its numbers are anchored to the foot of the frame, which is
    // where a spotlight poster puts the thing the reader came for - and where it has
    // already been measured, so the story above it knows its floor.
    val titleSize = scene.width * 0.108f
    val (titleLines, anchored) = spotlightAnchor(scene, kit, width, titleSize)
    val y = (bottom - anchored).coerceAtLeast(scene.height * 0.34f)
        .coerceAtMost(bottom)

    // The genres, crew and reader lines sit above the anchored headline. The
    // old call passed `y + anchored` - normally the bottom of the anchored
    // block and the page floor - so trailing() always saw an empty range and
    // silently omitted every one of those elements in Spotlight.
    val trailing = spotlightTrailing(kit, scene, left, width, y)
    kit.synopsis(
        left = left,
        top = scene.margin + 96f,
        width = width * 0.74f,
        bottom = if (trailing != null) trailing.top - 16f else y - 34f,
        maxLines = 7,
        size = scene.width * 0.024f,
        color = mutedInk
    )
    kit.bottomBlock(left, y, width, titleSize, titleLines, ink, mutedInk, accent, scoreSize = scene.width * 0.058f, metaSize = 22f)
    if (trailing != null) {
        kit.trailing(left, trailing.top, width, trailing.bottom)
    }

    if (art) spotlightFrame(scene, palette)
    scene.frame()
}

private fun spotlightArtwork(
    scene: PosterScene,
    kit: PosterLayoutKit,
    artRect: Rect
) {
    scene.claim(PosterRegion.ART_BAND, artRect)
    scene.art(artRect, focusY = 0.32f, banner = true)
    // Two scrims over a real picture: one keeps the top legible over a bright
    // sky, the other anchors the type at the bottom of the frame. Over the
    // placeholder tile there is nothing to scrim - it is already paper.
    if (kit.hasArt(banner = true)) scene.shade(
        artRect,
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.30f),
            0.42f to Color.Black.copy(alpha = 0.08f),
            0.62f to Color.Black.copy(alpha = 0.55f),
            1f to Color.Black.copy(alpha = 0.90f)
        )
    )
}

private fun spotlightAnchor(
    scene: PosterScene,
    kit: PosterLayoutKit,
    width: Float,
    titleSize: Float
): Pair<Int, Float> {
    var titleLines = if (scene.ratio > 1.3f) 2 else 3
    // The anchored block gives up title lines before it is allowed to cross
    // either bound: the kicker's floor below, the trim at the bottom.
    var anchored = spotlightAnchoredHeight(scene, kit, width, titleSize, titleLines)
    while (titleLines > 1 && anchored > spotlightAnchoredCeiling(scene)) {
        titleLines--
        anchored = spotlightAnchoredHeight(scene, kit, width, titleSize, titleLines)
    }
    return titleLines to anchored
}

private fun spotlightAnchoredCeiling(scene: PosterScene): Float =
    scene.height - scene.margin - scene.height * 0.30f

private fun spotlightAnchoredHeight(
    scene: PosterScene,
    kit: PosterLayoutKit,
    width: Float,
    titleSize: Float,
    titleLines: Int
): Float = kit.bottomBlockHeight(
    width = width,
    titleSize = titleSize,
    titleLines = titleLines,
    metaSize = 22f,
    scoreSize = scene.width * 0.058f,
    storySize = scene.width * 0.024f
)

private data class SpotlightTrailing(val top: Float, val bottom: Float)

private fun spotlightTrailing(
    kit: PosterLayoutKit,
    scene: PosterScene,
    left: Float,
    width: Float,
    y: Float
): SpotlightTrailing? {
    val bottom = y - 16f
    val floor = scene.margin + 96f
    val height = kit.trailingHeight(left, width, bottom, floor)
    val top = bottom - height
    return if (height > 0f && top >= floor) SpotlightTrailing(top, bottom) else null
}

private fun spotlightFrame(scene: PosterScene, palette: PosterPaletteSpec) {
    // The frame the picture is printed inside, over the scrim.
    scene.add(
        PosterOutline(
            rect = Rect(scene.margin * 0.55f, scene.margin * 0.55f, scene.width - scene.margin * 0.55f, scene.height - scene.margin * 0.55f),
            color = palette.accent.copy(alpha = 0.55f),
            thickness = 1.2f
        )
    )
    if (scene.theme.id == PosterTheme.NOIR) {
        // A spot light is still a projection: a hot rule under the frame.
        scene.add(PosterRect(Rect(0f, scene.height - 6f, scene.width, scene.height), palette.accent))
    }
}
