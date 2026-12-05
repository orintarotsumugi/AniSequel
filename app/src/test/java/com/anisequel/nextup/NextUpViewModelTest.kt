package com.anisequel.nextup

import com.anisequel.data.repository.NextUpStore
import com.anisequel.domain.discovery.DiscoveryCollection
import com.anisequel.domain.discovery.DiscoveryFilterId
import com.anisequel.domain.discovery.DiscoveryFilterState
import com.anisequel.domain.discovery.DiscoveryMedia
import com.anisequel.domain.discovery.DiscoveryMediaType
import com.anisequel.domain.discovery.DiscoveryPickMode
import com.anisequel.domain.discovery.NextUpDocument
import com.anisequel.domain.discovery.PlanningMediaSource
import com.anisequel.ui.screens.nextup.NextUpSection
import com.anisequel.ui.screens.nextup.NextUpViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NextUpViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeStore : NextUpStore {
        val documents = mutableMapOf<Pair<Int, DiscoveryMediaType>, NextUpDocument>()
        val lastTypes = mutableMapOf<Int, DiscoveryMediaType>()

        override suspend fun load(accountId: Int, type: DiscoveryMediaType): NextUpDocument =
            documents[accountId to type] ?: NextUpDocument()

        override suspend fun save(
            accountId: Int,
            type: DiscoveryMediaType,
            document: NextUpDocument
        ) {
            documents[accountId to type] = document
        }

        override suspend fun lastMediaType(accountId: Int): DiscoveryMediaType? =
            lastTypes[accountId]

        override suspend fun saveLastMediaType(accountId: Int, type: DiscoveryMediaType) {
            lastTypes[accountId] = type
        }
    }

    private class FakeSource(
        private val pools: Map<DiscoveryMediaType, List<DiscoveryMedia>>
    ) : PlanningMediaSource {
        var calls = 0
        override suspend fun load(
            type: DiscoveryMediaType,
            forceRefresh: Boolean
        ): Result<List<DiscoveryMedia>> {
            calls += 1
            return Result.success(pools[type].orEmpty())
        }
    }

    private val animePool = listOf(anime(1), anime(2), anime(3))
    private val mangaPool = listOf(manga(1), manga(2))

    private fun viewModel(
        store: FakeStore = FakeStore(),
        source: FakeSource = FakeSource(
            mapOf(DiscoveryMediaType.ANIME to animePool, DiscoveryMediaType.MANGA to mangaPool)
        )
    ) = NextUpViewModel(source, store, accountId = 77)

    @Test
    fun `restore keeps both documents and opens on the remembered media type`() = runTest {
        val store = FakeStore()
        store.lastTypes[77] = DiscoveryMediaType.MANGA
        store.documents[77 to DiscoveryMediaType.ANIME] =
            NextUpDocument().withDecision(anime(1), DiscoveryCollection.SAVED, now = 1)
        store.documents[77 to DiscoveryMediaType.MANGA] =
            NextUpDocument().withDecision(manga(2), DiscoveryCollection.QUEUE, now = 2)

        val vm = viewModel(store)
        advanceUntilIdle()

        assertEquals(DiscoveryMediaType.MANGA, vm.state.value.selectedType)
        assertEquals(1, vm.state.value.types.getValue(DiscoveryMediaType.ANIME).document.saved.size)
        assertEquals(1, vm.state.value.types.getValue(DiscoveryMediaType.MANGA).document.queue.size)
        assertTrue(vm.state.value.current.loaded)
        assertEquals(2, vm.state.value.current.pool.size)
    }

    @Test
    fun `a decision is written immediately and undo restores the previous collections`() = runTest {
        val store = FakeStore()
        val vm = viewModel(store)
        advanceUntilIdle()

        vm.decide(anime(1), DiscoveryCollection.SAVED)
        advanceUntilIdle()
        assertEquals(1, vm.state.value.current.document.saved.size)
        assertEquals(1, store.documents[77 to DiscoveryMediaType.ANIME]?.saved?.size)
        assertNotNull(vm.state.value.notice)
        assertTrue(vm.state.value.notice?.canUndo == true)

        vm.undo()
        advanceUntilIdle()
        assertTrue(vm.state.value.current.document.saved.isEmpty())
        assertTrue(store.documents[77 to DiscoveryMediaType.ANIME]?.saved?.isEmpty() == true)
    }

    @Test
    fun `switching media type keeps anime and manga decisions apart`() = runTest {
        val store = FakeStore()
        val vm = viewModel(store)
        advanceUntilIdle()

        vm.decide(anime(1), DiscoveryCollection.SAVED)
        vm.selectType(DiscoveryMediaType.MANGA)
        advanceUntilIdle()
        assertTrue(vm.state.value.current.document.saved.isEmpty())
        assertEquals(2, vm.state.value.current.pool.size)

        vm.decide(manga(2), DiscoveryCollection.NOT_INTERESTED)
        vm.selectType(DiscoveryMediaType.ANIME)
        advanceUntilIdle()

        assertEquals(1, vm.state.value.current.document.saved.size)
        assertEquals(
            1,
            vm.state.value.types.getValue(DiscoveryMediaType.MANGA).document.notInterested.size
        )
        assertEquals(
            "the account's last choice is its own key, not the other type's document",
            DiscoveryMediaType.ANIME,
            store.lastTypes[77]
        )
    }

    @Test
    fun `a filter that matches nothing produces explicit suggestions that apply`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()

        vm.applyFilters(
            DiscoveryFilterState(
                choices = mapOf(DiscoveryFilterId.FORMAT to setOf("MOVIE"))
            )
        )
        advanceUntilIdle()

        assertTrue(vm.state.value.matchingPool.isEmpty())
        assertTrue(vm.state.value.current.suggestions.isNotEmpty())
        val suggestion = vm.state.value.current.suggestions.first()
        assertTrue(suggestion.matchingCount > 0)

        vm.applySuggestion(suggestion)
        advanceUntilIdle()
        assertTrue(vm.state.value.matchingPool.isNotEmpty())
        assertEquals(suggestion.filters, vm.state.value.filters)
    }

    @Test
    fun `queue picker selects the next queued title and records the session`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.decide(anime(2), DiscoveryCollection.QUEUE)
        vm.setPickMode(DiscoveryPickMode.NEXT_IN_QUEUE)
        vm.openPicker()
        vm.pick()
        advanceUntilIdle()

        assertEquals(NextUpSection.PICKER, vm.state.value.section)
        assertEquals(anime(2).key, vm.state.value.current.pick?.key)
        assertEquals(listOf(anime(2).key), vm.state.value.current.document.picked)
    }

    @Test
    fun `restart clears the picker session but not the decisions`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.setPickMode(DiscoveryPickMode.SURPRISE_ME)
        vm.pick()
        advanceUntilIdle()
        assertNotNull(vm.state.value.current.pick)
        assertFalse(vm.state.value.current.document.picked.isEmpty())

        vm.restartPicker()
        advanceUntilIdle()
        assertNull(vm.state.value.current.pick)
        assertTrue(vm.state.value.current.document.picked.isEmpty())
        assertTrue(vm.state.value.decided.isEmpty())
    }

    @Test
    fun `restore to pool clears the decision and the picker no longer offers it`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.decide(anime(1), DiscoveryCollection.SAVED)
        vm.openDeck()
        assertFalse(vm.state.value.deckCards.any { it.key == anime(1).key })

        vm.restore(anime(1).key)
        advanceUntilIdle()
        assertTrue(vm.state.value.decided.isEmpty())
        assertTrue(vm.state.value.deckCards.any { it.key == anime(1).key })
    }
    @Test
    fun `a picker card already in a collection can be moved by its actions`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.decide(anime(1), DiscoveryCollection.QUEUE)
        vm.openPicker()
        vm.setPickMode(DiscoveryPickMode.NEXT_IN_QUEUE)
        vm.pick()
        advanceUntilIdle()
        assertEquals(anime(1).key, vm.state.value.current.pick?.key)

        vm.decide(anime(1), DiscoveryCollection.NOT_INTERESTED)
        advanceUntilIdle()

        assertTrue(vm.state.value.current.document.queue.isEmpty())
        assertEquals(
            listOf(anime(1).key),
            vm.state.value.current.document.notInterested.map { it.key }
        )
        assertNull(
            "moving the card is a decision, so the picker stops showing a stale card",
            vm.state.value.current.pick
        )
    }

    @Test
    fun `deciding the same collection twice is a no-op and says why`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.decide(anime(1), DiscoveryCollection.SAVED)
        advanceUntilIdle()
        assertNotNull(vm.state.value.notice)

        vm.decide(anime(1), DiscoveryCollection.SAVED)
        advanceUntilIdle()
        assertEquals(1, vm.state.value.current.document.saved.size)
        assertTrue(vm.state.value.notice?.message?.contains("already in") == true)
    }

}
