package com.anisequel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The single recommendation row on a Nova title page.
 *
 * The page used to draw three shelves: two local rails and AniList's connection.
 * The reader asked for the provider's recommendations only, under the short name,
 * with the local "Recommended for you" and "Similar to this anime" shelves gone.
 * That is a layout requirement a JVM cannot render here, but the labels and the
 * absence of the local loader are properties of the source.
 */
class DetailRecommendationSectionTest {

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
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    private val section = source(
        "app/src/main/java/com/anisequel/ui/components/detail/info/DetailRecommendationSection.kt"
    )
    private val host = source(
        "app/src/main/java/com/anisequel/ui/components/detail/info/InfoPageHost.kt"
    )

    @Test
    fun oneShortApiRowForAnimeAndManga() {
        assertTrue(section.contains("title = \"Recommendation\""))
        assertTrue(section.contains("\"Similar to this anime\""))
        assertTrue(section.contains("\"Similar to this manga\""))
        assertFalse(
            "the local Recommended for you shelf is still in the page",
            section.contains("Recommended for you")
        )
        assertFalse(
            "the local Similar to this anime shelf is still in the page",
            section.contains("title = \"Similar to this anime\"")
        )
    }

    @Test
    fun theLocalRecommendationLoaderIsGone() {
        assertFalse(section.contains("LocalRecommendationServices"))
        assertFalse(section.contains("loadDetailRecommendations"))
        assertFalse(section.contains("onFindSimilar"))
        assertFalse(
            "the page still offers a local See all action from this section",
            section.contains("See all")
        )
        assertFalse(
            "InfoPageHost still hands the local similar action to the row",
            host.contains("onFindSimilar = args.onFindSimilar")
        )
    }

    @Test
    fun reachingTheEndAsksAniListForTheNextPage() {
        assertTrue(section.contains("LocalDetailRecommendationLoader.current"))
        assertTrue(section.contains("snapshotFlow { nearEnd }"))
        assertTrue(section.contains("hasNextPage"))
        assertTrue(section.contains("detail_recommendation_more"))
    }

    @Test
    fun theRailScrollFollowsThePagesNamespace() {
        assertTrue(
            "the recommendation rail's horizontal scroll state is not keyed on the " +
                "title, so a relation hop opens the next title's row at the previous " +
                "title's offset",
            section.contains("key(namespace) { rememberLazyListState() }")
        )
        assertTrue(
            "the end-of-row trigger must be rebuilt with the list state it reads",
            section.contains("remember(listState) {") &&
                section.contains("derivedStateOf")
        )
    }

    @Test
    fun theFilterFollowsThePagesNamespace() {
        assertTrue(
            section.contains("val wantedType = if (isManga) \"MANGA\" else \"ANIME\"")
        )
        assertTrue(
            section.contains("recommendation.type.equals(wantedType, ignoreCase = true)")
        )
    }
}
