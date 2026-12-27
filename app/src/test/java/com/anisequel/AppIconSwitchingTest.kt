package com.anisequel

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Guards the launcher-icon picker: four manifest activity aliases, their adaptive
 * icon resources, the background-only swap, and the removal of separate hard-coded
 * logos on sign-in and notifications.
 *
 * A wrong alias declaration or a Dropbox-missing drawable compiles and installs,
 * and only shows up as a launcher entry that disappears or shows the wrong icon on
 * a device. That is the same class of declaration failure `WidgetDeclarationTest`
 * documents, so it is pinned here by parsing the manifest/resources and scanning
 * the wiring source.
 */
class AppIconSwitchingTest {

    private val root: File = findProjectRoot()
    private val manifestPath = "app/src/main/AndroidManifest.xml"
    private val managerPath =
        "app/src/main/java/com/anisequel/data/repository/AppIconManager.kt"
    private val cardPath =
        "app/src/main/java/com/anisequel/ui/screens/settings/AppIconSettingsCard.kt"

    private val expectedAliases = mapOf(
        "LauncherIconClassic" to "ic_launcher",
        "LauncherIconInk" to "ic_launcher_ink",
        "LauncherIconPaper" to "ic_launcher_paper",
        "LauncherIconBlue" to "ic_launcher_blue"
    )

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }

    private fun raw(path: String): String = File(root, path).readText()

    private fun source(path: String): String = raw(path)
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    private fun parse(path: String): Element =
        DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(File(root, path))
            .documentElement

    private fun Element.descendants(tag: String): List<Element> {
        val nodes = getElementsByTagName(tag)
        return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
    }

    private fun Element.hasLauncherFilter(): Boolean =
        descendants("intent-filter").any { filter ->
            val actions = filter.descendants("action").map { it.getAttribute("android:name") }
            val categories = filter.descendants("category").map { it.getAttribute("android:name") }
            actions.contains("android.intent.action.MAIN") &&
                categories.contains("android.intent.category.LAUNCHER")
        }

    /** Finds a resource file in any matching density/qualifier folder. */
    private fun resourceFile(type: String, name: String): File? {
        val res = File(root, "app/src/main/res")
        return res.listFiles()
            ?.filter { it.isDirectory && it.name.startsWith(type) }
            ?.flatMap { it.listFiles()?.toList().orEmpty() }
            ?.firstOrNull { it.nameWithoutExtension == name }
    }

    @Test
    fun `every launcher icon alias is declared with its own adaptive icon`() {
        val manifest = parse(manifestPath)
        val aliases = manifest.descendants("activity-alias").filter { it.hasLauncherFilter() }

        val declared = aliases.associate { alias ->
            alias.getAttribute("android:name").removePrefix(".") to alias
        }
        assertEquals(
            "the manifest launcher aliases must match AppIcon's four variants",
            expectedAliases.keys,
            declared.keys
        )

        aliases.forEach { alias ->
            assertEquals(
                "${alias.getAttribute("android:name")} must target MainActivity",
                ".MainActivity",
                alias.getAttribute("android:targetActivity")
            )
            assertEquals(
                "${alias.getAttribute("android:name")} must be exported for the launcher",
                "true",
                alias.getAttribute("android:exported")
            )
        }

        val enabled = aliases.filter { it.getAttribute("android:enabled") == "true" }
            .map { it.getAttribute("android:name").removePrefix(".") }
        assertEquals(
            "exactly the Classic alias is enabled in the manifest; the manager owns the rest",
            listOf("LauncherIconClassic"),
            enabled
        )

        expectedAliases.forEach { (aliasName, iconName) ->
            val alias = declared.getValue(aliasName)
            val icon = alias.getAttribute("android:icon").removePrefix("@mipmap/")
            val roundIcon = alias.getAttribute("android:roundIcon").removePrefix("@mipmap/")
            assertEquals("$aliasName icon", iconName, icon)
            assertEquals("$aliasName round icon", "${iconName}_round", roundIcon)

            listOf(icon, roundIcon).forEach { name ->
                val iconFile = resourceFile("mipmap", name)
                assertTrue(
                    "$aliasName points at missing mipmap $name",
                    iconFile != null && iconFile.isFile
                )
                val adaptive = parse(requireNotNull(iconFile).relativeTo(root).path)
                listOf("background", "foreground", "monochrome").forEach { layer ->
                    val node = adaptive.getElementsByTagName(layer).item(0) as? Element
                    assertTrue("$name is missing its $layer layer", node != null)
                    val ref = requireNotNull(node).getAttribute("android:drawable")
                    assertTrue(
                        "$name $layer must be a @drawable reference",
                        ref.startsWith("@drawable/")
                    )
                    val drawableName = ref.removePrefix("@drawable/")
                    assertTrue(
                        "$name $layer points at missing drawable $drawableName",
                        resourceFile("drawable", drawableName)?.isFile == true
                    )
                }
            }
        }

        val activities = manifest.descendants("activity")
        assertFalse(
            "MainActivity must not keep its own MAIN/LAUNCHER filter beside the aliases, " +
                "or the app shows two launcher entries at once",
            activities.any { it.hasLauncherFilter() }
        )
    }

    @Test
    fun `the manager swaps aliases only after the app backgrounds, enabling the new one first`() {
        val code = source(managerPath)
        val manifestNames = expectedAliases.keys

        val managerAliases = Regex(""""(LauncherIcon[A-Za-z]+)"""")
            .findAll(source(managerPath))
            .map { it.groupValues[1] }
            .toSet()
        assertEquals(
            "AppIconManager alias names must match the manifest aliases",
            manifestNames,
            managerAliases
        )

        assertTrue(
            "the alias swap must wait for process onStop, not happen in setIcon",
            code.contains("override fun onStop(owner: LifecycleOwner)") &&
                code.contains("AppIconManager")
        )
        val enableFirst = code.indexOf("setEnabled(icon, true)")
        val disableRest = code.indexOf("AppIcon.entries.filter { it != icon }.forEach")
        assertTrue(
            "the new alias must be enabled before the others are disabled",
            enableFirst >= 0 && disableRest > enableFirst
        )
        assertTrue(
            "the component change must not kill the app's own task",
            code.contains("PackageManager.DONT_KILL_APP")
        )
        assertTrue(
            "a chosen icon must be persisted until the next onStop",
            code.contains("putString(KEY_ICON, icon.name)")
        )
        assertTrue(
            "the default alias fallback must stay Classic",
            code.contains("?: AppIcon.CLASSIC")
        )
        val application = source("app/src/main/java/com/anisequel/AniSequelApplication.kt")
        assertTrue(
            "the manager is not bound to ProcessLifecycleOwner",
            application.contains("appIconManager.bindTo(ProcessLifecycleOwner.get().lifecycle)")
        )
        assertTrue(
            "the lifecycle-process artifact is not declared for ProcessLifecycleOwner",
            raw("gradle/libs.versions.toml").contains("name = \"lifecycle-process\"") &&
                raw("app/build.gradle.kts").contains("libs.androidx.lifecycle.process")
        )
    }

    @Test
    fun `the settings page offers built-in icons and keeps the custom-image limit honest`() {
        val page = source("app/src/main/java/com/anisequel/ui/screens/settings/AppLogoSettingsPage.kt")
        assertTrue(
            "the app logo page does not include the launcher-icon card",
            page.contains("AppIconSettingsCard(onMessage = onMessage)")
        )
        val card = source(cardPath)
        assertTrue(
            "the picker does not iterate AppIcon.entries",
            card.contains("AppIcon.entries.forEach")
        )
        assertTrue(
            "the picker does not persist the choice through the manager",
            card.contains("manager.setIcon(icon)")
        )
        assertTrue(
            "the picker has no per-icon test tags",
            card.contains("testTag(\"app_icon_\$name\")")
        )
        assertTrue(
            "the copy must explain that an arbitrary picture cannot be a launcher icon",
            card.contains("cannot be the launcher icon on Android")
        )
    }

    @Test
    fun `sign-in and notifications use the chosen logo instead of separate hard-coded marks`() {
        val login = source("app/src/main/java/com/anisequel/ui/screens/login/LoginHero.kt")
        assertTrue(
            "the sign-in hero still draws its own SequelJump as the app logo",
            !login.contains("SequelJump")
        )
        assertTrue(
            "the sign-in hero does not render the shared AppLogo",
            login.contains("AppLogo(") && login.contains("contentDescription = \"AniSequel Logo\"")
        )

        val notifications = source(
            "app/src/main/java/com/anisequel/data/notifications/SystemNotifications.kt"
        )
        assertTrue(
            "the test notification still decodes the hard-coded launcher foreground",
            !notifications.contains("ic_launcher_foreground")
        )
        assertTrue(
            "the test notification cannot accept the chosen logo bitmap",
            notifications.contains("largeIcon: Bitmap? = null")
        )
        val notificationPage = source(
            "app/src/main/java/com/anisequel/ui/screens/settings/NotificationSettingsPage.kt"
        )
        assertTrue(
            "the notification test action does not load the reader's current logo",
            notificationPage.contains("CustomLogoStore.currentLogoBitmap(context)") &&
                notificationPage.contains("SystemNotifications.postTest(context, largeIcon)")
        )
    }

    @Test
    fun `the AniSync adaptation is attributed in the file header and notices`() {
        val manager = raw(managerPath)
        val notices = raw("THIRD_PARTY_NOTICES.md")

        assertTrue(
            "AppIconManager.kt is missing the AniSync URL/author/GPLv3 header",
            manager.contains("https://github.com/Marco-9456/AniSync") &&
                manager.contains("Mohammed.Aldakhil") &&
                manager.contains("GNU") &&
                manager.contains("THIRD_PARTY_NOTICES.md")
        )
        assertTrue(
            "THIRD_PARTY_NOTICES.md must name the upstream AppIconManager.kt and the adapted file",
            notices.contains("app/src/main/java/com/anisync/android/data/AppIconManager.kt") &&
                notices.contains("app/src/main/java/com/anisequel/data/repository/AppIconManager.kt")
        )
    }
}
