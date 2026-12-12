package com.anisequel

import com.anisequel.data.model.FuzzyDate
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRelationEdge
import com.anisequel.data.model.MediaRelations
import com.anisequel.data.model.MediaTitle
import com.anisequel.domain.franchise.FranchiseCategory
import com.anisequel.domain.franchise.SeasonPosition
import com.anisequel.domain.franchise.WatchGraphEdge
import com.anisequel.domain.franchise.WatchOrderMode
import com.anisequel.domain.franchise.buildWatchOrder
import com.anisequel.domain.franchise.franchiseCategoryOf
import com.anisequel.domain.franchise.franchiseGroups
import com.anisequel.domain.franchise.franchiseSeasons
import com.anisequel.domain.franchise.franchiseSideRelations
import com.anisequel.domain.franchise.seasonPositionAt
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The relationship graph's ownership contract, pinned.
 *
 * Every assertion here is about a fact AniList stated and the app must not
 * silently move: which media owned an edge, which enum it used, and which
 * season a discovered work actually belongs to. The failures are the ones a
 * reader notices immediately - a fourth season labelled "Up next" on the
 * second season's page, or a side story attached to season one shown as
 * season two's own - so each test is the regression, not a preference.
 */
class FranchiseRelationOwnershipTest {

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

    private fun season(id: Int, name: String, year: Int) = node(id, name, year = year)

    private fun MediaNode.withRelations(
        vararg pairs: Pair<String, MediaNode>
    ): MediaNode = copy(
        relations = MediaRelations(
            edges = pairs.map { (kind, target) -> MediaRelationEdge(kind, target) }
        )
    )

    private fun subjectEdges(subject: MediaNode): List<WatchGraphEdge> =
        subject.relations?.edges.orEmpty().map { WatchGraphEdge(subject, it) }

    private fun pages(vararg pages: MediaNode): List<WatchGraphEdge> =
        pages.flatMap { page ->
            page.relations?.edges.orEmpty().map { WatchGraphEdge(page, it) }
        }

    // ---- Test A: the four-season chain ---------------------------------------

    @Test
    fun `a four season chain places every season and only the immediate one is next`() {
        val first = season(1, "Saga", 2020)
        val second = season(2, "Saga II", 2021)
        val third = season(3, "Saga III", 2022)
        val fourth = season(4, "Saga IV", 2023)
        val subject = second.withRelations(
            "PREQUEL" to first,
            "SEQUEL" to third
        )
        val expansion = pages(
            first.withRelations("SEQUEL" to second),
            third.withRelations("PREQUEL" to second, "SEQUEL" to fourth)
        )
        val graph = subjectEdges(subject) + expansion

        val order = buildWatchOrder(subject, graph)
        assertEquals(listOf(1, 2, 3, 4), order.entries.map { it.node.id })

        assertEquals(SeasonPosition.BEFORE, order.entries.seasonPositionAt(0))
        assertEquals(SeasonPosition.CURRENT, order.entries.seasonPositionAt(1))
        assertEquals(SeasonPosition.NEXT, order.entries.seasonPositionAt(2))
        assertEquals(SeasonPosition.LATER, order.entries.seasonPositionAt(3))

        assertEquals(
            "the immediate next season is the subject's own direct sequel",
            FranchiseCategory.SEQUEL,
            order.entries[2].relationToSubject
        )
        assertNull(
            "season four is not the second season's direct sequel",
            order.entries[3].relationToSubject
        )
        assertEquals(third.id, order.entries[3].relationOwner?.id)
        assertEquals("Sequel to Saga III", order.entries[3].relationProvenance)
        assertNotEquals(
            "the fourth season must not keep Season 2 as its owner",
            second.id,
            order.entries[3].relationOwner?.id
        )

        val seasons = franchiseSeasons(subject, expansion)
        assertEquals(listOf(1, 2, 3, 4), seasons.map { it.node.id })
        assertEquals(SeasonPosition.NEXT, seasons.seasonPositionAt(2))
        assertEquals(SeasonPosition.LATER, seasons.seasonPositionAt(3))
    }

    // ---- Test B: a side story owned by an earlier season ---------------------

