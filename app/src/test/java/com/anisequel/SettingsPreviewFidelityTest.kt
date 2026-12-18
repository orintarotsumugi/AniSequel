package com.anisequel

import com.anisequel.domain.ui.LibraryViewMode
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A Settings preview promises the page the app draws.
 *
 * ## Why this is a test and not a review note
 *
 * A preview is the only copy of a layout nobody taps, so when it drifts nothing
 * looks broken: the reader chooses Shelf after being shown names under every cover,
 * or picks Mosaic after being shown the flat two-up grid it sits beside. Both had
 * happened by 2.5.8 - the card preview printed a caption under Shelf and drew
 * Mosaic and Grouped covers as Big cards, and the layout preview drew the Compact
 * grid without the names the real grid prints.
 *
 * The three surfaces now read the same answers on [LibraryViewMode], and this pins
 * both halves: the answers themselves, and that each surface asks the mode for them
 * rather than writing a fourth copy. A source check is the right shape here because
 * none of these surfaces can be composed in a JVM test, and the failure the test
 * exists to catch - "the preview is a picture of a different page" - is invisible to
 * a compile, a lint pass and a screenshot.
 */
class SettingsPreviewFidelityTest {

    private fun source(path: String): String {
        val file = File(findProjectRoot(), path)
        assertTrue(
            "could not read ${file.path}; a guard passing on a missing file is the " +
                "same failure it exists to prevent",
            file.isFile
        )
        return file.readText()
    }

    private val cardPreview
        get() = source(
            "app/src/main/java/com/anisequel/ui/screens/settings/CardDesignPreview.kt"
        )

    private val layoutPreview
        get() = source(
            "app/src/main/java/com/anisequel/ui/screens/settings/LibraryLayoutPreview.kt"
        )

    private val libraryGrid
        get() = source(
            "app/src/main/java/com/anisequel/ui/screens/library/NovaLibraryCards.kt"
        )

    /**
     * Shelf and Cover wall print no name; every other mode prints one.
     *
     * That is the Library's rule, and it is the rule both previews have to draw.
     * The Compact grid used to be drawn caption-free in the layout preview while the
     * Library printed its names, and the card preview printed a name under Shelf
     * while the Library printed none - two different wrong answers to one question.
     */
    @Test
    fun `the caption policy is one answer for the grid and both previews`() {
        assertFalse(
            "Shelf never prints a caption in the Library, so no preview may draw one",
            LibraryViewMode.SHELF.showsCaption
        )
        assertFalse(
            "Cover wall is caption-free by definition",
            LibraryViewMode.COVERS.showsCaption
        )
        LibraryViewMode.entries
            .filter { it != LibraryViewMode.SHELF && it != LibraryViewMode.COVERS }
            .forEach { mode ->
                assertTrue(
                    "${mode.displayName} prints a caption in the Library, so the " +
                        "previews must draw one",
                    mode.showsCaption
                )
            }

        assertTrue(
            "the Library grid stopped asking the mode whether it prints a caption, " +
                "so the previews have a second rule to drift from",
            libraryGrid.contains("showTitle = viewMode.showsCaption")
        )
        assertTrue(
            "the card-design preview wrote its own caption rule again - it used to " +
                "print a name under Shelf",
            cardPreview.contains("showTitle = mode.showsCaption")
        )
        assertTrue(
            "the layout preview wrote its own caption rule again - Compact was drawn " +
                "caption-free while the Library prints its names",
            layoutPreview.contains("current.showsCaption")
        )
    }

    /**
     * Mosaic's hero, Grouped covers' heading and the three row modes.
     *
     * Mosaic and Grouped covers used to fall into the card preview's plain-grid arm,
     * which made them look like Big cards. The previews now branch on these facts, so
     * a mode that gains a shape gains its preview with it.
     */
    @Test
    fun `a mode's arrangement is previewed as itself, not as its neighbour`() {
        assertEquals(
            "only Mosaic breaks its rows with a full-width cover",
            listOf(LibraryViewMode.MOSAIC),
            LibraryViewMode.entries.filter { it.hasHeroCells }
        )
        assertEquals(
            "only Grouped covers sorts a poster grid under headings",
            listOf(LibraryViewMode.GROUPED_COVERS),
            LibraryViewMode.entries.filter { it.hasStatusHeadings }
        )
        assertEquals(
            "the row modes are drawn by the Library's list row, not a poster grid",
            setOf(LibraryViewMode.LIST, LibraryViewMode.GROUPED, LibraryViewMode.TABLE),
            LibraryViewMode.entries.filter { it.drawsRows }.toSet()
        )

        assertTrue(
            "the card-design preview no longer draws Mosaic as a hero over a pair",
            cardPreview.contains("viewMode.hasHeroCells -> PreviewMosaicShape(")
        )
        assertTrue(
            "the card-design preview no longer draws Grouped covers' heading",
            cardPreview.contains(
                "viewMode.hasStatusHeadings -> PreviewGroupedCoversShape("
            )
        )
        assertTrue(
            "the Mosaic hero lost the landscape proportion the Library gives it",
            cardPreview.contains("MOSAIC_HERO_ASPECT")
        )
    }

