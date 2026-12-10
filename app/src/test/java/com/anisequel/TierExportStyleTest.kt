package com.anisequel

import com.anisequel.domain.tier.TIER_LABEL_INK_DARK
import com.anisequel.domain.tier.TIER_LABEL_INK_LIGHT
import com.anisequel.domain.tier.TierDefinition
import com.anisequel.domain.tier.TierExportBackgrounds
import com.anisequel.domain.tier.TierExportRowPreset
import com.anisequel.domain.tier.TierExportTheme
import com.anisequel.domain.tier.TierListSvg
import com.anisequel.domain.tier.applyTierExportRowPreset
import com.anisequel.domain.tier.palette
import com.anisequel.ui.screens.tier.TIER_TRAY_COLLAPSED_HEIGHT
import com.anisequel.ui.screens.tier.TIER_TRAY_HEADER_HEIGHT
import com.anisequel.ui.screens.tier.TIER_TRAY_HEIGHT
import com.anisequel.ui.screens.tier.TierExportStyleOptions
import com.anisequel.ui.screens.tier.TierTrayHeaderAction
import com.anisequel.ui.screens.tier.trayHeaderAction
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the export styling the way the poster studio guards its themes: the
 * default dress is the palette the PNG exporter always drew (so offering a
 * choice restyles nobody who does not choose), every theme keeps the tier ink
 * per-row, a picked paper re-derives its inks instead of inheriting the theme's,
 * and a row preset recolours without renaming or re-banding the reader's tiers.
 */
class TierExportStyleTest {

    @Test
    fun `the default theme is the palette the exporter always drew`() {
        val legacy = TierListSvg.Palette()
        val expected = TierExportTheme.ANISEQUEL_DARK.palette
        assertEquals(legacy.background, expected.background)
        assertEquals(legacy.headingText, expected.headingText)
        assertEquals(legacy.subheadingText, expected.subheadingText)
        assertEquals(legacy.captionText, expected.captionText)
        assertEquals(legacy.tileFill, expected.tileFill)
        assertEquals(legacy.tileStroke, expected.tileStroke)
        assertEquals(legacy.labelText, expected.labelText)
    }

    @Test
    fun `no theme pins the tier ink - it stays chosen per row`() {
        TierExportTheme.entries.forEach { theme ->
            assertNull(theme.name, theme.palette.labelText)
            assertNull(theme.name, theme.palette(0xFFFFFFFF).labelText)
            assertNull(theme.name, theme.palette(0xFF000000).labelText)
        }
    }

    @Test
    fun `a picked light paper gets dark inks and a dark paper light ones`() {
        val light = TierExportTheme.ANISEQUEL_DARK.palette(0xFFF6F1E8)
        assertEquals(0xFFF6F1E8, light.background)
        assertEquals(TIER_LABEL_INK_DARK, light.headingText)

        val dark = TierExportTheme.PAPER.palette(0xFF0B1020)
        assertEquals(0xFF0B1020, dark.background)
        assertEquals(TIER_LABEL_INK_LIGHT, dark.headingText)
    }

    @Test
    fun `an unpicked paper returns the theme palette untouched`() {
        TierExportTheme.entries.forEach { theme ->
            assertEquals(theme.name, theme.palette, theme.palette(null))
        }
    }

    @Test
    fun `every offered background is an opaque colour`() {
        TierExportBackgrounds.forEach { argb ->
            assertEquals(argb.toString(), 0xFF, (argb ushr 24) and 0xFF)
        }
    }

    private fun tier(id: String, label: String, color: Long) = TierDefinition(
        id = id,
        label = label,
        colorArgb = color
    )

    @Test
    fun `the Yours preset is the document's own tiers`() {
        val tiers = listOf(tier("s", "S", 0xFFE5484D), tier("a", "A", 0xFFF76B15))
        assertEquals(tiers, applyTierExportRowPreset(tiers, TierExportRowPreset.YOURS))
        assertEquals(
            tiers,
            TierExportStyleOptions().effectiveTiers(tiers)
        )
    }

    @Test
    fun `a preset recolours by position and cycles past its own length`() {
        val tiers = (0 until 8).map { tier("t$it", "T$it", 0xFF101010) }
        val dressed = applyTierExportRowPreset(tiers, TierExportRowPreset.CLASSIC)
        assertEquals(TierExportRowPreset.CLASSIC.colors[0], dressed[0].colorArgb)
        assertEquals(TierExportRowPreset.CLASSIC.colors[1], dressed[1].colorArgb)
        // Past the preset's length the colours wrap rather than run out.
        assertEquals(
            TierExportRowPreset.CLASSIC.colors[0],
            dressed[TierExportRowPreset.CLASSIC.colors.size].colorArgb
        )
    }

    @Test
    fun `a preset never renames or re-bands a tier`() {
        val tiers = listOf(
            tier("s", "God tier", 0xFFE5484D),
            tier("f", "Meh", 0xFF8E8E93)
        )
        val dressed = applyTierExportRowPreset(tiers, TierExportRowPreset.NEON)
        assertEquals(tiers.map { it.id }, dressed.map { it.id })
        assertEquals(tiers.map { it.label }, dressed.map { it.label })
        assertEquals(tiers.map { it.scoreFloor }, dressed.map { it.scoreFloor })
    }

    @Test
    fun `collapse wins the tray header over every lock state`() {
        assertEquals(
            TierTrayHeaderAction.COLLAPSED,
            trayHeaderAction(enabled = true, collapsed = true)
        )
        assertEquals(
            TierTrayHeaderAction.COLLAPSED,
            trayHeaderAction(enabled = false, collapsed = true)
        )
    }

    @Test
    fun `an open tray offers browse only when editable`() {
        assertEquals(
            TierTrayHeaderAction.BROWSE,
            trayHeaderAction(enabled = true, collapsed = false)
        )
        assertEquals(
            TierTrayHeaderAction.VIEW_ONLY,
            trayHeaderAction(enabled = false, collapsed = false)
        )
    }

    @Test
    fun `the collapsed tray is exactly its header tall`() {
        assertEquals(TIER_TRAY_HEADER_HEIGHT, TIER_TRAY_COLLAPSED_HEIGHT)
        assertTrue(TIER_TRAY_COLLAPSED_HEIGHT < TIER_TRAY_HEIGHT)
    }

    @Test
    fun `background swatches are radio targets with a full touch area`() {
        val picker = source(
            "app/src/main/java/com/anisequel/ui/screens/tier/TierBoardExportStylePicker.kt"
        )
        assertTrue(
            "a swatch lost its minimum touch target, so the thumb gets a bare " +
                "40dp circle - less than every chip in the sheet promises",
            picker.contains("minimumInteractiveComponentSize()")
        )
        assertTrue(
            "a swatch carries no radio role or selected state, so a screen " +
                "reader hears identical, unlabelled circles with no chosen one",
            picker.contains("Role.RadioButton") &&
                picker.contains("selected = isSelected")
        )
    }

    private fun source(path: String): String =
        Regex("""/[*][\s\S]*?[*]/""")
            .replace(File(findProjectRoot(), path).readText()) { "" }
            .lines()
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }
}
