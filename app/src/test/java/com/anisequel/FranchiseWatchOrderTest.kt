package com.anisequel

import com.anisequel.data.model.FuzzyDate
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRelationEdge
import com.anisequel.data.model.MediaRelations
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.SimpleMediaListEntry
import com.anisequel.domain.franchise.FranchiseCategory
import com.anisequel.domain.franchise.WatchGraphEdge
import com.anisequel.domain.franchise.WatchOrderMode
import com.anisequel.domain.franchise.buildWatchOrder
import com.anisequel.domain.franchise.candidateSimilarity
import com.anisequel.domain.franchise.franchiseCategoryOf
import com.anisequel.domain.franchise.franchiseGroups
import com.anisequel.domain.franchise.franchiseSideRelations
import com.anisequel.domain.franchise.immediateSeasons
import com.anisequel.domain.franchise.hasVerifiedSpineLinkTo
import com.anisequel.domain.franchise.isCompletedEntry
import com.anisequel.domain.franchise.titleSimilarity
import com.anisequel.domain.franchise.watchCompletionEdit
import com.anisequel.ui.components.detail.info.WatchOrderFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The franchise card's grouping and the watch order's sequencing, pinned.
 *
 * ## Why these are requirements and not preferences
 *
 * Every assertion here is a promise the feature makes with AniList's data: a
 * relation type is never read as a format, a manga never enters an anime's
 * sequence, the same title never appears twice under two arcs, an unverified
 * lookalike is never sequenced, and the default order is the recommended one.
 * Each was a real failure shape before this layer existed - the recap film in
 * the spine, the alternative telling watched as a continuation - so the test
 * that fails without the rule is the deliverable.
 */
class FranchiseWatchOrderTest {

    private fun node(
        id: Int,
        title: String,
        type: String = "ANIME",
        format: String? = "TV",
        year: Int? = 2020,
        episodes: Int? = 12,
        status: String? = null,
        progress: Int? = null,
        chapters: Int? = null,
        relations: List<Pair<String, MediaNode>> = emptyList()
    ) = MediaNode(
        id = id,
        type = type,
        title = MediaTitle(romaji = title, english = title),
        format = format,
        episodes = episodes,
        chapters = chapters,
        startDate = year?.let { FuzzyDate(year = it, month = 1, day = 1) },
        relations = relations.takeIf { it.isNotEmpty() }?.let { pairs ->
            MediaRelations(edges = pairs.map { (kind, target) ->
                MediaRelationEdge(relationType = kind, node = target)
            })
        },
        mediaListEntry = status?.let {
            SimpleMediaListEntry(status = it, progress = progress, mediaId = id)
        }
    )

    private fun season(id: Int, name: String, year: Int) =
        node(id, name, year = year)

    private fun subjectEdges(subject: MediaNode): List<WatchGraphEdge> =
        subject.relations?.edges.orEmpty().map { WatchGraphEdge(subject, it) }

    @Test
    fun `categories come from the relation type and never the format`() {
        // A movie AniList calls a sequel is a sequel; a TV season it calls a
        // side story is optional. Reading the format as the relationship put
        // both in the wrong place.
        assertEquals(FranchiseCategory.SEQUEL, franchiseCategoryOf("SEQUEL"))
        assertEquals(FranchiseCategory.SIDE_STORY, franchiseCategoryOf("SIDE_STORY"))
        assertEquals(FranchiseCategory.ADAPTATION, franchiseCategoryOf("ADAPTATION"))
        assertEquals(FranchiseCategory.ADAPTATION, franchiseCategoryOf("SOURCE"))
        assertEquals(FranchiseCategory.OTHER, franchiseCategoryOf("COMPILATION"))
        assertEquals(FranchiseCategory.OTHER, franchiseCategoryOf(null))

        val movieSequel = node(2, "Saga Movie", format = "MOVIE")
        val tvSideStory = node(3, "Saga Shorts", format = "TV")
        val subject = node(
            1, "Saga",
            relations = listOf("SEQUEL" to movieSequel, "SIDE_STORY" to tvSideStory)
        )
        val labels = franchiseGroups(subject).map { it.category }
        assertEquals(listOf(FranchiseCategory.SEQUEL, FranchiseCategory.SIDE_STORY), labels)
    }

