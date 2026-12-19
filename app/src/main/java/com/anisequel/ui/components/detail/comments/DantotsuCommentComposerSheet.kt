package com.anisequel.ui.components.detail.comments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.model.DantotsuComment
import com.anisequel.data.network.gifSearchApiFor
import com.anisequel.data.repository.CommentMediaSettings
import com.anisequel.data.repository.MediaPreferences
import com.anisequel.domain.comments.DantotsuAutoTag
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
import com.anisequel.domain.gif.GifProvider
import com.anisequel.domain.usecase.ContentLimits
import com.anisequel.domain.usecase.MediaAttachment
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.novamarkdown.NovaMarkdownWithCovers
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.rememberSheetDismissal
import com.anisequel.ui.screens.profile.AttachmentEmbedRows
import com.anisequel.ui.screens.profile.ComposerBottomBar
import com.anisequel.ui.screens.profile.EmbedStyle
import com.anisequel.ui.screens.profile.GifBrowser
import com.anisequel.ui.screens.profile.InsertKind
import com.anisequel.ui.screens.profile.InsertMarkupHost
import com.anisequel.ui.screens.profile.PhotoEmbedCommands
import com.anisequel.ui.screens.profile.insertBlock
import com.anisequel.ui.screens.profile.rememberPhotoAttachment
import com.anisequel.ui.screens.profile.replaceEmbedSpan
import com.anisequel.ui.screens.profile.withDraftEdit
import com.anisequel.ui.theme.AniSequelTheme
import com.anisequel.ui.viewmodel.GifSearchStore

/**
 * Saves the composer's pane and embed-style choices across process death.
 *
 * The state is already a flat data class; saving it field-by-field keeps the
 * enum and the width/framing strings in one place instead of five separate
 * `rememberSaveable` calls that can drift apart.
 */
