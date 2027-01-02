/*
 * The Wrap-Up export sheet: preview the selected recap, then render it as a
 * PNG and hand it to the gallery or the system share chooser.
 *
 * The swipeable template stage, page dots, Reset header action, Copy link
 * action and caption-plus-link share text are adapted from AniSync
 * (https://github.com/Marco-9456/AniSync) by Marco-9456 / Mohammed.Aldakhil
 * (https://github.com/Marco-9456), licensed under the GNU General Public
 * License v3.0. Upstream references:
 * presentation/share/studio/ShareStudioScreen.kt. AniSequel keeps its own
 * offline bitmap renderer, so each page describes its template with the
 * palette while the settled page shows the real rendered bitmap, and save/share
 * still render their own copy instead of capturing a Compose layer. See
 * THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.ui.screens.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.rememberStateColor
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.rememberSheetDismissal
import com.anisequel.ui.export.saveExportImage
import com.anisequel.ui.export.shareExportImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.absoluteValue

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
    val covers = rememberWrapUpCoverBitmaps(card, options)
    val preview = rememberWrapUpPreview(card, options, covers)
    val templates = WrapUpExportTemplate.entries
    val pagerState = rememberPagerState(
        initialPage = options.template.ordinal
    ) { templates.size }
    // The pager settles on a template before the options change; the controls
    // below can also select one, which scrolls the pager back into agreement.
    // Reading settledPage through snapshotFlow keeps the sheet out of
    // composition during a drag - keying a LaunchedEffect on isScrollInProgress
    // recomposed the whole sheet every time a fling started or stopped.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val pageTemplate = templates.getOrNull(page)
                if (pageTemplate != null && pageTemplate != options.template) {
                    options = options.copy(template = pageTemplate)
                }
            }
    }
    LaunchedEffect(options.template) {
        val target = options.template.ordinal
        if (pagerState.currentPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }

    fun copyProfileLink() {
        val link = card.link ?: return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("AniList profile", link))
        Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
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
                // The rendered preview makes the sheet taller than a short screen;
                // without this the action buttons sat below the sheet's clipped edge.
                .verticalScroll(rememberScrollState())
                // Keep the caption field and action buttons above the keyboard;
                // the sheet's own insets do not react to the IME.
                .imePadding()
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
                        text = "${options.outputPixelLabel} · PNG",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                TextButton(
                    onClick = { options = WrapUpExportOptions() },
                    enabled = !busy,
                    modifier = Modifier.testTag("wrapup_reset_button")
                ) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            Surface(
                shape = ExpressiveShapes.largeIncreased,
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
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                    Text(
                        text = "Pick a template, format, resolution, colours, section " +
                            "order and row covers. Swipe the preview to switch templates; " +
                            "the exported ${options.outputPixelLabel} PNG pulls only the " +
                            "real AniList covers the enabled sections will draw.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Surface(
                shape = ExpressiveShapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Live preview",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${options.template.label} · ${options.format.label} · " +
                                    "${options.resolution.label} output",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${options.template.ordinal + 1}/${templates.size}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(ExpressiveShapes.pill)
                                .background(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wrapup_template_pager")
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(280.dp),
                            pageSpacing = 12.dp,
                            beyondViewportPageCount = 1,
                            key = { page -> templates[page].name }
                        ) { page ->
                            val template = templates[page]
                            val pageModifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val pageDistance = pagerState.currentPage - page
                                    val offset = (pageDistance +
                                        pagerState.currentPageOffsetFraction)
                                        .absoluteValue.coerceIn(0f, 1f)
                                    val scale = 1f - offset * 0.06f
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = 1f - offset * 0.35f
                                }
                            if (template == options.template) {
                                WrapUpExportPreview(
                                    state = preview,
                                    options = options,
                                    modifier = pageModifier
                                )
                            } else {
                                WrapUpTemplatePlaceholder(
                                    template = template,
                                    tone = options.tone,
                                    accent = options.accent,
                                    format = options.format,
                                    modifier = pageModifier
                                )
                            }
                        }
                    }
                    WrapUpTemplateDots(
                        count = templates.size,
                        current = options.template.ordinal,
                        onSelect = { page ->
                            options = options.copy(template = templates[page])
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                    if (templates.size > 1) {
                        Text(
                            text = "Swipe or tap the dots to switch templates",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wrapup_template_swipe_hint")
                        )
                    }
                }
            }
            WrapUpExportControls(
                options = options,
                onOptionsChange = { options = it }
            )
            if (busy) {
                Surface(
                    shape = ExpressiveShapes.large,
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
                    shape = ExpressiveShapes.large,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { copyProfileLink() },
                    enabled = !busy && card.link != null,
                    shape = ExpressiveShapes.full,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("wrapup_copy_link_button")
                ) {
                    Icon(
                        imageVector = AppVectorIcons.CopyLink,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Copy link", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { session.share(currentCard, currentBaseName, currentOptions) },
                    enabled = !busy,
                    shape = ExpressiveShapes.full,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("wrapup_share_button")
                ) {
                    Icon(
                        imageVector = AppVectorIcons.ActivitySend,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Share", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun WrapUpTemplateDots(
    count: Int,
    current: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (count < 2) return
    Row(
        modifier = modifier.testTag("wrapup_template_dots"),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { index ->
            val isCurrent = index == current
            val width by animateDpAsState(
                targetValue = if (isCurrent) 22.dp else 8.dp,
                animationSpec = ExpressiveMotion.FastSpatialDp,
                label = "wrapup_dot_width_$index"
            )
            val color = rememberStateColor(
                active = isCurrent,
                whenInactive = MaterialTheme.colorScheme.outlineVariant,
                whenActive = MaterialTheme.colorScheme.primary,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "wrapup_dot_color_$index"
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(ExpressiveShapes.full)
                    .clickable(role = Role.Tab) { onSelect(index) }
                    .semantics {
                        this.selected = isCurrent
                        contentDescription = "Template ${index + 1}"
                    }
                    .testTag("wrapup_template_dot_$index"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = width, height = 8.dp)
                        .clip(ExpressiveShapes.full)
                        .background(color)
                )
            }
        }
    }
}

/**
 * The neighbouring pager pages while a swipe is in flight. They carry the
 * template's palette and format silhouette instead of a second 1080px bitmap,
 * so four pages cannot multiply the preview's memory cost by four.
 */
