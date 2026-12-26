package com.anisequel.ui.screens.tier

import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.anisequel.domain.tier.TierAssignment
import com.anisequel.domain.tier.TierCandidate
import com.anisequel.domain.tier.TierDefinition
import com.anisequel.domain.tier.TierDisplay
import com.anisequel.ui.export.saveExportImage
import com.anisequel.ui.export.saveExportText
import com.anisequel.ui.export.shareExportImage
import com.anisequel.ui.export.shareExportText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The export's delivery pipeline: render the board, then share it or save it,
 * and report which of those went wrong in the sheet's own words.
 *
 * Split out of `TierBoardExportSheet` because the sheet's job is the layout
 * and the choices, and this is a different reason to change: how a render
 * becomes a file on the device (or in a share sheet), and how its failures
 * are named. The sheet keeps only the session's construction line - the
 * dismissal funnel it is remembered on - and reads [TierExportSession]'s
 * busy/progress/error state.
 */

/** Everything the render step needs, in the shape the two actions share. */
internal data class TierExportRequest(
    val listName: String,
    val tiers: List<TierDefinition>,
    val assignment: TierAssignment,
    val candidates: List<TierCandidate>,
    val display: TierDisplay,
    val title: TierExportTitleOptions = TierExportTitleOptions(),
    val style: TierExportStyleOptions = TierExportStyleOptions()
)

/**
 * Which button was pressed, and the two outcomes it can produce.
 *
 * The pair is attached to the action rather than left to the caller, so Share and
 * Save cannot report each other's failure text - they are two lines in the same
 * pipeline and the difference is exactly this enum.
 */
private enum class TierExportAction(
    val success: TierExportOutcome,
    val failure: TierExportOutcome,
    val deliveryError: TierExportOutcome = failure
) {
    SHARE(TierExportOutcome.Shared, TierExportOutcome.ShareFailed, TierExportOutcome.ShareWriteFailed),
    SAVE(TierExportOutcome.Saved, TierExportOutcome.SaveFailed),
    SHARE_SVG(TierExportOutcome.Shared, TierExportOutcome.ShareSvgFailed, TierExportOutcome.ShareSvgWriteFailed),
    SAVE_SVG(TierExportOutcome.SavedSvg, TierExportOutcome.SaveSvgFailed)
}

private enum class TierExportOutcome(val message: String?) {
    Shared(null),
    Saved(null),
    SavedSvg(null),
    RenderFailed(
        "The image could not be rendered. Try again with fewer titles or a " +
            "stronger connection."
    ),
    ShareFailed("No app on this device accepted the image."),
    ShareWriteFailed("The image could not be shared."),
    SaveFailed("The image could not be saved to your gallery."),
    SvgRenderFailed(
        "The SVG could not be rendered. Try again with fewer titles."
    ),
    ShareSvgFailed("No app on this device accepted the SVG."),
    ShareSvgWriteFailed("The SVG could not be shared."),
    SaveSvgFailed("The SVG could not be saved to Download/AniSequel.")
}

/**
 * The sheet's in-flight state and the two side effects it can start.
 *
 * A plain class remembered by the sheet rather than two lambdas inside it: the
 * buttons used to carry a dozen lines each of render/share/report, and both
 * copies had to remember to clear `busy` on every exit - including the one where
 * the bitmap is null and the one where the share intent is refused. [start] has
 * that exit path once.
 */
internal class TierExportSession(
    private val context: Context,
    private val scope: CoroutineScope,
    private val request: TierExportRequest,
    private val onFailure: () -> Unit = {},
    initialError: String? = null,
    private val onDismiss: () -> Unit
) {
    var busy by mutableStateOf(false)
        private set

    /**
     * How much of the image has been rendered, 0..1.
     *
     * Only meaningful while [busy]: the renderer reports per batch of posters, and
     * the bar is drawn from this only while an export is running, so a stale
     * fraction from the last export cannot appear under an idle sheet.
     */
    var progress by mutableFloatStateOf(0f)
        private set

    /**
     * The last failure, kept when the sheet recreates this session for an
     * option edited during or after a failed export, so the message is not
     * silently cleared before the reader sees it.
     */
    var error by mutableStateOf<String?>(initialError)
        private set

    fun share(targetWidth: Int) = start(TierExportAction.SHARE, targetWidth)

    fun save(targetWidth: Int) = start(TierExportAction.SAVE, targetWidth)

    fun shareSvg() = start(TierExportAction.SHARE_SVG, 0)

    fun saveSvg() = start(TierExportAction.SAVE_SVG, 0)

    private fun start(action: TierExportAction, targetWidth: Int) {
        if (busy) return
        busy = true
        error = null
        progress = 0f
        scope.launch {
            val outcome = exportTierListImage(action, context, request, targetWidth) { value ->
                // The renderer runs on `Dispatchers.Default`; this state is read by
                // the sheet on the main thread. Hopping here rather than writing
                // Compose state from the drawing thread keeps the write and the
                // frame that shows it in the same order.
                withContext(Dispatchers.Main.immediate) { progress = value }
            }
            busy = false
            progress = 0f
            when (outcome) {
                TierExportOutcome.Shared -> onDismiss()
                TierExportOutcome.Saved -> {
                    Toast.makeText(
                        context,
                        "Saved to Pictures/AniSequel",
                        Toast.LENGTH_SHORT
                    ).show()
                    onDismiss()
                }
                TierExportOutcome.SavedSvg -> {
                    Toast.makeText(
                        context,
                        "Saved to Download/AniSequel",
                        Toast.LENGTH_SHORT
                    ).show()
                    onDismiss()
                }
                else -> {
                    error = outcome.message
                    onFailure()
                }
            }
        }
    }
}