private val ComposerStateSaver = listSaver<DantotsuComposerUiState, String>(
    save = {
        listOf(
            it.pane.name,
            it.gifWidth,
            it.gifFramingName,
            it.photoWidth,
            it.photoFramingName
        )
    },
    restore = { saved ->
        DantotsuComposerUiState(
            pane = DantotsuComposerPane.entries
                .firstOrNull { pane -> pane.name == saved.getOrNull(0) }
                ?: DantotsuComposerPane.Write,
            gifWidth = saved.getOrNull(1) ?: "220",
            gifFramingName = saved.getOrNull(2) ?: MediaAttachment.EmbedFraming.Plain.name,
            photoWidth = saved.getOrNull(3) ?: "",
            photoFramingName = saved.getOrNull(4) ?: MediaAttachment.EmbedFraming.Plain.name
        )
    }
)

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
    postSuccessSignal: Int = 0
) {
    val sheetState = rememberFullHeightSheetState()
    // Cancel goes through the sheet's own exit: reporting the dismissal straight
    // from the header unmounted the sheet on that frame, while a swipe away
    // animated. `onDismissRequest` below stays raw - by the time Material fires
    // it the sheet is already hidden. See `rememberSheetDismissal`.
    val dismissSheet = rememberSheetDismissal(sheetState, onDismiss)
    DismissOnPostSuccess(postSuccessSignal, dismissSheet)
    var ui by rememberSaveable(stateSaver = ComposerStateSaver) {
        mutableStateOf(DantotsuComposerUiState())
    }
    val pane = ui.pane
    var showTagEditor by remember { mutableStateOf(false) }

    val (gifProvider, gifStore) = rememberComposerGifStore()

    val photoFraming = framingOf(ui.photoFramingName)
    val photoStyle = EmbedStyle(ui.photoWidth, photoFraming)
    val gifFraming = framingOf(ui.gifFramingName)
    val gifStyle = EmbedStyle(ui.gifWidth, gifFraming)

    fun dispatch(action: DantotsuComposerAction) {
        ui = ui.reduce(action)
    }

    fun restyleAttachedPhoto(url: String, style: EmbedStyle) {
        val span = MediaAttachment.embedSpanFor(draft.text, url) ?: return
        val markup = MediaAttachment.embedMarkdown(url, style.width, style.framing)
        // `replaceEmbedSpan` returns the edit, not a field value: the activity
        // composer feeds it through `apply`, but this sheet owns a raw
        // `TextFieldValue`, so the draft and its caret have to be rebuilt here.
        val edit = replaceEmbedSpan(
            text = draft.text,
            span = span,
            markup = markup,
            selectionStart = draft.selection.start,
            selectionEnd = draft.selection.end
        )
        onDraftChange(
            TextFieldValue(
                text = edit.text,
                selection = TextRange(edit.selectionStart, edit.selectionEnd)
            ).clippedToCommentLimit()
        )
    }

    val photo = rememberPhotoAttachment { url ->
        onDraftChange(
            draft.insertBlock(
                MediaAttachment.embedMarkdown(url, photoStyle.width, photoStyle.framing)
            ).clippedToCommentLimit()
        )
    }

    var pendingInsert by remember { mutableStateOf<InsertKind?>(null) }

    // One gate answers both the button's enabled state and the validation text.
    // The counter and the field clip use the same `DantotsuCommentLimits`, so a
    // draft that is shown as full is also one the button refuses.
    val verdict = when (DantotsuCommentLimits.check(draft.text)) {
        DantotsuCommentLimits.Verdict.Valid -> ContentLimits.ReplyVerdict.Valid
        DantotsuCommentLimits.Verdict.Blank -> ContentLimits.ReplyVerdict.Blank
        DantotsuCommentLimits.Verdict.TooLong -> ContentLimits.ReplyVerdict.TooLong
    }
    val gate = DantotsuCommentLimits.submitGate(
        text = draft.text,
        isPosting = isPosting,
        isUploading = photo.isUploading
    )
    val canSend = gate == DantotsuSubmitGate.Ready

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(pane) {
        if (pane != DantotsuComposerPane.Write) return@LaunchedEffect
        withFrameNanos { }
        runCatching { focusRequester.requestFocus() }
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
            ComposerSheetHeader(
                title = composerTitle(
                    editing = editingTarget != null,
                    replying = replyTarget != null
                ),
                pane = pane,
                onTogglePreview = {
                    dispatch(DantotsuComposerAction.TogglePreview)
                },
                onDismiss = dismissSheet
            )

            HorizontalDivider(color = AniSequelTheme.emphasis.divider)

            ComposerContextBanner(
                replyTarget = replyTarget,
                editingTarget = editingTarget,
                isManga = isManga,
                composerTag = composerTag,
                autoTag = autoTag,
                onEditTag = { showTagEditor = true }
            )

            ComposerBodyPane(
                pane = pane,
                draft = draft,
                isPosting = isPosting,
                focusRequester = focusRequester,
                gifStore = gifStore,
                gifProvider = gifProvider,
                gifStyle = gifStyle,
                onGifStyleChange = { next ->
                    dispatch(DantotsuComposerAction.SetGifStyle(next.width, next.framing.name))
                },
                onDraftChange = { onDraftChange(it.clippedToCommentLimit()) },
                onSelectGif = { url ->
                    onDraftChange(
                        draft.insertBlock(
                            MediaAttachment.embedMarkdown(url, ui.gifWidth, gifFraming)
                        ).clippedToCommentLimit()
                    )
                    dispatch(DantotsuComposerAction.GifChosen)
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )

            PhotoEmbedCommands(
                onWritePane = pane == DantotsuComposerPane.Write,
                draftText = draft.text,
                photo = photo,
                style = photoStyle,
                onStyleChange = { next ->
                    dispatch(DantotsuComposerAction.SetPhotoStyle(next.width, next.framing.name))
                },
                onRestyle = { url, next -> restyleAttachedPhoto(url, next) }
            )

            HorizontalDivider(color = AniSequelTheme.emphasis.divider)

            ComposerBottomBar(
                draft = draft,
                verdict = verdict,
                canSend = canSend,
                isBusy = isPosting || photo.isUploading,
                postError = postError,
                uploadNote = photo.note,
                isUploading = photo.isUploading,
                replyToName = replyTarget?.username,
                gifsOpen = pane == DantotsuComposerPane.Gifs,
                onEdit = { onDraftChange(draft.withDraftEdit(it).clippedToCommentLimit()) },
                onInsertBlock = { block ->
                    onDraftChange(draft.insertBlock(block).clippedToCommentLimit())
                },
                onAskKind = { pendingInsert = it },
                onPickFromDevice = photo.launch,
                onToggleGifs = {
                    dispatch(DantotsuComposerAction.ToggleGifs)
                },
                submitLabel = composerSubmitLabel(
                    editing = editingTarget != null,
                    replying = replyTarget != null
                ),
                busyLabel = composerBusyLabel(editing = editingTarget != null),
                maxLength = DantotsuCommentLimits.MAX_COMMENT_LENGTH,
                counterLabel = composerCounter(draft.text),
                minLength = 1,
                tagPrefix = "dantotsu_comment",
                onSubmit = {
                    // The button is disabled while busy and while blank; this
                    // guard keeps a queued tap from reaching the host between
                    // recompositions.
                    if (gate == DantotsuSubmitGate.Ready) onSubmit()
                }
            )
        }
    }

    InsertMarkupHost(
        kind = pendingInsert,
        draft = draft,
        onDismiss = { pendingInsert = null },
        onEdit = { onDraftChange(draft.withDraftEdit(it).clippedToCommentLimit()) }
    )
}

