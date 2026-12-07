package com.anisequel.ui.poster

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.anisequel.domain.poster.PosterTheme

/** The typefaces a theme sets its poster in. */
internal data class PosterTypefaces(
    val display: FontFamily,
    val body: FontFamily,
    val label: FontFamily,
    val displayWeight: FontWeight,
    /**
     * Label tracking as a fraction of the label's own size, not a fixed sp.
     *
     * It was a fixed sp value while the font size is multiplied per call site by
     * the poster's scale, so a label tracked at 2px in a 1080-wide preview was
     * still tracked at 2px in a 4096-wide export - where the letters were nearly
     * four times larger. The exported file then set its kicker, masthead and credit
     * lines tighter than the preview the reader approved, and a long one could
     * even wrap onto a line the preview had not used.
     */
    val labelTracking: Float
)

internal fun typefacesFor(theme: PosterTheme): PosterTypefaces = when (theme) {
    // A paper poster: one serif, set quiet.
    PosterTheme.MINIMAL -> PosterTypefaces(
        display = FontFamily.Serif,
        body = FontFamily.SansSerif,
        label = FontFamily.SansSerif,
        displayWeight = FontWeight.Normal,
        labelTracking = 0.09f
    )
    // A film poster: a tight grotesque title, a wide small-caps credit line.
    PosterTheme.CINEMATIC -> PosterTypefaces(
        display = FontFamily.SansSerif,
        body = FontFamily.SansSerif,
        label = FontFamily.SansSerif,
        displayWeight = FontWeight.Bold,
        labelTracking = 0.18f
    )
    PosterTheme.COLORFUL -> PosterTypefaces(
        display = FontFamily.SansSerif,
        body = FontFamily.SansSerif,
        label = FontFamily.SansSerif,
        displayWeight = FontWeight.Black,
        labelTracking = 0.07f
    )
    PosterTheme.MAGAZINE -> PosterTypefaces(
        display = FontFamily.Serif,
        body = FontFamily.Serif,
        label = FontFamily.SansSerif,
        displayWeight = FontWeight.Bold,
        labelTracking = 0.07f
    )
}

/**
 * The one measurement channel a poster is drawn through.
 *
 * The preview and the export lay out the *same* poster at different sizes, so
 * every text call goes through here and the only difference between the two is
 * the canvas they draw into. Styles are built by function rather than cached
 * per call site because a poster is composed once per change, not per frame.
 */
internal class PosterTypography(
    private val measurer: TextMeasurer,
    val theme: PosterTheme,
    /** Multiplies every size, so the reader's scale reaches display and body alike. */
    val scale: Float
) {
    private val faces: PosterTypefaces = typefacesFor(theme)
    fun display(sizeSp: Float): TextStyle = TextStyle(
        fontFamily = faces.display,
        fontWeight = faces.displayWeight,
        fontSize = (sizeSp * scale).sp,
        lineHeight = (sizeSp * scale * 1.06f).sp,
        color = Color.Unspecified
    )

    fun body(sizeSp: Float): TextStyle = TextStyle(
        fontFamily = faces.body,
        fontSize = (sizeSp * scale).sp,
        lineHeight = (sizeSp * scale * 1.45f).sp
    )

    fun label(sizeSp: Float): TextStyle = TextStyle(
        fontFamily = faces.label,
        fontWeight = FontWeight.SemiBold,
        fontSize = (sizeSp * scale).sp,
        // Proportional, so the export tracks like the preview (see [PosterTypefaces]).
        letterSpacing = (sizeSp * scale * faces.labelTracking).sp
    )

    fun italicBody(sizeSp: Float): TextStyle = body(sizeSp).copy(fontStyle = FontStyle.Italic)

    fun measure(): TextMeasurer = measurer
}

/** The artwork a poster draws, already decoded once and shared with the preview. */
internal data class PosterArtwork(
    val cover: ImageBitmap? = null,
    val banner: ImageBitmap? = null
) {
    /** The picture a full-bleed theme wants: the banner when there is one, else the cover. */
    val hero: ImageBitmap?
        get() = banner ?: cover
}
