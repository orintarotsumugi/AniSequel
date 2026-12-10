package com.anisequel.ui.poster

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.domain.poster.PosterOutputSize
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.rememberSheetDismissal
import com.anisequel.ui.export.saveExportImage
import com.anisequel.ui.export.shareExportImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    model: PosterRenderModel,
    artwork: PosterArtwork,
    outputSize: PosterOutputSize,
    baseName: String,
    onDismiss: () -> Unit,
    onResult: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val result = rememberUpdatedState(onResult)
    val sheetState = rememberFullHeightSheetState()
    val session = remember(model, artwork, outputSize, baseName) {
        PosterExportSession(
            context = context,
            scope = scope,
            model = model,
            artwork = artwork,
            outputSize = outputSize,
            baseName = baseName
        ) { message ->
            // Hide first, then report. The host unmounts the sheet on the
            // result (`showExport = false`), so reporting straight away made
            // the sheet vanish in one frame under its own scrim - the swipe
            // path slides down and this one blinked. `hide()` on a sheet the
            // swipe already hid is the same settlement `rememberSheetDismissal`
            // makes, CancellationException included.
            scope.launch {
                try {
                    if (sheetState.currentValue != SheetValue.Hidden) {
                        sheetState.hide()
                    }
                } catch (_: CancellationException) {
                    // Disposed mid-hide; the result still has to land.
                }
                result.value(message)
            }
        }
    }
    // The swipe arrives here already hidden, so the helper skips its own hide
    // and only reports; the busy guard rides along so a render in flight
    // cannot be dismissed out from under its own progress line.
    val dismissSheet = rememberSheetDismissal(sheetState) {
        if (!session.busy) onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = dismissSheet,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
                .testTag("poster_export_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Export poster",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${outputSize.width} × ${outputSize.height} px · PNG · one image",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "${model.design.theme.label} · ${model.design.layout.label} · " +
                    "${model.design.preset.label} · ${model.design.export.label}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // No "reduced to stay inside the memory budget" line: nothing is
            // reduced any more. The long side is capped at 3840 for every shape, so
            // the biggest file this sheet can write is 14.7 MP and `outputSize`
            // returns exactly the size stated above it.
            Text(
                text = "The file is rendered at this resolution, not captured from the " +
                    "preview. Artwork that has not loaded yet is left out rather than " +
                    "replaced by a placeholder.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (session.busy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = "Rendering your poster…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            session.error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            ExpressivePrimaryButton(
                text = "Save to gallery",
                icon = AppVectorIcons.Download,
                loading = session.busy,
                onClick = { session.save() },
                modifier = Modifier.fillMaxWidth(),
                testTag = "poster_save_button"
            )
            OutlinedButton(
                onClick = { session.share() },
                enabled = !session.busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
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
    private val model: PosterRenderModel,
    private val artwork: PosterArtwork,
    private val outputSize: PosterOutputSize,
    private val baseName: String,
    private val onResult: (String) -> Unit
) {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun save() = start(PosterExportAction.SAVE)

    fun share() = start(PosterExportAction.SHARE)

    private fun start(action: PosterExportAction) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            val bitmap = try {
                renderPosterBitmap(context, model, artwork, outputSize)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                busy = false
                error = "The poster could not be rendered. Try a smaller size or close " +
                    "other apps and try again."
                return@launch
            }
            val delivered = try {
                when (action) {
                    PosterExportAction.SAVE -> withContext(Dispatchers.IO) {
                        saveExportImage(context, bitmap, baseName)
                    }
                    PosterExportAction.SHARE -> withContext(Dispatchers.IO) {
                        shareExportImage(context, bitmap, baseName, "Share poster")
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
            }
        }
    }
}