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

- **Franchise traversal, not title matching.** A show's `relations` graph is
  walked in both directions, so renamed continuations, films and side stories are
  found even when the title gives nothing away.
- **A home that says what is due.** Continue Watching, Currently arriving (one
  strip by default, or separate **Airing now** and **Upcoming** groups), the
  Missed Sequels feed and Made for You - the shelves reorder by drag, Continue
  Watching and Made for You switch off, and each shelf has its own card style. A
  **Schedule** page lists what airs next from your list.
- **An "Other Features" hub** for everything that is not a feed: Schedule, Tier
  Lists, Recommendations, the Library, your Profile and Settings, in one grid.
- **A Continue Watching rail you can style.** Poster, Inside, Wave, Cinema or
  Split cards, chosen from **Interface > Continue Watching rail** with a live
  preview drawn from your own list; hiding the rail keeps the style for when you
  show it again.
- **A catalogue you can browse.** Word-by-word search with a debounce and a stale
  response guard, separate anime and manga halves, result cards that report type,
  format, score and year, and any full card opening its in-app title page.
- **AniList links open inside the app.** Anime, manga, character, staff, studio
  and user links in profile bios, comments, activity posts and other Markdown open
  their in-app pages; non-AniList links keep the external-open and copy fallback.
- **Filters that narrow without lying.** Relation type, status, genre (collapsible),
  score and episode floors, a name search, a status/genre/studio sheet for the
  tier pool, and hidden titles with undo.
- **Your profile, or anybody's.** Scan a public AniList username without signing
  in. Read-only, and the UI says so before a write can fail.

### Read a title completely

- **One page per title, in either layout** - Nova or Classic - with synopsis,
  categories, themes, cast, crew, studios, openings and endings, where to watch,
  external links, the rest of the franchise, friends' progress, AniList's own
  recommendations, the trailer and the theme songs.
- **The trailer opens on YouTube** - the card and the Extras row hand the video to
  the YouTube app (or a browser), and search Google when AniList has no YouTube
  trailer for the title, instead of playing it in a WebView the app has to keep
  working.
- **Theme songs from AnimeThemes.moe** - OP/ED lists with the artist and an audio
  track, cached locally so replay and seek do not refetch the CDN, and a Material
  3 Expressive player with a wavy seek track, Video/Audio switch, cover-derived
  palette and fullscreen only when you ask for it. Save a track to your phone when
  you want to keep one.
- **Progress and status are editable where you see them.** A My Entry card under
  the hero carries a status picker, a step down, a step up and the actual count it
  writes - `7 watched`, `9 / 12 watched`, `15 read`, `15 / 30 chapters read`.
  A title whose total AniList has not announced steps one unit at a time and says
  why there is no denominator instead of printing `7 / 0`; a manga keeps its
  volume progress; the full editor is one tap away.
- **Estimated time watched.** Watched episodes times the episode runtime, drawn
  under the stats strip as `24m`, `1h`, `2h 41m` or `28h 15m`. It follows a
  quick edit immediately, and hides when the runtime, the progress or a known
  positive episode count is missing - and on manga, which has no runtime.
- **A live next-episode countdown.** For scheduled airing anime, the Info stats
  card carries a second-precision countdown with a centred wavy progress bar
  tracking the current release interval; finished and cancelled titles do not
  keep stale timers. The Details editor chooses Wave, Simple bar or Rocket
  progress styles with a live preview, and the top bar copies the AniList link.
- **Studios and people are destinations too.** Every credit opens the studio's
  filmography; every face opens the character, staff or voice-actor sheet.
- **Comments from the Dantotsu Comment DB** on a title, beside AniList's own
  activity: quote, attach a photo, search GIFs, and reply from the thread.
- **Long titles scroll** instead of being cut, on cards, captions and activity rows.
- **Cover flights follow the design you chose.** Opening a title grows its poster
  out of the card you pressed - from the card's own corner radius and proportions
  to the title page's hero - and every poster that opens a title (recommendations,
  franchise seasons, watch order, person credits, studio filmography) flies from
  where it was tapped. The full-screen artwork viewer starts at the hero poster's
  corner and lands square on its pager frame.
