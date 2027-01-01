package com.anisequel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.anisequel.data.update.UpdateCheckResult
import com.anisequel.data.update.UpdateDownloadResult
import com.anisequel.data.update.UpdateManager
import com.anisequel.data.update.UpdateManifest
import com.anisequel.ui.components.update.UpdateController
import com.anisequel.ui.components.update.UpdateInstallation
import com.anisequel.ui.components.update.UpdateUiState
import com.anisequel.ui.components.update.InstallerLaunch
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
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * The updater's state across a relaunch.
 *
 * ## Why this exists
 *
 * The updater kept its state in a process-wide object, so it survived navigating
 * away from Settings but not the process being killed. On the next launch every
 * state was rebuilt from nothing, and - this is the bug - the app never asked
 * whether the APK it had already downloaded was still on disk. So a user who
 * downloaded a release, then force-stopped the app or had it killed, came back
 * to a button reading "Download & install". Pressing it transferred nothing and
 * quietly jumped to the installer. From the outside that is indistinguishable
 * from the app having downloaded the whole file again.
 *
 * [UpdateController.check] now rehydrates from [UpdateManager.downloadedApkFor]
 * before offering a download. These tests pin that, because the failure mode it
 * prevents is invisible: nothing errors, nothing is logged, the file is simply
 * fetched twice for no reason.
 *
 * @see UpdateManager.downloadDirectory for why the file has to be somewhere the
 *   system will not empty out from under it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
