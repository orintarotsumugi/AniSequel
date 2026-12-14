package com.anisequel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The wiring a JVM can see for nested title pages.
 *
 * The back stack itself is tested in [DetailSubjectStackTest]; this pins the two
 * places the window has to use it. Without the push, a relation still replaces the
 * page but Back has nothing to return to. Without the pop, the stack is dead code.
 * The recommendation preview is the one host that used to unmount the whole window
 * while a relation's id resolved, taking the stack with it.
 */
class DetailNestedBackTest {

    private val root = findProjectRoot()

    private fun source(path: String): String = File(root, path).readText()
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    private val sheet = source(
        "app/src/main/java/com/anisequel/ui/components/detail/SequelDetailSheet.kt"
    )
    private val recommendation = source(
        "app/src/main/java/com/anisequel/ui/screens/recommend/RecommendationMediaSheet.kt"
    )
    private val page = source(
        "app/src/main/java/com/anisequel/ui/components/detail/SequelDetailPage.kt"
    )

    @Test
    fun `a relation is pushed before the host is asked to resolve it`() {
        val open = sheet
            .substringAfter("val openNestedTitle")
            .substringBefore("LaunchedEffect(subject)")

        assertTrue(
            "the window does not keep the page it replaces:\n$open",
            open.contains("subjectStack.push(AnimeDetailSubject.Media(node))")
        )
        assertTrue(
            "the pushed page is not the one the host is asked to resolve:\n$open",
            open.contains("onOpenMedia(node)")
        )
        assertTrue(
            "the page does not draw the top of the history:\n$sheet",
            sheet.contains("SequelDetailPage(\n            subject = shownSubject")
        )
    }

    @Test
    fun `Back unwinds the page before it closes the window`() {
        val dismiss = sheet
            .substringAfter("onDismissRequest = {")
            .substringBefore("properties = DialogProperties")
        val unwind = dismiss.indexOf("subjectStack.canGoBack")
        val close = dismiss.indexOf("else -> handleDismiss()")

        assertTrue("the dismissal request has no page branch:\n$dismiss", unwind >= 0)
        assertTrue("the dismissal request has no close branch:\n$dismiss", close >= 0)
        assertTrue(
            "the page branch comes after the close branch, so Back closes the window first:\n" +
                dismiss,
            unwind < close
        )
        val branch = dismiss.substring(unwind, close)
        assertTrue("Back does not pop the page:\n$branch", branch.contains("subjectStack.pop()"))
        assertTrue(
            "Back leaves the host pointing at the page it just left:\n$branch",
            branch.contains("onOpenMedia(subjectStack.current.media)")
        )
    }

    @Test
    fun `a host reselection is adopted, not only refreshed in place`() {
        // The person sheet's appearance tap reaches this window as the host
        // pointing its subject at a new title. Refresh-only adoption kept the
        // page underneath, so the person page closed over nothing opening.
        val adopt = sheet
            .substringAfter("LaunchedEffect(subject)")
            .substringBefore("val context")

        assertTrue(
            "the host subject is only ever refreshed in place, so a title " +
                "selected from a person page never replaces the page underneath:\n$adopt",
            adopt.contains("subjectStack.adoptExternal(subject)")
        )
        assertFalse(
            "the refresh-only adoption that swallowed person-page taps is back:\n$adopt",
            adopt.contains("subjectStack.replaceCurrent(subject)")
        )
    }

    @Test
    fun `opening My Entry closes the Comments page underneath it`() {
        val edit = page
            .substringAfter("onEditEntry = {")
            .substringBefore("}")
        val closeComments = edit.indexOf("onShowCommentsChange(false)")
        val openEntry = edit.indexOf("onShowEntrySheetChange(true)")

        assertTrue(
            "My Entry no longer opens the editor: " + edit,
            openEntry >= 0
        )
        assertTrue(
            "My Entry is opened without closing Comments, so the editor is drawn " +
                "over the thread and dismissing it uncovers a page the reader had " +
                "already left: " + edit,
            closeComments >= 0 && closeComments < openEntry
        )
    }

    @Test
    fun `the selected detail page is remembered for every title`() {
        val watchOrder = page
            .substringAfter("DetailPageTab.WATCH_ORDER ->")
            .substringBefore("DetailPageTab.COMMENTS ->")
        val openRelation = watchOrder
            .substringAfter("onOpenMedia = onOpenMedia")
            .substringBefore("onClose =")
        assertTrue(
            "tab selection is not held in a per-title state map:\n$sheet",
            sheet.contains("remember { DetailPageTabMemory() }")
        )
        assertTrue(
            "the current detail page is not selected from the drawn title's namespace:\n$sheet",
            sheet.contains("selectedFor(shownSubject.media.namespaceKey)")
        )
        assertTrue(
            "selecting Comments does not save it for the drawn title:\n$sheet",
            sheet.contains("detailTabMemory.select(shownSubject.media.namespaceKey, DetailPageTab.COMMENTS)")
        )
        assertTrue(
            "selecting Watch Order does not save it for the drawn title:\n$sheet",
            sheet.contains("detailTabMemory.select(shownSubject.media.namespaceKey, DetailPageTab.WATCH_ORDER)")
        )
        assertTrue(
            "the Watch Order relation hop clears the old title's saved tab:\n$openRelation",
            watchOrder.contains("onOpenMedia = onOpenMedia") &&
                !openRelation.contains("onShowWatchOrderChange(false)")
        )
    }

    @Test
    fun `detail tabs animate directionally and retain saveable state by title`() {
        val transitions = File(
            root,
            "app/src/main/java/com/anisequel/ui/components/detail/DetailPageTransitions.kt"
        ).readText().replace(Regex("""/\*[\s\S]*?\*/"""), "")

        assertTrue(
            "the page swap has no directional animated-content transition:\n$page",
            page.contains("targetState = visibleTab") && page.contains("detailTabTransition()")
        )
        assertTrue(
            "each title and tab needs its own saved Compose state:\n$page",
            page.contains("SaveableStateProvider(\"\${media.namespaceKey}:\${tab.name}\")")
        )
        assertTrue(
            "tab movement must follow the app's shared fast motion tokens:\n$transitions",
            transitions.contains("ExpressiveMotion.FastSpatialOffset") &&
                transitions.contains("ExpressiveMotion.FastEffects")
        )
        assertTrue(
            "the full-screen lists must not animate their measured height:\n$transitions",
            transitions.contains("(enter togetherWith exit).using(null)")
        )
    }

    @Test
    fun `the recommendation preview keeps the window mounted across a relation`() {
        assertTrue(
            "the loaded page is keyed by the current id again, so a relation clears it",
            recommendation.contains(
                "var media by remember(mediaId) { mutableStateOf<MediaNode?>(null) }"
            )
        )
        assertFalse(
            "the request clears the page before it resolves, destroying the back stack",
            recommendation.contains("media = null")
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
