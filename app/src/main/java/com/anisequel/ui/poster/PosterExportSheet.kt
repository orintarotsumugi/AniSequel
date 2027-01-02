/*
 * The poster export sheet. The live preview stage, optional 80-character
 * caption, Copy details action and caption-plus-details share text are adapted
 * from AniSync (https://github.com/Marco-9456/AniSync) by Marco-9456 /
 * Mohammed.Aldakhil (https://github.com/Marco-9456), licensed under the GNU
 * General Public License v3.0. Upstream references:
 * presentation/share/studio/ShareStudioScreen.kt and StudioPanels.kt.
 * AniSequel keeps its own short-lived offline renderer and bitmap delivery.
 * See THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.ui.poster

import com.anisequel.ui.poster.render.PosterComposition

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anisequel.domain.poster.PosterOutputSize
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.rememberSheetDismissal
import com.anisequel.ui.export.saveExportImage
import com.anisequel.ui.export.shareExportImage
import com.anisequel.ui.poster.render.PosterPlanner
import com.anisequel.ui.poster.render.drawPoster
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.WavyIndeterminateProgressBar

/**
 * The last step: render the real file and hand it to the gallery or the chooser.
 *
 * ## Why the buttons live in a sheet rather than on the top bar
 *
 * Export is the one action that leaves the app, and the reader should see the
 * size of what they are about to write before they write it. The sheet also has
 * the room to keep an error in place instead of replacing the poster with a toast
 * that has already gone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PosterExportSheet(
    composition: PosterComposition,
    outputSize: PosterOutputSize,
    baseName: String,
    onDismiss: () -> Unit,
    onResult: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val result = rememberUpdatedState(onResult)
    val sheetState = rememberFullHeightSheetState()
    var caption by rememberSaveable { mutableStateOf("") }
    var copied by rememberSaveable { mutableStateOf(false) }
    val shareText = posterShareText(
        title = composition.content.title,
        design = composition.design,
        outputSize = outputSize,
        caption = caption
    )
    // One dismissal funnel for every road out (see `dismissSheet` below):
    // a finished render parks its result and rides the same hide-then-report
    // the swipe path gets, instead of reporting straight away and vanishing
    // in one frame under its own scrim. Two funnels on one sheet state could
    // both call `hide()` in the same frame as a close tap raced a success -
    // whichever coroutine won the mutator mutex cancelled the other, whose
    // catch-all then reported anyway: double dispatch on one exit.
    var pendingResult by remember { mutableStateOf<String?>(null) }
    // A dismissal attempted while a render is in flight cannot be honoured -
    // and cannot be refused either: a swipe has already hidden the sheet by
    // the time `onDismissRequest` fires, guard or no guard. The old guard
    // swallowed the callback and left the sheet composed-but-hidden forever:
    // on failure its error sat in an invisible sheet, and reopening Export
    // set a boolean that was already true, so the sheet could never come
    // back. The attempt is parked instead, and a failure re-shows the sheet
    // (see the session's onFailure) so the error is read where it belongs;
    // a success reports through `reportResult` and unmounts as before.
    var dismissBlocked by remember { mutableStateOf(false) }
    // The session is remembered below and captures `dismissSheet`, so the
    // funnel's callback reads the session through this holder (the tier
    // export sheet's pattern), kept current by the SideEffect under it.
    val sessionHolder = remember { mutableStateOf<PosterExportSession?>(null) }
    val dismissSheet = rememberSheetDismissal(sheetState) {
        val pending = pendingResult
        if (pending != null) {
            pendingResult = null
            result.value(pending)
        } else if (sessionHolder.value?.busy != true) {
            onDismiss()
        } else {
            dismissBlocked = true
        }
    }
    val session = remember(composition, outputSize, baseName) {
        PosterExportSession(
            context = context,
            scope = scope,
            composition = composition,
            outputSize = outputSize,
            baseName = baseName,
            onFailure = {
                if (dismissBlocked) {
                    dismissBlocked = false
                    scope.launch { runCatching { sheetState.show() } }
                }
            }
        ) { message ->
            pendingResult = message
            dismissSheet()
        }
    }
    SideEffect { sessionHolder.value = session }
    // The swipe arrives here already hidden, so the helper skips its own hide
    // and only reports through the same funnel (above).
    ModalBottomSheet(
        onDismissRequest = dismissSheet,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
                .testTag("poster_export_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = AppVectorIcons.Export,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Export poster",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${outputSize.width} × ${outputSize.height} px · PNG",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            PosterExportPreview(
                composition = composition,
                outputSize = outputSize
            )
            Surface(
                shape = RoundedCornerShape(ExpressiveShapes.LargeIncreasedCorner),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = AppVectorIcons.Info,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "${composition.design.theme.label} · " +
                                "${composition.design.layout.label} · " +
                                "${composition.design.shapeLabel} · " +
                                "${composition.design.export.label}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            // Wrap inside the card rather than against the edge.
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                    Text(
                        text = "Drawn at this size from the same plan as the preview, not " +
                            "captured from it, so the file is as sharp as the resolution says. " +
                            "Missing artwork uses the stand-in tile the preview showed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            OutlinedTextField(
                value = caption,
                onValueChange = {
                    caption = it.take(POSTER_CAPTION_LIMIT)
                    copied = false
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("poster_caption_field"),
                label = { Text("Caption (optional)") },
                placeholder = { Text("Add a short caption…") },
                supportingText = {
                    Text(
                        text = "${caption.length}/$POSTER_CAPTION_LIMIT",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.End
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(ExpressiveShapes.MediumCorner)
            )
            if (session.busy) {
                Surface(
                    shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WavyIndeterminateProgressBar(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = "Rendering your poster…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            session.error?.let { message ->
                Surface(
                    shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth().testTag("poster_export_error")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.Warning,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            OutlinedButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                        as? ClipboardManager
                    clipboard?.setPrimaryClip(
                        ClipData.newPlainText("Poster details", shareText.orEmpty())
                    )
                    copied = true
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                },
                enabled = shareText != null,
                shape = ExpressiveShapes.full,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("poster_copy_details_button")
            ) {
                Icon(
                    imageVector = if (copied) {
                        AppVectorIcons.CheckCircle
                    } else {
                        AppVectorIcons.CopyLink
                    },
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(if (copied) "Copied" else "Copy details")
            }
            ExpressivePrimaryButton(
                text = "Save to gallery",
                icon = AppVectorIcons.Download,
                loading = session.busy,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    session.save()
                },
                modifier = Modifier.fillMaxWidth(),
                testTag = "poster_save_button"
            )
            OutlinedButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    session.share(shareText)
                },
                enabled = !session.busy,
                shape = ExpressiveShapes.full,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("poster_share_button")
            ) {
                Icon(
                    imageVector = AppVectorIcons.ActivitySend,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text("Share")
            }
        }
    }
}

/** The height of the export sheet's live preview frame. */
private val EXPORT_PREVIEW_HEIGHT = 196.dp

