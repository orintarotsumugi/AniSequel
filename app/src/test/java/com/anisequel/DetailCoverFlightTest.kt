package com.anisequel

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.detail.CoverFlightCurve
import com.anisequel.ui.components.detail.DetailCoverFlightState
import com.anisequel.ui.components.detail.DetailCoverTarget
import com.anisequel.ui.components.detail.coverFlightTrailEnvelope
import com.anisequel.ui.components.detail.coverFlightTrailProgress
import com.anisequel.ui.components.detail.coverTravelRect
import com.anisequel.ui.components.detail.flightShape
import com.anisequel.ui.components.detail.toScreenRect
import com.anisequel.ui.components.detail.toWindowRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The poster that flies between a list card and the title page.
 *
 * The flight itself is two rectangles in two windows joined by a layout-phase
 * rectangle, and a JVM test cannot see it. What can be pinned is the shape of the
 * join - the press listener, the rectangles, the reveal, and the state machine
 * that decides which side draws - and the ways it used to break: a press listener
 * that swallowed the card's click, a copy that started from a rectangle measured
 * elsewhere, a page poster still drawn under it, and a landing that took away the
 * copy the close needed.
 */
class DetailCoverFlightTest {

    private val root = findProjectRoot()

    private val flight =
        "app/src/main/java/com/anisequel/ui/components/detail/DetailCoverFlight.kt"
    private val travel =
        "app/src/main/java/com/anisequel/ui/components/detail/CoverTravel.kt"
    private val viewerReveal =
        "app/src/main/java/com/anisequel/ui/components/detail/CoverViewerReveal.kt"
    private val sheet =
        "app/src/main/java/com/anisequel/ui/components/detail/SequelDetailSheet.kt"
    private val pageFile =
        "app/src/main/java/com/anisequel/ui/components/detail/SequelDetailPage.kt"

    /** The sheet owns the state; the page file owns the layout it hands to it. */
    private fun pageSource(): String = source(sheet) + source(pageFile)
    private val novaHero =
        "app/src/main/java/com/anisequel/ui/components/detail/info/NovaInfoHero.kt"

    @Test
    fun `the list records on the press without consuming it`() {
        val source = source(flight)

        assertTrue(
            "the rectangle is recorded on a pass that runs after the card, so the " +
                "press is gone by the time the click needs it",
            source.contains("awaitPointerEvent(PointerEventPass.Initial)")
        )
        assertFalse(
            "the listener consumes the event, so the card never opens",
            source.contains("consume()")
        )
        assertTrue(
            "the rectangle is measured against the screen rather than a parent, " +
                "so the dialog's window can compare it with its own",
            source.contains("boundsInWindow()")
        )
    }

    @Test
    fun `the copy is measured at the rectangle between the card and the page`() {
        val source = source(flight)

        assertTrue(
            "the copy is a fixed-shape picture scaled by a layer again, so it lands " +
                "on the page's crop shrunk into the card's rectangle - the pop this " +
                "fixed",
            source.contains("coverTravelBounds(") &&
                source.contains("target = target.rect") &&
                source.contains("progress = progress") &&
                source.contains("curve = curve")
        )
        assertFalse(
            "one shared layer factor fits the poster inside the card instead of on " +
                "it, so a square card's last frames show the page's crop standing " +
                "inside the card's own",
            source.contains("val startScale = min(")
        )
        assertTrue(
            "the picture is not cropped into the travelling rectangle, so the two " +
                "ends of the flight disagree with the card and the hero",
            source.contains("contentScale = ContentScale.Crop")
        )
        assertTrue(
            "the copy's shape is not morphed frame by frame between the card and " +
                "the page, so a circle, mixed corners or a cut-corner shape snaps",
            source.contains("flightShape(originShape, originCornerPx, target.shape, p)")
        )
        assertTrue(
            "the copy does not learn the pressed cover's full shape and corner, so " +
                "a card with a different Settings shape takes off with the hero's",
            source.contains("clipShape.cornerRadiusPx(rect.size, density)") &&
                source.contains("clipShape") &&
                source.contains("originShape = origin?.shape") &&
                source.contains("originCornerPx = origin?.cornerRadiusPx")
        )
        assertTrue(
            "the copy carries no poster-coloured wake, so the flight leaves no " +
                "trace of the cover it came from",
            source.contains(".coverFlightTrail(") &&
                source.contains("color = target.tint") &&
                source.contains("targetShape = target.shape")
        )
        assertTrue(
            "the copy carries the page's own poster shadow at the landing, so the " +
                "hand-off drops a halo off a poster that had one a frame earlier",
            source.contains("target.elevation.toPx() * p + 6.dp.toPx() * sin(p * PI).toFloat()") &&
                source.contains("ambientShadowColor = target.tint")
        )
    }

