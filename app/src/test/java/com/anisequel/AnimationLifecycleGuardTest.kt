package com.anisequel

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression guards for animation defects that only show on a device.
 *
 * Each one here reached the codebase because the visible symptom was subtle:
 * an animation short-circuiting the lifecycle hook that was supposed to pause
 * it, a press node keeping a squashed scale after detach, an exiting overlay
 * still swallowing taps, a toast not replaying a repeated line, or a Coil
 * callback writing state while the same composition read it. A JVM test cannot
 * watch the frames, so it pins the shape of the fix in source, the same way
 * [AnimationDisciplineTest] does.
 */
class AnimationLifecycleGuardTest {

    private val root = findProjectRoot()

    private fun source(path: String): String =
        File(root, "app/src/main/java/com/anisequel/$path").readText()

    /** Strip comments so an explanation of the old bug cannot satisfy a rule. */
    private fun code(path: String): String = source(path)
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
        .replace(Regex("//[^\\n]*"), "")

    @Test
    fun `shimmer asks about resume before deciding it is still`() {
        val shimmer = code("ui/components/ShimmerLoading.kt")
        assertTrue(
            "rememberIsResumed must be evaluated unconditionally before the still check",
            Regex(
                "val resumed = rememberIsResumed\\(\\)\\s*" +
                    "val still = ExpressiveMotion\\.speed == MotionStyle\\.INSTANT \\|\\| !resumed"
            ).containsMatchIn(shimmer)
        )
        assertFalse(
            "the short-circuiting resume call is back",
            shimmer.contains("|| !rememberIsResumed()")
        )
    }

    @Test
    fun `the wavy ring asks about resume before gating on animate`() {
        val ring = code("ui/components/detail/info/NovaWavyRing.kt")
        assertTrue(
            "rememberIsResumed must be unconditional",
            Regex(
                "val resumed = rememberIsResumed\\(\\)\\s*" +
                    "val motionEnabled = animate && resumed && onScreen"
            ).containsMatchIn(ring)
        )
        assertFalse(
            "animate must not short-circuit the lifecycle hook",
            ring.contains("animate && rememberIsResumed()")
        )
    }

    @Test
    fun `a notification row records shown before its stagger delay`() {
        val row = code("ui/screens/notifications/NotificationRow.kt")
        val shown = row.indexOf("shown = true")
        val delay = row.indexOf("if (!instant && index < 10) delay(index * 26L)")
        val animate = row.indexOf("entrance.animateTo(1f, ExpressiveMotion.SettleSpatial)")
        assertTrue("the entrance flag is missing", shown >= 0)
        assertTrue("the instant-aware stagger is missing", delay > shown)
        assertTrue("the entrance animation is missing", animate > delay)
    }

    @Test
    fun `the recovery overlay stops taking taps while it fades out`() {
        val overlay = code("ui/components/ApiRecoveryOverlay.kt")
        assertTrue(
            "the pointer input must be keyed on visibility and return while hidden",
            overlay.contains(".pointerInput(visible)") &&
                overlay.contains("if (!visible) return@pointerInput") &&
                overlay.contains("detectTapGestures(onTap = { onFinished() })")
        )
    }

    @Test
    fun `hidden sequels forget that they were expanded when emptied`() {
        val section = code("ui/components/HiddenSequelsSection.kt")
        assertTrue(
            "an emptied hidden list must clear the saved expanded flag",
            section.contains("LaunchedEffect(hiddenSequels.isEmpty())") &&
                Regex("if \\(hiddenSequels\\.isEmpty\\(\\)\\) expanded = false")
                    .containsMatchIn(section)
        )
    }

    @Test
    fun `press nodes reset their scale when detached`() {
        val press = code("ui/components/expressive/PressModifiers.kt")
        assertFalse(
            "the scale must be replaceable on detach, not a fixed val",
            press.contains("private val scale = Animatable(1f)")
        )
        assertTrue(
            "both press nodes must own mutable scale state",
            Regex("private var scale = Animatable\\(1f\\)").findAll(press).count() == 2 &&
                Regex("private var scaleState: State<Float> = scale\\.asState\\(\\)")
                    .findAll(press).count() == 2
        )
        assertEquals(
            "each press node needs one resetScale helper",
            2,
            Regex("private fun resetScale\\(\\)").findAll(press).count()
        )
        assertTrue(
            "both onDetach paths must reset the scale",
            Regex("resetScale\\(\\)").findAll(press).count() >= 4
        )
    }

    @Test
    fun `a repeated joke is a new arrival for the toast animation`() {
        val pill = code("ui/components/JokeToastPill.kt")
        assertTrue(
            "the toast AnimatedContent must key on the arrival token too",
            pill.contains("targetState = joke to lineKey") &&
                pill.contains("lineKey: Any? = null")
        )
        val host = code("ui/components/JokeToastHost.kt")
        assertTrue(
            "the host must hand its show counter to the pill",
            host.contains("lineKey = lineShown")
        )
    }

    @Test
    fun `the fade-up line is gated on resume without restarting`() {
        val text = code("ui/components/JokeText.kt")
        assertTrue(
            "FadeUpLine needs an unconditional resume read and gate",
            text.contains("val resumed = rememberIsResumed()") &&
                Regex(
                    "LaunchedEffect\\(line, resumed\\) \\{\\s*" +
                        "if \\(!resumed\\) return@LaunchedEffect\\s*" +
                        "progress\\.animateTo\\(1f, ExpressiveMotion\\.FastSpatial\\)"
                ).containsMatchIn(text)
        )
        assertFalse(
            "the un-gated FadeUpLine effect is back",
            text.contains("LaunchedEffect(line) {")
        )
    }

    @Test
    fun `the saved copy visibility animation is labelled`() {
        val pill = code("ui/components/SavedCopyPill.kt")
        assertTrue(
            "AnimatedVisibility needs a label for inspection",
            pill.contains("label = \"saved_copy_pill\"")
        )
    }

    @Test
    fun `the custom gif observes painter state instead of writing state in Coil callbacks`() {
        val renderer = code("ui/components/refresh/RefreshAnimationRenderer.kt")
        assertTrue(
            "the custom gif must observe the painter state from an effect",
            renderer.contains("rememberAsyncImagePainter(model = request)") &&
                renderer.contains("val painterState = painter.state") &&
                renderer.contains("LaunchedEffect(painterState)")
        )
        assertTrue(
            "a failed painter must still report FAILED",
            renderer.contains("is AsyncImagePainter.State.Error ->") &&
                renderer.contains("RefreshGifLoadState.FAILED")
        )
        assertFalse(
            "composition-time Coil callbacks must not write load state",
            renderer.contains("onLoading = {") ||
                renderer.contains("onSuccess = {") ||
                renderer.contains("onError = {")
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
