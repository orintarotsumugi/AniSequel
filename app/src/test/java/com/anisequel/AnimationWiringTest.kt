package com.anisequel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Source-level guards for the animation fixes that do not need a device to prove.
 *
 * The Compose UI test source set is not available in this development environment,
 * but these failures are still structural: an infinite clock must be gated by the
 * window and lifecycle, and its animated value must be consumed by a draw modifier,
 * not read while composing the whole screen.
 */
class AnimationWiringTest {

    private val root = findProjectRoot()

    private fun source(path: String): String = File(root, path).readText()
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    @Test
    fun `empty orb stops when it is outside the window`() {
        val code = source(
            "app/src/main/java/com/anisequel/ui/components/expressive/ExpressiveVisuals.kt"
        )

        assertTrue("the orb must observe its window bounds", code.contains("onGloballyPositioned"))
        assertTrue("visibility must use window coordinates", code.contains("boundsInWindow"))
        assertTrue(
            "the morph branch must be disabled off-screen",
            code.contains("!visibleInWindow")
        )
    }

    @Test
    fun `backdrop drift is lifecycle gated and consumed in the draw phase`() {
        val code = source("app/src/main/java/com/anisequel/ui/components/PannableBackdrop.kt")

        assertTrue("drift must stop behind a paused Activity", code.contains("rememberIsResumed()"))
        assertTrue(
            "drift must stop when the banner has scrolled out of the window",
            code.contains("boundsInWindow") && code.contains("visibleInWindow")
        )
        val drawPhase = code.substringAfter(".graphicsLayer {")
        assertTrue(
            "the infinite phase must be read inside graphicsLayer",
            drawPhase.contains("driftPhase?.value")
        )
        assertFalse(
            "the old composition-time transform must not survive",
            code.substringBefore(".graphicsLayer {").contains("drift = driftPhase")
        )
    }

    @Test
    fun `the profile banner is still`() {
        val code = source(
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileHeaderCard.kt"
        )

        assertFalse(
            "the automatic sweep restarted from the middle after a visible jump; a " +
                "profile banner must not move on its own",
            code.contains("drift = true")
        )
        assertTrue("the banner is still drawn through PannableBackdrop", code.contains("PannableBackdrop("))
    }

    @Test
    fun `profile chart bars read their animated width while drawing`() {
        val code = source(
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileChartComponents.kt"
        )

        assertTrue("the chart bar must keep the animation State", code.contains("val width = animateFloatAsState"))
        assertTrue("the chart bar must read width in drawBehind", code.contains("width.value"))
        assertFalse("a chart bar must not delegate its draw-only animation in composition", code.contains("val width by"))
    }

    /**
     * A press has to scale the thing the finger is on, not the text inside it.
     *
     * `bouncyPress` is a `graphicsLayer`, and a layer transforms only what is
     * drawn inside it. Installed after `.clip(...).background(...)` - which a score
     * of call sites had done - the press layer contains the label while the pill's
     * own surface is drawn outside it, so a tap shrank the label inside a shape
     * that never moved. This walks each call site's modifier chain and fails on a
     * press installed behind a fill; the shared rule is documented on
     * [com.anisequel.ui.components.expressive.bouncyPress].
     */
    @Test
    fun `press springs wrap the surface they press`() {
        val offenders = mutableListOf<String>()
        File(root, "app/src/main/java").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val code = source(file.relativeTo(root).path)
                Regex("""\.bouncyPress\s*\(""").findAll(code).forEach { match ->
                    val chain = modifiersBefore(code, match.range.first)
                    val fill = chain.firstOrNull { it in surfaceModifiers }
                    if (fill != null) {
                        val line = code.take(match.range.first).count { it == '\n' } + 1
                        offenders += "${file.name}:$line after .$fill("
                    }
                }
            }

