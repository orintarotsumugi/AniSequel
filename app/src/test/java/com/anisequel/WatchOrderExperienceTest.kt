package com.anisequel

import com.anisequel.data.model.FuzzyDate
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRelationEdge
import com.anisequel.data.model.MediaRelations
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.network.GraphQLQueries
import com.anisequel.data.repository.AniListRepository
import com.anisequel.domain.franchise.buildWatchOrder
import com.anisequel.ui.components.detail.info.watchOrderLoader
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The watch-order experience: complete franchise loading, the Details-page
 * visibility switch, and the confirmation before a swipe writes completion.
 *
 * ## What each assertion keeps out
 *
 * The loader used to stop after four neighbouring season fetches, one detail
 * request at a time, so a long franchise stopped halfway and side material owned
 * by later seasons never reached the order or the franchise card. The watch-order
 * page also carried an eye button that hid its own destination and closed itself,
 * while the Details page the reader was pointed at had no matching switch. And a
 * swipe wrote COMPLETED + total progress immediately, so a stray gesture while
 * scrolling could finish a title with no chance to cancel.
 */
class WatchOrderExperienceTest {

    private fun node(
        id: Int,
        title: String,
        format: String? = "TV",
        year: Int = 2020,
        relations: List<Pair<String, MediaNode>> = emptyList()
    ) = MediaNode(
        id = id,
        type = "ANIME",
        title = MediaTitle(romaji = title, english = title),
        format = format,
        episodes = if (format == "SPECIAL") 1 else 12,
        startDate = FuzzyDate(year = year, month = 1, day = 1),
        relations = relations.takeIf { it.isNotEmpty() }?.let { pairs ->
            MediaRelations(edges = pairs.map { (kind, target) ->
                MediaRelationEdge(relationType = kind, node = target)
            })
        }
    )

    private fun linkedPages(
        chain: List<MediaNode>,
        extraOwner: Int? = null,
        extra: Pair<String, MediaNode>? = null
    ): List<MediaNode> = chain.mapIndexed { index, node ->
        val relations = buildList {
            chain.getOrNull(index - 1)?.let { add("PREQUEL" to it) }
            chain.getOrNull(index + 1)?.let { add("SEQUEL" to it) }
            if (node.id == extraOwner && extra != null) add(extra)
        }
        if (relations.isEmpty()) node else node.copy(
            relations = MediaRelations(
                relations.map { (kind, target) -> MediaRelationEdge(kind, target) }
            )
        )
    }

    @Test
    fun `the watch order walks every season past the old cap and batches each frontier`() = runTest {
        val chain = (1..7).map { id -> node(id, "Saga $id", year = 2018 + id) }
        val special = node(99, "Saga Special", format = "SPECIAL", year = 2024)
        val pages = linkedPages(chain, extraOwner = 7, extra = "SIDE_STORY" to special)
        val requests = mutableListOf<List<Int>>()
        val repository = object : AniListRepository by UnsupportedRepository {
            override suspend fun getMediaRelationGraph(
                mediaType: String,
                mediaIds: List<Int>
            ): Result<List<MediaNode>> {
                assertEquals("ANIME", mediaType)
                requests += mediaIds
                return Result.success(mediaIds.mapNotNull { id -> pages.firstOrNull { it.id == id } })
            }
        }

        val subject = pages.first { it.id == 4 }
        val data = watchOrderLoader(repository).load(subject).getOrThrow()
        val order = buildWatchOrder(data.subject, data.graphEdges)

        assertEquals(
            "every spine season from first to last belongs in the order",
            (1..7).toList(),
            order.entries.filter { it.certain }.map { it.node.id }
        )
        assertTrue(
            "side material filed on season seven must arrive now that season seven is fetched",
            order.entries.any { it.node.id == 99 && !it.certain }
        )
        assertEquals(
            "all six neighbouring seasons are fetched once each",
            setOf(1, 2, 3, 5, 6, 7),
            requests.flatten().toSet()
        )
        assertTrue(
            "a breadth-first wave with both neighbours is fetched in one batch",
            requests.any { it.size > 1 }
        )
        assertTrue(
            "the old four-fetch cap cannot leave season seven out of the graph",
            data.graphEdges.any { it.owner.id == 7 }
        )
    }

