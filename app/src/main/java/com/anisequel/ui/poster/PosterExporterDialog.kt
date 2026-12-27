/*
 * The poster studio dialog. Its top-bar Reset design action with an Undo
 * snackbar is adapted from AniSync
 * (https://github.com/Marco-9456/AniSync) by Marco-9456 / Mohammed.Aldakhil
 * (https://github.com/Marco-9456), licensed under the GNU General Public
 * License v3.0. Upstream reference:
 * presentation/share/studio/ShareStudioScreen.kt. Everything else is
 * AniSequel's own poster layout and state wiring. See
 * THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.ui.poster

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.displayName
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.posterUrl
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.ui.poster.render.PosterArtwork
import com.anisequel.ui.poster.render.PosterComposition
import com.anisequel.ui.poster.render.takingArtwork
import com.anisequel.ui.poster.render.PosterPlanner
import com.anisequel.ui.poster.render.drawPoster
import com.anisequel.ui.poster.render.posterPalette
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
import com.anisequel.ui.theme.CoverColors
import kotlinx.coroutines.launch
import kotlin.math.min
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.WavyIndeterminateProgressBar

/**
 * The poster studio, opened over the Nova page that already has the data.
 *
 * ## Why this is a dialog rather than a route
 *
 * The exporter needs the exact [MediaNode] the page is drawing, including the
 * artwork the reader's poster-source preference chose. Routing to a separate
 * screen would mean either re-fetching that node or threading it through the
 * navigation graph, and the page already owns it. A dialog opened from the page
 * keeps the subject, its loading state and the back stack exactly where they were.
 *
 * ## Why the preview is not a screenshot of the layout
 *
 * The preview draws the same `drawPoster` function as the export, into a canvas
 * fitted to the phone. The export draws it again into a bitmap at the requested
 * size. Capturing the preview would bake in the phone's scale, its available
 * width and whatever the reader was scrolling, and would produce the one thing a
 * poster cannot be: a picture of a screen.
 */
