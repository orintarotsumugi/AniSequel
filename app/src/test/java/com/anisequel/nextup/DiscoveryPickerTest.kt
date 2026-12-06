package com.anisequel.nextup

import com.anisequel.domain.discovery.DiscoveryKey
import com.anisequel.domain.discovery.DiscoveryPickMode
import com.anisequel.domain.discovery.DiscoveryPickSource
import com.anisequel.domain.discovery.DiscoveryPickStatus
import com.anisequel.domain.discovery.DiscoveryPicker
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryPickerTest {

    private val a = anime(1)
    private val b = anime(2)
    private val c = anime(3)

    @Test
    fun `queue mode follows queue order and then reports exhaustion`() {
        val queue = listOf(b.key, a.key)
        val first = DiscoveryPicker.pick(
            pool = listOf(a, b, c),
            queue = queue,
            decided = setOf(b.key, a.key),
            picked = emptyList(),
            lastPicked = null,
            mode = DiscoveryPickMode.NEXT_IN_QUEUE
        )
        assertEquals(b.key, first.media?.key)
        assertEquals(DiscoveryPickSource.QUEUE, first.source)

        val second = DiscoveryPicker.pick(
            pool = listOf(a, b, c),
            queue = queue,
            decided = setOf(b.key, a.key),
            picked = first.picked,
            lastPicked = first.lastPicked,
            mode = DiscoveryPickMode.NEXT_IN_QUEUE
        )
        assertEquals(a.key, second.media?.key)

        val third = DiscoveryPicker.pick(
            pool = listOf(a, b, c),
            queue = queue,
            decided = setOf(b.key, a.key),
            picked = second.picked,
            lastPicked = second.lastPicked,
            mode = DiscoveryPickMode.NEXT_IN_QUEUE
        )
        assertEquals(DiscoveryPickStatus.EXHAUSTED, third.status)
        assertNull(third.media)
    }

    @Test
    fun `an empty queue is its own state rather than a random fallback`() {
        val result = DiscoveryPicker.pick(
            pool = listOf(a, b, c),
            queue = emptyList(),
            decided = emptySet(),
            picked = emptyList(),
            lastPicked = null,
            mode = DiscoveryPickMode.NEXT_IN_QUEUE
        )
        assertEquals(DiscoveryPickStatus.EMPTY_QUEUE, result.status)
        assertNull(
            "silently dealing a random title would break the promise the mode makes",
            result.media
        )
    }

    @Test
    fun `surprise mode never repeats a title in a session`() {
        val random = Random(7)
        val pool = listOf(a, b, c)
        var picked = emptyList<DiscoveryKey>()
        var last: DiscoveryKey? = null
        val order = mutableListOf<DiscoveryKey>()

        repeat(3) {
            val result = DiscoveryPicker.pick(
                pool = pool,
                queue = emptyList(),
                decided = emptySet(),
                picked = picked,
                lastPicked = last,
                mode = DiscoveryPickMode.SURPRISE_ME,
                random = random
            )
            assertEquals(DiscoveryPickStatus.PICKED, result.status)
            picked = result.picked
            last = result.lastPicked
            order += result.media!!.key
        }

        assertEquals("three titles, three distinct draws", 3, order.toSet().size)
        val exhausted = DiscoveryPicker.pick(
            pool = pool,
            queue = emptyList(),
            decided = emptySet(),
            picked = picked,
            lastPicked = last,
            mode = DiscoveryPickMode.SURPRISE_ME,
            random = random
        )
        assertEquals(DiscoveryPickStatus.EXHAUSTED, exhausted.status)
    }

    @Test
    fun `a fresh session avoids the title that was just on screen`() {
        val result = DiscoveryPicker.pick(
            pool = listOf(a, b),
            queue = emptyList(),
            decided = emptySet(),
            picked = emptyList(),
            lastPicked = a.key,
            mode = DiscoveryPickMode.SURPRISE_ME,
            random = Random(0)
        )
        assertEquals(b.key, result.media?.key)
    }

    @Test
    fun `with one candidate the immediate repeat is the honest answer`() {
        val result = DiscoveryPicker.pick(
            pool = listOf(a),
            queue = emptyList(),
            decided = emptySet(),
            picked = emptyList(),
            lastPicked = a.key,
            mode = DiscoveryPickMode.SURPRISE_ME,
            random = Random(0)
        )
        assertEquals(a.key, result.media?.key)
        assertNotEquals(
            "the result is still a real pick, not an exhaustion",
            DiscoveryPickStatus.EXHAUSTED,
            result.status
        )
    }

    @Test
    fun `decided titles are not surprising and an empty undecided pool says so`() {
        val result = DiscoveryPicker.pick(
            pool = listOf(a, b),
            queue = emptyList(),
            decided = setOf(a.key, b.key),
            picked = emptyList(),
            lastPicked = null,
            mode = DiscoveryPickMode.SURPRISE_ME,
            random = Random(0)
        )
        assertEquals(DiscoveryPickStatus.EMPTY, result.status)
        assertTrue(result.picked.isEmpty())
    }
}