    @Test
    fun `the rectangle is the card's at rest and the page's when it lands`() {
        // A square grid card and a 2:3 hero: the pair a shared scale factor could
        // not land on. It fitted the poster's height inside the card and left a
        // third of the card's width uncovered, which is the close's last frame.
        val card = Rect(24f, 1900f, 224f, 2100f)
        val hero = Rect(122f, 320f, 238f, 494f)

        // Edge by edge rather than rect against rect: `Rect` is a value class over a
        // packed value, and two rects built from equal numbers are not equal objects.
        assertRect(
            "the copy must start on the rectangle the reader pressed",
            card,
            coverTravelRect(card, hero, 0f)
        )
        assertRect(
            "the copy must end on the poster the page measures",
            hero,
            coverTravelRect(card, hero, 1f)
        )
        assertRect(
            "the flight is a straight line between the two rectangles, not a " +
                "curve that slides sideways",
            Rect(73f, 1110f, 231f, 1297f),
            coverTravelRect(card, hero, 0.5f)
        )
        assertRect(
            "a press that starts mid-spring must not jump",
            card,
            coverTravelRect(card, hero, -1f)
        )
        assertRect(
            "a spring that overshoots must not fly past the poster",
            hero,
            coverTravelRect(card, hero, 2f)
        )
    }

    private fun assertRect(message: String, expected: Rect, actual: Rect) {
        assertEquals("$message - left", expected.left, actual.left, 0.001f)
        assertEquals("$message - top", expected.top, actual.top, 0.001f)
        assertEquals("$message - right", expected.right, actual.right, 0.001f)
        assertEquals("$message - bottom", expected.bottom, actual.bottom, 0.001f)
    }

    @Test
    fun `the travelling node still fills its parent so the copy cannot drift`() {
        val helper = source(travel)

        assertTrue(
            "the copy reports the travelling size, so the page's centred root Box " +
                "moves it toward the middle of the screen on the frames where it " +
                "is small",
            helper.contains("layout(nodeWidth, nodeHeight)") &&
                helper.contains("constraints.hasBoundedWidth")
        )
        assertTrue(
            "the picture is not measured at the travelling size, so Crop cannot " +
                "re-cut it and the box just clips a fixed crop",
            helper.contains("Constraints.fixed(width, height)")
        )
        assertTrue(
            "the rectangle is read while composing rather than while measuring, " +
                "so every frame of the flight recomposes the copy and asks Coil " +
                "for the poster again",
            helper.contains("coverTravelRect(origin, target, progress(), curve)")
        )
    }

