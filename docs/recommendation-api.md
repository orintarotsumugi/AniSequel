# Recommendation service contract

AniSequel's recommendation feature reads the [Anime-dataset](https://github.com/LeoRigasaki/Anime-dataset)
catalogue through a small HTTP service. This document is the contract between the
two, and the honest statement of what is currently deployed.

## Current status

**No recommendation service is deployed, and this repository cannot deploy one.**

- The reference project has a FastAPI backend (`api/main.py`) and a Supabase
  schema with a read-only public policy on `animes`
  (`supabase/migrations/004_enable_rls.sql`), but its API exposes only
  `/health`, `/query`, `/anime/seasonal`, `/anime/schedule/weekly` and
  `/anime/search/{query}`. Recommendations exist only as the terminal function
  `src/tools.py::get_similar_anime()`.
- This project has no write access to `LeoRigasaki/Anime-dataset`, so the backend
  change below could not be opened there as a pull request. It is written out
  here instead, ready to apply.

Until a deployment exists, the app's `RECOMMENDATION_API_URL` is empty and:

- Home's "Made for You" rail draws a **not connected** card that names the
  setting to configure;
- the recommendation screen draws the same state instead of an empty list;
- Profile, Library and the rest of the app are unaffected.

The app never substitutes AniList search results for dataset recommendations and
never invents a percentage.

## Configuration

| Where | Name | Meaning |
| --- | --- | --- |
| Gradle | `anisequelRecommendationApiUrl` | Overrides the build-time URL (`-P…` or `gradle.properties`). |
| BuildConfig | `RECOMMENDATION_API_URL` | What the client reads at runtime. Empty = not configured. |
| Backend | `SUPABASE_URL`, `SUPABASE_SERVICE_KEY` | Server-side only. **Never** in the APK. |

No Supabase key — service-role or anon — is ever shipped in the app. The
Android client talks only to the service below, which holds its own credentials
server-side and reads through Supabase with the RLS read-only policy (or the CSV
files directly).

## Endpoints

All paths are relative to the configured base URL. JSON in, JSON out. Missing
optional fields are allowed and the client decodes them with defaults.

### `GET /recommendations/filters`

The values the dataset actually holds, for the picker.

```json
{
  "genres": ["Action", "Adventure", "Comedy"],
  "tags": ["Female Protagonist", "Isekai", "Time Skip"],
  "types": ["TV", "MOVIE", "OVA", "ONA", "SPECIAL", "MUSIC"],
  "sources": ["ORIGINAL", "MANGA", "LIGHT_NOVEL", "VISUAL_NOVEL", "GAME"],
  "seasons": ["WINTER", "SPRING", "SUMMER", "FALL"],
  "years": [2026, 2025, 2024],
  "studios": ["MAPPA", "A-1 Pictures"],
  "statuses": ["FINISHED", "RELEASING", "NOT_YET_RELEASED", "CANCELLED", "HIATUS"],
  "countries": ["JP", "CN", "KR"],
  "ratings": ["g", "pg_13", "r_17_plus"],
  "data_sources": ["anilist"]
}
```

Every list is optional. `data_sources` is the dataset's `data_source` column —
provider provenance — and is **not** `sources`, which is the title's source
material.

### `GET /anime/search?q=<text>&limit=<n>`

Seed lookup. `{"items": [ <anime> ]}` ordered by best title match, then score.

### `GET /anime/{id}`

One row as `<anime>`, for a seed handed over by a title page (AniList id).

### `POST /recommendations`

```json
{
  "seed_anime_id": 176496,
  "genres": [],
  "tags": [],
  "filters": {
    "genres": [],
    "exclude_genres": ["Ecchi"],
    "tags": [],
    "exclude_tags": [],
    "types": ["TV"],
    "sources": ["MANGA"],
    "seasons": ["WINTER"],
    "years": [2025],
    "studios": ["A-1 Pictures"],
    "statuses": ["FINISHED"],
    "countries": ["JP"],
    "ratings": ["pg_13"],
    "data_sources": ["anilist"],
    "min_popularity": 10000,
    "max_popularity": null
  },
  "min_score": 60,
  "min_similarity": 30,
  "exclude_sequels": true,
  "limit": 10,
  "offset": 0,
  "sort": "similarity"
}
```

