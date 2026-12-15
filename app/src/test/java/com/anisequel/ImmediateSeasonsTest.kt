package com.anisequel

import com.anisequel.data.model.FuzzyDate
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRelationEdge
import com.anisequel.data.model.MediaRelations
import com.anisequel.data.model.MediaTitle
import com.anisequel.domain.franchise.FranchiseCategory
import com.anisequel.domain.franchise.WatchGraphEdge
import com.anisequel.domain.franchise.franchiseSideRelations
import com.anisequel.domain.franchise.immediateSeasons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Seasons section is the immediate neighbours and nothing else.
 *
 * A season chain is a line: Season 1 -> Season 2 -> Season 3 -> Season 4 ->
 * Season 5. On Season 2's page the section must draw Season 1 and Season 3, not
 * every later season the graph can reach, and not every earlier one. The
 * extended sequence belongs to the watch-order page and the relationships row.
 *
 * These tests pin the resolution in both directions: the subject's own
 * PREQUEL/SEQUEL edges, a neighbour that declares the edge from its side, and
 * the case where AniList attaches more than one direct neighbour and the app
 * must explain the ambiguity instead of picking one by release date. They also
 * pin the two-row ceiling: a long tail of direct sequels must not turn the
 * Info page's Seasons card into a second watch-order list, while the previous
 * season still keeps its place beside one sequel.
 */
class ImmediateSeasonsTest {

    private fun node(
        id: Int,
        title: String,
        type: String = "ANIME",
        format: String? = "TV",
        year: Int? = 2020,
        relations: List<Pair<String, MediaNode>> = emptyList()
    ) = MediaNode(
        id = id,
        type = type,
        title = MediaTitle(romaji = title, english = title),
        format = format,
        episodes = if (type == "MANGA") null else 12,
        chapters = if (type == "MANGA") 100 else null,
        startDate = year?.let { FuzzyDate(year = it, month = 1, day = 1) },
        relations = relations.takeIf { it.isNotEmpty() }?.let { pairs ->
            MediaRelations(edges = pairs.map { (kind, target) ->
                MediaRelationEdge(relationType = kind, node = target)
            })
        }
    )

    private fun season(id: Int, year: Int) = node(id, "Saga $id", year = year)

    private fun MediaNode.withRelations(
        vararg pairs: Pair<String, MediaNode>
    ): MediaNode = copy(
        relations = MediaRelations(
            edges = pairs.map { (kind, target) -> MediaRelationEdge(kind, target) }
        )
    )

    /** A five-season chain, each page declaring its adjacent prequel and sequel. */
    private fun chainedSeasons(): List<MediaNode> {
        val chain = (1..5).map { season(it, 2019 + it) }
        return chain.mapIndexed { index, page ->
            val pairs = buildList {
                chain.getOrNull(index - 1)?.let { add("PREQUEL" to it) }
                chain.getOrNull(index + 1)?.let { add("SEQUEL" to it) }
            }
            page.withRelations(*pairs.toTypedArray())
        }
    }

    private fun pages(vararg pages: MediaNode): List<WatchGraphEdge> =
        pages.flatMap { page ->
            page.relations?.edges.orEmpty().map { WatchGraphEdge(page, it) }
        }

    @Test
    fun `season two shows season one and season three only`() {
        val seasons = chainedSeasons()
        val second = seasons.single { it.id == 2 }
        val visible = immediateSeasons(second, pages(*seasons.toTypedArray())).let {
            (it.previous + it.next).map { neighbour -> neighbour.node.id }
        }

        assertEquals(listOf(1, 3), visible)
        assertFalse("Season 4 is two links away", 4 in visible)
        assertFalse("Season 5 is three links away", 5 in visible)
    }

    @Test
    fun `every season resolves its own immediate neighbours`() {
        val seasons = chainedSeasons()
        val related = pages(*seasons.toTypedArray())
        val expected = mapOf(
            1 to (null to 2),
            2 to (1 to 3),
            3 to (2 to 4),
            4 to (3 to 5),
            5 to (4 to null)
        )

        for (subject in seasons) {
            val resolved = immediateSeasons(subject, related)
            val (previous, next) = expected.getValue(subject.id)
            assertEquals(
                "season ${subject.id} previous",
                listOfNotNull(previous),
                resolved.previous.map { it.node.id }
            )
            assertEquals(
                "season ${subject.id} next",
                listOfNotNull(next),
                resolved.next.map { it.node.id }
            )
            assertFalse("season ${subject.id} is unambiguous", resolved.ambiguous)
        }
    }

    @Test
    fun `a neighbour that declares the edge from its side is still immediate`() {
        // Season 2's page names only its prequel. Season 3's own page says
        // Season 2 is its prequel, which makes Season 3 the next season even
        // though the subject carries no SEQUEL edge for it.
        val first = season(1, 2020)
        val second = season(2, 2021).withRelations("PREQUEL" to first)
        val third = season(3, 2022).withRelations("PREQUEL" to second)

        val resolved = immediateSeasons(second, pages(third))

        assertEquals(listOf(1), resolved.previous.map { it.node.id })
        assertEquals(listOf(3), resolved.next.map { it.node.id })
        val next = resolved.next.single()
        assertEquals("Sequel", next.relationLabel)
        assertEquals(3, next.relationOwner?.id)
        assertEquals("Saga 3 lists this title as its prequel", next.relationProvenance)
        assertFalse(resolved.ambiguous)
    }

