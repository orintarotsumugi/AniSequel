package com.anisequel.data.model

/**
 * One thing AniList lets the viewer favourite, and the argument its mutation takes.
 *
 * ## Why this is an enum and not a `Boolean`
 *
 * `ToggleFavourite` accepts `animeId`, `mangaId`, `characterId`, `staffId` and
 * `studioId`, and it **rejects a call that names two of them**. The mutation used to
 * be built from an `isManga` flag, because a title was the only thing that could be
 * favourited; a person and a studio are the same call with a different argument, so
 * the flag became the wrong shape: `isManga = false` cannot say "a character".
 *
 * Carrying the argument name on the enum is what keeps the document and the caller
 * from drifting apart - there is one place that knows a studio is `studioId`, and
 * the document builder reads it rather than repeating the mapping.
 *
 * ## Why ids are not globally unique
 *
 * AniList ids are unique per kind, not across them: `Character(1)` and `Staff(1)` are
 * two different people, and `anime/1` and `manga/1` are two different titles. That is
 * the same collision `MediaCoverKey` documents, and it is why the subject travels
 * beside the id everywhere rather than being inferred from it.
 */
enum class FavouriteSubject(val argument: String) {
    ANIME("animeId"),
    MANGA("mangaId"),
    CHARACTER("characterId"),
    STAFF("staffId"),
    STUDIO("studioId");

    /**
     * Whether the flag lives on a title's detail node.
     *
     * A title's confirmed state is patched into `MediaNode` and published to the
     * screens; a person's is patched into the person profile cache, and a studio's is
     * held by its own ViewModel. One write path, three places the answer is kept.
     */
    val isMedia: Boolean get() = this == ANIME || this == MANGA
}
