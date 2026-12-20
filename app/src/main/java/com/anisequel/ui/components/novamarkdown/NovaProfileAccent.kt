/*
 * Adapted from Dantotsu (https://github.com/itsmechinmoy/Dantotsu) by
 * itsmechinmoy (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-20: adapted `resolveProfileAccent()` from
 * `AniMarkdown.kt` into a Compose Color parser; restricted hex input to CSS
 * lengths (3, 4, 6 and 8 digits) and converted `#RGBA` / `#RRGGBBAA` to ARGB
 * order. Unknown or malformed values return null so AniSequel keeps its theme
 * primary instead of using Dantotsu's blue fallback; added the `grey` alias.
 */

package com.anisequel.ui.components.novamarkdown

import androidx.compose.ui.graphics.Color
import java.util.Locale

/**
 * AniList's profile highlight colour as a Compose [Color].
 *
 * The named AniList colour values and `#…` hex acceptance come from
 * Dantotsu's `resolveProfileAccent()` in
 * `app/src/main/java/ani/dantotsu/util/AniMarkdown.kt`.
 *
 * Returns a nullable Compose [Color] instead of a CSS string; an unknown name
 * or malformed value returns null so the caller keeps the app's theme primary.
 */
internal fun parseNovaProfileAccent(raw: String?): Color? {
    val value = raw?.trim().orEmpty()
    if (value.isEmpty()) return null
    if (value.startsWith("#")) return parseNovaHexAccent(value)
    return when (value.lowercase(Locale.ROOT)) {
        "blue" -> Color(0xFF3DB4F2)
        "purple" -> Color(0xFFC063FF)
        "pink" -> Color(0xFFFC9DD6)
        "orange" -> Color(0xFFEF881A)
        "red" -> Color(0xFFE13333)
        "green" -> Color(0xFF4CCA51)
        "gray", "grey" -> Color(0xFF677B94)
        else -> null
    }
}

private fun parseNovaHexAccent(value: String): Color? {
    val digits = value.substring(1)
    if (digits.length != 3 && digits.length != 4 &&
        digits.length != 6 && digits.length != 8
    ) return null
    if (!digits.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
    val expanded = if (digits.length <= 4) {
        digits.map { "$it$it" }.joinToString("")
    } else {
        digits
    }
    return when (expanded.length) {
        6 -> Color((0xFF000000L or expanded.toLong(16)).toInt())
        8 -> {
            // CSS puts alpha last (#RRGGBBAA); Compose's Int constructor is ARGB.
            val argb = expanded.substring(6, 8) + expanded.substring(0, 6)
            Color(argb.toLong(16).toInt())
        }
        else -> null
    }
}
