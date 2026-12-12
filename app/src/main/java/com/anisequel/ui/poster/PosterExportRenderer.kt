package com.anisequel.ui.poster

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.anisequel.domain.poster.PosterOutputSize
import com.anisequel.ui.poster.render.PosterComposition
import com.anisequel.ui.poster.render.PosterPlanner
import com.anisequel.ui.poster.render.drawPoster
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Renders the poster at the output size, from the same plan the preview drew.
 *
 * ## Why not a screen capture
 *
 * A screenshot of the preview is the size of the phone and carries the reader's
 * display scale. The poster is a designed document: a 4K export has to be a 4K
 * design, not a 400dp picture scaled up. The plan is resolution-independent - it is
 * in design units - so the exporter only has to say how many pixels a unit is.
 *
 * ## Why `CanvasDrawScope`
 *
 * The preview already draws the plan with Compose's `DrawScope`. Reimplementing the
 * gradients, the chips and the placeholder in `android.graphics` would be a second
 * renderer free to disagree with the preview about the one thing the reader checks:
 * whether the file looks like what they saw. `CanvasDrawScope` takes the same draw
 * calls into a bitmap.
 *
 * ## Why the density is 1:1
 *
 * The plan already carries every margin and font size. Letting the device's font
 * scale in would draw a 4K poster at the size its owner had set the app to, and two
 * readers exporting the same title would not get the same file.
 */
internal suspend fun renderPosterBitmap(
    context: android.content.Context,
    composition: PosterComposition,
    outputSize: PosterOutputSize
): Bitmap = withContext(Dispatchers.Default) {
    val width = outputSize.width
    val height = outputSize.height
    // Planned in canonical design units at the output's ratio, then scaled by
    // the renderer - never planned at output pixels. Half the layout's sizes
    // are absolute design units (a 23-unit note, a 10-unit gap), so planning at
    // 3840 wide would have kept them 23 and 10 while every fractional size
    // quadrupled: a different, broken composition in a 4K file.
    val plan = PosterPlanner(composition).plan(
        PosterPlanner.CANONICAL_WIDTH,
        PosterPlanner.CANONICAL_WIDTH * height.toFloat() / width.toFloat()
    )
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    try {
        val canvas = androidx.compose.ui.graphics.Canvas(bitmap.asImageBitmap())
        CanvasDrawScope().draw(
            density = Density(1f, 1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = canvas,
            size = Size(width.toFloat(), height.toFloat())
        ) {
            drawPoster(plan)
        }
    } catch (failure: Throwable) {
        // Ownership only passes to the caller on success (it recycles after
        // delivery). A failed or cancelled render - a 4K bitmap is exactly the
        // allocation a cancellation lands on - must not leak its 50 MB.
        bitmap.recycle()
        throw failure
    }
    bitmap
}
