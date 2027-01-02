package com.anisequel

import com.anisequel.domain.usecase.STAR_PROMPT_USAGE_THRESHOLD_MS
import com.anisequel.domain.usecase.starPromptDue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The star ask waits ten minutes of foreground use and obeys "never show again". */
class StarPromptPolicyTest {

    @Test
    fun `threshold is ten minutes`() {
        assertEquals(10L * 60L * 1000L, STAR_PROMPT_USAGE_THRESHOLD_MS)
    }

    @Test
    fun `not due before ten minutes`() {
        assertFalse(
            starPromptDue(
                accumulatedForegroundMs = STAR_PROMPT_USAGE_THRESHOLD_MS - 1L,
                dismissedForGood = false,
                promptedThisRun = false
            )
        )
    }

    @Test
    fun `due at ten minutes`() {
        assertTrue(
            starPromptDue(
                accumulatedForegroundMs = STAR_PROMPT_USAGE_THRESHOLD_MS,
                dismissedForGood = false,
                promptedThisRun = false
            )
        )
    }

    @Test
    fun `never due when dismissed for good`() {
        assertFalse(
            starPromptDue(
                accumulatedForegroundMs = STAR_PROMPT_USAGE_THRESHOLD_MS * 3L,
                dismissedForGood = true,
                promptedThisRun = false
            )
        )
    }

    @Test
    fun `not due twice in one run`() {
        assertFalse(
            starPromptDue(
                accumulatedForegroundMs = STAR_PROMPT_USAGE_THRESHOLD_MS * 3L,
                dismissedForGood = false,
                promptedThisRun = true
            )
        )
    }
}
