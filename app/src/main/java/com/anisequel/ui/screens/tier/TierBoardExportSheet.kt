package com.anisequel.ui.screens.tier

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.domain.tier.TierAssignment
import com.anisequel.domain.tier.TierCandidate
import com.anisequel.domain.tier.TierDefinition
import com.anisequel.domain.tier.TierDisplay
import com.anisequel.domain.tier.TierExportBackgrounds
import com.anisequel.domain.tier.TierExportRowPreset
import com.anisequel.domain.tier.TierExportTheme
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.rememberSheetDismissal
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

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
 * taking only the values it reads. The choices themselves stay here, because
 * they belong to one export and to nothing below it.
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
    val style = TierExportStyleOptions(
        theme = enumByName(themeName, TierExportTheme.ANISEQUEL_DARK),
        backgroundArgb = TierExportBackgrounds.getOrNull(backgroundIndex),
        rowPreset = enumByName(rowPresetName, TierExportRowPreset.YOURS)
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
    val dismissSheet = rememberSheetDismissal(sheetState) {
        if (sessionHolder.value?.busy != true) onDismiss() else dismissBlocked = true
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
            onFailure = {
                if (dismissBlocked) {
                    dismissBlocked = false
                    scope.launch { sheetState.show() }
                }
            }
        ) { dismissSheet() }
    }
    SideEffect { sessionHolder.value = session }
    LaunchedEffect(request, session.busy) {
        if (!session.busy) sessionRequest = request
    }
    // Placements whose title is no longer in the library are still in the
    // assignment so the board can keep the slot, but the exporter drops them -
    // there is no poster to draw - so the count here is a promise about the
    // image, not about the stored document.
    val drawableIds = remember(candidates) { candidates.mapTo(HashSet()) { it.mediaId } }
    val titleCount = remember(assignment, drawableIds) {
        assignment.tierIdByMediaId.keys.count { it in drawableIds }
    }

    // Resolution is a choice for this export, not a stored preference. 4K is the
    // default because the file usually ends up on a larger screen than the phone
    // that made it; the exporter's memory guard lowers the effective scale on a
    // board too tall for the heap, which is why the caption below is a measurement
    // rather than the quality the person picked.
    var quality by rememberSaveable { mutableStateOf(TierExportQuality.ULTRA) }
    // Measured off the main thread: the layout pass is cheap but it is a full
    // pass over the assignment, and the sheet is opening at the same time.
    val sizeEstimate by produceState<TierExportSize?>(null, request, quality) {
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
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                // The sheet gained title controls, so on a short screen the
                // buttons at the bottom would otherwise sit off the edge with no
                // way to reach them.
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
                .testTag("tier_export_sheet")
        ) {
            TierExportIntro(titleCount)

            if (titleCount > 0) {
                TierExportNameField(
                    headingText = headingText,
                    onHeadingTextChange = { headingText = it }
                )

                Spacer(modifier = Modifier.height(20.dp))
                TierExportFormatPicker(
                    selected = format,
                    onSelect = { formatName = it.name }
                )
                Spacer(modifier = Modifier.height(20.dp))
                TierExportStylePicker(
                    style = style,
                    onThemeChange = { themeName = it.name },
                    onBackgroundChange = { argb ->
                        backgroundIndex = tierExportBackgroundIndex(argb)
                    },
                    onRowPresetChange = { rowPresetName = it.name }
                )
                Spacer(modifier = Modifier.height(20.dp))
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
                if (format == TierExportFormat.PNG) {
                    Spacer(modifier = Modifier.height(20.dp))
                    TierExportQualityPicker(
                        selected = quality,
                        onSelect = { quality = it },
                        estimate = sizeEstimate
                    )
                }

                // The preview stands last, directly above the actions: every
                // choice above it (name, paper, colours, heading, resolution
                // aside) is already reflected in the board it draws, because
                // it draws the very plan the render will run. Checking it is
                // the last thing before Save, not a sample buried between the
                // style chips it was supposed to judge.
                Spacer(modifier = Modifier.height(20.dp))
                TierExportPreviewSection(
                    plan = previewPlan,
                    format = format,
                    candidates = request.candidates,
                    titleOptions = request.title
                )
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
                    visibleRanked = assignment.tierIdByMediaId.size,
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

/** The sheet's opening: what it does, and how many titles the file will hold. */
@Composable
private fun TierExportIntro(titleCount: Int) {
    Text(
        text = "Export tier list",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "Every tier and ranked poster in one file, not just what " +
            "fits on screen. Filters and board title settings are kept.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = "$titleCount ${if (titleCount == 1) "title" else "titles"}",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
    )
}

/**
 * The name written on this export, and the one promise it keeps.
 *
 * Renaming here must not read as renaming the list, so the caption says what it
 * does and the sheet keeps the value as its own.
 */
@Composable
private fun TierExportNameField(
    headingText: String,
    onHeadingTextChange: (String) -> Unit
) {
    Spacer(modifier = Modifier.height(20.dp))
    Text(
        text = "Name on the image",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedTextField(
        value = headingText,
        onValueChange = onHeadingTextChange,
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tier_export_name_field")
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "Shown at the top of the image. Renaming here only " +
            "changes this export - your saved list keeps its name.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/**
 * The miniature board, above the actions.
 *
 * The word for what the file is changes with the format, and the plan arrives
 * asynchronously (it is measured off the main thread), so both live here rather
 * than in the sheet's own body.
 */
@Composable
private fun TierExportPreviewSection(
    plan: TierExportPlan?,
    format: TierExportFormat,
    candidates: List<TierCandidate>,
    titleOptions: TierExportTitleOptions
) {
    Text(
        text = "Preview",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = if (format == TierExportFormat.PNG) {
            "Your board as it will export."
        } else {
            "Your board as it will export - same drawing, vector file."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(10.dp))
    plan?.let {
        TierExportActualPreview(
            plan = it,
            candidates = candidates,
            titleOptions = titleOptions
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
        TierExportProgress(progress = session.progress)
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
 * disabled next to the full-width primary it sat under. Full width and the
 * same 48dp floor as everything else in the sheet; only the colours step
 * back.
 */
@Composable
private fun TierExportShareButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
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

/** The last failure, if there was one, in the sheet rather than in a snackbar. */
@Composable
private fun TierExportError(message: String?) {
    if (message == null) return
    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error
    )
}

/**
 * The render's progress, while it is running.
 *
 * A determinate bar rather than the button's spinner: the renderer knows exactly
 * how many tiles it has drawn, and "42%" is an answer where an indeterminate bar
 * is only an apology. The bar is the same width as the buttons below it, so the
 * sheet does not jump sideways when it appears.
 */
@Composable
private fun TierExportProgress(progress: Float) {
    Spacer(modifier = Modifier.height(14.dp))
    Column(modifier = Modifier.testTag("tier_export_progress")) {
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Rendering the image... ${(progress * 100).roundToInt()}%",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Why there is nothing to export - which depends on what the filters, the
 * library and the ranking each did.
 *
 * The cases are tried in the order that makes the previous one impossible:
 * nothing ranked; every placement filtered out; the library itself empty (the
 * shapes are still loading); otherwise the ranked titles are not in the library
 * any more - possibly some of them merely filtered out on top of that.
 */
@Composable
private fun TierExportEmptyHint(
    ranked: Int,
    visibleRanked: Int,
    librarySize: Int
) {
    val scopeHidden = ranked > visibleRanked
    val message = when {
        ranked == 0 -> "Rank at least one title before exporting."
        visibleRanked == 0 ->
            "No ranked title is visible with the current filters. " +
                "Clear one to include it in the image."
        // The board keeps the slots for these placements - which is why the
        // assignment is not empty - but an export has no poster to draw for
        // them. With an empty library the titles have not arrived yet, and
        // "rank a title" would be advice to redo work that is already done.
        librarySize == 0 ->
            "Your library has not loaded yet, so there are no posters to draw. " +
                "The export will work once it does."
        scopeHidden ->
            "Some ranked titles are hidden by the current filters, and the rest " +
                "are no longer in your library. Clear a filter to check."
        else ->
            "The ranked titles are no longer in your library, so there are no " +
                "posters to draw. Rank a title you still have."
    }
    Spacer(modifier = Modifier.height(20.dp))
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