@Composable
internal fun PosterExporterDialog(
    media: MediaNode,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val factory = remember(context) { PosterExporterViewModel.Factory(context) }
    val viewModel: PosterExporterViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()

    val coverUrl = cardPosterUrl(media) ?: media.posterUrl
    val accent = (CoverColors.color(coverUrl) ?: CoverColors.color(media.posterUrl))?.toArgb()
    // Keyed on the whole node, not just its key. The detail response can land
    // under an already-open dialog and fill in the synopsis, genres, score or
    // crew without changing the id or the artwork, and keyed on the id alone the
    // poster kept drawing the thinner node it opened with until it was reopened.
    LaunchedEffect(media, coverUrl, accent) {
        viewModel.prepare(media, coverUrl, media.bannerImage, accent)
    }

    val preparedContent = state.content?.takeIf {
        state.media?.namespaceKey == media.namespaceKey
    }
    val artworkState = rememberPosterArtwork(
        coverUrl = preparedContent?.coverUrl ?: coverUrl,
        bannerUrl = preparedContent?.bannerUrl ?: media.bannerImage
    )
    val readiness = PosterReadiness.of(state, media, artworkState)
    val composition = state.composition
    val outputSize = state.design.outputSize()
    val baseName = "${media.displayName}-poster"

    // Keyed on the title: unkeyed saveable panel state restored the previous
    // title's open export/templates panels when this dialog next composed at
    // the same slot for a different media - the sheet arrived already open on
    // a poster nobody had opened it for.
    var showControls by rememberSaveable(media.namespaceKey) { mutableStateOf(true) }
    var showExport by rememberSaveable(media.namespaceKey) { mutableStateOf(false) }
    var showTemplates by rememberSaveable(media.namespaceKey) { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // Design captured for the Undo action while the reset snackbar is showing.
    // Non-null also blocks a second reset tap from stacking undo snackbars.
    var pendingResetDesign by remember { mutableStateOf<PosterDesign?>(null) }
    // The active template marker is cleared by updateDesign/resetDesign, so an
    // Undo that only restored the design would leave the highlighted saved
    // template row disagreeing with the poster on screen.
    var pendingResetTemplateId by remember { mutableStateOf<String?>(null) }

    // The notice is cleared only once its snackbar has gone, so a second tap
    // during the four seconds the first is on screen replaces the text of the
    // one being read - which is the same "last action wins" reading the controls
    // themselves have.
    val notice = state.notice
    LaunchedEffect(notice?.id) {
        if (notice != null) {
            try {
                snackbarHostState.showSnackbar(notice.text)
            } finally {
                // Consumed however the showing ends - including the dialog
                // closing mid-snackbar, which used to leave the notice
                // pending and replay it stale on the next open. Safe on the
                // replacement path too: `consumeNotice` only clears the
                // notice whose id it is given.
                viewModel.consumeNotice(notice.id)
            }
        }
    }

    fun close() {
        viewModel.flush()
        onDismiss()
    }

    fun resetDesignWithUndo() {
        if (pendingResetDesign != null) return
        val previous = viewModel.state.value.design
        val previousTemplateId = viewModel.state.value.activeTemplateId
        pendingResetDesign = previous
        pendingResetTemplateId = previousTemplateId
        viewModel.resetDesign()
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = "Poster design reset.",
                actionLabel = "Undo"
            )
            val previousTemplateId = pendingResetTemplateId
            pendingResetDesign = null
            pendingResetTemplateId = null
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.restoreDesign(previous)
                viewModel.restoreActiveTemplate(previousTemplateId)
            }
        }
    }

    Dialog(
        onDismissRequest = { close() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("poster_exporter"),
            color = MaterialTheme.colorScheme.surfaceContainerLowest
        ) {
            // The panel is docked rather than stacked: an open controls panel is
            // up to half the window tall, and inside a `Column` it was the *last*
            // child, so it either stretched the preview to nothing or - on a short
            // window - simply ran past the bottom edge with its own scroll area off
            // screen. The reader could open the controls and then not reach the
            // bottom of them. Here the preview takes what is left, the status line
            // and toggle sit above the panel, and the snackbar floats over both.
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                // Read here, not at the use site: inside the `AnimatedVisibility`
                // lambda the `BoxWithConstraints` scope is not the implicit receiver,
                // and `maxHeight` refuses to resolve through an outer one.
                //
                // The navigation-bar inset belongs to the dialog, taken once here:
                // the panel used to take it out of its own height, which covered the
                // panel-open state and left the minimized one bare - with the
                // controls hidden, the status line and its Customize toggle sat at
                // the very bottom of this edge-to-edge dialog, under a 3-button
                // navigation bar (48dp of system buttons, against a gesture pill's
                // sliver), where they could neither be read nor tapped. The spacer
                // at the column's foot now owns the inset for both states, and the
                // panel's budget is net of it - plus the fixed chrome and the
                // preview's floor - so on a short window (split screen, a
                // minimized window) the column's children cannot add up past the
                // height there is: that sum overflowing was the panel's bottom,
                // scroll area and all, carried off the bottom of the screen.
                val bottomInset =
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val usableHeight = maxHeight - bottomInset
                // The preview's floor, as a share of what is usable rather than a
                // fixed 160dp: on a short window a fixed floor is a promise the
                // column cannot keep alongside the panel, and keeping it pushed
                // the panel's foot off the screen. A share degrades gracefully -
                // the poster gets smaller as the window does, and nothing leaves.
                // The panel's content never drops below one row of controls.
                // The preview floor has to give way for that minimum: the
                // coerced budget alone could not be honoured on a short
                // window (landscape, split screen), and the column repaid the
                // difference by clipping its top bar off the window instead
                // of shrinking the poster. With the floor capped as below,
                // chrome + floor + tab bar + minimum always fit the usable
                // height, so the budget's own floor can never overflow it.
                val panelMinimumContent = 48.dp
                val previewFloor = minOf(
                    PREVIEW_MIN_HEIGHT,
                    usableHeight * PREVIEW_FLOOR_SHARE,
                    (usableHeight - POSTER_CHROME_HEIGHT - PANEL_TAB_BAR_HEIGHT - panelMinimumContent)
                        .coerceAtLeast(0.dp)
                )
                val panelBudget = minOf(
                    usableHeight * PANEL_HEIGHT_SHARE - PANEL_TAB_BAR_HEIGHT,
                    usableHeight - previewFloor - POSTER_CHROME_HEIGHT - PANEL_TAB_BAR_HEIGHT
                ).coerceAtLeast(panelMinimumContent)
                Column(modifier = Modifier.fillMaxSize()) {
                    PosterTopBar(
                        title = media.displayName,
                        hasTemplates = state.templates.isNotEmpty(),
                        exportEnabled = readiness.canExport,
                        onClose = { close() },
                        onReset = { resetDesignWithUndo() },
                        onTemplates = { showTemplates = true },
                        onExport = { showExport = true }
                    )
                    // One line tall with or without it. The bar used to be the item
                    // itself, so the preview was 4dp shorter while the design loaded
                    // and the whole poster jumped when the answer landed - at the
                    // same moment the artwork finished decoding.
                    PosterLoadLine(active = readiness.isPreparing)
                    PosterPreview(
                        composition = composition?.takingArtwork(readiness.artwork)
                            .takeIf { readiness.canPreview },
                        accent = accent,
                        loading = readiness.isWaiting,
                        loadingLabel = readiness.loadingLabel,
                        outputSize = outputSize,
                        // A floor, so an open panel on a short window cannot squeeze
                        // the poster to a strip and leave the reader judging their
                        // design against a sliver. Past it, the preview scrolls out
                        // of the remaining space rather than shrinking further.
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = previewFloor)
                            .fillMaxWidth()
                    )
                    PosterStatusLine(
                        outputSize = outputSize,
                        resolution = state.design.export.label,
                        status = readiness.statusLabel,
                        tone = readiness.statusTone,
                        trailing = {
                            ControlsToggle(
                                expanded = showControls,
                                onClick = { showControls = !showControls }
                            )
                        }
                    )
                    AnimatedVisibility(
                        visible = showControls,
                        // `FastSpatialSize` is the token for `expandVertically`:
                        // it takes an `IntSize`, and the panel opening under the
                        // preview is the same reveal as the hidden-sequels
                        // section collapsing.
                        enter = expandVertically(
                            animationSpec = ExpressiveMotion.FastSpatialSize,
                            expandFrom = Alignment.Bottom
                        ),
                        exit = shrinkVertically(
                            animationSpec = ExpressiveMotion.FastSpatialSize,
                            shrinkTowards = Alignment.Bottom
                        )
                    ) {
                        // Bounded by the dialog's own height, not by half the
                        // window: a dialog that already spent its top bar, preview
                        // and status line on this screen does not have a window's
                        // half to give away. `weight` is not available inside an
                        // `AnimatedVisibility` - it measures its child unconstrained
                        // - so this is a cap the panel's scroll area respects.
                        PosterControlsPanel(
                            state = state,
                            viewModel = viewModel,
                            contentMaxHeight = panelBudget
                        )
                    }
                    // The navigation bar's strip, owned here so it is below the
                    // panel when the panel is open and below the status line when
                    // it is minimized - one inset, both states, never doubled by
                    // the panel adding its own again.
                    Spacer(modifier = Modifier.height(bottomInset))
                }
                // Above the parked panel, whatever is showing. The panel is a
                // sibling drawn first, so a docked snackbar would otherwise land on
                // top of the very controls the notice is usually about.
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        // Overloaded by scope: the two-axis `padding` needs a Row,
                        // a Column or a BoxWithConstraints parent to resolve.
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            bottom = if (showControls) SNACKBAR_OVER_PANEL else 16.dp
                        )
                )
            }
        }
    }

    if (showTemplates) {
        PosterTemplateLibrary(
            state = state,
            viewModel = viewModel,
            onDismiss = { showTemplates = false }
        )
    }
    // `composition != null` is restated rather than left to `canExport`: a property's
    // check does not smart-cast the local, and the sheet takes a non-null composition.
    if (showExport && readiness.canExport && composition != null) {
        PosterExportSheet(
            composition = composition.takingArtwork(readiness.artwork),
            outputSize = outputSize,
            baseName = baseName,
            onDismiss = { showExport = false },
            // The sheet closes first and the confirmation follows it. Waiting for
            // the snackbar to finish before closing did the opposite of what it
            // was written for: the snackbar is behind the sheet's scrim, so the
            // sheet sat motionless for four seconds with the reader's "Saved to
            // Pictures/AniSequel" hidden underneath it, and Save was usable again
            // the whole time - a second tap wrote the same poster twice.
            onResult = { message ->
                showExport = false
                scope.launch { snackbarHostState.showSnackbar(message) }
            }
        )
    }
}

