package com.anisequel

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Settings audit fixes, read off the source.
 *
 * Each assertion is the regression pin for one bug found by reading every
 * Settings file, its preview cards and its buttons: a control that overflowed
 * its card, a formatter that truncated, a recovery button disabled in exactly
 * the state it exists for, a preview label that ignored the font scale.
 * Restoring any of those shapes fails here instead of shipping quietly.
 *
 * There is no Compose test harness in the unit-test source set, so these are
 * read from the source - the same approach as `SettingsLayoutTest`.
 */
class SettingsAuditFixesTest {

    private fun source(path: String): String {
        val file = File(findProjectRoot(), path)
        assertTrue(
            "could not read ${file.path}; this guard silently passing on a missing " +
                "file is the same failure it exists to prevent",
            file.isFile
        )
        return withoutComments(file.readText())
    }

    private val settings = "app/src/main/java/com/anisequel/ui/screens/settings/"
    private val components = "app/src/main/java/com/anisequel/ui/components/"

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }

    private fun withoutComments(src: String): String = Regex("""/[*][\s\S]*?[*]/""")
        .replace(src) { "" }
        .lines()
        .filterNot { it.trimStart().startsWith("//") }
        .joinToString("\n")

    @Test
    fun `the text button variant keeps the 48dp touch floor`() {
        val button = source(settings + "SettingsButton.kt")
        assertTrue(
            "the text variant fell back to a fixed 40dp, under the floor every " +
                "other Settings control meets",
            button.contains("Modifier.heightIn(min = 48.dp)")
        )
        assertFalse(
            "the fixed 40dp text height is back",
            button.contains("40.dp else")
        )
    }

    @Test
    fun `backup sizes use the storage formatter at one height`() {
        val backup = source(settings + "BackupRestoreCard.kt")
        assertTrue(
            "the card sizes backups with its own truncating formatter again " +
                "(1.9 MB announced as \"1 MB\")",
            backup.contains("AppStorageManager.formatBytes(result.bytes)")
        )
        assertFalse(
            "the local truncating formatBytes copy is back",
            backup.contains("private fun formatBytes")
        )
        assertTrue(
            "Restore no longer floors at the primary button's 48dp, so the " +
                "pair reads at two heights - it floors through the shared " +
                "SettingsButton's own heightIn now, not a hand-added one",
            backup.contains("SettingsButton(") &&
                backup.contains(".testTag(\"backup_restore_pick\")") &&
                !backup.contains("OutlinedButton(")
        )
    }

    @Test
    fun `the connection dialog does not draw the same retry twice`() {
        val card = source(components + "ApiStatusCard.kt")
        assertTrue(
            "ApiStatusCard has no way to hide its Check button where the host " +
                "already draws the same action as its primary",
            card.contains("showCheckButton: Boolean = true") &&
                card.contains("} else if (showCheckButton) {")
        )
        val dialog = source(settings + "ConnectionCheckDialog.kt")
        assertTrue(
            "the dialog draws both the strip's Check and its own Try again, " +
                "two buttons running the one probe",
            dialog.contains("showCheckButton = false")
        )
    }

    @Test
    fun `the notification permission actions share one measured row`() {
        val page = source(settings + "NotificationSettingsPage.kt")
        assertTrue(
            "the permission actions lost their shared-slot layout and are " +
                "intrinsic-width buttons again, free to overflow the card",
            page.contains("val bothActions = canRequest && allowed")
        )
        assertFalse(
            "the raw Button labels are back in the permission card",
            page.contains("Text(\"Allow notifications\")") ||
                page.contains("Text(\"Send test\")")
        )
    }

    @Test
    fun `the key editors offer their recoveries in the state that needs them`() {
        val edit = source(settings + "EditSettingsTab.kt")
        assertTrue(
            "\"Use default\" is disabled on a non-numeric Client ID again - " +
                "the error state it is the way out of",
            edit.contains("enabled = !isDefault,")
        )
        assertFalse(
            "the old gating is back",
            edit.contains("enabled = !isDefault && !isNotNumeric")
        )
        assertFalse(
            "the GIF key copy tells the reader to save an empty field clear, " +
                "which the disabled Save button refuses",
            edit.contains("Leave this empty and save to clear it")
        )
        assertTrue(
            "the GIF key copy no longer names the Clear button that does it",
            edit.contains("Paste a new one to replace it, or Clear to remove it")
        )
        assertTrue(
            "a finished Cleared reads as the filled primary again instead of " +
                "the tonal confirmation Saved gets",
            edit.contains("variant = if (feedback != null)")
        )
    }

    @Test
    fun `the storage card reads its folders only while resumed`() {
        val storage = source(settings + "AppStorageCard.kt")
        assertTrue(
            "the unguarded effect reads the folders on the first frame and " +
                "again on every pause",
            storage.contains("if (resumed) snapshot = AppStorageManager.read(context)")
        )
    }

    @Test
    fun `every preview label divides out the font scale`() {
        val barLift = source(settings + "BarLiftPreview.kt")
        assertTrue(
            "the phone-nav label is a bare sp size again, the one preview " +
                "label that grew with the font scale inside a fixed frame",
            barLift.contains("miniSp(8f)")
        )
        assertFalse(
            "the absolute 8.sp label is back",
            barLift.contains("fontSize = 8.sp")
        )
        val minis = source(settings + "PreviewMiniStyles.kt")
        assertTrue(
            "miniSp went private again, so other previews cannot reuse the " +
                "one font-scale division the minis share",
            minis.contains("internal fun miniSp")
        )
    }

    @Test
    fun `preview frames and font rows draw their edges on the emphasis rungs`() {
        val cardDesign = source(settings + "CardDesignPreview.kt")
        assertTrue(
            "the card-design frame border is plain outlineVariant again and " +
                "the frame edge vanishes on the card behind it",
            cardDesign.contains("AniSequelTheme.emphasis.divider")
        )
        assertFalse(
            "CardDesignPreview is back to outlineVariant edges",
            cardDesign.contains("outlineVariant")
        )

        val themePreview = source(settings + "ThemePreviewCard.kt")
        assertTrue(
            "the theme preview card and its swatches lost their boundary rung",
            themePreview.contains("AniSequelTheme.emphasis.boundary")
        )
        assertFalse(
            "ThemePreviewCard is back to outlineVariant edges",
            themePreview.contains("colorScheme.outlineVariant")
        )

        val fonts = source(settings + "DownloadableFontSection.kt")
        assertTrue(
            "the font rows lost their emphasis dividers",
            fonts.contains("AniSequelTheme.emphasis.divider")
        )
        assertFalse(
            "DownloadableFontSection is back to outlineVariant dividers",
            fonts.contains("colorScheme.outlineVariant")
        )
        assertTrue(
            "a search-result family name can push the Download button off " +
                "the row again (its downloaded sibling ellipsises)",
            fonts.split("overflow = TextOverflow.Ellipsis").size >= 3
        )
    }

    @Test
    fun `the theme mode tile is one radio including its label`() {
        val theme = source(settings + "ThemeTab.kt")
        val tile = theme.substringAfter("private fun ThemeModeTile(")
        assertTrue(
            "the clickable is on the tile Column again only if it comes " +
                "before the Surface - on the Surface alone the label tap " +
                "did nothing and the radio had no name",
            tile.indexOf(".clickable(") in 0 until tile.indexOf("Surface(")
        )
        assertTrue(
            "the tiles' unselected border fell back to plain outlineVariant, " +
                "which reads as no border on the card",
            theme.split("whenInactive = AniSequelTheme.emphasis.boundary").size >= 3
        )
    }

    @Test
    fun `the audited files carry no dead imports`() {
        val iface = source(settings + "InterfaceTab.kt")
        assertFalse(
            "InterfaceTab imports BackHandler again with no handler in the file",
            iface.contains("BackHandler")
        )
        val devices = source(settings + "DeviceManagementCard.kt")
        assertFalse(
            "DeviceManagementCard imports padding again with no padded call",
            devices.contains("import androidx.compose.foundation.layout.padding")
        )
        assertFalse(
            "DeviceManagementCard imports the semantics selected property " +
                "again with no semantics block using it",
            devices.contains("import androidx.compose.ui.semantics.selected")
        )
    }
}
