package com.anisequel

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The motion rules that a screenshot cannot show, pinned as source.
 *
 * There is no Compose test runtime here - no `createComposeRule`, no clock to
 * advance - so a bug in an animation is only ever visible on a device, which is
 * exactly how each of these reached a build. Every assertion below is the shape
 * of a failure that shipped, not a preference: read the doc on the test, then the
 * inline comment at the site.
 *
 * Comments are stripped before scanning, because several of the sites *describe*
 * the code they replaced. A `//` mention of `12f` is not a pixel translation, and
 * a doc that says "this used to be SuperBouncy" must not fail the rule that says
 * it may not be.
 */
class AnimationDisciplineTest {

    private val root = findProjectRoot()

    private fun ui(path: String): String =
        codeOnly(File(root, "app/src/main/java/com/anisequel/ui/$path").readText())

    /**
     * Two gestures, two switches.
     *
     * `quickAddGestures` opened with `if (!holdEnabled) return this`, so the
     * swipe it built forty lines later was unreachable whenever the hold was off:
     * a reader who turned the hold off (or a card that passed `holdEnabled =
     * false` while a write was in flight) lost the sideways gesture as well, and
     * the two settings behaved as one. The early return is the failure.
     */
    @Test
    fun `switching the hold off does not take the swipe with it`() {
        val code = ui("components/cards/QuickAddGestures.kt")

        assertFalse(
            "an early return for !holdEnabled makes the swipe below unreachable",
            code.contains("if (!holdEnabled) return this")
        )
        assertTrue(
            "the hold must be built as one modifier and the swipe as another",
            code.contains("val tapAndHold = if (!holdEnabled)") &&
                code.contains("val swipe = if (swipeEnabled)")
        )
        assertTrue(
            "both gestures must survive to the returned chain",
            code.contains("this.then(tapAndHold).then(swipe)")
        )
    }

    /**
     * A hold is cancelled with the gesture that started it.
     *
     * The hold's three-second clock was launched into the *screen's* scope, so a
     * cancelled pointer gesture - the row reused for another title, the page
     * left - cancelled the gesture but not the clock, and the clock then fired
     * `onAddToWatching()` for a card the reader had already left. Cancellation is
     * also not a release: `tryAwaitRelease` threw before
     * `onHoldingChange(false)` ran, so the button stayed pressed with the fill
     * frozen at whatever fraction it had reached.
     */
    @Test
    fun `a cancelled hold is cancelled with its gesture`() {
        val code = ui("components/cards/QuickAddGestures.kt")

        assertTrue(
            "the hold needs a scope that dies with the pointer input",
            Regex("pointerInput\\(mediaId, holdDurationMs\\) \\{\\s*[\\w.]*coroutineScope \\{")
                .containsMatchIn(code)
        )
        assertFalse(
            "a clock launched into the screen's scope outlives its gesture",
            code.contains("holdJob = coroutineScope.launch")
        )
        assertTrue(
            "the cancellation path must answer the press state, or the button stays pressed",
            Regex("finally \\{\\s*holdJob\\?\\.cancel\\(\\)\\s*onHoldingChange\\(false\\)")
                .containsMatchIn(code)
        )
    }

    /**
     * A wave that begins at rest has nothing to finish.
     *
     * The slider's loop computed `remaining = 1f - phase.value`, which at phase 0
     * is a *whole* turn, before its `if (!engaged) break` ever saw the state it
     * started in. So every composition of the card, and every return from the
     * background (the visibility gate is a key), waved once by itself for a
     * reader who was not touching it - the motion its KDoc promises only happens
     * under a finger.
     */
    @Test
    fun `the slider does not wave while nobody is holding it`() {
        val code = ui("components/expressive/WavyTrackSlider.kt")

        assertTrue(
            "an idle phase must return before the loop's full turn is computed",
            code.contains("if (!engaged && phase.value <= 0f) return@LaunchedEffect")
        )
    }

