package com.anisequel

import com.anisequel.domain.ui.HomeSequelStyle
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Home skeleton must draw the sequel style the reader chose.
 *
 * The skeleton used to collapse nine styles into three shapes, so a reader on
 * Spotlight saw a 176dp banner placeholder and then a 1.6:1 still landed under
 * it. Each style now has its own skeleton; this pins the dispatch so a new style
 * cannot be added to the enum and silently fall through to the wrong placeholder.
 */
class NovaHomeSkeletonStyleTest {

    private val root = findProjectRoot()

    private fun source(path: String): String = File(root, path).readText()
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    @Test
    fun `every sequel style has a skeleton branch`() {
        val code = source(
            "app/src/main/java/com/anisequel/ui/screens/nova/NovaHomeSequelSkeletons.kt"
        )

        HomeSequelStyle.entries.forEach { style ->
            assertTrue(
                "HomeSequelStyle.$style has no skeleton branch, so the loading page " +
                    "would draw a different card than the one that replaces it",
                code.contains("HomeSequelStyle.$style ->")
            )
        }
    }

    @Test
    fun `each sequel style dispatches to its own skeleton`() {
        val code = source(
            "app/src/main/java/com/anisequel/ui/screens/nova/NovaHomeSequelSkeletons.kt"
        )
        val targets = HomeSequelStyle.entries.associateWith { style ->
            Regex("""HomeSequelStyle\.$style\s*->\s*(\w+)""")
                .find(code)
                ?.groupValues
                ?.get(1)
        }

        assertTrue(
            "every style must map to a skeleton function: $targets",
            targets.values.all { it != null }
        )
        assertTrue(
            "two styles share one skeleton, so one of them is drawn in the wrong shape: $targets",
            targets.values.filterNotNull().distinct().size == HomeSequelStyle.entries.size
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