    @Test
    fun `the same title through two arcs is one card entry`() {
        val sequel = season(2, "Saga II", 2021)
        val subject = node(
            1, "Saga",
            relations = listOf("SEQUEL" to sequel, "SEQUEL" to sequel),
        )
        val groups = franchiseGroups(subject)
        assertEquals(1, groups.single().edges.size)
    }

    @Test
    fun `a manga adaptation is on the card but never in the anime order`() {
        val manga = node(9, "Saga", type = "MANGA", format = "MANGA", episodes = null)
        val sequel = season(2, "Saga II", 2021)
        val subject = node(
            1, "Saga",
            relations = listOf("ADAPTATION" to manga, "SEQUEL" to sequel)
        )
        assertTrue(
            franchiseGroups(subject).any { it.category == FranchiseCategory.ADAPTATION }
        )
        val order = buildWatchOrder(subject, subjectEdges(subject))
        assertEquals(listOf(1, 2), order.entries.map { it.node.id })
    }

    @Test
    fun `recommended order walks the verified spine across fetched neighbours`() {
        // Depth two arrives as edges owned by the fetched neighbours: the
        // prequel's page knows nothing earlier; the sequel's page carries the
        // season after it. Neither edge is the subject's, and both must order.
        val first = season(1, "Saga", 2020)
        val second = season(2, "Saga II", 2021)
        val third = season(3, "Saga III", 2022)
        val fourth = season(4, "Saga IV", 2023)
        val subject = first.copy(
            relations = MediaRelations(
                listOf(
                    MediaRelationEdge("SEQUEL", second)
                )
            )
        )
        val secondPage = second.copy(
            relations = MediaRelations(
                listOf(
                    MediaRelationEdge("PREQUEL", first),
                    MediaRelationEdge("SEQUEL", third)
                )
            )
        )
        val thirdPage = third.copy(
            relations = MediaRelations(
                listOf(MediaRelationEdge("SEQUEL", fourth))
            )
        )
        val edges = subjectEdges(subject) +
            secondPage.relations?.edges.orEmpty().map { WatchGraphEdge(secondPage, it) } +
            thirdPage.relations?.edges.orEmpty().map { WatchGraphEdge(thirdPage, it) }

        val recommended = buildWatchOrder(subject, edges, mode = WatchOrderMode.RECOMMENDED)
        assertEquals(listOf(1, 2, 3, 4), recommended.entries.map { it.node.id })
        assertTrue(recommended.entries.all { it.certain })
    }

    @Test
    fun `side stories are numbered but marked position uncertain`() {
        val subject = node(
            1, "Saga",
            relations = listOf(
                "SEQUEL" to season(2, "Saga II", 2021),
                "SIDE_STORY" to node(5, "Saga Side Tales", format = "OVA", year = 2021)
            )
        )
        val order = buildWatchOrder(subject, subjectEdges(subject))
        val side = order.entries.single { it.node.id == 5 }
        assertFalse(side.certain)
        assertEquals(FranchiseCategory.SIDE_STORY, side.relationToSubject)
        // The spine still reads first-to-last with the subject before its sequel.
        assertEquals(listOf(1, 2), order.entries.filter { it.certain }.map { it.node.id })
    }

    @Test
    fun `alternative versions stay off the sequence`() {
        // An alternative telling is a franchise relation, not a viewing
        // position: sequencing it as the next season is the failure the
        // category split exists to prevent.
        val subject = node(
            1, "Saga",
            relations = listOf(
                "SEQUEL" to season(2, "Saga II", 2021),
                "ALTERNATIVE" to node(7, "Saga: The Retelling", year = 2022)
            )
        )
        val order = buildWatchOrder(subject, subjectEdges(subject))
        assertEquals(listOf(1, 2), order.entries.map { it.node.id })
        assertTrue(
            franchiseGroups(subject).any { it.category == FranchiseCategory.ALTERNATIVE }
        )
    }

    @Test
    fun `release order is by start date with undated entries last`() {
        val undated = node(6, "Saga Special", year = null)
        val subject = node(
            1, "Saga",
            relations = listOf(
                "SEQUEL" to season(3, "Saga III", 2023),
                "PREQUEL" to season(0, "Saga Zero", 2019),
                "SIDE_STORY" to undated
            )
        )
        val order = buildWatchOrder(
            subject, subjectEdges(subject), mode = WatchOrderMode.RELEASE
        )
        assertEquals(listOf(0, 1, 3, 6), order.entries.map { it.node.id })
    }

