package com.anisequel

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.MediaName
import com.anisequel.data.model.MediaStaff
import com.anisequel.data.model.MediaStaffConnection
import com.anisequel.data.model.MediaStaffEdge
import com.anisequel.domain.poster.DEFAULT_POSTER_ELEMENTS
import com.anisequel.domain.poster.MAX_DISPLAY_SCALE
import com.anisequel.domain.poster.MAX_POSTER_DIMENSION
import com.anisequel.domain.poster.DEFAULT_POSTER_BACKGROUND_STRENGTH
import com.anisequel.domain.poster.MAX_POSTER_PIXELS
import com.anisequel.domain.poster.MIN_DISPLAY_SCALE
import com.anisequel.domain.poster.PosterBackgroundMode
import com.anisequel.domain.poster.MIN_POSTER_DIMENSION
import com.anisequel.domain.poster.PosterCustomText
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterDimensionPreset
import com.anisequel.domain.poster.PosterExportResolution
import com.anisequel.domain.poster.PosterElement
import com.anisequel.domain.poster.PosterMediaEdits
import com.anisequel.domain.poster.PosterTemplate
import com.anisequel.domain.poster.PosterTheme
import com.anisequel.domain.poster.PosterTone
import com.anisequel.domain.poster.nextPosterTemplateName
import com.anisequel.domain.poster.alternateSpelling
import com.anisequel.domain.poster.resolvePosterContent
import com.anisequel.domain.poster.withTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The poster exporter's content decisions, pinned.
 *
 * ## Why these are requirements and not preferences
 *
 * Every assertion here is a promise the exporter makes to the reader: only real
 * metadata is drawn, a hidden genre stays recoverable, a template never carries
 * one title's words onto another, and the file size is the size that was chosen.
 * They are also the four places where a "helpful" fallback is most tempting - an
 * "N/A" for a missing episode count, a template that remembers the synopsis it
 * was saved next to, a size silently clamped to a square.
 */
class PosterContentTest {

    private fun title(
        id: Int = 1,
        type: String = "ANIME",
        english: String? = "Frieren",
        romaji: String? = null
    ) = MediaNode(
        id = id,
        type = type,
        title = MediaTitle(romaji = romaji, english = english)
    )

    @Test
    fun `missing facts are absent instead of printed as unknown`() {
        val content = resolvePosterContent(MediaNode(id = 1, type = "ANIME"), PosterMediaEdits())
        assertTrue(content.facts.isEmpty())
        assertNull(content.score)
        assertNull(content.synopsis)
        assertFalse(PosterElement.EPISODES in content.elements)
        assertFalse(PosterElement.SCORE in content.elements)
        // The title itself is the media's own placeholder, so there is nothing to
        // print - and the element must not be offered as a switch that does nothing.
        assertFalse(PosterElement.TITLE in content.elements)
    }

    @Test
    fun `score is only offered when AniList actually has one`() {
        val withoutScore = resolvePosterContent(title(), PosterMediaEdits())
        assertFalse(PosterElement.SCORE in withoutScore.elements)

        val scored = resolvePosterContent(title().copy(averageScore = 84), PosterMediaEdits())
        assertTrue(PosterElement.SCORE in scored.elements)
        assertEquals("84%", scored.score)
    }

    @Test
    fun `a zero score is a missing score, not a zero`() {
        val content = resolvePosterContent(title().copy(averageScore = 0), PosterMediaEdits())
        assertNull(content.score)
        assertFalse(PosterElement.SCORE in content.elements)
    }

