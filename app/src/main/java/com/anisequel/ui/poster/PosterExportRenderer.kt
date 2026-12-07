package com.anisequel.ui.poster

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.anisequel.domain.poster.PosterOutputSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Renders the poster at the output size, not at the size of the preview.
 *
 * ## Why a second `TextMeasurer`
 *
 * The preview measures in poster units on a canvas that is then scaled to fit the
 * phone. This one measures in real output pixels. Sharing the preview's measurer
 * would mean sharing its density and font scale, and a 4K export would draw
 * text the size it looked on a 1080-wide screen. The text measurer is cheap; the
 * picture is not.
 *
 * ## Why `CanvasDrawScope` rather than an Android `Canvas` renderer
 *
 * The preview already draws the poster with Compose's `DrawScope`. Reimplementing
 * every gradient, chip and wrap in `android.graphics` would be a second renderer
 * that could disagree with the preview on the one thing a reader checks: whether
 * the file looks like what they saw. `CanvasDrawScope` takes the same draw calls
 * into a bitmap.
 */
internal fun createPosterTextMeasurer(context: Context): TextMeasurer = TextMeasurer(
    defaultFontFamilyResolver = createFontFamilyResolver(context.applicationContext),
    defaultDensity = Density(1f, 1f),
    defaultLayoutDirection = LayoutDirection.Ltr,
    cacheSize = 64
)

internal suspend fun renderPosterBitmap(
    context: Context,
    model: PosterRenderModel,
    artwork: PosterArtwork,
    outputSize: PosterOutputSize
): Bitmap = withContext(Dispatchers.Default) {
    val width = outputSize.width
    val height = outputSize.height
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = androidx.compose.ui.graphics.Canvas(bitmap.asImageBitmap())
    val typography = PosterTypography(
        measurer = createPosterTextMeasurer(context),
        theme = model.design.theme,
        scale = model.design.textScale,
        displayScale = model.design.displayScale
    )
    CanvasDrawScope().draw(
        density = Density(1f, 1f),
        layoutDirection = LayoutDirection.Ltr,
        canvas = canvas,
        size = Size(width.toFloat(), height.toFloat())
    ) {
        drawPoster(
            model = model,
            artwork = artwork,
            typography = typography,
            width = width.toFloat(),
            height = height.toFloat()
        )
    }
    bitmap
}
