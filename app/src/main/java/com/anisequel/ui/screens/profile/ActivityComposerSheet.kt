package com.anisequel.ui.screens.profile

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.domain.usecase.ContentLimits
import com.anisequel.data.network.gifSearchApiFor
import com.anisequel.data.repository.CommentMediaSettings
import com.anisequel.data.repository.MediaPreferences
import com.anisequel.domain.usecase.MediaAttachment
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.viewmodel.ActivityComposerStore
import com.anisequel.ui.viewmodel.GifSearchStore
import com.anisequel.ui.viewmodel.UserActivityViewModel

/**
 * Write a new activity - a text post on the viewer's own AniList stream.
 *
 * ## The shared rich composer, not a fourth editor
 *
 * This sheet used to be a bare `OutlinedTextField` with a character counter, kept
 * deliberately poorer than the comment editor on the reasoning that a text activity
 * "is meant to be read as a status rather than a conversation" and could not carry
 * media. That reasoning was wrong about the renderer: a text activity is drawn by
 * the same `NovaMarkdownWithCovers` as a comment and a direct message (see
 * `ProfileTextActivityCard`), so the markup the format bar writes - images, GIFs,
 * YouTube and WebM embeds, spoilers, centring - renders here exactly as it does in
 * a thread. The sheet now hosts [CommentComposer] with `SaveTextActivity`'s own
 * length window (see [ContentLimits.checkStatus]): one editor, its window
 * parameterised, and no second formatting implementation to drift.
 *
 * What has *not* changed is the write: [ActivityComposerStore] still owns the
 * draft, the in-flight flag and the failure, and still posts through
 * `SaveTextActivity` - a mutation with no recipient and no privacy argument, which
 * is why this sheet offers neither. A private message is `SaveMessageActivity`'s
 * job, reached from the creation hub and the profile actions, never from here.
 *
 * ## Draft ownership
 *
 * The store's text is the draft of record (so a dismissal keeps it - see
 * [ActivityComposerStore.open]); the field's [TextFieldValue] is a mirror of it,
 * because the shared editor works in selections and the store's `String` cannot
 * carry a caret. The mirror writes back on every change and re-seeds only when the
 * store's text moves without the field having written it.
 *
 * ## Focus and the keyboard
 *
 * The shared composer focuses its field itself when the Write pane appears (after
 * a frame, guarded against a dismissal in the same frame), so this sheet no longer
 * needs its own delayed `requestFocus` racing the sheet entrance. The keyboard is
 * still hidden when a post goes out, for the reason it always was: on success the
 * sheet closes, and on failure the error belongs beside the field rather than
 * behind a keyboard covering it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActivityComposerSheet(
    state: ActivityComposerStore.ComposerState,
    sheetState: SheetState,
    onDraftChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
    /**
     * The GIF pane, handed in by the host that owns the GIF store and the reader's
     * provider preference - the same division [CommentComposer] makes for comments,
     * so the activity sheet builds no second GIF search of its own.
     */
    gifPane: @Composable ColumnScope.((String) -> Unit) -> Unit
) {
    val keyboard = LocalSoftwareKeyboardController.current

    // The field's own value, mirrored from the store's text. Seeded from the draft
    // the store reopened with (a dismissal's retained text) and re-seeded only
    // when the store moves underneath the field, which during a normal typing
    // session it never does: the write-back below is what moves it.
    var fieldValue by remember {
        mutableStateOf(TextFieldValue(state.text, TextRange(state.text.length)))
    }
    LaunchedEffect(state.text) {
        if (fieldValue.text != state.text) {
            fieldValue = TextFieldValue(state.text, TextRange(state.text.length))
        }
    }

    fun onFieldChange(next: TextFieldValue) {
        val clipped = next.withDraftEdit(
            DraftEdit(next.text, next.selection.start, next.selection.end),
            ContentLimits.STATUS_MAX
        )
        fieldValue = clipped
        onDraftChange(clipped.text)
    }

    // The photo's size and framing, saveable for the same reason the comment
    // sheet's are: a rotation must not reset the choice to "Original"
    // mid-attachment.
    var photoWidth by rememberSaveable { mutableStateOf("") }
    var photoFramingName by rememberSaveable {
        mutableStateOf(MediaAttachment.EmbedFraming.Plain.name)
    }
    val photoFraming = MediaAttachment.EmbedFraming.entries
        .firstOrNull { it.name == photoFramingName } ?: MediaAttachment.EmbedFraming.Plain
    val photoStyle = EmbedStyle(photoWidth, photoFraming)

    // The same device-photo upload the comment composer uses: the file goes to an
    // image host and its URL comes back as markup in the draft, because AniList has
    // nowhere to put a file. One picker per draft, landing in this field.
    val photo = rememberPhotoAttachment { url ->
        onFieldChange(
            fieldValue.withDraftEdit(
                insertBlock(
                    fieldValue.text,
                    fieldValue.selection.start,
                    fieldValue.selection.end,
                    MediaAttachment.embedMarkdown(url, photoStyle.width, photoStyle.framing)
                ),
                ContentLimits.STATUS_MAX
            )
        )
    }

    // Hide the keyboard when the post goes out: the sheet closes on success, and
    // on the failure path the error belongs beside the field rather than behind a
    // keyboard that already covers the button.
    LaunchedEffect(state.isPosting) {
        if (state.isPosting) keyboard?.hide()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // The sheet pads for the keyboard itself, once, the same way the comment
        // sheet does: Material's default insets resize the measured surface while
        // the keyboard animates, which is exactly when the field is being focused.
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                .testTag("activity_composer_sheet")
        ) {
            CommentComposer(
                draft = fieldValue,
                onDraftChange = ::onFieldChange,
                replyToName = null,
                onClearReplyTo = {},
                isPosting = state.isPosting,
                postError = state.error,
                photo = photo,
                photoStyle = photoStyle,
                onPhotoStyleChange = { next ->
                    photoWidth = next.width
                    photoFramingName = next.framing.name
                },
                gifPane = gifPane,
                title = "New Activity",
                submitLabel = "Post",
                busyLabel = "Posting…",
                minLength = ContentLimits.STATUS_MIN,
                maxLength = ContentLimits.STATUS_MAX,
                subjectNoun = "activity",
                placeholder = "What are you watching, reading or thinking about?",
                tagPrefix = "activity_composer",
                onCancel = onDismiss,
                onSubmit = onSubmit
            )
        }
    }
}

