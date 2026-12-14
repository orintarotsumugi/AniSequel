package com.anisequel

import com.anisequel.data.model.MediaEntryEdit
import com.anisequel.data.model.SimpleMediaListEntry
import com.anisequel.ui.components.detail.EntryEditState
import com.anisequel.ui.components.detail.EntryEditor
import com.anisequel.ui.components.detail.NovaQuickEditState
import com.anisequel.ui.components.detail.UNSAVED_EDITOR_MESSAGE
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * The inline editor's write path, pinned where it can be observed.
 *
 * A quick edit is optimistic and then asynchronous, which is the combination
 * that ships silent corruption: the card can show a number the server never
 * accepted, or a rapid second tap can be dropped because the first request is
 * still out, or a failure can leave the optimistic value on screen. These tests
 * drive the state, not a composition, so each one fails for exactly one of those
 * reasons.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NovaQuickEditStateTest {

    private fun entry(
        progress: Int? = 7,
        volumes: Int? = null,
        score: Double? = 8.5,
        notes: String? = "note",
        isPrivate: Boolean? = true,
        status: String? = "CURRENT"
    ) = SimpleMediaListEntry(
        id = 10,
        mediaId = 1,
        status = status,
        progress = progress,
        progressVolumes = volumes,
        score = score,
        notes = notes,
        isPrivate = isPrivate,
        scoreFormat = "POINT_10"
    )

    /** The fields AniList echoes back after a successful save. */
    private fun saved(edit: MediaEntryEdit) = SimpleMediaListEntry(
        id = 10,
        mediaId = edit.mediaId,
        status = edit.status,
        progress = edit.progress,
        progressVolumes = edit.progressVolumes,
        score = edit.score,
        notes = edit.notes,
        isPrivate = edit.isPrivate,
        startedAt = edit.startedAt,
        completedAt = edit.completedAt,
        scoreFormat = "POINT_10"
    )

    private class FakeEditor(
        private val base: SimpleMediaListEntry,
        private val onSave: suspend (MediaEntryEdit) -> Result<SimpleMediaListEntry>
    ) : EntryEditor {
        val saves = mutableListOf<MediaEntryEdit>()

        override suspend fun load(mediaId: Int): Result<SimpleMediaListEntry> =
            Result.success(base)

        override suspend fun save(edit: MediaEntryEdit): Result<SimpleMediaListEntry> {
            saves += edit
            return onSave(edit)
        }

        override suspend fun delete(entryId: Int): Result<Unit> = Result.success(Unit)

        // Not exercised here: the quick-edit loop never favourites anything.
        override suspend fun setFavourite(
            mediaId: Int,
            mediaType: String?,
            favourite: Boolean
        ): Result<Unit> = Result.failure(
            UnsupportedOperationException("this editor does not favourite")
        )
    }

    @Test
    fun `a quick save shows its value before the response lands and keeps it after`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val editor = FakeEditor(entry()) { edit ->
            gate.await()
            Result.success(saved(edit))
        }
        val editState = EntryEditState()
        editState.load(editor, 1)
        val quick = NovaQuickEditState()

        quick.apply(this, editor, editState, 1) { it.copy(progress = 8) }
        runCurrent()

        assertEquals(8, quick.pending?.progress)
        assertTrue(quick.isSaving)
        assertTrue(editState.isSaving)

        gate.complete(Unit)
        advanceUntilIdle()

        assertNull(quick.pending)
        assertFalse(quick.isSaving)
        assertFalse(editState.isSaving)
        assertEquals(8, editState.confirmedEntry?.progress)
        assertEquals(8, editState.draft?.progress)
    }

    @Test
    fun `a tap during an in-flight save is not lost and the requests stay serialized`() = runTest {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val editor = FakeEditor(entry()) { edit ->
            calls += 1
            if (calls == 1) gate.await()
            Result.success(saved(edit))
        }
        val editState = EntryEditState()
        editState.load(editor, 1)
        val quick = NovaQuickEditState()

        quick.apply(this, editor, editState, 1) { it.copy(progress = 8) }
        runCurrent()
        quick.apply(this, editor, editState, 1) { it.copy(progress = 9) }
        quick.apply(this, editor, editState, 1) { it.copy(progress = 10) }

        // Still suspended on the first request: the target is only the newest
        // optimistic draft, and no second save has been started yet.
        assertEquals(10, quick.pending?.progress)
        assertEquals(1, editor.saves.size)

        gate.complete(Unit)
        advanceUntilIdle()

        // Two requests, not three: the three taps collapsed into the one
        // in-flight target and the final target.
        assertEquals(2, editor.saves.size)
        assertEquals(10, editor.saves.last().progress)
        assertEquals(10, editState.confirmedEntry?.progress)
        assertNull(quick.pending)
    }

    @Test
    fun `a failed save rolls the card back and says why`() = runTest {
        val editor = FakeEditor(entry()) { Result.failure(IOException("AniList is down")) }
        val editState = EntryEditState()
        editState.load(editor, 1)
        val quick = NovaQuickEditState()

        quick.apply(this, editor, editState, 1) { it.copy(progress = 8) }
        advanceUntilIdle()

        assertNull(quick.pending)
        assertFalse(quick.isSaving)
        assertFalse(editState.isSaving)
        assertEquals(7, editState.confirmedEntry?.progress)
        assertEquals(7, editState.draft?.progress)
        assertTrue(quick.error!!.contains("AniList is down"))
        // The failure is recoverable: the controls come back rather than
        // staying disabled behind an error.
        assertTrue(quick.canEdit(editState, hasEntry = true))
    }

    @Test
    fun `staged changes in the full editor block the quick write instead of being committed`() = runTest {
        val editor = FakeEditor(entry()) { edit -> Result.success(saved(edit)) }
        val editState = EntryEditState()
        editState.load(editor, 1)
        val quick = NovaQuickEditState()

        editState.draft = editState.draft?.copy(score = 9.0)
        quick.apply(this, editor, editState, 1) { it.copy(progress = 8) }
        advanceUntilIdle()

        assertTrue(editor.saves.isEmpty())
        assertNull(quick.pending)
        assertEquals(UNSAVED_EDITOR_MESSAGE, quick.error)
        assertFalse(quick.canEdit(editState, hasEntry = true))
    }

    @Test
    fun `a response that lands after a staged edit does not replace the draft`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val editor = FakeEditor(entry()) { edit ->
            gate.await()
            Result.success(saved(edit))
        }
        val editState = EntryEditState()
        editState.load(editor, 1)
        val quick = NovaQuickEditState()

        quick.apply(this, editor, editState, 1) { it.copy(progress = 8) }
        runCurrent()
        editState.draft = editState.draft?.copy(score = 9.0)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(9.0, editState.draft?.score ?: 0.0, 0.0001)
        // The server has the quick progress, but the reader's pending score is
        // still theirs; the confirmed baseline is deliberately not advanced over
        // an unsaved draft.
        assertEquals(7, editState.confirmedEntry?.progress)
        assertNull(quick.pending)
        assertFalse(quick.isSaving)
    }

    @Test
    fun `a quick write leaves the fields it does not touch alone`() = runTest {
        val editor = FakeEditor(entry(volumes = 2)) { edit -> Result.success(saved(edit)) }
        val editState = EntryEditState()
        editState.load(editor, 1)
        val quick = NovaQuickEditState()

        quick.apply(this, editor, editState, 1) { it.copy(progress = 8) }
        advanceUntilIdle()

        val sent = editor.saves.single()
        assertEquals(8, sent.progress)
        assertEquals(2, sent.progressVolumes)
        assertEquals(8.5, sent.score)
        assertEquals("note", sent.notes)
        assertEquals(true, sent.isPrivate)
    }

    @Test
    fun `a quick write waits while the full editor is saving`() = runTest {
        val editor = FakeEditor(entry()) { edit -> Result.success(saved(edit)) }
        val editState = EntryEditState()
        editState.load(editor, 1)
        val quick = NovaQuickEditState()

        editState.isSaving = true
        quick.apply(this, editor, editState, 1) { it.copy(progress = 8) }
        advanceUntilIdle()

        assertTrue(editor.saves.isEmpty())
        assertNull(quick.pending)
        assertNull(quick.error)
        assertFalse(quick.canEdit(editState, hasEntry = true))
    }
}
