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
        val exportSession = ui("screens/tier/TierExportDelivery.kt")
        assertTrue(
            "the export sheet cuts away on the return from a share again",
            export.contains(") { dismissSheet() }") &&
                export.contains("onDismissRequest = dismissSheet")
        )
        assertTrue(
            "a dismissal attempted while busy must park and re-show on failure, " +
                "not swallow into a composed-but-hidden sheet",
            export.contains("dismissBlocked = true") &&
                export.contains("sheetState.show()") &&
                exportSession.contains("onFailure()")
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
     * Hidden/Expanded pair `rememberFullHeightSheetState` publishes.
     *
     * The tier board's sheets were the outstanding exception this test carved
     * out; they have their states now (the display sheet's column was clipped
     * at the half stop with its zoom reset below the fold), so the carve-out
     * is gone and the whole tree is scanned.
     */
    @Test
    fun `every sheet is handed its state`() {
        val offenders = mutableListOf<String>()
        File(root, "app/src/main/java/com/anisequel/ui").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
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

    /**
     * The settled sheet value still says Hidden while the opening animation
     * travels (it flips only on landing), and the target already says Hidden
     * while a closing settle travels - so either single check skips the hide
     * on a close tapped mid-travel and unmounts the sheet. Every "already
     * settled?" check reads *both* values now: the shared dismissal funnel,
     * the fling guard, and the activity composer's host.
     */
    @Test
    fun `sheet settle checks read both values, not one settled snapshot`() {
        val helper = ui("components/FullHeightSheetState.kt")
        assertTrue(
            "rememberSheetDismissal must hide a sheet that is still travelling",
            helper.contains("sheetState.currentValue != SheetValue.Hidden") &&
                helper.contains("sheetState.targetValue != SheetValue.Hidden")
        )

        val guard = ui("screens/profile/SheetGestureGuards.kt")
        assertTrue(
            "the fling guard must be active during the opening settle too",
            guard.contains("sheetState.targetValue == SheetValue.Expanded")
        )

        val composer = ui("screens/profile/ActivityComposerSheet.kt")
        assertTrue(
            "the composer host must hide a composer cancelled mid-open",
            composer.contains("sheetState.targetValue != SheetValue.Hidden")
        )
    }

    /**
     * The creation hub and the profile plus sheet flipped their host boolean in
     * the same write as the chosen action - unmounting on the tap while their
     * Cancel buttons animated. Both now park the action and run it in the
     * dismissal callback, after the hide.
     */
    @Test
    fun `hub and plus-sheet choices leave through the sheet exit`() {
        val hub = ui("screens/profile/CreationHubSheet.kt")
        assertTrue(
            "a hub choice must park its action behind the dismissal",
            hub.contains("pendingAction = { activityViewModel.openComposer() }") &&
                hub.contains("pendingAction?.invoke()") &&
                hub.contains("dismissAfterAction()")
        )
        assertFalse(
            "startActivity must not flip the hub closed in the action's write",
            hub.contains("activityViewModel.dismissCreationHub()\n        activityViewModel.openComposer()")
        )

        val actions = ui("screens/profile/ProfileSocialActions.kt")
        assertTrue(
            "a plus-sheet choice must park its action behind the dismissal",
            actions.contains("pendingAction = onMessage") &&
                actions.contains("pendingAction = onToggleFollow") &&
                actions.contains("pendingAction?.invoke()")
        )
    }

    /**
     * A busy export sheet swiped away mid-render used to be left composed but
     * hidden - its failure error invisible, and Export unable to re-open it
     * because the host boolean was already true. Both export sheets park the
     * dismissal and re-show on failure now.
     */
    @Test
    fun `a busy export sheet re-shows itself with its failure`() {
        val poster = ui("poster/PosterExportSheet.kt")
        assertTrue(
            "PosterExportSheet must park a busy dismissal and re-show on failure",
            poster.contains("dismissBlocked = true") &&
                poster.contains("sheetState.show()") &&
                poster.contains("onFailure()")
        )

        val tier = ui("screens/tier/TierBoardExportSheet.kt")
        assertTrue(
            "TierBoardExportSheet must park a busy dismissal and re-show on failure",
            tier.contains("dismissBlocked = true") &&
                tier.contains("sheetState.show()")
        )
        assertTrue(
            "the tier session must run on a request snapshot, refreshed only while idle - " +
                "keying it on the live request recreated it mid-export",
            tier.contains("sessionRequest") &&
                tier.contains("if (!session.busy) sessionRequest = request")
        )
    }

    /**
     * Open-sheet state keyed on the themes list reset the moment a cache
     * revalidation replaced that list - closing the browser/detail sheets and
     * the player mid-use. The section keys on the title (`subjectKey`) now.
     */
    @Test
    fun `theme song sheets are keyed on the title, not the volatile list`() {
        val section = ui("components/detail/info/InfoThemeSongsSection.kt")
        assertTrue(
            "no open state may be keyed on the themes list",
            section.contains("remember(state.subjectKey)") &&
                section.contains("rememberSaveable(state.subjectKey)") &&
                !section.contains("remember(themes)") &&
                !section.contains("rememberSaveable(themes)")
        )
    }

    /**
     * The comment stores its draft and open flag saveably, so its reply/edit
     * targets are saved by id too; unkeyed, a process restore reopened the
     * composer with its text but no target, posting a duplicate as a new
     * comment. A successful post leaves through the sheet's own exit now,
     * not a boolean flip in the submit handler.
     */
    @Test
    fun `comment composer targets survive restore and success exits animated`() {
        val page = ui("components/detail/comments/MediaCommentsPage.kt")
        assertTrue(
            "reply/edit targets must be saveable ids resolved from loaded nodes",
            page.contains("replyTargetId by rememberSaveable") &&
                page.contains("editingTargetId by rememberSaveable") &&
                page.contains("commentById(state, id)")
        )
        assertFalse(
            "the submit handler must not flip composerOpen on success",
            page.contains("composerOpen = false\n                }") &&
                page.contains("DantotsuPostOutcome.Posted")
        )

        val sheet = ui("components/detail/comments/DantotsuCommentComposerSheet.kt")
        assertTrue(
            "the composer sheet must dismiss itself on the host's success signal",
            sheet.contains("postSuccessSignal") &&
                sheet.contains("DismissOnPostSuccess") &&
                sheet.contains("dismissSheet()") &&
                page.contains("postSuccessSignal++")
        )
    }

    /**
     * The poster dialog's panel state is saveable, so unkeyed it restored the
     * previous title's open panels at the same slot; and a notice whose
     * snackbar was cancelled by closing the dialog replayed stale on reopen.
     */
    @Test
    fun `poster dialog panels are per-title and notices are consumed on cancel`() {
        val dialog = ui("poster/PosterExporterDialog.kt")
        assertTrue(
            "panel state must be keyed on the media",
            dialog.contains("rememberSaveable(media.namespaceKey)")
        )
        assertFalse(
            "unkeyed saveable panel state leaks across titles",
            dialog.contains("rememberSaveable { mutableStateOf(true) }")
        )
        assertTrue(
            "a notice must be consumed even when its showing is cancelled",
            dialog.contains("finally") && dialog.contains("consumeNotice(notice.id)")
        )
    }

    /**
     * A revealed spoiler transferred to the next document's spoiler at the
     * same slot (relation hop swaps content under one call site), showing
     * hidden content without a tap. Both spoiler composables key on the
     * spoiler's own identity now.
     */
    @Test
    fun `spoiler reveal state is keyed on the spoiler`() {
        val blocks = ui("components/novamarkdown/NovaMarkdownBlocks.kt")
        val expectedKey = "rememberSaveable(\"" + "$" + "{spoiler.label}#" +
            "$" + "{spoiler.blocks.hashCode()}\")"
        assertTrue(
            "block spoiler reveal must be keyed",
            blocks.contains(expectedKey)
        )
        val inline = ui("components/novamarkdown/NovaMarkdownView.kt")
        assertTrue(
            "inline spoiler reveal must be keyed",
            inline.contains("spoiler.children.hashCode()")
        )
    }

    /**
     * The player dialog's header close ignored theater while Back stepped out
     * of it first - two answers to one glyph. The header now mirrors Back.
     */
    @Test
    fun `the song player header close mirrors back in theater`() {
        val dialog = ui("components/detail/info/ThemeSongPlayerDialog.kt")
        assertTrue(
            dialog.contains("onClose = playerHeaderClose(theater, onTheaterChange, onDismiss)") &&
                dialog.contains("{ onTheaterChange(false) }")
        )
    }

    /**
     * The recovery overlay trapped the reader for its full dwell: taps were
     * swallowed and Back popped the page underneath it. A scrim tap or Back
     * now dismisses it like its button does.
     */
    @Test
    fun `the recovery overlay can be tapped and backed away`() {
        val overlay = ui("components/ApiRecoveryOverlay.kt")
        assertTrue(
            overlay.contains("BackHandler(enabled = visible) { onFinished() }") &&
                overlay.contains("detectTapGestures(onTap = { onFinished() })")
        )
    }

    /**
     * Press feedback must not build a composable per modifier.
     *
     * `Modifier.composed {}` is never skipped and allocates a composable scope at
     * every call site, and `bouncyPress` is applied to two dozen controls including
     * every row of the Home feed. The node form owns one Animatable and reads it
     * through a State inside the layer block, so a press frame invalidates draw
     * only - no composition and no layout.
     */
    @Test
    fun `press modifiers are nodes that animate in the layer phase`() {
        val press = ui("components/expressive/PressModifiers.kt")
        assertFalse(
            "Modifier.composed is back, so every press control allocates a composable",
            press.contains("Modifier.composed")
        )
        assertTrue(
            "the press modifiers must be ModifierNodeElements",
            press.contains(": ModifierNodeElement<BouncyPressNode>()") &&
                press.contains(": ModifierNodeElement<HoldGestureNode>()")
        )
        assertTrue(
            "the node must own the layout layer read",
            press.contains("LayoutModifierNode") &&
                press.contains("PointerInputModifierNode") &&
                press.contains("placeWithLayer(0, 0)") &&
                press.contains("scaleState.value")
        )
        assertTrue(
            "the fallback loop must release the press past touch slop, not on lift",
            press.contains("touchSlop") && press.contains("pastSlop = true")
        )
    }

    /**
     * A spring read by a delegate in composition rebuilds the control every frame.
     *
     * These sites read their animated value in a `graphicsLayer`, a `drawBehind`
     * or a progress lambda, which is the whole point of the layer. The delegated
     * `by` form moved that read back into composition; they now hold the
     * `State<Float>` and read `.value` at the draw/layout read site.
     */
    @Test
    fun `layer-phase scale and rotation values are not delegated reads`() {
        val files = listOf(
            "components/expressive/ExpressiveControls.kt",
            "components/expressive/ExpressiveNavigationBar.kt",
            "components/cards/HoldAndSwipePlanningButton.kt",
            "components/detail/info/FavouriteButton.kt",
            "components/detail/info/NovaTrailerCard.kt",
            "components/detail/info/WatchEntryRow.kt",
            "poster/PosterExporterDialog.kt",
            "screens/settings/DeviceManagementCard.kt",
            "screens/profile/GifBrowser.kt",
            "screens/tier/TierBoardScreen.kt",
            "screens/tier/TierTray.kt"
        )
        val forbidden = listOf(
            "val selectionScale by",
            "val pressScale by",
            "val holdScale by",
            "val buttonScale by",
            "val playScale by",
            "val checkScale by",
            "val rotation by",
            "val staleAlpha by",
            "val trayPresence by",
            "val posterAlpha by",
            "val disc by",
            "val animatedCacheFraction by"
        )
        for (path in files) {
            val code = ui(path)
            for (pattern in forbidden) {
                assertFalse(
                    "$path reads $pattern in composition again",
                    code.contains(pattern)
                )
            }
        }
        val favourite = ui("components/detail/info/FavouriteButton.kt")
        assertTrue(
            "the favourite disc must be drawn from its State",
            favourite.contains("disc.value.coerceIn(0f, 1f)")
        )
        val controls = ui("components/expressive/ExpressiveControls.kt")
        assertTrue(
            "the segmented corners must morph inside the layer's shape, reading " +
                "the progress State rather than delegating it in composition",
            controls.contains("shape = ExpressiveShapes.morph(") &&
                controls.contains("progress = morphProgress.value") &&
                controls.contains("clip = true") &&
                !controls.contains("val morphProgress by")
        )
    }

    /**
     * The root must not recompose on every frame of the bar-lift spring.
     *
     * `LocalMainBarLift` holds the animated `State` itself, so the provider hands
     * over the state object without reading it. The old Float local pulled the
     * value into the root's composition and recomposed the app shell once per
     * frame of a lift change.
     */
    @Test
    fun `the bar lift local carries state without reading it at the root`() {
        val locals = ui("theme/LayoutLocals.kt")
        assertTrue(
            "LocalMainBarLift must carry State<Float>",
            locals.contains("val LocalMainBarLift = compositionLocalOf<State<Float>>")
        )
        val nav = ui("navigation/AppNavigation.kt")
        assertTrue(
            "the root must keep the animated State and derive the clamp lazily",
            nav.contains("val rawBarLift: State<Float> = animateFloatAsState(") &&
                nav.contains("derivedStateOf { NavBarLift.clampAnimatedDp(rawBarLift.value) }") &&
                nav.contains("LocalMainBarLift provides animatedBarLift")
        )
        for (path in listOf(
            "navigation/MainTabs.kt",
            "screens/profile/UserProfileScreen.kt",
            "screens/dashboard/DashboardScreen.kt"
        )) {
            assertTrue(
                "$path must read the lift State at its own read site",
                ui(path).contains("LocalMainBarLift.current.value.dp")
            )
        }
    }

    /**
     * Theme-role colour animations belong to the scheme transition, not to every
     * control. A target built from `MaterialTheme.colorScheme` changes on every
     * frame of a theme cross-fade, so an `animateColorAsState` on top of it can
     * never settle; the scalar-progress helpers keep the endpoint live while
     * animating a single 0..1 value.
     */
    @Test
    fun `theme-role controls do not stack animateColorAsState on the scheme`() {
        val allowed = setOf(
            "theme/AnimatedColorScheme.kt",
            "components/expressive/ExpressiveVisuals.kt",
            "components/detail/info/ThemeSongPlayerDialog.kt",
            "components/detail/info/NovaTrailerCard.kt"
        )
        val root = File(root, "app/src/main/java/com/anisequel/ui")
        val offenders = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.relativeTo(root).invariantSeparatorsPath !in allowed }
            .filter { codeOnly(it.readText()).contains("animateColorAsState(") }
            .map { it.relativeTo(root).invariantSeparatorsPath }
            .toList()
        assertTrue(
            "these files still animate theme roles with animateColorAsState: $offenders",
            offenders.isEmpty()
        )
        val state = ui("components/expressive/StateColour.kt")
        assertTrue(
            "the scalar-progress helper must exist and be used by the colour helpers",
            state.contains("internal fun rememberStateProgress(") &&
                state.contains("animateFloatAsState(")
        )
    }

    /**
     * One-shot scenes and staggered entrances must wait for resume. A heart that
     * finishes breaking behind a lock screen spends its only showing on nobody,
     * and an Info card that plays its entrance while backgrounded arrives already
     * settled - or worse, fires `onRepaired` into a paused screen.
     */
    @Test
    fun `one-shot scenes and entrances wait for resume`() {
        val heart = ui("components/HeartbreakScene.kt")
        assertTrue(
            "the heart scenes must gate on rememberIsResumed",
            heart.contains("val resumed = rememberIsResumed()") &&
                heart.contains("LaunchedEffect(resumed)") &&
                heart.contains("if (!resumed) return@LaunchedEffect")
        )
        val info = ui("components/detail/info/InfoMotion.kt")
        assertTrue(
            "sectionReveal and rememberCountingUp must wait for resume",
            info.contains("LaunchedEffect(entranceKey, resumed)") &&
                info.contains("LaunchedEffect(entranceKey, target, animate, resumed)") &&
                info.contains("if (!resumed) return@LaunchedEffect")
        )
    }

    /**
     * Indefinite loops and marquees must stop when their host cannot be seen.
     *
     * A shimmer or scroll ticker behind a paused activity or off screen keeps
     * scheduling frames and burning battery. The loops gate on resumed plus
     * in-window visibility, and the marquee falls back to a static clipped line.
     */
    @Test
    fun `indefinite animations are gated on resume and window visibility`() {
        val marquee = ui("components/MarqueeText.kt")
        assertTrue(
            "the marquee must gate on resumed and window visibility",
            marquee.contains("rememberIsResumed()") &&
                marquee.contains("visibleInWindow") &&
                marquee.contains("boundsInWindow()")
        )
        val refresh = ui("components/refresh/RefreshAnimationRenderer.kt")
        assertTrue(
            "the refresh renderer must choose its static branch off screen",
            refresh.contains("visibleInWindow") &&
                refresh.contains("boundsInWindow()") &&
                refresh.contains("resumed &&") &&
                refresh.contains("visibleInWindow\n")
        )
        val slider = ui("components/expressive/WavyTrackSlider.kt")
        assertTrue(
            "the wavy slider must reuse its paths instead of rebuilding per frame",
            slider.contains("inactiveWavePath") &&
                slider.contains("activeWavePath") &&
                slider.contains(".rewind()") &&
                slider.contains("thumbScale.value")
        )
    }

    /**
     * The Motion card names its replay affordance and keeps the stage replay
     * wired to the same counter as the chips.
     */
    @Test
    fun `the motion card offers a named replay control`() {
        val motion = ui("screens/settings/MotionSection.kt")
        assertTrue(
            "the Motion card needs a named replay button",
            motion.contains("testTag = \"motion_replay_button\"") &&
                motion.contains("onClick = { previewRun++ }")
        )
        val sample = motion.substringAfter("internal fun MotionSample")
        assertTrue(
            "the sample must still be gated and keep PressSpatialIn/Out",
            sample.contains("rememberIsResumed") &&
                sample.contains("if (!resumed)") &&
                sample.contains("PressSpatialIn") &&
                sample.contains("PressSpatialOut")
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