- **Poster Studio.** Design a shareable poster from a title's cover: templates,
  custom sizes and shapes, title and tagline, score and episode styling, accent
  colours, Original, Dark, Light and Pure Black tones, Solid, Gradient and
  Vignette backgrounds with a strength slider, custom paper swatches, and an
  export at 1080, 2160 or 3840 pixels wide - rendered from the same composition
  the preview draws, not a screenshot of the screen.

### Keep your list

- **Home, Library, Search, Tiers, Profile.** One shared bottom bar with a
  hold-and-swipe gesture. Search ships on by default (the anime, manga, tab and
  top-bar shortcuts are separately switchable), while Tiers is opt-in for the
  bar; both are also reachable from the top bar, the Other Features hub, and the
  Library page.
- **Eleven library layouts.** Poster grid, compact grid, list, grouped, table,
  cover wall, big cards, shelf, mosaic, grouped covers and spotlight - with the
  progress style, poster source (AniList or BetterPosters rendered posters) and
  caption options chosen from the same page.
- **One-tap Planning.** OAuth against your own AniList account. Tap to plan, hold
  or swipe to start watching, from any recommendation or title page - and a title
  already on a list shows its status instead, because AniList's add mutation
  overwrites the entry.
- **Ratings on the account's own scale.** A personal score prints its real
  denominator - `8/10`, `80/100`, `8.5/10`, `4/5`, `2/3` - on the grid, the
  list and table rows, borrowed profiles and the Settings preview. Only the
  community average keeps its percent sign, because it is the only number there
  that is a percentage.
- **Your AniList account settings, editable in the app.** The AniList account
  page writes your server-side preferences - adult content and search visibility,
  title and staff-name languages, scoring format, list row order, airing
  notifications, message restrictions, activity merge timing, which list statuses
  create activity, and profile colour - and adds one-tap shortcuts to your AniList
  profile, anime list and manga list.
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
  captions sit under or on the covers, and export one full-board PNG or SVG at
  1080, 2160 or 3840 pixels wide - rendered from the same layout the screen drew,
  not a screenshot of the viewport. Export tones are Original, Dark, Light and
  Pure Black with Solid, Gradient or Vignette backgrounds and a strength slider,
  alongside the heading's own show/size/font controls. The export is shared or
  written to `Pictures/AniSequel`. Lists save as local projects in a library that
  offers to resume the last one you opened.
- **Stats and social.** Score distribution, heatmaps, weekly charts, favourites,
  followers, and a comment thread you can quote, attach photos to, and search GIFs
  in - with an inbox you can reply from or dismiss a row out of, and what arrived
  since you last read marked as new. A local-first notification centre collects
  likes, replies, mentions, follows, airing episodes, media changes, submissions
  and messages, with its own read mark on this device.
- **Background alerts are opt-in polling**, not push: a periodic WorkManager job
  (30 minutes by default, anything from 15 minutes to a day) asks AniList for new
  events and posts real Android notifications. It is cancelled on sign-out and
  when the switch is off, and Android may delay a run past its interval.
- **Notifications that take you to the right place.** Tapping an activity alert
  opens the post or its place in the feed, notification inbox rows carry category
  capsules and a full NEW badge, and background alerts offer a confirmed history
  reset plus a warning when every category is off. Permission hand-offs finish
  enabling alerts when you return from Android Settings.

### Look back and share

- **Activity Wrap-Up for any period.** Choose a month, a year or all time from a
  large period card and get a Material 3 Expressive recap that merges anime and
  manga: completed titles, episodes and chapters, top genres, formats and
  statuses, score distribution, lifetime highlights, top tags, release eras,
  favourite studios, voice actors, staff, countries, list start years, a weekday
  and monthly rhythm, and an activity timeline. Every card explains what it shows.
- **A Wrap-Up export studio.** Turn the recap into a share image in Neon Grid,
  Gilded, Manga Ink, Forest or the original template with Dark, Light or Pure
  Black tones, Motif, Gradient, Solid or Clear backgrounds, optional custom
  background/accent/text colours, per-row cover toggles, section reordering and
  header/hero/footer visibility. Choose 1080p or 4K output, preview the real
  AniList covers before saving, and keep every export choice for the next run.

