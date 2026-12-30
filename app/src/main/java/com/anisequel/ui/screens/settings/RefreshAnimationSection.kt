package com.anisequel.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.repository.CustomRefreshGifStore
import com.anisequel.data.repository.RefreshIntervalPreferences
import com.anisequel.data.repository.ThemePreferences
import com.anisequel.data.repository.ThemeSettings
import com.anisequel.domain.ui.RefreshAnimationStyle
import com.anisequel.domain.ui.RefreshGifScale
import com.anisequel.domain.ui.RefreshGifSelection
import com.anisequel.domain.ui.bundledGifLabel
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.refresh.RefreshAnimationRenderer
import com.anisequel.ui.components.refresh.RefreshGifPreviewTile
import com.anisequel.ui.components.rememberBoundSliderState
import com.anisequel.ui.theme.AniSequelTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The pull-to-refresh figure picker, with a stage that plays the whole
 * gesture on the spot.
 *
 * A name is not a figure: "Cookie" and "Flower" read as two words for the
 * same blob until you watch one roll and the other open. So the sample above
 * the picker runs the *chosen* style's own renderer through the real
 * lifecycle - pull to the threshold, refresh, settle back - rather than a
 * copy of its drawing. What plays here is what every list in the app will
 * draw on the next pull, because both hosts run the same indicator
 * composable, not the same drawing routine with two around it. The motion
 * sample one page over makes the same promise for its springs.
 *
 * The stage is one-shot and replay-on-tap, never an infinite loop: a sample
 * that never stops is a screen that never settles, and leaving the page
 * disposes both the driver and the renderer's clock with it.
 *
 * ## The shape pass
 *
 * This page is a Material 3 Expressive surface now, and its parts are named
 * rather than inlined: the section card is the theme's `extraLarge` step, the
 * picker is one tonal panel with `extraLarge` corners, the figure chips are
 * the shared [SettingsChoiceChip] capsules, and the cadence note is a capsule
 * wearing the same token. The only `RoundedPolygon` on the page is the
 * section's fixed 40dp icon tile, which is the one size the shape set is
 * authored for.
 *
 * ## Why the chips hand the renderer a still pose
 *
 * Fifteen chips, each drawing an 18dp figure, sit inside a scrolling column -
 * and a `verticalScroll` column draws its whole content on every frame of a
 * scroll. The silhouette is the expensive half of that drawing (a polygon
 * morph, then a matrix transform), and it cannot change on a still pose. The
 * chips say so, and the renderer caches the outline it built. See
 * `SilhouetteCache` in the renderer. The same argument is why a chip for "My
 * GIF" draws the morph stand-in instead of decoding the reader's GIF.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun RefreshAnimationSection(
    themePreferences: ThemePreferences,
    refreshIntervalPreferences: RefreshIntervalPreferences,
    settings: ThemeSettings,
    scope: CoroutineScope
) {
    val stored = settings.refreshAnimationStyle
    // The style the page draws, which is the tapped one until the store says
    // so. The write is a coroutine against the preferences file, so drawing
    // `settings` directly meant the reader tapped a chip and watched the
    // *previous* figure play for however long the write took - the stage is
    // keyed on this value, and a chip that highlights something the stage has
    // not started on is the same lie twice.
    var selected by remember { mutableStateOf(stored) }
    // A pending local pick wins over the preference echo. `remember(stored)`
    // used to reset the chip the reader just tapped back to the previous style
    // whenever a write completed, so tapping twice quickly visibly jumped back.
    var pendingStyle by remember { mutableStateOf<RefreshAnimationStyle?>(null) }
    // Every tap gets its own write token. Clearing `pendingStyle` from the
    // `finally` of a coroutine that an older tap started used to release the
    // guard while the newest write was still in flight, letting that older
    // write's echo or failure flip the chip under the reader.
    var styleWriteToken by remember { mutableIntStateOf(0) }
    val latestStored by rememberUpdatedState(stored)
    // Keyed on both so clearing the guard settles the chip to whatever the
    // store holds, including an echo that arrived while the write was failing.
    LaunchedEffect(stored, pendingStyle) {
        if (pendingStyle == null) selected = stored
    }
    val selection = settings.refreshGifSelection
    var scaleDraft by remember {
        mutableFloatStateOf(RefreshGifScale.clamp(settings.refreshGifScale))
    }
    // Same race as the style chips: a write echo carrying the old scale used to
    // snap the slider thumb back while the reader was still dragging.
    var pendingScale by remember { mutableStateOf(false) }
    var scaleWriteToken by remember { mutableIntStateOf(0) }
    // Counts every draft edit. A write that started before a newer drag must
    // neither roll the slider back nor release the pending guard under that
    // drag when it finishes - the write token alone only sees other writes,
    // not a finger that has moved on since the last release.
    var scaleDraftRevision by remember { mutableIntStateOf(0) }
    val latestGifScale by rememberUpdatedState(settings.refreshGifScale)
    LaunchedEffect(settings.refreshGifScale, pendingScale) {
        if (!pendingScale) scaleDraft = RefreshGifScale.clamp(settings.refreshGifScale)
    }
    // Every chip tap replays the stage — including tapping the style that
    // is already selected. Tapping the current chip used to be a no-op
    // (the `style != selected` guard below), so the first tap on a style
    // whose one-shot preview had already played unseen (the section sat
    // below the fold when the page opened) showed nothing at all.
    var previewRun by remember { mutableIntStateOf(0) }
    var gifRetryKey by remember { mutableIntStateOf(0) }
    // How often lists check on their own, read from the one store the
    // Library settings card writes. Pull-to-refresh and the automatic check
    // are two halves of one setting that lived on two screens with nothing
    // saying so, which reads as "refresh is broken" when the list only
    // re-checks once a day. Null until the store answers, so the note can
    // never print a cadence nobody chose.
    val interval by refreshIntervalPreferences.interval
        .collectAsStateWithLifecycle(initialValue = null)

    SectionCard(
        title = "Pull to refresh",
        icon = AppVectorIcons.Refresh,
        subtitle = "The figure every list refreshes with",
        iconContainer = MaterialTheme.colorScheme.secondaryContainer,
        iconContent = MaterialTheme.colorScheme.onSecondaryContainer,
        iconShape = MaterialShapes.Gem.toShape()
    ) {
        RefreshAnimationPreview(
            style = selected,
            run = previewRun,
            onReplayRequest = { previewRun++ },
            customGifScale = if (selected == RefreshAnimationStyle.CUSTOM_GIF) scaleDraft else null,
            gifSelection = selection,
            customGifRetryKey = gifRetryKey,
            onGifRetryRequest = {
                gifRetryKey++
                previewRun++
            }
        )

        Spacer(modifier = Modifier.height(12.dp))
        interval?.let { cadence ->
            CadenceNote(cadence.displayName.lowercase(Locale.ROOT))
        }

        Spacer(modifier = Modifier.height(18.dp))
        FigurePicker(
            selected = selected,
            onPick = { style ->
                selected = style
                pendingStyle = style
                val writeToken = ++styleWriteToken
                // Always write, even when the stale `stored` still equals the
                // tapped style: tapping back to the stored figure while an
                // earlier write is in flight must win over that older write's
                // echo, not skip the write and let the echo flip the chip back.
                scope.launch {
                    try {
                        themePreferences.setRefreshAnimationStyle(style)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        if (styleWriteToken == writeToken) {
                            selected = latestStored
                        }
                    } finally {
                        if (styleWriteToken == writeToken) {
                            pendingStyle = null
                        }
                    }
                }
                previewRun++
            }
        )

        Spacer(modifier = Modifier.height(12.dp))
        Crossfade(
            targetState = selected,
            animationSpec = ExpressiveMotion.FastEffects,
            label = "refresh_animation_description"
        ) { style ->
            Text(
                text = style.blurb,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        RefreshGifControls(
            selection = selection,
            scaleDraft = scaleDraft,
            onScaleDraftChange = {
                pendingScale = true
                scaleDraftRevision++
                scaleDraft = RefreshGifScale.clamp(it)
            },
            onScaleFinished = {
                val settled = scaleDraft
                val revision = scaleDraftRevision
                val writeToken = ++scaleWriteToken
                scope.launch {
                    try {
                        themePreferences.setRefreshGifScale(settled)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        if (scaleWriteToken == writeToken && scaleDraftRevision == revision) {
                            scaleDraft = RefreshGifScale.clamp(latestGifScale)
                        }
                    } finally {
                        if (scaleWriteToken == writeToken && scaleDraftRevision == revision) {
                            pendingScale = false
                        }
                    }
                }
            },
            // A GIF pick is a preview event too: adding or tapping a GIF
            // while the style is already My GIF changed nothing the stage
            // played (its effect keys on style), so the new figure sat
            // unseen until the stage happened to be tapped.
            onPreviewReplay = { previewRun++ },
            gifRetryKey = gifRetryKey,
            onGifReload = { gifRetryKey++ },
            themePreferences = themePreferences,
            scope = scope
        )
    }
}

/**
 * What the pull does *not* decide, in one capsule.
 *
 * The cadence used to be a paragraph of label text that read as a correction.
 * It is a fact about the page beside this one, so it is drawn as such: an
 * icon, a capsule, and the cadence in the reader's own words.
 */
@Composable
private fun CadenceNote(cadence: String) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, AniSequelTheme.emphasis.boundary)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Checks AniList $cadence",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
                text = "· this only changes the look",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.testTag("refresh_cadence_note")
            )
        }
    }
}

