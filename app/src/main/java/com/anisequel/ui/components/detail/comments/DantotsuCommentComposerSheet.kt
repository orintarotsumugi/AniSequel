package com.anisequel.ui.components.detail.comments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.model.DantotsuComment
import com.anisequel.data.network.gifSearchApiFor
import com.anisequel.data.repository.CommentMediaSettings
import com.anisequel.data.repository.MediaPreferences
import com.anisequel.domain.comments.DantotsuAutoTag
import com.anisequel.domain.comments.DantotsuCommentLimits
import com.anisequel.domain.comments.DantotsuSubmitGate
import com.anisequel.domain.comments.composerBusyLabel
import com.anisequel.domain.comments.composerSubmitLabel
import com.anisequel.domain.comments.composerTitle
import com.anisequel.domain.comments.submitGate
import com.anisequel.domain.gif.GifProvider
import com.anisequel.domain.usecase.MediaAttachment
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.rememberSheetDismissal
import com.anisequel.ui.screens.profile.CommentComposer
import com.anisequel.ui.screens.profile.DraftEdit
import com.anisequel.ui.screens.profile.EmbedStyle
import com.anisequel.ui.screens.profile.GifBrowser
import com.anisequel.ui.screens.profile.insertBlock
import com.anisequel.ui.screens.profile.rememberPhotoAttachment
import com.anisequel.ui.screens.profile.withDraftEdit
import com.anisequel.ui.viewmodel.GifSearchStore

