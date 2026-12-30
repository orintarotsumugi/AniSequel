package com.anisequel.ui.poster.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.anisequel.domain.poster.PosterBackgroundMode
import com.anisequel.domain.poster.PosterTheme

/** The shortest artwork band STACK will draw before the words keep the room. */
private const val MIN_ART_BAND = 96f

/**
 * STACK: the poster as one column.
 *
 * Artwork at the top in the frame's own ratio, headline under it, then the row of
 * numbers, the story and the small print. It is the composition a phone reader gets,
 * so it is the one that has to survive the narrowest frame: every block below the
 * headline is placed only if its measured height still fits above the footline.
 *
 * Nothing here draws. The y cursor only advances by heights that were computed
 * before the block was placed, so "does this fit" is a question about numbers.
 */
internal fun stack(scene: PosterScene, planner: PosterPlanner) {
    val kit = PosterLayoutKit(scene, planner)
    scene.paper()

    val bottom = scene.height - scene.margin
    val top = scene.margin
    val titleSize = scene.width * 0.098f
    val scoreSize = scene.width * 0.064f
    val storySize = scene.width * 0.027f

    // The headline is measured before the picture is sized, and the picture takes
    // what the measured copy leaves - never the other way round. Sizing the band
    // from the page first (the old order) is what put the score label past the
    // trim on a short page: the copy had no say in how much room it needed.
    // The tail under the story and two held-back story lines are reserved first,
    // so the headline is fitted to the room that is actually its.
    val tail = kit.trailingHeight(scene.columnLeft, scene.columnWidth, bottom, top)
    val storyReserve = kit.storyReserve(storySize)
    val headlineRoom = (bottom - top - tail - storyReserve - 16f).coerceAtLeast(0f)
    // Mirrors the placement below gap for gap: 4 after the title, then each
    // block's before-gap, its height and its after-gap. A measured height that
    // drifts from the placed one is the old probe bug in arithmetic form.
    fun headlineHeight(lines: Int): Float =
        kit.headlineHeight(scene.columnWidth, lines, titleSize, scoreSize, scoreGapBefore = 18f, scoreGapAfter = 34f)
    var titleLines = 3
    while (titleLines > 1 && headlineHeight(titleLines) > headlineRoom) titleLines--
    val headline = headlineHeight(titleLines)

    // The band: the smaller of its preferred height and the room the measured
    // headline does not need. On a page too short for both, the picture shrinks
    // (and, at the limit, vanishes) before a word is cut.
    val preferred = preferredBandHeight(scene)
    val artRoom = (headlineRoom - headline - scene.margin * 0.55f).coerceAtLeast(0f)
    // Below a readable band height there is no picture worth having: a 30-unit
    // sliver of placeholder with a bracket drawn through it was worse than no
    // band at all, and the words - the poster's actual content - keep the room.
    val artHeight = minOf(preferred, artRoom).takeIf { it >= MIN_ART_BAND } ?: 0f
    val placedArt = placeStackArtBand(scene, kit, artHeight)
    var y = if (placedArt) artHeight + scene.margin * 0.55f else top

    y += kit.title(scene.columnLeft, y, scene.columnWidth, size = titleSize, maxLines = titleLines) + 4f
    val subtitleHeight = kit.subtitle(scene.columnLeft, y + 2f, scene.columnWidth)
    if (subtitleHeight > 0f) y += subtitleHeight + 8f
    val metaHeight = kit.meta(scene.columnLeft, y + 6f, scene.columnWidth)
    if (metaHeight > 0f) y += metaHeight + 16f
    val scoreHeight = kit.scoreRow(scene.columnLeft, y + 18f, scene.columnWidth, size = scoreSize)
    if (scoreHeight > 0f) y += scoreHeight + 34f

    // The story takes what is left after the blocks under it, not the room it asked
    // for: the reserve is the blocks' own measured heights (see trailingHeight),
    // so a long genre list shortens the story instead of sitting on top of it.
    y += kit.synopsis(
        scene.columnLeft, y, scene.columnWidth, bottom - tail - 16f,
        maxLines = 9, size = storySize
    ) + 16f
    y += kit.trailing(scene.columnLeft, y, scene.columnWidth, bottom)

    scene.frame()
}

/**
 * The parts every one-column layout shares.
 *
 * Kept as an extension rather than a base class so a layout can still read top to
 * bottom and deviate where it is asked to.
 */
