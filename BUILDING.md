# Building, testing and shipping AniSequel

Everything a contributor needs to get from a checkout to a signed APK that an
installed copy will accept as its own update. The rules behind the steps are in
[AGENTS.md](AGENTS.md); why the app is shaped the way it is, in
[NOTES.md](NOTES.md) and [ARCHITECTURE.md](ARCHITECTURE.md).

- [Prerequisites](#prerequisites)
- [Commands](#commands)
- [Dependency versions that are pinned deliberately](#dependency-versions-that-are-pinned-deliberately)
- [Testing](#testing)
- [Tests that exist because something broke](#tests-that-exist-because-something-broke)
- [Release signing](#release-signing)
- [Version numbers](#version-numbers)
- [Continuous integration](#continuous-integration)
- [APK size](#apk-size)
- [Minimum Android version](#minimum-android-version)

---

## Prerequisites

| Tool | Version | Why that one |
| --- | --- | --- |
| JDK | **21** (Temurin) | Newest LTS that AGP 9.4.1, Gradle 9.6.1 and the Robolectric runner in this repo are all verified against. A newer JDK runs the build and then breaks the JVM test step — which is the one step that is a real gate rather than advisory. |
| Android SDK | compileSdk **37.1**, targetSdk **36**, minSdk **31** | The Compose 1.13 line (resolved by the BOM) requires compileSdk 37.1. targetSdk stays on 36 until the Android 17 behaviour review is complete. See [Minimum Android version](#minimum-android-version). |
| Gradle | **9.6.1** | Pinned in `gradle/wrapper/gradle-wrapper.properties` *and* the workflow. It was `'current'` in CI at one point, which meant CI resolved whatever Gradle shipped that week while every local build used the pinned one. It is also the Gradle the committed AGP is green with; the two are one decision, because AGP refuses to start on an older Gradle. |
| AGP | **9.4.1** | The newest stable — and still is. Moving this pin to 9.5.0 on the belief that the line had gone stable is what CI caught with `Plugin [id: 'com.android.application', version: '9.5.0'] was not found`; Google's metadata still lists `9.5.0-alpha10` as the newest, so there is no stable 9.5.0 to move to. An alpha *build system* is a different decision from a UI library pinned above the BOM deliberately and for a written reason — material3 below is stable, but not upgraded to an alpha — whereas this one gates every build the project makes. |

`settings.gradle.kts` applies the `foojay-resolver-convention` plugin, so a
non-21 JDK does not fail with a bare toolchain error — it provisions one. That is
convenience, not permission to drift: 21 is the version CI runs and the version
the Robolectric step is verified against.

## Commands

```bash
./gradlew test              # JVM unit tests — the real gate
./gradlew lintRelease       # advisory; never blocks a release
./gradlew assembleDebug     # debug APK
./gradlew assembleRelease   # signed release APK
```

`assembleRelease` falls back to the debug keystore when no release key is
configured, so a local release build always produces something installable. See
[Release signing](#release-signing) before trusting that output.

## Dependency versions that are pinned deliberately

`androidx.compose.material3` is pinned to **1.5.0**, above the Compose
BOM. This is not inertia:

- `1.4.0` stable ships the *theming* half of Expressive
  (`MaterialExpressiveTheme`, `MotionScheme`, `MaterialShapes`) but not the
  component set. `LoadingIndicator`, `ContainedLoadingIndicator`, the
  `Wavy*ProgressIndicators`, `SplitButton` and the morphing `ButtonGroup` only
  exist in the 1.5 line.
- 1.5.0 is the newest *stable* release; its published POM resolves against
  Compose 1.12, and BOM 2026.12.00 maps material3 1.5.0 on top of Compose
  1.13.1. The newer 1.6.0-alpha03 line requires compileSdk 37.2 and Compose
  1.13/1.14 alpha artifacts, which do not match this app's compileSdk 37.1 /
  Compose 1.13 stable setup.

The second one that looks like a mistake is **KSP 2.3.16 next to Kotlin 2.4.21**.
Since KSP 2.3.0 its versioning is decoupled from the Kotlin version, so the two
move independently and the mismatched-looking pairing is the correct one. The
moment it becomes a red flag is the moment it starts reading like the old
`2.2.10-2.0.2` shape again, which would mean Kotlin and KSP have to be read
together. The Compose compiler plugin, by contrast, *is* versioned from the same
`kotlin` key and moves in lockstep with nothing to keep in step by hand.

Both pins carry their reasoning inline in `gradle/libs.versions.toml`, which is
the only record of why they exist.

---

## Testing

```bash
./gradlew test
```

There are 369 JVM test classes and **no instrumented tests** — `androidTest/`
does not exist, so there is nothing to run on a device and no test that needs an
emulator to pass. Everything below is `testImplementation` and Robolectric or
pure JUnit.

| Area | Suite | Covers |
| --- | --- | --- |
| Sequel detection | `FindMissedSequelsUseCaseTest`, `…FilterTest`, `…CurrentlyWatchingTest` | The core rules, relation kinds, and two filter bugs that produced empty or misleading lists |
| | `RelationGapTest` | Franchise gaps that are not "the next season" |
| | `MissedSequelCachingTest`, `MissedSequelDetailTest` | Memoised derived values; what the card says about progress and air date |
| | `FilterCriteriaNarrowingTest` | The one `isNarrowing` definition the badge, the filtered row and the chip all read |
| | `UnreleasedMediaTest` | What counts as unaired |
| | `FindArrivingEntriesUseCaseTest` | The "Currently arriving" section's derivation |
| Network | `AniListJsonTest`, `AniListErrorMappingTest` | GraphQL response → model; failure classification behind "Try again" vs "Sign in again" |
| | `RequestCoalescerTest`, `RateLimitInterceptorTest` | Identical in-flight queries cost one call; burst handling and `Retry-After` |
| Profile | `UserOverviewLoadOrderTest` | The profile is published before the media list lands, and says so while it waits |
| | `UserOverviewJsonTest`, `UserOverviewQueryTest` | Captured AniList responses, and the documents against what AniList actually serves |
| | `ProfileViewModelTest`, `ProfileBioCollapseTest`, `ProfileTextFormattingTest` | Profile state; the bio card's collapse rule and its non-Markdown fallback text |
| | `BuildActivityCalendarUseCaseTest`, `BuildListInsightsUseCaseTest` | The activity grid's layout; the Stats tab's reshaping of AniList's aggregates |
| | `LibraryFilterTest`, `MediaStatusLabelTest`, `AnimeInfoSpecsTest` | Library filtering logic, status display, the title's spec derivations |
| Title page | `WaveGeometryTest` | The wavy progress bar's amplitude, period and travelling phase |
| Studio pages | `StudioQueryTest` | The one document shape AniList requires: `Studio.media` rather than a filtered `Page`, the 25-title ceiling, and the fields a shelf card and a tap need |
| | `StudioYearShelfTest` | The shelves: year from the start date with a `seasonYear` fallback, newest first, `TBA` on top, in-year order preserved, duplicates dropped |
| | `MediaDetailQueryTest`, `MediaDetailNamespacingTest`, `MediaNodeDisplayTest` | The detail document itself — the `title` it has to ask for, the relation fields it shares with the list query — and what a node prints when the summary it was opened from is replaced |
| | `MediaEntryEditorTest` | The entry editor's writes: the score scale untouched, volumes carried through, and no null for a numeric argument |
| | `ActivityEngagementJsonTest`, `ActivityLikesJsonTest`, `ReplyManagementQueryTest`, `CommentManagementTest`, `DemoActivityFixtureTest` | Comment threads, like toggles, likers, and editing or deleting your own comment; the demo-mode activity fixture |
| Bio Markdown | `NovaMarkdownParserTest` | Which constructs parse, and which of them AniList writes differently from GFM |
| | `NovaMarkdownMediaTest` | Images, embeds and preview cards: the media half of the same dialect |
| | `MediaCoversQueryTest` | The bio cover batch: one request per profile, the variables it needs, and why every alias goes through a `Page` |
| Auth | `AuthRedirectTest`, `AniListOAuthTest` | Redirect handling, token storage, and the silent OAuth failures |
| Updater | `UpdateManifestTest` | Manifest parsing and the version comparison everything rests on |
| | `ApkDownloadResumeTest`, `TransferRateTest` | 206/200/416 range handling against a `.part` on disk; the speed shown under the bar |
| | `UpdateDownloadStateTest` | The downloaded APK survives a relaunch and a failed installer handoff |
| | `UpdateFileProviderPathsTest` | The declared `FileProvider` paths against the directory actually written to |
| Tier list | `TierListTest`, `TierListSerialisationTest` | The rules and geometry; the on-disk format, which holds somebody's afternoon |
| | `TierListDocumentTest`, `TierListPreferencesTest` | A list as a saved project; the library of documents written one at a time |
| | `TierListPlacementTest`, `TierTrayDropTest`, `TierScreenLogicTest` | Where a dropped title lands, including out of the tray; the screen's un-drawn decisions |
| Freshness | `RefreshIntervalTest`, `RefreshIntervalPreferencesTest`, `ListFreshnessWatchTest` | Staleness boundary, the interval surviving storage, foreground re-fetch, timer, retry floor |
| Preferences & UI | `ThemePreferencesTest` | Appearance settings, and what happens after the switch is flipped |
| | `ExpressiveShapesTest`, `VectorIconsTest`, `BackdropTransformTest` | Capsule geometry is not a stretched polygon; every hand-authored icon's name and 24×24 frame; hero image placement, and the gesture gate that decides whether it takes a drag at all |
| | `EntryEditStateTest` | The entry editor loads once per title, survives tab switches, and keeps a hundred-point score scale and a manga's volumes |
| Build & release | `KeystoreIntegrityTest` | No key material committed; the workflow reads secrets, not literals |
| | `VersionBaselineTest`, `ChangelogTest` | The three version copies agree; the bundled notes are ordered and match the version |
| | `ApkPackagingTest` | `dex.useLegacyPackaging` is set, and in the dex block |
| | `WidgetDeclarationTest` | Each provider's declaration, and the literal `: AppWidgetProvider()` the shared updater's shape depends on |
| | `MinimumSdkReachabilityTest` | No `Build.VERSION.SDK_INT` branch decided below the floor |
| | `ExampleRobolectricTest` | The Robolectric harness itself — if the runner breaks, it should break here first |

`test` is a **gate**; `lintRelease` is not (`abortOnError = false` *and*
`checkReleaseBuilds = false` in `app/build.gradle.kts`, which is why the workflow
treats it as advisory rather than claiming otherwise).

### Tests that exist because something broke

- **`ApkPackagingTest`** — v1.0.17 shipped a 4.15 MB APK against v1.0.16's
  2.31 MB. `classes.dex` had actually *shrunk*; it was simply being stored
  uncompressed, because `minSdk ≥ 28` makes AGP skip dex compression. One
  flipped setting, ~1.9 MB, and nothing in review would have looked like a size
  regression. The rule AGP applies is `minSdk >= 28`, so raising the floor to 31
  does not bring it back — but nothing about that is obvious, which is why the
  test reads `build.gradle.kts` rather than the build output.
- **`MediaCoversQueryTest`** — every AniList preview card in every bio showed the
  placeholder icon and no poster, and it did so from the day the feature shipped.
  The batched cover document declared its variables as `id0: Int` while using
  them as `$id0`, so AniList answered the whole thing with HTTP 400 - and the
  assertion that should have caught it asserted the broken spelling instead. The
  suite now also pins the reason each alias is resolved through a `Page`: the
  same request written against the `Media` root field answers **404** as soon as
  one linked id has no media, which blanked every other card in the bio.
- **`MediaDetailQueryTest`** — v1.3.0 shipped a title page that could open headed
  **Unknown Title**. `GET_MEDIA_DETAIL` did not ask for `title`, on the assumption
  that the summary the sheet was opened from already had one. That holds on the
  dashboard, which folds the response into the list node, and does not hold on a
  profile, where the fetched detail *replaces* the activity row's node — so there
  was nothing left to render. The suite pins the field in the document, the way
  `MediaCoversQueryTest` pins its variable declarations, because a query is the one
  kind of code here that no compiler checks.
- **`VersionBaselineTest`** — the version lives in three places, and two of them
  used to drift apart silently.
- **`KeystoreIntegrityTest`** — see below.
- **`ExpressiveShapesTest`** — `RoundedPolygon` is authored on a square
  perimeter, and `toShape()` stretches it to whatever `Size` it is handed. On a
  tab measured 120×44, `MaterialShapes.Pill` rendered as a 120×44 *ellipse*.
- **`ListFreshnessWatchTest`** — the list was cached for an hour and nothing
  watched for the app returning, so because Android *resumes* a process instead of
  restarting it, reopening AniSequel produced the identical dashboard every time.
  The suite pins the three things that fix had to get right: an overdue list is
  re-fetched on resume, a fresh one is not (twenty resumes inside an interval cost
  zero requests), and a failed fetch cannot become a tight retry loop.
- **`ForegroundRefreshWiringTest`** — the same watch, one layer up. The check was
  hung on the dashboard destination's `ON_RESUME`, which fires on every return to
  the page and not only when the app comes back, so on `Always` every Settings
  round trip re-downloaded the whole collection. The test pins the split: the
  Activity's resume runs the check, the page's return only arms the timer.
- **`WidgetDeclarationTest`** — v1.0.42 shipped a widget that could not be added
  at all, from three declaration bugs no build step could see: `android:configure`
  pointing at a provider rather than an Activity, a missing `initialLayout`, and
  the `EXTRA_APPWIDGET_ID` / `EXTRA_APPWIDGET_IDS` mismatch described in
  [NOTES § Home-screen widgets](NOTES.md#home-screen-widgets). All three only
  surface when a user drops the tile, and the launcher reports them as *the app is
  not installed*.
- **`ChangelogTest`** — the release workflow reads `assets/changelog.json` without
  any of this repo's tests running, so the file has to be right on its own. It is
  hand-edited and prepend-only: a version with no written notes renders an empty
  card and a generic release page, and a newest entry that drifts to the bottom
  silently becomes the oldest. Malformed JSON is worse still, because
  `ChangelogRepository` deliberately swallows parse errors so Settings cannot
  crash — the safety net is exactly what would hide a broken file from a release.
- **`RelationDetailResolutionTest`** — a relation followed from a title page opened
  a visibly emptier page than the same title opened from the list: "no synopsis
  available", no credits, and the relations row gone after a single hop. The sheet
  did fetch the full record; the subject it drew was the thin relation node the
  card carried, so the answer was thrown away. The guard pins the resolution (at
  the source, because the regression is *which node is handed to the page* — there
  is no Compose harness in the unit-test source set) and pins the merge the
  resolution depends on.
- **`SnapshotStoreTest` / `RepositorySnapshotsTest`** — every cache the app kept
  lived for exactly one process, so each launch re-bought the whole list (one
  request per chunk of it), the viewer's own profile before it could name the
  account, and every title page whose synopsis, cast and studios had already been
  read. The first suite pins the disk tier's contract — a value is served with the
  moment it was *written*, a window is closed at both ends, anything unreadable is
  a miss and never an exception, the cache is bounded — and the second pins the
  policy: a launch inside the windows spends nothing, a mutation clears the disk
  copy of the list too, signing out deletes all of it, and a title page served
  from disk carries the list's progress rather than yesterday's.

---

## Release signing

> **Rotating the release key permanently breaks updates for every existing
> install.** Android refuses to install over an app signed with a different key
> (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`) and there is no undo. Read
> [AGENTS.md §5](AGENTS.md) before you go anywhere near the keystore.

Every release is signed with one long-lived key so Android accepts it as an
in-place update.

**The key is not in this repository.** It lives only in three repository
secrets:

| Secret | Contents |
| --- | --- |
| `KEYSTORE_BASE64` | `base64` of the JKS release keystore |
| `STORE_PASSWORD` | Keystore password |
| `KEY_PASSWORD` | Key password (same value as the store password) |

The beta channel has its own, completely separate signing setup:

| Name | Kind | Contents |
| --- | --- | --- |
| `BETA_KEYSTORE_BASE64` | Secret | `base64` of the beta JKS keystore |
| `BETA_STORE_PASSWORD` | Secret | Beta keystore password |
| `BETA_KEY_PASSWORD` | Secret | Beta key password |
| `BETA_KEY_ALIAS` | Secret | Beta key alias |
| `BETA_SIGNER_SHA256` | Variable | SHA-256 of the beta certificate |

The stable workflow and the stable `release` signing config never read any
`BETA_*` value, and the beta workflow and `betaRelease` config never read the
stable secrets. Both channels fail loudly when their own secrets are missing and
neither falls back to debug signing.

### History

The key was previously committed as `debug.keystore.base64` through v1.0.16.
Base64 is an encoding, not encryption, so anyone who cloned the repo could
decode it and sign an arbitrary "update" APK — which the in-app updater would
accept, because until recently it only checked that the certificate matched the
installed one.

**The key rotated on 2026-10-05.** Releases up to and including v1.0.16 are
signed by the original certificate
(SHA-256 `c33eceb9…e4ab`). Because that keystore's password cannot be recovered
from the repository, **no in-place update path exists from those installs** —
anyone still on them must install this APK as a fresh download, losing local
data.

Every release from the rotation onward is signed by the certificate pinned at
SHA-256 `01924c4a7503820489802deb6993e5e030103a1a1a36482ecb54688fa3311f82`, and
so is every build made from the secret. **Nobody needs to uninstall when
updating from the rotation onward.**

Git history is deliberately left intact — that is where the old key now lives,
and purging it hides a key that is already compromised without un-compromising
it. Still keep a private, off-git backup: history can be lost, and regenerating
a key does not restore update compatibility.

### Three layers of verification

1. **`KeystoreIntegrityTest`** — in the local and CI unit-test suite. Asserts
   that no key material is committed, that `.gitignore` blocks keystore
   extensions, and that the workflow sources both the key and its passwords from
   secrets rather than literals.
2. **`Restore the release signing key from secrets`** (workflow) — decodes
   `KEYSTORE_BASE64`, fails with an actionable message if any secret is unset,
   and validates the `upload` alias with `keytool`. There is deliberately **no**
   `keytool -genkeypair` fallback: those branches previously turned a repository
   with no secrets into a green build that signed every release with a fresh
   random key, and every user who tried to install one got
   `INSTALL_FAILED_UPDATE_INCOMPATIBLE`.
3. **`Verify APK Release Signing Integrity`** (workflow) — runs `apksigner
   verify --print-certs` on the built APK and compares the certificate digest to
   the pinned fingerprint. Skipped on pull requests, which sign with a throwaway
   key generated inside the runner.
4. **`Generate and Verify APK Checksum`** (workflow) — after signature
   verification passes on a release build, writes
   `anisequel-universal.apk.sha256` with a bare filename, checks the file format
   and verifies it with `sha256sum -c`. The checksum is uploaded with the
   workflow artifact and published beside the APK on the GitHub release.
   Pull-request builds also get a checksum for their debug APK, but they still
   skip the release certificate check.

The Gradle signing guard refuses release packaging when the keystore, passwords
or alias are missing, or when `KEYSTORE_PATH` points at `debug.keystore`. A
release build type never falls back to the debug signing config.

### Verifying a published release

Official AniSequel APKs are published only on this repository's
[GitHub Releases](https://github.com/orintarotsumugi/AniSequel/releases) and
served to the in-app updater from there. Each release carries
`anisequel-universal.apk` and `anisequel-universal.apk.sha256`.

Download both files into one folder and run:

```bash
sha256sum -c anisequel-universal.apk.sha256
```

On macOS use `shasum -a 256 -c anisequel-universal.apk.sha256`; on Windows run
`certutil -hashfile anisequel-universal.apk SHA256` and compare it with the
hash in the `.sha256` file.

Inspect the signing certificate with Android SDK build-tools:

```bash
apksigner verify --print-certs anisequel-universal.apk
```

The certificate SHA-256 digest must be
`01924c4a7503820489802deb6993e5e030103a1a1a36482ecb54688fa3311f82`.
Settings > About > App authenticity shows the same value for the installed app.
If the checksum and certificate do not both match, the file is not an official
release and should not be installed.

Google Play Protect may show an unknown-developer warning for any app installed
outside the Play Store, even an official sideloaded AniSequel release. It means
Play has not seen this build before, not that it has found malware. AniSequel
cannot dismiss this warning from inside the app, and the checks above do not
guarantee that Play Protect will stop showing it. Keep Play Protect enabled:
do not disable it or Play Store security scanning to install an APK. Verify the
checksum and certificate first, and cancel the install and scan the APK if you
are unsure.

### Building a signed release locally

```bash
export KEYSTORE_PATH=/path/to/anisequel-release.jks
export STORE_PASSWORD='<store password>'
export KEY_PASSWORD='<key password>'
./gradlew assembleRelease
```

`KEY_ALIAS` remains optional and defaults to `upload`. Without the keystore or
passwords, `assembleRelease` fails with a signing error instead of packaging a
debug-signed APK. Debug builds (`./gradlew assembleDebug`) never require release
secrets.

---

## Beta channel

AniSequel Beta is a separate installable app, not a rename of the stable build:

| | Stable | Beta |
| --- | --- | --- |
| App label | `AniSequel` | `AniSequel Beta` |
| Application ID | `com.aistudio.anisequel.app` | `com.orintarotsumugi.anisequel.beta` |
| Namespace | `com.anisequel` | `com.anisequel` |
| Gradle flag | default / `-PanisequelBeta=false` | `-PanisequelBeta=true` |
| Signing config | `release` | `betaRelease` |
| Updates | In-app stable updater | Manual, from GitHub Actions artifacts |

Stable is always the default. Absent, `false` or any value other than the exact
string `true` builds the stable identity. Only `-PanisequelBeta=true` selects
the beta application ID, label, `BuildConfig.IS_BETA` and `betaRelease` signing
config. Because the Kotlin namespace, AniList client ID (`52542`) and redirect
URI (`anisequel://oauth`) are shared, both apps appear for the OAuth callback on
a phone with both installed - Android shows an app chooser and the user picks
the app they were signing in to.

### Beta signing key

Generate a dedicated beta keystore once, with a password stored in your password
manager and an offline backup copy kept away from git:

```bash
keytool -genkeypair \
  -keystore beta-release-key.jks \
  -alias anisequel-beta \
  -keyalg RSA -keysize 4096 -validity 10000
```

Base64-encode it for the `BETA_KEYSTORE_BASE64` secret and set
`BETA_STORE_PASSWORD`, `BETA_KEY_PASSWORD` and `BETA_KEY_ALIAS`; set the
repository variable `BETA_SIGNER_SHA256` from the certificate digest:

```bash
keytool -list -v -keystore beta-release-key.jks -alias anisequel-beta
```

Never commit the keystore or passwords and never reuse the stable release key
for beta. The beta fingerprint must differ from the stable fingerprint
`01924c4a7503820489802deb6993e5e030103a1a1a36482ecb54688fa3311f82`;
the beta workflow refuses to upload an APK that matches the stable key or the
configured `BETA_SIGNER_SHA256`. Keep the keystore and credentials in a password
manager and an offline backup; losing them means existing beta installs cannot
be updated in place.

### Building beta locally

```bash
export BETA_KEYSTORE_PATH=/path/to/beta-release-key.jks
export BETA_STORE_PASSWORD='<beta store password>'
export BETA_KEY_PASSWORD='<beta key password>'
export BETA_KEY_ALIAS='anisequel-beta'
./gradlew assembleRelease -PanisequelBeta=true
```

Without the beta keystore or credentials, a beta release build fails instead of
packaging or falling back to the stable or debug key. Debug builds
(`./gradlew assembleDebug -PanisequelBeta=true`) need no signing secrets.

### Installing beta builds

The `AniSequel Beta Build` workflow (`.github/workflows/android-beta.yml`) runs
on pushes to the `beta` branch and on manual dispatch only when the selected ref
is `beta`. It runs the tests, builds with `-PanisequelBeta=true` using only the
`BETA_*` secrets, verifies the beta package ID, label, monotonic run-number
version code and beta certificate, and uploads `anisequel-beta-universal.apk` as
a workflow artifact on the run. Open the run's Actions summary, download that
artifact, and install the APK on the phone; it installs beside stable.

**Beta updates are manual.** There is no second in-app updater. Beta builds
disable the stable updater entirely: they never check the stable update manifest
(`https://github.com/orintarotsumugi/AniSequel/releases/latest/download/update.json`),
never download or install a stable APK, and Settings > Updates only explains
that newer beta artifacts must be downloaded manually from GitHub Actions. The
beta workflow has read-only permissions and cannot create GitHub Releases, tags
or modify `update.json` or stable assets.

Merging the `beta` branch or these beta files into `main` does not change the
stable identity or updater: application ID and label are chosen from the Gradle
property rather than the branch, the stable release workflow explicitly passes
`-PanisequelBeta=false` and never triggers on `beta`, and the beta workflow has
no publishing capability. The stable updater URL and pinned signer remain
unchanged.

---

## Version numbers

The version lives in **three** places and all three must agree:

1. `anisequelVersionName` / `anisequelVersionCode` in `gradle.properties`
2. `BASELINE_VERSION_NAME` / `BASELINE_VERSION_CODE` in `app/build.gradle.kts`
3. `version` / `version_code` in `update.json`

`VersionBaselineTest` enforces it. The workflow derives the version it
publishes by advancing past the newest release and passes it back in as `-P`
properties, which is why a checkout's own value is a *baseline* rather than the
release's name.

After a release, bring 1 and 2 forward by hand: the workflow's commit is
rejected by branch protection because GitHub does not run workflows for
`GITHUB_TOKEN` pushes. Always add the matching `changelog.json` block in the
same change — [AGENTS.md §6](AGENTS.md) makes it mandatory, and
[NOTES § Release notes](NOTES.md#release-notes) explains why the card reads the
newest block rather than the one matching `BuildConfig`.

### Marking a release important (forced update)

Label the pull request `important` **before merging it**. When that PR
merges, the release workflow reads the label off the merged PR and
publishes the update manifest with `min_version_code` set to that
release's own version code. Every older install then gets the
full-screen, non-dismissible "Important update required" prompt on
launch and must take that update (or a later one) to keep using the
app.

It applies to that release only: the next release's manifest omits the
field, and anyone who has taken the important update is at or above
the floor anyway, so they are never prompted again. Reserve it for
releases older builds cannot safely stay on - a crashing build, a
broken API - because there is deliberately no way for a user to wave
it away, and no way to undo it for a release once it has merged.

## Continuous integration

The stable workflow, `.github/workflows/android-release.yml`, runs on push to
`main`, on tags, on pull requests, and on manual dispatch, always with
`-PanisequelBeta=false`. Two jobs, started together: an advisory lint job, and
the release job that runs the gate and publishes. The separate beta workflow,
`.github/workflows/android-beta.yml`, runs only on pushes to `beta` (and manual
dispatch from `beta`), uses `-PanisequelBeta=true` and only the beta signing
secrets, verifies its APK, and uploads `anisequel-beta-universal.apk` as an
artifact without ever publishing a release or touching `update.json` - see
[Beta channel](#beta-channel).

```
lint (advisory, own runner)           build-and-release
checkout → JDK 21 → Gradle 9.6.1      checkout → JDK 21 → Gradle 9.6.1 → actionlint
   ↓                                     ↓
lintRelease → annotations              ephemeral key (PR) | restore key from secrets (non-PR)
                                         ↓
                                       validate the key with keytool → resolve version
                                         ↓
                                       cache Robolectric's framework jars → test  ← THE GATE
                                         ↓
                                       assembleRelease → collect artifact
                                         ↓
                                       verify apksigner digest (non-PR only)
                                         ↓
                                       generate and verify APK SHA-256 checksum
                                         ↓
                                       create/update release (non-PR)
                                       → publish update.json (non-PR, branch pushes only)
```

Notable properties, each of which was a bug once:

- **A pull request gets a throwaway key**, never the real one — GitHub withholds
  secrets from forks, and a review build has no reason to hold the key that can
  update every installed copy. The two publishing steps are gated on
  `github.event_name != 'pull_request'`, so nothing signed in CI is ever shipped.
- **A PR is told where its APK is.** The APK exists but is unfindable without it,
  so the workflow links it on the PR and edits that comment in place rather than
  posting one per push. It never fails the run over a permissions quirk — a red X
  on an otherwise-good build trains people to ignore this workflow.
- **`actionlint` runs first.** A duplicate YAML key makes the whole file invalid
  and the only symptom is "this run likely failed because of a workflow file
  issue". The workflow validates itself.
- **Robolectric's framework jars are cached.** They are fetched by Robolectric's
  own Maven resolver *during the test task*, not through Gradle, so they are in
  no Gradle cache and a cold runner downloads ~100 MB of them before the first
  test starts. That download — not the suite, which is about twenty seconds — is
  what makes a cold test run slow. The cache is keyed on `gradle/libs.versions.toml`,
  which is where the Robolectric version lives, so a bump cannot silently keep
  testing against the previous release's jars.
- **Lint is its own job, not a step in front of the tests.** `lintRelease`
  compiles the release variant to build its model — about three minutes. In the
  release job those three minutes were serialised ahead of the gate, so a broken
  test waited for lint before the test step even started, and the APK step then
  compiled the release variant again: only that step is given the resolved
  version, and those `-P` flags change `BuildConfig`, an input to both KSP and
  the Kotlin compile. Split onto its own runner, lint runs while the tests do,
  and the gate is reached in about a minute instead of four. Neither job needs
  the other: lint cannot hold up a release, and a failed release does not cancel
  the annotations.
- **A superseded pull-request run is cancelled.** Pushing a fix three times left
  two full builds — R8 over the whole app, plus the tests — finishing behind the
  one that mattered. `cancel-in-progress` is an expression rather than `true`:
  it applies to pull requests only, because branch and tag runs are serialised
  on purpose (two pushes landing together would both mint a release tag and race
  to write `update.json`).
- **The manifest commit is reported, not swallowed.** `main` is protected and
  rejects `GITHUB_TOKEN` pushes, so `gradle.properties` and `update.json` still
  need bringing forward by hand after a release. A `|| echo "Nothing to push."`
  used to turn that rejection green, which is how a stale manifest stayed
  invisible.

`update.json`, `gradle.properties` and `app/build.gradle.kts` must all agree.
`VersionBaselineTest` enforces it.

---

## Release build time

A release build is R8 and about four minutes of everything else. `test` is
~3 minutes (mostly Robolectric's framework-jar fetch on a cold cache), the release
Kotlin compile is ~40 seconds, and `minifyReleaseWithR8` is whatever it feels
like: the same commit's R8 step has been measured at **80 s and at 18 m 22 s**.

What that looked like from the outside, on runs whose diffs and dependency graphs
were nearly identical:

| run | R8 task | whole job |
| --- | --- | --- |
| 44706092338 | 936 s | 17m00s |
| 44862685755 | 80 s | 3m01s |
| 45066437072 | 123 s | 8m03s |
| 45112123803 | 1102 s | 24m21s |

The last two are 2.5.4 and 2.5.5: 620 changed lines, no dependency change, a
19 KB larger APK, and an **identical Gradle task graph** in both logs. So it was
not the code being built, and it was not the machine either - the Kotlin compile
in the same pair took 38 s and 64 s. It was R8, and R8 alone, taking a different
amount of time for the same work.

### Why R8 is now its own JVM

R8 is the largest allocation source in this build, and it used to run inside the
Gradle daemon, in a heap it shared with the in-process Kotlin compiler
(`kotlin.compiler.execution.strategy`) that had just compiled 200k lines of
source, and with Robolectric's forked test JVM alongside. That is the leading
explanation for the spread and the one the change below acts on: how much heap
was left when R8 started depended on the compile in front of it, not on the input
the R8 step was given.

It is inference, not a measurement - R8 prints nothing about its heap, and none of
the runs above logged an `OutOfMemoryError`, a GC summary, or any other line to
point at. What the change does buy is the ability to tell the two cases apart next
time: with R8 alone in its own JVM, an 18-minute run afterwards is R8's own
behaviour and not a neighbour competing for memory.

`settings.gradle.kts` now declares an AGP *execution profile* that runs R8 out of
process, in its own JVM, with an explicit `-Xmx`:

```kotlin
android {
  execution {
    defaultProfile = "r8OutOfProcess"
    profiles { create("r8OutOfProcess") { r8 { runInSeparateProcess = true } } }
  }
}
```

- **Raise the heap there, not in `org.gradle.jvmargs`.** The daemon's heap belongs
to KSP, Kotlin, AGP and lint; a larger `org.gradle.jvmargs` makes the *shared*
  heap bigger and leaves R8 in a bigger shared heap, which is the arrangement that
  produced the outliers. `R8BuildConfigTest` pins both halves of the profile.
- **The settings plugin is the same AGP**, declared in `settings.gradle.kts` at
  its own version because a settings script cannot read the version catalogue.
  `R8BuildConfigTest` fails if the two drift, because a mismatch resolves silently.
- **Do not solve a slow R8 by turning `isMinifyEnabled` off**, or by moving the
  release onto `proguard-fast-rules.pro`. Both make the build fast and the APK
  wrong, and both leave a green run. Also pinned.
- **To find out where a slow run went,** dispatch the workflow with `profile`
  turned on: it adds `--profile` to both Gradle invocations and uploads
  `app/build/reports/profile`, whose per-task table names the step in seconds
  instead of leaving it to be inferred from the log.
- **A pull request does not run R8 at all.** It builds `debug`. So the release
  keep rules are proved on `main`, by the release build itself - see the
  `-PanisequelFastR8` note in `app/build.gradle.kts` for the mechanism that
  exists if that ever needs a cheaper proof before merge.

---

## APK size

R8 and `shrinkResources` are both on, with the *optimized* default proguard
file, and there are deliberately **no `-keep` rules on `androidx.compose`** —
adding any would be a large, avoidable regression. What that buys:

- `material-icons-extended` ships ~30,000 icon classes; R8 prunes them to the
  icons the app actually references, all of them listed by name in
  `ui/components/AppVectorIcons.kt` so the reachable set stays reviewable.
  Disabling shrinking would ship all 30,000.
- All iconography in the Compose UI is an `ImageVector`. There is not one PNG,
  SVG or XML drawable in it, and no `res/anim` and no `res/font` anywhere.
  The three `res/drawable/widget_*.xml` shapes are the exception, and not by
  preference — a widget is `RemoteViews` inflated by the launcher in its own
  process, so it cannot be a `Composable`.
- `dependenciesInfo.includeInApk = false` keeps dependency metadata out of the
  APK.
- `androidResources.localeFilters += listOf("en")` drops the library locales.
  Every string in this app is in the default `res/values/strings.xml`; there is
  not one translated string in the repository. The other ~100 locales in a
  release APK come from AndroidX, Material and friends, and nothing in this app
  can draw them. If the app is ever translated, the new locale has to be added
  there or its strings are filtered out of the build — which is exactly the
  constraint to remember about that block, and it fails visibly (English UI in a
  translated app) rather than silently. `resourceConfigurations` did this
  before and was deprecated in AGP 8.8.
- The animated-image decoder set is down to the one that can run. `NetworkClient`
  used to register `ImageDecoderDecoder` behind `if (SDK_INT >= P)` and
  `GifDecoder` below it; at `minSdk = 31` that guard is always true, so the
  fallback could not execute on any device this app installs on. The branch and
  the fallback are gone and R8 prunes the unused decoder's classes.
  **`coil-gif` is still a dependency, though** — both decoders live in that one
  artifact (`coil-gif-2.7.0.aar` contains `ImageDecoderDecoder.class`;
  `coil-base` contains neither), so removing it breaks the build rather than
  shrinking the APK. `MinimumSdkReachabilityTest` now fails the build if a
  `Build.VERSION.SDK_INT` branch is decided before the app starts, so the next
  raise of `minSdk` cannot quietly leave one behind.
- `dex.useLegacyPackaging = true` keeps `classes.dex` DEFLATEd — see
  `ApkPackagingTest` for the 1.9 MB this is worth.
- The launcher is an adaptive icon (`mipmap-anydpi-v26`). The legacy
  `mipmap-*` PNGs that Android Studio generates by default were unreachable on
  every supported configuration and were removed. The current foreground and
  monochrome layers do use density buckets, but they live in `drawable-*dpi`
  and are resolved by the adaptive icon, so each bucket is reachable.

## Minimum Android version

`minSdk = 31` — **Android 12**. Raised from 29 (Android 10) because every API
branch below 31 in this codebase had stopped describing a device the app can be
installed on, and the ones that remained were carrying caveat text rather than
behaviour:

| Was | Now |
| --- | --- |
| `supportsDynamicColor = SDK_INT >= S` | removed; dynamic colour exists everywhere |
| Dynamic-colours switch `enabled = supportsDynamicColor` | removed; always live |
| `canInstallPackages = SDK_INT < O \|\| canRequestPackageInstalls()` | `canRequestPackageInstalls()` |
| `installPermissionSettings(): Intent?` | returns `Intent` |
| `GET_SIGNING_CERTIFICATES or GET_SIGNATURES` | `GET_SIGNING_CERTIFICATES` |
| deprecated `getPackageInfo(path, int)` on API 33+ | `PackageInfoFlags` |
| `PackageInfo.signatures` signer fallback | `signingInfo` only |
| Coil `if (SDK_INT >= P) ImageDecoderDecoder else GifDecoder` | `ImageDecoderDecoder`; `coil-gif` kept, see above |

What 31 buys beyond tidiness: Material You works on every supported device, so
the wallpaper theming that was previously "unavailable on some phones" is
universal, and the system splash can be themed without a versioned resource.

Dropping Android 10 and 11 is a real loss of installs. It is accepted
deliberately — a per-API code path is a path that has to be reasoned about
forever, and AGENTS.md already asks whether a resource is reachable on `minSdk`
at all.

`UpdateManager` still branches on `TIRAMISU` (33) for `PackageInfoFlags` and
notification permission: those arrived *after* 31 and are still real.