- `seed_anime_id` **or** `genres`/`tags` (taste mode). When a seed is present the
  server owns its genres/tags; the client does not send them.
- `filters.genres`/`filters.tags` narrow; `genres`/`tags` at the top level define
  the taste target. The client sends its selected genres/tags in both places on
  purpose: a chip is simultaneously "recommend me this" and "only titles with
  this".
- OR within each list, AND between lists. `min_popularity` is a floor on
  `popularity`.

Response:

```json
{
  "target": {
    "anime_id": 176496,
    "title": "Ore dake Level Up na Ken: Season 2",
    "genres": ["Action", "Adventure", "Fantasy"],
    "tags": ["Urban Fantasy", "Dungeon", "Magic"]
  },
  "items": [ <anime>, … ],
  "total": 214,
  "offset": 0,
  "dataset_version": "2026-11-29"
}
```

`target` is required for the client to score what it is showing: the app computes
every match percentage from `target` and each item's own `genres`/`tags` with the
Kotlin implementation of `get_similar_anime()`, rather than trusting a number off
the wire. `items` must be **ordered by the requested sort**; the client re-ranks
the page for display and applies `min_score`, `min_similarity` and
`exclude_sequels` a second time, defensively.

`<anime>` is the dataset row:

```json
{
  "anime_id": 176496,
  "title": "Ore dake Level Up na Ken: Season 2",
  "english_title": "Solo Leveling Season 2",
  "japanese_title": "俺だけレベルアップな件 Season 2",
  "cover_image": "https://s4.anilist.co/…png",
  "banner_image": null,
  "type": "TV",
  "episodes": 13,
  "status": "FINISHED",
  "source": "OTHER",
  "season": "WINTER",
  "season_year": 2025,
  "studios": ["A-1 Pictures"],
  "genres": ["Action", "Adventure", "Fantasy"],
  "tags": ["Urban Fantasy", "Dungeon", "Magic"],
  "rating": "pg_13",
  "score": 84.0,
  "popularity": 325209,
  "members": 325209,
  "country_of_origin": "JP",
  "is_adult": false,
  "data_source": "anilist",
  "synopsis": "…",
  "site_url": "https://anilist.co/anime/176496"
}
```

## Rules the backend must enforce

These mirror `src/tools.py::get_similar_anime()` exactly. The app repeats them,
but a service that skips one would put rows on screen the algorithm would have
excluded.

1. Never return the seed itself (`anime_id`).
2. **Never return adult content** (`is_adult = true`). The reference defaults to
   `include_adult=True`; this feature does not, and there is no parameter or
   filter that can turn it off.
3. `score >= min_score` (a null score counts as 0).
4. At least one shared genre with the target (after lowercasing/trimming).
5. `genre_similarity = |shared genres| / |target genres|`,
   `tag_similarity = |shared tags| / |target tags|`,
   `similarity = 0.6 × genre + 0.4 × tag`; keep only `similarity > 0.30`
   (the client compares the raw fraction against `min_similarity / 100`).
6. When `exclude_sequels`, skip candidates whose lowercased title shares two or
   more whitespace-separated words with the target's title.
7. Sort by the requested sort (`similarity` | `score` | `popularity` |
   `match_count`), paginate with `limit`/`offset`, and report the filtered
   `total` so the app knows whether "Load more" is worth offering.

Never divide by zero: a target with no genres scores `genre_similarity = 0`; with
no tags, `tag_similarity = 0`.

## Backend implementation (ready to apply to the dataset repo)

Add `api/recommendation.py`, then in `api/main.py`:

```python
from api.recommendation import router as recommendation_router
app.include_router(recommendation_router)
```

