package com.anisequel.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import com.anisequel.data.repository.UiPageTransition
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.PageMotionTokens

/**
 * How one page gives way to the next.
 *
 * Split out of `AppNavigation.kt` because it changes for a different reason: that
 * file is the destination table - which routes exist, what each one is handed -
 * and this one is motion. The two only meet at `NavHost`'s transition lambdas, so
 * keeping the springs and the direction rules here means a change to how pages
 * move does not have to be read through twelve `composable()` registrations.
 *
 * Every function takes the two routes it is moving between rather than a state
 * object, because a transition lambda has nothing else to give it.
 */

/**
 * The route transitions use the app's shared motion tokens rather than their own
 * copies.
 *
 * These two were private re-declarations, forty lines apart, of the springs
 * [ExpressiveMotion] already publishes:
 *
 *  - The slide was `ExpressiveMotion.DefaultSpatialOffset` exactly - the same
 *    `INSTANT`/`SMOOTH`/`CHILL` branches, the same `NoBouncy`/`MediumLow` in
 *    `SMOOTH`, the same `0.65f` in `CHILL`. A change to how the app slides would
 *    have moved every list and press and left the pages on the old physics, with
 *    nothing to notice it but the eye.
 *  - The fade was `ExpressiveMotion.DefaultEffects` *except* that its `SMOOTH`
 *    branch was pinned to `StiffnessMediumLow` while the shared effects token uses
 *    `StiffnessMedium`. That was not a decision anyone made - it was the copy
 *    drifting - so the routes now fade at the same speed as every other fade in
 *    the app. The difference is one spring stiffness on a ~200ms fade; it is not
 *    a motion redesign, and it is the point of having one token.
 *
 * A pure slide crosses one surface over the other; the slide plus a short fade
 * gives the incoming surface something to compose against - without it, the
 * underneath content reads as the background rather than as replaced content
 * while the slide is moving. The fade is the effects token, not the spatial one,
 * for the same reason colour transitions are: it must not overshoot.
 *
 * ## The page expands as it arrives
 *
 * The transition is asymmetric, and deliberately so. The incoming page travels
 * only a quarter of a screen and springs up from 94%, while the page it covers
 * shifts a twelfth and settles back to 98%. A symmetric pair - both sliding a
 * full width, both fading - reads as two cards swapping places. This reads as the
 * new page growing out from over the old one, which is the same "expanding"
 * language the app's lists, sheets and counters already use.
 *
 * A pop is that pair read backwards, with the *roles* swapped, not just the
 * direction flipped. It used to flip only the direction: the revealed page still
 * travelled a quarter from 94% and the popped page still only a twelfth to 98%,
 * so Back read as the old screen covering the current one from the other edge -
 * a second push, not an uncovering. Now the page on top of the stack (arriving
 * on a push, leaving on a pop) always owns the quarter travel and the 94%
 * scale, and the page underneath (covered on a push, revealed on a pop) always
 * owns the twelfth and the 98%. See [pageTravel], which `PageTransitionsTest`
 * pins for both directions.
 *
 * Z-order needs no setting here: it is not ours to give. The pinned `NavHost`
 * builds its `ContentTransform` with `targetContentZIndex` already set to the
 * initial content's index minus one on a pop (plus one on a push), so the
 * leaving page stays on top while it goes - which is what makes the swapped
 * travel read as uncovering rather than as the revealed page sliding over.
 *
 * Both spatial values are shared tokens, and neither may overshoot. A page is
 * full-screen, so a bouncy scale-in from 94% does not stop at the display: on
 * `CHILL` and softer it carried the frame past 100% and shrank back onto the
 * screen - the same failure that produced [ExpressiveMotion.SettleSpatial] for
 * the cover viewer. The arrival used to ride `BouncySpatial` for exactly that
 * flourish; a full-screen surface has no room for it to land in, so both halves
 * settle now. `MotionStyle.INSTANT` turns both into `snap()` inside those
 * tokens, and `SMOOTH` removes the overshoot without changing the shape.
 */
internal val RouteSlideSpring get() = ExpressiveMotion.DefaultSpatialOffset
internal val RouteFadeEffect get() = ExpressiveMotion.DefaultEffects

