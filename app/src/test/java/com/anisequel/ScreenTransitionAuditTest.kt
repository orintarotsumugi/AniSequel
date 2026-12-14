package com.anisequel

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Screen-transition wiring from the whole-UI audit, in the source.
 *
 * None of these defects show up in a JVM test - they are dismissal settlements,
 * first-frame scroll positions and touch bounds - so they are pinned at the
 * source, like [InfoPageAnimationTest] pins the info page. Each assertion names
 * the failure it exists to keep out:
 *
 * - the poster export sheet unmounted on its result in the same frame, so it
 *   blinked out under its scrim instead of sliding down;
 * - the likers tray cleared its state before navigating (instant unmount), and
 *   on the notifications host never cleared it, so returning reopened the tray;
 * - the login tab switch sprang the measured height between two cards;
 * - the poster control tabs composed at the previous tab's scroll offset for
 *   one frame, and the search grid drew one frame at the old offset before its
 *   reset effect ran;
 * - rotations dropped the dashboard recovery overlay, the onboarding walk's
 *   scroll, the theme sheet's scroll and the studio title sheet;
 * - dynamic lists (messages, tray, rails, people) popped their rearrangements
 *   instead of sliding them;
 * - four controls sat under the 48dp touch floor next to a larger control that
 *   swallowed the miss.
 */
class ScreenTransitionAuditTest {

    @Test
    fun `the export sheet hides before it reports its result`() {
        val sheet = codeOnly(source(POSTER_EXPORT_SHEET))
        // The hide-then-report settlement lives in the shared helper (that is
        // where `sheetState.hide()` belongs); this sheet parks its result and
        // rides the same helper the swipe path uses, instead of keeping a
        // second copy of the settlement that can drift from the first.
        assertTrue(
            "the result rides the single shared dismissal settlement",
            sheet.contains("val dismissSheet = rememberSheetDismissal(sheetState)") &&
                !sheet.contains("val reportResult")
        )
        assertTrue(
            "the result is parked before the settlement is run",
            sheet.indexOf("pendingResult = message") < sheet.indexOf("dismissSheet()")
        )
        assertTrue(
            "the host is told from inside the settlement, after the hide",
            sheet.indexOf("result.value(pending)") > sheet.indexOf("val dismissSheet")
        )
        assertFalse(
            "no second copy of the hide settlement in this sheet",
            sheet.contains("sheetState.hide()")
        )
        assertTrue(
            "the swipe path goes through the same settlement",
            sheet.contains("onDismissRequest = dismissSheet")
        )
    }

    @Test
    fun `the likers tray hides before it opens a profile`() {
        val sheet = codeOnly(source(LIKERS_SHEET))
        assertTrue(
            "the tray settles through the shared dismissal helper",
            sheet.contains("rememberSheetDismissal(sheetState)")
        )
        assertTrue(
            "the tapped person is parked for the settlement",
            sheet.contains("pendingUser = liker")
        )
        assertTrue(
            "the row tap runs the settlement, not a bare callback",
            sheet.contains("closeThenOpen()")
        )
        assertFalse(
            "the profile host must not clear the state ahead of the hide",
            codeOnly(source(PROFILE_TABS)).contains("onOpenUser = if (onOpenUser != null)")
        )
    }

    @Test
    fun `the login tabs do not spring their measured height`() {
        val login = codeOnly(source(LOGIN))
        assertTrue(
            "the tab switch drops the size transform like the profile tabs",
            login.contains("fadeOut(ExpressiveMotion.FastEffects)) using null")
        )
    }

