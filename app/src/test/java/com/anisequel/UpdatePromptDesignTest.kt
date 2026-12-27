package com.anisequel

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The update prompt's Material 3 Expressive redesign, read off the source.
 *
 * Like [UpdatePromptRequiredTest], none of this is observable without a device,
 * and the failures that matter are the ones that look fine in a screenshot: a
 * hero whose colour no longer comes from the first note's tone, notes that fall
 * back to neutral cards, a primary action that lost its shared press/morph
 * button, or an entrance animation re-run on every download tick. Each of those
 * is a property of the composables, so pin the wiring rather than the pixels.
 */
class UpdatePromptDesignTest {

    private val root = findProjectRoot()

    private fun source(path: String): String = File(root, path).readText()

    private val dialogs = source(
        "app/src/main/java/com/anisequel/ui/components/update/UpdateDialogs.kt"
    )
    private val parts = source(
        "app/src/main/java/com/anisequel/ui/components/update/UpdatePromptParts.kt"
    )
    private val releaseNotes = source(
        "app/src/main/java/com/anisequel/ui/components/ReleaseNotes.kt"
    )

    @Test
    fun `the update surfaces are custom expressive dialogs`() {
        assertFalse(
            "UpdateDialogs still uses the stock AlertDialog",
            dialogs.contains("AlertDialog(")
        )
        assertTrue(
            "the prompt must use the rounded expressive dialog surface",
            dialogs.contains("ExpressiveShapes.extraLarge")
        )
        assertTrue(
            "the prompt surface must carry the existing update_prompt tag",
            dialogs.contains("testTag(\"update_prompt\")")
        )
        assertTrue(
            "the permission guide surface must keep its existing tag",
            dialogs.contains("testTag(\"install_permission_guide\")")
        )
    }

    @Test
    fun `the hero is colour-coded from the first release note tone`() {
        assertTrue(
            "the prompt must derive the hero tone from the release notes",
            dialogs.contains("releaseNotesTone(notes)") &&
                dialogs.contains("tone = heroTone")
        )
        assertTrue(
            "the hero must resolve its palette through the shared tone palette",
            parts.contains("val palette: ReleaseToneColors = releaseToneColors(tone)")
        )
        assertTrue(
            "the hero must show version and size as metadata",
            parts.contains("\"Version \$version\"") &&
                parts.contains("formatBytes(sizeBytes)")
        )
        assertTrue(
            "the hero icon tile must use a fixed-square decorative shape",
            parts.contains("expressiveShape(ExpressiveShapes.cookie)")
        )
    }

    @Test
    fun `the release notes are tone-coloured cards with their descriptions`() {
        val palette = releaseNotes.substringAfter("fun releaseToneColors")
        assertTrue(
            "every tone must map to an M3 container/content pair",
            listOf(
                "tertiaryContainer", "onTertiaryContainer",
                "primaryContainer", "onPrimaryContainer",
                "secondaryContainer", "onSecondaryContainer",
                "errorContainer", "onErrorContainer"
            ).all { palette.contains(it) }
        )
        assertTrue(
            "the note card must use the tone container, not a neutral surface",
            releaseNotes.contains("color = palette.container") &&
                releaseNotes.contains("contentColor = palette.onContainer")
        )
        assertTrue(
            "the note card must render the detail under the title",
            releaseNotes.contains("note.detail?.takeIf { it.isNotBlank() }?.let")
        )
    }

    @Test
    fun `the action row keeps the expressive primary and equal-weight dismiss`() {
        assertTrue(
            "the primary action must use the shared ExpressivePrimaryButton",
            parts.contains("ExpressivePrimaryButton(")
        )
        assertTrue(
            "the dismiss must be an outlined M3 Expressive button with a boundary border",
            parts.contains("OutlinedButton(") &&
                parts.contains("ButtonDefaults.shapes(") &&
                parts.contains("AniSequelTheme.emphasis.boundary")
        )
        assertTrue(
            "both actions must share the row equally",
            parts.contains("Modifier\n                    .weight(1f)") ||
                parts.contains(".weight(1f)")
        )
        assertTrue(
            "the primary must still be tagged update_prompt_confirm in the prompt",
            dialogs.contains("confirmTag = \"update_prompt_confirm\"")
        )
        assertTrue(
            "the dismiss must still be tagged update_prompt_dismiss in the prompt",
            dialogs.contains("dismissTag = \"update_prompt_dismiss\"")
        )
        assertTrue(
            "the prompt must still pass a stable arrival key",
            dialogs.contains("rememberUpdateEntrance(manifest.version)")
        )
    }

