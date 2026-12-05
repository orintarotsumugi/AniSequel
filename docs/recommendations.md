# Recommendations, computed on the device

AniSequel's recommendation feature is local. It reads AniList through the same
authenticated GraphQL client every other screen uses, builds a target from the
viewer's own library or from choices they made, ranks the catalogue on the
device, and draws the result. There is no recommendation endpoint, no second
server, no hosted model, and no third-party scorer.

This document is the contract for that pipeline. It replaces the retired
`recommendation-api.md`, which described a dataset service that was never
deployed and is no longer called.

## The flow

```
RecommendationProfile
  -> resolve target (seed / taste chips / AniList library)
  -> candidate pool from AniList Page.media (<= 3 slices, <= 150 rows)
  -> RecommendationEngine.rankAll (filters, similarity, penalties, sort)
  -> slice at the local rank offset, reusing the ranking for later pages
  -> RecommendationPage (items, total, nextOffset, target)
```

The target is resolved by the repository and returned on the page, so the
line under the results names the same genres, tags and library the percentage
was measured against. The UI never rebuilds a target of its own.

## Targets and modes

| Mode | Target | Percentage measured from |
| --- | --- | --- |
| By anime | the seed's AniList genres and tags | equal-weight shared traits |
| By my taste | the selected genre and tag chips | equal-weight shared traits |
| My library | the viewer's AniList list | weighted traits from scores, statuses and recency |

`SEED` and `TASTE` keep the reference algorithm exactly: 60% genre coverage,
40% tag coverage, equal weight per selected trait. The one form the reference
could not express is a tag-only target: when the target has no genres, the
shared-genre gate is skipped and the tag arm is measured honestly (a single
matching tag is 40%, not 100%). When the target has genres, the gate is
unchanged.

`LIBRARY` is additive. `LibraryTasteProfileBuilder` reads the entries the
authenticated client already returns and treats them as evidence:

- the list asks AniList for `score(format: POINT_100)`; a score at or above 85
  contributes 2.4, 75 contributes 1.8, 65 contributes 1.1, 55 contributes 0.4,
  and a scored title below 55 contributes -0.9. An 8 really is 8/100;
- a status adds 25% of its own weight to a scored title: completed +0.225,
  watching/rewatching +0.2, paused +0.075, planning +0.0125. An unscored title
  uses the status weight itself, so a completed title still counts without a
  score;
- `score == 0` is AniList's unscored value, not a dislike, so it never becomes
  negative evidence; a zero is treated exactly like null;
- tags count 0.75 of a genre and the main studio 0.35, and a positive title
  touched in the last 90 days gets 0.20 extra (within a year, 0.08);
- dropped is negative regardless of score; a low score survives a completed
  status instead of being overwritten by it;
- a trait whose negative evidence is at least 1.0 and outweighs its positive
  evidence becomes an exclusion rather than a scoring hint. A single DROPPED
  entry is 0.95 per genre, so it stays a negative weight; two are a pattern.
  Two low scores also cross 1.0. Negative evidence is damped by 0.55 when it
  reduces a positive trait's weight, and an excluded trait is removed from the
  positive target so the engine cannot require and forbid the same value.

The builder keeps at most four genres, six tags and three studios, names them
in AniList's own casing, normalises the weights to 0..1, and reports a
truthful basis such as `From 84 titles in your library`.

## Candidate pool

The repository asks AniList for small `Page.media` slices, never for AniList's
community recommendations. A slice is assembled from the target's genres, the
selected filter genres, the selected or target tags, and the formats, season,
year, source and country when the narrowing is a single value. Multiple values
are applied locally: AniList's page arguments are singular, and sending only
their first value would silently drop the rest.

At most three de-duplicated slices are fetched (50 rows each), merged by
AniList id, and filtered for adult titles. A single failed slice is tolerated
while another answers, including an answer that is legitimately empty; only
when every slice fails is the first failure rethrown so the screen can say why
instead of drawing an empty catalogue.

The pool is deliberately broader than the final filter: an OR slice with more
genres is not narrower, and the engine still measures every trait. Capping the
trait list would have excluded a fourth selected genre from the pool before
the local ranker ever saw it.

