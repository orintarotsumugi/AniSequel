package com.anisequel.ui.components.cards

import androidx.compose.ui.graphics.Color
import com.anisequel.domain.color.ArgbHex

/**
 * Parses an AniList `#RRGGBB` cover colour, or null if it is missing or junk.
 *
 * This lived in the classic sequel poster until that card was deleted. It was
 * never card-specific: the Nova page, its hero, the detail sheet, the library
 * and the previews all tint their placeholders from the same AniList string,
 * so the parse belongs beside the shared card components rather than in one
 * card's file.
 *
 * Delegates to [ArgbHex.parse] rather than re-deriving the format: this copy
 * accepted only six digits with no surrounding whitespace, so an eight-digit
 * or padded spelling that the preference layer round-trips happily read as
 * "no colour" here - the same drift `ArgbHex` exists to prevent, in miniature.
 */
internal fun String?.toCoverColorOrNull(): Color? =
    ArgbHex.parse(this)?.let { Color(it) }