/**
 * What the dialog can currently show, in one place.
 *
 * The composable used to work all of this out inline - six derived booleans, each
 * one a comparison of the loaded media's namespace or the artwork's sealed state -
 * which made the drawing code between them hard to read and made every new status a
 * change in the middle of the layout. They are also the same three questions asked
 * four times: is the *media* loaded, is the *artwork* loaded, and can either be
 * exported yet.
 *
 * Two of the waits are deliberately named apart: the design loads from DataStore in
 * a few milliseconds and the artwork comes off the network, and one label for both
 * made a slow picture look like a slow screen.
 */
private data class PosterReadiness(
    val isPrepared: Boolean,
    val isArtworkReady: Boolean,
    val artwork: PosterArtwork,
    val isPreparing: Boolean,
    val isDesignLoading: Boolean,
    val artworkPending: Boolean,
    val artworkMissing: Boolean
) {
    /** The preview may draw only once both the media and the picture are in. */
    val canPreview: Boolean get() = isPrepared && isArtworkReady

    /**
     * Exporting needs the design, the picture and nothing still loading.
     *
     * `isDesignLoading` is `state.loading`, which `isPreparing` already folds in -
     * kept separate here because export was gated on it directly before this was
     * extracted, and dropping the term would let an export start against a design
     * still being read out of DataStore.
     */
    val canExport: Boolean get() = canPreview && !isDesignLoading

    val isWaiting: Boolean get() = isPreparing || artworkPending

    val loadingLabel: String get() = if (isPreparing) {
        "Preparing the poster…"
    } else {
        "Loading artwork…"
    }

    val statusLabel: String get() = when {
        isPreparing -> "Preparing"
        artworkPending -> "Loading artwork"
        artworkMissing -> "No artwork"
        else -> "Ready"
    }

    val statusTone: PosterStatusTone get() = when {
        isWaiting -> PosterStatusTone.WAITING
        artworkMissing -> PosterStatusTone.MISSING
        else -> PosterStatusTone.READY
    }

    companion object {
        fun of(
            state: PosterExporterUiState,
            media: MediaNode,
            artworkState: PosterArtworkState
        ): PosterReadiness {
            // The namespace key, not the id: the detail response can land under an
            // already-open dialog carrying the same title with more fields, and the
            // poster should draw the fuller node rather than the one it opened with.
            val prepared = state.media?.namespaceKey == media.namespaceKey
            val artworkReady = artworkState is PosterArtworkState.Ready
            val artwork = (artworkState as? PosterArtworkState.Ready)?.artwork ?: PosterArtwork()
            return PosterReadiness(
                isPrepared = prepared,
                isArtworkReady = artworkReady,
                artwork = artwork,
                isPreparing = !prepared || state.loading,
                isDesignLoading = state.loading,
                artworkPending = artworkState is PosterArtworkState.Loading,
                // Not "loading" and empty: those are the same picture seen twice.
                artworkMissing = artworkState !is PosterArtworkState.Loading &&
                    artwork.cover == null && artwork.banner == null
            )
        }
    }
}