    /**
     * The bar grows out of the edge it slides out of.
     *
     * `scaleIn`/`scaleOut` default to `TransformOrigin.Center`, so the comment
     * that said the pill "grew out of the bottom edge" described the opposite of
     * the code: the bar shrank towards its own middle while the slide moved it up.
     * The entrance also started at 0.90 while the exit ended at 0.96, so leaving
     * was a larger move than arriving on a surface whose only travel is vertical.
     */
    @Test
    fun `the main bar scales from its bottom edge, the same amount both ways`() {
        val code = ui("navigation/MainChrome.kt")

        assertEquals(
            "both halves of the transition must share the bottom-edge hinge",
            2,
            Regex("TransformOrigin\\(0\\.5f, 1f\\)").findAll(code).count()
        )
        assertTrue("the entrance must land at the same scale the exit leaves at", code.contains("initialScale = 0.96f"))
        assertFalse("0.90 was a tenth of a full-width bar shrinking on arrival", code.contains("initialScale = 0.90f"))
    }

    /**
     * A cleared chip settles; it does not dip below its neighbours.
     *
     * The settle spring was `SuperBouncy` in both directions. On the way down -
     * 1.04 to 1 - the overshoot carries the pill *past* its resting size, so the
     * chip the reader had just cleared drew visibly smaller than the four beside
     * it and then grew back. A bounce accepts a selection; there is nothing to
     * accept about the tap that removes one.
     */
    @Test
    fun `a deselected chip does not overshoot below its resting size`() {
        val code = ui("screens/settings/SettingsChoiceChip.kt")

        assertTrue(
            "the settle scale must choose its spring per direction",
            code.contains("animationSpec = if (selected) {")
        )
        assertFalse(
            "SuperBouncy on a 1.04 to 1 spring undershoots to about 0.96",
            code.contains("animationSpec = ExpressiveMotion.SuperBouncy")
        )
    }

    /**
     * An interrupted pop has to land.
     *
     * `LaunchedEffect(active)` cancelled the heart's pop mid-spring on an unlike
     * and then returned without touching `pop`, so the control stayed drawn up to
     * a third larger for the rest of the session. The landing leg was also
     * `SuperBouncy`, arriving at 1 from above: the celebration ended by shrinking
     * the heart *below* its own size before it settled.
     */
    @Test
    fun `an interrupted like pop returns the heart to its own size`() {
        val code = ui("components/EngagementAction.kt")

        assertTrue(
            "the not-active branch must animate the pop back to 1",
            Regex("if \\(pop\\.value != 1f\\) pop\\.animateTo\\(1f, ExpressiveMotion\\.FastEffects\\)")
                .containsMatchIn(code)
        )
        assertFalse(
            "a bouncy landing from above undershoots past the resting scale",
            code.contains("pop.animateTo(1f, ExpressiveMotion.SuperBouncy)")
        )
    }

    /**
     * A card that dismisses itself must be on screen for its whole dwell.
     *
     * The recovery overlay's timer keyed on `visible` alone, so an eight-second
     * dwell kept counting while the app was behind another one: the reader came
     * back to a page that had silently moved on, and the card that explains why
     * was already gone. The haptic stays on the appearance, or a resume would buzz
     * again; only the clock is gated on the window.
     */
    @Test
    fun `the recovery card stops counting while the app is in the background`() {
        val code = ui("components/ApiRecoveryOverlay.kt")

        assertTrue("the buzz still belongs to the appearance", code.contains("LaunchedEffect(visible) {"))
        assertTrue(
            "the dwell must restart from the window being resumed",
            Regex(
                "LaunchedEffect\\(visible, resumed\\) \\{\\s*if \\(!visible \\|\\| !resumed\\) " +
                    "return@LaunchedEffect\\s*delay\\(RECOVERY_OVERLAY_MILLIS\\)"
            ).containsMatchIn(code)
        )
    }

