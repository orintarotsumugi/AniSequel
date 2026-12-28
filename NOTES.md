# Notes — the weird parts, and why they are like that

Almost everything odd in this app is a scar. A screen that only offers one
button where you expected two, a query that asks for a field "nobody reads", a
snapshot file that expires in twenty-four hours — each of those exists because
the obvious version shipped and was wrong.

The wrong version is what a future reader will restore unless they are told.
That is this file. Read the section for the screen before you change it.

- [README.md](README.md) — the tour, and how to build it
- [ARCHITECTURE.md](ARCHITECTURE.md) — the layer-by-layer spec
- [AGENTS.md](AGENTS.md) — the rules, all of which came from here
- [BUILDING.md](BUILDING.md) — tests, releases, CI
- [UPDATER.md](UPDATER.md) — the update system, which has its own file

---

## Contents

- [The title page](#the-title-page)
- [The LiveChart cover](#the-livechart-cover)
- [Studio pages](#studio-pages)
- [Character and staff pages](#character-and-staff-pages)
- [The main bar](#the-main-bar)
- [The profile screen](#the-profile-screen)
- [The tier list](#the-tier-list)
- [The poster studio](#the-poster-studio)
- [Home-screen widgets](#home-screen-widgets)
- [Release notes](#release-notes)
- [Card posters and display density](#card-posters-and-display-density)
- [Crashes you cannot see](#crashes-you-cannot-see)
- [App-wide notices](#app-wide-notices)
- [Deliberate non-goals](#deliberate-non-goals)
- [Keeping the list fresh](#keeping-the-list-fresh)
- [What survives closing the app](#what-survives-closing-the-app)
- [One destination, one copy](#one-destination-one-copy)
- [A seasonal sky is one clock and one seeded list](#a-seasonal-sky-is-one-clock-and-one-seeded-list)
- [Snow does not simulate flakes](#snow-does-not-simulate-flakes-it-remembers-where-they-crossed-the-edge)

---

## The title page

What a tap on a title opens, and the answer to "what is this show" in one
scroll: the key visual blurred behind its own title, the viewer's progress, the
synopsis through the app's AniList-markdown renderer, the production facts, one
Categories block (genres, the weighted thematic tags, and AniList's spoiler tags
behind their own strip), the openings and endings (from AnimeThemes — the one
section on the page that comes from a second service), the external links, the
Titles/Synonyms/Producers disclosure rows, the cast with their voice actors, the
crew, the rest of the franchise, and the things the app can do with the title.
Editing the viewer's entry is the page's *second destination*, on a floating
capsule at the bottom, because editing is a mode rather than a section of the
page.

It replaces three tabs — Story, Specs, My Entry — which had split one title's
information across two of them. Five decisions are worth knowing before changing
it.

**The theme row is matched by AniList resource, not by name.** AnimeThemes is the
one second service on the page, and it is asked for `findAnimeByExternalSite`
with the title's AniList id over the documented GraphQL endpoint. The answer is
still checked for an `ANILIST` resource carrying that same id before a single
card is built: a similar romanisation, a reused number or a service-side mapping
change then loses the section instead of printing another show's songs under
this title. Manga never send the request. A failure is a failure now, not a
vanished section: the rail reserves its slot, shows its reason and offers the
same retry the page's other sections have, while a previous complete answer
stays on screen through a failed refresh. The section is cached per `(type, id)`
because openings change on the scale of a broadcast season, and a complete
answer - empty included - is fresh for seven days; failures are never cached,
so a dropped request costs one retry tap, not a week of no rail.

**AnimeThemes is GraphQL here, re-verified rather than assumed (3.0.1).** The
one feature fed by a second service had drifted into folklore: the JSON:API is
"the documented one", the GraphQL schema "broke once, so nobody trusts it".
Both were checked against the live service before anyone touched the client.
The app's exact document still validates today and returns the whole hierarchy
in one request (~1-3s, a few KB); a no-mapping id answers a clean empty list;
a validation error answers 200 with `errors` and no `path`. The JSON:API host,
meanwhile, answered plain clients with a Cloudflare challenge and 503s, and
the project's own docs promote GraphQL as a first-class path. So the protocol
stays GraphQL and the work went into using it properly, which is where the
findings were: matching is by AniList external resource, never by name; errors
beside a matching candidate are *partial* unless their `path` proves they
touch only a theme's `song` credit subtree, and a partial is shown flagged
"Incomplete" but never cached and never overwrites a complete answer; retries
are budgeted as one 30-second envelope (not three fresh timeouts), honour
`Retry-After` in both its forms in full - and fail rather than retry early
when the honest pause outlasts the budget - and never retry a permanent
failure (a non-429 4xx, or a GraphQL errors answer), which the old loop asked
three times. The OkHttp client remains its own, with no AniList interceptor
within reach: the token-sharing boundary is unchanged. Wire costs (cache
source, fetch time, retries, outcome per call) are counted by
`AnimeThemesStats` under the diagnostics switch, so the next claim about
this rail's speed has numbers behind it.

**The player is a dialog, not a media stack.** Media3 is the right dependency
for a player the app owns; this is one six-second `.webm` opened from a card,
so the framework `VideoView` and its `MediaController` do the job without a new
dependency. Video and audio are separate tracks in the AnimeThemes entry, so the
dialog offers the audio track when the video is absent or the decoder refuses it,
and both are released when the dialog closes. Nothing is fetched, buffered or
played until the reader taps a card, and there is no queue, no PiP and no
background playback.

**The theatre is the picture, and its chrome floats over it.** The landscape
layout used to be the portrait sheet turned sideways: a title row above the
stage, a two-lane transport below it. Both took height, so the 16:9 frame was
measured against the remainder and the picture arrived smaller than the display -
and the transport strip, being outside the picture, was the thing that had to fit
rather than the thing that got out of the way. The theatre now gives the stage
the whole window, draws the title row and transport over the video with a scrim,
and fades them out a few seconds into playback; a tap on the picture brings them
back and pausing pins them. The frame's `AndroidView` stays one call site at one
position in the composition across the switch, so the theatre changes the size of
the player rather than building a second one. The portrait sheet is deliberately
unchanged: its stage is tall and centred, and a transport pinned to the bottom of
it would sit nowhere near the picture it controls.

### The limits are decisions, not gaps

- **Media3 waits for a reason to exist.** Queueing, PiP, subtitles and background
  audio are the four things a dialog-owned `VideoView` cannot do correctly. The
  theme player grows into ExoPlayer when it needs one of them, not before; until
  then the media dependency and the second surface lifecycle cost more than the
  one clip they would replace.
- **The track is chosen on evidence, not on a failed first attempt.**
  `ThemeSongCodecProbe` reads the stream's container header on the IO dispatcher,
  gets the video track's `MediaFormat`, and asks `MediaCodecList` whether a
  decoder exists before the dialog draws a video surface. The old order played the
  video and offered audio only after `onError`, which is a black frame and a
  second tap on exactly the device the fallback is for. The probe is optimistic
  when the header cannot be read, so the reactive fallback remains as the safety
  net; only a positive "no video track" or "no decoder" answer chooses audio
  ahead of time. The answer is kept for the life of the process, so replaying a
  theme opens on the track the device already proved instead of reading the same
  header again. The waiting state names the check and stands on the theme's own
  artwork rather than a spinner over black.
- **The rail has no loading placeholder yet.** An empty slot costs the page a
  14dp gap, so the section stays absent until it has cards. If a real fetch makes
  the page jump noticeable - the row appearing and moving the content below it -
  the fix is a small placeholder with the rail's own height, not a spinner that
  claims the row exists. No evidence of that jump has been collected, so this is a
  deliberate omission rather than an unfinished state.
- **The browser fallback is permanent.** "Open in browser" is not scaffolding for
  the in-app player being finished. AnimeThemes can keep an archival entry whose
  CDN is gone, and a device can lack a decoder no preflight can add. The browser
  is the honest last answer for both; it is never the first.

**The action row is one control or two, and the button knows which.** Every
title that is not already on one of the viewer's lists gets the quick-add
control: tap plans it, hold or swipe moves it to Currently Watching. A
recommendation keeps the dashboard's own write (it also recomputes the card
behind the sheet); any other title goes through the screen's `PlanningAddStore`,
which is what makes a Library row, a studio credit or an activity entry
plannable without leaving the sheet. A title that *is* on a list draws its badge
instead, because AniList's mutation overwrites the entry — offering "Add to
Planning" on a completed show would move it back to Planning and lose the status
the reader chose.

Whenever the row ends up with a single control (a completed title, or a detail
query still in flight), the AniList button is not stretched: it used to hold
`weight(1f)` unconditionally, so a secondary "open on AniList" link rendered as
the page's primary call to action. It is weighted only when it has something to
share the row with, and a failed write draws its reason underneath rather than
failing silently — only the dashboard owns a snackbar.

**It is a `LazyColumn`, and the scroll drives the motion.** The hero's parallax
and the floating bar read the list's scroll state: the parallax through a
function called inside a `graphicsLayer` lambda (draw phase, so a 120Hz scroll
touches no layout), and the bar through a `derivedStateOf` that produces a
`Boolean` (so it recomposes on the crossing rather than on every frame). As the
hero goes, the backdrop lags the page and dims, the title lockup lifts away
against it, and the two hand over to the docked bar, which slides in on the
spatial spring. That handover is timed by three constants that live together in
`InfoMotion.kt`, because it is a relationship between two files rather than a
rule either of them can break alone.

The docked bar's title pill is also the page's orientation and its way out: its
label is a button that animates the list back to the hero, and the same pill
carries the reader's progress as a wash that fills from the left, scaled in the
draw phase from a `() -> Float` so neither costs a recomposition on a scrolled
frame. It is also a fix, and the reason it is worth reading before touching: the
title used to give up half the bar to a `Spacer` that held a `weight(1f)` beside
it, so a long name was measured against half the width and ellipsized there —
`MARRIAGETO...` with a third of the screen empty beside it. One weighted child is
what lets the pill wrap a short title and still use all the room a long one
needs.

**The staggered entrance is capped, one-shot, and skipped on `INSTANT`.** Seven
sections at 42ms each is 294ms of stagger; the rest arrive together. The delay is
keyed to a section's ordinal among the sections actually added by
`InfoSectionScope`, not a hardcoded per-call-site index, so a skipped conditional
section leaves no gap in the sequence and two cards cannot share a place.
`sectionReveal` returns no modifier at all when the motion style is `INSTANT`,
because the delay *is* motion. Its "already played" flag is `rememberSaveable`,
not `remember`: the `LazyColumn` keeps an item's saved state under its key after
disposing the item, and the plain `remember` version replayed the whole stagger
on the way back up the page.

**The wavy progress bar is drawn, not a `LinearWavyProgressIndicator`.** The
height of that wave *is* the progress, which the M3 component's parameters
cannot express; its geometry lives in `domain/motion/WaveGeometry.kt` so the
shape is asserted by `WaveGeometryTest` rather than eyeballed. Its travelling
phase is one `rememberInfiniteTransition`, and its fill springs from zero once
per title.

The transition's existence is gated on the *clock* — resumed, and not on
`INSTANT` — never on the progress. It used to be built only when `target > 0`,
which swapped the composable's shape the first time a title went from untouched
to one episode in, tearing down and rebuilding the transition exactly under the
reader's thumb, and it kept the loop alive with the screen off and against the
motion setting alike. `target` is read where the phase is consumed: an idle bar
draws a still wave at zero phase.

Track and fill are one path. The fill used to be built as its own wave, with its
own amplitude and its own travelling phase, so the coloured stretch floated at a
different height from the track it was meant to be the first part of — a short
squiggle over a longer one, with the round cap landing off the curve. It is now
the same path drawn twice, the second time inside a `clipRect` of the watched
width. A clip cannot disagree with the shape it clips, which is the whole reason
for the change; a shared *amplitude variable* would have been one more thing to
keep in step, and it is what the two-path version was already passing to both
halves.

**The data it needs was widened, not faked.** `GET_MEDIA_DETAIL` asks for
`characters` (with `voiceActors`), `staff` and `relations` — one request per
open, on a query that already fetched the synopsis, rankings and tags.

The relation row keeps **this title's own medium plus its cross-medium
`ADAPTATION`/`SOURCE` edge**, and sorts what it keeps: the franchise spine
(`PREQUEL`/`SEQUEL`/`PARENT`) in story order, the adaptation next, the side
material last. It used to filter to `ANIME` unconditionally, which is right for
an anime and exactly backwards for a manga: One Piece's 51 relations are almost
all `MANGA` — a `SPIN_OFF` per volume, a `SIDE_STORY`, a `PREQUEL` — and the
`ANIME` ones are all `ADAPTATION` entries, so a manga page listed the TV series
and none of its own franchise. Matching the subject's type fixed that and then
hid the adaptation in turn, because AniList files one in *both* directions — a
manga page stopped showing the anime it became. The sort exists because AniList
returns edges in insertion order (live check: One Piece interleaves a spin-off
per volume with the adaptations) and the row caps at 12, so the raw order
decided what a long franchise showed. `MediaRelationAndSynopsisTest` pins both
halves.

It also asks for `title`, and **that field is not optional on a node this app
uses as a display record**: it was dropped on the assumption that the summary
the sheet opened from already carried one, which is true on the dashboard (the
response is folded into the list node with `withDetail`) and false on a profile,
where the fetched detail *replaces* the activity row's node. Opening a title from
an Activity row therefore rendered a page headed "Unknown Title" above a correct
studio, status, synopsis and cast. `MediaDetailQueryTest` pins the field.

**The viewer's own entry is merged, not taken from one side.** `withDetail` used
to copy every field of the answer except `mediaListEntry`, so the arrival case and
the list case disagreed about who owns it. `MediaListCollection` puts the status
on the *entry*, and the list query does not select `mediaListEntry` on the entry's
own media — so a Library row's node reached the title page with no entry, the
detail's `mediaListEntry { status progress }` was discarded, and the Info page
offered "Add to Planning" on a finished show. The merge is field-wise with the
summary winning what it has: a list row and an arriving row carry viewer-scoped
data the detail only repeats, while the detail fills the blanks, which is the case
that was broken. Offering the add there was not just a wrong label — AniList's
mutation overwrites the entry, so it would have moved the show back to Planning.
`TrackedListStatusTest` pins both directions.

**The relation nodes share `RELATED_NODE_FIELDS` with the list query.** They used
to carry a second, thinner field list of their own — a title, a format, an
episode count and a small cover — so the one screen whose job is to show the rest
of a franchise could name a related title and say nothing else about it. Each
relation now carries the season, the year, the score, the start date, the airing
schedule and the viewer's own entry, which is what `MediaRelationEdge.metaLabel`
and the card's score badge read. The cost is bounded the way it is there on
purpose: this runs once per *open* over at most twelve nodes, never per entry of
a list.

**Friends who watched it are one request, not one per friend.**
`Page.mediaList(mediaId:, type:, isFollowing: true)` answers "which of the people
I follow have this title on their list" in a single query, with
`score(format: POINT_10_DECIMAL)` normalising every rating onto one scale — the
bare `score` field is in each user's own chosen format, so four friends would
otherwise be four incompatible numbers in one row. The alternative shape, fetch
the following list and then ask for each person's entry, is N+1 requests against
a budget of 30 a minute for a card that is a footnote on the page. It is fetched
by `MediaDetailStore.loadFriends` rather than by `load`, because a cached detail
returns early and a viewer-scoped query can fail on its own; a failure draws no
card instead of an error over "nobody you follow has seen this". The card is
added only when the list is non-empty, `PLANNING` entries are dropped (a plan is
the answer "no, not yet"), and the ordering — rating, then progress, then name —
is applied in the repository so the same title cannot come back in two orders.

**Every piece of sheet state is keyed by namespace, not by number.** AniList
numbers `anime/` and `manga/` independently, so `anime/1` and `manga/1` are
different titles. The scroll position, the half-typed entry draft and the saved
tab were keyed on the id alone, which meant a relation crossing namespaces could
open mid-page with the previous title's state — and the entry tab could save one
title's progress under the other's id. All of it carries `media.type` in the key
now, as does the detail cache that feeds it.

**"Read more" asks the text whether it was cut.** The synopsis toggle used to
decide by counting characters, which is wrong in both directions: at a 200% font
scale 200 characters overflow five lines and the button never appeared, while on
a tablet 300 characters fit and the button revealed nothing. `RenderParagraph`
now reports `hasVisualOverflow` from layout, and the flag is sticky — once
expanded every paragraph is unbounded, so a mirrored flag would make "Show less"
vanish the moment it was pressed.

### One title page

Every title opens the Nova page. There is no second shell and no Info page
preference: `SequelDetailSheet` dispatches once, and `NovaInfoPage` owns the
scroll-derived helpers, the section composables and the entry editor. The classic
page and its Settings choice were removed; a leftover value in DataStore is never
read, and every title opens Nova.

The redesign changes the *reading order*, not the facts. The hero is the
full-bleed key art (banner or cover, following the reader's backdrop source),
the poster and title sit in a lockup over it, the status is a full-width capsule
that opens the editor, and the artwork drifts against the scroll in the draw
phase. A four-up strip under it prints score, popularity, favourites and
length; `favourites` was added to `MEDIA_DETAIL_FIELDS` for that column. The
next-episode countdown appears once: the stats strip draws it for any airing
anime and the Details card is told to skip its own row. The strip's gate used to
be "a progress card exists", and a wave needs the episode *total* — so a show
whose length AniList has not announced lost the countdown entirely, and the
details card had already been told the progress card was speaking.

**The next airing is read from two fields, and only the future is promised.**
`nextAiringEpisode` is documented as the media's next episode and is still null on
a currently airing show whose length has not been announced, so the detail query
also asks for `airingSchedule(notYetAired: true, perPage: 25)` — the one part of
the schedule AniList says is present and accurate. `upcomingAiring` takes the
explicit field while it is still ahead and otherwise the earliest future slot,
and `isDetailStale` treats a record whose whole schedule has aired as stale even
though its TTL has not run out. The countdown itself is a `rememberAiringLine`
clock rather than a string read at composition, and under a day it speaks in
hours and minutes ("in 5h 20m"): a single-unit answer was twenty minutes wrong
for the hour a reader is actually waiting through, and then stood still for it.
The wavy progress card and the trailer card (drawn from YouTube's deterministic
thumbnail) are the other new surfaces; the synopsis, Categories, cast, relations
and the rest are the same cards, in the reference order.

**The trailer leaves the app, by design.** The card and the Extras row open the
video in YouTube; there is no in-app player, and the viewer that used to be here was
removed on purpose rather than left half-fixed. It was a `WebView` around YouTube's
IFrame API - the one view in the app with JavaScript on - and the failure it could
not be talked out of is the compositing one: a cross-origin video plane can report
`onReady`, run its audio and never attach, so the reader gets a black rectangle with
live controls. Every attempt to make that reliable - size the iframe without a
transform, gate readiness on the first PLAYING state, fail to a retry - still left a
player whose picture depended on Chromium's layer tree. YouTube's app has the
decoder, the controls, the background rules and the reader's account; the hand-off
is less code and the better player.

`openTrailerExternally` is the whole path now: the YouTube app first (set as the
intent package; the attempt is the check, because package visibility makes a
`resolveActivity` answer unreliable), then any browser, and then a Google search.
The search is not a consolation prize - it is what the card does when AniList's
trailer is not a YouTube video at all (a bare id from another service is not
evidence of one), so there is no state where the trailer control is a dead tap.
The Extras row says which of the two the tap will do ("Opens on YouTube" or
"Searches on Google"), the card swaps its play glyph for a search glyph and its
label from "Official trailer" to "Find the trailer", and neither opens a window of
this app's own.

What the old player needed and no longer ships is gone with it: the wrapper
document and its origin rules, the bridge, the controller, the reducer, the
transport, and the poster-image handling. `TrailerResolver` stays, because a
trailer id still has to be validated before it becomes a URL - the card and the row
must agree with each other, and the id is interpolated into a URL, not into markup.

**The poster is one picture in two windows.** A card records its rectangle on
the *press* (`boundsInWindow`, `PointerEventPass.Initial`, consuming nothing), and
the sheet draws a copy of that picture at the hero's measured rectangle, scaled
and translated back toward the press in the draw phase. Three things are easy to
get wrong. The copy used to decode the poster at its original size, which is a
different Coil cache key from the card on screen a frame earlier, so a second
full-resolution decode often outlived the six-frame wait and the open silently
gave up - it now asks for the card's rectangle and grows that bitmap. That size
is also why the copy stays composed, invisibly, after the landing: v2.6.8 removed
it to avoid a second full-size poster living for the session, which cost the
close the only picture it had to fly home. Sharing the card's cache entry makes
the copy cheap enough to keep, so the close starts on its first frame. And the
copy carries the hero's hairline, because a frame that appeared a frame after
the landing was the one edge of the hand-off the flight did not draw.
**Every poster that opens a title records its own rectangle.** The rectangle is
handed between windows, and there is no second source for it: a page opened by a
poster whose press recorded nothing has no origin to fly from. It used to borrow
one - `DetailCoverFlight.take()` keeps the most recent rectangle for about 750ms,
so that an open from a route or a notification can still start somewhere - and the
person page's cover rows were exactly that case: a creator's filmography and the
"Appears in" rows recorded no rectangle, so a title opened from one flew in from
whichever *other* poster had been pressed in the previous three quarters of a
second, usually a card in the grid behind the sheet. It read as the cover floating
over the window instead of growing out of the poster under the finger. Both rows
record theirs now, on the artwork rather than on the card, so the copy starts at
the picture rather than at the caption beside it.

The score in the summary strip is drawn inside a closed version of the same wave —
`NovaWavyRing`, built on `WaveGeometry.ringRadius`, so the page's two wavy marks
are one family rather than two squiggles that happen to be near each other. It is
the one number on the strip that is already a share of a whole (76 of 100), which
is why it gets the shape and the other three stay plain. Its **loading** state is
the same ring with no fraction: the track stays and a short accent arc travels
around it.

There is no Episodes or Comments destination. The reference clients have both
because they play video or own a comment store; AniSequel has neither, and an
empty capsule destination is the dead control §9 keeps out. The existing
Info/My Entry dock is unchanged, and the editor's header retouch only names the
title and draft status above the same form.

---

## Studio pages

Every studio credited on a title is a chip on the title page — the hero lockup's
studio chip and the credits in the Details card (the main ones; publishers and
licensors have the Producers row, so no name is printed twice) — and each one
opens that studio's own destination (`studio/{studioId}?name=…`). It is the same
page whether it was reached from a title's credits, from another studio's
filmography, or from a profile; it needs no session, because a studio is public
AniList data.

Five decisions hold it together:

- **It is a route, not a sheet.** The title page is a sheet because it is
  something you look at *from* a list. A studio is somewhere you go: its
  filmography is longer than the page that mentioned it, and a sheet would be
  dismissed by the first back gesture and could not be linked or restored.
  Tapping a poster on a studio page opens the same detail sheet the dashboard and
  the profile use — editor included, because the entry on that tab is always the
  reader's own for the title — so a title is the same page everywhere it appears.
- **`Studio.media`, because `Page.media` cannot answer this.** The one query in
  this app whose shape is a requirement rather than a preference: AniList's
  `Page.media` has **no `studioId` argument**, and a document written with one is
  a 400, not an empty page. The studio's own `media` connection is the only
  documented way to ask, its `perPage` ceiling is **25** (not the root `Page`
  query's 50), and it is asked for `START_DATE_DESC`. `StudioQueryTest` pins all
  four facts, because none of them can fail at compile time and all of them fail
  at runtime.
- **The shelves are years, and the grouping is pure.**
  `domain/studio/StudioYearShelf.kt` turns a page-merged title list into shelves
  — newest year first, and one `TBA` shelf at the *top*, because an announced
  title is the most interesting thing on the page and AniList publishes no null
  ordering to rely on. It also drops duplicate ids, which paging makes necessary
  rather than hypothetical: pages are fetched minutes apart while AniList
  re-orders its own results, so one title can straddle a page boundary and
  otherwise appear twice, in two different years. `StudioYearShelfTest` asserts
  every one of those rules.
- **The title page asks for every studio, not the main one.** The document used
  to select `studios(isMain: true) { nodes { … } }`, which lost the publishers,
  licensors and producers AniList files in the same connection *and* lost the
  `isMain` flag that says which credit made the thing. It asks for the edges now,
  so the card draws every credit — filled for the main studios, quieter for the
  rest — and each one carries the id a tap needs. A credit AniList gave no id for
  is still drawn, as text: it is part of the answer to "who made this", it just
  cannot be followed.
- **`Media.studios` is not paginated, and asking it to be takes down the whole
  page.** The edges selection is written `studios { edges { … } }` with **no
  arguments**. It was `studios(perPage: 25)`, on the assumption that a studio
  connection pages the way `characters` and `staff` on the same node do; it does
  not, and the field takes a `sort` and nothing else. This is the same class of
  fact as the `studioId` one above, with a far worse blast radius: GraphQL
  validates the whole document before resolving any of it, so AniList answered
  **400 with `data: null`** and the detail response lost *everything* it carries
  — the synopsis, the studio credits and the hero's studio chip, the cast, the
  crew, the tags, the rankings, the trailer — not just the studios. The dashboard
  hid most of it because `withDetail` merges onto a list node that already had
  `relations`; a title opened from a profile activity row has no such fallback
  and rendered with nothing but its summary. There is nothing to page anyway: a
  title has a handful of credits and AniList returns all of them under `edges`.
  `MediaDetailQueryArgumentTest` pins it, and pins at the same time that the two
  connections which *are* paginated keep their page sizes.

One more, which is not about the fold but about what the card prints: **the
description is read as prose, not as a document.** AniList's `description` is
markdown-with-HTML-glue and it ends with a provenance line — One Piece's with
`\n<br><br>\n(Source: VIZ Media)`, most with `(Source: AniList)`. The card
renders it through the app's AniList markdown pipeline, which reads that line as
what it syntactically is — a paragraph — so every synopsis ended with its credit
printed in body type under the last line of the story. It also counted toward the
length test that offers "Read more", so a description that fitted on screen grew
a button anyway. `MediaNode.descriptionBody` strips it, anchored per line and
case-insensitively so a source merely *mentioned* mid-sentence is left alone.
`RegexOption.MULTILINE` on that pattern is load-bearing: without it Kotlin
anchors `^`/`$` to the whole description, the pattern then matches nothing but a
description that is *entirely* a credit, and the strip is a silent no-op.

---

## Character and staff pages

Every face on a title's cast and crew rows — and every voice actor on a person's
own page — opens a character or staff sheet over whatever drew it. One composable
and one store serve both kinds; the two payloads stay apart in the state (see
`PersonProfileState`), the renderer does not.

- **Both halves of a media connection.** A character asks for `edges`, because
  the edge is the only half that carries `characterRole` and `voiceActors`; a
  staff member has neither and still asks for `nodes`. `ProfileAppearances.titles`
  reads whichever half the query asked for, so one row of covers serves both.
- **The header is a cover.** The hero is the title page's treatment at the size a
  person's artwork can carry it: the portrait full-bleed behind a scrim that ends
  on the sheet's own container colour, the portrait again as a rounded cover, the
  name on the artwork. It used to be an 84dp face clipped to a pill sitting on
  the sheet's container colour, and the "Appears in" posters were 112×158 pills —
  a stretched pill is an *ellipse*, and an ellipse is not a cover. A portrait is
  a rectangle. The corner is `extraSmall` (10dp), not `medium` (20dp): on a
  54dp-wide poster `medium` rounds away more than a third of the artwork and the
  cover reads as a lozenge, which is what 1.6.4 shipped and 1.6.5 corrected. The
  bio's entity cards use `small` (14dp) for the same reason.
- **A creator's page opens on their description; a character's does not.** The
  biography sat below the works on both, because a long bio measured first pushed
  the row the page exists for below the sheet's viewport. That is the right answer
  for a character — the tap asks who voiced them — and backwards for a creator,
  whose page *is* the description. The staff sheet draws it directly under the
  facts, before the filmography; the character sheet keeps it last, above "Open
  on AniList".
- **"Voiced by" needed a second look at the schema.** AniList hangs the
  performers on each media edge, per language, and the field **answers `null`
  when it is asked without one** — checked against the live API before the query
  was written, not discovered in production. It is asked for twice under two
  names (`voiceActors(language: JAPANESE)` and the `voiceActorsEnglish` alias),
  and the model deduplicates per language, Japanese first, because one actor
  usually voices a character in every title they appear in. A row opens that
  actor's own page in the same sheet; the sheet is re-keyed on the person, or the
  new page would inherit the last one's scroll position.
- **A person is fetched once.** The repository caches profiles, but a *request*
  is not what the reader sees: reopening a face re-entered `Loading` and painted
  the same answer back a frame later. `PersonProfileStore` remembers what it has
  loaded (bounded, cleared wholesale past the cap) and answers a re-open
  synchronously, before the sheet can draw a spinner.
- **A creator's work is read by year, a character's by face.** `staffMedia`
  answers by popularity, so a horizontal row put a 2019 series beside a 1998 one
  with nothing saying which came first — and a creator's page exists for that
  list. It is a vertical list grouped by the title's `startDate.year`, newest
  first and undated last, with the role and the score on each row; a character's
  "Appears in" stays a row, because a handful of covers is something a reader
  scans by face. `ProfileAppearanceYearsTest` pins the grouping, and the queries
  ask for `startDate { year }` — without it every group collapses into "Year
  unknown", which is a regression that compiles.

---

## The main bar

Home, Library, the tier list and the reader's own profile are the app's pages,
switched from a floating capsule at the bottom of the screen — the same
`ExpressiveNavigationBar` the title page uses for its read/edit switch, springs
and all. Home is the dashboard (the signed-in one, or the demo — to a reader
without a session they are the same page), Library is the viewer's own list,
Tiers is the tier list, and Profile is drawn as the viewer's own AniList avatar,
falling back to a glyph while the avatar is still on its way. The viewer's face
is also the way in from the top-left of the dashboard and of the Library page,
and all three go through the same tap.

The bar's pages come from `MainTab`'s declaration order, filtered by one setting:
`enabledMainTabs(tierListTab)` in `ui/navigation/MainTabs.kt`. The order *is* the
enum's order, so the tier list sits between Library and Profile by being declared
there rather than by being spliced into a second hand-written list. The switch
lives on Settings → Library > Bottom bar, defaults to **off**, and only takes the
tab off the bar: the trophy in the Library and the row in the profile open the
same page either way. It shipped on by default for one release on the argument
that a feature nobody can find does not exist; that argument holds for the
feature and not for the tab, because the two other doors are visible and the bar
is the most contended strip of screen in the app.

Which routes get the bar is `mainTabForRoute`, and which of those *draw* it is
`showsMainBar(tab, tierBoardOpen)`. Two functions because the tier list is the
exception, and it is a state rather than a route: the library of lists is one of
the bar's pages and draws it, while an open board does not, because the board's
own tray is pinned over the same bottom edge. The flag is reported by
`TierListScreen` (which knows `opened`) and held by the host (which draws the
bar), and it is reset when the route changes so a board left open cannot hide the
bar on the page that comes next. A route that maps to nothing gets the screen to
itself:
Settings, a studio page, a scanned dashboard and somebody else's profile are
pushed *from* a page, and a bar drawn over them would claim the reader is
somewhere they are not — with a selected tab they never chose. The one that looks
like a literal and is not is the profile: `NavDestination` reports the registered
*pattern* (`profile?tab={tab}&segment={segment}`), so the mapping matches the pattern.
`MainTabsTest` pins the mapping, the order of the destinations (the bar turns its
index back into a `MainTab` with `tabs[index]`, never `MainTab.entries[index]` —
the tier tab can be off, and an ordinal would then point one slot too far right)
and that only the Profile tab carries the avatar.

A tab tap replaces rather than pushes: `navigateToMainTab` pops back to Home with
`saveState` and restores a tab's saved state on the way in, so Back from any of
them lands on Home instead of walking back through every tab visited, and
returning to a page restores what it was showing. A repeat tap on the tab already
on screen is a no-op (`launchSingleTop`, the same guard every other hop in the
app uses). The demo profile is a tab like any other: it stacks on the demo
dashboard, so its own back arrow returns Home. It used to replace the demo
dashboard instead, on the theory that a demo profile is not on AniList and should
not stack on it — which popped Home out of the back stack, left the profile alone
with a back arrow that did nothing, and pushed a duplicate profile on every
Home/Profile round trip. The tier list takes this same path from all three of its
doors, so Back out of a board opened from the Library goes Home rather than
Library — the alternative was the same page behaving differently depending on
which door the reader used.

**Holding the bar and swiping it.** A hold on the capsule lifts it and lets the
finger drag the selection: one destination per destination-width of travel, with
a tick each time it moves. Tapping is untouched — the drag only starts after the
hold, and while it is running the items' clicks are disabled so the finger-up
that ends a swipe cannot also fire the tap underneath it. The hold is hand-timed
at 220ms (`HOLD_TO_SWIPE_MILLIS`) rather than taken from
`detectDragGesturesAfterLongPress`, whose timeout is the platform's 500ms: on a
52dp bar that reads as the gesture having missed, which is what readers reported.
The timer is cancelled by a finger-up (a tap) or by travel past touch slop (a drag
that never asked to swipe), so a tap still never becomes a swipe. The
travel is measured against the *measured* bar divided by the destination count,
not against a fixed dp, because the selected pill is wider than the others and a
fixed threshold would move two tabs in one gesture on a phone. The current index
is mirrored inside the pointer handler as well as read from the parameter: the
preview is written back so the pill can follow the finger, but the handler must
not read it back, or two steps inside one frame would both start from the same
index and move one destination instead of two. Dragging right pulls the previous
tab in, the way a horizontal pager does.

The drag moves a **preview**; the page changes once, on release. It used to call
the route change on every step, so one swipe across three tabs popped and pushed
the graph three times — three page transitions under one finger, and the two
pages that were only passed through still composed and started loading before
being replaced. Releasing on the tab the swipe started from is not a route change
at all, and a cancelled gesture (the tier tab being switched off mid-hold) commits
nothing: `swipeSelection` returns the destination only on a real finger-up.

**A hold that never moves is not a shortcut.** It used to be: the main bar routed a
still hold on the Profile tab to `profile?tab=activity&segment=messages`, so the
inbox was one press away. That made the gesture that *starts* a swipe also be a
navigation, and every press held a beat too long and released landed somewhere the
reader had not asked for — reported as the bar opening Messages on its own. The
handler, the route (`navigateToProfileMessages`) and its `OWN_MESSAGES` constant
are gone; a hold now only lifts the bar and ticks, and only travel can choose a
destination. The `segment` argument stays on the route because a link that names a
segment still arrives with it — dropping `&segment=` from the pattern would match
nothing and fail silently.

The `segment` argument defaults to `""`, **not** to null, and that is load-bearing.
A query argument whose default is null still has to appear in the URI, which is the
whole reason every caller here spells `tab=` out — `navigate("profile")` matched
nothing and left the dashboard's avatar tap dead. Adding the segment the way the tab
is declared would have silently un-matched `profile?tab=` and
`profile?tab=activity`, breaking the bar's Profile tab and the home-screen widget
with no error anywhere.

The `segment` argument defaults to `""`, **not** to null, and that is load-bearing. A
query argument whose default is null still has to appear in the URI, which is the whole
reason every caller here spells `tab=` out — `navigate("profile")` matched nothing and
left the dashboard's avatar tap dead. Adding the segment the way the tab is declared
would have silently un-matched `profile?tab=` and `profile?tab=activity`, breaking the
bar's Profile tab and the home-screen widget with no error anywhere.

**The bar leaves downwards for an open tier board.** It is drawn by the host
inside an `AnimatedVisibility`, and the board rises from the bottom edge at the
same moment, so the two read as one move instead of the app losing its navigation
on the tap and finding it again on Back. The page the board rises over fades and
settles back rather than sliding sideways: the board is already moving vertically
and the bar is leaving through the same edge, so a third direction in the same
frame would read as two moves fighting. Tab-to-tab moves also have a direction
now: the transition asks `tabDirection`, which compares the two tabs' positions in
`MainTab`, so Library → Home travels right and Home → Library travels left
instead of both sliding the same way. A pop is the same rule read the other way,
because the pair is (popped, revealed). Pages pushed from a tab — Settings, a
studio, somebody else's profile — are not a tab pair, and their pops used to fall
through to the push direction: Settings entered from the right and Back slid the
dashboard in from the right too. A non-tab pop now travels right, so the popped
page leaves to the right and the page underneath enters from the left. A tab move
slides on `FastSpatialOffset` rather than the route token: it is a control the
reader can chain faster than any animation — hold, swipe twice — and on the calm
spring the first slide is still travelling when the second starts, which reads as
a stutter rather than a switch.

The rows the bar floats over leave it room with `mainBarClearance()` — the bar's
86dp plus the device's own navigation inset, read at draw time rather than
assumed, so a gesture bar, a three-button bar and a cutout each get their own
answer. The profile reserves it only where the bar is really drawn: on the
viewer's own profile. A scanned or followed profile is a pushed screen with no
bar and reserves the system inset alone, which is why the flag travels as a
`CompositionLocal` rather than through four tab signatures. The tier list's
library reserves it too, now that the bar is drawn there; without it the last row
of lists ended underneath the capsule.

**The bar can float above the inset.** Settings → Interface has a 0–24dp slider
(`NavBarLift`, `LocalMainBarLift`) that moves the bar up from the device's
navigation inset, and the two mini layouts in the same card move with it while
the finger is down. Three readers have to agree, so the lift is one composition
local rather than a parameter: `MainBar` pads its own bottom, `mainBarClearance()`
adds the same dp for every page's scroll, and the dashboard's snackbar and the
profile's list padding — the two places that read `MainBarClearance` directly
because the Scaffold already paid the inset — add it themselves. A lift applied
to only the bar would draw it over the last row of every list; one applied to the
clearance but not the bar would leave a hole. The preference is clamped on read
and on write: a hand-edited value must land on the ceiling rather than push the
bar into the page. The slider keeps a local draft while dragging and writes on
release, because a DataStore write per frame would make the drag the stutter. The
shipped 0dp is exactly the old position.

**The chrome reads the route in its own scope.** The bar and the joke toast are
`MainBarHost` and `JokeHost` in `ui/navigation/MainChrome.kt`, and each calls
`currentBackStackEntryAsState()` itself. They used to be inlined in
`AppNavigation`'s `Box`, in the same composition scope that calls `NavHost`, so
every push, pop and tab switch invalidated that scope and re-ran the graph's
destination table to move two overlays. The route read now belongs to the host
that uses it: a route change recomposes a bar and a toast, not the graph. The
split is also a file boundary — `AppNavigation` is the destination table, this is
what floats above it — and it is the first step of the tracked split of that
file.

**The navigation graph is split by destination group.** `AppNavigation` used to
define every destination inline in one function, putting twelve unrelated screens
and their captured dependencies in a single ~1,100-line file. Each group lives in
its own `NavGraphBuilder` extension now (`AuthNavGraph.kt`, `DashboardNavGraph.kt`,
`ProfileNavGraph.kt`, `TierListNavGraph.kt`, `LibraryNavGraph.kt`,
`StudioNavGraph.kt`, `SettingsNavGraph.kt`), with `WidgetSync` and
`RestoringPlaceholder` hoisted. Captured dependencies are passed as parameters,
keeping every destination file under 200 lines and `AppNavigation` at 557 lines.

**The shape scale publishes the official Material 3 steps.** The app used to run
a custom 6 / 10 / 14 / 18 / 24dp scale beside hundreds of one-off radii.
`ExpressiveShapes.kt` now names the ten-step Material 3 scale (0 / 4 / 8 / 12 /
16 / 20 / 28 / 32 / 48dp plus full), exposes ready-to-use `Shape` tokens, and
wires every slot material3 1.5.0 provides; `ExpressiveShapesTest` pins the
values, order, and capsule geometry. The full system is documented in
`MATERIAL3_EXPRESSIVE.md`.

**The Library moved out of the profile for it.** The list was the fourth tab of
every profile, including a stranger's, which made the thing a reader consults
most often one tap deeper than the least — and spent a tab of every profile on
the one list that profile was least likely to be opened for. The grid itself is
unchanged (`ProfileLibraryTab`, still in `screens/profile/`), and so is its
memory: the media type, filter, sort and its direction are resolved above the
route and restored on return, along with the place in the grid. The anime half
costs no new request — it is the same `user:<id>` list the dashboard already
fetched, which is why the identity travels as the viewer's id rather than their
name: the by-name key would miss that cache and re-download the app's most
expensive query. Manga is still fetched the first time somebody filters to it,
behind a spinner on that chip, and never again.

**A failure on one of these pages is a sentence, not a scene.** The full AniList
failure theatre — the broken heart, the probe's status strip, the joke and the
"go touch grass" off-ramp — was shared by the dashboard, the Profile and the
Library, on the theory that one failure should look the same everywhere. It read
correctly on the dashboard, which has nothing else to show, and wrongly on the
other two: it arrived over content the reader had been reading a second earlier
and pushed the only control that helps below a screenful of animation. The
theatre now belongs to `ApiFailureBody` on the dashboard's error screen and to
the Settings connection check, which reuses the same heart scene; Profile and
Library draw `ProfileErrorView`, which is the same `friendlyCopy()` words
(headline, detail and one quip) with the two honest exits and no scene. That view
is the shared one: the Library route's pre-`ViewModel` fallback, where the
viewer query itself failed, uses it too.

**A joke turns up above the bar, now and then.** `JokeToastHost` is mounted by
`AppNavigation` next to `MainBar`, so it exists only on the pages the reader
allowed — the bar's pages by default, everything except login when they
pick Everywhere — and never over the sign-in screen. Pace, dwell, edge, tones and
the extra moments are the reader's, stored in `JokePreferences` and described in
`JokeSettings`; the shipped defaults wait 1.5–4 minutes for the first line and
4–15 for the rest, keep a line up for five seconds, and draw from every tone. Its
pool is `AppJokes`, a plain object with no Android imports so `AppJokesTest` can
pin the things a review cannot see: that no line is duplicated, that every tone
has enough lines to stand alone, and that a tone filter only ever draws from its
own list. The wait runs inside a resume gate, so a joke cannot come due while the
app is in the background and be waiting when the reader returns.

---

## The profile screen

Four tabs — Home (identity, bio, pinned favourites), Activity (calendar and
paginated list history), Stats, and Social — switched from directly under the
profile's top bar, and a fifth, List, appears only on somebody *else's* profile
(below). They used to be a capsule at the bottom edge of the screen,
which the app's main bar owns now; two bars stacked at one edge would be two
answers to one question. Each tab keeps its own scroll position across a tab
switch, because `AnimatedContent` disposes the tab it animates away from and
anything remembered inside it dies with it; the state saved *inside* a tab — the
Social tab's search text, its A-Z switch, its grid-or-list choice — survives for
the same reason, through a `SaveableStateHolder` keyed on the tab index, because
the transition disposes the tab and `rememberSaveable` alone could not tell one
tab's saved values from the next tab's.

**A profile paints after one request.** The overview — identity, bio, favourites,
and AniList's own aggregates — is published the moment it arrives. The media list
is merged in behind it, because it is one request per 500 entries and, on a
profile, only Stats reads it; the profile used to wait for the whole download
before drawing a bio that had already come back. Between the two publishes
`UserOverviewUiState.Success.isLibraryLoading` is true, and Stats renders "still
counting" rather than a tally of zero — an empty list is a real answer for an
account that tracks nothing, so the flag, not the emptiness, is what the screen
reads.

**That download is now the tab's to ask for, and only on somebody else's
profile.** `domain/usecase/ProfileLibraryAccess.kt` decides it: the reader's own
list still comes with the profile, because the main bar's Library page renders
`libraryAnime` and has no trigger of its own; a stranger's waits for the tab that
shows it (Stats or the borrowed list), because forty sequential chunk requests is
a bill the reader who came for a bio never agreed to pay. The same flag covers a
third state now — not "counting" but "nobody has asked yet" — and
`UserOverviewViewModel.loadAnimeLibrary` is the one call that clears it, guarded
against re-entry the same way the manga fetch is. The by-name routes get the id
back from the overview (`updateUserId`) for the manga half only: `getUserMangaList`
is addressable by id alone, while the list and profile keep fetching by name so
they hit the `userName:` cache entry the dashboard already filled.

**Another person's list is a fifth tab, on one condition.** `ProfileLibraryTab` is
reused rather than rewritten, and `canBrowseProfileLibrary` refuses it for the
reader's own profile and for the demo — their list is the bar's page, and two
doors to it would be two remembered views behind one label. The condition the
reuse has to honour is *whose* view the chips write to: `borrowedLibraryView()`
hands a borrowed grid a store that forgets, because pointing it at the reader's
`LibraryPreferences` would both draw a stranger's grid in the reader's own
"manga, by score" and write the stranger's sort into the store the reader's
Library page opens from.

**The Social tab's two lists are one job, and one failure.** It fetches followers
*and* following because the reader is one tap from switching, so `SocialState`
carries both: `isRefreshing` keeps the rows already on screen through a re-fetch
(skeletons over fifty people read as the data being lost), and `failedList` with
`failureMessage` attributes a refusal to the half it happened to instead of
replacing the grid being read with an error for the one nobody asked for.
`domain/usecase/SocialFetchPolicy.kt` holds the two rules that keep that to one
pair of requests per visit: entering asks only when nothing is on screen, nothing
is in flight and nothing is failing (a failure stays behind its own retry button),
and a chip tap during a fetch moves what is *shown* rather than cancelling the job
that already answers both. The unresolved-id case publishes an `Error` and not a
`Loading`, because `Loading`'s only exit is the answer to a request that branch
never makes — a permanently spinning tab.

The two halves no longer hold the shown grid until the slower prefetch lands: as
soon as the selected list answers, while the other is still pending, the job
publishes that half as a refreshing `Success`. A failure is still left to the
final state so its `failedList` attribution is unchanged, and changing the
profile drops the previous account's rows to `Loading` before fetching so they
cannot appear behind the new header. Both lists are snapshotted under
`SNAPSHOT_SOCIAL`, written with the same clock reading as the memory entry and
dropped by a follow toggle or sign-out. The Mutuals and One-way viewpoints and the
relationship badges are pure functions in `domain/usecase/SocialPeopleViews.kt`;
the UI hides them while `failedList` is set, because a missing half would turn
every follower into a false "not mutual".

**A profile route says *who*, and "nobody" is an answer.** Three routes reach this
screen — the viewer's own, a scanned username, and `profile_id/{userId}?name=` for
anybody tapped in the Social grid. The by-id route used to read
`getInt("userId") ?: 0`, which turned an unfilled route into a live request for
AniList user 0: a real account, with a real bio and a real name, painted as the
person the reader tapped. `domain/usecase/ProfileIdentity.kt` replaces that — a
non-positive id is not a person, a name with no id still is (fetched by name), and
a route carrying neither is reported as a failure that cannot be retried, because
retrying it would ask the same question of nobody. The name travels with the id
because the tapped row is the only place in the app holding both: it fills the top
bar on the first frame instead of reading "Profile" for a round trip, and it is
half of the ViewModel key — `profileViewModelKey` needs name *and* id, since two
accounts can share a display name and a scanned profile has no id at all.

**Every favourites row on Home opens something.** Anime and manga open the title
page, characters and staff hand off to the browser, and the studios were the only
row that went nowhere — drawn as a `Text` inside a tinted capsule, so a chip
indistinguishable from a control that did nothing on tap. Each studio chip now
opens that studio's page, the same `(Int, String?)` pair the title page's own
credits hand to the same route, and says whether it animates or publishes (a
distinction the studio page leads with and a name alone does not carry). A chip
with no id is drawn as text rather than as a button that cannot work — AniList's
favourites always carry one, a fixture need not. The overview now fetches
`favourites` and `siteUrl` on the studios as well, because the studio page leads
with both and re-fetching them on arrival would break the one-request bargain
above. `FavouriteStudioChipTest` pins the query *and* the three-hop wiring, since
the likely way this breaks later is a new caller omitting the callback and
inheriting the no-op default.

**The anime theme is Material You, seeded from the cover.** AniList's
`coverImage.color` is one server-computed average of the whole file, and it is
frequently the background wash rather than the artwork, so the app used to theme
itself from a colour the reader could not see. The seed now comes from the cover
pixels: `CoverColorRepository` asks Coil for a 96px software decode (memory- and
disk-cached, the same URL the hero is already loading), `CoverColorQuantizer`
bins opaque pixels into a 5-bit histogram and ranks the bins with Material 3's
`Score` rules — chroma is rewarded, hue is scored by a 15-degree neighbourhood so
a gradient counts as one region, and anything below chroma 5 is dropped. A grey
cover therefore produces *no* seed and falls back to AniList's field, then to the
brand blue, rather than inventing a grey theme.

The seed feeds a pure-Kotlin HCT/CAM16 port (`domain/color/Hct.kt`) that builds a
Material 3 tonal-spot scheme: primary, secondary, tertiary, neutral and neutral
variant palettes sampled at fixed tones — 40/80 for primaries, 10/90 for
containers, 6/98 for surfaces, 30/80 for secondary text, 50/60 for outlines — and
all 48 `ColorScheme` roles are generated for **both** light and dark — the 36 that
follow the mode and the 12 fixed ones Material keeps at tones 90/80/10/30 in either.
The error palette stays red whatever the show. The anime layer no longer forces dark mode:
it follows Light/Dark/System, and the scheme cross-fades through
`AnimatedColorScheme` instead of cutting. Surfaces take the show's hue only for
the anime layer (`tintSurfaces`); the custom accent in Settings shares the builder
and is a standing preference, so it must not repaint surfaces the user did not
ask to change (`appBackgroundColor` exists to move the background on purpose).

**The immersive layer and the retained colour are two different things.** They
used to be one stored boolean, `anime_theme_active`, which answered "may a detail
sheet recolour the app" and "is the app recoloured right now" at once — and both
answers were wrong half the time. A retained colour left the *immersive* layer
switched on, so the show's hue stayed in every surface, container and outline on
every screen and came back on the next launch: the reader kept the accent, but the
app kept the tint too, which is exactly what a standing preference is not allowed
to do. A temporary colour was worse. Its revert timer is an in-memory coroutine,
the flag is on disk, so killing the app before the timer fired left a "5 minutes"
tint applied with nothing left to clear it, until the next title overwrote it.

Now `ThemePreferences` stores the switch (`anime_theme_enabled`, read from the old
key until the first write) and holds the applied layer in a process-scoped
`StateFlow`. `applyAnimeColorLayer(hex, retain)` is what a sheet does on opening;
`clearAnimeColorLayer()` ends it on closing. A third stored key,
`anime_theme_retained_color_hex`, records that the current accent *is* the anime's,
which is what lets turning the feature off take back that colour and leave a hue
the reader chose alone — the old code guessed by comparing hexes, so a custom
`#7FA9D4` could be deleted by a cover that happened to share it. Anything on a
timer now dies with the process, which is the honest lifetime for a preview.

**Retention has to keep the background, and that is a correction to the design
above.** The first version of this split was defensive in the wrong direction: it
kept the colour as an accent and deliberately dropped the tinted surfaces, so the
reader who opened a reddish show watched the app go red and then watched every
surface snap back to the brand navy on the way out. Retain, to someone who chose
it, means "keep what I am looking at" — and the thing they are looking at is the
background. So the theme now seeds its tinted scheme from
`anime_theme_retained_color_hex` whenever no sheet is open, and the live layer is
only what makes the same colour arrive *before* the marker is written. The two
lifetimes still differ, which is the part that was right: the layer is process
state, the marker is on disk, and the marker is the only one that can survive a
restart. `MainActivity` gates the marker on the feature *and* the retain switch, so
a marker left by a downgrade cannot outrank the reader's own palette, and the exits
that remove it (feature off, Retain off, an explicit accent, Reset appearance) are
the same ones that were already there. Retention and the timer stay mutually
exclusive: off means the sheet is a preview and the app returns to its own theme.

**The retained tint has a strength because full and accent-only are both honest.**
`RetainedTint` (Subtle 0.35, Balanced 0.7, Full 1) is stored beside the retain
switch. It is applied only in the retained branch, by blending the generated
scheme's neutral roles toward the palette (or the custom accent's own neutral
surfaces) while every accent and container role stays the cover's. While a sheet
is open the layer is always full strength - a preview that disagrees with the
sheet is not a preview - and a strength of 1 is the old behaviour exactly. This is
why the blend is at the theme boundary and not in `MaterialColorSchemes`: the
tonal ladder still generates a contrast-safe scheme, and the setting only decides
how much of it the background keeps.

**A colour has one spelling, and the retention bookkeeping compares colours.**
AniList's `coverColor` is lowercase while the cover quantizer writes uppercase, so
the same colour could be stored two ways - and the claim checks compared strings.
A marker written `#ff7fa9d4` therefore did not describe an accent stored as
`#7FA9D4`: releasing the anime's claim left the accent behind, and an accent
written in the other spelling could keep a claim that was no longer true. Every
writer now goes through `ArgbHex.normalize`, the marker is normalised when it is
read, and ownership is decided by `ArgbHex.sameColor`. That also made the "an
explicit pick is the reader's" rule honest: picking the exact colour a show kept
used to leave the marker in place, so the next Retain-off deleted the accent the
reader had just chosen. `format` keeps the alpha byte now; it used to drop it, so
a translucent colour was altered by its own round trip.

**A guess is not a kept colour.** Retain means "keep what I am looking at", but a
title with no cover seed and no AniList colour still needs *a* colour for its
sheet, so the effect falls back to the brand blue. That fallback used to be
written through the retention path, which replaced the show the reader had kept
with a blue no cover ever had. It previews while the sheet is open and no longer
claims the accent, and the poster-colour card names the kept hex as well as the
live one.

The seed's own tone is normalised on the way out as well. `CoverColorQuantizer`
scores pixels by chroma and population, not by tone, so a night-sky cover legitimately
wins on a near-black bin — and the app then painted that pixel as a swatch. The
Settings chip and the hero's placeholder and shadow ask
`MaterialColorSchemes.accentFor(seed, dark)`, the tone 80/40 the scheme itself uses
for `primary`, so the colour a reader is shown is the colour the app is drawn with
and neither can be a black box on a black sheet.

The tone ladder is also the accessibility argument: tone in HCT is CIELAB L*, so
`onSurface`/`surface` and every container pair keep their contrast for a yellow
cover exactly as for a blue one, and `readableOn` flips the foreground when a
hue's tone 40 is too bright for white. `MaterialColorSchemeTest` pins Google's
own `#6750A4` values and AA contrast across hues, `CoverColorQuantizerTest` the
image path, `AnimeThemeSurfaceTest` the tint/surface invariant, and
`AnimeCoverThemeWiringTest` the `isLoaded` race that used to make the feature
work only when DataStore beat the tap.

**One vocabulary for AniList's six list statuses.** `MediaListStatus` has exactly
`CURRENT`, `REPEATING`, `COMPLETED`, `PLANNING`, `PAUSED`, `DROPPED`, and four
surfaces used to keep their own private copy of what those words mean: the entry
editor's picker, the Library's filter chips, the Stats tab's tally and the tier
board's filter sheet. They drifted — the editor and the chips called `PAUSED`
"Paused" while the tally called it "On-Hold", so a status you had just set was
not findable under the name you had given it. `domain/list/ListStatuses.kt` is
the one table now, and it carries *both* spellings per option because AniList
models one enum for anime and manga and nobody says they are watching a book;
callers pick with `labelFor(isManga)`.

The same table is what makes the Library's chips work on old data. The chips used
to compare the raw status string, so an entry recorded under API v1's `ON_HOLD`,
or a cached `WATCHING`, or v1's seventh status `CLEARED`, matched no chip and
vanished from every filter while still counting under "All". `normalize` folds
those aliases onto the six; an unknown token still matches nothing, because
filing a status this build has never seen under its nearest neighbour is a lie
about the entry. The activity feed is deliberately *not* in the table: a list row
says a title *is* "Watching", the feed says the reader "Watched" it, and those
are different sentences about different things.

**The shimmer measures its own box.** `rememberShimmerPhase` publishes a fraction
and `shimmerBackground` scales it, because the sweep used to run between two
absolute pixel constants with a fixed 300px bleed: on a 100dp chip the highlight
crossed in a tenth of the cycle and on a tablet card it never reached the far
edge at all, so the same skeleton looked half-painted at one width and strobed at
another. It also branches on `MotionStyle.INSTANT` like every other loop in the
app — the one control the reader has over motion had no idea the most
constantly-drawn animation in the app existed — and it sweeps linearly, because
ease-in-out braked into both edges, which read as the highlight stopping in the
middle of a card and starting again.

**Bios and every other AniList document are rendered by NovaMarkdown**
(`ui/components/novamarkdown/`). The old renderer was a regex pipeline that read
the site's HTML-shaped output. NovaMarkdown reads the *raw* Markdown
(`User.about(asHtml: false)` in `GraphQLQueries.GET_USER_OVERVIEW`) and builds
an AST the Compose layer draws; the profile's display source is AniList's HTML
(`about(asHtml: true, htmlVersion: 2)`), parsed by `NovaHtmlParser.kt`. Version
2 matters: the default converter can return block Markdown untouched inside
`<center>` (Kaero) or wrap a bio in invalid `<b4>` tags, while v2 converts
headings, links and images into HTML. `novaDisplayDocument` still falls back to
the Markdown when cached or malformed HTML yields nothing or speaks Markdown.
The `htmlVersion: 2` query argument and the `options { profileColor }`
selection follow Dantotsu's `userInformation()` query in
`ani/dantotsu/connections/anilist/anilistGraphql.kt` and its
`getUserProfile()` query in
`ani/dantotsu/connections/anilist/AnilistQueries.kt`, from
[Dantotsu](https://github.com/itsmechinmoy/Dantotsu), an amazing app by
[itsmechinmoy](https://github.com/itsmechinmoy), under the Unabandon Public
License (UPL, incorporating GPLv3). Dantotsu's `AniMarkdown.kt` also supplies
the behaviour for raw `~!secret!~` / `~!{label}…!~` spoilers (the regex and
label grammar are adopted in `NovaMarkdownElements.kt` and applied to HTML text
nodes in `NovaHtmlParser.kt`), legacy `<div class="youtube" id="…">` bios
(recognised through the same safe YouTube-id gates as the other embed forms),
and the profile highlight palette (`NovaProfileAccent.kt`). Those pieces were
reimplemented for NovaMarkdown's AST and Compose renderer rather than copied
as a regex-to-HTML pipeline: labels are validated instead of escaped into an
attribute, `<code>` stays literal, unknown/malformed accent values keep the
app theme primary instead of falling back to Dantotsu's blue, and unsafe
YouTube ids are dropped. No upstream query code or renderer file was copied;
the existing Dantotsu credit and `THIRD_PARTY_NOTICES.md` remain in place.
The parser is split by responsibility:
`NovaMarkdownParser.kt` owns normalisation and the block walk,
`NovaMarkdownElements.kt` owns spoilers, lists, tables, images, videos and HTML
attributes, `NovaMarkdownInlineParser.kt` owns emphasis, links and inline
spoilers, and `NovaMarkdownSyntax.kt` holds the one copy of every pattern.
Headings, setext titles, checklists, code, quotes, `~~~` centring, `img220(url)`
and `img50%(url)`, `youtube()`/`webm()`, AniList link cards and all three HTML
spoiler spellings are supported.

**Alignment is a property of the block, not a wrapper.** Dantotsu's renderer
turned `~~~…~~~` into `<align center>`, which is not an HTML element, and a
container that only sets `TextAlign` centres the text while leaving an image or
a card flush left. Every `NovaBlock` carries a `NovaAlign`, so the paragraph, the
image and the preview card each honour the same value. That is what makes a
centred banner and the text beneath it line up.

**A spoiler is one control that toggles.** The collapsed chip reveals the block,
and the same chip says **Hide spoiler** to close it; the revealed text itself
takes no tap, so a thumb resting on the card does not dismiss it and a link
inside can still be opened. The inline form is a `LinkAnnotation.Clickable` over
the obscured run, with `rememberSaveable` indices so a revealed sentence survives
the list item being recycled. A block's payload is parsed as a full document, so
a heading, list or image behind the lid reads like the rest of the bio.

**Live SVG cards are the one leaf that is not native.** AniList profiles embed
stat cards and banners that nest `data:` SVG images, embed WOFF2 fonts and use
CSS animation and filters. AndroidSVG implements none of the nested-image or
font parts, so those cards arrived as an empty frame. NovaMarkdown fetches the
SVG, strips scripts, event attributes and `javascript:` hrefs, and draws it in a
transparent, JavaScript-disabled WebView with file access, navigation and
network mixing refused; the view is disabled so the Compose card still owns the
tap and the list still owns the scroll. Everything else stays native. A failed
fetch falls back to Coil, which still carries `SvgDecoder` for flat SVG.

**A live card is rendered once and then it is a picture** (`NovaSvgRaster.kt`).
Chromium was the right engine and the wrong thing to keep in a `LazyColumn`: each
view is a renderer with its own surface, it repaints on every frame of an
animated card, and the list disposes and rebuilds it whenever the bio leaves the
viewport — so scrolling past three stat cards and back paid for three page loads,
in the middle of a fling, and a profile with a decorated bio scrolled like mud.
The card is now captured to a bitmap after the page's first committed frame, the
`AndroidView` is released (`stopLoading` then `destroy`), and from then on the
card is an `Image`. Two things make that safe: the capture switches the WebView to
the *software* layer type first, because a hardware-accelerated Chromium draws
into its own surface and `draw` into a software `Canvas` then comes back empty;
and the result is sampled for ink before it is used, so a card that did not paint
keeps its WebView instead of being replaced by a blank. Three attempts over about
a quarter of a second cover late fonts. A card drawn at a new column width (a
rotation, a fold, a split screen) is captured again — `novaSvgRasterKey` carries
the slot size for that reason, since keyed on the URL alone a rotation would
stretch the old capture.

**A card that animates is not captured at all** (`NovaSvgAnimation.kt`). The
capture runs a fraction of a second after `onPageFinished`, and these cards
routinely animate themselves in — a bar growing from zero, a panel fading up, a
strip scrolling its text — so the frame it landed on was whatever the animation
was doing at that instant, frequently an empty or half-drawn card shown as a
broken image for as long as the bio is open. `novaSvgIsAnimated` reads the
sanitised document for the two ways an SVG moves without script: SMIL
(`<animate>`, `<animateTransform>`, `<animateMotion>`, `<animateColor>`, `<set>`)
and CSS (`@keyframes`, an `animation`/`-webkit-animation` declaration), the latter
only inside a `<style>` block or a `style="..."` attribute — a caption that reads
"animation: the art of moving things" is still one picture. CSS *transitions* are
not matched: they need hover or focus, which a disabled WebView in a scrolling
list never gets. An animated card keeps a real renderer, and that renderer exists
only while the card overlaps the window, so scrolling away disposes it and
scrolling back restarts the animation rather than resuming it — the honest half
of the trade, since a restarted loop is invisible next to a card frozen on its own
first frame. `novaSvgCanBeCaptured` is the single decision: capture when the card
is static *or* when the device has stopped animating things
(`ValueAnimator.areAnimatorsEnabled`, the same check the app's own motion already
obeys), because a reader who switched motion off did not ask for a remote banner
to ignore them.

The two caches behind it are byte budgets, not entry counts (`NovaByteCache.kt`).
Twelve retained documents at the 2 MiB fetch ceiling was 48 MiB of UTF-16 heap for
a bio nobody was looking at, and the raster cache is the same question with
different numbers (8 MiB of markup, 32 MiB of bitmaps). The newest entry is never
evicted for exceeding the budget alone — throwing away what was just paid for
would make that card re-render on every pass — and identical cards share one
in-flight request rather than downloading the same banner twice, concurrently,
while the reader waits for both.

**One provider, every markdown surface.** A cover card is only half a card
without its poster, and the poster is a *request*: the document is parsed, the
media links are collected, and the repository is asked for all of them at once.
That plumbing used to be per-caller, and the surface nobody had wired was the one
that needed it most — a person's biography drew every AniList link as a badge in
an empty frame while the profile's About card beside it drew posters, because
only the latter had been given a loader. It is two `CompositionLocal`s now:
`ProvideNovaCovers` is called once, at the app's composition root, and
`NovaMarkdownWithCovers` is the only call a renderer needs — it collects the
keys, asks once, and draws. `LocalNovaMediaCovers` is null when there is no
repository (a demo), and a null loader is a real answer: the cards fall back to
the badge rather than pretending a request succeeded. The fetch is keyed on the
*keys* and the loader, not on the parsed nodes — an edit that only changes the
prose around the same links must neither re-request the posters nor clear the
ones already drawn. Character, staff and studio cards resolve through the same
provider, because a title's poster beside a character's raw heading is a worse
card than either one alone.

**The comment thread is a place you can manage, not just read.** Replies hang off
an activity and are fetched when the sheet is opened, with the composer in the
same list. A comment can be liked, and the viewer's *own* comments can be
rewritten or deleted: `SaveActivityReply` with an `id` is the schema's update and
`DeleteActivityReply` is its own mutation. The like and reply controls are one
declaration (`EngagementAction`), not two copies free to drift. Both are gated on the signed-in
viewer's id — the sheet checks it to decide whether to draw the menu, and the
thread's store checks it again, because the server refuses a comment that is not
yours and the UI should not invite the tap. The thread's state lives in
`ui/viewmodel/CommentThreadStore.kt` rather than on `UserActivityViewModel`: the
feed and the thread are two state machines that happen to share a profile, and
the one thing they exchange is the card's reply count, which the store reports
through a callback. A posted comment scrolls itself into view, keyed on the id
the store recorded rather than on the list growing — a thread that merely
*loaded* must not jump to its last comment. Dismissing the sheet is one drag
away from opening it, so the store keeps the thread it just closed and seeds the
next open with it: `isLoading` is then false and `isRefreshing` true, the rows
stay on screen while the fetch runs, and a failed fetch leaves them in place
under a retry banner instead of replacing the conversation with an error. Only a
thread with no rows at all gets the full-screen failure. The two engagement
sheets, the activity feed and the Social tab draw a shimmering sketch of the rows
that are coming instead of a spinner in an empty page (`ShimmerBox`,
`ui/components/ShimmerLoading.kt`).

**Stats is why a profile fetches the list at all.** AniList publishes no
aggregate for country of origin, release year, watch year or episode counts, so
the Stats tab forces the whole anime list to be fetched and chunk-merged — and
the profile used to discard all of it once it had tallied what it needed. The
same list is what the Library page reads (see [The main bar](#the-main-bar)),
which is why it costs no request of its own; manga is the one half nothing else
needed, so it is fetched the first time somebody filters to it and then cached.

---

## The activity feed

AniList returns a person's activity as an `ActivityUnion`, and the feed asks for
the two members it renders: the two list types (`ANIME_LIST`, `MANGA_LIST`) and
`TEXT`, newest first. The repository then drops anything it cannot draw: a union
member that slipped past the server-side filter, and a list update whose media
has since been removed. That filter is right — a blank card is worse than no card
— but it used to make the feed's *pagination* wrong. The ViewModel treated a page
shorter than 25 rows as the last page, so one removed title could end a history
that still had entries behind it, and the tab showed nothing to explain the stop.

`TEXT` was missing for the feed's whole first life, which meant a person's status
posts — the part of the profile where they actually talk — never appeared on the
tab built to show their activity. The feed was only ever showing list updates.
One flat model now reads both members: a list update has `media` and `status`, a
text post has `text` and no media, and `ActivityCard` picks the card shape from
exactly that. `MESSAGE` stays out — it is a site message between two users, and a
private message on a public tab is not a feed. The body alone cannot tell a
message from a post (both have `text`), so the model reads the union's
`__typename` as the discriminator; `type_in` already excludes `MESSAGE`, and the
typename is the second line of defence for a response that ignored it.

The three engagement documents (`GET_ACTIVITY_REPLIES`, `GET_ACTIVITY_LIKES`,
`TOGGLE_ACTIVITY_LIKE`) each fragment *both* members. They fragmented only
`ListActivity`, so opening a text post's thread or likers answered with an
object that had no selected fields — an empty sheet over a post that has
comments. Liking a post worked; reading what anyone said about it did not.

`GET_USER_ACTIVITY` now asks for `pageInfo { hasNextPage }`; `perPage` is a
variable so the document and the repository's page size cannot disagree; and
`UserActivityPage` carries AniList's own answer up to the ViewModel, which pages
on that boolean and never on `activities.size`. A response without `pageInfo`
falls back to the unfiltered row count — the best remaining guess — but the
document makes that fallback unreachable in practice. `Page.pageInfo` is the
signal AniList's pagination guide names, because `total` and `lastPage` are
documented as unreliable.

A refresh follows the same principle. When the feed already has rows, refreshing
keeps them (`Success.isRefreshing`) and swaps the new page in when it lands; a
failed refresh leaves the rows and puts a retry row above them
(`Success.refreshError`). Only a first load may show the skeleton, and only a
first load that fails may replace the tab with the error state. The profile's
page-level refresh button calls `refreshIfStarted()`, so tapping it on Home does
not spend a request on a feed nobody has opened.

---

## The tier list

`domain/tier/` holds the rules, the geometry, the storage format and the exporter
as pure Kotlin with no Android or Compose imports, so the whole arrangement is
testable without a device. The profile's top bar opens it from a small trophy
beside the name — and **only on your own profile**: the ranking is stored against
the signed-in account, so it means nothing on somebody else's, which is why the
control is hidden off your own rather than shown and re-explained. The Library's
card and the bar's own Tiers tab open the same route; see
[The main bar](#the-main-bar) for why all three doors go through
`navigateToMainTab` and why the bar hides only over an open board.

### Two shelves, because the ids collide

AniList numbers anime and manga independently, so media id 1 is both *Cowboy
Bebop* and *Monster*. A board that ranked both at once would key two titles under
one number: the second placement would overwrite the first, and an export would
draw one title's poster under the other's name. So the pool is a property of the
list rather than of the screen. `TierMediaType` lives on `TierListDocument`
(encoded as a sixth codec line, defaulting to anime so every five-line document
written before manga was rankable still opens), `TierCandidate` carries its own
type, and `TierFilter.mediaType` rejects the other pool inside `allows` - which
means the board, the tray, the filter sheet's match count and the seeding pass all
ask the same question.

The library's Anime | Manga switch chooses which shelf is showing. `TierLibraryPools`
keeps two nullable pools and never concatenates them; null is "not asked yet" and
an empty list is "asked, and there is none", which is what lets the manga half be
fetched the first time its shelf is opened rather than at launch - it is a second
request against AniList's 30-a-minute budget that half of all visits never need.
The pools are their own type rather than fields on the ViewModel because the two
answer different questions ("what can be ranked" versus "what is open"), and
`TierListViewModel.candidates` is the single place that picks one by the open
document's type.

The studio filter is anime-only for the same kind of reason: AniList files
animation studios, publishers and magazines under one `studios` connection, so an
anime studio selection applied to a manga board would hide every manga in it. The
selection is kept on the filter and simply not applied, so going back to an anime
list restores what the reader left there.

### Lists are saved projects, and the screen opens on them

The trophy opens a **library**: the lists you have, with the one you opened last
offered to carry on with, a button for a new empty one, and rename/delete on every
row. Picking one opens its board. There is one route and one piece of state
behind that choice (`opened == null` is the library), so a deep link, a restored
back stack and the system back gesture cannot disagree about where they are.

Each list is a `TierListDocument` — an id, a name, its tiers and its placements —
stored under its own key, with an index of ids beside it. That is deliberate:
`Preferences` is an unordered map, so enumerating its keys would hand the library
whatever order the file happened to be written in, and an interrupted delete
would leave a document behind that still looked like a list. Writes are per
document, so editing one list cannot rewrite another, and every edit is one
`edit` transaction — a removed tier and the placements it drops are no longer two
writes that could be separated by a crash. The list that existed before this
change is migrated into the library once, from the two legacy keys, which are
then left in place as the only copy of an upgrade that cannot be repeated.

### A restore merges, because a backup is not a delete

An app backup is a snapshot of the tier store, and restore used to replace that
whole DataStore file. A list made after the backup, or an edit made after it, was
gone as surely as if it had been deleted. Restore now merges the staged backup
with the live library before the file replacement: local lists survive, lists
that exist only in the backup are added, and the newer copy of a shared list wins.
`deleted_ids_v1` is the exception that makes the merge honest - a list the person
deleted on purpose stays deleted even when an older backup still contains it - and
a newly created list clears the tombstone when it reuses that id.

The Android auto-backup rules carried the same mistake in a different form: they
excluded the whole `datastore/` directory to keep the OAuth token off a backup,
which also kept every saved ranking off a phone transfer. They now name the token
and first-run files individually. The in-app restore is the one path that can
overwrite a newer local snapshot, so it is the one path that merges.

### Every edit is undoable, and the undo is the previous document

The ViewModel keeps a bounded stack of the documents as they were. A snapshot
rather than a delta, because a delta has to be inverted correctly for a move, for
a removal that dropped entries filed under the removed row, and for a seeding —
and the one that is inverted wrong corrupts the list silently instead of failing.

The snapshot is read *inside* the store's write transaction, which is what makes
it exactly the state the edit replaced: a snapshot taken by the caller can be one
write behind, and undo would then jump back past work the person wants to keep.

### Dragging is positional, and reaches past the screen

A drop names a tier **and** a tile to go above, so dropping a poster between two
others means what it looks like. A caret marks the seam it will land on. Holding
a tile within 72dp of the top or bottom of the viewport scrolls the screen at up
to 9dp a frame, scaled by how close the finger is, and the ghost is translated by
how far the board has moved since the tile was picked up — without that half, the
tile slides out from under the finger exactly when the drag is longest.

One layout is computed and read by every renderer — Compose, the PNG exporter and
the SVG writer — rather than each arranging the list for itself. Independent
arrangements are how an export ends up with the labels in a different order from
the screen it came from, and the bug is invisible because the exported file
looks fine.

### The lock is a mode, not a gesture switch

The lock used to disable the long-press drag and nothing else, so a "locked"
board still opened the placement sheet on a tap and still accepted a drag out of
the unranked shelf. It is view-only now: the tile installs neither its press
spring nor its `clickable`, the shelf cancels any drag in flight and offers no
Browse, the Add pill is disabled, and the screen's tap handlers check the same
flag. Scrolling and pinching stay available because those are how a locked board
is read. It is still session state, not a stored display preference: persisting
it would leave a board that cannot be ranked after the next launch.

### Pinch is two fingers, and the export is up to 4K

The board's zoom used to be `Modifier.transformable`, which reports a one-finger
pan as movement and consumes it. That is why the board refused to scroll under a
single finger - the column above and below it scrolled while the board itself
felt frozen. A small `pointerInput` now only acts while two or more pointers are
down, so a one-finger drag reaches the screen's `verticalScroll` untouched; the
local zoom value is kept for the gesture because the composition's value is a
frame behind the next pointer event.

The posters on the board are decoded at a size from a ladder
(`tierCoverDecodePx`), not at the size they are currently drawn. `AsyncImage`
asks Coil for exactly its constraints, so a request per frame of a pinch
cancelled the previous one before it could finish, and `AsyncImagePainter` keeps
the last successful bitmap while the next loads - the cover on screen was the one
decoded at the previous size, stretched over a tile that had grown since. The
ladder rounds the request up to the next rung (1.4x apart), so the size only
changes about five times across 35%-200%, and it is always at or above the drawn
tile. The cost is bounded at 40% more pixels than the tile needs, which at the
overview zoom is 40% of a thumbnail.

The board's shareable export is a **PNG**, rendered from that same layout, at
1080, 2160 or 3840 pixels across. It is not a screenshot: a screenshot is the
viewport by definition, so a 300-title board would be forty of them at whatever
zoom the person last used. The output scale is the requested width first and the
heap second: `maxMemory * 0.33 / 4` bounds the bitmap's pixels, a failed
allocation halves that budget and retries, and only a board too tall for the
budget gives width back. Posters are requested at their drawn size with Coil's
memory cache disabled and released batch by batch after they are drawn, so the
peak is one batch rather than the whole board. The board's zoom is deliberately
not the export scale: 35% is a useful way to look at the board, not a useful
resolution to share. `renderTierListImage` reports progress through a `suspend`
callback, once when the layout is ready and then once per poster batch, and the
sheet draws it as a determinate bar: the fetching is the wait, so the batches are
the only place a fraction means anything.

Tile corners are a fraction of the tile's width (`tierTileCornerRadius`), not a
fixed radius. A constant 12dp is a rounded square on a 72dp tile and very nearly
a circle on a 25dp one, which is the "peeled" look the overview had at the 35%
zoom floor. The Compose board, the tray, the PNG exporter and the SVG writer all
read the same helper, and the SVG clips its `<image>` to the rounded rect because
an SVG image element has no corner radius of its own.

`domain/tier/TierListSvg.kt` remains the lossless vector writer — every glyph is
still text and every rule is still a rectangle, and posters are embedded as
base64 rather than linked. It is kept as the renderer `TierListTest` can assert
on without a device, and as the route to a printable export; the app's share
sheet uses PNG because every messaging app accepts it.

### A gutter label is not white on every colour

Every row's letters were `Color.White`, copied into the SVG palette and the PNG
paint as the same constant. On the palette's amber `#FFC53D` that is 1.6:1 - the
label the board exists to show was the least legible thing on it - and the grey
`#8E8E93` was 3.3:1, under the 4.5:1 floor the small count beneath it needs. Ten
of the twelve palette colours missed that floor; amber missed it by nearly three.

`domain/tier/TierLabelInk.kt` now picks between white and black by WCAG contrast
against the row's own colour, ties to white, and the board, the SVG writer and the
PNG exporter all call that one function rather than each carrying the constant.
Black is true `#000000` and not the export background's near-black on purpose:
indigo `#6366F1` is 4.70:1 against black and 4.04:1 against the near-black, so
"nearly black" is the difference between a palette that passes on every entry and
one that fails on the twelfth. The rule is a comparison, not a table, so a colour
the picker adds tomorrow is covered. `TierLabelInkTest` holds every palette colour
to the floor and pins the two extremes, and it asserts the SVG case too: an
exporter that silently kept white would disagree with the board it is a picture of.

The count under the letter was drawn at 82% of the label's ink, which is a second
contrast failure hidden behind the first: 0.82 of the *right* ink over violet is
4.05:1 and over indigo 4.10:1, back under the floor the ink was chosen to clear.
It is full ink now, quieter by being smaller - the same lesson as
[An alpha is not a contrast unit](#an-alpha-is-not-a-contrast-unit), one widget
further out.

### A pinch invalidates the board, not the page

The live zoom was a `var` in `TierBoardScreen`, and the screen's body read it to
build the toolbar's readout, the sheet host's data and the persistence
`LaunchedEffect`. Compose subscribes a composition to every state read in that
composition's scope, so every frame of a pinch recomposed the page - the tray, both
toolbars, the sheet host and its six-way switch - while the board it was all for
would have recomposed by itself anyway.

`TierZoomState` is a small saved holder in `ui/screens/tier/TierBoardZoom.kt`: the
screen passes it, the board and the stepper read `value`, and nothing else
subscribes. It saves as a `Float` rather than as state, so the saved zoom and the
stored preference are one number and one clamp. The board's measurement pass lost
its own per-frame list too: `TierGeometry` used to `remember` a `List<Slot>` - one
object per row and poster, rebuilt whenever the arrangement or the draw window
changed, which during a pinch is every frame - and now walks the same rows, tiles
and caret twice, once to measure and once to place. Two ordered walks over the same
`arrangement` cannot disagree with the content lambda; a second copy can.

### The name search matches words, not substrings

The filter sheet's field is not `title.contains(query)`. People type
`attack titan` for *Attack on Titan*, and a literal substring search finds
nothing because "on" sits between the two words. The query is split on
whitespace and every token has to appear somewhere in the candidate's
`searchKey` — a single lowercased haystack built once per title from the caption
and AniList's English, romaji and native names. That is also why the field keeps
the raw string while `TierFilter.allows` normalises it: trimming on every
keystroke made a second word impossible to type, because the space between the
words disappeared before the next letter arrived.

`searchKey` is a body property on `TierCandidate` rather than a function call in
the matcher. The filter runs over every title on every keystroke, so lowercasing
there was an allocation per title per character; built once, the whole dimension
costs no allocation at all. It sits outside the data class's `equals` because it
is derived text, not a second field to keep in step.

### A caption's length is one decision, and the exports used to make their own

`TierDisplay` carries a `TierTitleLength` beside its position. The board, the PNG
exporter and the SVG writer all read it through `tierCaption`, because the same
name cut in three different places is a file that disagrees with the screen it
documents. Two of those disagreements were shipped before it existed:

- **The SVG writer ignored the display entirely.** It drew a caption under every
  poster whether the board showed names, put them on the artwork, or asked for
the short form — and its own 22-character `truncate` was the only length rule in
the codebase. It reads `TierDisplay` now, draws the on-cover scrim, and clips that
  scrim to the same rounded tile as the artwork.
- **The PNG put the score badge through an on-cover name.** The board moves the
  badge to the bottom corner when the title is across the top; the export kept it
  at the top. It follows the board now.

Both exporters also centre a caption from the paint's own ascent and descent
rather than from a constant baseline. `poster.bottom + 16` happened to sit inside
a 26-unit band at 11pt, which is exactly the kind of coincidence that cuts a
descender off the bottom of the image the moment either number changes.

---

## The poster studio

The poster is the title's page, printed: the Nova hero's "Create a poster" pill and
the first row of the Extras card open a full-screen studio over the page that is
already drawing the title, and it generates a poster of that title on open. What
the reader can change is the design (six themes, five layouts, alignment,
spacing, a text size for everything and a second one for the headline), what the
poster shows (each element on or off, a genre hidden, the title, the tagline under
it or the synopsis rewritten, their own lines of text), its shape (Square,
Portrait, Story, Landscape or an exact width and height) and the resolution it is
drawn at (1080p, 2K or 4K).

Eleven decisions are worth knowing before changing it.

**It is a dialog over the page, not a route.** The exporter needs the exact
`MediaNode` the page is showing, including the artwork the reader's poster-source
preference chose. A route would mean re-fetching that node or threading it through
the navigation graph, and the page already owns it. Opening as a `Dialog` with
`decorFitsSystemWindows = false` keeps the subject, its loading state and the back
stack where they were - and back closes the studio before it closes the sheet.

**Nothing is fetched.** There is no second query, no new repository and no new
image loader: the content is `resolvePosterContent` over the node the page
resolved, and the artwork is the same Coil image the hero is drawing, decoded
once at 2048 px and handed to the renderer. A title with no synopsis, no score,
no genres or no crew is a poster with fewer lines - `PosterElement` entries are
only offered where the metadata exists (`resolvePosterContent.elements`), so no
switch in the panel does nothing and no field prints "N/A".

**Alignment moves the block, not the paragraph.** `TextMeasurer.measure` returns a
layout only as wide as its text, so `TextAlign.End` inside it aligns the glyphs to
the right of a box that is already exactly the width of the glyphs - which is
nothing. Every measured block therefore drew flush left and the alignment control
only reached paragraphs that wrapped. `PosterFrame.alignedX` is the one place that
offset is applied; a new block draws at `alignedX(layout, x, width)` or it is
left-aligned whatever the reader chose.

**Two waits are named apart, and the poster does not move for either.** The design
comes out of DataStore in milliseconds and the artwork comes off the network, and
one label for both made a slow picture look like a slow screen; the progress bar
was also the layout item itself, so the preview below it moved twice while the
studio opened. The bar now holds a 4dp line, the label says which wait it is, and
the line under the poster carries the output size and whether the poster is ready
to export - so a failed cover reads "No artwork" before the reader taps Export.

**The preview and the file are the same drawing.** `drawPoster` runs on a Compose
`Canvas` in the dialog and again inside `CanvasDrawScope` over a
`Bitmap.createBitmap` at the requested size. Both read design pixels scaled by
`unit = width / 1080f`, because the layout is authored once. Capturing the
preview would bake in the phone's scale and whatever was on screen, and a poster
is not a picture of a phone.

**The design is a preference; a title's edits are not.** The theme, layout,
alignment, spacing, size, element switches and the last custom size fields are
global (`anisequel_poster_prefs`, `poster_design`) and are what the next title
opens with. A rewritten title or synopsis, a hidden genre and the extra text
belong to one `namespaceKey` (`poster_media_edits`) and are never applied to
another title - storing them together drew the first title's rewritten synopsis
on the second one's poster. Templates (`anisequel_poster_template_prefs`) keep a
design plus the reader's own lines, and deliberately not the title, the synopsis
or the hidden genres: applying one to a new media populates its facts and carries
none of the old title's words. `PosterPreferencesTest` pins the split.

**A template changes the look, not the words.** `PosterMediaEdits.withTemplate` is
the one rule, and it is deliberately non-destructive in both directions. A template
carries no title or synopsis, so applying one must not *clear* them either - it did
at first, and picking a look silently restored the AniList title over a rewritten
one, on the same title as well as across titles. The template's own lines fill in
only where this title has none. `PosterContentTest` pins both halves, and the rule
lives in `domain/` rather than in the ViewModel so it can be.

**Writes are debounced, and the close is a flush.** A slider drag is dozens of
values a second and typing is one per key. The DataStore write happens 250 ms
after the last design change and 300 ms after the last text change, and `flush()`
on dismiss writes whatever is still pending straight away, so closing immediately
after a drag still persists the last value.

**A synopsis is stored as typed; a title is not.** `setTitleOverride` and
`setSynopsisOverride` save on every keystroke, so `normalized()` trims a title but
keeps a synopsis verbatim: trimming stored "My revi" for a field that went on to
read "My review ", and a cleared paragraph - a real choice - was dropped and the
AniList blurb drawn in its place. A cleared title is likewise kept, and the field's
reset control puts the stored text back.

**Six themes and five layouts, and they are two different questions.** A theme is
what the poster is printed on: Minimal is cream paper and a serif, Cinematic is
key art on black, Colorful is a feed post, Magazine is a masthead and a spread,
Noir is a title card with no picture to lean on, and Zine is two flat inks and a
hard frame. A layout is the reading order of the same elements, so Banner - the
fifth - exists because the other four are all tall: it spends its top two-fifths
on one picture and sets three facts as a rail underneath, which is the
composition that still reads when the bottom third of a card is cropped away.

**The headline has its own size.** `textScale` moves every line together, which is
the right control for breathing room and the wrong one for the thing a reader
actually needs to change: a three-line title on a portrait poster had to shrink
the synopsis with it, and no amount of moving the whole page fixes a title that
does not fit. `displayScale` multiplies `textScale` for `PosterTypography.display`
only, so the headline can be set at 74% of a poster whose body text is untouched.

**A tagline is the one field the metadata cannot supply.** `subtitle` was already
a slot on every layout, and it was filled from AniList's romaji or English
spelling - a second *name*, not a line of copy. `PosterMediaEdits.taglineOverride`
writes into that slot and takes it back when cleared, and like the title override
it belongs to one title and is never carried by a template.

**The shape and the resolution are two controls, not one list.** A preset owns the
ratio and `PosterExportResolution` owns the width, so a square can leave as 1080px
or 4K and landscape can leave small - as one list of "Square 1080", "Square 4K",
"Landscape 1080" it could do neither. The widths are the tier exporter's, so both
exports in the app mean the same thing by "2K" (2560) and "4K" (3840), and the
number is the **longer** side whichever way the poster stands: a 4K landscape is
3840 x 2161 and a 4K story poster is 2160 x 3840. Landscape is stored as 1080x608
rather than 1920x1080 for the same reason: a preset is a ratio, and the file's
width is not its job.

**The size is the size that was asked for.** `outputSize()` gives the chosen
resolution's long side to the longer axis and the other side in proportion,
truncated (a 16:9 landscape at 4K is 3840 x 2161, not 2160 or 2162), clamps each
side to 320..max(4096, long side), and past 32 MP scales *both* sides by one
factor so the shape is unchanged. That guard is now unreachable from the chips -
the largest reachable file is 3840 x 3840, 14.7 MP - so `limited` is a backstop for
a stored document this build did not write, and `PosterContentTest` pins that every
preset at every resolution is written at exactly the size the reader was shown. It
used to be 16 MP, which is under 4K, so picking 4K quietly shrank the file and the
export sheet apologised for it.

The file is a PNG written through MediaStore into `Pictures/AniSequel`
(no storage permission on `minSdk = 31`) or handed to the system chooser as a
`FileProvider` URI - the same delivery the tier board uses, in
`ui/export/ImageExportDelivery.kt`, so the published `cache-path/exports` and the
directory written into cannot drift apart. The MediaStore row is inserted pending
and taken back on *every* way out of the write that is not a commit - a throw, a
refused `IS_PENDING = 0` update, or the reader closing the studio mid-save - because
only the false-return path cleaned up at first, and anything else left a zero-byte,
permanently pending image in the gallery database.

---

## Home-screen widgets

Four tiles, each answering one question without opening the app:

| Widget | Answers | Tapping it opens |
| --- | --- | --- |
| AniSequel | How much have I logged recently — avatar, handle, latest title | Profile → Activity |
| Missed Sequels | How many unwatched sequels are waiting, and the top one's poster | The dashboard |
| Arriving Sequels | How many are airing or announced soon | The dashboard, arriving section |
| Featured Sequel | One recommendation, given a whole poster — and what it is a sequel *to* | The detail sheet |

They are `RemoteViews`, not Compose, which is the one place in the app where
layout is XML: the launcher inflates them in its own process, so a `Composable`
would not be reachable. `res/layout/widget_*.xml` and the three
`res/drawable/widget_*.xml` shapes are therefore the **only** XML in the UI, and
the "vectors only" rule in [BUILDING.md](BUILDING.md#apk-size) holds for the
Compose surface, not for these.

Three decisions are load-bearing:

- **The provider *is* the receiver.** There was once an `AniSequelWidgetReceiver`
  in front of each provider, and it read only `EXTRA_APPWIDGET_ID` — the system
  sends the update list as `EXTRA_APPWIDGET_IDS`, so the extra was almost always
  absent and a freshly placed tile never received its first update at all.
  `AppWidgetProvider` already unpacks both forms, so extending it is the whole
  fix and there is no forwarding class left to get wrong.
- **The shared update path is an `object`, not a base class.** The four providers
  differ in exactly one thing: which layout they inflate and which data they
  read. The placeholder render, the off-main-thread cover fetch and the "always
  finish the pending result" contract were copy-pasted between them verbatim, so
  a fix to the fetch had to be made four times and a mistake in one copy shipped
  quietly in the other three. `WidgetUpdater` holds it — as an object because
  `WidgetDeclarationTest` reads each provider's source and requires the literal
  `: AppWidgetProvider()`, which a base class would hide.
- **Every instance is painted immediately, without a cover.** The count and
  caption are data the app already has; drawing them first is what stops a new
  tile from sitting blank while a bitmap is fetched.

`exported="false"` with no permission: the system broadcast is delivered either
way and nothing outside the app needs to send one. The old
`android.permission.BIND_APPWIDGET` declaration was in no Google sample and
restricted the declaration for no gain.

---

## Release notes

`app/src/main/assets/changelog.json` is the single source of the app's release
notes, and it has two consumers: the "What's new" card in Settings → About &
support reads it from inside the APK, and the release workflow reads the same file from the
checkout to write the GitHub release body. Two consumers, one source, so they
cannot drift — which is the whole point, because the notes used to be a
hardcoded `listOf` in the Info tab that still described v1.0.21 features at
v1.0.23, with no version attached to check it against.

**The card shows the newest block in the file, not the block for
`BuildConfig.VERSION_NAME`.** An exact lookup looks more correct and cannot work:
the workflow *derives* the version it publishes by advancing the patch number
past whatever release is newest, so a repo at 1.0.23 publishes as 1.0.29 and no
changelog file can be written ahead of a number that does not exist until the
build runs. A build one patch ahead of its notes then honestly says "what
changed through 1.2.5" instead of showing an empty card or silently borrowing
the wrong block. `ChangelogTest` pins the newest-first ordering, so "newest"
means new *notes* rather than "whatever is at the top of the file".

Every field is nullable and a malformed file degrades to an empty card, because
this is a hand-edited file read by code that must not throw over a missing comma
and take the Settings screen down with it.

**The update prompt draws the same notes, not a link to them.** The workflow
writes `update.json`'s `notes` from this file — one `- Title: detail` line per
entry — and `parseReleaseNotes` turns that back into the same `ReleaseNote`
values the Settings card renders. One composable (`ui/components/ReleaseNotes.kt`)
draws both, so the dialog somebody decides in and the page they read afterwards
cannot disagree. The prompt bounds the list and scrolls it internally; Settings
leaves scrolling to the page, because a second scrollable region inside a
`LazyColumn` makes the gesture ambiguous about which one is moving.

The prompt used to skip the field and offer the release page, because `notes` had
once held the GitHub release body — the same paragraph about the app in every
release. The parser is deliberately lenient about the format it now reads: only
`- ` lines become entries, the `Build N from sha.` footer is ignored, and a final
line cut in half by the workflow's byte cap is kept rather than dropped. A
manifest that parses to nothing falls back to the release page instead of drawing
an empty box. That cap is now a size sanity bound (6000 bytes) rather than the
1200 that was chosen to fit the old fixed-height dialog — at 1200 a six-entry
release was cut off in the middle of its third entry, so the prompt showed less
than the settings page did.

### The status menu and the shared filters are written once

The editor's status row and the Info page's quick edit each carried their own copy of
the six-status `DropdownMenu` - same label, same three colours, same leading glyph,
same tick - differing only in which callback closed the menu and what it wrote. That
is the shape of defect this project keeps finding: two copies of one menu drifting
apart, a status renamed on one screen and not the other. `StatusMenuItems` in
`DetailEditControls.kt` is now the only copy; the callers pass a `tagPrefix` so the
two menus stay addressable apart in tests.

The same pass took the ten filter specs anime and manga discovery had in common
into `domain/discovery/DiscoverySharedFilters.kt`. Everything both adapters compute
identically is built there - genres, excluded genres, tags, the year and the two date
bounds, format, release status, score and popularity - and the adapters are left with
what actually differs: the verbs in "Aired from" and "Published from", the episodic
and chapter/volume length rules, anime's season and studio, and the one word
`RELEASING` becomes. Two copies had already diverged on a blank format token, which
one adapter offered and the other dropped; `both adapters read the shared filters in
one order` and `a blank format is not offered as a chip by either adapter` in
`DiscoveryFilterTest` now pin the order and that decision.

The poster layouts are sequences of steps for the same reason: Stack, Split, Spotlight
and Editorial each read as picture, headline, facts, synopsis, foot, and the theme's
one decision about each of those is a function underneath it. They used to be two to
five screens' worth of nested branches each, which is where the first version's
complexity score came from and why a theme could quietly stop honouring a switch.

Shipping changes without adding a block is a broken build, not an oversight —
[AGENTS.md §6](AGENTS.md) makes the changelog and the version bump mandatory
together, and `ChangelogTest` and `VersionBaselineTest` enforce it.

---

## Card posters and display density

Two settings added together in 2.3.0, both of which look like one line of UI and are
not.

### btttr posters are two requests, and the second one is by IMDb id

The reader can now choose where a card's art comes from: AniList's own cover, or a
*rendered* poster from btttr.cc. The obvious implementation - overriding
`MediaNode.posterUrl` - does not work, and the reason is worth writing down before
someone tries it again.

btttr addresses posters as `btttr.cc/poster/imdb/poster-default/{imdbId}.jpg`, and
AniList has no IMDb id: `Media.idMal` is MyAnimeList's numbering, `externalLinks` are
official sites and streaming services, and `id` is AniList's own. Answers were checked
against the live hosts rather than inferred - an AniList or MAL id in the IMDb slot
returns **404**, a real IMDb id returns **200 image/webp** at 500x750, and an unknown
id redirects to a generic placeholder art - so a guessed `anilist` path would have
been a feature that never drew a poster.

So `BetterPostersApi` makes two hops: AniList id to IMDb id at `arm.haglund.dev`,
then IMDb id to poster URL. Both answers, and the *absence* of one, are cached for
the life of the process in a bounded LRU. The negative matters more than it looks:
plenty of titles have no btttr poster, and without remembering that, every scroll
re-asks a free service to learn it again.

**A card draws the AniList cover while the lookup runs, and keeps it when the lookup
fails.** The cover arrives with the list; the btttr URL needs two third parties. A
card that waited for them would be a blank rectangle in a grid of them, and a card
that hid its art on a miss would look broken. `cardPosterUrl` is the only place that
decision is made, so the card surfaces that use it - the Library's grid and list, a
profile's list, Home's sequel rows, search and the schedule - cannot disagree about
it.

One thing it deliberately does not cover: the full-screen cover viewer keeps the
AniList banner and cover it already had, because it is a viewer for one title rather
than a card in a list.

### The density setting replaces one number and keeps the other

"Draw at N dpi" is Android's own density override, offered as a preference: every
length in this app is a dp, and a dp is only as large as the density says. The value
is stored in dpi because that is the unit the platform prints and the reader
recognises, and `DisplayDpi.density` is the single place the divide by 160 happens.

It is applied in `AniSequelTheme`, not by wrapping the Activity, for two reasons. The
theme is already the app's only composition root - every page, sheet and bar is
inside it - and the type scale is built there too, so one provider reaches all of
them. `Density` holds two numbers, and only the density is this setting's business:
the font scale is the *system* text size, an accessibility choice made outside this
app, and building a fresh `Density` without copying it through would silently reset
every text size to 100% for the readers who had raised it.

The page's slider keeps a draft and writes on release for a sharper reason than the
other sliders do: density re-measures every dp, so a live value would resize the
Settings page - including the slider track under the finger - on every frame of a
drag.

**Automatic is a mode, not a magic value.** Android's own density override has an
implicit default of "whatever this panel reports", and device-management tools
expose the same pair as Default/Automatic versus a custom number. `DpiMode` stores
that choice beside the number, with Manual as the default so an install that
upgrades keeps drawing at the size it already had. `DisplayDpi.densityFor` is the
one place the two answers resolve: Automatic deliberately skips the manual clamp,
because a tablet can report a density above the slider's ceiling and clamping it
would make "follow the device" quietly draw at a different size than the device
asked for. Switching modes never discards the chosen number, so Manual is a round
trip rather than a reset. The display size page under Settings > Type & display
owns the pair, and the other type settings keep only a pointer: a duplicate
slider over one preference is a control that can go stale off screen.

### Rows on the Schedule are the Library's row, larger

The schedule used to draw a 62x88 thumbnail beside a name and an 8dp gap between
rows, which read as a list of stripes. It is now the Library's list row anatomy -
poster, name, a dated pill, the viewer's progress - at 72x104 with 12dp between
cards, so a show is recognisable by its art and two of them never look like one
block of artwork with a seam.

---

## Crashes you cannot see

The app has no crash backend and no analytics, and that is a promise the Privacy
card makes on the About page rather than an oversight. The cost of it is that a
force-stop is invisible: the system dialog says the app stopped, `logcat` on a
device nobody is tethered to is gone, and by the time a report reaches the author
the only information left is the sentence the reader can write down. "It
force-closes while loading the comments" is a true report and an unfixable one —
reading the source can rule a line out, it cannot see the line the device died
on.

`data/diagnostics/CrashReports.kt` closes that gap without a server, and
`data/repository/DiagnosticsPreferences.kt` decides whether it runs. It chains
the platform's uncaught-exception handler, writes the exception, its stack, the
build and the device model to `files/diagnostics/last-crash.txt`, and then calls
the handler it replaced, so the app still stops — leaving a note is the only
difference. Settings → About & support → Diagnostics holds the switch, shows the exception
on one line when there is a report, and offers Copy and Show for the whole thing.
Nothing leaves the device unless the reader taps Copy.

**It is off until the reader turns it on.** The About page promises there is no
telemetry, and a build that quietly started writing its own failures to disk
would be a quiet reversal of that promise — the kind nobody notices, because the
file is one nobody looks at until something goes wrong. Turning the switch off
also deletes what was stored: "stop keeping this" is not "keep the one you
already have".

Five decisions in it are deliberate:

- **Chained, not replaced.** Android's own handler is what reports the crash and
  ends the process. Swallowing it would leave the app running in the state that
  just threw, which is worse than the force-stop.
- **One file, not a rotating set.** The interesting crash is the most recent one,
  and five traces would mean five dialogs or a picker nobody wants.
- **The head of a trace, not the tail.** The exception type and the first frames
  identify the bug; the bottom is framework plumbing every crash shares. The
  report is cut at 24k characters and says how much was dropped.
- **Installed in `Application.onCreate`, not in an Activity.** A background
  repository call or a widget update runs without one, and a handler installed by
  the first Activity would miss exactly the failures that happen before it exists.
- **`SharedPreferences` for the switch, `DataStore` everywhere else.** The flag is
  read from the handler, on the thread that is already throwing, in a process that
  is dying; a DataStore read is a suspend call that may never be scheduled. The
  instance is created at startup so the read is a map lookup, and `install` takes
  the value as a lambda so a flip in Settings applies to the next crash without a
  restart.

The format and the file round trip are pinned by `CrashReportsTest`, which is a
plain JVM test: the half of the object worth testing takes a header string and a
`File` instead of a `Context`, so the thing that has to be right when the app is
dying can be checked without crashing it. The default is pinned by
`DiagnosticsPreferencesTest`, because "off" is the consent model rather than a
preference.

---

## App-wide notices

Two failures the reader must be told about even when no screen asked for them,
and the one write confirmation that has nowhere else to go, are raised on
process-wide channels at the composition root (`MainActivity`). The reason is a
hole no screen can cover: a *background* refresh - a silent re-fetch, a sheet's
paging request, a comment still in flight after its sheet closed - has no
surface left to explain itself on, so without a global notice it fails as a
dead spinner or silent success.

- **`RateLimitNotice`** carries only a 429, because a rate limit is a distinct
  instruction ("wait, do not tap") with a `Retry-After` number attached. It
  reports from the one place a 429 is classified (`AniListException`), so both
  roads that recognise one - the HTTP status and a GraphQL `status == 429` entry -
  cannot drift into one notifying and the other going quiet. It is drawn by
  `RateLimitToastHost` as an in-app Material 3 Expressive countdown toast: a
  non-focusable, non-dimming dialog window anchored to the top so it draws above
  an open `ModalBottomSheet` without blocking the page, ticking once a second
  from an elapsed-realtime deadline in an Activity-scoped ViewModel so rotation
  resumes on the right second. It stays until the cooldown ends instead of
  disappearing after a system Toast, and the remaining time is shown as a live
  `m:ss` countdown and progress bar (`RateLimitCooldown` holds the pure clock
  arithmetic).
- **`SystemNotices`** carries the rest: `SessionExpired`, `ServerDown`, `Offline`
  (all raised from the same classification choke point, so reads *and* refused
  writes are covered in one place) and `CommentPosted` (raised only when a comment
  lands after its sheet closed - the inline scroll confirmation has no window left
  to draw in).

Both buses deduplicate a burst to one notice per episode, because an outage or a
dead token fails every in-flight request in the same second and each would
otherwise post its own Toast. The window is **per kind**, not global: a server
blip can clear in a minute, a dead token should not nag more than every five, and
keying the window on the notice means one kind's storm cannot silence another's.

`SystemNotices` stays a system `Toast` rather than a `Snackbar`: the failures
land most often on `ModalBottomSheet`s, which live in their own window over the
host screen, so a Scaffold snackbar would post behind the sheet where the reader
is not looking. The rate-limit notice uses its own dialog window for the same
reason, with the added requirement that its countdown remain visible until it
finishes rather than for the two or three seconds a platform Toast allows.

---

## The LiveChart cover

**The app now reads one image from a site it used to only link to.** For its whole
life LiveChart was "a link, not a scrape": it publishes no API - its FAQ offers
only RSS - so the app built the search URL the outbound "LiveChart" pill uses
(`liveChartSearchUrl` in `ui/components/LiveChart.kt`) and drew nothing from the
site, on the reasoning that scraping a host that has asked not to be consumed that
way is not AniSequel's call to make. **The owner has reversed that for one bounded
thing: the full-screen cover viewer now adds LiveChart's own poster as a third
source**, because LiveChart's artwork is more numerous and higher quality than
AniList's for many titles. This is a deliberate decision recorded here and in the
KDoc on `LiveChart.kt` and `FullScreenCoverViewer.kt`, not an oversight - everything
the old rule warned about (reverse-engineered endpoints, reading the schedule,
touching anything but a poster) is still off-limits.

**What is actually fetched, verified against the live site.** There is no endpoint,
so the fetcher (`data/network/LiveChartPosterApi.kt`) opens the one page the site
advertises in its own schema.org `SearchAction`, `https://www.livechart.me/search?q={term}`,
and parses the poster straight out of the HTML. A result's cover is an `<img>`
tagged `data-anime-item-target="poster"` whose `alt` is the title and whose `src` is
the thumbnail; LiveChart serves posters from the CDN host `u.livechart.me` at
`/anime/{id}/poster_image/{hash}.webp/{size}.jpg`, where `small.jpg` is the result
thumbnail, `large.jpg` is the anime page's own `og:image`, and the underlying source
is the `.webp`. So the viewer is handed the `large.jpg` variant, not the little
thumbnail. The pure parser is pinned in `LiveChartCoverTest` without a network.

**The gallery is the title's own `/visuals` tab, and it is read from the poster's
id.** LiveChart's search result names a poster, and that URL carries
`/anime/{id}`; the fetcher derives the title page from it rather than matching the
same title a second time against the search page's anchors, then opens
`/anime/{id}/visuals` with the same browser User-Agent and a `Referer`. Every card
on that page puts its full-size image in `data-anime-visual-url-value`; those are
the gallery's pages, in site order, de-duplicated and capped at 40. This is the
same path AnymeX uses. A title with no visuals keeps its LiveChart poster as a
single-image source; a failed second request still leaves the poster and never
fails the viewer. Both requests share `LiveChartCovers`, so two opens of one title
cost one gallery fetch, and an empty answer is cached for the shorter miss window.

**A browser User-Agent is load-bearing, not a nicety.** Verified:
`https://www.livechart.me` answers **403** to OkHttp's own default agent and to an
empty one, and only returns the page for a normal desktop Chrome string - which is
what the fetcher sends. The poster host is less strict (`u.livechart.me` returns
200 to any agent), so Coil loads the chosen image directly with the app's normal
image loader; only the *discovery* request needs the header.

**The match is conservative, and failure is invisible.** LiveChart titles entries in
romaji and treats English as an alias, so a search for one show returns a dozen
near-misses - sequels, spin-offs, unrelated shows sharing a word. The picker scores
exact > prefix > partial, prefers the shortest agreeing title (so "Sousou no Frieren"
settles on the base rather than its 2nd Season), and returns nothing when no result
overlaps the query at all rather than guessing. The request runs on `Dispatchers.IO`,
is cached for a session by `LiveChartCovers` on the same politeness argument as
`AniThemes`, and every failure path - 403, offline, a page that changed shape, a
manga (LiveChart tracks anime only, so none is searched) - means one thing: no extra
pill. AniList's poster and banner still paint immediately; the LiveChart source is
appended only once it arrives.

---

## Deliberate non-goals

- **No offline-first database.** Every scan is a fresh read. Caching AniList
  lists well is a larger project than this one, and a stale list here produces
  confidently wrong answers, which is worse than no answer.
- **No push notifications and no push backend.** There is no Firebase path, no
  server and no instant delivery, because AniList gives this app no event stream.
  The in-app notification centre is still fetched when it is opened or pulled.
  A separate, **opt-in** WorkManager job can poll for new events and post real
  Android alerts; it is off by default, interval-configurable, constrained to a
  connected network and cancelled on sign-out. It is described honestly as
  periodic checking. See [2.6.7](#267-real-android-alerts-from-a-periodic-check).

---

## Keeping the list fresh

The AniList list is the app's whole input, and it is expensive: one
`MediaListCollection` is the single most expensive request the app makes, against
an API that allows roughly 30 requests a minute. It is also the thing that goes
stale while you are not looking — you finish something in a browser, or an
episode airs, and the dashboard you come back to is wrong.

That collision used to be resolved badly, in the one direction that kept the
dashboard stale: the list was cached for a flat hour, and nothing observed the
app coming back. Android **resumes** a process rather than restarting it, so
closing and reopening AniSequel answered from the same in-memory entry, and the
ViewModel's one `init` load never ran again. Reopening was not a reload, and the
only route to fresh data was the refresh button.

Two mechanisms now share one setting, in **Settings → Library & dashboard**:

| | |
| --- | --- |
| `RefreshIntervalPreferences` | DataStore-backed choice: Always, 15 min, 30 min, 1 hour, 1 day (default), 1 week, Manual |
| `AniListRepositoryImpl` | reuses a completed list response for that long, then re-fetches |
| `ListFreshnessWatch` | decides *when* to ask, owned by `DashboardViewModel` |

The watch has two triggers, and they are deliberately not the same one.

| | |
| --- | --- |
| **The app coming back** | `AppNavigation` reads `rememberIsResumed()` — the Activity's lifecycle, above the `NavHost` — and calls `onForegrounded()`, which runs the staleness check. |
| **The page coming back** | `DashboardScreen` calls `onShown()` from a `DisposableEffect`, which arms the timer and checks nothing. |

The split is the fix for a Settings round trip re-downloading the collection.
Both events arrive as `ON_RESUME`, but a `NavBackStackEntry` resumes every time
the reader returns to its page, so a check on the destination also ran after
every visit to Settings, the Library or a title page. On `Always` — a zero-length
window that is overdue the instant it is measured — that is a full re-download of
the app's most expensive query for a list the reader had not touched.

So the interval, not the tap, decides the list is old: `onShown` only starts the
loop, whose first wait is "how long until this list is due" (zero for one that
has aged out, which is why an overdue list still refreshes at once). Two
deliberate consequences:

- **A setting changed in Settings takes effect immediately.** Both the repository
  and the watch read the interval per lookup rather than capturing it, so
  picking "15 min" does not need a restart.
- **The list-refresh timer is foreground-only.** WorkManager cannot run periodic
  work more often than every 15 minutes, is deliberately inexact under doze, and
  would spend AniList's request budget refreshing a list nobody is looking at.
  The app's single WorkManager job is the opt-in notification check (2.6.7),
  which is a different question and does not refresh the list.
  `onForegrounded` is additionally skipped while the dashboard is not on screen,
  so an app resumed onto the Library does not start a timer for a page nobody is
  reading.

`Always` and `Manual` schedule no timer at all — `Always` has a zero window, so a
loop would re-fetch continuously rather than on resume, and `Manual` must not
re-fetch without the gesture. Both are decided entirely by the app-level check.
After a *failed* automatic fetch the loop waits a five-minute floor before asking
again, so one dropped request cannot become a tight retry loop — the floor binds
only when an attempt has already been made against the load being waited on,
because a list that is merely overdue has failed nothing and waiting five minutes
to notice is how the page coming back would have felt stuck.
A write is the other way the list goes stale, and it does not go through any of
that. Saving an entry empties the repository's list and overview caches and bumps
`listMutationVersion`; the pages that draw a list follow it and re-read what they
hold. It is not a preference and not a timer — the answer is known to have changed,
so the only question is how many requests it costs to see it.

That plumbing existed and only the Activity feed listened, so finishing a show from
the Library left its row on the progress the page had loaded with — still under
Currently Watching, still counted in the chip — until the reader pulled the grid
down, while the dashboard's copy of the same title was right within the second. The
Library and the profile page now follow the same signal. Three rules keep it cheap:
the burst of writes one edit produces (progress, then the status it completes into,
then a score) is debounced into a single re-read; only the halves already on screen
are fetched, because a list nobody has asked for does not come sooner for a write
elsewhere; and the answer is published in place, with no spinner — the page is
correcting one row, not loading, and blanking a grid to do it would cost more than
the row being a few seconds old. The read is deliberately not a `forceRefresh`: the
write already emptied the cache and the snapshot, so the plain read cannot be served
the pre-write answer. A failed re-read keeps the list on screen and says nothing —
the write did land, and the next open or pull reads it.

The same section is why the *manga* half of the Library is prefetched. The anime
list arrives with the profile, so it is painted from the saved copy or the download;
the manga list used to wait for its chip and then spend a chunked download with an
empty grid under it, which is the whole difference between the two tabs' first
loads. The Library asks for both when it opens — one request, none once the answer
is cached — while a borrowed profile's manga list stays lazy, because there the
request is on a page whose subject is not the list.

---

## What survives closing the app

The section above decides *when* the app asks again. This decides what it has to
ask for at all, and until recently the answer was "all of it": the repository's
caches lived for exactly one process, so closing AniSequel — or letting Android
reclaim it while the reader was in the browser — threw away the list, the
viewer's own profile, and the synopsis, cast and studios of every title they had
opened. The next launch bought the whole list back (one request per chunk of it,
against an API that allows about thirty a minute), fetched the profile before it
could even name the account, and re-read every title page whose data had not
changed in the ten seconds the app was gone.

`SnapshotStore` (`data/repository/SnapshotStore.kt`) is the tier underneath those
caches: one JSON file per kind under `cacheDir/anilist_snapshots/`, written
atomically (temp file, then rename) and read back with the timestamp it was
written with, so reading a snapshot never renews it.

| Snapshot | Reused for | Why that window |
| --- | --- | --- |
| `viewer` — the signed-in profile | **30 minutes**, fixed | The request every launch made before it could draw anything. Username, avatar and score totals do not change between two launches a minute apart, and a pasted token is verified after the caches are dropped, so this can never vouch for a refused session. |
| `list` — the viewer's own anime and manga lists, and scanned profiles' | the refresh interval from Settings | It is the same answer the in-memory cache holds, so it keeps the same window — including `Manual`, where the disk copy is served until the reader refreshes by hand. |
| `overview` — a profile page's bio, favourites and stats | the same setting | Same reason: it is the profile screen's copy of a thing the list window already governs. |
| `detail` — a title's full record | **24 hours** | A synopsis, a cast, a studio and a release year arrive once and stay; what does move (a score, the next airing episode) is worth re-asking for the next day. |
| `cover` — a bio's batched poster URLs | the list's window | Decoration for the profile that follows that window, and the images behind the URLs are already in Coil's disk cache. |

Deliberately **not** on disk: the activity feed, the follower and following lists,
and character/staff profiles. Each is paged, each is read while it is being
browsed, and a feed served from yesterday would be a conversation the reader has
already seen. They stay in memory for the session, exactly as before.

Five rules keep the disk tier from becoming a bug, and each has a test:

- **A snapshot is served with its own timestamp**, never with "now" — otherwise
  the first lookup of every launch would renew it forever.
- **A file is never trusted.** A corrupt file, a payload today's models cannot
  parse, or one written by a previous release (whose queries may have asked for
  fewer fields) is a miss, and the file is deleted rather than re-tried on every
  open. The release that wrote it is part of the file's identity.
- **A mutation clears the disk copy of the list too.** The list's `listEpoch`
  invalidation was the memory half of "the entry you just saved is not in this
  list any more"; leaving the file behind would have resurrected exactly the list
  the mutation replaced.
- **Signing out deletes all of it.** The list, the bio and the progress inside a
  title record are per-person data, and unlike the in-memory maps nothing about
  the process ending would ever take them off the disk.
- **A title page from disk does not carry stale progress.** The snapshot is the
  title's facts; the viewer's entry inside it is corrected against the list the
  app is holding, or dropped when the list no longer has the title — so the sheet
  and the row behind it cannot disagree about how far in you are.

### The saved copy is a floor, not a ceiling

A snapshot used to be readable only inside the window above, which is the right
rule for the answer to "what is my list *now*" and the wrong one for "can I draw
anything while AniList is not answering". Past the window a cold start had nothing
even though the whole list was on disk, and a failed request replaced the screen
with the failure page.

Since 1.5.3 the dashboard, profile and Library paint the last known copy **before**
the first request leaves, then replace it when a live answer lands. If the request
fails, the copy stays and is marked with a `Saved copy` pill rather than being
thrown away. The readers behind this (`lastKnownViewer`, `lastKnownOverview`,
`lastKnownAnimeList`, `lastKnownAnimeListByUsername`) deliberately ignore the
refresh interval but stop at **30 days**: a month-old list is still this account's
list, a two-year-old one is a different season of their life. A rejected token is
the one failure the copy may not hide — that screen needs the sign-in exit the
error state provides.

The store also bounds itself: past a per-kind byte budget the oldest entries go
first, and the entry just written is never the one dropped.

### Artwork is not scratch space

The saved list and the picture on each row have the same problem, and the two
image paths answered it differently: Coil's disk cache was in the wrong
directory, and the widgets kept nothing on disk at all.

Coil's disk cache was under `cacheDir/anilist_cover_cache`. That directory belongs
to the system: Android empties it for space, "Clear cache" in Settings empties it
on request, and either way the app then redrew every poster as a placeholder and
downloaded the artwork again — on launches where nothing about the list had
changed. It lives in `noBackupFilesDir/anilist_cover_cache` now, with a 256 MB
ceiling, because a cover is page content rather than a disposable transform of it.
`noBackupFilesDir` rather than `filesDir` on purpose: these files can all be
fetched again, so a hundred megabytes of poster art must not be uploaded in a
cloud backup or restored onto a new phone in place of the current artwork.

The cache is keyed on the **image URL**, which is what makes "only change when
AniList changes the artwork" true without any explicit invalidation: AniList puts a
content hash in an artwork URL, so replaced art is a new URL and therefore a miss.
There is no TTL to tune and no `respectCacheHeaders` to fight; a changed cover
cannot be served from an old key.

The home-screen widgets had the same bug a layer down. `WidgetCover`'s `LruCache`
is decoded bitmaps and dies with the process, so every launcher refresh after the
app was killed re-downloaded the same four posters. It now saves the raw bytes
under `noBackupFilesDir/widget_cover_cache`, SHA-256 of the URL as the filename,
written to a `.part` file and renamed — a half-written file that still carried the
cover's name would fail to decode forever, because the URL has not changed either.
Eight files are kept, pruned by modification time; a saved file that will not
decode is replaced by the next successful download rather than trusted forever.

### The waiting state has the shape of the page

With a saved copy painted first, there are now two different waits and they used
to look identical: "the list is on disk and the network is still answering" draws
the list, while "there is nothing on disk yet" has to draw something. The second
was a full-screen spinner in every case, which is wrong on the Library — that page
is a three-column grid of 2:3 posters and looks the same for every account, so the
first frame was one dot and the second was twelve posters plus a filter bar.

`LibraryLoadingView` draws the grid that is coming under an expressive header that
names the step ("Connecting to AniList to find your list", not "Loading your
AniList profile"). `ProfileLoadingView` uses the same header shape, because the
two pages are describing the same state. `RestoringPlaceholder` — the frame before
the stored session is read, which is the app's first impression on a cold start —
carries the app mark, the name and "Checking for a saved session…" so it cannot be
mistaken for a screen that failed to load.

The saved-copy notice followed the same rule. On Home it used to be an item in
the list and on the Library a row in the page above the grid, so its appearance
moved every row below it at exactly the moment the reader was looking at the first
ones. It is part of the top bar's subtitle line now, where a second line is
already reserved and the name ellipsizes before the pill; `SavedCopyPill` keeps
its animated height only where it sits in a header the page is not scrolling.

### The empty-state orb is drawn, not clipped

Every empty state — no comments, an empty tier board, a filtered library — draws
`ExpressiveEmptyOrb`: a silhouette that morphs between two `MaterialShapes` while
the icon inside breathes. It shipped as a `Shape` (`MorphShape`) applied with
`Modifier.clip(...)`, with the progress read inside `createOutline` so that the
animation would invalidate only the draw pass. That reasoning is wrong in a way
nothing in review can show: `clip` builds a `graphicsLayer`, and a layer asks its
shape for an outline when the layer is *configured*, not once per frame. Nothing
in the modifier chain read the animated value, so the layer was never invalidated,
and every empty state kept the single frame of the morph it happened to be built
on. The lopsided, torn-looking clover was one frame, frozen.

`Morph.writeSilhouette` writes the outline into a caller-owned `Path` instead, and
`MorphingEmptyOrb` calls it from `Modifier.drawBehind`. Reading the animation in
the draw lambda is what invalidates the draw pass per frame, which is the same
rule `Modifier.graphicsLayer { }` follows for scale. Do not turn this back into a
`Shape`: a shape that looks like a pure function of its arguments is tempting, and
the layer's outline cache is what makes it not one.

Drawing it unlocked a second bug that the frozen frame had hidden. The morph's two
endpoints were a nine-lobed cookie and an eight-petal flower, and `Morph` matches
curves by feature proximity rather than by vertex index. Those two outlines have no
stable correspondence, so the frames in the middle folded through themselves — the
torn clover again, this time moving. The pair is the adjacent cookie/soft-burst
entry from Material's own loading-indicator sequence now, whose curves are authored
to interpolate. Both the silhouette and the icon read one `ExpressiveMotion.OrbMorph`
clock, which rests on each shape before travelling, so the orb breathes instead of
spinning. `writeSilhouette` takes a `scaleFraction` because the fill is held back
from the box edge to leave room for the aura drawn behind it.

The icon inside the orb also stopped being a per-screen decision. The profile's
Activity and Library tabs sit beside each other and were showing a comment bubble
on one and a timer on the other for the same state — an ordinary empty list — with
a magnifier on top of that once the Library's search matched nothing. All three
now say "empty list" with the list glyph. The magnifier is reserved for a search
or a filter that actually narrowed the list, which is also why `LibraryEmpty`
takes `isFiltered` and says "No titles match these filters" rather than "Nothing
in this list yet" when a status chip is on.

---

## One destination, one copy

Every screen-to-screen hop goes through `NavHostController.navigateSingle`
(`ui/navigation/NavigationActions.kt`) rather than a raw `navigate`. It is one
line — `launchSingleTop = true` — and it is there because a plain `navigate`
pushes the same destination again for every tap. A thumb that landed three times
on the dashboard's avatar left three profiles on the back stack; all three look
identical, so **Back** appeared to do nothing until the duplicates ran out, with
three ViewModels and three scroll positions held alive behind them. It is not a
crash, which is why it survived review.

Routes that need a different back stack (sign-in, the demo dashboard) keep their
own `popUpTo` and are left alone; the helper is for the plain "open a screen"
cases. Tabs are not navigation at all — the profile's four tabs and the tier
board's shelves are one route with an index, so they cannot stack in the first
place.

---

## Settings is a hub, not a tab bar

Settings used to be three tabs: **Info**, **Theme** and **Edit**. Those names
described the source files, not anything a reader was trying to do, and "Edit"
held six unrelated cards — refresh rate, quick add, app lock, the Client ID,
sign-out and the redirect hint — because they had nowhere else to go. The first
tab held the profile, the diagnostic, the changelog and the updater for the same
reason. A tab that means "everything else" gets read end to end every time.

Since 1.5.8 the screen opens on a shelf of rounded icon rows, each with a
sentence under it; it now holds three groups (Look & layout, What it shows,
Device & app) with the account as a card above them. A row opens a focused page and the
`BackHandler` steps back to the shelf; the page state is an enum saved with
`rememberSaveable`, deliberately not a nested nav graph, because the hub is the
only entrance and a link should not be able to land on "app lock" without the
shelf. The old Edit tab was split by subject: refresh, arrival rows and quick add
moved to `LibrarySettingsTab`, the Client ID, session and lock stayed in
`EditSettingsTab`. None of the controls were rewritten — the cards were already
good; they were only filed under the wrong headings.

The transition still drops the default `SizeTransform` (`using null`). The pages
are scrollable columns, and animating the container's height while the outgoing
page settles its own scroll is the crash shape that the tab version already
documented. The fades and scales are draw-phase and stay.

The shelf also has a search field now. It is a mode of the shelf rather than a
destination: a non-empty query replaces the rows in place, and Back clears the
query before it leaves Settings. The index is deliberately wider than the shelf —
it contains the Interface and Appearance parts and the named cards inside the
other pages, each carrying the page and sub-section it needs to open. That is why
`InterfaceTab` and `ThemeTab` accept a one-shot `initialSection`: a result can land
on "OLED mode" or "Info page" rather than dropping the reader on a shelf and
asking them to find it again. Matching, normalisation and the typo fallback live in
`SettingsSearchIndex.kt` so `SettingsSearchTest` can pin them without a Compose
harness; `SettingsSearch.kt` only draws the field, the highlighted results and the
suggestions.

About & support was the exception the split missed: it kept the profile card, the
demo prompt, the list snapshot, a connection check and a sign-out button, all of
which the account page or the shelf's connection row already had — two controls
calling one `logout()` is the version a reader notices. Since 1.5.9 those
account-shaped cards live on `EditSettingsTab` beside the session, the connection
card is gone because the shelf row opens the same dialog, and About is one subject
per card: the build, privacy, updates, the newest release notes and the
documentation link. The shelf's rows now take their title and subtitle from the
`SettingsPage` they open rather than repeating the strings, after the Jokes row
had already drifted to describing a page it no longer matched.

## Joke preferences are data, the host is policy

The joke toast's choices — on/off, pace, dwell, edge, page scope, arrival tick,
tones and the extra moments — live in `domain/jokes/JokeSettings.kt` with no
Android import, and are persisted by `data/repository/JokePreferences.kt`. The
waits and the dwell are properties of `JokeFrequency` and `JokeDwell`, not
constants in the host, because "Calm" and "Chatty" are only names for two pairs of
numbers and "Until tapped" is a nullable duration: a settings screen that owns the
labels while the host owns the numbers can promise a pace it does not deliver.

The tone filter is the same argument one level down. `AppJokes` groups its lines
by `JokeTone` and exposes `poolFor(tones)`, so the shuffle bag cycles the
*selected* lines rather than cycling the whole pool and showing the one in five
the reader asked not to see. The last tone cannot be switched off — the repository
refuses that write as well as the UI, because a stored flag is not a guarantee —
and an empty stored tone set means every tone rather than an empty pool, which is
what a cleared preference or a downgrade looks like.

The lines themselves are in `JokeLinesReader` (feelings, backlog, the app's own
voice), `JokeLinesShow` (craft) and `JokeLinesDark` (what happens to a show
afterwards), and `AppJokes` is only the index and the draw. Splitting the text out
is what kept the object under the file ceiling without splitting it by line count:
the files are the reader's side of the hobby, how the work is made, and what the
industry does to it, so a line that moves between them is a line whose subject
changed, which is worth seeing in a diff. The selection API did not move with the
text, which is why `AppJokesTest` still pins the pool without knowing which file a
line came from.

There are five tones since 1.6.0. `DARK` was split out of `META` because the
reader who wants Ani-chan's voice is not necessarily the reader who wants a joke
about a grave, and one switch for both would make the whole feature an all-or-
nothing choice for them. "Mixed" is deliberately *not* a sixth tone or a sixth
list: it is every tone switched on, which is what the default has always been. A
sixth list would drift from the other five and would let the bag count the same
line twice. Settings offers it as a preset that calls `JokePreferences.setTones`
in one write — five `toggleTone` calls would emit five values, and the toast could
draw from a half-restored filter in between, or lose one to a fast tap.

Saved lines are a second flow (`JokePreferences.favourites`) rather than a field
of `JokeSettings`: they are content the reader created, they are not a switch, and
"Reset joke settings" deliberately leaves them alone. The host reads the set only
to draw the heart filled; the Settings card reads it to list and replay.

Moments are announced, not owned. Only the dashboard knows a refresh was asked
for, and only the navigation graph knows a tab changed, so those screens put a
`JokeMoment` on `JokeMomentBus`; the host owns whether the reader enabled that
moment, whether a line is already up, and whether the moment's quiet gap has
passed. Announcing at the request rather than after a successful fetch is
deliberate: the reader asked for the refresh, and the pill is not claiming the
data arrived.

`LIST_ADD` and `SEARCH` are the two moments that follow a completed result rather
than a request. A title joining a list is announced from the successful write —
both `PlanningAddStore` (every screen except the dashboard's sequel cards) and
`DashboardViewModel`'s own quick add — and a catalogue answer is announced by
`NovaSearchScreen` only when the settled search returned at least one result. The
failure paths sit above the call and cannot reach it, so a rejected mutation or an
empty query can never produce a line congratulating the reader on something that
did not happen. Both carry a minimum gap like the tab and refresh moments; the
"open the app" arm remains the one that fires once per host lifetime instead.

This split is also what makes the behaviour testable without a device.
`JokeSettingsTest` pins that Off never schedules, that the master switch wins
over Chatty, that every wait falls inside its frequency's window, that exactly
one dwell arm waits for a tap, that an empty tone set means everything, and that
a value written by a newer build falls back to a working default rather than
throwing on launch. It is the same reason `AppJokes` has no Compose imports.

`Until tapped` is the one arm the host waits on rather than times. It watches
`visible` through `snapshotFlow` instead of holding a channel, because the flag is
already the truth the surface draws from and a channel would need draining
between lines. That is also why "show me one more" during a manual pill replaces
the line instead of stacking a second one.

A line belongs to the effect that showed it, not to the screen. Every show bumps
a counter and returns the value, and the effect hands that token back when it
hides the pill; a hide carrying a token that is no longer current does nothing.
Before that, every trigger ended its turn by hiding "the pill", which meant
whatever happened to be up: a preview tapped two seconds into a timer joke was cut
off when that joke's dwell expired, and a preview could hide a newer timer line
the same way. The token also matters on cancellation, where a hide written after
the suspending dwell never runs at all — a moment line cancelled by navigating
away used to stay on screen with nothing left to take it down.

The preview button does not mock the toast. It bumps a counter in
`JokePreviewBus`, and the single host mounted by `AppNavigation` — which outlives
the Settings page — draws the real pill at the chosen edge, for the chosen dwell,
from the chosen tones. A saved line can be previewed as itself through the same
bus, because the reader tapped that line rather than "a random one". That is the
only way the preview can be honest about placement, and it is why the host is
mounted even when jokes are off: an explicit request is not the ambient feature.

The Settings-side AniList check no longer reads the failure copy's quip pool. It
is a diagnostic the reader asked for, so every line is fixed copy; the random
voice belongs to the ambient toast, where nobody is waiting for a verdict.

## The comment sheet is a chat, and the file host is a second service

AniList's `Activity(id:){replies}` has **no arguments**. It is the thread's whole
comment list in one response, and the busiest text posts on the site run to
thousands. That was invisible while threads were small and is the reason opening a
comment sheet on a popular post was the slowest thing in the app: one request, one
parse and a list of a hundred-odd rows for a reader who wanted the last screen of
the conversation.

So the sheet reads `Page(page, perPage){activityReplies(activityId)}` - one page -
and the newest comments are on the **last** page, because replies come back in
ascending id order. That fact is verified against the live API rather than assumed,
and [CommentWindow](app/src/main/java/com/anisequel/domain/usecase/CommentWindow.kt)
holds the arithmetic: `ceil(replyCount / perPage)` aims the first request, and the
count that arrives with the page is checked against the aim, because the feed card's
own count is minutes stale on a thread people are posting to. A guess that lands on
the same page is not re-requested; a guess that hides the newest page costs exactly
one more request, and never a second re-aim.

`GET_ACTIVITY_REPLIES` stays, and is what the sheet uses when a reader turns
Settings ▸ AniList ▸ **Chat view** off. It is not dead code and it is not a
compatibility shim: it is the other answer to "show me this conversation", and the
one that is a single request for a short thread either way.

Row grouping - hiding the avatar and name when the person above is still speaking -
is [CommentGrouping](app/src/main/java/com/anisequel/domain/usecase/CommentGrouping.kt),
and it requires the *same depth* as well as the same author. `ReplyThreader` indents
an answer under what it answers; merging across that indent would draw somebody's
answer as a continuation of the wrong message, which is a claim about the
conversation rather than a saving on pixels.

Polling is a separate switch from the window for one reason: opening at the newest
message is one request, and staying current is one every fifteen seconds. AniList
budgets roughly thirty requests a minute, so a reader on a metered connection may
want the first and not the second.

**A reopen refreshes the newest end of the cache, not its oldest page.** The store
keeps the last closed thread so a dismiss by accident is instant (see
`CommentThreadStore.close`), and the cache records both `oldestPage` and
`shownRows`. `open` used to aim the reopen at `oldestPage` - the page a reader
reached with Older - and merge it as a first read, which *replaces* the window. So
the sheet came back on the oldest page that was loaded, with every newer row gone,
and the conversation appeared to jump backwards. Messages kept going through the
same window and jumped with it. A reopen now aims at `lastPage(cachedReplyCount)` -
the newest page the cache ends on - and merges as a refresh, so the rows on screen
stay. A refresh does not re-aim at the current newest page: the page in hand is
still the right page, and jumping forward would skip the rows between. If the thread
grew exactly one page meanwhile, that page is fetched too; if it grew by more than
one, the pages in between were never fetched and there is nothing to bridge them
with, so the sheet opens the newest page as a fresh window rather than drawing a
conversation with a hole in the middle that Older can never fill.

**Three things must not move the reader, and each of them did.** A chat is a place
with a position in it, and this sheet has three code paths that change the rows above
the position - an Older page, a window that reveals rows it had already fetched, and
the scroll that follows a comment you just posted. Each one was wrong in its own way,
and all three were invisible in a screenshot.

- *Rows arriving above you.* `LazyColumn` is not reversed here (replies ascend, and
  the newest belong at the bottom), so prepending a page keeps `firstVisibleItemIndex`
  and moves the conversation: the comment being read slides off the top and every
  placement spring animates the jump. The sheet now remembers which reply was at the
  top of the viewport and how far into it you had scrolled, and puts that back after
  the list grows. [CommentWindow.prependedRows](app/src/main/java/com/anisequel/domain/usecase/CommentWindow.kt)
  decides whether a change is a prepend at all - only a list that *ends* with the old
  one is - so a refresh that replaced the newest end, a delete, and the first fill of
  an empty list are left alone rather than "compensated".
- *The editor closing.* The flag that says "this thread has been placed at its newest
  row" lived inside the thread, and the thread is *disposed* whenever the composer is
  up, because the two panes replace each other. Quote a comment five pages back,
  Cancel, and the flag came back false and the sheet re-ran its open-at-newest scroll:
  a teleport to the bottom of a conversation you had walked up. It is held by the
  sheet now, saveable, keyed by the thread. The same effect also stands down when a
  post is being scrolled to, because two scrolls starting on one frame cancel each
  other and the reader lands on neither row.
- *The scroll after you post.* It counted your comment's index in the *fetched* list
  while the list draws the *window*, so on a thread you had scrolled up in the index
  pointed past the end - `animateScrollToItem` clamps rather than throwing - and you
  stopped on the newest comment instead of your own. `CommentWindow.hiddenPrefixRows`
  is the difference between the two lengths, and the rows above the replies (the
  message head, the failure banner, the Older control) are counted by the one
  function the list itself uses.

**Refresh is a button, and it is one request.** The header carries a Refresh control
beside the line that says when the thread was last checked, because a reader who can
see "Checked 40s ago" does not need to tap, and one who sees "8m ago" knows the tap
will answer. It issues exactly the poll's request, and a second tap while one is out
does nothing: AniList holds a session at roughly thirty requests a minute - verified
against the live API's `X-RateLimit-Limit: 30` - and every screen in this app spends
from that one purse. Turning Chat view off re-reads the whole thread instead, since a
control that only worked in one of the two modes is a control that can only fail.

**A list item's key is a promise about its identity, and three rows broke it.** The
failure banner above a thread used to be keyed by *which* failure it was
(`window_error`, `refresh_error`, `load_error`), so a background check failing over an
Older page that had already failed re-keyed one row: Compose destroyed it and inserted
another, which ran the banner's fade *and* the placement spring of every reply below
it - the whole thread sliding because one sentence changed. It is one stable key now,
with the message and the retry chosen inside the item. The Older control and a
message's head row had the opposite problem: they were the two rows in the list with
no placement animation at all, so they popped into existence above rows that did
animate. And the shimmer over the GIF picker's waiting grid read its animated value
while *composing* colours, which recomposes the grid every frame - the failure
`ShimmerBox` exists to prevent, and the reason the picker draws one now.

The header's loader is gated the way every other loop in this app is. Material's
morphing indicator is an indefinite animation, and the header stays composed under the
manage dialog and the likers tray, so it ticked for a sheet nobody could see and
ignored the one setting the reader has about motion; `INSTANT` and a stopped lifecycle
now get a word instead of a loop.

**Attachments go to catbox.moe, and to pomf when catbox refuses them.** AniList has
nowhere to put a file, so "attach" means "hand it to a host and paste the address".
Catbox takes an anonymous upload - no account, no key, no OAuth - and serves the file
unchanged at `files.catbox.moe`, which is the only reason this can be offered without
asking anybody to register for a credential. The price is retention: anonymous files
are kept until two years of no views, so an embed on a comment nobody reads can
disappear. Settings says so, because a dead image six months later should be a thing
the reader chose.

In November 2026 that stopped being enough: catbox's API answers every anonymous
upload with HTTP 412 and "Uploads paused until I can resolve storage issues", so the
button could not attach anything at all. [ImageUploader](app/src/main/java/com/anisequel/data/network/ImageUploader.kt)
tries catbox first, then **imgbb.com**, then **pomf.lain.la**, and takes the first
host that stores the file. pomf is an anonymous clone that keeps the file permanently
(`pomf.lain.la` uploads, `pomf2.lain.la` serves), and imgbb is the site's own
anonymous form - a token scraped from its homepage and one POST to `imgbb.com/json` -
rather than its documented API, because API v1 requires a key and a key in a public
repository is a credential shared by every install. The alternatives were tried rather
than assumed: catbox's own Litterbox answers 403, `0x0.st` has disabled uploads, and
uguu.se and tmpfiles.org delete after three hours and one hour - an hour-long URL in a
comment is a broken image by the time anybody reads it.

**The order of that chain is a measurement, not a preference.** pomf *stores* the file
and then refuses to show it to AniList: a GET of a stored file carrying
`Referer: https://anilist.co/` is answered by nginx with an HTTP/2 stream reset (curl
exit 92), while the same file with no referer at all returns 200. This app sends no
referer, so the photo looked fine here; every browser on the site where the comment was
posted showed a broken image, which is what "my uploaded image doesn't work on Firefox"
report actually was. `i.ibb.co` answers 200 to the same referer, so imgbb now goes
before pomf, and the outcome carries `showsOnAniList` so the composer can say plainly
when a file landed on a host the site cannot read. `ImageUploaderChainTest` pins both
halves: the order, and which host declares itself invisible. The fallback stays a
chain, not a setting: the reader is choosing a photo, not infrastructure, and a failed
host is the app's problem to route around. Each host's success test is on its own
parsed file domain, because a refusal also arrives with a body that is prose or a CDN
page and that page must never become the embed; the chains are pinned in
`CatboxUploadProtocolTest`, `PomfUploadProtocolTest` and `ImgbbUploadProtocolTest`.
[CatboxApi](app/src/main/java/com/anisequel/data/network/CatboxApi.kt) is its own
`OkHttpClient` with no interceptors - the shared one attaches the reader's bearer
token, and a file host has no business receiving it. The host answers a refusal with
HTTP 200 and prose, so "is the body a `files.catbox.moe` URL" is the whole success
test, pinned in `CatboxUploadProtocolTest`.

The upload is `enqueue`d rather than `execute`d, and the call is cancelled from the
coroutine. A blocking call cannot be interrupted, so closing the sheet mid-transfer
kept the request, the file's bytes and a thread alive until the 150-second call
timeout - and the `mapCatching` that wrapped it caught the cancellation as a
failure, wrote a reason nobody asked for and left `isUploading` true. The `finally`
clears the flag whatever ends it.

**A message thread is a comment thread.** A direct message is a `MessageActivity`,
so its body is the activity and the rows under it are the replies AniList gives any
activity. The messages tab used to draw the body in a second sheet - conversational
bubbles, one reply box at the bottom of a scroll, no way to answer one line - and
the comment sheet drew the replies without the message. Two sheets, one exchange,
and the reader could quote neither. The comment sheet now takes the tapped message
as `CommentsState.head` (mapped by `MessageNode.asThreadHead`) and draws it with
the same row as every reply, so the message itself can be replied to and quoted;
the inbox row and the friend card both route there. The old sheet survives only for
a conversation with no message yet, where there is no activity to open - that is the
one place a first `SaveMessage` can be written. The head row draws no heart:
a message's like is an activity like, and this store only speaks the reply mutation.

GIF search answers from five places: **Safebooru**, anonymous, asked for
`animated_gif` at `rating:safe`; **nekos.best**, also anonymous; and
**Tenor v2**, **Klipy** and **GIPHY** when the reader has pasted a key. All were chosen
by elimination against the live services rather than against documentation (the
rejected hosts are recorded in `GifSearchApi.kt`'s own doc block, so the next reader
does not re-spend an afternoon on them): Tenor's public key-free API is gone
(`g.tenor.com/v1` returns HTTP 403 with `{"code":7,"error":"Tenor API is discontinued"}`
and `tenor.googleapis.com/v2` rejects the same string as `API_KEY_INVALID`), Giphy's historically published beta key
answers HTTP 403 `"msg":"BANNED"` - the *key* is blacklisted, not the client, since a
curl, a browser and an OkHttp user agent are refused identically - and a Giphy key
now needs a signup, starts as a beta key capped at 100 calls an hour, and its
`media.giphy.com/api/v5` surface is OAuth-issued. DuckDuckGo's image endpoint replies
with a bot challenge, Wikimedia Commons has MIME search disabled at the API ("Miser
Mode" - a `filetype:gif` search reports `totalhits: 0`), **Openverse - which does
answer anonymously and was the default for one CI cycle - indexes Creative Commons
media, so `anime reaction` returns zero tiles**, Gelbooru's DAPI answers 401 without
an account-issued key pair, Rule34 answers a CAPTCHA, and **Danbooru, which answers
200 and hotlinks fine, caps an anonymous search at two tags** - not enough to ask for
a safe animated series GIF, which is four. What is left that is anonymous *and* anime
is Safebooru, which is also what the browser GIF pickers in this community already
use.

**The two anonymous indexes are two different shapes, which is the reason there are
two.** Safebooru has the deepest catalogue and uneven tagging, so whether a character
name returns anything depends on somebody having put that tag on the file. nekos.best
is perfectly reliable and answers only its own ~40 reaction words: its metadata search
needs a *category* in `type`, so `?type=2` - the value its older documentation gave for
"GIFs" - comes back `"Invalid type"`, and a word it has no category for has no valid
request at all. It used to send one anyway, take a 400, and the grid reported "Could not
reach nekos.best" about a host it had reached perfectly well; it now refuses in those
words and names the index that can search a title.

**The gap between them - a reader typing a character name - was answered once and taken
out again.** `konachan.net` is the "safe" instance of a danbooru-style wallpaper board,
its `/post.json` takes no key, and it is tagged by character, so it fitted: measured
live, `animated order:score` answered 24 rows, 23 of them `.gif`, every one `rating:"s"`
(it spells its sort `order:score`, where Safebooru's DAPI wants `sort:score:desc`), and
`sample_url` equals `file_url` for 23 of the 24, which is the tile-budget problem
`booruTileUrl` describes. The client was written, registered and tested. Then it was
reverted, because *the rating on that board is assigned by the same community that runs
its explicit instance*, and "safe" there is a filter on a catalogue rather than a
guarantee about what a picker will hand a reader. A GIF search that ships into a public
AniList comment thread is not the place to find out on a case-by-case basis, and no
per-post rating check I can write changes what the surrounding site is. So the rule for
the provider set is now stated in the same place as the technical ones: an index is only
eligible if *what it hosts* is safe, not merely if it has a field that says so.

Two rules come with that choice. `rating:safe` goes into the query **and** a post
whose own rating field is not safe is dropped on the way out: a booru is user-tagged,
a filter argument is a request rather than a guarantee, and this picker puts an image
into a comment that other people read. (The spelling is load-bearing: this asked for
`rating:general`, which the site does not know, so every search answered an empty
page.) And a phrase is rewritten into tags, because a booru matches tags, not
sentences.

**The rewrite is three requests, tried in order, not one.** `spice and wolf` ANDs
`spice` with `wolf`, and no post carries both - the series is the single tag
`spice_and_wolf`. So a search is asked first as its words, then as the whole phrase
with the stop words kept and joined by underscores, then as its **first word with a
`*` on the end**. The third is the one that finds a show whose catalogue name is not
the name anybody types: `kaguya_sama` and `kaguya sama` both answer nothing, while
`kaguya*` answers `kaguya_wa_kokurasetai` posts, measured live. A single word gets no
prefix tier - `holo*` is a wider and worse question than `holo`, and the first tier
already *is* `holo`. Only a page that found nothing *and* has nothing left falls
through: a full server page that this app's rating filter emptied is a search that is
working, and handing it to the next spelling would abandon it over a patch of
filtered posts. The tier a reader is paging inside is carried in the cursor's prefix,
because the providers do not page the same way and the spellings must not be mixed
mid-scroll.

The picker says which index it is answering (`Search Safebooru for a GIF`), because a
booru's miss and a keyed index's miss deserve different sentences, and naming it is
also the only visible proof that a Tenor key in Settings took effect. An empty search
offers two labelled rows rather than a cursor - reactions, for the thing you want to
say, and series, for the show you have in mind - and every chip in both rows was
checked against the live index with this app's own request shape before it went in. A
chip that searches into an empty grid reads as a broken picker rather than as a gap in
the catalogue.

A key is never committed: `KeystoreIntegrityTest` is not the reason so much as the
same reasoning - a bundled credential is a shared rate limit and a public secret.

Storing that key is why `KeystoreTokenCipher` now takes its alias. A decrypt failure
deletes the keystore entry, deliberately, because an invalidated key is worse than no
key - and a reader's unreadable GIF key must not be able to destroy the entry their
AniList token is sealed under, which would sign them out of the account to fix a
setting.

## 1.8.8: a reaction search is a grid, and a name is a hand-off

Gifukai became the default with one random scene per search, and a grid holding one
tile read as *"there is exactly one hug"* when the API meant *"here is one of many"*.
The endpoint has no cursor and no count parameter - its README documents neither, and
`/v1/library`, which can browse by anime, needs an `X-Library-Key` that is not publicly
issued - so the grid is built the only way the keyless API allows: twelve asks in
parallel, deduplicated by URL, first nine distinct scenes kept. Parallel is the point:
the grid costs one request's latency, not twelve, and the API documents no rate limit.
A small action folder repeats itself before twelve draws, so the duplicates are
dropped and what remains is the whole folder; a draw that fails does not sink the
scenes that arrived, and only a batch where every draw failed reports an error. The
shuffle row survives as "Shuffle for a fresh set": the store evicts the cached batch
and the next ask draws a new one.

The other half is the search the default could not answer at all. An anime or
character name is not a reaction word, and the old refusal named Klipy or Safebooru
and left the reader to find Settings and switch provider to finish the thought they
started. The factory now wires Klipy - on the reader's saved key when there is one,
the bundled key otherwise - as Gifukai's `nameSearch`, so a name is answered where it
was typed. Every hand-off answer carries a `GifPage.note` saying which index gave it,
because the placeholder still names Gifukai and a substitution that is not said out
loud is the reader searching one catalogue and getting another's tiles. The note also
hides the shuffle row: a Klipy page is ranked, not drawn, so re-asking it would redraw
the same tiles. A hand-off page keeps Klipy's own cursor, so name searches page; an
empty one says the miss is Klipy's and names Safebooru as the tag index that can still
answer - the first wording named Safebooru as the search that had found nothing, which
told the reader a catalogue they never asked had refused them; a failed one wraps
Klipy's sentence in the hand-off's, so a rate limit is never blamed on the index that
never saw the query.

The second pass over the same release fixed what the grid exposed and added what the
picker was missing. A failed *next page* used to re-fire the instant its loading flag
dropped: the grid asks for more whenever its last rows are visible and no load is in
flight, so a reader parked at the bottom of a grid whose next page kept failing aimed
a request loop at a host that had just said no. `loadMore` now refuses while an error
stands, and the line under the grid carries a Try again button whose `retryPage` is
the only thing that clears the error and asks again - a tap, not a scroll position.
The blank field offers the sheet's answered searches back as chips (newest first, one
per normalised word, only searches that returned tiles, session-scoped like the recent
picks and surviving a clear for the same reason), because the word a reader wants
again is usually one they already typed. nekos.best stopped refusing the word forms
its own categories answer - "crying" is `cry`, "headpat" is `pat`, first reaction word
in a phrase wins, the rule Gifukai already used - with every alias target checked
against the category set so a mapped word cannot send the request the check exists to
prevent. The picker's measured chip vocabulary moved to `GifSuggestions.kt`: the lists
change when a live index is re-measured, the pane changes when its states change, and
one file doing both had passed the size ceiling.

The third pass spent the rest of gifukai's shape. Its `?pairing=` filter is the one
capability no other index in the app has, and the client was not sending it: a query
now reads the genders it names and asks for `ff`, `mm`, `fm` or `mf`, with the mixed
pairs following the order the reader wrote them (`girl and boy` is `fm`, `boy and
girl` is `mf`) because that is how the API spells them. A lone "girl" is a person in
the scene, not a pairing, so same-gender requests need the explicit phrase ("two
girls", "girls only") and everything else keeps the endpoint's own spread. The filter
composes with the kiss folder, so "boy and girl kiss on the cheek" sends both.

The word table grew from the API's aliases to the shapes a phone keyboard produces:
plurals, past tenses, near-synonyms, and two-word actions whose meaning is not in
either word ("high five", "holding hands", "lap pillow"). It is still a hand-written
table rather than a stemmer, and a test now checks every alias target against
`ACTIONS`; a stemmer would answer "waving" and then turn "Fern" into a reaction, and
the endpoint set is small enough to audit. The chips follow the same rule: the
reaction row now exposes twenty-eight of the sixty-eight actions, and a Pairings row
offers the four mixed and same-gender phrases as whole searches. Names became a row
of their own - Anime and Characters - on the providers that answer free text, which
includes Gifukai through its hand-off; Safebooru keeps the measured Series tags and
nekos.best gets no name row at all, because a chip that opens an empty grid is a
worse teacher than no chip.

The joke pool's dark register grew by sixty lines and the pair crossed the size
ceiling, so the dark half moved to `JokeLinesDark.kt`. That is a split by subject -
how the work is made stays in `JokeLinesShow`, what happens to it afterwards moves -
not a halving to satisfy a number: the two lists are still read together when a line
is added or moved, because a reader who switches one off usually switches both off.

## A centred image, and why alignment lives on the block

`~~~img100%(https://…/card.svg)~~~` is what AniList's own editor writes for a
centred banner, and the API answers the same bio as
`<center><img width='100%' src='…'></center>`. The old parser matched every
whole-line image form with `matchEntire` on the **source line**, and inside a
single-line `~~~…~~~` span the source line is the whole span including the
tildes — so the image code could never be the whole line, and the centred branch
printed the markup as a sentence.
[NovaMarkdownElements.kt](app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaMarkdownElements.kt)
parses the inner text as a block and
[NovaMarkdownParser.kt](app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaMarkdownParser.kt)
stamps `NovaAlign.Center` on whatever it produced. The width suffix travels with
the node, so `img100%` is a banner and `img220` stays a strip.

The second half was not a parser bug at all: an SVG could not be *decoded*.
Android's `ImageDecoder` at `minSdk = 31` reads PNG, JPEG, GIF, WebP and HEIF; a
bio card drawn live by a server arrives as `image/svg+xml` and failed silently.
`coil-svg` still registers `SvgDecoder` as the fallback, but **AndroidSVG is a
partial implementation of a large specification**: a card that nests `data:`
images or embeds `@font-face` fonts draws incompletely. NovaMarkdown therefore
gives SVG its own Chromium leaf (`NovaDynamicSvg.kt`) and leaves the rest of the
document native; see the NovaMarkdown notes above.

**Every image is a link on AniList, and every image is now tappable here.** The
renderer only installed `clickable` when the markup wrapped the image in a link
(`[![cover](img)](target)`), so a plain `img(url)` or `![alt](url)` - the form an
ordinary screenshot or GIF uses - had no press feedback and opened nothing. The
author's target wins when there is one, and the image's own URL is the fallback
(`imageTapUrl`): the parser has already made that address absolute, and it is the
same URL Coil draws, so the tap opens the picture the reader is looking at.

**A bio's images keep their own sizes, and formatting cannot hide one.** A profile
bio is the one AniList field that is mostly pictures - a full-bleed banner, a GIF
between two headings, a spoilered reveal - and the app was the worst place to read
them, in three ways that produced no error. The API returns a *sized* image as HTML
(`<img width='100%' src='…'>`), and the parser read only `src` and `alt`: every
sized image fell through to the renderer's size-less default, so a bio built from a
100% banner and two 220px strips drew three full-column slabs. The width is captured
now and carried in the same spelling as `img220(...)` uses, so one pair of clamps
sizes both kinds - and `?width=` inside a URL is not the image's width, which is why
the attribute pattern requires preceding whitespace. An image *inside* formatting was
worse: `**![banner](x.gif)**` is what a bold heading line of a bio produces, and the
question "does this paragraph hold a bitmap" only looked at top-level tokens and at
links, so it answered no, the paragraph took its clamped-`Text` branch, and the
reader saw the alt text as a link. The search is recursive now, over every run that
can carry children, and opening a run costs only its own styling when it really does
wrap a bitmap. Third, and the one that deleted content: the about card refuses to
collapse a bio carrying an image, but it asked that question of the *top level* only -
so a banner inside a centred `~~~` span, a `~!…!~` spoiler or a quoted comment (each
of which holds its content in a child list) left the bio looking image-free and
collapsed it with the picture below the clip. The check walks the document the way the
renderer does, and `previewKeysIn` - which decides which posters to fetch - walks the
same three nesting sites, because a collector and a renderer that disagree about where
content hides produce a card with no artwork, not an error.

**The composer's size commands are for every attachment, not only for GIFs.** The GIF
pane has always written the width the reader chose - `img220(url)`, `img50%(url)` -
and centred or spoiler framing with it, because a full-size animation in a comment is
the one embed that shoves a 360dp thread around. A photo picked from the device went
through the same `img()` markup and got neither choice: it was always the site's full
width, always unframed, while the composer had offered the controls for the other
file type all along. A screenshot of a title card is precisely the image a reader
wants small and behind a lid. [AttachmentEmbedRows](app/src/main/java/com/anisequel/ui/screens/profile/AttachmentEmbedRows.kt)
is now one control used by both paths, and the choice is held per draft: a size picked
for a new comment must not decide the size of a photo inserted into the edit open
behind it. `""` is the spelling of "Original" throughout, which is also what the chip
row compares against - comparing the label instead of the value left every chip in the
row looking unchosen after you picked Original.

## The window colour, seen only in a fast tap

Every page arrives scaled to 94% while fading up, and the page it covers fades out
at 98%. For a few frames neither is full-size and neither is solid, so what shows
through is the `Box` behind the `NavHost` - which had no background, and whose
fallback is the platform window, painted black. A double tap on the Settings icon
was therefore a black screen between two correctly themed screens. The fix is one
`Modifier.background(MaterialTheme.colorScheme.background)` on that container: the
cross-fade is the app's motion language and stays, and what was missing was a
surface behind it.

## A comment row is one line, and what gives way when it is not

The controls under a comment were a `FlowRow`, which is the right answer to "five
targets under a body of any width" and the wrong one to "where is the button that
edits my comment". A wide top-level row put the overflow beside Reply and Quote; a
threaded row ran out of line and dropped it under the timestamp. The control that
changes your own comment was therefore in a different place depending on how deep
somebody else's reply was - and the rows that needed it most were the narrow ones.

The bar is one `Row` now, and the order of what gives way is a rule with numbers in
it: the words "Reply" and "Quote" go first, because their glyphs stay inside the same
48dp targets, and only a row too narrow even for that loses a continuation's
timestamp - the one thing on the line that the header above it has already said,
because a continuation is somebody speaking again within minutes. A *control* is
never the thing that goes. `commentActionBarForm` is pure and `CommentActionBarTest`
holds the arithmetic, because there is no device here to measure a phone against.

The same row also carries a line down the gutter its avatar would have used, in one of
three colours: primary for the comment the open editor is answering, faded primary for
the viewer's own, surface grey for everybody else. One element with three meanings is
deliberate. A thread is read by following lines, and a reader who can see which line is
theirs does not have to hold their own name in working memory across a hundred
comments - which is what finding your four comments in somebody else's thread actually
requires today.

The composer's size and framing chips follow the same principle: they describe a file,
so they appear with a file. The rule is the URL the upload wrote, tested against the
draft's own text rather than a `hasPhoto` flag, because the reader can delete the
`img220(...)` the upload inserted and the chips would then be describing a file that is
no longer in the message. Posting clears the field, and clears them, without the
editor having to remember to reset anything.

The same reason makes the chips *rewrite* the embed: `embedSpanFor` finds it by its URL
and `embedMarkdown` writes the new one over the whole span, wrapper included, because a
row that only sets the style for the next upload is a row that does nothing while you
look at it. The two share their wrapper spellings - `~!`/`!~` and the fence pair - so
the row cannot fail to recognise what the upload wrote.

## A seasonal sky is one clock and one seeded list

The overlay above every page - snow, powder, crystal, needles, sakura, clover, maple,
oak, ginkgo and dandelion, grouped by the season that owns each one - is
deliberately the cheapest thing that can look alive: no per-particle animation objects,
no `Animatable` per flake, no composition state per frame. `seasonalParticles` builds
one immutable list from a fixed seed, and `SeasonalParticleLayer` computes every
position from a single `Float` of elapsed seconds. That single value is read only inside
the `Canvas` draw lambda, so sixty frames cost sixty repaints of one layer and zero
recompositions of the page behind it. Adding an animation driver per particle would have
made the layer the most expensive thing on the screen it decorates.

The seed is fixed rather than re-rolled, for the same reason the dashboard memoises its
computed rows: the overlay is mounted in the app root, so a list rebuilt on a
recomposition would visibly re-roll the entire sky whenever anything anywhere in the app
published a new state. Because the same random stream is consumed in order, raising the
density *appends* flakes to the end of the list - the ones already falling keep their
positions. That property is pinned by a test; without it the density slider would read as
a "re-shuffle" button.

Two gates stop it. `rememberIsResumed()` keeps the loop from ticking behind another app,
and `MotionStyle.INSTANT` freezes the clock where it is - a still scattering of shapes,
not an animation that ignores the one setting that says "stop animating". The loop is
throttled to sixty updates a second so a 120Hz display does not draw the sky twice as
fast, and a stalled frame is capped so returning from a pause does not teleport every
particle across the screen at once.

The layer itself still has no pointer input. It is drawn above every page, so one
`clickable` or `pointerInput` in `SeasonalParticleLayer.kt` or
`SeasonalParticleHost.kt` would eat the first tap everywhere in the app, and the
symptom would be blamed on whichever screen the tap landed on.
`SeasonalParticleHostTest` fails if either file grows one. Since 1.8.1 the sky does
react to taps and scrolls, so those observers live in `SeasonalAmbient.kt` and are
installed on the app root by `rememberSeasonalAmbientModifier`. A *parent* pointer
observer does not compete with its children: it reads every event in the Initial
pass and never calls `consume()`, so buttons, chips and lists still get their first
tap. The scroll side is a `NestedScrollConnection` that observes `onPostScroll` and
returns `Offset.Zero` - an observer that returned the delta would shorten every
list in the app. The same test pins both properties. Navigation is a third input
with no observer of its own: `MainBarHost` stirs the same wind when the route
changes, so the sky notices the UI moving even without a finger.

## Snow does not simulate flakes; it remembers where they crossed the edge

A settling drift is the one part of the sky with memory, and the obvious design -
a particle object per flake with a landing position and collisions - would have
made the decoration heavier than the pages it covers. `SeasonalPile` instead keeps
one normalised column of heights. When the clock wraps a falling particle's cycle,
the layer deposits a small kernel of mass at that particle's lateral position. The
pile is therefore made of exactly the particles the reader watched go past, without
a second simulation that could disagree with the drawing. The field is normalised,
so the depth slider is a multiplier on the drawn height and never resets what has
already accumulated.

Two details are deliberate. Columns are interpolated in `heightAt`, because drawing
48 nearest-column samples looks like a bar chart rather than a bank of snow. And
landings spread across five columns rather than one, because a spike-per-landing
pile is a comb. The drift's baseline is the screen's bottom edge: it gathers on
the floor and passes behind the floating bar. It used to be lifted to the bar's
measured top edge, which left a gap the height of the bar's own padding and made a
drift that should look like it gathered on the floor look like a shelf.

The bar now publishes its actual capsule bounds from its own layout - not a height
- so a second overlay can draw snow along the surface the bar really has. The
bridge is `SeasonalChrome`, and its values are snapshot state rather than the old
plain volatile field: the cap has to invalidate when the sky is switched off or
its shape changes, and at that point the layer that owned the frame loop is gone.
Both values are still read only in draw lambdas, so the bar's layout never
recomposes the page behind it.

The drift also has to stop growing. A deposit adds less the fuller a column already
is, and every landing frame compacts the field by a small fraction, so the two
find a stable depth instead of reaching the cap and turning into a flat white
band. Relaxation still runs on the low tier with no diffusion, because compaction
is the half that keeps the field below its ceiling. Glyphs on the resting drift are
drawn at a wider stride than the 1.8.1 version: a full leaf path every two columns
was a carpet rather than a drift, and it was the most expensive thing in the pile's
draw.

Colours are fixed per shape and per variant rather than taken from the theme. A
snowflake tinted `onSurface` is black on the light theme and white on the dark one,
which reads as debris rather than snow, and a seasonal effect that follows the
wallpaper is no longer the season the reader chose. The 1.8.0 palette measured below
3:1 against a white surface for every shape but maple - and each particle is drawn
at 0.55 to 1.0 alpha, which takes them lower still. The 1.8.1 palettes keep that
trade rather than claim it was solved: a flake dark enough for 3:1 on white is a grey
smudge on a true-black page, and this layer carries no information, so it is allowed
to be quieter on light than on dark. The numbers are kept as history, not as a
current measurement; re-derive them before changing a palette and claiming contrast.

The shape chips in Settings draw their glyphs with the same `drawSeasonalParticle`
the overlay uses, so a chip cannot promise a snowflake the sky does not draw. Each
shape also carries its variant count and palettes there, which is why a sky mixes
three snowflakes instead of stamping one sixty-four times.

## 1.8.2: the sky is matter, and it all falls one way

Ten shapes, four seasons, one direction. Fireflies and starlight were removed, and
with them `ParticleDirection`: they were the only two shapes that rose, the only two
drawn from light rather than an outline, and the only two readers could not name at
fourteen dp - a firefly is a soft dot with two slivers, a sparkle is a dot with four.
Encoding a second travel direction, a second speed band and a `twinkle` sine that only
ever drove those two, all to keep two glow shapes in a list of petals and leaves, was
the more expensive option. A removed shape is still read back as snow rather than as a
blank sky (`SeasonalEffect.fromStorage`), and `SeasonalParticleHostTest` pins that all
three deleted entries stay deleted - in the domain *and* in the drawing files, because
an unreachable `drawFirefly` is dead ink that the next reader will assume is load-bearing.

Everything that is flat enough to catch air now turns over as it falls. The layer
computes a signed squeeze per particle and the shape dispatcher applies it as a
horizontal scale *inside the rotated frame* - which is the whole point: a leaf turning
edge-on narrows along its own stem, not along the side of the screen. It is a matrix
rather than a re-parameterised path because this runs for every particle on every frame,
and it never reaches zero (`MIN_FACE_RATIO`): a particle that disappears for a frame
reads as a dropped frame, not as an edge-on leaf. How far a shape rolls is
`SeasonalEffect.tumbleResponse`, a property of the shape next to `windResponse` and
`swayResponse` for the same reason as always - a `when` branch in the draw loop is a
branch a new shape can forget, and forgetting it takes another shape's motion silently.

The autumn leaves stopped being polygons. Maple, oak and ginkgo are now drawn from
width functions whose samples are walked as quadratics anchored at the midpoints between
them, which makes the tangent continuous wherever the reader can see it; the oak's twelve
hardcoded curves (which is why every oak in the sky was the same oak) are one loop over an
index instead. Nothing in those builders allocates per particle - no local captured
helpers, no fresh path per shape - because they run inside the same loop as the placement.

Two rules that look like regressions and are not. **Settling and wind default to off**, and
`SeasonalPreferences` reads an absent key as false: a drift along the bottom of every page
and a sky that leans on every scroll change how the app itself feels, so an install that
predated them must not wake up with both switched on. **Quality is a setting**, resolved
once per process (`SeasonalDevice` caches the `ActivityManager` read - both the host and
Settings were making the binder call). `Auto` classifies from RAM and core count and lands
on mid-range when the reading comes back empty, because guessing "this phone is weak" from a
stub degrades a flagship invisibly. The tier changes how many particles are generated, how
often the clock steps, whether a flake gets its branches, and whether the drift gets smoothed.

The last one is a bug fix worth keeping straight: the pile's smoothing pass used to run on
*every* frame, which is a diffusion stepped at sixty hertz - within a minute it flattened the
whole drift into one band and spent a full pass plus a fresh `FloatArray` doing it. It now
runs only on a frame in which something actually landed, into a scratch buffer the pile owns.
`settlePile` returns the landing count for exactly that decision.

The bar now carries the weather too. `SeasonalBarTrail` draws a cap along the
capsule's real bounds, over the bar, from the same `SeasonalPile` the drift is drawn
from - so the thickest snow on the bar is the deepest part of the heap below it. It
takes no pointer input, runs on the sky's existing clock, and falls back to a thin
dusting when Settling is off so a snow sky does not leave the pill perfectly clean.
The layering matters: the drift is a sibling of the bar and paints behind it, while
the cap paints after it. The two are one composition contract, pinned by
`SeasonalParticleHostTest`; the old height-only bridge could not tell where the pill
actually ended, which is how the drift ended up hovering in the bar's padding.

The falling field is no longer flat. Size, fall speed and opacity are rolled together
(`seasonalParticles`), so a large flake is near, fast and bright while a small one
hangs back and fades; each particle's gust response varies with its flutter; and the
far half of a turn is dimmed as its underside comes round. The vertical path is eased
within each cycle, and every harmonic is evaluated on an angle folded into one turn,
so a long uptime cannot erode the wave into a fraction of a degree. The draw reuses
one `Path` and one placement object for the whole frame rather than allocating them
per flake.

Wind had two bugs of the same family. Gesture gusts were the only wind, so switching
Wind & touch on with a still page open did nothing at all - which reads as a broken switch,
not as an unfinished feature; there is now a slow ambient breeze underneath the gestures. And
a drag was counted twice, once by the pointer observer and once by the nested-scroll
connection that sees the same delta, so every list storm. The finger owns the drag and the
connection owns the fling after lift (`SeasonalWind.fingerDown/fingerUp`) because that is the
only split that keeps both the pages that participate in nested scroll and the ones that do
not.

## 1.8.2: spoilers are a nesting problem, and GIF search is a provider problem

AniList writes spoilers as HTML: `<span class="markdown-spoiler" data-label="Episode 4">`
inside a sentence and `<div class="markdown-spoiler">` around a block, with the older
`<div rel="spoiler">` still in old posts. The parser now reads all three. The hard half is
pairing, not recognising: `matchingCloseTag` counts same-named opens by tag depth, so an
arbitrary `<div>` inside a spoiler closes before the spoiler does and two spoilers on one page
each get their own lid. A `<span>` whose payload contains a newline is a block, not an inline
spoiler; the block walk claims it before the paragraph path runs, so the two cannot disagree
about ownership. Depth is capped at three (`MAX_SPOILER_DEPTH`); a fourth opening is left as
the author typed it because a control inside a control inside a control inside a control has
nowhere to put its tap target, while the text is still readable.

The label is metadata, not markup: it is trimmed, an empty one disappears, and one containing
braces, angle brackets or a line break is dropped whole rather than sanitised. What is behind
the lid is parsed as a full Markdown document, which is why `NovaSpoiler` now re-enters
`NovaMarkdownView` with the host's cover and preview maps instead of drawing a paragraph.
The inline form parses its payload too, but keeps its children out of the link annotation:
two `LinkAnnotation`s over one run is the shape Compose resolves arbitrarily, so a nested
inline spoiler is not independently tappable - the block form is.

GIF search changed from "Tenor or the booru" to a provider choice. Tenor's public API was
retired in June 2026; keeping the saved key is deliberate (losing a credential silently is
worse than a search that says why it failed), but it no longer decides which index is used.
`CommentMediaSettings.gifProvider` records the choice, each key lives under its own encrypted
DataStore entry, and a keyed provider with no key falls back to Safebooru at read time while
keeping the choice. Klipy and GIPHY are the keyed replacements, and nekos.best is a second
keyless reaction index. The empty-grid sentence moved onto the provider (`GifSearchApi.emptyHint`)
because "boorus match tags" is true of Safebooru and false of nekos.best, and the picker used to
write the booru's advice for every narrow index.

The loading shimmer was allocating a new `LinearGradient` per skeleton per frame. Its sweep is
a three-stop band with the same colour at both ends, so the frames outside the band are exactly
`surfaceContainerHigh`; drawing that colour as a solid base and translating one cached band over
it is the same picture with one shader instead of sixty a second. `drawWithCache` keys the band
on the box size, and the phase is still read in the draw phase.


## 1.8.3: the inbox is two queries, and the sky has a frame budget

### The received half of the inbox was never asking for its own type

`Page.activities` has no recipient filter, so a message the reader *received* can
only be listed through `Page.notifications(type_in: [ACTIVITY_MESSAGE])`, and that
field answers `NotificationUnion` - not a concrete type. A union has to be told
which member each row is, and AniList's own documentation says so: `__typename` is
required. The document did not select it, while
`MessageNotificationNode` kept reading `@Json("__typename")` and `isUnrecognised`
kept filtering on it. Three consequences, all silent:

- the guard that decides "this is not a message notification" could never fire,
  because the field it checked was always absent;
- the fragment had no discriminator for the union, which is the case AniList warns
  about rather than the case it handles;
- every unit test stayed green, because the hand-written fixture supplied the
  `__typename` the query never asked the server for. That is the exact shape of
  test the repository rules warn about: it pinned a payload, not a requirement.

The sent half kept working the whole time, which is what made this read as "one tab
is broken". `Page.activities` answers `ActivityUnion` and the server resolves those
from the row's own class - measured against the live endpoint with a public query and
no token at all. So one union resolved and the other did not, and only the half that
needed authentication *and* the missing field was affected.

The fix is one line in the document, plus the assertion in `FriendsAndMessagesTest`
that fails without it: `__typename` must appear inside the notifications selection
set, before the fragment.

### A frame rate is a separate choice from a quality tier

`SeasonalQualityTier` has carried a `frameHz` since 1.8.2 (60/45/30), and it was the
only answer: the reader could say how much the sky draws but not how often it moves.
Both are now choices, and they are independent for two reasons a reader actually
meets. A 120Hz phone may want a full sky stepping at thirty because frame *time* is
what competes with scrolling. A 60Hz phone cannot be given 120 by any tier, however
high-end its chipset.

`SeasonalFrameRate` (Auto / 30 / 60 / 120 / 144) resolves through
`seasonalFrameHz(rate, tierHz, deviceHz)`: what was asked, clamped to the tier's
range, then clamped to the panel. Rounding rather than truncating is the load-bearing
part - Android reports 59.94 and 119.81 for the names people use, and pacing a 120
budget against 119.81 skips a step every second and a half. A device that reports
nothing (a context with no display, a stub, a fold mid-transition) is read as 60
rather than as "no ceiling", because the failure being guarded is the overlay asking
a slow panel for frames it will never hand over.

Above sixty there is a second half to the problem, which is why the host and not the
layer deals with it: the system buckets a window into a refresh-rate *category* and
leaves ordinary content in the default one, so Compose can pace its frame loop at 144
and still be handed sixty frames a second. The host asks the composited view for the
max category while the sky is on and above sixty, and puts it back otherwise - the
battery cost of a high-rate window belongs to the state that needs it.

The Settings page offers only the rates the screen reports (`availableSeasonalFrameRates`),
because a 120 Hz pill on a 60 Hz phone is a control with exactly one effect: none. The
list is re-read when the app resumes, which is what makes the pill animate in when the
reader goes and unlocks the rate in the system settings - so unlike the quality tier,
this reading is deliberately not cached for the process. A choice that has *become*
unavailable stays drawn and still selected: the system setting can come back, and a
selected option that has gone silent reads as the app forgetting the choice.

### The chip is a legend, not a frame of the sky

The Settings shape chips draw with `drawSeasonalParticle`, and that stays: the
day a chip is illustrated separately is the day it can advertise a shape the sky
does not fall. What was wrong was the *pose*. Every chip asked for `variant` zero
at a radius of `0.32` of its own box, which had two consequences. For the four
shapes that share the snow dispatcher, variant zero is one drawing shown four
times, so the winter row could only be read from the words beside it. And 0.32 of
an 18dp chip sits about two pixels above the point where each shape drops its
branches, veins and barbs (`radius > 5f`), so the same saved setting drew a fern
on one phone and six bare spokes on another.

`seasonalGlyphLegend` is a pose table: a radius fitted to each shape's farthest
ink (a petiole at 1.2 radii, a seed's halo at 1.3), the variant that *names* the
shape at chip size, a tilt small enough to stay a posture rather than the sky's
tumble, and a hairline floor for ink that would otherwise fade under half a
pixel. The floor is a parameter the dispatcher caps at six percent of the radius
and defaults to zero, which is what the overlay and the drift pass - so a frame
of weather pays nothing for a pictogram, and the legend cannot fuse a seed's
twelve filaments into one fan.

The snow family and the glyph moved out of the dispatcher when this landed: that
file was at 699 lines under a 700 ceiling, and routing, weather and a pictogram
change for three different reasons.

### A ceiling the loader can only be told once

The Device management card offers 256 MB to 5 GB of cover art, read from a single
string key. It is a preferences file rather than the DataStore every other
preference uses because the number is consumed at exactly one moment - Coil
building the app's image loader in `AniSequelApplication.newImageLoader()`, a
synchronous factory called from the first image request - and a blocking DataStore
read there is a stall whose cause nobody can see, since the symptom is a slow first
screen.

The consequence is stated in the UI rather than hidden: **changing the ceiling does
not resize the cache that is running now.** `DiskCache` publishes its ceiling as a
`val` (checked against Coil 2.7.0), so the new size takes hold at the next process
start, while clearing empties the disk immediately. A pill that appeared to do
nothing at the moment you tapped it would be the bug; a pill that says when it takes
effect is a limit of the pipeline.

### The snow stays off the bar

1.8.2 added a cap of snow on the navigation bar's own pill: a wavy strip along its
top edge, drips over its face, a sparkle, and the pill's measured bounds published
from the bar's layout into `SeasonalChrome` so a second Canvas could draw over it.
The reader asked for the weather to stay off the control they press, and the honest
way to remove a behaviour like that is to remove the whole channel with it. So
`SeasonalBarTrail`, `SeasonalChrome`, the layer's `publishesBarTrail`, the bar's
`onCapsuleBounds` parameter and the `onGloballyPositioned` that fed it are all gone;
the drift keeps gathering on the screen's real bottom edge, behind the bar, which is
what the pile was doing anyway. Deleting the publishing path also deletes a layout
callback that wrote state on every pass.

### Hiding a row is the reader's, not AniList's

The inbox can now dismiss a row and can mark what arrived since the reader last read
it. Both are preferences (`MessageVisibilityPreferences`), because AniList has no
"remove this from my inbox": a message deleted server-side stops existing for the
person who sent it, and a private message that vanishes from one side of an exchange
is a data loss, not a tidy-up. So:

- A row is hidden under the *side* it belongs to, decided by `MessageNode.sideOf`
  (the same `isSentBy` test that draws the direction line), not by the chip that was
  selected - under `All` one list holds both, and dismissing a message the reader
  wrote must not also hide the reply they received.
- The stamp is the epoch second a message was *opened*, never the second the tab was
  drawn: a badge that cleared the moment the list appeared would never be readable,
  which is the only thing it is for.
- `resetNotificationCount: false` is sent explicitly. Omitting it is a reset on
  load, and AniList's unread count is not this app's to clear.
- The option switch lives on the tab rather than in Settings because it is about this
  list, and switching it off does not move the stamp: the two are separate decisions,
  and turning the badge back on should show what it showed before.

### The paged caches had a TTL and no ceiling

Every cache in the repository expires on the reader's refresh interval, but the
expiry is only consulted when the *same key* is looked up again. Nothing ever asked
for page 42 of a feed once it had scrolled away, so nothing released it: the maps
grew for the whole session, and the cost arrived as a hitch in the middle of a fling.
`MAX_PAGED_CACHE_ENTRIES` plus `expiredThenOldestKeys` bounds them - expired first
(an answer outside the TTL is a wrong answer kept around), then the oldest stamps, so
what stays is what the reader is likely to scroll back into. The rule is a top-level
`internal` function for the reason `mediaCoverBatches` already is: it is the thing
that must not regress, and the maps it is applied to are private state.

### Covers: the best art each slot can actually show

`MediaCoverImage.bestUrl` stays `extraLarge` first - the hero, the backdrop and the
full-screen viewer are the pictures the reader looks at, and they should be the best
AniList serves. What changed is the 22dp relation chip on a dashboard row: it asked
for the same file as the backdrop, and AniList's `medium` is already about three times
the pixels a 66-device-pixel slot can place. `smallSlotUrl` exists for that, and the
fallback order is unchanged so a response that omits the smaller size still draws.

Two frame-cost fixes came with it. The wavy progress bar rebuilt a fresh `Path` with
96 segments *per frame per card*, which is how a smooth fling turns into a GC pause
when a screenful of cards is on screen; it rewinds one remembered path now, the way
the seasonal shapes already draw. And the lists that mix row types - the dashboard,
the inbox, the library grid, the arriving rows - name a `contentType`, so a fast
scroll recycles a slot instead of composing a new one every frame.

## 1.9.9: markup the site writes, and the gaps a preview leaves

### `<escape>` is AniList's wrapper, not its content

A profile bio in the Hall of Fame format came back printing its own markup:
`<escape>"Hell's Paradise" (https://anilist.co/anime/128893/)</escape>` rendered as
the tags, the quoted title, and the URL on its own line. `<escape>` is not in
AniList's published Markdown guide, and the site itself does not show it - its
sanitiser unwraps a tag it does not recognise and keeps the text.

The parser now does the same, before entities are decoded: any real tag outside
the set the renderer has a branch for is removed and its contents kept. Doing it
before the decode is what keeps an author's escaped `&lt;escape&gt;` visible as
text instead of eating it; doing it after the `<br>` normalisation is what keeps
it from removing the newline a `<br>` just became. The tag pattern requires a
letter after `<`, so `2 < 3 > 1` and `<3` are sentences, not tags.

`<a href="…">` and `<code>` are documented AniList markup, so those gain real
renderers rather than being unwrapped: the anchor becomes a Markdown link (bare
`<a>label</a>` keeps its words and drops the tag, which is the readable half of
the site's coloured-text trick), and `<code>` is the same token as a backtick
span. The public `parseInlines` entry runs the tag pass too - it was only in the
whole-document path, so a preview or a test holding one line still saw the tags.

### A code run is drawn from the reader's accent, not from a fixed grey

Inline code and fenced blocks used `surfaceContainerHighest`, which is a grey chip
whatever palette the reader picked - on Golden Hour it was the one surface in the
card that belonged to another theme. Both now use a translucent `primary` wash
over the card (14% inline, 10% plus a 22% hairline for a block), so the code run
inherits the accent and stays legible without a separate token per palette.

### Two more card styles, and no preview with its own copy

`GALLERY` is a framed print: hairline border, rating in the poster's top corner,
name below. `CINEMA` is the inverse: full-bleed cover, name over the foot, rating
as a quiet line in the body, plus the cover-tinted glow. They are rows in the
placement table, not composables, so the Library grid, the dashboard rows and the
settings preview all draw them from the same four facts. `metaCornerFor` is what
keeps Gallery's top-start rating from stacking on the Library's progress pill -
it moves the pill to bottom-start, and the test pins that.

### The bar lift is four times taller, and the scale follows

0-96dp in 4dp steps replaces 0-24dp in 2dp. 24dp is a fingerprint of separation
on a tall phone and not enough to clear a thumb resting on the bottom edge; 96dp
is four bar heights and still short of halfway up any supported screen.

The preview was the part that lied. Its gauge was still labelled 24, 16, 8, 0
beside a phone whose bar moved by the same small amount - so raising the ceiling
would have drawn a scale that disagreed with the control. The ticks are now
derived from `NavBarLift`, and the number above them is read from the spring. The
phone's bar is a `graphicsLayer` translation with the per-frame guard applied at
draw time, not a bottom padding read in composition: the old padding re-measured
the whole dummy on every frame, which is why the animation looked expensive for a
single moving capsule. The two mini layouts use a quarter of the lift because
184dp of schematic stands in for a 700dp screen; the phone below the slider is
where the real gap is judged, and it draws the actual dp.

The spring is allowed 16dp past the top now. Clamping it to the stored range on
every frame - which the floor has to do, because negative padding throws - also
turned the ceiling into a wall: the bar arrived early, sat still and came back.

### A drifting banner starts where the picture is

`initialValue = -1f` is the far-left end of the pan range, so every profile
banner jumped sideways the instant its pixels landed and then drifted right.
`StartOffset(DRIFT_PERIOD_MILLIS / 2, FastForward)` starts the cycle at its
midpoint, which is the centre crop the image was already showing - the sweep now
begins from rest rather than from a snap.

The other banner failure was not an animation at all: a painter can report
`Size.Unspecified` (NaN) for an image whose intrinsic size it does not know, and
NaN passes `<= 0f` while poisoning every multiplication it reaches. The transform
became NaN, the layer drew nothing, and one profile's header was simply missing
while every other profile worked. An unusable measurement is now stored as
unmeasured, which keeps the picture at its fill size, and every profile draws the
themed gradient and sparkle underneath the image so a failed load still reveals a
designed header.

### A message heart was fetched on every page and never drawn

`MessageNode` has carried `isLiked` and `likeCount` since the inbox was written,
and every inbox query selects both. The card drew a direction chip, a privacy
chip, a reply count, a link and a dismiss button, and no heart.

The mutation had a trap: `TOGGLE_ACTIVITY_LIKE` fragments `ListActivity` and
`TextActivity`, and `MessageActivity` is the third member of `LikeableUnion`. A
message id sent through a document that does not fragment its member selects
nothing, so the server answers an empty object, the decoder reads `isLiked = false`
and `likeCount = 0`, and a like that worked looks like an unlike that reset the
count. The member is now fragmented and `MessageLikeTest` pins it.

The ViewModel writes optimistically, one request per row, and rolls back on
failure; the response's count overwrites the guess because somebody else may have
liked it in between. The footer is a `FlowRow` - a private message on a 360dp
phone no longer clips the comment button behind the new heart.

## 2.0.0: Discord Rich Presence is a relay, not an SDK

### Android has no Rich Presence API this app can call

Discord's Rich Presence transport is local IPC. On Android the supported client is
the native **Discord Social SDK** (C++ with Unity/Unreal bindings), and there is no
Kotlin or Java artifact on Maven to put in `libs.versions.toml`. Shipping the
native SDK for this feature alone would add an ABI set, a second build system and
a Discord application secret that a sideloaded APK updates over GitHub.

The alternative was a switch that says "Connected" and does nothing. This release
takes the third option: the app composes the exact presence and sends it over
HTTPS to a small relay the reader runs. The relay holds the Discord credentials
and does the IPC. The app stores no Discord token, and the Connection card says so
rather than implying a direct session.

### The wire contract

Three endpoints under the base URL the reader links:

- `GET /v1/health` -> `{"ok":true,"user":"name"}`. Linking probes this and only
  saves the link on a 2xx with `ok: true`; a typed URL alone would let Settings
  claim a connection that the first real publish would disprove.
- `POST /v1/presence` -> the envelope written by `DiscordPresenceJson`:
  `{"applicationId":"...","activity":{...}}`, using Discord's field names
  (`details`, `state`, `assets.large_image`, `timestamps.start`, `buttons`). It is
  hand-written JSON because the only variable text is user-authored jokes and
  titles; the escaping is one function and a test pins it.
- `DELETE /v1/presence` -> withdraws the activity. A 404 is an answer, not a
  failure; anything else is surfaced because a presence that will not clear is the
  one thing the off switch must report.

`DiscordRelay.normalizeBaseUrl` accepts HTTPS only, requires a host, and rejects
user info in the URL. A plain-HTTP relay would be blocked by the platform's
cleartext policy on this target SDK anyway, so accepting it in the field would
only turn a blocked request into an unexplained failure. Application IDs are
checked as 17-20 digit snowflakes before a request leaves the phone.

### Where the sentence is made, and where it is sent

`DiscordPresenceComposer` is pure Kotlin and owns the rules that fail silently:
the 128-character limit, the ellipsis that does not split a surrogate pair, the
separator left behind by a disabled stats line, resolving a template against the
live title, and the privacy switch that must remove the name, the cover **and**
the AniList button together. `DiscordActivityBus` owns what is open - the route
observer is the page, the detail sheet is the title - and stamps the start time so
a recomposition does not reset the timer.

`DiscordPresenceHost` is mounted beside the navigation bar and the joke host, not
inside a destination: the presence outlives the page it describes. The Settings
page reads the host's last composed value for its preview, so the joke quoted in
the dock and the joke sent to the relay cannot be two different sentences. A live
status is only set from a successful POST; any other answer leaves the preview
visible with the failure printed on the account card.

Linking a *different* relay is a key on the publish effect (`relayUrl` and
`applicationId`), not just on `canPublish`. Without those keys the boolean stays
true, the card does not change, and the old relay keeps the presence while the new
one never sees it - which would read as a successful link. The old relay is
cleared before the new one is sent to.

### Play Protect cannot be dismissed from inside the app

The scan prompt in 2.0 is the platform's response to an APK Play has not seen, not
a malware verdict, and no permission or manifest flag changes it. Distribution
through Play with Play App Signing is the only complete fix. What the app can do is
make the copy checkable: About > App authenticity shows the SHA-256 of the
certificate this build was signed with, selectable and copyable, and whether the
build is release- or debug-signed. The Gradle guard also refuses to package a
release without the real keystore: the old silent debug fallback produced the one
APK that Play Protect distrusts *and* the updater rejects, with no line in the log
saying why.

## 2.1.1: the browser is the sign-in, and one Discord client

The relay section above is history: 2.1.0 removed the relay and 2.1.1 finishes the
job by taking the last in-app web surface out of the sign-in path.

### AniList: `ACTION_VIEW`, not a Custom Tab

Both are the system browser's engine, but only one is the browser the reader uses.
AniList's consent screen is the one place in this app that receives a password, and
a Custom Tab draws it in a window with no address bar of its own - visually part of
AniSequel. `ACTION_VIEW` hands the URL to Chrome (or whatever the reader chose),
where the host is visible, the password manager has the credential, and the session
that already exists is the one that answers. The callback needed no change at all:
`anisequel://oauth` is an intent filter, so any browser can return to it.

The old helper also swallowed its own failure. A device with no browser threw into a
`runCatching` that discarded the exception, so the connect button did nothing and
said nothing. It now goes through `openExternalUrlOrCopy`, which puts the URL on the
clipboard and says where it went.

### Discord: a WebView that scraped its own login page is gone

2.1.0's "official web login" was a `WebView` pointed at `discord.com/login`, with
injected JavaScript polling the page's `localStorage` until a token appeared. Three
problems, only one of which is about the token:

1. **It is a login page the reader cannot inspect.** No address bar, no way to see
   which host the password went to, inside an app that had just asked for an
   account.
2. **It is a whole Chromium renderer** created inside a dialog, in a build that
   otherwise has no web engine at all. It had to wipe `WebStorage` on dismissal
   because a renderer left behind is a leak, and the peak lands exactly when the
   dialog opens.
3. **It breaks without this repo changing.** Discord ships a new web client, the
   chunk walk that finds `getToken` stops matching, and the button silently never
   captures anything.

So the page opens in the device browser, and the token field is how the account is
linked. That is a smaller flow, not a nicer one: Discord hands no token to a browser,
and asking the reader for the credential is more honest than an in-app page
pretending to capture it. `DiscordLogin.BROWSER_LOGIN_URL` is one constant so the two
cards cannot point at different pages, and a source test pins that no screen in
`ui/` owns a `WebView` again.

### One client, because the second one could not log out

The Settings page built a `DiscordRpcClient` in a `remember` for the token check.
The real socket belongs to `DiscordPresencePublisher` at the app root, so the page's
`Log out` disconnected an instance that had never connected - the session it was
meant to end kept publishing until the preference flow reached the publisher. Every
visit also left an `OkHttpClient` pool and a supervision scope behind, because
`remember` disposes neither. Both now use `DiscordRpcClient.shared`, and
`teardown()` completes a pending READY wait. The follow-up round finished that
argument: `disconnect()` used to take the same mutex the publish held across the
READY wait, so it could not reach the teardown that released the waiter until the
timeout had already elapsed. It now bumps a session epoch and tears down outside
the lock; the connect checks that epoch once its deferred and socket exist, and
`clear()` skips rather than queues behind a busy publish. The epoch also retires a
reconnect's old listener: a failure delivered a second late used to null the *new*
socket. `DiscordPresencePublisher` now waits for DataStore instead of acting on a
default `DiscordSettings()`, which made every Activity recreation disconnect the
process-wide client for one frame.

The two version guards were fixed rather than only renumbered. The
baseline-trails-release test compared patch digits, so it could not see a minor
bump, and `ChangelogTest.sortKey()` folded three-digit components into the same
number (1.0.100 and 1.1.0 both became 10100). The first now uses the changelog as
the release ledger and allows one entry of slack; the second uses a wider base and
fails loudly if a component outgrows it.

### The tint ceiling, and the tone that asked the wrong question

Two colour fixes that look unrelated and are the same argument. The anime layer's
neutral chroma was capped at 12, about a fifth of a vivid cover's primary chroma, so
the page read as grey with a coloured button on it; the cap is 16 now. Contrast was
never at risk, because it comes from the tone ladder (surface 98/6 against text
10/90), not from chroma - `MaterialColorSchemeTest` checks every AA pair at every
seed.

And the hero backdrop and the Settings swatch derived their accent at tone 40 or 80
from `isSystemInDarkTheme()` while the scheme they sit in used the *stored* mode. A
reader who forced Dark on a light phone got the light tone behind a dark page. They
now read `LocalAppDarkTheme`, provided once by `AniSequelTheme` from the resolved
mode, and `ThemeDarknessTest` pins that they keep doing it.

The theme transition also stopped moving every role on one spring: accents use
`ThemeColorEffects` and the large surfaces use the softer `SurfaceColorEffects`, so
the recolour arrives accent-first with the page settling behind it. Both are springs,
so an interrupted second recolour simply retargets - no delay to queue in the wrong
order.

## 2.1.5: the Discord redirect Discord will actually accept

The sign-in added in 2.1.2 asked Discord to redirect to `anisequel://discord`.
Discord does not accept an arbitrary custom scheme as a redirect URI for a
standard OAuth2 application: the developer portal will not register it, and the
authorize endpoint answers a request that names one with its "Invalid OAuth2
redirect_uri" page before the reader ever sees a login form. So the flow could
not start, the phone was never called back, and the page looked like a button
that did nothing.

The redirect Discord documents for a native mobile app is
`discord-<application id>:/authorize/callback` - a scheme carrying the
application's own id, with the callback path after the colon and no authority.
That is now `DiscordOAuth.REDIRECT_URI` (the bundled application's id), what the
manifest's intent filter declares, and what the token exchange sends back. The
exchange has to repeat it byte for byte or the code is refused as
`invalid_grant`, which is why it was already read from one constant.

Two consequences worth recording, because both are the kind of thing that gets
"tidied" back:

- **`anisequel://discord` stays in the manifest.** A sign-in that was already
  in flight on an older build returns on that scheme; dropping the filter would
  drop that callback on the floor. `parseRedirect` reads both shapes.
- **`MainActivity` matches on the scheme, not a host.** The mobile redirect has
  no authority, so `uri.host` is null. The old branch compared
  `uri.host == "discord"`, which would never have matched the URI Discord sends
  even if the portal had accepted the old scheme.

A reader who supplies their own application id still uses this redirect, so the
URI that has to be registered for their app is the one the field now prints.

## 2.1.6: the redirect Discord's portal actually accepts

2.1.5 switched to `discord-<app id>:/authorize/callback`, the form the Social
SDK docs prescribe. That form is only registrable for applications enrolled in
the Social SDK; this app is a standard OAuth2 (PKCE) client, so the portal
rejected it and the authorize page still read "Invalid OAuth2 redirect_uri".

The redirect is now an https URL on GitHub Pages
(`https://orintarotsumugi.github.io/AniSequel/discord-callback.html`) that
forwards the callback (`?code=...&state=...`) to the app's `anisequel://discord`
scheme, which the manifest already handles. Two things have to happen outside
the app: enable GitHub Pages (Settings -> Pages, source main / (root)) and register
that exact URL in the Discord portal for application 1571747436542566561.

The parser still accepts the legacy `anisequel://discord` and the Social-SDK
`discord-...:/authorize/callback` forms, so a redirect already in flight on any
recent build still resolves; the browser follows the https redirect to
`anisequel://discord`, so that is the scheme the parser actually sees.

## 2.1.7: the redirect page is actually served

2.1.6 shipped the redirect page under `docs/`, but this repository's GitHub Pages
is published from the repository root, so the registered URL 404'd and Discord
rejected the authorize request. The page now lives at the root as
`discord-callback.html` (with a `.nojekyll` marker) and is served at
`https://orintarotsumugi.github.io/AniSequel/discord-callback.html`.

## 2.1.8: drop the non-public gateway.connect scope

`gateway.connect` is not a public scope; requesting it on an unapproved app made
Discord reject the whole authorize request. The app now requests only `identify`,
so login succeeds. Presence publishing needs Discord approval for
`gateway.connect` and stays off until then.

## 2.2.1: the Discord integration is removed

The whole feature is gone, not disabled: `data/discord/`, `domain/discord/`,
`DiscordPreferences`, `SummarizeDiscordStats`, the `ui/components/discord/`
package, `DiscordMark`, `DiscordPresenceHost`, the six files of the Settings
page, both deep-link filters in the manifest, the activity branch in
`MainActivity`, the dashboard's folded `discordStats`, `discord-callback.html`
and its `.nojekyll` marker.

Removing presence without the sign-in would have left a Settings page that logs
into an account for no purpose, so the OAuth flow went with it. The gateway was
also never going to publish for a standard OAuth2 app: `gateway.connect` is not
a public scope, so every attempt ended on a close code or a timeout rather than
a presence - which is why the notes above are a ladder of sign-in repairs that
never shipped a working card.

`SequelDetailSheet` lost the `DisposableEffect` that announced what was open to
`DiscordActivityBus`; the sheet has no other use for a `DisposableEffect`.
`SequelStyleSwitchTest`'s Discord-badge case went with `DiscordMark.kt` - its
geometry rule described a glyph that no longer exists, and a source pin on a
deleted file is a test that can only fail.

The stored `anisequel_discord_prefs` DataStore is simply no longer read. Nothing
migrates it and nothing deletes it, which is the same treatment every other
retired preference file in this app has had: an orphan file is harmless, and a
migration that runs on every launch to delete a few kilobytes is not.

## 2.2.1: the Type page keeps what it downloads, and reads at more sizes

A downloaded family used to exist only inside the search results that happened to
include it. Download Lora, switch to Inter, and the Lora row was gone from the
page until Lora was searched for again - so a family that was on disk looked like
one that had been deleted, and the only way back to it was to search and tap
Download again. The Font tab now draws a "Downloaded fonts" card above the search
with one row per stored family, in the same shape as a search result: name, a line
of detail, one button. The rows come from the font directory, not a remembered
set, so they cannot claim a face the theme would fail to load, and they are right
after a restart, after an update and for families downloaded by an older build
that never recorded anything.

The display name is written beside the files (`google_<id>.name`) rather than
into a preference, because the directory is already the record of what exists: a
name there cannot outlive its files, disagree with them, or be lost by a
preference clear that leaves the bytes in place. `google_<id>.done` records that a
completed download simply had no 700 cut, which is the fact the old cache check
could not tell apart from "the bold file failed" - so every display and
handwriting family that Google publishes regular-only re-fetched its CSS and file
on every tap.

Text size now spans 75% to 175% in the same five-percent steps. The old 80-140
range had already been widened once for the same reason and did not go far
enough: 140% is bigger text, not large text, and the bottom of the range is the
only way to fit more of a dense list on a small screen. Bounds stay in
`ThemePreferences` so the slider and the stored clamp cannot disagree.

Two loading costs went with it. The tab now uses one process-wide
`GoogleFontDownloader`; it used to build one in `remember { }`, which allocates an
`OkHttpClient` - dispatcher, connection pool and threads - every time the page
was opened. And `customFontFamily` now checks its cache before decoding: it used
to call `Typeface.createFromFile` on both files first, so every theme rebuild,
including a rotation or an Activity recreation, decoded a font it already had on
the main thread before the first frame. A family the platform cannot read is
cached too, so a broken stored path is not re-decoded on every build.

The Home feed's hide button now shares its `InteractionSource` with its
`bouncyPress`, as `SequelCard` and the library posters already do. Without one,
the press fell back to a second pointer-input node that set "pressed" on every
pointer-down - two springs per gesture and an extra coroutine per card. Cover
tints are parsed once per card now instead of on every recomposition. The image
pipeline itself was already tuned (hardware bitmaps, a 30% memory cache, a
16-per-connection-host dispatcher) and is unchanged: `allowRgb565` was considered
and rejected, because it would replace hardware bitmaps with 565 and cost more in
GPU uploads than it saves in memory.

`gradle.properties` gained a metaspace ceiling, the parallel collector and
explicit incremental Kotlin/KSP flags. None of that is a measured speedup - there
is no benchmark of build times in this repository and none was made for this
change - it is configuration that removes avoidable work from the daemon and
states the incremental behaviour the build relies on.

## 2.2.1: an explanation is a preview, and its button lives outside the switch

Settings had grown a paragraph under nearly every control, and the pages read as
prose with switches buried in it: a reader deciding whether to change a setting
had to move through four to eight lines of justification first, every time,
including the tenth time they had read it. The words were not the problem - the
length of the first screenful was.

So settings text now opens as a two-line preview with "Show more" and "Show
less" beneath it, collapsed by default, and nothing in the copy changed. Two
lines rather than one because a single clamped line says a paragraph exists but
nothing about whether it is worth opening; two is enough to tell a reassurance
from a warning. The collapse lives in one `CollapsibleText` in
`SettingsComponents.kt` rather than in each tab, and `SectionCard`'s subtitle and
`SwitchRow`'s subtitle route through it, so a card or switch added later is
collapsed without knowing the feature exists.

The toggle only appears once the *collapsed* text has actually overflowed, read
off `onTextLayout`'s `hasVisualOverflow`. A note that already fit gains no button
that would reveal nothing, and the flag is latched rather than mirrored: it goes
false the moment the paragraph is expanded, so a live toggle would delete its own
"Show less" as it was pressed. The expanded state is `rememberSaveable` keyed on
the text, which means a sentence that changes underneath the reader - a count
updating, a switch rewriting the paragraph - starts collapsed again instead of
showing new copy at an old length.

On a switch row the button sits *below* the toggleable row, not inside it. The
row is one `toggleable` node with `mergeDescendants`, so anything drawn inside it
is part of the switch to a screen reader; a "Show more" in there would announce
as part of the switch and never be reachable on its own. The paragraph is clamped
in the row, where the tap target already lives, and the control that reveals the
rest is a sibling with its own label ("Read the whole explanation") and a 40dp
full-width target. The title and the switch are untouched: the row still answers
the whole width and still ticks once.

What is deliberately still full length: the sample line on the Type page (it is
there to be read at the chosen size), the one-line status under a field
("AniList Client IDs are numbers"), and the release notes, which are a list of
titled items rather than an explanation of a setting.

## 2.3.0: a card is one design, and a preview is a page

The card had grown six independent renderers - the shared `MediaPosterCell`, the
new-form `NovaPoster`, the sequel text column on Home, a profile's poster list and
two Settings samples - and only one of them, the style picker, had anything to say
about how the card should look. A reader who wanted their anime names larger had
nowhere to ask: the poster knocked out its title in white over the artwork at a
weight the style owned, and the library grid printed it underneath at whatever
`labelMedium` was.

So the parts of a card that are not the *style* became one value object,
`CardDesign` in `domain/card`, holding the title scale, the rating scale, a
`CardSize`, bold titles and title scrolling. A repository stores it, a
`LocalCardDesign` in `AppNavigation` provides it, and every renderer reads it
through the same three helpers in `CardDesignLocals.kt` - `cardTitleStyle`,
`cardRatingStyle`, `cardTitleMotion` - so a new card added later inherits the
design by asking for a title style instead of by copying a font size. Values are
clamped twice, in the repository and on read: a build that once wrote 2.0 into the
preference should draw 1.45, not nothing.

Card size is a column bias, not only a multiplier. A card in a fixed-column grid
has its width handed to it, so a "bigger card" that only scaled the poster would
be a bigger picture in a smaller frame - the same card with more air. `CardSize`
therefore carries `columnBias` (+1 / 0 / -1) and `coverBias` (1.08 / 1 / 0.9), and
`columnsFor` applies the bias to the base column count with one clamp at 1..6. The
one-wide modes - List, Grouped, Table - are left alone, because a row is not a
card. `LibraryViewLayout.libraryColumns` takes the size as a defaulted parameter,
so a caller that does not know about the setting keeps the columns it had.

Title scrolling is a gate, not a second speed. The app-wide speed lives on the Type
page and stays there; the switch here decides whether a card marquees at all, and
`TitleMotion.animates` still overrides it, so a reader on Instant motion is not
given a scrolling title behind their back. The library grid needed one more case:
with motion off, it keeps its previous two-or-three-line ellipsis rather than
collapsing to one clipped line, because a title scrolled off the edge and a title
cut mid-word are both unreadable but only one of them used to be the behaviour.

The previews were the other half of the request, and they were the failures a
picture-only sample cannot fix: grey bars in a two-hundred-dp box show *where*
things go but never *what* - and the one thing a reader choosing between List and
Grouped needs is what the second line says. So the miniatures now draw the page
they produce: the Library preview opens with the header every mode shares and the
mode's own density ("3 across"), a grid cell carries its name and progress, the
table has real columns, and the sequel, ticket and polaroid previews use a real
title so a name too long for its line visibly wraps. The new Card design page puts
its controls under one larger mock library - a top bar, status chips, two rows of
the real poster cell at the chosen column count - because the settings it holds
act on the same card and are worth seeing together rather than one at a time.

`LayoutPreviews.kt` had reached 880 lines doing all of that, so it was split by
what the previews are for: `LayoutPreviews.kt` keeps the layout minis and
`AppLayoutPreviews`, `SequelFeedPreview.kt` the sequel-style feed and its row, and
`PreviewSamples.kt` the shared cover-and-title helpers every one of them uses. The
helpers are `internal` in practice - the module is the boundary - and the sample
data moved with them so a second preview file does not need its own copies.

## 2.3.0: a rating belongs to whoever's list it came from

A card in a library has two candidate numbers behind it: the score the list owner
gave the entry (`MediaListEntryItem.score`, fetched as `POINT_100` by the list
query on every list, including other people's) and the community average
(`MediaNode.averageScore`). The app had both and drew them inconsistently. The
borrowed list on a profile preferred the owner's score and fell back to the
average; the new-form Library grid drew no rating at all, and its list and table
modes drew the average. So "84%" on your own Library was what the community
thought while "84%" on a follower's profile was what *they* thought - the same
glyphs, two different meanings, decided by which page you were on.

The fix is one function rather than two behaviours kept in step by hand.
`libraryRating(entry, owner)` in `ui/components/cards/ListRatings.kt` returns the
entry's own score when AniList has one (and it is above zero - the API writes `0`
for "not scored", and drawing that would be a verdict the owner never gave), the
community average otherwise. Every library surface now calls it: the borrowed
list's posters and its grid, list, grouped and table rows, and the reader's own
posters, rows and table. `owner` is the one thing that cannot be read off the
entry, so it is a parameter - `MINE` on the Library page, `THEIRS` on a profile -
and the two switches in Card design decide whether that owner's number is
preferred. Off is not "hide the rating": it means the average, which is what the
card drew before, so a switch can never leave a card with no number at all.

The grid needed a line, not just a different number. `NovaPoster` printed a name
and a progress pill, so the score existed in the data and in the table column and
nowhere the reader was looking. It now prints the same "★ 84" the List and Table
modes use, styled with the card's rating size so the setting that enlarges a
cover's caption enlarges this too. Recognisably the same number in every shape is
the point; a second style of badge for the personal score would have made the
reader learn two glyphs to compare one entry.

The switches live on Card design under "Which rating" instead of in Library
settings because they change what a *card* prints, beside the rating size that
scales it. Two switches rather than one: your own score is a reminder of a verdict
you already made, somebody else's is the reason you opened their profile, and a
reader may reasonably want one without the other. Both default to on - the
personal number is what a library is for, and the fallback keeps unrated entries
readable either way.

## 2.3.0: why this is a minor bump

`AGENTS.md` section 6 says a release is the last digit plus one, whatever the
size. This one is the written exception: three changes large enough that a reader
deciding whether to update would be misled by `2.2.2` - the Card design page with
real previews, one card design drawn by every surface, and a rating read from the
list entry with a switch per list owner. The rule exists so nobody has to argue
the bump every time; the counter-rule is that an exception gets recorded where
the number is written, which is `gradle.properties`, and explained here once.
`versionCode` ignores the argument and goes 665 -> 666, because it is the only
number the updater compares.

## 2.3.1: posters everywhere, two more shelves, and previews that tell the truth

The btttr poster shipped on cards and stopped there, which was the wrong boundary.
A reader who chose that art met it in the Library grid and again in the Info page's
poster, the full-screen viewer, a studio's title cards and the sequel rows as the
old key visual - six surfaces, two pictures of one show. Every one of them now goes
through `cardPosterUrl`, including the viewer, where the resolved poster leads the
source pills instead of replacing the AniList cover: the viewer exists to look at a
poster closely, so the chosen art is first and the other is one tap behind it
rather than gone. The widget is the one drawing left alone - its data is built for
`RemoteViews` on a background thread, and handing a network lookup to a widget
update is a different job from this one.

`CardDesign` gained `showTitles` and `showScores`, applied inside `MediaPosterCell`
rather than at the call sites. BetterPosters prints the name and the score on the
artwork, so a card that also prints its own caption says the title twice in two
typefaces; but the AniList cover says nothing, and a reader on that source still
wants a name. Both switches therefore live on the card *design* and not on the
poster source, both default on (no card changes on upgrade), and the cell applies
them once so a surface added later inherits the answer without knowing the switches
exist. The card keeps its accessible name when the caption is hidden - the grid
reads a cell by its label, and hiding text is a decision about pixels.

The density setting was already the app-wide size; it just could not be found or
explained. `UiSize` puts Small, Default and Large above the slider, because 447 is
not a size anybody pictures and a reader who wants "a bit bigger" should not have
to know the number goes *down*. The presets are `DisplayDpi` values, so nothing new
is stored, and `UiSize.of` returns null between two of them rather than highlighting
the nearest - a chip that claims "Large" for a value that is not would be the page
agreeing with itself instead of with the preference.

Two previews were drawing a bar the reader did not have. `BottomBarLiftPreview` had
four hard-coded glyphs (including Tiers, which is off by default) and
`CardDesignPreview` had four more plus a magnifier in its app bar. Both now take the
list `enabledMainTabs` produced for the real bar and draw their glyphs from
`mainTabDestinations`, so a tab the reader turned off cannot reappear inside the
drawing of the bar they turned it off from. That is why `InterfaceTab` collects the
four flows and passes one list down: two previews, one answer.

Card design and the Theme page both became shelves, for the reason Interface did.
Card design's single card held a preview, ten style chips, two sliders, four
switches and a poster picker in one scroll; it is now Card shape / Name and score /
Poster art, each with its own preview, with the slider drafts hoisted to the parent
so a half-finished drag survives a trip to another part. The Theme page was six
cards of pictures; its four parts are Appearance (with the canvas), Accent colour,
Poster colour and Anime pages, with the live preview left on the shelf because it
is the one answer a reader checks before choosing a part. Reset stays on the shelf
of each: a reset button inside a part can only be understood as resetting that
part, and neither of these resets does.

The remaining change is the smallest: the "Show more" under a collapsed paragraph
is `labelSmall` with a 14dp chevron and a 36dp minimum height, in Settings and on a
profile's About card. It is a disclosure for a paragraph nobody is reading twice,
and at the caption's size it was the loudest thing in the card.

Three drawings deliberately keep AniList art, and they are worth naming so the
next reader does not read the omission as an oversight. The home-screen widget builds
its bitmaps for `RemoteViews` on a background thread, where a suspend lookup has no
composable to live in. Nova's shortcut tiles and the activity feed use whatever cover
the random artwork happened to be, which is decoration behind a label rather than a
title's poster. And a tier board stores the addresses its covers were placed with, so
changing the source would silently rewrite a board somebody had already arranged. A
card or a page about one title follows the setting; artwork used as a texture does
not.

`2.3.1` is the last digit plus one, `versionCode` 666 -> 667. No exception this
time: nothing here is large enough that a reader deciding whether to update would
be misled by the number.

## 2.3.2: one header per screen, and btttr's variant paths

### The stacking, and why it happened

Settings is an `AnimatedContent` whose content is the page, and `SettingsScreen` drew
a `SettingsSubHeader` *around* that content. Interface and Theme then opened a second
`AnimatedContent` for their parts and drew a second header inside their own content,
and Card design opened a third. Three levels deep the reader saw "Interface" above
"Card design" above "Card shape" - three title-and-subtitle rows, about a third of a
phone screen, above the first control - because each level was a correct screen that
assumed it was the whole screen.

The fix is not "make the headers smaller". **A screen that owns a nested stack draws
the header for whatever level is open, and its parent stops drawing one.**
`SettingsPage.ownsHeader` marks Interface and Appearance; their tabs draw the page
header on the shelf and the part's header inside a part. Card design's parts were
flattened into `InterfaceSection` beside "Card design" rather than nested under it,
so a part is a peer with one header, not a third composition with a third one.
`InterfaceSection.parent()` is the back edge: a card part returns to the Card design
shelf, a shelf to the Interface hub, the hub to Settings.

The general trap is worth stating because it will be tempting again: **nesting a
scrollable body under a header inside a `Box(weight = 1f)` that already sits under
another header multiplies the chrome.** If a level needs its own header, it needs the
whole screen. The tests that fail if this comes back are in
`CardDisplayDefaultsTest` (header counts per file).

### btttr's path has the variant first, not third

The poster source's overlay switches ask btttr for a different *picture* - the words
are pixels in the render, so the app cannot hide them the way it hides its caption.
Reading its Jellyfin integration settled the spelling: the variant is the **first**
path segment and `poster-default` is the size/style slot that stays put.

`https://btttr.cc/poster-n/imdb/poster-default/tt123.jpg?tag=none`

- `poster` - genre and score; the URL 2.3.0 shipped and verified
- `poster-r` - score only
- `poster-g` - genre only
- `poster-n` - neither
- `?tag=none` - drop the "New Series" / "Limited Series" trend label

An earlier draft of `betterPosterUrl` put the letter in the third segment
(`poster/imdb/poster-n/…`), which is a 404, not a poster. `BetterPostersApi`'s cache
is keyed on the id **and** the overlay value: asking for a stripped poster after
caching the full one must not hand back the full one. Poster overlays and the card's
own name/score switches are separate controls because they act on different pictures;
both being on can be a deliberate duplicate, and neither should quietly turn the other
off.

### The captions were off by default, against the release notes

2.3.1's notes said the name and score switches were "on by default, so no card changes
until you ask". `InterfacePreferences` stored `?: false` and `CardDesign` defaulted to
`false`, so every grid lost its caption on upgrade and the switch that would bring it
back read as already on. Both defaults are `true` now and `CardDisplayDefaultsTest`
pins it. This is also what makes the Library section's explanatory copy honest: the
card design changes the type and the cover, and the view mode decides the grid.

### The Library view owns its grid

`CardSize.columnBias` (and `columnsFor`) added or removed a column and were applied by
`libraryColumns`, so choosing "Big cards" (two across) with the Compact card size drew
three. The card design was overriding the view. The bias is gone: the view mode's
count is the answer, narrowed only where compact/shelf would otherwise fall below the
68dp cover floor. Card size still shapes the cover (`coverBias`), which is the thing a
reader actually sees get bigger, and the Settings preview is a fixed three-across
diagram rather than a claim about the Library's grid.

### Clean posters by default, and the season btttr cannot tell apart

btttr's rendered poster always carries the show's **name** - verified by fetching
`poster-n`, which drops the score/genre block but keeps the title - and its configure
page exposes no title or season override. `?season=2` is ignored; the only difference
between two requests is the dynamic trend label. So "no name" is not a switch the app
can honestly offer. What it can do is make the three overlays it *can* remove opt-in:
`PosterOverlays.DEFAULT` is now all false, which requests `poster-n` plus `tag=none`,
and the preference layer's absent keys default to false so an upgrade lands there too.
Poster art draws a live sketch above the switches instead of downloading an example:
the page must not wait on a third party to explain a toggle.

The duplicate-season complaint has the same root: btttr addresses the IMDb **series**,
and every AniList season of a show maps to that one series id. `SequelSeason` parses
the season out of the names AniList actually uses (`Season 2`, `3rd Season`, `Part 2`,
`Final Season`, roman numerals), and `cardPosterUrl` returns the AniList cover for a
sequel when `posterUniqueSeasons` is on (default). That cover is the season-specific
picture and usually carries the season's name in its artwork. Titles without a season
marker keep the btttr poster, and a false positive is avoided on purpose: a year like
2049 is not a season.

The lookup is also faster and kinder to ARM: the AniList-to-IMDb map is cached on its
own key (changing an overlay no longer re-asks), concurrent cards share one in-flight
request, and the positive half persists in `filesDir/better_posters_ids.json` so a
cold start draws btttr posters without a network round trip. Negatives stay in memory,
because a stale negative on disk would outlive the service's own fix.

### The colour comes from the picture on screen

The sheet used to extract its seed from `media.posterUrl` even when btttr was drawing
a different image, so the theme and the poster could disagree. It now resolves the
same URL the card resolves and writes the palette under both keys; `InfoHero` reads
the resolved URL first and keeps the AniList URL as its fallback. The quantizer gained
a second pass - `accentFrom` - which rewards chroma, requires a real region and rejects
hues within 40 degrees of the seed, so a two-colour gradient only exists when the
artwork has two colours. The hero backdrop and the Info page wash use it. One 96px
decode produces both colours, and both passes score one conversion per histogram bin
instead of two: a 96px cover holds up to four thousand bins, so the second pass used
to cost another four thousand CAM16 solves on the IO thread for every cover opened
for the first time.

**A miss is remembered, in a bounded LRU.** The palette cache only ever held
successes, so the covers that produce no palette - a black-and-white poster, a
transparent one, a cover too small to sample - were the most expensive ones in the
app: decoded and quantized again on every open, under two URLs, to learn the same
`null`. `CoverPaletteMisses` remembers a definitive answer and evicts the oldest
beyond `CACHE_ENTRIES`, reading through `get` rather than `containsKey` because
`LinkedHashMap` refreshes access order on the former and not the latter. A failed
request, a timeout and a cancelled decode are deliberately *not* remembered: those
are properties of the moment, not of the artwork.

**The artwork's second hue is the tertiary palette.** Tertiary - and the three fixed
roles built from it - used to be a blind 60-degree rotation of the seed, which is
Material's answer for a wallpaper that carries no better information. A cover does:
`paletteFrom` already scores a second hue for the hero's backdrop. When that hue is
at least 25 degrees from the seed and genuinely coloured, `tonalSpot(accentArgb = …)`
uses it for tertiary, so the chips and containers under the art are sampled from the
art. A one-hue cover, a grey accent, or an accent within 25 degrees of the seed keeps
the rotation, and primary and secondary never move.

### Forty-eight roles, and a tone that means what it says

`MaterialScheme` carried 36 of Material 3's colour roles. The other twelve are the
fixed set - `primaryFixed`, `primaryFixedDim`, `onPrimaryFixed`,
`onPrimaryFixedVariant` and the secondary and tertiary equivalents - and they are
fixed on purpose: the same tones 90/80/10/30 in light and dark, for a component that
must keep its own colours when the surrounding theme is reversed. Because
`ColorScheme.copy` is a list of named arguments, an omitted role does not fail to
compile - it keeps the app's baseline, which was Material's purple. A date picker, a
snackbar action or a tooltip on a green cover drew purple. All twelve are generated
now, copied by `toColorScheme`, animated by `AnimatedColorScheme` and listed in
`ROLE_NAMES`, so the test that walks the roles walks 48. The hand-written brand and
accent palettes in `Theme.kt`/`ThemePalettes.kt` were the other half of the same
bug - they name their 36 mode roles by hand and inherited the purple for the rest -
so `ColorScheme.withFixedRoles()` derives the twelve from the scheme's own accents.
It runs per palette and mode inside the resolved-scheme composable, not in the
palette builders: ten palettes at class-init would have been a hundred and twenty
tone solves on the launch path, for roles only a few M3 components read.

The tonal solver got two corrections behind that. When no chroma fitted in gamut
within the tolerance, `HctSolver.solve` returned the unclipped solve: asking for tone
99 at a red hue produced a clipped magenta at tone 70 - a thirty-tone drop and a hue
mistake the caller could not see. It falls back to the neutral at the requested tone
now. The gamut tolerance is asymmetric as well, with a tight floor and a half-unit
ceiling: CAM16's inverse of white overshoots the top of the scale by a few percent,
and a loose floor let a negative channel through that clamping turned into a higher
tone (tone 1 came back as 2.85). `ColorEngineTest` sweeps every tone from 1 to 99 at
three chromas across twelve hues and requires each within 1.5 tone of the request.

**A floor is measured against the worst surface, not the highest container.** The
emphasis roles - secondary text, captions, dividers, the progress track, the chart
series - are dimmed to a named contrast floor against the surface they might be
drawn on, and the palette took that to be `surfaceContainerHighest`. It is not the
worst: the dark scheme's `surfaceBright` is lighter (tone 24 against 22) and the
light scheme's `surfaceDim` is darker (87 against 90). A red cover's secondary text
measured 4.48:1 on `surfaceBright` in the dark theme, under the 4.5:1 it is named for.
`EmphasisPalette.worstSurface` picks the surface by measured contrast across every
surface role - the page `background`, the five containers, `surfaceDim`,
`surfaceBright` and the deprecated `surfaceVariant`, which is tone 30 in the dark
scheme against `surfaceBright`'s 24 and so is lighter still - and
`EmphasisColourTest` asserts every role and every chart series against each of
them. The list first named only the containers and grew a role at a time as each
was caught: a list that is short by one surface is a floor measured against the
wrong colour. `surfaceTint` also stopped arriving ahead of the surfaces it
tints: it rode a fast effects spring while the surfaces cross-faded on the slower
spatial one.

### Blur at radius zero is still a layer

`InfoBackdropBlur.CRISP` is `0.dp`, and `Modifier.blur(0.dp)` still asks Compose for an
offscreen render layer. Both the Info page and the appearance preview now skip the
modifier when the radius is zero. The preview also draws `cardPosterUrl(media)` rather
than the AniList cover, so the sample reflects the BetterPosters source the reader
chose - a preview of an app they do not have is worse than none.

### Dark mode on the shelf, UI size with reading

The Light/Dark/System tiles were the only content of the Appearance sub-page, so the
page was a door to one card the reader already knew they wanted. They live on the
Theme shelf now, under the preview; the Appearance row is gone and OLED mode, the Home
backdrop blur and the canvas chips own a shorter Background row. On Interface, the UI
size card moved to Type & reading, where it sits beside the text scale that answers
the same question. Interface's "Layout and bar" card is now only about the layout and
the bar.

### A sequel ARM can name

The season guard only understood titles that say "Season 2", "3rd Season", "Part 2"
or "Final Season", so Nisemonogatari - a sequel whose name is just a word - kept the
btttr poster for `tt1480925`, the one IMDb series the whole Monogatari run shares
with Bakemonogatari. ARM's answer already carries `themoviedb-season` and
`thetvdb-season`; the mapper now keeps the larger of the two beside the IMDb id,
on disk as `tt…|2`, and `posterUrl(skipSequels = true)` declines season 2+. The
title parser stays as the fast path, and the skipped null is never cached so the
switch can be turned back off without a restart.

### A dissolve instead of a snap

Home's Nova/Classic body was an `if`, so changing the layout in Settings replaced the
entire screen in one frame. It is a `Crossfade` on `ExpressiveMotion.FastEffects`
now: the two layouts share a view model, and Instant still swaps in one frame. Card
covers build one remembered Coil request with `crossfade(true)`, which also covers
BetterPosters arriving after its lookup and the reader switching poster source.

### The release build's second compile

The unit-test step ran without the release version flags and the APK step ran with
them. `BuildConfig` is an input to KSP and Kotlin, so that difference rebuilt the
release variant before R8 could start. Both invocations now receive the resolved
version. R8 itself remains a single pass; optimized resource shrinking is already
AGP 9's default with `isShrinkResources = true`.

### Remote SVGs start at the viewport and stop being browsers

A bio can contain many SVG cards below the fold. Fetching all of them when the
Markdown tree composed delayed the first visible image and spent requests on cards
the reader might never reach. SVGs now wait for their slot to enter the window,
and same-URL fetches publish into the markup cache before waking other callers, so
two cards cannot slip through the in-flight/cache hand-off and duplicate the request.

A WebView that still cannot produce pixels after the bounded capture retries used
to stay alive and redraw during every fling. It now falls back to Coil's SVG image
path, and a size change keys a new capture session so a failed small-size attempt
does not strand a resized card in a live WebView. Sanitization also removes complete
`foreignObject` subtrees and unquoted or whitespace-padded `javascript:` URLs; merely
removing the opening `foreignObject` tag left its HTML payload in a document the
renderer would still receive. SVG media URLs whose extension is hidden behind a
format query continue through this renderer rather than Android's static image path.

The viewport gate did not cover both halves. An extensionless probe fired on
composition before its slot was visible, and a static card would mount its WebView
and capture as soon as an asset existed, even when a `LazyColumn` had composed it
just outside the viewport; composition of a long bio therefore paid for downloads,
renderers and captures below the fold. Both paths now consult the same
`isNovaSvgOnScreen` rectangle test before starting work. Sanitised documents also
persist in a bounded `noBackupFilesDir/nova_svg_cache` (16 MiB, 12-hour freshness,
atomic writes, oldest-first pruning) (`NovaSvgDiskCache.kt`), so a process death or
cache eviction reuses the previous session's SVG instead of refetching it. The
stored timestamp, not the access-touched file mtime, owns freshness, so reading a
card never extends its lifetime forever.

### Settings destinations and widget colour are explicit

The Full-screen search result remained under Interface after the control moved to
Device Manager, so search landed on a page that did not contain the setting. Its
index now carries the actual destination. Secondary Settings buttons use the
primary tonal roles like the rest of the brand hierarchy, and invalid stored colour
strings fall back to the current theme surface rather than platform gray. Widgets
are RemoteViews and cannot see Compose's Material roles; their platform accent and
control-highlight attributes are now explicitly tied to AniList blue instead of
inheriting an arbitrary OEM `DeviceDefault` palette.

### R8 was the build, and the icons were R8

The 2.3.2 release run measured `minifyReleaseWithR8` at **11m10s** of a 15m21s
job; KSP and Kotlin together were under 70 seconds. The input was almost all
`material-icons-extended`: ~30,000 generated icon classes, of which the app draws
79. Those 79 vectors are copied Apache-2.0 sources under
`com.anisequel.ui.components.icons` now, with the same package suffixes and
property names, so no screen changed its import beyond the root. R8 fell to
**1m40s** and the job to **6m49s**. Adding an icon is a file, not the artifact.

## 2.5.3: a launch is one batch of reads, not five in a row

### The chain, and why it was a chain

Opening AniSequel cost a *sequence* of small reads, and each one waited for the
screen above it to be composed before it started:

1. `MainActivity` collects the theme, the interface settings and the app-lock
   choice, and draws the branded placeholder until they answer. Three reads, one
   batch - they start together because they are collected together.
2. Only once that gate opens does `AppNavigation` compose. It collects the stored
   session and the first-run answer behind a *second* placeholder, and the session
   is the expensive member of the whole set: a DataStore read plus a
   hardware-keystore decrypt.
3. Only once *that* gate opens is the dashboard's ViewModel built, and its first
   paint waits on two more reads from the disk tier - the saved viewer and the
   saved list, the latter being the one snapshot measured in megabytes.

Nothing in step 2 depends on step 1, and nothing in step 3 depends on either. The
serialisation was an artifact of *when each flow was first collected*, which is a
property of the composition tree rather than of the data.

### What `StartupWarmup` does

`AniSequelApplication.onCreate` starts every one of those reads concurrently on a
process-scoped `Dispatchers.IO` scope, and keeps four answers - theme, interface,
app-lock, first-run - plus the session token and a resolved flag. It also
prefetches the two snapshot files the dashboard is about to read
(`SnapshotStore.prefetch`, which loads a file without answering a lookup and
without touching the entry's timestamp, so a stale snapshot stays stale).

The screen that used to wait for a read now *seeds* its collector's initial value
from the warm answer: `collectAsStateWithLifecycle(initialValue = …)`. That is the
whole mechanism - the flow is still the source of truth, and a value that changes
while the app runs still arrives through it. Only the first frame changes, from
"the default, then the stored answer" to "the stored answer".

The session is seeded through `seedAuthState(resolved, token)` rather than by
handing `AuthViewModel` a nullable token, because `null` already means "no session"
and "not read yet" is a different answer - the distinction `AuthUiState.Restoring`
exists for. A wrong collapse there is a login screen on every cold start for a
reader who is signed in.

### The one value that is deliberately not seeded

The app lock. A stored *off* resolves the gate (there is nothing to cover), but a
stored *on* must not: the first frame would then draw the reader's list before the
gate exists, and on a cold start that frame can be the one the system snapshots for
Recents. The lock resolves through its own first-composition effect, exactly as it
did before.

### The launch gate now includes the interface settings

`displayDpi` is applied above the theme, so a first frame composed from the default
density is the whole app laid out at the shipped 447dpi and re-laid-out at the
reader's choice one frame later - the visible resize that seeding "the shipped
default rather than the device's dpi" was meant to prevent, arriving one frame late
instead of on frame zero. `InterfaceSettings` carries `isLoaded` now, and `.catch`es
an `IOException` into the defaults, because a gate on a read that cannot fail-soft is
a splash with no exit except the watchdog.

### A blurred backdrop decodes at the blur's resolution

The artwork behind the Info page was decoded at the panel's own resolution - about
10MB on a 1080p phone - to be drawn under an 18dp blur and a scrim running from 30%
to 88% opacity. It decodes at half the display's width on Soft and a third on Heavy
(`backdropDecodeWidthPx`): four and nine times less bitmap to allocate, decode and
upload, competing far less with the poster memory cache that the list behind the
sheet is about to draw. Crisp is uncapped, because that setting *is* the picture;
the hero - the copy drawn sharp - is untouched.

## Settings: three shelves, eleven rows, and a value on every row

### The shelf was a table of contents pretending to be a control panel

Eleven rows under five headings, and two of those headings - "Library &
dashboard", "This device" - headed exactly one row. A label over a single row is
a hierarchy level that carries nothing: the reader parses a section with no
members, and it spends 36dp of vertical space saying so. The rows also described
themselves and never answered themselves, so "is OLED on?", "how often does the
list refresh?" and "is the app lock set?" each cost a page visit and a Back.

The shelf is three groups now - *Look & layout* (Appearance, Interface, Type &
display, App logo), *What it shows* (Library & dashboard, Jokes, Seasonal
effects, Notifications) and *Device & app* (Device Manager, Updates, About &
support) - because those are the three questions a reader arrives with, and every
group holds destinations.

### The account is a card, and the connection check is its status chip

The account row and a Connection check row were the same subject, and the check
was the only row on the shelf that did not open a page - so the screen's contract
("every row is a page") was false in exactly one place. They are one card:
identity, session state, and a pill that runs the same probe the row ran. The
chip's verdict is read from `ApiStatusProbeState.ui`, so it is the same answer the
dialog shows rather than a second opinion.

### `SettingsSummaries`: values assembled at the graph, drawn by the shelf

Every row's value (`Dark`, `30 min`, `Snow`, `Lock on`, the installed version) is
collected once in `SettingsScreen` from the *same* `ThemePreferences`,
`InterfacePreferences`, `RefreshIntervalPreferences`, `JokePreferences`,
`SeasonalPreferences` and `AppLockPreferences` instances the pages write through.
The hub never collects a preference itself. Two readers of one DataStore can
disagree about what is stored, and a row that says "30 min" above a page whose
chips say "1 hour" is worse than a row with no value at all. A value that has not
been read yet is `null` and draws nothing: a guess in the value slot is
indistinguishable from an answer.

`Updates` has no value and never will in this design. The app keeps no *last
checked* answer, so there is nothing honest to say until a check runs, and "Up to
date" without having asked would be the one lie on a screen of facts.

### `SettingsShelf`: one level, one implementation

Interface and Appearance had each grown their own copy of the same shelf - a
nullable section state, a `BackHandler` enabled only while a part is open, a
`SaveableStateHolder` so a part's scroll survives, an `AnimatedContent` with the
shared push/pop, and a header naming the level on screen. Four more pages were
about to make that six copies, and the copies had already drifted: one announced
"Back to Card design" from a level two steps out. `SettingsShelf` is that
implementation once, generic over the page's own enum, and it back-labels every
part as `"Back to ${hubTitle}"` so no page carries a hand-written sentence that
can name a screen the arrow does not reach.

It is deliberately *single-level*. The one page that had a third level - Interface
> Card design > Card shape - lost the middle one: the three card parts are rows
beside the layout choices, and the preview that level was worth now sits on the
page's own shelf (`CardDesignGroup`). Reaching the card's frame is one tap instead
of three, and no screen stacks three titles above a control.

### Search targets are names, not one state per shelf

`SettingsSearchResult.sectionName` carries a part as its enum's name, and the page
that owns that enum resolves it. `SettingsScreen` keeps one `rememberSaveable`
string for the target instead of one typed state and two callbacks per shelf - the
plumbing, not the feature, was what a new sub-page cost. The four new shelves are
indexed *from their enums* (`sectionResults`), so the title a row draws is the
query that returns it; the older hand-written entries stay, and the `Interface` /
`Appearance` typed sections are unchanged because those two handoffs are typed.

### Tile identity is group + position, not `title.hashCode()`

The icon tile took its tonal family from `title.hashCode() % 3` and its silhouette
from `% 4`. Renaming a row silently repainted it, two rows could collide by luck,
and the set of colours on a shelf carried no meaning - the shelf read as a colour
chart with no system behind it. Colour is the group's (`SettingsGroupTone`:
primary for *Look*, tertiary for *Content*, secondary for *Device*), and the
silhouette is the row's position in its group. Both are stable for as long as the
row stays where it is, which is the only thing a reader can learn. Search results,
which belong to no group, take their variety from position.

### Previews moved to where the choice is made

A setting whose effect is visual is chosen by looking, so the pages that gained a
shelf kept - or gained - the picture: the Jokes shelf draws the *real* toast pill
(`JokeToastPill`) with the reader's own name, stamp, edge and line effect; the
Library shelf draws the *real* navigation bar (`ExpressiveNavigationBar` +
`mainTabDestinations`) with the reader's own tabs; Type & display opens on a
specimen of the current type and scale; Interface keeps the card mock-up on the
shelf that used to be one level down. None of them is a mock drawn for Settings:
a preview written separately is an advert, can be left behind, and nothing fails
when it is.

### Two pages that asked one question are one page

"Type & reading" and "Display size" sat next to each other with no way to tell
which one made the app bigger, and the Type page carried a card whose only job was
a button to the Display size page - the app's own navigation admitting the
ambiguity. They are one destination with two parts now (font and text size; the
automatic-or-manual density), so "make it bigger" has one place to start.

### An alpha is not a contrast unit

The UI had one way of drawing something quieter than `onSurfaceVariant`: hand the
role an alpha. Disabled chip label 0.62, disabled like button 0.50, progress track
and sheet grab handle 0.45, disabled format button and skeleton line 0.38, page
indicator 0.38, motion rail 0.26. Each one was measured against whatever sat
behind it, so each one was a different colour on a card than on the page.

In the light theme they all failed at once, because the light scheme's secondary
text is `#51637A` - a mid grey-blue with only the contrast it needs and no
headroom to give away. Measured on a light card: 0.62 → **2.48:1**, 0.50 →
**2.17:1**, 0.45 → **1.87:1**, 0.38 → **1.69:1**, 0.30 → **1.50:1**, 0.26 →
**1.44:1**. So the disabled label was the least legible text on the page it was
meant to explain, the progress track was invisible, and a skeleton was a sweep of
nothing. A card's 1dp border at `outlineVariant.copy(alpha = 0.38f)` drew at
1.2:1 while light `surfaceContainerLow` sits 1.03:1 from the page behind it - a
card with no edge at all, which is why the light theme looked like text floating
in space.

The fix is `domain/color/EmphasisPalette`: seven roles (**secondary**, **muted**,
**disabled**, **divider**, **boundary**, **track**, **skeleton**) plus four chart
series, each derived from the scheme as the *quietest* tone that still clears a
named floor against `surfaceContainerHighest` - the furthest the surface ramp
moves from `onSurface` in both modes. The floors are a ladder (4.5 / 3.5 / 3.0 /
3.0 / 3.0 / 2.2 / 2.0), so "quieter" is a measured step rather than an invented
one. `Contrast` holds the WCAG maths and the two moves: `dimmedTo` blends toward
the background no further than the floor allows, `strengthenedTo` blends toward a
stronger anchor when the declared role already fails on the surface it is drawn
on.

Two details worth keeping. **The divider needed a stronger anchor than the
outline**: `outline` is itself ~1.4:1 from the worst surface, so the first version
blended toward it, never reached 2:1, and returned the anchor - the same 1.2:1 as
the alpha it replaced. And **the chart series had to come from the scheme**:
`NovaStatDrawer` drew five fixed pastels in both themes, and all five measure
1.88–2.35:1 on the light card, with the amber - the longest bar in the card -
under 2:1.

`EmphasisColors` converts the palette for Compose and `AniSequelTheme.emphasis`
exposes it, exactly as `AniSequelTheme.statusColors` already does. It is derived
from the **animated** scheme and keyed on it, so a theme change carries the
captions, tracks and hairlines with it. `EmphasisColourTest` holds every role to
its floor for the brand schemes and for generated palettes across seeds.

### A colour animation must not chase the theme

A control that eases between two scheme roles - a chip between its selected and
unselected pair, a connection capsule between its verdicts - used to call
`animateColorAsState(targetValue = MaterialTheme.colorScheme.X)`. That is correct
until the theme itself animates, which this app's does: `rememberAnimatedColorScheme`
eases every role, so `colorScheme.primaryContainer` is a different value on
every frame of a theme change. The control's own spring then re-targeted 36 times
a frame: it arrived a beat after the page it lives in, and on a bouncy token it
overshot a colour the page had already left.

`rememberStateColor` animates the *decision* instead - one 0..1 progress, with
both endpoints read from the live scheme each frame - so a theme change moves the
endpoints and not the target. `rememberVerdictColor` does the same for a
three-state capsule: two scalars and a resolved endpoint pair, so every frame of
the transition is a blend of two *designed* pairs in the same proportion. That is
also why it fixes a contrast dip rather than just a lag: a container and its
content on independent springs spend the middle of the change as a pair the scheme
never designed.

The related bug is the one the app had already fixed twice and then repeated a
third time: `SectionCard`'s tile eased toward a *constant* scheme role, so it was
animating a value that never changed - and double-animating the theme change.

### A chip is one thing, drawn one way

Settings had grown five hand-rolled selected/unselected capsules: the Jokes
page's `JokeChoiceChip`, the refresh intervals, the motion styles, the seasonal
effects and the seasonal quality. They had drifted in every dimension a reader can
see - three padding pairs (14/9, 16/10, 18/11), two colour families, one with a
48dp minimum height and four without, two firing a haptic and one not, and two
different selection feedbacks (a border-width step, a settle scale, or neither).
That is what "every chip should look alike" means when it is read as a bug report:
not a preference about colour, but five answers to one question.

They are one composable now, `SettingsChoiceChip`. It keeps the four details that
were each learned from a failure: one `MutableInteractionSource` shared by
`bouncyPress` and `clickable` (a second pointer loop leaves a chip squashed for
the whole drag), `ExpressiveShapes.pill` rather than a stretched `RoundedPolygon`
(see `ExpressiveShapesTest`), every animated value read in `graphicsLayer` (a row
of chips settling at once is one draw-phase invalidation each, not a relayout per
frame per chip), and **selected beats disabled** ("Mixed" is the active quick-pick
and is deliberately not clickable; enabled-first drew the most informative pill in
the disabled grey).

The same pass removed the shelf's colour-per-group: `LOOK`/`CONTENT`/`DEVICE` gave
each shelf a tonal family, so a blue Interface tile sat three shelves from a pink
Library one saying a fact nobody asked for - which heading the row was filed
under, already said by the heading above the card. The tile says one thing now,
in one colour: *this row opens a page*. The silhouette still comes from the row's
position, which is the one axis on which variety costs nothing.

### The press a scroll cancels

`bouncyPress` installs its own pointer loop only when no `InteractionSource` is
passed, and that loop cannot tell a drag from a press until the finger leaves
touch slop - so a scroll started on one of those rows springs it down first. Eleven
sites inside scrolls that were still taking the fallback now pass the source their
`clickable` already owns: the four Settings colour controls, the title page's hero
chip, cast card, parent card and copy button, a notification row, a tier search
poster, a saved joke's action and a person's voiced-character card. TO-DO §1.3
counts what is left and why the remainder cannot be done centrally.

### A warning sign is the wrong shape for a missing picture

A bio image that failed to load was drawn by Coil's `error` painter: a warning
triangle, stretched by `contentScale = Fit` to the box the artwork had reserved.
On a block image that box is the column width, so one dead GIF in a profile put a
full-bleed warning triangle on the page - the biggest thing on the screen, over
the smallest amount of information, and it said "warning" about a decoration.

A failure is now a line of text the size of a line of text ("Couldn't load this
image"), and a picture that is still coming is a small indicator rather than a
sparkle stretched to the same box. The block's dimensions are still reserved - the
layout does not jump when the answer arrives - but nothing that failed ever draws
at the size of what it replaced.

### A spoiler is a button in the middle of its own line

The chip was drawn against the left edge of a full-width column, which in a bio or
a comment reads as the *start of a paragraph*: the eye lands on it, decides it is
prose, and skips the hidden block. Centring it is what makes it a button, and the
renderer never uses a centred line for text, so the shape alone identifies it. The
chevron next to it turns in the draw phase and the word beside it already says the
action, so neither is the only signal.

### Two cards are not a page

Library & dashboard was split into three rows - Navigation, Library view, Refresh
& arriving - to keep the shelf tidy. That traded the reader's trip for the file's
shape: "how often does the list refresh" is one of the most common reasons to open
Settings at all, and it became a row, then a page, then a Back. A split earns its
extra tap only when the halves are long enough that scrolling past one is the cost;
two cards each is not. So the two cards are on the page again, and only Navigation
- three bar cards behind a live preview, and the half a reader arrives at with a
question about a missing tab - keeps one.

### A fact belongs on the row, not on a card about the row

The About shelf first opened with a "build stamp" card - version, version code,
package - above its rows, and the Build page below it drew all three again. A
controls-shaped preview earns its place because the choice changes what the app
looks like; a card that repeats three rows one tap away only spends the reader's
attention twice. `SettingsHubEntry.value` already exists for exactly this, so the
Build row carries `BuildConfig.VERSION_NAME` and the page is the one place the
details are written out. `SettingsShelfGroup(values = …)` is how a shelf states
such a fact at rest; it is empty by default, because a part whose state is a
*setting* already says so in its subtitle and a value there would be a second,
hand-maintained copy of the same sentence.

### The account card is the one place that says "this is you"

Two details were missing from it and both were already in the app: the reader's
avatar (`viewer.avatar`, drawn by the profile tab, the account page and every
comment) and the two list counts the dashboard has already loaded. The card drew
the first letter of the name instead, on the one surface whose whole job is "who
is signed in", and described the page it opens rather than the list it is about.
The letter stays *underneath* the avatar, so a demo session, an honest load
failure and a screenshot with no network still draw something, and the counts
draw nothing until they arrive - a zero would be a claim about the reader's list
that nobody has read yet.

### A default is not a placeholder

Device Manager was the last page that drew its own loading state: two
"Reading your saved … settings" cards while the preferences answered, replaced by
the real cards a frame later. That is a layout jump on the way in, and it is also
a screen whose copy says it has nothing to show - on a page whose own sibling
(`SeasonalSettingsTab`, where the card came from) ships a default. Every settings
page now draws with defaults and corrects itself; the one deliberate exception is
the app-lock switch, whose "reading" line sits *inside* an existing card and stays
because drawing the switch off for a frame before a stored "on" arrives is a
security claim the app has not read yet.

### Motion belongs to the value that changed

The animation pass that became 2.5.4 was not "add more springs". It is four
places where something *changes* and the change was invisible, plus the one place
where the screen was animating the wrong thing:

- **A row's value** is an `AnimatedContent` keyed on the value string, so a write
  from the page below lands as a tick. The target changes when a preference is
  written and at no other time - which is exactly the property the dashboard
  counter was missing when it animated toward a value that moved every frame.
- **The account chip's colours** morph toward one of three constant families
  (`FastColorEffects`), because the verdict arrives while the reader is looking at
  the chip and a cut between an error container and a secondary one reads as a
  different chip appearing.
- **The shelf and the search results** were crossfaded here, with `using(null)`, on
  the reasoning that the two modes are different heights and a size transform under
  a scroll container fights the scroll. **That was removed in 2.5.6, and the reason
  is worth keeping:** `AnimatedContent` places *every* direct child of its content
  lambda at `contentAlignment` inside the largest size - it is a box with one
  position, not a column - so the shelf branch's account card, three labels and
  three groups were all drawn at the same origin. The last group drew on top, and
  the shelf showed three rows with six cards underneath it. A crossfade also needs
  both modes composed at once, which is the opposite of what a replacement list
  wants: the swap is a plain conditional again, as it was in 2.5.3.
- **The list springs back to the top** when the mode changes. That one is a bug
  the animation exposed: the offset outlives the content it was scrolled through,
  so a reader who had scrolled down and then typed got their answers drawn above
  the viewport they typed into.

### A preview is drawn, not driven

Both previews in Settings are the real components - that is what makes them worth
drawing - and both were drawn with their live behaviour intact:

- The joke pill is a tappable `Surface` with `liveRegion = Polite` and the
  `joke_toast` tag. As a sample it rippled under a thumb and dismissed nothing,
  announced itself to a screen reader as an arriving joke, and gave the screen two
  nodes with the real toast's tag whenever a joke landed while Settings was open
  over it. `JokeToastPill` now takes `interactive` and `testTag`, and one
  `ToastSurface` helper draws the two cases so the elevation, border and colours
  cannot drift apart between them.
- The library's navigation-bar sample ran the real hold-and-swipe: the bar lifted,
  previewed the tab under the finger and then switched to nothing, because its
  `onSelect` is a no-op. `ExpressiveNavigationBar` takes `gesturesEnabled`, and the
  sample passes false.

The rule this leaves behind: a preview of a component that *acts* needs the acting
off, and the way to get it is a parameter on the component rather than a second
copy of it in Settings.

### Credits: faces, handles, one address each

The Credits page drew a letter where a person should be. Every credit now carries
the GitHub avatar, resolved from `https://github.com/<user>.png?size=256` (a 302 to
`avatars.githubusercontent.com/u/<id>?s=256`) and pinned as data rather than fetched
from the GitHub API: one request and one rate limit per render, for the least
time-sensitive thing in the app, is not a trade worth making. The initial stays
underneath the image, so a failed load, a cold cache and a screenshot with no
network all draw a person rather than a hole, and Coil's app-wide 180ms crossfade
is the only motion involved - four faces sliding or scaling on one page would be
four things moving for a screen people are reading.

The link grew with the face: each helper's whole top row opens their profile (the
most likely tap was previously the smallest target on the card), the handle is
printed under the name, and the app they wrote stays a chip because it is a second
destination. The developer's profile is a full-width button, not one more chip.

### What deliberately did not change

*Seasonal effects* stays one scroll. Its sliders and its live sky preview are one
control: moving the sliders a level down would leave a preview with nothing to
follow and sliders with nothing to preview, which is the failure its design exists
to avoid. *Device Manager*, *Updates* and the account page stay flat for the same
reason the shelf is grouped - they are short, and a shelf over three cards is a
tap for nothing.

## 2.5.9: the API started charging for aliases, and a private profile is not empty

AniList's 2026-11-23 changelog changed two things that the app had quietly built
assumptions on, and both assumptions failed in a way the compiler cannot see.

**Every aliased field is a request now.** The bio cover batch was written as one
`Page` alias per link (`m0`, `m1`, ...) because that made a dozen links cost one
request instead of a dozen. The new limiter counts each of those aliases
separately: verified against the live API, five aliases moved
`X-RateLimit-Remaining` by five, and a single `Page.media(id_in: [...])` field
moved it by one no matter how many ids it carried. So the document is one
connection for the whole batch, and the response is matched back by the
`(type, id)` pair because `id_in` is not namespace-scoped - an id that exists as
both an anime and a manga comes back twice, and matching on the id alone would
put the wrong poster on one of the cards.

The entity-preview batch was already shaped this way (one root per type,
`id_in`), which is why only the cover document needed rewriting. The lesson is
the one the file already states for `studios(isMain: true)`: the cost of a
document is a property of the *documents around it* and only shows up in
production, so it is asserted rather than reviewed.

**A private account withholds its list, and a block behaves the same way.** The
old app asked for the list regardless and drew the empty answer as "0 watched" -
an account that had watched nothing, which is a different person from one that
did not share it. `User.privacy` and `User.isBlocked` are read with the profile,
and the dashboard and profile screens stop when either says the data is
withheld: the list request is cancelled and never painted, which on a
thirty-a-minute budget also means a profile opened twice cannot spend the
budget twice on an answer that never changes.

The refusal also had to stop being an auth failure. AniList overloads 403 for a
rejected token and for private data, and the app signs the reader out on the
first - so browsing a stranger's private page offered to end a session that was
working. `PRIVATE_PROFILE` is its own kind, decided before the 401/403 branch on
both the HTTP and the GraphQL road, and it is deliberately not retryable: signing
in again does not open somebody else's list.

Character and staff pages gained AniList's new `height` field in the same pass.
Its three shapes (an `initial` height, equal `min`/`max`, a real range) are
resolved in the model rather than at each call site, because "185 - 185 cm" for
a single measurement is a conversion artefact that reads as a bug.

**A type switch now gets its own grid.** Reported as covers drawn across each
other, and over the shelf header, after scrolling one half of the library and
switching back and forth quickly - and it cleared itself when the page was left
and reopened, which is the tell. Both halves had always drawn into one
`LazyVerticalGrid`, and a switch replaced every item in it. A lazy layout keeps
per-key state: the fade animation a removed key is still playing, and the
offsets a placement spring is travelling between. None of that survives its key,
and the new keys inherit it anyway - so the
outgoing list was drawn as ghosts over the incoming cells, rows sat at offsets
that belonged to the other list, and two quick switches stacked several of those
on top of each other. Leaving the page fixed it because it also destroyed the layout.

So each media type gets its own layout (`key(isManga)` on the new Library,
`key(type)` on the classic one) and `animateItem` was left alone, because a
filter or a sort keeps most keys and the animations belong to those.

The scroll reset moved with it. It used to run from `LaunchedEffect(type)`
calling the suspending `scrollToItem(0)`: an effect runs on the frame *after* the
one that replaced the item set, so the grid first laid the new list out at the
old list's index and was then jumped, animating every cell across the jump - and
a second tap within that window cancelled the coroutine and left the reset
undone. `requestScrollToItem(0)` is not a coroutine, cannot be cancelled, and is
applied by the same measure pass that lays the new list out, so no frame ever
shows the new list at the old position.

**The shimmer was a square, and the comment list was one list.** Two waiting
states that looked wrong for two different reasons, found together because the
same complaint ("the shimmer is broken") pointed at both.

The shimmer band was a square of `0.7 × max(width, height)` travelling
diagonally, which is only right on a roughly square block. Its *height* was tied
to the block's longest edge, so on a wide skeleton the highlight left the box
through the top and bottom for part of every loop - on a phone-width 340×40 bar it
was visible for about half the cycle. That is not a slow sweep, it is a sweep that
stops and restarts, and it is what every full-width skeleton in the app did
(comment lines, card bars, load-more strips). The band is now a stripe as tall as
the box, with a width that is a share of the box's width, so it enters at one edge
and leaves at the other exactly once per loop whatever the aspect ratio. The
position is `shimmerBandLeft`, a pure function, so `ShimmerGeometryTest` can pin
the property that was broken (no dead zone, full travel, monotonic) without a
device.

The comment sheet's list had the same defect the Library's grid had: one lazy
list handed a different item set. Opening another thread replaced every row, and
because reply rows carry `animateItem`'s removal animation, the *previous*
thread's comments were drawn as fading rows over the new thread's skeleton - two
conversations on screen, which is what "opening them too fast" looked like. The
new thread also started at the old thread's scroll position, where the chat
behaviour expects an empty list to place at the newest comment. Both are now
per-thread: `key(state.activityId)` around the list, and the scroll position is
`rememberSaveable` keyed on the thread so a rotation still restores it.

A spoiler's image was the third: a block image with no declared height reserves
its space from its placeholder, and that placeholder was a 28dp spinner. Revealing
a spoiler showed a dot, then a full-width picture, and the page under it jumped by
the picture's height. The block case now waits on the app's skeleton at a
landscape shape and settles on the layout spring; the inline case keeps the
spinner, because a plate behind a 50dp icon that is about to become a transparent
logo would claim a box the picture never has. The live-card path (a WebView, not
Coil) uses the same plate, so a spoiler holding an AniList card no longer waits on
the one bare spinner left in the markdown renderer.

## 2.6.5: an inbox that remembers what it showed

AniList has no per-notification read flag. `Viewer.unreadNotificationCount` is a
single number with no ids attached, and it cannot say which of the rows on screen
the reader has opened. The inbox therefore keeps its own read mark in
Preferences DataStore, keyed by account: an id watermark plus the individual ids
opened above it. The server count seeds that mark once, on the first page, and is
never shown as the source of truth afterwards. `Mark all read` moves the local
watermark and sends nothing; the query sends `resetNotificationCount: false`
explicitly, because omitting it would clear the real account counter to make a
local view look right. The same store survives process death, so a restart cannot resurrect
what the reader already opened.

That local mark has one failure of its own: DataStore emits on a background
dispatcher, so a snapshot written before an optimistic mark can arrive after it
and make the row unread again. Resetting history in Settings increments a
generation, and a collector reconciles emissions by generation: an older one is
ignored, a newer one is a real reset and clears the inbox, and equal ones union
their reads. Without that fence the reset could be undone by the write it was
racing.

The query is separate from `GET_RECEIVED_MESSAGES`, which continues to source the
Messages tab from actual message activities. The notification document selects
`__typename` and one inline fragment per union member. That is the only way to
read a union, and it also means a future member this build does not know arrives
with a typename and no id at all. The parser treats the id as nullable and drops
an unidentifiable row rather than failing the page or inventing an identity for
it; known members with an id still fall back to the generic card.

Refreshing page one fences in-flight page loads and clears the page cache before
asking, so a notification that arrived between page one and page two cannot leave
a seam of duplicate or missing rows. The view model then replaces its list with
page one rather than merging, so a deleted or read-through row cannot stay on
screen after a refresh. Filtering and folding are cached per revision, and only
likes that name the same activity or thread comment share a row: a reply like has
no reply id in its payload, so folding those by parent would merge different
replies. Thread taps use the API's canonical `siteUrl`; the old guessed
`#comment-<id>` anchor did not match the site's own.

Nothing here polls. The page loads on entry and on an explicit pull, and Settings
only edits local switches. (2.6.7 later adds an opt-in background check, which is
a separate job and does not change how this page loads.) The app's existing
`GET_RECEIVED_MESSAGES` path is unchanged.

## 2.6.6: notification targets open inside the app, and a permission you can find

The 2.6.5 inbox could only carry an id for a media row, an activity or a thread,
so three of its targets left for `anilist.co`. That was a limitation of the old
navigation graph, not of the data. 2.6.6 gives each one a real route: the media
row fetches the title and opens `SequelDetailSheet`, the activity row fetches its
root and opens the profile comment sheet, and the thread row fetches the post and
one page of comments into a read-only screen. The same inbox row also carries the
`comment` object, so its body and author are shown before the thread's pages and
remain readable when the target lies beyond AniList's page depth. A thread opens
on the page that contains its newest comments, because comment pages ascend by
id, and Older walks backwards; the page is clamped to the API's 5000-entry limit,
which rejects the true last page of a very old thread. The API's `siteUrl` is the
only part of the row now ignored, because the app no longer needs the site to show
the target.

Android notifications are still optional and (as of 2.6.6) still did not imply a
worker; 2.6.7 adds one behind an opt-in switch. The
manifest declares `POST_NOTIFICATIONS`, but the runtime dialog is requested only
from Settings > Notifications, never at launch. That section reports the runtime
permission, the app switch and this app's channel separately, sends one deliberate
test post, and falls back from the per-app notification page to app details when a
re-skin drops the direct route. Returning from either system page re-reads the
answer in `onResume`; there is no polling.

Re-entering the inbox is no longer a forced read. The repository's epoch-keyed
page cache answers while it is fresh, and the view model keeps older pages that
were already on screen instead of collapsing a long inbox to page one. Pull-to-
refresh and the top-bar action remain the explicit replacement: they clear the
page cache, fence in-flight pages and start again from page one. The bell in the
dashboard's top bar is now a preference, but hiding it does not disable the
inbox; Settings > Notifications always has an Open notification centre button.
The existing `GET_RECEIVED_MESSAGES` path is unchanged.

The cover cache moved from `cacheDir` to `noBackupFilesDir`. The old directory
was disposable by contract, so Android could reclaim it between launches and
every poster went back to its placeholder; the new directory survives an update
and a system cache wipe. On first launch after the move, an older
`cacheDir/anilist_cover_cache` is renamed into place when the target does not
exist yet, which is atomic and copies no bytes. The backup artwork option reads
the same directory, so a reader who chooses it does not create a second copy.

Backup is one zip with a plain-text manifest first. The reader chooses settings
and local data, offline snapshots, and the large cover cache independently.
Restore reads and validates the manifest, rejects entries that escape the staging
directory, and stages the whole archive under `cacheDir` before replacing any
file with an atomic sibling rename. It then restarts the process, because
DataStore holds its parsed files in memory and would otherwise write the old
values back. `anisequel_auth_prefs.preferences_pb` and
`anisequel_onboarding_prefs.preferences_pb` are never backed up or restored: the
session key is sealed by a per-install Android keystore key, and onboarding is
current-device state. Restoring during first-run marks setup complete before the
restart so the reader is not sent through it again.

`AppStorageManager` measures the app's private folders directly rather than
asking Android for a device-wide number: DataStore, fonts, snapshots, Coil's disk
cache, widget covers and `cacheDir`. The card separates kept data from
replaceable artwork and temporary files, and its clear action deletes only
`cacheDir`, so a cache clear cannot take snapshots or settings with it. The cover
cache control draws its fill against the chosen ceiling before clearing.

The two Info pages now take one `InfoPageArgs` and draw through `InfoPageHost`.
That is a structural change, not a visual one: the classic and Nova pages still
compose their own bodies, but the host and the sheet build the argument value
once, so a new callback cannot be wired into one style and forgotten in the
other. The sheet's cover-palette effect, live-refresh loop and entry-overlay
motion moved into `SequelDetailEffects.kt` for the same reason - they are effects
with their own failure history, not branches of the page.

## 2.6.7: real Android alerts from a periodic check

The notification centre had no way to reach a reader who was not looking at it.
`SystemNotifications` could create a channel, ask for the permission and post one
deliberate test, and the six-step pipeline people mean by "notifications" -
authenticate, fetch, map, detect what is new, apply preferences, post and open a
destination - stopped after "map". A successful test post proved the permission
and nothing about delivery, which is why the old copy had to say so.

### Polling, not push

AniList exposes no event stream to this app. There is no honest way to promise
instant delivery, so the feature is a periodic WorkManager request:
`NotificationCheckWorker`, scheduled by `NotificationAlertsScheduler` under one
unique name, constrained to `NetworkType.CONNECTED`, and defaulting to 30 minutes
with 15 as the floor WorkManager itself enforces. Enabling the master switch also
enqueues a one-shot check: its first run establishes a baseline and posts nothing,
so the reader does not get a year of history when they opt in. The periodic request
uses `ExistingPeriodicWorkPolicy.UPDATE`, so changing the interval rewrites the
same work instead of stacking a second request, and WorkManager's own persistence
is what survives a reboot - there is no `BOOT_COMPLETED` receiver and therefore no
second source of truth about whether the feature is on.

### A check never cancels its own schedule

Cancelling the unique request is the app's own decision: signing out, switching
account and turning the switch off in Settings. The worker does not do it on the
reader's behalf, and two runs that used to are why alerts could go quiet with
nothing to point at.

The first was a run that could not read a session. `getAccessToken()` returning
blank is indistinguishable from the worker's side between a reader who signed out
and a device that could not produce the token yet - the app woken for a job
before the first unlock, a keystore still opening - so a blank read cancelled the
periodic request and every later check was gone until the app was next opened.
It skips that turn and leaves the schedule alone now; a genuinely signed-out
account is already cancelled by the screen that signed it out.

The second was the give-up guard. `runAttemptCount >= MAX_ATTEMPTS` returned
`Result.success()` *before* the check ran, which is not "stopped retrying", it is
"this period posts nothing and reports nothing" - the exact shape of an account
with no new activity. The limit is applied to the retry now: the last attempt ends
the run as a failure, and because periodic work is only ever cancelled and never
finished, the next period is scheduled as usual. "Gave up for this period" is
then a fact the system records instead of one this app keeps to itself.

Signing out, switching account and turning the switch off all call
`NotificationAlertsScheduler.cancel`. Cancelling scheduled work is not deleting
data: the per-account cursor stays, so turning alerts back on resumes from the
last delivered id. An account switch also clears the tray, because `MainActivity`
is `singleTask` and a notification posted for the previous account would otherwise
still be tappable after the new one signed in.

### Battery optimisation is a grant, not a setting

A periodic request is still a request, and Doze and the app standby buckets may
defer it past its interval - on a phone that has been off the charger for a day,
"every 30 minutes" can read as hours in the delivery status line. The one thing
a reader can change about that is Android's battery-optimisation exemption, so
Notification settings has a card for it.

The card is a status plus a hand-off for the same reason the Android permission
card is: the app does not own the value. It reports
`PowerManager.isIgnoringBatteryOptimizations` and re-reads it on every resume,
because the grant can arrive from the dialog or from a Settings screen this app
never sees. The direct dialog,
`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, is only offered to an app whose
manifest declares `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` - without that line the
action has no target and the button is a tap that goes nowhere, which is why
`BatteryOptimisationTest` asserts the declaration rather than trusting it.

`BatteryOptimisation.requestRoutes` is the same ladder as the install permission:
the package-scoped request first, then Android's exemption list, then the app's
details page, every rung carrying `FLAG_ACTIVITY_NEW_TASK` because the call can
come from a non-Activity context. The exemption is deliberately not sold as
instant delivery: a manufacturer's own battery manager can ignore the platform
list, a check still needs a connection, and WorkManager's 15-minute floor stands.

### The destination shows itself

Tapping an activity alert opens the profile's Activity tab through the real feed
and scrolls to the activity it names. Landing is not the same as arriving: on a
feed of near-identical cards the reader could not tell which row the alert was
about, so the tap read as "the app opened somewhere in the list". The focused row
draws a ring until the reader touches it - two strokes of the card's own outline,
the wide one outside the bounds - and the touch that opens the post is the touch
that ends the mark.

The ring began as a pulse: full strength on arrival, then a spring back to nothing
over a couple of seconds. That is a self-dismissing highlight on the one screen
where nothing else marks a row, and it was ending while the feed was still
scrolling to the post - the reader looked up from the alert and the answer was
already gone. It cannot be on a timer for the same reason a toast cannot: the only
honest signal that the reader has found the row is that they touched it, so
`DismissGlowOnTouch` watches the card's own interaction source for the first
`PressInteraction` and the tab clears the mark then. A scroll does not end it
(the `clickable` cancels the press when the gesture becomes a drag, and the flow
never sees one), so a reader scrolling past a row they did not mean to touch keeps
the mark.

The ring is drawn in the draw phase (`Modifier.drawWithContent`) and not blurred.
A blur is the obvious way to make a glow and the expensive one: it is a render
pass per row, and this feed is already the subject of TO-DO 5.1. Two strokes cost
one path each, fade without a recomposition, and scale with the card through the
press layer.

### The delivery cursor is not the read mark

`NotificationReadState` answers "what has the reader seen in this app?" It is
seeded once from `Viewer.unreadNotificationCount` and never sent back. Delivery
answers a different question: "what has Android actually posted for this account?"
Conflating them would either silence an alert because the card was opened on
another device, or mark a card read because a background check ran while the
reader was asleep. `NotificationAlertStore` therefore keeps a second DataStore,
keyed by account, with `baselineEstablished`, a high-id `deliveredThroughId` and a
bounded set of ids above it.

The two-part cursor exists because one check is allowed to stop before it reaches
the previous watermark. AniList notification ids rise with creation time, so the
watermark is compact and correct while the walk is contiguous. When more events
arrive than three pages hold (the cap is deliberate: a periodic wake-up must not
become a full history walk), the check posts what it can see and records those ids
in the set, but does **not** move the watermark. Advancing it would silently drop
everything between the newest page and the old cursor; moving nothing and
re-posting next time would duplicate alerts. The set makes the next pass skip
rows it already posted, and `resumePage` is where that pass continues: page one
is fetched first for new arrivals, then the walk jumps to the page the previous
run stopped on. AniList pages by offset, so new rows push older rows toward
higher page numbers - a resume can overlap work already done, never skip it, and
the set removes the overlap. The watermark jumps to the newest id and both the
set and the resume page reset once a fetch finally reaches the old cursor.

A category switched off still advances the cursor. "Processed" and "posted" are
different facts, and turning likes back on must not unload every like the reader
missed while the switch was off. The other side of the same rule: a failed fetch
returns before any state is saved, so the cursor is preserved and the next run
sees the same events; a blocked Android permission likewise leaves the cursor
alone, because those events were never delivered. Posts are made before the new
cursor is saved, and the tray id is derived from the group key with
`setOnlyAlertOnce(true)`, so a retry after process death replaces the same
notification instead of adding a second one or sounding twice.

### Copy, grouping and taps

`planNotificationAlerts` is pure Kotlin and folds candidates with the existing
`NotificationGrouping` rules before building drafts. Five likes on one activity
become one alert that names the first actor and the rest; replies, mentions,
messages, follows, airing rows and media changes stay individual, because each is
something a person wrote or a distinct event. Message and comment bodies are
previewed and collapsed to one line, never logged; unknown GraphQL union members
produce no alert at all rather than a generic "you have a notification".

Each draft carries an in-app route built by `NotificationDestinations` and the
group's notification ids. The `PendingIntent` starts `MainActivity` with those two
extras; `AppNavigation` waits for an authenticated viewer (the same fence the
widget tap uses), validates the route against the allow-list, navigates, and marks
the group read only when `markReadOnOpen` is on. Because the payload is a route
string and a list of ids, it survives the process being killed between the post
and the tap - there is no Parcelable class to fail loading.

### The inbox and Settings

The centre now draws NEW and EARLIER, each split into date headings (Today,
Yesterday, Earlier this week / Today, This week, Older) by
`buildNotificationSections`, which takes the clock and zone as arguments so the
boundaries are testable. Headings with no rows are never emitted, and the counts
are member counts, so a folded row and the unread pill agree. `UNREAD` joins the
filter chips and is hidden when local tracking is off, because with tracking off
every row is read and the chip would always open an empty page.

Settings keeps its three concepts apart: inbox preferences (local, card-shaped),
background alerts (master switch, eight event categories, interval, manual
"check now") and Android permission/channel state (a status plus buttons, never a
switch that flips back). The manual action enqueues the same worker as the
periodic check, so it exercises detection and delivery rather than posting the
test message again. The test post remains, labelled as a diagnostic.

### What the tests can and cannot prove

`NotificationAlertPlanTest`, `NotificationCheckRunnerTest`,
`NotificationSectionsTest`, `NotificationDestinationsTest` and
`NotificationAlertPreferencesTest` use fake page sources, cursor stores and sinks.
They pin the failures that are arithmetic rather than Android: no first-run flood,
no duplicate on retry, no cursor jump over an unreached page, no post from a
disabled category, cursor preservation on a failed request, and route encoding for
names containing route characters. The WorkManager schedule, the tray, the
permission dialog and a real AniList account still need a device; CI compiles and
runs the JVM suite, and the PR says which of those were not executed locally.

## 2.7.3: the trailer plays here, and the app drives it

> **Superseded in 2.8.9.** The in-app trailer player this section describes - and
> the fixes 2.8.4 and 2.8.7 describe - was deleted. The card and the Extras row now
> hand the video to YouTube, or search Google when AniList has no YouTube trailer;
> see [2.8.9](#289-the-trailer-leaves-the-app). The history below is kept because
> it is why the player was attempted, not because it is still the design.

> **Superseded by the 2.8.4 replacement below.** This section records why the first in-app player was built the way it was; the hidden-view start, the `fs=1` embed and the `NovaTrailerSession` state machine described in it no longer ship. The visible-from-creation player and the split files in 2.8.4 are the current ones.

The trailer was the one thing on a title page that still left the app. It now opens a
viewer over the page, and the viewer is three files because it has three reasons to
change: a web page that can only speak in strings, a state machine that has to agree
with that page, and a layout. The old one was a single 767-line file that owned all
three at once, and most of what follows is a list of the ways that showed.

### What was wrong

- Four controls drawn *over* the embed: a play/pause, a rewind, a forward, and
  YouTube's own chrome underneath them, twelve pixels away. Two pause buttons that
  could disagree, because the app's copy was optimistic and the embed's was not.
- No seek bar, because the page had no way to say *where* playback was: the old
  protocol only reported events, never a position.
- A refused video (101/150 owner blocked, 100 removed, 153 no referrer) drew YouTube's
  own "Video unavailable" card inside the 16:9 hole with the app's live controls still
  over it, and no explanation.
- Closing the viewer faded the window out while the video kept playing and drawing at
  full strength for the whole exit, so the last thing the reader saw was a cut.
- Nothing paused it when the app went to the background: a dialog is not a destination,
  so the platform never stops it, and the trailer kept playing behind the home screen.
- "The audio is working but nothing is showing" — the picture was gone and the sound
  was not. That is the compositing failure described below, not a load failure.

### Why a `WebView` embed at all

The YouTube Android Player API is withdrawn: it cannot be depended on by a current
build. The supported way to play a YouTube video inside an Android app is the IFrame
player inside a `WebView`, which is what this is. Google's newer in-app path is the
WebView Media Integrity API, which needs an attested app id issued through Play
services; that is the direction, not something this change could adopt.

The embed is a **nocookie** frame (`youtube-nocookie.com/embed/ID`) with
`playsinline=1`, `rel=0`, `fs=1` and `enablejsapi=1`. Inline playback is what keeps the
video in the frame instead of handing the screen to the system player; `fs=1` keeps the
embed's own fullscreen button, which is routed to the dialog's window by
`NovaTrailerChromeClient`.

### The two errors that made every trailer fail

Both were visible only on a device, and both are pinned in notes here because they look
like "the video is unavailable" rather than like a bug in the app:

- **153, "no referrer".** `loadDataWithBaseURL` sets the page's base URL, and that is
  what `WebView` turns into the `Referer` request header. With a `null` base URL the
  header is absent and YouTube refuses the embed. The page is loaded under
  `NOVA_TRAILER_BASE_URL` for exactly this.
- **152, "unavailable".** The player identifies its embedder by the page's origin. An
  origin of `https://www.youtube.com` is read as YouTube embedding itself, and the
  whole library comes back as 152. The origin here is
  `https://com.aistudio.anisequel.app` — a real `https` origin, unique to this app, and
  not a YouTube host. The iframe still loads from `youtube-nocookie.com`; the origin
  names the page, the host names the player, and they are not the same value.

### The protocol: console out, script in

Events leave the page as console lines (`anisequel:trailer-ready:<seconds>`,
`anisequel:trailer-state:<code>`, `anisequel:trailer-error:<code>`) and every command and
reading goes in through `evaluateJavascript`. There is no `@JavascriptInterface`: a
bridge is a callable surface exposed to a frame this app does not control, and all this
needs is for one string to arrive. `parseNovaTrailerSignal` is the only place the
boundary is crossed, so a prefix that drifts fails a JVM test instead of a device.

`snapshot()` returns `[position, duration, state]` as a **JSON array**, not a string:
`evaluateJavascript` hands its result back serialised, so a string arrives double-quoted
and escaped, and an array parses without a JSON reader. That is why the viewer polls it
four times a second while playing (`NOVA_TRAILER_PROGRESS_TICK_MILLIS`) and not at all
while the reader is dragging the timeline.

A refusal is final for the attempt: YouTube can emit `onReady` *after* `onError` for the
same frame, and accepting it hid the explanation while its error card sat in the hole.
A timeout (`-1`, "the player never reported") is not final, because it is a statement
about the clock rather than about the video.

### Why the video is never faded

A native video surface cannot be alpha- or scale-composited: the platform drops the
video plane and draws the rest of the page, which is the "audio works, the picture is
black" report. So:

- `alpha = 1f` always, and the reveal is a `visibility` switch
  (`WebView.visibility = View.VISIBLE` once YouTube says ready), never a fade.
- **Playback starts only after that switch, on a frame that has been drawn.** The
  iframe has no `autoplay=1` and `onReady` does not call `playVideo()`; the factory
  shows the view, waits for the next animation frame, and posts the play command from
  inside that frame. `postOnAnimation` alone is not enough: it runs before the frame has
  been traversed and drawn, so the play call still reaches Chromium before the visible
  view has presented anything. The inner `post` is delivered after that traversal,
  which is the first point at which the video surface has a visible frame to attach to.
  A hidden WebView can play audio without ever attaching that surface, and showing it
  afterwards does not guarantee the surface appears. `NovaTrailerViewerTest` reads the
  order and fails if autoplay or an early `playVideo()` comes back.
- **The stage is not clipped or wrapped in a Compose graphics layer.** `Modifier.clip`
  and `graphicsLayer` both render the node, and the `AndroidView` inside it, offscreen;
  Chromium composites the video plane on its own path, outside that node, so the page
  can draw with no picture in it. The stage keeps only its size and a black backing
  painted *behind* the view. This is the same failure as the old `alpha`/`scale`
  animation from the other side, and it was still present after those were removed.
- `setLayerType(View.LAYER_TYPE_NONE, null)` explicitly. This used to force
  `LAYER_TYPE_HARDWARE` for the same symptom; that layer did not fix it and is exactly
  the configuration the report was against, because a view-level layer wraps Chromium's
  output in one render node while the video plane is composited on Chromium's path.
  `LAYER_TYPE_SOFTWARE` cannot hold a video surface at all — the same report from the
  other side, and the app never sets it. The window's own hardware acceleration is the
  platform's job, but the application opts in explicitly in `AndroidManifest.xml` so a
  build cannot turn it off at the application level and take the video plane with it.
  Do not reintroduce a per-view layer without a device trace that names the missing layer.
- The black backing behind the frame does fade, which is safe: a background is painted
  *beneath* its child and never composites it. It fades only on the way out; faded in, the
  loading ring would sit over the page showing through the frame.

### The close, the background, and the retry

`NovaTrailerSession` is the state machine: one `phase` (`Loading`, `Ready`, `Ended`,
`Failed(code)`), the position, the duration, the playing flag and the attempt counter. It
is deliberately not a ViewModel — it lives exactly as long as the dialog, its source of
truth is a `WebView` the composition owns, and it needs no scope.

- **Close**: `session.stop()` (pause, then `View.INVISIBLE`), *then* the exit spring, *then*
  `onDismiss()`. Sound first, because the spring runs for a few hundred milliseconds and
  the trailer used to play over all of it.
- **Background**: `rememberIsResumed()` reports false on its first frame, so only a
  transition counts; on leaving, the page is sent a pause *and* `WebView.onPause()` (the
  view call stops timers and releases audio focus but does not pause the `<video>`, which
  was started inside the iframe).
- **Retry**: increments `attempt`, which re-keys the `AndroidView` so a *new* `WebView` is
  built. Reloading the same page would reuse the script state that just failed.

### What the tests pin, and what they cannot

`NovaTrailerViewerTest` pins the protocol strings, the id alphabet (an id is
interpolated into markup, so it is validated rather than escaped), the host allowlist and
the watch-page rule, the hardware layer, the drawn-frame play order, the stage having no
clip or graphics layer, the retry identity on both callbacks, the application hardware
opt-in, the close order and the bound-slider form.
`ThemeSongPlaybackPolicyTest` pins that the theme dialog draws its video stage only after
the codec probe has answered, and that an unreadable header stays optimistic instead of
becoming an audio-only verdict. The probe itself needs a device and a network; the suite
pins the order and the fallback, not the decoder.
`NovaTrailerSessionTest` drives the state machine: refusal-is-final, timeout-is-not,
buffering keeps the glyph, ended parks at the duration, a snapshot moves the clock
without becoming a second source of truth, a retry clears everything, and every command is
harmless before the page exists.

Playback itself — the decoder, fullscreen, pre-roll ads, a region lock — needs a device.
CI compiles and runs the JVM suite; nothing here claims a device run.

### The cover's return: a scale cannot land on a card

`DetailCoverFlight` and `CoverRevealOverlay` both join two windows with a copy of the
picture drawn at one rectangle and moved to another. Both used to move it with a *scale*:
the sheet by one shared factor (fitted *inside* the card, so a square card's last frame
showed the page's 2:3 crop standing inside the card's own), the viewer by one factor per
axis (exact at both ends, but stretched for the whole flight whenever the frame and the
poster are different shapes - a wide banner, a square render).

A scale is a statement about the size of a shape that is not changing, so a flight between
two differently-shaped rectangles is either wrong at one end or distorted throughout.
`CoverTravel.kt` moves the *rectangle* instead: `coverTravelRect` interpolates it, and
`coverTravelBounds` measures the copy at it every frame, so `ContentScale.Crop` re-cuts
the picture for the shape it is being drawn into. Both ends are then pixel-identical to
the side they hand over to - the same box, the same crop - and nothing in between is
stretched.

Two things about that modifier are load-bearing:

- **The progress is read in the layout block**, not during composition: a spring would
  otherwise recompose the copy (and ask Coil for its painter) sixty times.
- **The node still measures to its constraints; only the child is placed at the
  rectangle.** A copy that reported the *travelling* size would be centred by the page's
  `fillMaxSize` root Box on the frames where it is small, so the flight would drift
  toward the middle of the screen instead of landing on the card.

`DetailCoverFlightTest` pins the rectangle itself (a square card and a 2:3 hero: 0 is
the card, 1 is the hero, 0.5 is halfway, out-of-range progress clamps) and both call
sites, because both of those mistakes are invisible in a screenshot and obvious on a
device.

**The hand-off is in screen pixels, and the viewer converts them.** The Info page
and the Studio card record the poster's screen-space rectangle (`toScreenRect`), and
the full-screen viewer - a separate dialog window - converts it with `toWindowRect`
before drawing anything from it; handing the caller's window coordinates straight to
the dialog drew the copy in the wrong place whenever the two windows did not share
an origin. The corner radius is measured from the poster's real shape rather than
`Size.Zero`, so relative and percentage corners survive the trip. Two state-machine
edges matter as much as the geometry: `onCopyReady` stages the copy even if the
close has already been requested (so close-before-decode can still fly back), and
`abandon` refuses to drop it once closing or landed. `take` rejects a list with no
non-blank URL instead of falling through to the recent-press fallback, so a page
with no poster of its own cannot borrow an unrelated card's flight. The reveal waits
briefly for the pager's measured frame and falls back to a fade if it never
arrives, re-anchors on pre-draw while the window moves, and always clips the
travelling copy from the origin corner to the landed one.

## 2.7.5: one notification could take the whole inbox down

### An empty `activity` object is a serialised union member, not a null

The inbox had exactly one decoding path that could fail the *entire page*, and it
was the notification's `activity` field. `ActivityLikeNotification`,
`ActivityReplyNotification` and the other activity members answer
`ActivityUnion` - `TextActivity | ListActivity | MessageActivity` - and the
document selects the first two. A union member no fragment covers is not
serialised as `null`; it is serialised as an empty object. Measured against the
live endpoint with a public query and no token:

    Page.activities(type_in: [TEXT]) { ... on ListActivity { id } }
    -> "activities": [ {}, {}, {} ]

So a notification about a liked or replied-to *message* activity arrives with
`"activity": {}`. That object was decoded as `ProfileActivity`, whose `id` has no
default, and a required field is the one thing Moshi refuses to leave out:
`JsonDataException: Required value 'id' missing at
$.data.Page.notifications[3].activity` - for the whole response. `execute` turned
that into `MALFORMED_RESPONSE`, the screen drew "The inbox could not load.", and
Retry re-sent the same request and got the same rows back, so the inbox was
permanently unloadable for an account holding even one such notification. Nothing
pointed at the row responsible, because the failure happened while decoding,
before any row existed to point at.

The fix leaves the document - and its measured 500-point complexity budget -
alone and makes the wire model total instead: `NotificationActivityNode` is a
flat, all-nullable node, exactly like the notification node itself. An uncovered
member now costs its own row's detail and nothing else. The row still draws from
its `context` and still opens its target, because `activity.id` is nullable but
the notification's own `activityId` is non-null in the schema.

### The parse ran outside the classifiers

`getNotifications` mapped the response with `Result.map`, whose transform
rethrows what it throws - the same trap `mapRequire` records. That transform runs
outside `execute`, so a mapping fault left the repository as a thrown exception,
and the view model folds the answer inside a `launch` with no handler. The
coroutine died with `loading` still true: a skeleton that never resolves, no
error, no Retry, and no log line. It is a classified `MALFORMED_RESPONSE` failure
now, logged once under `AniSequelInbox` with the failure kind and page - never
the payload, which carries account names and message bodies. The view model
additionally folds any escape around the request into its retryable state,
including the one that used to leave `loadingMore` raised and stop all paging for
the rest of the visit.

### What AniSync's version taught, and what was not copied

AniSync reads the same union through Apollo codegen; its `NotifActivity` fragment
selects `__typename`, covers `MessageActivity`, and the generated branches are
all nullable with an explicit `ActivityKind.UNKNOWN`. The property worth having
is that an unexpected member is data, never an exception. AniSequel keeps its own
hand-written Moshi models and its own single-flat-node strategy - which is why
nothing outside the notification boundary had to change - but the node is total
in the same way now. Adopting Apollo, or AniSync's per-member domain classes,
would have been a second notification architecture in an app that already has
one.

## 2.7.8: recommendations are computed here now

The recommendation feature used to call a separate Anime-dataset service. That
service was never deployed: `RECOMMENDATION_API_URL` had no default, so the
shipped app could only draw "not configured" and the feature was dead in every
normal build. The contract in `docs/recommendation-api.md` described endpoints
nothing served.

The app was already signed in to AniList and already reading its catalogue,
library and metadata through `AniListRepository`. This release removes the
second backend and runs the pipeline there: the target comes from a seed, the
reader's chips, or their AniList list; candidates come from a few ordinary
`Page.media` slices; and `RecommendationEngine` ranks them on the device. The
retired `RecommendationApi`, `RecommendationApiClient`, its BuildConfig URL and
the `datasetVersion` echo are gone. `docs/recommendations.md` is the new
contract.

### The algorithm was kept, not replaced

`get_similar_anime()` is still the base: genres 60%, tags 40%, shared-genre
gate, strict `> 30%` floor, the two-shared-title-words sequel rule, adult
titles always excluded. The manual and seed modes therefore produce the same
percentages they did whenever the target has genres. A tag-only target is the
one exception the form always allowed: with no genre to share, the gate would
make that profile impossible, so the tag arm is measured (one matching tag is
40%). The library mode is additive and uses the same
`SimilarityCalculator`, with per-trait weights replacing the equal-count
denominator. That distinction matters: a weighted target that still divided by
the number of selected traits would report a percentage lower than the evidence
it used.

### `0` is not a rating

AniList writes `score: 0` for an unscored entry. The first builder treated any
non-null score as a rating, so an unscored completed title contributed -0.9 and
could drag a genre toward exclusion. The builder now treats zero as absent and
falls back to the status weight. A POINT_100 score of 8 is also no longer
rescaled to 80, a low score survives a COMPLETED status instead of being
overwritten by its bonus, and recency only boosts positive evidence. Those
cases are pinned in `LibraryTasteProfileTest`.

### The candidate pool has to be broader than the filter

AniList's `genre_in` is an OR. Capping the target to two genres did not make the
slice more precise; it made the third and fourth selected genres invisible to
the ranker, which then measured coverage against traits that were never in the
pool. The plans now send every selected trait. Multiple seasons, years, sources
and countries are still applied locally, because the page arguments are
singular: sending only the first of a multi-select was the same silent drop.

At most three slices are merged, 50 rows each. One failed slice is tolerated
while another answers, even when that answer is empty. Only when every slice
fails is the first failure rethrown; an empty screen with no reason is
indistinguishable from an empty catalogue.

The taste chips stopped being hard filters in this release. In taste mode they
are the target, and copying them into `includeTags` as well meant a candidate
had to share at least one chip tag before the 60/40 score was even computed, so
a 60% genre-only match disappeared. Seed and library mode still fold the chips
in: there they are a narrowing on top of the target.

### The library list is a second query, not a heavier first one

Tags and studios are expensive per entry. Adding them to the shared list query
made every dashboard and Library load pay for fields only library mode reads,
and AniList counts that complexity. `GET_RECOMMENDATION_LIBRARY` is a
dedicated document with the profile fields and no relations, dates or airing
state; the dashboard keeps the lean query. It still walks every chunk of a
large collection.

### Diversity is a reorder, never a new percentage

`diversify` runs only for a library target and only for similarity-led sorts.
It demotes a row that overlaps an already-picked row's genres and tags, by a
share of its own ranking value: a perfect duplicate loses 60%, a distinct row
loses nothing. A flat 0.35 subtraction left a 100% duplicate at 65%, still
above a distinct 60% match, so the pass did nothing on the strong-cluster page
it exists for. The match badge still prints the measured similarity. A
diversity score shown as a match percentage would be a number the app cannot
explain from the traits on the card. `BALANCED` is the same rule: its quality,
popularity and breadth terms decide the order, and the badge remains the
similarity.

### Library failures have two different meanings

In library mode the list *is* the target: signed out, or empty, is an error
with a sentence that says which. In manual modes the list is only an exclusion
pass, so a signed-in fetch failure degrades to no exclusions rather than taking
the whole page down. A profile saved against the retired dataset may still
carry an age rating, a studio, a data provider, a hidden score floor or a
maximum popularity. Those controls are gone, so the repository drops them
rather than leaving an invisible filter that rejects every row: the visible
minimum score remains in settings. The taste profile is keyed by viewer and
`listMutationVersion` for ten minutes. The complete ranking is kept separately
for five minutes for the same viewer and query, so a later page slices it
without re-reading the seed or rebuilding the candidate pool; that also keeps
the page boundary on one stable order. A local status change invalidates both
immediately. A rating changed on another device waits for the window; that is
the trade for not calling AniList on every page.

### What the tests pin

`RecommendationRepositoryTest` drives the local pipeline through a fake
`AniListRepository`: filter vocabulary, blank seed search, seed mapping, local
scoring and adult exclusion, narrowing, offset paging (including reuse of the
first ranking), weighted library targets, existing-library exclusion, cache
invalidation and both library failures.
`RecommendationEngineTest` pins the reference rules plus weighted coverage,
diversity demotion and `BALANCED`. `RecommendationJsonTest` pins the GraphQL
response mapping and its sparse defaults. `LibraryTasteProfileTest` pins the
score/status traps and display casing. CI is the build; no local Android SDK was
used to claim a device run.


## 2.8.4: the trailer is visible from its first frame

The 2.7.3 player was one 767-line file and it treated a hidden WebView as a loading
state. That is the bug: Chromium can run the page's audio before the view has a
displayed surface, and the video plane then has nowhere to attach. The replacement
splits the work by responsibility so no one file can hold the whole failure again.

- `domain/trailer/TrailerResolver.kt` resolves what the source actually sent. It
  accepts a bare id only when the site is YouTube or blank, normalises HTTPS
  `youtu.be`, `watch?v=`, `/embed/`, `/shorts/`, `/live/`, `/v/` and `/e/` links,
  rejects user-info, playlists, non-YouTube hosts and non-HTTPS pages, and requires
  the eleven-character `[A-Za-z0-9_-]` alphabet. Explicit YouTube URLs resolve even
  when the declared site is not YouTube; a query with a duplicate or malformed `v`
  is not guessed at.
- `trailer/TrailerEmbedPage.kt` owns the wrapper document, the four-value snapshot
  protocol and the navigation policy. The iframe is
  `youtube-nocookie.com/embed/<id>` with `playsinline=1`, `rel=0`,
  `modestbranding=1`, `fs=0`, `controls=0`, `autoplay=0`, `mute=0`,
  `enablejsapi=1`, and the app id as `origin` and `widget_referrer`. The page
  is loaded under `NOVA_TRAILER_BASE_URL` so the `Referer` exists, and the origin
  is not a YouTube host, which is what avoids the 152/153 refusals. The page reports
  `anisequel:trailer-ready:<seconds>`, `-state:<code>` and `-error:<code>` as
  console lines; commands go in through `evaluateJavascript`. There is no
  `@JavascriptInterface`.
- `trailer/TrailerWebViewFactory.kt` builds one visible, opaque view: JavaScript
  and DOM storage on; file and content access off; mixed content
  `MIXED_CONTENT_NEVER_ALLOW`; no multiple windows; no camera or microphone;
  default layer; media gesture not required because the app's own transport starts
  playback. It loads only after attach, layout and a non-zero size. A main-frame
  load error or a destroyed renderer becomes a failure signal, never a silent black
  frame and never a process termination.
- `trailer/TrailerPlayerState.kt` is the one reducer: loading, ready, ended and a
  final failure per attempt; playback state, position, duration and mute; a retry
  counter. It also parses the page's signals and snapshot, so a protocol drift fails
  a JVM test instead of a device.
- `trailer/TrailerPlayerController.kt` owns the WebView reference, attempt
  generation, watchdog, polling only while playing, background pause/resume and
  release. A stale callback from a replaced attempt is ignored. Closing pauses the
  page before the exit animation and the dialog's dispose restores the reader's
  orientation.
- `NovaTrailerViewer.kt` and `NovaTrailerControls.kt` draw the stage, loading and
  refusal overlays, timeline and transport. The stage is never faded, clipped or
  given a graphics layer; fullscreen is an in-app 16:9 layout that rotates the
  dialog, restores the original orientation, and keeps `fs=0` so YouTube does not
  open a second fullscreen surface.

The regression tests are source pins because the failures live in what a `WebView`
is given, not in a value a JVM test can read: `TrailerResolverTest`,
`TrailerPlayerStateTest`, `TrailerEmbedPageTest`, `NovaTrailerViewerTest`, and the
animation/typography pins in `AnimationWiringTest` and `CountedCopyTest`.
Nothing here was run on a device in this environment; CI compiles it, and the PR
separates the confirmed causes from the ones that still need a phone.

---

## 2.8.7: the theme player gets a transport, and the trailer keeps its player

Two surfaces, one theme: a dialog is not a destination, so neither Compose nor the
platform stops anything it opens.

### The theme player drives both tracks

`ThemeSongPlaybackStages.kt` now holds the two engines and the one transport.
`ThemeSongVideoStage` is still a framework `VideoView` - it owns the surface
attach/detach dance, and a hand-built `MediaPlayer` plus surface is exactly the
place the audio-over-black failure comes back - but it no longer attaches a
`MediaController`. `ThemeSongAudioStage` is still a `MediaPlayer`, and it is no
longer a single play button. Both poll their player into
`ThemeSongPlaybackState` (`ThemeSongPlayback.kt`) every 400ms and draw
`ThemeSongTransportBar`: elapsed, a draggable track, total, and rewind/play/forward
- the trailer's transport vocabulary, labelled "theme" so a screen reader is not
told the wrong thing is playing.

The state object is a plain class over snapshot state, which is why the ordering
rules are JVM-testable (`ThemeSongTransportTest`): a zero duration is not a prepared
source, a first-frame zero cannot erase a known length, the last quarter second is
"finished" so the button becomes replay, and a seek draft outside the track is
clamped to it.

**The lifecycle rule.** A dialog window can stay `RESUMED` while the app is gone, so
the dialog reads `rememberIsResumed()` (the Activity's lifecycle) and passes
`paused` down. Each stage pauses its own player when the screen goes away and does
not restart it on return: the reader pressed play once, and a theme that resumes by
itself in the background is not something they asked for. A `DisposableEffect(url)`
per stage is what stops the previous session when the track is switched or another
theme opens.

The header now spells out which half of the show is playing (`ThemeSong.kindLabel`:
"Opening 1", "Ending 2") because OP1 is card shorthand, not a sentence.

### Fullscreen moves the trailer's stage instead of rebuilding it

`NovaTrailerViewerContent` used to call `NovaTrailerStage` in both branches - one for
the portrait frame, one for fullscreen. Two call sites are two compositions, so
toggling fullscreen left one and entered the other: `AndroidView` ran its factory
again, a new `WebView` loaded the wrapper, the old one was released, and the trailer
restarted from the beginning. The stage is now one `movableContentOf` that is
invoked in both layouts, so the same composition - the same view, the same page, the
same position - moves into the full-screen frame. `dismissing` is passed as an
argument rather than captured, because the lambda is remembered and a captured flag
would be the value from the frame it was built.

`NovaTrailerViewerTest` counts the call sites: one `NovaTrailerStage(`, invoked
twice.

Not run on a device in this environment. `./gradlew test` is CI's job here; the
theme player's controls, the VideoView surface on a real WebM and the fullscreen
transition are the parts that still need a phone.

---

## 2.8.8: the two players are Dantotsu's, ported

Dantotsu's maintainer gave permission to reuse the code itself, so this release stops
imitating Dantotsu's players and ships them. The mapping was in
`THIRD-PARTY-NOTICES.md` (removed in 2.9.0; it remains in the history before that
commit); what follows is why each piece looks the way it does once it is in this app.

### The trailer's document and bridge

`TrailerBannerHelper` came across whole: the page that builds `YT.Player` itself, the
fill-the-frame CSS (`177.78vh` and `scale(1.12)`, so YouTube's own letterbox never
shows as black bands inside a black surface), `autoplay: 1` with `mute: 1` (a banner
that waits to be unmuted is a frozen poster, and browsers refuse an unmuted autoplay
anyway), `loop: 1` *plus* `playlist: <id>` *plus* the state-0 replay, and the ten
second `setTimeout` that reports a player that never arrived.

The page reports through a `JavascriptInterface` named `TrailerBridge`
(`onReady`, `onStateChanged`, `onError`), which replaces the `console.log` protocol
this app used to parse. That is the shorter path - the page hands over the number it
computed instead of its decimal spelling - and it is what Dantotsu's page already
calls, so the document did not have to be taught a second channel. The interface is
added before the load and removed in `releaseView`, because injected objects only
appear on the next page load and an interface left on a destroyed view is a callable
surface with nothing behind it.

**Two deviations, both load-bearing.** The document is loaded under
`NOVA_TRAILER_ORIGIN`, not Dantotsu's `https://www.youtube-nocookie.com`: that base
URL is this app's recorded error-152 cause (every trailer "unavailable" before a
frame played), and the app origin is what supplies the `Referer` YouTube refuses
embeds without. And `__trailerCmd` grew optional arguments plus a
`__trailerSnapshot` function, because this app's transport seeks and shows a clock
and Dantotsu's banner had play/pause/mute only. `MIXED_CONTENT_ALWAYS_ALLOW` is the
one setting not carried over; everything this page loads is `https`.

The state machine, the error panel and the transport are still this app's, so a
refusal still says *which* refusal it was, and fullscreen still moves the one stage
(`movableContentOf`) instead of building a second WebView.

### The theme song's audio engine

`createThemeMediaPlayer` and its `stopThemeAudio` disposal order came across as
`ThemeSongMediaEngine.kt`: music `AudioAttributes`, prepared/completion/error
listeners, `true` from `onError` so the platform does not add its own dialog on top of
ours, and stop-before-release. The caller's `disposed` flag is Dantotsu's `isAdded`
check - a prepare that outlives the screen releases the player rather than starting
under nothing.

Dantotsu's theme *video* path is the component that could not be reused: it is
`MpvPlayerActivity.launchStandaloneStream`, a second Activity with an mpv engine.
Adding that beside the Compose dialog would be a second player stack in an app that
has no other one, so `ThemeSongVideoStage` (the framework `VideoView`, the surface
that avoids the audio-over-black failure) stays.

### The licence is not silently changed

That code is UPL-1.0, which is GPLv3 plus a public-source rule. Distributing it under
this repository's MIT `LICENSE` would be a violation, so the project has to be
relicensed before this can merge. That is the maintainer's decision, not a side effect
of a port, and `THIRD-PARTY-NOTICES.md` states it rather than making it.

Not run on a device here either: CI compiles it and runs the JVM tests, and the things
that still need a phone are the muted autoplay actually starting, the loop rejoining
seamlessly, `__trailerSnapshot` on a real WebView, and the `.ogg` engine on a stream
that 404s.

### v2.8.7 shipped none of this, so its notes moved

The branch that carried the theme player reached `main` by accident and was reverted
forward. The tag and the release named v2.8.7 point at that revert, so the APK
published as v2.8.7 - build 1059 - is 2.8.6's content: the theme player and the
fullscreen fix are not in it, and its committed `gradle.properties` still says 2.8.6.

Before this landed, `assets/changelog.json` listed the theme work under a 2.8.7 block
and the port under 2.8.8. The in-app What's new card renders only the newest block, so
a reader updating from 2.8.6 would have been shown the port without the feature it was
ported for. The 2.8.7 entries are folded into 2.8.8 and the 2.8.7 block is removed;
v2.8.7 should be deleted from Releases rather than rebuilt, because a rebuild from this
branch would publish an APK whose own `versionName` says 2.8.8 under a v2.8.7 tag.
The ledger now runs 2.8.6 -> 2.8.8, and `VersionBaselineTest` allows that gap: it pins
the position of the newest block, not the absence of numbers.

## 2.8.9: the trailer leaves the app

The in-app trailer player is deleted, not repaired. `NovaTrailerViewer`, its
controls, the wrapper document, the `WebView` factory, the controller and the
reducer are gone; the card and the Extras row hand the video to YouTube, or search
Google when AniList's trailer has no YouTube id. The theme-song player is untouched
- it is a different view with a different failure mode, and it stays.

The reason is the one failure this player could not be made to survive: a
cross-origin video plane inside a native view can report ready, play sound, and never
paint. The branch's last attempt fixed the transform and the ready gate and still
could not prove the picture on a device. A hand-off to the app that owns the decoder
is the honest version of the feature, and it removes the JavaScript-on `WebView` from
the app entirely.

`THIRD-PARTY-NOTICES.md` no longer lists the trailer port. The theme-song
`MediaPlayer` port is unchanged, and so is the licence question it leaves open.

## 2.9.0: the kept colour keeps its second hue

The detail page has always sampled two colours from the artwork - the dominant one
for the seed, and the strongest genuinely different hue for tertiary - but retention
only stored the seed. `AniSequelTheme` therefore rebuilt the app-wide scheme from one
colour, and the poster's second hue survived only inside the sheet. Closing the title
replaced tertiary with Material's blind +60 rotation on Settings, the dashboard and
every other screen. The second hue is now stored beside the retained marker (and
cleared with it by the same provenance rules), passed on the live layer as well, and
`MainActivity` resolves the pair with one precedence so a live seed can never wear a
previous title's accent.

Two smaller things came with it. `MaterialColorSchemes.tonalSpotPair` builds one set
of six palettes and reads both modes out of it; light and dark used to rebuild the
same palettes and re-solve every tone they share. And the info page's neutral
correction - the 14% `NEUTRAL_CORRECTION` - used to be an sRGB `lerp` toward the
standing scheme, which carried a warm cover's neutrals toward the brand's blue and
moved their tone slightly. `NeutralCorrection` scales chroma in HCT instead: tone
(contrast) and hue are exactly the cover's, and fourteen percent of the chroma still
comes off, so the cards stop competing with the artwork without the page losing the
show's colour.

`ThemeSettings` moved to its own file in the same change. The appearance snapshot is
the contract the UI reads; keeping it nested in the DataStore repository made that
file carry both the contract and the plumbing, and the retention work pushed it past
the size ceiling.

### Housekeeping

`TO-DO.md`, `IMPROVEMENTS-NEEDS-TO-BE-DONE.md` and `THIRD-PARTY-NOTICES.md` are gone
from the tree. The last one was the record of the Dantotsu ports described in 2.8.8;
the ported code and its in-file attribution are unchanged, and removing the file does
not answer the licence question that section leaves open. `LICENSE` stays: it is the
project's MIT grant, and the notice was the file that named the conflict.

## 2.9.1: Next Up is one engine behind two Planning lists

Next Up is a deck, a random picker and three local collections over the reader's own
Planning list. The feature is deliberately one implementation: `domain/discovery`
owns the media model, filters, relaxation, picker and document; `NextUpViewModel`
owns the two pools and every transition; the Compose screens in
`ui/screens/nextup` are shared. `DiscoveryAdapter` is the only seam that knows anime
from manga - its `facts` choose the card's metadata and its `filterSpecs` choose the
rules. A third media type would add an adapter, not a second deck.

### The planning read is its own query

The existing list query is the hottest request in the app and omits the synopsis and
tags the cards and filters need. `GET_NEXT_UP_PLANNING` asks AniList for
`status: PLANNING` at the server and walks `Page.mediaList` by `hasNextPage`, 50 at a
time. A page failure fails the whole read; a shortened pool would look like the
reader had deleted the tail of their list. The completed walk is held in memory only
because the payload is too large for `SnapshotStore`'s cap, and every account mutation
clears it with the list caches.

### Ids collide, so type is part of identity

AniList media id 1 is both an anime and a manga. `DiscoveryKey` carries
`DiscoveryMediaType`, every entry stores it, and the DataStore has one document per
account *and* type. `NextUpDocument.sanitizedFor` runs on load as a second wall, so a
copied preference file cannot put a manga id into the anime queue.

### Decisions are local, and undo is a whole snapshot

A swipe never edits AniList. `NextUpDocument.withDecision` removes the key from every
collection before adding it to one, so moving a title cannot leave a duplicate.
Undo stores the whole collections-and-picker slice, not the one entry, because queue
order is meaningful: restoring only the moved key would append it at the wrong place.
Manual moves, reorders, resets and restore-to-pool clear the undo record, because a
later undo would otherwise reverse an edit the reader did not ask it to reverse.

### Filters explain an empty deck

`DiscoveryFilterState.match` records missing numeric facts separately from failures;
an unrated title is not a title that scored zero. `FilterRelaxation.suggest` evaluates
concrete candidate states against the real pool and returns the count each would
restore, and only the reader's tap applies one. Missing values are included only
through the explicit `includeUnknown` switch. A filter change never mutates a
collection: entries keep their decisions when they stop passing the filters.

Not run on a device here: CI compiles it and the JVM tests cover the engine, storage
and ViewModel, but the drag feel, the exit animation and the sheet's two-thumb sliders
still need a phone.

## 2.9.2: Next Up's filters reach the calendar, and the deck stops hiding itself

The 2.9.1 engine was sound but its filter vocabulary was incomplete and several
Lifecycle edges leaked into what the reader saw. This pass closes those edges. The
five new rules are still `DiscoveryFilterSpec` instances in the adapters, so the
sheet, summary, relaxation and tests learn them from the same declaration.

### Dates are exact or unknown

`START_DATE` and `END_DATE` are `DateFilterSpec`s over complete calendar dates,
stored as epoch-day integers in the existing `ranges` map. AniList dates are fuzzy:
a title may have a year, or a month and year. Those are reported as unknown and can
be included through the existing missing-data switch; they are never promoted to
the first of the month. `POPULARITY` is a separate audience range because a score
is a verdict and a popularity count is reach. `EXCLUDED_GENRE` and `EXCLUDED_TAG`
are choice specs with `excludes = true`, so the shared evaluator can veto values
without a fourth branch for every negative rule.

The active specs are selected once per pool in `matching`, not once per title, and
`NextUpUiState` now caches its derived pool, eligible list, key map and deck order
per immutable state instance. The filter sheet counts drafts on `Dispatchers.Default`
and gives ranges wider than 500 values a continuous slider; Material's tick array
for a popularity span could otherwise be millions of entries.

### The card is one control

The synopsis is always three lines under an About label, followed by a Full info
footer. The old nested More control was inside the card's own click target, so one
tap meant two things, and expanding nine lines could push the deck's action row off
a small screen. The whole card now opens the shared sheet and merges its semantics.
The two background stack cards are poster-only: full cards behind the top one were
composing unseen titles and two empty click targets. The swiped-away card is a
non-interactive preview, and the swipe stamps are removed from semantics.

### Decisions survive the edges

The notice now carries its media type; switching tabs hides it, so Undo cannot
reverse the other list while describing this one. Type taps made while restore is
suspended win over the remembered type. The local collections are drawn under a
failed Planning read instead of being replaced by the error panel. The planning
source exposes its repository mutation counter, so a detail-sheet write refreshes
the loaded deck; a forced refresh requested during a load waits for it instead of
being dropped. Persistence starts undispatched under `NonCancellable`, and the JSON
encoding runs on `Dispatchers.Default`.

An empty picker no longer offers a pick that must return empty: it offers filter
relaxation, or the collections where its titles went. Cache epoch checks and cache
writes now share one lock, so a Planning write cannot be undone by a fetch that
started before it.

## 2.9.3: collection rows use a key Android can save

Opening Saved, Next Queue or Not Interested with at least one row crashed before
the list drew:

    java.lang.IllegalArgumentException: Type of the key
    DiscoveryKey(mediaType=ANIME, mediaId=151806) is not supported.

`LazyColumn` validates every item key when it saves scroll state, and on Android
only types a `Bundle` can hold are accepted. `DiscoveryKey` is a domain data
class on purpose - keeping it free of Android imports means manga and anime ids
cannot collide without dragging `Parcelable` into the engine - so passing the key
itself to `items(key = ...)` could never be provider-safe.

The list now passes `DiscoveryKey.saveableKey`, the namespaced string
`ANIME_151806`. It is still unique across the two AniList namespaces, and it is
the same identity the rest of the collection logic uses. The regression test pins
the string and the anime/manga distinction, because a plain id would collide and
a data class would crash again.

## 2.9.6: a sheet that is dismissed must first be allowed to leave

Modal bottom sheets in this app sit behind a boolean in their host
(`if (filterOpen) { … }`). A swipe or a scrim tap animated out correctly, because
Material moves the sheet state to `Hidden` before it fires `onDismissRequest`.
Every *programmatic* close did not: Apply on the filter sheets, the dashboard
filter sheet's close glyph, Back on the person sheet, and a successful activity
post all flipped the boolean (or nulled the store) and unmounted the sheet window
on that frame. The exit was a cut, in an app whose every other surface springs.

`rememberSheetDismissal` in `FullHeightSheetState.kt` is the funnel those closes
now go through: it hides the sheet, then reports the dismissal the boolean was
waiting on. Two details matter and both are pinned. The in-flight guard makes a
double tap on Apply a no-op instead of a second hide, and it resets *before* the
callback runs — left set, it would still be set when the same host reopened the
sheet later and would refuse to close it. And the already-`Hidden` check is what
lets one callback serve both the button and `onDismissRequest`: on the swipe path
Material has finished the exit by the time it asks, so there is nothing to replay.

The activity composer needed the host-side version of the same shape. Success
clears the store, and the host used to return on that null; it now keeps the last
composer state mounted (`shown`) until the hide has run, then unmounts. The sync
write that keeps `shown` current is the previous-value pattern and converges
before draw, so the field being typed into never draws a frame behind the draft.

A second pass over the rest of the sheet catalogue found the same cut in five
more places, and they all funnel the same way now: the comment composer's
Cancel, the message sheet's close glyph, and the tier export sheet's return
from a share or a save. The two tier hand-offs were worse than a cut. Picking
a title in the search sheet closed search and opened the place sheet in the
same state write, so the board flashed for a frame with neither sheet on it;
a tier choice (or a removal) applied the move and cleared the placing id
together, so the place sheet vanished on the tap instead of settling. Both
now hide first and report after, with the pending pick/action held in the
sheet until the exit lands. The place sheet also gained its own
`rememberFullHeightSheetState()` — it had relied on the default state, which
was enough while only swipes closed it, because swipes animate themselves.

Two smaller findings from the same audit, both one-liners with tests:

- `LocalEmphasisColors` was a `staticCompositionLocalOf` provided from
  `remember(animatedColorScheme)` — a value that changes on every frame of a
  theme cross-fade, published in the one form that recomposes the provider's
  entire content when it changes. One light-to-dark switch rebuilt the whole app
  per frame for the length of the spring to move some caption colours. It is a
  dynamic local now, like `LocalMainBarLift` already was for the same reason.
- Next Up's hero counts animated on `FastSpatialInt`. A spatial spring overshoots
  on Chill, Floaty and Dreamy, so the numbers at the top of the page drew values
  that were never true (14 on the way to 12) and came back. They use
  `FastEffectsInt` now, the token the shared counter already uses for exactly
  this reason.

The inbox rows carried the last unconditional entrance stagger in the app:
`delay(index * 26L)` per row, with no regard for the motion style. A reader on
Instant — the setting that promises no decorative movement anywhere — still
watched the list cascade in. The stagger now stands down under Instant,
joining the joke typewriter, the icon carousel and the empty-state orb behind
the same gate.

And the sign-in page's demo button was the one plain hop in the app still using a
raw `navigate`: a second tap while the demo dashboard travelled in pushed a
second copy of it. It goes through `navigateSingle` now, stacks on login exactly
as before, and just cannot stack on itself.

Not run on a device in this environment; `./gradlew test` is CI's job here. The
sheet exits, the composer's post-success close and the theme fade are the parts
that still want a phone.

## 2.9.7: pull to refresh wears the reader's figure

Refresh had exactly one drawing everywhere - Material's stock indicator -
because all four `PullToRefreshBox` sites drew it themselves. There was
nowhere for a personalization choice to land that a fifth screen could not
miss, so the gesture now goes through one wrapper,
`AniSequelPullToRefreshBox`, and only the drawing inside it is custom. The
gesture, threshold, nested scrolling and settle are still Material's -
reimplementing them for a figure would have been a second refresh system
beside the real one.

The figure itself is `RefreshAnimationRenderer`, a Canvas that reads pull
progress and the refreshing phase in the draw pass (behind lambdas, the way
`WavyProgressBar` takes its progress), so a pull costs a redraw of a 36dp
figure and nothing else. Its spin is two composables chosen at one level -
animated and static - because an infinite transition cannot be started
conditionally, and the static branch is again the whole composition while
the app is backgrounded or the motion style is Instant. The shapes are the
empty orb's own pair for Morph, and Burst/Cookie4/Flower silhouettes drawn
through the same `writeSilhouette` the orb uses; the Cat, Dog and Ball are
original 14-cell pixel grids, so no bitmap asset exists for a density
bucket to crush and nothing is borrowed from any franchise. The pixel
figures' happy-eyes blink rides the refreshing phase rather than a second
clock.

Persistence follows `MotionStyle` exactly: a `RefreshAnimationStyle` in
`domain/ui`, stored by name in the theme preferences, read into
`ThemeSettings` and published once at the root as a dynamic
`LocalRefreshAnimationStyle`. Unknown or absent values fall back to Morph,
which is the silhouette the loading indicator already speaks. The profile's
background-refresh bar draws the same figure at pinned progress, so the
choice covers refreshes that have no finger behind them too. Settings >
Interface > Pull to refresh previews the chosen figure through the real
lifecycle (pull, refresh, settle, one-shot and replayable) with the
renderer itself, so the preview cannot promise a drawing the pill does not
make.

The icon audit that rode along found the system already centralized -
vendored Material vectors behind `AppVectorIcons`, no emoji, no drawables -
and two real inconsistencies: seven bare `CircularProgressIndicator`s
(inbox thread pages, a markdown image placeholder, the recommendation
shelf) turning ungated beside the expressive loader everywhere else, now
converted (with the markdown test updated to pin the gated glyph at the
same size); and the title hero's back button and actions capsule wearing
different glass (0.44/0.18/6dp against 0.42/0.16/8dp), now one treatment.
No icon was replaced for novelty's sake: engagement hearts, the nav bar
and the vendored set already shared springs, sizes and meanings.

Not run on a device in this environment; `./gradlew test` is CI's job
here. The pull feel on a real list - how the figures sit at the pill's edge and
read at 36dp - is the part that still wants a phone.

### Theme songs, rebuilt (same 2.9.7)

The theme-song feature kept a flat card model: the mapper took the first
playable video any version offered and threw the rest away, so a mid-season
opening change was invisible and the first cut played forever under the
theme's name; insert songs were dropped by the type filter; and a GraphQL
`errors` answer (HTTP 200, null data) parsed as a successful empty list,
which the cache then stored — a schema break read exactly like "no themes
listed". The model is now the service's hierarchy — theme, version
(episode range, notes, spoiler/NSFW), video source (resolution, size,
creditless/NC, overlap, Blu-ray, subbed, lyrics, uncen), and the audio
track attached to each video — with the preferred-source rule (creditless,
then non-overlapping, then resolution, then id) as one pure function the
tests pin. Insert songs are kept; unknown types are still dropped.

Caching moved from a memory-only LRU to the house disk tier
(`SnapshotStore`, the store every other snapshot uses) in front of the
same LRU. The app has no Room database and that absence is a recorded,
build-guarded decision, so the seven-day window lives in the same JSON
snapshots as profiles and lists; there is no migration because the old
cache never reached disk. Empty answers share the seven-day window —
they were previously re-asked every ten minutes, which is most of the
traffic a volunteer service receives from this app. Failures are still
never stored; a failed refresh over a cached answer keeps the answer and
flags it. Simultaneous loads for one title share one in-flight request,
HTTP 429/5xx and connection failures retry twice honouring `Retry-After`
(capped), and GraphQL errors with no matching candidate throw instead of
reading as empty.

Presentation gained the two depths the rail lacked: a theme detail sheet
(version picker, parsed episode coverage with open-ended ranges left open,
source radio list, audio-only switch only when the chosen video has a
track, explicit Play) and a browsing sheet grouped by kind with
All/Openings/Endings/Inserts filters. Both are full-height sheets in the
person-profile pattern rather than NavHost routes, because the title page
itself is a hosted sheet, not a destination — threading the nav controller
through the detail host to push a route would fight that architecture.
The player dialog is unchanged in behaviour; it now takes a
`ThemePlaybackSelection` (version + source resolved by the detail) instead
of the flat card, so its codec probe, fallback and transport were not
rebuilt. Background audio remains what it was — foreground in the player
dialog, stopped on close: the app has no media-session service, and
growing one is a separate feature, not a rebuild of this one.

Not run on a device in this environment; `./gradlew test` is CI's job
here. The detail sheet's version/source switching against live AnimeThemes
data and the coverage bar on a long-running show are the parts that still
want a phone.

### Poster studio: episode headline, synopsis length, spacing fine-tune (same 2.9.7)

The episode count moved out of the metadata run into a measured row beside
the score (`drawPosterScoreRow` in `PosterBlocks.kt`), with its own ink
choice (`PosterEpisodeAccent`) and a decorative-only effect behind the type
(`PosterEpisodeEffect`: swatch, outline, glow — always behind fully drawn
type, so legibility never depends on the effect). The count is excluded
from the meta run when headlined, and Banner is the deliberate exception:
it keeps the count in its facts rail, so it draws the score alone
(`PosterColumn.score`) rather than printing the number twice. Banner moved
to `PosterBannerLayout.kt`, taking Editorial's old file back under the
size ceiling.

Three bugs rode along in the first cut of this work and were fixed before
it shipped anywhere: `PosterColumn.score` had been renamed to `scoreRow`
while Banner still called it (and `PosterEpisodeEffect` was used without
an import); the synopsis editor passed `modifier` twice; and the layouts
read `content.requestLength`, which did not exist — the length choice now
lives on `PosterContent`, wired from the edits in `resolvePosterContent`.

Length itself is a request the layout answers within its room: Fit clips
to two-thirds of the layout cap, Show more takes the cap, and Everything
is allowed past it (the three previously resolved to two distinct counts,
so the third chip changed nothing). Synopsis drawing also gained a hard
floor — the measured text is shrunk to the room above the blocks below it
instead of trusting the line estimate — and the same floor pattern was
applied where the estimate-only approach had the same failure: Spotlight's
kicker anchor, Editorial's left column (custom lines now leave the genre
chips their room), and Banner's rail (fact values are one line, as the rail
is designed, instead of wrapping into the synopsis).

Spacing's fine-tune slider multiplies the density starting points in
`PosterFrame.spacing`, the one place margins and gaps are read from, so
the slider can no longer move one twice as far as the other.

## 3.0.3: the kept colour, the wiggly bars, honest rankings, your logo, your GIF

### The poster's colour is an average now, not a speck

The retained-colour seed used to come from whichever sampled block the
quantizer happened to land on, so one bright speck in an otherwise dark
cover could name the whole page's colour, and a gradient's second hue
lost to a single vivid pixel. The seed and the accent now come from
cluster centroids (`CoverColorQuantizer`), candidate accents are scored
against the neighbourhood they actually cover, and the primary's chroma
is capped at 64 so neon covers stay rich instead of garish. Tinted
surfaces kept sitting at one flat strength for every title because their
chroma had only a `/8` divisor against a cap of 16; it is `/4` now, inside
the same documented bound.

Around that change sit the guards it needed: HCT and accent results are
cached (the quantizer ran on scroll frames before), the scheme
resolution in `Theme.kt` is `remember`ed over its real inputs, the
detail palette effect keys on `posterColor` and `betterPosters` as well
as the URL it already keyed on, malformed stored hex is dropped at the
preference boundary (`ArgbHex.normalize(...) ?: return`, null-safe reads
for the anime-theme and canvas layers) instead of being handed to the
palette builder, and the retained-colour revert timer only clears the
layer it scheduled, so a newer apply is never reverted by an older
timer. `CoverColorQuantizerTest`, `CoverColorsTest` and
`MaterialColorSchemeTest` pin the new arithmetic; the translucent/opaque
tie-break still keys on raw ARGB, deliberately, because an existing test
pins that behaviour.

### Storage wears the worm, and the list-refresh slider answers the thumb

`DeviceManagementCard` and every row of `App files & cache`
(`AppStorageCard`) draw `WavyProgressBar` instead of flat lines, each in
its kind's colour (kept, cache, temporary). Fractions are animated
toward their settled values with the shared `FastSpatial` spring, and
the cover-cache worm turns the error colour at a completely full cache,
which is the one state a flat bar could not say quickly. The
list-refresh slider (`WavyTrackSlider`) keeps its travelling wave and
its rest guard (`if (!engaged && phase.value <= 0f) return`), and gains
the press answer: the thumb springs larger while held and pops on each
interval stop crossed, kicking the wave taller for a beat.

### Rankings say what they are ranked in

AniList returns up to six `MediaRank` values per title - RATED and
POPULAR, each all-time, for the year, and for the season - and its
`context` string is identical for the year and season scopes, so the
info page could show two identical "highest rated" pills with no year
or season on either, and taking the provider's first four silently
dropped the season ones (a season rank is always at least as good as
the year rank numerically, so nothing impressive is lost by the pill
cap, but the order must be ours, not theirs). The detail query now asks
for `format`; `MediaRanking` carries it; `displayRankings` drops null
ranks, dedupes by type/year/season/allTime and orders all-time RATED,
then POPULAR, then season, then year; `scopedContext` appends the scope
the context omits ("Spring 2013", "2013", "all time"); and `rankLabel`
builds the pill text both the rankings section and the stats drawer
draw. `RankingDisplayTest` pins the shapes AniList actually returned
when checked live (titles 21, 16498 and 113415).

### The logo is yours, and it cannot brick the app

Settings > Look & layout > App logo picks any still image, crops it
with drag and pinch inside a circle or square guide, and saves a 512px
PNG. A real launcher icon cannot be replaced at runtime - the compiled,
signed `ic_launcher*` set is fixed - so the feature is the in-app logo
everywhere it is drawn (`AppLogo`, with the default foreground as the
fallback at every layer) plus a pinned home-screen shortcut
(`CustomLogoShortcut`, via `ShortcutManager.requestPinShortcut`).
Android keeps the original icon next to the shortcut; some launchers
let the reader hide it, and the page says so. GIFs are turned away with
a message: launchers only ever draw a static bitmap for a shortcut
icon, so an animated logo would silently freeze anyway.

Safety is the design, not a fallback bolted on: picks are byte-capped
(32 MB) and decode-sampled to at most 2048px with EXIF rotation applied
and out-of-memory caught; saves write a temp file and rename it over
the old one; crop maths is pure (`LogoCropMath`: cover scale and
translation clamping, pinned by `LogoCropMathTest`); and any failure
leaves the previous logo - or the default - exactly as it was. Shown in
About's build card as well, so the logo is visible somewhere on the
same page that offers to change it.

### Pull to refresh can wear your GIF, inside the pill, at your size

Settings > Interface > Pull to refresh gains a My GIF figure
(`RefreshAnimationStyle.CUSTOM_GIF`, stored `custom_gif`). One GIF of
your own (`CustomRefreshGifStore.importGif`: GIF magic bytes verified -
a still or a mislabelled file is refused with a message - at most
20 MB and 2048px a side, copied capped into app storage and moved into
place atomically, so a bad pick changes nothing) or a bundled one.
Bundled GIFs are assets: `app/src/main/assets/pull_refresh_gifs/` ships
with the app, and the `gif -for pull to refresh customs/` folder at the
repository root is added as an assets source set when it exists (the
`isDirectory` guard in `app/build.gradle.kts` keeps a fresh clone
configuring without it). Dropping a GIF in either place is all it
takes; the settings page lists them, copies the chosen one to cache on
first use, and labels chips from filenames.

The figure never escapes the existing pill: the renderer draws it with
Coil (the app already registers `coil-gif`'s decoder) at
`ContentScale.Fit` inside the same 36dp figure every other style uses,
so the pill's size and the list's layout cannot move. Scale is the
reader's, clamped to 40%-100% of the pill (`RefreshGifScale`, default
90%), applied with the pull ease in the draw phase, and the settings
stage previews the draft size while the slider moves; the bound slider
(`rememberBoundSliderState`, per AGENTS.md section 3) persists on
finish. Every failure path draws the still morph instead: no selection,
Instant motion, a backgrounded screen, a missing file, or a decode
error. `RefreshGifSelectionTest` pins the storage encoding
(`imported`, `asset:<name>`), unknown values decoding to no selection,
and the scale clamp; `RefreshAnimationWiringTest` pins that the pick
reaches every indicator through the one store/prefs path, and
`RefreshAnimationStyleTest` pins the eight figures.

The first preview only showed Morph underneath while Coil resolved a GIF, then
silently kept Morph if file resolution or decoding failed. That made a valid
fallback indistinguishable from a broken selection, and there was no action to
retry without changing the pick. The preview now reports loading, ready, paused
and failed states, and retries the same selection; it waits until the stage is
visible before starting and pauses its GIF while off screen. Bundled assets used
one shared `.part` path, so two indicators resolving the same asset could rename
the other's in-progress copy. Each copy now gets a private temporary sibling,
and cancelled resolution propagates instead of being reported as a missing GIF.
The sample uses a marked, fictional feed and the same indicator composable, so
the reader can see both the list context and the live pull without mistaking it
for account data.

The four Material figures still use the expressive library's actual silhouettes,
but at 36dp their flat fills blurred together: Sunny read as a generic burst,
Cookie as three dots, and Flower had no clear center. A thin surface edge now
defines each shape, while the sun gets a face, Cookie gets short sprinkles that
stay attached as it rocks, Flower gets a breathing jewel, and Morph gets a soft
glint. These marks use theme roles and the same pull/refresh clock as the body,
so the silhouettes stay recognizable in either theme without adding another
animation loop.

### Diagnostics: main's session capture stays; this release feeds it

The session capture this work adds to - frame health, dropped frames,
main-thread stalls, memory pressure, StrictMode violations, folded into
the crash report after the stack - already landed on main in 2.9.9
"Richer diagnostics" and was refactored there for the complexity gate.
Porting a second, parallel implementation over it would have regressed
those fixes, so this release keeps main's `JankStats`,
`DiagnosticsSession`, `CrashReports` and diagnostics card as they are
and adds the one entry point they lacked: `DiagnosticsSession.recordWarning`,
a no-op while the switch is off, so refused AniList cover/preview
batches, refused notification pages and failed notification viewer
lookups land in the same on-device log, timed like the frame warnings.
`CrashReportsTest` gains the two pins that behaviour needs: session
sections ride after the stack without stealing the headline (the first
line after the header blank is how the headline is found), and clearing
reports removes the session file beside the crash.

### The crash notice, and a warning-free build

`CrashReports.install` writes a file the dying process cannot announce,
so until 3.0.3 a crash was silent until the reader went looking in
Settings. The next launch now says what crashed instantly:
`CrashNoticeDialog` reads the stored report off the main thread at the
root `Box` (outside the launch gate, on purpose - it answers before any
restored-settings wait ends) and shows the headline exception line with
the regulation said plainly underneath - stored on this device only,
nothing sent anywhere unless the reader copies it themselves, and never
watched content or account details - with **Copy report** (the same
`copyToClipboard` the diagnostics card uses) and **Delete report**
(`CrashReports.clear`, both files) as the only actions. Dismissing any
other way closes it for that launch only; the file, and the notice's
return next launch, stay intact.

The same re-read made the build CLI-clean. Every `w:` line and Gradle
warning is gone: the deprecated `assets.srcDir` became AGP 9.4's
`assets.directories` set, the deliberately-disabled R8 configuration
analyzer got AGP's own `android.sync.suppressAgpWarnings` for its one
sync warning, the deprecated `TRIM_MEMORY_*` constants keep a targeted
`@Suppress("DEPRECATION")` because their names are the report's
vocabulary and the system still sends the values, `onLowMemory` is
marked `@Deprecated` (the compiler's suggestion; `@Suppress` did not
silence the override diagnostic, and the stubbed android.jar makes the
member abstract so the override must exist), and the remaining
unnecessary-safe-call / `!!` warnings were fixed at exactly the flagged
sites - including one pair of `!!` that looked unnecessary but was
load-bearing as a smart-cast for the lines below it. Two unused imports
in the logo page went with them. The final CI log contains zero
compiler and zero Gradle warnings.

The GIF fallbacks are pinned the same way: the decision is a pure
`shouldPlayCustomGif(selection, resumed, instantMotion)` in
`domain/ui` (no selection, backgrounded, and Instant motion each fall
back to the still morph), matrix-tested in `RefreshGifSelectionTest`
alongside `bundledGifLabel` and the extracted `hasGifHeader` signature
check (GIF87a/GIF89a pass; a renamed PNG, a text file and a truncated
header are refused before any bitmap decode). The repo-root
drop-zone folder for bundled GIFs is gitignored after two personal
GIFs were swept into the PR branch by a broad add - local builds still
bundle whatever is dropped there.

Two bundled figures ship in the same release: **Wagri** and **Rintaro**
(512x512 GIFs in `assets/pull_refresh_gifs/`, picked from the Bundled
GIFs chips; the repo-root drop-zone folder the source set reads is a
local convenience only and is gitignored). The re-read that added them
also fixed four real bugs: bundled-asset copies are no longer served
stale from `cacheDir` forever after an app update replaces the asset
(they re-copy via a `.part` sibling renamed into place atomically); the
renderer's failure state is keyed by the resolved file, not only the
selection, so a replaced file retries instead of morphing forever;
the imported GIF is selectable again after a bundled chip was picked
(the **My GIF** chip - without it the saved import was stranded);
and resetting the logo now re-pins the home-screen shortcut to the
default picture instead of leaving the removed custom one behind.

A later re-read (device in hand) found two more: the About screen kept
showing the default logo after a custom one was saved, because
`AppLogo`'s load effect was keyed only on its refresh key and the
About composition sat retained in the back stack under the editor -
it now also reloads on resume; and the pull-to-refresh preview's
one-shot play had already run unseen by the time a reader scrolled to
it, while tapping the already-selected style was a no-op, so the
first tap appeared to do nothing - every chip tap now replays the
stage, the stage's top padding finally exceeds the pill's 28dp parked
travel (at 14dp the arriving pill drew over the stage edge), and the
style chips sit grouped on their own tonal surface. The logo screen
also now says the honest limit out loud: Android gives an app no API
to redraw its own launcher icon, so the custom picture changes every
in-app logo and reaches the home screen only via the (kept) shortcut.

### Tier lists export dressed; the tray floats and folds

The tier export used to be one hard-coded dark palette drawn at three
resolutions, and the sheet around it offered only size and heading. It now
has the poster studio's choice, in the domain where both exporters read it
(`TierExportStyle`): six papers whose default is byte-for-byte the old
palette (an offer, not a restyle), ten background swatches whose inks
re-derive from the picked paper via `tierLabelInk` rather than inheriting
the theme's white-on-cream, and row-colour presets applied by position
(`YOURS` is the identity; the preset lists cycle). One `planTierExport`
now resolves style, dressed tiers and palette for both renderers, so PNG
and SVG cannot disagree about what was picked. The sheet previews the
dress from that same resolved palette - the preview is the export's own
arithmetic, not a second opinion of it.

SVG was always writable (`TierListSvg` predates its caller) but nothing
called it, and its posters arrived as `data:` URIs the caller had to
assemble. `TierListSvgExporter` now does that sequentially - one poster
at a time, JPEG 82 at twice tile size capped at 512px, bitmap recycled -
because the assembled strings are the file (tens of megabytes of base64
for a few hundred titles) and the PNG path's parallel batches beside them
would hold decoded bitmaps next to strings already kept. Sequential is
slower and is the point. SVG saves to `Download/AniSequel` (a document,
not a photograph; gallery providers hide non-raster rows) through the
text twin of the image saver, pending-row cleanup included, and shares
through the same `exports/` FileProvider directory. The quality picker
leaves the sheet for SVG: resolution means nothing to a vector.

The tray was a shelf welded to the bottom edge, its height a constant sum
three places had to agree on. It is a floating card now - inset 12dp,
rounded, hairline border, handle pill drawn over the header row, edge
fades where the row runs under the card - and the height sum the board
resolves drops against is *measured* from the wrapper (`onGloballyPositioned`
outside the padding) instead of re-derived: a constant sum is exactly
what drifted when the float gap arrived (drops landing in the strip the
card covers). Collapse is the same measurement's other half - the tray
animates to its header height, the occlusion follows, and the controls'
lift settles at the collapsed fraction, because the lift, the inset and
the occlusion all start from the one measured wrapper. The header keeps
its old job as the browse target when open; the chevron is the fold, and
collapse hides the browse pill because a collapsed tray's only command is
to open. Edge auto-scroll while dragging reuses the board's frame-paced
step (`tierAutoScrollDeltaPx`) and reads the pointer through lambdas -
motion state read in composition is the layout loop the draw-phase rule
exists to avoid. The drag finally ticks at slot seams, not just row
seams (keyed on the whole drop answer), and a committing release answers
the pickup's `LongPress` with `GestureEnd` from both the tray and the
board - a drag that begins ticked and ends silent reads as unfinished.

### The poster studio's bottom belongs to the dialog, and its layouts measure before they draw

The minimized studio put its status line and Customize toggle at the foot
of an edge-to-edge dialog - under a 48dp three-button navigation bar,
where neither could be read nor tapped. The panel used to own the inset
(taking it out of its own height), which covered only the panel-open
state; the minimized state, the one a reader is in while looking at the
poster, had nothing. The dialog now owns the inset once - a spacer at
the column's foot, below the panel open and below the status line
minimized - and hands the panel a budget already net of the inset, the
fixed chrome (top bar, load line, status line) and the preview's floor.
The floor is a share of the usable height (22%), not a fixed 160dp: on a
short window (split screen, a minimized window) a fixed floor plus the
panel's share cap summed past the window, and the panel's foot and
scroll area were carried off the bottom. A share degrades by shrinking
the poster, never by pushing controls off a screen they cannot return
from. `PosterStudioLayoutTest` re-pins the mechanism where it lives now.

The same re-read found the drawing layouts sizing their picture first
and letting the copy fall where it fell. Stack took its art band, then
drew a headline that on a landscape page (608 units) needs more than the
page: score and credits ran past the bottom edge and were clipped by the
bitmap. Split's full-height column had no floor at all above the
synopsis. Spotlight's anchor was a floor for the kicker but no ceiling:
a two-line landscape title put the score's label through the bottom
margin. Editorial drew its plate and its score/credits, then shifted the
whole right column up by the overflow - printing the score *over the
picture*, the column having no background. Banner capped its band at
62% of the height, so when the headline needed more, the
bottom-anchored title was drawn above the top of the poster.

All five now measure first, through one pair of helpers
(`probeHeight` / `fittingTitleLines` in `PosterLayouts.kt`, built on the
draw-and-rewind `estimate` Banner and Editorial already used): the
headline block is probed at each candidate title line count, the title
gives up lines before anything leaves the page, and the picture takes
only the height the measured copy leaves - in Editorial's case probed
from the score row and credits themselves, in Banner's by lowering the
line count while the headroom exceeds a ceiling derived from what the
copy area below the band actually needs (a one-line headline may exceed
it; the synopsis floors to zero lines instead of the title leaving the
page). The priority is deliberate and stated once: words are the poster,
the picture is decoration, a one-line title is the floor.

The controls got the matching pass. `ChipRow` wrapped nothing: four
equal-weight chips squeezed labels like "Cover accent" into wrapped
ragged chips, so rows of more than three now wrap two to a row (odd rows
keep their widths with a weighted spacer). The synopsis editor set its
recognised-note chips and the sentence in one row, squeezing the
sentence to the leftover width and ellipsising it at three lines - the
reader could not read the note they were asked to hide; chips now stack
above the sentence at full width. Theme cards showed three colour dots;
they now draw a miniature of the poster each theme produces (where the
accent lands, where the ink goes), because placement, not hex values,
is the choice being made - and theme/layout card rows are
intrinsic-height with fill-max-height cards, ending the ragged
unequal heights their different blurb wraps produced. Chip flows
(element, genre, shape groups) breathe at 8dp vertically instead of 4dp.

### Profile counts open a list, banners bend, and shelf rows stick

Three profile/settings repairs rode along in 3.0.4.

**The count tiles are doors.** The Anime/Manga tiles in the profile header
counted lists they could not open - the reader had to know the List tab
(capsule, last, somebody else's profile only) or the bar's Library page
(own profile) and tap the right one. The tiles now answer their own tap:
borrowed profiles switch to the List tab scoped to the tapped half, the
reader's own profile hops to the bar's Library page scoped by writing the
type first (the dashboard shortcut's write-then-switch, in
`AppNavigation.openLibraryAtType`, shared by both profile graphs). The
type crosses the tab switch in `ProfileTabsContent.forcedListType` -
hoisted there because the tap composes on Home and the answer on List,
and anything remembered inside either tab dies in the `AnimatedContent`
between them. `ProfileLibraryTab` takes it as `forcedType`: honoured in
the initializer, so a Manga tap never flashes the borrowed ANIME default,
and in an effect mirroring the stored-type adoption (scroll reset,
choice made) for the already-composed case. The demo's tiles stay inert -
no list to open, no tappable-looking tile to lie with. Pinned by
`ProfileCountTilesTest`.

**Adapt bends instead of breaking.** Banner sizing has now been wrong
twice: hard ratio/height clamps (the ordinary 4:1 banner floored to 200dp
everywhere - a fixed height in disguise) and then no clamps at all (90dp
slivers, 2,560dp towers). `ProfileBannerSizing` now softens twice, in log
space: the picture's ratio is compressed past the 3:1 and 4:5 knees
(excess x0.22), and the resulting height is compressed past 0.34x/1.15x of
the drawn width (excess x0.30). Inside both knees the answer is the
picture's own height to the dp; outside, order is kept (6:1 still draws
wider than 4:1) with no cliff at the knee (the compression multiplies only
the excess, which is zero there). Bounds are fractions of the width, not
dp: an absolute window made the phone's banner a tower and the tablet's
a postage stamp. The presets stay exact - a reader who picks Square
picked a square. `ProfileBannerShapeTest` was re-pinned from the exact
sliver/tower values to inside-the-knees exactness plus bounded, ordered,
continuous behaviour outside them.

**Shelf rows are keyed on the shelf.** Dragging a Nova home shelf in
Settings scrolled the page instead of moving the row. The rows sat in a
plain `Column` keyed by position, so a swap handed the dragged row's slot
to a different section - and its `pointerInput(section, ...)` restarted
mid-gesture, missing the pointer stream it was following. The drag died
("doesn't stick"), and with no detector consuming, the page's own vertical
scroll took the finger ("always scrolls the UI"). `key(section.storageValue)`
makes the composition - detector included - travel with its row, and
`SettingsScrollColumn` gained the one parameter its KDoc says a parameter
must earn: `scrollEnabled`, off while a drag is live, so the page cannot
claim the gesture at all. The lifted row also scales a breath (1.03) in
the draw phase and ticks on pickup. Pinned by `NovaHomeReorderDragTest`.

### An audit pass over this PR before it ships

Re-reading the whole diff against `main` found a second crop - smaller, and
meaner for compiling, testing green and looking finished:

- **A spent tap kept spending.** `forcedListType` was set by a header tile
  and never cleared, so picking the other half with the list's own chips and
  coming back through the tab capsule snapped the borrowed list back to the
  tapped half. The capsule now spends it (it names no half); the tile path
  sets and selects directly, bypassing the capsule.
- **The poster studio could clip its own top bar.** The panel budget's 48dp
  floor was honoured by the column pushing past the window on short heights
  (landscape, split screen) - chrome + preview floor + tab bar + the coerced
  minimum summed past the usable height, and the column repaid the overflow
  at the top. The preview floor now gives way for the minimum, capped at
  what the window leaves after chrome, tab bar and minimum, so the sum
  fits by construction.
- **The tray's posters slid out of the card.** The card's height animates
  and `Surface` does not clip its content to its shape, so while the tray
  grew the poster row drew past the card's bottom edge onto the board. The
  surface clips to its shape now. Beside it, the measured tray occlusion
  seeded at 0 until first layout - a drop in that frame could land under
  the card; it seeds at the open tray's total instead and lets layout
  correct it, erring toward refusing a drop under the card.
- **The size estimate planned a board nobody renders.** The sheet called
  `estimateTierExportSize` without the request's style, so the caption
  measured the default dress. It passes `request.style` now; estimate and
  render share one plan.
- **The background swatches were decoration with a click handler.** 40dp
  targets, no role, no selected state, no label - the one control in the
  sheet under the app's 48dp promise. Radio targets now (a 48dp target
  around the same 40dp drawing, role, selected, a label).
- **`ChipRow` threw on an empty option list** (`chunked(0)`). Every caller
  passes an enum map today; the width is guarded anyway, so a future empty
  section draws nothing instead of crashing the studio.

### Version

3.0.4, code 738 - 3.0.3 was bumped before it ever shipped (this PR is
its only vehicle), one past 3.0.2/736 by the roll-at-9 rule - written
in all three places (`gradle.properties`, the `BASELINE_VERSION_*`
fallbacks, `update.json`, whose notes are regenerated from the 3.0.4
changelog entries) with the matching changelog block at the head of
`assets/changelog.json`.

## 3.0.5: the poster studio stops printing its title twice

Re-reading the whole studio end to end - the renderer, the five layouts,
the three control tabs and the output - found the same fault in three
places: a thing drawn or said twice, each copy covered by the next thing
drawn over it.

- **The title, twice.** The line under the title rode on the TITLE
  element's switch, so every poster printed the name again in its other
  language with no way to decline it, and the text came from two fallbacks
  (`subtitle`, then the native name). It is its own element now
  (`SUBTITLE`, "Other title"), absent from the shipped defaults - and
  because visibility is stored by name, every design saved before it
  existed lacks it too, so existing posters stop repeating themselves on
  the next load and the reader opts back in from Content. The resolved
  line is one chain (tagline, alternate spelling, native name), deduped
  against the title case-insensitively at resolve time and again at draw
  time, so a spelling that differs only in case, or a tagline typed over
  the title, falls through instead of printing the name twice.
- **Blocks over blocks.** Split drew its art first and only then gave the
  text column up when the space beside it was too narrow - the headline
  printed over the cover. The width is decided first now and the art is
  drawn only when the column can hold the words. Editorial fitted no
  title at all: a long headline at a big display scale ran through the
  footline and the columns under it; it fits its lines against the
  footline with the same `fittingTitleLines` as the other layouts, sizes
  its plate to the footline rather than the page floor, and skips its
  score row instead of printing it over the rule. The score row placed
  the episode count at the row's end while a centre- or end-aligned score
  was drawn at that same end - over the number - and judged the fit on
  the number without its label; beside the count the score is pinned to
  the column's start and the fit clears the whole block. Banner's facts
  rail listed Ranking, which the band's score block already prints under
  the score: the same ranking twice on one poster.
- **The same control, said twice, in the tabs.** Content's genre picker
  was its own "Genres" section under a Genres switch, with bare chips
  whose tap-to-hide was only a hint sentence; it lives in the switches'
  section now (`GenrePicker`), visible genres announced selected, hidden
  ones a tap away from coming back. Design's theme and layout cards were
  two copies of one card and had drifted (one label set no colour); they
  are one `OptionCard`, and the episode count's colour/effect rows - two
  unlabelled chip rows, present for a manga and with Episodes off -
  appear only when there is a count to style, labelled Colour and Effect.
  Output restated the file's size under every section; the two dials now
  lead and one summary card states the file they make. The tab bar is one
  segmented capsule, and the tagline field says plainly that a blank
  shows the other spelling, which until now passed as a line the reader
  had written.

### Version

3.0.5, code 739, one past 3.0.4/738 by the roll-at-9 rule, in all three
places with the matching changelog block at the head of
`assets/changelog.json` and `update.json`'s notes written from it.

## 3.0.6: franchise relationships and a smart watch order in Nova

The relations row becomes two cards and a destination. The Franchise
relationships card groups the subject's verified edges by AniList's own
relation type (formats never classify anything - a MOVIE filed as SEQUEL
is a sequel, a TV special filed as SIDE_STORY is optional), deduped by
namespace and id, with each node's own `mediaListEntry` status and
progress printed under it. The Watch order card summarises the verified
sequence from the subject's direct edges only; the fuller resolution
belongs to the page that opens, so the info page pays no extra request
for the summary.

The Watch Order page is a fourth capsule destination beside Info,
Comments and My Entry. Its ordering is a pure builder
(`domain/franchise/WatchOrder.kt`) over a verified graph: constraints
from PREQUEL/SEQUEL/PARENT edges (subject's plus one fetched level of
spine neighbours, budget four, sequential), topologically sorted with
release/title/id tie-breaks; side stories and spin-offs are included but
marked position-uncertain; alternatives, summaries, compilations and
cross-medium adaptations stay on the card and out of the sequence, as a
manga stays out of an anime's order. Cycles append in release order
rather than dropping entries. Release order is the same set by start
date, undated last. The default mode is Recommended, remembered per
title.

When no verified spine exists through the subject, the loader runs one
alias search (romaji first, then english/preferred/native/display/
synonyms from `titleAliases`), shortlists by token similarity, and
verifies each candidate (budget three) by an edge on its own page back
to the subject typed as a spine relation (`hasVerifiedSpineLinkTo`).
Resemblance shortlists; only AniList's own edge promotes. The rest are
returned as unconfirmed and shown apart, never sequenced. The loader
holds no cache of its own (an audit pass removed one that could never
hit - the adapter rebuilt its fetcher per call - and would have frozen
list standings at first resolution): the repository's detail cache is
the one cache, and cancellation always propagates instead of becoming
a failure result nobody sees. An unconfirmed candidate that a later
verified candidate's edges pull into the graph is filtered out of the
unconfirmed list, so a title never appears in both halves of the page.
Identity keys read medium through `isManga`, matching `namespaceKey`,
so a title arriving typed at depth two and untyped from the subject's
edges is one entry, not two.

### Version

3.0.6, code 740, one past 3.0.5/739 by the roll-at-9 rule, in all three
places with its changelog block at the head of `assets/changelog.json`
and `update.json`'s notes carrying both this release's and the poster
studio's entries. The old `InfoRelationsSection` row is removed; its
admission rules (own medium plus adaptation pair, CHARACTER only for
music videos, namespace+id dedupe) now live once in
`domain/franchise` and serve the card, the summary and the builder.
=======

## 3.0.5: Waguri's name, and the GIF preview that never played

- **The bundled figure was renamed `wagri.gif` → `waguri.gif`**, and the rename
  had to migrate stored picks: `RefreshGifSelection.decode` translates the old
  spelling onto the new asset, or every existing pick would have resolved to a
  missing file and quietly fallen back to the morph.
- **The preview stage only replayed when the *style* changed.** Its driver keys
  on style, so adding a GIF (or tapping a bundled one) while My GIF was already
  selected changed the setting and played nothing — the reported "the preview
  doesn't show my GIF". Every GIF pick now bumps the same replay counter the
  style chips bump.
- **A decoding GIF left an empty slot.** `CustomRefreshGifFigure` drew nothing
  between resolution and first frame; the still morph now underlays until the
  GIF lands, and drops the moment it does so transparent GIF pixels never show
  the blob through them.
- **Re-importing served the old GIF.** The Coil request was keyed by path, and
  re-import overwrites that path, so the memory cache kept returning the
  previous figure. The request and its memory-cache key now carry the file's
  modification time as well as its path.
- Two default-locale folds (`bundledGifLabel`, the bundled-name sort) pinned to
  `Locale.ROOT`, the same Turkish-"I" class the rest of the app already fixes.
  Morph's status as the default refresh style (fresh install, Reset appearance,
  unreadable stored value) is pinned by test so it cannot drift.
- **The Interface preview drew the same cover twice.** Both sampling paths
  (the layout preview's `previewEntry`, the card preview's grid cells) cycled
  modulo the entries available, and Settings is handed three covers while
  frames have up to six slots - so Compact, Shelf and Grouped frames showed
  the first titles again in the later slots of the same picture. No slot now
  repeats another's title: past the last cover the slot draws as an empty
  gradient cell with blank captions (geometry kept, pills gated off), the
  sample set grew from three to six so the no-library path stays full, and
  `previewSamples()` still cycles because *manufacturing* a sample list is a
  different job from laying one out in a frame.
- **Poster loading is one measured path now.** The Library grid handed Coil a
  bare URL string (no crossfade, so covers popped in over the placeholder),
  the shared cell sized its decode, and the preview minis decoded
  full-resolution artwork into 26dp thumbs. All three draw through the shared
  `PosterImage`, which measures the slot first and then builds a remembered,
  sized, crossfading request. `PosterPlaceholder` draws initials only for
  non-blank titles, so empty preview slots read as awaiting covers rather
  than as a row of broken images. `PreviewCoverSamplingTest` pins both halves.
- **The tier export sheet was re-laid out around a real preview, and Save
  took Share's button.** Order is now name, format, paper/colours, heading,
  resolution, preview, actions - the preview last because it is the check
  before committing, drawn from `planTierExport` itself (real rows, labels,
  counts and the reader's covers, capped per row with an overflow tile)
  instead of the sampled grey-tile card that sat between the style chips it
  was meant to judge. The name field edits this export's heading (and file
  name) only, never the saved document. Save is the filled primary with
  Share as the tonal secondary under it; they were inverted. The pipeline
  moved to `TierExportDelivery.kt` and the pickers consolidated in
  `TierBoardExportStylePicker.kt` to keep the sheet under the §1 ceiling.
- **More dress, and the SVG finally honours the heading.** Papers Ocean,
  Sunset and Lavender; backgrounds ×4; row presets Sunset/Ocean/Candy;
  heading faces ×6 (the platform generics, condensed/black included), a
  heading ink pin (Auto/White/Black/Amber, subtitle following at palette
  alpha, resolved once in the plan so PNG and SVG cannot disagree) and
  centre alignment. `TierListSvg.write` gained heading parameters
  (show/scale/face/centre/band) defaulting to its original output: it had
  drawn a fixed heading whatever the sheet chose, hidden titles included.

### Poster studio: one owner per fact, one drawing per picture

- **The background stopped drawing the picture.** Cinematic laid the key art
  across the whole frame at 28% under a black gradient, and Noir across the
  top 42% with a hot rule at exactly 42% - under layouts that each draw their
  own art with their own fade (Stack's band gradient, Split's `splitFade`,
  Spotlight's scrim, Banner's header). The same image sat twice on the poster
  and the copy was set over its ghost; worse, Noir's rule at a fixed share
  struck through Stack's headline whenever the measured band came in
  shallower than 42%, and through Split/Editorial copy that crosses the full
  height. Both backgrounds are paper now; the layout's art and fade are the
  picture. Spotlight's scrim middle stops deepened with it: the gradient fell
  to fully transparent at exactly the height the title anchors to, over the
  busiest part of the art.
- **Banner's rail dropped Rank.** The score block in the band already prints
  rank under the score; the rail carrying it again put the same rank on the
  poster twice. (The episode count was already single-owner everywhere:
  headlined beside the score and excluded from the meta line, with Banner's
  rail as its home instead.)
- **Minimal's top edge printed twice** - once in the background, once in the
  frame pass, at different widths. The background owns the paper edges now.
- **A title differing only by case is not its own subtitle.**
  `alternateSpelling` compared exactly, so "BERSERK" under "Berserk" printed
  the title twice; the comparison now folds case and padding, native title
  included. Theme blurbs corrected where they described a layout instead of
  the theme: Magazine's promised Editorial's two-column spread, Cinematic's
  promised full-bleed art on layouts that never draw it full-bleed.
- **"Customize" was clipped by its own button.** The toggle put a
  label-and-chevron row inside an `IconButton`'s 48dp square; the row is
  nearly twice that wide, so the word overflowed and was cut - in the state
  where it is the only way back to the controls. It is a `TextButton` sized
  to its label, with the touch height kept explicit.

### Poster studio: the floor, and blocks that grow after they start

A second pass, this time asking of every block *where it may not go* rather
than where it starts.

- **Banner's story was set inside its own rail.** The rail is drawn 0.55
  margins below the band; the synopsis started at the band plus the rail's
  height, which is roughly 44 units *above* the rail's bottom on a 1080
  poster, so the first line of the story cut through the rail's values. The
  story now starts below `railTop + railHeight`, and it stopped reserving
  the rail a second time in its own line count (it is already skipped
  positionally), which costs no lines.
- **Banner's headline block was lifted by its title alone.** The block is
  title, alternate spelling and score; only the title was subtracted from
  the anchor, so at 125% text the score's label was set through the rail.
  The whole block is measured (`estimate`) and moved above the rail. The
  rail's reserved height was also a constant 78 units while the two styles
  inside it scale with the reader's text size - it is computed now, and the
  same function draws the separators and the layout reserves room.
- **Editorial stopped at the page edge, not the footline.** Both columns
  ran to `height - margin` while the issue line is drawn 42 units above
  that, so a full synopsis printed through the rule; the right column sized
  its cover plate against the page edge too, so score and crew could follow
  the picture through the same line. Both columns now take a `bodyBottom`
  a body-clearance above the issue line, and the headline is fitted to the
  room above it instead of a fixed three lines.
- **Genre chips and credits had no floor at all.** Both loops drew every row
  and every pair they were given - a narrow column wraps four genres onto
  two rows, and a scaled-up poster's credit pairs are taller than the unit
  guess that decided whether to draw them. Both now take a `bottom` and skip
  a row or a pair *whole* if it would cross it; half a chip and a label
  with no value under it are worse than a missing one.
- **Split could lay copy over its own picture.** It drew the art column
  first and then, if the copy column was narrower than 160 units, reset the
  copy to the full page - text over the cover. The copy decides now: a page
  with no room beside the art falls back to the single-column composition
  and draws no art column.
- **A tagline that repeats the title is not a subtitle.** The alternate
  spelling already refused to repeat the title; the reader's own tagline
  went into the same slot unfiltered, so typing the title into it printed
  the headline twice.

Three compile errors were also caught by the gate while this pass was being
read: `removeSuffix(ignoreCase = …)` does not exist (the `.gif` suffix is
dropped by an explicit check), `cardPosterUrl` is a composable read and had
been wrapped in `remember` (whose lambda is not composable), and the tier
export sheet referenced `TierExportSession` across a file boundary after the
pipeline moved to `TierExportDelivery.kt` (it is `internal` now).

### Version

3.0.5, code 739, in all three places with the matching changelog block.

## 3.0.7: franchise vertical, watch-order switch in the nav bar

- **Franchise relationships list downwards.** The card's per-category poster
  rails are vertical rows now (poster, relation pill, title, meta, your
  standing), in the page's own scroll. A sideways rail hid every entry past
  the first screen behind an invisible scroll, status lines unreadable until
  each card arrived.
- **The Watch Order section has one switch, in the capsule.** A trailing
  eye button in the detail nav bar (`ExpressiveNavigationBar` gained an
  optional trailing action; no other bar passes one) toggles the section:
  destination, page and summary card go together, persisted in
  `InterfacePreferences.watchOrderEnabled` and provided as
  `LocalWatchOrderEnabled`. The button stays drawn while the section is
  off — with no Comments or My Entry behind their stores the capsule would
  otherwise collapse to Info alone and take the way back with it, so the
  dock now always draws and its clearance is always reserved. Destination
  selection and dock taps resolve by testTag, not by position: hard-coded
  indices (Info 0, Watch Order 1, Comments 2, My Entry last) broke the
  moment a destination became conditional on a preference as well as a
  store.
- **Theme-song filter rows scroll.** Both chip rows (rail and browser
  sheet) are LazyRows with the selected chip scrolled into view;
  `ThemeFilterChip` text is single-line with softWrap off. (Same PR series
  as the CodeFactor complexity split of `novaPageItems`; the annotation
  pasted against this branch was from before that split - current HEAD
  passes with no annotations.)

### Version

3.0.7, code 741, one past 3.0.6/740 by the roll-at-9 rule, in all three
places with its changelog block at the head of `assets/changelog.json`
and `update.json`'s notes regenerated from it. Stacked on the franchise
branch locally; not pushed yet.

## 3.0.8: swipe to tick in the watch order

The franchise card on the info page is vertical (previous section); the
watch-order page keeps its list exactly as it was and gains the swipe.
Swiping an entry right reveals a check on a primary-container field that
grows with the finger (draw-phase alpha/translation, thresholds in dp);
past 96dp it saves `watchCompletionEdit` — COMPLETED at the announced
total — through the sheet's existing `EntryEditor`, the same writer the
My Entry tab uses, so there is still one list editor in the app. The
save is optimistic in exactly one place: a per-title set of swiped keys
feeds the same `tickedCopy` transform the builder already reads, so the
row's check, its standing line and the header fraction move together,
and a failed save never joins the set (an error line says so instead).
The header bar is the Nova wavy bar now (`WavyProgressBar`, entrance
keyed on the title), following the same animated fraction when a tick
lands - before this pass it read a snapshot that nothing on the page
ever refreshed, which was the stale bar readers saw. Signed out
(`entryEditor == null`) nothing swipes and one line explains why. The
detector is keyed on the entry, not the lambda: a fresh lambda per
recomposition restarted it mid-drag at the moment a tick landed.

### Version

3.0.8, code 742, one past 3.0.7/741 by the roll-at-9 rule, in all three
places with its changelog block at the head of `assets/changelog.json`
and `update.json`'s notes regenerated from it. Local branch only, not
pushed.

## 3.1.3: a franchise relation keeps its owner

AniList returns relations as edges owned by the page that carries them:
`Season 3 --SEQUEL--> Season 4` is a fact about Season 3. The old
`franchiseGroups` merged a bounded expansion's edges into the subject's list and
then deduplicated by destination, so the owner was thrown away and a relation
two links from the opened title could render as its own. `buildWatchOrder` had
the same shape: it validated every edge against `subject` rather than against
`edge.owner`, which is why a fourth season could be numbered as the second's
sequel.

The repair is a provenance-aware record. `FranchiseRelation` carries the owner,
the untouched `MediaRelationEdge` (so `SOURCE` stays distinct from `ADAPTATION`
and the label is read from the correct side) and any other owner that declared
the same relation to the same destination. `WatchEntry` carries the owner and a
provenance sentence, so the sequence can include a distant entry without
renaming its relation. Grouping is by `(relation type, destination)` and retains
every owner path; direct evidence wins the label, but never deletes the rest.
All identity is `(medium, id)`, never the bare id.

The traversal was narrowed to match. `WatchOrderFetcher` now walks `PREQUEL`,
`SEQUEL` and the subject's own `PARENT` breadth first for four fetches instead
of following every non-`CHARACTER` neighbour. Side stories, spin-offs,
alternatives and the cross-medium `SOURCE`/`ADAPTATION` pair remain relations on
the card; they are not gateways into another page's graph. A fetched neighbour
that fails contributes no edges and does not fail the card.

The seasons card was then narrowed to the question it actually answers. It holds
only the immediate neighbours of the opened title, resolved from direct edges:
the subject's own `PREQUEL`/`SEQUEL`, and a fetched neighbour's edge that names
the subject (`X --SEQUEL--> subject` makes X previous, `X --PREQUEL--> subject`
makes X next). A `PARENT` is the work a special belongs to, not a season
position, so it stays in the relations row. `immediateSeasons` folds the
candidates through the spine's reachability graph: a predecessor another
candidate must air before is further away, a successor another candidate must
air after is further away, and candidates the graph cannot separate are all
returned with `ambiguous = true` rather than release dates deciding. That
direction rule is the trap - applying the successor test to predecessors keeps
the grandparent a page listed directly and drops the real previous season, which
`ImmediateSeasonsTest` pins.

Everything the seasons card does not hold stays in the relationships row, with
its owner: a fourth season is still reachable as season three's sequel, said in
those words, and never promoted to season two's next thing to watch.
`FranchiseRelationOwnershipTest` pins the four-season chain, cross-season
side-story and source ownership, the `ADAPTATION`/`SOURCE` distinction,
namespace collisions, cycles and missing data; `ImmediateSeasonsTest` pins the
five-season chain season by season, the reverse-direction evidence, parallel
candidates, the directly listed grandparent and the omitted card.

### Version

3.1.3, code 747, one past 3.1.2/746 in all three places, with its changelog
block at the head of `assets/changelog.json` and `update.json` regenerated from
it.

## 3.2.2: pull to refresh wears Material's clock and shapes

The refresh figures had two private inventions that disagreed with everything
else on the screen. The spin was a 1,250ms linear loop at whatever rate each
style picked; Material 3's `LoadingIndicator` does something more deliberate,
and material3 1.5's own source is the specification: a spring morph step every
650ms (`dampingRatio = 0.6`, `stiffness = 200`, `visibilityThreshold = 0.1f`),
a 90° quarter turn wound on whenever that spring completes, and a continuous
4,666ms global rotation underneath. `RefreshFigureMotion` now reads that clock
for every style, and the renderer's `AnimatedRefreshFigure` is those two
coroutines. The continuity is arithmetic: the spring progress resets to zero
at the same instant the target angle advances 90°, so `progress * 90 + target`
does not move across the boundary, and the global loop wraps a whole turn.
`RefreshM3MotionTest` pins the constants and the boundary. The Morph figure
now plays a real two-shape material loop while refreshing instead of holding
its second pose and breathing, with step parity keeping the hand-off from the
pull's final frame continuous. The pulse clock (breathing, the heart's beat,
the hop) runs on two morph steps so it stays readable at Material's rotation
pace.

The second invention was the pixel family - Cat, Dog and Ball - which were the
only figures not drawn from `MaterialShapes`, and the sun's drawn eyes and
smile, which made a Material shape into a face. Both are removed: the pixel
grid file is deleted, an install that had one of those stored falls back to
Morph through the existing `fromStorage` rule, and Sunny keeps only a halo
ring. Six more library shapes joined the picker - Clamshell, Ghost, Bun,
Puffy, Fan and Arch - each with its own `FigureTempo` and no added marks.

The Settings preview is now a real pull: the stage is `draggable`, so a finger
on the sample list moves the actual `RefreshIndicator` through the same
threshold the lists use, and releasing past it runs the same refreshing leg.
The one-shot replay and the interactive drag share one `Animatable` and are
never enabled at the same time (`autoPlaying` gates the drag). The refreshing
leg is timed to one full quarter-turn cycle (4 × 650ms) so the auto-play ends
where a real loop wraps.

And the GIF picker finally shows the picture: `RefreshGifPreviewTile` resolves
the selected bundled or imported GIF through `CustomRefreshGifStore` and plays
it beside the status line, keyed on path, mtime and byte length like the pill
does, so adding a custom GIF previews it immediately instead of only changing a
sentence.

### Version

3.2.2, code 756, one past 3.2.1/755 in all three places, with its changelog
block at the head of `assets/changelog.json` and `update.json` regenerated from
it.

## 3.5.3: Settings v2 is a presentation branch, not a second app

Settings now has an opt-in second layout behind a toggle at the top of the
hub. It is deliberately a branch over the same pages, the same `SettingsPage`
enum and the same preference instances: classic `SettingsRoot` stays the
default and is still what an install draws until someone taps the toggle. The
stored `settings_v2` key lives in `InterfacePreferences` as its own flow rather
than a field on `InterfaceSettings`, because the app root reads that flow and
toggling a Settings layout must not rebuild the navigation graph. Reset removes
the key, so a reset account lands back on classic.

The new hub groups the same destinations into a two-column tile grid. Tiles
reuse `settingsTilePalette()` and `settingsTileShape()` and the classic card
language (`ExpressiveShapes.extraLarge`, `surfaceContainerLow`, the quiet
divider edge), so the icon silhouette still follows position inside a group
and the one tonal family still means "this opens a page". The layout toggle is
a shared `SettingsButton` above search, present in both roots, so it is always
one tap away on the hub and never hidden behind a page.

Flat pages in v2 gain a pinned section index (`SettingsV2Studio`). The index
is not a second list of hand-maintained titles that can drift from the cards:
`SettingsV2Catalog.studioSections` names the real `SectionCard` titles and the
shell filters them against the anchors that actually registered during
composition. That matters on pages with conditional cards - the account page
swaps its demo card for the profile when signed in - so a jump never points at
a card that is not on screen. `SectionCard` registers its
`BringIntoViewRequester` only when `LocalSettingsV2Anchors` is provided; classic
pages get no registry and carry no extra modifier, so their composition and
behaviour are unchanged. The page keeps its single scroll, drafts and actions;
the shell only supplies the registry and the jump row.

Values one level down (`LocalSettingsV2RowValues`) come from the same
preference instances the pages write through, passed down as one map keyed by
the existing row test tags. Classic rows still pass their `entry.value`
directly; the v2 fallback is gated on `LocalSettingsV2` and only drawn when the
new layout is active. `SettingsScreen` also collects those extra flows only
while `settingsV2` is true, so the default classic screen pays nothing for the
new layout.

The new controls follow the Material 3 Expressive tokens: `ExpressiveShapes.full`
for the index capsule (not the legacy `pill` alias), the control `boundary` tone
for the chip's outline, `bouncyPress` installed before clip/background with a
shared `InteractionSource`, and only `ExpressiveMotion`-backed press feedback
rather than literal springs or raw corner radii. `SettingsV2Test` pins those
source-level contracts alongside the preference round-trip and the studio title
list.

The updater now opens the system installer as soon as a download finishes
with the install permission already granted, instead of settling on a second
Install button. `settleDownloaded` takes an `autoInstall` flag that the two
download-tap paths set and the launch-time rehydration path deliberately does
not: the launch check can run behind the app-lock gate and must not pull a
system installer over a locked app. The missing-permission path is unchanged -
it still waits for the grant and then opens the installer from `onAppResumed`.
A failed automatic launch keeps the APK in `ReadyToInstall` with its notice, the
same as a manual press. A required update's failed download also keeps
`result.reason` now; it used to replace every failure, including a refused
signature, with "check your connection". `UpdateDownloadStateTest` pins the
automatic launch count, the missing-permission round trip, the failed-launch
state, and the preserved required-failure reason.

## 3.5.4: Settings hub keeps the old grouped-card design

The two-column tile grid was the only place the new Settings layout changed the
hub itself, and it broke the shelf's visual grouping: separate tiles carried no
shared surface, so the section label stopped being structural. `SettingsHubRoot`
replaces both `SettingsRoot` (classic, deleted from `SettingsScreen.kt`) and
`SettingsV2Root` (the grid in the old `SettingsV2Hub.kt`). It renders the old
grouped-card design for both layouts: the account card, then per-section labels
and `SettingsHubGroup` surfaces with the existing icon tiles, titles, subtitles,
current summaries, chevrons and dividers. The destination order and labels come
from `SettingsV2Catalog.hubGroups`, so the classic and new layouts cannot drift
to different orderings. The top `Try new Settings` toggle is removed from the
hub. The stored `settings_v2` preference remains for compatibility with installs
that enabled the page-level additions (the pinned section index on flat pages
and row values below a page) in 3.5.3, but no hub button writes it any more.
Search, scroll, the connection chip, page callbacks and test tags are unchanged
from classic.

### Version

3.5.4, code 788, one past 3.5.3/787 in all three places, with its changelog
block at the head of `assets/changelog.json` and `update.json` regenerated from
it.

## 3.6.4: the Wrap-Up export studio gains templates and optional sections

The Wrap-Up image exporter now offers six templates. `NEON_GRID` draws a
synthwave sun and perspective horizon grid, and `GILDED` draws art-deco arcs
and rays; both are AniSequel vector motifs, so exports remain deterministic and
offline. `WrapUpExportAccent` adds a separate accent override
(`TEMPLATE`, `SUNRISE`, `OCEAN`, `MONO`). It replaces only the accent,
warm and mint roles, leaving the page gradient and surface treatment owned by
the template; on the light tone the override is darkened with the same curve as
the template's own light palette so contrast does not depend on which accent was
chosen.

Three optional sections sit between the existing ones in a fixed order: stats,
spotlights, activity rhythm, top titles, top rated, studios and tags,
breakdowns, then caption/meta/footer. `WrapUpShareCard` derives them once so
the renderer only draws: rhythm is built from `recap.weekdays` with the peak
weekday highlighted and a caption naming the busiest weekday and bar bucket; top
rated merges anime and manga `topRated` rows with a positive score, deduplicates
by `mediaId`/`isManga`, and sorts by score, completion date and title; studios
and tags use the lifetime distributions, with `lifetime.topStudio` as the
studios fallback. Paired studios/tags and breakdown cards take the tallest
column's row count so their bottom edges align with the layout's reserved
height.

The saver stays append-only: slots 0-5 are the original section state, 6-10 the
studio fields, 11 the accent and 12-14 the new section toggles. Old six-slot and
eleven-slot saves restore with `TEMPLATE` and all new sections enabled, pinned
by `WrapUpMangaTest`. Drawing for the new sections lives in
`WrapUpExportExtraSections.kt` to keep the renderer under the 900-line ceiling;
the renderer keeps the upgraded hierarchy of tracked section eyebrows, accented
hero treatment, coloured stat/spotlight tabs, first-place rank badges, carded
breakdown columns and a footer accent dot. The version stays 3.6.4 / 1434, and
the new entries are part of the existing 3.6.4 changelog block.

## 3.6.5: the trailer opens in YouTube again

The in-app trailer player added in 3.6.4 is removed. `NovaTrailerPlayer`,
`NovaTrailerHtml` and their adapted-file notices are deleted, and the trailer
card and Extras row call `openTrailerExternally` directly again: a real YouTube
id goes to the YouTube app first, then a browser, and a trailer without a
YouTube id becomes a Google search. The card keeps its trailer icon and play
badge, and the Extras row again says "Opens on YouTube" when the tap leaves the
app. `TrailerHandoffTest` returns to pinning the hand-off. Version 3.6.5, code
1435, one past 3.6.4/1434 in all three places, with the 3.6.5 changelog block
at the head of `assets/changelog.json` and `update.json` regenerated from it.

The Info page's opening stagger moved from a hardcoded per-section index to the
running ordinal held by `InfoSectionScope`, so the sections that are actually
shown step evenly with no gaps where a conditional card or row was skipped. The
per-section call sites in `NovaInfoPage` no longer pass an index, and the Info
package's imports and formatting were cleaned up alongside it.