/**
 * The slide spring for a move *between two of the bar's pages*.
 *
 * A tab switch is not a push: it is a control the reader can chain faster than
 * any animation - hold, swipe twice, and two slides are requested in a few
 * frames. On [RouteSlideSpring] the first is still moving when the second
 * starts, so the reader sees a stutter instead of a switch. This is the fast
 * token for exactly that case; Settings, a studio and somebody else's profile
 * keep the calm one, because those are pushes the reader is not racing.
 */
internal val RouteTabSlideSpring get() = ExpressiveMotion.FastSpatialOffset

/**
 * The spring a page move should slide on, chosen by what kind of move it is.
 *
 * Both branches are typed `FiniteAnimationSpec<IntOffset>`, so this can be
 * passed straight to `slideIntoContainer`/`slideOutOfContainer` without a cast.
 */
internal fun pageSlideSpring(
    from: String?,
    to: String?,
    speedScale: Float = 1f
): FiniteAnimationSpec<IntOffset> {
    val fast = tabDirection(from, to) != null
    // At the default speed keep the shared tokens themselves so the shipped
    // feel is exactly the tokens; a custom open/close speed rescales the same
    // style table through PageMotionTokens.
    if (speedScale == 1f) return if (fast) RouteTabSlideSpring else RouteSlideSpring
    return PageMotionTokens.slide(fast = fast, speedScale = speedScale)
}

/**
 * Which way a move between two of the bar's pages travels, or null when the move
 * is not one - a Settings page, a studio, somebody else's profile.
 *
 * The bar's order is the direction: moving to a tab further right travels left (the
 * new page comes from the right, the old one leaves to the left), and moving back
 * travels right. Before this, every forward move slid left and every pop slid right,
 * so Library → Home - a move *backwards* along the bar - looked exactly like Home →
 * Library. The direction now comes from [MainTab]'s declaration order, which is the
 * same order the bar is built from, so a tab added in the middle is placed
 * correctly without touching the transition.
 *
 * A pop is the same rule read the other way: the pair is (popped, revealed), so
 * Library → Home is already `Right` and needs no special case.
 */
internal fun tabDirection(
    from: String?,
    to: String?
): AnimatedContentTransitionScope.SlideDirection? {
    val fromTab = mainTabForRoute(from) ?: return null
    val toTab = mainTabForRoute(to) ?: return null
    if (fromTab == toTab) return null
    return if (toTab.ordinal > fromTab.ordinal) {
        AnimatedContentTransitionScope.SlideDirection.Left
    } else {
        AnimatedContentTransitionScope.SlideDirection.Right
    }
}

/**
 * The tier list arrives from below rather than from the side.
 *
 * It is a tab, but it is not a page laid out like its neighbours: a board is a
 * surface the reader drags, and the bar steps aside for it. Rising from the bottom
 * edge is what says "this is a different kind of screen" before the reader has read
 * a single word of it, and it matches the bar leaving downwards at the same moment.
 */
internal fun isTierList(route: String?): Boolean = route == AppRoutes.TIER_LIST

/**
 * Which way the incoming page travels, for a push or a pop.
 *
 * A tab switch decides its own direction from the bar's order. Everything else -
 * Settings, a studio, a scanned dashboard, somebody else's profile - used to
 * default to [AnimatedContentTransitionScope.SlideDirection.Left] on both a push
 * and a pop, because [popEnterPage] simply called [enterPage]. The result was that
 * a pop revealed the previous page from the *same* edge the pushed page had just
 * entered from: Settings slid in from the right, and Back slid the dashboard in
 * from the right too, as though the stack had grown another page rather than
 * unwound one. The pushed page's own exit already knew to leave to the right;
 * only the page underneath it disagreed, so the two halves of one gesture moved
 * in opposite directions.
 *
 * A pop is the push read backwards, so the revealed page enters from the left
 * while the popped page leaves to the right. The tab case needs no special
 * handling: its pair is already (popped, revealed), and [tabDirection] returns
 * the direction for that pair.
 */
internal fun pageEnterDirection(
    from: String?,
    to: String?,
    popped: Boolean
): AnimatedContentTransitionScope.SlideDirection =
    tabDirection(from, to) ?: if (popped) {
        AnimatedContentTransitionScope.SlideDirection.Right
    } else {
        AnimatedContentTransitionScope.SlideDirection.Left
    }

