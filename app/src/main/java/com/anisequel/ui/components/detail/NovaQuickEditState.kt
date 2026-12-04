package com.anisequel.ui.components.detail

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The inline editor's optimistic entry and the one save loop behind it.
 *
 * ## Why this is a separate holder
 *
 * [EntryEditState] owns the full form: a draft, the entry AniList last confirmed,
 * the status menu, the date pickers and the form's own message. None of that is
 * the inline editor's business, and putting a second `isSaving` on it would make
 * the full form's Save button lie about which write it is waiting for. What the
 * two controls *do* share is the entry itself, so this holder saves through the
 * same [EntryEditor] and records the answer with [EntryEditState.markSaved]. A
 * third source of truth for the viewer's progress is the failure this shape
 * avoids.
 *
 * ## Why taps coalesce instead of each starting a request
 *
 * A person tapping "+" four times is asking for four episodes, not for four
 * whole-entry mutations. Each tap updates [pending] immediately, and the loop
 * reads that value again after each response: a tap that lands while a request
 * is out changes the *next* snapshot rather than starting a second request
 * beside the first. The requests cannot arrive out of order because there is
 * never more than one in flight, and the final value is the last one the reader
 * asked for.
 *
 * ## Why a failed save drops the optimistic value
 *
 * AniList's mutation is a whole-entry snapshot, so a refused one leaves the
 * server on the previous entry. Keeping the optimistic progress on screen would
 * claim a write that did not happen; the card would look saved until the next
 * refresh. The failure therefore clears [pending] back to the confirmed entry
 * and reports [error], which is recoverable by tapping again - the reader's
 * intent is lost, but no server state is misrepresented.
 *
 * ## Why a staged full-form edit blocks it
 *
 * The full form's draft can hold a score, dates and notes the reader has not
 * sent. Saving the inline progress from the *confirmed* entry would not discard
 * those fields, but recording the response over the draft would. Rather than
 * merge two edits the reader cannot see, the inline controls stay disabled
 * while [EntryEditState.hasUnsavedChanges] and say why.
 */
@Stable
internal class NovaQuickEditState {

    /**
     * The entry the inline controls draw before AniList answers, or null when
     * the display should fall back to the confirmed entry.
     *
     * This is the only optimistic value the card reads. It is deliberately not
     * written into [EntryEditState.draft]: a quick save must not look like an
     * unsaved edit in the full form, or the form's Save button would offer to
     * send the same change twice.
     */
    private var optimistic by mutableStateOf<EntryDraft?>(null)

    /** The value the inline controls should prefer over the confirmed entry. */
    val pending: EntryDraft?
        get() = optimistic

    /** True while a quick save is in flight. */
    var isSaving by mutableStateOf(false)
        private set

    /** The last failure, or null once a new tap is accepted. */
    var error by mutableStateOf<String?>(null)
        private set

    /** Whether the status menu is open. Kept above the list item so scrolling survives. */
    var statusMenuOpen by mutableStateOf(false)

    private var job: Job? = null

    /**
     * Whether the inline controls may accept a tap.
     *
     * A dedicated-editor save or a staged field disables them; our *own*
     * in-flight save does not, because that is the loop this holder is coalescing
     * for. The check is here as well as in the UI so a test - or a future caller
     * that draws its own control - cannot start a write beside one the full form
     * is already making.
     */
    fun canEdit(editState: EntryEditState, hasEntry: Boolean): Boolean {
        if (!hasEntry) return false
        if (editState.hasUnsavedChanges) return false
        if (editState.isSaving && !isSaving) return false
        return true
    }

    /**
     * Applies [transform] to the entry the viewer is looking at and starts or
     * joins the save loop.
     *
     * [transform] runs on the latest optimistic draft, not on the confirmed one:
     * three taps during one request must step from 7 to 10, not each compute
     * 8 from the same baseline. Returning the draft unchanged is a no-op and
     * sends nothing, which is what makes pressing "+" at a known total cost no
     * request at all.
     */
    fun apply(
        scope: CoroutineScope,
        editor: EntryEditor,
        editState: EntryEditState,
        mediaId: Int,
        transform: (EntryDraft) -> EntryDraft
    ) {
        if (!canEdit(editState, hasEntry = editState.confirmedEntry != null)) {
            if (editState.hasUnsavedChanges) error = UNSAVED_EDITOR_MESSAGE
            return
        }
        val base = optimistic ?: editState.confirmedEntry ?: return
        val updated = transform(base)
        if (updated == base) return

        error = null
        optimistic = updated
        if (job == null) {
            job = scope.launch { runSaveLoop(editor, editState, mediaId) }
        }
    }

    /**
     * One snapshot at a time until the optimistic value stops changing.
     *
     * The reads and writes here happen on the composition dispatcher, so
     * assigning [optimistic] from a tap and reading it back at the top of this
     * loop cannot interleave inside a suspension. The loop's only suspension is
     * the save itself, and a tap that lands there is picked up by the next pass.
     */
    private suspend fun runSaveLoop(
        editor: EntryEditor,
        editState: EntryEditState,
        mediaId: Int
    ) {
        isSaving = true
        editState.isSaving = true
        try {
            while (true) {
                val target = optimistic ?: break
                val saved = editor.save(target.toMediaEntryEdit(mediaId)).getOrElse { failure ->
                    optimistic = null
                    error = failure.message ?: "Couldn't save your changes."
                    return
                }
                // The response has no score format of its own, so the target's
                // scale is what keeps a hundred-point account on 0-100 after a
                // quick save. The same rule the full tab follows.
                //
                // A response that lands after the reader has staged something in
                // the full form must not write over that draft: the form's fields
                // are its own, and replacing them here would discard edits nobody
                // sent. The UI blocks opening the form while this loop is saving,
                // so this is the belt to that gate rather than the ordinary path.
                if (!editState.hasUnsavedChanges) {
                    editState.markSaved(saved.toDraft(target.scoreFormat))
                }
                if (optimistic == target) {
                    optimistic = null
                    break
                }
                // A tap landed mid-save. Its value was computed from [target],
                // and the next pass sends it as the new snapshot; no merge is
                // needed because the inline controls only change status and
                // progress, and the whole-entry edit carries every other field.
            }
        } finally {
            isSaving = false
            editState.isSaving = false
            job = null
        }
    }
}

/** The line the inline controls show while the full form holds an unsaved edit. */
internal const val UNSAVED_EDITOR_MESSAGE =
    "You have unsaved changes in My Entry. Save or discard them there first."
