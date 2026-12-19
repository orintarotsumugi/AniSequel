package com.anisequel

import com.anisequel.ui.screens.login.shouldShowFirstRunSetup
import com.anisequel.ui.viewmodel.AuthUiState
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The first-run walk's gate and its save contract.
 *
 * The gate is a pure function, so it is tested as one. The rest pins the bugs
 * the walk shipped with: a draft seeded from literals (Finish silently
 * enabled the Search tab and the anime-colour feature that Skip left off),
 * previews hardcoding Material You on, a back press on the welcome page
 * completing setup, and a save whose failure left no visible way to retry.
 * These are source assertions in the style of [AnimationWiringTest] because
 * the walk is a dialog with no route a UI test can drive cheaply; they fail
 * on the exact lines that carried each bug.
 */
class OnboardingWalkTest {

    @Test
    fun `the walk shows only for a signed-in reader who has not finished it`() {
        val signedIn = AuthUiState.Authenticated(token = "token")
        assertTrue(shouldShowFirstRunSetup(completed = false, authState = signedIn))
        assertFalse(shouldShowFirstRunSetup(completed = true, authState = signedIn))
        assertFalse(
            shouldShowFirstRunSetup(completed = false, authState = AuthUiState.Restoring)
        )
        assertFalse(
            shouldShowFirstRunSetup(completed = false, authState = AuthUiState.Loading)
        )
        assertFalse(
            shouldShowFirstRunSetup(completed = false, authState = AuthUiState.Unauthenticated)
        )
        assertFalse(
            shouldShowFirstRunSetup(completed = false, authState = AuthUiState.Error("nope"))
        )
    }

    @Test
    fun `the draft seeds from the stores, not from literals that disagree with Skip`() {
        val dialog = source(DIALOG)
        assertTrue(
            "the search switch must start from the stored tab answer",
            dialog.contains("mutableStateOf(seed.searchTab)")
        )
        assertTrue(
            "the colour switch must start from the stored feature state",
            dialog.contains("mutableStateOf(seed.retainAnimeColor)")
        )
        assertFalse(
            "the old hardcoded search-on default is back: Finish and Skip disagree",
            dialog.contains("var searchShortcut by rememberSaveable { mutableStateOf(true) }")
        )
        assertFalse(
            "the old hardcoded retain-on default is back: Finish and Skip disagree",
            dialog.contains("var retainAnimeColor by rememberSaveable { mutableStateOf(true) }")
        )
    }

    @Test
    fun `saving writes every choice the walk offers, completion flag last`() {
        val save = source(DIALOG).substringAfter("val saveChoices")
            .substringBefore("val isLast")
        for (write in listOf(
            "setUseDynamicColor(useDynamicColor)",
            "setFontScale(fontScale)",
            "setSearchAnimeEnabled(searchAnime)",
            "setSearchMangaEnabled(searchManga)",
            "setNotificationsTopBar(notificationsTopBar)"
        )) {
            assertTrue("the save path no longer writes $write", save.contains(write))
        }
        val lastWrite = save.lastIndexOf("setCompleted(true)")
        assertTrue("the save path never writes completion", lastWrite >= 0)
        assertTrue(
            "completion must be written after every choice, or a kill mid-save " +
                "closes the walk on a half-applied setup",
            lastWrite > save.indexOf("setNotificationsTopBar(notificationsTopBar)")
        )
    }

    @Test
    fun `a failed save says so and re-enables the button`() {
        val dialog = source(DIALOG)
        assertTrue(
            "save failures must surface where the button is",
            dialog.contains("onboarding_save_error")
        )
        assertTrue(
            "a failed write must clear the finishing guard or the tap looks dead",
            dialog.contains("finishing = false")
        )
    }

    @Test
    fun `system back on the welcome page does not complete the walk`() {
        val dismiss = source(DIALOG).substringAfter("onDismissRequest")
            .substringBefore("properties = DialogProperties")
        assertTrue(
            "back must still step backwards inside the walk",
            dismiss.contains("if (stepIndex > 0) stepIndex -= 1")
        )
        assertFalse(
            "back at step zero used to finish setup having asked nothing",
            dismiss.contains("finishWithoutSaving") || dismiss.contains("setCompleted")
        )
    }

    @Test
    fun `previews render the draft theme instead of a hardcoded one`() {
        val previews = source(PREVIEWS)
        assertFalse(
            "the nested preview theme hardcodes Material You on again",
            previews.contains("dynamicColor = true")
        )
        assertFalse(
            "the preview card hardcodes Material You on again",
            previews.contains("useDynamicColor = true")
        )
        assertTrue(
            "the poster preview must draw the stored card, not the shipped one",
            previews.contains("style = draft.cardStyle") &&
                previews.contains("design = draft.cardDesign")
        )
    }

    @Test
    fun `setup points at real Settings pages and always shows both search halves`() {
        val pages = source(PAGES)
        val dialog = source(DIALOG)
        assertFalse(
            "the poster page moved out of the retired Card design shelf",
            pages.contains("Interface > Card design")
        )
        assertTrue(
            "the backup page must name the Device Manager page it actually lives on",
            dialog.contains("Settings > Device Manager")
        )
        assertFalse(
            "the anime and manga switches must stay visible even when the Search tab is off",
            pages.contains("if (draft.searchShortcut) {")
        )
        assertTrue(pages.contains("onboarding_search_anime") && pages.contains("onboarding_search_manga"))
    }

    @Test
    fun `page transitions are directional and snap under the draft Instant style`() {
        val walk = source(WALK)
        assertTrue(
            "forward and back must not share one transition",
            walk.contains("targetState >= initialState")
        )
        assertTrue(
            "choosing Instant must snap the walk itself, read from the draft",
            walk.contains("MotionStyle.fromStorage(draft.motion) == MotionStyle.INSTANT")
        )
        assertTrue(
            "the progress step must be announced to screen readers",
            walk.contains("progressBarRangeInfo")
        )
    }

    private fun source(path: String): String = File(findProjectRoot(), path).readText()

    private fun findProjectRoot(): File {
        var directory = File("").absoluteFile
        while (!File(directory, "gradle.properties").isFile) {
            directory = directory.parentFile
                ?: error("Could not find the project root from ${File("").absoluteFile}")
        }
        return directory
    }

    private companion object {
        const val DIALOG =
            "app/src/main/java/com/anisequel/ui/screens/login/FirstRunSetupDialog.kt"
        const val PAGES =
            "app/src/main/java/com/anisequel/ui/screens/login/FirstRunSetupPages.kt"
        const val PREVIEWS =
            "app/src/main/java/com/anisequel/ui/screens/login/FirstRunSetupPreviews.kt"
        const val WALK =
            "app/src/main/java/com/anisequel/ui/screens/login/FirstRunSetupWalk.kt"
    }
}
