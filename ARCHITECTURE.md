# AniSequel — Architecture

This document explains how AniSequel is organised, how data moves through the app, and where to make changes safely. It is intended for contributors and developers who want to understand the system before extending it.

---

## At a glance

AniSequel is a single-module Android application. Kotlin and Jetpack Compose build the interface; AniList is the source of anime, manga, profile and list data; GitHub Releases provides app updates. The app does not operate a proprietary backend.

The code is grouped by responsibility:

| Area | Responsibility |
| --- | --- |
| ui/ | Screens, reusable Compose components, navigation, themes, ViewModels and widgets |
| domain/ | Business rules independent of Android UI and networking: sequel discovery, filtering, tier-list rules, motion and cover-colour calculations |
| data/ | External I/O, persistence, repositories and API models: AniList GraphQL, AnimeThemes GraphQL for theme songs, DataStore preferences, snapshots and updater |

### Main app flows

1. **Launch:** restore preferences and the AniList session, then load dashboard data within its freshness window.
2. **Discover:** load the viewer list and franchise relationships; domain use cases find missed sequels and apply filters.
3. **Search:** debounce catalogue input before sending AniList GraphQL requests; open a detailed title page from a result.
4. **Settings:** each page writes to its preference store; the same preference instances drive the feature and its preview.
5. **Update:** read the public GitHub release manifest, download the APK, validate it, then hand it to Android's installer.

### Settings map

The hub is an account card followed by three groups of destination rows (four,
four and three), and every row carries its current value where there is one
(theme mode, card style, text scale, refresh interval, whether Ani-chan is on,
the installed build) read from the same preference instances the pages write
through (`SettingsSummaries`).

- **Account (card, not a row):** who is signed in, the session, and the connection
  check as a status chip.
- **Look & layout**
  - *Appearance:* light/dark/system theme, palettes, cover-derived colour, backgrounds and OLED mode.
  - *Interface:* navigation, Home and Library layouts, the card and its parts, gestures and motion. One shelf level; the card preview lives on it.
  - *Type & display:* fonts, saved typefaces, text size and title behaviour, then automatic-or-manual display density. One destination so "make it bigger" has one entrance.
  - *App logo:* a custom in-app logo image and its home-screen shortcut.
- **What it shows**
  - *Library & dashboard:* the live bar preview, then **Navigation** as its one sub-page (both bars and the Search page). The remembered library view and the refresh/arriving cards are drawn on the page itself - they are two cards each, and a sub-page for them cost a tap and a Back for the setting people open Settings to change.
  - *Jokes:* the real toast pill on the shelf, then identity, line style, timing, placement, moments, topics and saved lines.
  - *Seasonal effects:* particle style, density, size, speed and performance limits. Deliberately one scroll - its sliders and its live preview are one control.
  - *Notifications:* inbox read tracking and which activity, media and submission events appear.
- **Device & app**
  - *Device Manager:* display behaviour, app lock, performance limits and cover-cache budget.
  - *Updates:* update checks and release notes.
  - *About & support:* the installed version on the Build row, then build details, authenticity, diagnostics, privacy and support links.

A page with several unrelated subjects and no live preview is a shelf
(`SettingsShelf`, one level deep); a short page stays one scroll. Settings search
indexes destinations and individual controls, and its shelf parts are generated
from the section enums themselves, so a result carries the page and part it must
open.

### Network and caching

AniList uses GraphQL over HTTPS. Identical read-only requests can share an in-flight response through request coalescing; rate-limit and connectivity failures are classified before reaching UI state. Repository caches and snapshots have explicit freshness windows. GitHub update requests use a separate client so AniList authentication headers are not attached to public release assets.

### Build and release

Pull requests can build a review APK without repeating the expensive release shrinking pass. Main-branch and tagged production releases still use the release variant and full shrinking/signing configuration. Version, changelog and updater manifest are maintained together when a release version changes.

---
## 1. System Purpose & Architectural Philosophy

