package com.anisequel

import com.anisequel.ui.components.detail.info.DOCKED_BAR_AT
import com.anisequel.ui.components.detail.info.LOCKUP_FADE_FROM
import com.anisequel.ui.components.detail.info.LOCKUP_FADE_TO
import com.anisequel.ui.components.detail.info.infoEntranceStartsOpen
import com.anisequel.ui.components.detail.info.lockupAlpha
import com.anisequel.ui.components.detail.info.sectionRevealStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Info page's scroll-derived state must not outlive the title it was derived for.
 *
 * ## What was broken
 *
 * The Info page derived two things from the `LazyListState`:
 *
 * ```kotlin
 * val collapse = remember(listState, collapseDistance) { derivedStateOf { ... } }
 * val showFloatingBar by remember { derivedStateOf { collapse.value > DOCKED_BAR_AT } }
 * ```
 *
 * The first is keyed; the second is not. `SequelDetailSheet` hands the page a
 * **different `LazyListState` for every title** - it keys the state on
 * `subject.mediaId` so that following a relation starts the new title at the top
 * instead of inheriting the old one's scroll offset - so opening a relation rebuilds
 * `collapse` against the new state while an unkeyed `remember` keeps the *first*
 * `derivedStateOf` it was ever handed. That one's lambda closes over the old list
 * state, which is detached by then and keeps its last value.
 *
 * ## What that looked like
 *
 * The reader is always *past* the hero when they open a relation - the relation row
 * is a dozen sections down - so the old state read `1f`, the threshold stayed
 * exceeded, and the new title opened with its hero at the top **and** the docked
 * bar already drawn over it.
 *
 * The hero and `InfoFloatingBar` each carry their own "Open on AniList" and
 * "Close" controls, deliberately - one belongs to the hero and one to the bar, and
 * they hand over as the page scrolls (see `DOCKED_BAR_AT` and `LOCKUP_FADE_FROM`
 * in `InfoMotion.kt`). Drawn together they are two of each in the same corner of a
 * page whose entire answer to "how do I get out of here" is one of them.
 *
 * ## Why this is a test and not a note
 *
 * The failing edit is a removed argument from a `remember` call. It compiles, it
 * reads as an ordinary "no keys needed" memo, and nothing about the diff looks like
 * it could draw a second copy of a button. The invariant is also a Compose rule
 * rather than an app rule - a `derivedStateOf` built in an unkeyed `remember` reads
 * whatever value was current when the group was created, forever - so the same
 * shape anywhere in this page would fail the same way with a different symptom.
 *
 * ## What it checks
 *
 * Every `remember` in the Info page that builds a `derivedStateOf` has to declare at
 * least one key. `derivedStateOf` is a read, and a read is only re-evaluated when
 * what it reads is; without a key there is nothing that can tell the memo the value
 * it holds is no longer the one it wants.
 *
 * This is a source-level assertion because there is no JVM Compose harness here -
 * `androidx.compose.ui.test.junit4` is an `androidTestImplementation` only, and
 * adding a Compose test runtime to the unit-test source set for one assertion would
 * cost far more than the guard is worth. Same approach as
 * `MinimumSdkReachabilityTest` and `VectorIconsTest`.
 */
class InfoFloatingBarKeyingTest {

    private val infoPage = File(
        findProjectRoot(),
        "app/src/main/java/com/anisequel/ui/components/detail/info/InfoScroll.kt"
    )

    private val infoHero = File(
        findProjectRoot(),
        "app/src/main/java/com/anisequel/ui/components/detail/info/NovaInfoHero.kt"
    )

