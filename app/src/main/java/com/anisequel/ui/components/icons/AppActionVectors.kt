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
 * Glyphs that replace borrowed Material icons whose pictures named the wrong
 * thing: Help wore the manga book, About and Post wore a quotation mark, and
 * Export wore a photo.
 *
 * A file of its own rather than additions to [AppCustomVectors] and
 * [AppExtraVectors]: both of those were already over the 900-line ceiling, and
 * these four share one reason to exist - each one replaces a semantic mismatch
 * rather than adding a brand-new pictogram family. Splitting by responsibility
 * keeps both catch-all files from growing further for no shared reason.
 */
object AppActionVectors {

    /**
     * A question mark inside a ring, for Help & links and the credits cards.
     *
     * That row used to wear the manga book because it had no glyph of its own;
     * the same book already means Source, Chapter progress and Favourite manga,
     * so Help read as "open the manga section". A question mark is the one mark
     * every reader already maps to help without a label. The ring is two
     * half-arcs so it stays round at 18dp instead of squashing into an oval.
     */
    val HelpMark: ImageVector by lazy {
        ImageVector.Builder(
            name = "HelpMark",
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
                moveTo(3.4f, 12f)
                arcTo(8.6f, 8.6f, 0f, false, true, 20.6f, 12f)
                arcTo(8.6f, 8.6f, 0f, false, true, 3.4f, 12f)
                close()
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // The hook stops short of the centre so the dot has its own space.
                moveTo(9.2f, 9.4f)
                curveTo(9.3f, 7.8f, 10.5f, 6.9f, 12.1f, 6.9f)
                curveTo(13.9f, 6.9f, 15.1f, 8f, 15.1f, 9.5f)
                curveTo(15.1f, 10.7f, 14.4f, 11.4f, 13.3f, 12.1f)
                curveTo(12.4f, 12.7f, 12f, 13.3f, 12f, 14.3f)
            }
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                moveTo(10.9f, 17.1f)
                arcTo(1.1f, 1.1f, 0f, false, true, 13.1f, 17.1f)
                arcTo(1.1f, 1.1f, 0f, false, true, 10.9f, 17.1f)
                close()
            }
        }.build()
    }

    /**
     * A person beside three lines: the About heading on profiles and character
     * sheets.
     *
     * The heading used to wear a quotation mark, which says "a quote is in this
     * card" rather than "this is the person's biography". A head and shoulders
     * with the text they wrote is the contact-card idea every reader knows, and
     * it cannot be confused with the post chip below it.
     */
    val ProfileBio: ImageVector by lazy {
        ImageVector.Builder(
            name = "ProfileBio",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                // Head, drawn as two half-arcs so it stays a true circle.
                moveTo(4.3f, 7.8f)
                arcTo(2.7f, 2.7f, 0f, false, true, 9.7f, 7.8f)
                arcTo(2.7f, 2.7f, 0f, false, true, 4.3f, 7.8f)
                close()
                // Shoulders.
                moveTo(2.8f, 19f)
                curveTo(2.8f, 15.2f, 4.6f, 13.4f, 7f, 13.4f)
                curveTo(9.4f, 13.4f, 11.2f, 15.2f, 11.2f, 19f)
                close()
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(13.6f, 8.4f)
                lineTo(21.2f, 8.4f)
                moveTo(13.6f, 12f)
                lineTo(21.2f, 12f)
                moveTo(13.6f, 15.6f)
                lineTo(18.4f, 15.6f)
            }
        }.build()
    }

    /**
     * A lined page, for the "Post" chip on profile text activity.
     *
     * The chip shared the About heading's quotation mark, so a text post wore
     * the biography symbol. A page with written lines is what the card actually
     * is, and the shorter last line makes it read as prose rather than a menu.
     */
    val TextPost: ImageVector by lazy {
        ImageVector.Builder(
            name = "TextPost",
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
                // Rounded page outline.
                moveTo(6.5f, 3.5f)
                horizontalLineTo(17.5f)
                curveTo(18.9f, 3.5f, 20f, 4.6f, 20f, 6f)
                verticalLineTo(18f)
                curveTo(20f, 19.4f, 18.9f, 20.5f, 17.5f, 20.5f)
                horizontalLineTo(6.5f)
                curveTo(5.1f, 20.5f, 4f, 19.4f, 4f, 18f)
                verticalLineTo(6f)
                curveTo(4f, 4.6f, 5.1f, 3.5f, 6.5f, 3.5f)
                close()
                // Three lines of text, last one shorter.
                moveTo(8f, 8.5f)
                lineTo(16f, 8.5f)
                moveTo(8f, 12f)
                lineTo(16f, 12f)
                moveTo(8f, 15.5f)
                lineTo(13.2f, 15.5f)
            }
        }.build()
    }

    /**
     * An arrow leaving a tray: the export action for backups, tier boards,
     * Wrap-Up and posters.
     *
     * It used to be Material's Image glyph, which means "a photo is here". Eight
     * of the export controls hand over a JSON backup, a tier list or a Wrap-Up,
     * so the picture disagreed with the label on most of its call sites. An arrow
     * out of a tray is the generic export idea and pairs with the app's Download
     * glyph (the same tray, arrow pointing in) as its opposite.
     */
    val ExportAction: ImageVector by lazy {
        ImageVector.Builder(
            name = "ExportAction",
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
                // Open tray.
                moveTo(4f, 14.5f)
                verticalLineTo(18.5f)
                curveTo(4f, 19.4f, 4.6f, 20f, 5.5f, 20f)
                horizontalLineTo(18.5f)
                curveTo(19.4f, 20f, 20f, 19.4f, 20f, 18.5f)
                verticalLineTo(14.5f)
                // Arrow lifting out.
                moveTo(12f, 15.6f)
                verticalLineTo(4f)
                moveTo(7.8f, 8.2f)
                lineTo(12f, 4f)
                lineTo(16.2f, 8.2f)
            }
        }.build()
    }
}
