package com.anisequel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every relative timestamp in the UI is driven by the shared minute tick.
 *
 * ## Why this exists
 *
 * `Instant.now()` inside a composable is read once per composition and then never again, so
 * a line built from it is a label that claims to be fresh and is not: the inbox froze while a
 * reader watched it, the profile header's "Updated 4m ago" moved only when something else
 * recomposed it, and the comment sheet - whose own KDoc says the wall-clock fallback "is a
 * freshness line that lies" - still fell back to it whenever the host had no ticker.
 * `rememberNowEpochSecond()` is the one clock that advances, and it is gated on the screen
 * being resumed, so a page behind another app costs nothing.
 *
 * The accessibility half is here because it is the same failure in a different sense: a
 * control whose name lives on a child that a state change removes, or inside a branch that a
 * disabled state skips, is a control with no name at all. Nothing in the unit tests can see
 * that either - a `contentDescription` is not a value any assertion here can read - so the
 * property is pinned in the source, the same way [DeprecatedMaterial3CallTest] pins the API
 * calls that compile and ship.

 */
class UiTickerDisciplineTest {

    private val root: File by lazy {
        var dir = File(".").absoluteFile
        while (!File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile ?: error("no settings.gradle.kts above the working directory")
        }
        dir
    }

    private fun ui(path: String): String {
        val file = File(root, "app/src/main/java/com/anisequel/ui/$path")
        assertTrue("missing $path", file.isFile)
        return file.readText()
    }

    @Test
    fun `every relative timestamp in a screen is driven by the minute tick`() {
        listOf(
            "screens/settings/NotificationSettingsPage.kt",
            "screens/profile/ProfileHeaderCard.kt",
            "screens/profile/CommentRows.kt",
            "screens/profile/CommentThread.kt",
            "screens/profile/ProfileTextActivityCard.kt"
        ).forEach { path ->
            val source = ui(path)
            assertTrue(
                "$path formats a relative time without rememberNowEpochSecond, so the " +
                    "label is computed once and never advances",
                source.contains("rememberNowEpochSecond()")
            )
            assertFalse(
                "$path still reads Instant.now() inside composition; the label it builds " +
                    "will go stale while it is on screen",
                source.contains("Instant.now()")
            )
        }
    }

    @Test
    fun `the checked-ago label cannot fall back to the wall clock`() {
        val source = ui("screens/profile/CommentThread.kt")
        assertTrue(
            "checkedAgoLabel still accepts a null clock, so a host without a ticker gets " +
                "a freshness line that never moves",
            source.contains("checkedAgoLabel(lastCheckedAtMillis: Long, nowEpochSecond: Long)")
        )
        assertTrue(
            "the header does not start its own clock when the feed already supplies one",
            source.contains("val ticker = nowEpochSecond ?: rememberNowEpochSecond()")
        )
        assertTrue(
            "the checked-ago label is built from the resolved tick, not the nullable one",
            source.contains("checkedAgoLabel(lastCheckedAtMillis, ticker)")
        )
    }

    /**
     * A row borrows its feed's clock instead of starting one.
     *
     * `ProfileClock` writes the rule down - "one helper, called once per visible feed" -
     * and the rows broke it: `rememberNowEpochSecond()` was read unconditionally in
     * `CommentTimestamp` and `ActivityAuthorRow`, so a forty-comment thread on the
     * profile started forty 60-second timers for a value its feed had already computed.
     * The elvis is what makes the sheet's own fallback appear only where no feed
     * supplies a tick - the notification thread.
     */
    @Test
    fun `a row borrows the feed's minute tick instead of starting another`() {
        listOf(
            "screens/profile/CommentRows.kt",
            "screens/profile/ProfileTextActivityCard.kt"
        ).forEach { path ->
            val source = ui(path)
            assertTrue(
                "$path starts a minute clock per row even when its feed passes one",
                source.contains("nowEpochSecond ?: rememberNowEpochSecond()")
            )
            assertFalse(
                "$path still starts an unconditional minute clock per row",
                Regex("val ticker = rememberNowEpochSecond\\(\\)").containsMatchIn(source)
            )
        }
    }

    @Test
    fun `the refresh button keeps its name while it spins`() {
        val source = ui("components/AniTopAppBar.kt")
        assertTrue(
            "the refresh button is described only by its icon, so the spinner leaves " +
                "TalkBack with an unnamed disabled button for the whole refresh",
            source.contains("\"Refreshing lists\"")
        )
        assertTrue(
            "the resting name disappeared from the refresh button",
            source.contains("\"Refresh lists\"")
        )
    }

    @Test
    fun `the avatar button is described while it is disabled`() {
        val source = ui("components/ProfileAvatarButton.kt")
        assertTrue(
            "the disabled branch of the avatar button still skips contentDescription, so " +
                "TalkBack reads an unnamed button",
            source.contains("if (!enabled) disabled()")
        )
    }

    @Test
    fun `the likers count keeps a full touch target inside the like row`() {
        val source = ui("components/EngagementAction.kt")
        assertTrue(
            "the likers count is a 32dp strip inside the like target, so a near miss " +
                "likes the post instead of opening the likers",
            source.contains("minHeight = 48.dp")
        )
    }

    @Test
    fun `the conversation meta line ellipsizes instead of clipping`() {
        val source = ui("screens/profile/MessageConversation.kt")
        assertTrue(
            "the author-and-time line is maxLines = 1 without an overflow, so a long " +
                "name is cut mid-glyph",
            source.contains("overflow = TextOverflow.Ellipsis")
        )
    }
}
