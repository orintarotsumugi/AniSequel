package com.anisequel

import com.anisequel.ui.components.detail.DetailPageTab
import com.anisequel.ui.components.detail.DetailPageTabMemory
import com.anisequel.ui.components.detail.detailTabDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class DetailPageTabMemoryTest {

    @Test
    fun `returning to a title restores its detail tab`() {
        val memory = DetailPageTabMemory()

        memory.select("ANIME:1", DetailPageTab.COMMENTS)
        memory.select("MANGA:2", DetailPageTab.WATCH_ORDER)

        assertEquals(DetailPageTab.COMMENTS, memory.selectedFor("ANIME:1"))
        assertEquals(DetailPageTab.WATCH_ORDER, memory.selectedFor("MANGA:2"))
    }

    @Test
    fun `anime and manga with the same id have separate tabs`() {
        val memory = DetailPageTabMemory()

        memory.select("ANIME:7", DetailPageTab.COMMENTS)
        memory.select("MANGA:7", DetailPageTab.WATCH_ORDER)

        assertEquals(DetailPageTab.COMMENTS, memory.selectedFor("ANIME:7"))
        assertEquals(DetailPageTab.WATCH_ORDER, memory.selectedFor("MANGA:7"))
    }

    @Test
    fun `detail tab animation follows tab order in both directions`() {
        assertEquals(1, detailTabDirection(DetailPageTab.INFO, DetailPageTab.COMMENTS))
        assertEquals(-1, detailTabDirection(DetailPageTab.COMMENTS, DetailPageTab.INFO))
    }
}