    @Test
    fun `a circular pair of agencies still yields every entry once`() {
        // AniList can file A as B's sequel and B as A's across two pages. The
        // cycle breaker appends what the ready set could not place instead of
        // dropping it or looping - a verified entry lost to a loop is worse
        // than one numbered without certainty.
        val a = season(1, "Saga", 2020)
        val b = season(2, "Saga II", 2021)
        val subject = a.copy(
            relations = MediaRelations(listOf(MediaRelationEdge("SEQUEL", b)))
        )
        val bPage = b.copy(
            relations = MediaRelations(listOf(MediaRelationEdge("SEQUEL", a)))
        )
        val order = buildWatchOrder(
            subject,
            subjectEdges(subject) + bPage.relations?.edges.orEmpty().map { WatchGraphEdge(bPage, it) }
        )
        assertEquals(setOf(1, 2), order.entries.map { it.node.id }.toSet())
        assertEquals(2, order.entries.size)
    }

    @Test
    fun `completed means completed, or progress at the announced total`() {
        assertTrue(isCompletedEntry(node(1, "Saga", status = "COMPLETED")))
        assertTrue(
            isCompletedEntry(node(1, "Saga", status = "CURRENT", progress = 12, episodes = 12))
        )
        assertFalse(
            isCompletedEntry(node(1, "Saga", status = "CURRENT", progress = 11, episodes = 12))
        )
        assertFalse(isCompletedEntry(node(1, "Saga", status = "PLANNING")))
        assertFalse(isCompletedEntry(node(1, "Saga")))
        // A REPEATING rewatch is in progress, not finished.
        assertFalse(
            isCompletedEntry(node(1, "Saga", status = "REPEATING", progress = 3, episodes = 12))
        )
        // A manga completes at its chapter total - and only there: volumes
        // are what the work measures, not what the entry counts, so a
        // chapter progress past the volume count (30 chapters into a
        // 3-volume series) is not finished by any reading.
        assertTrue(
            isCompletedEntry(
                node(1, "Saga", type = "MANGA", status = "CURRENT", progress = 147, episodes = null, chapters = 147)
            )
        )
        assertFalse(
            isCompletedEntry(
                node(1, "Saga", type = "MANGA", status = "CURRENT", progress = 146, episodes = null, chapters = 147)
            )
        )
        assertFalse(
            isCompletedEntry(
                node(1, "Saga", type = "MANGA", status = "CURRENT", progress = 30, episodes = null, chapters = null)
                    .copy(volumes = 3)
            )
        )
    }

    @Test
    fun `watch order filters subset the sequence without renumbering it`() {
        val subject = season(10, "Saga", 2020)
        val prequel = season(9, "Saga Zero", 2018)
        val movie = node(11, "Saga Film", format = "MOVIE", year = 2021)
        val ova = node(12, "Saga OVA", format = "OVA", year = 2022)
        val side = node(13, "Saga Side", format = "TV", year = 2023)
        val graph = listOf(
            WatchGraphEdge(subject, MediaRelationEdge("PREQUEL", prequel)),
            WatchGraphEdge(subject, MediaRelationEdge("SEQUEL", movie)),
            WatchGraphEdge(subject, MediaRelationEdge("SEQUEL", ova)),
            WatchGraphEdge(subject, MediaRelationEdge("SIDE_STORY", side))
        )
        val order = buildWatchOrder(subject, graph)
        val subjectIndex = order.entries.indexOfFirst { it.isSubject }
        assertTrue("fixture has no subject in its order", subjectIndex >= 0)

        fun shown(filter: WatchOrderFilter) =
            order.entries.withIndex()
                .filter { (index, entry) -> filter.matches(entry, index, subjectIndex) }
                .map { (index, entry) -> index + 1 to entry.node.id }

        assertEquals(order.entries.mapIndexed { i, e -> i + 1 to e.node.id }, shown(com.anisequel.ui.components.detail.info.WatchOrderFilter.ALL))
        // Prequels: whatever the verified order places before this title,
        // keeping their full-sequence numbers.
        assertEquals(
            listOf(1 to 9),
            shown(com.anisequel.ui.components.detail.info.WatchOrderFilter.PREQUELS)
        )
        assertEquals(
            listOf(3 to 11),
            shown(com.anisequel.ui.components.detail.info.WatchOrderFilter.MOVIES)
        )
        assertEquals(
            listOf(4 to 12),
            shown(com.anisequel.ui.components.detail.info.WatchOrderFilter.OVAS)
        )
        assertTrue(
            shown(com.anisequel.ui.components.detail.info.WatchOrderFilter.SPECIALS).isEmpty()
        )
        assertEquals(
            listOf(5 to 13),
            shown(com.anisequel.ui.components.detail.info.WatchOrderFilter.SIDE_STORIES)
        )
    }