    /**
     * Source with comments stripped, for pins about what a preview *draws*:
     * several previews document the invented strings they used to draw, and a
     * pin that matched the comment would pass on the very code it exists to
     * keep out. Same shape as `SettingsAuditFixesTest`'s helper.
     */
    private fun code(path: String): String {
        val raw = source(path)
        return Regex("/[*][\\s\\S]*?[*]/")
            .replace(raw) { "" }
            .lines()
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")
    }

    private val settingsDir =
        "app/src/main/java/com/anisequel/ui/screens/settings"

    @Test
    fun `the card preview uses the library's filters and rows`() {
        val card = code("$settingsDir/CardDesignPreview.kt")
        assertTrue(
            "the card preview invented its own filter labels again",
            card.contains("LibraryFilter.entries") &&
                card.contains("filter == LibraryFilter.ALL")
        )
        assertTrue(
            "the card preview drew the profile table row for List and Grouped",
            card.contains("NovaLibraryRow(")
        )
        assertTrue(
            "the card preview stopped naming the Library page it draws",
            card.contains("Anime List")
        )
        assertTrue(
            "the layout preview stopped applying the card design's cover proportions",
            code("$settingsDir/LibraryLayoutPreview.kt").contains("cardCoverAspect(")
        )
        assertTrue(
            "the dashboard stopped handing Settings enough covers for the widest frame",
            code("app/src/main/java/com/anisequel/ui/viewmodel/DashboardViewModel.kt")
                .contains(".take(10)")
        )
    }

    /**
     * The layout preview reads its column counts off the mode.
     *
     * The counts were literals (3/4/2/5, a cover wall of 3, a mosaic row of 2)
     * written beside the enum that already owns them, so a change to
     * `LibraryViewMode.columns` would have left the preview describing the old
     * page. The caption policy above pins the same rule for captions; this pins
     * it for counts.
     */
    @Test
    fun `the layout preview takes its column counts from the mode`() {
        val layout = code("$settingsDir/LibraryLayoutPreview.kt")
        assertTrue(
            "the layout preview stopped reading its counts off LibraryViewMode, " +
                "so the counts are literals again and will drift",
            layout.split("current.columns").size >= 4
        )
        assertFalse(
            "the layout preview is back to a hard-coded three-cover wall",
            layout.contains("MiniCoverWall(entries)")
        )
    }

    /**
     * No preview prints numbers or actions the drawn entry did not carry.
     *
     * The layout minis printed `index`-derived progress, scores and episode
     * counts, and the sequel minis printed invented buttons and meta. Both are
     * the failure this whole test class exists for - a preview of a page the
     * app does not draw - in the two files that had not been cleaned yet.
     */
    @Test
    fun `the layout and sequel minis print only what their entries carry`() {
        val layout = code("$settingsDir/LibraryLayoutPreview.kt")
        val sequel = code("$settingsDir/SequelFeedPreview.kt")
        val sequelStyles = code("$settingsDir/SequelStylePreviews.kt")
        listOf(layout, sequel, sequelStyles).forEach { src ->
            assertFalse("a mini is printing an invented action", src.contains("\"Watch sequel\""))
            assertFalse("a mini is printing an invented action", src.contains("\"Later\""))
            assertFalse("a mini is printing an invented score", src.contains("\"84%\""))
            assertFalse("a mini is printing an invented episode count", src.contains("of 24\""))
            assertFalse("a mini is printing an invented episode count", src.contains("12 episodes"))
        }
        assertTrue(
            "the layout minis stopped deriving their lines from the entries",
            layout.contains("previewEntryMeta(") && layout.contains("previewProgressLabel(")
        )
        assertTrue(
            "the sequel minis stopped deriving their meta line from the entries",
            sequel.contains("sequelPreviewMeta(")
        )
        assertTrue(
            "the sequel minis no longer draw the quick-add's resting face as " +
                "their action - every real style's action is that control",
            sequel.contains("MiniSequelAction(") &&
                sequel.contains("\"Add to Planning\"") &&
                sequelStyles.contains("MiniSequelAction(")
        )
    }