    /**
     * The inbox row's entrance is one progress, in dp.
     *
     * The lift was a bare `12f` fed to `translationY`, which is pixels: on a 3x
     * display the card rose 4dp instead of 12, so the part of the entrance that
     * makes it read as arriving was nearly absent on the phones with the most
     * pixels. Fade, lift and scale were also three animatables on three tokens, so
     * the card finished fading while it was still rising - one arrival in two
     * stages, from ninety animatables for a screenful of thirty rows.
     */
    @Test
    fun `the inbox entrance is one progress and a dp lift`() {
        val code = ui("screens/notifications/NotificationRow.kt")

        assertFalse("a bare 12f is a pixel translation", code.contains("else 12f"))
        assertTrue("the lift must be converted from dp", code.contains("12.dp.toPx()"))
        assertTrue(
            "the entrance must be a single Animatable keyed on the group",
            Regex("val entrance = remember\\(group\\.key\\) \\{ Animatable").containsMatchIn(code)
        )
        assertEquals(
            "alpha, translation and scale must all read that one value",
            3,
            Regex("entrance\\.value").findAll(code).count()
        )
    }

    /**
     * A control's fill and its label travel together.
     *
     * `rememberStateColor` exists because a container easing while its content
     * snaps puts the *destination's* ink on the *origin's* fill for the length of
     * the transition - a pair the scheme never designed, and the lowest-contrast
     * frame in the page. The library's type switch and filter pills, the reply
     * privacy rows and the board's Add pill each did exactly that: their container
     * was animated, their label was a plain `if`. One progress feeds both roles.
     */
    @Test
    fun `an animated pill eases its label with its fill`() {
        listOf(
            "screens/library/NovaLibraryChrome.kt",
            "screens/profile/MessageDetailSheet.kt",
            "screens/tier/TierBoardChrome.kt"
        ).forEach { path ->
            val code = ui(path)

            assertTrue(
                "$path must drive its pill from one scalar progress",
                code.contains("val progress by animateFloatAsState(")
            )
            assertTrue(
                "$path animates its container but leaves its content snapping",
                Regex("val container = lerp\\(").containsMatchIn(code) &&
                    Regex("val content = lerp\\(").containsMatchIn(code)
            )
        }
    }

    /**
     * A count is not a position.
     *
     * Next Up's hero numbers animated on `FastSpatialInt`, the spatial spring:
     * on Chill, Floaty and Dreamy that spring overshoots, so a Plan of 12 drew
     * 14 in·flight and then 12 again. No frame of the overshoot is true, and
     * those three numbers are the page's entire answer to "how much is left?".
     * The effects Int spring cannot overshoot, which is why the shared counter
     * already uses it. The spatial token must not come back to this file.
     */
    @Test
    fun `next up counts on the effects spring, not the spatial one`() {
        val code = ui("screens/nextup/NovaNextUpScreen.kt")

        assertTrue(
            "the hero numbers do not count on FastEffectsInt",
            code.contains("ExpressiveMotion.FastEffectsInt")
        )
        assertFalse(
            "FastSpatialInt overshoots the number itself on the expressive " +
                "styles; a count that draws 14 on its way to 12 is lying",
            code.contains("FastSpatialInt")
        )
    }

    /**
     * A static local on an animated value recomposes the world.
     *
     * `LocalEmphasisColors` is provided from `remember(animatedColorScheme)`, so
     * it changes on every frame of a theme cross-fade. As a
     * `staticCompositionLocalOf` that invalidated the provider's entire content
     * per frame for the length of the spring - the whole app rebuilt because a
     * caption colour moved. Dynamic, it invalidates only the readers. The same
     * trap `LocalMainBarLift` already records.
     */
    @Test
    fun `the emphasis colours are a dynamic local`() {
        val code = ui("theme/EmphasisColors.kt")

        assertTrue(
            "LocalEmphasisColors lost its dynamic local",
            code.contains("= compositionLocalOf {")
        )
        assertFalse(
            "a static local here recomposes the whole app on every frame of " +
                "a theme cross-fade",
            code.contains("staticCompositionLocalOf")
        )
    }