/**
 * The width the preview is drawn at, in design units, before it is fitted to the
 * phone.
 *
 * Independent of the export resolution on purpose: `PosterFrame.unit` is this
 * divided by 1080, so it is also what every font size and margin is measured
 * against. A 4K export therefore draws the same composition at 3.55 units a pixel
 * rather than a tighter one, and the preview never pays for the file's size.
 */
private const val PREVIEW_UNIT_WIDTH = 1080f

/**
 * How far a notice clears the docked panel, in dp.
 *
 * The panel's own height is its tab content's, which is measured inside the
 * composable; this is the ceiling that content is capped at (half a window, at
 * most 390dp) minus room for the tab row. A notice floating over the *tabs* is
 * readable, one floating over the text field it is describing is not.
 */
private val SNACKBAR_OVER_PANEL = 120.dp

/** The shortest the preview may get while the panel is open, in dp.
 *
 * Raised from 160dp: at that floor an open panel left a portrait poster about
 * 130dp wide on a phone - a thumbnail the reader could not judge a design on,
 * which was the standing complaint about the expanded studio. The poster is
 * the thing being designed; the panel scrolls, so the panel gives way first.
 */
private val PREVIEW_MIN_HEIGHT = 220.dp

/**
 * The preview floor as a share of the usable height, for windows too short to
 * honour [PREVIEW_MIN_HEIGHT] alongside the panel (see the budget arithmetic).
 */
