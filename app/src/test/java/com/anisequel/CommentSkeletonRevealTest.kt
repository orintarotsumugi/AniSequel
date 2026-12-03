package com.anisequel

import com.anisequel.ui.screens.profile.COMMENT_SKELETON_REVEAL_DELAY_MILLIS
import com.anisequel.ui.screens.profile.commentSkeletonDue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The comment skeleton waits out a fast answer instead of flashing.
 *
 * Opening a thread from a warm feed used to paint three grey rows on the first
 * frame and replace them before the shimmer had moved. The fix is a short hold
 * before the skeleton is allowed to stand in for the conversation; this pins the
 * gate and its one call site in the thread.
 */
class CommentSkeletonRevealTest {

    @Test
    fun `a fast comment answer never reaches the skeleton`() {
        assertFalse(commentSkeletonDue(isLoading = true, waitedMillis = 0))
        assertFalse(
            commentSkeletonDue(
                isLoading = true,
                waitedMillis = COMMENT_SKELETON_REVEAL_DELAY_MILLIS - 1
            )
        )
    }

    @Test
    fun `a slow answer gets the skeleton once the wait is over`() {
        assertTrue(
            commentSkeletonDue(
                isLoading = true,
                waitedMillis = COMMENT_SKELETON_REVEAL_DELAY_MILLIS
            )
        )
        assertTrue(
            commentSkeletonDue(
                isLoading = true,
                waitedMillis = COMMENT_SKELETON_REVEAL_DELAY_MILLIS + 1
            )
        )
    }

    @Test
    fun `a finished fetch never draws a skeleton`() {
        assertFalse(commentSkeletonDue(isLoading = false, waitedMillis = 0))
        assertFalse(
            commentSkeletonDue(
                isLoading = false,
                waitedMillis = Long.MAX_VALUE
            )
        )
    }

    @Test
    fun `the thread holds the loading item behind that gate`() {
        val source = File(
            findProjectRoot(),
            "app/src/main/java/com/anisequel/ui/screens/profile/ThreadList.kt"
        ).readText()

        assertTrue(
            "the loading item is still inserted before the gate has waited",
            source.contains("delay(COMMENT_SKELETON_REVEAL_DELAY_MILLIS)")
        )
        assertTrue(
            "the loading branch no longer asks the delayed gate",
            source.contains("val showSkeleton = commentSkeletonDue(")
        )
        assertTrue(
            "the skeleton item is not the thing the gate controls",
            source.contains("if (showSkeleton) commentSkeletonItem()")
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
