package com.anisequel

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.anisequel.domain.color.Hct
import com.anisequel.ui.theme.applyCanvasColour
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The picked canvas has to be a whole scheme, not a background painted under
 * the old one. The roles that sit on top of it must keep their contrast on the
 * surface they are actually drawn over, and the elevation tint has to belong
 * to the canvas rather than to the accent that was active before it.
 */
class CanvasColourTest {

    private val canvases = listOf(
        Color(0xFF123024),
        Color(0xFF2B1C3D),
        Color(0xFFE9E2D5),
        Color(0xFF0A0F1E)
    )

    @Test
    fun `onSurfaceVariant keeps AA against surfaceVariant`() {
        canvases.forEach { canvas ->
            listOf(lightColorScheme(), darkColorScheme()).forEach { base ->
                val scheme = applyCanvasColour(base, canvas)
                val contrast = contrast(scheme.onSurfaceVariant, scheme.surfaceVariant)
                assertTrue(
                    "canvas ${hex(canvas)}: onSurfaceVariant only reached $contrast:1 " +
                        "against surfaceVariant, the surface it is printed on",
                    contrast >= 4.5f
                )
            }
        }
    }

    @Test
    fun `outline stays visible on the elevated surfaces`() {
        canvases.forEach { canvas ->
            listOf(lightColorScheme(), darkColorScheme()).forEach { base ->
                val scheme = applyCanvasColour(base, canvas)
                val contrast = contrast(scheme.outline, scheme.surfaceContainer)
                assertTrue(
                    "canvas ${hex(canvas)}: outline only reached $contrast:1 " +
                        "against the card surface",
                    contrast >= 3.0f
                )
            }
        }
    }

    @Test
    fun `the elevation tint follows the picked canvas`() {
        canvases.forEach { canvas ->
            val scheme = applyCanvasColour(lightColorScheme(), canvas)
            val canvasHue = Hct.fromInt(canvas.toArgb()).hue
            val tintHue = Hct.fromInt(scheme.surfaceTint.toArgb()).hue
            assertTrue(
                "surfaceTint hue $tintHue does not belong to canvas hue $canvasHue",
                angularDistance(canvasHue, tintHue) < 12.0
            )
        }
    }

    /**
     * A mid-tone canvas: the ramp must stay on its text's side of the crossover.
     *
     * `onSurface` is pure white or black chosen against the bare canvas, and
     * the container ramp walks eighteen tones from it. At canvas tone 45 the
     * white text that clears 4.5:1 on the canvas measured 2.88:1 on
     * `surfaceContainerHighest`; at tone 65 the black text measured 4.21:1.
     * The ramp is now clamped to the band where the chosen ink still passes
     * (tone <= 48 for white text, >= 49 for black), flattening at the far end
     * instead of crossing into illegibility.
     */
    @Test
    fun `a mid-tone canvas keeps its text legible on every container`() {
        for (hue in 0 until 360 step 45) {
            for (tone in listOf(45, 55, 65)) {
                val canvas = Color(Hct.from(hue.toDouble(), 60.0, tone.toDouble()).argb)
                listOf(lightColorScheme(), darkColorScheme()).forEach { base ->
                    val scheme = applyCanvasColour(base, canvas)
                    fun check(name: String, fg: Color, bg: Color, floor: Float) {
                        val ratio = contrast(fg, bg)
                        assertTrue(
                            "hue=$hue canvasTone=$tone $name %.2f < %.1f".format(ratio, floor),
                            ratio >= floor
                        )
                    }
                    check("onSurface/surface", scheme.onSurface, scheme.surface, 4.5f)
                    check("onSurface/container", scheme.onSurface, scheme.surfaceContainer, 4.5f)
                    check("onSurface/containerHighest", scheme.onSurface, scheme.surfaceContainerHighest, 4.5f)
                    check("onSurface/surfaceVariant", scheme.onSurface, scheme.surfaceVariant, 4.5f)
                    check("onSurface/surfaceDim", scheme.onSurface, scheme.surfaceDim, 4.5f)
                    check("onSurface/surfaceBright", scheme.onSurface, scheme.surfaceBright, 4.5f)
                    check("onSurfaceVariant/surfaceVariant", scheme.onSurfaceVariant, scheme.surfaceVariant, 4.5f)
                    check("outline/containerHighest", scheme.outline, scheme.surfaceContainerHighest, 3.0f)
                    check("outline/container", scheme.outline, scheme.surfaceContainer, 3.0f)
                }
            }
        }
    }

    /**
     * A genuinely neutral pick stays neutral: no blue-grey variant surfaces
     * sampled from CAM16's hue for a grey (209 degrees, chroma ~1.9-2.9 for
     * sRGB neutrals). Variant channels must be exact greys.
     */
    @Test
    fun `a neutral canvas gets a neutral variant ramp`() {
        listOf(Color(0xFF808080), Color(0xFFFFFFFF), Color(0xFF000000.toInt())).forEach { canvas ->
            val scheme = applyCanvasColour(lightColorScheme(), canvas)
            listOf(scheme.surfaceVariant, scheme.outlineVariant, scheme.onSurfaceVariant)
                .forEach { role ->
                    assertTrue(
                        "neutral canvas $canvas variant role $role is tinted " +
                            "(r=${role.red}, g=${role.green}, b=${role.blue})",
                        role.red == role.green && role.green == role.blue
                    )
                }
        }
    }

    /**
     * A translucent pick is made opaque before it becomes the page: the stored
     * hex keeps its alpha in `ArgbHex` by design, and a half-alpha background
     * over the window black measured every contrast in this file against the
     * wrong surface.
     */
    @Test
    fun `a translucent canvas is applied opaque`() {
        val translucent = Color(0x80112233)
        val scheme = applyCanvasColour(lightColorScheme(), translucent)
        assertEquals(1f, scheme.background.alpha, 0.0001f)
        assertEquals(1f, scheme.surface.alpha, 0.0001f)
        val opaque = applyCanvasColour(lightColorScheme(), Color(0xFF112233))
        assertEquals(opaque.background, scheme.background)
        assertEquals(opaque.surfaceContainer, scheme.surfaceContainer)
        assertEquals(opaque.onSurface, scheme.onSurface)
        assertEquals(opaque.outline, scheme.outline)
    }

    @Test
    fun `a null canvas leaves the scheme untouched`() {
        val base = lightColorScheme()
        assertEquals(base, applyCanvasColour(base, null))
    }

    private fun contrast(a: Color, b: Color): Float {
        val first = a.luminance()
        val second = b.luminance()
        return (maxOf(first, second) + 0.05f) / (minOf(first, second) + 0.05f)
    }

    private fun hex(color: Color) = String.format(java.util.Locale.ROOT, "#%06X", color.toArgb() and 0xFFFFFF)

    private fun angularDistance(a: Double, b: Double): Double {
        val raw = kotlin.math.abs(a - b) % 360.0
        return if (raw > 180.0) 360.0 - raw else raw
    }
}