    /**
     * The Quick add preview follows the settings on its own card.
     *
     * It used to fall to the button's defaults (3s hold, swipe on), so holding
     * the preview after picking 5s below it still filled in three.
     */
    @Test
    fun `the quick-add preview reads its own card's hold and swipe settings`() {
        val card = code("$settingsDir/QuickAddSectionCard.kt")
        assertTrue(
            "the quick-add preview stopped taking the card's hold duration, so " +
                "it previews the default again",
            card.contains("holdDurationSeconds = settings.holdDurationSeconds")
        )
        assertTrue(
            "the quick-add preview stopped taking the card's swipe switch",
            card.contains("swipeEnabled = settings.swipeEnabled")
        )
    }

    /**
     * Samples say they are samples.
     *
     * With no library behind the preview the minis draw stand-in covers; the
     * frames used to caption them "your library" / "Preview of your library".
     */
    @Test
    fun `sample covers are labelled as samples in the layout and sequel frames`() {
        assertTrue(code("$settingsDir/LibraryLayoutPreview.kt").contains("Sample covers"))
        assertTrue(code("$settingsDir/SequelFeedPreview.kt").contains("sample covers"))
    }

    /**
     * The refresh stage pads by the indicator's own travel constant.
     *
     * The stage carried a hand-copied 48dp duplicate `IndicatorTravel`: correct
     * the day it was written, drifting the day the pill changes size.
     */
    @Test
    fun `the refresh stage uses the indicator's travel constant`() {
        val stage = code("$settingsDir/RefreshAnimationPreview.kt")
        assertTrue(
            "the refresh stage stopped using INDICATOR_TRAVEL, so its resting " +
                "place is a copied number again",
            stage.contains("INDICATOR_TRAVEL")
        )
        assertFalse(
            "the hand-copied travel duplicate is back",
            stage.contains("private val IndicatorTravel")
        )
    }

    /**
     * The Motion sample replays on re-tap and waits for resume, like the
     * refresh stage beside it.
     */
    @Test
    fun `the motion sample replays on chip tap and is gated on resumed`() {
        val motion = code("$settingsDir/MotionSection.kt")
        val sample = motion.substringAfter("internal fun MotionSample")
        assertTrue(
            "tapping the selected motion chip no longer replays the sample",
            motion.contains("previewRun++") && sample.contains("run")
        )
        assertTrue(
            "the motion sample lost its resumed gate and plays out unseen " +
                "while the app is backgrounded",
            sample.contains("rememberIsResumed") && sample.contains("if (!resumed)")
        )
    }

    /**
     * A named joke preview is shown in its own register.
     *
     * The host passed `golden = false` unconditionally for exact-line
     * previews, so a saved golden favourite was previewed ordinary.
     */
    @Test
    fun `a named joke preview derives its golden styling from the pool`() {
        val host = source(
            "app/src/main/java/com/anisequel/ui/components/JokeToastHost.kt"
        )
        assertTrue(
            "the joke preview path stopped asking the pool whether the line " +
                "is golden",
            host.contains("AppJokes.isGoldenLine(line)")
        )
    }

    /**
     * Every `SettingsButton` variant stands on the 48dp floor without pinning
     * its label into a fixed height.
     *
     * The filled variants used a fixed `height(48.dp)` while Text grew; at the
     * largest reading scale the fixed variants clipped their own label.
     */
    @Test
    fun `the settings button floor is a minimum height on every variant`() {
        val button = code("$settingsDir/SettingsButton.kt")
        assertTrue(
            "the settings button lost its heightIn floor",
            button.contains("Modifier.heightIn(min = 48.dp)")
        )
        assertFalse(
            "a fixed 48dp height is back, clipping labels at large text sizes",
            button.contains("Modifier.height(48.dp)")
        )
    }

    /**
     * Settings buttons use the Material 3 Expressive overloads, not a hand-rolled
     * corner spring. The library owns the shape morph and its motion tokens; the
     * shared helpers only name the two endpoints.
     */
    @Test
    fun `settings buttons use Material 3 Expressive shape morphs`() {
        val button = code("$settingsDir/SettingsButton.kt")
        assertTrue(
            "the shared settings button no longer uses ButtonShapes",
            button.contains("ButtonShapes") && button.contains("settingsButtonShapes()")
        )
        assertTrue(
            "the tonal variant is a plain Button again instead of FilledTonalButton",
            button.contains("FilledTonalButton(")
        )
        assertTrue(
            "the expressive shape pair is not passed to the button overloads",
            button.contains("shapes = shapes")
        )
        assertFalse(
            "a hand-rolled corner animation is back beside the library's shape morph",
            button.contains("animateDpAsState(")
        )
        assertTrue(
            "preview buttons lost the expressive shape pair",
            code("$settingsDir/ThemePreviewCard.kt").contains("settingsSmallButtonShapes()")
        )
        assertTrue(
            "settings icon buttons lost the expressive shape pair",
            code("$settingsDir/SettingsHub.kt").contains("settingsIconButtonShapes()")
        )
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
}
