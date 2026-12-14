package com.anisequel.domain.color

/**
 * Hex ARGB strings, the one format the theme preferences store.
 *
 * Parsing lives here rather than in the UI builder because more than one layer
 * now writes or reads it: the detail sheet stores an extracted seed, the theme
 * builder parses a preference, and the cover-colour store round-trips the same
 * string. Two hand-rolled parsers is how a preference written by one half stops
 * being readable by the other.
 */
object ArgbHex {

    /** `RRGGBB` or `AARRGGBB`, with or without a leading `#`. Null when invalid. */
    fun parse(hex: String?): Int? {
        if (hex.isNullOrBlank()) return null
        val clean = hex.trim().removePrefix("#")
        if (clean.length != 6 && clean.length != 8) return null
        // ASCII ranges, not `isDigit()`: that predicate accepts every Unicode
        // digit (fullwidth, Arabic-Indic, …), and `toLongOrNull(16)` resolves
        // those through `Character.digit` too - so "#１２３４５６" parsed as a
        // real colour. A stored spelling is ASCII or it is not this colour.
        if (!clean.all {
                it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F'
            }) return null
        return clean.toLongOrNull(16)?.let { value ->
            if (clean.length == 6) (0xFF000000L or value).toInt() else value.toInt()
        }
    }

    /**
     * The canonical spelling: `#RRGGBB`, and `#AARRGGBB` when the colour is not
     * fully opaque.
     *
     * It used to drop the alpha byte unconditionally, so a translucent colour
     * written through [parse] came back opaque on the next read - a preference
     * that was quietly altered by the round trip, which is the failure the class
     * exists to prevent. Opaque colours, which every theme seed is, still print
     * six digits.
     */
    fun format(argb: Int): String =
        if (argb ushr 24 == 0xFF) {
            String.format(java.util.Locale.ROOT, "#%06X", argb and 0xFFFFFF)
        } else {
            String.format(java.util.Locale.ROOT, "#%08X", argb)
        }

    /**
     * The stored spelling of [hex], or null when it is not a colour.
     *
     * Every writer goes through this so one colour has one string: AniList sends
     * `coverColor` in lowercase, the cover quantizer writes uppercase, and two
     * spellings of one colour are what made the retention bookkeeping below
     * compare strings where it meant colours.
     */
    fun normalize(hex: String?): String? = parse(hex)?.let(::format)

    /**
     * Whether two strings name the same colour, whatever their spelling.
     *
     * `#1e88e5` and `#FF1E88E5` are one colour; comparing the strings said they
     * were two, which is how a reader's own accent could be deleted (or kept) by
     * the retention marker that should only describe what this app wrote.
     */
    fun sameColor(first: String?, second: String?): Boolean {
        val a = parse(first) ?: return false
        val b = parse(second) ?: return false
        return a == b
    }
}