/**
 * Draws the composer whenever the feed has one open, and nothing otherwise.
 *
 * Called by the screen rather than by the Activity tab for the reason every other
 * sheet is: a `ModalBottomSheet` is a window of its own, and one drawn from inside
 * the tab `AnimatedContent` disposes is torn down with the tab - a half-written
 * post included.
 *
 * The media preferences are read here, at the host, for the same reason
 * `ActivityEngagementSheets` reads them: this sheet is a place that uploads a file
 * and searches for GIFs, so it carries the reader's provider choice rather than
 * having the navigation graph thread it down.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActivityComposerSheetHost(activityViewModel: UserActivityViewModel) {
    val composer by activityViewModel.composer.collectAsStateWithLifecycle()
    val sheetState = rememberFullHeightSheetState()

    val context = LocalContext.current
    val mediaPreferences = remember { MediaPreferences(context.applicationContext) }
    val mediaSettings by mediaPreferences.settings.collectAsStateWithLifecycle(
        initialValue = CommentMediaSettings()
    )
    val scope = rememberCoroutineScope()
    val gifApi = remember(
        mediaSettings.resolvedGifProvider,
        mediaSettings.tenorApiKey,
        mediaSettings.klipyApiKey,
        mediaSettings.giphyApiKey
    ) {
        gifSearchApiFor(
            mediaSettings.resolvedGifProvider,
            mediaSettings.tenorApiKey,
            mediaSettings.klipyApiKey,
            mediaSettings.giphyApiKey
        )
    }
    val gifStore = remember(scope, gifApi) {
        GifSearchStore(scope = scope, provider = gifApi)
    }
    val gifProvider = mediaSettings.resolvedGifProvider

    // The sheet is mounted by `shown`, not by the store flow directly.
    //
    // Success clears the store (`composer` becomes null) as part of posting, and
    // the old host returned on that null - unmounting the sheet on the same frame
    // and cutting the exit the swipe path gets for free, which read as the posted
    // composer teleporting away the instant the button was tapped. Keeping the
    // last state mounted until the hide has run gives a successful post the same
    // exit as a dismissal. A swipe dismissal arrives here already hidden (Material
    // hid it before firing `onDismissRequest`, which is what nulled the store), so
    // the hide below is skipped and the sheet unmounts as before.
    //
    // The sync write is the previous-value pattern, converged before draw: the
    // equality check makes the second pass a no-op, so the field the reader is
    // typing into never draws a frame behind the draft.
    var shown by remember { mutableStateOf<ActivityComposerStore.ComposerState?>(null) }
    if (composer != null && shown != composer) {
        shown = composer
    }
    LaunchedEffect(composer) {
        if (composer == null && shown != null) {
            // Both values, as in `rememberSheetDismissal`: a Cancel tapped
            // during the opening animation still reads Hidden settled, and
            // one during a closing settle reads Hidden targeted, and either
            // single check skipped the hide there and unmounted mid-travel.
            if (sheetState.currentValue != SheetValue.Hidden ||
                sheetState.targetValue != SheetValue.Hidden
            ) {
                sheetState.hide()
            }
            // Reached only when the hide above was not cancelled — a reopen
            // during it cancels this effect at `hide()` and leaves `shown`
            // holding the new composer the sync write above already set.
            shown = null
        }
    }
    // Keyed on the boolean, not the composer instance — deliberately separate
    // from the effect above. A draft write mints a new `ComposerState` per
    // keystroke, so an effect keyed on `composer` relaunches per keystroke;
    // had this `show()` lived there, the first keystroke after a reopen would
    // have cancelled a show still in flight, stranding the sheet mid-opening
    // with `targetValue` already Expanded so nothing ever re-showed it.
    // Reopened while the previous hide is still travelling (or the first
    // mount, whose target starts Hidden), `show()` cancels that hide and
    // animates back from wherever it caught it — without it, the cancelled
    // hide left the sheet stranded between anchors, because `ModalBottomSheet`
    // only auto-shows on its *first* composition and this sheet never unmounted.
    LaunchedEffect(composer != null) {
        if (composer != null && sheetState.targetValue == SheetValue.Hidden) {
            sheetState.show()
        }
    }
    val state = shown ?: return

    ActivityComposerSheet(
        state = state,
        sheetState = sheetState,
        onDraftChange = activityViewModel::updateComposerDraft,
        onDismiss = activityViewModel::dismissComposer,
        onSubmit = activityViewModel::submitTextActivity,
        gifPane = { onUse ->
            GifBrowser(store = gifStore, provider = gifProvider, onUse = onUse)
        }
    )
}
