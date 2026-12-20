package com.anisequel

import com.anisequel.domain.comments.DantotsuCommentLimits
import com.anisequel.domain.comments.DantotsuComposerAction
import com.anisequel.domain.comments.DantotsuComposerPane
import com.anisequel.domain.comments.DantotsuComposerUiState
import com.anisequel.domain.comments.DantotsuSubmitGate
import com.anisequel.domain.comments.composerBusyLabel
import com.anisequel.domain.comments.composerCounter
import com.anisequel.domain.comments.composerSubmitLabel
import com.anisequel.domain.comments.composerTitle
import com.anisequel.domain.comments.reduce
import com.anisequel.domain.comments.submitGate
import com.anisequel.ui.screens.profile.TextFormat
import com.anisequel.ui.screens.profile.formatEdit
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The comment composer's pane and send decisions, and the format bar's edit
 * mapping, are pure functions so they can be pinned without a Compose runtime.
 * The sheet's redesign moved these out of the composable for exactly this.
 */
class DantotsuComposerLogicTest {

    @Test
    fun `preview and gif panes toggle, and choosing a gif returns to write`() {
        val start = DantotsuComposerUiState()
        assertEquals(DantotsuComposerPane.Write, start.pane)

        val preview = start.reduce(DantotsuComposerAction.TogglePreview)
        assertEquals(DantotsuComposerPane.Preview, preview.pane)
        assertEquals(DantotsuComposerPane.Write, preview.reduce(DantotsuComposerAction.TogglePreview).pane)

        val gifs = start.reduce(DantotsuComposerAction.ToggleGifs)
        assertEquals(DantotsuComposerPane.Gifs, gifs.pane)
        assertEquals(DantotsuComposerPane.Write, gifs.reduce(DantotsuComposerAction.GifChosen).pane)
    }

    @Test
    fun `a picked gif starts at original size`() {
        assertEquals("", DantotsuComposerUiState().gifWidth)
    }

    @Test
    fun `style changes persist on the state`() {
        val state = DantotsuComposerUiState()
            .reduce(DantotsuComposerAction.SetGifStyle("100%", "Centred"))
            .reduce(DantotsuComposerAction.SetPhotoStyle("320", "Spoiler"))
        assertEquals("100%", state.gifWidth)
        assertEquals("Centred", state.gifFramingName)
        assertEquals("320", state.photoWidth)
        assertEquals("Spoiler", state.photoFramingName)
    }

    @Test
    fun `the send gate refuses blank, too long and busy in that priority`() {
        assertEquals(
            DantotsuSubmitGate.Blank,
            DantotsuCommentLimits.submitGate("   ", isPosting = false, isUploading = false)
        )
        assertEquals(
            DantotsuSubmitGate.TooLong,
            DantotsuCommentLimits.submitGate("a".repeat(301), isPosting = false, isUploading = false)
        )
        assertEquals(
            DantotsuSubmitGate.Ready,
            DantotsuCommentLimits.submitGate("hello", isPosting = false, isUploading = false)
        )
        assertEquals(
            "a post in flight outranks a blank draft",
            DantotsuSubmitGate.Busy,
            DantotsuCommentLimits.submitGate("", isPosting = true, isUploading = false)
        )
        assertEquals(
            "an upload in flight blocks send too",
            DantotsuSubmitGate.Busy,
            DantotsuCommentLimits.submitGate("hello", isPosting = false, isUploading = true)
        )
    }

    @Test
    fun `labels distinguish edit, reply and new comments`() {
        assertEquals("Edit Comment", composerTitle(editing = true, replying = false))
        assertEquals("Write a Reply", composerTitle(editing = false, replying = true))
        assertEquals("Write a Comment", composerTitle(editing = false, replying = false))

        assertEquals("Save", composerSubmitLabel(editing = true, replying = false))
        assertEquals("Reply", composerSubmitLabel(editing = false, replying = true))
        assertEquals("Post", composerSubmitLabel(editing = false, replying = false))

        assertEquals("Saving...", composerBusyLabel(editing = true))
        assertEquals("Posting...", composerBusyLabel(editing = false))
        assertEquals("5 / 300", composerCounter("hello"))
    }

    @Test
    fun `the format controls write the markup the site reads`() {
        assertEquals("**hi**", formatEdit(TextFormat.Bold, "hi", 0, 2).text)
        assertEquals("*hi*", formatEdit(TextFormat.Italic, "hi", 0, 2).text)
        assertEquals("~~hi~~", formatEdit(TextFormat.Strikethrough, "hi", 0, 2).text)
        assertEquals("~!hi!~", formatEdit(TextFormat.Spoiler, "hi", 0, 2).text)
        assertEquals("`hi`", formatEdit(TextFormat.Code, "hi", 0, 2).text)
        assertEquals("# hi", formatEdit(TextFormat.Header, "hi", 0, 2).text)
        assertEquals("> hi", formatEdit(TextFormat.Quote, "hi", 0, 2).text)
        assertEquals("- hi", formatEdit(TextFormat.BulletList, "hi", 0, 2).text)
    }

    @Test
    fun `centre wraps a selection and inserts an empty block at a bare caret`() {
        assertEquals("~~~\nhi\n~~~", formatEdit(TextFormat.Centre, "hi", 0, 2).text)
        assertEquals("~~~\n\n~~~", formatEdit(TextFormat.Centre, "", 0, 0).text)
        val wrapped = formatEdit(TextFormat.Centre, "hi", 2, 2).text
        assertEquals("a bare caret inserts a centred block after the line", "hi\n~~~\n\n~~~", wrapped)
    }
}
