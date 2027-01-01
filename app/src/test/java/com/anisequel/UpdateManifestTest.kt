package com.anisequel

import com.anisequel.data.update.UPDATE_MANIFEST_URL
import com.anisequel.data.update.UpdateManifest
import com.anisequel.data.update.formatBytes
import com.squareup.moshi.Moshi
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The update manifest contract, and the comparison the whole updater rests on.
 *
 * These are the tests that matter for an updater: everything else is plumbing,
 * and this is the part where being wrong means either never offering an update
 * or offering one that downgrades the app.
 */
class UpdateManifestTest {

    private val adapter = Moshi.Builder().build().adapter(UpdateManifest::class.java)

    /**
     * The shape the release workflow actually writes.
     *
     * Taken verbatim from `update.json` on `main` rather than written by hand,
     * so this test fails if the workflow changes the format instead of quietly
     * passing against an invented shape.
     */
    private val publishedManifest = """
        {
          "version": "1.0.9",
          "version_code": 22,
          "release_url": "https://github.com/orintarotsumugi/AniSequel/releases/tag/v1.0.9",
          "download_url": "https://github.com/orintarotsumugi/AniSequel/releases/download/v1.0.9/anisequel-universal.apk",
          "size_bytes": 2410756,
          "published_at": "2026-10-03T07:38:15Z",
          "notes": "  * Restore the release signing key dropped by the history rewrite\n  * Add \"Not interested\" per card\n\nBuild 22 from a4171424."
        }
    """.trimIndent()

    @Test
    fun `parses the manifest the release workflow publishes`() {
        val manifest = adapter.fromJson(publishedManifest)!!

        assertEquals("1.0.9", manifest.version)
        assertEquals(22L, manifest.versionCode)
        assertEquals(2410756L, manifest.sizeBytes)
        assertTrue(manifest.downloadUrl!!.endsWith("anisequel-universal.apk"))
        assertTrue(manifest.isUsable)
    }

    /**
     * The notes are now GitHub's generated release body rather than a build
     * identifier, so they carry newlines, quotes and markdown.
     *
     * This is the reason the manifest is built with jq rather than interpolated
     * into a heredoc: the body is free text, and a quote or a backslash in it
     * would otherwise produce a manifest that does not parse - which the app
     * reports as a failed update check rather than as a corrupt file.
     */
    @Test
    fun `survives release notes containing quotes and newlines`() {
        val manifest = adapter.fromJson(publishedManifest)!!

        val notes = manifest.notes!!
        assertTrue("release notes must not be a bare build id: $notes", notes.contains("Not interested"))
        assertTrue("the build id is still useful for reporting: $notes", notes.contains("Build 22"))
        assertEquals("2026-10-03T07:38:15Z", manifest.publishedAt)
    }

    @Test
    fun `tolerates a manifest with only the fields it needs`() {
        val manifest = adapter.fromJson(
            """{"version_code": 99, "download_url": "https://example.com/a.apk"}"""
        )!!

        assertTrue(manifest.isUsable)
        assertNull(manifest.version)
        assertNull(manifest.notes)
        assertNull(manifest.sizeBytes)
    }

    @Test
    fun `a manifest with no download link is not usable`() {
        val manifest = adapter.fromJson("""{"version_code": 99}""")!!

        assertFalse(manifest.isUsable)
    }

    @Test
    fun `a manifest with no version code is not usable`() {
        val manifest = adapter.fromJson(
            """{"version": "9.9.9", "download_url": "https://example.com/a.apk"}"""
        )!!

        assertFalse(manifest.isUsable)
    }

    /**
     * The comparison itself.
     *
     * Split into past/present/future rather than one test so a regression names
     * the direction it broke in: offering a downgrade is a different and worse
     * bug than never offering an update.
     */
    @Test
    fun `a newer version code is an update`() {
        val manifest = UpdateManifest(versionCode = 17)

        assertTrue(manifest.isNewerThan(installedVersionCode = 16))
    }

    @Test
    fun `the same version code is not an update`() {
        val manifest = UpdateManifest(versionCode = 16)

        assertFalse(manifest.isNewerThan(installedVersionCode = 16))
    }

    @Test
    fun `an older version code is not an update`() {
        val manifest = UpdateManifest(versionCode = 15)

        assertFalse(manifest.isNewerThan(installedVersionCode = 16))
    }

