package com.anisequel

import com.anisequel.domain.ui.NovaHomeSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * How a saved Nova Home order is read back.
 *
 * The order is a persisted list, so the failure that matters is a section
 * disappearing after an upgrade or a hand-edited preference. `parse` deliberately
 * appends anything the stored value does not mention; these cases pin that
 * repair rather than the current four names.
 */
class NovaHomeSectionTest {

    @Test
    fun `recommendations ship below the missed sequels`() {
        val order = NovaHomeSection.DefaultOrder

        assertEquals(NovaHomeSection.RECOMMENDATIONS, order.last())
        assertTrue(
            "the sequel feed is the list readers open Home for",
            order.indexOf(NovaHomeSection.MISSED_SEQUELS) <
                order.indexOf(NovaHomeSection.RECOMMENDATIONS)
        )
    }

    @Test
    fun `an empty value falls back to the shipped order`() {
        assertEquals(NovaHomeSection.DefaultOrder, NovaHomeSection.parse(null))
        assertEquals(NovaHomeSection.DefaultOrder, NovaHomeSection.parse(""))
        assertEquals(NovaHomeSection.DefaultOrder, NovaHomeSection.parse("not_a_section"))
    }

    @Test
    fun `missing and unknown names are repaired, not dropped`() {
        val repaired = NovaHomeSection.parse("recommendations,not_a_section")

        assertEquals(
            listOf(
                NovaHomeSection.RECOMMENDATIONS,
                NovaHomeSection.CONTINUE_WATCHING,
                NovaHomeSection.ARRIVING,
                NovaHomeSection.MISSED_SEQUELS
            ),
            repaired
        )
    }

    @Test
    fun `duplicates do not draw a shelf twice`() {
        val repaired = NovaHomeSection.parse(
            "arriving,arriving,continue_watching,missed_sequels,recommendations"
        )

        assertEquals(repaired.distinct(), repaired)
        assertEquals(NovaHomeSection.DefaultOrder.size, repaired.size)
    }

    @Test
    fun `serialize round-trips a custom order as stable names`() {
        val custom = listOf(
            NovaHomeSection.RECOMMENDATIONS,
            NovaHomeSection.MISSED_SEQUELS,
            NovaHomeSection.CONTINUE_WATCHING,
            NovaHomeSection.ARRIVING
        )

        assertEquals(custom, NovaHomeSection.parse(NovaHomeSection.serialize(custom)))
        assertEquals(
            "recommendations,missed_sequels,continue_watching,arriving",
            NovaHomeSection.serialize(custom)
        )
    }
}
