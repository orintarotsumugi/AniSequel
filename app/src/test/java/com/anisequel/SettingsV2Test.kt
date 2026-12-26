package com.anisequel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The opt-in new Settings layout.
 *
 * The re-layout is deliberately a presentation branch over the same pages and
 * preferences: classic Settings stays the default, and the toggle only changes
 * which root the screen draws. These source-level guards pin the pieces that would
 * otherwise fail silently - the stored key, the reachable toggle, the anchor
 * registry used by the studio index, and the v2-only row values.
 */
class SettingsV2Test {

    private val root = findProjectRoot()

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }

    private fun source(path: String): String = File(root, path).readText()

    private val settings = "app/src/main/java/com/anisequel/ui/screens/settings/"

    @Test
    fun `the layout toggle is a stored preference that defaults to classic`() {
        val prefs = source("app/src/main/java/com/anisequel/data/repository/InterfacePreferences.kt")
        assertTrue(
            "the persistent v2 key is missing",
            prefs.contains("booleanPreferencesKey(\"settings_v2\")")
        )
        assertTrue(
            "the v2 preference no longer defaults to classic",
            prefs.contains("preferences[Keys.SETTINGS_V2] ?: false")
        )
        assertTrue(
            "there is no way to write the layout toggle",
            prefs.contains("suspend fun setSettingsV2(enabled: Boolean)")
        )
        assertTrue(
            "Reset leaves the layout preference behind",
            prefs.contains("preferences.remove(Keys.SETTINGS_V2)")
        )
    }

    @Test
    fun `both layouts stay reachable and classic remains the default branch`() {
        val screen = source(settings + "SettingsScreen.kt")
        assertTrue("classic SettingsRoot was removed", screen.contains("SettingsRoot("))
        assertTrue("the v2 root is not wired in", screen.contains("SettingsV2Root("))
        assertTrue(
            "the v2 layout is not gated on the stored preference",
            screen.contains("if (settingsV2) {")
        )
        assertTrue(
            "the layout toggle is missing from classic Settings",
            screen.contains("SettingsLayoutToggle(")
        )
        assertTrue(
            "the v2 locals are not provided to the page tree",
            screen.contains("LocalSettingsV2 provides settingsV2")
        )
        assertTrue(
            "the studio shell is not applied to flat v2 pages",
            screen.contains("SettingsV2Catalog.isStudio(destination)")
        )

        val hub = source(settings + "SettingsV2Hub.kt")
        assertTrue(
            "the toggle is not a stable top-level control",
            hub.contains("testTag = \"settings_layout_toggle\"")
        )
        assertTrue(
            "the v2 hub no longer uses the shared grouping catalog",
            hub.contains("SettingsV2Catalog.hubGroups")
        )
        assertTrue(
            "the v2 hub is not a two-column grid",
            hub.contains("chunked(2)")
        )
    }

    @Test
    fun `studio pages register and scroll to their actual cards`() {
        val studio = source(settings + "SettingsV2Studio.kt")
        assertTrue(
            "the studio shell does not provide the anchor registry",
            studio.contains("LocalSettingsV2Anchors provides registry")
        )
        assertTrue(
            "the index does not filter to cards that actually registered",
            studio.contains("registry.anchors.containsKey(title)")
        )
        assertTrue(
            "the index chips do not scroll the requested card into view",
            studio.contains("bringIntoView()")
        )

        val components = source(settings + "SettingsComponents.kt")
        assertTrue(
            "SectionCard does not register with the v2 anchor registry",
            components.contains("anchors?.register(title, anchorRequester)")
        )
        assertTrue(
            "SectionCard does not attach the bring-into-view requester",
            components.contains("bringIntoViewRequester(anchorRequester)")
        )
        assertFalse(
            "the anchor registry is attached unconditionally, which would affect classic pages",
            components.contains("LocalSettingsV2Anchors provides")
        )
    }

    @Test
    fun `v2 shelf rows read values only when the new layout is active`() {
        val hub = source(settings + "SettingsHub.kt")
        assertTrue(
            "v2 shelf rows have no value fallback",
            hub.contains("LocalSettingsV2RowValues.current[entry.testTag]")
        )
        assertTrue(
            "the fallback is not gated to the new layout",
            hub.contains("if (LocalSettingsV2.current)")
        )

        val values = source(settings + "SettingsV2Values.kt")
        assertTrue(
            "the v2 values are not built from the same interface store",
            values.contains("interfacePreferences.settings.collectAsStateWithLifecycle")
        )
        assertTrue(
            "the v2 values are not built from the same theme store",
            values.contains("themePreferences.settings.collectAsStateWithLifecycle")
        )
        assertTrue(
            "the v2 values are not built from the same joke store",
            values.contains("jokePreferences.settings.collectAsStateWithLifecycle")
        )
    }

    @Test
    fun `v2 controls use expressive shape and motion tokens`() {
        val hub = source(settings + "SettingsV2Hub.kt")
        val studio = source(settings + "SettingsV2Studio.kt")
        listOf(
            "SettingsV2Hub.kt" to hub,
            "SettingsV2Studio.kt" to studio
        ).forEach { (name, code) ->
            assertFalse(
                "$name introduces a raw corner radius instead of a shape token",
                code.contains("RoundedCornerShape(")
            )
            assertFalse(
                "$name introduces an inline spring instead of an ExpressiveMotion token",
                code.contains("spring(")
            )
            assertTrue(
                "$name does not use bouncyPress for press feedback",
                code.contains("bouncyPress(")
            )
        }
        assertTrue(
            "the v2 tile no longer uses the shared extraLarge card shape",
            hub.contains("ExpressiveShapes.extraLarge")
        )
        assertTrue(
            "the v2 tile no longer uses the shared tile silhouette",
            hub.contains("settingsTileShape(")
        )
        assertTrue(
            "the v2 jump chip no longer uses the Material 3 Expressive full capsule",
            studio.contains("ExpressiveShapes.full")
        )
        assertFalse(
            "the v2 jump chip regressed to the legacy pill alias",
            studio.contains("ExpressiveShapes.pill")
        )
    }

    @Test
    fun `studio catalog titles match the cards on their pages`() {
        val catalog = source(settings + "SettingsV2Catalog.kt")
        listOf(
            "Preview",
            "Season & shape",
            "Settling & wind",
            "Density & size",
            "This phone",
            "Device management",
            "App files & cache",
            "Backup & restore",
            "Display",
            "App lock",
            "Inbox",
            "Categories",
            "Background alerts",
            "Android notifications",
            "Battery optimisation",
            "Demo mode",
            "Your list",
            "AniList Client ID",
            "Comments and attachments",
            "Updates",
            "What's new",
            "Your logo",
            "How it works"
        ).forEach { title ->
            assertTrue("the studio catalog lost \"$title\"", catalog.contains("\"$title\""))
        }
    }
}
