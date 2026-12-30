package com.anisequel.ui.screens.settings

import java.util.Locale

/* The half of the search that exists only to be drawn: which characters a
 * result should underline. Split from the catalog so the ranking rules and the
 * highlight rules can be read - and tested - on their own. */

/**
 * The character ranges in [text] a search for [query] should highlight.
 *
 * Ranges are merged because two query tokens can land next to each other, and
 * an `AnnotatedString` with two overlapping styles renders the later one over
 * the earlier; a single merged range is the honest visual answer.
 */
internal fun highlightSearchRanges(text: String, query: String): List<IntRange> =
    highlightSearchRanges(text, tokens(query))

/**
 * The same ranges when the caller already normalized the query once for a whole
 * results page, rather than re-normalizing it for every title and subtitle.
 */
internal fun highlightSearchRanges(text: String, queryTokens: List<String>): List<IntRange> {
    if (queryTokens.isEmpty()) return emptyList()
    val lower = text.lowercase(Locale.ROOT)
    val compact = StringBuilder(lower.length)
    val compactToOriginal = ArrayList<Int>(lower.length)
    lower.forEachIndexed { index, character ->
        if (character.isLetterOrDigit()) {
            compact.append(character)
            compactToOriginal.add(index)
        }
    }

    val ranges = mutableListOf<IntRange>()
    queryTokens.forEach { token ->
        var found = lower.indexOf(token)
        while (found >= 0) {
            ranges += found until found + token.length
            found = lower.indexOf(token, found + token.length)
        }
        // "fullscreen" is one word in the query and two in "Full-screen
        // mode", so the compact pass maps the match back through the letters
        // that survived punctuation removal.
        val compactToken = token.filter { it.isLetterOrDigit() }
        if (compactToken.isNotEmpty() && !lower.contains(token)) {
            var compactFound = compact.indexOf(compactToken)
            while (compactFound >= 0) {
                val originalStart = compactToOriginal[compactFound]
                val originalEnd = compactToOriginal[compactFound + compactToken.length - 1]
                ranges += originalStart..originalEnd
                compactFound = compact.indexOf(compactToken, compactFound + compactToken.length)
            }
        }
    }
    return mergeRanges(ranges)
}