private const val PREVIEW_FLOOR_SHARE = 0.30f

/**
 * The fixed chrome the panel budget nets out, in dp: the top bar (a 48dp row under
 * the status inset, ~86dp all-in), the 4dp load line and the status line with its
 * 48dp toggle (~52dp). Rounded up, because underestimating it is what puts the
 * panel's foot off a short screen; overestimating only trims the panel's scroll
 * area on windows tall enough for the share cap to bind instead.
 */
private val POSTER_CHROME_HEIGHT = 150.dp

/** The panel's tab row, divider included - the part of the panel above its scroll area. */
private val PANEL_TAB_BAR_HEIGHT = 64.dp

/**
 * The most of the usable height the whole panel (tab row included) may take.
 *
 * One of the two caps on the panel budget in the dialog body; the other is what
 * the column has left after the preview's floor and the fixed chrome, and on a
 * short screen that second cap is the one that binds - which is the point: the
 * panel can never be taller than the room there is.
 */
private const val PANEL_HEIGHT_SHARE = 0.46f

@Composable
private fun PosterTopBar(
    title: String,
    hasTemplates: Boolean,
    exportEnabled: Boolean,
    onClose: () -> Unit,
    onReset: () -> Unit,
    onTemplates: () -> Unit,
    onExport: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(bottomStart = ExpressiveShapes.ExtraLargeCorner, bottomEnd = ExpressiveShapes.ExtraLargeCorner),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = AppVectorIcons.Close,
                    contentDescription = "Close the poster studio"
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Poster studio",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // A long title runs off both edges of a box that only clipped it: an
                    // unbounded `maxLines = 1` leaves the start off-screen on a centred
                    // measurement, so half a title was simply cut in silence. One line,
                    // on the start, with the ellipsis the app uses everywhere else.
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onReset,
                modifier = Modifier.testTag("poster_reset_design")
            ) {
                Icon(
                    imageVector = AppVectorIcons.Restore,
                    contentDescription = "Reset design"
                )
            }
            IconButton(onClick = onTemplates) {
                Icon(
                    imageVector = AppVectorIcons.Library,
                    contentDescription = if (hasTemplates) {
                        "Saved templates"
                    } else {
                        "Saved templates, none yet"
                    }
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            ExpressivePrimaryButton(
                text = "Export",
                icon = AppVectorIcons.Export,
                onClick = onExport,
                enabled = exportEnabled,
                modifier = Modifier.height(42.dp),
                testTag = "poster_open_export"
            )
        }
    }
}