    @Test
    fun `manga does not print an episode count and anime does not print volumes`() {
        val anime = resolvePosterContent(
            title().copy(episodes = 28, volumes = 12, chapters = 5),
            PosterMediaEdits()
        )
        assertEquals(
            listOf("28"),
            anime.facts.filter { it.element == PosterElement.EPISODES }.map { it.value }
        )
        // `volumes` on an anime is a field AniList sometimes fills; a poster that
        // printed it would be claiming the show has twelve volumes. Chapters is the
        // same field one type over, and it was the one that got through: the poster
        // printed "Chapters 5" for a twenty-eight episode series.
        assertTrue(anime.facts.none { it.element == PosterElement.VOLUMES })
        assertTrue(anime.facts.none { it.element == PosterElement.CHAPTERS })

        val manga = resolvePosterContent(
            MediaNode(id = 2, type = "MANGA", title = MediaTitle(english = "Oyasumi Punpun"))
                .copy(episodes = 13, volumes = 13, chapters = 147),
            PosterMediaEdits()
        )
        assertTrue(manga.facts.none { it.element == PosterElement.EPISODES })
        assertEquals(
            listOf("147"),
            manga.facts.filter { it.element == PosterElement.CHAPTERS }.map { it.value }
        )
        assertEquals(
            listOf("13"),
            manga.facts.filter { it.element == PosterElement.VOLUMES }.map { it.value }
        )
    }

    @Test
    fun `hidden genres stay available for the restore control`() {
        val media = title().copy(genres = listOf("Drama", "Fantasy"))
        val edits = PosterMediaEdits(hiddenGenres = setOf("Fantasy"))
        val content = resolvePosterContent(media, edits)
        assertEquals(listOf("Drama", "Fantasy"), content.allGenres)
        assertEquals(listOf("Drama"), content.genres)
        // Still a switchable element: the reader has something to show again.
        assertTrue(PosterElement.GENRES in content.elements)
    }

    @Test
    fun `hiding every genre keeps the element rather than removing it`() {
        val media = title().copy(genres = listOf("Drama", "Fantasy"))
        val content = resolvePosterContent(
            media,
            PosterMediaEdits(hiddenGenres = setOf("Drama", "Fantasy"))
        )
        assertTrue(content.genres.isEmpty())
        assertTrue(PosterElement.GENRES in content.elements)
    }

    @Test
    fun `a synopsis being typed is not stored half-typed`() {
        // Every keystroke saves, so trimming the stored value saved "My revi"
        // while the field went on to read "My review ".
        val typing = resolvePosterContent(
            title(),
            PosterMediaEdits(synopsisOverride = "My review of ")
        )
        assertEquals("My review of ", typing.synopsis)

        // A cleared synopsis is the reader removing the blurb, not a missing one:
        // it must not fall back to the AniList text.
        val cleared = resolvePosterContent(
            title().copy(description = "A long blurb AniList wrote"),
            PosterMediaEdits(synopsisOverride = "")
        )
        assertEquals("", cleared.synopsis)
    }

    @Test
    fun `a cleared title is drawn blank because the reader cleared it`() {
        val content = resolvePosterContent(
            title().copy(description = "Stored blurb"),
            PosterMediaEdits(titleOverride = "")
        )
        assertEquals("", content.title)
        // The uncleared synopsis still comes from AniList.
        assertEquals("Stored blurb", content.synopsis)
    }

    @Test
    fun `author and artist are read off the crew roles and only for manga`() {
        fun staff(vararg rolePairs: Pair<String, String>) = MediaStaffConnection(
            edges = rolePairs.map { (role, name) ->
                MediaStaffEdge(role = role, node = MediaStaff(id = 1, name = MediaName(full = name)))
            }
        )
        val drawnByOne = title(type = "MANGA").copy(
            staff = staff("Story & Art" to "Inio Asano")
        )
        val credits = resolvePosterContent(drawnByOne, PosterMediaEdits())
        assertEquals("Inio Asano", credits.author)
        // The same person wrote and drew it; naming them twice is not more credit.
        assertNull(credits.artist)

        val anime = title().copy(staff = staff("Story" to "Someone"))
        val animeContent = resolvePosterContent(anime, PosterMediaEdits())
        assertNull(animeContent.author)
        assertFalse(PosterElement.AUTHOR in animeContent.elements)
    }

