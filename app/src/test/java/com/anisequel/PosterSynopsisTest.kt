package com.anisequel

import com.anisequel.domain.poster.PosterMediaEdits
import com.anisequel.domain.poster.PosterSynopsis
import com.anisequel.domain.poster.PosterSynopsisLength
import com.anisequel.domain.poster.PosterSynopsisSignal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The synopsis recogniser, pinned.
 *
 * ## Why this is a requirement and not a preference
 *
 * The recogniser edits a reader's text. Everything here is a promise about what it
 * may touch: it lifts notes off the *front* and nothing else, it never returns a
 * story shorter than it can help, and what it does not recognise it returns
 * character for character. The failure mode of a recogniser is not an exception -
 * it is a poster that quietly prints two thirds of somebody's synopsis, which
 * nobody would look for in a log.
 */
class PosterSynopsisTest {

    @Test
    fun `a note is lifted off the front and the story is returned whole`() {
        val story = PosterSynopsis.recognize(
            "Note: This review contains spoilers for the finale. " +
                "A boy finds a robot in the ruins of his town and decides to keep it."
        )
        assertEquals(
            "A boy finds a robot in the ruins of his town and decides to keep it.",
            story.body
        )
        assertTrue(story.signals.contains(PosterSynopsisSignal.NOTE))
        assertEquals(1, story.lifted.size)
    }

    @Test
    fun `it never removes the last sentence`() {
        // The guard that matters. A synopsis that *is* the note - one sentence,
        // recognised, and therefore all of it - has to stay printable. Without the
        // `consumed + 1 >= sentences.size` check the poster showed an empty column.
        val onlyNote = PosterSynopsis.recognize("Note: Coming soon.")
        assertEquals("Note: Coming soon.", onlyNote.body)
        assertTrue(onlyNote.signals.isEmpty())
    }

    @Test
    fun `what it does not recognise comes back character for character`() {
        val untouched = "In a world where the sky is on fire, one girl learns to swim. " +
            "Her brother, meanwhile, finishes his homework."
        val story = PosterSynopsis.recognize(untouched)
        // Not "contains the same words": identical, spaces and all. An earlier draft
        // trimmed each sentence it inspected and then cut the original by the sum of
        // those lengths, so every inspection slid the story by one character.
        assertEquals(untouched, story.body)
        assertTrue(story.signals.isEmpty())
        assertTrue(story.lifted.isEmpty())
    }

    @Test
    fun `a signal is only recognised at the start`() {
        // "explicit" in the middle of a sentence is a story about something, not a
        // content warning - and the first draft matched it anywhere in the text.
        val story = PosterSynopsis.recognize(
            "Two students make an explicit pact that neither will ever tell."
        )
        assertTrue(story.signals.isEmpty())
        assertEquals(
            "Two students make an explicit pact that neither will ever tell.",
            story.body
        )
    }

    @Test
    fun `several notes in a row are all lifted and all named`() {
        val story = PosterSynopsis.recognize(
            "[Written by MAL Rewrite] Note: Contains nudity. " +
                "Based on the 2009 novel. A detective who cannot lie takes one case too many."
        )
        assertEquals(
            "A detective who cannot lie takes one case too many.",
            story.body
        )
        // All three notes, in enum order rather than in the order they were found:
        // the warning leads, because that is the one a reader deciding whether to
        // keep the note actually needs. "Note:" and "Contains nudity" are the same
        // sentence, so both kinds tag it.
        assertEquals(
            listOf(
                PosterSynopsisSignal.CREDIT,
                PosterSynopsisSignal.CONTENT_WARNING,
                PosterSynopsisSignal.NOTE,
                PosterSynopsisSignal.ADAPTATION
            ),
            story.signals
        )
        // The chips are deduplicated and read in the order the notes appeared.
        assertEquals(story.signals.distinct(), story.signals)
        assertTrue(story.tagline.contains("Adaptation"))
    }

    @Test
    fun `an abbreviation is not the end of a sentence`() {
        // A period only ends a sentence when whitespace follows it. Splitting on
        // every period cut "Vol. 3" in half and handed the recogniser "Vol." as a
        // note - which then lifted a third of the story.
        val sentence = "The third film adapts Vol. 3 of the manga, and it ends there. " +
            "Nothing else follows it."
        val sentences = PosterSynopsis.splitSentences(sentence)
        assertEquals(2, sentences.size)
        assertTrue(sentences[0].startsWith("The third film adapts Vol. 3"))
    }

    @Test
    fun `an empty or missing synopsis is empty rather than a placeholder`() {
        listOf(null, "", "   ").forEach { input ->
            val story = PosterSynopsis.recognize(input)
            assertTrue(story.isEmpty)
            assertEquals("", story.body)
            assertTrue(story.signals.isEmpty())
        }
    }

    @Test
    fun `the reader's list of lifted notes is off by default and survives as empty`() {
        // `null` is "never asked" and an empty set is "I want everything I ever turned
        // off". The two must not collapse into one another through storage.
        assertNull(PosterMediaEdits().hiddenSignals)

        val asked = PosterMediaEdits(hiddenSignals = emptySet())
        assertEquals(emptySet<PosterSynopsisSignal>(), asked.normalized().hiddenSignals)

        val muted = PosterMediaEdits(hiddenSignals = setOf(PosterSynopsisSignal.NOTE))
        assertEquals(setOf(PosterSynopsisSignal.NOTE), muted.normalized().hiddenSignals)
    }

    @Test
    fun `show more is a request the layout still bounds`() {
        // A poster is a fixed frame. The multiplier is what a layout may spend when
        // it has the room; nothing here promises the room.
        assertEquals(1, PosterSynopsisLength.CLIPPED.lineMultiplier)
        assertEquals(3, PosterSynopsisLength.EXTENDED.lineMultiplier)
        assertTrue(PosterSynopsisLength.FULL.lineMultiplier >= 40)
        // Every stored variant round-trips, and a name from a newer build falls back
        // rather than failing the whole document.
        PosterSynopsisLength.entries.forEach { length ->
            assertEquals(length, PosterSynopsisLength.fromStored(length.name))
        }
        assertEquals(PosterSynopsisLength.CLIPPED, PosterSynopsisLength.fromStored("NOVEL"))
        assertEquals(PosterSynopsisLength.CLIPPED, PosterSynopsisLength.fromStored(null))
    }

    @Test
    fun `the recogniser's own sentence splitter is never empty for real text`() {
        val story = PosterSynopsis.recognize("A roof. A sky. A fall.")
        assertFalse(story.body.isEmpty())
        if (!story.body.contains("A roof")) fail("the splitter dropped the opening sentence")
    }
}