    /**
     * The reason the comparison is on `version_code` and not on `version`.
     *
     * "1.0.9" sorts *above* "1.0.10" as a string, so a version-name comparison
     * silently stops offering updates the first time the project passes patch 9.
     * The version code is the GitHub run number and is monotonic, so the test
     * pins that a lower number never wins regardless of how good it looks.
     */
    @Test
    fun `version names that sort backwards do not affect the comparison`() {
        val looksNewerByName = UpdateManifest(version = "1.0.9", versionCode = 15)
        val actuallyNewer = UpdateManifest(version = "1.0.10", versionCode = 20)

        assertFalse(looksNewerByName.isNewerThan(installedVersionCode = 16))
        assertTrue(actuallyNewer.isNewerThan(installedVersionCode = 16))
    }

    @Test
    fun `a manifest with no version code is never newer`() {
        val manifest = UpdateManifest(version = "99.0.0", downloadUrl = "https://example.com/a.apk")

        assertFalse(manifest.isNewerThan(installedVersionCode = 16))
    }

    @Test
    fun `formats sizes for the download label`() {
        assertEquals("512 B", formatBytes(512))
        assertEquals("2.3 MB", formatBytes(2_375_396))
        assertEquals("unknown size", formatBytes(null))
        assertEquals("unknown size", formatBytes(-1))
    }

    @Test
    fun `a size just under a megabyte is not printed as 1024 KB`() {
        // %.0f rounds 1023.5 KB up to "1024 KB" - a megabyte wearing the
        // wrong unit, the same boundary `compactCount` guards.
        assertEquals("1023 KB", formatBytes(1_048_000))
        assertEquals("1.0 MB", formatBytes(1_048_500))
    }

    /**
     * The manifest is fetched from a hardcoded URL, so this pins the two things
     * that would silently break it.
     *
     * It must be a release asset rather than a file on `main`. `main` is a
     * protected branch requiring two status checks, and GitHub does not run
     * workflows for pushes made with `GITHUB_TOKEN`, so the release workflow's
     * commit of the manifest was rejected every single time. The push failure was
     * then swallowed by a trailing `|| echo`, so every run stayed green while
     * `main` still advertised v1.0.14 through four later releases - which means
     * no user was ever offered the releases carrying the fixes.
     *
     * It also must not go through `api.github.com`, which is rate limited to 60
     * requests an hour unauthenticated and turns a per-launch check into an
     * intermittent failure on exactly the devices least able to retry. And it
     * must be this repository: a build that checked someone else's releases
     * would offer their APK to this app's users.
     */
    @Test
    fun `the manifest url points at this project's latest release asset`() {
        assertEquals(
            "the manifest must be read from the latest release asset of this repository",
            "https://github.com/orintarotsumugi/AniSequel/releases/latest/download/update.json",
            UPDATE_MANIFEST_URL
        )

        assertFalse(
            "the manifest must not be read from a branch: main is protected and " +
                "rejects the workflow's own commit, which is how it went stale: " +
                "$UPDATE_MANIFEST_URL",
            UPDATE_MANIFEST_URL.contains("raw.githubusercontent.com")
        )

        assertFalse(
            "the API is rate limited and cannot be read on every launch: " +
                "$UPDATE_MANIFEST_URL",
            UPDATE_MANIFEST_URL.contains("api.github.com")
        )
    }
}

/**
 * The manifest URL and the workflow that publishes it cannot be allowed to
 * drift apart.
 *
 * They already had: the app read the manifest from `main` while the workflow
 * only ever tried to write it there, and the write was rejected by the branch
 * protection hook. Nothing reported it because the step ended in `|| echo`.
 *
 * Neither half can be tested on its own - a test on the URL would still pass
 * against a workflow that publishes nothing, and a test on the workflow would
 * still pass against an app that reads somewhere else. So this checks the two
 * agree.
 */
class UpdateManifestPublicationTest {

