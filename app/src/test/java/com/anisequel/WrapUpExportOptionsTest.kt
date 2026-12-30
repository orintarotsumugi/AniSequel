package com.anisequel

import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.graphics.Color
import com.anisequel.ui.screens.profile.DEFAULT_WRAP_UP_SECTION_ORDER
import com.anisequel.ui.screens.profile.WrapUpExportOptions
import com.anisequel.ui.screens.profile.WrapUpExportOptionsSaver
import com.anisequel.ui.screens.profile.WrapUpExportResolution
import com.anisequel.ui.screens.profile.WrapUpExportSection
import com.anisequel.ui.screens.profile.moveSection
import com.anisequel.ui.screens.profile.parseWrapUpHexColor
import com.anisequel.ui.screens.profile.withCustomAccent
import com.anisequel.ui.screens.profile.withCustomBackground
import com.anisequel.ui.screens.profile.withCustomText
import com.anisequel.ui.screens.profile.withFooter
import com.anisequel.ui.screens.profile.withHeader
import com.anisequel.ui.screens.profile.withHero
import com.anisequel.ui.screens.profile.withResolution
import com.anisequel.ui.screens.profile.withSection
import com.anisequel.ui.screens.profile.withTitleCovers
import com.anisequel.ui.screens.profile.withTopRatedCovers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Custom hex colours and section order for the Wrap-Up export studio. */
class WrapUpExportOptionsTest {
    @Test
    fun `export custom colours and section order survive saver and reject malformed hex`() {
        val defaults = WrapUpExportOptions()
        val base = defaults.palette
        assertEquals(Color(0xFFFF7A59), parseWrapUpHexColor("#FF7A59"))
        assertEquals(Color(0x80FF7A59), parseWrapUpHexColor("#80FF7A59"))
        assertEquals(null, parseWrapUpHexColor(""))
        assertEquals(null, parseWrapUpHexColor("#12345"))
        assertEquals(null, parseWrapUpHexColor("#GGGGGG"))

        val custom = defaults
            .withCustomBackground("#102030")
            .withCustomAccent("#FF7A59")
            .withCustomText("#F0F0F0")
        assertEquals(Color(0xFF102030), custom.palette.backgroundTop)
        assertEquals(Color(0xFF102030), custom.palette.backgroundBottom)
        assertEquals(Color(0xFFFF7A59), custom.palette.accent)
        assertEquals(Color(0xFFF0F0F0), custom.palette.onSurface)
        assertEquals(base.muted, custom.palette.muted)
        assertEquals(base.accent, custom.withCustomAccent("#BAD").palette.accent)

        val moved = defaults.moveSection(WrapUpExportSection.TITLES, -1)
        assertEquals(
            listOf(
                WrapUpExportSection.STATS,
                WrapUpExportSection.SPOTLIGHTS,
                WrapUpExportSection.COVERS,
                WrapUpExportSection.TITLES,
                WrapUpExportSection.RHYTHM,
                WrapUpExportSection.TOP_RATED,
                WrapUpExportSection.STUDIOS,
                WrapUpExportSection.BREAKDOWNS
            ),
            moved.orderedSections
        )
        assertEquals(moved, moved.moveSection(moved.orderedSections.first(), -1))
        assertEquals(moved, moved.moveSection(WrapUpExportSection.HIGHLIGHTS, 1))
        assertFalse(moved.orderedSections.contains(WrapUpExportSection.HIGHLIGHTS))

        val toggled = moved
            .withHeader(false)
            .withHero(false)
            .withFooter(false)
            .withSection(WrapUpExportSection.COVERS, false)
            .withResolution(WrapUpExportResolution.UHD_4K)
            .withTitleCovers(false)
            .withTopRatedCovers(false)
        val scope = SaverScope { true }
        val saved = with(WrapUpExportOptionsSaver) { with(scope) { save(toggled) } } as List<*>
        assertEquals(26, saved.size)
        assertEquals(toggled, WrapUpExportOptionsSaver.restore(saved))

        val legacy = WrapUpExportOptionsSaver.restore(
            listOf(
                "MIDNIGHT", "false", "true", "true", "true", "true",
                "SQUARE", "LIGHT", "GRADIENT", "0.5", "old caption",
                "OCEAN", "false", "false", "false"
            )
        )!!
        assertTrue(legacy.showCovers)
        assertTrue(legacy.showHeader)
        assertTrue(legacy.showHero)
        assertTrue(legacy.showFooter)
        assertEquals("", legacy.customBackground)
        assertEquals("", legacy.customAccent)
        assertEquals("", legacy.customText)
        assertEquals(DEFAULT_WRAP_UP_SECTION_ORDER, legacy.orderedSections)
        assertFalse(legacy.showRhythm)
        assertFalse(legacy.showTopRated)
        assertFalse(legacy.showStudios)
    }
}