/**
 * The fade that rides with a page slide, by the kind of move it is.
 *
 * A tab switch is already on the fast offset token; pairing it with the calm
 * `DefaultEffects` fade made the incoming page still be fading in after the slide
 * had landed, and a chained tap restarted the fade mid-flight. Pushes keep the
 * calm fade - they are not raced.
 */
private fun pageFade(
    from: String?,
    to: String?,
    speedScale: Float = 1f
): FiniteAnimationSpec<Float> {
    val fast = tabDirection(from, to) != null
    if (speedScale == 1f) return if (fast) ExpressiveMotion.FastEffects else RouteFadeEffect
    return PageMotionTokens.fade(fast = fast, speedScale = speedScale)
}

/**
 * The expansion that rides with a page slide.
 *
 * Always [ExpressiveMotion.SettleSpatial], for tab moves and stack pushes alike.
 * This used to be `BouncySpatial` on a push and `FastSpatial` on a tab switch,
 * on the theory that overshoot was a celebration belonging to a push. Both
 * tokens are bouncy on `CHILL` (`FastSpatial` included - its Chill damping is
 * `MediumBouncy`), so a full-screen page growing from 94% or 96% crossed 100%
 * and shrank back - a frame bigger than the display, then a settle. That is
 * the glitch `SettleSpatial` exists for (see the cover viewer), and a route is
 * the largest full-screen surface in the app. Settling costs nothing in speed:
 * on every style `SettleSpatial` carries the same stiffness as the token it
 * replaces; only the damping that overshot is gone.
 */
private fun pageScale(speedScale: Float = 1f): FiniteAnimationSpec<Float> =
    if (speedScale == 1f) ExpressiveMotion.SettleSpatial else PageMotionTokens.scale(speedScale)

/**
 * How far each page travels, and between which scales, for one move.
 *
 * Two roles, not two directions. The *front* page - arriving on a push, leaving
 * on a pop - travels a quarter of the width and moves between 1.0 and the front
 * scale (94%, or 96% between tabs, which repeat and so travel less). The *under*
 * page - covered on a push, revealed on a pop - travels a twelfth and moves
 * between 1.0 and 98%.
 *
 * A pop swaps which physical page holds which role, so both numbers swap with
 * it. Before this, [pageEnterDirection] flipped on a pop but the distances and
 * scales stayed in their push places: Back into Home from Settings still
 * brought Home a quarter in from 94% on the bouncy spring while Settings only
 * drifted a twelfth to 98% - a push from the other edge. `PageTransitionsTest`
 * asserts this table for push and pop, tab and stack, because the direction
 * alone (the only thing it used to assert) stayed green through that bug.
 */
internal data class PageTravel(
    val enterOffsetDivisor: Int,
    val enterInitialScale: Float,
    val exitOffsetDivisor: Int,
    val exitTargetScale: Float
)

/** The front page's share of the width: a quarter, on a push and on a pop alike. */
private const val PAGE_FRONT_TRAVEL_DIVISOR = 4

/** The under page's share: a twelfth, the fixed surface the front page moves over. */
private const val PAGE_UNDER_TRAVEL_DIVISOR = 12

/** The scale the under page settles to while covered, and returns from when revealed. */
private const val PAGE_UNDER_SCALE = 0.98f

/**
 * The front scale for a stack push or pop (94%) or a tab move (96% - tabs are
 * tapped in chains, so they travel less than a page the reader chose to open).
 */
private fun pageFrontScale(from: String?, to: String?): Float =
    if (tabDirection(from, to) != null) 0.96f else 0.94f

/** [pageTravel] for a move: roles swap on a pop, travels and scales follow the role. */
internal fun pageTravel(from: String?, to: String?, popped: Boolean): PageTravel {
    val frontScale = pageFrontScale(from, to)
    return if (popped) {
        PageTravel(
            enterOffsetDivisor = PAGE_UNDER_TRAVEL_DIVISOR,
            enterInitialScale = PAGE_UNDER_SCALE,
            exitOffsetDivisor = PAGE_FRONT_TRAVEL_DIVISOR,
            exitTargetScale = frontScale
        )
    } else {
        PageTravel(
            enterOffsetDivisor = PAGE_FRONT_TRAVEL_DIVISOR,
            enterInitialScale = frontScale,
            exitOffsetDivisor = PAGE_UNDER_TRAVEL_DIVISOR,
            exitTargetScale = PAGE_UNDER_SCALE
        )
    }
}