    /**
     * Every cover flight uses the same varied path, and the path never moves an
     * endpoint.
     *
     * The title-page copy and the viewer's copy were two implementations of the
     * same travel, so a change to one never reached the other - the viewer had no
     * curve or lift at all while the sheet flight was straight. Both now ask
     * [CoverFlightCurve] for a seeded path with the bow, drift, lift, zoom and tilt
     * endpoint-zeroed by `sin(PI * p)`; these assertions pin that shared shape and
     * the exact hand-offs.
     */
    @Test
    fun `both cover flights share one varied curve whose endpoints stay exact`() {
        val text = source(flight)
        val viewer = source(viewerReveal)
        val fullViewer =
            "app/src/main/java/com/anisequel/ui/components/detail/FullScreenCoverViewer.kt"
        val full = source(fullViewer)

        assertTrue(
            "the title-page flight chooses its curve from Motion studio's settings",
            text.contains("coverFlightCurveFor(")
        )
        assertTrue(
            "the title-page overlay does not hand its curve to the copy",
            text.contains("curve = curve")
        )
        assertTrue(
            "the viewer overlay has no curve parameter, so it cannot share the flight shape",
            viewer.contains("curve: CoverFlightCurve = CoverFlightCurve.Straight")
        )
        assertTrue(
            "the viewer's copy does not use the curve",
            viewer.contains("curve = curve")
        )
        assertTrue(
            "the viewer does not choose a per-open curve",
            full.contains("coverFlightCurveFor(") && full.contains("curve = flightCurve")
        )

        val card = Rect(24f, 1900f, 224f, 2100f)
        val hero = Rect(122f, 320f, 238f, 494f)
        val curve = CoverFlightCurve.random(seed = 7)
        assertRect(
            "a curved flight must still start on the card's exact rectangle",
            card,
            coverTravelRect(card, hero, 0f, curve)
        )
        assertRect(
            "a curved flight must still land on the hero's exact rectangle",
            hero,
            coverTravelRect(card, hero, 1f, curve)
        )
        assertEquals("the flight must start unscaled", 1f, curve.scaleAt(0f), 0f)
        assertEquals("the flight must land unscaled", 1f, curve.scaleAt(1f), 0f)
        assertEquals("the flight must start unrotated", 0f, curve.rotationAt(0f), 0f)
        assertEquals("the flight must land unrotated", 0f, curve.rotationAt(1f), 0f)
        assertEquals("the flight must start unpitched", 0f, curve.pitchAt(0f), 0f)
        assertEquals("the flight must land unpitched", 0f, curve.pitchAt(1f), 0f)
        assertEquals("the flight must start unyawed", 0f, curve.yawAt(0f), 0f)
        assertEquals("the flight must land unyawed", 0f, curve.yawAt(1f), 0f)
        assertTrue(
            "the curve must actually lift the cover at the midpoint",
            curve.scaleAt(0.5f) > 1f && curve.rotationAt(0.5f) != 0f
        )
        val bowed = coverTravelRect(card, hero, 0.5f, curve)
        val straight = coverTravelRect(card, hero, 0.5f)
        assertTrue(
            "a curved flight's midpoint is identical to the straight line, so the " +
                "variation is invisible",
            bowed.left != straight.left || bowed.top != straight.top
        )
        assertNotEquals(
            "two seeds produce the same path, so successive opens cannot vary",
            CoverFlightCurve.random(seed = 1),
            CoverFlightCurve.random(seed = 2)
        )
        assertTrue(
            "the straight curve must be the identity for no-motion callers",
            CoverFlightCurve.Straight.isStraight
        )
    }

    @Test
    fun `the cover viewer's copy travels on the same rectangles`() {
        val reveal = source(viewerReveal)

        assertTrue(
            "the viewer still scales one fixed crop, so a wide banner is stretched " +
                "for the whole flight and the poster's crop swaps in at the end",
            reveal.contains("coverTravelBounds(") &&
                reveal.contains("progress = progress") &&
                reveal.contains("curve = curve")
        )
        assertTrue(
            "the viewer's copy is still cropped, so the frame it lands on is " +
                "letterboxed instead of full bleed",
            reveal.contains("contentScale = ContentScale.Crop")
        )
    }

    @Test
    fun `a url that does not match still finds the press that opened the page`() {
        val source = source(flight)

        assertTrue(
            "only exact URLs are matched, so every btttr cover opens with a fade " +
                "instead of a flight",
            source.contains("RECENT_MILLIS") && source.contains("maxByOrNull { it.value.atMillis }")
        )
        assertTrue(
            "the fallback rectangle is left behind, so a second title re-flies from it",
            source.contains("origins.remove(recent.key)")
        )
    }

    @Test
    fun `the page hides its own poster only while the copy is on stage`() {
        val page = pageSource()

        assertTrue(
            "the page's poster is drawn under the copy, so the landing shows two " +
                "copies of the same picture and a visible seam",
            source(novaHero).contains("LocalDetailCoverReveal")
        )
        assertTrue(
            "the page's own poster is not faded in the draw phase",
            source(novaHero).contains("alpha = coverReveal()")
        )
        assertTrue(
            "the copy outlives the page the reader is closing, or it cannot be " +
                "put back where it came from",
            page.contains("coverFlight.Overlay(posterUrl.orEmpty())")
        )
        // The copy ends the flight at the page's own shadow, so the hero has to
        // hand it the number its poster is drawn with - spelled once.
        assertTrue(
            "a hero draws its poster's shadow with a literal the copy never sees, " +
                "so the landing swaps a shadowed poster for a flat one",
            source(novaHero).contains("elevation = HERO_POSTER_ELEVATION")
        )
    }

