package com.anisequel

import com.anisequel.data.model.ThemePlaybackSelection
import com.anisequel.ui.components.detail.info.downloadPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The theme download's decisions, away from the platform.
 *
 * The failure this guards is a file the reader cannot find or play: a query string
 * parsed as an extension, a title parsed as a directory, or a 200-character name
 * whose extension was the part truncated off. Those are all answers this app
 * computes, so they are pinned here rather than left to a device download.
 */
class ThemeSongDownloadTest {

 @Test
 fun `the chosen track and its extension are what gets downloaded`() {
 val theme = theme(
 videoUrl = "https://a.animethemes.moe/video.webm?token=1",
 audioUrl = "https://a.animethemes.moe/audio.ogg?token=1"
 )

 val video = requireNotNull(theme.downloadPlan(useAudio = false))
 assertEquals("https://a.animethemes.moe/video.webm?token=1", video.url)
 assertEquals("video/webm", video.mimeType)
 assertTrue(video.fileName.endsWith(".webm"))

 val audio = requireNotNull(theme.downloadPlan(useAudio = true))
 assertEquals("https://a.animethemes.moe/audio.ogg?token=1", audio.url)
 assertEquals("audio/ogg", audio.mimeType)
 assertTrue(audio.fileName.endsWith(".ogg"))
 }

 @Test
 fun `the query string is not the extension`() {
 val plan = requireNotNull(
 theme(videoUrl = "https://a.animethemes.moe/clip.mp4?version=2#t=1")
 .downloadPlan(useAudio = false)
 )

 assertTrue(plan.fileName.endsWith(".mp4"))
 assertEquals("video/mp4", plan.mimeType)
 }

 @Test
 fun `a track that is missing or not a link is no plan`() {
 assertNull(theme(videoUrl = null).downloadPlan(useAudio = false))
 assertNull(theme(videoUrl = "not a url").downloadPlan(useAudio = false))
 }

 @Test
 fun `a title cannot open a directory`() {
 val plan = requireNotNull(
 theme(title = "Fate/Zero: The Sword", artist = "LiSA")
 .downloadPlan(useAudio = false)
 )

 assertFalse(plan.fileName.contains('/'))
 assertFalse(plan.fileName.contains(':'))
 assertTrue(plan.fileName.contains("FateZero"))
 assertTrue(plan.fileName.contains("LiSA"))
 }

 @Test
 fun `a long title cannot truncate the extension off`() {
 val plan = requireNotNull(
 theme(title = "A".repeat(400))
 .downloadPlan(useAudio = true)
 )

 assertTrue(plan.fileName.endsWith(".ogg"))
 assertTrue("the file name stays manageable", plan.fileName.length <= 104)
 }

 private fun theme(
 videoUrl: String? = "https://a.animethemes.moe/video.webm",
 audioUrl: String? = "https://a.animethemes.moe/audio.ogg",
 title: String = "Guren no Yumiya",
 artist: String? = "Linked Horizon"
 ) = ThemePlaybackSelection(
 themeLabel = "OP1",
 kindLabel = "Opening 1",
 title = title,
 artistLine = artist,
 episodesLabel = null,
 spoiler = false,
 artworkUrl = null,
 videoUrl = videoUrl,
 audioUrl = audioUrl
 )
}