/**
 * The blocks under a story, measured before the story is placed.
 *
 * They used to be reserved by a nominal estimate - "about two chips and a crew
 * line" - and a long genre list, a third credit or two reader lines then ran under
 * the page edge, because the story had been planned against the estimate. Measuring
 * them in the same pass as the story costs nothing and makes the reserve true.
 */
internal fun PosterLayoutKit.trailingHeight(left: Float, width: Float, bottom: Float, top: Float): Float {
    // Exactly what `trailing` will place, in the same order and with the same
    // gaps - including the gap before the genres and the trailing gap after the
    // last credit. The previous reserve missed both, and measured the reader's
    // notes against a top the story had not been placed at yet, so the reserve
    // was short by the story gap and the tail ran under the trim on a square
    // page: the story was shortened for a reserve that then overflowed anyway.
    var total = 0f
    content.customTexts.forEach { custom ->
        total += PosterText.layout(custom.text, planner.body(23f), width - 14f, 3).height + 11f
    }
    if (content.genres.isNotEmpty()) {
        total += 12f + chipRowsHeight(width, content.genres) + 12f
    }
    if (content.credits.isNotEmpty()) {
        val credit = planner.label(15f).lineHeight + 2f + planner.body(22f).lineHeight + 10f
        total += content.credits.size * credit
    }
    return total
}

/** What [trailing] will occupy, without placing any of it. */
internal fun PosterLayoutKit.chipRowsHeight(width: Float, labels: List<String>): Float =
    chipRowsHeightFor(width, labels, 21f)

/** The blocks under a story, placed. */
internal fun PosterLayoutKit.trailing(left: Float, top: Float, width: Float, bottom: Float): Float {
    var cursor = top
    cursor += customTexts(left, cursor, width, bottom)
    if (cursor < bottom) {
        val genresHeight = genres(left, cursor + 12f, width, bottom = bottom)
        if (genresHeight > 0f) cursor += 12f + genresHeight + 12f
    }
    if (cursor < bottom) cursor += credits(left, cursor, width, bottom)
    return cursor - top
}

/** The page itself: a poster is printed on paper, not composited over the app. */
internal fun PosterScene.paper() {
    val page = Rect(0f, 0f, width, height)
    val strength = planner.design.backgroundStrength.coerceIn(0f, 1f)
    when (planner.design.backgroundMode) {
        PosterBackgroundMode.SOLID -> add(PosterRect(page, palette.paper))
        PosterBackgroundMode.GRADIENT -> add(
            PosterGradient(
                rect = page,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        posterBackgroundGradientStop(palette.paper, palette.ink, strength),
                        palette.paper
                    ),
                    startY = 0f,
                    endY = height
                )
            )
        )
        PosterBackgroundMode.VIGNETTE -> add(
            PosterGradient(
                rect = page,
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.paper,
                        posterBackgroundVignetteEdge(palette.paper, palette.ink, strength)
                    ),
                    center = Offset(width / 2f, height / 2f),
                    radius = maxOf(width, height).coerceAtLeast(1f) * 0.72f
                )
            )
        )
    }
}

/**
 * The theme's frame, drawn over the composition.
 *
 * Each theme's ornament is here because it belongs to the page rather than to a
 * composition: a magazine prints its rules whatever the layout, and a zine is
 * framed whatever the layout.
 */
internal fun PosterScene.frame() {
    val band = width * 0.012f
    when (theme.id) {
        PosterTheme.CINEMATIC -> {
            add(PosterRect(Rect(0f, 0f, width, band * 1.5f), Color.Black))
            add(PosterRect(Rect(0f, height - band * 1.5f, width, height), Color.Black))
            add(
                PosterOutline(
                    rect = Rect(band * 2f, band * 2f, width - band * 2f, height - band * 2f),
                    color = palette.accent.copy(alpha = 0.55f),
                    thickness = 1.2f
                )
            )
        }
        PosterTheme.MAGAZINE -> add(PosterRect(Rect(0f, height - band * 0.42f, width, height), palette.accent))
        PosterTheme.MINIMAL -> {
            add(PosterRect(Rect(margin * 0.45f, margin * 0.7f, width - margin * 0.45f, margin * 0.7f + 1f), palette.hairline))
            add(PosterRect(Rect(margin * 0.45f, height - margin * 0.7f, width - margin * 0.45f, height - margin * 0.7f + 1f), palette.hairline))
        }
        PosterTheme.ZINE -> add(PosterOutline(Rect(0f, 0f, width, height), palette.ink, thickness = 4f))
        PosterTheme.NOIR, PosterTheme.COLORFUL -> Unit
    }
}

