package com.anisequel.ui.components.novamarkdown

import android.util.Log

/** Debug tag for the profile bio pipeline. Never logs bio prose or query strings. */
private const val NOVA_BIO_LOG_TAG = "AniSequelBio"

/**
 * Debug-level diagnostics for the bio and SVG paths.
 *
 * `runCatching` is deliberate: the parser and SVG fetch are also exercised by
 * plain JVM unit tests where `android.util.Log` is an unmocked stub. A
 * diagnostic must never be able to break the thing it observes.
 */
internal fun debugNovaBio(message: String) {
    runCatching { Log.d(NOVA_BIO_LOG_TAG, message) }
}

/**
 * URL with its query and fragment stripped, for logs.
 *
 * Bio image URLs carry generated text, tokens and other private query
 * parameters (`capsule-render` puts the card text in `text=`). The host and
 * path are enough to identify the service; the query is not ours to log.
 */
internal fun novaLogSafeImageUrl(url: String): String {
    val trimmed = url.trim()
    val cut = trimmed.indexOfFirst { it == '?' || it == '#' }
    val base = if (cut >= 0) trimmed.substring(0, cut) else trimmed
    return base.take(180)
}
