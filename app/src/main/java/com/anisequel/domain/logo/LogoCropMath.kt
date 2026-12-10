package com.anisequel.domain.logo

object LogoCropMath {

    fun coverScale(imageWidth: Int, imageHeight: Int, containerPx: Float): Float {
        if (imageWidth <= 0 || imageHeight <= 0 || containerPx <= 0f) return 1f
        return maxOf(containerPx / imageWidth, containerPx / imageHeight)
    }

    data class CropTransform(val scale: Float, val tx: Float, val ty: Float)

    /**
     * One pinch/pan step: zoom around the gesture centroid, pan by the same
     * delta, then clamp so the image still covers the square. Zoom is held
     * between the cover scale and four times it.
     */
    fun transform(
        scale: Float,
        baseScale: Float,
        zoom: Float,
        centroidX: Float,
        centroidY: Float,
        panX: Float,
        panY: Float,
        tx: Float,
        ty: Float,
        imageWidth: Int,
        imageHeight: Int,
        containerPx: Float
    ): CropTransform {
        val newScale = (scale * zoom).coerceIn(baseScale, baseScale * 4f)
        val factor = newScale / scale
        val clamped = clampTranslation(
            centroidX - (centroidX - tx) * factor + panX,
            centroidY - (centroidY - ty) * factor + panY,
            imageWidth * newScale,
            imageHeight * newScale,
            containerPx
        )
        return CropTransform(newScale, clamped.first, clamped.second)
    }

    fun clampTranslation(
        tx: Float,
        ty: Float,
        scaledWidth: Float,
        scaledHeight: Float,
        containerPx: Float
    ): Pair<Float, Float> {
        val minX = minOf(0f, containerPx - scaledWidth)
        val minY = minOf(0f, containerPx - scaledHeight)
        return tx.coerceIn(minX, 0f) to ty.coerceIn(minY, 0f)
    }
}
