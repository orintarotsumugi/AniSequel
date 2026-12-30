package com.anisequel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.anisequel.data.repository.PosterPreferences
import com.anisequel.domain.poster.PosterBackgroundMode
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterDimensionPreset
import com.anisequel.domain.poster.PosterElement
import com.anisequel.domain.poster.PosterLayout
import com.anisequel.domain.poster.PosterMediaEdits
import com.anisequel.domain.poster.PosterTheme
import com.anisequel.domain.poster.PosterTone
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What survives the poster studio and what deliberately does not.
 *
 * ## Why the split is the requirement
 *
 * The design is a preference: the reader expects the look they built for one
 * title to be there for the next one and after a restart. The title's edits are
 * about that title. They were stored together at first, and the consequence is
 * the one this test exists to prevent: opening the exporter on a second title
 * drew the *first* title's rewritten synopsis, and nothing in the screen looked
 * wrong - it was still a poster of the right show, with a story that was not its
 * own.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PosterPreferencesTest {

    private fun preferences(): PosterPreferences =
        PosterPreferences(ApplicationProvider.getApplicationContext<Context>())

    @Test
    fun `the design is remembered after a restart`() = runTest {
        preferences().saveDesign(
            PosterDesign(
                theme = PosterTheme.MAGAZINE,
                preset = PosterDimensionPreset.STORY,
                visibleElements = setOf(PosterElement.TITLE, PosterElement.COVER)
            )
        )
        val restored = PosterPreferences(
            ApplicationProvider.getApplicationContext<Context>()
        ).loadDesign()
        assertEquals(PosterTheme.MAGAZINE, restored.theme)
        assertEquals(PosterDimensionPreset.STORY, restored.preset)
        assertEquals(setOf(PosterElement.TITLE, PosterElement.COVER), restored.visibleElements)
        // Turning Synopsis off for this design is a real choice and is remembered.
        assertFalse(PosterElement.SYNOPSIS in restored.visibleElements)
    }

    @Test
    fun `tone and background choices are remembered after a restart`() = runTest {
        preferences().saveDesign(
            PosterDesign(
                tone = PosterTone.DARK,
                backgroundMode = PosterBackgroundMode.VIGNETTE,
                backgroundStrength = 0.8f,
                backgroundArgb = 0xFF091026
            )
        )
        val restored = PosterPreferences(
            ApplicationProvider.getApplicationContext<Context>()
        ).loadDesign()
        assertEquals(PosterTone.DARK, restored.tone)
        assertEquals(PosterBackgroundMode.VIGNETTE, restored.backgroundMode)
        assertEquals(0.8f, restored.backgroundStrength)
        assertEquals(0xFF091026, restored.backgroundArgb)
    }

    @Test
    fun `one title's edits never appear on another title`() = runTest {
        val first = "ANIME_${System.nanoTime()}_A"
        val second = "ANIME_${System.nanoTime()}_B"
        val absent = "MANGA_${System.nanoTime()}_C"
        preferences().saveEdits(
            first,
            PosterMediaEdits(titleOverride = "First", synopsisOverride = "First story")
        )
        preferences().saveEdits(second, PosterMediaEdits(titleOverride = "Second"))

        val reloaded = PosterPreferences(ApplicationProvider.getApplicationContext<Context>())
        assertEquals("First", reloaded.loadEdits(first).titleOverride)
        assertEquals("First story", reloaded.loadEdits(first).synopsisOverride)
        assertEquals("Second", reloaded.loadEdits(second).titleOverride)
        // Writing the second title must not have carried the first's synopsis.
        assertNull(reloaded.loadEdits(second).synopsisOverride)
        assertEquals(PosterMediaEdits(), reloaded.loadEdits(absent))
    }

    @Test
    fun `an empty edit is removed rather than stored as an empty object`() = runTest {
        val store = preferences()
        val key = "ANIME_${System.nanoTime()}_EMPTY"
        store.saveEdits(key, PosterMediaEdits(hiddenGenres = setOf("Action")))
        assertEquals(setOf("Action"), store.loadEdits(key).hiddenGenres)

        store.saveEdits(key, PosterMediaEdits())
        assertFalse(key in store.loadAllEdits())
    }

    @Test
    fun `a preference file that cannot be read opens on the defaults`() = runTest {
        val store = preferences()
        assertTrue(store.decodeEdits("not json").isEmpty())
        // A known field with an unknown value falls back rather than failing the
        // whole document, so a design written by a build that had a theme this one
        // does not still opens as a poster.
        val decoded = store.decodeDesign(
            "{\"theme\":\"NOPE\",\"layout\":\"SPLIT\",\"preset\":\"SQUARE\"}"
        )
        assertEquals(PosterTheme.MINIMAL, decoded.theme)
        assertEquals(PosterLayout.SPLIT, decoded.layout)
        assertEquals(PosterDimensionPreset.SQUARE, decoded.preset)
        // A document written before tone and background existed opens on the
        // flat, original-paper defaults rather than failing or turning gradient.
        assertEquals(PosterTone.ORIGINAL, decoded.tone)
        assertEquals(PosterBackgroundMode.SOLID, decoded.backgroundMode)
        assertNull(decoded.backgroundArgb)
        // Not one byte of JSON opens on the defaults.
        assertEquals(PosterDesign(), store.decodeDesign("{\"theme\":"))
    }
}
