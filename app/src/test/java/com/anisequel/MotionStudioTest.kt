package com.anisequel

import com.anisequel.data.repository.CoverFlightPreset
import com.anisequel.data.repository.MotionStudioSettings
import com.anisequel.ui.components.detail.CoverFlightVisuals
import com.anisequel.ui.components.detail.applyTo
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Motion studio, read off the source and its pure values.
 *
 * The editor is a page of sliders over a real animation, so three things are
 * worth pinning without a Compose harness: the page sits directly below Interface
 * in the hub, the preview is the real shared flight rather than its own copy of
 * the math, and the stored draft is clamped and copied at one boundary.
 */
class MotionStudioTest {

    private val settingsDir = "app/src/main/java/com/anisequel/ui/screens/settings/"
    private val presetsFile =
        "app/src/main/java/com/anisequel/ui/components/detail/CoverFlightPresets.kt"

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }

    private fun source(path: String): String {
        val file = File(findProjectRoot(), path)
        assertTrue("could not read ${file.path}", file.isFile)
        return file.readText()
    }

    private fun code(path: String): String = source(path)
        .replace(Regex("/[*][\\s\\S]*?[*]/"), "")
        .lines()
        .filterNot { it.trimStart().startsWith("//") }
        .joinToString("\n")

    @Test
    fun `motion studio sits directly below interface in the hub`() {
        val catalog = source(settingsDir + "SettingsV2Catalog.kt")
        assertTrue(
            "Motion studio is no longer directly beneath Interface in the hub",
            catalog.contains("SettingsPage.UI,\n                SettingsPage.MOTION,\n                SettingsPage.TYPE_AND_DISPLAY")
        )
        val screen = source(settingsDir + "SettingsScreen.kt")
        assertTrue("the enum has no motion studio page", screen.contains("\"Motion studio\""))
        val content = source(settingsDir + "SettingsPageContent.kt")
        assertTrue(
            "the motion studio page is not dispatched",
            content.contains("SettingsPage.MOTION -> MotionStudioTab(")
        )
        val hub = source(settingsDir + "SettingsHubRoot.kt")
        assertTrue(
            "the hub has no row tag for motion studio",
            hub.contains("SettingsPage.MOTION -> \"settings_row_motion\"")
        )
        val iface = source(settingsDir + "InterfaceTab.kt")
        assertFalse(
            "Interface still owns a motion row instead of the studio page",
            iface.contains("InterfaceSection.MOTION") || iface.contains("MotionSection(")
        )
    }

    @Test
    fun `the studio index lists the real card titles on the page`() {
        val catalog = source(settingsDir + "SettingsV2Catalog.kt")
        val tab = source(settingsDir + "MotionStudioTab.kt")
        val section = source(settingsDir + "MotionSection.kt")
        listOf("Live preview", "Page transitions", "Cover flight", "Smoothness").forEach { title ->
            assertTrue("the studio catalog lost \"$title\"", catalog.contains("\"$title\""))
            assertTrue("no card on Motion studio is titled \"$title\"", tab.contains("title = \"$title\""))
        }
        assertTrue(
            "the studio catalog lost the reused motion style card",
            catalog.contains("\"Style and sample\"")
        )
        assertTrue(
            "the style sample card no longer exists",
            section.contains("title = \"Style and sample\"")
        )
    }

    @Test
    fun `paper closing is a preset with fold depth and the other presets copy their curve`() {
        val varied = MotionStudioSettings.DEFAULT.copy(variation = 0.1f)
        val paper = CoverFlightPreset.PAPER_CLOSING.applyTo(varied)
        assertEquals(CoverFlightPreset.PAPER_CLOSING, paper.coverPreset)
        assertEquals(0.85f, paper.foldDepth, 0f)
        assertTrue("Paper closing no longer tips the sheet", paper.pitch > 6f)
        assertEquals("a preset must not overwrite variation", 0.1f, paper.variation, 0f)

        val arc = CoverFlightPreset.ARC.applyTo(paper)
        assertEquals("leaving Paper closing must clear its fold shading", 0f, arc.foldDepth, 0f)

        val straight = CoverFlightPreset.STRAIGHT.applyTo(varied)
        assertEquals(0f, straight.side, 0f)
        assertEquals(0f, straight.lift, 0f)
        assertEquals(0f, straight.swing, 0f)

        val custom = CoverFlightPreset.CUSTOM.applyTo(varied)
        assertEquals(varied.copy(coverPreset = CoverFlightPreset.CUSTOM), custom)
    }

    @Test
    fun `normalization clamps every stored motion value`() {
        val wild = MotionStudioSettings(
            side = 9f,
            drift = -9f,
            lift = 9f,
            zoom = 9f,
            tilt = 99f,
            swing = 9f,
            pitch = 99f,
            yaw = -99f,
            variation = 2f,
            foldDepth = -1f,
            shadowStrength = 3f,
            trailStrength = -2f,
            edgeBlur = 5f,
            cornerBloom = -1f,
            uiOpenSpeed = 0f,
            uiCloseSpeed = 9f,
            springStiffness = 0f,
            springBounce = 2f
        ).normalized()

        assertEquals(MotionStudioSettings.MAX_SIDE, wild.side, 0f)
        assertEquals(-MotionStudioSettings.MAX_DRIFT, wild.drift, 0f)
        assertEquals(MotionStudioSettings.MAX_LIFT, wild.lift, 0f)
        assertEquals(MotionStudioSettings.MAX_ZOOM, wild.zoom, 0f)
        assertEquals(MotionStudioSettings.MAX_TILT, wild.tilt, 0f)
        assertEquals(MotionStudioSettings.MAX_SWING, wild.swing, 0f)
        assertEquals(MotionStudioSettings.MAX_PITCH, wild.pitch, 0f)
        assertEquals(-MotionStudioSettings.MAX_YAW, wild.yaw, 0f)
        assertEquals(1f, wild.variation, 0f)
        assertEquals(0f, wild.foldDepth, 0f)
        assertEquals(1f, wild.shadowStrength, 0f)
        assertEquals(0f, wild.trailStrength, 0f)
        assertEquals(1f, wild.edgeBlur, 0f)
        assertEquals(0f, wild.cornerBloom, 0f)
        assertEquals(0.5f, wild.uiOpenSpeed, 0f)
        assertEquals(1.5f, wild.uiCloseSpeed, 0f)
        assertEquals(0.6f, wild.springStiffness, 0f)
        assertEquals(1f, wild.springBounce, 0f)

        val visuals = CoverFlightVisuals.from(wild)
        assertEquals(1f, visuals.shadowStrength, 0f)
        assertEquals(0f, visuals.trailStrength, 0f)
        assertEquals(1f, visuals.edgeBlur, 0f)
        assertEquals(0f, visuals.cornerBloom, 0f)
        assertEquals(0f, visuals.foldDepth, 0f)
    }

    @Test
    fun `the preview is the real shared flight and the real flights read the studio settings`() {
        val preview = code(settingsDir + "CoverFlightPreview.kt")
        listOf(
            "coverTravelBounds(",
            "coverFlightTrail(",
            "flightShape(",
            "coverFlightCurveFor(",
            "CoverFlightVisuals.from(",
            "coverFlightEdgeBlurPx(",
            "coverFlightVisuals("
        ).forEach { symbol ->
            assertTrue("the preview no longer uses the real flight's $symbol", preview.contains(symbol))
        }
        val detailFlight = code("app/src/main/java/com/anisequel/ui/components/detail/DetailCoverFlight.kt")
        assertTrue(
            "the card flight no longer reads the stored studio curve",
            detailFlight.contains("coverFlightCurveFor(MotionStudioRuntime.settings")
        )
        val viewer = code("app/src/main/java/com/anisequel/ui/components/detail/FullScreenCoverViewer.kt")
        assertTrue(
            "the viewer flight no longer reads the stored studio curve",
            viewer.contains("coverFlightCurveFor(") && viewer.contains("MotionStudioRuntime.settings")
        )
        assertTrue(
            "the shared fold/bloom modifier vanished",
            code(presetsFile).contains("fun Modifier.coverFlightVisuals(")
        )
    }

    @Test
    fun `the studio controls follow the shared settings discipline`() {
        val tab = code(settingsDir + "MotionStudioTab.kt")
        val preview = code(settingsDir + "CoverFlightPreview.kt")
        listOf(tab, preview).forEach { src ->
            assertFalse("a deprecated value-first Slider came back", src.contains("Slider(value ="))
            assertFalse("an inline spring came back", src.contains("spring("))
            assertFalse("animateColorAsState came back", src.contains("animateColorAsState("))
            assertFalse("valueRange came back", src.contains("valueRange"))
        }
        assertTrue("the studio sliders left CardDesignSlider", tab.contains("CardDesignSlider("))
        assertTrue("the studio chips left SettingsChoiceChip", tab.contains("SettingsChoiceChip("))
        assertTrue("the studio page stopped writing through ThemePreferences", tab.contains("setMotionStudio("))
        val screen = source(settingsDir + "SettingsScreen.kt")
        val motionEnum = screen.substringAfter("MOTION(").substringBefore("),")
        assertFalse(
            "Motion studio became a header-owning shelf instead of a flat studio page",
            motionEnum.contains("ownsHeader = true")
        )
    }

    @Test
    fun `the stored motion preferences are read written and cleared at one boundary`() {
        val prefs = source("app/src/main/java/com/anisequel/data/repository/ThemePreferences.kt")
        assertTrue(prefs.contains("MotionStudioStorage.read(preferences)"))
        assertTrue(prefs.contains("suspend fun setMotionStudio(settings: MotionStudioSettings)"))
        assertTrue(prefs.contains("MotionStudioStorage.write(preferences, settings)"))
        assertTrue("Reset leaves motion studio preferences behind", prefs.contains("MotionStudioStorage.clear(preferences)"))
        val storage = source("app/src/main/java/com/anisequel/data/repository/MotionStudioSettings.kt")
        assertTrue(storage.contains("fun read(preferences: Preferences): MotionStudioSettings"))
        assertTrue("the storage read does not clamp through normalized()", storage.contains(").normalized()"))
        assertTrue("the storage write does not clamp through normalized()", storage.contains("value.normalized()"))
    }

    @Test
    fun `motion studio cards collapse while the live preview stays open`() {
        val components = code(settingsDir + "SettingsComponents.kt")
        assertTrue(
            "SectionCard has no optional collapse state",
            components.contains("expanded: Boolean? = null") &&
                components.contains("onToggleExpanded: (() -> Unit)? = null")
        )
        assertTrue(
            "a collapsed SectionCard must omit its body from composition",
            components.contains("if (expanded != false)")
        )

        val tab = code(settingsDir + "MotionStudioTab.kt")
        listOf(
            "Page transitions",
            "Cover flight",
            "Smoothness",
            "Style and sample"
        ).forEach { title ->
            assertTrue(
                "\"$title\" is not wired to the accordion state",
                tab.contains("expanded = expandedCard == \"$title\"")
            )
        }
        val livePreview = tab
            .substringAfter("private fun LivePreviewCard(")
            .substringBefore("private fun SystemMotionNotice(")
        assertFalse(
            "Live preview must stay permanently expanded, not collapse with the editor",
            livePreview.contains("onToggleExpanded")
        )
        val section = code(settingsDir + "MotionSection.kt")
        assertTrue(
            "Style and sample cannot be toggled from the studio accordion",
            section.contains("expanded = expanded") &&
                section.contains("onToggleExpanded = onToggleExpanded")
        )
    }

    @Test
    fun `page transition preview uses the real settings transition with draft values`() {
        val preview = code(settingsDir + "PageTransitionPreview.kt")
        listOf(
            "settingsLevelTransition(settings)",
            "SettingsHubPreview(",
            "MotionStudioPagePreview(",
            "SettingsSubHeader(",
            "\"Settings\"",
            "\"Motion studio\"",
            "settings.uiTransition",
            "settings.uiOpenSpeed",
            "settings.uiCloseSpeed"
        ).forEach { symbol ->
            assertTrue(
                "the page preview no longer uses \"$symbol\"",
                preview.contains(symbol)
            )
        }
        assertFalse(
            "the page preview still calls the stored-runtime transition with no draft",
            preview.contains("settingsLevelTransition()")
        )

        val tab = code(settingsDir + "MotionStudioTab.kt")
        assertTrue(
            "the Page transitions card does not pass the draft and run into the preview",
            tab.contains("PageTransitionPreview(settings = draft, run = run)")
        )
        assertFalse(
            "the old rectangle PageTransitionDemo came back",
            tab.contains("PageTransitionDemo(") ||
                tab.contains("\"Settings page\"") ||
                tab.contains("\"Opened page\"")
        )
    }

    @Test
    fun `cover flight preview opens the Info page and reacts to draft edits`() {
        val preview = code(settingsDir + "CoverFlightPreview.kt")
        listOf(
            "Opening the Info page",
            "\"Info\"",
            "\"Library\"",
            "InfoPageMini(",
            "LibraryCardMini(",
            "coverTravelRect(",
            "PageMotionTokens.settleSpatial(",
            "snapshotFlow",
            "collectLatest",
            "snapTo(0.55f)"
        ).forEach { symbol ->
            assertTrue(
                "the cover preview lost \"$symbol\"",
                preview.contains(symbol)
            )
        }
        assertFalse(
            "the preview must replay on the draft spring, not the stored runtime spring",
            preview.contains("ExpressiveMotion.SettleSpatial")
        )
        assertTrue(
            "the live preview card does not describe the Info-page scene",
            source(settingsDir + "MotionStudioTab.kt").contains("Opening the Info page")
        )
    }

    @Test
    fun `cover flight preview draws the reader's cover over the painted fallback`() {
        val content = code(settingsDir + "SettingsPageContent.kt")
        assertTrue(
            "Motion studio does not receive the first cover from the reader's list",
            content.contains("motionPreviewEntry?.media?.let { cardPosterUrl(it) }") &&
                content.contains("previewCoverUrl = motionPreviewEntry?.media?.let { cardPosterUrl(it) }")
        )
        val tab = code(settingsDir + "MotionStudioTab.kt")
        assertTrue(
            "Motion studio does not forward the cover to the live preview",
            tab.contains("coverUrl = previewCoverUrl") &&
                tab.contains("coverTitle = previewCoverTitle")
        )
        val preview = code(settingsDir + "CoverFlightPreview.kt")
        listOf(
            "AsyncImage(",
            "ContentScale.Crop",
            "PreviewCover(",
            "CoverArtwork("
        ).forEach { symbol ->
            assertTrue(
                "the cover preview lost \"$symbol\"",
                preview.contains(symbol)
            )
        }
    }

    @Test
    fun `the preview stages can hold a frame and replay on tap`() {
        val preview = code(settingsDir + "CoverFlightPreview.kt")
        listOf(
            "rememberBoundSliderState(",
            "heldFrame",
            "onValueChange = onFrameChange",
            "motion_studio_cover_scrub",
            "Holding frame"
        ).forEach { symbol ->
            assertTrue(
                "the cover preview lost \"$symbol\" from its frame scrubber",
                preview.contains(symbol)
            )
        }
        val transition = code(settingsDir + "PageTransitionPreview.kt")
        listOf(
            "mutableIntStateOf(0)",
            "localReplay",
            "onClickLabel = \"Replay the page transition\"",
            "Tap to replay",
            "transitionSpeedLabel(settings.uiCloseSpeed)"
        ).forEach { symbol ->
            assertTrue(
                "the page preview lost \"$symbol\" from its tap replay",
                transition.contains(symbol)
            )
        }
    }

    @Test
    fun `draft settings reach the transition and spring helpers explicitly`() {
        val transitions = code(settingsDir + "SettingsTransitions.kt")
        assertTrue(
            "settingsLevelTransition has no draft override",
            transitions.contains("settings: MotionStudioSettings? = null")
        )
        listOf("settings?.uiTransition", "settings?.uiOpenSpeed", "settings?.uiCloseSpeed")
            .forEach { token ->
                assertTrue(
                    "settingsLevelTransition ignores \"$token\"",
                    transitions.contains(token)
                )
            }
        val tokens = code(
            "app/src/main/java/com/anisequel/ui/components/expressive/PageMotionTokens.kt"
        )
        assertTrue(
            "PageMotionTokens has no draft-driven settle spring",
            tokens.contains("fun settleSpatial(settings: MotionStudioSettings)")
        )
        val runtime = code(
            "app/src/main/java/com/anisequel/ui/components/expressive/MotionStudioRuntime.kt"
        )
        assertTrue(
            "MotionStudioRuntime cannot take an explicit draft source",
            runtime.contains("source: MotionStudioSettings? = null")
        )
    }

    @Test
    fun `the motion sample draws a style-aware comet flight in the draw phase`() {
        val section = code(settingsDir + "MotionSection.kt")
        val sample = section.substringAfter("internal fun MotionSample")
        listOf(
            "drawWithCache",
            "onDrawBehind",
            "travel.value",
            "impact.value",
            "ExpressiveMotion.DefaultSpatial",
            "ExpressiveMotion.FastSpatial",
            "ExpressiveMotion.PressSpatialIn",
            "ExpressiveMotion.PressSpatialOut",
            "PathEffect.dashPathEffect",
            "motionSampleLook(style)",
            "look.trailReach",
            "look.sparks",
            "motionGlyph(style)"
        ).forEach { symbol ->
            assertTrue(
                "the motion sample lost \"$symbol\" from its comet-flight stage",
                sample.contains(symbol)
            )
        }
        assertFalse(
            "the motion sample went back to recomposing on animated colours",
            sample.contains("animateColorAsState(")
        )
        listOf(
            "INSTANT",
            "SMOOTH",
            "SNAPPY",
            "CHILL",
            "FLOATY",
            "DREAMY"
        ).forEach { style ->
            assertTrue(
                "motionSampleLook has no visual entry for $style",
                section.contains("MotionStyle.$style -> MotionSampleLook(")
            )
        }
        assertTrue(
            "Instant must draw no trail, glow or sparks so the still style stays still",
            section.contains(
                "MotionStyle.INSTANT -> MotionSampleLook(trailReach = 0f, trailAlpha = 0f, glow = 0f, sparks = 0)"
            )
        )
    }
}