```python
"""Recommendation endpoints for the anime catalog.

Implements the same rule as src/tools.py::get_similar_anime() over Supabase,
with server-side filtering so the client only ever downloads one page.
"""
from __future__ import annotations

import os
from typing import Optional

from fastapi import APIRouter, HTTPException
from pydantic import BaseModel, Field

from src.supabase_client import get_supabase_client

router = APIRouter(tags=["recommendations"])

WEIGHT_GENRES = 0.60
WEIGHT_TAGS = 0.40
MIN_SIMILARITY = 0.30
PAGE_SIZE_MAX = 50

ANIME_COLUMNS = (
    "anime_id,title,english_title,japanese_title,type,episodes,status,source,"
    "season,season_year,studios,genres,tags,rating,score,popularity,members,"
    "country_of_origin,is_adult,data_source,synopsis,site_url,"
    "cover_image_large,banner_image"
)


def _row(row: dict) -> dict:
    return {
        "anime_id": row.get("anime_id"),
        "title": row.get("title") or "",
        "english_title": row.get("english_title"),
        "japanese_title": row.get("japanese_title"),
        "cover_image": row.get("cover_image_large"),
        "banner_image": row.get("banner_image"),
        "type": row.get("type"),
        "episodes": row.get("episodes"),
        "status": row.get("status"),
        "source": row.get("source"),
        "season": row.get("season"),
        "season_year": row.get("season_year"),
        "studios": row.get("studios") or [],
        "genres": row.get("genres") or [],
        "tags": row.get("tags") or [],
        "rating": row.get("rating"),
        "score": float(row["score"]) if row.get("score") is not None else None,
        "popularity": row.get("popularity"),
        "members": row.get("members"),
        "country_of_origin": row.get("country_of_origin"),
        "is_adult": bool(row.get("is_adult")),
        "data_source": row.get("data_source"),
        "synopsis": row.get("synopsis"),
        "site_url": row.get("site_url"),
    }


def _normalise(values) -> set[str]:
    return {str(v).strip().lower() for v in (values or []) if str(v).strip()}


def _words(title: Optional[str]) -> set[str]:
    return set((title or "").lower().split())


class FilterBody(BaseModel):
    genres: list[str] = []
    exclude_genres: list[str] = []
    tags: list[str] = []
    exclude_tags: list[str] = []
    types: list[str] = []
    sources: list[str] = []
    seasons: list[str] = []
    years: list[int] = []
    studios: list[str] = []
    statuses: list[str] = []
    countries: list[str] = []
    ratings: list[str] = []
    data_sources: list[str] = []
    min_popularity: Optional[int] = None
    max_popularity: Optional[int] = None


class RecommendationBody(BaseModel):
    seed_anime_id: Optional[int] = None
    genres: list[str] = []
    tags: list[str] = []
    filters: FilterBody = FilterBody()
    min_score: float = 60.0
    min_similarity: float = 30.0
    exclude_sequels: bool = True
    limit: int = Field(default=10, ge=1, le=PAGE_SIZE_MAX)
    offset: int = Field(default=0, ge=0)
    sort: str = "similarity"


def _apply_filters(query, f: FilterBody):
    # Each category is OR inside itself and AND with the others. PostgREST's
    # `overlaps` is the array OR; `contains` is the AND form.
    if f.types:
        query = query.in_("type", f.types)
    if f.sources:
        query = query.in_("source", f.sources)
    if f.seasons:
        query = query.in_("season", f.seasons)
    if f.years:
        query = query.in_("season_year", f.years)
    if f.statuses:
        query = query.in_("status", f.statuses)
    if f.countries:
        query = query.in_("country_of_origin", f.countries)
    if f.ratings:
        query = query.in_("rating", f.ratings)
    if f.data_sources:
        query = query.in_("data_source", f.data_sources)
    if f.studios:
        query = query.overlaps("studios", f.studios)
    if f.genres:
        query = query.overlaps("genres", f.genres)
    if f.tags:
        query = query.overlaps("tags", f.tags)
    if f.exclude_genres:
        query = query.not_.overlaps("genres", f.exclude_genres)
    if f.exclude_tags:
        query = query.not_.overlaps("tags", f.exclude_tags)
    if f.min_popularity is not None:
        query = query.gte("popularity", f.min_popularity)
    if f.max_popularity is not None:
        query = query.lte("popularity", f.max_popularity)
    return query


@router.get("/recommendations/filters")
async def recommendation_filters():
    client = get_supabase_client()
    return client.distinct_filter_values()  # see src/supabase_client.py


@router.get("/anime/search")
async def search_seed(q: str, limit: int = 12):
    client = get_supabase_client()
    return {"items": [_row(r) for r in client.search_anime_rows(q, limit)]}


@router.get("/anime/{anime_id}")
async def one_anime(anime_id: int):
    client = get_supabase_client()
    row = client.anime_row(anime_id)
    if row is None:
        raise HTTPException(status_code=404, detail="No such anime")
    return _row(row)


@router.post("/recommendations")
async def recommendations(body: RecommendationBody):
    client = get_supabase_client()
    seed = client.anime_row(body.seed_anime_id) if body.seed_anime_id else None
    if body.seed_anime_id and seed is None:
        raise HTTPException(status_code=404, detail="Seed anime not in the dataset")

    target_genres = _normalise(seed["genres"] if seed else body.genres)
    target_tags = _normalise(seed["tags"] if seed else body.tags)
    target_title = (seed or {}).get("title")
    target_words = _words(target_title)

    if not target_genres and not target_tags:
        return {"target": {"anime_id": body.seed_anime_id, "title": target_title,
                           "genres": [], "tags": []}, "items": [], "total": 0,
                "offset": body.offset}

    query = client.animes().select(ANIME_COLUMNS)
    query = query.eq("is_adult", False)                       # never optional
    if body.seed_anime_id:
        query = query.neq("anime_id", body.seed_anime_id)
    query = query.gte("score", body.min_score)
    query = _apply_filters(query, body.filters)

    rows = query.execute().data or []

    scored = []
    for row in rows:
        genres = _normalise(row.get("genres"))
        tags = _normalise(row.get("tags"))
        shared_genres = target_genres & genres
        if not shared_genres:
            continue
        if body.exclude_sequels and len(target_words & _words(row.get("title"))) >= 2:
            continue
        genre_similarity = len(shared_genres) / len(target_genres) if target_genres else 0.0
        tag_similarity = len(target_tags & tags) / len(target_tags) if target_tags else 0.0
        similarity = genre_similarity * WEIGHT_GENRES + tag_similarity * WEIGHT_TAGS
        if similarity <= body.min_similarity / 100:
            continue
        scored.append((similarity, row))

    if body.sort == "score":
        scored.sort(key=lambda item: (-(item[1].get("score") or 0), -item[0]))
    elif body.sort == "popularity":
        scored.sort(key=lambda item: (-(item[1].get("popularity") or 0), -item[0]))
    elif body.sort == "match_count":
        scored.sort(key=lambda item: (
            -len(target_genres & _normalise(item[1].get("genres"))),
            -len(target_tags & _normalise(item[1].get("tags"))),
            -item[0],
        ))
    else:
        scored.sort(key=lambda item: -item[0])

    page = scored[body.offset: body.offset + body.limit]
    return {
        "target": {
            "anime_id": body.seed_anime_id,
            "title": target_title,
            "genres": sorted(target_genres),
            "tags": sorted(target_tags),
        },
        "items": [_row(row) for _, row in page],
        "total": len(scored),
        "offset": body.offset,
        "dataset_version": client.active_dataset_version(),
    }
```

