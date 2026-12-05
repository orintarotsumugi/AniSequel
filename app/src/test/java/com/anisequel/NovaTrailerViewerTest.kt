package com.anisequel

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two halves of the trailer surface that no JVM unit test can see: the native view
 * configuration and the composition around it.
 *
 * Every assertion here is a requirement that a shipped failure produced. The previous
 * build started the embed while the `WebView` was `INVISIBLE`, forced a layer on the
 * native view, and treated `onPageFinished` as the player. The audio played over a black
 * picture and the app reported success. The old tests pinned that design, so they passed.
 * These pin the replacement: the view is visible from its first attached frame on the
 * platform default layer, the page is loaded only after layout, and the only thing that
 * can reveal the transport is the player's own ready event followed by a state that
 * means it has a stream - which goes straight through one pure reducer in
 * `TrailerPlayerState`.
 */
class NovaTrailerViewerTest {

    @Test
    fun `the player is visible from creation and keeps the platform default layer`() {
        val player = codeOnly(source(EMBED))

        assertTrue(player.contains("alpha = 1f"))
        assertTrue("the WebView must be visible before it loads", player.contains("visibility = View.VISIBLE"))
        assertFalse("a hidden WebView is the audio-over-black bug", player.contains("View.INVISIBLE"))
        assertFalse(
            "a forced layer on Chromium's video plane is the black-picture bug",
            player.contains("setLayerType(")
        )
    }

    @Test
    fun `the page's bridge reports and does nothing else`() {
        val player = codeOnly(source(EMBED))
        val controller = codeOnly(source(CONTROLLER))

        // The document is Dantotsu's, and so is its channel: it used to report
        // through console lines this app parsed, and a parser on both sides of a
        // language boundary was the part that could drift. The rule this replaced
        // was "no bridge at all", and the requirement behind it still holds, so it
        // is what this pins: the interface reports, it cannot be asked to do
        // anything, and it lives no longer than the view it was added to.
        assertTrue("the page reports through the bridge", player.contains("addJavascriptInterface("))
        val bridge = functionBody(player, "internal class TrailerBridge(")
        assertEquals(
            "three reporting methods, and no command surface",
            3,
            bridge.split("@JavascriptInterface").size - 1
        )
        assertTrue(bridge.contains("fun onReady(duration: Double)"))
        assertTrue(bridge.contains("fun onStateChanged(state: Int)"))
        assertTrue(bridge.contains("fun onError(code: Int)"))
        assertFalse(
            "a bridge method that takes orders is a callable surface",
            bridge.contains("fun play(")
        )
        assertTrue(
            "the interface is removed with the view it was added to",
            controller.contains("removeJavascriptInterface")
        )
        assertTrue(
            "removal has to name the same constant the interface was added under, " +
                "or it quietly removes nothing",
            controller.contains("removeJavascriptInterface(TRAILER_BRIDGE_NAME)")
        )
    }

    @Test
    fun `a page that starts after the refusal is silenced again`() {
        val controller = codeOnly(source(CONTROLLER))
        val signals = functionBody(controller, "fun onSignal(")

        // The page's ten-second fallback can fire after the app has shown its
        // failure panel, and YouTube autoplays on `onReady`. The reducer treats a
        // late ready as a no-op on purpose; the page does not, so the trailer
        // would start sounding underneath a panel whose transport is unmounted -
        // nothing left to stop it with. Both late paths therefore have to pause
        // the page, and a late ready must not cancel or re-arm the watchdog.
        assertTrue(
            "a late ready after the refusal must pause the page",
            signals.contains("state.phase is TrailerPhase.Failed")
        )
        assertTrue(
            "the pause goes to the page, not only to the reduced state",
            signals.contains("pauseNovaTrailer(view)")
        )
    }

    @Test
    fun `a ready page that never paints keeps the first-frame deadline`() {
        val controller = codeOnly(source(CONTROLLER))
        val ready = functionBody(controller, "is NovaTrailerSignal.Ready ->")

        // `onReady` proves the iframe exists, not that a frame was painted. The old
        // branch cleared the deadline here, so a ready-but-black player kept its
        // live transport, drew no error card and offered no retry - the reported
        // black frame. The deadline has to survive the ready event and clear only
        // when the reducer has left Loading.
        assertFalse(
            "a ready event must not clear the first-frame deadline",
            ready.contains("cancelWatchdog")
        )
        assertTrue(
            "the deadline is cleared once PLAYING or BUFFERING has been reduced",
            controller.contains("if (state.phase != TrailerPhase.Loading) cancelWatchdog()")
        )
        assertTrue(
            "the deadline is armed again for each attempt",
            controller.contains("postDelayed(deadline, NOVA_TRAILER_FIRST_FRAME_TIMEOUT_MILLIS)")
        )
    }

    @Test
    fun `the page loads once, after layout, and never waits on page-finished`() {
        val player = codeOnly(source(EMBED))

        assertTrue(player.contains("isAttachedToWindow"))
        assertTrue(player.contains("!webView.isShown"))
        assertTrue(player.contains("webView.width <= 0 || webView.height <= 0"))
        assertTrue(player.contains("loadDataWithBaseURL("))
        assertFalse(
            "a page-finished callback is not the player becoming ready",
            player.contains("override fun onPageFinished(view: WebView?, url: String?) {")
        )
        assertTrue(player.contains("override fun onPageFinished(view: WebView?, url: String?) = Unit"))
    }

