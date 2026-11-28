package com.anisequel

import com.anisequel.ui.format.counted
import com.anisequel.ui.format.noun
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A count agrees with the noun it counts, and the copy that hard-coded it does not come back.
 *
 * ## Why this exists
 *
 * Nine strings across seven screens printed "1 titles", "1 comments", "1 files" - the
 * accounts a reader is most likely to look at are the new ones, and those are exactly the
 * ones with one of everything. `ProfileStatsTab` had already written the rule down ("a count
 * interpolated into a fixed plural is a sentence that only reads correctly for the accounts
 * nobody looks at") and then guarded only its own line, which is why the other seven were
 * free to drift: a rule that lives in one screen is a rule the other screens never hear.
 * [counted] is the rule in one place; this test is the part that keeps a new screen from
 * spelling it out again.
 *
 * The locale half is the same class of bug one level down: `lowercase()` with no locale maps
 * `I` to a dotless `i` on a Turkish phone, so a HUAWEI build stopped being a Huawei and a
 * YouTube host stopped matching itself.
 */
class CountedCopyTest {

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
    fun `counted agrees with the noun it counts`() {
        assertEquals("1 title", counted(1, "title"))
        assertEquals("0 titles", counted(0, "title"))
        assertEquals("3 titles", counted(3, "title"))
        assertEquals("1 comment", counted(1, "comment"))
        assertEquals("2 comments", counted(2, "comment"))
        assertEquals("1 file", counted(1, "file"))
        // The irregular plural has to be sayable, or a caller with one spells it by hand.
        assertEquals("2 entries", counted(2, "entry", "entries"))
    }

    @Test
    fun `noun alone agrees for a caller that formats its own number`() {
        assertEquals("favourite", noun(1, "favourite"))
        assertEquals("favourites", noun(0, "favourite"))
        assertEquals("favourites", noun(5, "favourite"))
    }

    @Test
    fun `no screen interpolates a bare count before a plural noun`() {
        val legacy = mapOf(
            "screens/notifications/NotificationThreadScreen.kt" to listOf(
                "\"\$it comments\"",
                "\"\$it views\""
            ),
            "screens/tier/TierBoardChrome.kt" to listOf("Rank \$candidatesCount titles"),
            "viewmodel/TierListViewModel.kt" to listOf("Ranked \$placed titles"),
            "screens/settings/JokeSettingsTab.kt" to listOf("\$lineCount lines"),
            "screens/studio/StudioSections.kt" to listOf("format(favourites)} favourites"),
            "screens/tier/TierLibraryScreen.kt" to listOf("\${section.librarySize} titles"),
            "screens/settings/BackupRestoreCard.kt" to listOf("fileCount} files")
        )
        legacy.forEach { (path, literals) ->
            val source = ui(path)
            literals.forEach { literal ->
                assertFalse(
                    "$path still prints \"1 ...\" for a single item: $literal",
                    source.contains(literal)
                )
            }
        }
    }

    @Test
    fun `every fixed screen routes its count through the helper`() {
        listOf(
            "screens/notifications/NotificationThreadScreen.kt",
            "screens/tier/TierBoardChrome.kt",
            "viewmodel/TierListViewModel.kt",
            "screens/settings/JokeSettingsTab.kt",
            "screens/settings/BackupRestoreCard.kt",
            "screens/tier/TierLibraryScreen.kt"
        ).forEach { path ->
            assertTrue("$path does not use counted()", ui(path).contains("counted("))
        }
        // The favourites chip groups its own digits through the observable locale, so it
        // asks the helper only for the noun.
        assertTrue(
            "StudioSections does not use noun()",
            ui("screens/studio/StudioSections.kt").contains("noun(favourites")
        )
    }

    @Test
    fun `brand matching survives a Turkish lower case`() {
        val source = ui("components/update/InstallPermissionGuide.kt")
        assertTrue(
            "InstallPermissionGuide lower-cases the manufacturer without a locale, so " +
                "HUAWEI reads as huaweı on a Turkish phone and matches no brand",
            source.contains("lowercase(Locale.ROOT)")
        )
    }

    @Test
    fun `the embed host match survives a Turkish lower case`() {
        val source = ui("components/detail/info/NovaTrailerEmbed.kt")
        assertTrue(
            "the trailer host is lower-cased without a locale, so an upper-case host the " +
                "player navigates to stops matching itself on a Turkish phone",
            source.contains("lowercase(Locale.ROOT)")
        )
    }

    @Test
    fun `a notification status is lower-cased with the root locale`() {
        val source = ui("screens/notifications/NotificationActivityScreen.kt")
        assertTrue(
            "the thread head lower-cases an AniList status without a locale: REPEATING " +
                "drew \"repeatıng\" beside otherwise English copy on a Turkish phone",
            source.contains("lowercase(Locale.ROOT)")
        )
    }

    @Test
    fun `the conversation clock is pinned to the root locale`() {
        val source = ui("screens/profile/MessageConversation.kt")
        assertTrue(
            "CONVERSATION_TIME is built without a locale, so it draws the device's month " +
                "names in an English thread and freezes whichever locale was current when " +
                "the class was first loaded",
            source.contains("ofPattern(\"d MMM, HH:mm\", Locale.ROOT)")
        )
    }
}