/**
 * The shared arrival: a short slide, a fade and a small expansion.
 *
 * Extracted so [enterPage] and [popEnterPage] cannot drift apart again - the pop
 * used to call the push, which is exactly how the direction bug above survived.
 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.slideInPage(
    direction: AnimatedContentTransitionScope.SlideDirection,
    spring: FiniteAnimationSpec<IntOffset>,
    fade: FiniteAnimationSpec<Float> = RouteFadeEffect,
    scale: FiniteAnimationSpec<Float> = ExpressiveMotion.SettleSpatial,
    initialScale: Float = 0.94f,
    travelDivisor: Int = PAGE_FRONT_TRAVEL_DIVISOR,
    kind: UiPageTransition = UiPageTransition.SLIDE_SCALE
): EnterTransition {
    val slide = slideIntoContainer(
        direction,
        animationSpec = spring,
        // The incoming page starts partway toward its entry edge instead of a full
        // width. A full-width slide is a card being turned over; a shorter travel
        // with a growing page reads as this screen expanding out of the one before
        // it, and it keeps both surfaces on screen while they cross. How far
        // partway is the caller's role decision - a quarter for the front page, a
        // twelfth for the page a pop reveals - because the same arrival is a
        // cover on a push and an uncovering on a pop.
        initialOffset = { fullWidth -> fullWidth / travelDivisor }
    )
    val fadePart = fadeIn(fade)
    val scalePart = scaleIn(initialScale = initialScale, animationSpec = scale)
    return when (kind) {
        UiPageTransition.SLIDE_SCALE -> slide + fadePart + scalePart
        UiPageTransition.SLIDE -> slide + fadePart
        UiPageTransition.SCALE -> fadePart + scalePart
        UiPageTransition.FADE -> fadePart
    }
}

/** The exit half of [slideInPage], sharing the same finish-kind switch. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.slideOutPage(
    direction: AnimatedContentTransitionScope.SlideDirection,
    spring: FiniteAnimationSpec<IntOffset>,
    fade: FiniteAnimationSpec<Float> = RouteFadeEffect,
    scale: FiniteAnimationSpec<Float> = ExpressiveMotion.SettleSpatial,
    targetScale: Float = 0.94f,
    travelDivisor: Int = PAGE_FRONT_TRAVEL_DIVISOR,
    kind: UiPageTransition = UiPageTransition.SLIDE_SCALE
): ExitTransition {
    val slide = slideOutOfContainer(
        direction,
        animationSpec = spring,
        targetOffset = { fullWidth -> fullWidth / travelDivisor }
    )
    val fadePart = fadeOut(fade)
    val scalePart = scaleOut(targetScale = targetScale, animationSpec = scale)
    return when (kind) {
        UiPageTransition.SLIDE_SCALE -> slide + fadePart + scalePart
        UiPageTransition.SLIDE -> slide + fadePart
        UiPageTransition.SCALE -> fadePart + scalePart
        UiPageTransition.FADE -> fadePart
    }
}

/**
 * Which arrival a move draws, before direction and distance are decided.
 *
 * One classification for [enterPage] and [popEnterPage] so the two cannot drift:
 * [popEnterPage] used to fully re-implement this with the tier-list-arrival case
 * missing, so popping back onto the board slid it in horizontally while the page
 * above it (correctly) faded - two directions in one frame, the exact failure
 * the tier branches exist to prevent. A pop onto the board is a rise, on a push
 * and on a pop alike; only the sideways branch reads `popped`, through
 * [pageTravel] and [pageEnterDirection].
 */
internal enum class PageEnterKind { TIER_RISE, TIER_FADE, SLIDE }

/** The [PageEnterKind] for a move between two routes. */
internal fun pageEnterKind(from: String?, to: String?): PageEnterKind = when {
    isTierList(to) -> PageEnterKind.TIER_RISE
    isTierList(from) -> PageEnterKind.TIER_FADE
    else -> PageEnterKind.SLIDE
}