    @Test
    fun `a side story filed against season one keeps season one as its owner`() {
        val first = season(1, "Saga", 2020)
        val second = season(2, "Saga II", 2021)
        val special = node(5, "Saga Special", format = "SPECIAL", year = 2020)
        val firstPage = first.withRelations(
            "SEQUEL" to second,
            "SIDE_STORY" to special
        )
        val subject = second.withRelations("PREQUEL" to firstPage)
        val expansion = pages(firstPage)

        val side = franchiseSideRelations(subject, expansion).single {
            it.node.id == special.id
        }
        assertFalse(side.isDirectFrom(subject))
        assertEquals(first.id, side.owner.id)
        assertEquals("SIDE_STORY", side.relationType)
        assertEquals("Side story of Saga", side.provenanceLabel(subject))
        assertTrue(
            "side material is not a verified season",
            franchiseSeasons(subject, expansion).none { it.node.id == special.id }
        )
    }

    // ---- Test C: an adaptation owned by season three -------------------------

    @Test
    fun `a source work owned by season three is never season two's source`() {
        val first = season(1, "Saga", 2020)
        val second = season(2, "Saga II", 2021)
        val third = season(3, "Saga III", 2022)
        val manga = node(9, "Saga Manga", type = "MANGA", format = "MANGA")
        val thirdPage = third.withRelations(
            "PREQUEL" to second,
            "SOURCE" to manga
        )
        val subject = second.withRelations(
            "PREQUEL" to first,
            "SEQUEL" to third
        )
        val expansion = pages(thirdPage)

        val source = franchiseSideRelations(subject, expansion).single {
            it.node.id == manga.id
        }
        assertFalse(source.isDirectFrom(subject))
        assertEquals(third.id, source.owner.id)
        assertEquals("SOURCE", source.relationType)
        assertEquals(FranchiseCategory.ADAPTATION, source.category)
        assertEquals("Source", source.labelFor(subject))
        assertEquals(
            "Source material for Saga III",
            source.provenanceLabel(subject)
        )
        assertTrue(
            "a cross-medium source is not a viewing position",
            franchiseSeasons(subject, expansion).none { it.node.id == manga.id }
        )
    }

    // ---- Test D: ADAPTATION and SOURCE survive every stage -------------------

    @Test
    fun `adaptation and source keep their own enum and their own direction`() {
        val anime = node(1, "Saga Anime", type = "ANIME")
        val manga = node(2, "Saga Manga", type = "MANGA", format = "MANGA")
        val animePage = anime.withRelations("SOURCE" to manga)
        val mangaPage = manga.withRelations("ADAPTATION" to anime)

        val fromAnime = franchiseSideRelations(animePage).single()
        assertEquals("SOURCE", fromAnime.relationType)
        assertEquals("Source", fromAnime.labelFor(animePage))
        assertNull(fromAnime.provenanceLabel(animePage))

        val fromManga = franchiseSideRelations(mangaPage).single()
        assertEquals("ADAPTATION", fromManga.relationType)
        assertEquals("Adaptation", fromManga.labelFor(mangaPage))
        assertNull(fromManga.provenanceLabel(mangaPage))

        // The same raw value survives a graph expansion owned by a neighbour.
        val third = season(3, "Saga III", 2022)
        val subject = season(2, "Saga II", 2021).withRelations("SEQUEL" to third)
        val indirect = franchiseSideRelations(
            subject,
            pages(third.withRelations("SOURCE" to manga))
        ).single()
        assertEquals("SOURCE", indirect.relationType)
        assertEquals(
            "Source material for Saga III",
            indirect.provenanceLabel(subject)
        )
    }

    // ---- Test E: the same numeric id in two namespaces -----------------------

    @Test
    fun `an anime and a manga sharing a numeric id stay two titles`() {
        val anime = node(100, "Saga", type = "ANIME")
        val manga = node(100, "Saga", type = "MANGA", format = "MANGA")
        val subject = anime.withRelations("ADAPTATION" to manga)

        val relation = franchiseSideRelations(subject).single()

        assertEquals(100, relation.node.id)
        assertEquals("MANGA", relation.node.type)
        assertNotEquals(
            "the subject and its manga adaptation are different namespaces",
            subject.type,
            relation.node.type
        )
    }

    // ---- Test F: side stories and spin-offs are not seasons ------------------

