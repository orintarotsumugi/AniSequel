package com.anisequel

import com.anisequel.data.network.GraphQLQueries
import com.anisequel.ui.components.cards.formatOwnerRating
import com.anisequel.ui.components.detail.ScoreFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The library's personal rating now prints the owner's own scale.
 *
 * AniList's list query normalises every score to POINT_100. The editor already
 * knew the account's format, so it said 8/10; the grid printed the normalised 80
 * and the card added a percent sign, which made a ten-point score look like an
 * eighty-percent community average. These are the five scales AniList exposes,
 * including the decimal one, whose 8.5 must not be rounded to 9 on the way out.
 */
class LibraryRatingDisplayTest {

    @Test
    fun `a ten-point score keeps its denominator`() {
        assertEquals("8/10", formatOwnerRating(80.0, ScoreFormat.POINT_10))
    }

    @Test
    fun `a hundred-point score says it is out of a hundred`() {
        assertEquals("80/100", formatOwnerRating(80.0, ScoreFormat.POINT_100))
    }

    @Test
    fun `a decimal ten-point score keeps its half`() {
        assertEquals("8.5/10", formatOwnerRating(85.0, ScoreFormat.POINT_10_DECIMAL))
    }

    @Test
    fun `five stars and three smileys use their own denominators`() {
        assertEquals("4/5", formatOwnerRating(80.0, ScoreFormat.POINT_5))
        assertEquals("2/3", formatOwnerRating(67.0, ScoreFormat.POINT_3))
    }

    @Test
    fun `a perfect score does not overflow its scale`() {
        assertEquals("10/10", formatOwnerRating(100.0, ScoreFormat.POINT_10))
        assertEquals("5/5", formatOwnerRating(100.0, ScoreFormat.POINT_5))
        assertEquals("3/3", formatOwnerRating(100.0, ScoreFormat.POINT_3))
    }

    @Test
    fun `an unknown format prints the only denominator that is known`() {
        assertEquals("80/100", formatOwnerRating(80.0, null))
    }

    @Test
    fun `both profile documents carry the scale the cards need`() {
        // Without the field the cards fall back to /100, which is still true but
        // loses the distinction the reader came for. The viewer document feeds the
        // reader's own Library and the profile document feeds a borrowed grid.
        assertTrue(GraphQLQueries.GET_VIEWER.contains("mediaListOptions { scoreFormat }"))
        assertTrue(GraphQLQueries.GET_USER_OVERVIEW.contains("mediaListOptions { scoreFormat }"))
    }
}