    @Test
    fun `the download progress is a tonal card with a percentage header`() {
        val download = dialogs.substringAfter("fun DownloadProgress")
        assertTrue(
            "the download state must be a primaryContainer card",
            download.contains("MaterialTheme.colorScheme.primaryContainer") &&
                download.contains("shape = ExpressiveShapes.large")
        )
        assertTrue(
            "the progress card must keep its update_download_progress tag",
            download.contains("testTag(\"update_download_progress\")")
        )
        assertTrue(
            "the progress card must show the percentage and its own title",
            download.contains("\"Downloading update\"") &&
                download.contains("\${(progress * 100).toInt()}%")
        )
        assertTrue(
            "the wave must use explicit contrast colours on the tonal container",
            download.contains("color = onContainer") &&
                download.contains("trackColor = track")
        )
    }

    @Test
    fun `the entrance animates in the draw phase from a shared token`() {
        assertTrue(
            "the arrival must use DefaultSpatial, not an inline spring",
            parts.contains("ExpressiveMotion.DefaultSpatial")
        )
        assertTrue(
            "the arrival must be read inside graphicsLayer so layout does not re-run per frame",
            parts.contains("graphicsLayer {") &&
                parts.contains("entrance.value")
        )
        assertTrue(
            "the arrival must respect the Instant motion style",
            parts.contains("MotionStyle.INSTANT") &&
                parts.contains("entrance.snapTo(1f)")
        )
    }

    @Test
    fun `the install guide uses numbered step cards and both action tags`() {
        val guide = dialogs.substringAfter("fun InstallPermissionGuideDialog")
        assertTrue(
            "the steps must be numbered cards",
            guide.contains("steps.forEachIndexed") &&
                guide.contains("testTag(\"install_permission_step\")")
        )
        assertTrue(
            "the guide actions must keep their open/close tags",
            guide.contains("confirmTag = \"install_permission_guide_open\"") &&
                guide.contains("dismissTag = \"install_permission_guide_close\"")
        )
    }

    @Test
    fun `every legacy update test tag is still present`() {
        val allUpdateSources = dialogs + parts
        listOf(
            "update_prompt",
            "update_prompt_confirm",
            "update_prompt_dismiss",
            "update_prompt_notes",
            "update_permission_hint",
            "update_prompt_release_page",
            "update_prompt_required",
            "update_prompt_required_title",
            "install_permission_guide",
            "install_permission_step",
            "install_permission_guide_open",
            "install_permission_guide_close",
            "update_download_progress"
        ).forEach { tag ->
            assertTrue(
                "the existing update test tag $tag disappeared",
                allUpdateSources.contains("\"$tag\"")
            )
        }
    }

    @Test
    fun `the existing update actions remain wired`() {
        assertTrue(
            "Available must still start the download",
            dialogs.contains("is UpdateUiState.Available -> controller.download()")
        )
        assertTrue(
            "ReadyToInstall must still start the install",
            dialogs.contains("is UpdateUiState.ReadyToInstall -> controller.install()")
        )
        assertTrue(
            "NeedsInstallPermission must still open the permission guide first",
            dialogs.contains("is UpdateUiState.NeedsInstallPermission -> onNeedsPermission()")
        )
        assertTrue(
            "outside taps must still be refused while downloading",
            dialogs.contains("onDismissRequest = { if (!downloading) controller.reset() }")
        )
        assertTrue(
            "the required screen must still pass no dismiss action",
            dialogs.contains("dismissLabel = null")
        )
        assertTrue(
            "the guide hand-off must still request the install permission",
            dialogs.contains("controller.requestInstallPermission()")
        )
        assertTrue(
            "the release page link must still open through the controller",
            dialogs.contains("controller.installation.openReleasePage(releaseUrl)")
        )
    }

    private fun findProjectRoot(): File {
        var candidate: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (candidate != null) {
            val dir = candidate
            if (File(dir, "gradle.properties").isFile) return dir
            candidate = dir.parentFile
        }
        error("could not locate project root")
    }
}