    @Test
    fun `parallel direct sequels are reported instead of one being chosen`() {
        // Two works are attached directly as sequels and nothing verifies an
        // order between them. Release dates must not be dressed up as the graph's
        // answer: both are shown and the card says the order is unsettled.
        val subject = season(2, 2021).withRelations(
            "SEQUEL" to season(10, 2024),
            "SEQUEL" to season(11, 2022)
        )

        val resolved = immediateSeasons(subject)

        assertEquals(listOf(11, 10), resolved.next.map { it.node.id })
        assertTrue(
            "the card must be allowed to explain the two direct sequels",
            resolved.ambiguous
        )
        assertTrue(resolved.previous.isEmpty())
    }

    @Test
    fun `three direct sequels show the nearest two and leave the rest to relationships`() {
        val subject = season(2, 2021).withRelations(
            "SEQUEL" to season(3, 2022),
            "SEQUEL" to season(4, 2023),
            "SEQUEL" to season(5, 2024)
        )

        val resolved = immediateSeasons(subject)

        assertEquals(
            "the two-row card shows two sequels, not three or more",
            listOf(3, 4),
            resolved.next.map { it.node.id }
        )
        assertTrue(resolved.previous.isEmpty())
        assertTrue("three direct sequels are still ambiguous", resolved.ambiguous)
        assertEquals("the third sequel is outside the two-row card", 1, resolved.hiddenCount)
        assertTrue(
            "the hidden sequel remains reachable in franchise relationships",
            franchiseSideRelations(subject).any { it.node.id == 5 }
        )
    }

    @Test
    fun `a previous season keeps its slot beside one sequel`() {
        val subject = season(2, 2021).withRelations(
            "PREQUEL" to season(1, 2020),
            "SEQUEL" to season(3, 2022),
            "SEQUEL" to season(4, 2023),
            "SEQUEL" to season(5, 2024)
        )

        val resolved = immediateSeasons(subject)

        assertEquals(listOf(1), resolved.previous.map { it.node.id })
        assertEquals(
            "the card keeps one sequel when the previous season takes the other row",
            listOf(3),
            resolved.next.map { it.node.id }
        )
        assertEquals("one previous plus one sequel is the two-row ceiling", 2, resolved.hiddenCount)
        assertTrue(resolved.ambiguous)
    }

    @Test
    fun `a directly listed grandparent is not the immediate previous season`() {
        // AniList sometimes lists a grandparent directly. The nearer prequel is
        // still the one the spine puts next to the subject.
        val zero = season(0, 2019)
        val first = season(1, 2020).withRelations(
            "PREQUEL" to zero,
            "SEQUEL" to season(2, 2021)
        )
        val second = season(2, 2021).withRelations(
            "PREQUEL" to first,
            "PREQUEL" to zero
        )

        val resolved = immediateSeasons(second, pages(first))

        assertEquals(listOf(1), resolved.previous.map { it.node.id })
        assertFalse(resolved.ambiguous)
    }

    @Test
    fun `no verified neighbour means no seasons card`() {
        val subject = season(2, 2021)

        val resolved = immediateSeasons(subject)

        assertFalse(resolved.hasAny)
        assertFalse(resolved.ambiguous)
    }

    @Test
    fun `the extended chain stays in the relationships row, with its owner`() {
        val seasons = chainedSeasons()
        val second = seasons.single { it.id == 2 }
        val related = pages(*seasons.toTypedArray())

        val immediate = immediateSeasons(second, related)
        assertEquals(listOf(1), immediate.previous.map { it.node.id })
        assertEquals(listOf(3), immediate.next.map { it.node.id })

        val sides = franchiseSideRelations(second, related)
        val shown = sides.map { it.node.id }
        assertFalse("the immediate previous season is in the seasons card", 1 in shown)
        assertFalse("the immediate next season is in the seasons card", 3 in shown)

        // Season 4 is declared both as Season 3's sequel and Season 5's
        // prequel. Both facts are kept: they are different relations with
        // different owners, and collapsing them would have to discard one.
        val fourth = sides.filter { it.node.id == 4 }
        assertEquals(2, fourth.size)
        val fromThird = fourth.single { it.owner.id == 3 }
        assertEquals("SEQUEL", fromThird.relationType)
        assertEquals("Sequel to Saga 3", fromThird.provenanceLabel(second))
        val fromFifth = fourth.single { it.owner.id == 5 }
        assertEquals("PREQUEL", fromFifth.relationType)
        assertEquals("Prequel to Saga 5", fromFifth.provenanceLabel(second))

        val fifth = sides.single { it.node.id == 5 }
        assertEquals(4, fifth.owner.id)
        assertEquals("SEQUEL", fifth.relationType)
        assertEquals("Sequel to Saga 4", fifth.provenanceLabel(second))
    }

    @Test
    fun `a side story keeps its parent in the relationships row`() {
        val first = season(1, 2020)
        val special = node(8, "Saga Special", format = "SPECIAL", year = 2021)
            .withRelations("PARENT" to first)

        assertFalse(
            "a parent is not a previous or next season",
            immediateSeasons(special).hasAny
        )
        val parent = franchiseSideRelations(special).single { it.node.id == 1 }
        assertEquals(FranchiseCategory.PARENT, parent.category)
        assertEquals("Parent", parent.labelFor(special))
    }
}