    /**
     * The tier shelf <-> board swap is a fixed-size swap on the fast spring.
     *
     * Both sides are `fillMaxSize()`, so the default `SizeTransform` measured
     * both trees every frame to animate a size that never changes - the waste
     * the profile tabs, Settings and `StateCrossfade` already dropped it for.
     * The slide also rode `DefaultSpatialOffset`, the slow list-settle spring,
     * so a second tap on a list landed while the first slide was still going.
     * And the board's scale-in was bouncy: a full-screen page growing past
     * 100% and shrinking back, the same overshoot the route transitions had.
     * Route pages settle for the same reason, pinned here beside it.
     */
    @Test
    fun `the tier shelf swap drops the size animation and settles instead of bouncing`() {
        val tier = codeOnly(source(TIER_LIST_SCREEN))
        assertTrue(
            "the shelf/board swap must drop the default SizeTransform: both sides " +
                "are fillMaxSize(), so it remeasured both trees for a size that " +
                "never changes",
            tier.contains("sizeTransform = null")
        )
        assertTrue(
            "the shelf/board slide must ride the fast page token, not the slow " +
                "list-settle spring a second tap outruns",
            tier.contains("ExpressiveMotion.FastSpatialOffset")
        )
        assertFalse(
            "DefaultSpatialOffset is the list-settle spring; a chained tap on a " +
                "list lands while its slide is still travelling",
            tier.contains("ExpressiveMotion.DefaultSpatialOffset")
        )
        assertFalse(
            "a bouncy scale-in grows a full-screen board past the display",
            tier.contains("ExpressiveMotion.BouncySpatial")
        )

        val pages = codeOnly(source(PAGE_TRANSITIONS))
        assertTrue(
            "route pages must settle onto the display, not bounce past it",
            pages.contains("ExpressiveMotion.SettleSpatial")
        )
        assertFalse(
            "BouncySpatial on a full-screen route scale-in overshoots past 100% " +
                "on Chill and softer - the cover-viewer glitch, at route scale",
            pages.contains("ExpressiveMotion.BouncySpatial")
        )
    }

    @Test
    fun `poster tabs and search results start at their own top`() {
        val panel = codeOnly(source(POSTER_PANEL))
        assertFalse(
            "a shared scroll state reset by effect flashes the old offset",
            panel.contains("LaunchedEffect(tab)")
        )
        assertTrue(
            "each poster tab remembers its own scroll",
            panel.contains(".verticalScroll(rememberScrollState())")
        )
        val search = codeOnly(source(SEARCH))
        assertTrue(
            "the grid state is keyed on the answer, so frame one is the top",
            search.contains("key(results, activeType) { rememberLazyGridState() }")
        )
        assertFalse(
            "an effect reset runs after the first frame has drawn",
            search.contains("LaunchedEffect(results, activeType)")
        )
    }

    @Test
    fun `reduced-motion places survive a rotation`() {
        val dashboard = codeOnly(source(DASHBOARD))
        assertTrue(
            "the recovery flags are saved across a turn",
            dashboard.contains("var awaitingRecovery by rememberSaveable") &&
                dashboard.contains("var showRecovery by rememberSaveable")
        )
        assertTrue(
            "each onboarding step saves its own scroll",
            codeOnly(source(SETUP_WALK)).contains("saver = ScrollState.Saver")
        )
        assertTrue(
            "the theme sheet saves its scroll beside its theme key",
            codeOnly(source(THEME_SHEET))
                .contains("rememberSaveable(theme.id, theme.label, saver = ScrollState.Saver)")
        )
        val studio = codeOnly(source(STUDIO))
        assertTrue(
            "the studio sheet's id is saved beside its node",
            studio.contains("var selectedMediaId by rememberSaveable(studioId)")
        )
        assertTrue(
            "the node is re-resolved from the shelves after a turn",
            studio.contains("shelf.titles.firstOrNull")
        )
    }

    @Test
    fun `lists that rearrange under the reader slide instead of popping`() {
        for (path in listOf(MESSAGES_TAB, TIER_TRAY, CONTINUE_RAIL, RECOMMENDATIONS, LIKERS_SHEET)) {
            assertTrue(
                "${path.substringAfterLast('/')} animates its item placement",
                codeOnly(source(path)).contains(".animateItem(")
            )
        }
        val social = codeOnly(source(SOCIAL_TAB))
        assertTrue(
            "both people modes animate placement",
            social.split(".animateItem(").size - 1 >= 2
        )
    }

