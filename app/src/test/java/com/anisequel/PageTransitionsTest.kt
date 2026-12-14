package com.anisequel

import androidx.compose.animation.AnimatedContentTransitionScope
import com.anisequel.ui.navigation.AppRoutes
import com.anisequel.ui.navigation.ProfileRoutes
import com.anisequel.ui.navigation.PageEnterKind
import com.anisequel.ui.navigation.PageTravel
import com.anisequel.ui.navigation.pageEnterDirection
import com.anisequel.ui.navigation.pageEnterKind
import com.anisequel.ui.navigation.pageTravel
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Which edge a page move comes from.
 *
 * This is the half of the transition that has no visible constant to compare
 * against - the springs are shared tokens, but the direction is a decision - so a
 * wrong branch is only ever caught by watching a pop and thinking it looks like a
 * push. That is exactly what happened: `popEnterPage` called `enterPage`, which
 * defaults to the push direction, so Back revealed the previous page from the same
 * edge the pushed page had just entered from.
 *
 * `SlideDirection.Left` means the content travels left, which is a page arriving
 * from the right - the direction of a forward push. `Right` is the reverse: the
 * content travels right, so it arrives from the left, which is a pop.
 *
 * Direction was the only half pinned here, and it stayed green while the other
 * half was wrong: on a pop the revealed page still travelled a quarter from
 * 94% and the popped page a twelfth to 98%, because only the direction
 * flipped. [pageTravel] and [pageEnterKind] are the pure halves of the other
 * two failures - the distances/scales are roles that swap on a pop, and a pop
 * onto the tier list is its rise, not a sideways slide - so they are pinned
 * here too, as the table the transitions are built from.
 */
class PageTransitionsTest {

    private val left = AnimatedContentTransitionScope.SlideDirection.Left
    private val right = AnimatedContentTransitionScope.SlideDirection.Right

    @Test
    fun `a push from a tab enters from the right`() {
        assertEquals(
            left,
            pageEnterDirection(
                from = AppRoutes.DASHBOARD,
                to = AppRoutes.SETTINGS,
                popped = false
            )
        )
    }

    @Test
    fun `a pop reveals the previous page from the left`() {
        assertEquals(
            "Back must unwind the push: Settings entered from the right, so the " +
                "dashboard it reveals enters from the left as Settings leaves to the right",
            right,
            pageEnterDirection(
                from = AppRoutes.SETTINGS,
                to = AppRoutes.DASHBOARD,
                popped = true
            )
        )
    }

    @Test
    fun `a push to a tab further along the bar travels left`() {
        assertEquals(
            left,
            pageEnterDirection(
                from = AppRoutes.DASHBOARD,
                to = AppRoutes.LIBRARY,
                popped = false
            )
        )
    }

    @Test
    fun `a tab pop travels back the way it came`() {
        assertEquals(
            "Library is to the right of Home on the bar, so going back is a " +
                "rightward move even though it is also a pop",
            right,
            pageEnterDirection(
                from = AppRoutes.LIBRARY,
                to = AppRoutes.DASHBOARD,
                popped = true
            )
        )
    }

    @Test
    fun `the tier list keeps its own vertical move`() {
        // The direction helper is not consulted for the tier list - `enterPage`
        // and `popEnterPage` branch on it first - but the tab pair is still
        // ordered, so a future caller cannot get a nonsensical answer.
        assertEquals(
            right,
            pageEnterDirection(
                from = AppRoutes.TIER_LIST,
                to = AppRoutes.DASHBOARD,
                popped = true
            )
        )
    }

    @Test
    fun `unknown routes still have a direction`() {
        assertEquals(left, pageEnterDirection(from = null, to = null, popped = false))
        assertEquals(
            "a pop of a route the bar does not know must still unwind rather than " +
                "enter from the push edge",
            right,
            pageEnterDirection(from = "somewhere_new", to = null, popped = true)
        )
    }

    @Test
    fun `a push gives the front page the quarter travel and the under page the twelfth`() {
        assertEquals(
            "Home -> Settings: Settings is the front page (a quarter in, from " +
                "94%) and Home is covered underneath (a twelfth, back to 98%)",
            PageTravel(
                enterOffsetDivisor = 4,
                enterInitialScale = 0.94f,
                exitOffsetDivisor = 12,
                exitTargetScale = 0.98f
            ),
            pageTravel(AppRoutes.DASHBOARD, AppRoutes.SETTINGS, popped = false)
        )
    }

    @Test
    fun `a pop swaps the travel and the scales, it does not just flip the direction`() {
        assertEquals(
            "Settings -> Home on Back: Settings is now the front page leaving " +
                "(a quarter out, to 94%) and Home is the under page revealed " +
                "(a twelfth in, from 98%). Keeping the push numbers here - the " +
                "old behaviour - is what made Back look like a push from the " +
                "other edge",
            PageTravel(
                enterOffsetDivisor = 12,
                enterInitialScale = 0.98f,
                exitOffsetDivisor = 4,
                exitTargetScale = 0.94f
            ),
            pageTravel(AppRoutes.SETTINGS, AppRoutes.DASHBOARD, popped = true)
        )
    }

    @Test
    fun `tab moves travel less, and swap the same way on a pop`() {
        assertEquals(
            PageTravel(4, 0.96f, 12, 0.98f),
            pageTravel(AppRoutes.DASHBOARD, AppRoutes.LIBRARY, popped = false)
        )
        assertEquals(
            "Library -> Home by Back: Home is revealed as the under page and " +
                "Library leaves as the front page - the bar order still decides " +
                "the direction, but the roles follow the pop",
            PageTravel(12, 0.98f, 4, 0.96f),
            pageTravel(AppRoutes.LIBRARY, AppRoutes.DASHBOARD, popped = true)
        )
    }

    @Test
    fun `popping back onto the tier list is its rise, not a sideways slide`() {
        assertEquals(
            PageEnterKind.TIER_RISE,
            pageEnterKind(from = AppRoutes.DASHBOARD, to = AppRoutes.TIER_LIST)
        )
        assertEquals(
            "Settings -> Tiers on Back must rise like a push onto the board " +
                "does. This case was missing from popEnterPage, so the board " +
                "slid in from the side while the leaving page faded - two " +
                "directions in one frame",
            PageEnterKind.TIER_RISE,
            pageEnterKind(from = AppRoutes.SETTINGS, to = AppRoutes.TIER_LIST)
        )
    }

    @Test
    fun `leaving the tier list fades the arrival underneath, on a push and a pop`() {
        assertEquals(
            PageEnterKind.TIER_FADE,
            pageEnterKind(from = AppRoutes.TIER_LIST, to = AppRoutes.DASHBOARD)
        )
        assertEquals(
            PageEnterKind.SLIDE,
            pageEnterKind(from = AppRoutes.DASHBOARD, to = AppRoutes.SETTINGS)
        )
    }

    @Test
    fun `the viewer's own profile is a tab, not a pushed page`() {
        assertEquals(
            left,
            pageEnterDirection(
                from = AppRoutes.DASHBOARD,
                to = ProfileRoutes.OWN_ROUTE,
                popped = false
            )
        )
        assertEquals(
            right,
            pageEnterDirection(
                from = ProfileRoutes.OWN_ROUTE,
                to = AppRoutes.DASHBOARD,
                popped = true
            )
        )
    }
}
