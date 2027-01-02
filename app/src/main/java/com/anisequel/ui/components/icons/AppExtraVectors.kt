package com.anisequel.ui.components.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Additional specialized SVG vector graphics for AniSequel.
 * Provides custom vector assets without external image files or emoji dependencies.
 */
object AppExtraVectors {


    /**
     * The GitHub mark, for the link to this app's own source.
     *
     * The one glyph in this file that is not drawn for AniSequel: the Octocat is
     * GitHub's own mark, and a link to GitHub that is not the Octocat is a link
     * nobody recognises. Drawn as an `ImageVector` like everything else - the
     * alternative was a PNG, which is the one thing the app does not ship for UI.
     *
     * The path is the published 24x24 mark, converted from its SVG path data to
     * the `PathBuilder` DSL by expanding the implicit coordinate repeats. It is
     * filled as one shape with `NonZero`, which is what makes the body solid and
     * the arms and tail read as silhouette rather than as a dozen separate blobs.
     */
    val GitHub: ImageVector by lazy {
        ImageVector.Builder(
            name = "GitHub",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(12f, 0.297f)
                curveToRelative(-6.63f, 0f, -12f, 5.373f, -12f, 12f)
                curveToRelative(0f, 5.303f, 3.438f, 9.8f, 8.205f, 11.385f)
                curveToRelative(0.6f, 0.113f, 0.82f, -0.258f, 0.82f, -0.577f)
                curveToRelative(0f, -0.285f, -0.01f, -1.04f, -0.015f, -2.04f)
                curveToRelative(-3.338f, 0.724f, -4.042f, -1.61f, -4.042f, -1.61f)
                curveTo(4.422f, 18.07f, 3.633f, 17.7f, 3.633f, 17.7f)
                curveToRelative(-1.087f, -0.744f, 0.084f, -0.729f, 0.084f, -0.729f)
                curveToRelative(1.205f, 0.084f, 1.838f, 1.236f, 1.838f, 1.236f)
                curveToRelative(1.07f, 1.835f, 2.809f, 1.305f, 3.495f, 0.998f)
                curveToRelative(0.108f, -0.776f, 0.417f, -1.305f, 0.76f, -1.605f)
                curveToRelative(-2.665f, -0.3f, -5.466f, -1.332f, -5.466f, -5.93f)
                curveToRelative(0f, -1.31f, 0.465f, -2.38f, 1.235f, -3.22f)
                curveToRelative(-0.135f, -0.303f, -0.54f, -1.523f, 0.105f, -3.176f)
                curveToRelative(0f, 0f, 1.005f, -0.322f, 3.3f, 1.23f)
                curveToRelative(0.96f, -0.267f, 1.98f, -0.399f, 3f, -0.405f)
                curveToRelative(1.02f, 0.006f, 2.04f, 0.138f, 3f, 0.405f)
                curveToRelative(2.28f, -1.552f, 3.285f, -1.23f, 3.285f, -1.23f)
                curveToRelative(0.645f, 1.653f, 0.24f, 2.873f, 0.12f, 3.176f)
                curveToRelative(0.765f, 0.84f, 1.23f, 1.91f, 1.23f, 3.22f)
                curveToRelative(0f, 4.61f, -2.805f, 5.625f, -5.475f, 5.92f)
                curveToRelative(0.42f, 0.36f, 0.81f, 1.096f, 0.81f, 2.22f)
                curveToRelative(0f, 1.606f, -0.015f, 2.896f, -0.015f, 3.286f)
                curveToRelative(0f, 0.315f, 0.21f, 0.69f, 0.825f, 0.57f)
                curveTo(20.565f, 22.092f, 24f, 17.592f, 24f, 12.297f)
                curveToRelative(0f, -6.627f, -5.373f, -12f, -12f, -12f)
            }
        }.build()
    }

    /**
     * Franchise relationship branch graph: one parent anime splitting into two
     * sequel/prequel nodes.
     *
     * The old glyph was a bare trunk with a single stub curve and two dots, which
     * read as a squiggle rather than a graph. This draws the relationship the
     * detail screen actually shows - a parent node entering a horizontal bus that
     * fans out to two children - so "watched -> has a sequel" is legible at a
     * glance. The connector is stroked while the nodes are filled, because the
     * round node markers must stay solid dots and cannot be faked with a line.
     */
    val FranchiseBranch: ImageVector by lazy {
        ImageVector.Builder(
            name = "FranchiseBranch",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            // Connector: parent down to a bus, then out and down to both children.
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 5.8f)
                verticalLineTo(11f)
                moveTo(5f, 11f)
                horizontalLineTo(19f)
                moveTo(5f, 11f)
                verticalLineTo(16.7f)
                moveTo(19f, 11f)
                verticalLineTo(16.7f)
            }
            // Nodes: one parent over two children. Each is two half-arcs so the
            // dots are true circles rather than the superellipses the old quadTo
            // approximation produced.
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                // Parent node.
                moveTo(10.2f, 4f)
                arcTo(1.8f, 1.8f, 0f, false, true, 13.8f, 4f)
                arcTo(1.8f, 1.8f, 0f, false, true, 10.2f, 4f)
                close()

                // Left child node.
                moveTo(3.2f, 18.5f)
                arcTo(1.8f, 1.8f, 0f, false, true, 6.8f, 18.5f)
                arcTo(1.8f, 1.8f, 0f, false, true, 3.2f, 18.5f)
                close()

                // Right child node.
                moveTo(17.2f, 18.5f)
                arcTo(1.8f, 1.8f, 0f, false, true, 20.8f, 18.5f)
                arcTo(1.8f, 1.8f, 0f, false, true, 17.2f, 18.5f)
                close()
            }
        }.build()
    }

    /**
     * Double checkmark badge for completed series & synced status.
     *
     * Two separate ticks, the second shifted right so it overlaps the tail of the
     * first - the "both stages done" reading. The old glyph was one wide tick with
     * a second stroke buried inside it, which merged into a single blob at the
     * 16-20dp the badges render at. Keeping the ticks parallel and offset leaves a
     * visible notch between them at any size.
     *
     * Both ticks moved right 1 unit and up 1.5. The pair had been drawn around
     * x = 1.5..20.5, y = 9.5..17, which put the ink's centre of mass at
     * (11.1, 13.7) - the badge hung low and left in its 24-unit frame, and its
     * round caps came within 0.6 units of the left edge while 2.4 sat empty on
     * the right. It now sits at (12.1, 12.2), with an even 1.5 either side.
     */
    val CheckDouble: ImageVector by lazy {
        ImageVector.Builder(
            name = "CheckDouble",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Leading tick.
                moveTo(2.5f, 11f)
                lineTo(7f, 15.5f)
                lineTo(14.5f, 8f)

                // Trailing tick, offset right so the two read as a pair.
                moveTo(9.5f, 11f)
                lineTo(14f, 15.5f)
                lineTo(21.5f, 8f)
            }
        }.build()
    }

    /**
     * Calendar clock for next airing episode countdown.
     *
     * Calendar body with two binding rings and a clock face set into it. The
     * face and both hands are what make it a countdown rather than a shape.
     *
     * There is deliberately no header rule. The old glyph drew one *and* a
     * clock below it, and the two could not both fit inside a 24-unit frame:
     * the ring's stroke overlapped the rule by 0.1 units and the frame's bottom
     * edge by 0.5, and the hands were 3.4 and 3.3 units long inside a 3.6-unit
     * bore. At the 13dp this icon renders at, the lower half was three touching
     * strokes and one blob. Dropping the rule leaves the interior to the clock
     * alone: the face is now 11.4 units across with 1.4 units of clear air above
     * and below it, and the hands stop half a unit short of the ring instead of
     * merging into it. The two binding rings still carry the calendar.
     */
    val CalendarClock: ImageVector by lazy {
        ImageVector.Builder(
            name = "CalendarClock",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Calendar body with rounded corners.
                moveTo(5f, 4f)
                horizontalLineTo(19f)
                curveTo(20.1f, 4f, 21f, 4.9f, 21f, 6f)
                verticalLineTo(18f)
                curveTo(21f, 19.1f, 20.1f, 20f, 19f, 20f)
                horizontalLineTo(5f)
                curveTo(3.9f, 20f, 3f, 19.1f, 3f, 18f)
                verticalLineTo(6f)
                curveTo(3f, 4.9f, 3.9f, 4f, 5f, 4f)
                close()

                // Binding rings above the top edge.
                moveTo(7.5f, 1.5f)
                verticalLineTo(5.5f)
                moveTo(16.5f, 1.5f)
                verticalLineTo(5.5f)

                // Clock face centred in what is left of the body: two half-arcs
                // make a circle. 4.8 is the largest radius that still leaves an
                // even gap between the ring's outer edge and both the top and
                // the bottom of the frame.
                moveTo(7.2f, 12f)
                arcTo(4.8f, 4.8f, 0f, false, true, 16.8f, 12f)
                arcTo(4.8f, 4.8f, 0f, false, true, 7.2f, 12f)

                // Minute hand up to twelve, hour hand out to four. Both stay
                // inside the ring's 3.9-unit bore with half a unit to spare.
                moveTo(12f, 12f)
                lineTo(12f, 8.6f)
                moveTo(12f, 12f)
                lineTo(14.8f, 13.7f)
            }
        }.build()
    }

    /**
     * Three blades of grass, for the "go touch grass" recovery action.
     *
     * Filled tapered blades, not three stroked arcs: the old round-capped curves
     * from a ground rule read as three arches or rainbows at 16dp, and the rule
     * itself turned the mark into an underline. Filling each blade gives it a
     * broad base and a pointed tip, and leaving the ground out lets the silhouette
     * say lawn without a bar beneath it. The middle blade is tallest and the outer
     * two lean away, so the tuft stays legible where the curves blur.
     */
    val GrassTuft: ImageVector by lazy {
        ImageVector.Builder(
            name = "GrassTuft",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                // Left blade, leaning outward and separated from the centre
                // blade at the base so the silhouette does not read as a crown.
                moveTo(3.4f, 20f)
                curveTo(4.2f, 15.8f, 4.8f, 12.2f, 6.4f, 8.4f)
                curveTo(7.2f, 11.8f, 8f, 15.8f, 8.8f, 20f)
                close()

                // Centre blade, tallest.
                moveTo(9.8f, 20f)
                curveTo(11.1f, 14.4f, 11.6f, 9.8f, 12f, 4.8f)
                curveTo(12.4f, 9.8f, 12.9f, 14.4f, 14.2f, 20f)
                close()

                // Right blade, leaning outward.
                moveTo(15.2f, 20f)
                curveTo(16f, 15.8f, 16.8f, 11.8f, 17.6f, 8.4f)
                curveTo(19.2f, 12.2f, 19.8f, 15.8f, 20.6f, 20f)
                close()
            }
        }.build()
    }

    /**
     * A leaf with three shapes falling past it, for the Seasonal settings page.
     *
     * The page used to borrow [GrassTuft], which is the "go touch grass" recovery
     * action on a failed API call - and still is, in both of those places. A lawn
     * says *outside*; this setting is a sky of petals, leaves, snow and seeds
     * drifting over the app, so the glyph carries one shape that is clearly not a
     * snowflake and three clearly-falling specks.
     *
     * The leaf is stroked and the particles filled, at three sizes going down the
     * right edge. Stroking the leaf rather than filling it keeps the midrib
     * legible, and the decreasing radii are what make the trio read as motion
     * rather than as three unrelated dots: filled leaves at this size merge into
     * a blob next to a stroked outline.
     */
    val SeasonalSky: ImageVector by lazy {
        ImageVector.Builder(
            name = "SeasonalSky",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            // Leaf: tip upper-right, base lower-left, stalk running out of the base.
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Right shoulder of the blade.
                moveTo(13.2f, 9.8f)
                quadTo(12.6f, 16.4f, 6.2f, 16.8f)

                // Left shoulder, bulging the other way so the blade is a lens.
                moveTo(13.2f, 9.8f)
                quadTo(6.6f, 10.4f, 6.2f, 16.8f)

                // Midrib, bowed toward the falling direction.
                moveTo(13.2f, 9.8f)
                quadTo(10.2f, 12.8f, 6.2f, 16.8f)

                // Stalk.
                moveTo(6.2f, 16.8f)
                lineTo(4.4f, 18.6f)
            }
            // The three falling shapes, each a true circle drawn as two half-arcs -
            // the same idiom as the branch nodes, because a quadTo approximation of
            // a circle this small reads as a rounded square.
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(17.5f, 6.4f)
                arcTo(1.5f, 1.5f, 0f, false, true, 20.5f, 6.4f)
                arcTo(1.5f, 1.5f, 0f, false, true, 17.5f, 6.4f)
                close()

                moveTo(18.9f, 12.1f)
                arcTo(1.2f, 1.2f, 0f, false, true, 21.3f, 12.1f)
                arcTo(1.2f, 1.2f, 0f, false, true, 18.9f, 12.1f)
                close()

                moveTo(15.7f, 17.6f)
                arcTo(0.9f, 0.9f, 0f, false, true, 17.5f, 17.6f)
                arcTo(0.9f, 0.9f, 0f, false, true, 15.7f, 17.6f)
                close()
            }
        }.build()
    }

    /**
     * Three books on a shelf, for the Library destination.
     *
     * The tab used to borrow the Stats tab's stopwatch (`Icons.Default.Timer`),
     * which read as "time spent" rather than "the list I keep" and made Library and
     * the Stats chart share a glyph for two unrelated destinations. Spines are
     * filled and the shelf is stroked, which is what keeps them legible at 22dp:
     * three outlines at that size merge into a smudge.
     *
     * The middle book is taller and the third leans, so the silhouette is not three
     * identical bars - the shape that reads as a bar chart of three values. Gaps are
     * real space between subpaths rather than cut-outs, so no winding trick is
     * needed here.
     */
    val LibraryShelf: ImageVector by lazy {
        ImageVector.Builder(
            name = "LibraryShelf",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                // Book one, upright.
                moveTo(4f, 4.5f)
                lineTo(8.6f, 4.5f)
                lineTo(8.6f, 20f)
                lineTo(4f, 20f)
                close()

                // Book two, taller.
                moveTo(9.8f, 2.5f)
                lineTo(14.4f, 2.5f)
                lineTo(14.4f, 20f)
                lineTo(9.8f, 20f)
                close()

                // Book three, leaning against the others.
                moveTo(15.8f, 5.4f)
                lineTo(20f, 6.6f)
                lineTo(18.5f, 20f)
                lineTo(15.2f, 20f)
                close()
            }

            // The shelf, inset at both ends so it reads as a surface the books
            // stand on rather than as a rule under the icon.
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(2.5f, 21f)
                lineTo(21.5f, 21f)
            }
        }.build()
    }
    /** Strikethrough: an S with the rule through it. */
    val TextStrikethrough: ImageVector by lazy {
        ImageVector.Builder(
            name = "TextStrikethrough",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15.5f, 7f)
                curveTo(15.5f, 5.4f, 12.5f, 4.8f, 10.8f, 5.6f)
                curveTo(8.8f, 6.6f, 9.2f, 9.4f, 12f, 10.4f)
                curveTo(15f, 11.4f, 15.6f, 14.2f, 13.4f, 15.6f)
                curveTo(11.6f, 16.8f, 8.6f, 16.2f, 8.2f, 14.6f)
                
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3.5f, 12f)
                lineTo(20.5f, 12f)
                
            }
        }.build()
    }

    /** A heading: the letter H, which every editor's "big text" control shows. */
    val TextHeader: ImageVector by lazy {
        ImageVector.Builder(
            name = "TextHeader",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 4.5f)
                lineTo(7f, 19.5f)
                moveTo(17f, 4.5f)
                lineTo(17f, 19.5f)
                moveTo(7f, 12f)
                lineTo(17f, 12f)
                
            }
        }.build()
    }

    /**
     * A quote: two turned blocks over a rule.
     *
     * Used twice over - the block-quote control and the row's "quote this comment"
     * action - because both mean the same thing, and a second glyph for the same
     * idea is one more to learn.
     */
    val TextQuote: ImageVector by lazy {
        ImageVector.Builder(
            name = "TextQuote",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(4f, 15f)
                lineTo(9.5f, 15f)
                lineTo(9.5f, 9f)
                lineTo(6f, 9f)
                curveTo(6f, 6.5f, 7.5f, 5f, 10f, 4.5f)
                lineTo(10f, 2.5f)
                curveTo(5.5f, 3.2f, 3f, 6f, 3f, 9.5f)
                lineTo(3f, 15f)
                close()
                moveTo(15f, 15f)
                lineTo(20.5f, 15f)
                lineTo(20.5f, 9f)
                lineTo(17f, 9f)
                curveTo(17f, 6.5f, 18.5f, 5f, 21f, 4.5f)
                lineTo(21f, 2.5f)
                curveTo(16.5f, 3.2f, 14f, 6f, 14f, 9.5f)
                lineTo(14f, 15f)
                close()
                
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 19.5f)
                lineTo(15f, 19.5f)
                
            }
        }.build()
    }

    /** Inline code: a pair of angle brackets, nothing between them. */
    val TextCode: ImageVector by lazy {
        ImageVector.Builder(
            name = "TextCode",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 7f)
                lineTo(4f, 12f)
                lineTo(9f, 17f)
                moveTo(15f, 7f)
                lineTo(20f, 12f)
                lineTo(15f, 17f)
                
            }
        }.build()
    }

    /** Centred text: three lines, each about the same middle. */
    val TextCentered: ImageVector by lazy {
        ImageVector.Builder(
            name = "TextCentered",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3.5f, 6f)
                lineTo(20.5f, 6f)
                moveTo(6.5f, 12f)
                lineTo(17.5f, 12f)
                moveTo(4.5f, 18f)
                lineTo(19.5f, 18f)
                
            }
        }.build()
    }

    /**
     * An animated GIF: a frame with three frames inside it.
     *
     * Named for what the control inserts rather than for the shape, per the app's
     * icon rule - the bars are the frames, and the rounded box is the tile the picker
     * draws.
     */
    val AnimatedGif: ImageVector by lazy {
        // Was a rounded square with three rising bars, which is the chart glyph
        // everywhere else in the app: the GIF control read as "statistics". It is
        // now the badge every keyboard uses - a landscape frame with "GIF" in it.
        ImageVector.Builder(
            name = "AnimatedGif",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5.5f, 5f)
                lineTo(18.5f, 5f)
                curveTo(19.9f, 5f, 21f, 6.1f, 21f, 7.5f)
                lineTo(21f, 16.5f)
                curveTo(21f, 17.9f, 19.9f, 19f, 18.5f, 19f)
                lineTo(5.5f, 19f)
                curveTo(4.1f, 19f, 3f, 17.9f, 3f, 16.5f)
                lineTo(3f, 7.5f)
                curveTo(3f, 6.1f, 4.1f, 5f, 5.5f, 5f)
                close()
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // G
                moveTo(9.8f, 10.1f)
                curveTo(9.5f, 9.6f, 9f, 9.3f, 8.3f, 9.3f)
                curveTo(7.2f, 9.3f, 6.4f, 10.4f, 6.4f, 12f)
                curveTo(6.4f, 13.6f, 7.2f, 14.7f, 8.3f, 14.7f)
                curveTo(9.2f, 14.7f, 9.8f, 14f, 9.8f, 13f)
                lineTo(9.8f, 12.4f)
                lineTo(8.5f, 12.4f)
                // I
                moveTo(12.4f, 9.3f)
                lineTo(12.4f, 14.7f)
                // F
                moveTo(15f, 14.7f)
                lineTo(15f, 9.3f)
                lineTo(18f, 9.3f)
                moveTo(15f, 12f)
                lineTo(17.3f, 12f)
            }
        }.build()
    }

    /**
     * A photo going up to a host: the tray is the device's storage, the arrow is the
     * copy leaving it. The control cannot attach a file to AniList - there is nothing
     * to attach it to - it puts the file somewhere public and pastes the address.
     */
    val PhotoUpload: ImageVector by lazy {
        // Was a bare tray-and-arrow, the generic "share/export" glyph: next to the
        // GIF and image controls it did not say *photo*. Now a picture frame with
        // the arrow leaving its corner.
        ImageVector.Builder(
            name = "PhotoUpload",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // The frame, open at the top-right where the arrow leaves it.
                moveTo(13f, 5f)
                lineTo(6f, 5f)
                curveTo(4.3f, 5f, 3f, 6.3f, 3f, 8f)
                lineTo(3f, 18f)
                curveTo(3f, 19.7f, 4.3f, 21f, 6f, 21f)
                lineTo(16f, 21f)
                curveTo(17.7f, 21f, 19f, 19.7f, 19f, 18f)
                lineTo(19f, 12f)
                // The landscape inside it.
                moveTo(3.5f, 17.5f)
                lineTo(7.5f, 13.5f)
                lineTo(10.5f, 16.5f)
                lineTo(13f, 14f)
                lineTo(18.5f, 19.5f)
                // The arrow.
                moveTo(18f, 9f)
                lineTo(18f, 2.8f)
                moveTo(15.3f, 5.3f)
                lineTo(18f, 2.6f)
                lineTo(20.7f, 5.3f)
            }
        }.build()
    }

    /**
     * A video embed: a frame with a play mark inside it.
     *
     * The composer's YouTube control: AniList turns `youtube(id)` into a player, so
     * the control promises a video rather than a link.
     */
    val YouTubeEmbed: ImageVector by lazy {
        ImageVector.Builder(
            name = "YouTubeEmbed",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 8f)
                curveTo(3f, 6.3f, 4.3f, 5f, 6f, 5f)
                lineTo(18f, 5f)
                curveTo(19.7f, 5f, 21f, 6.3f, 21f, 8f)
                lineTo(21f, 16f)
                curveTo(21f, 17.7f, 19.7f, 19f, 18f, 19f)
                lineTo(6f, 19f)
                curveTo(4.3f, 19f, 3f, 17.7f, 3f, 16f)
                close()
                
            }
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(10.2f, 9f)
                lineTo(15.6f, 12f)
                lineTo(10.2f, 15f)
                close()
                
            }
        }.build()
    }

    /** A video *file* rather than a player: a page with a play mark on it. */
    val VideoFile: ImageVector by lazy {
        ImageVector.Builder(
            name = "VideoFile",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 3f)
                lineTo(14f, 3f)
                lineTo(19f, 8f)
                lineTo(19f, 21f)
                lineTo(6f, 21f)
                close()
                moveTo(14f, 3f)
                lineTo(14f, 8f)
                lineTo(19f, 8f)
                
            }
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(10f, 12.5f)
                lineTo(15f, 16f)
                lineTo(10f, 19.5f)
                close()
                
            }
        }.build()
    }

    /**
     * A person, for the profile header's following state.
     *
     * Hand-drawn because the bundled icon set has no person glyph at all (`Person`
     * is an extended-set icon this app does not ship): a head circle over a
     * shoulder arc, the same two-shape construction the bell above uses for its
     * clapper.
     */
    val FollowingPerson: ImageVector by lazy {
        ImageVector.Builder(
            name = "FollowingPerson",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
                moveTo(15.5f, 8f)
                arcTo(3.5f, 3.5f, 0f, false, true, 8.5f, 8f)
                arcTo(3.5f, 3.5f, 0f, false, true, 15.5f, 8f)
                close()
                moveTo(4f, 20f)
                curveTo(4f, 16f, 6.5f, 13.5f, 12f, 13.5f)
                curveTo(17.5f, 13.5f, 20f, 16f, 20f, 20f)
                close()
            }
        }.build()
    }

    /**
     * A person with a plus at their shoulder, for the follow action itself.
     *
     * The following person's glyph with the plus set into its lower right, so the
     * button's two states differ by exactly the addition the tap makes - and by
     * nothing else a reader could mistake for a different action.
     */
    val FollowPerson: ImageVector by lazy {
        ImageVector.Builder(
            name = "FollowPerson",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.White), pathFillType = PathFillType.NonZero) {
                moveTo(13.2f, 8f)
                arcTo(3.2f, 3.2f, 0f, false, true, 6.8f, 8f)
                arcTo(3.2f, 3.2f, 0f, false, true, 13.2f, 8f)
                close()
                moveTo(3f, 19f)
                curveTo(3f, 15.8f, 5.2f, 13.8f, 10f, 13.8f)
                curveTo(12f, 13.8f, 13.6f, 14.3f, 14.8f, 15.2f)
                lineTo(13.2f, 17.6f)
                curveTo(11.8f, 17f, 10.9f, 16.9f, 10f, 16.9f)
                curveTo(7.2f, 16.9f, 6f, 17.7f, 6f, 19f)
                close()
                // The plus, bottom right: a vertical and a horizontal bar.
                moveTo(18.4f, 13.6f)
                lineTo(20.6f, 13.6f)
                lineTo(20.6f, 19.4f)
                lineTo(18.4f, 19.4f)
                close()
                moveTo(16.6f, 15.4f)
                lineTo(22.4f, 15.4f)
                lineTo(22.4f, 17.6f)
                lineTo(16.6f, 17.6f)
                close()
            }
        }.build()
    }

    /**
     * The notification bell.
     *
     * Drawn here rather than borrowed from `Icons.Default`: the pinned icon set is
     * the core subset, and a notification centre whose entry point is an envelope
     * reads as mail rather than as the app activity inbox it opens.
     */
    val NotificationBell: ImageVector by lazy {
        ImageVector.Builder(
            name = "NotificationBell",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(12f, 22f)
                curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
                lineTo(10f, 20f)
                curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
                close()
                moveTo(18f, 16f)
                lineTo(18f, 11f)
                curveToRelative(0f, -3.07f, -1.63f, -5.64f, -4.5f, -6.32f)
                lineTo(13.5f, 4f)
                curveToRelative(0f, -0.83f, -0.67f, -1.5f, -1.5f, -1.5f)
                curveToRelative(-0.83f, 0f, -1.5f, 0.67f, -1.5f, 1.5f)
                lineTo(10.5f, 4.68f)
                curveTo(7.64f, 5.36f, 6f, 7.92f, 6f, 11f)
                lineTo(6f, 16f)
                lineTo(4f, 18f)
                lineTo(4f, 19f)
                lineTo(20f, 19f)
                lineTo(20f, 18f)
                close()
            }
        }.build()
    }

    /**
     * A battery with a bolt in it, for the card that asks Android to stop
     * optimising the background check.
     *
     * Drawn here rather than borrowed: the vendored Material subset has no
     * battery at all, and the two cards above it on the same page already wear
     * the same bell - a third one would read as another notification preference
     * instead of the platform switch this is.
     *
     * The body is stroked and the bolt filled. A stroked bolt at 20dp closes into
     * a blob, the same failure [CalendarClock]'s hands had to avoid, and the two
     * filled shapes keep their edges where a hairline would blur.
     */
    val BatteryBolt: ImageVector by lazy {
        ImageVector.Builder(
            name = "BatteryBolt",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Body: 14.2 units wide with 2.6 left for the cap on the right.
                moveTo(5f, 7f)
                horizontalLineTo(13.2f)
                curveTo(14.9f, 7f, 16.2f, 8.3f, 16.2f, 10f)
                verticalLineTo(14f)
                curveTo(16.2f, 15.7f, 14.9f, 17f, 13.2f, 17f)
                horizontalLineTo(5f)
                curveTo(3.3f, 17f, 2f, 15.7f, 2f, 14f)
                verticalLineTo(10f)
                curveTo(2f, 8.3f, 3.3f, 7f, 5f, 7f)
                close()
            }
            // The cap is its own stroke rather than a filled rect: two rounded
            // ends are what read as a terminal at this size, and a rect's corners
            // were the only hard angles in the glyph.
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.4f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(17.9f, 10.6f)
                lineTo(17.9f, 13.4f)
            }
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                // Bolt, inside the body's rounded bore.
                moveTo(11.3f, 8.6f)
                lineTo(8.4f, 12.4f)
                lineTo(10.2f, 12.4f)
                lineTo(9.5f, 15.4f)
                lineTo(12.7f, 11.5f)
                lineTo(10.9f, 11.5f)
                close()
            }
        }.build()
    }

    /**
     * Filled upvote arrow for Dantotsu comment voting.
     *
     * It used to be a thin up arrow, which is the same glyph as
     * [SortAscending] beside it in the sort sheet. A solid vote arrow separates
     * the two: voting is a filled action, sorting is a line-and-bars setting.
     */
    val VoteUp: ImageVector by lazy {
        ImageVector.Builder(
            name = "VoteUp",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(12f, 4.2f)
                curveTo(12.5f, 4.2f, 12.9f, 4.4f, 13.2f, 4.7f)
                lineTo(19.5f, 11f)
                curveTo(20.3f, 11.8f, 19.7f, 13.2f, 18.6f, 13.2f)
                lineTo(14.2f, 13.2f)
                lineTo(14.2f, 18.4f)
                curveTo(14.2f, 19.3f, 13.5f, 20f, 12.6f, 20f)
                lineTo(11.4f, 20f)
                curveTo(10.5f, 20f, 9.8f, 19.3f, 9.8f, 18.4f)
                lineTo(9.8f, 13.2f)
                lineTo(5.4f, 13.2f)
                curveTo(4.3f, 13.2f, 3.7f, 11.8f, 4.5f, 11f)
                lineTo(10.8f, 4.7f)
                curveTo(11.1f, 4.4f, 11.5f, 4.2f, 12f, 4.2f)
                close()
            }
        }.build()
    }

    /** Filled downvote arrow, the mirror of [VoteUp]. */
    val VoteDown: ImageVector by lazy {
        ImageVector.Builder(
            name = "VoteDown",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(12f, 19.8f)
                curveTo(12.5f, 19.8f, 12.9f, 19.6f, 13.2f, 19.3f)
                lineTo(19.5f, 13f)
                curveTo(20.3f, 12.2f, 19.7f, 10.8f, 18.6f, 10.8f)
                lineTo(14.2f, 10.8f)
                lineTo(14.2f, 5.6f)
                curveTo(14.2f, 4.7f, 13.5f, 4f, 12.6f, 4f)
                lineTo(11.4f, 4f)
                curveTo(10.5f, 4f, 9.8f, 4.7f, 9.8f, 5.6f)
                lineTo(9.8f, 10.8f)
                lineTo(5.4f, 10.8f)
                curveTo(4.3f, 10.8f, 3.7f, 12.2f, 4.5f, 13f)
                lineTo(10.8f, 19.3f)
                curveTo(11.1f, 19.6f, 11.5f, 19.8f, 12f, 19.8f)
                close()
            }
        }.build()
    }

    /** Bars and an upward arrow marking a sort that runs in ascending order. */
    val SortAscending: ImageVector by lazy {
        ImageVector.Builder(
            name = "SortAscending",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Bars grow downward, with the arrow pointing up.
                moveTo(3.5f, 6f)
                lineTo(9f, 6f)
                moveTo(3.5f, 12f)
                lineTo(11.5f, 12f)
                moveTo(3.5f, 18f)
                lineTo(14f, 18f)

                moveTo(18.5f, 19f)
                lineTo(18.5f, 5f)
                moveTo(15.2f, 8.3f)
                lineTo(18.5f, 5f)
                lineTo(21.8f, 8.3f)
            }
        }.build()
    }

    /** Bars and a downward arrow marking a sort that runs in descending order. */
    val SortDescending: ImageVector by lazy {
        ImageVector.Builder(
            name = "SortDescending",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Bars shorten downward, with the arrow pointing down.
                moveTo(3.5f, 6f)
                lineTo(14f, 6f)
                moveTo(3.5f, 12f)
                lineTo(11.5f, 12f)
                moveTo(3.5f, 18f)
                lineTo(9f, 18f)

                moveTo(18.5f, 5f)
                lineTo(18.5f, 19f)
                moveTo(15.2f, 15.7f)
                lineTo(18.5f, 19f)
                lineTo(21.8f, 15.7f)
            }
        }.build()
    }

    /** Three descending lines representing comment sort order. */
    val SortOrder: ImageVector by lazy {
        ImageVector.Builder(
            name = "SortOrder",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 7f)
                lineTo(20f, 7f)
                moveTo(4f, 12f)
                lineTo(15f, 12f)
                moveTo(4f, 17f)
                lineTo(10f, 17f)
            }
        }.build()
    }

    /** Rules / shield-checklist mark for Dantotsu community guidelines. */
    val CommunityRules: ImageVector by lazy {
        ImageVector.Builder(
            name = "CommunityRules",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2.8f)
                lineTo(19f, 5.6f)
                lineTo(19f, 11.3f)
                curveTo(19f, 15.8f, 16.1f, 19.6f, 12f, 21.2f)
                curveTo(7.9f, 19.6f, 5f, 15.8f, 5f, 11.3f)
                lineTo(5f, 5.6f)
                close()
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 12f)
                lineTo(11f, 14f)
                lineTo(15.2f, 9.8f)
            }
        }.build()
    }
    /*
     * Nearly every glyph in this file is built the same way: a builder, one `path`
     * per stroke, and nothing but moveTo / lineTo / curveTo / close. Worth stating,
     * because these shapes started as SVG snippets and `PathBuilder` has no
     * `horizontalTo`/`verticalTo` - a straight line names both ends here.
     */
}
