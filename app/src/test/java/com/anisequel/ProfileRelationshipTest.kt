package com.anisequel

import com.anisequel.domain.profile.ProfileRelationship
import com.anisequel.domain.profile.profileRelationship
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The badge beside the username, as a pure rule.
 *
 * AniList reports the two directions separately and the header used to derive
 * both into one follow button, which is how "Follows you" stayed invisible and
 * a mutual could read as a plain follow. The mapping is pinned here because
 * every caller has to agree on which flag points which way: swapping them
 * would label a follower as followed, and no screenshot test would notice -
 * the badge would just be confidently wrong.
 */
class ProfileRelationshipTest {

    @Test
    fun `all four direction combinations map to their label`() {
        assertEquals(
            ProfileRelationship.MUTUAL,
            profileRelationship(isFollowing = true, isFollower = true)
        )
        assertEquals(
            ProfileRelationship.FOLLOWING,
            profileRelationship(isFollowing = true, isFollower = false)
        )
        assertEquals(
            ProfileRelationship.FOLLOWED_BY,
            profileRelationship(isFollowing = false, isFollower = true)
        )
        assertEquals(
            ProfileRelationship.NONE,
            profileRelationship(isFollowing = false, isFollower = false)
        )
    }

    @Test
    fun `the labels say what the states mean`() {
        assertEquals("Mutual", ProfileRelationship.MUTUAL.displayName)
        assertEquals("Following", ProfileRelationship.FOLLOWING.displayName)
        assertEquals("Follows you", ProfileRelationship.FOLLOWED_BY.displayName)
        assertEquals("Requested", ProfileRelationship.REQUESTED.displayName)
    }

    @Test
    fun `a pending request outranks not-following but never following`() {
        // Asked, not yet accepted: the viewer does not follow them yet, and
        // saying so is the whole point of the arm.
        assertEquals(
            ProfileRelationship.REQUESTED,
            profileRelationship(
                isFollowing = false,
                isFollower = false,
                followRequested = true
            )
        )
        // They follow back while the request waits: still Requested - only
        // one direction is actually held.
        assertEquals(
            ProfileRelationship.REQUESTED,
            profileRelationship(
                isFollowing = false,
                isFollower = true,
                followRequested = true
            )
        )
        // Accepted: the request is spent, the follow is real.
        assertEquals(
            ProfileRelationship.FOLLOWING,
            profileRelationship(
                isFollowing = true,
                isFollower = false,
                followRequested = true
            )
        )
    }

    @Test
    fun `own profile and signed out never show a badge`() {
        assertEquals(
            ProfileRelationship.NONE,
            profileRelationship(isFollowing = true, isFollower = true, isOwnProfile = true)
        )
        assertEquals(
            ProfileRelationship.NONE,
            profileRelationship(isFollowing = false, isFollower = true, isSignedIn = false)
        )
        assertEquals(
            ProfileRelationship.NONE,
            profileRelationship(
                isFollowing = false,
                isFollower = false,
                followRequested = true,
                isSignedIn = false
            )
        )
    }

    @Test
    fun `missing flags invent nothing`() {
        // Nulls are what AniList sends signed out and in the demo. They must
        // collapse to no badge, never to a guessed direction.
        assertEquals(
            ProfileRelationship.NONE,
            profileRelationship(isFollowing = null, isFollower = null)
        )
        assertEquals(
            ProfileRelationship.NONE,
            profileRelationship(isFollowing = null, isFollower = false)
        )
    }

    @Test
    fun `only NONE hides the badge`() {
        ProfileRelationship.entries.forEach { relationship ->
            assertEquals(relationship != ProfileRelationship.NONE, relationship.isShown)
        }
        assertFalse(ProfileRelationship.NONE.isShown)
        assertTrue(ProfileRelationship.MUTUAL.isShown)
    }
}
