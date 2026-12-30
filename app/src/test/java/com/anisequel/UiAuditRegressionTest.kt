package com.anisequel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Regression pins for the UI audit fixes.
 *
 * The properties here are hard to see in a JVM unit test: lazy keys, IME
 * insets, measured drag geometry and picker failure guards are Compose/runtime
 * behaviour. The repository pins those in source, the same way
 * [UiTickerDisciplineTest] and [DeprecatedMaterial3CallTest] do, so a later
 * cleanup cannot quietly reintroduce the old shape.
 */
class UiAuditRegressionTest {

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

    private fun assertContains(path: String, needle: String, why: String) {
        assertTrue("$path: $why", ui(path).contains(needle))
    }

    private fun assertNotContains(path: String, needle: String, why: String) {
        assertFalse("$path: $why", ui(path).contains(needle))
    }

    @Test
    fun `nova failed refinement keeps the searched term`() {
        val source = ui("screens/nova/NovaSearchScreen.kt")
        // The result caption must keep naming the term whose results are shown.
        val failureBlock = Regex("""\.onFailure \{ failure ->([\s\S]*?)\n                \}""")
            .find(source)
            ?.groupValues
            ?.get(1)
            .orEmpty()
        assertTrue("could not locate NovaSearch's failure handler", failureBlock.isNotEmpty())
        assertFalse(
            "a failed refinement overwrites searchedTerm, so the caption names a search " +
                "whose cards are not on screen",
            failureBlock.contains("searchedTerm =")
        )
    }

    @Test
    fun `message sheet owns its ime insets and stays lazy`() {
        val path = "screens/profile/MessageDetailSheet.kt"
        assertContains(path, "contentWindowInsets = { WindowInsets(0, 0, 0, 0) }", "sheet insets are reset")
        assertContains(path, "WindowInsets.ime.union(WindowInsets.navigationBars)", "IME and nav insets applied")
        assertContains(path, "LazyColumn(", "thread body is a LazyColumn")
        assertNotContains(path, "verticalScroll(", "thread body is no longer a fully composed scroll column")
    }

    @Test
    fun `conversation rows are lazy and keyed`() {
        val path = "screens/profile/MessageConversation.kt"
        assertContains(path, "fun LazyListScope.conversationItems", "conversation renders as lazy items")
        assertContains(path, "items(", "conversation uses lazy items")
        assertContains(path, "item(key = \"conversation_earlier\")", "earlier action has a stable key")
    }

    @Test
    fun `comment thread state follows the activity and the list`() {
        assertContains(
            "screens/profile/ActivityCommentsSheet.kt",
            "key(state.activityId) {",
            "thread-scoped editor and GIF state reset per activity"
        )
        val thread = ui("screens/profile/CommentThread.kt")
        assertTrue(
            "isAtBottom must be remembered against the supplied listState",
            Regex("""remember\(listState\)\s*\{\s*derivedStateOf""").containsMatchIn(thread)
        )
        assertContains(
            "screens/profile/CommentThread.kt",
            "remember(visible) { visible.map { it.id } }",
            "drawnIds is not rebuilt on every recomposition"
        )
    }

    @Test
    fun `profile library waits for the remembered type before loading manga`() {
        val source = ui("screens/profile/ProfileLibraryTab.kt")
        assertTrue(
            "LaunchedEffect(type, rememberedTypePending) must gate the manga load",
            Regex("""LaunchedEffect\(type, rememberedTypePending\)""").containsMatchIn(source)
        )
        assertTrue(
            "the effect must return while rememberedTypePending is true",
            Regex("""if \(rememberedTypePending\) return@LaunchedEffect""").containsMatchIn(source)
        )
        val activityPage = ui("screens/profile/ProfileActivityPage.kt")
        assertFalse(
            "inbox state is still collected at page level, so every inbox emission " +
                "recomposes the whole Activity page",
            Regex("(?m)^    val messagesState by messagesViewModel\\.state\\.collectAsStateWithLifecycle\\(\\)")
                .containsMatchIn(activityPage)
        )
    }

