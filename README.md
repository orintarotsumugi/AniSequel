# AniSequel

[![DeepWiki](https://img.shields.io/badge/DeepWiki-Architecture%20guide-5B5BD6)](https://deepwiki.com/orintarotsumugi/AniSequel)
[![Release](https://img.shields.io/github/v/release/orintarotsumugi/AniSequel?label=release&color=6E56CF)](https://github.com/orintarotsumugi/AniSequel/releases/latest)

**Find the next chapter of your anime journey.** AniSequel connects to AniList,
looks at the anime and manga you've watched or read, follows each title's franchise
relationships, and finds sequels, prequels, films, OVAs and spin-offs you may have
missed. Browse recommendations, explore detailed title pages, manage your list,
build tier boards and keep your AniList activity in sync - all in one Android app.

<br>

![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20Expressive-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-12%2B%20(API%2031)-3DDC84?logo=android&logoColor=white)
![Tests](https://img.shields.io/badge/tests-409%20JVM%20classes-6E56CF)

Not on the Play Store. Every release is a signed universal APK on
[GitHub Releases](https://github.com/orintarotsumugi/AniSequel/releases), with a
self-contained updater in the app - no Play Services, no AniSequel account, no
middleman server.

**Jump to:** [Features](#features) | [Install](#install) |
[Build](#build-it) | [How it works](#how-it-works) | [Docs](#documentation) |
[Contributing](#contributing) | [Maintainer](#maintainer) |
[Contributor](#contributor) | [Helpers](#helpers) | [License](#license)

---
## Features

### Find what you missed

- **Franchise traversal.** Walks AniList's relations graph in both directions to find sequels, prequels, films, OVAs and spin-offs.
- **Home shelves.** Continue Watching, Currently arriving / Airing now / Upcoming, Missed Sequels and Made for You, with drag reorder, shelf visibility and per-shelf card styles. Schedule lists upcoming episodes.
- **Other Features hub.** Schedule, Tier Lists, Recommendations, Library, Profile and Settings in one grid.
- **Continue Watching styles.** Poster, Inside, Wave, Cinema and Split cards with live preview.
- **Catalogue search.** Separate anime and manga search with debounce and stale-response protection, result metadata, and in-app title pages.
- **In-app AniList links.** Anime, manga, character, staff, studio and user links open inside the app; other links keep external-open and copy fallback.
- **Useful filters.** Relation type, status, genre, score, episode floors, name search, tier pool filters and hidden titles with undo.
- **Any AniList profile.** Read a public profile without signing in, with a clear read-only notice.

### Read a title completely

- **Nova and Classic title pages** with synopsis, categories, themes, cast, crew, studios, theme songs, streaming links, franchise, friends' progress, recommendations and trailer.
- **Trailers on YouTube.** Opens the YouTube app or browser, with Google search fallback when no YouTube trailer exists.
- **Theme songs from AnimeThemes.moe.** OP/ED lists with artist and audio, local caching, and a Material 3 player with wavy seek, Video/Audio switch, cover palette and fullscreen.
- **Edit progress in place.** My Entry card with status and episode/chapter steps, accurate counts, manga volumes and quick access to the full editor.
- **Estimated time watched.** Calculated from episode runtime and progress, updating immediately after edits.
- **Live next-episode countdown.** Second-precision countdown and wavy progress bar in the Info stats card; Wave, Simple bar or Rocket progress styles in the Details editor; copy AniList link.
- **Credits as destinations.** Studios, characters, staff and voice actors open their own pages.
- **Comments and long titles.** Dantotsu comments with quotes, photos, GIFs and replies; long titles scroll instead of clipping.
- **Cover flights.** Posters fly from their source card into the title hero and full-screen viewer using the chosen shape and motion.
- **Poster Studio.** Shareable posters with templates, sizes, shapes, text, score/episode styling, colours, tones, backgrounds and 1080/2160/3840px export.

### Keep your list

- **Shared navigation.** Home, Library, Search, Tiers and Profile in a hold-and-swipe bottom bar, with configurable shortcuts and an Other Features hub.
- **Eleven library layouts.** Poster grid, compact grid, list, grouped, table, cover wall, big cards, shelf, mosaic, grouped covers and spotlight, with progress, poster source and caption options.
- **One-tap Planning.** Sign in with AniList OAuth; tap to plan and hold or swipe to start watching, with existing-list status shown instead.
- **Scores on your scale.** Personal ratings keep their real denominator (`8/10`, `80/100`, `4.5/5`) across the app; only community averages use percentages.
- **AniList account settings.** Edit server-side preferences in-app and jump to your AniList profile, anime list or manga list.
- **Tier lists.** Rename, colour, add, reorder and score-band rows; anime and manga shelves are separate.
- **Physical ranking.** Drag posters into rows and positions, use sheets with search/filters, undo/redo, read-only lock, pinch zoom and caption placement.
- **Tier board export.** PNG or SVG at 1080/2160/3840px with tones, backgrounds and heading controls; save boards as local projects.
- **Stats and social.** Score distribution, heatmaps, weekly charts, favourites, followers, comments, inbox replies, notification centre and read marks.
- **Background alerts.** Opt-in WorkManager polling (15 minutes to a day) with Android notifications, sign-out cancellation and permission handoff handling.
- **Notifications.** Activity alerts open their post; inbox rows show category capsules and NEW badges; reset alert history and category warnings.

### Look back and share

- **Activity Wrap-Up.** Choose a month, year or all time for a merged anime/manga recap with completed totals, scores, genres, formats, statuses, top tags, studios, staff, countries, rhythm and timeline.
- **Wrap-Up export studio.** Share images with Neon Grid, Gilded, Manga Ink, Forest or original templates, tones, backgrounds, custom colours, section visibility/order, cover toggles and 1080p/4K output.

### Make it yours

- **Nova or Classic onboarding.** Choose display size, poster source, theme, retained cover colour, motion, Ani-chan, refresh and bar shortcuts from live previews.
- **Material 3 Expressive.** Spring motion, expressive shapes, blurred backdrops and cover-derived theming.
- **Motion studio.** Six motion styles (Instant, Smooth, Snappy, Chill, Floaty, Dreamy), cover-flight presets and smoothness sliders, page transition styles/speeds, spring tuning and live preview with frame scrubbing and replay.
- **Typography and colour.** Text size 75%-175%, imported or Google Fonts, eleven palettes plus Material You and true black, and screen backdrop choices.
- **Ani-chan.** Custom name, stamp, compact mode, five tones, opt-in moments, reveal styles and an optional golden joke pool with adjustable frequency.
- **App icon and logo.** Classic, Ink, Paper or Blue launcher icons, plus a custom in-app logo without replacing the launcher icon.
- **Top bar and Settings search.** Hide the app mark or name/handle, and search Settings by name or keyword.
- **Seasonal sky.** Spring sakura/clover, summer dandelion, autumn maple/oak/ginkgo and winter snow with density, speed and quality controls.
- **Device management.** Frame-rate controls, app lock and cover-cache limits with usage display and one-tap clear.
- **Full screen.** Cutout-safe fullscreen with edge-swipe bars.
- **Backup and restore.** Choose settings/lists, offline snapshots and cover cache, with archive validation before import.
- **Widgets and updates.** Four home-screen widgets, a resumable signature-checked updater, and opt-in crash reports.

### Deliberate non-goals

No offline-first database (a stale list gives confidently wrong answers) and no
push backend: there is no Firebase, no server and no instant delivery, because
AniList offers this app no event stream. The in-app notification centre still
refreshes when it is opened or pulled, and background alerts are the opt-in
WorkManager job described above. Streaming links open the service in its own app
or browser; AniSequel never proxies video. More, with reasoning, in
[NOTES.md](NOTES.md#deliberate-non-goals).

---

## Install

1. Download `anisequel-universal.apk` from the
   [latest release](https://github.com/orintarotsumugi/AniSequel/releases/latest).
2. Open it. Android will ask you to allow installs from your browser or file
   manager - that grant is per-app and per-source, and it only ever has to be
   given once.
3. Keep the app installed. AniSequel offers the next update itself, and each
   release installs over the previous one without losing anything.

Android 12 (API 31) or newer. There are no density or ABI splits - the one APK is
the app.

### Try the beta

AniSequel Beta is a separate, side-by-side app, not a replacement for the stable
release:

| | Stable | Beta |
| --- | --- | --- |
| App label | `AniSequel` | `AniSequel Beta` |
| Application ID | `com.aistudio.anisequel.app` | `com.orintarotsumugi.anisequel.beta` |
| Signing | Stable release key (`01924c4a…11f82`) | Separate beta key, pinned to `BETA_SIGNER_SHA256` |
| Updates | In-app updater from the latest GitHub Release | Manual, from GitHub Actions artifacts |

Beta builds are produced by the `AniSequel Beta Build` workflow whenever the
`beta` branch is pushed (or a manual run is dispatched from `beta`). Open the
run on the repository's [Actions page](https://github.com/orintarotsumugi/AniSequel/actions),
download the `anisequel-beta-universal.apk` artifact, and install it on the
phone. Because the beta package ID and signing key are different, it installs
beside stable without touching stable's data or updates, and Android will only
accept another beta-signed APK as an update to it.

**Beta updates are manual.** There is no second updater yet: a beta build disables
the stable updater, never downloads or installs a stable APK, and Settings >
Updates explains that beta updates are installed manually through GitHub Actions
artifacts. Download a newer artifact whenever you want to move to the next beta.
The stable release workflow and `update.json` remain stable-only.

**AniList sign-in is shared.** Both apps use the same AniList client ID (`52542`)
and redirect URI (`anisequel://oauth`). Because both applications register that
callback on the same phone, Android may show an app chooser when AniList returns
from sign-in - choose the app you were signing in to. The OAuth client and
callback are deliberately unchanged between channels.

### Verify an official release

Official AniSequel releases come only from the
[GitHub Releases page](https://github.com/orintarotsumugi/AniSequel/releases)
and the in-app updater. Each release publishes `anisequel-universal.apk` beside
`anisequel-universal.apk.sha256`.

Download both files into the same folder and verify the checksum:

```bash
sha256sum -c anisequel-universal.apk.sha256
```

On macOS use `shasum -a 256 -c anisequel-universal.apk.sha256`. On Windows run
`certutil -hashfile anisequel-universal.apk SHA256` and compare it with the
hash in the `.sha256` file.

To inspect the signing certificate, install Android SDK build-tools and run:

```bash
apksigner verify --print-certs anisequel-universal.apk
```

The certificate SHA-256 digest must be
`01924c4a7503820489802deb6993e5e030103a1a1a36482ecb54688fa3311f82`.
Settings > About > App authenticity shows the same fingerprint for an installed
copy. If either the checksum or the certificate does not match, do not install
the APK.

Google Play Protect may show an unknown-developer warning when an app is
installed outside the Play Store. That warning means Play has not seen this
build before; it is not a malware verdict about AniSequel. The app cannot
dismiss it, and these release checks do not guarantee that it will disappear.
Keep Play Protect enabled - do not disable it or Play Store security scanning
to install an APK. If you are unsure after checking the downloads, cancel the
install and scan the APK first.

---

## Build it

JDK 21, Android SDK 37, Gradle 9.6.1 (the wrapper pins it).

```bash
./gradlew test                                  # JVM unit tests - the real gate
./gradlew assembleDebug                         # stable debug APK
./gradlew assembleRelease                       # stable signed release APK
./gradlew assembleDebug -PanisequelBeta=true    # beta debug APK
./gradlew assembleRelease -PanisequelBeta=true  # beta signed release APK
```

Stable is always the default: no property, `-PanisequelBeta=false` and any value
other than the exact string `true` all build the stable identity. Only
`-PanisequelBeta=true` selects the beta application ID, label, `BuildConfig.IS_BETA`
and signing config.

`assembleDebug` needs no release secrets. `assembleRelease` requires the stable
release keystore and passwords described under [Release signing](#release-signing)
(or the beta keystore and `BETA_*` variables when `-PanisequelBeta=true`); it
refuses to package an unsigned or debug-signed release when they are missing.

Prerequisites, pinned dependency versions and the reason for each pin live in
[BUILDING.md Prerequisites](BUILDING.md#prerequisites).

---

## How it works

```
ui/          Compose screens + ViewModels, widgets         (presentation)
domain/      use cases, tiers, recommendations, motion      (pure Kotlin, no Android)
data/        Retrofit + GraphQL, repositories, snapshots, updater
```

- **Three layers, one rule.** `ui/` is Compose screens plus `StateFlow` and
  ViewModels; the one place it is not Compose is `ui/widget/`, which the launcher
  inflates in its own process. `domain/` is pure Kotlin - the use cases
  (`FindMissedSequelsUseCase`, `FindArrivingEntriesUseCase`,
  `BuildListInsightsUseCase`, ...), the tier list, the recommendation engine and
  taste profile, the profile layout rules, the seasonal particles and the motion
  geometry - with no Android imports. `data/` is Retrofit, Moshi, OkHttp,
  `AniListApiService` with its query strings in `GraphQLQueries.kt`,
  `AuthRepository` and the OAuth token in DataStore, and `SnapshotStore`.
- **One backend, and it is AniList's.** No AniSequel server. AniList speaks only
  GraphQL, so every "endpoint" is a POST to `/graphql` with a query string body.
  `AuthInterceptor` adds the OAuth token; `RateLimitInterceptor` absorbs AniList's
  burst limiter; `RequestCoalescer` collapses identical in-flight queries. The
  update manifest gets its own `OkHttpClient`, so the AniList interceptor can
  never attach a bearer token to a public file.
- **A few services beside AniList, each for one section.** AnimeThemes.moe for
  openings and endings (AniList has none), BetterPosters for rendered covers,
  LiveChart for an airing poster, the Dantotsu Comment DB for comments, the
  AniList OAuth and image CDNs for GIFs and photo attachments. Each is a small
  Retrofit or OkHttp client in `data/network/`, and each is optional: a section
  whose service fails says so instead of blanking the page.
- **Recommendations run on the device.** A taste profile is built from your own
  library, ranked by a pure Kotlin engine, and explained with the genres and tags
  that earned the score. There is no external recommendation API, and paging and
  filtering stay local.
- **The list is expensive and goes stale.** One `MediaListCollection` is the
  biggest request the app makes against an API of roughly thirty a minute. The
  repository reuses it for the interval chosen in Settings (always, 15 minutes,
  30 minutes, an hour, a day or a week), and `ListFreshnessWatch` re-checks on
  every resume and every return to the dashboard - never in the background,
  because WorkManager cannot run that often and would burn the request budget on
  a list nobody is reading.
- **Closing the app does not throw the list away.** `SnapshotStore` keeps one
  atomic JSON file per kind, with the window that kind deserves: a short window
  for the viewer, the refresh interval for lists, a day for a title's facts. A
  mutation or a sign-out takes the disk copy with it.
- **The updater is its own small system**: manifest from a release asset, a
  resumable `.part` download, and three checks - zip magic, package name,
  signature - before anything reaches the installer. See [UPDATER.md](UPDATER.md).
- **Two things the geometry earns.** Every capsule is `RoundedCornerShape(percent =
  50)` rather than a `MaterialShapes` polygon, because a polygon stretched to a
  120x44 tab draws an ellipse; and every spring lives in `ExpressiveMotion.kt` as a
  named token, so six screens cannot drift into six copies of one feel.

The long versions are [ARCHITECTURE.md](ARCHITECTURE.md) (the spec) and
[NOTES.md](NOTES.md) (the odd decisions, and the failures behind them).

---

## Documentation

The repository's docs are a small library; this README is the door.

| | |
| --- | --- |
| [ARCHITECTURE.md](ARCHITECTURE.md) | The exhaustive spec: layers, sequence diagrams, the multi-module plan |
| [MATERIAL3_EXPRESSIVE.md](MATERIAL3_EXPRESSIVE.md) | Material 3 Expressive in AniSequel: shape scale, motion tokens, type scale, reference differences, and maintenance rules |
| [MATERIAL3_SHAPES.md](MATERIAL3_SHAPES.md) | Shape scale, capsule geometry, MaterialShapes presets, and intentional radius exceptions |
| [docs/ANISEQUEL_2_4.md](docs/ANISEQUEL_2_4.md) | Historical AniSequel 2.4 redesign plan, audit baseline and acceptance criteria |
| [docs/recommendations.md](docs/recommendations.md) | How the recommendation engine scores a title, and what it refuses to do |
| [NOTES.md](NOTES.md) | Why the weird parts are weird. Read a section before changing its screen |
| [BUILDING.md](BUILDING.md) | Prerequisites, tests, signing, CI, version numbers, APK size |
| [UPDATER.md](UPDATER.md) | The update system end to end, and the failures it grew out of |
| [AGENTS.md](AGENTS.md) | The rules. Every one cost something to learn |

Each layer directory carries a short `README.md` of its own - `data/`, `domain/`,
`ui/`, `ui/screens/`, `ui/components/` - stating what belongs there and which
mistakes have already been made in it.

---

## Project layout

```
AniSequel/
├── app/
│   ├── build.gradle.kts           version baseline, R8, packaging
│   └── src/
│       ├── main/
│       │   ├── java/com/anisequel/
│       │   │   ├── data/          network, repositories, backup, update, diagnostics, security
│       │   │   ├── domain/        use cases, tier, recommend, seasonal, motion, color, jokes
│       │   │   └── ui/            screens, components, theme, viewmodel, widget, poster, export
│       │   ├── assets/            changelog.json
│       │   └── res/               widget layouts and XML, adaptive icon, strings
│       └── test/                  409 JVM test classes (there is no androidTest/)
├── gradle/libs.versions.toml      every version, with its reasoning inline
├── update.json                    what the updater reads from the release asset
├── LICENSE                        MIT - use it, keep the notice
└── .github/workflows/
```

The stable `applicationId` is `com.aistudio.anisequel.app`, not `com.anisequel`.
The Kotlin package was renamed away from the Android Studio default, but the
stable application ID is the identity every installed copy answers to and
**cannot** change: editing it makes the next release a different app, and every
existing install rejects it. The same trap as rotating the key. The beta
channel is deliberately a second identity, `com.orintarotsumugi.anisequel.beta`,
selected only by `-PanisequelBeta=true`; the Kotlin namespace remains
`com.anisequel` in both.

Merging the `beta` branch or beta tooling into `main` cannot change the stable
identity: application IDs and labels are selected by the Gradle property, the
stable release workflow explicitly passes `-PanisequelBeta=false`, `beta` is
never added to that workflow's push triggers, and the beta workflow can only
read repository contents and upload its own workflow artifact - it cannot create
a GitHub Release, tag, or `update.json`.

`compileSdk` is 37.1 because the Compose 1.13 line requires it; `targetSdk` stays at
36 until the Android 17 behaviour review is done, and `minSdk` is 31.

---

## Release notes

`app/src/main/assets/changelog.json` is the single source of the app's release
notes. The release-notes card in **Settings > Updates** reads it from inside the
APK; the release workflow reads the same file to write the GitHub release body.
Two consumers, one source, so they cannot drift.

The card shows the newest block rather than the block matching
`BuildConfig.VERSION_NAME`, because the workflow derives the published version at
build time and no file can be written ahead of a number that does not exist yet.
Why that is the safer failure, and what `ChangelogTest` pins:
[NOTES - Release notes](NOTES.md#release-notes).

Adding notes and bumping the version are **one change**, not two -
[AGENTS.md 6](AGENTS.md) makes it mandatory, and
[VersionBaselineTest](BUILDING.md#version-numbers) enforces the three copies.

---

## Release signing

The stable release key is **not in this repository**. It exists only as the
`KEYSTORE_BASE64`, `STORE_PASSWORD` and `KEY_PASSWORD` repository secrets. CI
verifies the APK's signature against the pinned certificate before publishing
it, then generates and publishes `anisequel-universal.apk.sha256` beside the APK.
See [Verify an official release](#verify-an-official-release).

The beta channel has a **separate** signing configuration (`betaRelease`) and a
different key. Its GitHub configuration is `BETA_KEYSTORE_BASE64`,
`BETA_STORE_PASSWORD`, `BETA_KEY_PASSWORD` and `BETA_KEY_ALIAS` secrets plus a
`BETA_SIGNER_SHA256` repository variable; local beta release builds export
`BETA_KEYSTORE_PATH` and those passwords/alias instead. The two configurations
never read each other's variables, both fail closed when their credentials are
missing, and neither ever falls back to debug signing. Generate the beta keystore
once with `keytool -genkeypair`, store its passwords and an offline copy in your
password manager, never commit it, and update `BETA_SIGNER_SHA256` from its
certificate SHA-256. Full commands and backup guidance are in
[BUILDING.md Beta channel](BUILDING.md#beta-channel).

The release keystore and its passwords are never stored in this repository or
printed in build logs. If a local release build says signing credentials are
missing, recover them from your password manager or offline release-keystore
backup and export `KEYSTORE_PATH`, `STORE_PASSWORD` and `KEY_PASSWORD`
(`KEY_ALIAS` is optional and defaults to `upload`). Build `debug` locally if you
only need a test APK. Do not generate a replacement release key.

Rotating that key permanently breaks updates for every existing install: Android
refuses to install over an app signed with a different key, and there is no undo.
For the same reason `applicationId` cannot change - see [Project
layout](#project-layout).

Local signing, the pinned certificate and the full history are in
[BUILDING.md Release signing](BUILDING.md#release-signing).

---

## Continuous integration

Two workflows, kept deliberately separate:

- **Stable** - `.github/workflows/android-release.yml` runs on pushes to `main`
  and `master`, tags, pull requests and manual dispatch. Lint runs as its own
  advisory job while the release job runs the test gate with
  `-PanisequelBeta=false`, builds the stable APK, verifies its stable package ID,
  label and pinned signature, and publishes the release, `update.json` and
  checksum. Pull requests get a throwaway key and a comment telling them where
  the APK is; nothing from a PR is ever published.
- **Beta** - `.github/workflows/android-beta.yml` runs only on pushes to `beta`
  (with manual dispatch restricted to the `beta` branch). It runs the tests and
  builds with `-PanisequelBeta=true` using only the beta secrets, verifies the
  beta package ID, `AniSequel Beta` label, monotonic run-number version code and
  beta signing fingerprint (which must differ from the stable fingerprint), and
  uploads `anisequel-beta-universal.apk` as a workflow artifact. It has read-only
  permissions and no release, tag or manifest publication step.

The diagram, the Robolectric cache and the seven properties that were each a bug
once are in [BUILDING.md Continuous integration](BUILDING.md#continuous-integration).

---

## Contributing

Read [AGENTS.md](AGENTS.md) first - it records the rules this repo learned the
expensive way. The short version:

- Keep files focused, under 900 lines, split by responsibility.
- Never commit to `main`: branch, push the branch, and open a pull request.
- No emoji as UI icons. Pure Compose `ImageVector`; vectors only.
- Look up the docs before adding a dependency, plugin or experimental API, and
  check it against *this* repo's Kotlin, AGP and compileSdk.
- Never commit key material. Never rewrite history to hide it.
- Bump the version in `gradle.properties`, `app/build.gradle.kts` and
  `update.json`, and prepend the matching `changelog.json` block in the same
  change.
- If a bug reached a build, the regression test is the deliverable.
- `./gradlew test` must be green; CI is the final build. Lint is advisory, not
  the gate.

---

## Maintainer

<table>
  <tr>
    <td align="center" width="100%">
      <a href="https://github.com/orintarotsumugi">
        <img src="https://avatars.githubusercontent.com/u/139042138?s=256" width="96" height="96" alt="orintarotsumugi" />
      </a><br />
      <b><a href="https://github.com/orintarotsumugi">orintarotsumugi</a></b><br />
      <sub>Creator and maintainer</sub>
    </td>
  </tr>
</table>

## Contributor

<table>
  <tr>
    <td align="center" width="100%">
      <a href="https://github.com/itsmechinmoy">
        <img src="https://avatars.githubusercontent.com/u/167056923?s=256" width="96" height="96" alt="itsmechinmoy" />
      </a><br />
      <b><a href="https://github.com/itsmechinmoy">itsmechinmoy</a></b><br />
      <sub>Added the Dantotsu Comment DB comment system</sub>
    </td>
  </tr>
</table>

## Helpers

<table>
  <tr>
    <td align="center" width="50%">
      <a href="https://github.com/aayush2622">
        <img src="https://avatars.githubusercontent.com/u/99584765?s=256" width="96" height="96" alt="aayush2622" />
      </a><br />
      <b><a href="https://github.com/aayush2622">aayush2622</a></b><br />
      <sub>Made Dartotsu, and helped with this app</sub>
    </td>
    <td align="center" width="50%">
      <a href="https://github.com/RyanYuuki">
        <img src="https://avatars.githubusercontent.com/u/108048963?s=256" width="96" height="96" alt="RyanYuuki" />
      </a><br />
      <b><a href="https://github.com/RyanYuuki">RyanYuuki</a></b><br />
      <sub>Made AnymeX, which this app's polish is measured against</sub>
    </td>
  </tr>
</table>

---

## License

**MIT** - see [LICENSE](LICENSE).

Use the code, fork it, ship it, or build the app into something of your own,
commercially or not. The one condition is **attribution**: keep the copyright and
licence notice with any copy or substantial portion of the code, and credit the
original author - **Rintarotsumugi**
([github.com/orintarotsumugi](https://github.com/orintarotsumugi)) - wherever this
code, or an app or service built from it, is distributed or published.