    /**
     * The page may not move until the copy can actually draw its picture.
     *
     * Two failures shared one cause - the copy was only composed once the flight
     * had already started. A poster that took a few frames to decode therefore
     * appeared halfway through the open, and the page had already hidden its own
     * poster for it, so the hero was a flat tint until the image landed. The copy
     * is composed invisibly first, its picture is given a bounded moment to
     * arrive, and only then do the page and the copy leave together. A request
     * that never lands calls the flight off and the page opens on its own poster.
     */
    @Test
    fun `the open waits for the copy's picture before the page moves`() {
        val text = source(flight)
        val page = pageSource()

        assertTrue(
            "the copy is only composed once it is already meant to be visible, so " +
                "its picture has no frame to decode before the flight starts",
            text.contains("private val showable") && text.contains("armed.value")
        )
        assertTrue(
            "the page's own poster is hidden from the first frame, before there is a " +
                "copy to cover it - a slow decode leaves a hole where the artwork is",
            text.contains("if (onStage.value && painting.value && !abandoned.value) 0f else 1f")
        )
        assertTrue(
            "the flight never waits for the copy's picture",
            text.contains("awaitFlightBudget(COPY_WAIT_MILLIS)") &&
                text.contains("withTimeoutOrNull(millis)")
        )
        assertTrue(
            "a copy that never gets a picture still starts the flight and slides a " +
                "tinted rectangle across the page",
            text.contains("if (!awaitFlightBudget(COPY_WAIT_MILLIS)") &&
                text.contains("state.abandon()")
        )
        assertTrue(
            "the page's entrance is not held for the flight, so it fades in behind " +
                "a rectangle that is still decoding",
            page.contains("released = coverFlight.entranceGate") &&
                page.contains("flightKey = shownSubject.media.namespaceKey")
        )
    }

    /**
     * A flight that never measured a landing must leave the page's poster alone.
     *
     * The hero reports its rectangle once, and the copy waits a bounded number of
     * frames for it. If it never arrives there is no copy to land, so the page has
     * to keep drawing its own poster: hiding it for a copy that never comes puts a
     * hole where the picture should be for as long as the page is open, which is a
     * worse failure than not animating at all.
     */
    @Test
    fun `a flight that cannot start gives the page its poster back`() {
        val text = source(flight)

        assertTrue(
            "the reveal keeps the page's poster hidden even when no copy will ever " +
                "land, so a page that never measured one shows a hole",
            text.contains("abandoned.value")
        )
        assertTrue(
            "the bounded wait gives up without telling the page, so the poster " +
                "it was hiding is never drawn again",
            text.contains("state.abandon()")
        )
    }

    /**
     * A close after a landing must still have the picture to fly home.
     *
     * v2.6.8 took the copy out of the composition at the landing to stop a second
     * poster living for the whole session, but the close re-staged a copy that no
     * longer existed: the page hid its own poster, the sheet dismissed, and the
     * poster never travelled back to the card. The copy now stays composed at alpha
     * zero and shares the card's decoded bitmap (it asks for the card's rectangle),
     * so the landing does not remove it and [DetailCoverFlightState.begin] can put
     * it back on the close's first frame.
     */
    @Test
    fun `the close puts the same copy back after the landing`() {
        val target = DetailCoverTarget().apply {
            record(
                rect = Rect(16f, 64f, 132f, 238f),
                shape = RoundedCornerShape(12.dp),
                tint = Color.DarkGray,
                elevation = 18.dp,
                borderColor = Color.White,
                borderWidth = 1.dp
            )
        }
        val state = DetailCoverFlightState(
            // Screen pixels; the page converts it into its own window in `anchor`.
            screenOrigin = Rect(40f, 400f, 140f, 550f),
            target = target,
            progress = Animatable(1f)
        )

        state.arm()
        state.onCopyReady()
        assertTrue(
            "the copy is not the one drawing after it reports its picture",
            state.reveal() == 0f
        )

        state.land()
        assertTrue(
            "the landing leaves the page's poster hidden, so the page shows a hole",
            state.reveal() == 1f
        )

        // btttr answers after the page has opened; the copy's URL changes and its
        // painter reports Success again. That is a new picture for the close, not a
        // second opening. Re-staging it here hid the page's own poster while the
        // overlay stayed pinned at its final window rectangle, so scrolling moved
        // the page underneath it.
        state.onCopyReady()
        assertTrue(
            "a picture that arrives after the landing puts the copy back on stage, " +
                "so the page's poster is hidden for an overlay that will not move",
            state.reveal() == 1f
        )

        state.begin()
        assertTrue(
            "the close has no copy to stage, so the poster is hidden for a flight " +
                "that cannot happen and the sheet dismisses around a missing picture",
            state.reveal() == 0f
        )
    }

