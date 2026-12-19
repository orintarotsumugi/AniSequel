package com.anisequel.domain.comments

import com.anisequel.domain.comments.DantotsuCommentLimits.Verdict

/**
 * The comment composer's state, and the rules that move it, as pure Kotlin.
 *
 * ## Why this is not inside the sheet
 *
 * The sheet's layout changes often; the decisions about which pane is showing,
 * whether the send button may fire and what it is called do not. Keeping those
 * decisions here lets a JVM test pin the things that are invisible in a
 * screenshot: a blank draft is refused, a post already in flight cannot start a
 * second one, a chosen GIF returns to the editor, and Save is not offered for a
 * new comment.
 */
enum class DantotsuComposerPane {
    Write,
    Preview,
    Gifs
}

/**
 * Saveable composer UI state.
 *
 * Width and framing are strings, not the enum itself, for the same reason the
 * activity composer stores them that way: `rememberSaveable` cannot carry an
 * enum through a Bundle without a custom saver, and a rotation should not reset
 * the size a reader just chose.
 */
data class DantotsuComposerUiState(
    val pane: DantotsuComposerPane = DantotsuComposerPane.Write,
    val gifWidth: String = "220",
    val gifFramingName: String = "Plain",
    val photoWidth: String = "",
    val photoFramingName: String = "Plain"
)

sealed interface DantotsuComposerAction {
    data object TogglePreview : DantotsuComposerAction
    data object ToggleGifs : DantotsuComposerAction
    data object GifChosen : DantotsuComposerAction
    data class SetGifStyle(val width: String, val framingName: String) : DantotsuComposerAction
    data class SetPhotoStyle(val width: String, val framingName: String) : DantotsuComposerAction
}

/** The reducer behind [DantotsuComposerUiState]. */
fun DantotsuComposerUiState.reduce(action: DantotsuComposerAction): DantotsuComposerUiState =
    when (action) {
        DantotsuComposerAction.TogglePreview -> copy(
            pane = if (pane == DantotsuComposerPane.Preview) {
                DantotsuComposerPane.Write
            } else {
                DantotsuComposerPane.Preview
            }
        )
        DantotsuComposerAction.ToggleGifs -> copy(
            pane = if (pane == DantotsuComposerPane.Gifs) {
                DantotsuComposerPane.Write
            } else {
                DantotsuComposerPane.Gifs
            }
        )
        DantotsuComposerAction.GifChosen -> copy(pane = DantotsuComposerPane.Write)
        is DantotsuComposerAction.SetGifStyle -> copy(
            gifWidth = action.width,
            gifFramingName = action.framingName
        )
        is DantotsuComposerAction.SetPhotoStyle -> copy(
            photoWidth = action.width,
            photoFramingName = action.framingName
        )
    }

/** Whether the action row may send right now. */
enum class DantotsuSubmitGate {
    Ready,
    Blank,
    TooLong,
    Busy
}

/**
 * The live send gate.
 *
 * Derived from [DantotsuCommentLimits.check] rather than a second character
 * count, so the field's clip, the counter and the button cannot disagree. Busy
 * comes before the text checks: while a request is out there is no valid second
 * send, and the button's disabled state has to say so.
 */
fun DantotsuCommentLimits.submitGate(
    text: String,
    isPosting: Boolean,
    isUploading: Boolean
): DantotsuSubmitGate = when {
    isPosting || isUploading -> DantotsuSubmitGate.Busy
    check(text) == Verdict.Blank -> DantotsuSubmitGate.Blank
    check(text) == Verdict.TooLong -> DantotsuSubmitGate.TooLong
    else -> DantotsuSubmitGate.Ready
}

fun composerTitle(editing: Boolean, replying: Boolean): String = when {
    editing -> "Edit Comment"
    replying -> "Write a Reply"
    else -> "Write a Comment"
}

fun composerSubmitLabel(editing: Boolean, replying: Boolean): String = when {
    editing -> "Save"
    replying -> "Reply"
    else -> "Post"
}

fun composerBusyLabel(editing: Boolean): String = if (editing) "Saving..." else "Posting..."

fun composerCounter(text: String, maxLength: Int = DantotsuCommentLimits.MAX_COMMENT_LENGTH): String =
    "${text.length} / $maxLength"
