package com.anisequel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Stable and beta are separate build channels end to end.
 *
 * These are source pins because the failure modes are all invisible in a
 * successful build: a beta id accidentally assigned to the default branch, a
 * beta workflow granted permission to publish a stable release, the stable
 * workflow reading beta secrets, or a workflow that signs with the wrong key and
 * still produces an APK. The release workflow and the beta workflow are checked
 * against each other here so neither can drift into the other's channel.
 */
class BetaSigningAndWorkflowTest {

    private val root: File = findProjectRoot()

    private fun source(path: String): String = File(root, path).readText()

    private val buildScript = source("app/build.gradle.kts")
    private val releaseWorkflow = source(".github/workflows/android-release.yml")
    private val betaWorkflow = source(".github/workflows/android-beta.yml")
    private val readme = source("README.md")
    private val building = source("BUILDING.md")

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }

    private fun shellWithoutComments(script: String): String =
        script.lineSequence()
            .filterNot { it.trimStart().startsWith("#") }
            .joinToString("\n")

    @Test
    fun `signing configs are separate and never read the other channel's credentials`() {
        fun code(text: String): String = text.lineSequence()
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")

        val releaseConfig = code(
            buildScript
                .substringAfter("""create("release") {""")
                .substringBefore("""create("betaRelease") {""")
        )
        val betaConfig = code(
            buildScript
                .substringAfter("""create("betaRelease") {""")
                .substringBefore("""create("debugConfig") {""")
        )

        for (name in listOf("KEYSTORE_PATH", "STORE_PASSWORD", "KEY_PASSWORD", "KEY_ALIAS")) {
            assertTrue(
                "the stable release config must read $name",
                releaseConfig.contains("""System.getenv("$name")""")
            )
        }
        assertFalse(
            "the stable release config must not read any BETA_ credential",
            releaseConfig.contains("BETA_")
        )

        for (name in listOf(
            "BETA_KEYSTORE_PATH",
            "BETA_STORE_PASSWORD",
            "BETA_KEY_PASSWORD",
            "BETA_KEY_ALIAS"
        )) {
            assertTrue(
                "the beta release config must read $name",
                betaConfig.contains("""System.getenv("$name")""")
            )
        }
        for (name in listOf("KEYSTORE_PATH", "STORE_PASSWORD", "KEY_PASSWORD", "KEY_ALIAS")) {
            assertFalse(
                "the beta release config must not read the stable $name variable",
                betaConfig.contains("""System.getenv("$name")""")
            )
        }

        val releaseBlock = buildScript
            .substringAfter("buildTypes {")
            .substringBefore("debug { signingConfig")
        assertTrue(
            "release signing config must be selected from isBeta, not from a branch or default",
            releaseBlock.contains("if (isBeta)") &&
                releaseBlock.contains("""signingConfigs.getByName("betaRelease")""") &&
                releaseBlock.contains("""signingConfigs.getByName("release")""") &&
                releaseBlock.contains("signingConfig = releaseConfig")
        )
        assertFalse(
            "the release build type must never fall back to debugConfig",
            releaseBlock.contains("debugConfig")
        )

        for (message in listOf(
            "Refusing to package an unsigned/debug-signed release",
            "Refusing to sign a release with debug.keystore",
            "Refusing to sign a stable release with the beta keystore",
            "Refusing to package an unsigned/debug-signed beta release",
            "Refusing to sign a beta release with debug.keystore",
            "Refusing to sign a beta release with the stable release keystore"
        )) {
            assertTrue(
                "the signing guard must keep its fail-closed message: $message",
                buildScript.contains(message)
            )
        }
    }

    @Test
    fun `stable workflow explicitly builds stable and cannot publish beta`() {
        val onBlock = releaseWorkflow
            .substringAfter("on:")
            .substringBefore("jobs:")
        val pushBlock = onBlock.substringAfter("push:").substringBefore("pull_request:")
        assertTrue(pushBlock.contains("- main") && pushBlock.contains("- master"))
        assertFalse(
            "the stable workflow push trigger must never include the beta branch",
            pushBlock.contains("- beta")
        )

        assertFalse(
            "the stable workflow must never request beta build mode",
            releaseWorkflow.contains("-PanisequelBeta=true")
        )
        assertTrue(
            "the advisory lint build must explicitly select stable",
            releaseWorkflow.contains("./gradlew lintRelease -PanisequelBeta=false")
        )
        assertTrue(
            "the unit-test build must explicitly select stable",
            releaseWorkflow.contains("args=(test --stacktrace -PanisequelBeta=false)")
        )
        assertTrue(
            "the APK build must explicitly select stable",
            releaseWorkflow.contains("-PanisequelBeta=false \\")
        )

        assertFalse(
            "the stable workflow must not reference beta secrets",
            Regex("""secrets\.BETA_""").containsMatchIn(releaseWorkflow)
        )
        assertFalse(
            "the stable workflow must not use the beta signer variable",
            releaseWorkflow.contains("BETA_SIGNER_SHA256")
        )
        assertFalse(
            "the stable workflow must not produce or upload a beta-named artifact",
            releaseWorkflow.contains("anisequel-beta-universal.apk")
        )

        assertTrue(
            "the stable APK verification must assert the stable application id",
            releaseWorkflow.contains("EXPECTED_PACKAGE=com.aistudio.anisequel.app")
        )
        assertTrue(
            "the stable APK verification must assert the stable label",
            releaseWorkflow.contains("EXPECTED_LABEL=AniSequel")
        )
        assertTrue(
            "the stable APK verification must keep the pinned official signer fingerprint",
            releaseWorkflow.contains(
                "EXPECTED_SIGNER_SHA256: 01924c4a7503820489802deb6993e5e030103a1a1a36482ecb54688fa3311f82"
            )
        )
        assertTrue(
            "the stable workflow must still publish GitHub releases and update.json",
            releaseWorkflow.contains("gh release upload") &&
                releaseWorkflow.contains("softprops/action-gh-release") &&
                releaseWorkflow.contains("update.json")
        )
        assertTrue(
            "publishing stays gated off pull requests",
            releaseWorkflow.contains("if: github.event_name != 'pull_request'")
        )
    }

    @Test
    fun `beta workflow builds beta only and cannot publish stable releases or manifest`() {
        val onBlock = betaWorkflow
            .substringAfter("on:")
            .substringBefore("jobs:")
        val pushBlock = onBlock.substringAfter("push:").substringBefore("workflow_dispatch:")
        assertTrue(
            "the beta workflow must trigger on pushes to the beta branch",
            Regex("""branches:\s*\n\s*-\s*beta""").containsMatchIn(pushBlock)
        )
        assertFalse(
            "the beta workflow push trigger must not include main or master",
            Regex("""(?m)^\s*-\s*(main|master)\s*$""").containsMatchIn(pushBlock)
        )
        assertFalse(
            "the beta workflow must not trigger on tags",
            pushBlock.contains("tags:")
        )
        assertTrue("the beta workflow allows manual dispatch", onBlock.contains("workflow_dispatch:"))
        assertTrue(
            "manual dispatch must only build when the selected ref is the beta branch",
            betaWorkflow.contains("if: github.ref == 'refs/heads/beta'")
        )
        assertFalse(
            "the beta workflow must never run on pull requests",
            onBlock.contains("pull_request")
        )

        for (secret in listOf(
            "BETA_KEYSTORE_BASE64",
            "BETA_STORE_PASSWORD",
            "BETA_KEY_PASSWORD",
            "BETA_KEY_ALIAS"
        )) {
            assertTrue(
                "the beta workflow must read secrets.$secret",
                betaWorkflow.contains("secrets.$secret")
            )
            assertTrue(
                "the beta restore must fail when $secret is empty",
                betaWorkflow.contains("require_secret $secret")
            )
        }
        for (secret in listOf(
            "KEYSTORE_BASE64",
            "STORE_PASSWORD",
            "KEY_PASSWORD",
            "KEY_ALIAS"
        )) {
            assertFalse(
                "the beta workflow must not reference stable secret $secret",
                betaWorkflow.contains("secrets.$secret")
            )
        }
        assertTrue(
            "the beta workflow must read the beta signer variable",
            betaWorkflow.contains("vars.BETA_SIGNER_SHA256")
        )
        assertFalse(
            "the beta restore must not generate a replacement signing key",
            betaWorkflow.contains("keytool -genkeypair")
        )
        assertFalse(
            "the beta workflow must not fall back to debug signing",
            betaWorkflow.contains("debug.keystore")
        )

        assertTrue(
            "beta tests must run with beta enabled",
            Regex("""\./gradlew test[\s\S]{0,160}-PanisequelBeta=true""")
                .containsMatchIn(betaWorkflow)
        )
        assertTrue(
            "the beta APK must be built with beta enabled",
            Regex("""\./gradlew assembleRelease[\s\S]{0,160}-PanisequelBeta=true""")
                .containsMatchIn(betaWorkflow)
        )
        assertFalse(
            "the beta workflow must never force stable mode",
            betaWorkflow.contains("-PanisequelBeta=false")
        )

        assertTrue(
            "the beta workflow must verify the beta package id",
            betaWorkflow.contains("EXPECTED_PACKAGE=com.orintarotsumugi.anisequel.beta")
        )
        assertTrue(
            "the beta workflow must verify the beta app label",
            betaWorkflow.contains("""EXPECTED_LABEL="AniSequel Beta"""")
        )
        assertTrue(
            "the beta workflow must verify the built APK signature with apksigner",
            betaWorkflow.contains("apksigner") &&
                betaWorkflow.contains("verify --verbose --print-certs") &&
                betaWorkflow.contains("ACTUAL") &&
                betaWorkflow.contains("EXPECTED")
        )
        assertTrue(
            "the beta workflow must refuse a beta signer equal to the stable fingerprint",
            betaWorkflow.contains("STABLE_SIGNER_SHA256=01924c4a7503820489802deb6993e5e030103a1a1a36482ecb54688fa3311f82") &&
                betaWorkflow.contains("[ \"\$EXPECTED\" = \"\$STABLE_SIGNER_SHA256\" ]") &&
                betaWorkflow.contains("[ \"\$ACTUAL\" = \"\$STABLE_SIGNER_SHA256\" ]")
        )
        assertTrue(
            "the beta workflow must derive monotonic version codes from the workflow run number",
            betaWorkflow.contains("VERSION_CODE=\"\${GITHUB_RUN_NUMBER}\"") &&
                betaWorkflow.contains("echo \"version_code=\${VERSION_CODE}\"")
        )
        assertTrue(
            "the beta workflow must upload the beta APK under the documented artifact name",
            betaWorkflow.contains("name: anisequel-beta-universal.apk") &&
                betaWorkflow.contains("path: beta-artifacts/anisequel-beta-universal.apk")
        )

        assertTrue(
            "the beta workflow needs only read permission for repository contents",
            BetaWorkflowPermissions(betaWorkflow).isMinimalReadOnly
        )
        val executableBeta = shellWithoutComments(betaWorkflow)
        for (forbidden in listOf(
            "gh release",
            "softprops/action-gh-release",
            "git tag",
            "git push",
            "update.json",
            "contents: write",
            "GITHUB_TOKEN"
        )) {
            assertFalse(
                "the beta workflow must not publish or mutate stable release state: found '$forbidden'",
                executableBeta.contains(forbidden)
            )
        }
    }

    /**
     * Reads the workflow-level and job-level `permissions:` blocks without
     * mistaking a comment for a grant.
     */
    private class BetaWorkflowPermissions(workflow: String) {
        private val code = workflow.lineSequence()
            .filterNot { it.trimStart().startsWith("#") }
            .joinToString("\n")

        val isMinimalReadOnly: Boolean
            get() = Regex("""(?m)^permissions:\s*\n\s+contents:\s*read\s*$""")
                .containsMatchIn(code) &&
                !Regex("""(?m)^\s+\w[\w-]*:\s*write\s*$""").containsMatchIn(code)
    }

    @Test
    fun `documentation covers both identities signing channels and shared auth`() {
        for ((name, text) in listOf("README.md" to readme, "BUILDING.md" to building)) {
            for (required in listOf(
                "com.aistudio.anisequel.app",
                "com.orintarotsumugi.anisequel.beta",
                "AniSequel Beta",
                "BETA_KEYSTORE_BASE64",
                "BETA_STORE_PASSWORD",
                "BETA_KEY_PASSWORD",
                "BETA_KEY_ALIAS",
                "BETA_SIGNER_SHA256",
                "-PanisequelBeta=true",
                "anisequel-beta-universal.apk",
                "GitHub Actions",
                "anisequel://oauth",
                "52542"
            )) {
                assertTrue(
                    "$name must document '$required' for the separate beta channel",
                    text.contains(required)
                )
            }
            assertTrue(
                "$name must explain the shared AniList callback app chooser",
                text.contains("app chooser") || text.contains("chooser")
            )
            assertTrue(
                "$name must explain beta updates are manual through GitHub Actions artifacts",
                text.contains("manual")
            )
            assertTrue(
                "$name must explain beta keystore generation and backup",
                text.contains("keytool -genkeypair") &&
                    (text.contains("password manager") || text.contains("backup"))
            )
            assertTrue(
                "$name must explain why merging beta into main leaves stable unchanged",
                text.contains("merge") && text.contains("main")
            )
        }
    }
}
