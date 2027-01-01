package com.anisequel.data.update

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * The published build's update manifest, as written by the release workflow.
 *
 * This is the `update.json` the CI commits to `main` after every release. It is
 * deliberately the *only* thing the app has to understand about a release: it
 * already carries the version, the real version code, the release page and a
 * direct link to the APK, so there is no second format to keep in step.
 *
 * Every field is nullable. A manifest is a file on a public URL that anyone can
 * edit and that this app reads over a network that can be intercepted, so a
 * missing or mistyped field has to be a value the app can decline rather than an
 * exception that takes the settings screen down with it. `version` and
 * `versionCode` are the only two a download cannot proceed without, and
 * [isUsable] is what decides that.
 */
@JsonClass(generateAdapter = true)
data class UpdateManifest(
    @Json(name = "version") val version: String? = null,
    @Json(name = "version_code") val versionCode: Long? = null,
    @Json(name = "release_url") val releaseUrl: String? = null,
    @Json(name = "download_url") val downloadUrl: String? = null,
    @Json(name = "size_bytes") val sizeBytes: Long? = null,
    @Json(name = "published_at") val publishedAt: String? = null,
    @Json(name = "notes") val notes: String? = null,
    /**
     * The oldest build still allowed to keep running, as a version code.
     *
     * This is the maintainer's "this release is important" knob, and it
     * lives in the manifest rather than the app because only the
     * publisher knows which release matters. The release workflow writes
     * it - equal to that release's own `version_code` - only when the
     * pull request being merged carries the `important` GitHub label; every
     * other release omits the field entirely, so marking one release
     * important cannot leak forward into the next one.
     *
     * A version code rather than a boolean, deliberately. `true` on a
     * release would have to mean "force everyone to at least this",
     * and the moment a newer release published, the boolean would
     * either vanish (ending the force while stragglers are still below
     * it) or be copied forward by habit (forcing updates nobody asked
     * for). The floor needs no such decision: anyone below it is
     * forced straight to whatever is latest, and anyone who has taken
     * this update - or anything past it - is at or above the floor and
     * is never troubled by it again, whether or not the field is ever
     * written again.
     */
    @Json(name = "min_version_code") val minVersionCode: Long? = null
) {
    /**
     * Whether this manifest is complete enough to act on.
     *
     * Requires a download URL and a version code. The release URL is optional
     * because it is only used to open the page in a browser, and a missing
     * notes string is not worth refusing an update over - a UI that renders
     * null as "no notes" degrades; a UI that throws on a malformed manifest
     * does not.
     */
    val isUsable: Boolean
        get() = !downloadUrl.isNullOrBlank() && versionCode != null

    /**
     * Whether this release is newer than what is installed.
     *
     * Compared on `version_code`, never on `version`. The version *name* is a
     * human label that the workflow derives by string munging, and string
     * comparison gets the ordering wrong exactly where it matters: "1.0.9"
     * sorts above "1.0.10". The version code is the GitHub run number, so it is
     * monotonic by construction.
     */
    fun isNewerThan(installedVersionCode: Long): Boolean {
        val remote = versionCode ?: return false
        return remote > installedVersionCode
    }

    /**
     * Whether taking this update is compulsory for the installed build.
     *
     * True only when a floor is published, the installed build is below
     * it, and this manifest actually offers something newer to move to.
     * The last clause matters: a junk floor above the release's own
     * version code must not trap a user on a build that can never
     * satisfy it, staring at an update that does not exist.
     */
    fun isRequiredUpdateFor(installedVersionCode: Long): Boolean {
        val floor = minVersionCode ?: return false
        if (installedVersionCode >= floor) return false
        return isNewerThan(installedVersionCode)
    }
}

/**
 * The one message a beta build shows instead of the stable updater.
 *
 * Beta builds are distributed as GitHub Actions artifacts rather than stable
 * releases, and there is deliberately no second updater: checking the stable
 * manifest from a beta package would offer an APK with a different package id
 * and signing key, which Android cannot install over it.
 */
const val BETA_MANUAL_UPDATE_MESSAGE: String =
    "AniSequel Beta updates are installed manually through GitHub Actions artifacts. " +
        "The in-app updater is disabled in beta builds."

/** The outcome of asking GitHub whether there is anything newer. */
sealed interface UpdateCheckResult {
    /** The published build is the one running, or the manifest is unusable. */
    data class UpToDate(val installedVersion: String) : UpdateCheckResult

    /** A newer build exists and can be downloaded. */
    data class Available(val manifest: UpdateManifest) : UpdateCheckResult

    /** The check itself failed - no network, DNS, 404, malformed JSON. */
    data class Failed(val reason: String) : UpdateCheckResult

    /** Beta builds never use the stable updater; see [BETA_MANUAL_UPDATE_MESSAGE]. */
    data object BetaManualUpdates : UpdateCheckResult
}

/** What the download step produced. */
sealed interface UpdateDownloadResult {
    data class Success(val file: java.io.File, val manifest: UpdateManifest) : UpdateDownloadResult
    data class Failed(val reason: String) : UpdateDownloadResult
}

/**
 * The update manifest's URL.
 *
 * ## Why this is the release asset and not `main`
 *
 * It used to be `raw.githubusercontent.com/.../main/update.json`, written by a
 * commit the release workflow pushed back to `main`. That could not work, and the
 * failure was invisible:
 *
 *  - `main` is a protected branch requiring two status checks. GitHub does not
 *    run workflows for pushes made with `GITHUB_TOKEN`, so those checks can
 *    never report on such a commit and the hook declines every push with
 *    "2 of 2 required status checks are expected".
 *  - The push step ended in `|| echo "Nothing to push."`, which turned that
 *    rejection into a *successful* step. Every run was green.
 *
 * The result was four consecutive releases (v1.0.15 through v1.0.18) published
 * while the manifest on `main` still advertised v1.0.14. Because `version_code`
 * is compared rather than the version name, an app already on 35 correctly
 * decided "not newer" - and no user was ever offered the releases that
 * contained the fixes. The updater was not broken so much as deaf, and the only
 * visible symptom was that bugs were never handed to anyone.
 *
 * A release asset has none of those problems: it is written by the same
 * authenticated job that publishes the APK, it needs no branch write, and
 * `releases/latest` tracks the newest non-draft release, so the URL below is
 * stable while its contents move forward with every release.
 */
const val UPDATE_MANIFEST_URL: String =
    "https://github.com/orintarotsumugi/AniSequel/releases/latest/download/update.json"

// `formatBytes` and `formatRate` used to live here. They are display helpers for
// the settings and update dialogs, not part of the wire model, and keeping them
// next to the DTO meant a UI test had to import the manifest to check a unit
// conversion. Both are in UpdateFormatting.kt now, same package, so no call site
// changed.