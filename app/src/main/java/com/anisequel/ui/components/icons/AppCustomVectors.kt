package com.anisequel.ui.components.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom vector graphics designed specifically for AniSequel.
 * Provides crisp SVG vectors without emoji dependencies or external assets.
 */
object AppCustomVectors {

    /**
     * The main bar's Home glyph: a house with a doorway, drawn here rather than
     * imported.
     *
     * The Material `Home` the bar used to borrow is the same shape the profile's
     * own Home *tab* draws, so the app's most-tapped destination and a tab inside
     * a pushed screen wore one icon - and the profile's is the one that should
     * keep it, because there it means "this person's overview". This house is
     * squarer, with a wider roof overhang and a real doorway, so at 22dp it reads
     * as a place rather than as a filled pentagon.
     *
     * One path with `EvenOdd` and the doorway as a subpath: two filled paths would
     * paint the door in the same colour as the wall, and a stroke-only door
     * vanishes when the icon is tinted at 20dp.
     */
    val HomeHearth: ImageVector by lazy {
        ImageVector.Builder(
            name = "HomeHearth",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.EvenOdd
            ) {
                // The roof, with a chimney carried on its right slope and a
                // little overhang past both walls. The chimney is part of the
                // same outline rather than a second subpath: EvenOdd would cut
                // it out of the house instead of adding it.
                moveTo(12f, 2.1f)
                lineTo(14.6f, 4.3f)
                lineTo(14.6f, 2.6f)
                lineTo(17.1f, 2.6f)
                lineTo(17.1f, 6.4f)
                lineTo(22.1f, 10.5f)
                curveTo(22.7f, 11f, 22.4f, 11.9f, 21.6f, 11.9f)
                lineTo(20.4f, 11.9f)
                lineTo(20.4f, 20f)
                curveTo(20.4f, 20.9f, 19.7f, 21.6f, 18.8f, 21.6f)
                lineTo(5.2f, 21.6f)
                curveTo(4.3f, 21.6f, 3.6f, 20.9f, 3.6f, 20f)
                lineTo(3.6f, 11.9f)
                lineTo(2.4f, 11.9f)
                curveTo(1.6f, 11.9f, 1.3f, 11f, 1.9f, 10.5f)
                close()

                // Attic window, cut from the wall for the same reason. Two
                // half-arcs, the idiom the other round dots in this set use.
                moveTo(10.7f, 9.3f)
                arcTo(1.3f, 1.3f, 0f, false, true, 13.3f, 9.3f)
                arcTo(1.3f, 1.3f, 0f, false, true, 10.7f, 9.3f)
                close()

                // The rounded doorway, cut out of the wall it stands in.
                moveTo(9.5f, 21.6f)
                lineTo(9.5f, 15.8f)
                curveTo(9.5f, 14.8f, 10.3f, 14.2f, 11.3f, 14.2f)
                lineTo(12.7f, 14.2f)
                curveTo(13.7f, 14.2f, 14.5f, 14.8f, 14.5f, 15.8f)
                lineTo(14.5f, 21.6f)
                close()
            }
        }.build()
    }

    /**
     * Studio / Production building vector icon.
     */
    val StudioBuilding: ImageVector by lazy {
        ImageVector.Builder(
            name = "StudioBuilding",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(4f, 21f)
                lineTo(4f, 3.6f)
                curveTo(4f, 2.7f, 4.7f, 2f, 5.6f, 2f)
                lineTo(12.4f, 2f)
                curveTo(13.3f, 2f, 14f, 2.7f, 14f, 3.6f)
                lineTo(14f, 7f)
                lineTo(18.4f, 7f)
                curveTo(19.3f, 7f, 20f, 7.7f, 20f, 8.6f)
                lineTo(20f, 21f)
                lineTo(22f, 21f)
                lineTo(22f, 23f)
                lineTo(2f, 23f)
                lineTo(2f, 21f)
                lineTo(4f, 21f)
                close()

                // Windows are cut *out* of the tower, so each one is traced
                // anticlockwise (down, right, up, back) and its winding
                // cancels the body's. They used to be wound the same way round
                // as the building, which under PathFillType.NonZero added to it
                // instead of subtracting from it: every window was white on
                // white and the whole icon rendered as one solid blob. The
                // winding fix is the one to keep rather than an EvenOdd fill
                // type, because it survives someone changing that flag.
                //
                // Floors sit at y = 6, 11 and 16 so the tower and the annex
                // share them; before, the top two thirds of both were windows
                // and the bottom third was a blank wall.
                moveTo(6f, 6f)
                lineTo(6f, 8f)
                lineTo(8f, 8f)
                lineTo(8f, 6f)
                close()

                moveTo(10f, 6f)
                lineTo(10f, 8f)
                lineTo(12f, 8f)
                lineTo(12f, 6f)
                close()

                moveTo(6f, 11f)
                lineTo(6f, 13f)
                lineTo(8f, 13f)
                lineTo(8f, 11f)
                close()

                moveTo(10f, 11f)
                lineTo(10f, 13f)
                lineTo(12f, 13f)
                lineTo(12f, 11f)
                close()

                moveTo(6f, 16f)
                lineTo(6f, 18f)
                lineTo(8f, 18f)
                lineTo(8f, 16f)
                close()

                moveTo(10f, 16f)
                lineTo(10f, 18f)
                lineTo(12f, 18f)
                lineTo(12f, 16f)
                close()

                // Side annex windows, on the tower's two lower floors.
                moveTo(16f, 11f)
                lineTo(16f, 13f)
                lineTo(18f, 13f)
                lineTo(18f, 11f)
                close()

                moveTo(16f, 16f)
                lineTo(16f, 18f)
                lineTo(18f, 18f)
                lineTo(18f, 16f)
                close()
            }
        }.build()
    }

    /**
     * Trophy / Ranking medal vector icon.
     */
    val TrophyRank: ImageVector by lazy {
        ImageVector.Builder(
            name = "TrophyRank",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(19f, 5f)
                horizontalLineTo(17f)
                verticalLineTo(3f)
                horizontalLineTo(7f)
                verticalLineTo(5f)
                horizontalLineTo(5f)
                curveTo(3.9f, 5f, 3f, 5.9f, 3f, 7f)
                verticalLineTo(8f)
                curveTo(3f, 10.55f, 4.92f, 12.63f, 7.39f, 12.93f)
                curveTo(8.14f, 14.36f, 9.48f, 15.41f, 11f, 15.82f)
                verticalLineTo(19f)
                horizontalLineTo(8f)
                verticalLineTo(21f)
                horizontalLineTo(16f)
                verticalLineTo(19f)
                horizontalLineTo(13f)
                verticalLineTo(15.82f)
                curveTo(14.52f, 15.41f, 15.86f, 14.36f, 16.61f, 12.93f)
                curveTo(19.08f, 12.63f, 21f, 10.55f, 21f, 8f)
                verticalLineTo(7f)
                curveTo(21f, 5.9f, 20.1f, 5f, 19f, 5f)
                close()

                moveTo(5f, 8f)
                verticalLineTo(7f)
                horizontalLineTo(7f)
                verticalLineTo(10.82f)
                curveTo(5.84f, 10.4f, 5f, 9.3f, 5f, 8f)
                close()

                moveTo(19f, 8f)
                curveTo(19f, 9.3f, 18.16f, 10.4f, 17f, 10.82f)
                verticalLineTo(7f)
                horizontalLineTo(19f)
                verticalLineTo(8f)
                close()
            }
        }.build()
    }

    /**
     * The tier list's own mark: a board of ranked rows, not a prize.
     *
     * It was the trophy, which is the picture for having *won* something, and the
     * trophy was already the anime rankings section's glyph - so one drawing meant two
     * pages. A tier list is a board the reader builds: four stacked rows, each a rank
     * label with a title bar filed beside it, and the bars shorten as the tiers run
     * out because a tier is only ever as full as the reader's taste made it. Four
     * rows of two blocks is eight rounded blocks, the fewest that still reads as a
     * ranked board at 24dp, the size the bar draws it at.
     */
    val TierBoard: ImageVector by lazy {
        ImageVector.Builder(
            name = "TierBoard",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                // The rank label column, one square per row.
                tierBlock(2f, 2.5f, 5.5f, 6f)
                tierBlock(2f, 7.7f, 5.5f, 11.2f)
                tierBlock(2f, 12.9f, 5.5f, 16.4f)
                tierBlock(2f, 18.1f, 5.5f, 21.6f)
                // The ranked titles: long rows up top, shorter rows lower down.
                tierBlock(6.9f, 2.5f, 21.6f, 6f)
                tierBlock(6.9f, 7.7f, 18.1f, 11.2f)
                tierBlock(6.9f, 12.9f, 20.3f, 16.4f)
                tierBlock(6.9f, 18.1f, 14.9f, 21.6f)
            }
        }.build()
    }

    /**
     * Trailer Play badge vector icon.
     *
     * A filled disc with the play triangle cut out, not a rounded rectangle:
     * the rounded-rectangle play is [com.anisequel.ui.components.AppVectorIcons.YouTubeEmbed]
     * and the two sat beside each other on the detail page as the same picture.
     * A circular badge reads as a trailer/play control while the YouTube mark
     * stays the platform badge.
     */
    val TrailerPlay: ImageVector by lazy {
        ImageVector.Builder(
            name = "TrailerPlay",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.EvenOdd
            ) {
                // Disc.
                moveTo(2f, 12f)
                arcTo(10f, 10f, 0f, false, true, 22f, 12f)
                arcTo(10f, 10f, 0f, false, true, 2f, 12f)
                close()

                // Play triangle, cut cleanly out of the disc.
                moveTo(9.8f, 8.2f)
                lineTo(16.2f, 12f)
                lineTo(9.8f, 15.8f)
                close()
            }
        }.build()
    }

    /**
     * Franchise Sequel Leap / Fast Forward Chevron vector icon.
     */
    val SequelJump: ImageVector by lazy {
        ImageVector.Builder(
            name = "SequelJump",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 6f)
                lineTo(11f, 12f)
                lineTo(5f, 18f)

                moveTo(13f, 6f)
                lineTo(19f, 12f)
                lineTo(13f, 18f)
            }
        }.build()
    }

    /**
     * Tag / Genre label vector icon.
     */
    val TagLabel: ImageVector by lazy {
        ImageVector.Builder(
            name = "TagLabel",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(21.41f, 11.58f)
                lineTo(12.41f, 2.58f)
                curveTo(12.05f, 2.22f, 11.55f, 2f, 11f, 2f)
                horizontalLineTo(4f)
                curveTo(2.9f, 2f, 2f, 2.9f, 2f, 4f)
                verticalLineTo(11f)
                curveTo(2f, 11.55f, 2.22f, 12.05f, 2.59f, 12.42f)
                lineTo(11.59f, 21.42f)
                curveTo(11.95f, 21.78f, 12.45f, 22f, 13f, 22f)
                curveTo(13.55f, 22f, 14.05f, 21.78f, 14.41f, 21.41f)
                lineTo(21.41f, 14.41f)
                curveTo(21.78f, 14.05f, 22f, 13.55f, 22f, 13f)
                curveTo(22f, 12.45f, 21.77f, 11.94f, 21.41f, 11.58f)
                close()

                moveTo(6.5f, 8f)
                curveTo(5.67f, 8f, 5f, 7.33f, 5f, 6.5f)
                curveTo(5f, 5.67f, 5.67f, 5f, 6.5f, 5f)
                curveTo(7.33f, 5f, 8f, 5.67f, 8f, 6.5f)
                curveTo(8f, 7.33f, 7.33f, 8f, 6.5f, 8f)
                close()
            }
        }.build()
    }

    /**
     * Surface tones: three stacked rounded surfaces, each offset from the one
     * behind it.
     *
     * The Theme tab's Background card changes how dark the app's surfaces are,
     * which is a layered-tones job — hence the offset stack rather than a single
     * split shape. It stays distinct from `Contrast`, whose half-circle reads as
     * a brightness control at the 20dp a section header renders it at. The old
     * glyph was one square bisected down the middle, which read as a "flip" or
     * "compare" control instead of depth.
     */
    val SurfaceTones: ImageVector by lazy {
        ImageVector.Builder(
            name = "SurfaceTones",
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
                // Back plane.
                moveTo(11f, 3f)
                horizontalLineTo(20f)
                quadTo(22f, 3f, 22f, 5f)
                verticalLineTo(13f)
                quadTo(22f, 15f, 20f, 15f)
                horizontalLineTo(11f)
                quadTo(9f, 15f, 9f, 13f)
                verticalLineTo(5f)
                quadTo(9f, 3f, 11f, 3f)
                close()

                // Middle plane, one step forward and down.
                moveTo(8f, 6f)
                horizontalLineTo(17f)
                quadTo(19f, 6f, 19f, 8f)
                verticalLineTo(16f)
                quadTo(19f, 18f, 17f, 18f)
                horizontalLineTo(8f)
                quadTo(6f, 18f, 6f, 16f)
                verticalLineTo(8f)
                quadTo(6f, 6f, 8f, 6f)
                close()
            }
            // The nearest plane is filled: three outlines read as one tangle at
            // 20dp, while a solid front card makes the stack read as depth.
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(5f, 9f)
                horizontalLineTo(14f)
                quadTo(16f, 9f, 16f, 11f)
                verticalLineTo(19f)
                quadTo(16f, 21f, 14f, 21f)
                horizontalLineTo(5f)
                quadTo(3f, 21f, 3f, 19f)
                verticalLineTo(11f)
                quadTo(3f, 9f, 5f, 9f)
                close()
            }
        }.build()
    }

    /**
     * Motion waves: two gentle S-curves, like ripples but with no overshoot.
     *
     * The Theme tab's Motion section and its "Smooth" option. "Instant" has no
     * motion at all and "Chill" is all overshoot, so each of the three styles
     * gets its own glyph rather than three copies of one arrow.
     */
    val MotionWaves: ImageVector by lazy {
        ImageVector.Builder(
            name = "MotionWaves",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 7.5f)
                curveTo(6f, 3.5f, 9f, 3.5f, 12f, 7.5f)
                curveTo(15f, 11.5f, 18f, 11.5f, 21f, 7.5f)

                moveTo(3f, 16.5f)
                curveTo(6f, 12.5f, 9f, 12.5f, 12f, 16.5f)
                curveTo(15f, 20.5f, 18f, 20.5f, 21f, 16.5f)
            }
        }.build()
    }

    /**
     * Motion bolt / lightning for the "Snappy" motion style.
     *
     * Snappy is the short, quick token in the set, so it gets a bolt with three
     * trailing speed lines, while Smooth gets calm waves and Chill gets the
     * spring. The old bolt was a zigzag whose halves met at a single point and
     * filled in at small sizes, reading as a blob. The bolt stays filled and the
     * speed lines are stroked so they remain hairlines and the bolt keeps its hard
     * edges — the one place a fill and a stroke genuinely both belong.
     */
    val MotionBolt: ImageVector by lazy {
        ImageVector.Builder(
            name = "MotionBolt",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            // The bolt itself.
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(13.5f, 2f)
                lineTo(4.5f, 13f)
                horizontalLineTo(10.5f)
                lineTo(9f, 22f)
                lineTo(19.5f, 10.5f)
                horizontalLineTo(13.5f)
                close()
            }
            // Trailing speed lines, kept short so they clear the bolt's left edge.
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(1.5f, 7f)
                horizontalLineTo(6f)

                moveTo(1f, 12f)
                horizontalLineTo(3.5f)

                moveTo(1.5f, 17f)
                horizontalLineTo(6f)
            }
        }.build()
    }

    /**
     * Expand to fullscreen vector icon.
     *
     * Four diagonal arrows radiating from the centre to the corners, each with its
     * own head. The old glyph was four corner brackets with no shafts - the same
     * corner marks a "collapse" glyph uses, which is how the player's expand
     * button could read as its opposite. The shafts make the direction
     * unambiguous.
     *
     * [FullscreenCollapse] is the same drawing reversed: the arrows point back in,
     * so the button that leaves fullscreen cannot be mistaken for the one that
     * enters it.
     */
    val FullscreenExpand: ImageVector by lazy {
        ImageVector.Builder(
            name = "FullscreenExpand",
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
                // Top-left arrow.
                moveTo(4f, 7.5f)
                lineTo(4f, 4f)
                lineTo(7.5f, 4f)
                moveTo(4f, 4f)
                lineTo(10.5f, 10.5f)

                // Top-right arrow.
                moveTo(16.5f, 4f)
                lineTo(20f, 4f)
                lineTo(20f, 7.5f)
                moveTo(20f, 4f)
                lineTo(13.5f, 10.5f)

                // Bottom-right arrow.
                moveTo(20f, 16.5f)
                lineTo(20f, 20f)
                lineTo(16.5f, 20f)
                moveTo(20f, 20f)
                lineTo(13.5f, 13.5f)

                // Bottom-left arrow.
                moveTo(7.5f, 20f)
                lineTo(4f, 20f)
                lineTo(4f, 16.5f)
                moveTo(4f, 20f)
                lineTo(10.5f, 13.5f)
            }
        }.build()
    }

    /**
     * Leave fullscreen vector icon: [FullscreenExpand] with every arrow reversed.
     *
     * A vector of its own rather than the expand glyph turned by `graphicsLayer`:
     * a control is read from its picture, and the picture has to be the one the
     * reader is about to get.
     *
     * The first version put each arrowhead in the outer corner and ran the shaft
     * from the centre out to it, so the glyph still pointed away from the middle -
     * the expand picture with its brackets swapped. The head now sits at the end of
     * the shaft nearest the centre, and the shaft starts in the corner: four arrows
     * travelling inward, which is what the button does.
     */
    val FullscreenCollapse: ImageVector by lazy {
        ImageVector.Builder(
            name = "FullscreenCollapse",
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
                // Top-left arrow.
                moveTo(4f, 4f)
                lineTo(9.5f, 9.5f)
                moveTo(9.5f, 9.5f)
                lineTo(5.5f, 9.5f)
                lineTo(9.5f, 5.5f)

                // Top-right arrow.
                moveTo(20f, 4f)
                lineTo(14.5f, 9.5f)
                moveTo(14.5f, 9.5f)
                lineTo(18.5f, 9.5f)
                lineTo(14.5f, 5.5f)

                // Bottom-right arrow.
                moveTo(20f, 20f)
                lineTo(14.5f, 14.5f)
                moveTo(14.5f, 14.5f)
                lineTo(18.5f, 14.5f)
                lineTo(14.5f, 18.5f)

                // Bottom-left arrow.
                moveTo(4f, 20f)
                lineTo(9.5f, 14.5f)
                moveTo(9.5f, 14.5f)
                lineTo(5.5f, 14.5f)
                lineTo(9.5f, 18.5f)
            }
        }.build()
    }

    /**
     * The Info page's own way out.
     *
     * The Material filled `Close` is a solid polygon: at the 19dp the hero's
     * translucent circle gives it, the two bars nearly touch where they cross and
     * the centre closes into a small knot. On a busy banner that knot reads as a
     * shape *inside* the button rather than as an X. This is the Material 3 close
     * redrawn as two round-capped strokes sized to its 24f frame - the previous
     * pass stopped at 6.8..17.2, so at 19dp the cross sat small in its circle with
     * a wide ring of empty space around it. The bars now span 5.8..18.2, centred
     * on 12 and evenly inset, so the glyph fills the same optical box as the
     * Material glyph without knotting at the centre.
     */
    val InfoClose: ImageVector by lazy {
        ImageVector.Builder(
            name = "InfoClose",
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
                moveTo(5.8f, 5.8f)
                lineTo(18.2f, 18.2f)
                moveTo(18.2f, 5.8f)
                lineTo(5.8f, 18.2f)
            }
        }.build()
    }

    /**
     * The Material 3 play mark, centred for a circular action button.
     *
     * `Icons.Default.PlayArrow` is drawn as M8,5 v14 l11,-7 z, whose triangle
     * sits slightly left of the viewport's optical centre. The trailer card tried
     * to correct that with `padding(start = 3.dp)` at 26dp, but the padding also
     * widened the layout box, and the icon ended up visibly off-centre to the
     * right. This keeps the same filled triangle and rounded joins with its
     * centroid on x = 12 (vertices 8, 20, 8), so the layout can centre it with no
     * padding fudge.
     */
    val PlayAction: ImageVector by lazy {
        ImageVector.Builder(
            name = "PlayAction",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.4f,
                strokeLineJoin = StrokeJoin.Round,
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(8f, 5f)
                lineTo(20f, 12f)
                lineTo(8f, 19f)
                close()
            }
        }.build()
    }

    /**
     * The comment composer's bold control.
     *
     * A drawn `B` rather than the Material `FormatBold` glyph, which lives in
     * `material-icons-extended` and would put a font-scale-dependent icon font
     * behind one button in a toolbar of hand-authored vectors.
     */
    val TextBold: ImageVector by lazy {
        ImageVector.Builder(
            name = "TextBold",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Stem.
                moveTo(8f, 5f)
                lineTo(8f, 19f)

                // Upper bowl, open at the stem.
                moveTo(8f, 5f)
                lineTo(12.5f, 5f)
                curveTo(15.8f, 5f, 17.2f, 6.6f, 17.2f, 8.3f)
                curveTo(17.2f, 10f, 15.8f, 11.7f, 12.5f, 11.7f)
                lineTo(8f, 11.7f)

                // Lower bowl, which is the wider half of the letter.
                moveTo(8f, 11.7f)
                lineTo(13.3f, 11.7f)
                curveTo(17.2f, 11.7f, 18.4f, 13.7f, 18.4f, 15.3f)
                curveTo(18.4f, 17.2f, 17.2f, 19f, 13.3f, 19f)
                lineTo(8f, 19f)
            }
        }.build()
    }

    /**
     * The composer's italic control: the slanted `I` the format bar expects,
     * with its serifs drawn as two short bars rather than a font glyph.
     */
    val TextItalic: ImageVector by lazy {
        ImageVector.Builder(
            name = "TextItalic",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(10f, 5f)
                lineTo(17.5f, 5f)
                moveTo(6.5f, 19f)
                lineTo(14f, 19f)
                moveTo(14.5f, 5f)
                lineTo(9.5f, 19f)
            }
        }.build()
    }

    /**
     * The composer's spoiler control.
     *
     * A bordered block with a line struck through it, which is the shape
     * AniList's own editor uses: the button writes `~!text!~`, and the glyph has
     * to say "this text will be hidden" without being a padlock, which the app
     * already uses for the app lock in Settings.
     */
    val TextSpoiler: ImageVector by lazy {
        ImageVector.Builder(
            name = "TextSpoiler",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.6f, 7f)
                lineTo(17.4f, 7f)
                quadTo(19.5f, 7f, 19.5f, 9.1f)
                lineTo(19.5f, 14.9f)
                quadTo(19.5f, 17f, 17.4f, 17f)
                lineTo(6.6f, 17f)
                quadTo(4.5f, 17f, 4.5f, 14.9f)
                lineTo(4.5f, 9.1f)
                quadTo(4.5f, 7f, 6.6f, 7f)
                close()

                moveTo(6f, 18.2f)
                lineTo(18f, 5.8f)
            }
        }.build()
    }

    /**
     * The composer's "insert an image by URL" control.
     *
     * A picture frame rather than a paperclip, because it never attached a file:
     * AniList has no upload endpoint, and a clip that cannot attach a file would be
     * the wrong promise. That is still true of AniList - this button still only
     * writes an address into the draft - but it is no longer true of the app, which
     * now has [AppExtraVectors.PhotoUpload] for the case where the image is a file
     * on the device and the address has to be made first.
     */
    val AttachImage: ImageVector by lazy {
        ImageVector.Builder(
            name = "AttachImage",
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
                // Frame.
                moveTo(4f, 5f)
                lineTo(20f, 5f)
                lineTo(20f, 19f)
                lineTo(4f, 19f)
                close()

                // Sun, drawn as four arcs so it is stroke-only like the frame.
                moveTo(8.4f, 8.8f)
                curveTo(8.4f, 7.8f, 9.2f, 7f, 10.2f, 7f)
                curveTo(11.2f, 7f, 12f, 7.8f, 12f, 8.8f)
                curveTo(12f, 9.8f, 11.2f, 10.6f, 10.2f, 10.6f)
                curveTo(9.2f, 10.6f, 8.4f, 9.8f, 8.4f, 8.8f)
                close()

                // Two peaks, clipped by the frame's lower edge.
                moveTo(4.5f, 16.8f)
                lineTo(9.6f, 11.7f)
                lineTo(13.2f, 15.3f)
                lineTo(15.8f, 12.7f)
                lineTo(19.5f, 16.4f)
            }
        }.build()
    }

    /**
     * The left half of a heart, with a straight seam down the centre line.
     *
     * The two halves are separate vectors on purpose: a broken heart cannot be
     * animated by moving one glyph's halves apart, and drawing the split with a
     * clip rectangle would cut the rounded outline flat. Authoring each half as
     * its own closed path lets [com.anisequel.ui.components.HeartbreakScene]
     * translate and rotate them independently, then bring them back together
     * for the repair. Both are 24x24 so they line up at any size.
     */
    val HeartLeft: ImageVector by lazy {
        ImageVector.Builder(
            name = "HeartLeft",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(12f, 21.2f)
                curveTo(9.8f, 19.2f, 3f, 13.2f, 3f, 9.2f)
                curveTo(3f, 6.2f, 5.3f, 4f, 8.2f, 4f)
                curveTo(10.1f, 4f, 11.3f, 5.1f, 12f, 6.3f)
                close()
            }
        }.build()
    }

    /** Mirror of [HeartLeft]; see its note for why the pair exists. */
    val HeartRight: ImageVector by lazy {
        ImageVector.Builder(
            name = "HeartRight",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(12f, 21.2f)
                curveTo(14.2f, 19.2f, 21f, 13.2f, 21f, 9.2f)
                curveTo(21f, 6.2f, 18.7f, 4f, 15.8f, 4f)
                curveTo(13.9f, 4f, 12.7f, 5.1f, 12f, 6.3f)
                close()
            }
        }.build()
    }

    /**
     * Both halves with a deliberate gap between them, for the Settings action
     * and the error screen's small counterpart to the full scene.
     *
     * The halves are nudged outward by 0.9 units rather than sharing the seam at
     * x=12: at 18dp an exact seam renders as a hairline that disappears on a
     * low-density screen, and a broken heart that reads as a whole one is the
     * one thing this glyph must not do.
     */
    val BrokenHeart: ImageVector by lazy {
        ImageVector.Builder(
            name = "BrokenHeart",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(11.1f, 21.2f)
                curveTo(8.9f, 19.2f, 2.1f, 13.2f, 2.1f, 9.2f)
                curveTo(2.1f, 6.2f, 4.4f, 4f, 7.3f, 4f)
                curveTo(9.2f, 4f, 10.4f, 5.1f, 11.1f, 6.3f)
                close()

                moveTo(12.9f, 21.2f)
                curveTo(15.1f, 19.2f, 21.9f, 13.2f, 21.9f, 9.2f)
                curveTo(21.9f, 6.2f, 19.6f, 4f, 16.7f, 4f)
                curveTo(14.8f, 4f, 13.6f, 5.1f, 12.9f, 6.3f)
                close()
            }
        }.build()
    }

    /**
     * A heart with a stitched seam: the "repaired" counterpart to
     * [BrokenHeart].
     *
     * The stitch is three short horizontal bars across the centre line rather
     * than a single vertical line, because a vertical line at icon size reads as
     * a split - exactly the meaning this glyph has to reverse. Keep the bars
     * inside the 4..20 x-band so they cannot poke past the heart's outline.
     */
    val HeartMended: ImageVector by lazy {
        ImageVector.Builder(
            name = "HeartMended",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(12f, 21.2f)
                curveTo(9.8f, 19.2f, 3f, 13.2f, 3f, 9.2f)
                curveTo(3f, 6.2f, 5.3f, 4f, 8.2f, 4f)
                curveTo(10.1f, 4f, 11.3f, 5.1f, 12f, 6.3f)
                curveTo(12.7f, 5.1f, 13.9f, 4f, 15.8f, 4f)
                curveTo(18.7f, 4f, 21f, 6.2f, 21f, 9.2f)
                curveTo(21f, 13.2f, 14.2f, 19.2f, 12f, 21.2f)
                close()
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(10.4f, 9.4f)
                lineTo(13.6f, 9.4f)
                moveTo(10.4f, 12.4f)
                lineTo(13.6f, 12.4f)
                moveTo(10.4f, 15.4f)
                lineTo(13.6f, 15.4f)
            }
        }.build()
    }

    /**
     * A musical note for the audio-only theme player's fallback artwork.
     *
     * This is the two-note beamed shape rather than a single quaver: at the
     * 64dp+ tile size it holds its silhouette on its own, and the fallback is
     * shown exactly when there is no page picture to fill the tile.
     */
    val MusicNote: ImageVector by lazy {
        ImageVector.Builder(
            name = "MusicNote",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                // Left note head.
                moveTo(9.4f, 17.2f)
                curveTo(9.4f, 18.9f, 8.1f, 20.2f, 6.5f, 20.2f)
                curveTo(4.9f, 20.2f, 3.6f, 18.9f, 3.6f, 17.2f)
                curveTo(3.6f, 15.6f, 4.9f, 14.3f, 6.5f, 14.3f)
                curveTo(7.1f, 14.3f, 7.6f, 14.5f, 8.0f, 14.8f)
                verticalLineTo(5.6f)
                lineTo(19.4f, 3.2f)
                verticalLineTo(15.4f)
                curveTo(19.4f, 17.0f, 18.1f, 18.4f, 16.5f, 18.4f)
                curveTo(14.9f, 18.4f, 13.6f, 17.1f, 13.6f, 15.4f)
                curveTo(13.6f, 13.8f, 14.9f, 12.5f, 16.5f, 12.5f)
                curveTo(17.1f, 12.5f, 17.6f, 12.7f, 18.0f, 13.0f)
                verticalLineTo(7.1f)
                lineTo(9.4f, 8.9f)
                close()
            }
        }.build()
    }
}

/**
 * One rounded block of [AppCustomVectors.TierBoard].
 *
 * The corners are what make the glyph read as tiles at 24dp; eight hand-copied sets
 * of them is eight chances to round a different radius. The radius is a touch
 * tighter than the old three-row block because these rows are shorter, and 1.1 on
 * a 3.5-unit bar rounded the ends into capsules rather than tiles.
 */
private fun PathBuilder.tierBlock(left: Float, top: Float, right: Float, bottom: Float) {
    val radius = 0.95f
    moveTo(left + radius, top)
    lineTo(right - radius, top)
    quadTo(right, top, right, top + radius)
    lineTo(right, bottom - radius)
    quadTo(right, bottom, right - radius, bottom)
    lineTo(left + radius, bottom)
    quadTo(left, bottom, left, bottom - radius)
    lineTo(left, top + radius)
    quadTo(left, top, left + radius, top)
    close()
}