## Ranking

`RecommendationEngine.rankAll` applies, in order:

1. adult and seed exclusion;
2. the selected filters (format, source, season, year, status, country and
   the popularity floor). AniList has no age rating, no studio vocabulary and
   only one provider, so those retired categories, plus the retired hidden score
   and maximum-popularity floors, are dropped from a saved profile rather than
   left to reject every row with no visible control to clear them;
3. the minimum score floor;
4. the reference's strict similarity floor (`> 30%` by default), so a title at
   exactly 30% is not a match;
5. the reference's sequel heuristic, two shared title words, when enabled;
6. the weighted or equal-weight similarity score;
7. sort, then the optional library diversity pass.

The shared-genre gate is preserved whenever the target has genres: no
recommendation without at least one common genre between target and candidate.
`BALANCED` is a new order, not a
new score: it combines the actual similarity (65%), AniList score quality
(20%), popularity on a log scale (10%) and trait breadth (5%). The percentage
printed on the card is always the similarity percentage, never the balanced
ranking value.

`diversify` only runs for a library target and only when the chosen sort is
similarity-led. It greedily demotes a row whose genres and tags closely
overlap a row already picked, by up to 60% of its ranking value (a perfect
duplicate loses 60%, a distinct row loses nothing). A flat subtraction was
tried and left a 100% duplicate above a distinct 60% match, which is the case
the pass exists to prevent. The displayed percentage is unchanged. It cannot fire for seed or manual mode, where the
reader asked for one specific kind of match.

## Exclusions and privacy

- Library mode reads the viewer's list through the existing authenticated
  AniList client. Signed out, it fails with a sign-in message instead of
  inventing a profile.
- That read uses a dedicated `GET_RECOMMENDATION_LIBRARY` document. The
  dashboard and Library still use the lean shared list query; adding tags and
  studios there would make every list load pay for data only this mode reads.
  The dedicated document still walks every chunk of a large collection.
- In manual modes `excludeLibrary` (default true) hides titles already on the
  viewer's list. A signed-in list failure degrades to no exclusions rather
  than blocking recommendations; library mode treats the same failure as an
  error because the list is the target.
- The taste profile is cached in memory for ten minutes, keyed by viewer id
  and `AniListRepository.listMutationVersion`, so a local add, score or status
  change invalidates it immediately.
- The complete ranking is kept for five minutes for the same viewer and query.
  A later page is sliced from it instead of resolving the seed and rebuilding
  the candidate pool again; this also keeps the page boundary on one stable
  order. A local list change or a different query starts a fresh ranking.
- Nothing about the library is uploaded, logged, or sent anywhere except the
  AniList requests the app already makes.

## UI states

The recommendation screen and the Home rail distinguish: filter vocabulary
loading, vocabulary failure, an unconfigured host (test/demo doubles only),
no target, invalid target, missing sign-in, empty library, empty result,
request failure, initial loading, page loading and append loading. A failed
append keeps the rows already on screen and offers retry; it never replaces
them with an error page.

## Files

- `domain/recommend/LibraryTasteProfile.kt` - evidence weights and target.
- `domain/recommend/SimilarityBreakdown.kt` - the 60/40 coverage formula.
- `domain/recommend/RecommendationEngine.kt` - filters, score, sort, diversity.
- `data/repository/RecommendationRepository.kt` - target, pool, paging.
- `data/repository/RecommendationMapping.kt` - AniList node to ranked row.
- `data/network/GraphQLQueries.kt` - the three recommendation documents.
- `ui/screens/recommend/` - preference controls, cards and states.

## Tests

`RecommendationEngineTest` pins the reference rules, the tag-only target, diversity and the library extensions;
`RecommendationRepositoryTest` drives the local pipeline against a fake
`AniListRepository`, including cache invalidation and paging;
`RecommendationJsonTest` pins the GraphQL response mapping and sparse defaults;
`LibraryTasteProfileTest` pins the score/status traps (zero is unscored, 8 is
not 80, a low score survives COMPLETED, a drop is negative, display casing).
