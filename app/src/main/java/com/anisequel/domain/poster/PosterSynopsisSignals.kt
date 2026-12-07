package com.anisequel.domain.poster

import java.util.Locale

/**
 * A tagged phrase a synopsis is known to *open* with.
 *
 * AniList has no structured field for any of this. The synopsis is one HTML block,
 * and whether it opens with "Note:", "[Written by MAL Rewrite]", "Contains nudity."
 * or "The story follows..." is the contributor's choice - so a poster could not say
 * any of it, and a reader was cropping it out by hand.
 *
 * The phrase is matched at the **start of the synopsis only**. An earlier draft
 * also matched anywhere in the first sentence, which tagged any story whose opening
 * mentioned a character finishing something as a "Completion" notice, and any story
 * that happened to say "explicit" as a content warning. What is being recognised is
 * a prefix, so it is matched like one.
 */
enum class PosterSynopsisSignal(val label: String, internal val prefixes: List<String>) {
    /** AniList's own "[Written by ...]" credit, which every poster was printing. */
    CREDIT("Credit", listOf("[written by", "written by", "[report]", "mal rewrite")),

    /** A caveat before the pitch: the reader may want it, so it is labelled, not cut. */
    CONTENT_WARNING(
        "Content warning",
        listOf(
            "note: contains", "contains nudity", "contains spoilers", "nudity",
            "explicit content", "mature content", "graphic "
        )
    ),

    /** "Note: ..." - a caveat that is not a content warning. */
    NOTE("Note", listOf("note:", "note -", "note-", "disclaimer")),

    /** A spoiler warning, which is usually the one note a reader does want. */
    SPOILER("Spoiler", listOf("spoiler", "contains spoilers")),

    /** Where the story came from, when the synopsis leads with it. */
    ADAPTATION(
        "Adaptation",
        listOf("adaptation of", "an adaptation", "based on", "adapted from", "sequel to")
    ),

    /** The contributor announcing the story has ended, before telling it. */
    COMPLETION("Completion", listOf("completed", "finished", "the story"));

    companion object {
        /**
         * Every signal the [text] opens with, in enum order.
         *
         * "Note: Contains nudity." is both a note and a content warning, and a reader
         * deciding whether to switch it off needs to know the second, so a caveat that
         * names a warning returns both. The order is the enum's, not the order the
         * notes were found in: an appended kind left the list unsorted the first time
         * it had to add one, and "the warning leads" was then a claim nothing enforced.
         */
        fun detect(text: String): List<PosterSynopsisSignal> {
            // A bracketed credit can lead the same sentence as the note it precedes -
            // "[Written by MAL Rewrite] Note: Contains nudity." read as a credit only,
            // because the note was no longer the start of the string.
            val creditFirst = text.trimStart().startsWith("[")
            val lowered = text.lowercase(Locale.ROOT).trimStart()
            val matched = entries.toSet().filter { signal ->
                signal.prefixes.any { lowered.startsWith(it) } ||
                    (creditFirst && signal.prefixes.any { lowered.contains("] $it") })
            }
            // Both kinds, always, and in enum order. Appending one to whatever the
            // filter produced left the list unsorted the moment it had to add a
            // second kind - "the warning leads" was then a claim nothing enforced.
            val warning = matched.any { it == CONTENT_WARNING || it == SPOILER }
            return if (warning) entries.filter { it in matched || it == NOTE } else matched
        }
    }
}

