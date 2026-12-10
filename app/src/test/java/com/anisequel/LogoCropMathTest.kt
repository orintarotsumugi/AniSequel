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
}