    @Test
    fun `title resemblance is measured without articles or case`() {
        assertEquals(1f, titleSimilarity("Saga", "SAGA"), 0.001f)
        assertTrue(titleSimilarity("The Saga II", "Saga II") > 0.99f)
        assertTrue(titleSimilarity("Saga", "Completely Different Show") < 0.2f)
        assertEquals(0f, titleSimilarity("", "Saga"), 0.001f)
    }

    @Test
    fun `a search candidate verifies only through its own edge back`() {
        val subject = node(1, "Saga", year = 2020)
        // The candidate's page calls the subject its prequel: verified sequel.
        val verified = node(
            5, "Saga II",
            relations = listOf("PREQUEL" to subject)
        )
        assertTrue(verified.hasVerifiedSpineLinkTo(subject))

        // Same name, no edge back: resemblance bought the fetch, nothing more.
        val lookalike = node(6, "Saga II")
        assertFalse(lookalike.hasVerifiedSpineLinkTo(subject))

        // An edge back typed ADAPTATION verifies nothing for the spine.
        val adaptation = node(
            7, "Saga II",
            relations = listOf("ADAPTATION" to subject)
        )
        assertFalse(adaptation.hasVerifiedSpineLinkTo(subject))
    }

    @Test
    fun `candidate similarity reads every spelling including synonyms`() {
        val subject = node(1, "Saga", year = 2020).copy(
            synonyms = listOf("Saga Chronicle")
        )
        val candidate = node(2, "Saga Chronicle II", year = 2021)
        assertTrue(candidateSimilarity(candidate, subject) >= 0.5f)
        val unrelated = node(3, "Mountain Bakery Club", year = 2021)
        assertTrue(candidateSimilarity(unrelated, subject) < 0.5f)
    }

    @Test
    fun `the same title typed and untyped is one entry, not two`() {
        // The subject's edges and a fetched neighbour can carry the same title
        // with and without a type. Keyed on the raw type string they were two
        // entries with one name in the sequence - the duplicate the builder
        // exists to prevent, arriving through the identity key instead of the
        // edge list. An untyped node reads as anime, as it does everywhere else.
        val typed = season(2, "Saga II", 2021)
        val untyped = typed.copy(type = null)
        val subject = node(
            1, "Saga",
            relations = listOf("SEQUEL" to untyped)
        )
        val neighbourPage = typed.copy(
            relations = MediaRelations(
                listOf(MediaRelationEdge("PREQUEL", season(1, "Saga", 2020)))
            )
        )
        val order = buildWatchOrder(
            subject,
            subjectEdges(subject) +
                neighbourPage.relations?.edges.orEmpty()
                    .map { WatchGraphEdge(neighbourPage, it) }
        )
        assertEquals(listOf(1, 2), order.entries.map { it.node.id })
    }

    @Test
    fun `a parent entry is labelled parent, not other`() {
        // AniList's PARENT is the work a side story belongs to - the spine's
        // head when the subject is the side story. It groups under Other on
        // the card, but the sequence must call it what AniList calls it.
        val sideStory = node(8, "Saga: Side Tales", format = "OVA", year = 2021)
        val subject = sideStory.copy(
            relations = MediaRelations(
                listOf(MediaRelationEdge("PARENT", season(1, "Saga", 2020)))
            )
        )
        val order = buildWatchOrder(subject, subjectEdges(subject))
        assertEquals(listOf(1, 8), order.entries.map { it.node.id })
        assertEquals("Parent", order.entries.first().relationLabel)
        assertTrue(order.entries.first().certain)
    }

