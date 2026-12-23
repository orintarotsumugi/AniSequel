# Third-party notices

## Dantotsu

Parts of the image-picking, image-upload and GIF handling code are adapted from
[Dantotsu](https://github.com/itsmechinmoy/Dantotsu) by
[itsmechinmoy](https://github.com/itsmechinmoy) — an amazing app.

Dantotsu is licensed under the **Unabandon Public License (UPL)**, which
incorporates and extends the GNU General Public License Version 3 (GPLv3). The
adapted files are distributed under those terms; the repository's root MIT
license applies to the project's own code.

Upstream license:
<https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md>

Upstream references used for the adapted files include
`LocalMediaUploader.kt`, `CommentsFragment.kt`, `AniMarkdown.kt`,
`TextUtils.kt`, `connections/anilist/anilistGraphql.kt`,
`connections/anilist/AnilistQueries.kt`, `profile/ProfileActivity.kt`,
`profile/StatsFragment.kt`, `profile/StatsViewModel.kt`, `profile/StatCharts.kt`,
`ImageUtils.kt` and `ui/components/Components.kt` in Dantotsu's
`app/src/main/java/ani/dantotsu/` tree.

### Adapted files and changes

| File | Changes from Dantotsu |
| --- | --- |
| `app/src/main/java/com/anisequel/domain/usecase/MediaAttachment.kt` | Extracted image sniffing and attachment limits from `LocalMediaUploader` into a pure policy; raised the still-image limit to 60 MB while keeping the animated limit at 20 MB; added AVIF/BMP/APNG signatures, signature-specific length checks, `hevx`/`heif` HEIF brands, HEIC/HEIF recode rules, declared-type fallback and AniList embed/framing helpers. Adopted the `![image](url)` and `![gif](url)` markdown image shapes from `CommentsFragment.kt` for unsized embeds, while keeping `img<width>(url)` for sized embeds and recognising both spellings when restyling. |
| `app/src/main/java/com/anisequel/data/repository/PickedImageReader.kt` | Split picked-file reading out of `LocalMediaUploader`; kept the `ContentResolver` lookup and capped streaming copy; kept `ImageDecoder` HEIC/HEIF-to-JPEG recoding; added declared HEIC/HEIF fallback and checked the recoded JPEG against `MediaAttachment` policy. |
| `app/src/main/java/com/anisequel/data/network/ImageUploader.kt` | Split the upload chain out of `LocalMediaUploader` into an injectable `ImageUploader`; moved host calls and picked-image reading to separate files; made the host list, clock and cooldown injectable for tests; retained the catbox → imgbb → pomf order and per-host cooldown. |
| `app/src/main/java/com/anisequel/data/network/CatboxApi.kt` | Extracted `uploadToCatbox` into an `ImageHost` with an injectable `OkHttpClient`; kept the multipart fields and exact `files.catbox.moe` HTTPS result check; added cancellation-safe callbacks and expanded reader-facing failure handling. |
| `app/src/main/java/com/anisequel/data/network/ImgbbApi.kt` | Extracted imgbb upload into an `ImageHost`; kept the homepage `auth_token` lookup, session cookie jar and multipart fields; moved response parsing from `JSONObject` to Moshi while keeping the `i.ibb.co` HTTPS result check. |
| `app/src/main/java/com/anisequel/data/network/PomfApi.kt` | Extracted pomf upload into an `ImageHost`; kept the `files[]` multipart field and `.lain.la` HTTPS result check; moved response parsing from `JSONObject` to Moshi and marked the host's images as not showing on AniList. |
| `app/src/main/java/com/anisequel/data/network/GifMediaPolicy.kt` | Generalized Dantotsu's KLIPY picker handling into a shared policy for six GIF providers; added per-provider media/API host tables and URL rules that reject non-HTTPS, credentialed, non-default-port, root-relative, still-image and off-host redirect URLs; added `GifMediaSafetyInterceptor`. |
| `app/src/main/java/com/anisequel/data/network/KlipyMediaPolicy.kt` | Split KLIPY host/API validation out of the shared policy; retained the documented static hosts and HTTPS-only checks; added redirect refusal, credential-safe diagnostics, typed failures and animated-only media paths. |
| `app/src/main/java/com/anisequel/data/network/GifProviders.kt` | Expanded Dantotsu's single KLIPY picker client into typed clients for KLIPY, Safebooru, nekos.best, Gifukai, GIPHY and Tenor; moved KLIPY to the documented v1 keyed endpoint with Moshi models; added pagination, rendition selection, redirect refusal and provider-specific error handling. |
| `app/src/main/java/com/anisequel/data/network/GraphQLQueries.kt` | Adopted field selections in `GET_USER_OVERVIEW`: the `htmlVersion: 2` argument for `about(asHtml: true, htmlVersion: 2)` from Dantotsu's `userInformation()` query in `ani/dantotsu/connections/anilist/anilistGraphql.kt`; `options { profileColor }` from `getUserProfile()` in `ani/dantotsu/connections/anilist/AnilistQueries.kt`; and the `statistics.anime`/`statistics.manga` selection from `getUserStatistics()` in the same file (statuses, scores, lengths, start years, countries, genres, tags, voice actors, staff, studios and per-row `minutesWatched`/`chaptersRead`) for the Stats tab. The Stats redesign added `image { large }` to the voice-actor and staff nodes for avatars; studios keep `id`/`name` because AniList exposes no studio logo there. AniSequel deliberately omits Dantotsu's `mediaIds`/`characterIds`, keeps its own query document shape (including `stats`, because `activityHistory` has no replacement), and keeps the Markdown fallback and display parsing. |
| `app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaMarkdownElements.kt` | The raw `~!{label}…!~` spoiler marker regex and optional-label split (`NOVA_RAW_SPOILER_MARKERS`, `splitNovaRawSpoilerContent()`) follow `RAW_SPOILER_REGEX` and `convertRawSpoilersToHtml()` in `AniMarkdown.kt`; labels are validated through AniSequel's `sanitizeNovaSpoilerLabel` instead of being escaped into an HTML attribute, and the block spoiler path reuses the split. The rest of the file is AniSequel's. |
| `app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaMarkdownInlineParser.kt` | `readNovaInlineSpoilerToken()` uses the Dantotsu-derived raw-spoiler grammar through `splitNovaRawSpoilerContent()` to pass an optional sanitized label into `NovaInline.Spoiler`; the rest of the inline scanner is AniSequel's. |
| `app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaHtmlParser.kt` | Legacy `<div class="youtube" id="…">` handling follows `convertYoutubeToHtml()` / `getYoutubeId()` in `AniMarkdown.kt` / `TextUtils.kt`, reimplemented with jsoup and AniSequel's safe video-id and YouTube-URL gates. Raw spoiler markers left in HTML text follow `sanitizeBioAndConvertRawSpoilers()` / `RAW_SPOILER_REGEX` but become `NovaInline.Spoiler` nodes directly, with `<code>` exempt. The rest of the converter is AniSequel's. |
| `app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaProfileAccent.kt` | New file adapted from `resolveProfileAccent()` in `AniMarkdown.kt`: kept the named AniList colour palette, added the `grey` alias, restricted `#…` input to CSS lengths (3, 4, 6 and 8 digits), converted `#RGBA` / `#RRGGBBAA` to Compose ARGB order, and returned null for unknown or malformed values so AniSequel keeps its theme primary instead of Dantotsu's blue fallback. |
| `app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaMarkdownView.kt` | Added `LocalNovaProfileAccent` and the `profileAccent` parameter so `options.profileColor` reaches the renderer, following the profile accent behaviour of `getFullAniHTML()` / `resolveProfileAccent()` in `AniMarkdown.kt`; no upstream composable code was copied. |
| `app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaMarkdownInline.kt` | Applied `LocalNovaProfileAccent` to links, mentions and accent runs (and the derived code-chip background), following Dantotsu's profile-bio accent behaviour; no upstream composable code was copied. |
| `app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaMarkdownBlocks.kt` | Applied `LocalNovaProfileAccent` to the quote bar, following Dantotsu's profile-bio blockquote accent behaviour; no upstream composable code was copied. |
| `app/src/main/java/com/anisequel/ui/screens/profile/ProfileAboutCard.kt` | Added the `profileColor` parameter, parsed it through NovaProfileAccent and passed it to `NovaMarkdownView`, following Dantotsu's use of `options.profileColor` for the profile bio. |
| `app/src/main/java/com/anisequel/ui/screens/profile/ProfileHomeTab.kt` | Threaded `state.profileColor` into `AboutCard` for the profile bio accent. |
| `app/src/main/java/com/anisequel/data/model/UserOverview.kt` | Added the `UserOptions.profileColor` model field for the `options { profileColor }` selection. |
| `app/src/main/java/com/anisequel/ui/viewmodel/UserOverviewUiState.kt` | Added `Success.profileColor` to carry the profile highlight to the UI. |
| `app/src/main/java/com/anisequel/ui/viewmodel/UserOverviewStateMapper.kt` | Mapped `overview.options.profileColor` (when non-blank) into `UserOverviewUiState.Success.profileColor`. |
| `app/src/main/java/com/anisequel/ui/screens/profile/ProfileHeaderCard.kt` | Adopted the banner's avatar fallback (`user.bannerImage ?: user.avatar?.medium`) and centre-crop presentation from `ProfileHeader()` in `profile/ProfileActivity.kt`, and the stable cached banner/avatar behaviour of `blurImage()` in `ImageUtils.kt`. Kept AniSequel's measured adaptive banner height, anchored cover fit, drift, parallax and scrim; cropped the avatar fallback to the banner shape instead of measuring it as a square upload; replaced Glide's retained ImageView with remembered Coil requests, disabled profile crossfade and a `ProfileArtworkMemory` placeholder. |
| `app/src/main/java/com/anisequel/ui/components/ProfileArtworkMemory.kt` | New file implementing the retained-artwork behaviour of Dantotsu's banner/avatar views as a bounded in-memory painter cache keyed per role and URL. No Dantotsu code was copied. |
| `app/src/main/java/com/anisequel/ui/components/ProfileAvatarButton.kt` | Adopted the stable cached-avatar behaviour of `NetworkImage()` in `ui/components/Components.kt`; reimplemented as a remembered Coil request over the shared disk key with crossfade disabled and a `ProfileArtworkMemory` placeholder. No Dantotsu code was copied. |
| `app/src/main/java/com/anisequel/data/model/AniListModels.kt` | Added the statistic row models selected by `getUserStatistics()` (`UserStatusStatistic`, `UserScoreStatistic`, `UserLengthStatistic`, `UserStartYearStatistic`, `UserCountryStatistic`, `UserPersonNode`, `UserVoiceActorStatistic`, `UserStaffStatistic`, `UserStudioStatistic`), added `minutesWatched`/`chaptersRead` to the existing format/year/genre/tag rows, and added the full distributions to `AnimeStats` and `MangaStats`. The Stats redesign added an optional `image` field to `UserPersonNode` for People avatars. AniSequel's existing models and nullability conventions are preserved; `mediaIds`/`characterIds` are deliberately omitted. |
| `app/src/main/java/com/anisequel/domain/usecase/BuildProfileStatsUseCase.kt` | New file adapted from Dantotsu's `profile/StatsFragment.kt`, `profile/StatsViewModel.kt` and `getUserStatistics()` in `connections/anilist/AnilistQueries.kt`: adopted the Anime/Manga and Count/Hours-or-Chapters/Mean Score model where anime time is `minutesWatched / 60`, manga time is `chaptersRead`, mean score comes from each row, and scores are normalised with Dantotsu's `POINT_10`/`POINT_5`/`POINT_3` table. Reimplemented as an AniSequel pure use case that produces `ProfileMediaStats` with `BucketTally`/`SegmentTally` output, canonical status merging, merged status order, and fallbacks to the existing `ListInsights`/`ListEntryInsights` when a cached payload predates the expanded query; existing chart contracts are unchanged. The Stats redesign kept person/studio ids and portrait URLs on `ProfileStatRow` and added `PeopleTally`-returning chart methods for the People cards. |
| `app/src/main/java/com/anisequel/ui/screens/profile/ProfileStatsTab.kt` | Reworked the Stats tab to follow Dantotsu's Type/View/section organisation: added the Anime/Manga and Count/Hours-or-Chapters/Mean Score filter rows, metric- and media-aware versions of the existing Summary/Score/Status/Format/Country/Release Year/Watch Year/Genres/Tags cards, and the new Length, Start Year, Voice Actors, Staff and Studios cards. The Stats redesign switched People to the avatar cards with person/studio navigation and added draw-phase item animations. Existing AniSequel formatters, test tags, card titles for preserved charts, empty-state text and semantics are kept; Dantotsu's charts are reimplemented with AniSequel's Material 3 components. |
| `app/src/main/java/com/anisequel/ui/screens/profile/ProfileStatsSections.kt` | Added `StatsSection.YEARS` and `StatsSection.PEOPLE` following Dantotsu's section grouping, plus the Material 3 Expressive `StatsFilters` chip rows for the Anime/Manga and Count/Hours-or-Chapters/Mean Score switches. The Stats redesign replaced the chip rows with icon-bearing segmented selectors, gave each section an icon and moved the selection springs/colour changes to the shared draw-phase helpers; labels, counts, radio semantics and test tags are preserved. |
| `app/src/main/java/com/anisequel/ui/screens/profile/ProfileStatsSummaryCard.kt` | Made the summary card media-aware: the existing six anime figures are unchanged, while the Manga view shows Dantotsu `CompactStatsContent`'s entries/chapters/volumes totals plus the manga mean score, using AniSequel's card layout and cells. The Stats redesign restyled the cells as tonal icon tiles and animated the media switch with the shared motion tokens; figures and formatting are unchanged. |
| `app/src/main/java/com/anisequel/ui/screens/profile/ProfileStatsPeopleCards.kt` | New file for the Stats redesign's People cards: avatar rows (portrait or themed vector fallback), draw-phase animated share bars, value pills and clickable rows that open the person sheet or studio page when an id and callback are present. Built from AniSequel's Material 3 Expressive components; no upstream Compose code was copied. |
| `app/src/main/java/com/anisequel/data/repository/DemoProfileProvider.kt` | Expanded the demo profile's anime and manga statistics fixtures with the additional distributions and per-row metric fields so the new filters and cards have representative data in demo mode. |

## Dantotsu license text

The following is the license text from Dantotsu:

```text
## Unabandon Public License (UPL)

**Preamble**

This Unabandon Public License (UPL) is designed to ensure the continued development and public availability of source code based on works released under the GNU General Public License Version 3 (GPLv3) while upholding the core principles of GPLv3. This license extends GPLv3 by mandating public accessibility of source code for any derivative works.

**Body**

1. **Incorporation of GPLv3:** This UPL incorporates all terms and conditions of the GNU General Public License Version 3 (GPLv3) as published by the Free Software Foundation. You can find the complete text of GPLv3 at [https://www.gnu.org/licenses/licenses.en.html](https://www.gnu.org/licenses/licenses.en.html).

2. **Public Source Requirement:** In addition to the terms of GPLv3, the source code for any software distributed under this license, including modifications and derivative works, must be publicly available. Public availability means the source code must be accessible to anyone through a publicly accessible repository or download link without any access restrictions or fees.

3. **Source Code Availability:** The source code must be made publicly available using a recognized open-source hosting platform (e.g., GitHub, GitLab) or be downloadable from a publicly accessible website. The chosen method must clearly identify the source code and its corresponding licensed work.

**Termination**

This UPL terminates automatically if the terms and conditions are not followed by the licensee.
```