private fun framingOf(name: String): MediaAttachment.EmbedFraming =
    MediaAttachment.EmbedFraming.entries.firstOrNull { it.name == name }
        ?: MediaAttachment.EmbedFraming.Plain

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
    dismissSheet: () -> Unit
) {
    var seenSignal by remember { mutableIntStateOf(postSuccessSignal) }
    LaunchedEffect(postSuccessSignal) {
        if (postSuccessSignal != seenSignal) {
            seenSignal = postSuccessSignal
            dismissSheet()
        }
    }
}

@Composable
private fun ComposerSheetHeader(
    title: String,
    pane: DantotsuComposerPane,
    onTogglePreview: () -> Unit,
    onDismiss: () -> Unit
) {
    val previewing = pane == DantotsuComposerPane.Preview
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = onDismiss) {
            Text("Cancel")
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
        )
        OutlinedButton(
            onClick = onTogglePreview,
            shape = ExpressiveShapes.pill,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Icon(
                imageVector = if (previewing) {
                    AppVectorIcons.EditEntry
                } else {
                    AppVectorIcons.Visibility
                },
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (previewing) "Write" else "Preview")
        }
    }
}

@Composable
private fun ComposerContextBanner(
    replyTarget: DantotsuComment?,
    editingTarget: DantotsuComment?,
    isManga: Boolean,
    composerTag: Int?,
    autoTag: Int?,
    onEditTag: () -> Unit
) {
    if (replyTarget != null) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = ExpressiveShapes.pill,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Replying to ${replyTarget.username.ifBlank { "comment #${replyTarget.id}" }}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
        return
    }
    if (editingTarget != null) return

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

@Composable
private fun ComposerBodyPane(
    pane: DantotsuComposerPane,
    draft: TextFieldValue,
    isPosting: Boolean,
    focusRequester: FocusRequester,
    gifStore: GifSearchStore,
    gifProvider: GifProvider,
    gifStyle: EmbedStyle,
    onGifStyleChange: (EmbedStyle) -> Unit,
    onDraftChange: (TextFieldValue) -> Unit,
    onSelectGif: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        when (pane) {
            DantotsuComposerPane.Gifs -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    AttachmentEmbedRows(
                        style = gifStyle,
                        onStyleChange = onGifStyleChange,
                        caption = "Insert this GIF",
                        tagPrefix = "dantotsu_gif_embed"
                    )
                    GifBrowser(store = gifStore, provider = gifProvider, onUse = onSelectGif)
                }
            }
            DantotsuComposerPane.Preview -> {
                ComposerPreviewPane(text = draft.text)
            }
            DantotsuComposerPane.Write -> {
                ComposerWritePane(
                    draft = draft,
                    enabled = !isPosting,
                    focusRequester = focusRequester,
                    onDraftChange = onDraftChange
                )
            }
        }
    }
}

/**
 * The big writing box: a framed surface and a bare multiline field.
 *
 * `BasicTextField` rather than `OutlinedTextField` because the outlined/filled
 * Material field draws its own underline and label slot, and the sheet already
 * owns the frame. The field reads `TextFieldValue` so formatting actions can
 * restore the caret after wrapping a selection.
 */
@Composable
private fun ComposerWritePane(
    draft: TextFieldValue,
    enabled: Boolean,
    focusRequester: FocusRequester,
    onDraftChange: (TextFieldValue) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = ExpressiveShapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        BasicTextField(
            value = draft,
            onValueChange = onDraftChange,
            enabled = enabled,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .focusRequester(focusRequester),
            decorationBox = { innerField ->
                Box(modifier = Modifier.fillMaxSize()) {
                    if (draft.text.isEmpty()) {
                        Text(
                            text = "Share your thoughts... " +
                                "(English only; wrap spoilers in ~!text!~)",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    innerField()
                }
            }
        )
    }
}

@Composable
private fun ComposerPreviewPane(text: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        if (text.isBlank()) {
            Text(
                text = "Nothing to preview yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            NovaMarkdownWithCovers(markdown = text)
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

private fun TextFieldValue.clippedToCommentLimit(): TextFieldValue {
    val clipped = DantotsuCommentLimits.clip(text)
    val start = selection.start.coerceIn(0, clipped.length)
    val end = selection.end.coerceIn(0, clipped.length)
    return copy(text = clipped, selection = TextRange(start, end))
}

private fun TextFieldValue.insertBlock(snippet: String): TextFieldValue {
    val pos = selection.max.coerceIn(0, text.length)
    val prefix = if (pos > 0 && text[pos - 1] != '\n') "\n" else ""
    val next = text.substring(0, pos) + prefix + snippet + text.substring(pos)
    val cursor = pos + prefix.length + snippet.length
    return TextFieldValue(next, TextRange(cursor, cursor)).clippedToCommentLimit()
}
