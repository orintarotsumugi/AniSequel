package com.anisequel

import com.anisequel.domain.color.ArgbHex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The one string format the anime layer stores.
 *
 * The sheet writes the extracted seed as a preference; the theme reads it back.
 * A parser that accepted different spellings to the formatter would make a
 * colour work until the app restarted, which is the kind of bug that looks like
 * "the preference did not save".
 */
class ArgbHexTest {

    @Test
    fun `formats six digits with a leading hash`() {
        assertEquals("#6750A4", ArgbHex.format(0xFF6750A4.toInt()))
        assertEquals("#000000", ArgbHex.format(0xFF000000.toInt()))
        assertEquals("#FFFFFF", ArgbHex.format(0xFFFFFFFF.toInt()))
    }

    @Test
    fun `parses the formatter's output back to the same argb`() {
        val values = listOf(
            0xFF6750A4.toInt(),
            0xFF00BFA5.toInt(),
            0xFFFF9100.toInt(),
            0xFF000000.toInt(),
            0xFFFFFFFF.toInt()
        )
        values.forEach { value ->
            assertEquals(
                "round trip of ${ArgbHex.format(value)}",
                ArgbHex.parse(ArgbHex.format(value)),
                value
            )
        }
    }

    @Test
    fun `keeps the alpha it was given instead of quietly dropping it`() {
        // Six digits used to be unconditional, so a translucent colour written
        // through `parse` came back opaque: the preference was changed by the
        // round trip, which is the failure this object exists to prevent.
        assertEquals("#80123456", ArgbHex.format(0x80123456.toInt()))
        assertEquals("#00123456", ArgbHex.format(0x00123456.toInt()))
        listOf(0x80123456.toInt(), 0x00123456, 0x7FFFFFFF, 0).forEach { value ->
            assertEquals(
                "round trip of ${ArgbHex.format(value)}",
                ArgbHex.parse(ArgbHex.format(value)),
                value
            )
        }
    }

    @Test
    fun `normalises every accepted spelling to the stored one`() {
        assertEquals("#1E88E5", ArgbHex.normalize("#1e88e5"))
        assertEquals("#1E88E5", ArgbHex.normalize("1E88E5"))
        assertEquals("#1E88E5", ArgbHex.normalize("#ff1e88e5"))
        assertEquals("#80123456", ArgbHex.normalize("#80123456"))
        assertNull(ArgbHex.normalize("not-a-colour"))
        assertNull(ArgbHex.normalize(null))
    }

    @Test
    fun `compares colours rather than their spelling`() {
        assertTrue(
            "AniList sends coverColor lowercase and the quantizer writes uppercase",
            ArgbHex.sameColor("#1e88e5", "#FF1E88E5")
        )
        assertTrue(ArgbHex.sameColor("#80123456", "#80123456"))
        assertFalse(
            "one channel apart is a different colour",
            ArgbHex.sameColor("#1E88E5", "#1E88E6")
        )
        assertFalse(ArgbHex.sameColor(null, "#1E88E5"))
        assertFalse(ArgbHex.sameColor("#1E88E5", "not-a-colour"))
    }

    @Test
    fun `rejects non-ASCII digits even though they parse as numbers`() {
        // `Char.isDigit()` accepts fullwidth and Arabic-Indic digits, and
        // `toLongOrNull(16)` resolves them via `Character.digit` - so both of
        // these used to parse as #123456. A stored spelling is ASCII or it is
        // not this colour.
        assertNull(ArgbHex.parse("#\uFF11\uFF12\uFF13\uFF14\uFF15\uFF16"))
        assertNull(ArgbHex.parse("#\u0661\u0662\u0663\u0664\u0665\u0666"))
        assertNull(ArgbHex.normalize("\uFF11\uFF12\uFF13\uFF14\uFF15\uFF16"))
    }

    @Test
    fun `accepts alpha and rejects junk`() {
        assertEquals(0xFF123456.toInt(), ArgbHex.parse("123456"))
        assertEquals(0x80123456.toInt(), ArgbHex.parse("#80123456"))
        assertNull(ArgbHex.parse(null))
        assertNull(ArgbHex.parse(""))
        assertNull(ArgbHex.parse("#12345"))
        assertNull(ArgbHex.parse("#GGGGGG"))
        assertNull(ArgbHex.parse("0x123456"))
    }
}