    /**
     * A boolean-gated sheet unmounts instantly; its exit has to be asked for.
     *
     * These hosts held their sheets behind `if (open)` and flipped the boolean
     * from Apply buttons, close glyphs and a posted composer. Unmounting on the
     * flip removed the sheet window that frame - no exit, while the swipe path
     * beside it animated. Each of these now leaves through
     * `rememberSheetDismissal`, which hides the sheet first and only then reports
     * the dismissal the boolean was waiting on.
     */
    @Test
    fun `programmatic sheet closes hide before they unmount`() {
        val helper = ui("components/FullHeightSheetState.kt")
        assertTrue(
            "the shared hide-then-report dismissal is gone",
            helper.contains("fun rememberSheetDismissal(") &&
                helper.contains("sheetState.hide()")
        )

        val dashboard = ui("screens/dashboard/DashboardScreen.kt")
        assertTrue(
            "the dashboard filter sheet no longer funnels its close through the hide",
            dashboard.contains("rememberSheetDismissal(sheetState, onDismiss)") &&
                dashboard.contains("onDismiss = dismissSheet")
        )

        val library = ui("screens/library/NovaLibraryScreen.kt")
        assertTrue(
            "the library filter sheet's Apply no longer hides through the sheet",
            library.contains("rememberSheetDismissal(filterSheetState) { filterOpen = false }") &&
                library.contains("closeFilterSheet()")
        )
        assertFalse(
            "Apply flipping the boolean directly unmounts the sheet mid-air",
            library.contains("onDismiss = { filterOpen = false }")
        )

        val nextUp = ui("screens/nextup/NovaNextUpScreen.kt")
        assertTrue(
            "the next-up filter sheet's Apply no longer hides through the sheet",
            nextUp.contains("rememberSheetDismissal(filterSheetState) { showFilters = false }") &&
                nextUp.contains("closeFilterSheet()")
        )
        assertFalse(
            "Apply flipping the boolean directly unmounts the sheet mid-air",
            nextUp.contains("onDismiss = { showFilters = false }")
        )

        val person = ui("components/detail/PersonProfileSheet.kt")
        assertTrue(
            "Back on the person sheet reports the dismissal without hiding first",
            person.contains("BackHandler { dismissSheet() }") &&
                person.contains("sheetState = sheetState")
        )

        val composer = ui("screens/profile/ActivityComposerSheet.kt")
        assertTrue(
            "a successful post still unmounts the composer on the store's null",
            composer.contains("sheetState.hide()") && composer.contains("shown = null")
        )
    }

    /**
     * The demo button kept accepting taps while its own transition ran.
     *
     * `onStartDemo` was a raw `navigate`, the one plain hop in the app not routed
     * through `navigateSingle`. A second tap inside the travel pushed a second
     * demo dashboard, and Back then walked through copies of the same page that
     * looked like the button had done nothing. `launchSingleTop` is the whole
     * guard every other hop already has.
     */
    @Test
    fun `the demo dashboard cannot be pushed twice`() {
        val code = ui("navigation/AuthNavGraph.kt")

        assertTrue(
            "the demo hop lost its single-top guard",
            code.contains("navigateSingle(AppRoutes.DASHBOARD_DEMO)")
        )
        assertFalse(
            "a raw navigate here pushes one demo dashboard per tap",
            code.contains("navigate(AppRoutes.DASHBOARD_DEMO)")
        )
    }

    /**
     * The notification entrance stagger argued with the instant setting.
     *
     * Each row delayed its entrance by `index * 26L` unconditionally, so a
     * reader who had asked for no motion anywhere still watched the inbox
     * cascade in a quarter of a second at a time. `MotionStyle.INSTANT` is the
     * app-wide promise the setting exists to keep - the same gate the joke
     * typewriter and the icon carousel already honour - and a stagger is
     * decoration, so it stands down with the rest.
     */
    @Test
    fun `the notification stagger stands down under instant motion`() {
        val code = ui("screens/notifications/NotificationRow.kt")

        assertTrue(
            "the stagger lost its instant-motion gate",
            code.contains("ExpressiveMotion.speed == MotionStyle.INSTANT") &&
                code.contains("if (!instant && index < 10) delay(index * 26L)")
        )
    }

