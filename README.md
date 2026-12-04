# AniSequel

[![DeepWiki](https://img.shields.io/badge/DeepWiki-Architecture%20guide-5B5BD6)](https://deepwiki.com/orintarotsumugi/AniSequel)

**Find the next chapter of your anime journey.** AniSequel connects to AniList,
looks at the anime and manga you've watched or read, follows each title's franchise
relationships, and finds sequels, prequels, films, OVAs and spin-offs you may have
missed. Browse recommendations, explore detailed title pages, manage your list,
build tier boards and keep your AniList activity in sync - all in one Android app.

<br>

![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20Expressive-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-12%2B%20(API%2031)-3DDC84?logo=android&logoColor=white)
![Tests](https://img.shields.io/badge/tests-197%20JVM%20classes-6E56CF)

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

- **Franchise traversal, not title matching.** A show's `relations` graph is
  walked in both directions, so renamed continuations, films and side stories are
  found even when the title gives nothing away.
- **A dashboard of what is due.** Missed sequels, what is arriving (one row by
  default, or the **Airing now** and **Upcoming** groups in Settings), recent
  activity, lists and stats - plus a **Schedule** page for what airs next.
- **A catalogue you can browse.** Word-by-word search with a debounce and a stale
  response guard, result cards that report type, format, score and year, and any
  full card opening its in-app title page.
- **Filters that narrow without lying.** Relation type, status, genre (collapsible),
  score and episode floors, a name search, a status/genre/studio sheet for the
  tier pool, and hidden titles with undo.
- **Your profile, or anybody's.** Scan a public AniList username without signing
  in. Read-only, and the UI says so before a write can fail.

### Read a title completely

- **One page per title**: synopsis, categories, themes, cast, crew, studios,
  openings and endings, the rest of the franchise, friends' progress, and an entry
  editor on a second capsule.
- **Studios and people are destinations too.** Every credit opens the studio's
  filmography; every face opens the character, staff or voice-actor sheet.
- **Long titles scroll** instead of being cut, on cards, captions and activity rows.

### Keep your list

- **Home, Library, Search, Tiers, Profile.** One shared bottom bar - lifted from a
  slider with a live preview - holding a hold-to-swipe gesture. Search and Tiers
  are opt-in for the bar and also reachable from the top bar and the Library trophy.
- **One-tap Planning.** OAuth against your own AniList account. Tap to plan, hold
  or swipe to start watching, from any recommendation or title page - and a title
  already on a list shows its status instead, because AniList's add mutation
  overwrites the entry.
- **A tier list you build your own way.** Rows are yours to rename, recolour,
  add, remove and reorder - the S/A/B/C/D/F template is a default, not a cage -
  and each row carries an editable AniList score band, so one tap seeds the
  whole board from your own scores. Anime and manga rank on separate shelves,
  because AniList numbers them independently and id 1 is both *Cowboy Bebop*
  and *Monster*.
- **Ranking is physical.** A tray of your unranked titles sits under the board;
  dragging a poster names a row *and* a position, with a caret marking the seam
  it lands on and edge-scroll reaching past the screen - and dropping it back on
  the tray un-ranks it. Sheets do the same job one-handed, word search and
  status/genre/studio filters narrow the pool, every edit undoes and redoes, and
  a lock turns the board into read-only browsing that still scrolls and zooms.
- **Zoom and share the board.** Pinch it from 35% to 200%, choose whether
  captions sit under or on the covers, and export one full-board PNG at up to
  4K - rendered from the same layout the screen drew, not a screenshot of the
  viewport, with the heading's own show/size/font controls and a lossless SVG
  renderer behind it. The lists save as local projects in a library that offers
  to resume the last one you opened.
- **Stats and social.** Score distribution, heatmaps, weekly charts, favourites,
  followers, and a comment thread you can quote, attach photos to, and search GIFs
  in - with an inbox you can reply from or dismiss a row out of, and what arrived
  since you last read marked as new. A local-first notification centre collects
  likes, replies, mentions, follows, airing episodes, media changes, submissions
  and messages, with its own read mark on this device. Optional background alerts
  can wake the phone for new events; they are off until enabled, and they are a
  periodic AniList check rather than instant push.

### Make it yours

- **Nova or Classic, chosen by looking at it.** First-run setup picks the layout,
  theme, motion feel, joke frequency and top-bar shortcuts from previews drawn by
  the same cells the app uses - and every one of them stays in Settings.
- **Material 3 Expressive throughout** - spring physics, expressive shapes, a
  blurred key visual behind every title, and a theme that can follow the cover you
  are looking at.
- **Five motion styles**, each with its own glyph and a preview that travels and
  presses; type size (75-175%) and an imported font of your own, or a Google Font
  you downloaded once and can pick again from the list of stored families; five palettes,
  Material You, true black, and background canvases.
- **Ani-chan**, the joke pill: name, stamp, compact mode, five tones (dark
  included), opt-in moments for app open, tab change and refresh, and optional
  typewriter / word-by-word / fade-up reveals - all off unless asked for.
- **A seasonal sky you can pace**: spring sakura and clover, summer dandelion,
  autumn maple, oak and ginkgo, winter snow - with density, size, speed and a
  quality tier decided per phone.
- **Device management.** What this screen runs at and can be set to, and how much
  disk the cover art may take - 256 MB up to 5 GB.
- **Full screen on request**, cutout-safe, with the bars one edge-swipe away.
- **Four home-screen widgets**, a resumable updater with signature checks, and a
  crash-report flow that is off until you turn it on.

### Deliberate non-goals

No offline-first database (a stale list gives confidently wrong answers) and no
push backend: there is no Firebase, no server and no instant delivery, because
AniList offers this app no event stream. The in-app notification centre still
refreshes when it is opened or pulled. Separately, background alerts are an
**opt-in** WorkManager job that asks AniList for new events on a schedule (30
minutes by default, 15 at the fastest) and posts real Android notifications; it
is cancelled on sign-out and when the switch is off. More, with reasoning, in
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

---

## Build it

JDK 21, Android SDK 37, Gradle comes with the wrapper.

```bash
./gradlew test              # JVM unit tests - the real gate
./gradlew assembleDebug     # debug APK
./gradlew assembleRelease   # signed release APK
```

`assembleRelease` falls back to the debug keystore when no release key is
configured, so it always produces something installable - but read
[Release signing](#release-signing) before you trust that output.

Prerequisites, pinned dependency versions and the reason for each pin live in
[BUILDING.md Prerequisites](BUILDING.md#prerequisites).

---

## How it works

```
ui/          Compose screens + ViewModels, widgets         (presentation)
domain/      use cases, tier list, profile layout, motion  (pure Kotlin, no Android)
data/        Retrofit + GraphQL, repositories, snapshots, updater
```

- **Three layers, one rule.** `ui/` is Compose screens plus `StateFlow` and
  ViewModels; the one place it is not Compose is `ui/widget/`, which the launcher
  inflates in its own process. `domain/` is pure Kotlin - the use cases
  (`FindMissedSequelsUseCase`, `FindArrivingEntriesUseCase`,
  `BuildListInsightsUseCase`, ...), the tier list, the profile layout rules and
  the motion geometry - with no Android imports. `data/` is Retrofit, Moshi,
  OkHttp, `AniListApiService` with its query strings in `GraphQLQueries.kt`,
  `AuthRepository` and the OAuth token in DataStore, and `SnapshotStore`.
- **One backend, and it is AniList's.** No AniSequel server. AniList speaks only
  GraphQL, so every "endpoint" is a POST to `/graphql` with a query string body.
  `AuthInterceptor` adds the OAuth token; `RateLimitInterceptor` absorbs AniList's
  burst limiter; `RequestCoalescer` collapses identical in-flight queries. The
  update manifest gets its own `OkHttpClient`, so the AniList interceptor can
  never attach a bearer token to a public file.
- **The list is expensive and goes stale.** One `MediaListCollection` is the
  biggest request the app makes against an API of roughly thirty a minute. The
  repository reuses it for the interval chosen in Settings, and
  `ListFreshnessWatch` re-checks on every resume and every return to the
  dashboard - never in the background, because WorkManager cannot run that often
  and would burn the request budget on a list nobody is reading.
- **Closing the app does not throw the list away.** `SnapshotStore` keeps one
  atomic JSON file per kind, with the window that kind deserves: thirty minutes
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
| [docs/ANISEQUEL_2_4.md](docs/ANISEQUEL_2_4.md) | AniSequel 2.4 redesign direction, audit baseline and acceptance criteria |
| [NOTES.md](NOTES.md) | Why the weird parts are weird. Read a section before changing its screen |
| [BUILDING.md](BUILDING.md) | Prerequisites, tests, signing, CI, version numbers, APK size |
| [UPDATER.md](UPDATER.md) | The update system end to end, and the failures it grew out of |
| [AGENTS.md](AGENTS.md) | The rules. Every one cost something to learn |
| [TO-DO.md](TO-DO.md) | Known improvements, each with the reason it was left |
| [IMPROVEMENTS-NEEDS-TO-BE-DONE.md](IMPROVEMENTS-NEEDS-TO-BE-DONE.md) | A feature-by-feature comparison against AniSync, with a roadmap |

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
│       │   │   ├── data/          network, repository, update, changelog
│       │   │   ├── domain/        use cases, tier, profile layout, motion, color
│       │   │   └── ui/            screens, components, theme, viewmodel, widget
│       │   ├── assets/            changelog.json
│       │   └── res/               the widget XML, adaptive icon, strings
│       └── test/                  197 JVM test classes (there is no androidTest/)
├── gradle/libs.versions.toml      every version, with its reasoning inline
├── update.json                    what the updater reads from the release asset
├── LICENSE                        MIT - use it, keep the notice
└── .github/workflows/
```

`applicationId` is `com.aistudio.anisequel.app`, not `com.anisequel`. The Kotlin
package was renamed away from the Android Studio default, but the application ID
is the identity every installed copy answers to and **cannot** change: editing it
makes the next release a different app, and every existing install rejects it.
The same trap as rotating the key.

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

The release key is **not in this repository**. It exists only as the
`KEYSTORE_BASE64`, `STORE_PASSWORD` and `KEY_PASSWORD` repository secrets, and CI
verifies the APK's signature before publishing it.

Rotating that key permanently breaks updates for every existing install: Android
refuses to install over an app signed with a different key, and there is no undo.
For the same reason `applicationId` cannot change - see [Project
layout](#project-layout).

Local signing, the pinned certificate and the full history are in
[BUILDING.md Release signing](BUILDING.md#release-signing).

---

## Continuous integration

One workflow, `.github/workflows/android-release.yml`, on push, tags, pull
requests and manual dispatch. Lint runs as its own advisory job while the release
job runs the test gate, builds the APK, verifies its signature and publishes the
release and `update.json`. Pull requests get a throwaway key and a comment telling
them where the APK is; nothing from a PR is ever published.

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
