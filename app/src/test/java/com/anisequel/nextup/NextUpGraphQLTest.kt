package com.anisequel.nextup

import com.anisequel.data.network.GraphQLQueries
import org.junit.Assert.assertTrue
import org.junit.Test

class NextUpGraphQLTest {

    private val query = GraphQLQueries.GET_NEXT_UP_PLANNING

    @Test
    fun `the Planning query asks only for Planning entries of the requested type`() {
        assertTrue(query.contains("mediaList(userId: \$userId, type: \$type, status: PLANNING)"))
        assertTrue(query.contains("page: \$page"))
        assertTrue(query.contains("perPage: \$perPage"))
        assertTrue(query.contains("hasNextPage"))
    }

    @Test
    fun `the query carries the metadata the deck and filters read`() {
        listOf(
            "description(asHtml: false)",
            "tags",
            "isMediaSpoiler",
            "studios",
            "isMain",
            "episodes",
            "chapters",
            "volumes",
            "seasonYear",
            "averageScore",
            "popularity",
            "endDate",
            "genres",
            "coverImage"
        ).forEach { field ->
            assertTrue("the Planning query must carry $field", query.contains(field))
        }
    }
}