/** Noir's brackets around the artwork, where the layout has one to bracket. */
internal fun PosterScene.noirBrackets(artRect: Rect, thickness: Float = 3f) {
    if (theme.id != PosterTheme.NOIR) return
    val arm = width * 0.05f
    // Inset from the slot's corners, as the original brackets were: a corner
    // exactly on a full-bleed slot's edge put the stroke's outer half outside
    // the page (a line's bounds include its thickness), off the poster.
    val inset = 14f
    val left = artRect.left + inset
    val top = artRect.top + inset
    val right = artRect.right - inset
    val bottom = artRect.bottom - inset
    if (right <= left || bottom <= top) return
    // Arms clamped to the slot they frame: on a short band the full 54-unit arm
    // ran straight through the opposite edge and off the poster.
    val armX = minOf(arm, (right - left) / 2f)
    val armY = minOf(arm, (bottom - top) / 2f)
    listOf(
        Offset(left, top),
        Offset(right, top),
        Offset(left, bottom),
        Offset(right, bottom)
    ).forEachIndexed { index, corner ->
        val horizontal = if (index % 2 == 0) 1f else -1f
        val vertical = if (index < 2) 1f else -1f
        add(PosterLine(corner, Offset(corner.x + armX * horizontal, corner.y), palette.accent, thickness))
        add(PosterLine(corner, Offset(corner.x, corner.y + armY * vertical), palette.accent, thickness))
    }
}

/** The theme's own treatment of an art slot: a print inset, a graded film still. */
internal fun PosterScene.artFrame(artRect: Rect) {
    when (theme.id) {
        PosterTheme.CINEMATIC -> {
            add(
                PosterGradient(
                    rect = artRect,
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.55f to Color.Transparent,
                        1f to palette.paper.copy(alpha = 0.92f)
                    )
                )
            )
        }
        PosterTheme.NOIR -> {
            add(PosterRect(artRect, palette.accent.copy(alpha = 0.10f)))
            noirBrackets(artRect)
        }
        PosterTheme.MAGAZINE -> {
            // Inside the slot: the inflated keyline this replaced ran off every
            // edge a full-bleed band touches, which is to say off the poster.
            add(
                PosterOutline(
                    rect = artRect.insetBy(6f),
                    color = palette.ink.copy(alpha = 0.85f),
                    thickness = 1.6f
                )
            )
        }
        else -> Unit
    }
}

/**
 * Colourful's accent field behind the picture, shifted so the picture sits on it.
 *
 * Added *before* the art shape, because the renderer paints shapes in plan order
 * and a block added after the picture would cover it - which is what putting this
 * in [artFrame] did when it was tried there. Clipped to the trim: a full-bleed
 * band's shifted field runs past the right and bottom edges by construction.
 */
internal fun PosterScene.artOffsetBlock(artRect: Rect) {
    if (theme.id != PosterTheme.COLORFUL) return
    val block = Rect(
        artRect.left + 18f,
        artRect.top + 18f,
        artRect.right + 18f,
        artRect.bottom + 18f
    )
    add(PosterRect(block.clipTo(PosterSize(width, height)), palette.accent))
}

/** The band STACK prefers before the measured headline takes its room. */
private fun preferredBandHeight(scene: PosterScene): Float =
    if (scene.theme.id == PosterTheme.CINEMATIC || scene.theme.id == PosterTheme.NOIR) {
        scene.height * 0.46f
    } else {
        minOf(scene.height * 0.44f, scene.width * 0.58f)
    }

/** STACK's picture band, when the words leave it a readable height. True if placed. */
private fun placeStackArtBand(scene: PosterScene, kit: PosterLayoutKit, artHeight: Float): Boolean {
    if (!kit.showsArt || artHeight <= 0f) return false
    val artRect = Rect(0f, 0f, scene.width, artHeight)
    scene.claim(PosterRegion.ART_BAND, artRect)
    scene.artOffsetBlock(artRect)
    scene.art(artRect, corner = 0f, focusY = 0.35f)
    scene.artFrame(artRect)
    return true
}
