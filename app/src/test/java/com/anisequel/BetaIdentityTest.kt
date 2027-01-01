package com.anisequel

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.anisequel.data.network.AniListOAuth
import com.anisequel.data.repository.AuthRepositoryImpl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * The two AniSequel identities as the built app actually reports them.
 *
 * Stable and beta are separate Android apps, not two names for one package:
 * they must have distinct application IDs, labels, signing keys and update
 * paths, while sharing the AniList OAuth client and callback exactly. The
 * checks below run in whichever channel the test task was configured for, so
 * the stable workflow exercises the stable assertions and the beta workflow
 * exercises the beta assertions.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BetaIdentityTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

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

    @Test
    fun `the running build has the identity and label of its channel`() {
        if (BuildConfig.IS_BETA) {
            assertEquals(
                "beta must use its own application id so it installs beside stable",
                "com.orintarotsumugi.anisequel.beta",
                context.packageName
            )
            assertEquals("AniSequel Beta", context.getString(R.string.app_name))
        } else {
            assertEquals(
                "the default build must keep the existing stable application id",
                "com.aistudio.anisequel.app",
                context.packageName
            )
            assertEquals("AniSequel", context.getString(R.string.app_name))
        }
    }

    @Test
    fun `build script keeps stable default and only enables beta for true`() {
        val buildScript = source("app/build.gradle.kts")

        assertTrue(
            "the stable identity must stay the documented production id",
            buildScript.contains("""val STABLE_APPLICATION_ID = "com.aistudio.anisequel.app"""")
        )
        assertTrue(
            "beta must have the dedicated separate id",
            buildScript.contains("""val BETA_APPLICATION_ID = "com.orintarotsumugi.anisequel.beta"""")
        )
        assertTrue(
            "labels must be generated per channel and match the build identity",
            buildScript.contains("""val STABLE_APP_LABEL = "AniSequel"""") &&
                buildScript.contains("""val BETA_APP_LABEL = "AniSequel Beta"""")
        )
        assertTrue(
            "only the exact value true may opt into beta; absent, false or a typo must stay stable",
            buildScript.contains(
                """val isBeta = project.findProperty("anisequelBeta")?.toString() == "true""""
            )
        )
        assertTrue(
            "applicationId must follow isBeta with stable as the else branch",
            buildScript.contains("applicationId = if (isBeta) BETA_APPLICATION_ID else STABLE_APPLICATION_ID")
        )
        assertTrue(
            "app_name must be generated for the selected channel",
            buildScript.contains(
                """resValue("string", "app_name", if (isBeta) BETA_APP_LABEL else STABLE_APP_LABEL)"""
            )
        )
        assertTrue(
            "BuildConfig.IS_BETA must expose the selected channel to the app",
            buildScript.contains("""buildConfigField("boolean", "IS_BETA", isBeta.toString())""")
        )

        val manifest = source("app/src/main/AndroidManifest.xml")
        val strings = source("app/src/main/res/values/strings.xml")
        assertTrue(
            "the manifest label must keep pointing at the generated app_name resource",
            manifest.contains("""android:label="@string/app_name"""")
        )
        assertFalse(
            "strings.xml must not hardcode a single app_name over the generated channel label",
            strings.contains("""<string name="app_name">""")
        )
    }

    @Test
    fun `FileProvider authority is derived from the channel application id`() {
        val manifest = source("app/src/main/AndroidManifest.xml")
        assertTrue(
            "the manifest provider authority must stay interpolated from applicationId",
            manifest.contains("""android:authorities="${'$'}{applicationId}.fileprovider"""")
        )

        val expectedAuthority = "${context.packageName}.fileprovider"
        val provider = context.packageManager.resolveContentProvider(expectedAuthority, 0)
        assertNotNull(
            "the built provider for $expectedAuthority must exist in the merged manifest",
            provider
        )
        assertEquals(expectedAuthority, provider!!.authority)

        val otherAuthority = if (BuildConfig.IS_BETA) {
            "com.aistudio.anisequel.app.fileprovider"
        } else {
            "com.orintarotsumugi.anisequel.beta.fileprovider"
        }
        assertNull(
            "the other channel's provider authority must not leak into this package",
            context.packageManager.resolveContentProvider(otherAuthority, 0)
        )

        val probeDir = File(context.filesDir, "updates").apply { mkdirs() }
        val probe = File(probeDir, "probe.apk").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val uri = FileProvider.getUriForFile(context, expectedAuthority, probe)
        assertEquals(expectedAuthority, uri.authority)
    }

    @Test
    fun `AniList OAuth stays shared and unchanged in both channels`() {
        assertEquals("52542", AuthRepositoryImpl.DEFAULT_CLIENT_ID)
        assertEquals("anisequel://oauth", AniListOAuth.REDIRECT_URI)

        val oauthSource = source("app/src/main/java/com/anisequel/data/network/AniListOAuth.kt")
        val authSource = source(
            "app/src/main/java/com/anisequel/data/repository/AuthRepositoryImpl.kt"
        )
        val manifest = source("app/src/main/AndroidManifest.xml")

        assertFalse(
            "the OAuth redirect must not branch by build channel",
            oauthSource.contains("IS_BETA")
        )
        assertFalse(
            "the shared AniList client id must not branch by build channel",
            authSource.contains("IS_BETA")
        )
        assertTrue(
            "the manifest must keep advertising the shared callback in every channel",
            manifest.contains("""<data android:scheme="anisequel" android:host="oauth" />""")
        )

        val handlers = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_VIEW, Uri.parse(AniListOAuth.REDIRECT_URI)),
            0
        )
        assertEquals(
            "both identities register anisequel://oauth; inside this isolated test only this package answers",
            listOf(context.packageName),
            handlers.map { it.activityInfo.packageName }
        )
    }
}
