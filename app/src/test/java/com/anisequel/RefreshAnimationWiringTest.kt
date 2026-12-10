package com.anisequel

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pull-to-refresh personalization, pinned as wiring.
 *
 * The feature is one sentence long - "the figure picked in Settings is the
 * figure every refreshable page draws" - and every clause of it can rot
 * independently: a new page can adopt the stock `PullToRefreshBox` and miss
 * the picker's style, the setting can stop being published at the root, or a
 * bare stock spinner can come back outside the expressive loader. There is
 * no Compose runtime in these tests to catch any of that on a device, so it
 * is pinned in source, the way the animation discipline rules are.
 */
class RefreshAnimationWiringTest {

    private val root = findProjectRoot()
    private val main = File(root, "app/src/main/java/com/anisequel")

    private fun source(relative: String): String = File(main, relative).readText()

    /**
     * Strip line comments so a mention in a comment does not fail (or pass) a
     * rule - the same normalisation `AnimationDisciplineTest` applies, for
     * the same reason: the sites below talk about the code they replaced.
     */
    private fun codeOnly(text: String): String =
        text.lineSequence()
            .map { line -> line.substringBefore("//") }
            .joinToString("\n")

    /**
     * The stock call, word-boundaried: the wrapper's own name contains it as
     * a substring (`AniSequelPullToRefreshBox(`), so a plain `contains`
     * would ban the very call the hosts are required to make.
     */
    private val stockPullToRefreshCall = Regex("(?<![A-Za-z0-9_])PullToRefreshBox\\(")

    private fun walkForBannedCall(): List<String> =
        main.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.path.contains("ui${File.separator}") }
            .filterNot { it.path.contains("components${File.separator}refresh") }
            .filter { stockPullToRefreshCall.containsMatchIn(codeOnly(it.readText())) }
            .map { it.relativeTo(root).path }
            .toList()

    /**
     * One wrapper, four known hosts.
     *
     * A decorative preview beside four stock indicators would satisfy the
     * settings screen and fail the feature, so the stock container is banned
     * outside the wrapper package and each refreshable page is named: Home,
     * the Library, the profile's borrowed lists and the inbox. A fifth page
     * adopting refresh must come through the wrapper to pass.
     */
    @Test
    fun `no screen draws the stock pull-to-refresh past the wrapper`() {
        val offenders = walkForBannedCall()
        assertTrue(
            "stock PullToRefreshBox outside ui/components/refresh: $offenders",
            offenders.isEmpty()
        )
        // The wrapper itself is the one allowed host.
        assertTrue(
            "the wrapper must host the stock container",
            stockPullToRefreshCall.containsMatchIn(
                source("ui/components/refresh/AniSequelPullToRefresh.kt")
            )
        )

        val hosts = listOf(
            "ui/screens/nova/NovaHomeScreen.kt",
            "ui/screens/library/NovaLibraryScreen.kt",
            "ui/screens/profile/ProfileLibraryTab.kt",
            "ui/screens/notifications/NotificationCenterScreen.kt"
        )
        hosts.forEach { host ->
            assertTrue(
                "$host must host its refresh in AniSequelPullToRefreshBox",
                source(host).contains("AniSequelPullToRefreshBox(")
            )
        }
    }

    /**
     * The pick reaches the app root, and the profile's background-refresh bar
     * draws the same figure a pull would.
     */
    @Test
    fun `the style is published at the root and read by the profile bar`() {
        assertTrue(
            "MainActivity must publish the stored style",
            source("MainActivity.kt")
                .contains("LocalRefreshAnimationStyle provides themeSettings.refreshAnimationStyle")
        )
        assertTrue(
            "the profile refresh bar must draw the chosen figure",
            source("ui/screens/profile/ProfileTabsContent.kt")
                .contains("RefreshAnimationRenderer(")
        )
    }

    /**
     * The bare stock spinner stays gone: every loading surface draws the
     * gated expressive loader, so INSTANT motion and a backgrounded Activity
     * stop the spin everywhere - including the inbox pages this change
     * converted.
     */
    @Test
    fun `no bare circular progress indicator remains in the UI`() {
        val offenders = main.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.path.contains("ui${File.separator}") }
            .filter { codeOnly(it.readText()).contains("CircularProgressIndicator(") }
            .map { it.relativeTo(root).path }
            .toList()
        assertTrue("bare CircularProgressIndicator in: $offenders", offenders.isEmpty())
    }

    /**
     * The settings surface exists and writes through the same preferences
     * object the root reads - a second store here would be the pick applying
     * to the preview and nothing else.
     */
    @Test
    fun `settings writes the style through ThemePreferences`() {
        val section = source("ui/screens/settings/RefreshAnimationSection.kt")
        assertTrue(section.contains("themePreferences.setRefreshAnimationStyle(style)"))
        assertTrue(section.contains("RefreshAnimationRenderer("))

        val prefs = source("data/repository/ThemePreferences.kt")
        assertTrue(prefs.contains("REFRESH_ANIMATION_STYLE"))
        assertTrue(prefs.contains("fun setRefreshAnimationStyle"))

        val settings = source("data/repository/ThemeSettings.kt")
        assertFalse(settings.contains("refreshAnimationStyle: String"))
        assertTrue(settings.contains("refreshAnimationStyle: RefreshAnimationStyle"))
    }

    @Test
    fun `the custom gif pick reaches every indicator through the same stores`() {
        assertTrue(
            "the renderer must read the published gif config",
            source("ui/components/refresh/RefreshAnimationRenderer.kt")
                .contains("LocalCustomRefreshGif")
        )
        assertTrue(
            "MainActivity must publish the stored gif selection",
            source("MainActivity.kt").contains("LocalCustomRefreshGif provides")
        )
        val section = source("ui/screens/settings/RefreshAnimationSection.kt")
        assertTrue(section.contains("CustomRefreshGifStore.importGif"))
        assertTrue(section.contains("setRefreshGifSelection"))
        assertTrue(section.contains("setRefreshGifScale"))
        assertTrue(section.contains("refresh_gif_scale"))

        val prefs = source("data/repository/ThemePreferences.kt")
        assertTrue(prefs.contains("fun setRefreshGifSelection"))
        assertTrue(prefs.contains("fun setRefreshGifScale"))
    }

    private fun findProjectRoot(): File {
        var candidate = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (!File(candidate, "gradle.properties").isFile) {
            candidate = candidate.parentFile ?: error("could not locate project root")
        }
        return candidate
    }
}