/**
 * The Dantotsu comment composer, hosted by the same editor as the activity and
 * AniList comment composers.
 *
 * ## Why the shared [CommentComposer]
 *
 * This sheet used to draw its own header, writing box, preview pane and GIF
 * pane beside the activity composer's - two implementations of one editor,
 * which drifted in their Preview button, field shape, reply chip and bottom
 * inset handling. The sheet now hosts [CommentComposer] with the Dantotsu
 * window (the API's 300-character comment limit), labels and tag chip, so
 * every composer in the app has the same shape: Cancel/title/
 * Preview header, one framed multiline field, the production Markdown preview,
 * grouped format bar, live counter and Send button.
 *
 * Dantotsu-specific behaviour stays here: the episode/chapter tag chip and its
 * dialog, reply/edit titles and labels, the GIF store and photo picker, the
 * 300-character clip, the submit gate and the success-signal dismissal.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DantotsuCommentComposerSheet(
    draft: TextFieldValue,
    onDraftChange: (TextFieldValue) -> Unit,
    replyTarget: DantotsuComment?,
    editingTarget: DantotsuComment?,
    isManga: Boolean,
    composerTag: Int?,
    autoTag: Int?,
    totalUnits: Int?,
    mediaStatus: String?,
    isPosting: Boolean,
    postError: String?,
    onChangeTag: (Int?) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
    onClearReplyTarget: () -> Unit = {},
    postSuccessSignal: Int = 0
) {
    val sheetState = rememberFullHeightSheetState()
    // Cancel goes through the sheet's own exit: reporting the dismissal straight
    // from the header unmounted the sheet on that frame, while a swipe away
    // animated. `onDismissRequest` below stays raw - by the time Material fires
    // it the sheet is already hidden. See `rememberSheetDismissal`.
    val dismissSheet = rememberSheetDismissal(sheetState, onDismiss)
    DismissOnPostSuccess(postSuccessSignal = postSuccessSignal, onDismiss = dismissSheet)
    var showTagEditor by remember { mutableStateOf(false) }

    val (gifProvider, gifStore) = rememberComposerGifStore()

    // The photo's size and framing, saveable for the same reason the activity
    // composer's are: a rotation must not reset the choice mid-attachment.
    var photoWidth by rememberSaveable { mutableStateOf("") }
    var photoFramingName by rememberSaveable {
        mutableStateOf(MediaAttachment.EmbedFraming.Plain.name)
    }
    val photoFraming = MediaAttachment.EmbedFraming.entries
        .firstOrNull { it.name == photoFramingName } ?: MediaAttachment.EmbedFraming.Plain
    val photoStyle = EmbedStyle(photoWidth, photoFraming)

    fun onFieldChange(next: TextFieldValue) {
        onDraftChange(
            next.withDraftEdit(
                DraftEdit(next.text, next.selection.start, next.selection.end),
                DantotsuCommentLimits.MAX_COMMENT_LENGTH
            )
        )
    }

    val photo = rememberPhotoAttachment { url ->
        onFieldChange(
            draft.withDraftEdit(
                insertBlock(
                    draft.text,
                    draft.selection.start,
                    draft.selection.end,
                    MediaAttachment.embedMarkdown(url, photoStyle.width, photoStyle.framing)
                ),
                DantotsuCommentLimits.MAX_COMMENT_LENGTH
            )
        )
    }

    // One gate answers both the button's enabled state and the submit guard.
    // The counter and the field clip use the same `DantotsuCommentLimits` (passed
    // to [CommentComposer] as `maxLength`), so a draft shown as full is also one
    // the button refuses.
    val gate = DantotsuCommentLimits.submitGate(
        text = draft.text,
        isPosting = isPosting,
        isUploading = photo.isUploading
    )

    val replyToName = replyTarget?.let { target ->
        target.username.ifBlank { "comment #${target.id}" }
    }

    if (showTagEditor) {
        DantotsuTagDialog(
            title = if (isManga) "Chapter tag (optional)" else "Episode tag (optional)",
            initialTag = composerTag,
            totalUnits = totalUnits,
            isManga = isManga,
            mediaStatus = mediaStatus,
            onApply = onChangeTag,
            onDismiss = { showTagEditor = false }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                // One inset pass for the whole sheet: status bar at the top,
                // keyboard and navigation bar at the bottom. The field and the
                // action row never add their own, or the keyboard double-counts
                // and leaves a bar-high gap under Send.
                .windowInsetsPadding(
                    WindowInsets.statusBars
                        .union(WindowInsets.ime)
                        .union(WindowInsets.navigationBars)
                )
        ) {
            CommentComposer(
                draft = draft,
                onDraftChange = ::onFieldChange,
                replyToName = replyToName,
                onClearReplyTo = onClearReplyTarget,
                isPosting = isPosting,
                postError = postError,
                photo = photo,
                photoStyle = photoStyle,
                onPhotoStyleChange = { next ->
                    photoWidth = next.width
                    photoFramingName = next.framing.name
                },
                gifPane = { onUse ->
                    GifBrowser(store = gifStore, provider = gifProvider, onUse = onUse)
                },
                title = composerTitle(
                    editing = editingTarget != null,
                    replying = replyTarget != null
                ),
                submitLabel = composerSubmitLabel(
                    editing = editingTarget != null,
                    replying = replyTarget != null
                ),
                minLength = 1,
                maxLength = DantotsuCommentLimits.MAX_COMMENT_LENGTH,
                subjectNoun = "comment",
                placeholder = "Share your thoughts... " +
                    "(English only; wrap spoilers in ~!text!~)",
                tagPrefix = "dantotsu_comment",
                busyLabel = composerBusyLabel(editing = editingTarget != null),
                headerExtra = {
                    // The tag chip belongs to a new top-level comment; a reply or
                    // edit keeps the header clean like the activity composer.
                    if (replyTarget == null && editingTarget == null) {
                        ComposerTagRow(
                            isManga = isManga,
                            composerTag = composerTag,
                            autoTag = autoTag,
                            onEditTag = { showTagEditor = true }
                        )
                    }
                },
                onCancel = { dismissSheet() },
                onSubmit = {
                    // The button is disabled while busy and while blank; this
                    // guard keeps a queued tap from reaching the host between
                    // recompositions.
                    if (gate == DantotsuSubmitGate.Ready) onSubmit()
                }
            )
        }
    }
}

@Composable
private fun rememberComposerGifStore(): Pair<GifProvider, GifSearchStore> {
    val context = LocalContext.current
    val mediaPreferences = remember(context) { MediaPreferences(context.applicationContext) }
    val settings by mediaPreferences.settings.collectAsStateWithLifecycle(
        initialValue = CommentMediaSettings()
    )
    val scope = rememberCoroutineScope()
    val provider = settings.resolvedGifProvider
    val api = remember(provider, settings.tenorApiKey, settings.klipyApiKey, settings.giphyApiKey) {
        gifSearchApiFor(provider, settings.tenorApiKey, settings.klipyApiKey, settings.giphyApiKey)
    }
    val store = remember(scope, api) { GifSearchStore(scope = scope, provider = api) }
    return provider to store
}

/**
 * Dismisses the composer sheet after a successful post, through its own exit.
 *
 * The host bumps [postSuccessSignal] when the store reports Posted (and no
 * longer flips `composerOpen` itself, which unmounted the sheet on that
 * frame - Cancel animated, success teleported). A counter, not an inference
 * from "posting ended and the draft is empty": the store clears `isPosting`
 * a beat before the host clears the draft, and inferring success from that
 * pair consumed the detection in the gap and stranded the sheet open.
 * The first signal seen at composition is the baseline, so a sheet reopened
 * after a success does not dismiss itself on arrival. Its own function
 * because the branches pushed the sheet past the complexity gate.
 */
@Composable
private fun DismissOnPostSuccess(
    postSuccessSignal: Int,
    onDismiss: () -> Unit
) {
    var seenSignal by remember { mutableIntStateOf(postSuccessSignal) }
    LaunchedEffect(postSuccessSignal) {
        if (postSuccessSignal != seenSignal) {
            seenSignal = postSuccessSignal
            onDismiss()
        }
    }
}

@Composable
private fun ComposerTagRow(
    isManga: Boolean,
    composerTag: Int?,
    autoTag: Int?,
    onEditTag: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = composerTag != null,
            onClick = onEditTag,
            leadingIcon = {
                Icon(
                    imageVector = AppVectorIcons.Tag,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            },
            label = { Text(autoTagChipLabel(composerTag, autoTag, isManga)) }
        )
        if (composerTag != null) {
            Text(
                text = "Tap to change",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun autoTagChipLabel(composerTag: Int?, autoTag: Int?, isManga: Boolean): String = when {
    composerTag != null && composerTag == autoTag ->
        "Auto-tag: ${DantotsuAutoTag.formatChip(composerTag, isManga)}"
    composerTag != null ->
        "Tag: ${DantotsuAutoTag.formatChip(composerTag, isManga)}"
    else -> "No episode/chapter tag"
}