    @Test
    fun `calendar grid exposes day selection to screen readers`() {
        val path = "screens/profile/ActivityCalendarCard.kt"
        assertContains(path, "import androidx.compose.ui.semantics.CustomAccessibilityAction", "custom action import")
        assertContains(path, "customActions = calendarSelectionActions(", "grid exposes actions")
        assertContains(path, "Select previous day", "previous-day action")
        assertContains(path, "Clear selected day", "clear-selection action")
    }

    @Test
    fun `refresh preview only reloads on gif changes and picker launches are guarded`() {
        assertContains(
            "screens/settings/RefreshAnimationSection.kt",
            "reloadKey = gifRetryKey",
            "style/replay taps no longer re-copy the gif asset"
        )
        assertContains(
            "screens/settings/RefreshAnimationSection.kt",
            "No photo picker is available on this device.",
            "missing gif picker is reported instead of crashing"
        )
        assertContains(
            "screens/settings/TypeSettingsTab.kt",
            "No file picker is available on this device.",
            "missing font picker is reported instead of crashing"
        )
    }

    @Test
    fun `settings header keeps a 48dp target and motion accordion survives recreation`() {
        val components = ui("screens/settings/SettingsComponents.kt")
        assertTrue(
            "collapsible section header must have a 48dp minimum height",
            Regex("""heightIn\(min = 48\.dp\)[\s\S]{0,240}sectionCardToggle""").containsMatchIn(components)
        )
        assertContains(
            "screens/settings/MotionStudioTab.kt",
            "var expandedCard by rememberSaveable",
            "accordion state survives activity/process recreation"
        )
    }

    @Test
    fun `settings search precomputes normalized text and query tokens`() {
        assertContains(
            "screens/settings/SettingsSearchRanking.kt",
            "internal class PreparedSearchResult",
            "normalized search text is cached per index entry"
        )
        assertContains(
            "screens/settings/SettingsSearchRanking.kt",
            "matchesToken(token, words, compactHaystack)",
            "fuzzy matching uses the pre-split words"
        )
        assertContains(
            "screens/settings/SettingsSearchIndex.kt",
            "preparedResults",
            "index scores prepared entries"
        )
        assertContains(
            "screens/settings/SettingsSearch.kt",
            "highlightSearchRanges(text, queryTokens)",
            "highlights reuse one normalized token list"
        )
    }

    @Test
    fun `nova shelf drag uses measured rows instead of a fixed pitch`() {
        val path = "screens/settings/InterfaceNovaHome.kt"
        assertContains(path, "mutableStateMapOf<NovaHomeSection, Int>()", "row heights are measured")
        assertContains(path, "onSizeChanged { rowHeights[section] = it.height }", "rows report their height")
        assertContains(path, "internal fun reorderShelfOnDrag(", "drag target is computed from slot geometry")
        assertContains(path, "val pointerCenter = slotTop(order, from)", "drag target uses measured slots")
        assertNotContains(path, "rowHeightPx = with(LocalDensity.current) { SectionRowHeight.toPx() }", "fixed pitch removed")
    }

    @Test
    fun `tier sheets respect the IME and lists hoist derived work`() {
        listOf(
            "screens/tier/TierSearchSheet.kt",
            "screens/tier/TierBoardFilterSheet.kt",
            "screens/tier/TierBoardExportSheet.kt"
        ).forEach { path ->
            assertContains(path, "WindowInsets.ime.union(WindowInsets.navigationBars)", "keyboard inset applied")
            assertContains(path, "contentWindowInsets = { WindowInsets(0, 0, 0, 0) }", "sheet insets reset")
        }
        assertContains(
            "screens/studio/StudioScreen.kt",
            "val wallTitles = remember(current.shelves)",
            "wall flatMap is hoisted out of each recomposition"
        )
        assertContains(
            "screens/tier/TierListScreen.kt",
            "val sectionDocuments = remember(library.documents, section)",
            "document filtering is remembered per shelf"
        )
    }
}
