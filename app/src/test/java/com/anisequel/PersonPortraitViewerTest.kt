package com.anisequel

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The portrait page, and the two title pages that could not reach it.
 *
 * The reported failure: tapping a creator, a studio credit or a voice actor
 * "opens nothing". On the dashboard, library and profile hosts the wiring was
 * there; on the notification route and the recommendation preview it was
 * not - those hosts passed no `onOpenCharacter`/`onOpenStaff`, so the detail
 * sheet drew the cast and crew cards as captions, and the recommendation
 * preview additionally left the studio credit on the sheet's no-op default.
 * And on every host that *did* wire them, the portrait itself was a 92dp
 * cover inside a 236dp header with no way to look at it closely.
 *
 * A JVM test cannot tap in a real window, so the guards are the calls: every
 * host that can open a person passes a real callback and draws the sheet,
 * and the hero's tap lands on the full-screen viewer.
 */
class PersonPortraitViewerTest {

    private val notificationMedia =
        "app/src/main/java/com/anisequel/ui/screens/notifications/NotificationMediaScreen.kt"
    private val recommendationPreview =
        "app/src/main/java/com/anisequel/ui/screens/recommend/RecommendationMediaSheet.kt"
    private val recommendationNav =
        "app/src/main/java/com/anisequel/ui/navigation/RecommendationNavGraph.kt"
    private val hero =
        "app/src/main/java/com/anisequel/ui/components/detail/PersonProfileHero.kt"
    private val viewer =
        "app/src/main/java/com/anisequel/ui/components/detail/PersonPortraitViewer.kt"

    @Test
    fun `the notification route wires the cast rows and draws the person sheet`() {
        val source = source(notificationMedia)

        // The callbacks are the whole fix: without them the detail sheet's
        // defaults are null and the cards render as captions on a page whose
        // host has a repository the whole time.
        assertTrue(
            "the notification route passes no character callback, so its cast " +
                "cards are dead taps",
            source.contains("onOpenCharacter = profiles.onOpenCharacter") &&
                source.contains("onOpenStaff = profiles.onOpenStaff")
        )
        // And the sheet itself: a callback into a store nobody draws opens
        // nothing visible, which is the reported failure verbatim.
        assertTrue(
            "the notification route never draws the person sheet its callbacks open",
            source.contains("profiles.Sheet(") &&
                source.contains("navigated = appearance.toMediaNode()")
        )
    }

    @Test
    fun `the recommendation preview wires people and the studio credit`() {
        val preview = source(recommendationPreview)
        val nav = source(recommendationNav)

        assertTrue(
            "the recommendation preview passes no person callbacks, so its " +
                "cast and crew cards are dead taps",
            preview.contains("onOpenCharacter = profiles.onOpenCharacter") &&
                preview.contains("onOpenStaff = profiles.onOpenStaff")
        )
        assertTrue(
            "the recommendation preview never draws the person sheet its callbacks open",
            // The appearance hop also carries the media type now (a manga id
            // fetched as ANIME was the dead-tap bug); the requirement is
            // that the sheet is drawn and routes by the appearance's id.
            preview.contains("profiles.Sheet") && preview.contains("currentId = appearance.id")
        )
        // The studio credit: the preview used to leave the sheet's no-op
        // default in place, drawing a live chip over a tap that did nothing.
        // The callback is required at this layer and navigates at the graph.
        assertTrue(
            "the recommendation preview does not forward the studio callback",
            preview.contains("onOpenStudio = { id, name ->") &&
                preview.contains("onOpenStudio(id, name)")
        )
        assertTrue(
            "the recommendation graph does not navigate to the studio page",
            nav.contains("StudioRoutes.studio(id, name)")
        )
    }

    @Test
    fun `the hero portrait opens the full-screen viewer, at the larger size`() {
        val source = source(hero)

        assertTrue(
            "tapping the hero artwork opens nothing: the portrait cannot be " +
                "viewed larger from the page it heads",
            source.contains("PersonPortraitViewer(") &&
                source.contains("onClickLabel = \"View portrait\"")
        )
        assertTrue(
            "the hero cover shrank back below the posters it opens onto",
            source.contains("private val PORTRAIT_WIDTH = 112.dp") &&
                source.contains("private val PORTRAIT_HEIGHT = 156.dp")
        )
    }

    @Test
    fun `the viewer reuses the cover zoom and offers Fit and Fill`() {
        val source = source(viewer)

        // One zoom implementation: a second pinch state machine here would
        // drift from the cover viewer's pan limits and double-tap spring.
        assertTrue(
            "the portrait viewer grew its own zoom state instead of reusing " +
                "CoverZoomState",
            source.contains("CoverZoomState()") && source.contains("zoom.applyGesture")
        )
        // Both styles are real ContentScales, and Fit is the opening one: a
        // portrait opened cropped to a tall phone loses the head it was
        // opened to see.
        assertTrue(
            "the viewer has no viewing-style switch",
            source.contains("ContentScale.Crop") && source.contains("ContentScale.Fit") &&
                source.contains("\"portrait_viewer_fit\"") &&
                source.contains("\"portrait_viewer_fill\"")
        )
    }

    private fun source(path: String): String = File(findProjectRoot(), path).readText()
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
        .replace(Regex("//[^\\n]*"), "")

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