    @Test
    fun `the swipe edit completes at the announced total, and only there`() {
        // The edit the watch order's swipe saves: COMPLETED plus progress at
        // the total `isCompletedEntry` reads, so the row the reader just
        // ticked and the header count cannot disagree in the same frame.
        val anime = watchCompletionEdit(node(1, "Saga", episodes = 12))
        assertEquals("COMPLETED", anime.status)
        assertEquals(12, anime.progress)
        assertNull(anime.progressVolumes)
        assertNull(anime.notes)

        val manga = watchCompletionEdit(
            node(2, "Saga", type = "MANGA", episodes = null, chapters = 147)
        )
        // A manga's progress counts chapters in `progress` - `progressVolumes`
        // is a second field the editor preserves, never the count. Saving
        // 147 there put a chapter total into a field that holds a dozen
        // volumes, and the next read of the entry disagreed with the swipe.
        assertEquals(147, manga.progress)
        assertNull(manga.progressVolumes)

        // No announced total: status only, never an invented count.
        val unannounced = watchCompletionEdit(node(3, "Saga", episodes = null))
        assertEquals("COMPLETED", unannounced.status)
        assertNull(unannounced.progress)
    }

    @Test
    fun `the recommended order is the builder default`() {
        // The page must open on the recommended sequence unless the reader
        // chose otherwise; a release-sorted default would silently present
        // AniList's air dates as a viewing recommendation.
        val subject = node(
            1, "Saga",
            relations = listOf("SEQUEL" to season(2, "Saga II", 2021))
        )
        val byDefault = buildWatchOrder(subject, subjectEdges(subject))
        val explicit = buildWatchOrder(
            subject, subjectEdges(subject), mode = WatchOrderMode.RECOMMENDED
        )
        assertEquals(
            explicit.entries.map { it.node.id },
            byDefault.entries.map { it.node.id }
        )
        assertEquals(WatchOrderMode.RECOMMENDED, WatchOrderMode.entries.first())
    }

    @Test
    fun `seasons are separated from the rest of the relations`() {
        // The page draws the spine in its own card and everything else in one
        // row. A sequel in the relations row would appear twice, and a side
        // story in the seasons card would read as a season to watch next.
        val prequel = season(0, "Saga Zero", 2019)
        val sequel = season(2, "Saga II", 2021)
        val special = node(5, "Saga Special", format = "SPECIAL", year = 2020)
        val manga = node(9, "Saga", type = "MANGA", format = "MANGA", episodes = null)
        val subject = node(
            1, "Saga",
            relations = listOf(
                "PREQUEL" to prequel,
                "SEQUEL" to sequel,
                "SIDE_STORY" to special,
                "SOURCE" to manga
            )
        )
        // Only the immediate neighbours belong in the Seasons card: the
        // prequel before and the sequel after, never the whole chain.
        val seasons = immediateSeasons(subject)
        assertEquals(listOf(0), seasons.previous.map { it.node.id })
        assertEquals(listOf(2), seasons.next.map { it.node.id })
        assertFalse(seasons.ambiguous)
        // Everything else in category order: side stories before the source work.
        assertEquals(listOf(5, 9), franchiseSideRelations(subject).map { it.node.id })
    }

    @Test
    fun `the card shows side material filed against another season`() {
        // AniList attaches a special to the season it belongs to. Season three's
        // page carries no SIDE_STORY edge at all, so the card used to answer
        // "no side material" while season one's page listed it - the report that
        // the franchise card does not get the side stories. The expansion the
        // info page loads passes the neighbour's own edges in as `related`.
        val first = season(1, "Saga", 2020)
        val second = season(2, "Saga II", 2021)
        val special = node(5, "Saga Special", format = "SPECIAL", year = 2020)
        val firstPage = first.copy(
            relations = MediaRelations(
                listOf(
                    MediaRelationEdge("SEQUEL", second),
                    MediaRelationEdge("SIDE_STORY", special)
                )
            )
        )
        val subject = second.copy(
            relations = MediaRelations(listOf(MediaRelationEdge("PREQUEL", firstPage)))
        )
        val related = firstPage.relations?.edges.orEmpty()
            .map { WatchGraphEdge(firstPage, it) }

        // Without the expansion only what the subject's own page declares.
        assertFalse(
            franchiseGroups(subject).any { it.category == FranchiseCategory.SIDE_STORY }
        )
        val groups = franchiseGroups(subject, related)
        val sideStories = groups.single { it.category == FranchiseCategory.SIDE_STORY }
        assertEquals(listOf(5), sideStories.edges.map { it.node.id })
        // The subject's own sequel edge keeps its category, and the subject
        // never appears as one of its own relations.
        assertTrue(groups.single { it.category == FranchiseCategory.PREQUEL }.edges.any {
            it.node.id == 1
        })
        assertTrue(groups.none { group -> group.edges.any { it.node.id == 2 } })
    }
}