### Make it yours

- **Nova or Classic, chosen by looking at it.** First-run setup walks through
  display size, poster source, theme, retained cover colour, motion, Ani-chan,
  refresh and the two bar shortcuts - each from a live preview drawn by the same
  cells the app uses - and every answer stays in Settings.
- **Material 3 Expressive throughout** - spring physics, expressive shapes, a
  blurred key visual behind every title, and a theme that can carry the cover you
  are looking at into the page and, at the strength you pick, into the app.
- **Six motion styles with a full Motion studio.** Instant, Smooth, Snappy, Chill
  (the default), Floaty and Dreamy, each with a comet-flight sample. **Settings >
  Motion studio** puts the real cover flight under a live preview with Arc,
  S-Bend, Straight, Floaty, Springy and Paper closing presets, per-open variation,
  curve sliders, shadow, trail, edge blur, corner glow and fold depth controls,
  page transition styles with open and close speeds, and global spring stiffness
  and bounce. The live preview can use your own first cover, scrub the flight
  frame by frame and replay transitions from a miniature Settings scene.
- **Typography and colour.** Type size from 75% to 175% in five-percent steps, a
  font you imported or a Google Font downloaded once; eleven palettes beside
  Material You and true black, and a choice of screen backdrop.
- **Ani-chan**, the joke pill: name, stamp, compact mode, five tones (Feelings,
  Backlog, Craft, Dark, and Ani-chan & the app), opt-in moments for app open, tab
  change, list adds and search, optional typewriter / word-by-word / fade-up
  reveals, and an opt-in golden pool with harsh or rude lines, a Rare /
  Occasional / Frequent rate and a shuffle bag so a line does not repeat twice in
  a row - all off unless asked for.
- **Choose the app icon and logo.** Four built-in launcher icons - Classic, Ink,
  Paper and Blue - switch through Android activity aliases, while a custom picture
  becomes the in-app logo and home-screen shortcut image without replacing the
  launcher icon.
- **A quieter top bar and searchable Settings.** Hide the app mark or the app name
  and handle separately from the shortcut switches, and search Settings by name
  or keyword across every page.
- **A seasonal sky you can pace**: spring sakura and clover, summer dandelion,
  autumn maple, oak and ginkgo, winter snow - with density, size, speed, a
  frame-rate ceiling and a quality tier decided per phone.
- **Device management.** What this screen runs at and can be set to, an app lock,
  and how much disk the cover art may take - 256 MB, 512 MB, 1 GB or 5 GB, with
  the used size shown and a one-tap clear.
- **Full screen on request**, cutout-safe, with the bars one edge-swipe away.
- **Backup and restore** with the scope you choose - settings and lists, the
  offline snapshots, and the re-downloadable cover cache are separable - into one
  archive that is validated before it touches app storage.
- **Four home-screen widgets**, a resumable updater with signature checks, and a
  crash-report flow that is off until you turn it on.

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
./gradlew test              # JVM unit tests - the real gate
./gradlew assembleDebug     # debug APK
./gradlew assembleRelease   # signed release APK
```

`assembleDebug` needs no release secrets. `assembleRelease` requires the release
keystore and passwords described under [Release signing](#release-signing); it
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

`applicationId` is `com.aistudio.anisequel.app`, not `com.anisequel`. The Kotlin
package was renamed away from the Android Studio default, but the application ID
is the identity every installed copy answers to and **cannot** change: editing it
makes the next release a different app, and every existing install rejects it.
The same trap as rotating the key.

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

The release key is **not in this repository**. It exists only as the
`KEYSTORE_BASE64`, `STORE_PASSWORD` and `KEY_PASSWORD` repository secrets. CI
verifies the APK's signature against the pinned certificate before publishing
it, then generates and publishes `anisequel-universal.apk.sha256` beside the APK.
See [Verify an official release](#verify-an-official-release).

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