    @Test
    fun `a preset owns its shape and custom reads the fields`() {
        // 9:16 at a 1080 long side is 607.5, and a file has whole pixels.
        val story = PosterDesign(preset = PosterDimensionPreset.STORY, width = 10, height = 10)
        assertEquals(607, story.resolvedWidth)
        assertEquals(1080, story.resolvedHeight)

        // Custom is a shape too: 1600 x 2000 at 1080p is a 1080-tall poster in
        // the same 4:5 proportion, not a 1600-pixel file.
        val custom = PosterDesign(
            preset = PosterDimensionPreset.CUSTOM,
            width = 1600,
            height = 2000
        )
        assertEquals(864, custom.resolvedWidth)
        assertEquals(1080, custom.resolvedHeight)
        // 1600 x 2000 at 4K is 3072 x 3840, not 2160 x 3840: Custom keeps the
        // proportion the reader typed, and 4:5 is not 9:16.
        val atFourK = custom.copy(export = PosterExportResolution.ULTRA)
        assertEquals(3072, atFourK.resolvedWidth)
        assertEquals(3840, atFourK.resolvedHeight)
    }

    @Test
    fun `the resolution sets the longer side`() {
        val expected = mapOf(
            PosterDimensionPreset.SQUARE to (1080 to 1080),
            PosterDimensionPreset.PORTRAIT to (864 to 1080),
            PosterDimensionPreset.STORY to (607 to 1080),
            PosterDimensionPreset.LANDSCAPE to (1080 to 608)
        )
        expected.forEach { (preset, sides) ->
            val design = PosterDesign(preset = preset)
            assertEquals(sides.first, design.resolvedWidth)
            assertEquals(sides.second, design.resolvedHeight)
        }
        // 4K is 3840 on the longer side whichever way the poster stands: keyed on
        // width, a story poster came out 4K wide and 6827 tall, a file no screen
        // names. A landscape is the one shape whose longer side is its width, so
        // it is the only one that reads "4K" as 3840 wide.
        val cinematic = PosterDesign(
            preset = PosterDimensionPreset.LANDSCAPE,
            export = PosterExportResolution.ULTRA
        )
        assertEquals(3840, cinematic.resolvedWidth)
        // 3840 * 608 / 1080 is 2161.7: the shape is what the preset stores, and the
        // side is truncated, so a 16:9 poster is one pixel over a screen's 2160.
        assertEquals(2161, cinematic.resolvedHeight)
        // A 9:16 poster at 4K is 2160 x 3840, not 3840 x 6827: the ratio is the
        // shape's, and the long side is the number the reader chose.
        val tall = PosterDesign(
            preset = PosterDimensionPreset.STORY,
            export = PosterExportResolution.ULTRA
        )
        assertEquals(2160, tall.resolvedWidth)
        assertEquals(3840, tall.resolvedHeight)
        val small = PosterDesign(
            preset = PosterDimensionPreset.STORY,
            export = PosterExportResolution.STANDARD
        )
        assertEquals(1080, small.resolvedHeight)
    }

    @Test
    fun `no size the studio can ask for is quietly shrunk`() {
        // It used to shrink the file that was asked for: 16 MP is under 4K, so
        // choosing 4K changed the caption and not the pixels. The long side is now
        // capped at 3840 whatever the shape, so the worst case is 3840 squared at
        // 14.7 MP - well inside the guard - and `limited` is unreachable from the
        // chips. This pins that every preset at every resolution is exported at the
        // size the reader was shown.
        PosterExportResolution.entries.forEach { resolution ->
            PosterDimensionPreset.entries.forEach { preset ->
                val design = PosterDesign(preset = preset, export = resolution)
                val output = design.outputSize()
                assertFalse(
                    "$preset at ${resolution.label} was shrunk",
                    output.limited
                )
                assertEquals(design.resolvedWidth, output.width)
                assertEquals(design.resolvedHeight, output.height)
                assertTrue(output.width.toLong() * output.height.toLong() <= MAX_POSTER_PIXELS)
            }
        }
    }

