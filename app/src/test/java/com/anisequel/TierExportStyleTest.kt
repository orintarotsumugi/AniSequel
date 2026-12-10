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
import com.anisequel.ui.screens.tier.TierExportTitleFont
import com.anisequel.ui.screens.tier.TierExportTitleInk
import com.anisequel.ui.screens.tier.TierExportTitleOptions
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
    fun `the newer papers, presets and backgrounds are offered`() {
        val themes = TierExportTheme.entries.map { it.name }
        assertTrue("Ocean paper missing", "OCEAN" in themes)
        assertTrue("Sunset paper missing", "SUNSET" in themes)
        assertTrue("Lavender paper missing", "LAVENDER" in themes)
        TierExportTheme.entries.forEach { theme ->
            val bg = theme.palette.background
            assertEquals(
                "${theme.name} paper must be opaque",
                0xFF,
                (bg ushr 24) and 0xFF
            )
        }
        val presets = TierExportRowPreset.entries.map { it.name }
        assertTrue("Sunset rows missing", "SUNSET" in presets)
        assertTrue("Ocean rows missing", "OCEAN" in presets)
        assertTrue("Candy rows missing", "CANDY" in presets)
        assertTrue(
            "the preset rows stopped being a full set",
            TierExportBackgrounds.size >= 14
        )
    }

    @Test
    fun `a pinned title ink carries its subtitle at the palette alpha`() {
        val palette = TierExportTheme.PAPER.palette
        val auto = TierExportTitleOptions(ink = TierExportTitleInk.AUTO)
        assertEquals(palette.headingText, auto.headingColor(palette))
        assertEquals(palette.subheadingText, auto.subheadingColor(palette))

        val pinned = TierExportTitleOptions(ink = TierExportTitleInk.WHITE)
        assertEquals(0xFFFFFFFF, pinned.headingColor(palette))
        val subtitle = pinned.subheadingColor(palette)
        assertEquals(0xB3, (subtitle ushr 24) and 0xFF)
        assertEquals(0xFFFFFF, subtitle and 0xFFFFFF)
    }

    @Test
    fun `every heading font names a different platform family`() {
        val families = TierExportTitleFont.entries.map { it.family }
        assertEquals(families.distinct(), families)
        assertTrue(TierExportTitleFont.entries.size >= 6)
    }

    /**
     * The sheet's promises, pinned where they live: Save is the primary
     * button, Share the quiet one under it, the name is editable in the
     * sheet, and the preview above them is the plan the render runs - not
     * the sampled card it replaced.
     */
    @Test
    fun `save is primary, share secondary, and the preview is the real plan`() {
        val sheet = source(
            "app/src/main/java/com/anisequel/ui/screens/tier/TierBoardExportSheet.kt"
        )
        val saveAt = sheet.indexOf("Save to Pictures")
        val shareAt = sheet.indexOf("tier_export_share_button")
        assertTrue("the sheet lost its Save action", saveAt >= 0)
        assertTrue(
            "Save stopped being the primary button above Share",
            saveAt < shareAt && sheet.contains("AppVectorIcons.Download")
        )
        assertTrue(
            "the export name stopped being editable in the sheet",
            sheet.contains("tier_export_name_field")
        )
        assertTrue(
            "the sheet stopped previewing from the export plan",
            sheet.contains("TierExportActualPreview(") &&
                sheet.contains("planTierExport(")
        )

        val preview = source(
            "app/src/main/java/com/anisequel/ui/screens/tier/TierBoardExportPreview.kt"
        )
        assertTrue(
            "the preview stopped drawing the reader's own covers",
            preview.contains("PosterImage(")
        )
        assertTrue(
            "the preview lost its identity tag",
            preview.contains("tier_export_preview")
        )

        val picker = source(
            "app/src/main/java/com/anisequel/ui/screens/tier/TierBoardExportStylePicker.kt"
        )
        assertTrue(
            "the sampled style preview came back between the chips",
            !picker.contains("TierExportStylePreview")
        )
    }

    @Test
    fun `background swatches are radio targets with a full touch area`() {
        val picker = source(
            "app/src/main/java/com/anisequel/ui/screens/tier/TierBoardExportStylePicker.kt"
        )
        assertTrue(
            "a swatch lost its 48dp touch target, so the thumb gets a bare " +
                "40dp circle - less than every chip in the sheet promises",
            picker.contains(".size(48.dp)")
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