/**
 * The figures, as one panel of capsules.
 *
 * A wrapping row for the reason the motion picker's is: a scrolling row hides
 * styles off the right edge on a phone, and a reader whose figure sat off
 * screen never found it. The fifteen styles at chip width wrap to a few rows
 * - all of them visible at once. Grouped on its own tonal surface with
 * breathing room: loose chips straight against the stage read as overlapping
 * the neighbouring UI, glyphs and all.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FigurePicker(
    selected: RefreshAnimationStyle,
    onPick: (RefreshAnimationStyle) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Choose your figure",
            style = MaterialTheme.typography.titleSmall,
            color = scheme.onSurface,
            fontWeight = FontWeight.SemiBold
        )
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "Pick a style to see it in the live sample above.",
        style = MaterialTheme.typography.bodySmall,
        color = scheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(10.dp))

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(scheme.surfaceContainerLow)
            .padding(12.dp)
            .testTag("refresh_animation_row"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        RefreshAnimationStyle.entries.forEach { style ->
            SettingsChoiceChip(
                label = style.displayName,
                selected = style == selected,
                glyph = {
                    // The figure itself at rest, not a stand-in glyph: a
                    // chip promising a cat must draw the cat the pill
                    // will. The pose is fixed at the threshold, so the
                    // renderer can cache the outline instead of rebuilding
                    // it on every frame of a scroll, and there is no
                    // refreshing clock in a chip.
                    RefreshAnimationRenderer(
                        style = style,
                        progress = { 1f },
                        refreshing = { false },
                        modifier = Modifier.size(18.dp),
                        stillPose = 1f
                    )
                },
                onClick = { onPick(style) },
                testTag = "refresh_style_${style.storageValue}",
                onClickLabel = "Use the ${style.displayName} pull-to-refresh animation"
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RefreshGifControls(
    selection: RefreshGifSelection?,
    scaleDraft: Float,
    onScaleDraftChange: (Float) -> Unit,
    onScaleFinished: () -> Unit,
    onPreviewReplay: () -> Unit,
    gifRetryKey: Int,
    onGifReload: () -> Unit,
    themePreferences: ThemePreferences,
    scope: CoroutineScope
) {
    val context = LocalContext.current
    // Nothing here reads the disk during composition. `hasImported` and
    // `importedName` used to be `remember { CustomRefreshGifStore... }`, which
    // is a file `length()` and a preferences read on whatever thread composes
    // the page - on this page that is the scroll thread, every time the
    // section is first laid out. The reads happen once, off the main thread,
    // and the panel appears when their answers land.
    var hasImported by remember { mutableStateOf(false) }
    var importedName by remember { mutableStateOf<String?>(null) }
    var bundled by remember { mutableStateOf<List<String>>(emptyList()) }
    var snapshotLoaded by remember { mutableStateOf(false) }
    var gifMessage by remember { mutableStateOf<String?>(null) }
    var gifMessageIsError by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            GifStoreSnapshot(
                imported = CustomRefreshGifStore.hasImported(context),
                name = CustomRefreshGifStore.importedName(context),
                bundled = CustomRefreshGifStore.bundledNames(context)
            )
        }
        hasImported = loaded.imported
        importedName = loaded.name
        bundled = loaded.bundled
        snapshotLoaded = true
    }

    val gifPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            gifMessage = "Adding your GIF…"
            gifMessageIsError = false
            CustomRefreshGifStore.importGif(context, uri).fold(
                onSuccess = { name ->
                    hasImported = true
                    importedName = name
                    themePreferences.setRefreshGifSelection(RefreshGifSelection.Imported)
                    themePreferences.setRefreshAnimationStyle(RefreshAnimationStyle.CUSTOM_GIF)
                    gifMessage = "Added $name — it plays inside the pill, at the size below."
                    gifMessageIsError = false
                    onGifReload()
                    onPreviewReplay()
                },
                onFailure = { failure ->
                    gifMessage = failure.message ?: "That GIF couldn't be used — nothing was changed."
                    gifMessageIsError = true
                }
            )
        }
    }

    // The panel stays mounted while the disk snapshot loads instead of
    // disappearing and popping back in (or being absent until a saved GIF
    // answered). Its status line says it is checking until the answer lands.
    Spacer(modifier = Modifier.height(16.dp))
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, AniSequelTheme.emphasis.boundary)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            // The preview goes beside the status line: adding a custom GIF
            // used to only change a sentence until the stage above happened
            // to replay. The tile resolves the same file the pill will and
            // plays it, so the new GIF is visible the moment it is saved.
            val previewSelection = selection
                ?: if (hasImported) RefreshGifSelection.Imported else null
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (previewSelection != null) {
                    RefreshGifPreviewTile(
                        selection = previewSelection,
                        // Only events that change or retry the GIF re-resolve it.
                        // `previewRun` also changes on every style-chip tap and
                        // replay, which re-copied bundled assets and re-decoded
                        // the thumbnail for no change to the file.
                        reloadKey = gifRetryKey,
                        modifier = Modifier.testTag("refresh_gif_preview_tile")
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Your own GIF",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = gifStatusText(selection, importedName, hasImported, bundled, snapshotLoaded),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsButton(
                    text = "Add your GIF",
                    onClick = {
                        runCatching {
                            gifPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }.onFailure {
                            gifMessage = "No photo picker is available on this device."
                            gifMessageIsError = true
                        }
                    },
                    modifier = Modifier.testTag("refresh_gif_add")
                )
                if (hasImported) {
                    SettingsButton(
                        text = "Remove",
                        variant = SettingsButtonVariant.Text,
                        onClick = {
                            // File deletion off the main thread; the state flips
                            // land when it completes, a beat later.
                            scope.launch {
                                val removed = withContext(Dispatchers.IO) {
                                    CustomRefreshGifStore.deleteImported(context)
                                }
                                // The store's answer, not an assumption. The
                                // message used to say the GIF was removed even
                                // when the delete had failed, so the file came
                                // back on the next visit and the reader had been
                                // told otherwise.
                                val stillSaved = withContext(Dispatchers.IO) {
                                    CustomRefreshGifStore.hasImported(context)
                                }
                                if (!removed && stillSaved) {
                                    gifMessage = "That GIF could not be removed. It is still saved."
                                    gifMessageIsError = true
                                    return@launch
                                }
                                hasImported = false
                                importedName = null
                                if (selection is RefreshGifSelection.Imported) {
                                    themePreferences.setRefreshGifSelection(null)
                                    // Removing the selected GIF used to leave
                                    // My GIF chosen with nothing behind it, so
                                    // the preview fell to "No GIF selected".
                                    themePreferences.setRefreshAnimationStyle(
                                        RefreshAnimationStyle.MORPH
                                    )
                                }
                                gifMessage = "Your GIF was removed."
                                gifMessageIsError = false
                                onGifReload()
                                onPreviewReplay()
                            }
                        },
                        modifier = Modifier.testTag("refresh_gif_remove")
                    )
                }
            }

            if (hasImported) {
                // The way back. Picking a bundled chip used to strand the imported
                // GIF: the file stayed saved, but no control selected it again short
                // of removing and re-adding. This chip is that control (and what
                // the status line means by "tap My GIF").
                Spacer(modifier = Modifier.height(10.dp))
                SettingsChoiceChip(
                    label = importedName ?: "My GIF",
                    selected = selection is RefreshGifSelection.Imported,
                    onClick = {
                        scope.launch {
                            themePreferences.setRefreshGifSelection(RefreshGifSelection.Imported)
                            themePreferences.setRefreshAnimationStyle(RefreshAnimationStyle.CUSTOM_GIF)
                        }
                        gifMessage = "Using your GIF · ${importedName ?: "My GIF"}"
                        gifMessageIsError = false
                        onGifReload()
                        onPreviewReplay()
                    },
                    testTag = "refresh_gif_imported"
                )
            }

            BundledGifChips(
                bundled = bundled,
                selection = selection,
                onPick = { name ->
                    scope.launch {
                        themePreferences.setRefreshGifSelection(RefreshGifSelection.Asset(name))
                        themePreferences.setRefreshAnimationStyle(RefreshAnimationStyle.CUSTOM_GIF)
                    }
                    gifMessage = "Using bundled GIF · ${bundledGifLabel(name)}"
                    gifMessageIsError = false
                    onGifReload()
                    onPreviewReplay()
                }
            )

            if (selection != null) {
                GifSizeControl(
                    scaleDraft = scaleDraft,
                    onScaleDraftChange = onScaleDraftChange,
                    onScaleFinished = onScaleFinished
                )
            }

            val message = gifMessage
            if (message != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (gifMessageIsError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.testTag("refresh_gif_message")
                )
            }
        }
    }
}

/**
 * What the saved GIF is doing, in one line.
 *
 * The bundled arm checks the file is still shipped. A pick is stored by name,
 * so a build that drops or renames a bundled GIF leaves a selection that
 * resolves to nothing - and this line used to keep saying "Playing bundled
 * GIF" while the stage beside it drew "GIF could not load". Two answers to one
 * question, on one screen.
 */