    /**
     * The close can beat the opening to the frame it lands on.
     *
     * Back is live while the copy is still flying in. If the opening then finishes
     * its spring, `land` hands the picture back to the page and the reverse flight
     * loses its copy halfway home. `beginClose` owns the progress from that point.
     */
    @Test
    fun aCloseThatOvertakesTheLandingKeepsTheCopyForTheWayBack() {
        val target = DetailCoverTarget().apply {
            record(
                rect = Rect(16f, 64f, 132f, 238f),
                shape = RoundedCornerShape(12.dp),
                tint = Color.DarkGray,
                elevation = 18.dp,
                borderColor = Color.White,
                borderWidth = 1.dp
            )
        }
        val state = DetailCoverFlightState(
            screenOrigin = Rect(40f, 400f, 140f, 550f),
            target = target,
            progress = Animatable(0f)
        )

        state.arm()
        state.onCopyReady()
        state.beginClose()
        state.land()

        assertTrue(
            "the opening lands on top of the close, so the page's poster replaces " +
                "the copy while it is flying home",
            state.reveal() == 0f
        )
        assertTrue("the close did not take over the flight", state.isClosing)
    }

    /**
     * The poster's frame is part of the poster.
     *
     * The copy drew the artwork, the tint and the shadow but not the one dp white
     * hairline the page draws around it, so the frame appeared a frame after the
     * landing - the only edge the flight did not make continuous.
     */
    @Test
    fun `the copy carries the poster's frame instead of landing without one`() {
        val text = source(flight)

        assertTrue(
            "the copy lands without the page's hairline, so the frame pops in after " +
                "the flight has already handed over",
            text.contains("drawOutline(") &&
                text.contains("shape.createOutline(size, layoutDirection, this)") &&
                text.contains("Stroke(width = target.borderWidth.toPx())")
        )
        assertTrue(
            "the target does not carry the frame, so the copy has no number to draw",
            text.contains("var borderColor: Color") && text.contains("var borderWidth: Dp")
        )
        assertTrue(
            "a hero draws a frame literal the copy never sees",
            source(novaHero).contains("HERO_POSTER_BORDER_WIDTH, posterBorder")
        )
    }

    /**
     * The copy has to ask for the picture the card already has.
     *
     * A plain `rememberAsyncImagePainter` has no layout size resolver, so the copy
     * decoded the poster at its original size: a different Coil cache key from the
     * card on screen a frame earlier, and a decode that often outlived the six-frame
     * wait. The open then abandoned the flight and cut to the page. Asking for the
     * card's rectangle is a memory hit; growing that picture is the flight.
     */
    @Test
    fun `the copy asks for the picture the card already decoded`() {
        val text = source(flight)

        assertTrue(
            "the copy requests the poster at its original size, so it misses the " +
                "card's cache entry and gives up before the second decode lands",
            text.contains("val decodeWidth = origin.width.roundToInt().coerceAtLeast(1)") &&
                text.contains(".size(decodeWidth, decodeHeight)")
        )
    }

    /**
     * A poster that has not decoded is a loading state, not a flat rectangle.
     *
     * The cards have drawn [com.anisequel.ui.components.cards.PosterPlaceholder]
     * behind their artwork since the grid's first cold start; the hero drew a
     * plain cover colour until the picture arrived, which reads as a missing image and
     * leaves the same blank on a request that never resolves.
     */
    @Test
    fun `a poster that is still loading shows the title`() {
        assertTrue(
            "the page's poster has no loading frame, so a cold open is a flat tint",
            source(novaHero).contains("PosterPlaceholder(")
        )
    }