        assertTrue(
            "bouncyPress is installed after a surface modifier at $offenders. A " +
                "graphicsLayer transforms only what is drawn inside it, so the press " +
                "scales the label while the pill's own surface stays put. Move the " +
                "press before the clip and the fill.",
            offenders.isEmpty()
        )
    }

    /**
     * The modifier calls chained into the expression whose `.bouncyPress` starts at
     * [pressIndex], nearest last.
     *
     * The earlier version of the test above walked lines upward while they began
     * with `.`, which missed `.background(` as soon as its arguments wrapped onto
     * the next line and missed `.drawBehind { ... }` entirely because it only knew
     * the word `background`. This walks the balanced call chain backwards instead.
     * String literals are blanked first so a `)` or `}` in a label cannot unbalance
     * the walk, and the walk stops at the chain root (`Modifier` or a parameter) so
     * a `border` on a surrounding variable is not attributed to the press.
     */
    private fun modifiersBefore(code: String, pressIndex: Int): List<String> {
        val masked = maskLiterals(code)
        val names = ArrayDeque<String>()
        var cursor = pressIndex - 1
        while (true) {
            cursor = skipWhitespaceBack(masked, cursor)
            if (cursor < 0) break
            while (cursor >= 0 && (masked[cursor] == ')' || masked[cursor] == '}')) {
                cursor = skipBalancedBack(masked, cursor)
                cursor = skipWhitespaceBack(masked, cursor)
            }
            if (cursor < 0 || !masked[cursor].isIdentifierPart()) break
            val end = cursor
            while (cursor >= 0 && masked[cursor].isIdentifierPart()) cursor--
            val name = masked.substring(cursor + 1, end + 1)
            if (name == "Modifier") break
            names.addFirst(name)
            cursor = skipWhitespaceBack(masked, cursor)
            if (cursor < 0 || masked[cursor] != '.') break
            cursor--
        }
        return names.toList()
    }

    private val surfaceModifiers = setOf(
        "background",
        "border",
        "drawBehind",
        "drawWithCache",
        "drawWithContent",
        "shadow"
    )

    private fun Char.isIdentifierPart(): Boolean = isLetterOrDigit() || this == '_'

    private fun skipWhitespaceBack(code: String, from: Int): Int {
        var i = from
        while (i >= 0 && code[i].isWhitespace()) i--
        return i
    }

    private fun skipBalancedBack(code: String, from: Int): Int {
        val close = code[from]
        val open = if (close == ')') '(' else '{'
        var depth = 0
        var i = from
        while (i >= 0) {
            if (code[i] == close) depth++
            else if (code[i] == open) {
                depth--
                if (depth == 0) return i - 1
            }
            i--
        }
        return -1
    }

    private fun maskLiterals(code: String): String {
        val out = StringBuilder(code)
        var i = 0
        while (i < code.length) {
            when {
                code.startsWith("\"\"\"", i) -> {
                    val found = code.indexOf("\"\"\"", i + 3)
                    val end = if (found < 0) code.length else found + 3
                    for (j in i until end) if (out[j] != '\n') out[j] = ' '
                    i = end
                }
                code[i] == '"' || code[i] == '\'' -> {
                    val quote = code[i]
                    var end = i + 1
                    while (end < code.length) {
                        if (code[end] == '\\') { end += 2; continue }
                        if (code[end] == quote) { end++; break }
                        end++
                    }
                    val stop = minOf(end, code.length)
                    for (j in i until stop) if (out[j] != '\n') out[j] = ' '
                    i = stop
                }
                else -> i++
            }
        }
        return out.toString()
    }

    /**
     * A count may not tick past the number it is counting to.
     *
     * A spring on an `Int` interpolates the number itself, so a spatial spring's
     * overshoot is a visibly wrong value - 41 likes becoming 43 and back. The
     * counter and the like button therefore take [ExpressiveMotion.FastEffectsInt],
     * which is `NoBouncy` on every motion style. `FastSpatialInt` still exists for
     * positions; this test is about counts.
     */
    @Test
    fun `counts land on the number they show`() {
        val motion = source(
            "app/src/main/java/com/anisequel/ui/components/expressive/ExpressiveMotion.kt"
        )
        val effectsInt = motion
            .substringAfter("val FastEffectsInt", missingDelimiterValue = "")
            .substringBefore("val FastSpatialDp")
        assertTrue("no FastEffectsInt token in ExpressiveMotion", effectsInt.isNotEmpty())
        assertTrue(
            "FastEffectsInt must be NoBouncy on every style, or a count overshoots",
            effectsInt.contains("DampingRatioNoBouncy") &&
                !effectsInt.contains("DampingRatioMediumBouncy") &&
                !effectsInt.contains("DampingRatioLowBouncy")
        )

        val counter = source(
            "app/src/main/java/com/anisequel/ui/components/expressive/AnimatedCounter.kt"
        )
        assertTrue(
            "the counter must animate on FastEffectsInt",
            counter.contains("animationSpec = ExpressiveMotion.FastEffectsInt")
        )
        val likes = source("app/src/main/java/com/anisequel/ui/components/EngagementAction.kt")
        assertTrue(
            "a like count must animate on FastEffectsInt",
            likes.contains("animationSpec = ExpressiveMotion.FastEffectsInt")
        )
    }

    /**
     * A one-line crossfade must not animate its own box.
     *
     * These three swap content whose size was already known - tabular digits, one
     * 24dp icon, one 44dp rail - and the default `SizeTransform` measured both
     * copies on every frame to animate a size that never changed. `using null` is
     * the same fix the count badge carries.
     */
    @Test
    fun `fixed-size crossfades drop the box animation`() {
        listOf(
            "app/src/main/java/com/anisequel/ui/components/expressive/AnimatedCounter.kt",
            "app/src/main/java/com/anisequel/ui/screens/login/IconCarousel.kt"
        ).forEach { path ->
            assertTrue(
                "$path still animates the box of a fixed-size swap; add `using null`",
                source(path).contains("using null")
            )
        }
    }

    /**
     * The artwork viewer's disclosure is not exempt from the motion setting.
     *
     * It was the one `AnimatedVisibility` left on `fadeIn()`/`expandVertically()`
     * defaults, which are Compose's own tween and spring: the reader's Motion style
     * never reached it and `INSTANT` still animated it.
     */
    @Test
    fun `the cover viewer disclosure follows the motion tokens`() {
        val details = source(
            "app/src/main/java/com/anisequel/ui/components/detail/CoverViewerDetails.kt"
        )
        assertTrue(
            "the disclosure must fade on the effects token",
            details.contains("fadeIn(ExpressiveMotion.FastEffects)")
        )
        assertTrue(
            "the disclosure must expand on the size token",
            details.contains("expandVertically(animationSpec = ExpressiveMotion.FastSpatialSize)")
        )
        assertFalse(
            "the default enter/exit pair ignored the motion style",
            details.contains("enter = fadeIn() + expandVertically()")
        )
    }

    /**
     * A cancelled swipe must not settle outside its own button.
     *
     * The drag offset was returned on `PressSpatial`, a bouncy spring, so it
     * travelled below zero at the end of every cancelled drag and drew the fill a
     * few dp left of its clip. The settle is non-overshooting now, and the drawing
     * side clamps at zero as well.
     */
    @Test
    fun `the swipe settle cannot overshoot`() {
        val gestures = source(
            "app/src/main/java/com/anisequel/ui/components/cards/QuickAddGestures.kt"
        )
        assertTrue(
            "the drag must settle on a non-overshooting spring",
            gestures.contains("dragOffset.animateTo(0f, ExpressiveMotion.FastEffects)")
        )
        assertFalse(
            "a bouncy settle takes the fill below its own container",
            gestures.contains("dragOffset.animateTo(0f, ExpressiveMotion.PressSpatial)")
        )
        val button = source(
            "app/src/main/java/com/anisequel/ui/components/cards/HoldAndSwipePlanningButton.kt"
        )
        assertTrue(
            "the drawn offset must be clamped at the button's edge",
            button.contains("dragOffset.value.coerceAtLeast(0f)")
        )
    }

    /**
     * The portrait viewer's chrome was the one `AnimatedVisibility` still on
     * bare `fadeIn()`/`fadeOut()` defaults after the cover viewer's disclosure
     * was pinned to the tokens: Compose's own default spec, so the reader's
     * Motion style never reached it and `INSTANT` still faded.
     */
    @Test
    fun `the portrait chrome follows the motion tokens`() {
        val code = source(
            "app/src/main/java/com/anisequel/ui/components/detail/PersonPortraitViewer.kt"
        )

        assertTrue(code.contains("fadeIn(ExpressiveMotion.FastEffects)"))
        assertTrue(code.contains("fadeOut(ExpressiveMotion.FastEffects)"))
        assertFalse("bare defaults ignore the motion style", code.contains("fadeIn()"))
        assertFalse(code.contains("fadeOut()"))
    }

    /**
     * A `SizeTransform(clip = false)` with no spec lambda springs the container
     * on Material's default spec — not a token, and not `snap()` under
     * `INSTANT`. `ExpressiveButtons`' loading swap already carried the size
     * token; the three theme-song swaps now carry it the same way.
     */
    @Test
    fun `content size transforms ride the size token`() {
        listOf(
            "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongsBrowser.kt",
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoThemeSongsSection.kt",
            "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongDetailSheet.kt"
        ).forEach { path ->
            val code = source(path)
            assertTrue(
                "$path animates its box on a bare SizeTransform",
                code.contains("ExpressiveMotion.FastSpatialSize")
            )
            assertFalse(
                "$path still has a default-spec SizeTransform",
                code.contains("SizeTransform(clip = false))")
            )
        }
    }

    /**
     * The refresh-interval headline animated on the *draft*: every stop a
     * drag crossed restarted the `AnimatedContent`, so a fast multi-stop drag
     * held the value perpetually mid-fade with both copies composed. The
     * pulse retargets from its current value instead, and the text swaps
     * plainly — an animation on a value that changes per tick is the class
     * AGENTS §3 bans.
     */
    @Test
    fun `the refresh-interval preview is not animated per stop`() {
        val code = source(
            "app/src/main/java/com/anisequel/ui/screens/settings/RefreshIntervalPicker.kt"
        )

        assertFalse(
            "the draft preview must not drive an AnimatedContent per stop crossed",
            code.contains("AnimatedContent(")
        )
        assertTrue(code.contains("valuePulse"))
    }

    @Test
    fun `bound slider syncs after composition`() {
        val code = source("app/src/main/java/com/anisequel/ui/components/BoundSliderState.kt")

        assertTrue("external slider writes need a SideEffect", code.contains("SideEffect"))
        assertTrue("the sync must avoid redundant state writes", code.contains("state.value != value"))
    }

    /**
     * An `AnimatedContent` content lambda may emit exactly one layout child.
     *
     * Its measure policy places *every* measurable at `contentAlignment` inside the
     * largest size - it is a Box with one position, not a Column - so a lambda that
     * emits several composables as siblings draws them all at the same origin.
     *
     * 2.5.4 put the Settings shelf inside one: the account card, three section
     * labels and three groups were siblings of the `else` branch, so every card
     * landed on top of every other. The shelf showed one group - "Device Manager",
     * "Updates", "About & support" - because the last one drawn was on top, and the
     * six cards above it in the list were under it and untappable. 2.5.3 was fine
     * because the swap was a plain `if`; the crossfade was the regression.
     *
     * So this pins both halves: no animated container around the search/shelf swap,
     * and the shelf still drawn from the column it belongs to - otherwise the first
     * assertion passes trivially on a screen with the shelf deleted.
     */
    @Test
    fun `the settings shelf is not the content of an animated container`() {
        val screen = source(
            "app/src/main/java/com/anisequel/ui/screens/settings/SettingsScreen.kt"
        )
        val root = source(
            "app/src/main/java/com/anisequel/ui/screens/settings/SettingsHubRoot.kt"
        )

        assertFalse(
            "the search/shelf swap must stay a plain `if`: `AnimatedContent` places the " +
                "content lambda's direct children on top of each other, which is what " +
                "collapsed the whole shelf onto its last group",
            (screen + root).contains("targetState = searching")
        )
        assertTrue(
            "the swap must still be a conditional in the scroll column",
            root.contains("if (searching) {")
        )
        assertTrue(
            "the shelf must still draw its cards",
            root.contains("SettingsAccountCard(") &&
                root.contains("SettingsHubGroup(") &&
                root.contains("SettingsSectionLabel(group.label)")
        )
    }

    /**
     * An arriving inbox row must not be faded twice.
     *
     * `NotificationEntrance` fades each card in; `animateItem()`'s default does too,
     * and the two multiplied - a new row arrived at the square of the curve its
     * neighbours were on. The bare call also used inline springs, so a reader who had
     * asked for Instant motion still got rows sliding.
     */
    @Test
    fun `an inbox row is faded by its entrance and not by the list`() {
        val code = source(
            "app/src/main/java/com/anisequel/ui/screens/notifications/NotificationCenterScreen.kt"
        )
        val row = source(
            "app/src/main/java/com/anisequel/ui/screens/notifications/NotificationRow.kt"
        )

        assertTrue("both halves of the list must use it", code.contains("notificationRowPlacement()"))
        assertTrue(
            "the list must not add a second fade in",
            row.contains("fadeInSpec = null")
        )
        assertTrue(
            "the exit belongs to the list, because the entrance is gone by then",
            row.contains("fadeOutSpec = ExpressiveMotion.ListItemFadeOut")
        )
        assertFalse(
            "the bare default fades in and ignores the motion style",
            code.contains("Modifier.animateItem()") || row.contains("Modifier.animateItem()")
        )
    }

    /**
     * First-run setup is the app's first impression, and it used to animate the
     * whole theme on every tap.
     *
     * The draft preview is a nested theme, so its 48-role cross-fade ran inside
     * the page beside the chips; the chips themselves also started a colour,
     * scale and corner-radius spring per choice. Both are snapshots of a draft,
     * not live theme changes, so both must stay off. The launch theme is seeded
     * by the stored answer and must not animate the default scheme away either.
     */
    @Test
    fun setupPreviewsSnapTheirDraftTheme() {
        val previews = source(
            "app/src/main/java/com/anisequel/ui/screens/login/FirstRunSetupPreviews.kt"
        )
        assertTrue(
            "the setup preview must not cross-fade 48 roles on every chip tap",
            previews.contains("animateColors = false")
        )

        val pages = source(
            "app/src/main/java/com/anisequel/ui/screens/login/FirstRunSetupPages.kt"
        )
        assertEquals(
            "every setup chip site must skip its selection spring",
            2,
            pages.split("animateSelection = false").size - 1
        )

        val activity = source("app/src/main/java/com/anisequel/MainActivity.kt")
        assertTrue(
            "the launch must snap the default scheme until the stored one is read",
            activity.contains("animateColors = themeSettings.isLoaded")
        )
    }

    /**
     * The wizard owns the first-run screen; the app graph must not load behind it.
     *
     * `DashboardViewModel` loads in its `init`, so composing `NavHost` under the
     * opaque dialog started the viewer and list requests on the same frames as the
     * setup's own animations. The early return has to come before the graph.
     */
    @Test
    fun theSetupIsDrawnBeforeTheNavigationGraph() {
        val navigation = source("app/src/main/java/com/anisequel/ui/navigation/AppNavigation.kt")
        val early = navigation.indexOf(
            "if (onboardingCompleted == false && authState is AuthUiState.Authenticated)"
        )
        val graph = navigation.indexOf("NavHost(")
        val dashboard = navigation.indexOf("val mainDashboardViewModel")

        assertTrue("the first-run early return is missing", early >= 0)
        assertTrue("the navigation graph is missing", graph >= 0)
        assertTrue("the dashboard ViewModel is missing", dashboard >= 0)
        assertTrue(
            "the graph is composed before the setup early return, so Home loads " +
                "behind the wizard",
            early < graph
        )
        assertTrue(
            "the dashboard ViewModel is built before the setup early return, so " +
                "its init starts the viewer and list requests behind the wizard",
            early < dashboard
        )
    }

    /**
     * A typewriter that adds a fixed number of characters per frame runs at twice
     * the speed on a 120Hz panel. The greeting must derive its advance from elapsed
     * time instead, so the same sentence takes the same number of seconds everywhere.
     */
    @Test
    fun `greeting typing is paced by time rather than by frames`() {
        val code = source(
            "app/src/main/java/com/anisequel/ui/components/nova/NovaGreeting.kt"
        )

        assertTrue(
            "the greeting's reveal rate must be independent of the display",
            code.contains("GREETING_CHARS_PER_SECOND")
        )
        assertTrue(
            "the reveal must advance from elapsed nanoseconds",
            code.contains("elapsedSeconds * GREETING_CHARS_PER_SECOND")
        )
        assertFalse(
            "three characters per frame doubles the speed at 120Hz",
            code.contains("shown + 3")
        )
    }

    /**
     * The M3 loader owns an indefinite animation; leaving it composed after its card
     * scrolls away keeps asking the frame clock for work nobody can see.
     */
    @Test
    fun `the loading indicator stops outside the window`() {
        val code = source(
            "app/src/main/java/com/anisequel/ui/components/expressive/ExpressiveIndicators.kt"
        )

        assertTrue(
            "the loader must observe its window bounds",
            code.contains("rememberLoadingVisibility") && code.contains("boundsInWindow")
        )
        assertTrue(
            "the visible branch is what may run the indefinite loader",
            code.contains("visible && ExpressiveMotion.speed")
        )
    }

    /**
     * The Stats tab's header says its rows animate with the shared ExpressiveMotion
     * tokens, but every item used a bare `animateItem()`: inline springs that
     * ignored MotionStyle.INSTANT and every other style. The tokens are what keep
     * the Statistics screen on the same motion style as the rest of the app.
     */
    @Test
    fun `profile stats rows animate with the shared motion tokens`() {
        val code = source(
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileStatsTab.kt"
        )

        assertFalse(
            "a bare animateItem() uses inline springs and ignores MotionStyle",
            code.contains("Modifier.animateItem()")
        )
        listOf(
            "placementSpec = ExpressiveMotion.DefaultSpatialOffset",
            "fadeInSpec = ExpressiveMotion.ListItemFadeIn",
            "fadeOutSpec = ExpressiveMotion.ListItemFadeOut"
        ).forEach { token ->
            assertEquals(
                "every stats list item must use `$token`",
                20,
                code.split(token).size - 1
            )
        }
    }

    private fun findProjectRoot(): File {
        var candidate = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (!File(candidate, "gradle.properties").isFile) {
            candidate = candidate.parentFile ?: error("could not locate project root")
        }
        return candidate
    }
}