/**
 * Renders the board and hands the bitmap to [action], clearing the bitmap on
 * every path - including the failure one, because a 16 MP bitmap held by a
 * finished export is the largest thing this screen allocates.
 *
 * [CancellationException] is rethrown: the sheet's scope cancels when it closes,
 * and swallowing that would leave a coroutine running after the UI is gone.
 */
private suspend fun exportTierListImage(
    action: TierExportAction,
    context: Context,
    request: TierExportRequest,
    targetWidth: Int,
    onProgress: suspend (Float) -> Unit
): TierExportOutcome {
    if (action == TierExportAction.SHARE_SVG || action == TierExportAction.SAVE_SVG) {
        return exportTierListSvg(action, context, request, onProgress)
    }
    val bitmap = renderTierListImageSafely(context, request, targetWidth, onProgress)
        ?: return TierExportOutcome.RenderFailed
    return try {
        val delivered = when (action) {
            TierExportAction.SHARE -> shareExportImage(context, bitmap, request.listName, "Share tier list")
            TierExportAction.SAVE -> saveExportImage(context, bitmap, request.listName)
            // Handled above; the branch exists so the `when` stays exhaustive
            // over the actions this function can still be called with.
            TierExportAction.SHARE_SVG, TierExportAction.SAVE_SVG -> false
        }
        if (delivered) action.success else action.failure
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: ActivityNotFoundException) {
        // Only a missing chooser is the device's answer; a cache write or
        // FileProvider failure is ours and must not blame the device.
        action.failure
    } catch (_: Exception) {
        action.deliveryError
    } finally {
        bitmap.recycle()
    }
}

/**
 * The SVG twin of the bitmap path below: render the document, hand it to the
 * share chooser or to Download, and report the outcome in the sheet's own words.
 *
 * The encoded text is the whole document - base64 posters included - so there is
 * no bitmap to recycle, only the string to let go of, which falling out of scope
 * does.
 */
private suspend fun exportTierListSvg(
    action: TierExportAction,
    context: Context,
    request: TierExportRequest,
    onProgress: suspend (Float) -> Unit
): TierExportOutcome {
    val text = renderTierListSvgSafely(context, request, onProgress)
        ?: return TierExportOutcome.SvgRenderFailed
    return try {
        val delivered = if (action == TierExportAction.SHARE_SVG) {
            shareExportText(
                context = context,
                text = text,
                baseName = request.listName,
                mimeType = TIER_EXPORT_SVG_MIME,
                extension = TIER_EXPORT_SVG_EXTENSION,
                chooserTitle = "Share tier list SVG"
            )
        } else {
            saveExportText(
                context = context,
                text = text,
                baseName = request.listName,
                mimeType = TIER_EXPORT_SVG_MIME,
                extension = TIER_EXPORT_SVG_EXTENSION
            )
        }
        if (delivered) action.success else action.failure
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: ActivityNotFoundException) {
        action.failure
    } catch (_: Exception) {
        action.deliveryError
    }
}

private const val TIER_EXPORT_SVG_MIME = "image/svg+xml"
private const val TIER_EXPORT_SVG_EXTENSION = "svg"

/**
 * Renders the SVG, turning every ordinary failure into "no document" for the sheet.
 *
 * `CancellationException` is rethrown for the same reason the image twin's is.
 */
private suspend fun renderTierListSvgSafely(
    context: Context,
    request: TierExportRequest,
    onProgress: suspend (Float) -> Unit
): String? = try {
    renderTierListSvg(
        context = context,
        listName = request.listName,
        tiers = request.tiers,
        assignment = request.assignment,
        candidates = request.candidates,
        display = request.display,
        titleOptions = request.title,
        style = request.style,
        onProgress = onProgress
    )
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (_: Throwable) {
    null
}

/**
 * Renders, turning every ordinary failure into "no image" for the sheet.
 *
 * `CancellationException` is rethrown: the sheet's scope cancels when it closes,
 * and swallowing that would leave a coroutine running after the UI is gone.
 */
private suspend fun renderTierListImageSafely(
    context: Context,
    request: TierExportRequest,
    targetWidth: Int,
    onProgress: suspend (Float) -> Unit
): Bitmap? = try {
    renderTierListImage(
        context = context,
        listName = request.listName,
        tiers = request.tiers,
        assignment = request.assignment,
        candidates = request.candidates,
        display = request.display,
        targetWidth = targetWidth,
        titleOptions = request.title,
        style = request.style,
        onProgress = onProgress
    )
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (_: Throwable) {
    null
}