    @Test
    fun `the player is sandboxed to YouTube and never allows mixed content`() {
        val player = codeOnly(source(EMBED))

        assertTrue(player.contains("MIXED_CONTENT_NEVER_ALLOW"))
        assertTrue(player.contains("mediaPlaybackRequiresUserGesture = false"))
        assertTrue(player.contains("setSupportMultipleWindows(false)"))
        assertTrue(player.contains("setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)"))
        assertTrue(player.contains("allowFileAccess = false"))
        assertTrue(player.contains("allowContentAccess = false"))
        assertTrue(player.contains("request?.deny()"))
    }

    @Test
    fun `a dead renderer is a failure, not an app termination`() {
        val player = codeOnly(source(EMBED))
        val handler = functionBody(player, "override fun onRenderProcessGone(")

        assertTrue(handler.contains("NOVA_TRAILER_CODE_RENDERER_GONE"))
        assertTrue("returning false terminates the app with the dead renderer", handler.contains("return true"))
        val mainError = functionBody(player, "override fun onReceivedError(")
        assertTrue(mainError.contains("request?.isForMainFrame != true"))
        assertTrue(mainError.contains("NOVA_TRAILER_CODE_LOAD_FAILED"))
    }

    @Test
    fun `the dialog window is opaque and the video view is never composited`() {
        val viewer = codeOnly(source(VIEWER))
        val stage = functionBody(viewer, "private fun NovaTrailerStage(")

        assertTrue(viewer.contains("setDimAmount(0f)"))
        assertTrue(viewer.contains("setBackgroundDrawable(ColorDrawable(AndroidColor.BLACK))"))
        assertTrue(viewer.contains("setFormat(PixelFormat.OPAQUE)"))
        assertTrue(viewer.contains("WindowCompat.setDecorFitsSystemWindows(window, false)"))

        assertTrue("the stage fills the hole", stage.contains(".fillMaxSize()"))
        assertTrue(stage.contains("AndroidView("))
        assertTrue(stage.contains("background(Color.Black)"))
        assertFalse("the native view must not be faded", stage.contains("alpha"))
        assertFalse("neither a clip nor a layer may wrap the video view", stage.contains("clip(") || stage.contains("graphicsLayer"))
        assertTrue("the loading ring is a sibling above the visible player", stage.contains("NovaTrailerLoading()"))
        assertTrue("a retry builds a new WebView", stage.contains("key(attempt)"))
        assertTrue(stage.contains("onRelease = { view -> controller.releaseView(view) }"))
    }

    @Test
    fun `close silences the page before the exit spring, and restores the orientation`() {
        val viewer = codeOnly(source(VIEWER))

        val pause = viewer.indexOf("controller.pauseForBackground()")
        val exit = viewer.indexOf("entrance.animateTo(0f")
        assertTrue("the close must pause before it animates out", pause in 0 until exit)
        assertTrue(viewer.contains("onDispose {"))
        assertTrue(viewer.contains("activity?.requestedOrientation = initialOrientation"))
        assertTrue("the dialog asks for landscape only while the reader wants it", viewer.contains("ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE"))
        assertTrue(viewer.contains("BackHandler(enabled = fullscreen && playable && !isClosing)"))
    }

    @Test
    fun `fullscreen moves the player instead of building a second one`() {
        val viewer = codeOnly(source(VIEWER))
        val content = functionBody(viewer, "private fun NovaTrailerViewerContent(")

        assertTrue(
            "the stage has to be one composition that moves between the two layouts",
            content.contains("movableContentOf")
        )
        assertEquals(
            "a second call site is a second composition, a new WebView and a trailer " +
                "that restarts from the beginning on the way into fullscreen",
            1,
            content.split("NovaTrailerStage(").size - 1
        )
        assertEquals(
            "both layouts have to draw the same moved content",
            2,
            content.split("stage(").size - 1
        )
    }

    @Test
    fun `the viewer reads one reduced state and never the old session`() {
        val viewer = codeOnly(source(VIEWER))
        val player = codeOnly(source(EMBED))

        assertTrue(viewer.contains("val playback = controller.state"))
        assertTrue(viewer.contains("playback.phase as? TrailerPhase.Failed"))
        assertTrue(viewer.contains("isNovaTrailerRetryable("))
        assertFalse("the deleted session is not a second source of truth", viewer.contains("NovaTrailerSession") || player.contains("NovaTrailerSession"))
        assertFalse(viewer.contains("NovaTrailerPhase"))
    }

    private fun functionBody(source: String, signature: String): String {
        val start = source.indexOf(signature)
        assertTrue("missing $signature", start >= 0)
        val bodyStart = source.indexOf('{', start)
        assertTrue("missing body for $signature", bodyStart >= 0)
        var depth = 0
        for (index in bodyStart until source.length) {
            when (source[index]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return source.substring(bodyStart, index + 1)
                }
            }
        }
        error("unterminated $signature")
    }

    private fun codeOnly(text: String): String =
        text.replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
            .replace(Regex("//[^\\n]*"), "")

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

    private companion object {
        const val VIEWER =
            "app/src/main/java/com/anisequel/ui/components/detail/info/NovaTrailerViewer.kt"
        const val EMBED =
            "app/src/main/java/com/anisequel/ui/components/detail/info/trailer/TrailerWebViewFactory.kt"
        const val CONTROLLER =
            "app/src/main/java/com/anisequel/ui/components/detail/info/trailer/TrailerPlayerController.kt"
    }
}
