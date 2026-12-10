package com.anisequel

import com.anisequel.domain.ui.RefreshGifScale
import com.anisequel.domain.ui.RefreshGifSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RefreshGifSelectionTest {

    @Test
    fun `selections round-trip through storage`() {
        assertEquals(
            RefreshGifSelection.Imported,
            RefreshGifSelection.decode(RefreshGifSelection.encode(RefreshGifSelection.Imported))
        )
        assertEquals(
            RefreshGifSelection.Asset("cat spin.gif"),
            RefreshGifSelection.decode(
                RefreshGifSelection.encode(RefreshGifSelection.Asset("cat spin.gif"))
            )
        )
    }

    @Test
    fun `unknown and absent storage decode to no selection`() {
        assertNull(RefreshGifSelection.decode(null))
        assertNull(RefreshGifSelection.decode(""))
        assertNull(RefreshGifSelection.decode("asset:"))
        assertNull(RefreshGifSelection.decode("custom_gif"))
    }

    @Test
    fun `scale is clamped to the sizes the pill can hold`() {
        assertEquals(RefreshGifScale.DEFAULT, RefreshGifScale.clamp(Float.NaN), 0.001f)
        assertEquals(RefreshGifScale.MIN, RefreshGifScale.clamp(0f), 0.001f)
        assertEquals(RefreshGifScale.MAX, RefreshGifScale.clamp(2f), 0.001f)
        assertEquals(0.75f, RefreshGifScale.clamp(0.75f), 0.001f)
    }
}
