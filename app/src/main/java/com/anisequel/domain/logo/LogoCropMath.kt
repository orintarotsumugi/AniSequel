package com.anisequel.domain.logo

object LogoCropMath {

    fun coverScale(imageWidth: Int, imageHeight: Int, containerPx: Float): Float {
        if (imageWidth <= 0 || imageHeight <= 0 || containerPx <= 0f) return 1f
        return maxOf(containerPx / imageWidth, containerPx / imageHeight)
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