    @Test
    fun `a tagline fills the subtitle slot and a cleared one gives it back`() {
        // The poster had a subtitle slot the reader could not write into: it was
        // filled from AniList's romaji or English spelling, so a line of their own
        // had to go in the extra-text block at the foot of the poster.
        val media = MediaNode(
            id = 12,
            title = MediaTitle(romaji = "Shingeki no Kyojin", english = "Attack on Titan")
        )
        val untouched = resolvePosterContent(media, PosterMediaEdits())
        assertEquals("Shingeki no Kyojin", untouched.subtitle)

        val tagged = resolvePosterContent(
            media,
            PosterMediaEdits(taglineOverride = "  the one\n everyone  cried about ")
        )
        // Trimmed and folded to one line: a pasted trailing newline is not a
        // two-line tagline, and the poster has one slot.
        assertEquals("the one everyone  cried about", tagged.subtitle)

        // A cleared tagline is the reader's choice, but a blank caption is not a
        // caption: the spelling comes back rather than the slot going empty.
        val cleared = resolvePosterContent(media, PosterMediaEdits(taglineOverride = ""))
        assertEquals("Shingeki no Kyojin", cleared.subtitle)
    }

    @Test
    fun `clearing the tagline offers the spelling the poster would draw`() {
        // The studio's tagline field starts from `alternateSpelling` and its Clear
        // button returns to it. The first version of that read the *resolved*
        // subtitle instead, which is the override itself - so Clear refilled the
        // field with the line it was in the middle of removing.
        val media = MediaNode(
            id = 31,
            title = MediaTitle(
                romaji = "Sousou no Frieren",
                english = "Frieren: Beyond Journey's End"
            )
        )
        val spelling = media.alternateSpelling("Frieren: Beyond Journey's End")
        assertEquals("Sousou no Frieren", spelling)

        // And it is exactly what the poster falls back to.
        val resolved = resolvePosterContent(
            media,
            PosterMediaEdits(titleOverride = "Frieren: Beyond Journey's End")
        )
        assertEquals(spelling, resolved.subtitle)

        // A title with nothing else to say offers an empty line rather than its own
        // name repeated underneath itself.
        val single = MediaNode(id = 32, title = MediaTitle(romaji = "Berserk"))
        assertNull(single.alternateSpelling("Berserk"))
    }

    @Test
    fun `the line under the title never repeats the title itself`() {
        // AniList spelling the same name in the romaji and English slots - or a
        // tagline typed equal to the title - used to print the title twice, once
        // large and once small directly beneath it. The resolved line is the
        // first candidate that is not the title, in tagline / alternate / native
        // order, and there is no line at all when every candidate repeats it.
        val sameSpelling = resolvePosterContent(
            MediaNode(
                id = 41,
                title = MediaTitle(romaji = "Berserk", english = "Berserk", native = "ベルセルク")
            ),
            PosterMediaEdits()
        )
        assertEquals("Berserk", sameSpelling.title)
        assertEquals("ベルセルク", sameSpelling.subtitle)

        val onlySpelling = resolvePosterContent(
            MediaNode(id = 42, title = MediaTitle(romaji = "Berserk")),
            PosterMediaEdits()
        )
        assertNull(onlySpelling.subtitle)
        assertFalse(PosterElement.SUBTITLE in onlySpelling.elements)

        // A tagline typed over the title itself falls through to the spelling
        // AniList has, rather than printing the title twice.
        val tagged = resolvePosterContent(
            MediaNode(
                id = 43,
                title = MediaTitle(romaji = "Sousou no Frieren", english = "Frieren")
            ),
            PosterMediaEdits(taglineOverride = "frieren")
        )
        assertEquals("Sousou no Frieren", tagged.subtitle)
    }