    @Test
    fun `side stories and spin-offs are optional, and a parent stays a parent`() {
        val first = season(1, "Saga", 2020)
        val second = season(2, "Saga II", 2021)
        val special = node(5, "Saga Special", format = "SPECIAL", year = 2020)
        val spinOff = node(6, "Saga: Another Story", year = 2020)
        val subject = first.withRelations(
            "SEQUEL" to second,
            "SIDE_STORY" to special,
            "SPIN_OFF" to spinOff
        )

        val order = buildWatchOrder(subject, subjectEdges(subject))
        assertEquals(listOf(1, 2), order.entries.filter { it.certain }.map { it.node.id })
        assertFalse(order.entries.single { it.node.id == special.id }.certain)
        assertFalse(order.entries.single { it.node.id == spinOff.id }.certain)

        val sides = franchiseSideRelations(subject)
        assertTrue(sides.any {
            it.node.id == special.id &&
                it.category == FranchiseCategory.SIDE_STORY &&
                it.isDirectFrom(subject)
        })
        assertTrue(sides.any {
            it.node.id == spinOff.id &&
                it.category == FranchiseCategory.SPIN_OFF &&
                it.isDirectFrom(subject)
        })

        // A side story's own PARENT is the spine's head, and the card says so.
        val sideStory = node(8, "Saga: Side Tales", format = "OVA", year = 2021)
            .withRelations("PARENT" to first)
        val seasons = franchiseSeasons(sideStory)
        assertEquals(listOf(1, 8), seasons.map { it.node.id })
        assertEquals("Parent", seasons.first { it.node.id == first.id }.relationLabel)
        assertEquals(SeasonPosition.CURRENT, seasons.seasonPositionAt(1))
    }

    // ---- Test G: alternatives and summaries never enter the spine ------------

    @Test
    fun `alternative versions and summaries stay off the verified spine`() {
        val first = season(1, "Saga", 2020)
        val second = season(2, "Saga II", 2021)
        val alternative = node(7, "Saga: The Retelling", year = 2022)
        val recap = node(8, "Saga Recap", format = "SPECIAL", year = 2022)
        val subject = first.withRelations(
            "SEQUEL" to second,
            "ALTERNATIVE" to alternative,
            "SUMMARY" to recap
        )

        val seasons = franchiseSeasons(subject)
        assertEquals(listOf(1, 2), seasons.map { it.node.id })

        val order = buildWatchOrder(subject, subjectEdges(subject))
        assertFalse(order.entries.any { it.node.id == alternative.id })
        assertFalse(order.entries.any { it.node.id == recap.id })

        val sides = franchiseSideRelations(subject)
        assertEquals(
            FranchiseCategory.ALTERNATIVE,
            sides.single { it.node.id == alternative.id }.category
        )
        assertEquals(
            "a summary is a relation, not a season",
            FranchiseCategory.OTHER,
            sides.single { it.node.id == recap.id }.category
        )
    }

    // ---- Test H: cycles do not crash or lose entries -------------------------

    @Test
    fun `a cyclic graph terminates with every entry exactly once`() {
        val first = season(1, "Saga", 2020)
        val second = season(2, "Saga II", 2021)
        val firstPage = first.withRelations("SEQUEL" to second)
        val secondPage = second.withRelations("SEQUEL" to first)
        val order = buildWatchOrder(
            firstPage,
            subjectEdges(firstPage) + pages(secondPage),
            mode = WatchOrderMode.RECOMMENDED
        )

        assertEquals(listOf(1, 2), order.entries.map { it.node.id }.sorted())
        assertEquals(2, order.entries.size)
        assertFalse(
            "a loop cannot establish a position, so neither member may claim one",
            order.entries.single { it.node.id == second.id }.certain
        )

        // A self-loop is not a relation to another work and is dropped.
        val selfLoop = first.withRelations("SEQUEL" to first)
        assertEquals(
            listOf(1),
            buildWatchOrder(selfLoop, subjectEdges(selfLoop)).entries.map { it.node.id }
        )
    }

    // ---- Test I: missing data and unknown relation types ---------------------

