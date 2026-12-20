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

    /**
     * A GIF pick while the style is already My GIF used to change nothing
     * the preview stage played - its effect keys on style, so the stage sat
     * at rest and the newly added figure never appeared in it. Every GIF
     * pick (import, bundled chip, imported chip) now bumps the same replay
     * counter the style chips bump.
     */
    @Test
    fun `picking a GIF replays the preview stage`() {
        val section = source("ui/screens/settings/RefreshAnimationSection.kt")
        assertTrue(
            "the GIF controls must be handed the preview replay",
            section.contains("onPreviewReplay = { previewRun++ }")
        )
        // Import, bundled pick and imported pick each replay: three call
        // sites plus the removal confirmation.
        assertTrue(
            "every GIF pick must replay the stage",
            section.split("onPreviewReplay()").size - 1 >= 3
        )
    }

    /**
     * Re-importing overwrites one path; a path-only Coil request kept
     * serving the previous GIF from the memory cache. The request is keyed
     * by path and modification time, and the cache key carries both. Byte
     * length distinguishes same-tick replacements on coarse-mtime filesystems.
     */
    @Test
    fun `the custom gif request is versioned by the file it resolved`() {
        val renderer = source("ui/components/refresh/RefreshAnimationRenderer.kt")
        assertTrue(renderer.contains("memoryCacheKey(\"refresh-gif:"))
        assertTrue(renderer.contains("remember(resolvedFile.absolutePath, version, byteLength)"))
        assertTrue(renderer.contains(":\$version:\$byteLength\""))
    }

    @Test
    fun `gif preview exposes load failures and retries the same selection`() {
        val renderer = source("ui/components/refresh/RefreshAnimationRenderer.kt")
        val preview = source("ui/screens/settings/RefreshAnimationPreview.kt")
        val section = source("ui/screens/settings/RefreshAnimationSection.kt")
        // The failure is observed from the painter's state in an effect, not in
        // Coil's composition-time `onError` callback.
        assertTrue(renderer.contains("is AsyncImagePainter.State.Error ->"))
        assertTrue(renderer.contains("RefreshGifLoadState.FAILED"))
        assertTrue(preview.contains("GIF could not load"))
        assertTrue(preview.contains("refresh_gif_retry"))
        assertTrue(section.contains("gifRetryKey++"))
    }

    @Test
    fun `bundled gif copies never share a partial file`() {
        val store = source("data/repository/CustomRefreshGifStore.kt")
        assertTrue(store.contains("File.createTempFile(\"refresh_gif_\", \".part\", cacheDirectory)"))
        assertTrue(store.contains("catch (cancelled: kotlinx.coroutines.CancellationException)"))
    }

    /**
     * The stage plays the *real* pill.
     *
     * The old stage drew its own pill and its own travel, and they had
     * drifted from the indicator: a shallower ride, a different fade and no
     * overshoot. A preview with a second implementation is a preview that
     * can drift again, so what is pinned is that the stage calls the same
     * indicator composable the lists call - not that it looks like it.
     */
    @Test
    fun `the settings stage draws the same indicator a pull does`() {
        val stage = source("ui/screens/settings/RefreshAnimationPreview.kt")
        assertTrue(
            "the stage must mount the real indicator",
            stage.contains("RefreshIndicator(")
        )
        val section = source("ui/screens/settings/RefreshAnimationSection.kt")
        assertFalse(
            "a second pill beside the stage is the copy this replaced",
            section.contains("RefreshIndicator(")
        )
    }

    /**
     * Pulling on a state that is not a list reaches the pull.
     *
     * The Library's empty and failed notices are static, so nothing in them
     * dispatches a nested scroll and the pull was dead precisely where a
     * retry is wanted. Those states have to get a pull source of their own -
     * and the list states must not, or every pull would be counted twice.
     */
    @Test
    fun `a static library state offers the pull its own drag source`() {
        val library = source("ui/screens/library/NovaLibraryScreen.kt")
        assertTrue(
            "the static states must feed the pull",
            library.contains("pullFromStaticBody()")
        )
        assertTrue(
            "and only the static states",
            library.contains("scrollableBody")
        )
    }

    /**
     * A pull during a refresh is replayed once the refresh settles, not
     * counted as a second request on top of it.
     */
    @Test
    fun `a pull made during a refresh is latched and replayed`() {
        val box = source("ui/components/refresh/AniSequelPullToRefresh.kt")
        assertTrue(box.contains("pullWhileRefreshing"))
        assertTrue(box.contains("RefreshPullReplay("))
        assertTrue(
            "the latch must be gated on the refresh, so a normal pull is not counted twice",
            box.contains("enabled && isRefreshing")
        )
    }

    private fun findProjectRoot(): File {
        var candidate = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (!File(candidate, "gradle.properties").isFile) {
            candidate = candidate.parentFile ?: error("could not locate project root")
        }
        return candidate
    }
}
