package com.anisequel.ui.components.cards

import androidx.compose.ui.graphics.Color

/**
 * Parses an AniList `#RRGGBB` cover colour, or null if it is missing or junk.
 *
 * This lived in the classic sequel poster until that card was deleted. It was
 * never card-specific: the Nova page, its hero, the detail sheet, the library
 * and the previews all tint their placeholders from the same AniList string,
 * so the parse belongs beside the shared card components rather than in one
 * card's file.
 */
internal fun String?.toCoverColorOrNull(): Color? {
    val hex = this?.removePrefix("#")?.takeIf { it.length == 6 } ?: return null
    if (!hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
    val value = hex.toLongOrNull(16) ?: return null
    return Color(0xFF000000 or value)
}
