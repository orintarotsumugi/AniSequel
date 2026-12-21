package com.anisequel

import com.anisequel.data.storage.AppStorageArea
import com.anisequel.data.storage.AppStorageEntry
import com.anisequel.data.storage.AppStorageKind
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the storage, Device Manager and Settings fixes from the PR review.
 *
 * Like the other Settings audits this is a source-level guard: the unit-test
 * source set has no Compose harness, and each failure here is a shape that
 * compiles, passes a quick look, and only shows up to the reader as a truncated
 * file, a disabled card or a control that forgets what they typed. The
 * clearable-area rule is exercised directly because it is pure Kotlin.
 */
class StorageAndSettingsUiTest {

    private val settings = "app/src/main/java/com/anisequel/ui/screens/settings/"
    private val data = "app/src/main/java/com/anisequel/data/"

    private fun source(path: String): String {
        val file = File(findProjectRoot(), path)
        assertTrue(
            "could not read ${file.path}; a guard silently passing on a missing file is useless",
            file.isFile
        )
        return file.readText()
    }

    private fun code(path: String): String = source(path)
        .let { Regex("""/[*][\s\S]*?[*]/""").replace(it, "") }
        .lines()
        .filterNot { it.trimStart().startsWith("//") }
        .joinToString("\n")

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }

    @Test
    fun `only reproducible areas are offered for clearing`() {
        val clearable = setOf(
            AppStorageArea.DIAGNOSTICS,
            AppStorageArea.POSTER_IDS,
            AppStorageArea.UPDATES,
            AppStorageArea.COVER_ARTWORK,
            AppStorageArea.WIDGET_COVERS,
            AppStorageArea.SVG_CACHE,
            AppStorageArea.TEMPORARY
        )
        AppStorageArea.entries.forEach { area ->
            val entry = AppStorageEntry("x", "x", 0L, AppStorageKind.SAVED, area)
            assertTrue(
                "$area should ${if (area in clearable) "" else "not "}be clearable",
                entry.clearable == area in clearable
            )
        }
        val userData = listOf(
            AppStorageArea.PREFERENCES,
            AppStorageArea.SNAPSHOTS,
            AppStorageArea.FONTS,
            AppStorageArea.CUSTOM_LOGO,
            AppStorageArea.CUSTOM_REFRESH_GIF,
            AppStorageArea.OTHER
        )
        userData.forEach { area ->
            assertFalse("$area is user data", AppStorageEntry("x", "x", 0L, AppStorageKind.SAVED, area).clearable)
        }
    }

    @Test
    fun `saved files are written through a unique sibling and moved into place`() {
        listOf(
            "repository/SnapshotStore.kt",
            "network/BetterPostersApi.kt",
            "diagnostics/CrashReports.kt",
            "diagnostics/DiagnosticsSession.kt",
            "repository/CustomLogoStore.kt",
            "repository/CustomRefreshGifStore.kt",
            "repository/GoogleFontDownloads.kt"
        ).forEach { file ->
            val text = code(data + file)
            assertTrue("$file lost its unique temp write", text.contains("createTempFile("))
            assertTrue("$file lost its atomic move", text.contains("ATOMIC_MOVE"))
        }
        val snapshot = code(data + "repository/SnapshotStore.kt")
        assertFalse(
            "SnapshotStore copies over the live file again instead of moving",
            snapshot.contains("temp.copyTo(file")
        )
        assertTrue(
            "SnapshotStore clear no longer removes nested directories",
            snapshot.contains("it.deleteRecursively()")
        )
        val poster = code(data + "network/BetterPostersApi.kt")
        assertFalse(
            "BetterPostersApi writes directly over the live cache again",
            poster.contains("file.writeText(json)")
        )
    }

    @Test
    fun `widget cover write survives a failed rename and uses a unique temp`() {
        val widget = code("app/src/main/java/com/anisequel/ui/widget/WidgetCover.kt")
        assertTrue(
            "widget cover write uses a fixed .part name again",
            widget.contains("File.createTempFile(\"\${target.name}.\", \".part\", directory)")
        )
        assertTrue(
            "a failed widget rename must replace the target with a move, not a " +
                "non-atomic copy over the live file",
            widget.contains("Files.move(") &&
                widget.contains("StandardCopyOption.REPLACE_EXISTING")
        )
        assertFalse(
            "the failed-rename branch copies over the live cover again",
            widget.contains("copyTo(target")
        )
        assertFalse(
            "the failed-rename branch drops the temp without replacing",
            widget.contains("if (!temporary.renameTo(target)) {\n                temporary.delete()")
        )
    }

    @Test
    fun `text exports prune and storage totals do not double count`() {
        val textExport = code("app/src/main/java/com/anisequel/ui/export/TextExportDelivery.kt")
        assertTrue(
            "text exports accumulate forever again",
            textExport.contains("pruneOldExports(directory, keep = file)")
        )
        val imageExport = code("app/src/main/java/com/anisequel/ui/export/ImageExportDelivery.kt")
        assertTrue(
            "pruneOldExports is private again, detached from text exports",
            imageExport.contains("internal fun pruneOldExports(")
        )
        val storage = code(data + "storage/AppStorageManager.kt")
        assertTrue(
            "storage clears only one area at a time",
            storage.contains("suspend fun clearArea(context: Context, area: AppStorageArea)")
        )
        assertTrue(
            "temporary clearing no longer recurses",
            storage.contains("clearDirectory(context.applicationContext.cacheDir)") &&
                storage.contains("child.deleteRecursively()")
        )
        assertFalse(
            "the old double-counting residual is back",
            storage.contains("val otherSaved =")
        )
    }

    @Test
    fun `device manager has a hero and a separate saved files screen`() {
        val page = source(settings + "AppStoragePage.kt")
        assertTrue("saved files are not a standalone page", page.contains("internal fun AppStoragePage("))
        assertTrue("the page does not list every entry", page.contains("snapshot.entries.forEachIndexed"))
        assertTrue("the page ignores the clearable rule", page.contains("if (entry.clearable)"))
        assertTrue("clearing has no confirmation", page.contains("AlertDialog("))
        assertTrue("the page has no back action", page.contains("Back to Device Manager"))
        assertTrue("the page does not call clearArea", page.contains("AppStorageManager.clearArea(context, pending.area)"))

        val tab = source(settings + "DeviceManagerTab.kt")
        assertTrue("Device Manager has no hero", tab.contains("DeviceHeroCard("))
        assertTrue("the saved files screen is not reachable", tab.contains("AppStorageCard(onOpen = { showStorage = true })"))
        assertTrue("system Back does not return to Device Manager", tab.contains("BackHandler { showStorage = false }"))
        assertTrue("the separate screen is never drawn", tab.contains("AppStoragePage("))
        assertTrue("the storage route is lost on rotation", tab.contains("var showStorage by rememberSaveable"))

        val card = source(settings + "AppStorageCard.kt")
        assertTrue("the summary card has no shortcut into the full screen", card.contains("onOpen:"))
        assertTrue("the summary card lost its quick temporary clear", card.contains("AppStorageManager.clearTemporary(context)"))
    }

    @Test
    fun `settings fixes keep their pinned behaviour`() {
        val backup = code(settings + "BackupRestoreCard.kt")
        assertTrue(
            "backup operations leave the previous status under the new one",
            backup.split("status = null").size >= 4
        )
        assertTrue(
            "a custom restore leaves the card busy forever",
            backup.indexOf("busy = BackupBusy.NONE") < backup.indexOf("if (onRestoreApplied != null) onRestoreApplied()")
        )

        val jokes = code(settings + "JokeSettingsTab.kt")
        assertTrue(
            "persona fields are keyed on the stored echo again",
            !jokes.contains("remember(settings.speakerName)") &&
                !jokes.contains("remember(settings.stamp)")
        )
        assertTrue(
            "persona fields use plain remember again",
            jokes.contains("var name by rememberSaveable") &&
                jokes.contains("var stamp by rememberSaveable")
        )

        val search = code(settings + "SettingsSearch.kt")
        assertTrue("search focus is lost on recomposition", search.contains("var focused by rememberSaveable"))
        assertTrue("empty-state chips have no test tag", search.contains("suggestionChipTag(suggestion)"))
        val index = code(settings + "SettingsSearchIndex.kt")
        assertTrue(
            "empty state chips are hand-written again instead of derived from suggestions",
            index.contains("fun emptyStateQueries(): List<String> = suggestions().map { it.title }")
        )

        val info = code(settings + "InfoSettingsTab.kt")
        assertTrue("certificate loading uses a string sentinel again", info.contains("mutableStateOf<String?>(null)"))
        assertFalse(
            "the certificate card compares the display string to its sentinels again",
            info.contains("fingerprint != \"Reading the certificate…\"")
        )

        val updates = code(settings + "UpdatesSettingsTab.kt")
        assertTrue("changelog absence is still blamed on the version", updates.contains("available = changelogRepository != null"))
        val updateCard = code(settings + "UpdateSectionCard.kt")
        assertTrue(
            "the check button still sits enabled and unnamed while checking",
            updateCard.contains("text = if (checking) \"Checking…\" else \"Check again\"") &&
                updateCard.contains("enabled = canCheck")
        )

        val logo = code(settings + "AppLogoSettingsPage.kt")
        assertTrue("picker launch failure crashes the page again", logo.contains("runCatching {\n                        picker.launch("))
        assertFalse(
            "reset/save spawn a racing shortcut refresh again",
            logo.contains("scope.launch { refreshShortcutWithSavedLogo(context) }")
        )

        val theme = code(settings + "ThemeTab.kt")
        assertTrue(
            "SYSTEM preview paints one palette on both halves again",
            theme.contains("val lightPreview = if (mode == ThemeMode.SYSTEM) LightColorScheme else scheme") &&
                theme.contains("val darkPreview = if (mode == ThemeMode.SYSTEM) DarkColorScheme else scheme")
        )
        assertTrue(
            "theme tile emphasis boundaries dropped",
            theme.split("whenInactive = AniSequelTheme.emphasis.boundary").size >= 3
        )

        val notifications = code(settings + "NotificationSettingsPage.kt")
        assertTrue(
            "stale reset confirmation survives a tracking change",
            notifications.contains("LaunchedEffect(preferences.trackingEnabled, viewer?.id)") &&
                notifications.contains("didReset = false")
        )
        assertTrue(
            "permission callback leaves lastStatus stale",
            notifications.contains("lastStatus = statusState.value")
        )

        val button = code(settings + "SettingsButton.kt")
        assertTrue("button padding is computed for a fixed height again", !button.contains("contentPaddingFor("))
        assertTrue("button lost the content padding", button.contains("val contentPadding = ButtonDefaults.ContentPadding"))
        assertTrue("button lost the 48dp floor", button.contains("Modifier.heightIn(min = 48.dp)"))

        val hub = code(settings + "SettingsHub.kt")
        assertTrue("hub value column truncates version strings again", hub.contains("widthIn(max = 140.dp)"))
        val deviceCard = code(settings + "DeviceManagementCard.kt")
        assertTrue(
            "device card uses its own MB formatter again",
            deviceCard.contains("AppStorageManager.formatBytes(usedBytes.coerceAtLeast(0L))")
        )
    }
}