@Composable
private fun PosterPreview(
    composition: PosterComposition?,
    accent: Int?,
    loading: Boolean,
    loadingLabel: String,
    outputSize: com.anisequel.domain.poster.PosterOutputSize,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val palette = posterPalette(composition?.design?.theme ?: com.anisequel.domain.poster.PosterTheme.MINIMAL, accent)
    val aspect = outputSize.width.toFloat() / outputSize.height.toFloat()
    // The preview is drawn in the plan's own units and scaled to the phone, so the
    // export resolution only decides how many pixels the file has. Feeding the
    // file's width in here laid every string out a second time at 33 MP while the
    // reader dragged the 4K chip.
    val logicalWidth = PREVIEW_UNIT_WIDTH
    val logicalHeight = PREVIEW_UNIT_WIDTH / aspect
    // Planned once per composition, not once per frame: dragging a slider that does
    // not change a string should not re-wrap the story sixty times a second.
    val plan = remember(composition, logicalHeight) {
        composition?.let { PosterPlanner(it).plan(logicalWidth, logicalHeight) }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(ExpressiveShapes.ExtraLargeCorner),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val availableWidth = with(density) { maxWidth.toPx() }
            val availableHeight = with(density) { maxHeight.toPx() }
            val scale = min(availableWidth / logicalWidth, availableHeight / logicalHeight)
                .coerceAtLeast(0.01f)
            val width = with(density) { (logicalWidth * scale).toDp() }
            val height = with(density) { (logicalHeight * scale).toDp() }

            Box(
                modifier = Modifier
                    .size(width, height)
                    .shadow(18.dp, RoundedCornerShape(ExpressiveShapes.SmallCorner))
                    .background(palette.paper, RoundedCornerShape(ExpressiveShapes.SmallCorner))
                    .semantics {
                        contentDescription = listOfNotNull(
                            composition?.content?.title?.let { "Poster preview for $it" },
                            composition?.design?.layout?.let { "layout ${it.name.lowercase()}" }
                        ).joinToString(", ").ifBlank { "Poster preview" }
                    }
                    .testTag("poster_preview")
            ) {
                val current = plan
                if (current != null) {
                    // `drawPoster` scales the plan to this canvas itself, in one
                    // transform, so the preview cannot scale the type a second time
                    // the way a transform here plus scaled paints in the renderer did.
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawPoster(current)
                    }
                }
                // Faded rather than switched: the poster underneath is already drawn
                // when this is only the artwork arriving, so a hard cut showed the same
                // picture twice in one frame.
                AnimatedVisibility(
                    visible = loading,
                    enter = fadeIn(animationSpec = ExpressiveMotion.FastEffects),
                    exit = fadeOut(animationSpec = ExpressiveMotion.FastEffects)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(palette.paper.copy(alpha = 0.86f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // The gated M3 indicator, not `CircularProgressIndicator`:
                            // the plain one keeps morphing behind a stopped Activity and
                            // ignores the app's Instant motion setting.
                            ExpressiveLoadingIndicator(
                                color = palette.accent,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = loadingLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.inkMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * How a waiting state is told apart at a glance.
 *
 * Colour is the second signal, never the only one - the words are there and the
 * reader can read them - so this stays usable with a monochrome theme.
 */
private enum class PosterStatusTone { READY, WAITING, MISSING }

/**
 * The progress line, held at one height whether or not it is showing.
 *
 * The bar used to *be* the item: 4dp of layout that appeared with the design read
 * and went away when it finished, so the preview below it moved twice in the first
 * hundred milliseconds - once when the data landed, once when the artwork did.
 * A reserved line means the poster does not move while it is being prepared.
 *
 * The reserved height is 12dp now, matching the wavy indicator's own minimum.
 * It was 4dp from the old flat `LinearProgressIndicator`: a fixed 4dp box
 * squeezed the wavy line into a flat ribbon and clipped its crests, which made
 * the loading bar look broken in the poster studio.
 */
@Composable
private fun PosterLoadLine(active: Boolean) {
    Box(modifier = Modifier.fillMaxWidth().height(12.dp)) {
        AnimatedVisibility(
            visible = active,
            enter = fadeIn(animationSpec = ExpressiveMotion.FastEffects),
            exit = fadeOut(animationSpec = ExpressiveMotion.FastEffects)
        ) {
            WavyIndeterminateProgressBar(modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * What the poster is: its size, and whether everything it needs has arrived.
 *
 * The size used to live on the controls toggle row, which meant it was in one place
 * with the panel open and another with it closed - and, with everything hidden, in
 * neither. It is a property of the poster, so it sits under the poster with the
 * state of its two waits.
 *
 * The toggle rides along in [trailing] rather than on a row of its own. It used to
 * be a "Customize" button in the corner that appeared only while the panel was
 * closed and a "Hide controls" row - inside the panel - while it was open, so the
 * one control that changes the layout moved, changed its name and lost its
 * position under the reader's thumb. One always-visible toggle on this line keeps
 * it where they last left it.
 */
@Composable
private fun PosterStatusLine(
    outputSize: com.anisequel.domain.poster.PosterOutputSize,
    resolution: String,
    status: String,
    tone: PosterStatusTone,
    trailing: @Composable () -> Unit = {}
) {
    val dot = when (tone) {
        PosterStatusTone.READY -> MaterialTheme.colorScheme.primary
        PosterStatusTone.WAITING -> MaterialTheme.colorScheme.onSurfaceVariant
        PosterStatusTone.MISSING -> MaterialTheme.colorScheme.error
    }
    Surface(
        shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${outputSize.width} × ${outputSize.height} px · $resolution · PNG",
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            trailing()
            Surface(
                shape = ExpressiveShapes.full,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(dot, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    // Crossfaded rather than replaced: the three states differ by a
                    // word or two, and swapping the string changed the chip's width in
                    // one frame and nudged the whole row.
                    AnimatedContent(
                        targetState = status,
                        transitionSpec = {
                            fadeIn(animationSpec = ExpressiveMotion.FastEffects) togetherWith
                                fadeOut(animationSpec = ExpressiveMotion.FastEffects) using null
                        },
                        label = "poster_status_label"
                    ) { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/**
 * The one control that shows and hides the panel, and never moves.
 *
 * It used to be two different widgets in two different places, and the closed one
 * was a `TextButton` in a row that only existed while the panel did not - so
 * hiding the controls moved the way to bring them back. It is one `TextButton`
 * on the status line in both states, sized to its label, with the 48dp touch
 * height kept explicitly.
 *
 * It was an `IconButton` after that, and that clipped it: an icon button's
 * content box is a 48dp square, and "Customize" with its chevron is nearly twice
 * that wide, so the row overflowed the button and the word itself was cut off -
 * in the state where it is the only way back to the controls.
 */
@Composable
private fun ControlsToggle(expanded: Boolean, onClick: () -> Unit) {
    val rotation: State<Float> = animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = ExpressiveMotion.FastSpatial,
        label = "poster_controls_chevron"
    )
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 8.dp)
    ) {
        Text(
            text = if (expanded) "Hide" else "Customize",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(2.dp))
        Icon(
            imageVector = AppVectorIcons.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { rotationZ = rotation.value }
        )
    }
}