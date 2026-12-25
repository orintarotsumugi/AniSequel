package com.anisequel.domain.usecase

import com.anisequel.data.model.FollowUser
import java.util.Locale

/**
 * The Social tab's viewpoints, as pure functions over the two lists it holds.
 *
 * ## Why this is not in the composable
 *
 * The tab has two lists - followers and following - and only ever draws one of
 * them, but the relationship between them is what makes the list useful: who
 * follows back, who is mutual, who is one-sided. That answer comes from the pair
 * of ids, not from whichever list happens to be selected, and while it lived
 * inline in `ProfileSocialTab` it could only be checked by reading the
 * composable. Keeping it here lets `SocialPeopleViewsTest` pin the rules
 * without a Compose runtime.
 *
 * The relationship labels are deliberately static strings rather than a
 * function of the selected list: a person in both lists is mutual on both tabs,
 * a person only in followers follows this account on either side, and a person
 * only in following does not follow back on either side.
 */

/** Which slice of the selected list the reader is looking at. */
enum class SocialPeopleFilter {
    /** Everyone in the selected list. */
    EVERYONE,

    /** People in both the followers and the following lists. */
    MUTUALS,

    /** People in the selected list who are not in the other one. */
    ONE_SIDED
}

/** A person's relationship with the profile whose Social tab is open. */
enum class SocialRelationship {
    /** They follow this profile and it follows them. */
    MUTUAL,

    /** They follow this profile, and it does not follow them. */
    FOLLOWS_YOU,

    /** This profile follows them, and they do not follow it. */
    NOT_FOLLOWING_BACK
}

/** The ids of [people], for membership checks against the other list. */
fun followerIdsOf(people: List<FollowUser>): Set<Int> =
    people.mapTo(HashSet(people.size)) { it.id }

/** The ids in both lists: the people whose relationship is two-way. */
fun mutualIds(followerIds: Set<Int>, followingIds: Set<Int>): Set<Int> =
    followerIds.intersect(followingIds)

/**
 * The person's relationship with this profile.
 *
 * Ties break to the list that contains them: an id in both lists is mutual, an
 * id only in [followerIds] follows this profile, and anything else is followed
 * without following back.
 */
fun socialRelationship(
    personId: Int,
    followerIds: Set<Int>,
    followingIds: Set<Int>
): SocialRelationship = when {
    personId in followerIds && personId in followingIds -> SocialRelationship.MUTUAL
    personId in followerIds -> SocialRelationship.FOLLOWS_YOU
    else -> SocialRelationship.NOT_FOLLOWING_BACK
}

/** The badge label printed beside a person's name in a full-width row. */
fun socialRelationshipLabel(relationship: SocialRelationship): String = when (relationship) {
    SocialRelationship.MUTUAL -> "Mutual"
    SocialRelationship.FOLLOWS_YOU -> "Follows you"
    SocialRelationship.NOT_FOLLOWING_BACK -> "Not following back"
}

/**
 * The shorter badge label for a grid card.
 *
 * A three-column card has room for a couple of words under a portrait; the
 * full "Not following back" ellipsizes to a fragment there, so the card says
 * "One-sided" and the row - which has the width for it - keeps the full sentence.
 */
fun socialRelationshipShortLabel(relationship: SocialRelationship): String = when (relationship) {
    SocialRelationship.MUTUAL -> "Mutual"
    SocialRelationship.FOLLOWS_YOU -> "Follows you"
    SocialRelationship.NOT_FOLLOWING_BACK -> "One-sided"
}

/**
 * [people] narrowed to the selected [filter].
 *
 * `ONE_SIDED` is the complement of `MUTUALS` rather than a set difference against
 * the selected list's side: the two halves are fetched independently and may be
 * a moment out of step during a refresh, and "not mutual" is the honest answer
 * for a person whose other direction is not currently known to be one-sided.
 */
fun socialPeopleFiltered(
    people: List<FollowUser>,
    followerIds: Set<Int>,
    followingIds: Set<Int>,
    filter: SocialPeopleFilter
): List<FollowUser> = when (filter) {
    SocialPeopleFilter.EVERYONE -> people
    SocialPeopleFilter.MUTUALS ->
        people.filter { it.id in followerIds && it.id in followingIds }
    SocialPeopleFilter.ONE_SIDED ->
        people.filter { !(it.id in followerIds && it.id in followingIds) }
}

/**
 * [people] narrowed by [searchQuery] and ordered by [sortByName].
 *
 * `Locale.ROOT`, not the default: the name is somebody else's identifier, not a
 * word being read aloud, and Turkish would otherwise sort every name containing
 * an `i` to the end of the grid. Search only narrows; it never reorders, because
 * a reader searching a name they already know is looking for that person, not
 * for a new order of everyone else.
 */
fun socialPeopleSearched(
    people: List<FollowUser>,
    searchQuery: String,
    sortByName: Boolean
): List<FollowUser> {
    val query = searchQuery.trim()
    val matches = if (query.isEmpty()) {
        people
    } else {
        people.filter { it.name.contains(query, ignoreCase = true) }
    }
    return if (sortByName) matches.sortedBy { it.name.lowercase(Locale.ROOT) } else matches
}

/** The full view pipeline: filter, then search, then optional A-Z. */
fun socialPeopleView(
    people: List<FollowUser>,
    followerIds: Set<Int>,
    followingIds: Set<Int>,
    filter: SocialPeopleFilter,
    searchQuery: String,
    sortByName: Boolean
): List<FollowUser> = socialPeopleSearched(
    people = socialPeopleFiltered(people, followerIds, followingIds, filter),
    searchQuery = searchQuery,
    sortByName = sortByName
)
