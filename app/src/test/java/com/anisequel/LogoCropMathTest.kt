package com.anisequel

import com.anisequel.domain.logo.LogoCropMath
import org.junit.Assert.assertEquals
import org.junit.Test

class LogoCropMathTest {

    @Test
    fun `cover scale fills the container on both axes`() {
        assertEquals(1f, LogoCropMath.coverScale(100, 100, 100f), 0.001f)
        assertEquals(2f, LogoCropMath.coverScale(50, 100, 100f), 0.001f)
        assertEquals(2f, LogoCropMath.coverScale(100, 50, 100f), 0.001f)
        assertEquals(0.5f, LogoCropMath.coverScale(200, 400, 100f), 0.001f)
    }

    @Test
    fun `cover scale survives degenerate input`() {
        assertEquals(1f, LogoCropMath.coverScale(0, 100, 100f), 0.001f)
        assertEquals(1f, LogoCropMath.coverScale(100, 100, 0f), 0.001f)
    }

    @Test
    fun `translation is clamped so the image always covers the container`() {
        val clamped = LogoCropMath.clampTranslation(
            tx = 50f, ty = -500f,
            scaledWidth = 200f, scaledHeight = 300f,
            containerPx = 100f
        )
        assertEquals(0f, clamped.first, 0.001f)
        assertEquals(-200f, clamped.second, 0.001f)
    }

    @Test
    fun `translation inside the covered range is kept`() {
        val clamped = LogoCropMath.clampTranslation(
            tx = -40f, ty = -60f,
            scaledWidth = 200f, scaledHeight = 300f,
            containerPx = 100f
        )
        assertEquals(-40f, clamped.first, 0.001f)
        assertEquals(-60f, clamped.second, 0.001f)
    }

    @Test
    fun `an exactly covering image cannot move`() {
        val clamped = LogoCropMath.clampTranslation(
            tx = -30f, ty = 30f,
            scaledWidth = 100f, scaledHeight = 100f,
            containerPx = 100f
        )
        assertEquals(0f, clamped.first, 0.001f)
        assertEquals(0f, clamped.second, 0.001f)
    }

    @Test
    fun `zoom is held between cover scale and four times it`() {
        val zoomedIn = LogoCropMath.transform(
            scale = 1f, baseScale = 1f, zoom = 10f,
            centroidX = 50f, centroidY = 50f, panX = 0f, panY = 0f,
            tx = 0f, ty = 0f, imageWidth = 200, imageHeight = 200, containerPx = 100f
        )
        assertEquals(4f, zoomedIn.scale, 0.001f)

        val zoomedOut = LogoCropMath.transform(
            scale = 1f, baseScale = 1f, zoom = 0.1f,
            centroidX = 50f, centroidY = 50f, panX = 0f, panY = 0f,
            tx = 0f, ty = 0f, imageWidth = 200, imageHeight = 200, containerPx = 100f
        )
        assertEquals(1f, zoomedOut.scale, 0.001f)
    }

    @Test
    fun `pinch keeps the centroid point fixed on the image`() {
        // Zooming 2x around (50, 50) with the image's origin at (0, 0): the
        // image point under the centroid must still be under it afterwards,
        // so tx = 50 - 50 * 2 = -50 (before clamping, which this range passes).
        val next = LogoCropMath.transform(
            scale = 1f, baseScale = 0.5f, zoom = 2f,
            centroidX = 50f, centroidY = 50f, panX = 0f, panY = 0f,
            tx = 0f, ty = 0f, imageWidth = 200, imageHeight = 200, containerPx = 100f
        )
        assertEquals(2f, next.scale, 0.001f)
        assertEquals(-50f, next.tx, 0.001f)
        assertEquals(-50f, next.ty, 0.001f)
    }
}
