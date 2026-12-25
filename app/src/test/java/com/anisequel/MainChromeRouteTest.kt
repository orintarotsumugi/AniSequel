package com.anisequel

import com.anisequel.ui.navigation.AppRoutes
import com.anisequel.ui.navigation.ProfileRoutes
import com.anisequel.ui.navigation.WrapUpRoutes
import com.anisequel.ui.navigation.isMainChromeRoute
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The routes an auth emission leaves the reader on.
 *
 * An auth change used to pull the reader to Dashboard from the notification
 * detail routes and the Other hub, and a dropped session could leave those
 * signed-in-only pages on screen without the login replacement. This pins the
 * set so a new pushed destination has to be considered here.
 */
class MainChromeRouteTest {

    @Test
    fun `the bar pages and their signed-in descendants retain the reader`() {
        listOf(
            AppRoutes.DASHBOARD,
            AppRoutes.LIBRARY,
            AppRoutes.SEARCH,
            AppRoutes.TIER_LIST,
            ProfileRoutes.OWN_ROUTE,
            WrapUpRoutes.ROUTE,
            AppRoutes.SETTINGS,
            AppRoutes.SETTINGS_NOTIFICATIONS,
            AppRoutes.NOTIFICATIONS,
            AppRoutes.NOTIFICATION_MEDIA,
            AppRoutes.NOTIFICATION_ACTIVITY,
            AppRoutes.NOTIFICATION_THREAD,
            AppRoutes.OTHER,
            AppRoutes.SCHEDULE,
            AppRoutes.NEXT_UP
        ).forEach { route ->
            assertTrue("$route must survive an auth emission", route.isMainChromeRoute())
        }
    }

    @Test
    fun `unrelated and null routes are not treated as main pages`() {
        assertFalse(AppRoutes.LOGIN.isMainChromeRoute())
        assertFalse(AppRoutes.DASHBOARD_USER.isMainChromeRoute())
        assertFalse(ProfileRoutes.BY_ID.isMainChromeRoute())
        assertFalse("somewhere_new".isMainChromeRoute())
        assertFalse((null as String?).isMainChromeRoute())
    }
}
