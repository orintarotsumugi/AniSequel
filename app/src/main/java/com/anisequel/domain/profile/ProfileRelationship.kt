package com.anisequel.domain.profile

/**
 * How the viewer is connected to the person whose profile is on screen.
 *
 * AniList reports the two directions separately - whether the viewer follows
 * this person, and whether this person follows the viewer - and the header's
 * follow button alone only ever states the first one. This is the viewer's
 * answer to "and what do they do back?", shown beside the username as a small
 * badge (see `ProfileHeaderCard`).
 *
 * [NONE] is a real answer, not a missing one: no badge is drawn. It covers the
 * viewer's own profile, a signed-out session, the demo, and a stranger neither
 * side follows - four cases that look identical from the badge's side of the
 * screen, which is exactly why they share an arm.
 */
enum class ProfileRelationship(val displayName: String) {
    /** Both directions held: the viewer follows them and they follow back. */
    MUTUAL("Mutual"),

    /** The viewer follows them; they do not follow back. */
    FOLLOWING("Following"),

    /** They follow the viewer; the viewer does not follow back. */
    FOLLOWED_BY("Follows you"),

    /**
     * The viewer asked to follow an account that requires approval and is
     * still waiting. AniList has no field for a pending request on the user -
     * [com.anisequel.data.model.FollowRelationship] answers only the two
     * direction flags - so this state is inferred from the toggle's own
     * answer: the viewer asked to follow and the server did not set the flag,
     * which for an approval-required account means a request, not a follow.
     */
    REQUESTED("Requested"),

    /** No relationship to state. Nothing is drawn. */
    NONE("");

    /** Whether there is a badge worth drawing for this state. */
    val isShown: Boolean get() = this != NONE
}

/**
 * The relationship for one pair of direction flags.
 *
 * The direction AniList uses, stated once because every caller has to agree on
 * it: `isFollowing` is "the viewer follows this person", `isFollower` is
 * "this person follows the viewer". Swapping them would label a follower as
 * followed - the one direction pair a reader cannot sanity-check from the
 * follow button.
 *
 * Nulls read as false. They arrive when the viewer is signed out or the
 * profile is a demo, where AniList omits both flags - and those cases are
 * [NONE] anyway, so the collapse cannot invent a badge: the worst a null can
 * do is hide one, never fabricate one.
 *
 * [isOwnProfile] and [isSignedIn] are explicit rather than inferred from the
 * flags because AniList's self flags are not an empty-pair guarantee worth
 * relying on across versions; a badge on your own profile would be a claim
 * about a relationship with yourself.
 */
fun profileRelationship(
    isFollowing: Boolean?,
    isFollower: Boolean?,
    followRequested: Boolean = false,
    isOwnProfile: Boolean = false,
    isSignedIn: Boolean = true
): ProfileRelationship {
    if (isOwnProfile || !isSignedIn) return ProfileRelationship.NONE
    val following = isFollowing == true
    val follower = isFollower == true
    if (followRequested && !following) return ProfileRelationship.REQUESTED
    return when {
        following && follower -> ProfileRelationship.MUTUAL
        following -> ProfileRelationship.FOLLOWING
        follower -> ProfileRelationship.FOLLOWED_BY
        else -> ProfileRelationship.NONE
    }
}
