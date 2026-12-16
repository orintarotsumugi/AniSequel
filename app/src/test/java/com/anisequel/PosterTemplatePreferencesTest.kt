package com.anisequel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.anisequel.data.repository.PosterTemplatePreferences
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What a stored template is allowed to bring back.
 *
 * The library keys its list on the template id and draws every row at the
 * template's own shape, so this pins the two ways a document could lie to it: an
 * id stored twice (a duplicate key crashed the list before the reader saw a
 * single row) and a shape that came back as something other than the one that was
 * saved. Robolectric because the repository is a Context-backed DataStore, even
 * though [PosterTemplatePreferences.decode] itself is pure.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PosterTemplatePreferencesTest {

    private val preferences = PosterTemplatePreferences(
        ApplicationProvider.getApplicationContext<Context>()
    )

    @Test
    fun `one stored id produces one row`() {
        val document = """
            {"templates": [
              {"id": "a", "name": "Poster 1", "updatedAt": 2},
              {"id": "a", "name": "Poster 1 again", "updatedAt": 3},
              {"id": "b", "name": "Poster 2", "updatedAt": 1}
            ]}
        """.trimIndent()

        val decoded = preferences.decode(document)

        assertEquals(listOf("a", "b"), decoded.map { it.id })
    }

    /**
     * A template is applied shape and all, and its row is drawn at that shape. A
     * preset has to come back as its ratio whatever pair sits beside it, and a
     * Custom template has to come back as the proportion it was saved with - not
     * as the default portrait the enum's own sides would give an unknown preset.
     */
    @Test
    fun `a stored template keeps the shape it was saved with`() {
        val document = """
            {"templates": [
              {"id": "story", "name": "Story look",
               "design": {"preset": "STORY", "width": 1600, "height": 2000}, "updatedAt": 2},
              {"id": "custom", "name": "Wide look",
               "design": {"preset": "CUSTOM", "width": 1600, "height": 900}, "updatedAt": 1}
            ]}
        """.trimIndent()

        val byId = preferences.decode(document).associateBy { it.id }

        // The preset owns its sides: a stale pair saved beside it must not leak
        // into the row or into the plan the row draws. At the default 1080p
        // resolution a 9:16 shape is 607 x 1080, truncated rather than rounded.
        assertEquals("Story 9:16", byId.getValue("story").design.shapeLabel)
        assertEquals(607, byId.getValue("story").design.outputSize().width)
        assertEquals(1080, byId.getValue("story").design.outputSize().height)

        assertEquals("Custom 1600 × 900", byId.getValue("custom").design.shapeLabel)
        val custom = byId.getValue("custom").design.outputSize()
        assertEquals(1080, custom.width)
        // 1080 * 900 / 1600, truncated, not rounded into a different ratio.
        assertEquals(607, custom.height)
    }
}