    @Test
    fun `missing dates, typed nodes and unknown relation types stay honest`() {
        val undated = MediaNode(
            id = 5,
            title = MediaTitle(romaji = "Undated"),
            type = null,
            startDate = null
        )
        val first = season(1, "Saga", 2020)
        val subject = first.withRelations(
            "SEQUEL" to undated,
            "SOME_FUTURE_TYPE" to node(6, "Mystery")
        )

        assertEquals(FranchiseCategory.OTHER, franchiseCategoryOf("SOME_FUTURE_TYPE"))
        val groups = franchiseGroups(subject)
        assertEquals(
            "an unknown enum is preserved under its own spelling",
            "Some future type",
            groups.single { it.category == FranchiseCategory.OTHER }
                .relations.single { it.node.id == 6 }
                .labelFor(subject)
        )

        val order = buildWatchOrder(subject, subjectEdges(subject))
        assertEquals("an unknown type is not sequenced", listOf(1, 5), order.entries.map { it.node.id })
        assertTrue(
            "a null type reads as anime everywhere else, so it stays a season",
            order.entries.single { it.node.id == undated.id }.certain
        )
    }

    // ---- Test J: the relation enum version is still requested ----------------

    @Test
    fun `relation queries keep the version two enum that exposes SOURCE`() {
        val queries = File(
            findProjectRoot(),
            "app/src/main/java/com/anisequel/data/network/GraphQLQueries.kt"
        )
        assertTrue(
            "could not read ${queries.path}; a source guard passing on a missing " +
                "file is the failure it exists to prevent",
            queries.isFile
        )
        val text = queries.readText()
        val versions = Regex("""relationType\s*\(\s*version\s*:\s*2\s*\)""")
            .findAll(text)
            .count()
        assertTrue(
            "both the detail and list relation documents must ask version 2, " +
                "or SOURCE collapses back into ADAPTATION: found $versions",
            versions >= 2
        )
        assertFalse(
            "version 1 cannot distinguish source material from adaptation",
            Regex("""relationType\s*\(\s*version\s*:\s*1\s*\)""").containsMatchIn(text)
        )
    }

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }

    // ---- Test K: direct evidence wins without deleting other evidence -------

    @Test
    fun `a direct edge wins the card while another owner's path is retained`() {
        val first = season(1, "Saga", 2020)
        val second = season(2, "Saga II", 2021)
        val sharedSpecial = node(5, "Saga Special", format = "SPECIAL", year = 2020)
        val onlyFirstSpecial = node(6, "Season One Special", format = "SPECIAL", year = 2020)
        val firstPage = first.withRelations(
            "SEQUEL" to second,
            "SIDE_STORY" to sharedSpecial,
            "SIDE_STORY" to onlyFirstSpecial
        )
        val subject = second.withRelations(
            "PREQUEL" to firstPage,
            "SIDE_STORY" to sharedSpecial
        )
        val expansion = pages(firstPage)

        val shared = franchiseSideRelations(subject, expansion).single {
            it.node.id == sharedSpecial.id
        }
        assertTrue(
            "the subject's own edge decides the label",
            shared.isDirectFrom(subject)
        )
        assertEquals(subject.id, shared.owner.id)
        assertTrue(
            "the other season's path is retained as provenance, not deleted",
            shared.otherOwners.any { it.id == first.id }
        )

        val onlyFirst = franchiseSideRelations(subject, expansion).single {
            it.node.id == onlyFirstSpecial.id
        }
        assertFalse(onlyFirst.isDirectFrom(subject))
        assertEquals(first.id, onlyFirst.owner.id)
        assertEquals("Side story of Saga", onlyFirst.provenanceLabel(subject))
    }

    // ---- Test L: no arbitrary next-season claim ------------------------------

    @Test
    fun `only the verified immediate successor is labelled up next`() {
        val first = season(1, "Saga", 2020)
        val second = season(2, "Saga II", 2021)
        val third = season(3, "Saga III", 2022)
        val fourth = season(4, "Saga IV", 2023)
        val subject = second.withRelations(
            "PREQUEL" to first,
            "SEQUEL" to third
        )
        val expansion = pages(third.withRelations("SEQUEL" to fourth))
        val order = buildWatchOrder(subject, subjectEdges(subject) + expansion)

        assertEquals(SeasonPosition.NEXT, order.entries.seasonPositionAt(2))
        assertEquals(SeasonPosition.LATER, order.entries.seasonPositionAt(3))
        assertEquals(
            1,
            order.entries.indices.count { order.entries.seasonPositionAt(it) == SeasonPosition.NEXT }
        )

        // When the subject is last, nothing can be "up next".
        val last = buildWatchOrder(
            fourth,
            subjectEdges(fourth.withRelations("PREQUEL" to third)) + expansion
        )
        assertFalse(
            last.entries.indices.any {
                last.entries.seasonPositionAt(it) == SeasonPosition.NEXT
            }
        )
    }
}
