package com.anisequel

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Activity / Friends / Messages / Global switcher is one full-width capsule.
 *
 * It used to be a horizontally scrolling row of separate chips. On a phone the
 * row started at the left edge, the opt-in Global chip could push Messages past
 * the right edge, and the chips answered as checkboxes rather than as one
 * exclusive choice. These assertions pin the shared capsule, the preserved route
 * numbers and tags, and the fallback that keeps a hidden Global segment from
 * reappearing later.
 */
class ProfileActivitySegmentsTest {

    private val root = findProjectRoot()

    private fun source(path: String): String = File(root, path).readText()

    private fun codeOnly(path: String): String = source(path)
        .replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
        .replace(Regex("//[^\\n]*"), "")

    @Test
    fun `the activity segments use the full-width shared capsule, not a scrolling chip row`() {
        val code = codeOnly(
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileActivityPage.kt"
        )

        assertTrue(
            "the segments must be drawn by the shared equal-width capsule",
            code.contains("ExpressivePolygonSegmentedBar(")
        )
        assertFalse(
            "a horizontally scrolling chip row can hide Messages past the screen edge",
            code.contains("horizontalScroll(")
        )
        assertFalse(
            "separate ExpressiveStateChip buttons announce themselves as Checkbox",
            code.contains("ExpressiveStateChip(")
        )
    }

    @Test
    fun `the segment numbers and legacy tags are preserved in visual order`() {
        val code = source(
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileActivityPage.kt"
        )

        listOf(
            "internal const val SEGMENT_ACTIVITY = 0",
            "internal const val SEGMENT_FRIENDS = 1",
            "internal const val SEGMENT_MESSAGES = 2",
            "internal const val SEGMENT_GLOBAL = 3"
        ).forEach { declaration ->
            assertTrue(
                "route-facing segment number changed: $declaration",
                code.contains(declaration)
            )
        }
        listOf(
            "profile_segment_activity",
            "profile_segment_friends",
            "profile_segment_messages",
            "profile_segment_global"
        ).forEach { tag ->
            assertTrue("profile segment tag disappeared: $tag", code.contains(tag))
        }
        val globalAdd = code.indexOf("if (showGlobalSegment) add(SEGMENT_GLOBAL)")
        assertTrue("Global must stay optional and last", globalAdd > code.indexOf("add(SEGMENT_MESSAGES)"))
    }

    @Test
    fun `turning the global stream off clears a saved global selection`() {
        val code = codeOnly(
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileActivityPage.kt"
        )

        assertTrue(
            "without clearing the saved index, re-enabling the setting jumps back to Global",
            code.contains("LaunchedEffect(showGlobalSegment)") &&
                code.contains("segment = SEGMENT_ACTIVITY")
        )
    }

    @Test
    fun `the shared bar keeps radio semantics and lets callers preserve their tags`() {
        val controls = codeOnly(
            "app/src/main/java/com/anisequel/ui/components/expressive/ExpressiveControls.kt"
        )

        assertTrue(
            "the shared segment bar must keep exclusive radio semantics",
            controls.contains("role = Role.RadioButton")
        )
        assertTrue(
            "a caller's established segment tag must override the default tag",
            controls.contains("option.testTag ?: \"\${EXPRESSIVE_TAG}polygon_segment_\${option.label}\"")
        )
        assertTrue(
            "custom tags live on SegmentedOption",
            controls.contains("val testTag: String? = null")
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
}
