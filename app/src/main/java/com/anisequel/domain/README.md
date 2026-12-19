# `domain/` — pure logic, no Android

Anything that can be decided without a screen, a network call or a Context lives here,
and is therefore testable on a plain JVM with no Robolectric shadow.

## Where things go

| Path | Holds |
|---|---|
| `domain/usecase/` | The rules about media: which sequels were missed, what is arriving now, what the activity calendar says. One use case per decision. |
| `domain/card/` | Card design rules and geometry. |
| `domain/color/` | HCT colour extraction, tonal palettes and dynamic scheme helpers. |
| `domain/comments/` | Comment, GIF-provider and attachment rules. |
| `domain/discovery/` | Next Up deck, filters, relaxation and picker rules. |
| `domain/franchise/` | Franchise traversal, seasons, watch order and provenance. |
| `domain/gif/` | GIF-provider parsing and validation. |
| `domain/jokes/` | Joke tones, settings and draw models. |
| `domain/library/` | Library layouts, filtering and entry presentation rules. |
| `domain/list/` | List entry and activity rules. |
| `domain/logo/` | Custom logo treatment. |
| `domain/motion/` | Wave geometry for the progress bar. |
| `domain/notifications/` | Notification event and inbox rules. |
| `domain/poster/` | Poster studio types, layout and content resolution. |
| `domain/profile/` | Profile layout and bio rules. |
| `domain/recommend/` | Taste profile, similarity and ranking engine. |
| `domain/seasonal/` | Seasonal particles and settings. |
| `domain/studio/` | Pure derivations over a studio's titles — currently the year shelves. |
| `domain/tier/` | The tier list model, its codec, and the SVG it renders to. |
| `domain/trailer/` | Trailer link resolution. |
| `domain/ui/` | Layout enums and UI-facing pure decisions. |

## Rules

- **No Android imports. Ever.** No `Context`, no `Compose`, no `DataStore`, no
  `android.graphics`. If a file in here needs one, the decision being made is partly a
  presentation decision, and it belongs in `ui/`.
- **A use case takes data in and returns data out.** No repository handle, no
  coroutine dispatching of its own, no reading from disk. The ViewModel or repository
  owns that.
- **This is the cheapest layer to test.** `FindMissedSequelsUseCase` and
  `StudioYearShelf` are both plain functions over data classes, and their tests are the
  fastest in the repo. If a rule is awkward to test, it is probably in the wrong layer.

## Moving something here

The test is: could this run on a machine with no Android SDK? If not, it is not a use
case yet. When code grows too big to hold invariants in one class — `DashboardViewModel`
is the standing example — the fix is usually to extract a *value type* here (a filters
object, a shelf list) rather than to extract more `internal` fields and make the
invariants harder to hold. That extraction is described in `DashboardViewModel`'s own
KDoc; the coupling is why it has not been made yet.