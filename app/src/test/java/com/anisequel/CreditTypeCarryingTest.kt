package com.anisequel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A credit tap must carry the title's media type into the detail fetch.
 *
 * The shipped failure: the recommendation preview fetched every title as
 * `"ANIME"` and set its current id from a person-page appearance without the
 * appearance's type. AniList ids are only unique inside their namespace, so
 * a manga credit (a creator's works, a source novel in the relations)
 * resolved against the anime namespace - the wrong title, or a 404 behind a
 * bare error message - and the tap read as "manga credits do not open".
 *
 * No JVM test can open that sheet, so the guard is the source: the fetch
 * must take its type from state the hops set, never from a literal. The
 * second pin is the cast row's other half: the voice actor line must have
 * its own opener, or tapping the actor opens the character around them.
 */
class CreditTypeCarryingTest {

    @Test
    fun `the recommendation preview fetches the type the hop carried, not a literal`() {
        val sheet = source(
            "app/src/main/java/com/anisequel/ui/screens/recommend/RecommendationMediaSheet.kt"
        )

        assertFalse(
            "the preview fetches a hardcoded ANIME again: a manga id resolved " +
                "in the anime namespace opens the wrong title or none at all",
            sheet.contains("getMediaDetail(currentId, \"ANIME\")")
        )
        assertTrue(
            "a person-page appearance no longer replaces the fetch type",
            sheet.contains("currentType = appearance.type")
        )
        assertTrue(
            "a relation hop no longer replaces the fetch type",
            sheet.contains("currentType = node.type")
        )
    }

    @Test
    fun `the cast row opens the voice actor, not only the character`() {
        val talent = source(
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoTalent.kt"
        )
        val page = source(
            "app/src/main/java/com/anisequel/ui/components/detail/info/NovaInfoPage.kt"
        )

        assertTrue(
            "the cast card has no voice-actor opener: the actor line is dead " +
                "art inside a card that opens the character",
            talent.contains("onOpenVoiceActor")
        )
        assertTrue(
            "the info page no longer hands the staff opener to the cast row",
            page.contains("onOpenVoiceActor = onOpenStaff")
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