    @Test
    fun `the other-title line is its own switch and starts off`() {
        // It rode on the TITLE switch, so every poster printed a second spelling
        // of its own name with no way to decline it. It is now offered wherever
        // this title has a different spelling - and, being absent from the
        // shipped defaults (and from every design saved before it existed), it
        // starts off: the switch is the reader asking for the second line.
        val content = resolvePosterContent(
            MediaNode(
                id = 44,
                title = MediaTitle(romaji = "Sousou no Frieren", english = "Frieren")
            ),
            PosterMediaEdits()
        )
        assertTrue(PosterElement.SUBTITLE in content.elements)
        assertFalse(PosterElement.SUBTITLE in DEFAULT_POSTER_ELEMENTS)
        val design = PosterDesign()
        assertTrue(content.shows(PosterElement.TITLE, design))
        assertFalse(content.shows(PosterElement.SUBTITLE, design))
        // Switching the title off no longer takes the reader's own line with it.
        val titledOff = design.copy(
            visibleElements = design.visibleElements - PosterElement.TITLE +
                PosterElement.SUBTITLE
        )
        assertFalse(content.shows(PosterElement.TITLE, titledOff))
        assertTrue(content.shows(PosterElement.SUBTITLE, titledOff))
    }

    @Test
    fun `a spelling that only changes case is not the title again`() {
        // The subtitle slot prints alternateSpelling under the title. The check was
        // exact, so "BERSERK" under "Berserk" printed the title twice - once as
        // the headline and once as its own subtitle.
        val media = MediaNode(
            id = 33,
            title = MediaTitle(romaji = "BERSERK", english = "Berserk")
        )
        assertNull(media.alternateSpelling("Berserk"))

        // The tagline field shares the slot, so a reader who types the title in
        // again must fall back to the spelling rather than print it twice.
        val retitled = resolvePosterContent(
            media,
            PosterMediaEdits(taglineOverride = "  berserk ")
        )
        assertNull(retitled.subtitle)

    }

    @Test
    fun `the poster offers every fact it can honestly fill`() {
        // Episode length and country were on the title page and not on the poster,
        // so a reader could not print either of them onto one.
        val anime = MediaNode(
            id = 1,
            type = "ANIME",
            title = MediaTitle(romaji = "Cowboy Bebop"),
            duration = 24,
            countryOfOrigin = "JP"
        )
        val facts = resolvePosterContent(anime, PosterMediaEdits()).facts
        assertEquals(
            "24 mins / ep",
            facts.firstOrNull { it.element == PosterElement.DURATION }?.value
        )
        assertEquals("Japan", facts.firstOrNull { it.element == PosterElement.COUNTRY }?.value)

        // Both are gated on the media type, like episodes and chapters: a manga
        // node carrying a stray runtime must not print an episode length.
        val manga = MediaNode(
            id = 2,
            type = "MANGA",
            title = MediaTitle(romaji = "Berserk"),
            duration = 24,
            countryOfOrigin = "JP"
        )
        val mangaFacts = resolvePosterContent(manga, PosterMediaEdits()).facts
        assertNull(mangaFacts.firstOrNull { it.element == PosterElement.DURATION })
        assertNotNull(mangaFacts.firstOrNull { it.element == PosterElement.COUNTRY })
    }

    @Test
    fun `the headline can be set against the body`() {
        // One slider moved every line together, so fixing a three-line title meant
        // shrinking the synopsis with it. The two fields are independent and both
        // survive `.normalized()` with their own bands.
        val wide = PosterDesign(textScale = 0.9f, displayScale = 1.6f).normalized()
        assertEquals(0.9f, wide.textScale)
        assertEquals(1.6f, wide.displayScale)

        // Far past the body's band, which is the point: the headline's is wider.
        val tiny = PosterDesign(displayScale = 0.1f).normalized()
        assertEquals(MIN_DISPLAY_SCALE, tiny.displayScale)
        val huge = PosterDesign(displayScale = 9f).normalized()
        assertEquals(MAX_DISPLAY_SCALE, huge.displayScale)
    }

