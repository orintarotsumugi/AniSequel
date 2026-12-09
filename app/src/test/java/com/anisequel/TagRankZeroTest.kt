package com.anisequel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A tag nobody applied must not print as a 0% share.
 *
 * AniList's tag rank is the percentage of viewers who applied the tag, and
 * 0 is its "no viewers did" answer. The label printed it verbatim - "Kaiju
 * 0%" - a verdict of zero on a tag nobody had used, the same lie the score
 * label's zero guard exists to stop. No JVM test can compose the categories
 * section, so the guard is pinned at the source the way
 * [CreditTypeCarryingTest] pins its hops.
 */
class TagRankZeroTest {

    @Test
    fun `the tag label drops a zero rank instead of printing it`() {
        val section = source(
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoCategoriesSection.kt"
        )

        assertFalse(
            "the tag label prints an unguarded rank again",
            section.contains("rank?.let { \"$it%\" }")
        )
        assertTrue(
            "the tag label lost its zero guard",
            section.contains("rank?.takeIf { it > 0 }")
        )
    }

    private fun source(path: String): String = File(findProjectRoot(), path).readText()

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }
}
