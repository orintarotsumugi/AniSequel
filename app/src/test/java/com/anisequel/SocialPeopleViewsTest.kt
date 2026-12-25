package com.anisequel

import com.anisequel.data.model.FollowUser
import com.anisequel.domain.usecase.SocialPeopleFilter
import com.anisequel.domain.usecase.SocialRelationship
import com.anisequel.domain.usecase.followerIdsOf
import com.anisequel.domain.usecase.mutualIds
import com.anisequel.domain.usecase.socialPeopleFiltered
import com.anisequel.domain.usecase.socialPeopleSearched
import com.anisequel.domain.usecase.socialPeopleView
import com.anisequel.domain.usecase.socialRelationship
import com.anisequel.domain.usecase.socialRelationshipLabel
import com.anisequel.domain.usecase.socialRelationshipShortLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Social tab's views and relationship badges.
 *
 * Followers and following are fetched independently, so a person can be in one
 * list, the other, or both. Those three cases are what the Mutuals and One-sided
 * viewpoints and the badge labels answer; splitting them out of the composable
 * is what lets these assertions run in a plain JVM test instead of by reading
 * the grid.
 */
class SocialPeopleViewsTest {

    private val alice = FollowUser(1, "alice")
    private val bob = FollowUser(2, "Bob")
    private val carol = FollowUser(3, "carol")
    private val dave = FollowUser(4, "Dave")

    @Test
    fun `a person in both lists is mutual and one in a single list is not`() {
        val followerIds = setOf(alice.id, bob.id)
        val followingIds = setOf(bob.id, carol.id)

        assertEquals(SocialRelationship.MUTUAL, socialRelationship(bob.id, followerIds, followingIds))
        assertEquals(SocialRelationship.FOLLOWS_YOU, socialRelationship(alice.id, followerIds, followingIds))
        assertEquals(
            SocialRelationship.NOT_FOLLOWING_BACK,
            socialRelationship(carol.id, followerIds, followingIds)
        )
        assertEquals("Mutual", socialRelationshipLabel(SocialRelationship.MUTUAL))
        assertEquals("Follows you", socialRelationshipLabel(SocialRelationship.FOLLOWS_YOU))
        assertEquals(
            "Not following back",
            socialRelationshipLabel(SocialRelationship.NOT_FOLLOWING_BACK)
        )
        assertEquals("One-sided", socialRelationshipShortLabel(SocialRelationship.NOT_FOLLOWING_BACK))
        assertEquals("Mutual", socialRelationshipShortLabel(SocialRelationship.MUTUAL))
    }

    @Test
    fun `mutual ids are the intersection of the two lists`() {
        val followers = listOf(alice, bob)
        val following = listOf(bob, carol)

        assertEquals(
            setOf(bob.id),
            mutualIds(followerIdsOf(followers), followerIdsOf(following))
        )
        assertTrue(mutualIds(emptySet(), followerIdsOf(following)).isEmpty())
    }

    @Test
    fun `the mutuals filter keeps only the people in both lists`() {
        val people = listOf(alice, bob, carol)

        assertEquals(
            listOf(bob),
            socialPeopleFiltered(
                people = people,
                followerIds = setOf(alice.id, bob.id),
                followingIds = setOf(bob.id, carol.id),
                filter = SocialPeopleFilter.MUTUALS
            )
        )
    }

    @Test
    fun `the one-sided filter is the complement of mutuals`() {
        val people = listOf(alice, bob, carol)

        assertEquals(
            listOf(alice, carol),
            socialPeopleFiltered(
                people = people,
                followerIds = setOf(alice.id, bob.id),
                followingIds = setOf(bob.id, carol.id),
                filter = SocialPeopleFilter.ONE_SIDED
            )
        )
    }

    @Test
    fun `everyone keeps the server order until A-Z is switched on`() {
        val people = listOf(carol, alice, bob)

        assertEquals(
            listOf(carol, alice, bob),
            socialPeopleSearched(people, searchQuery = "", sortByName = false)
        )
        assertEquals(
            listOf(alice, bob, carol),
            socialPeopleSearched(people, searchQuery = "", sortByName = true)
        )
    }

    @Test
    fun `search narrows case-insensitively without reordering`() {
        val people = listOf(carol, dave, alice)

        // "a" matches carol and Dave and alice; the original order is kept.
        assertEquals(
            listOf(carol, dave, alice),
            socialPeopleSearched(people, searchQuery = "A", sortByName = false)
        )
        assertEquals(
            listOf(dave),
            socialPeopleSearched(people, searchQuery = "  DAV  ", sortByName = false)
        )
        assertTrue(socialPeopleSearched(people, searchQuery = "nobody", sortByName = true).isEmpty())
    }

    @Test
    fun `the full view applies filter before search and sort`() {
        val followers = listOf(alice, bob, carol)
        val view = socialPeopleView(
            people = followers,
            followerIds = setOf(alice.id, bob.id),
            followingIds = setOf(bob.id, carol.id),
            filter = SocialPeopleFilter.MUTUALS,
            searchQuery = "b",
            sortByName = true
        )

        assertEquals(listOf(bob), view)
    }
}