    @Test
    fun `background strength and paper colour are normalized`() {
        val high = PosterDesign(backgroundStrength = 4f).normalized()
        assertEquals(1f, high.backgroundStrength)
        val low = PosterDesign(backgroundStrength = -2f).normalized()
        assertEquals(0f, low.backgroundStrength)
        val broken = PosterDesign(backgroundStrength = Float.NaN).normalized()
        assertEquals(DEFAULT_POSTER_BACKGROUND_STRENGTH, broken.backgroundStrength)
        // Swatches are opaque; a stored translucent paper must not let the app
        // surface show through a file that claims to be printed on paper.
        val translucent = PosterDesign(
            tone = PosterTone.DARK,
            backgroundMode = PosterBackgroundMode.GRADIENT,
            backgroundArgb = 0x00091126
        ).normalized()
        assertEquals(0xFF091026, translucent.backgroundArgb)
        assertEquals(PosterTone.DARK, translucent.tone)
        assertEquals(PosterBackgroundMode.GRADIENT, translucent.backgroundMode)
    }

    @Test
    fun `switching to Custom keeps the shape that is on the poster`() {
        // The Custom boxes are the whole geometry, so tapping Custom has to put the
        // current shape in them. Filling them from the resolved size looked right
        // and was not: a 1080-wide 9:16 pair is 607.5, and reading 607 back gave a
        // file two pixels narrower than the poster on screen.
        PosterExportResolution.entries.forEach { resolution ->
            PosterDimensionPreset.entries
                .filter { it != PosterDimensionPreset.CUSTOM }
                .forEach { preset ->
                    val design = PosterDesign(preset = preset, export = resolution)
                    val (width, height) = design.shapePair()
                    val asCustom = design.copy(
                        preset = PosterDimensionPreset.CUSTOM,
                        width = width,
                        height = height
                    )
                    assertEquals(
                        "$preset at ${resolution.label} changed shape on the way to Custom",
                        design.resolvedWidth to design.resolvedHeight,
                        asCustom.resolvedWidth to asCustom.resolvedHeight
                    )
                    // And the pair has to be something the fields can hold, or the
                    // reader cannot edit the poster they are looking at.
                    assertTrue(width in MIN_POSTER_DIMENSION..MAX_POSTER_DIMENSION)
                    assertTrue(height in MIN_POSTER_DIMENSION..MAX_POSTER_DIMENSION)
                }
        }
    }

    @Test
    fun `a 4K story poster is exported whole`() {
        // It used to be shrunk by the guard: 16 MP is under 4K, so picking 4K
        // changed the file's numbers and not its pixels.
        val story = PosterDesign(
            preset = PosterDimensionPreset.STORY,
            export = PosterExportResolution.ULTRA
        )
        val output = story.outputSize()
        assertFalse(output.limited)
        assertEquals(story.resolvedWidth, output.width)
        assertEquals(story.resolvedHeight, output.height)
    }

    @Test
    fun `a poster inside the budget is exported at exactly the size chosen`() {
        // Portrait at 1080p: the long side is the 1080 the chip promises, and the
        // short one follows the 4:5 shape.
        val output = PosterDesign(preset = PosterDimensionPreset.PORTRAIT).outputSize()
        assertEquals(864, output.width)
        assertEquals(1080, output.height)
        assertFalse(output.limited)
    }

    @Test
    fun `a design restored from storage cannot leave its own limits`() {
        val restored = PosterDesign(
            textScale = 40f,
            width = -5,
            height = Int.MAX_VALUE,
            preset = PosterDimensionPreset.CUSTOM
        ).normalized()
        assertEquals(1.25f, restored.textScale)
        assertEquals(MIN_POSTER_DIMENSION, restored.width)
        assertEquals(MAX_POSTER_DIMENSION, restored.height)
    }

    @Test
    fun `an empty visibility set is a real saved design`() {
        val template = PosterTemplate(
            id = "1",
            name = "  ",
            design = PosterDesign(visibleElements = emptySet())
        ).normalized()
        assertEquals("Untitled poster", template.name)
        // An empty set is a real design - the reader can hide everything - and an
        // earlier `ifEmpty` fallback silently restored every element on load.
        assertEquals(emptySet<PosterElement>(), template.design.visibleElements)
    }