    private val infoListPage = File(
        findProjectRoot(),
        "app/src/main/java/com/anisequel/ui/components/detail/info/NovaInfoPage.kt"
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

    /**
     * `remember { derivedStateOf { ... } }` with nothing between the braces of the
     * `remember` call, over whatever follows it on the line or lines after.
     *
     * Deliberately narrow: it matches the unkeyed form only, so a correctly keyed
     * `remember(collapse) { derivedStateOf { ... } }` is not a match and does not
     * have to be allowed for.
     */
    private val unkeyedDerivedState = Regex(
        """remember\s*\{\s*(?:\n\s*)?derivedStateOf"""
    )

    @Test
    fun `no derived scroll state in the Info page is remembered without a key`() {
        assertTrue(
            "could not read ${infoPage.path}; this guard silently passing on a " +
                "missing file is the same failure it exists to prevent",
            infoPage.isFile
        )
        val source = infoPage.readText()

        val unkeyed = unkeyedDerivedState.findAll(source).map { match ->
            // A short window from the match, enough to name the declaration in a
            // failure without dumping the whole page.
            source.substring(
                match.range.first,
                (match.range.first + 120).coerceAtMost(source.length)
            ).substringBeforeLast('\n')
        }.toList()

        assertTrue(
            "every `derivedStateOf` built in a `remember` on the Info page has to " +
                "declare the value it reads as a key. An unkeyed one keeps the " +
                "state it was created with, so opening a relation - which gives " +
                "the page a new LazyListState - left the docked bar drawn over " +
                "the new title's hero, putting a second \"Open on AniList\" and a " +
                "second \"Close\" in the same corner of the screen:\n" +
                unkeyed.joinToString("\n\n") { "  $it" },
            unkeyed.isEmpty()
        )
    }

    /**
     * Names the fix, so a regression is a changed line rather than a broad
     * "something is unkeyed" failure.
     */
    @Test
    fun `the floating bar's threshold is keyed on the collapse it reads`() {
        val source = infoPage.readText()

        assertTrue(
            "`showFloatingBar` must be remembered with `collapse` as a key - that " +
                "is what rebuilds the threshold when the page is given another " +
                "title's scroll state:\n$source",
            source.contains("remember(collapse) {")
        )
    }

    /**
     * The handover the constants describe has to actually be read.
     *
     * [LOCKUP_FADE_FROM] and [LOCKUP_FADE_TO] lived in `InfoMotion.kt` while only
     * the bar's [DOCKED_BAR_AT] was consulted, so the hero's title stayed at full
     * strength behind a docked bar already printing the same title. This pins the
     * curve and the line that applies it.
     */
    @Test
    fun `the hero lockup fades before the docked bar has finished arriving`() {
        assertEquals(1f, lockupAlpha(0f), 0f)
        assertEquals(1f, lockupAlpha(LOCKUP_FADE_FROM), 0f)
        assertEquals(0f, lockupAlpha(LOCKUP_FADE_TO), 0f)

        val atBar = lockupAlpha(DOCKED_BAR_AT)
        assertTrue(
            "the docked bar arrives inside the lockup's fade window; the lockup " +
                "must still be visible then, not already gone: $atBar",
            atBar > 0f && atBar < 1f
        )

        assertTrue("could not read ${infoHero.path}", infoHero.isFile)
        assertTrue(
            "the hero's lockup no longer reads `lockupAlpha(collapse())`; the " +
                "fade constants are dead again and the title will sit behind the " +
                "docked bar.",
            infoHero.readText().contains("lockupAlpha(collapse())")
        )
    }

    /**
     * Back to a scrolled title must not reopen the entrance gate.
     *
     * The sheet remembers one `LazyListState` per title, so returning from a
     * relation composes the page against a state that is still down the list.
     * Initialising the gate to `true` for every new composition let the first
     * frame after Back treat that restored offset as an opening and replay the
     * card fades.
     */
    @Test
    fun `a restored scrolled title does not reopen its entrance gate`() {
        assertTrue(
            "a brand-new title list starts at its top and should stagger its sections",
            infoEntranceStartsOpen(0, 0)
        )
        assertTrue(
            "a restored title whose saved state is past the top must start closed, " +
                "so cards composed on the first frame after Back do not fade and rise",
            !infoEntranceStartsOpen(3, 0) && !infoEntranceStartsOpen(0, 180)
        )
        assertTrue("could not read ${infoListPage.path}", infoListPage.isFile)
        val source = infoListPage.readText()
        assertTrue(
            "the entrance gate is initialised from the list's own position again, " +
                "so Back to a scrolled title lets sections replay their entrance",
            source.contains("infoEntranceStartsOpen(") &&
                source.contains("listState.firstVisibleItemIndex") &&
                source.contains("listState.firstVisibleItemScrollOffset")
        )
    }

    /**
     * A section first composed while scrolling must not replay the opening.
     *
     * LazyColumn composes only what is near the viewport, so a section first
     * reached ten seconds later used to start its own fade-and-rise under the
     * reader's finger. The gate is read once, at first composition.
     */
    @Test
    fun `a section first composed after scrolling starts settled`() {
        assertEquals(
            "a section composed for the page's opening still starts hidden",
            0f,
            sectionRevealStart(played = false, entranceOpen = true),
            0f
        )
        assertEquals(
            "a section first composed after the gate closed must start settled",
            1f,
            sectionRevealStart(played = false, entranceOpen = false),
            0f
        )
        assertEquals(
            "a section whose reveal already played must start settled",
            1f,
            sectionRevealStart(played = true, entranceOpen = true),
            0f
        )

        assertTrue("could not read ${infoListPage.path}", infoListPage.isFile)
        val source = infoListPage.readText()
        assertTrue(
            "the page no longer closes `LocalInfoEntranceOpen` when the list " +
                "leaves the top; every section scrolled into view will animate " +
                "again.",
            source.contains("entranceOpen = false") &&
                source.contains("LocalInfoEntranceOpen provides entranceOpen")
        )
    }
    /**
     * A same-tab return must keep the closed entrance gate, while a different
     * title must start from its own position. The gate was remembered only on
     * the listState, and AnimatedContent disposes the page on a tab switch;
     * returning recreated the gate true and replayed the stagger over every
     * section. rememberSaveable inside the page's SaveableStateProvider keeps it
     * for the same title/tab and drops it for the next one.
     */
    @Test
    fun `the entrance gate survives a same-tab return and resets per namespace`() {
        val source = infoListPage.readText()
        assertTrue(
            "the entrance gate must be saveable per namespace so a tab return " +
                "does not reopen the page entrance animation",
            source.contains("rememberSaveable(media.namespaceKey, listState)")
        )
        assertTrue(
            "the scroll watcher must follow the same namespace as the gate",
            source.contains("LaunchedEffect(listState, media.namespaceKey)")
        )
    }

}