    /**
     * The two windows do not share a frame of reference, and the flight does.
     *
     * The person sheet is anchored to the bottom edge of the display, so its window
     * origin is most of a screen below the activity's. A poster 200px down that
     * window is 1600px down the display, and the title page - spending the number as
     * if it were already screen space - started the copy's flight near the top of the
     * display instead of from the poster under the reader's finger. This is the
     * "sometimes", too: how wrong it was depended on how tall the sheet was.
     *
     * The conversion is a pure function for that reason - a JVM test cannot open two
     * windows, but it can pin what each one does with a rectangle at its edge.
     */
    @Test
    fun `a rectangle from a sheet's window is converted, not spent as screen space`() {
        val inSheetWindow = Rect(24f, 200f, 136f, 358f)
        // A phone's height of sheet, bottom anchored: the window starts at y = 1400.
        val sheetWindowOnScreen = IntOffset(0, 1400)

        val onScreen = toScreenRect(inSheetWindow, sheetWindowOnScreen)

        assertEquals("the x is already screen space in a full-width sheet", 24f, onScreen.left, 0.001f)
        assertEquals("the y did not move with its window", 1600f, onScreen.top, 0.001f)
        assertEquals("the size of the rectangle is not a position", inSheetWindow.width, onScreen.width, 0.001f)

        // The page's dialog sits at the top of the display, so it subtracts nothing and
        // the copy starts at the screen rectangle itself.
        // Edge by edge rather than rect against rect: `Rect` is a value class over a
        // `FloatArray`, and two rects built from equal numbers are not equal objects.
        val inTopWindow = toWindowRect(onScreen, IntOffset(0, 0))
        assertEquals(24f, inTopWindow.left, 0.001f)
        assertEquals(1600f, inTopWindow.top, 0.001f)
        assertEquals(136f, inTopWindow.right, 0.001f)
        assertEquals(1758f, inTopWindow.bottom, 0.001f)
        // A page in a window of its own converts into that window's place instead.
        val inPageWindow = toWindowRect(onScreen, IntOffset(0, 1480))
        assertEquals(24f, inPageWindow.left, 0.001f)
        assertEquals(120f, inPageWindow.top, 0.001f)
        assertEquals(136f, inPageWindow.right, 0.001f)
        assertEquals(278f, inPageWindow.bottom, 0.001f)
    }

    /**
     * Both edges of the flight convert, and neither one keeps its own window's space.
     *
     * The recording half is the one that regressed: the rectangle was stored exactly
     * as `boundsInWindow()` returned it, which is right only when the card is in the
     * same window as the page - true for the dashboard, wrong for every poster inside
     * the character sheet and for the studio page's floating sheet rows.
     */
    @Test
    fun `the press is recorded in screen space and anchored into the page's window`() {
        val text = source(flight)

        assertTrue(
            "the press's rectangle is stored in the recording window's space, so a " +
                "card inside a sheet flies in from the wrong place",
            text.contains("toScreenRect(rect, view.screenOffset())")
        )
        assertTrue(
            "the page spends the screen rectangle with the activity's window origin " +
                "instead of the dialog's, so the copy starts in the wrong place " +
                "whenever the two windows are not stacked at the display origin",
            text.contains("val windowView = LocalView.current") &&
                text.contains("anchor(windowView.screenOffset())")
        )
    }

    @Test
    fun `a close before the copy decodes still stages it for the reverse flight`() {
        val target = DetailCoverTarget().apply {
            record(
                rect = Rect(16f, 64f, 132f, 238f),
                shape = RoundedCornerShape(12.dp),
                tint = Color.DarkGray,
                elevation = 18.dp,
                borderColor = Color.White,
                borderWidth = 1.dp
            )
        }
        val state = DetailCoverFlightState(
            screenOrigin = Rect(40f, 400f, 140f, 550f),
            target = target,
            progress = Animatable(0f)
        )

        state.arm()
        state.beginClose()
        state.onCopyReady()

        assertTrue("the close still owns the flight", state.isClosing)
        assertTrue(
            "the reverse flight has no copy to draw because the close beat the decode",
            state.reveal() == 0f
        )
    }