    /**
     * Round two of the sheet funnel: the remaining programmatic closes.
     *
     * The first pass covered the filter sheets, the person sheet and the
     * composer. The same cut was still reachable from the comment composer's
     * Cancel, the message sheet's close glyph, a tier pick (the host closed
     * the search sheet and opened the place sheet in one write, flashing the
     * board between them), a tier choice or removal, and the export sheet's
     * return from a share. Each now hides through the sheet and reports after,
     * for the reason `rememberSheetDismissal` documents.
     */
    @Test
    fun `every remaining programmatic sheet close hides before it reports`() {
        val composer = ui("components/detail/comments/DantotsuCommentComposerSheet.kt")
        assertTrue(
            "the comment composer's Cancel unmounts the sheet on the tap",
            composer.contains("rememberSheetDismissal(sheetState, onDismiss)") &&
                composer.contains("onDismiss = dismissSheet")
        )

        val message = ui("screens/profile/MessageDetailSheet.kt")
        assertTrue(
            "the message sheet's close glyph unmounts the sheet on the tap",
            message.contains("rememberSheetDismissal(sheetState, onDismiss)") &&
                message.contains("onDismiss = dismissSheet")
        )

        val search = ui("screens/tier/TierSearchSheet.kt")
        assertTrue(
            "a tier pick closes search and opens place in the same write again",
            search.contains("pendingPick?.let(onPick)") &&
                search.contains("onPick = pickThenDismiss")
        )

        val place = ui("screens/tier/TierPlacementSheets.kt")
        assertTrue(
            "a tier choice cuts the place sheet away on the tap again",
            place.contains("val sheetState = rememberFullHeightSheetState()") &&
                place.contains("pendingAction?.invoke()") &&
                place.contains("dismissAfterAction()")
        )

        val export = ui("screens/tier/TierBoardExportSheet.kt")
        assertTrue(
            "the export sheet cuts away on the return from a share again",
            export.contains("TierExportSession(context, scope, request) { dismissSheet() }") &&
                export.contains("onDismissRequest = { if (!session.busy) dismissSheet() }")
        )
    }

    /**
     * A cancelled deck swipe settles through the animated fraction, and a
     * spatial spring's overshoot takes that fraction past 1 — the card swings
     * through rest to the opposite side before settling. On the default
     * CHILL style `FastSpatial` is bouncy, so this was the default feel of
     * every abandoned swipe. The effects token cannot overshoot, which is
     * why `QuickAddGestures`' settle already rides it.
     */
    @Test
    fun `a cancelled deck swipe settles on the effects spring`() {
        val code = ui("screens/nextup/NextUpDeck.kt")
        val settle = code.substringAfter("fun settle()")
            .substringBefore("detectDragGestures(")

        assertTrue(
            "the settle must ride the non-overshooting effects token",
            settle.contains("ExpressiveMotion.FastEffects")
        )
        assertFalse(
            "a spatial settle overshoots the fraction past rest",
            settle.contains("ExpressiveMotion.FastSpatial")
        )
    }

    /**
     * A sheet handed no `sheetState` gets Material's default, which keeps a
     * `PartiallyExpanded` stop — half-open, with clipped content, over a
     * scrollable it then fights. Every sheet in this app wants the
     * Hidden/Expanded pair `rememberFullHeightSheetState` publishes; the
     * tier board's sheets are the outstanding exception, excluded here until
     * their own pass gives them states too.
     */
    @Test
    fun `every sheet outside the tier board is handed its state`() {
        val tierBoardSheets = setOf(
            "TierBoardSheets.kt",
            "TierBoardFilterSheet.kt",
            "TierBoardZoomSheet.kt",
            "TierPlacementSheets.kt"
        )
        val offenders = mutableListOf<String>()
        File(root, "app/src/main/java/com/anisequel/ui").walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name !in tierBoardSheets }
            .forEach { file ->
                val lines = codeOnly(file.readText()).lines()
                lines.forEachIndexed { index, line ->
                    if (!line.contains("ModalBottomSheet(")) return@forEachIndexed
                    val window = lines
                        .subList(index, minOf(index + 6, lines.size))
                        .joinToString("\n")
                    if (!window.contains("sheetState =")) {
                        offenders += "${file.name}:${index + 1}"
                    }
                }
            }

