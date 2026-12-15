package com.anisequel

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Info page polish: a two-row Seasons card, Material 3 outbound link tiles,
 * a readable card/backdrop pairing, and a watch-order skeleton instead of a lone
 * spinner.
 *
 * ## Why this is a source-level test
 *
 * The unit-test source set has no Compose harness, and these regressions are
 * wiring/theme mistakes that compile cleanly: dropping back to a bare chip loses
 * the tonal tile without a type error, and swapping the crossfade back to a
 * `when` branches cleanly while the loading state jumps. The season cap itself is
 * pinned by `ImmediateSeasonsTest`; this file pins the UI contracts around it.
 */
class InfoPagePolishTest {

    private fun code(path: String): String =
        File(findProjectRoot(), path).readText()
            .replace(Regex("""/\*[\s\S]*?\*/"""), "")
            .replace(Regex("""//[^\n]*"""), "")

    @Test
    fun `the seasons card keeps its two-row tags and springs its height`() {
        val source = code(INFO_FRANCHISE)

        assertTrue(source.contains("animateContentSize(animationSpec = ExpressiveMotion.FastSpatialSize)"))
        assertTrue(source.contains("seasons.hiddenCount > 0"))
        assertTrue(source.contains("The closest two are shown"))
        assertTrue(source.contains("franchise_seasons_card"))
        assertTrue(source.contains("franchise_season_"))
    }

    @Test
    fun `where to watch uses tonal tiles and keeps each service's tap target`() {
        val source = code(INFO_WHERE_TO_WATCH)

        assertTrue(source.contains("InfoCard("))
        assertTrue(source.contains("InfoLinkTile("))
        assertTrue(source.contains("animateContentSize"))
        assertTrue(source.contains("MaterialTheme.colorScheme.secondaryContainer"))
        assertTrue(source.contains("MaterialTheme.colorScheme.onSecondaryContainer"))
        assertTrue(source.contains("streaming_link_\$site"))
        assertTrue(source.contains("openExternalUrlOrCopy(context, link.url.orEmpty())"))
    }

    @Test
    fun `external links moves into the card shell with the same tonal gesture`() {
        val source = code(INFO_EXTERNAL_LINKS)

        assertTrue(source.contains("InfoCard("))
        assertTrue(source.contains("InfoLinkTile("))
        assertTrue(source.contains("animateContentSize"))
        assertTrue(source.contains("MaterialTheme.colorScheme.surfaceContainerHigh"))
        assertTrue(source.contains("info_external_links_section"))
        assertTrue(source.contains("external_link_\$site"))
        assertTrue(source.contains("openExternalUrlOrCopy(context, link.url.orEmpty())"))
    }

    @Test
    fun `the shared link tile has a spring, a 52dp target and no hard-coded black`() {
        val source = code(INFO_LINK_TILE)

        assertTrue(source.contains(".bouncyPress("))
        assertTrue(source.contains("heightIn(min = 52.dp)"))
        assertTrue(source.contains("role = Role.Button"))
        assertTrue(!source.contains("Color.Black"))
    }

    @Test
    fun `info cards use a stronger surface and an explicit onSurface ink`() {
        val source = code(INFO_CARDS)

        assertTrue(source.contains("surfaceContainer.copy(alpha = 0.86f)"))
        assertTrue(source.contains("contentColor = MaterialTheme.colorScheme.onSurface"))
        assertTrue(source.contains("primaryContainer.copy(alpha = 0.62f)"))
        assertTrue(source.contains("tonalElevation = 1.dp"))
    }

    @Test
    fun `the backdrop keeps its scheme scrim and gains a gradient tint wash`() {
        val source = code(INFO_BACKDROP)

        assertTrue(source.contains("wash.copy(alpha = 0.24f)"))
        assertTrue(source.contains("wash.copy(alpha = 0.08f)"))
        assertTrue(source.contains("surface.copy(alpha = 0.24f)"))
        assertTrue(source.contains("surface.copy(alpha = 0.86f)"))
        assertTrue(!source.contains("Color.Black.copy"))
    }

    @Test
    fun `watch order fades from a row-shaped skeleton into the loaded list`() {
        val loading = code(WATCH_ORDER_LOADING)
        val page = code(WATCH_ORDER_PAGE)

        assertTrue(loading.contains("ShimmerBox("))
        assertTrue(loading.contains("ExpressiveLoadingIndicator("))
        assertTrue(loading.contains("rememberShimmerPhase()"))
        assertTrue(loading.contains("watch_order_loading"))
        assertTrue(loading.contains("Putting the seasons in order"))
        assertTrue(page.contains("Crossfade("))
        assertTrue(page.contains("targetState = loadedOrder != null"))
        assertTrue(page.contains("WatchOrderLoading("))
    }

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }

    private companion object {
        const val INFO_FRANCHISE =
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoFranchise.kt"
        const val INFO_WHERE_TO_WATCH =
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoWhereToWatch.kt"
        const val INFO_EXTERNAL_LINKS =
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoExternalLinksSection.kt"
        const val INFO_LINK_TILE =
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoLinkTile.kt"
        const val INFO_CARDS =
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoCards.kt"
        const val INFO_BACKDROP =
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoPageBackdrop.kt"
        const val WATCH_ORDER_LOADING =
            "app/src/main/java/com/anisequel/ui/components/detail/info/WatchOrderLoading.kt"
        const val WATCH_ORDER_PAGE =
            "app/src/main/java/com/anisequel/ui/components/detail/info/WatchOrderPage.kt"
    }
}
