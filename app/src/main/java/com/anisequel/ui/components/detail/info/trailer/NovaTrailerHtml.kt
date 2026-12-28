package com.anisequel.ui.components.detail.info.trailer

import com.anisequel.domain.trailer.TrailerResolver

/*
 * Adapted from Dantotsu (https://github.com/itsmechinmoy/Dantotsu) by
 * itsmechinmoy (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-28: adapted `trailerPlayerHtml()` from
 * `ani/dantotsu/media/TrailerHtml.kt` into a single validated player document.
 * Kept the YouTube-nocookie iframe, the full-viewport black document and the
 * IFrame player parameters (autoplay, rel=0, modestbranding, controls=1, fs=0).
 * Added the `TrailerResolver.isVideoId()` guard before interpolation (the id
 * lands in a URL, not markup), added `playsinline=1` so the embed stays in
 * the page on phones, and added `enablejsapi=1` plus the app origin parameter
 * from YouTube's IFrame API docs so the host can pause playback when the app
 * goes to the background. The unused placeholder
 * document from Dantotsu is not copied: AniSequel's trailer card is already
 * the poster and play button.
 */

/**
 * The YouTube embed page for an in-app trailer.
 *
 * Dantotsu's detail page swaps from a thumbnail placeholder to this document
 * when the reader taps play; AniSequel's trailer card is that tap already, so
 * the viewer loads this document directly. The body fills the WebView with a
 * black 16:9 embed and leaves YouTube's own controls visible, which is the
 * reference's behaviour for the detail page.
 */
internal fun novaTrailerPlayerHtml(videoId: String): String {
    if (!TrailerResolver.isVideoId(videoId)) {
        return "<!doctype html><html><head><style>html,body{margin:0;background:#000}</style></head><body></body></html>"
    }
    val safeId = videoId.replace(Regex("[^a-zA-Z0-9_-]"), "")
    return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0">
            <style>
                * {
                    margin: 0;
                    padding: 0;
                    box-sizing: border-box;
                    -webkit-tap-highlight-color: transparent;
                }
                html, body {
                    width: 100%;
                    height: 100%;
                    background: #000;
                    overflow: hidden;
                }
                iframe {
                    width: 100%;
                    height: 100%;
                    border: none;
                    display: block;
                }
            </style>
        </head>
        <body>
            <iframe
                src="https://www.youtube-nocookie.com/embed/$safeId?autoplay=1&rel=0&modestbranding=1&controls=1&fs=0&playsinline=1&enablejsapi=1&origin=https%3A%2F%2Fcom.aistudio.anisequel.app"
                allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
                frameborder="0">
            </iframe>
        </body>
        </html>
    """.trimIndent()
}
