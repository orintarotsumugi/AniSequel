package com.anisequel.ui.screens.profile

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
 * The Wrap-Up export sheet: render the selected recap as a PNG and hand it to
 * the gallery or the system share chooser.
 *
 * The sheet shows what is about to be written (username, period, size) so the
 * reader knows the image carries their name before it leaves the app. Errors
 * stay in the sheet instead of being a toast that has already disappeared.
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
    // A dismissal requested while rendering is parked until the render ends;
    // success closes the sheet and failure re-shows it so the message is read.
    var closeAfterRender by remember { mutableStateOf(false) }
    val dismissSheet = rememberSheetDismissal(sheetState) {
        if (!busy) onDismiss() else closeAfterRender = true
    }
    val session = remember(card, baseName, context, scope) {
        WrapUpExportSession(
            context = context,
            scope = scope,
            card = card,
            baseName = baseName,
            onBusy = { busy = it },
            onError = { error = it },
            onSuccess = { message ->
                onResult(message)
                if (closeAfterRender) onDismiss() else dismissSheet()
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
                .testTag("wrapup_export_sheet"),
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
                shape = RoundedCornerShape(20.dp),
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
                            text = "${card.username} · ${card.periodTitle}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = "A fixed dark card with your name, the selected period's " +
                            "totals, top titles, genres and list status. Drawn fresh at full " +
                            "size, with no covers or network needed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (busy) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = "Rendering your Wrap-Up…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            error?.let { message ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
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
                onClick = { session.save() },
                modifier = Modifier.fillMaxWidth(),
                testTag = "wrapup_save_button"
            )
            OutlinedButton(
                onClick = { session.share() },
                enabled = !busy,
                shape = RoundedCornerShape(percent = 50),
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
    private val card: WrapUpShareCard,
    private val baseName: String,
    private val onBusy: (Boolean) -> Unit,
    private val onError: (String?) -> Unit,
    private val onSuccess: (String) -> Unit,
    private val onFailure: () -> Unit
) {
    private var inFlight = false

    fun save() = start(WrapUpExportAction.SAVE)

    fun share() = start(WrapUpExportAction.SHARE)

    private fun start(action: WrapUpExportAction) {
        if (inFlight) return
        inFlight = true
        onBusy(true)
        onError(null)
        scope.launch {
            val bitmap = try {
                renderWrapUpBitmap(card)
            } catch (cancellation: CancellationException) {
                onBusy(false)
                inFlight = false
                throw cancellation
            } catch (_: Throwable) {
                inFlight = false
                onBusy(false)
                onError("The Wrap-Up image could not be rendered. Close other apps and try again.")
                onFailure()
                return@launch
            }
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
                bitmap.recycle()
                onBusy(false)
                inFlight = false
                throw cancellation
            } catch (_: Throwable) {
                false
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
            inFlight = false
            onBusy(false)
            if (delivered) {
                onSuccess(action.success)
            } else {
                onError(action.failure)
                onFailure()
            }
        }
    }
}
