package com.anisequel

import androidx.compose.ui.graphics.Color
import com.anisequel.ui.components.novamarkdown.parseNovaProfileAccent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The profile highlight parser is a whitelist, not a CSS parser: only AniList's
 * named colours and valid CSS hex lengths become a [Color], and everything else
 * keeps the app's theme primary.
 */
class NovaProfileAccentTest {

    @Test
    fun `named anilist highlight colours resolve to dantotsu's palette`() {
        assertEquals(Color(0xFF3DB4F2), parseNovaProfileAccent("blue"))
        assertEquals(Color(0xFFC063FF), parseNovaProfileAccent(" Purple "))
        assertEquals(Color(0xFFFC9DD6), parseNovaProfileAccent("pink"))
        assertEquals(Color(0xFFEF881A), parseNovaProfileAccent("orange"))
        assertEquals(Color(0xFFE13333), parseNovaProfileAccent("red"))
        assertEquals(Color(0xFF4CCA51), parseNovaProfileAccent("green"))
        assertEquals(Color(0xFF677B94), parseNovaProfileAccent("gray"))
    }

    @Test
    fun `hex accents accept css lengths and convert rgba to argb`() {
        assertEquals(Color(0xFF112233), parseNovaProfileAccent("#123"))
        assertEquals(Color(0xFF112233), parseNovaProfileAccent("#112233"))
        assertEquals(Color(0x88112233), parseNovaProfileAccent("#1238"))
        assertEquals(Color(0x80112233), parseNovaProfileAccent("#11223380"))
    }

    @Test
    fun `missing unknown and malformed accents keep the theme default`() {
        assertNull(parseNovaProfileAccent(null))
        assertNull(parseNovaProfileAccent(""))
        assertNull(parseNovaProfileAccent("not-a-colour"))
        assertNull(parseNovaProfileAccent("#12345"))
        assertNull(parseNovaProfileAccent("#1234567"))
        assertNull(parseNovaProfileAccent("#GGGGGG"))
        assertNull(parseNovaProfileAccent("purple; color:red"))
    }
}