    @Test
    fun `the smallest targets carry a full touch area`() {
        assertTrue(
            "the joke favourite targets 48dp around its glyph",
            nearBefore(source(JOKE_PILL), "testTag(\"joke_favourite\")", ".size(48.dp)")
        )
        assertTrue(
            "the reply-target clear chip targets 48dp",
            nearBefore(source(COMPOSER), "activity_reply_target_clear", ".size(48.dp)")
        )
        val browser = source(THEME_BROWSER)
        assertTrue(
            "the browser play button wraps its 40dp circle in a 48dp target",
            nearBefore(browser, "theme_browser_play_", ".size(48.dp)")
        )
        assertTrue(
            "the drawn circle keeps its size",
            browser.contains(".size(40.dp)")
        )
        val section = source(THEME_SECTION)
        assertTrue(
            "the info rail play button wraps its 38dp circle in a 48dp target",
            nearBefore(section, "theme_song_play_", ".size(48.dp)")
        )
        assertTrue(
            "the drawn circle keeps its size",
            section.contains(".size(38.dp)")
        )
    }

    private fun codeOnly(text: String): String =
        text.replace(Regex("/\\*[\\s\\S]*?\\*/"), "").replace(Regex("//[^\\n]*"), "")

    private fun source(path: String): String = File(findProjectRoot(), path).readText()

    /** [needle] occurs within the [window] characters before [anchor]. */
    private fun nearBefore(text: String, anchor: String, needle: String, window: Int = 500): Boolean {
        val at = text.indexOf(anchor)
        return at >= 0 && text.substring(maxOf(0, at - window), at).contains(needle)
    }

    private fun findProjectRoot(): File {
        var directory = File("").absoluteFile
        while (!File(directory, "gradle.properties").isFile) {
            directory = directory.parentFile
                ?: error("Could not find the project root from ${File("").absoluteFile}")
        }
        return directory
    }

    private companion object {
        const val POSTER_EXPORT_SHEET =
            "app/src/main/java/com/anisequel/ui/poster/PosterExportSheet.kt"
        const val POSTER_PANEL =
            "app/src/main/java/com/anisequel/ui/poster/PosterControlsPanel.kt"
        const val LIKERS_SHEET =
            "app/src/main/java/com/anisequel/ui/screens/profile/ActivityLikersSheet.kt"
        const val PROFILE_TABS =
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileTabsContent.kt"
        const val LOGIN =
            "app/src/main/java/com/anisequel/ui/screens/login/LoginScreen.kt"
        const val TIER_LIST_SCREEN =
            "app/src/main/java/com/anisequel/ui/screens/tier/TierListScreen.kt"
        const val PAGE_TRANSITIONS =
            "app/src/main/java/com/anisequel/ui/navigation/PageTransitions.kt"
        const val SETUP_WALK =
            "app/src/main/java/com/anisequel/ui/screens/login/FirstRunSetupWalk.kt"
        const val SEARCH =
            "app/src/main/java/com/anisequel/ui/screens/nova/NovaSearchScreen.kt"
        const val DASHBOARD =
            "app/src/main/java/com/anisequel/ui/screens/dashboard/DashboardScreen.kt"
        const val THEME_SHEET =
            "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongDetailSheet.kt"
        const val THEME_SECTION =
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoThemeSongsSection.kt"
        const val THEME_BROWSER =
            "app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongsBrowser.kt"
        const val STUDIO =
            "app/src/main/java/com/anisequel/ui/screens/studio/StudioScreen.kt"
        const val MESSAGES_TAB =
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileMessagesTab.kt"
        const val TIER_TRAY =
            "app/src/main/java/com/anisequel/ui/screens/tier/TierTray.kt"
        const val CONTINUE_RAIL =
            "app/src/main/java/com/anisequel/ui/screens/nova/NovaHomePieces.kt"
        const val RECOMMENDATIONS =
            "app/src/main/java/com/anisequel/ui/screens/recommend/RecommendationScreen.kt"
        const val SOCIAL_TAB =
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileSocialTab.kt"
        const val JOKE_PILL =
            "app/src/main/java/com/anisequel/ui/components/JokeToastPill.kt"
        const val COMPOSER =
            "app/src/main/java/com/anisequel/ui/screens/profile/CommentComposer.kt"
    }
}
