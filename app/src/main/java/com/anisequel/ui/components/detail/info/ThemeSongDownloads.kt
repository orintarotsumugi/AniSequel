package com.anisequel.ui.components.detail.info

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import com.anisequel.data.model.ThemePlaybackSelection
import java.util.Locale

/**
 * What one download of the playing selection is going to ask the platform for.
 *
 * Separate from the enqueue so the deciding can be tested without a device: a
 * missing track, a query string on the CDN link, a title with a slash in it and a
 * performer list that would make a path too long are all answers a JVM test can
 * pin, and none of them need a DownloadManager to be wrong.
 */
internal data class ThemeSongDownloadPlan(
    val url: String,
    val fileName: String,
    val mimeType: String
)

/**
 * The download for the track the player is currently showing, or null when it has
 * none.
 *
 * The extension is taken from the CDN link rather than assumed: AnimeThemes serves
 * WebM video and OGG audio today, but a title whose only track is an MP4 should not
 * be written to disk under a name that says WebM. The link's extension is only a
 * hint, so the fallback follows the track the reader chose.
 */
internal fun ThemePlaybackSelection.downloadPlan(useAudio: Boolean): ThemeSongDownloadPlan? {
    val link = (if (useAudio) audioUrl else videoUrl)
        ?.trim()
        ?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
        ?: return null
    val extension = link.downloadExtension().takeIf { it in DOWNLOAD_EXTENSIONS }
        ?: if (useAudio) "ogg" else "webm"
    return ThemeSongDownloadPlan(
        url = link,
        fileName = downloadFileName(extension),
        mimeType = downloadMimeType(extension, useAudio)
    )
}

/**
 * "AniSequel - OP1 - Guren no Yumiya - Linked Horizon.webm", minus any character a
 * filesystem or a reader's file manager would rather not see.
 *
 * The cap is on the stem, not the whole name, so a long title can never truncate
 * the extension off and leave a file no player recognises. The name is the only
 * thing the reader has to find the download by later, so every part that means
 * something is kept until the cap is reached.
 */
private fun ThemePlaybackSelection.downloadFileName(extension: String): String {
    val stem = listOfNotNull("AniSequel", themeLabel, title, artistLine)
        .map(::downloadSegment)
        .filter { it.isNotEmpty() }
        .joinToString(" - ")
        .ifEmpty { "AniSequel theme" }
        .take(MAX_DOWNLOAD_STEM)
        .trimEnd(' ', '.', '-')
    return "$stem.$extension"
}

/** A segment that is safe on every filesystem, and still legible. */
private fun downloadSegment(raw: String): String =
    raw.filter { character ->
        character.isLetterOrDigit() || character in " -_()[]&'+.,!"
    }
        .replace(Regex("\\s+"), " ")
        .trim(' ', '.', '-')

/**
 * The extension at the end of the link's path, with the query and fragment gone.
 *
 * A CDN URL can carry `?v=2` or a token after the filename, and `substringAfterLast`
 * over the whole string would answer "2" or a token fragment as the extension. The
 * path is cut at both separators first.
 */
private fun String.downloadExtension(): String {
    val path = substringBefore('?').substringBefore('#')
    return path.substringAfterLast('/', "").substringAfterLast('.', "").lowercase(Locale.ROOT)
}

private fun downloadMimeType(extension: String, useAudio: Boolean): String = when (extension) {
    "mp4" -> "video/mp4"
    "mkv" -> "video/x-matroska"
    "webm" -> if (useAudio) "audio/webm" else "video/webm"
    "mp3" -> "audio/mpeg"
    "m4a", "aac" -> "audio/mp4"
    "opus" -> "audio/opus"
    "ogg" -> "audio/ogg"
    else -> if (useAudio) "audio/ogg" else "video/webm"
}

/**
 * Hands the plan to the platform downloader, into public Downloads/AniSequel.
 *
 * DownloadManager rather than a stream this app copies itself: a public download
 * needs no storage permission from API 29 on, the transfer survives the dialog
 * closing, and the notification is the platform's own progress and cancel surface.
 * The result is a [Result] because a device with no DownloadManager, a disabled
 * download manager, or a full disk is an answer the UI has to show, not a crash.
 */
internal fun enqueueThemeSongDownload(
    context: Context,
    plan: ThemeSongDownloadPlan
): Result<Long> = runCatching {
    val manager = context.applicationContext.getSystemService(DownloadManager::class.java)
        ?: error("This device has no download manager")
    val request = DownloadManager.Request(Uri.parse(plan.url))
        .setTitle(plan.fileName.substringBeforeLast('.'))
        .setDescription("AniSequel theme song")
        .setMimeType(plan.mimeType)
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setAllowedOverMetered(true)
        .setAllowedOverRoaming(false)
        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "AniSequel/${plan.fileName}")
    manager.enqueue(request)
}

/**
 * The one tap on the player: start the platform download and say whether it went.
 *
 * Kept out of the dialog so the dialog body asks what to draw instead of carrying
 * the null check and the toast inline. The message is the only feedback a
 * DownloadManager handoff can give before the notification appears.
 */
internal fun startThemeSongDownload(context: Context, plan: ThemeSongDownloadPlan?) {
    val resolved = plan ?: return
    val started = enqueueThemeSongDownload(context, resolved)
    Toast.makeText(
        context,
        if (started.isSuccess) "Download started" else "Could not start the download",
        Toast.LENGTH_SHORT
    ).show()
}

/** The track the player is showing, which is the one the download and link follow. */
internal fun externalThemeUrl(video: String?, audio: String?, useAudio: Boolean): String? =
    if (useAudio) audio else video

private const val MAX_DOWNLOAD_STEM = 96

private val DOWNLOAD_EXTENSIONS = setOf("webm", "mp4", "mkv", "ogg", "mp3", "m4a", "opus", "aac")