    @Test
    fun `the complete walk falls back to single-title details when batching is unavailable`() = runTest {
        val chain = (1..3).map { id -> node(id, "Saga $id", year = 2019 + id) }
        val pages = linkedPages(chain)
        val repository = object : AniListRepository by UnsupportedRepository {
            override suspend fun getMediaDetail(
                mediaId: Int,
                mediaType: String?
            ): Result<MediaNode> = Result.success(pages.first { it.id == mediaId })
        }

        val data = watchOrderLoader(repository).load(pages.first()).getOrThrow()
        val order = buildWatchOrder(data.subject, data.graphEdges)

        assertEquals(listOf(1, 2, 3), order.entries.map { it.node.id })
    }

    @Test
    fun `the relation graph query asks for every season's relations and list entries`() {
        val query = GraphQLQueries.getMediaRelationGraphQuery()

        assertTrue("must batch ids through Page.media(id_in:)", query.contains("id_in:"))
        assertTrue("must bind the media namespace", query.contains("type: MediaType"))
        assertTrue("must fetch each season's relations", query.contains("relations {"))
        assertTrue(
            "must keep relation version 2 so SOURCE stays distinguishable",
            query.contains("relationType(version: 2)")
        )
        assertTrue(
            "must carry the viewer's list entry for progress and completion",
            query.contains("mediaListEntry { status progress }")
        )
    }

    @Test
    fun `watch order visibility is a Details-page switch and not an eye in the page header`() {
        val editor = code(INFO_APPEARANCE_EDITOR)
        val layer = code(DETAIL_APPEARANCE_LAYER)
        val page = code(WATCH_ORDER_PAGE)

        assertTrue(editor.contains("showWatchOrder: Boolean"))
        assertTrue(editor.contains("onShowWatchOrderChange"))
        assertTrue(editor.contains("info_appearance_watch_order"))
        assertTrue(editor.contains("info_appearance_watch_order_switch"))
        assertTrue(layer.contains("LocalWatchOrderEnabled.current"))
        assertTrue(layer.contains("LocalSetWatchOrderEnabled.current"))
        assertTrue(
            "reset must restore Watch order to shown again",
            layer.contains("setWatchOrderEnabled(true)")
        )
        assertFalse(
            "the eye hide toggle was removed from the Watch order page",
            page.contains("watch_order_hide_toggle") ||
                page.contains("VisibilityOff") ||
                page.contains("LocalSetWatchOrderEnabled")
        )
    }

    @Test
    fun `a swipe opens confirmation before any completion save is written`() {
        val page = code(WATCH_ORDER_PAGE)
        val row = code(WATCH_ENTRY_ROW)
        val ticks = code(WATCH_ORDER_TICKS)

        assertTrue("the page must draw the confirmation dialog", page.contains("WatchOrderTickDialog("))
        assertTrue("the row requests a tick instead of saving", row.contains("onTickRequest"))
        assertFalse(
            "the row must never write completion itself",
            row.contains("watchCompletionEdit") || row.contains("editor.save")
        )
        assertTrue("the request parks the pending title", ticks.contains("pendingNode"))
        assertTrue("only confirming runs the save", ticks.contains("onConfirmTick"))
        assertTrue(ticks.contains("watch_order_tick_dialog"))
        assertTrue(ticks.contains("watch_order_tick_confirm"))
        assertTrue(ticks.contains("watch_order_tick_cancel"))
    }

    private fun code(path: String): String = File(findProjectRoot(), path).readText()
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    private fun findProjectRoot(): File {
        var directory = File("").absoluteFile
        while (!File(directory, "gradle.properties").isFile) {
            directory = directory.parentFile
                ?: error("Could not find the project root from ${File("").absoluteFile}")
        }
        return directory
    }

    private companion object {
        const val INFO_APPEARANCE_EDITOR =
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoAppearanceEditor.kt"
        const val DETAIL_APPEARANCE_LAYER =
            "app/src/main/java/com/anisequel/ui/components/detail/info/DetailAppearanceLayer.kt"
        const val WATCH_ORDER_PAGE =
            "app/src/main/java/com/anisequel/ui/components/detail/info/WatchOrderPage.kt"
        const val WATCH_ENTRY_ROW =
            "app/src/main/java/com/anisequel/ui/components/detail/info/WatchEntryRow.kt"
        const val WATCH_ORDER_TICKS =
            "app/src/main/java/com/anisequel/ui/components/detail/info/WatchOrderTicks.kt"
    }
}