    @Test
    fun `applying a template keeps this title's own words`() {
        val template = PosterTemplate(
            id = "1",
            name = "Magazine",
            design = PosterDesign(theme = PosterTheme.MAGAZINE)
        )
        val edited = PosterMediaEdits(
            titleOverride = "Frieren, again",
            synopsisOverride = "My own review",
            hiddenGenres = setOf("Fantasy")
        )
        val applied = edited.withTemplate(template)
        assertEquals("Frieren, again", applied.titleOverride)
        assertEquals("My own review", applied.synopsisOverride)
        assertEquals(setOf("Fantasy"), applied.hiddenGenres)

        // A template with lines of its own lends them to a title that has none, and
        // never replaces lines the reader wrote for this poster.
        val withLines = template.copy(
            customTexts = listOf(PosterCustomText(id = "a", text = "Now watching"))
        )
        assertEquals(
            listOf("Now watching"),
            PosterMediaEdits().withTemplate(withLines).customTexts.map { it.text }
        )
        assertEquals(
            listOf("Screened at home"),
            PosterMediaEdits(customTexts = listOf(PosterCustomText("b", "Screened at home")))
                .withTemplate(withLines)
                .customTexts
                .map { it.text }
        )
    }

    @Test
    fun `template names do not repeat the one already saved`() {
        val names = listOf("Poster 1", "poster 2", "Something else")
        val next = nextPosterTemplateName(names)
        assertEquals("Poster 3", next)
    }

    /**
     * A template is applied shape and all, so its row has to be able to say which
     * shape that is. "Portrait" alone was the name of a preset, not the ratio, and
     * every Custom template read just "Custom" - the box the reader typed into,
     * with the proportion they typed nowhere in the row.
     */
    @Test
    fun `a design names its shape, ratio and all`() {
        assertEquals(
            "Square 1:1",
            PosterDesign(preset = PosterDimensionPreset.SQUARE).shapeLabel
        )
        assertEquals(
            "Portrait 4:5",
            PosterDesign(preset = PosterDimensionPreset.PORTRAIT).shapeLabel
        )
        assertEquals(
            "Story 9:16",
            PosterDesign(preset = PosterDimensionPreset.STORY).shapeLabel
        )
        assertEquals(
            "Landscape 16:9",
            PosterDesign(preset = PosterDimensionPreset.LANDSCAPE).shapeLabel
        )
        // A preset owns its sides, so a stale pair beside it must not leak into
        // the label: the row has to name the shape the poster will actually be.
        assertEquals(
            "Landscape 16:9",
            PosterDesign(
                preset = PosterDimensionPreset.LANDSCAPE,
                width = 1600,
                height = 2000
            ).shapeLabel
        )
        // The label and the file agree: a Story template labelled 9:16 has to
        // export a 9:16 file, not the pair its enum happens to store.
        val story = PosterDesign(
            preset = PosterDimensionPreset.STORY,
            export = PosterExportResolution.ULTRA
        ).outputSize()
        assertEquals(2160, story.width)
        assertEquals(3840, story.height)
        assertEquals(
            "Custom 1600 × 2000",
            PosterDesign(
                preset = PosterDimensionPreset.CUSTOM,
                width = 1600,
                height = 2000
            ).shapeLabel
        )
    }

    @Test
    fun `overrides win over stored metadata and hidden genres are filtered`() {
        val content = resolvePosterContent(
            title().copy(genres = listOf("Drama")),
            PosterMediaEdits(
                titleOverride = "My title",
                synopsisOverride = "My words",
                hiddenGenres = setOf("Drama")
            )
        )
        assertEquals("My title", content.title)
        assertEquals("My words", content.synopsis)
        assertEquals(emptyList<String>(), content.genres)
        assertNotNull(content.allGenres.firstOrNull())
    }
}