/** AniList's synopsis split into the part worth printing and the notes it opens with. */
data class PosterSynopsis(
    /** What a poster prints: the prose, without the prefixed notes. */
    val body: String,
    /** What the recogniser lifted off the front, first mention order, deduplicated. */
    val signals: List<PosterSynopsisSignal>,
    /** The sentences it recognised, so the reader can see exactly what was cut. */
    val lifted: List<String>
) {
    val isEmpty: Boolean get() = body.isBlank()

    /** What the Content tab shows over the story: "Adaptation · Spoiler". */
    val tagline: String get() = signals.map { it.label }.joinToString(" · ")

    companion object {
        private val ABBREVIATIONS = setOf(
            "vol", "vols", "ch", "st", "mt", "dr", "mr", "mrs", "ms", "sr", "jr",
            "vs", "etc", "no", "approx", "esp", "eg", "ie", "cf", "al"
        )

        fun recognize(synopsis: String?): PosterSynopsis {
            val raw = synopsis.orEmpty()
            // Blank, not merely empty: a synopsis of spaces has no story to print, and
            // returning it unchanged put a blank-but-non-null body on the poster where
            // the caller expects an empty story.
            if (raw.isBlank()) return PosterSynopsis("", emptyList(), emptyList())

            val sentences = splitSentences(raw)
            val signals = mutableListOf<PosterSynopsisSignal>()
            val lifted = mutableListOf<String>()
            var consumed = 0
            for (sentence in sentences) {
                // Never eat the whole synopsis: a story that *is* one sentence about
                // being finished still has to print something.
                if (consumed + 1 >= sentences.size) break
                val matched = PosterSynopsisSignal.detect(sentence)
                if (matched.isEmpty()) break
                signals += matched
                lifted += sentence.trim()
                consumed++
            }
            if (consumed == 0) {
                // Nothing recognised, and one pass to find out - not a reason to
                // return a different string than the one AniList sent.
                return PosterSynopsis(body = raw, signals = emptyList(), lifted = emptyList())
            }
            val cut = sentences.take(consumed).sumOf { it.length }
            // `trimStart` and nothing else. `trim()` dropped the trailing space of a
            // synopsis its own author was still typing, and turned a cleared one into
            // the empty string the rest of the app reads as "no synopsis at all".
            // This function's contract is that what it does not lift it returns
            // character for character.
            val body = raw.substring(cut.coerceIn(0, raw.length)).trimStart()
            return PosterSynopsis(
                // Never empty: a story whose every sentence was recognised has to
                // stay printable, so the untrimmed original comes back instead.
                body = body.ifBlank { raw },
                signals = signals.distinct(),
                lifted = lifted
            )
        }

        /**
         * Sentences, each keeping its terminator and its leading space.
         *
         * The leading space is why the cut offsets add up: `body` is
         * `raw.substring(sum of the sentence lengths)`, so a splitter that trimmed
         * would slide the story by one character per sentence it removed. A `.`
         * only ends a sentence when whitespace follows it, so "Vol. 3" survives but
         * "e.g. " does not.
         */
        internal fun splitSentences(text: String): List<String> {
            val sentences = mutableListOf<String>()
            var start = 0
            text.forEachIndexed { index, char ->
                val ends = char == '.' || char == '!' || char == '?'
                val next = text.getOrNull(index + 1)
                if (ends && (next == null || next.isWhitespace()) && !followsAbbreviation(text, index)) {
                    sentences += text.substring(start, index + 1)
                    start = index + 1
                }
            }
            if (start < text.length) sentences += text.substring(start)
            return sentences.filter { it.isNotBlank() }
        }

        /**
         * Whether the period at [index] closes an abbreviation rather than a sentence.
         *
         * "Vol. 3" and "Mr. Tanaka" both look like the end of a sentence to a rule
         * that only checks the following space, and cutting there handed the
         * recogniser "Vol." as a note and then lifted everything before it.
         */
        private fun followsAbbreviation(text: String, index: Int): Boolean {
            if (text[index] != '.') return false
            var cursor = index - 1
            while (cursor >= 0 && text[cursor].isLetter()) cursor--
            if (text.getOrNull(cursor) == '.' && cursor >= 0) return false
            val word = text.substring(cursor + 1, index).lowercase(Locale.ROOT)
            if (word.isEmpty()) return false
            // A single letter is an initial ("J. R. R. Tolkien"), and the words below
            // are the ones that actually turn up in AniList's synopses.
            return word.length == 1 || word in ABBREVIATIONS
        }
    }
}

/**
 * How much of the synopsis the poster is asked to show.
 *
 * A request, not a guarantee: a poster is a fixed frame, and the layout still owns
 * how many lines it can afford. What the request buys is that a short story is no
 * longer clipped to the four lines a long one needs, and that a reader who wants the
 * whole synopsis has a control for it instead of cropping the image by hand.
 */
enum class PosterSynopsisLength(val label: String, val lineMultiplier: Int) {
    CLIPPED("Fit the poster", 1),
    EXTENDED("Show more", 3),
    FULL("Everything", 40);

    companion object {
        fun fromStored(raw: String?): PosterSynopsisLength =
            entries.firstOrNull { it.name == raw } ?: CLIPPED
    }
}