/**
 * The real poster, drawn by the same planner and [drawPoster] as the export.
 *
 * It exists so the reader can check the look and orientation on the export
 * sheet itself before committing to a render, matching the Wrap-Up studio's
 * live preview stage without capturing a Compose layer.
 */
@Composable
private fun PosterExportPreview(
    composition: PosterComposition,
    outputSize: PosterOutputSize,
    modifier: Modifier = Modifier
) {
    val plan = remember(composition, outputSize) {
        PosterPlanner(composition).plan()
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(ExpressiveShapes.LargeIncreasedCorner),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(EXPORT_PREVIEW_HEIGHT)
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val fit = minOf(
                maxWidth.value / plan.size.width,
                maxHeight.value / plan.size.height
            ).coerceAtLeast(0.001f)
            val previewShape = RoundedCornerShape(ExpressiveShapes.SmallCorner)
            Canvas(
                modifier = Modifier
                    .size((plan.size.width * fit).dp, (plan.size.height * fit).dp)
                    .clip(previewShape)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, previewShape)
                    .semantics {
                        contentDescription = "Poster export preview for " +
                            composition.content.title
                    }
                    .testTag("poster_export_preview")
            ) {
                drawPoster(plan)
            }
        }
    }
}

private enum class PosterExportAction(
    val success: String,
    val failure: String
) {
    SAVE(
        success = "Saved to Pictures/AniSequel",
        failure = "The poster could not be saved to your gallery."
    ),
    SHARE(
        success = "The poster is ready to share.",
        failure = "No app on this device accepted the image."
    )
}

private class PosterExportSession(
    private val context: Context,
    private val scope: CoroutineScope,
    private val composition: PosterComposition,
    private val outputSize: PosterOutputSize,
    private val baseName: String,
    private val onFailure: () -> Unit = {},
    private val onResult: (String) -> Unit
) {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun save() = start(PosterExportAction.SAVE)

    fun share(text: String? = null) = start(PosterExportAction.SHARE, text)

    private fun start(action: PosterExportAction, shareText: String? = null) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            val bitmap = try {
                renderPosterBitmap(context, composition, outputSize)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                busy = false
                error = "The poster could not be rendered. Try a smaller size or close " +
                    "other apps and try again."
                onFailure()
                return@launch
            }
            val delivered = try {
                when (action) {
                    PosterExportAction.SAVE -> withContext(Dispatchers.IO) {
                        saveExportImage(context, bitmap, baseName)
                    }
                    PosterExportAction.SHARE -> withContext(Dispatchers.IO) {
                        shareExportImage(
                            context,
                            bitmap,
                            baseName,
                            "Share poster",
                            text = shareText
                        )
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                false
            } finally {
                bitmap.recycle()
            }
            busy = false
            if (delivered) {
                onResult(action.success)
            } else {
                error = action.failure
                onFailure()
            }
        }
    }
}
