/*
 * Poster share-text building is adapted from AniSync
 * (https://github.com/Marco-9456/AniSync) by Marco-9456 / Mohammed.Aldakhil
 * (https://github.com/Marco-9456), licensed under the GNU General Public
 * License v3.0. Upstream references:
 * presentation/share/studio/ShareStudioScreen.kt (80-character caption limit
 * and caption-plus-details share message). Rewritten for AniSequel's poster
 * domain models with no Android imports so it stays pure JVM-testable. See
 * THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.ui.poster

import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterOutputSize

/** The most characters a poster share caption may carry, matching the studio. */
internal const val POSTER_CAPTION_LIMIT = 80

/**
 * One line describing the poster: its title, look, shape and file size.
 *
 * Shared by the Copy details action and [posterShareText] so the clipboard gets
 * the same description the share intent attaches.
 */
internal fun posterDetails(
    title: String,
    design: PosterDesign,
    outputSize: PosterOutputSize
): String = buildString {
    val cleanTitle = title.trim()
    if (cleanTitle.isNotEmpty()) {
        append(cleanTitle)
        append(" — ")
    }
    append(design.theme.label)
    append(" · ")
    append(design.layout.label)
    append(" · ")
    append(design.shapeLabel)
    append(" · ")
    append(outputSize.width)
    append(" × ")
    append(outputSize.height)
    append(" px")
}

/**
 * The share message: the trimmed caption and [posterDetails] separated by a
 * blank line, with a blank caption dropped so an image-only share carries no
 * leading empty paragraph. Mirrors the Wrap-Up studio's caption-plus-link text.
 */
internal fun posterShareText(
    title: String,
    design: PosterDesign,
    outputSize: PosterOutputSize,
    caption: String = ""
): String? = listOfNotNull(
    caption.trim().take(POSTER_CAPTION_LIMIT).ifBlank { null },
    posterDetails(title, design, outputSize).ifBlank { null }
).joinToString("\n\n").ifBlank { null }
