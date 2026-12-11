package com.anisequel.ui.poster.render

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.anisequel.domain.poster.PosterTheme

/** How tall the rail under the band is, in design units. */
internal const val BANNER_RAIL_HEIGHT = 78f

/**
 * BANNER: the wide frame, for a header or a share card.
 *
 * The band at the top is the picture, the headline is set inside it over a scrim,
 * and the rail under it is the facts a reader needs in one glance. It is the
 * composition that makes a title recognisable at the width of a phone screen held
 * sideways - so it is planned to be legible when it is 400 pixels tall, not 1350.
 *
 * A 9:16 frame still gets this layout if the reader asks for it: the band keeps its
 * ratio and the rail becomes a column, because a two-line rail in a tall frame is a
 * header with two thirds of a page empty under it.
 */
internal fun banner(scene: PosterScene, planner: PosterPlanner) {
    val kit = PosterLayoutKit(scene, planner)
    val palette = scene.palette
    scene.paper()

    val tall = !scene.wide
    // The band is capped by the page height as well: at a 16:9 frame the
    // width-based band is taller than the page, the rail under it had no room,
    // and the headline was set inside a band that ran past the trim.
    val bandHeight = if (tall) {
        minOf(scene.width * 0.62f, scene.height * 0.58f)
    } else {
        minOf(scene.width * 0.56f, scene.height * 0.66f)
    }
    val band = Rect(0f, 0f, scene.width, bandHeight)
    if (kit.showsArt) {
        scene.claim(PosterRegion.ART_BAND, band)
        scene.artOffsetBlock(band)
        scene.art(band, focusY = 0.3f, banner = true)
        // The scrim only belongs over a real picture. Over the placeholder tile
        // it darkened the paper to near-black at the band's foot - exactly where
        // the (dark, palette-ink) headline sits on a tile with no picture.
        if (kit.hasArt(banner = true)) {
            scene.shade(
                band,
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.12f),
                    0.55f to Color.Black.copy(alpha = 0.16f),
                    1f to Color.Black.copy(alpha = 0.78f)
                )
            )
        }
        if (scene.theme.id == PosterTheme.NOIR) scene.noirBrackets(band)
    }

    // The headline is set inside the band, on the scrim, so it is white on a picture
    // and the theme's ink on an invented tile.
    val hasPicture = kit.hasArt(banner = true)
    val ink = if (hasPicture) Color.White else palette.ink
    val mutedInk = if (hasPicture) Color.White.copy(alpha = 0.8f) else palette.inkMuted
    val pad = scene.margin * 0.85f
    val textWidth = scene.width - pad * 2f

    var y = band.bottom - pad
    var headlineLines = if (tall) 3 else 2
    val headlineSize = if (tall) scene.width * 0.088f else scene.width * 0.072f
    // The headline grows upward from the band's foot, so its line count is
    // fitted to the band it has to live in: a three-line title on a short band
    // was drawn above the top of the poster, clipped by the bitmap edge.
    val metaHeight = kit.metaHeight(textWidth, scene.width * 0.021f)
    while (headlineLines > 1 &&
        kit.titleHeight(textWidth, headlineLines, headlineSize) + metaHeight + pad > bandHeight - pad * 0.6f
    ) {
        headlineLines--
    }
    val headlineHeight = kit.titleHeight(textWidth, headlineLines, headlineSize)
    y -= headlineHeight
    val titleTop = y
    y -= metaHeight + 1f
    if (metaHeight > 0f) {
        kit.meta(pad, y, textWidth, size = scene.width * 0.021f, color = mutedInk)
    }
    kit.title(pad, titleTop, textWidth, size = headlineSize, maxLines = headlineLines, color = ink)
    scene.claim(PosterRegion.HEADER, Rect(pad, titleTop, pad + textWidth, band.bottom - pad))

    // The rail: score, count, genres and crew on one wide line, or in a column when
    // the frame is tall.
    //
    // In a tall frame the rail's panel is only as tall as its content. A panel
    // to the bottom of the page left the poster's lower third an empty field
    // under the facts - the story, when the title has one, belongs under the
    // rail on the paper, and the rail measuring its own content first is what
    // lets both be true. The estimate mirrors the placement below gap for gap
    // (scoreRowHeight/credits/custom heights are the same measurements).
    val railTopY = band.bottom
    var railBottom = scene.height
    if (tall) {
        val start = railTopY + pad * 0.8f
        var end = start
        end += kit.scoreRowHeight(textWidth, scene.width * 0.07f) + 16f
        end += kit.content.genres.let { genres ->
            if (genres.isEmpty()) 0f else kit.chipRowsHeightFor(textWidth, genres, 21f)
        } + 12f
        end += kit.content.credits.size *
            (planner.label(15f).lineHeight + 2f + planner.body(22f).lineHeight + 10f) + 8f
        kit.content.customTexts.forEach { custom ->
            end += PosterText.layout(custom.text, planner.body(23f), textWidth - 14f, 3).height + 11f
        }
        kit.content.synopsis?.let { synopsis ->
            end += 10f + PosterText.layout(
                synopsis, planner.body(scene.width * 0.025f), textWidth, 10
            ).height
        }
        railBottom = minOf(scene.height, end + pad * 0.8f)
    }
    val rail = Rect(0f, railTopY, scene.width, railBottom)
    scene.add(PosterRect(rail, palette.panel))
    scene.add(PosterRect(Rect(rail.left, rail.top, rail.right, rail.top + 2f * (scene.width / 1080f)), palette.accent))
    scene.claim(PosterRegion.RAIL, rail)

    if (tall) {
        var cursor = rail.top + pad * 0.8f
        cursor += kit.scoreRow(pad, cursor, textWidth, size = scene.width * 0.07f, withEpisodes = true) + 16f
        // Genres, crew and the reader's lines under the numbers: in a tall frame
        // the rail is a column, and a column that omitted the genres dropped a
        // whole element the other four layouts all print.
        cursor += kit.genres(pad, cursor, textWidth, bottom = railBottom - pad * 0.5f) + 12f
        cursor += kit.credits(pad, cursor, textWidth, railBottom - pad * 0.5f) + 8f
        cursor += kit.customTexts(pad, cursor, textWidth, railBottom - pad * 0.5f)
        // The story closes the rail, inside its panel.
        if (cursor < railBottom - pad * 0.6f) {
            kit.synopsis(pad, cursor + 10f, textWidth, railBottom - pad * 0.5f, maxLines = 10, size = scene.width * 0.025f)
        }
    } else {
        val railMargin = scene.margin * 0.8f
        val available = scene.width - railMargin * 2f
        val scoreWidth = available * 0.34f
        val crewWidth = available - scoreWidth - scene.gutter
        val railTop = rail.top + (BANNER_RAIL_HEIGHT * scene.width / 1080f - 80f) * 0.5f
        kit.scoreRow(railMargin, railTop, scoreWidth, size = scene.width * 0.058f, withEpisodes = true)
        // No second metadata line here: the band already printed it above the
        // headline, and a rail copy of the same facts was the one element this
        // layout drew twice - same words, two places, on every landscape frame.
        // The rail's second column is the genres instead.
        val genresHeight = kit.genres(
            railMargin + scoreWidth + scene.gutter, railTop, crewWidth,
            size = scene.width * 0.018f, bottom = scene.height - scene.margin * 0.5f
        )
        kit.credits(
            railMargin + scoreWidth + scene.gutter,
            railTop + if (genresHeight > 0f) genresHeight + 10f else 0f,
            crewWidth,
            scene.height - scene.margin * 0.5f
        )
    }
    scene.frame()
}