/**
 * The board arriving: a rise from the bottom edge, on the move's own spring.
 *
 * `pageSlideSpring`, not the calm `RouteSlideSpring` this used to hardcode: the
 * board is one of the bar's pages, so arriving at it is a tab switch whenever
 * the reader tapped Tiers. The fast token is what the bar's own leave motion is
 * on (`MainChrome` hides it on that token), and the calm spring is longer than a
 * chained tab tap - the first rise would still be in flight when the next move
 * started, which is the stutter `RouteTabSlideSpring` exists to remove. A push
 * onto the board still gets the calm spring, because that is what
 * `pageSlideSpring` returns for it.
 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.tierListRise(
    from: String?,
    to: String?,
    speedScale: Float,
    kind: UiPageTransition
): EnterTransition {
    val slide = slideInVertically(
        animationSpec = pageSlideSpring(from, to, speedScale),
        // A third of the page rather than all of it: enough travel to read as a
        // rise, short enough that the board's own header is not still arriving
        // when the finger gets there.
        initialOffsetY = { fullHeight -> fullHeight / 3 }
    )
    val fadePart = fadeIn(pageFade(from, to, speedScale))
    val scalePart = scaleIn(initialScale = 0.96f, animationSpec = pageScale(speedScale))
    return when (kind) {
        UiPageTransition.SLIDE_SCALE -> slide + fadePart + scalePart
        UiPageTransition.SLIDE -> slide + fadePart
        UiPageTransition.SCALE -> fadePart + scalePart
        UiPageTransition.FADE -> fadePart
    }
}

/**
 * The arrival under a leaving board: a fade and a settle in place, no travel.
 * [exitPage] sends the board down the bottom edge, so a horizontal slide
 * underneath it puts two directions in one frame.
 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.fadeInUnderTierList(
    from: String?,
    to: String?,
    speedScale: Float,
    kind: UiPageTransition
): EnterTransition {
    val fadePart = fadeIn(pageFade(from, to, speedScale))
    if (kind == UiPageTransition.FADE || kind == UiPageTransition.SLIDE) return fadePart
    return fadePart + scaleIn(
        initialScale = PAGE_UNDER_SCALE,
        animationSpec = pageScale(speedScale)
    )
}

/**
 * A page arriving over the one before it, or under a leaving one.
 *
 * Two of the three branches are about the tier list, and both exist for the same
 * reason: the board is the only page that travels vertically, so nothing else may
 * slide sideways in the same frame. Arriving at it is its rise; leaving it is the
 * destination's fade.
 */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.enterPage(
    from: String?,
    to: String?
): EnterTransition {
    val kind = motionStudioTransitionKind()
    val speedScale = motionStudioOpenSpeed()
    return when (pageEnterKind(from, to)) {
        PageEnterKind.TIER_RISE -> tierListRise(from, to, speedScale, kind)
        // The board is leaving and this page is arriving under it - the same frame
        // [popEnterPage] answers. This branch used to be missing here: a pop drew
        // the fade, but any other move away from the board (a push out of it, a
        // replaced route) still slid its destination in sideways under a board
        // that was falling.
        PageEnterKind.TIER_FADE -> fadeInUnderTierList(from, to, speedScale, kind)
        PageEnterKind.SLIDE -> {
            // `pageSlideSpring` still chooses the fast token for a tab switch and the
            // calm one for a push; the fade and the scale follow the same kind of move,
            // so one transition cannot outlive the other. On a push the incoming page
            // is the front page, so it owns the quarter travel and the front scale.
            val travel = pageTravel(from, to, popped = false)
            slideInPage(
                direction = pageEnterDirection(from, to, popped = false),
                spring = pageSlideSpring(from, to, speedScale),
                fade = pageFade(from, to, speedScale),
                scale = pageScale(speedScale),
                initialScale = travel.enterInitialScale,
                travelDivisor = travel.enterOffsetDivisor,
                kind = kind
            )
        }
    }
}

