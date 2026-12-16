package com.anisequel

import com.anisequel.domain.ui.RefreshAnimationStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The storage contract for the pull-to-refresh figure.
 *
 * The enum is persisted by [RefreshAnimationStyle.storageValue] in the theme
 * preferences, so these are the upgrade cases that matter: a value written by
 * a newer build, a hand-edited file, and a preferences file that predates the
 * key must all land on a figure instead of crashing the read - the same rule
 * every other interface enum documents.
 */
class RefreshAnimationStyleTest {

    @Test
    fun `every style round-trips through its storage value`() {
        RefreshAnimationStyle.entries.forEach { style ->
            assertEquals(style, RefreshAnimationStyle.fromStorage(style.storageValue))
        }
    }

    @Test
    fun `unknown and absent values fall back to the default`() {
        assertEquals(RefreshAnimationStyle.DEFAULT, RefreshAnimationStyle.fromStorage(null))
        assertEquals(RefreshAnimationStyle.DEFAULT, RefreshAnimationStyle.fromStorage(""))
        assertEquals(
            RefreshAnimationStyle.DEFAULT,
            RefreshAnimationStyle.fromStorage("pokeball_classic")
        )
        assertEquals(
            RefreshAnimationStyle.DEFAULT,
            RefreshAnimationStyle.fromStorage("MORPH")
        )
    }

    @Test
    fun `storage values are unique so a reinstall cannot alias two figures`() {
        val values = RefreshAnimationStyle.entries.map { it.storageValue }
        assertEquals(values.size, values.toSet().size)
    }

    @Test
    fun `the offered figures are the ones the settings page promises`() {
        assertEquals(
            listOf(
                "morph", "sunny", "cookie", "flower", "clover", "heart", "gem",
                "boom", "clamshell", "ghost", "bun", "puffy", "fan", "arch",
                "custom_gif"
            ),
            RefreshAnimationStyle.entries.map { it.storageValue }
        )
        // The morph is the default because it is the silhouette the loading
        // indicator already speaks - a fresh install changes the indicator's
        // drawing without changing its language.
        assertEquals(RefreshAnimationStyle.MORPH, RefreshAnimationStyle.DEFAULT)
        assertTrue(RefreshAnimationStyle.entries.all { it.blurb.isNotBlank() })
    }

    /**
     * The removed pixel figures must land on the default rather than crash a
     * stored preference. They were three of the offered styles, so an install
     * that had picked one still has its storage string on disk.
     */
    @Test
    fun `removed pixel figures fall back to the default`() {
        listOf("pixel_cat", "pixel_dog", "pixel_ball").forEach { removed ->
            assertEquals(
                RefreshAnimationStyle.DEFAULT,
                RefreshAnimationStyle.fromStorage(removed)
            )
        }
    }
}