The three helpers referenced above (`anime_row`, `search_anime_rows`,
`distinct_filter_values`, `active_dataset_version`) are thin additions to
`src/supabase_client.py` over the existing `animes_active` view; the refresh job
and the RLS policies need no change. `synopsis`, `cover_image_large` and
`banner_image` are the dataset's own column names (see
`supabase/migrations/001_create_anime_tables.sql`).

No Supabase credentials belong in the Android project, and the service-role key
belongs only in the backend's environment.

## Deploying

1. Apply `api/recommendation.py` and the router include on a **feature branch**
   of the dataset repository and open a pull request — never to `main`.
2. Deploy the API (Vercel, as `vercel.json` already describes) with
   `SUPABASE_URL` and `SUPABASE_SERVICE_KEY` set in that environment.
3. Point the app at it:
   ```properties
   # gradle.properties
   anisequelRecommendationApiUrl=https://<deployment>/api/
   ```
   or `./gradlew … -PanisequelRecommendationApiUrl=…`.
4. Rebuild. The rail and the recommendation page stop drawing "not connected".

## Android side

- `domain/recommend/` — the pure engine: normalisation, similarity, filters,
  ranking, explanations. No Android, no Retrofit, no Compose.
- `data/network/Recommendation*` — Retrofit service, DTOs, a client with **no**
  AniList auth interceptor.
- `data/repository/RecommendationRepository.kt` — availability, mapping, and the
  call into the engine.
- `data/repository/RecommendationPreferences.kt` — the applied profile, in
  DataStore.
- `ui/screens/recommend/` — the destination, Home's rail and their view models.
