package com.anisequel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.anisequel.data.update.BETA_MANUAL_UPDATE_MESSAGE
import com.anisequel.data.update.UPDATE_MANIFEST_URL
import com.anisequel.data.update.UpdateCheckResult
import com.anisequel.data.update.UpdateDownloadResult
import com.anisequel.data.update.UpdateManager
import com.anisequel.data.update.UpdateManifest
import com.anisequel.ui.components.update.UpdateController
import com.anisequel.ui.components.update.UpdateInstallation
import com.anisequel.ui.components.update.UpdateUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Beta has no in-app updater.
 *
 * The stable updater downloads a release from the stable repository and will
 * only install it over an app with the same package id and signing key. A beta
 * build has neither, so the beta channel must not check the stable manifest,
 * download a stable APK or hand one to the installer. This test pins the guards
 * in source (so the stable workflow fails if a guard is removed) and exercises
 * the beta behavior at runtime when the test suite is run with
 * `-PanisequelBeta=true` by the beta workflow.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class BetaUpdaterIsolationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dispatcher = StandardTestDispatcher()

    private val manifest = UpdateManifest(
        version = "9.9.9",
        versionCode = 9_999L,
        downloadUrl = "https://example.invalid/anisequel.apk"
    )

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }

    private fun source(path: String): String =
        File(findProjectRoot(), path).readText()

    @Before
    fun installTestDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun removeTestDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun `beta guards are present in the updater, controller and launch paths`() {
        val manager = source("app/src/main/java/com/anisequel/data/update/UpdateManager.kt")
        val controller = source(
            "app/src/main/java/com/anisequel/ui/components/update/UpdateController.kt"
        )
        val mainActivity = source("app/src/main/java/com/anisequel/MainActivity.kt")
        val card = source(
            "app/src/main/java/com/anisequel/ui/screens/settings/UpdateSectionCard.kt"
        )

        assertTrue(
            "beta checkForUpdate must return the manual-updates result before touching the network",
            Regex(
                """if \(BuildConfig\.IS_BETA\) \{\s*return@withContext UpdateCheckResult\.BetaManualUpdates"""
            ).containsMatchIn(manager)
        )
        assertTrue(
            "beta download must refuse before creating or fetching any file",
            Regex(
                """if \(BuildConfig\.IS_BETA\) \{\s*return@withContext UpdateDownloadResult\.Failed\(BETA_MANUAL_UPDATE_MESSAGE\)"""
            ).containsMatchIn(manager)
        )
        assertTrue(
            "beta signature acceptance must refuse stable-signed APKs",
            manager.contains("if (BuildConfig.IS_BETA) return false")
        )
        assertTrue(
            "beta controller check must short-circuit to BetaManualUpdates",
            Regex(
                """if \(BuildConfig\.IS_BETA\) \{\s*state = UpdateUiState\.BetaManualUpdates\s*return"""
            ).containsMatchIn(controller)
        )
        assertTrue(
            "beta controller download must not enter Downloading",
            controller.contains("fun download()") &&
                controller.substringAfter("fun download()").substringBefore("val available")
                    .contains("if (BuildConfig.IS_BETA)")
        )
        assertTrue(
            "beta controller install must not open the system installer",
            controller.contains("fun install()") &&
                controller.substringAfter("fun install()").substringBefore("val file")
                    .contains("if (BuildConfig.IS_BETA)")
        )
        assertTrue(
            "the launch check must not run in beta at all",
            mainActivity.contains("if (!BuildConfig.IS_BETA) updateController.check()")
        )
        assertTrue(
            "the settings card must show the manual artifact message for beta",
            card.contains("BETA_MANUAL_UPDATE_MESSAGE") &&
                card.contains("UpdateStatusHeader(state = UpdateUiState.BetaManualUpdates)")
        )
        assertTrue(
            "the manual update message must tell the reader beta updates come from GitHub Actions artifacts",
            BETA_MANUAL_UPDATE_MESSAGE.contains("GitHub Actions artifacts") &&
                BETA_MANUAL_UPDATE_MESSAGE.contains("manually")
        )
    }

    @Test
    fun `stable updater URL and official signer pin remain unchanged`() {
        assertEquals(
            "https://github.com/orintarotsumugi/AniSequel/releases/latest/download/update.json",
            UPDATE_MANIFEST_URL
        )
        val manager = source("app/src/main/java/com/anisequel/data/update/UpdateManager.kt")
        assertTrue(
            "the stable release signer pin must remain the official certificate",
            manager.contains(
                """const val OFFICIAL_SIGNER_SHA256 = "01924c4a7503820489802deb6993e5e030103a1a1a36482ecb54688fa3311f82""""
            )
        )
    }

    @Test
    fun `beta manager refuses update checks and downloads at runtime`() = runTest {
        assumeTrue("beta channel only", BuildConfig.IS_BETA)

        val manager = UpdateManager(context)
        assertEquals(UpdateCheckResult.BetaManualUpdates, manager.checkForUpdate())

        val result = manager.download(manifest)
        assertTrue(
            "beta download must fail closed with the manual update message, was $result",
            result is UpdateDownloadResult.Failed
        )
        val reason = (result as UpdateDownloadResult.Failed).reason
        assertEquals(BETA_MANUAL_UPDATE_MESSAGE, reason)
        assertFalse(
            "beta must not create a downloaded update directory or APK",
            File(context.filesDir, "updates").listFiles().orEmpty()
                .any { it.name.endsWith(".apk") }
        )
    }

    @Test
    fun `beta controller never reaches a download or install state`() = runTest(dispatcher) {
        assumeTrue("beta channel only", BuildConfig.IS_BETA)

        val controller = UpdateController(UpdateManager(context), UpdateInstallation(context))

        controller.check()
        advanceUntilIdle()
        assertEquals(UpdateUiState.BetaManualUpdates, controller.state)

        controller.download()
        assertEquals(UpdateUiState.BetaManualUpdates, controller.state)

        controller.install()
        assertEquals(UpdateUiState.BetaManualUpdates, controller.state)
    }
}