**AniSequel** is a native, offline-resilient Android application built with Kotlin, Jetpack Compose, Coroutines, and Material 3 Expressive UI. The app solves a key problem for anime enthusiasts: identifying unwatched sequels, prequels, OVAs, films, and spin-offs across complex, multi-branch anime franchise relation graphs on [AniList](https://anilist.co).

### Core Philosophy & Operational Invariants

1. **Zero Proprietary Backend**: AniSequel directly interfaces with AniList's public GraphQL API via OAuth2 PKCE or public user queries. There is no middleman backend or database server.
2. **Freshness Over Offline Caching**: Anime lists change constantly as users complete shows or new seasons air. An offline-first database with stale entries produces confident, wrong answers. Consequently, AniSequel uses a dynamic-TTL cache - in memory, and on disk for what a process death would otherwise throw away (`SnapshotStore`) - for fast UI restores, paired with foreground staleness detection (`ListFreshnessWatch`). Nothing is served past its window, even from disk, and the windows are short where the data moves: the list follows the reader's chosen refresh interval and a title's record is reused for a day.
3. **Pure Clean Architecture & Layer Isolation**:
   - `ui/` — Jetpack Compose presentation, Material 3 Expressive UI, and ViewModels.
   - `domain/` — Pure Kotlin business logic across focused subpackages (`usecase`, `recommend`, `tier`, `seasonal`, `motion`, `poster`, and more). Zero Android dependencies (`android.*`).
   - `data/` — Network clients, GraphQL queries, repositories, DataStore preferences, snapshots, backup, diagnostics, security, and the standalone updater.
4. **Standalone Self-Updater**: Operating outside the Google Play Store, the app includes a secure, self-contained update engine that fetches release manifests from GitHub Releases, streams APKs, verifies ZIP magic bytes and SHA-256 certificate signatures, and safely hands off to the Android Package Installer via `FileProvider`.

---

## 2. End-to-End Sequence & Data Flow Diagrams

### Diagram A: OAuth2 PKCE Authentication & Session Restoration

```
User / UI                      AuthViewModel                  AuthRepositoryImpl              AniList API / Web
   │                                │                                 │                               │
   │─── Launch App ────────────────►│                                 │                               │
   │                                │─── restoreSession() ───────────►│                               │
   │                                │                                 ├── Read DataStore Token        │
   │                                │◄── Token Present? ──────────────┤                               │
   │                                │    (AuthUiState.Authenticated)  │                               │
   │                                │                                 │                               │
   │─── Tap "Sign in with AniList"─►│                                 │                               │
   │                                │─── getAuthorizationUrl() ──────►│                               │
   │                                │                                 ├── Generate Code Verifier/Challenge
   │                                │◄── Auth URL + Intent ───────────┤                               │
   │                                │                                 │                               │
   │─── Redirect to Web Browser ────┴─────────────────────────────────┼──────────────────────────────►│
   │                                                                  │                               │
   │◄── Redirect Uri with Auth Code (anisequel://oauth/callback) ─────┴──────────────────────────────┤
   │                                                                                                  │
   │─── Process Auth Code ─────────►│                                                                 │
   │                                │─── exchangeCodeForToken(code) ─────────────────────────────────►│
   │                                │                                                                 │
   │                                │◄── Return Access Token ─────────────────────────────────────────┤
   │                                │                                                                 │
   │                                │─── saveAccessToken(token) ─────►│                               │
   │                                │                                 ├── Persist in DataStore        │
   │                                │◄── Emission Confirmed ──────────┤                               │
   │                                │                                 │                               │
   │   UI updates to Authenticated ◄│                                 │                               │
```

---

### Diagram B: Sequel Traversal & Live Filter Pipeline (`FindMissedSequelsUseCase`)

```
MediaListCollection (Raw AniList User Data)
               │
               ▼
┌─────────────────────────────────────────────────────────────────────────────────┐
│ Phase 1: discover(collection, criteria, includeHidden)                         │
│                                                                                 │
│ 1. Extract activeOrCompletedMediaIds (COMPLETED, WATCHING, PAUSED, DROPPED)      │
│ 2. Extract plannedMediaIds (PLANNING)                                           │
│ 3. Filter for isWatched(status, episodes, progress)                             │
│ 4. Iterate over parentMedia.relations.edges:                                    │
│    ├── Match edge.relationType against filterCriteria.includedRelations         │
│    ├── Skip if sequelId is in activeOrCompletedMediaIds                         │
│    ├── Skip if sequelId is in hiddenMediaIds (unless includeHidden=true)       │
│    └── Map to MissedSequel(parentId, parentTitle, sequelMedia, relationType, ...)│
│ 5. Deduplicate: distinctBy { it.sequelId }                                      │
└────────────────────────────────────────┬────────────────────────────────────────┘
                                         │
                         Returns List<MissedSequel> Candidates
                                         │
                                         ▼
┌─────────────────────────────────────────────────────────────────────────────────┐
│ Phase 2: applyFilters(candidates, criteria, currentYear)                       │
│                                                                                 │
│ Runs in O(N) over candidate list on every search/filter keystroke:             │
│  ├── Text Search: candidate.searchableText.contains(query)                      │
│  ├── Release Status: ALL, FINISHED, RELEASING, NOT_YET_RELEASED                 │
│  ├── Format Filter: TV, MOVIE, OVA, ONA, SPECIAL, etc.                          │
│  └── Year Constraints: sequelReleasedThisYear, parentCompletedThisYear          │
│                                                                                 │
│ Sort Execution (RELEASE_DATE, TITLE_ASC, POPULARITY, SCORE)                     │
└────────────────────────────────────────┬────────────────────────────────────────┘
                                         │
                                         ▼
                        UI Screen Output (Dashboard State)
```

---

### Diagram C: In-App Self-Update & ZIP / Signature Security Flow

```
UpdateController / UI              UpdateManager                     GitHub Asset URL              Package Installer
         │                               │                                 │                               │
         │─── checkForUpdate() ─────────►│                                 │                               │
         │                               │─── Fetch update.json ──────────►│                               │
         │                               │◄── Returns UpdateManifest ──────┤                               │
         │                               │                                 │                               │
         │◄── Available(manifest) ───────┤                                 │                               │
         │                               │                                 │                               │
         │─── Tap "Install" ────────────►│                                 │                               │
         │                               │─── Stream APK to cache ────────►│                               │
         │                               │    (anisequel-<ver>.apk.part)   │                               │
         │                               │                                 │                               │
         │                               │─── 1. Size Guard Check          │                               │
         │                               │─── 2. ZIP Magic Check (PK\x03\x04)│                              │
         │                               │─── 3. SHA-256 Signature Check   │                               │
         │                               │       (vs Pinned 01924c4a...)   │                               │
         │                               │                                 │                               │
         │                               ├── Valid? Rename .part to .apk   │                               │
         │◄── Success(targetFile) ───────┤                                 │                               │
         │                               │                                 │                               │
         │─── Can Request Installs? ─────┼─────────────────────────────────┼───────────────────────────────┤
         │    ├── YES: Open Installer ───┴─────────────────────────────────┴──────────────────────────────►│
         │    └── NO: Open Settings ─────► ACTION_MANAGE_UNKNOWN_APP_SOURCES                               │
         │                                                                 │                               │
         │◄── User grants in Settings, returns to MainActivity (onResume) ─┘                               │
         │                               │                                                                 │
         │─── onAppResumed() ───────────►│                                                                 │
         │                               ├── Read cached downloadedApkFor(manifest)                        │
         │                               └── Launch Installer Intent ─────────────────────────────────────►│
```

---

## 3. Comprehensive Module & Package Structure

```
/ (Workspace Root)
├── ARCHITECTURE.md                          # This architecture specification
├── AGENTS.md                                # Repository rules and constraints for contributors & agents
├── README.md                                # Project overview and build instructions
├── build.gradle.kts                         # Root build file
├── settings.gradle.kts                      # Gradle project settings
├── gradle.properties                        # Environment & baseline version definitions
├── update.json                              # Published release update manifest
├── metadata.json                            # Platform metadata for AI Studio sync
├── gradle/
│   └── libs.versions.toml                   # Version catalog with inline architectural reasoning
└── app/
    ├── build.gradle.kts                     # App-level build configuration (compilation, packaging, R8)
    ├── proguard-rules.pro                   # Moshi / Retrofit keep rules
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml          # Permissions, FileProvider, OAuth intent filter
        │   ├── assets/changelog.json        # Release history and feature logs
        │   ├── res/                         # Adaptive launcher icon (bitmap key art) & XML configs
        │   └── java/com/anisequel/
        │       ├── AniSequelApplication.kt  # Global Application class
        │       ├── MainActivity.kt          # Edge-to-edge Activity entry point
        │       │
        │       ├── data/                    # Data Layer
        │       │   ├── backup/              # Backup archive creation, validation and restore
        │       │   ├── changelog/           # Local changelog repository
        │       │   ├── diagnostics/         # Diagnostic reports and device/app details
        │       │   ├── model/               # Data Transfer Objects (DTOs) & domain-adjacent data models
        │       │   ├── network/             # Retrofit, OkHttp, GraphQL documents, interceptors, coalescer
        │       │   ├── notifications/       # Notification inbox, local alerts and polling preferences
        │       │   ├── repository/          # AniList repository, Auth repo, DataStore preference handlers
        │       │   ├── security/            # App lock and secure storage helpers
        │       │   ├── storage/             # Snapshot and file-storage helpers
        │       │   └── update/              # Self-updater engine and manifest models
        │       │
        │       ├── domain/                  # Domain Layer (Pure Kotlin)
        │       │   ├── card/                # Card design rules and geometry
        │       │   ├── color/               # HCT colour extraction, tonal palettes, dynamic schemes
        │       │   ├── comments/            # Comment, GIF-provider and attachment rules
        │       │   ├── discovery/           # Next Up deck, filters, relaxation and picker
        │       │   ├── franchise/           # Franchise traversal, seasons, watch order and provenance
        │       │   ├── gif/                 # GIF-provider parsing and validation
        │       │   ├── jokes/               # Joke tones, settings and draw models
        │       │   ├── library/             # Library layouts, filtering and entry presentation rules
        │       │   ├── list/                # List entry and activity rules
        │       │   ├── logo/                # Custom logo treatment
        │       │   ├── motion/              # Wave geometry and motion helpers
        │       │   ├── notifications/       # Notification event and inbox rules
        │       │   ├── poster/              # Poster studio types, layout and content resolution
        │       │   ├── profile/             # Profile layout and bio rules
        │       │   ├── recommend/           # Taste profile, similarity and ranking engine
        │       │   ├── seasonal/            # Seasonal particles and settings
        │       │   ├── studio/              # Studio year shelves and derivations
        │       │   ├── tier/                # Tier list model, codec and SVG layout
        │       │   ├── trailer/             # Trailer link resolution
        │       │   ├── ui/                  # Layout enums and UI-facing pure decisions
        │       │   └── usecase/             # Business logic use cases (Sequel traversal, Insights, Calendar)
        │       │
        │       └── ui/                      # Presentation Layer
        │           ├── components/          # Reusable Compose components (cards, detail, expressive, icons, nova, novamarkdown, refresh, seasonal, update)
        │           ├── export/              # Image delivery to gallery/share targets
        │           ├── format/              # Shared text formatting helpers
        │           ├── navigation/          # NavHost, transition animation specs, route graphs
        │           ├── poster/              # Poster studio dialog, renderer, controls and templates
        │           ├── screens/             # Top-level destination screens (dashboard, library, login, nextup, notifications, nova, profile, recommend, settings, studio, tier)
        │           ├── security/            # App-lock presentation
        │           ├── theme/               # Color palettes, Expressive M3 theme setup, typography
        │           ├── viewmodel/           # ViewModels, UI state definitions, lifecycle staleness watchers
        │           └── widget/              # Home-screen widget providers and shared updater
        └── test/                            # Unit & Robolectric test suite
```

---

## 4. Layer Deep Dives

### 4.1 Data Layer Architecture (`data/`)

#### Network Engine (`data/network/`)
AniList exclusively uses GraphQL over HTTP POST. `AniListApiService` defines the Retrofit entry points.

- **`GraphQLQueries.kt`**: Houses raw GraphQL query string constants. Queries request exact media edge shapes (`relations`, `coverImage`, `startDate`, `nextAiringEpisode`, `mediaListEntry`).
- **`AuthInterceptor.kt`**: Dynamically fetches the user token from `AuthRepository` and attaches `Authorization: Bearer <token>`.
- **`RateLimitInterceptor.kt`**: Detects HTTP 429 status codes from AniList's burst limiter, reads the `Retry-After` header, and applies non-blocking Coroutine delay before retrying.
- **`RequestCoalescer.kt`**: A generic thread-safe query deduplicator (`RequestCoalescer<K>`). If 3 UI components trigger an identical read query concurrently, only 1 network request executes; all callers receive the shared `Deferred` result.
- **Operation Safety**: Read queries are coalesced, but mutations (`ADD_TO_PLANNING`) are **never** coalesced (`isReadOnly(request)` enforces `!MUTATION_PATTERN.containsMatchIn(query)`).

#### Caching & Repository Protocol (`data/repository/AniListRepositoryImpl.kt`)
 AniList limits requests to ~30 per minute. `AniListRepositoryImpl` uses a multi-tier caching strategy:

1. **Chunked List Merging (`fetchFullMediaListCollection`)**: AniList paginates large media collections. The repository walks the chunks the server says exist (`hasNextChunk`, up to a `MAX_LIST_CHUNKS = 40` runaway ceiling), merging entries across lists while deduplicating entries.
2. **Dynamic-TTL List Cache (`listCache`)**: Caches `MediaListCollection` per user (`user:<id>` or `userName:<name>`). The staleness window (`listCacheTtlMillis`) is evaluated per lookup from `RefreshIntervalPreferences`.
3. **Bounded Detail Cache (`detailCache`)**: Holds full `MediaNode` structures (synopses, studio information, trailers). Capped at `MAX_DETAIL_CACHE_NODES = 128` to prevent unbounded memory growth during continuous browsing. Entries carry a timestamp and are refused past 24 hours.
4. **Social & Overview Caches**: Dedicated `ConcurrentHashMap` instances for `UserOverview`, `ListActivity`, `Followers`, and `Following` isolate feed items from media list invalidations. The feed caches are session-only; an overview and the follower/following lists follow the list's window.
5. **Disk Snapshots (`SnapshotStore`)**: What used to die with the process - the viewer's own profile (30 minutes), lists and profile overviews (the user's refresh interval), follower/following lists (the same window), and title records and cover batches (24 hours, and the list's window for covers) - is written one JSON file per kind under `cacheDir/anilist_snapshots/`. A read is served with the timestamp it was *written* with, so reading never renews it; an unparseable file, or one written by another release, is a miss rather than an answer. A follow toggle drops the social and overview kinds, so a mutation cannot come back off disk.
6. **Session Isolation**: Calling `clearDetailCache()` purges the in-memory maps *and* deletes the disk snapshots upon sign-out. `AuthViewModel.saveToken` calls it before verifying a pasted token, because `getViewer()` can now answer without a request and must not vouch for a session AniList has already refused.

#### DataStore Preferences (`data/repository/`)
- `AuthRepositoryImpl`: Stores OAuth tokens (`access_token`, `refresh_token`) securely in Jetpack DataStore.
- `ThemePreferences`: Persists theme settings (Dark/Light/System), active palette selection (eleven brand palettes plus Material You and true black), backgrounds, cover-derived colour and display density.
- `RefreshIntervalPreferences`: Stores auto-refresh interval settings (`Always`, `15 min`, `30 min`, `1 hour`, `1 day` (default), `1 week`, `Manual`).
- `HiddenSequelsPreferences`: Persists a set of media IDs explicitly hidden by the user.
- `ArrivingPreferences`: Persists user toggles for showing/hiding upcoming airing entries.
- `PosterPreferences`: The poster studio's two kinds of memory in one file and two keys. `poster_design` is the reader's design - theme, layout, alignment, spacing, text scale, size, element switches - shared by every title; `poster_media_edits` is a map from `namespaceKey` to that one title's rewritten title and synopsis, hidden genres and custom text, so opening the exporter on a second title cannot inherit the first one's words. `saveEdits` is a read-modify-write of the whole map that removes an entry equal to the defaults, and it re-spells the other entries from their *stored* form rather than from the domain type, so saving title A never normalises title B. A document that cannot be decoded opens the studio on its defaults instead of failing the page.
- `PosterTemplatePreferences`: The saved poster designs, newest first, as one JSON document. A template is a design plus the reader's own lines of text - never the title, synopsis or hidden genres, which describe one media item. `save` stamps the id and timestamps, `rename` and `delete` rewrite the document through one `mutate`, and a corrupt document reads as no templates.
- `TierListPreferences`: Persists a *library* of tier lists. Each list is a `TierListDocument` (id, name, tiers, placements, updatedAt) under its own key (`list_<id>_v1`), with an index of ids (`library_ids_v1`) and the last opened id (`last_opened_v1`) beside it. An index rather than enumerating the store's keys, because `Preferences` is unordered; a key per document rather than one blob, so an edit rewrites one list and not the others. `mutate(listId, change)` applies an edit in a single transaction and returns the document as it was *before*, which is what the ViewModel's undo stack stores. `migrateLegacyList()` moves the pre-library `tiers_v1`/`assignment_v1` pair into the library once, and leaves them in place.

---

### 4.2 Domain Layer Architecture (`domain/`)

The domain layer contains zero Android dependencies (`android.*`). It is split by subject (`usecase/`, `recommend/`, `tier/`, `poster/`, `seasonal/`, `motion/`, and others listed in the package tree), with `domain/usecase/` holding the media-list rules below.

#### Core Traversal Engine: `FindMissedSequelsUseCase.kt`
The traversal engine evaluates franchise graphs using a two-stage approach:

1. **`discover()` — $O(|V| + |E|)$ Graph Walk**:
   - Analyzes all entries across active (`COMPLETED`, `WATCHING`, `PAUSED`, `DROPPED`) and `PLANNING` lists.
   - For every completed entry, iterates over relationship edges (`SEQUEL`, `PREQUEL`, `SIDE_STORY`, `SPIN_OFF`, `ALTERNATIVE`, `PARENT`).
   - Skips media that the user already active/completed.
   - Evaluates hidden media preferences and constructs `MissedSequel` candidate models.
   - Optimized string matching: Relation types are checked case-insensitively using `firstOrNull` against target types to prevent string allocation churn.

2. **`applyFilters()` — $O(N)$ Filtering & Sorting**:
   - Executes live search query string matching over pre-calculated `searchQuery` searchable text.
   - Filters candidates by release status (`ALL`, `FINISHED`, `RELEASING`, `NOT_YET_RELEASED`), media format (TV, MOVIE, OVA, etc.), and release year bounds.
   - Applies sorting options: `RELEASE_DATE_DESC`, `RELEASE_DATE_ASC`, `TITLE_ASC`, `POPULARITY`, `SCORE`.

3. **`splitHidden()`**:
   - Partitioning function that splits candidates into visible and hidden lists, allowing users to view and un-hide previously dismissed sequels.

#### Auxiliary Use Cases:
- `FindArrivingEntriesUseCase`: Extracts upcoming airing episodes for sequels of completed shows.
- `BuildListInsightsUseCase` & `BuildListEntryInsightsUseCase`: Computes franchise completion percentages, genre distributions, and watched metrics.
- `BuildActivityCalendarUseCase`: Transforms user list updates into calendar heatmap representations.
- `SaveToPlanningUseCase`: Triggers the AniList GraphQL mutation to add a target sequel directly to the user's Planning list.

---

### 4.3 Presentation Layer & UI Architecture (`ui/`)

#### Jetpack Compose Navigation (`ui/navigation/AppNavigation.kt`)
`AppNavigation` manages application routes with spatial spring transitions:

```kotlin
// Expressive Spatial Spring Transition Tokens
private val RouteSlideSpring: FiniteAnimationSpec<IntOffset> get() =
    when (ExpressiveMotion.speed) {
        MotionStyle.INSTANT -> snap()
        MotionStyle.SMOOTH -> spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
        MotionStyle.CHILL -> spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
    }
```

- **Activity-Scoped ViewModels**: The authenticated `DashboardViewModel` is scoped to the Activity using a token key (`"dashboard_${token}"`). This guarantees state survival during device rotation without re-fetching multi-megabyte media collections.

#### Screen & Component Breakdown
- **`DashboardScreen`**: Primary feed. Features header profile summary, search bar, quick filter chips, stats banner, arriving sequels section, missed sequels list/grid, and bottom sheets (`SequelDetailSheet`, `FilterSortSheet`).
- **`LoginScreen`**: Multi-auth entry point supporting OAuth2 PKCE login, public username scanning, and instant Demo mode.
- **`UserProfileScreen`**: Profile hub containing four tabs on the viewer's own profile: **Home** (identity, bio & pinned favourites), **Activity** (timeline & heatmap), **Stats** (charts & genre breakdown) and **Social** (followers/following), plus a fifth borrowed **List** tab on other profiles when browsing is allowed. The tab bar and the `when` that renders them read one `NavigationDestination` list, so they cannot disagree. The tab row sits under the top bar; the bottom edge belongs to the app's main bar, which is drawn over this screen by `AppNavigation` and carries the Library destination the profile used to have.
- **`SettingsScreen`**: The hub shelf described in the settings map above: account card plus Appearance, Interface, Type & display, App logo, Library & dashboard, Jokes, Seasonal effects, Notifications, Device Manager, Updates and About & support pages, with shelf search and one-level sub-pages.
- **The poster studio** (`ui/poster/`): Opened over the Nova page as a full-screen `Dialog`, not as a route, because it needs the exact `MediaNode` the page is drawing. `PosterExporterDialog` is the screen (top bar, preview, controls panel, template library, export sheet); `PosterExporterViewModel` owns the draft and is the only writer of the two preference stores; `PosterRenderer` + `PosterLayouts` + `PosterBlocks` + `PosterPalette`/`PosterTypography` are the drawing, shared verbatim by the preview and `PosterExportRenderer`'s bitmap; the panel's three tabs live in `PosterDesignControls`, `PosterContentControls` and `PosterOutputControls`; `PosterTemplateLibrary` is the saved designs, `PosterArtworkLoader` reuses Coil, and delivery reuses `ui/export/ImageExportDelivery.kt`. The domain types and the content resolution are in `domain/poster/`; the on-disk shape in `data/model/PosterStoredModels.kt`. [NOTES - The poster studio](NOTES.md#the-poster-studio) records the decisions.
- **`TierListScreen`**: The tier list destination, and the host that chooses between its two screens: `TierLibraryScreen` when no list is open (new list, carry on with the last one, rename, delete) and `TierBoardScreen` when one is. The board's arrangement, geometry and gestures live in `TierBoard.kt`, the long-press drag in `TierBoardDrag.kt` and its pure helpers in `TierBoardLogic.kt`; its chrome is split between `TierBoardChrome.kt` (header, notices, empty states) and `TierBoardToolbar.kt` (undo/export/zoom), with the filter, zoom and export sheets in their own files beside `TierPlacementSheets.kt`. `TierListImageExporter.kt` renders the shareable PNG from `layoutTierList`, the same geometry the screen uses. One route and one piece of state (`opened == null`) decide which screen is up, so the back gesture and the bar's arrow cannot disagree.

---

### 4.4 State Management & ViewModels (`ui/viewmodel/`)

#### `DashboardViewModel` Recompute Pipeline
The dashboard state is managed via a reactive recompute pipeline:

```kotlin
// Simplified Conceptual Flow inside DashboardViewModel
private fun recomputeDashboardState() {
    viewModelScope.launch(Dispatchers.Default) {
        val collection = currentCollection ?: return@launch
        val rawCandidates = findMissedSequelsUseCase.discover(
            collection = collection,
            filterCriteria = filterCriteria.value,
            includeHidden = true
        )
        val (visible, hidden) = findMissedSequelsUseCase.splitHidden(
            candidates = rawCandidates,
            hiddenMediaIds = filterCriteria.value.hiddenMediaIds
        )
        val filteredVisible = findMissedSequelsUseCase.applyFilters(
            candidates = visible,
            filterCriteria = filterCriteria.value
        )
        _uiState.value = DashboardUiState.Success(
            visibleSequels = filteredVisible,
            hiddenSequels = hidden,
            ...
        )
    }
}
```

#### `UserOverviewViewModel` — two publishes, not one

The profile screen is built from two requests: the overview (`GET_USER_OVERVIEW`) and the media
list (`MediaListCollection`, one request per 500 entries, chunk-merged). Only three of the Stats
tab's charts and the Library page read the second, so the two are no longer awaited together:

```kotlin
val overview = overviewDeferred.await().getOrElse { listDeferred.cancel(); … }
_uiState.value = buildState(overview, list = null, isLibraryLoading = true)   // paint now
val list = listDeferred.await().getOrNull()
_uiState.value = buildState(overview, list, isLibraryLoading = false)         // merge
```

`isLibraryLoading` is what makes the early publish safe rather than "zeroes for a moment": an
empty `libraryAnime` is a real answer for an account that tracks nothing, so `ProfileStatsTab`
and `ProfileLibraryTab` read the flag and render `PendingDataNote` instead of a tally. A failed
list fetch still clears the flag - it is an answer, not a wait.

#### `TierListViewModel` — the library, and one write per edit

The tier list is a set of documents rather than one, so the ViewModel exposes the
library, the open list (`opened`), and what the library offers to carry on with
(`recent` — the last one *opened*, falling back to the most recently edited). Every
edit goes through one private `edit(label, change)` helper, which hands the change
to `TierListPreferences.mutate`, and pushes the returned *previous* document onto a
bounded `TierUndoStack`. A change that does not change anything is reported as one
and writes nothing, so a drag that puts a title back where it was cannot reorder
the library by "recently edited".

#### The detail sheet's editor (`ui/components/detail/`)

The sheet's third tab edits the *viewer's own* AniList entry, and it is the only
place in the app that writes to the list outside the two quick-add buttons. Three
decisions hold it together:

- **`EntryEditor` is a parameter, and `null` means the tab does not exist.**
  Every host with a session passes one: `DashboardViewModel` for the dashboard
  (it reloads the dashboard's counts inside `save`/`delete`), and the shared
  `RepositoryEntryEditor` for the Library, the studio page and the profile. Null
  is left to a demo or signed-out session, where there is no session to write
  with. Drawing an editor that cannot save was the alternative, and it is
  indistinguishable from a working one until it silently does nothing. The tab
  always holds the *viewer's* entry for the media, never the profile owner's, so
  opening a stranger's favourites tab offers the reader's own entry for that
  title - which is what makes the sheet identical everywhere it opens.
- **The draft lives in the tab, not the ViewModel.** Nothing outside the tab
  renders an in-progress edit, so hoisting it would make every owner of the sheet
  carry a saving flag and an error string it never reads.
- **One write, on one button.** Every control moves the local draft; only "Save
  changes" sends `SaveMediaListEntry`, and it sends the whole form - see
  `MediaEntryEdit.toSaveVariables` for the arguments that must be *absent* rather
  than null. `save` and `delete` both reload the dashboard, because "Currently
  arriving" and every count on the screen are derived from the list.

#### Foreground Staleness Observer (`ListFreshnessWatch.kt`)
`ListFreshnessWatch` is driven by two triggers that are deliberately not the same
event:
- **The app coming back** — `AppNavigation` (above the `NavHost`, so the lifecycle
owner is the Activity) reads `rememberIsResumed()` and calls
`DashboardViewModel.onForegrounded()`, which evaluates staleness once and arms the
timer. If `lastLoadedTimestamp + intervalMillis` has passed, it triggers a silent
background refresh.
- **The page coming back** — `DashboardScreen` calls `onShown()` from a
`DisposableEffect`, which only arms the timer. A `NavBackStackEntry` resumes every
time the reader returns to its page, so a check placed on it also ran on every
Settings round trip; on the `Always` interval, where a zero-length window is due
the instant it is measured, each of those re-downloaded the whole collection.
  The timer's first wait is "how long until this list is due", so a list that has
  genuinely aged out still refreshes at once.
- Enforces a **5-minute retry floor** after network failures to prevent rapid retry
  loops, applied only to a wait that follows an attempt - a list that is merely
  overdue has failed nothing.

---

## 5. Material 3 Expressive System & Motion Mechanics

AniSequel adopts Material 3 Expressive UI standards (`ui/components/expressive/`). The full token inventory and usage rules live in [MATERIAL3_EXPRESSIVE.md](MATERIAL3_EXPRESSIVE.md); [MATERIAL3_SHAPES.md](MATERIAL3_SHAPES.md) holds the deeper shape and exception reference.

1. **One Shape Scale (`ExpressiveShapes.kt`, `ui/theme/ExpressiveTheme.kt`)**:
   - Ten-step M3 scale: 0 / 4 / 8 / 12 / 16 / 20 / 28 / 32 / 48dp plus `full` (`RoundedCornerShape(percent = 50)`).
   - `ExpressiveTheme` wires all eight `Shapes` slots available in material3 1.5.0; `full` and `none` remain app-owned until the dependency moves.
   - Capsule controls strictly use `percent = 50`. A `RoundedPolygon` is authored on a square perimeter and `toShape()` stretches on variable-aspect bounds, so polygon tokens are reserved for fixed-square decorative artwork.
   - Selection outlines morph through `ExpressiveShapes.morph` with `rememberShapeMorphProgress`; polygon morphs use draw-phase `Morph.writeSilhouette`, never `Modifier.clip`.

2. **Motion Styles and Tokens (`ExpressiveMotion.kt`, `Theme.kt`)**:
   - Six `MotionStyle` values: `INSTANT`, `SMOOTH`, `SNAPPY`, `CHILL` (default), `FLOATY`, and `DREAMY`. `MaterialExpressiveTheme` receives the matching `MotionScheme`, while app-driven animations read the live `ExpressiveMotion.speed` snapshot state.
   - Twenty-four typed tokens cover spatial, effects, color, offset, size, and count transitions, `PressSpatialIn`/`PressSpatialOut`, and the visibility-gated `OrbMorph` loop. Use a named token instead of inline spring literals.
   - `bouncyPress` and `expressiveHoldGesture` in `PressModifiers.kt` provide press physics, hold recognition, haptics, and touch-slop cancellation.

3. **Draw Phase Performance**: All scale, translation, alpha, and shape changes run inside draw phase lambdas (`Modifier.graphicsLayer { ... }`, `drawBehind`). This prevents Compose layout and measure from re-running during active animations and keeps morphs from freezing inside a graphics layer.

4. **Typography (`ui/theme/Type.kt`)**:
   - All fifteen Material 3 roles are built once through `anisequelTypography`, with font scale clamped to 0.75–1.75 and size, line height, and tracking scaled together.
   - Derived styles use `withLeadingFactor` / `asHeroTitle`; do not hardcode call-site `fontSize` values.

5. **Zero-Raster Vector Icon Policy**:
   - All application UI icons are pure Compose `ImageVector` instances (`AppVectorIcons`, `AppCustomVectors`, `AppExtraVectors`).
   - Zero PNG/WEBP/SVG drawables or emojis are used in the application UI, minimizing APK overhead.
   - The launcher is the one exception: its adaptive foreground and monochrome layers are density-specific WebP bitmaps of the supplied key art. They are resolved by the adaptive icon, not legacy `mipmap-*` resources, so every bucket is reachable.

6. **Dynamic Color & Theme Palettes (`ui/theme/`)**:
   - Supports system Material You dynamic colors on Android 12+ (`minSdk = 31`).
   - Offers eleven brand palettes: `AniList`, `Sakura`, `Midnight Neon`, `Golden Hour`, `Cyber Jade`, `Neon Violet`, `Crimson`, `Deep Ocean`, `Matcha`, `Jupiter`, and `Sunset`; Material You and true black are separate appearance options.

---

## 6. App Self-Updater & Security Architecture

### 6.1 Update Manifest Schema (`update.json`)
The updater reads `update.json` published as a GitHub Release asset:

```json
{
  "version": "3.5.8",
  "version_code": 792,
  "release_url": "https://github.com/orintarotsumugi/AniSequel/releases/tag/v3.5.8",
  "download_url": "https://github.com/orintarotsumugi/AniSequel/releases/download/v3.5.8/anisequel-universal.apk",
  "notes": "- First release entry: description..."
}
```

`UpdateManifest` also tolerates optional `size_bytes`, `published_at` and
`min_version_code` fields. Only `version_code` is compared to decide whether an
update is newer.

### 6.2 Security & Download Validation Pipeline (`UpdateManager.kt`)

Before handing a downloaded APK to the package installer, the downloader and
`UpdateManager` enforce:

1. **Declared Size Guard**: `ApkDownloader` bounds the transfer to twice the
   manifest's `size_bytes` (when declared) so a misdirected URL cannot fill
   storage. A body that ends early is treated as an interrupted transfer, not a
   completed file.
2. **ZIP Magic Byte Check**: `UpdateManager` reads the first 4 bytes to confirm
   the ZIP local file header (`0x50 0x4B 0x03 0x04`). HTML error pages or text
   redirects are discarded immediately.
3. **Package Name Verification**: Reads `PackageInfo` from the archive and
   verifies `packageName == context.packageName` when readable.
4. **Signature Verification**:
   ```kotlin
   const val OFFICIAL_SIGNER_SHA256 = "01924c4a7503820489802deb6993e5e030103a1a1a36482ecb54688fa3311f82"
   ```
   Accepts an APK signed by the pinned official release certificate or by the
   currently installed app's certificate/rotation history; debug builds accept
   locally signed APKs. A release build refuses anything it cannot positively
   identify.

### 6.3 Android Installation Handoff (`ui/components/update/UpdateInstallation.kt`)
- Downloads before checking the install permission; the permission is only asked
  for in response to the user requesting an update.
- Generates a secure `content://` URI via `FileProvider` (`xml/update_file_paths.xml`).
- When `REQUEST_INSTALL_PACKAGES` is ungranted, opens Settings through the
  ordered `permissionSettingsRoutes()` ladder (package-scoped, app details, the
  unscoped action, security, Settings home), each with
  `FLAG_ACTIVITY_NEW_TASK`, and shows the brand-aware `InstallPermissionGuide`.
  The grant is observed on `MainActivity.onResume`, never polled.
- Launches `Intent(Intent.ACTION_VIEW)` with `FLAG_GRANT_READ_URI_PERMISSION` and MIME type `application/vnd.android.package-archive`.

---

## 7. Build System, Versioning & CI/CD Pipeline

### 7.1 Triple Source of Truth Versioning
App versions must strictly match across three files:

```
1. gradle.properties          ──► anisequelVersionName / anisequelVersionCode
2. app/build.gradle.kts       ──► BASELINE_VERSION_NAME / BASELINE_VERSION_CODE
3. update.json                 ──► version / version_code
```

*Enforced by `VersionBaselineTest.kt`.*

### 7.2 Gradle & Dependency Pinning Rationale (`gradle/libs.versions.toml`)

- **`compileSdk = 37.1`**, **`targetSdk = 36`**
- **`minSdk = 31`** (Android 12+): Eliminates legacy SDK branch checks.
- **Gradle `9.6.1`**, **AGP `9.4.1`**, **Kotlin `2.4.21`**.
- **`androidx.compose.material3 = 1.5.0`**: Explicitly pinned above Compose BOM (`2026.12.00`), which maps material3 1.5.0 on top of Compose 1.13.1.
  - *Reasoning*: Standard `1.4.0` stable includes M3 Expressive theming but lacks the 1.5 component set (`WavyProgressIndicator`, `LoadingIndicator`, `SplitButton`, the morphing `ButtonGroup`). `1.5.0` is the newest stable release and resolves against Compose 1.12 while working with the Compose 1.13.1 BOM; `1.6.0-alpha03` requires `compileSdk 37.2` and Compose 1.13/1.14 alpha, which do not match this app's `compileSdk 37.1` / Compose 1.13 line.
- **`dex.useLegacyPackaging = true`**: Enforces DEFLATE compression on `classes.dex`, saving ~1.9 MB in final APK size.

### 7.3 Continuous Integration (`.github/workflows/android-release.yml`)

```
Push to main / Tag / PR
  │
  ├── 1. JDK 21 (Temurin) & Gradle 9.6.1 setup
  ├── 2. actionlint workflow validation
  ├── 3. Restore keystore from secrets (KEYSTORE_BASE64, STORE_PASSWORD, KEY_PASSWORD)
  ├── 4. Validate key alias via keytool
  ├── 5. ./gradlew test (THE GATE - Must pass)
  ├── 6. ./gradlew assembleRelease
  ├── 7. Verify APK signature digest via apksigner verify
  └── 8. Publish Release & upload update.json (Branch pushes only)
```

---

## 8. Target Multi-Module Architecture Blueprint (Future Scalability)

To scale compilation speed and team modularity, AniSequel is designed to easily migrate from its single-module structure to the following multi-module layout:

```
                                  ┌───────────────────────┐
                                  │         :app          │
                                  └───────────┬───────────┘
                                              │
                      ┌───────────────────────┼───────────────────────┐
                      ▼                       ▼                       ▼
            ┌──────────────────┐    ┌──────────────────┐    ┌──────────────────┐
            │ :feature:dashboard│    │ :feature:profile │    │ :feature:settings│
            └─────────┬────────┘    └─────────┬────────┘    └─────────┬────────┘
                      │                       │                       │
                      └───────────────────────┼───────────────────────┘
                                              │
                                              ▼
                                    ┌──────────────────┐
                                    │   :core:domain   │
                                    └─────────┬────────┘
                                              │
                                              ▼
                                    ┌──────────────────┐
                                    │    :core:data    │
                                    └─────────┬────────┘
                                              │
                      ┌───────────────────────┴───────────────────────┐
                      ▼                                               ▼
            ┌──────────────────┐                            ┌──────────────────┐
            │   :core:network  │                            │  :core:model     │
            └──────────────────┘                            └──────────────────┘
```

### Module Responsibilities for Target Refactoring:
- **`:core:model`**: Pure data classes (`MediaNode`, `MissedSequel`, `ViewerProfile`). No dependencies.
- **`:core:network`**: Retrofit, OkHttp, GraphQL query definitions, Moshi adapters, interceptors, coalescer.
- **`:core:data`**: Repositories, DataStore preferences, update manager implementation.
- **`:core:domain`**: Pure Kotlin use cases (`FindMissedSequelsUseCase`, `SaveToPlanningUseCase`).
- **`:core:designsystem`**: M3 Expressive theme tokens, colors, shapes, spring motion constants, custom vector icons.
- **`:feature:*`**: Isolated feature modules containing Compose screens and ViewModels.

---

## 9. Test Suite Matrix & Quality Assurance

The codebase includes an extensive JVM unit test suite running on Gradle (`./gradlew test`):

| Test Suite | Coverage & Purpose |
| :--- | :--- |
| `FindMissedSequelsUseCaseTest` | Sequel discovery algorithm, relation edge filters, planning overrides. |
| `FindMissedSequelsUseCaseFilterTest` | Search filtering, format filters, year constraints, sorting algorithms. |
| `RelationGapTest` | Detection of gaps in multi-season franchise relation trees. |
| `MissedSequelCachingTest` | In-memory candidate caching correctness and invalidation logic. |
| `AniListJsonTest` | Moshi GraphQL response JSON deserialization correctness. |
| `AniListErrorMappingTest` | Network error classification (`AniListErrorKind`). |
| `RequestCoalescerTest` | Thread-safe concurrent query deduplication correctness. |
| `RateLimitInterceptorTest` | HTTP 429 backoff header parsing and retry logic. |
| `ListFreshnessWatchTest` | Foreground staleness window, timer execution, failure retry floor. |
| `RefreshIntervalPreferencesTest` | DataStore refresh interval persistence and repository TTL synchronization. |
| `AuthRedirectTest` & `AniListOAuthTest` | OAuth2 PKCE code exchange and callback parsing. |
| `UpdateManifestTest` | GitHub update manifest parsing and version comparison. |
| `VersionBaselineTest` | Tri-file version alignment enforcement (`gradle.properties`, `build.gradle.kts`, `update.json`). |
| `KeystoreIntegrityTest` | Ensures zero keystore secrets/binaries are committed to git repository. |
| `ApkPackagingTest` | Asserts `dex.useLegacyPackaging = true` setting in Gradle config. |
| `ExpressiveShapesTest` | Verifies capsule shape math avoiding stretched polygon distortions. |
| `NovaMarkdownParserTest` / `NovaMarkdownMediaTest` | NovaMarkdown blocks, alignment, inline syntax, images, videos and AniList preview cards, including the AniList-specific ones (`~~~centred~~~`, parenthesised embeds, `===` headings). |
| `UserOverviewLoadOrderTest` | The profile is published before the media list arrives and clears `isLibraryLoading` when it lands - or when it fails. |
| `MediaCoversQueryTest` | The bio cover batch: one request per profile, the variable declarations it needs, and why every alias is resolved through a `Page` rather than the `Media` root field. |
| `MediaEntryEditorTest` | The entry editor's writes: the score scale is not rescaled, volumes read are carried through, and no numeric argument is ever sent as null. |
| `TierListSerialisationTest` | The tier list's on-disk format: tiers, placements, documents, the id index, and the escaping that lets a tier be named with a comma. |
| `TierListPlacementTest` | Where a dropped tile lands, including that the anchor tile is excluded from its own placement search; the live-tier invariant. |
| `TierListDocumentTest` | Library rules: name numbering, id uniqueness, which list is offered to carry on with, and the bounded undo stack. |
| `TierScreenLogicTest` | The board's own decisions: drop targeting, the positional drop, the drop caret, edge auto-scroll, zoom clamping, hit testing and drag emission. |

---

## 10. Rules & Conventions for AI Agents & Developers

When making modifications or adding new features to AniSequel, you **MUST** adhere to the following rules:

1. **File Granularity**: Keep files focused and **under 900 lines**, splitting by responsibility rather than line count. Put modular components in the appropriate sub-packages (`cards/`, `detail/`, `dashboard/`, `profile/`, `settings/`, `expressive/`).
2. **Layer Invariants**: Never add Android framework imports (`android.*`) to `domain/` (including `domain/usecase/`) or core data models.
3. **No Emoji Icons**: All UI icons must be Compose `ImageVector` definitions in `AppVectorIcons.kt`, `AppCustomVectors.kt`, or `AppExtraVectors.kt` (plus `ui/components/icons/` re-exports).
4. **Spring Physics**: Use shared motion tokens in `ExpressiveMotion.kt`. Do not hardcode custom duration-based tween animations.
5. **Draw-Phase Transforms**: Animate UI scales and translations inside `Modifier.graphicsLayer { ... }` or `bouncyPress`.
6. **Triple-Version Sync**: If you bump the app version, update all three version baseline locations (`gradle.properties`, `app/build.gradle.kts`, `update.json`), prepend matching `assets/changelog.json` notes, and run `./gradlew test`.
7. **Verification Gate**: Always run `./gradlew test` (or targeted JVM tests) to verify changes before completing a task.

## Historical note (2.3.4)

Release history lives in [assets/changelog.json](app/src/main/assets/changelog.json) and
the per-feature reasoning in [NOTES.md](NOTES.md). One old entry worth keeping:

- **Info page action row is status-aware.** `DetailActionState` carries the
  viewer's existing list status; a title tracked under a status the quick-add
  control does not represent renders a disabled status badge instead of silently
  moving it back to Planning.
- **Downloadable poster.** `InfoExtrasCard` saves the best available artwork to
  `Pictures/AniSequel` via `saveCoverToGallery` with saving/saved feedback.

## Package inventory (current)

Top-level packages under `com.anisequel`:

- `data/` — network (Retrofit/GraphQL), repositories, models, snapshots, backup, changelog, diagnostics, notifications, security, storage, update.
- `domain/` — pure Kotlin use cases, card design, colour, comments, discovery, franchise, GIF, jokes, library, list, logo, motion, notifications, poster, profile, recommend, seasonal, studio, tier, trailer, UI decisions.
- `ui/` — Compose screens, components, export, format, navigation, poster studio, security, theme, viewmodels, widgets.

Subpackages:

- `data/backup`, `data/changelog`, `data/diagnostics`, `data/model`, `data/network`, `data/notifications`, `data/repository`, `data/security`, `data/storage`, `data/update`.
- `domain/card`, `domain/color`, `domain/comments`, `domain/discovery`, `domain/franchise`, `domain/gif`, `domain/jokes`, `domain/library`, `domain/list`, `domain/logo`, `domain/motion`, `domain/notifications`, `domain/poster`, `domain/profile`, `domain/recommend`, `domain/seasonal`, `domain/studio`, `domain/tier`, `domain/trailer`, `domain/ui`, `domain/usecase`.
- `ui/components` (+ cards, detail, detail/info, expressive, icons, nova, novamarkdown, refresh, seasonal, update), `ui/export`, `ui/format`, `ui/navigation`, `ui/poster`, `ui/screens` (+ dashboard, library, login, nextup, notifications, nova, profile, recommend, settings, studio, tier), `ui/security`, `ui/theme`, `ui/viewmodel`, `ui/widget`.