    @Test
    fun `a timeout does not abandon the copy after closing or landing`() {
        val target = DetailCoverTarget().apply {
            record(
                rect = Rect(16f, 64f, 132f, 238f),
                shape = RoundedCornerShape(12.dp),
                tint = Color.DarkGray,
                elevation = 18.dp,
                borderColor = Color.White,
                borderWidth = 1.dp
            )
        }
        val closing = DetailCoverFlightState(
            screenOrigin = Rect(40f, 400f, 140f, 550f),
            target = target,
            progress = Animatable(0f)
        )
        closing.arm()
        closing.onCopyReady()
        closing.beginClose()
        closing.abandon()
        assertTrue("closing must keep the copy for the way back", closing.travels)

        val landed = DetailCoverFlightState(
            screenOrigin = Rect(40f, 400f, 140f, 550f),
            target = target,
            progress = Animatable(1f)
        )
        landed.arm()
        landed.onCopyReady()
        landed.land()
        landed.abandon()
        assertTrue("landing must keep the copy for a later close", landed.travels)
    }

    @Test
    fun `a blank url list does not steal a recent press`() {
        val flight = source(
            "app/src/main/java/com/anisequel/ui/components/detail/DetailCoverFlight.kt"
        )
        assertTrue(
            "blank URLs must be dropped before any map lookup or recent-press fallback",
            flight.contains(
                "val keys = urls.mapNotNull { it?.takeIf { value -> value.isNotBlank() } }"
            ) &&
                flight.contains("if (keys.isEmpty()) return@synchronized null")
        )
    }

    @Test
    fun `the viewer converts the caller's screen rectangle into its dialog window`() {
        val text = source(
            "app/src/main/java/com/anisequel/ui/components/detail/FullScreenCoverViewer.kt"
        )
        assertTrue(
            "the viewer hands the caller's window rectangle straight to its own dialog",
            text.contains("toWindowRect(it, dialogView.screenOffset())")
        )
        assertTrue(
            "the viewer must re-anchor its origin before every draw",
            text.contains("ViewTreeObserver.OnPreDrawListener") &&
                text.contains("addOnPreDrawListener(listener)") &&
                text.contains("removeOnPreDrawListener(listener)"))
        val info = source(
            "app/src/main/java/com/anisequel/ui/components/detail/info/NovaInfoPage.kt"
        )
        assertTrue(
            "the Info page records the poster origin in the sheet's window space",
            info.contains("toScreenRect(it, pageView.screenOffset())")
        )
        val studio = source(
            "app/src/main/java/com/anisequel/ui/screens/studio/StudioTitleCard.kt"
        )
        assertTrue(
            "the Studio hold-to-view poster never takes the press origin",
            studio.contains("DetailCoverFlight.take(listOf(posterUrl))") &&
                studio.contains("originCornerPx = coverOrigin?.cornerRadiusPx") &&
                studio.contains("originShape = coverOrigin?.shape")
        )
    }

    /**
     * The shape morph is exact at both ends and falls back to the target when
     * the caller has no origin shape, so no flight can land on a different
     * outline than the poster it hands over to.
     */
    @Test
    fun `the shape morph keeps the exact endpoints and falls back to the target`() {
        val card = RoundedCornerShape(4.dp)
        val hero = RoundedCornerShape(24.dp)

        assertTrue(
            "progress 0 must draw the pressed card's own shape",
            flightShape(card, 12f, hero, 0f) === card
        )
        assertTrue(
            "progress 1 must draw the page's exact shape",
            flightShape(card, 12f, hero, 1f) === hero
        )
        assertTrue(
            "a missing origin must keep the target shape instead of snapping square",
            flightShape(null, null, hero, 0.5f) === hero
        )
        assertTrue(
            "a square viewer landing must morph to a zero-corner rounded shape",
            flightShape(card, 12f, RectangleShape, 0.5f) !== card &&
                flightShape(card, 12f, RectangleShape, 0.5f) !== RectangleShape
        )
    }