@Composable
private fun WrapUpTemplatePlaceholder(
    template: WrapUpExportTemplate,
    tone: WrapUpExportTone,
    accent: WrapUpExportAccent,
    format: WrapUpExportFormat,
    modifier: Modifier = Modifier
) {
    val palette = template.paletteFor(tone, accent)
    Box(
        modifier = modifier
            .clip(ExpressiveShapes.largeIncreased)
            .background(
                Brush.linearGradient(
                    listOf(palette.backgroundTop, palette.backgroundBottom)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp)
                .size(54.dp)
                .clip(wrapUpIconShape(template.ordinal))
                .background(palette.accent.copy(alpha = 0.22f))
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
                .size(34.dp)
                .clip(ExpressiveShapes.full)
                .background(palette.accentWarm.copy(alpha = 0.20f))
        )
        Column(
            modifier = Modifier
                .padding(18.dp)
                .clip(ExpressiveShapes.large)
                .background(palette.surface.copy(alpha = 0.88f))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = template.label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = palette.onSurface
            )
            Text(
                text = format.label,
                style = MaterialTheme.typography.labelMedium,
                color = palette.muted
            )
            Text(
                text = "Swipe to preview",
                style = MaterialTheme.typography.labelSmall,
                color = palette.muted
            )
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
 * The preview is large (1080px wide ARGB), so it must be recycled exactly once
 * when the card changes or the sheet leaves composition. A holder per card lets
 * the disposing effect own that release while the render coroutine checks
 * [disposed] before publishing a late bitmap. It is keyed by the card rather
 * than the options so dragging the dim slider keeps the previous bitmap visible
 * until the next render lands instead of flashing a spinner on every tick.
 */
private class WrapUpPreviewHolder {
    var bitmap: Bitmap? = null
    var disposed: Boolean = false
    private val retired = mutableListOf<Bitmap>()

    /** Marks [previous] for recycling after the next frame has drawn its replacement. */
    fun retire(previous: Bitmap?) {
        if (previous != null && previous !== bitmap && !previous.isRecycled) {
            retired += previous
        }
    }

    fun recycleRetired() {
        retired.forEach { if (!it.isRecycled) it.recycle() }
        retired.clear()
    }

    fun release() {
        disposed = true
        bitmap?.let { if (!it.isRecycled) it.recycle() }
        bitmap = null
        recycleRetired()
    }
}

@Composable
private fun rememberWrapUpPreview(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    covers: Map<String, Bitmap>
): WrapUpPreviewState {
    val holder = remember(card) { WrapUpPreviewHolder() }
    DisposableEffect(holder) {
        onDispose { holder.release() }
    }
    var state by remember(card) {
        val existing = holder.bitmap
        mutableStateOf(
            if (existing != null && !existing.isRecycled) {
                WrapUpPreviewState.Ready(existing)
            } else {
                WrapUpPreviewState.Loading
            }
        )
    }
    // Keep the interactive preview at Full HD even when Save/Share is set to
    // 4K: a 2160px draft re-rendered on every tap costs four times the pixels
    // for a thumbnail that is displayed at a fraction of that width.
    val previewOptions = remember(options) {
        options.copy(resolution = WrapUpExportResolution.FULL_HD)
    }
    LaunchedEffect(card, previewOptions, covers, holder) {
        if (holder.disposed) return@LaunchedEffect
        if (holder.bitmap == null) state = WrapUpPreviewState.Loading
        val rendered = try {
            withContext(Dispatchers.Default) {
                renderWrapUpBitmap(card, previewOptions, covers)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Throwable) {
            null
        }
        when {
            holder.disposed -> rendered?.let { if (!it.isRecycled) it.recycle() }
            rendered == null -> {
                val previous = holder.bitmap
                holder.bitmap = null
                state = WrapUpPreviewState.Failed
                holder.retire(previous)
                // Give Compose one frame to drop the old Image before recycling
                // it: recycling inside the same state write could leave the
                // still-composed bitmap recycled for one draw pass.
                withFrameNanos { }
                holder.recycleRetired()
            }
            else -> {
                val previous = holder.bitmap
                holder.bitmap = rendered
                state = WrapUpPreviewState.Ready(rendered)
                holder.retire(previous)
                withFrameNanos { }
                holder.recycleRetired()
            }
        }
    }
    return state
}

@Composable
private fun WrapUpExportPreview(
    state: WrapUpPreviewState,
    options: WrapUpExportOptions,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(ExpressiveShapes.largeIncreased)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .testTag("wrapup_export_preview_box"),
        contentAlignment = Alignment.Center
    ) {
        // The transition key is the state kind, not the bitmap instance: a
        // Ready -> Ready update swaps the bitmap immediately, so an exiting
        // fade can never try to draw a bitmap the producer already recycled.
        val previewKey = when (state) {
            WrapUpPreviewState.Loading -> 0
            is WrapUpPreviewState.Ready -> 1
            WrapUpPreviewState.Failed -> 2
        }
        AnimatedContent(
            targetState = previewKey,
            transitionSpec = {
                fadeIn(animationSpec = ExpressiveMotion.FastEffects) togetherWith
                    fadeOut(animationSpec = ExpressiveMotion.FastEffects)
            },
            label = "wrapup_export_preview_state"
        ) { current ->
            when (current) {
                0 -> Column(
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

                2 -> Column(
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

                else -> {
                    val ready = state as? WrapUpPreviewState.Ready
                    if (ready != null) {
                        val image = remember(ready.bitmap) { ready.bitmap.asImageBitmap() }
                        val ratio = ready.bitmap.width.toFloat() /
                            ready.bitmap.height.coerceAtLeast(1).toFloat()
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val availableWidth = maxWidth
                            val availableHeight = maxHeight
                            val shownWidth = minOf(availableWidth, availableHeight * ratio)
                            val shownHeight = shownWidth / ratio
                            Image(
                                bitmap = image,
                                contentDescription = "Preview of the exported Wrap-Up image",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(width = shownWidth, height = shownHeight)
                                    .clip(ExpressiveShapes.medium)
                                    .testTag("wrapup_export_preview")
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The share message mirrors AniSync's studio: the trimmed caption and the
 * profile link separated by a blank line, dropped entirely when both are empty
 * so an image-only share does not carry an empty text extra.
 */
internal fun buildWrapUpShareText(caption: String, link: String?): String? =
    listOfNotNull(
        caption.trim().ifBlank { null },
        link?.trim()?.takeIf { it.isNotEmpty() }
    ).joinToString("\n\n").ifBlank { null }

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
            var covers: Map<String, Bitmap> = emptyMap()
            var successMessage: String? = null
            var failureMessage: String? = null
            var failed = false
            try {
                covers = loadWrapUpCoverBitmaps(context, card, options)
                bitmap = renderWrapUpBitmap(card, options, covers)
                val delivered = try {
                    when (action) {
                        WrapUpExportAction.SAVE -> withContext(Dispatchers.IO) {
                            saveExportImage(context, bitmap, baseName)
                        }
                        WrapUpExportAction.SHARE -> withContext(Dispatchers.IO) {
                            shareExportImage(
                                context = context,
                                bitmap = bitmap,
                                baseName = baseName,
                                chooserTitle = "Share Wrap-Up",
                                text = buildWrapUpShareText(options.caption, card.link)
                            )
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
                covers.values.forEach { if (!it.isRecycled) it.recycle() }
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
