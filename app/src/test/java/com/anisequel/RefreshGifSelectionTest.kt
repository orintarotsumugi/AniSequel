package com.anisequel

import com.anisequel.data.repository.CustomRefreshGifStore
import com.anisequel.domain.ui.RefreshAnimationStyle
import com.anisequel.domain.ui.RefreshGifScale
import com.anisequel.domain.ui.RefreshGifSelection
import com.anisequel.domain.ui.bundledGifLabel
import com.anisequel.domain.ui.shouldPlayCustomGif
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun `the pre-rename Wagri spelling still decodes onto the Waguri asset`() {
        // The bundled figure shipped as wagri.gif and was renamed to
        // waguri.gif; a pick stored under the old name must keep playing
        // the same figure, not fall back to the morph.
        assertEquals(
            RefreshGifSelection.Asset("waguri.gif"),
            RefreshGifSelection.decode("asset:wagri.gif")
        )
        assertEquals(
            RefreshGifSelection.Asset("waguri.gif"),
            RefreshGifSelection.decode("asset:WAGRI.GIF")
        )
        // And the new spelling round-trips as itself.
        assertEquals(
            RefreshGifSelection.Asset("waguri.gif"),
            RefreshGifSelection.decode(RefreshGifSelection.encode(RefreshGifSelection.Asset("waguri.gif")))
        )
        // A neighbouring name is not the legacy figure and stays untouched.
        assertEquals(
            RefreshGifSelection.Asset("wagri-spin.gif"),
            RefreshGifSelection.decode("asset:wagri-spin.gif")
        )
    }

    @Test
    fun `morph is the default refresh style and the unknown-value fallback`() {
        assertEquals(RefreshAnimationStyle.MORPH, RefreshAnimationStyle.DEFAULT)
        assertEquals(RefreshAnimationStyle.MORPH, RefreshAnimationStyle.fromStorage(null))
        assertEquals(RefreshAnimationStyle.MORPH, RefreshAnimationStyle.fromStorage(""))
        assertEquals(RefreshAnimationStyle.MORPH, RefreshAnimationStyle.fromStorage("from_the_future"))
    }

    @Test
    fun `unknown and absent storage decode to no selection`() {
        assertNull(RefreshGifSelection.decode(null))
        assertNull(RefreshGifSelection.decode(""))
        assertNull(RefreshGifSelection.decode("asset:"))
        assertNull(RefreshGifSelection.decode("custom_gif"))
    }

    @Test
    fun `the GIF plays only with a selection, in the foreground, and motion on`() {
        val chosen = RefreshGifSelection.Imported
        // The happy path.
        assertTrue(shouldPlayCustomGif(chosen, resumed = true, instantMotion = false))
        assertTrue(
            shouldPlayCustomGif(
                RefreshGifSelection.Asset("cat.gif"), resumed = true, instantMotion = false
            )
        )
        // Every fallback: each "no" is the still morph figure, never a
        // broken image slot in the pill.
        assertFalse(shouldPlayCustomGif(null, resumed = true, instantMotion = false))
        assertFalse(shouldPlayCustomGif(chosen, resumed = false, instantMotion = false))
        assertFalse(shouldPlayCustomGif(chosen, resumed = true, instantMotion = true))
        assertFalse(shouldPlayCustomGif(null, resumed = false, instantMotion = true))
    }

    @Test
    fun `bundled GIF labels are the friendly form of the file name`() {
        assertEquals("Cat spin", bundledGifLabel("cat-spin.gif"))
        // The two bundled figures shipped in pull_refresh_gifs/.
        assertEquals("Waguri", bundledGifLabel("waguri.gif"))
        assertEquals("Rintaro", bundledGifLabel("rintaro.gif"))
        assertEquals("My cat", bundledGifLabel("my_cat.gif"))
        assertEquals("Cat", bundledGifLabel("cat"))
        // A name that is only separators still labels the row.
        assertEquals("___.gif", bundledGifLabel("___.gif"))
        assertEquals("", bundledGifLabel(""))
    }

    @Test
    fun `only real GIF signatures pass the import header check`() {
        assertTrue(CustomRefreshGifStore.hasGifHeader("GIF89a".toByteArray(Charsets.US_ASCII)))
        assertTrue(CustomRefreshGifStore.hasGifHeader("GIF87a".toByteArray(Charsets.US_ASCII)))
        // A renamed PNG, a text file and a truncated header are all refused
        // before the bitmap decoder is ever asked.
        assertFalse(
            CustomRefreshGifStore.hasGifHeader(
                byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A)
            )
        )
        assertFalse(CustomRefreshGifStore.hasGifHeader("hello!".toByteArray(Charsets.US_ASCII)))
        assertFalse(CustomRefreshGifStore.hasGifHeader("GIF89".toByteArray(Charsets.US_ASCII)))
        assertFalse(CustomRefreshGifStore.hasGifHeader(ByteArray(0)))
    }

    @Test
    fun `scale is clamped to the sizes the pill can hold`() {
        assertEquals(RefreshGifScale.DEFAULT, RefreshGifScale.clamp(Float.NaN), 0.001f)
        assertEquals(RefreshGifScale.MIN, RefreshGifScale.clamp(0f), 0.001f)
        assertEquals(RefreshGifScale.MAX, RefreshGifScale.clamp(2f), 0.001f)
        assertEquals(0.75f, RefreshGifScale.clamp(0.75f), 0.001f)
    }
}