    /**
     * The wake is invisible at both ends and sits behind the copy on the way
     * out as well as on the way in, so neither hand-off leaves a ghost.
     */
    @Test
    fun `the poster-coloured wake is zero at both ends and trails the direction of travel`() {
        assertEquals("the wake must be invisible at take-off", 0f, coverFlightTrailEnvelope(0f), 0f)
        assertEquals("the wake must be invisible after landing", 0f, coverFlightTrailEnvelope(1f), 0f)
        assertTrue(
            "the wake must be visible mid-flight",
            coverFlightTrailEnvelope(0.5f) > 0f
        )
        assertTrue(
            "an opening wake must lag behind the copy",
            coverFlightTrailProgress(0.6f, direction = 1f, lag = 0.1f) < 0.6f
        )
        assertTrue(
            "a closing wake must lag behind the copy in the other direction",
            coverFlightTrailProgress(0.6f, direction = -1f, lag = 0.1f) > 0.6f
        )
        assertEquals(
            "a trailing sample must never leave the flight's progress range",
            0f,
            coverFlightTrailProgress(0.01f, direction = 1f, lag = 0.1f),
            0f
        )
    }

    /**
     * A reverse flight must start from rest.
     *
     * Back while the opening spring is still moving used to hand its forward
     * velocity to the reverse spring. Progress briefly went past the endpoint,
     * where coverTravelRect clamps it, so the poster hung on the page for a
     * frame before travelling home. The viewer's exit had the same problem and
     * also faded the chrome to completion before starting the artwork, which
     * left a visible hold between the two motions.
     */
    @Test
    fun `reverse flights start from rest and the viewer exits together`() {
        val entrance = source("app/src/main/java/com/anisequel/ui/components/detail/SequelDetailEntrance.kt")
        val viewer = source("app/src/main/java/com/anisequel/ui/components/detail/FullScreenCoverViewer.kt")
        val flight = source(flight)

        assertTrue(
            "the detail close inherits the opening velocity, so the poster clamps " +
                "at the endpoint before returning",
            Regex("""travel\.animateTo\(\s*0f,\s*ExpressiveMotion\.SettleSpatial,\s*initialVelocity = 0f""")
                .containsMatchIn(entrance)
        )
        assertTrue(
            "the viewer's reveal close inherits velocity",
            viewer.contains("reveal.animateTo(0f, ExpressiveMotion.SettleSpatial, initialVelocity = 0f)")
        )
        assertTrue(
            "the viewer's chrome close inherits velocity",
            viewer.contains("chrome.animateTo(0f, ExpressiveMotion.FastEffects, initialVelocity = 0f)")
        )
        val overlayIndex = viewer.indexOf("onOverlayVisible(true)")
        val chromeCloseIndex = viewer.indexOf("chrome.animateTo(0f, ExpressiveMotion.FastEffects")
        assertTrue(
            "the close stages the travelling copy after the chrome fade, leaving a pause",
            overlayIndex >= 0 && chromeCloseIndex > overlayIndex &&
                viewer.substring(chromeCloseIndex - 80, chromeCloseIndex).contains("launch")
        )
        assertTrue(
            "the opening releases the page entrance on the painter's callback instead " +
                "of from the effect that starts the flight, so the two leave a frame apart",
            flight.contains("state.begin()") &&
                !flight.substringAfter("fun onCopyReady()").substringBefore("fun onCopyFailed()")
                    .contains("releaseEntrance()")
        )
    }

    /**
     * A curve's total offset is capped, not just its individual parts.
     *
     * The bow, sway, lift and S-bend are clamped together so a wide cover cannot
     * combine them into a path that crosses the controls around the poster.
     */
    @Test
    fun `the flight curve stays inside its corridor for every seed`() {
        val card = Rect(24f, 1900f, 224f, 2100f)
        val hero = Rect(122f, 320f, 238f, 494f)
        val cover = minOf(card.width, hero.width)
        for (seed in 1..32) {
            val curve = CoverFlightCurve.random(seed)
            for (step in 1 until 20) {
                val p = step / 20f
                val curved = coverTravelRect(card, hero, p, curve)
                val straight = coverTravelRect(card, hero, p)
                val dx = curved.left - straight.left
                val dy = curved.top - straight.top
                val distance = kotlin.math.sqrt(dx * dx + dy * dy)
                assertTrue(
                    "seed $seed at $p travels $distance px, beyond the flight corridor",
                    distance <= cover * 0.10f + 0.01f
                )
            }
        }
    }

    private fun source(path: String): String = File(root, path).readText()
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
        .replace(Regex("//[^\\n]*"), "")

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
