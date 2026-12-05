# Third-party notices

AniSequel is MIT licensed (see [LICENSE](LICENSE)). It contains code ported from one
other project, listed here with its licence, its copyright holder, the permission it
is used under, and exactly which files came across.

---

## Dantotsu

| | |
|---|---|
| Project | Dantotsu (`rebelonion/Dantotsu`) |
| Source | <https://github.com/rebelonion/Dantotsu> |
| Revision read and ported from | `ce43dee` |
| Licence | Unabandon Public License (UPL) 1.0 — GPLv3 plus a public-source requirement |
| Copyright | © the Dantotsu contributors |
| Permission | Direct reuse of the trailer and theme-song players granted by the Dantotsu maintainer (Chinmoy / `itsmechinmoy`) |

The UPL incorporates GPLv3 by reference and adds one obligation: the source of any
distributed derivative work must stay publicly available on a recognised open-source
host with no access restriction. AniSequel's source is public on GitHub, so that half
is satisfied by publishing; the GPLv3 half is what decides the project's licence (see
"Licensing consequence" below).

### Which code was ported

| Dantotsu file | AniSequel file | What came across |
|---|---|---|
| `app/src/main/java/ani/dantotsu/media/TrailerBannerHelper.kt` | `app/src/main/java/com/anisequel/ui/components/detail/info/trailer/TrailerEmbedPage.kt` | The player document (`buildPlayerHtml`), the fill-crop wrapper, the muted autoplay + loop setup, the `window.__trailerCmd` command name, and the ten-second "no player" fallback |
| same | `app/src/main/java/com/anisequel/ui/components/detail/info/trailer/TrailerWebViewFactory.kt` | The `TrailerBridge` `JavascriptInterface` (`onReady` / `onStateChanged` / `onError`), the seamless state-0 replay, and the WebView settings block |
| `app/src/main/java/ani/dantotsu/media/MediaInfoFragment.kt` (`createThemeMediaPlayer`, `stopThemeAudio`) | `app/src/main/java/com/anisequel/ui/components/detail/info/ThemeSongMediaEngine.kt` | The theme-song `MediaPlayer`: music `AudioAttributes`, prepare/completion/error listeners, `true` from `onError`, stop-then-release disposal |

Each ported file carries a header naming the Dantotsu source, its commit, the licence
and the permission. Comments that are Dantotsu's own stay with the code they explain,
so a later reader can tell which sentences are theirs.

### What was adapted, and why

The deadline was direct reuse, so the adaptations are only the ones the app could not
ship without. Every one of them is stated in the file it applies to:

1. **The page's origin.** Dantotsu loads this document
   `withBaseURL("https://www.youtube-nocookie.com")`. In AniSequel that origin is the
   recorded cause of error 152 ("this video is unavailable" for every trailer) and,
   without the app's own `Referer`, error 153. The document and its JavaScript are
   unchanged; it is loaded under `https://com.aistudio.anisequel.app` instead.
2. **Three extra commands.** `__trailerCmd` grew optional arguments, and the document
   grew `__trailerSnapshot`, so AniSequel's transport can seek and show a clock.
   Dantotsu's banner had play/pause/mute only; nothing in its player setup changed.
3. **Mixed content stays off.** Dantotsu allows it (`MIXED_CONTENT_ALWAYS_ALLOW`);
   every host this page talks to is `https`, so the permissive mode would only widen
   what the page may load.
4. **The error code is carried.** Dantotsu's `onError()` takes nothing; here it takes
   YouTube's code so the existing failure panel can say what happened.
5. **The theme-song video path is not reused.** Dantotsu hands a standalone stream to
   `MpvPlayerActivity.launchStandaloneStream` — a separate Activity with an mpv
   engine. AniSequel has neither, and adding them would be a second player stack
   beside the Compose dialog. `ThemeSongVideoStage` (AniSequel's own `VideoView`
   surface) replaces only that component; Dantotsu's audio path is the one ported.

### Permission and its scope

The permission to reuse Dantotsu's code was given to this project's maintainer by
Dantotsu's maintainer, in the conversation the maintainer reports as the source of
this change. What the repository history can corroborate, and what it cannot:

- **Corroborated:** both ported files have exactly one author in Dantotsu's history —
  `Itsmechinmoy <167056923+itsmechinmoy@users.noreply.github.com>` — and the commit
  that introduced `createThemeMediaPlayer` is theirs (`ce43dee`). No third-party
  copyright header appears in either file, so there is no other named contributor
  whose code would need separate permission.
- **Corroborated:** Dantotsu is licensed UPL-1.0, and the maintainer is the party who
  can grant a reuse of the project's own code.
- **Not verifiable from here:** the identity and exact wording of the permission. The
  maintainer should keep that conversation (or a written confirmation) with the
  project's records, because it is what a licence audit would ask for.

### Licensing consequence — read before merging

The UPL is GPLv3-based, so copied code does not stay MIT because it landed in an MIT
repository. A distributed work containing these files must itself be GPLv3-compatible
(here: UPL-1.0, which is GPLv3 plus the public-source rule) and must keep its source
public.

AniSequel is currently MIT. **This port therefore cannot ship under the current
`LICENSE`** — merging this code under MIT would be a licence violation, not a
formality. The required change is a relicensing of the project to UPL-1.0 (or plain
GPLv3) with the copyright notices kept, and it is deliberately **not** part of this
change: relicensing a project is the maintainer's decision and is not something to do
silently. See the pull request for the decision this leaves open.