// `Dispatchers.setMain` / `resetMain` and `advanceUntilIdle` are still annotated
// experimental in kotlinx-coroutines, and every use of them was a warning on
// every build. A class-level opt-in is how the library documents accepting them:
// it states the dependency once for the file that has it, instead of nine times
// at the call sites - and it keeps the "no warnings" state of the build honest
// rather than carrying nine exceptions to it.
@OptIn(ExperimentalCoroutinesApi::class)
class UpdateDownloadStateTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dispatcher = StandardTestDispatcher()

    private val manifest = UpdateManifest(
        version = "9.9.9",
        versionCode = 9999L,
        downloadUrl = "https://example.invalid/anisequel.apk",
        sizeBytes = 2_600_000L
    )

    @Before
    fun installTestDispatcher() {
        // These tests exercise the stable updater state machine. Beta builds
        // deliberately have no updater, and BetaUpdaterIsolationTest covers
        // the beta refusals instead.
        assumeFalse("stable updater state machine only", BuildConfig.IS_BETA)
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun removeTestDispatcher() {
        Dispatchers.resetMain()
    }

    /** Answers a check with [manifest] and reports [onDisk] as already downloaded. */
    private fun managerReporting(onDisk: File?): UpdateManager =
        object : UpdateManager(context) {
            override suspend fun checkForUpdate(): UpdateCheckResult =
                UpdateCheckResult.Available(manifest)

            override fun downloadedApkFor(manifest: UpdateManifest): File? = onDisk
        }

    /** Grants the install permission, so the flow reaches a terminal state. */
    private fun grantingInstallation(): UpdateInstallation =
        object : UpdateInstallation(context) {
            override fun canInstallPackages(): Boolean = true
            override fun openInstaller(apk: File): InstallerLaunch = InstallerLaunch.Opened
            override fun openInstallPermissionSettings(): Boolean = true
            override fun openReleasePage(url: String?): Boolean = true
        }

    private fun controller(manager: UpdateManager): UpdateController =
        UpdateController(manager, grantingInstallation())

    @Test
    fun `a relaunch with the apk already downloaded offers the installer, not another download`() {
        // This is the regression. Before the fix this was `Available`, and the
        // button said "Download & install".
        val alreadyThere = File("anisequel-9999.apk")

        runTest(dispatcher) {
            val controller = controller(managerReporting(alreadyThere))

            controller.check()
            advanceUntilIdle()

            val state = controller.state
            assertTrue(
                "expected to rehydrate to ReadyToInstall but was $state",
                state is UpdateUiState.ReadyToInstall
            )
            assertEquals(alreadyThere, (state as UpdateUiState.ReadyToInstall).file)
        }
    }

    @Test
    fun `a relaunch with nothing downloaded still offers the download`() {
        // The other half: rehydrating must not manufacture a state. With no file
        // on disk there is genuinely nothing to install.
        runTest(dispatcher) {
            val controller = controller(managerReporting(onDisk = null))

            controller.check()
            advanceUntilIdle()

            assertTrue(
                "expected Available but was ${controller.state}",
                controller.state is UpdateUiState.Available
            )
        }
    }

    /**
     * A Settings app that will not open costs the user a sentence, not the download.
     *
     * This used to become `Failed`, which took the file out of the state: the dialog
     * vanished, the Settings row showed an error as though nothing had been
     * downloaded, and the only way back was a re-check that happened to rehydrate the
     * APK. It also blamed the device - "This device has no Settings app" - for what
     * was, in every reported case, this app's own broken intent. The state now keeps
     * the file and carries the one instruction that works without us reaching into
     * anyone's Settings: search for the switch.
     */
    @Test
    fun `a refused settings hand-off keeps the downloaded file and says what to do`() {
        val alreadyThere = File("anisequel-9999.apk")

        runTest(dispatcher) {
            val controller = UpdateController(
                managerReporting(alreadyThere),
                object : UpdateInstallation(context) {
                    override fun canInstallPackages(): Boolean = false
                    override fun openInstallPermissionSettings(): Boolean = false
                }
            )

            controller.check()
            advanceUntilIdle()

            controller.requestInstallPermission()

            val state = controller.state
            assertTrue(
                "expected NeedsInstallPermission but was $state",
                state is UpdateUiState.NeedsInstallPermission
            )
            val pending = state as UpdateUiState.NeedsInstallPermission
            assertEquals("the APK is still the thing to install", alreadyThere, pending.file)
            assertTrue(
                "the row stops offering a first visit it could not complete",
                pending.sentToSettings
            )
            val notice = pending.notice
            assertTrue("a reason is owed: $notice", notice?.contains("install unknown apps") == true)
            assertTrue(
                "the file is not lost, so the message must not send them to re-download",
                notice?.contains("already downloaded") == true
            )
        }
    }

    @Test
    fun `rehydration respects a missing install permission`() {
        // Downloading something and then being unable to install it is still the
        // state it always was. The file is kept either way; only the copy and the
        // button change, which is the whole point of the round trip.
        val alreadyThere = File("anisequel-9999.apk")

        runTest(dispatcher) {
            val controller = UpdateController(
                managerReporting(alreadyThere),
                object : UpdateInstallation(context) {
                    override fun canInstallPackages(): Boolean = false
                    override fun openInstaller(apk: File): InstallerLaunch = InstallerLaunch.Opened
                    override fun openInstallPermissionSettings(): Boolean = true
                    override fun openReleasePage(url: String?): Boolean = true
                }
            )

            controller.check()
            advanceUntilIdle()

            val state = controller.state
            assertTrue(
                "expected NeedsInstallPermission but was $state",
                state is UpdateUiState.NeedsInstallPermission
            )
            assertEquals(
                alreadyThere,
                (state as UpdateUiState.NeedsInstallPermission).file
            )
        }
    }

    @Test
    fun `a finished download opens the installer without an extra tap`() {
        val downloaded = File("anisequel-9999.apk")
        var opens = 0
        val installation = object : UpdateInstallation(context) {
            override fun canInstallPackages(): Boolean = true
            override fun openInstaller(apk: File): InstallerLaunch {
                opens += 1
                return InstallerLaunch.Opened
            }
        }
        val manager = object : UpdateManager(context) {
            override suspend fun checkForUpdate(): UpdateCheckResult =
                UpdateCheckResult.Available(manifest)

            override fun downloadedApkFor(manifest: UpdateManifest): File? = null

            override suspend fun download(
                manifest: UpdateManifest,
                onProgress: (Long, Long) -> Unit
            ): UpdateDownloadResult = UpdateDownloadResult.Success(downloaded, manifest)

            override fun clearDownloadedApk(keep: File?) = Unit
        }

        runTest(dispatcher) {
            val controller = UpdateController(manager, installation)

            controller.check()
            advanceUntilIdle()
            controller.download()
            advanceUntilIdle()

            val ready = controller.state as? UpdateUiState.ReadyToInstall
            assertTrue("expected ReadyToInstall but was ${controller.state}", ready != null)
            assertEquals(downloaded, ready?.file)
            assertEquals(
                "a completed download must open the installer once, not wait for Install",
                1,
                opens
            )
        }
    }

    @Test
    fun `a download without install permission waits for the grant and then opens once`() {
        val downloaded = File("anisequel-9999.apk")
        var granted = false
        var opens = 0
        val installation = object : UpdateInstallation(context) {
            override fun canInstallPackages(): Boolean = granted
            override fun openInstaller(apk: File): InstallerLaunch {
                opens += 1
                return InstallerLaunch.Opened
            }
            override fun openInstallPermissionSettings(): Boolean = true
        }
        val manager = object : UpdateManager(context) {
            override suspend fun checkForUpdate(): UpdateCheckResult =
                UpdateCheckResult.Available(manifest)

            override fun downloadedApkFor(manifest: UpdateManifest): File? = null

            override suspend fun download(
                manifest: UpdateManifest,
                onProgress: (Long, Long) -> Unit
            ): UpdateDownloadResult = UpdateDownloadResult.Success(downloaded, manifest)

            override fun clearDownloadedApk(keep: File?) = Unit
        }

        runTest(dispatcher) {
            val controller = UpdateController(manager, installation)

            controller.check()
            advanceUntilIdle()
            controller.download()
            advanceUntilIdle()

            assertTrue(
                "expected NeedsInstallPermission but was ${controller.state}",
                controller.state is UpdateUiState.NeedsInstallPermission
            )
            assertEquals("nothing can be opened before the permission is granted", 0, opens)

            granted = true
            controller.onAppResumed()

            assertEquals(
                "granting the permission and coming back opens the installer once",
                1,
                opens
            )
            assertTrue(
                "expected ReadyToInstall after the grant, was ${controller.state}",
                controller.state is UpdateUiState.ReadyToInstall
            )

            controller.onAppResumed()
            assertEquals("resuming again must not launch the installer twice", 1, opens)
        }
    }

    @Test
    fun `an automatic launch that fails keeps the apk and records the notice`() {
        val downloaded = File("anisequel-9999.apk")
        var opens = 0
        val installation = object : UpdateInstallation(context) {
            override fun canInstallPackages(): Boolean = true
            override fun openInstaller(apk: File): InstallerLaunch {
                opens += 1
                return InstallerLaunch.CouldNotOpen
            }
        }
        val manager = object : UpdateManager(context) {
            override suspend fun checkForUpdate(): UpdateCheckResult =
                UpdateCheckResult.Available(manifest)

            override fun downloadedApkFor(manifest: UpdateManifest): File? = null

            override suspend fun download(
                manifest: UpdateManifest,
                onProgress: (Long, Long) -> Unit
            ): UpdateDownloadResult = UpdateDownloadResult.Success(downloaded, manifest)

            override fun clearDownloadedApk(keep: File?) = Unit
        }

        runTest(dispatcher) {
            val controller = UpdateController(manager, installation)

            controller.check()
            advanceUntilIdle()
            controller.download()
            advanceUntilIdle()

            val ready = controller.state as? UpdateUiState.ReadyToInstall
            assertTrue("expected ReadyToInstall but was ${controller.state}", ready != null)
            assertEquals(1, opens)
            assertEquals("the apk must stay in the state", downloaded, ready?.file)
            assertTrue(
                "the failed automatic launch must say so: ${ready?.notice}",
                ready?.notice?.contains("installer") == true
            )
        }
    }

    @Test
    fun `a required download failure keeps the real reason`() {
        val reason = "That APK is not signed with AniSequel's key, so it was not installed."
        val requiredManifest = manifest.copy(
            versionCode = com.anisequel.BuildConfig.VERSION_CODE.toLong() + 1,
            minVersionCode = com.anisequel.BuildConfig.VERSION_CODE.toLong() + 1
        )
        val manager = object : UpdateManager(context) {
            override suspend fun checkForUpdate(): UpdateCheckResult =
                UpdateCheckResult.Available(requiredManifest)

            override fun downloadedApkFor(manifest: UpdateManifest): File? = null

            override suspend fun download(
                manifest: UpdateManifest,
                onProgress: (Long, Long) -> Unit
            ): UpdateDownloadResult = UpdateDownloadResult.Failed(reason)
        }

        runTest(dispatcher) {
            val controller = UpdateController(manager, grantingInstallation())

            controller.check()
            advanceUntilIdle()
            controller.download()
            advanceUntilIdle()

            val available = controller.state as? UpdateUiState.Available
            assertTrue("expected Available but was ${controller.state}", available != null)
            assertTrue("the required prompt must stay", available?.required == true)
            val notice = available?.notice.orEmpty()
            assertTrue(
                "a verification failure must not be reported as a connection error: $notice",
                notice.contains(reason)
            )
            assertTrue(
                "the notice still says the update is required: $notice",
                notice.contains("required")
            )
            assertFalse(
                "the old generic connection message would hide a bad signature",
                notice.contains("The download did not finish. Check your connection")
            )
        }
    }

    @Test
    fun `a failed download leaves the previous apk on disk`() {
        // The cleanup used to run *before* the download started, so a retry that
        // failed left the user with nothing: the previous release's APK had
        // already been deleted, and the new one never arrived.
        var kept: File? = null
        var cleared = false

        val manager = object : UpdateManager(context) {
            override suspend fun checkForUpdate(): UpdateCheckResult =
                UpdateCheckResult.Available(manifest)

            override fun downloadedApkFor(manifest: UpdateManifest): File? = null

            override suspend fun download(
                manifest: UpdateManifest,
                onProgress: (Long, Long) -> Unit
            ): UpdateDownloadResult = UpdateDownloadResult.Failed("no network")

            override fun clearDownloadedApk(keep: File?) {
                cleared = true
                kept = keep
            }
        }

        runTest(dispatcher) {
            val controller = UpdateController(manager, grantingInstallation())

            controller.check()
            advanceUntilIdle()
            controller.download()
            advanceUntilIdle()

            assertTrue("expected the download to fail", controller.state is UpdateUiState.Failed)
            assertFalse(
                "nothing new arrived, so nothing may be deleted",
                cleared
            )
            assertEquals(null, kept)
        }
    }

    /**
     * An installer that will not open, and how the updater reports it.
     *
     * This is the flow behind the message every user of #61 saw - "This device
     * has no app installer" - on phones that install apps perfectly well. Two
     * things were wrong with it, and both are pinned here:
     *
     *  - the message blamed the device for a failure inside this app, and
     *  - reporting it *replaced* the state, so the downloaded APK was dropped out
     *    of the UI entirely and the only way back to it was a re-check.
     */
    @Test
    fun `a failed launch keeps the downloaded apk and says what failed`() {
        val alreadyThere = File("anisequel-9999.apk")

        val refusing = object : UpdateInstallation(context) {
            override fun canInstallPackages(): Boolean = true
            override fun openInstaller(apk: File): InstallerLaunch = InstallerLaunch.CouldNotOpen
            override fun openInstallPermissionSettings(): Boolean = true
            override fun openReleasePage(url: String?): Boolean = true
        }

        runTest(dispatcher) {
            val controller = UpdateController(managerReporting(alreadyThere), refusing)

            controller.check()
            advanceUntilIdle()
            controller.install()

            val state = controller.state
            val ready = state as? UpdateUiState.ReadyToInstall

            assertTrue(
                "the apk is downloaded and still on disk, so the state must stay " +
                    "ReadyToInstall rather than becoming Failed. Was $state",
                ready != null
            )
            assertEquals(
                "the file must still be in the state, or the UI has nothing to " +
                    "retry with",
                alreadyThere,
                ready?.file
            )
            assertTrue(
                "a launch that did not open has to say so. Expected a notice, " +
                    "got ${ready?.notice}",
                ready?.notice != null
            )
        }
    }

    @Test
    fun `a successful launch reports no problem`() {
        val alreadyThere = File("anisequel-9999.apk")

        runTest(dispatcher) {
            val controller = UpdateController(
                managerReporting(alreadyThere),
                grantingInstallation()
            )

            controller.check()
            advanceUntilIdle()
            controller.install()

            val ready = controller.state as? UpdateUiState.ReadyToInstall

            assertTrue(
                "expected ReadyToInstall but was ${controller.state}",
                ready != null
            )
            assertEquals(
                "a launcher that opened has nothing to apologise for",
                null,
                ready?.notice
            )
        }
    }
}