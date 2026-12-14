package com.anisequel

import com.anisequel.ui.components.refresh.cookieChipPose
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Where the cookie's three chips are while the cookie is still growing.
 *
 * ## The regression this pins
 *
 * A pull grows the figure from nothing to its seated scale, and the chips were
 * placed in *canvas* units: at the moment the first chip reached full size the
 * cookie was about a third of its radius, so the chip - and the two that
 * followed - sat out in the empty canvas around and beside the cookie instead
 * of on it. It read as three dark dots orbiting a small cookie for the first
 * third of every pull.
 *
 * The checks are ratios, so they hold whatever scale the renderer chose for the
 * style: the chips are carried by the same transform the silhouette is, and a
 * chip that is drawn at the canvas scale while the body is not fails the first
 * assertion immediately. The arrival rule is asserted too, because the fix is a
 * scale and the staggered arrival is the other half of what the drawing
 * promises ("they appear one after another as the cookie arrives").
 */
class RefreshCookieChipsTest {

    /** The figure's canvas, as the renderer hands it over. */
    private val canvas = 36f

    /**
     * The silhouette is written at 0.94 of the canvas (`writeSilhouette`'s
     * `scaleFraction`), so this is its radius before the style's own scale.
     */
    private val silhouetteFraction = 0.94f

    /** Every chip that is on the cookie has to fit inside it, at every pull. */
    @Test
    fun `no chip is drawn outside the cookie it belongs to`() {
        var step = 1
        while (step <= 40) {
            val seat = step / 40f
            val bodyScale = 0.92f * seat
            val silhouetteRadius = silhouetteFraction * canvas / 2f * bodyScale
            for (index in 0..2) {
                val chip = cookieChipPose(
                    index = index,
                    seated = seat,
                    bodyScale = bodyScale,
                    canvasRadius = canvas
                ) ?: continue
                val reach = hypot(chip.offsetX, chip.offsetY) + chip.radius
                assertTrue(
                    "chip $index reaches $reach, past the cookie's $silhouetteRadius " +
                        "at seat $seat",
                    reach <= silhouetteRadius
                )
            }
            step++
        }
    }

    /** One chip arrives per third of the pull, and none arrives before the pull. */
    @Test
    fun `the chips arrive one after another with the pull`() {
        fun chip(index: Int, seat: Float) = cookieChipPose(
            index = index,
            seated = seat,
            bodyScale = 0.92f * seat,
            canvasRadius = canvas
        )

        assertNull("nothing is drawn before the figure exists", chip(0, 0f))
        assertNotNull("the first chip arrives with the first third", chip(0, 0.3f))
        assertNull("the second has not arrived yet", chip(1, 0.3f))
        assertNull("nor the third", chip(2, 0.3f))
        assertNotNull("the second arrives in the second third", chip(1, 0.6f))
        assertNull("the third still has not", chip(2, 0.6f))
        assertNotNull("and the third is there at the line", chip(2, 1f))
    }

    /** At the line all three are full size - the third used to stop short. */
    @Test
    fun `every chip is full size at the line`() {
        val seated = (0..2).map {
            cookieChipPose(
                index = it,
                seated = 1f,
                bodyScale = 0.92f,
                canvasRadius = canvas
            )
        }
        seated.forEach { assertNotNull("the line is where all three are shown", it) }
        val radii = seated.map { it!!.radius }
        assertEquals(
            "the three chips are one size at the line",
            radii.first(),
            radii.last(),
            0f
        )
        assertTrue("and that size is not nothing", radii.first() > 0f)
    }

    /** An index the cookie does not have is nothing to draw, not a crash. */
    @Test
    fun `an unknown chip index draws nothing`() {
        assertNull(
            cookieChipPose(index = 3, seated = 1f, bodyScale = 0.92f, canvasRadius = canvas)
        )
    }
}
