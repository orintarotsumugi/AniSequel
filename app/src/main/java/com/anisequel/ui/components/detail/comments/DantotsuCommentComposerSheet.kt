package com.anisequel.ui.components.detail.comments

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.anisequel.domain.gif.GifProvider
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.novamarkdown.NovaMarkdownWithCovers
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.screens.profile.GifBrowser
import com.anisequel.ui.screens.profile.PhotoAttachment
import com.anisequel.ui.screens.profile.rememberPhotoAttachment
import com.anisequel.ui.theme.AniSequelTheme
import com.anisequel.ui.viewmodel.GifSearchStore

private const val PANE_WRITE = 0
private const val PANE_PREVIEW = 1
private const val PANE_GIFS = 2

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
    onDismiss: () -> Unit
) {
    val sheetState = rememberFullHeightSheetState()
    var pane by rememberSaveable { mutableIntStateOf(PANE_WRITE) }
    var showTagEditor by remember { mutableStateOf(false) }

    val (gifProvider, gifStore) = rememberComposerGifStore()
    val photo = rememberPhotoAttachment { url ->
        onDraftChange(draft.insertBlock("![image]($url)"))
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(pane) {
        if (pane != PANE_WRITE) return@LaunchedEffect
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
                .fillMaxHeight(0.86f)
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
        ) {
            ComposerSheetHeader(
                title = composerTitle(replyTarget, editingTarget),
                pane = pane,
                isPosting = isPosting,
                onTogglePreview = { pane = if (pane == PANE_PREVIEW) PANE_WRITE else PANE_PREVIEW },
                onDismiss = onDismiss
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
                onDraftChange = { onDraftChange(it.clippedToCommentLimit()) },
                onSelectGif = { url ->
                    onDraftChange(draft.insertBlock("![gif]($url)"))
                    pane = PANE_WRITE
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )

            ComposerStatusNotes(postError = postError, uploadNote = photo.note)

            HorizontalDivider(color = AniSequelTheme.emphasis.divider)

            ComposerToolbarFooter(
                draft = draft,
                pane = pane,
                photo = photo,
                isPosting = isPosting,
                submitLabel = composerSubmitLabel(photo.isUploading, isPosting, replyTarget, editingTarget),
                onWrap = { prefix, suffix, placeholder ->
                    onDraftChange(draft.wrapSelection(prefix, suffix, placeholder))
                },
                onQuote = { onDraftChange(draft.insertBlock("> ")) },
                onToggleGifs = { pane = if (pane == PANE_GIFS) PANE_WRITE else PANE_GIFS },
                onSubmit = onSubmit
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

@Composable
private fun ComposerSheetHeader(
    title: String,
    pane: Int,
    isPosting: Boolean,
    onTogglePreview: () -> Unit,
    onDismiss: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = onDismiss, enabled = !isPosting) {
            Text("Cancel")
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        FilterChip(
            selected = pane == PANE_PREVIEW,
            onClick = onTogglePreview,
            label = { Text(if (pane == PANE_PREVIEW) "Write" else "Preview") }
        )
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
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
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
    pane: Int,
    draft: TextFieldValue,
    isPosting: Boolean,
    focusRequester: FocusRequester,
    gifStore: GifSearchStore,
    gifProvider: GifProvider,
    onDraftChange: (TextFieldValue) -> Unit,
    onSelectGif: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        when (pane) {
            PANE_GIFS -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    GifBrowser(store = gifStore, provider = gifProvider, onUse = onSelectGif)
                }
            }
            PANE_PREVIEW -> {
                ComposerPreviewPane(text = draft.text)
            }
            else -> {
                OutlinedTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    placeholder = {
                        Text("Share your thoughts... (English only; wrap spoilers in ||text||)")
                    },
                    enabled = !isPosting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .focusRequester(focusRequester)
                )
            }
        }
    }
}

@Composable
private fun ComposerPreviewPane(text: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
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

@Composable
private fun ComposerStatusNotes(
    postError: String?,
    uploadNote: String?
) {
    postError?.let { error ->
        Text(
            text = error,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
    }
    uploadNote?.let { note ->
        Text(
            text = note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun ComposerToolbarFooter(
    draft: TextFieldValue,
    pane: Int,
    photo: PhotoAttachment,
    isPosting: Boolean,
    submitLabel: String,
    onWrap: (prefix: String, suffix: String, placeholder: String) -> Unit,
    onQuote: () -> Unit,
    onToggleGifs: () -> Unit,
    onSubmit: () -> Unit
) {
    val canSend = DantotsuCommentLimits.check(draft.text) == DantotsuCommentLimits.Verdict.Valid &&
        !isPosting &&
        !photo.isUploading
    val atLimit = draft.text.length >= DantotsuCommentLimits.MAX_COMMENT_LENGTH

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            ComposerToolIcon(
                icon = AppVectorIcons.TextSpoiler,
                contentDescription = "Insert spoiler tag",
                onClick = { onWrap("||", "||", "spoiler") }
            )
            ComposerToolIcon(
                icon = AppVectorIcons.TextBold,
                contentDescription = "Bold",
                onClick = { onWrap("**", "**", "bold") }
            )
            ComposerToolIcon(
                icon = AppVectorIcons.TextItalic,
                contentDescription = "Italic",
                onClick = { onWrap("*", "*", "italic") }
            )
            ComposerToolIcon(
                icon = AppVectorIcons.TextQuote,
                contentDescription = "Quote",
                onClick = onQuote
            )
            ComposerToolIcon(
                icon = AppVectorIcons.AnimatedGif,
                contentDescription = "Insert GIF",
                active = pane == PANE_GIFS,
                onClick = onToggleGifs
            )
            ComposerToolIcon(
                icon = AppVectorIcons.PhotoUpload,
                contentDescription = "Upload photo",
                enabled = !photo.isUploading,
                onClick = photo.launch
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "${draft.text.length}/${DantotsuCommentLimits.MAX_COMMENT_LENGTH}",
            style = MaterialTheme.typography.labelMedium,
            color = if (atLimit) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
        Spacer(modifier = Modifier.width(10.dp))
        Button(onClick = onSubmit, enabled = canSend) {
            if (isPosting || photo.isUploading) {
                ExpressiveLoadingIndicator(
                    modifier = Modifier.size(16.dp),
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(submitLabel)
        }
    }
}

@Composable
private fun ComposerToolIcon(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(40.dp)
            .clip(ExpressiveShapes.small)
            .background(
                if (active) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerLow
            )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(20.dp)
        )
    }
}

private fun composerTitle(replyTarget: DantotsuComment?, editingTarget: DantotsuComment?): String = when {
    editingTarget != null -> "Edit Comment"
    replyTarget != null -> "Write a Reply"
    else -> "Write a Comment"
}

private fun composerSubmitLabel(
    isUploading: Boolean,
    isPosting: Boolean,
    replyTarget: DantotsuComment?,
    editingTarget: DantotsuComment?
): String = when {
    isUploading -> "Uploading..."
    isPosting -> "Sending..."
    editingTarget != null -> "Save"
    replyTarget != null -> "Reply"
    else -> "Post"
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

private fun TextFieldValue.wrapSelection(
    prefix: String,
    suffix: String,
    placeholder: String
): TextFieldValue {
    val selStart = selection.min.coerceIn(0, text.length)
    val selEnd = selection.max.coerceIn(0, text.length)
    val inner = if (selStart == selEnd) placeholder else text.substring(selStart, selEnd)
    val next = text.substring(0, selStart) + prefix + inner + suffix + text.substring(selEnd)
    val caretStart = selStart + prefix.length
    val caretEnd = caretStart + inner.length
    return TextFieldValue(next, TextRange(caretStart, caretEnd)).clippedToCommentLimit()
}

private fun TextFieldValue.insertBlock(snippet: String): TextFieldValue {
    val pos = selection.max.coerceIn(0, text.length)
    val prefix = if (pos > 0 && text[pos - 1] != '\n') "\n" else ""
    val next = text.substring(0, pos) + prefix + snippet + text.substring(pos)
    val cursor = pos + prefix.length + snippet.length
    return TextFieldValue(next, TextRange(cursor, cursor)).clippedToCommentLimit()
}