/** A page being covered, or being popped away. */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.exitPage(
    from: String?,
    to: String?,
    popped: Boolean
): ExitTransition {
    val kind = motionStudioTransitionKind()
    val speedScale = if (popped) motionStudioCloseSpeed() else motionStudioOpenSpeed()
    return when {
        // The board is leaving: it falls back down the way it came, on the same spring
        // that brought it in - see [enterPage] for why that is the fast token on a tab
        // move. Under the fade/scale-only kinds the board does not travel.
        isTierList(from) -> {
            val fadePart = fadeOut(pageFade(from, to, speedScale))
            when (kind) {
                UiPageTransition.FADE -> fadePart
                UiPageTransition.SCALE -> fadePart + scaleOut(
                    targetScale = 0.96f,
                    animationSpec = pageScale(speedScale)
                )
                UiPageTransition.SLIDE, UiPageTransition.SLIDE_SCALE ->
                    slideOutVertically(
                        animationSpec = pageSlideSpring(from, to, speedScale),
                        targetOffsetY = { fullHeight -> fullHeight / 3 }
                    ) + fadePart
            }
        }
        // The board is arriving over this page. It fades and settles back rather than
        // sliding sideways: the board is rising from the bottom edge and the bar is
        // leaving through it, so a third horizontal movement would give the same frame
        // two directions to read. This is half of the pair [popEnterPage]'s rise
        // answers on the way back, and of [enterPage]'s rise on the way in.
        isTierList(to) -> {
            val fadePart = fadeOut(pageFade(from, to, speedScale))
            if (kind == UiPageTransition.FADE || kind == UiPageTransition.SLIDE) {
                fadePart
            } else {
                fadePart + scaleOut(
                    targetScale = PAGE_UNDER_SCALE,
                    animationSpec = pageScale(speedScale)
                )
            }
        }
        else -> {
            val direction = pageEnterDirection(from, to, popped)
            // The leaving page's role decides its travel: covered on a push it barely
            // moves - the fixed surface the new one grows over, not a card sliding
            // away - and popped away it is the front page leaving, so it takes the
            // quarter travel and shrinks to the front scale as the page underneath
            // is uncovered. Before the role swap it took the covered page's twelfth
            // and 98% in both directions, which is half of why Back read as a push.
            val travel = pageTravel(from, to, popped)
            slideOutPage(
                direction = direction,
                spring = pageSlideSpring(from, to, speedScale),
                fade = pageFade(from, to, speedScale),
                scale = pageScale(speedScale),
                targetScale = travel.exitTargetScale,
                travelDivisor = travel.exitOffsetDivisor,
                kind = kind
            )
        }
    }
}

/**
 * The page a pop reveals.
 *
 * The arrival classification is [enterPage]'s ([pageEnterKind]), so a pop onto
 * the tier list rises exactly as a push onto it does. That branch was missing
 * here: coming back from anything pushed over the board (a notification tap
 * stacks from any screen) faded the leaving page - [exitPage]'s branch for a
 * tier destination - while the board itself slid in horizontally from the
 * left. Two directions in one frame, the case the tier branches exist to
 * prevent, on the way back only.
 *
 * Coming back from the tier list is a fade rather than a slide: the tier list is
 * travelling downwards, and a second horizontal slide underneath it would make the
 * two movements fight over the same frame.
 *
 * Everything else is the under page returning: a twelfth of travel from 98%,
 * in the pop's direction. It used to call [enterPage] itself, which hardcoded
 * the push direction *and* the front page's quarter travel from 94% - so Back
 * slid the previous page in from the right, the edge the pushed page had just
 * entered from, as though the stack had grown another page. The popped page's
 * own exit ([exitPage] with `popped = true`) now takes the front role to
 * match, which is what makes the pair an uncovering.
 */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.popEnterPage(
    from: String?,
    to: String?
): EnterTransition {
    val kind = motionStudioTransitionKind()
    val speedScale = motionStudioCloseSpeed()
    return when (pageEnterKind(from, to)) {
        PageEnterKind.TIER_RISE -> tierListRise(from, to, speedScale, kind)
        PageEnterKind.TIER_FADE -> fadeInUnderTierList(from, to, speedScale, kind)
        PageEnterKind.SLIDE -> {
            val travel = pageTravel(from, to, popped = true)
            slideInPage(
                direction = pageEnterDirection(from, to, popped = true),
                spring = pageSlideSpring(from, to, speedScale),
                fade = pageFade(from, to, speedScale),
                scale = pageScale(speedScale),
                initialScale = travel.enterInitialScale,
                travelDivisor = travel.enterOffsetDivisor,
                kind = kind
            )
        }
    }
}
