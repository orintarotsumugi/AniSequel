package com.anisequel.ui.screens.tier

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.domain.tier.TierAssignment
import com.anisequel.domain.tier.TierCandidate
import com.anisequel.domain.tier.TierDefinition
import com.anisequel.domain.tier.TIER_EXPORT_DEFAULT_BACKGROUND_STRENGTH
import com.anisequel.domain.tier.TierDisplay
import com.anisequel.domain.tier.TierExportBackgroundMode
import com.anisequel.domain.tier.TierExportBackgrounds
import com.anisequel.domain.tier.TierExportRowPreset
import com.anisequel.domain.tier.TierExportTheme
import com.anisequel.domain.tier.TierExportTone
import com.anisequel.domain.tier.withoutOrphans
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveContainedLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.rememberSheetDismissal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * "Export tier list": render the whole board, then share or save it.
 *
 * ## Why the whole board and not a screenshot
 *
 * The board is inside a scrolling column, so a screen capture is the viewport by
 * definition. [renderTierListImage] lays the *visible* assignment out at the
 * exporter's 1080-unit width instead, which fits eleven posters across and puts
 * every row in one file - a 300-title list is one image rather than forty
 * screenshots. The board's current zoom is deliberately not used: 35% is a
 * useful way to look at the board, not a useful resolution to export at.
 *
 * ## Failures are shown, not thrown
 *
 * A poster that 404s, a bitmap too large for the heap, or a device with no app
 * that accepts `image/png` are all ordinary outcomes here. The sheet renders and
 * reports the failure in place; the alternative is an export button that closes
 * the app on a bad connection.
 *
 * ## The work lives in [TierExportSession], not in the button
 *
 * Share and save are the same pipeline with a different last step, and both have
 * to survive a recomposition halfway through. Keeping that in one small object
 * rather than in two nearly identical `scope.launch` blocks inside the layout is
 * what leaves this composable with nothing in it but what the sheet looks like.
 *
 * ## The layout is cut into sections on purpose
 *
 * This composable used to contain every control, every branch and every action
 * of the sheet. CodeFactor's detekt pass measured the result as a complex method
 * (complexity 17 against a ceiling of 15) - and the measurement was right about
 * the cause: the choices were read in the same body that laid them out, so each
 * new option added another branch to the function that draws the sheet. The
 * intro, the name field, the preview and the actions are sections now, each
 * taking only the values it reads, and each section is a card so a long sheet
 * still reads as a small number of deliberate choices.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TierExportSheet(
    listName: String,
    tiers: List<TierDefinition>,
    assignment: TierAssignment,
    candidates: List<TierCandidate>,
    display: TierDisplay,
    /**
     * How many titles the board holds, before the filters.
     *
     * The sheet is handed the *visible* assignment, because that is what the
     * image would contain. That means an empty assignment has two causes - a list
     * nobody has ranked, and a filter hiding every ranked title - and only the
     * unfiltered count can tell them apart. Without it the sheet told somebody
     * with a full board to "rank at least one title".
     */
    ranked: Int,
    /**
     * How many titles the library holds, before the filters.
     *
     * A board whose placements are all missing from the *visible* candidates can
     * mean two different things, and they have different fixes: the library is
     * still loading (wait) or the ranked titles are gone from it (rank others).
     * An empty unfiltered library is the loading case; a full one is not.
     */
    librarySize: Int,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The heading is this export's own choice, not a stored board setting: what
    // reads well as a name under a poster on a phone is not what reads well at 4K
    // in a chat window. Saveable so a rotation mid-choice keeps it.
    var showTitle by rememberSaveable { mutableStateOf(true) }
    var titleSizeName by rememberSaveable {
        mutableStateOf(TierExportTitleSize.MEDIUM.name)
    }
    var titleFontName by rememberSaveable {
        mutableStateOf(TierExportTitleFont.SANS.name)
    }
    var titleInkName by rememberSaveable {
        mutableStateOf(TierExportTitleInk.AUTO.name)
    }
    var titleAlignName by rememberSaveable {
        mutableStateOf(TierExportTitleAlign.LEFT.name)
    }
    val titleOptions = TierExportTitleOptions(
        showTitle = showTitle,
        size = enumByName(titleSizeName, TierExportTitleSize.MEDIUM),
        font = enumByName(titleFontName, TierExportTitleFont.SANS),
        ink = enumByName(titleInkName, TierExportTitleInk.AUTO),
        align = enumByName(titleAlignName, TierExportTitleAlign.LEFT)
    )
    // The name written on this export, editable right here. It starts as the
    // list's own name and belongs to the export only: the heading the image
    // carries (and the file's name) follow it, the saved document does not -
    // renaming a list from a share sheet would be a surprise wearing a
    // convenience. A blank field falls back to the saved name rather than
    // exporting a nameless file; hiding the heading is the switch's job.
    var headingText by rememberSaveable { mutableStateOf(listName) }
    val exportName = headingText.ifBlank { listName }
    // The format and the dress are this export's choice, like the heading above:
    // saveable for a rotation mid-choice, never stored with the document, because
    // what reads well in a chat window today is not a standing preference.
    var formatName by rememberSaveable { mutableStateOf(TierExportFormat.PNG.name) }
    val format = enumByName(formatName, TierExportFormat.PNG)
    var themeName by rememberSaveable { mutableStateOf(TierExportTheme.ANISEQUEL_DARK.name) }
    var rowPresetName by rememberSaveable {
        mutableStateOf(TierExportRowPreset.YOURS.name)
    }
    // -1 is "the theme's own paper"; otherwise an index into
    // TierExportBackgrounds. A nullable long does not survive the saveable
    // saver, and an index does - and it cannot point at a colour the picker
    // no longer offers, because getOrNull makes a stale index read as "none".
    var backgroundIndex by rememberSaveable { mutableIntStateOf(-1) }
    var toneName by rememberSaveable { mutableStateOf(TierExportTone.ORIGINAL.name) }
    var backgroundModeName by rememberSaveable {
        mutableStateOf(TierExportBackgroundMode.SOLID.name)
    }
    var backgroundStrength by rememberSaveable {
        mutableFloatStateOf(TIER_EXPORT_DEFAULT_BACKGROUND_STRENGTH)
    }
    val style = TierExportStyleOptions(
        theme = enumByName(themeName, TierExportTheme.ANISEQUEL_DARK),
        backgroundArgb = TierExportBackgrounds.getOrNull(backgroundIndex),
        rowPreset = enumByName(rowPresetName, TierExportRowPreset.YOURS),
        tone = enumByName(toneName, TierExportTone.ORIGINAL),
        backgroundMode = enumByName(backgroundModeName, TierExportBackgroundMode.SOLID),
        backgroundStrength = backgroundStrength.coerceIn(0f, 1f)
    )
    val request = remember(exportName, tiers, assignment, candidates, display, titleOptions, style) {
        TierExportRequest(
            listName = exportName,
            tiers = tiers,
            assignment = assignment,
            candidates = candidates,
            display = display,
            title = titleOptions,
            style = style
        )
    }
    // The session's own dismissal (after a share or a save) leaves through the
    // sheet's exit: it used to report straight to the host, which unmounted the
    // sheet on that frame and cut it away the moment the reader came back from
    // the share sheet. The funnel is the remembered lambda `rememberSheetDismissal`
    // returns, which is stable for this sheet's lifetime - the session is
    // remembered on the request and captures it once, and the helper reads the
    // host's latest callback through its own updated state. See
    // `rememberSheetDismissal`.
    val sheetState = rememberFullHeightSheetState()
    // A dismissal attempted while an export is running parks instead of being
    // honoured or swallowed: a swipe has already hidden the sheet by the time
    // `onDismissRequest` fires, so the old `if (!busy)` guard left a composed-
    // but-hidden sheet whose failure error nobody could ever see again (the
    // host boolean was already true, so Export could not re-open it). On
    // failure the sheet re-shows itself with its error; on success the
    // session's own dismissal below reports and unmounts as before.
    var dismissBlocked by remember { mutableStateOf(false) }
    // The session is remembered below and captures `dismissSheet`, so the
    // dismissal callback cannot read it directly; it reads the holder instead,
    // kept current by the SideEffect under the session.
    val sessionHolder = remember { mutableStateOf<TierExportSession?>(null) }
    val sheetDismissal = rememberSheetDismissal(sheetState) {
        val session = sessionHolder.value
        when {
            session?.busy == true -> dismissBlocked = true
            !dismissBlocked || session?.error == null -> onDismiss()
        }
    }
    // A dismissal requested while an export is running has to be remembered at
    // the moment of the request, not after the hide animation: a failure landing
    // during that animation would otherwise see no parked dismissal and let the
    // sheet unmount with its error unread.
    val dismissSheet: () -> Unit = {
        if (sessionHolder.value?.busy == true) dismissBlocked = true
        sheetDismissal()
    }
    // The session runs on a snapshot of the request, refreshed only while
    // idle. Keying the session itself on the live request recreated it the
    // moment a style control changed - including mid-export, where the new
    // session read busy=false (progress vanished, actions re-enabled for a
    // second concurrent render) while the old one kept running in the same
    // scope and dismissed the sheet out from under the new one. The preview
    // still follows the live request; the render keeps the snapshot it
    // started with, and the next export picks the tweaks up.
    var sessionRequest by remember { mutableStateOf(request) }
    val session = remember(sessionRequest) {
        TierExportSession(
            context = context,
            scope = scope,
            request = sessionRequest,
            initialError = sessionHolder.value?.error,
            onFailure = {
                if (dismissBlocked || sheetState.currentValue != SheetValue.Expanded) {
                    scope.launch { sheetState.show() }
                }
            }
        ) { dismissSheet() }
    }
    SideEffect { sessionHolder.value = session }
    LaunchedEffect(request, session.busy) {
        if (!session.busy) sessionRequest = request
    }
    // The parked-dismissal guard has done its job once a failure has brought the
    // sheet back to rest; leaving it set would refuse the next swipe or close.
    LaunchedEffect(sheetState.currentValue) {
        if (sheetState.currentValue == SheetValue.Expanded) dismissBlocked = false
    }
    // Placements whose title is no longer in the library are still in the
    // assignment so the board can keep the slot, but the exporter drops them -
    // there is no poster to draw - so the count here is a promise about the
    // image, not about the stored document. A tier deleted since a placement
    // was saved is dropped first for the same reason: those placements never
    // reach the image and must not inflate its title count either.
    val drawableIds = remember(candidates) { candidates.mapTo(HashSet()) { it.mediaId } }
    val liveAssignment = remember(assignment, tiers) { assignment.withoutOrphans(tiers) }
    val titleCount = remember(liveAssignment, drawableIds) {
        liveAssignment.tierIdByMediaId.keys.count { it in drawableIds }
    }

    // Resolution is a choice for this export, not a stored preference. 4K is the
    // default because the file usually ends up on a larger screen than the phone
    // that made it; the exporter's memory guard lowers the effective scale on a
    // board too tall for the heap, which is why the caption below is a measurement
    // rather than the quality the person picked.
    var quality by rememberSaveable { mutableStateOf(TierExportQuality.ULTRA) }
    // The preview can be enlarged in place; the taller cap is still the same
    // real plan, just drawn bigger before the sheet's own scroll takes over.
    var previewExpanded by rememberSaveable { mutableStateOf(false) }
    // Measured off the main thread: the layout pass is cheap but it is a full
    // pass over the assignment, and the sheet is opening at the same time.
    val sizeEstimate by produceState<TierExportSize?>(null, request, quality) {
        // Drop the previous measurement before starting the next one: the caption
        // sits under the newly selected chip and must not show the old size as if
        // it were the new one while the layout pass runs.
        value = null
        value = if (titleCount == 0) {
            null
        } else {
            withContext(Dispatchers.Default) {
                estimateTierExportSize(
                    listName = request.listName,
                    tiers = request.tiers,
                    assignment = request.assignment,
                    candidates = request.candidates,
                    display = request.display,
                    targetWidth = quality.width,
                    titleOptions = request.title,
                    // The same resolved style the render will use: the estimate
                    // is only honest while it plans with the request's own
                    // tiers and palette, never with the defaults.
                    style = request.style
                )
            }
        }
    }
    // The preview is the same plan the renderer will run, measured off the
    // main thread for the same reason the size estimate is: a layout pass is
    // cheap but it is a full pass over the assignment, and it re-runs on
    // every choice in the sheet.
    val previewPlan by produceState<TierExportPlan?>(null, request) {
        value = if (titleCount == 0) {
            null
        } else {
            withContext(Dispatchers.Default) {
                planTierExport(
                    listName = request.listName,
                    tiers = request.tiers,
                    assignment = request.assignment,
                    candidates = request.candidates,
                    display = request.display,
                    titleOptions = request.title,
                    style = request.style
                )
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = dismissSheet,
        sheetState = sheetState,
        // Let the body own the IME and navigation-bar insets: the sheet's own
        // default inset padding does not move for the keyboard, so a focused
        // field or the controls below it could sit under the IME.
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                // The sheet gained title controls, so on a short screen the
                // buttons at the bottom would otherwise sit off the edge with no
                // way to reach them.
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
                .testTag("tier_export_sheet")
        ) {
            TierExportIntro(
                titleCount = titleCount,
                format = format,
                theme = style.theme
            )

            if (titleCount > 0) {
                Spacer(modifier = Modifier.height(16.dp))
                TierExportSection(
                    icon = AppVectorIcons.EditEntry,
                    title = "Export name",
                    supporting = "Change the text printed at the top of the image. " +
                        "This export keeps its own name; your saved list is untouched."
                ) {
                    TierExportNameField(
                        headingText = headingText,
                        listName = listName,
                        onHeadingTextChange = { headingText = it }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                TierExportSection(
                    icon = AppVectorIcons.Export,
                    title = "Format",
                    supporting = "Pick the kind of file to save or share."
                ) {
                    TierExportFormatPicker(
                        selected = format,
                        onSelect = { formatName = it.name }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                TierExportSection(
                    icon = AppVectorIcons.SectionAppearance,
                    title = "Theme & colours",
                    supporting = "Paper, background and tier palette for this export. " +
                            "Your ranked board is untouched."
                ) {
                    TierExportStylePicker(
                        style = style,
                        onThemeChange = { themeName = it.name },
                        onBackgroundChange = { argb ->
                            backgroundIndex = tierExportBackgroundIndex(argb)
                        },
                        onRowPresetChange = { rowPresetName = it.name },
                        onToneChange = { toneName = it.name },
                        onBackgroundModeChange = { backgroundModeName = it.name },
                        onBackgroundStrengthChange = { backgroundStrength = it.coerceIn(0f, 1f) }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                TierExportSection(
                    icon = AppVectorIcons.TextHeader,
                    title = "Heading",
                    supporting = "Size, typeface, ink and position for the name above."
                ) {
                    TierExportTitlePicker(
                        showTitle = showTitle,
                        onShowTitleChange = { showTitle = it },
                        size = titleOptions.size,
                        onSizeChange = { titleSizeName = it.name },
                        font = titleOptions.font,
                        onFontChange = { titleFontName = it.name },
                        ink = titleOptions.ink,
                        onInkChange = { titleInkName = it.name },
                        align = titleOptions.align,
                        onAlignChange = { titleAlignName = it.name }
                    )
                }

                if (format == TierExportFormat.PNG) {
                    Spacer(modifier = Modifier.height(12.dp))
                    TierExportSection(
                        icon = AppVectorIcons.FullscreenExpand,
                        title = "Resolution",
                        supporting = "The PNG's target width. Tall boards may scale down to fit memory."
                    ) {
                        TierExportQualityPicker(
                            selected = quality,
                            onSelect = { quality = it },
                            estimate = sizeEstimate
                        )
                    }
                }

                // The preview stands last, directly above the actions: every
                // choice above it (name, paper, colours, heading, resolution
                // aside) is already reflected in the board it draws, because
                // it draws the very plan the render will run. Checking it is
                // the last thing before Save, not a sample buried between the
                // style chips it was supposed to judge.
                Spacer(modifier = Modifier.height(12.dp))
                TierExportSection(
                    icon = AppVectorIcons.Visibility,
                    title = "Live preview",
                    supporting = "Tap the preview or use Enlarge to inspect it; it draws " +
                        "the same plan the PNG and SVG renderers use."
                ) {
                    TierExportPreviewSection(
                        plan = previewPlan,
                        request = request,
                        format = format,
                        candidates = request.candidates,
                        titleOptions = request.title,
                        estimate = sizeEstimate,
                        expanded = previewExpanded,
                        onToggleExpanded = { previewExpanded = !previewExpanded }
                    )
                }
            }

            TierExportError(session.error)

            // The render is slow enough on a large list that a button that only
            // says "loading" reads as stuck: fetching a 300-title board's covers
            // in batches of eight takes long enough to wonder whether it started.
            // The fraction is per poster batch, so it moves while the covers are
            // arriving, which is the whole of the wait.
            if (titleCount == 0) {
                TierExportEmptyHint(
                    ranked = ranked,
                    visibleRanked = liveAssignment.tierIdByMediaId.size,
                    librarySize = librarySize
                )
            } else {
                TierExportActions(
                    session = session,
                    format = format,
                    quality = quality
                )
            }
        }
    }
}

/**
 * The name written on this export, and the one promise it keeps.
 *
 * Renaming here must not read as renaming the list, so the caption says what it
 * does and the sheet keeps the value as its own. The trailing clear keeps the
 * field one tap from its fallback, and "Use list name" appears only when there
 * is an edit to undo, so it does not sit there as a permanent second action.
 */
@Composable
private fun TierExportNameField(
    headingText: String,
    listName: String,
    onHeadingTextChange: (String) -> Unit
) {
    OutlinedTextField(
        value = headingText,
        onValueChange = onHeadingTextChange,
        singleLine = true,
        label = { Text("Name on the image") },
        placeholder = { Text(listName) },
        shape = RoundedCornerShape(ExpressiveShapes.MediumCorner),
        leadingIcon = {
            Icon(
                imageVector = AppVectorIcons.EditEntry,
                contentDescription = null
            )
        },
        trailingIcon = {
            if (headingText.isNotEmpty()) {
                IconButton(
                    onClick = { onHeadingTextChange("") },
                    modifier = Modifier.testTag("tier_export_name_clear")
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Close,
                        contentDescription = "Clear export name"
                    )
                }
            }
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tier_export_name_field")
    )
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (headingText != listName) {
            ExpressiveStateChip(
                label = "Use list name",
                selected = false,
                onClick = { onHeadingTextChange(listName) },
                role = Role.Button,
                minTouchTargetHeight = 48.dp
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = "${headingText.length} characters",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "Shown at the top of the image. Leave it blank to fall back to " +
            "the list's own name.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/**
 * The miniature board, above the actions.
 *
 * The word for what the file is changes with the format, and the plan arrives
 * asynchronously (it is measured off the main thread), so both live here rather
 * than in the sheet's own body. The Enlarge toggle raises the height cap so a
 * long board can be inspected without leaving the sheet; the plan itself is
 * unchanged, so enlarging never invents geometry the export would not draw.
 */
@Composable
private fun TierExportPreviewSection(
    plan: TierExportPlan?,
    request: TierExportRequest,
    format: TierExportFormat,
    candidates: List<TierCandidate>,
    titleOptions: TierExportTitleOptions,
    estimate: TierExportSize?,
    expanded: Boolean,
    onToggleExpanded: () -> Unit
) {
    val previewState = rememberTierExportPreview(request)
    val previewHeight = if (expanded) {
        TIER_EXPORT_PREVIEW_HEIGHT_EXPANDED
    } else {
        TIER_EXPORT_PREVIEW_HEIGHT_COLLAPSED
    }
    TierExportPreviewHeader(
        format = format,
        estimate = estimate,
        expanded = expanded,
        onToggleExpanded = onToggleExpanded
    )
    Spacer(modifier = Modifier.height(10.dp))
    TierExportPreviewFrame(
        previewState = previewState,
        plan = plan,
        candidates = candidates,
        titleOptions = titleOptions,
        expanded = expanded,
        previewHeight = previewHeight,
        onToggleExpanded = onToggleExpanded
    )
}

@Composable
private fun TierExportPreviewHeader(
    format: TierExportFormat,
    estimate: TierExportSize?,
    expanded: Boolean,
    onToggleExpanded: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = previewHeading(format, estimate),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = previewSubtitle(format),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        ExpressiveStateChip(
            label = if (expanded) "Fit" else "Enlarge",
            selected = expanded,
            onClick = onToggleExpanded,
            role = Role.Button,
            minTouchTargetHeight = 48.dp
        )
    }
}

private fun previewHeading(format: TierExportFormat, estimate: TierExportSize?): String =
    when {
        format == TierExportFormat.SVG -> "SVG vector"
        estimate != null -> "PNG · ${estimate.width} x ${estimate.height} px"
        else -> "PNG image"
    }

private fun previewSubtitle(format: TierExportFormat): String =
    if (format == TierExportFormat.PNG) {
        "Your board as it will export."
    } else {
        "Your board as it will export - same drawing, vector file."
    }

@Composable
private fun TierExportPreviewFrame(
    previewState: TierExportPreviewState,
    plan: TierExportPlan?,
    candidates: List<TierCandidate>,
    titleOptions: TierExportTitleOptions,
    expanded: Boolean,
    previewHeight: Dp,
    onToggleExpanded: () -> Unit
) {
    val frameShape = RoundedCornerShape(ExpressiveShapes.LargeCorner)
    val toggleLabel = if (expanded) "Fit preview" else "Enlarge preview"
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(frameShape)
            .clickable(
                role = Role.Button,
                onClickLabel = toggleLabel,
                onClick = onToggleExpanded
            )
            .clearAndSetSemantics {
                contentDescription = "$toggleLabel of the exported tier list"
                role = Role.Button
                onClick(label = toggleLabel) {
                    onToggleExpanded()
                    true
                }
            }
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(8.dp)
            .testTag("tier_export_preview_toggle")
    ) {
        when (previewState) {
            is TierExportPreviewState.Ready -> TierExportLivePreview(
                bitmap = previewState.bitmap,
                maxHeight = previewHeight,
                modifier = Modifier.fillMaxWidth()
            )
            TierExportPreviewState.Failed -> TierExportFailedPreview(
                plan = plan,
                candidates = candidates,
                titleOptions = titleOptions,
                expanded = expanded,
                previewHeight = previewHeight
            )
            TierExportPreviewState.Loading -> TierExportLoadingPreview(expanded)
        }
    }
}

@Composable
private fun TierExportFailedPreview(
    plan: TierExportPlan?,
    candidates: List<TierCandidate>,
    titleOptions: TierExportTitleOptions,
    expanded: Boolean,
    previewHeight: Dp
) {
    if (plan != null) {
        TierExportActualPreview(
            plan = plan,
            candidates = candidates,
            titleOptions = titleOptions,
            modifier = Modifier.fillMaxWidth(),
            maxHeight = previewHeight
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Rendered preview unavailable - showing the layout preview.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        TierExportPreviewMessage(
            message = "Preview unavailable. You can still save or share.",
            expanded = expanded
        )
    }
}

@Composable
private fun TierExportLoadingPreview(expanded: Boolean) {
    TierExportPreviewMessage(
        message = "Rendering preview...",
        expanded = expanded,
        showIndicator = true
    )
}

@Composable
private fun TierExportPreviewMessage(
    message: String,
    expanded: Boolean,
    showIndicator: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (expanded) 240.dp else 150.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (showIndicator) {
            ExpressiveContainedLoadingIndicator(
                modifier = Modifier.size(44.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Progress while it runs, then the two delivery buttons for this format.
 *
 * Save is the primary action now: it is the one that keeps the file on the
 * device, it was the small text button under a full-width Share, and most
 * exports end there. Share is the secondary below it, same pipeline, quieter
 * dress. The PNG and SVG pairs are the same two lines with a different last
 * step, so the format picks the pair once instead of branching per button.
 */
@Composable
private fun TierExportActions(
    session: TierExportSession,
    format: TierExportFormat,
    quality: TierExportQuality
) {
    if (session.busy) {
        TierExportProgress(progress = session.progress, format = format)
    }

    Spacer(modifier = Modifier.height(20.dp))
    if (format == TierExportFormat.PNG) {
        ExpressivePrimaryButton(
            text = "Save to Pictures",
            icon = AppVectorIcons.Download,
            onClick = { session.save(quality.width) },
            loading = session.busy,
            enabled = !session.busy,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        TierExportShareButton(
            text = "Share image",
            onClick = { session.share(quality.width) },
            enabled = !session.busy
        )
    } else {
        ExpressivePrimaryButton(
            text = "Save SVG",
            icon = AppVectorIcons.Download,
            onClick = { session.saveSvg() },
            loading = session.busy,
            enabled = !session.busy,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        TierExportShareButton(
            text = "Share SVG",
            onClick = { session.shareSvg() },
            enabled = !session.busy
        )
    }
}

/**
 * A saved enum name, or [fallback] when the stored value is from an older build.
 *
 * The sheet keeps its choices as names so they survive `rememberSaveable`; this
 * is the one place that turns a name back into the enum, rather than seven
 * copies of `entries.firstOrNull { … } ?: fallback`.
 */
private inline fun <reified T : Enum<T>> enumByName(name: String, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: fallback

/**
 * The picker's index of [argb], or -1 for "the theme's own paper".
 *
 * [TierExportBackgrounds.indexOf] answers -1 for a colour the picker does not
 * offer, which is exactly the "no override" entry the sheet stores - so the
 * null case is the only one that needs saying out loud.
 */
private fun tierExportBackgroundIndex(argb: Long?): Int =
    if (argb == null) -1 else TierExportBackgrounds.indexOf(argb)

/**
 * The secondary action under Save: share the same file, quieter.
 *
 * A filled tonal button rather than a text button, so the pair reads as one
 * decision with a clear first choice - the text button it replaces looked
 * disabled next to the full-width primary it sat under. Full width, capsule
 * shaped and the same 48dp floor as everything else in the sheet; only the
 * colours step back.
 */
@Composable
private fun TierExportShareButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = ExpressiveShapes.pill,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        interactionSource = interaction,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .bouncyPress(pressedScale = 0.97f, interactionSource = interaction)
            .testTag("tier_export_share_button")
    ) {
        Icon(
            imageVector = AppVectorIcons.ActivitySend,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = text,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}