        assertTrue(
            "ModalBottomSheet without a sheetState at $offenders. Pass " +
                "rememberFullHeightSheetState() — the default state keeps a " +
                "PartiallyExpanded stop."
            ,
            offenders.isEmpty()
        )
    }

    /**
     * A composer reopened while its successful-post hide is still travelling
     * cancelled that hide mid-offset (the hide effect's key changed), and
     * nothing called `show()` — `ModalBottomSheet` only auto-shows on first
     * composition, and this sheet never unmounted, so it stranded half-sunken.
     */
    @Test
    fun `a reopened composer cancels its own hide`() {
        val code = ui("screens/profile/ActivityComposerSheet.kt")

        assertTrue(
            "the reopen must re-show when the sheet's target is Hidden",
            code.contains("sheetState.targetValue == SheetValue.Hidden") &&
                code.contains("sheetState.show()")
        )
    }

    /**
     * The detail entrance had no closing guard: an entrance released in the
     * same frame as the close could cancel the exit's `coroutineScope` — and
     * `onDismissed` with it — leaving a latched `closing` that no second tap
     * could retry. Today that was saved only by effect launch order.
     */
    @Test
    fun `the detail entrance stands down while the sheet is closing`() {
        val entrance = ui("components/detail/SequelDetailEntrance.kt")
        val flight = ui("components/detail/DetailCoverFlight.kt")

        assertTrue(
            "closing must be an entrance-effect key, so the close cancels the spring",
            entrance.contains("LaunchedEffect(entrance, released, closing)")
        )
        assertTrue(
            "the flight must not release the entrance into a closing sheet",
            flight.contains("if (!closing) entranceReleased.value = true")
        )
    }

    /**
     * The gallery frame was published on every layout of the current page, so
     * a swipe wrote snapshot state (and relaunched the reveal effect) per
     * frame from the outgoing page's moving bounds, and a close started
     * mid-swipe captured that moving rect as its flight target.
     */
    @Test
    fun `the gallery frame is not published mid-swipe`() {
        val code = ui("components/detail/FullScreenCoverViewer.kt")

        assertTrue(
            "frame reporting must stand down while the pager is scrolling",
            code.contains("!pagerState.isScrollInProgress")
        )
    }

    /**
     * The entry overlay settled by release fraction alone: a hard downward
     * flick released above the peek band snapped back open, and a cancelled
     * drag at the peek forgot the peek entirely. Velocity decides flicks,
     * and a cancel returns to the last chosen stop.
     */
    @Test
    fun `the entry overlay settles by velocity and returns to its stop`() {
        val code = ui("components/detail/SequelDetailPage.kt")

        assertTrue(code.contains("dragVelocity"))
        assertTrue(code.contains("ENTRY_SHEET_FLING_PER_SECOND"))
        assertTrue(code.contains("restingStop"))
    }

    /**
     * An `AnimatedVisibility` keeps its content composed — and hit-testable —
     * until the exit settles, so the leaving main bar answered taps and
     * hold-swipes on its way down unless its input follows the same flag
     * that drives the exit.
     */
    @Test
    fun `a leaving main bar takes no input`() {
        val code = ui("navigation/MainChrome.kt")

        assertTrue(
            "the bar's interactivity must follow its visibility flag",
            code.contains("interactive = barVisible")
        )
    }

    private fun codeOnly(text: String): String =
        text.replace(Regex("/\\*[\\s\\S]*?\\*/"), "").replace(Regex("//[^\\n]*"), "")

    private fun findProjectRoot(): File {
        var candidate = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (!File(candidate, "gradle.properties").isFile) {
            candidate = candidate.parentFile ?: error("could not locate project root")
        }
        return candidate
    }
}