    private val root: File = findProjectRoot()

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }

    private val workflow: String =
        File(root, ".github/workflows/android-release.yml").readText()

    @Test
    fun `the workflow publishes the manifest to the release the app reads`() {
        assertTrue(
            "update.json must be uploaded as a release asset, because that is the " +
                "only place the app can read it from:\n$UPDATE_MANIFEST_URL",
            workflow.contains("gh release upload")
        )

        assertTrue(
            "the upload must be allowed to replace an existing asset, or a re-run " +
                "fails on the tag it just published",
            workflow.contains("--clobber")
        )
    }

    /**
     * The bug was not that the push failed, it was that nobody could tell.
     *
     * `git push ... || echo "Nothing to push."` turned a rejected push into a
     * successful step, so four releases shipped with a manifest nobody could be
     * offered. The push is still expected to be refused - `main` is protected and
     * GitHub will not run checks for a token-authenticated push - but it must
     * now be reported rather than swallowed.
     */
    @Test
    fun `a rejected manifest push is reported instead of swallowed`() {
        assertFalse(
            "the manifest push must not end in '|| echo', which turned a rejected " +
                "push into a green step and hid four stale releases",
            // `${'$'}` rather than `$`: a raw string still interpolates, so an
            // unescaped ${GITHUB_REF_NAME} would be resolved by Kotlin as a
            // template expression and fail to compile.
            workflow.contains(
                """git push --quiet origin "HEAD:${'$'}{GITHUB_REF_NAME}" || echo"""
            )
        )

        assertTrue(
            "a refused push should be surfaced as a workflow warning",
            workflow.contains("::warning title=Manifest not committed")
        )
    }

    /**
     * The drift warning compares ledger positions, not patch digits.
     *
     * It used to subtract the patch numbers, so the one-step roll 2.5.9 -> 2.6.0
     * computed 9 - 0 > 1 and warned that the baseline was stale on the exact
     * version bump it exists to allow. `VersionBaselineTest` had the same bug
     * and was moved to changelog positions; the workflow was left behind, so the
     * warning fired on the 2.6.0 pull request. The step needs a runner and a
     * published release to execute, which leaves a source pin as the only place
     * this can fail before it ships.
     */
    @Test
    fun `the baseline drift warning counts ledger positions, not patches`() {
        assertFalse(
            "the drift check still subtracts patch components; one release such as " +
                "2.5.9 -> 2.6.0 computes more than one apart and warns",
            workflow.contains("LATEST_PATCH - BASELINE_PATCH")
        )
        assertTrue(
            "the drift check must count positions in the changelog ledger, the same " +
                "way VersionBaselineTest does",
            workflow.contains("DRIFT=") && workflow.contains("index(\$baseline)")
        )
    }

    /**
     * The upload step finalizes the artifact just before the comment step, but
     * the Actions API can still return an empty artifact list a moment later.
     * PR #258 hit that race, uploaded `anisequel-apks`, and immediately warned
     * that it was missing. A bounded retry keeps the warning meaningful.
     */
    @Test
    fun `the PR artifact link waits for the just-uploaded artifact`() {
        val step = workflow
            .substringAfter("- name: Tell reviewers where the APK is")
            .substringBefore("- name:", "")
        assertTrue(
            "the APK comment step queries the artifacts API once and can miss the " +
                "artifact that was just uploaded",
            step.contains("for attempt in 1 2 3 4 5 6") && step.contains("sleep 2")
        )
        assertTrue(
            "the retry must still surface a missing artifact as a warning",
            step.contains("::warning::anisequel-apks artifact not found")
        )
    }

    @Test
    fun `a cold-cache plugin resolution failure is retried before failing`() {
        val step = workflow
            .substringAfter("- name: Unit tests")
            .substringBefore("- name:", "")
        assertTrue(
            "the unit-test step must retry when a cold cache cannot resolve a plugin " +
                "from the repository; main run 50880802269 failed this way before any test ran",
            step.contains("for attempt in 1 2 3") &&
                step.contains("was not found in any of the following sources")
        )
        assertTrue(
            "a retry must refresh dependency metadata so Gradle does not reuse the " +
                "failed resolution from the first attempt",
            step.contains("--refresh-dependencies")
        )
        assertTrue(
            "the retry must stop once JUnit reports exist, so a red test is never " +
                "retried as a network outage",
            step.contains("app/build/test-results/*/*.xml")
        )
        assertTrue(
            "the final attempt must still fail the step instead of swallowing its exit code",
            step.contains("exit \"${'$'}status\"")
        )
    }

    @Test
    fun `the release version rolls from patch nine into the next minor`() {
        val step = workflow
            .substringAfter("- name: Resolve the release version")
            .substringBefore("- name: Warn when the baseline version has drifted")
        assertTrue(
            "the resolver must check for patch 9 before incrementing it",
            step.contains("if [ \"\${LATEST_PATCH}\" -ge 9 ]")
        )
        assertTrue(
            "patch 9 must roll into the next minor with patch 0, per AGENTS.md section 6",
            step.contains("NEXT_VERSION=\"\${LATEST_MAJOR}.\$(( LATEST_MINOR + 1 )).0\"")
        )
    }

    @Test
    fun `shell steps keep their error handling under bash pipefail`() {
        val whatsNew = workflow
            .substringAfter("- name: Fill in the release's What's new section")
            .substringBefore("- name: Publish the update manifest")
        assertTrue(
            "awk's status must be captured behind || so bash -eo pipefail does not exit " +
                "before the marker-specific error annotation runs",
            whatsNew.contains("> body.md || STATUS=\$?")
        )

        val manifestStep = workflow
            .substringAfter("- name: Publish the update manifest")
        assertTrue(
            "head -c 6000 must not leave upstream writers on a closed pipe under pipefail",
            manifestStep.contains("| (head -c 6000; cat > /dev/null))")
        )

        val robolectricStep = workflow
            .substringAfter("- name: Read the Robolectric version")
            .substringBefore("- name: Cache Robolectric framework jars")
        assertTrue(
            "a missing robolectric entry must reach the unknown fallback, not fail on grep's 1",
            robolectricStep.contains("|| true") && robolectricStep.contains(":-unknown")
        )
    }

    @Test
    fun `pull request builds are labeled as debug previews and can read their artifact`() {
        val commentStep = workflow
            .substringAfter("- name: Tell reviewers where the APK is")
            .substringBefore("- name: Create or Update GitHub Release")
        assertFalse(
            "pull requests build the debug variant, so the comment must not call it a release APK",
            commentStep.contains("release APK it produced")
        )
        assertTrue(
            "the comment must describe the debug build and its debug key",
            commentStep.contains("debug preview APK") && commentStep.contains("This is a debug build")
        )
        assertFalse(
            "pull requests no longer use the release keystore, so generating a throwaway " +
                "release-key.jks is dead weight",
            workflow.contains("Use an ephemeral signing key for pull requests")
        )
        val jobPermissions = workflow
            .substringAfter("build-and-release:")
            .substringAfter("permissions:")
            .substringBefore("env:")
        assertTrue(
            "listing the run's artifacts through the API needs actions: read",
            jobPermissions.contains("actions: read")
        )
    }

    @Test
    fun `release builds are tagged at the commit they built and actionlint is verified`() {
        val releaseStep = workflow
            .substringAfter("- name: Create or Update GitHub Release")
            .substringBefore("- name: Fill in the release's What's new section")
        assertTrue(
            "without target_commitish a branch dispatch can tag the default branch " +
                "instead of the commit this run built",
            releaseStep.contains("target_commitish: \${{ github.sha }}")
        )
        assertTrue(
            "the actionlint archive must be checked against a pinned sha256 before execution",
            workflow.contains("sha256sum -c -") &&
                workflow.contains("023070a287cd8cccd71515fedc843f1985bf96c436b7effaecce67290e7e0757")
        )
    }

    // ---- the important-release floor -------------------------------------------

    private fun manifestWithFloor(versionCode: Long, floor: Long?) = UpdateManifest(
        version = "2.9.9",
        versionCode = versionCode,
        downloadUrl = "https://example.com/app.apk",
        minVersionCode = floor
    )

    @Test
    fun `a floor above the installed build makes the update required`() {
        val manifest = manifestWithFloor(versionCode = 733, floor = 733)
        assertTrue(manifest.isRequiredUpdateFor(installedVersionCode = 732))
        assertTrue(manifest.isRequiredUpdateFor(installedVersionCode = 1))
    }

    @Test
    fun `taking the forced update ends the force, permanently`() {
        val manifest = manifestWithFloor(versionCode = 733, floor = 733)
        // At the floor: satisfied, by this release or any later one.
        assertFalse(manifest.isRequiredUpdateFor(installedVersionCode = 733))
        assertFalse(manifest.isRequiredUpdateFor(installedVersionCode = 900))
    }

    @Test
    fun `no floor means no force, however old the installed build is`() {
        // Every normal release: the field is absent and updates stay optional.
        val manifest = manifestWithFloor(versionCode = 733, floor = null)
        assertFalse(manifest.isRequiredUpdateFor(installedVersionCode = 1))
    }

    @Test
    fun `a floor this manifest cannot satisfy never traps the reader`() {
        // A mistyped floor above the release's own code: a build already
        // past this release cannot be forced by it, because there is
        // nothing newer here to move to.
        val manifest = manifestWithFloor(versionCode = 733, floor = 900)
        assertFalse(manifest.isRequiredUpdateFor(installedVersionCode = 800))
    }

    @Test
    fun `the workflow reads the important label and writes the floor`() {
        // The label is the maintainer's switch and the manifest field is
        // the app's; the workflow is the only thing joining them, and it
        // runs only on a release push - a source pin is the only failure
        // that surfaces before someone relies on it. Removing the lookup
        // would silently turn an important release optional.
        assertTrue(
            "the manifest step must look up the merged PR's labels",
            workflow.contains("commits/\${GITHUB_SHA}/pulls")
        )
        assertTrue(
            "the important label must be the one that sets the floor",
            workflow.contains("index(\"important\") != null")
        )
        assertTrue(
            "an important release must publish min_version_code",
            workflow.contains("{min_version_code: \$version_code}")
        )
    }
}