private fun gifStatusText(
    selection: RefreshGifSelection?,
    importedName: String?,
    hasImported: Boolean,
    bundled: List<String>,
    snapshotLoaded: Boolean
): String = if (!snapshotLoaded) {
    "Checking your saved GIFs…"
} else when (val current = selection) {
    RefreshGifSelection.Imported ->
        if (hasImported) {
            "Playing your GIF${importedName?.let { " · $it" } ?: ""}"
        } else {
            "Your saved GIF is missing — add it again, or pick a bundled one."
        }
    is RefreshGifSelection.Asset ->
        if (bundled.contains(current.name)) {
            "Playing bundled GIF · ${bundledGifLabel(current.name)}"
        } else {
            "That bundled GIF is not in this build — pick another one."
        }
    null -> if (hasImported) {
        "Your GIF is saved — tap My GIF above to use it."
    } else {
        "No GIF yet — add your own, or pick a bundled one."
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BundledGifChips(
    bundled: List<String>,
    selection: RefreshGifSelection?,
    onPick: (String) -> Unit
) {
    if (bundled.isEmpty()) return
    Spacer(modifier = Modifier.height(12.dp))
    SettingsFieldLabel(text = "Bundled GIFs")
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        bundled.forEach { name ->
            SettingsChoiceChip(
                label = bundledGifLabel(name),
                selected = selection == RefreshGifSelection.Asset(name),
                onClick = { onPick(name) },
                testTag = "refresh_gif_asset_$name"
            )
        }
    }
}

@Composable
private fun GifSizeControl(
    scaleDraft: Float,
    onScaleDraftChange: (Float) -> Unit,
    onScaleFinished: () -> Unit
) {
    Spacer(modifier = Modifier.height(12.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsFieldLabel(text = "GIF size")
        Text(
            text = "${(scaleDraft * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
    }
    Slider(
        state = rememberBoundSliderState(
            value = scaleDraft,
            steps = GIF_SIZE_STEPS,
            trackRange = RefreshGifScale.MIN..RefreshGifScale.MAX
        ),
        onValueChange = onScaleDraftChange,
        onValueChangeFinished = onScaleFinished,
        modifier = Modifier.testTag("refresh_gif_scale")
    )
    CollapsibleText(
        text = "The GIF lives inside the same pill as every other figure, " +
            "so it can never push a list around — this only chooses how " +
            "much of the pill it fills. The stage above plays your size.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private const val GIF_SIZE_STEPS = 11

/** The three disk answers the GIF panel needs, read together off the main thread. */
private data class GifStoreSnapshot(
    val imported: Boolean,
    val name: String?,
    val bundled: List<String>
)
