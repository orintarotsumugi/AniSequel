package com.anisequel.ui.screens.profile

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
import com.anisequel.ui.components.expressive.ExpressiveShapes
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
 * The Wrap-Up export sheet: preview the selected recap, then render it as a
 * PNG and hand it to the gallery or the system share chooser.
 *
 * The preview is the real bitmap the renderer produces, scaled down to fit the
 * sheet - not a second Compose mock that can disagree with the file. It renders
 * off the main thread and is recycled when the card changes or the sheet closes.
 * Saving and sharing still render their own copy so a recycled preview can never
 * be handed to MediaStore or the share chooser.
 *
 * Errors stay in the sheet instead of being a toast that has already
 * disappeared, and the column scrolls so the preview cannot push the action
 * buttons off a short screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WrapUpExportSheet(
    card: WrapUpShareCard,
    baseName: String,
    onDismiss: () -> Unit,
    onResult: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberFullHeightSheetState()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var options by rememberSaveable(stateSaver = WrapUpExportOptionsSaver) {
        mutableStateOf(WrapUpExportOptions())
    }
    // A dismissal requested while rendering is parked until the render ends;
    // success closes the sheet and failure re-shows it so the message is read.
    var closeAfterRender by remember { mutableStateOf(false) }
    val dismissSheet = rememberSheetDismissal(sheetState) {
        if (!busy) onDismiss() else closeAfterRender = true
    }
    // Keep callbacks and the card current without recreating the session: the
    // session holds the in-flight guard, and rebuilding it mid-render dropped
    // that guard (letting a second tap start a second render) while the first
    // coroutine still delivered the old card.
    val currentOnResult by rememberUpdatedState(onResult)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentCard by rememberUpdatedState(card)
    val currentBaseName by rememberUpdatedState(baseName)
    val currentOptions by rememberUpdatedState(options)
    val session = remember(context, scope) {
        WrapUpExportSession(
            context = context,
            scope = scope,
            onBusy = { busy = it },
            onError = { error = it },
            onSuccess = { message ->
                currentOnResult(message)
                if (closeAfterRender) currentOnDismiss() else dismissSheet()
            },
            onFailure = {
                if (closeAfterRender) {
                    closeAfterRender = false
                    // A swipe during the render already hid the sheet; bring it
                    // back so the failure message is actually read.
                    scope.launch { runCatching { sheetState.show() } }
                }
            }
        )
    }
    val preview = rememberWrapUpPreview(card, options)

    ModalBottomSheet(
        onDismissRequest = dismissSheet,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                // The rendered preview makes the sheet taller than a short screen;
                // without this the action buttons sat below the sheet's clipped edge.
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
                .testTag("wrapup_export_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = wrapUpIconShape(1),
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
                        text = "Export Wrap-Up",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${WRAP_UP_SHARE_WIDTH} × ${WRAP_UP_SHARE_HEIGHT} px · PNG",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Surface(
                shape = ExpressiveShapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = wrapUpIconShape(2),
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
                            text = "${card.username} · ${card.periodTitle}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = "Choose a background template and exactly which sections " +
                            "to include. The preview matches the full-size 1080 × 1920 PNG, " +
                            "drawn fresh with no covers or network needed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            WrapUpExportPreview(state = preview)
            WrapUpExportControls(
                options = options,
                onOptionsChange = { options = it }
            )
            if (busy) {
                Surface(
                    shape = ExpressiveShapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressiveLoadingIndicator(modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Rendering your Wrap-Up…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            error?.let { message ->
                Surface(
                    shape = ExpressiveShapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wrapup_export_error")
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
            ExpressivePrimaryButton(
                text = "Save to gallery",
                icon = AppVectorIcons.Download,
                loading = busy,
                onClick = { session.save(currentCard, currentBaseName, currentOptions) },
                modifier = Modifier.fillMaxWidth(),
                testTag = "wrapup_save_button"
            )
            OutlinedButton(
                onClick = { session.share(currentCard, currentBaseName, currentOptions) },
                enabled = !busy,
                shape = ExpressiveShapes.pill,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("wrapup_share_button")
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

private sealed interface WrapUpPreviewState {
    data object Loading : WrapUpPreviewState
    data class Ready(val bitmap: Bitmap) : WrapUpPreviewState
    data object Failed : WrapUpPreviewState
}

/**
 * Owns the preview bitmap independently of the export session.
 *
 * The preview is large (1080x1920 ARGB), so it must be recycled exactly once
 * when the card changes or the sheet leaves composition. A holder per card lets
 * the disposing effect own that release while the render coroutine checks
 * [disposed] before publishing a late bitmap.
 */
private class WrapUpPreviewHolder {
    var bitmap: Bitmap? = null
    var disposed: Boolean = false

    fun release() {
        disposed = true
        bitmap?.let { if (!it.isRecycled) it.recycle() }
        bitmap = null
    }
}

@Composable
private fun rememberWrapUpPreview(
    card: WrapUpShareCard,
    options: WrapUpExportOptions
): WrapUpPreviewState {
    val holder = remember(card, options) { WrapUpPreviewHolder() }
    DisposableEffect(holder) {
        onDispose { holder.release() }
    }
    val state by produceState<WrapUpPreviewState>(
        initialValue = WrapUpPreviewState.Loading,
        key1 = card,
        key2 = options,
        key3 = holder
    ) {
        if (holder.disposed) return@produceState
        value = WrapUpPreviewState.Loading
        val rendered = try {
            renderWrapUpBitmap(card, options)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Throwable) {
            null
        }
        when {
            rendered == null -> value = WrapUpPreviewState.Failed
            holder.disposed -> if (!rendered.isRecycled) rendered.recycle()
            else -> {
                holder.bitmap?.let { if (!it.isRecycled) it.recycle() }
                holder.bitmap = rendered
                value = WrapUpPreviewState.Ready(rendered)
            }
        }
    }
    return state
}

@Composable
private fun WrapUpExportPreview(
    state: WrapUpPreviewState,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(260.dp)
            .clip(ExpressiveShapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .testTag("wrapup_export_preview_box"),
        contentAlignment = Alignment.Center
    ) {
        when (state) {
            WrapUpPreviewState.Loading -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveLoadingIndicator(modifier = Modifier.size(36.dp))
                Text(
                    text = "Rendering preview…",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            WrapUpPreviewState.Failed -> Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = AppVectorIcons.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = "Preview unavailable",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "You can still try Save or Share; the full-size render may " +
                        "succeed when the device has free memory.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            is WrapUpPreviewState.Ready -> {
                val image = remember(state.bitmap) { state.bitmap.asImageBitmap() }
                Image(
                    bitmap = image,
                    contentDescription = "Preview of the exported Wrap-Up image",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(WRAP_UP_SHARE_WIDTH.toFloat() / WRAP_UP_SHARE_HEIGHT.toFloat())
                        .clip(ExpressiveShapes.large)
                        .testTag("wrapup_export_preview")
                )
            }
        }
    }
}

private enum class WrapUpExportAction(val success: String, val failure: String) {
    SAVE(
        success = "Saved to Pictures/AniSequel",
        failure = "The Wrap-Up could not be saved to your gallery."
    ),
    SHARE(
        success = "The Wrap-Up is ready to share.",
        failure = "No app on this device accepted the image."
    )
}

private class WrapUpExportSession(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onBusy: (Boolean) -> Unit,
    private val onError: (String?) -> Unit,
    private val onSuccess: (String) -> Unit,
    private val onFailure: () -> Unit
) {
    private var inFlight = false

    fun save(
        card: WrapUpShareCard,
        baseName: String,
        options: WrapUpExportOptions
    ) = start(WrapUpExportAction.SAVE, card, baseName, options)

    fun share(
        card: WrapUpShareCard,
        baseName: String,
        options: WrapUpExportOptions
    ) = start(WrapUpExportAction.SHARE, card, baseName, options)

    private fun start(
        action: WrapUpExportAction,
        card: WrapUpShareCard,
        baseName: String,
        options: WrapUpExportOptions
    ) {
        if (inFlight) return
        inFlight = true
        onBusy(true)
        onError(null)
        scope.launch {
            var bitmap: Bitmap? = null
            var successMessage: String? = null
            var failureMessage: String? = null
            var failed = false
            try {
                bitmap = renderWrapUpBitmap(card, options)
                val delivered = try {
                    when (action) {
                        WrapUpExportAction.SAVE -> withContext(Dispatchers.IO) {
                            saveExportImage(context, bitmap, baseName)
                        }
                        WrapUpExportAction.SHARE -> withContext(Dispatchers.IO) {
                            shareExportImage(context, bitmap, baseName, "Share Wrap-Up")
                        }
                    }
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Throwable) {
                    false
                }
                if (delivered) {
                    successMessage = action.success
                } else {
                    failureMessage = action.failure
                    failed = true
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                failureMessage = "The Wrap-Up image could not be rendered. Close other apps and try again."
                failed = true
            } finally {
                bitmap?.let { if (!it.isRecycled) it.recycle() }
                inFlight = false
                onBusy(false)
                val message = successMessage
                if (message != null) {
                    onSuccess(message)
                } else if (failed) {
                    failureMessage?.let(onError)
                    onFailure()
                }
            }
        }
    }
}
