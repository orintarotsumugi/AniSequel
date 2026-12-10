package com.anisequel.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.CustomRefreshGifStore
import com.anisequel.data.repository.MotionStyle
import com.anisequel.data.repository.ThemePreferences
import com.anisequel.data.repository.ThemeSettings
import com.anisequel.domain.ui.RefreshAnimationStyle
import com.anisequel.domain.ui.bundledGifLabel
import com.anisequel.domain.ui.RefreshGifScale
import com.anisequel.domain.ui.RefreshGifSelection
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.expressiveShape
import com.anisequel.ui.components.refresh.RefreshAnimationRenderer
import com.anisequel.ui.components.rememberBoundSliderState
import com.anisequel.ui.components.rememberIsResumed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
 * draw on the next pull, because both hosts call
 * [RefreshAnimationRenderer]; the motion sample one page over makes the
 * same promise for its springs.
 *
 * The stage is one-shot and replay-on-tap, never an infinite loop: a sample
 * that never stops is a screen that never settles, and leaving the page
 * disposes both the driver and the renderer's clock with it. Under
 * [MotionStyle.INSTANT] there is no travel to play, so the stage shows the
 * figure at rest-full and refreshing-briefly without pretending a spring
 * ran - the same still answer the loading indicator gives that style.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RefreshAnimationSection(
    themePreferences: ThemePreferences,
    settings: ThemeSettings,
    scope: CoroutineScope
) {
    val selected = settings.refreshAnimationStyle
    val selection = settings.refreshGifSelection
    var scaleDraft by remember(settings.refreshGifScale) {
        mutableFloatStateOf(RefreshGifScale.clamp(settings.refreshGifScale))
    }
    // Every chip tap replays the stage — including tapping the style that
    // is already selected. Tapping the current chip used to be a no-op
    // (the `style != selected` guard below), so the first tap on a style
    // whose one-shot preview had already played unseen (the section sat
    // below the fold when the page opened) showed nothing at all.
    var previewRun by remember { mutableIntStateOf(0) }

    SectionCard(
        title = "Pull to refresh",
        icon = AppVectorIcons.Refresh,
        subtitle = "The figure every list refreshes with",
        iconContainer = MaterialTheme.colorScheme.secondaryContainer,
        iconContent = MaterialTheme.colorScheme.onSecondaryContainer,
        iconShape = expressiveShape(ExpressiveShapes.cookie)
    ) {
        RefreshAnimationPreview(
            style = selected,
            run = previewRun,
            onReplayRequest = { previewRun++ },
            customGifScale = if (selected == RefreshAnimationStyle.CUSTOM_GIF) scaleDraft else null
        )
        Spacer(modifier = Modifier.height(12.dp))

        // A wrapping row for the reason the motion picker's is: a scrolling
        // row hides styles off the right edge on a phone, and "Pixel Dog was
        // removed" is the bug report that follows. Seven styles at chip
        // width wrap to two or three rows - all of them visible at once.
        // Grouped on its own tonal surface with breathing room: loose
        // chips straight against the stage and the blurb read as
        // overlapping the neighbouring UI, glyphs and all.
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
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
                        // will. Progress is pinned at the threshold so every
                        // figure shows its arrived form, and there is no
                        // refreshing clock in a chip.
                        RefreshAnimationRenderer(
                            style = style,
                            progress = { 1f },
                            refreshing = { false },
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        if (style != selected) {
                            scope.launch { themePreferences.setRefreshAnimationStyle(style) }
                        }
                        previewRun++
                    },
                    testTag = "refresh_style_${style.storageValue}",
                    onClickLabel = "Use the ${style.displayName} pull-to-refresh animation"
                )
            }
        }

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
            selected = selected,
            selection = selection,
            scaleDraft = scaleDraft,
            onScaleDraftChange = { scaleDraft = RefreshGifScale.clamp(it) },
            onScaleFinished = {
                scope.launch { themePreferences.setRefreshGifScale(scaleDraft) }
            },
            // A GIF pick is a preview event too: adding or tapping a GIF
            // while the style is already My GIF changed nothing the stage
            // played (its effect keys on style), so the new figure sat
            // unseen until the stage happened to be tapped.
            onPreviewReplay = { previewRun++ },
            themePreferences = themePreferences,
            scope = scope
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RefreshGifControls(
    selected: RefreshAnimationStyle,
    selection: RefreshGifSelection?,
    scaleDraft: Float,
    onScaleDraftChange: (Float) -> Unit,
    onScaleFinished: () -> Unit,
    onPreviewReplay: () -> Unit,
    themePreferences: ThemePreferences,
    scope: CoroutineScope
) {
    val context = LocalContext.current
    var hasImported by remember { mutableStateOf(CustomRefreshGifStore.hasImported(context)) }
    var importedName by remember { mutableStateOf(CustomRefreshGifStore.importedName(context)) }
    var bundled by remember { mutableStateOf<List<String>>(emptyList()) }
    var gifMessage by remember { mutableStateOf<String?>(null) }
    var gifMessageIsError by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        bundled = withContext(Dispatchers.IO) { CustomRefreshGifStore.bundledNames(context) }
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
                    onPreviewReplay()
                },
                onFailure = { failure ->
                    gifMessage = failure.message ?: "That GIF couldn't be used — nothing was changed."
                    gifMessageIsError = true
                }
            )
        }
    }

    val showGifControls = selected == RefreshAnimationStyle.CUSTOM_GIF ||
        selection != null || hasImported || bundled.isNotEmpty()
    if (!showGifControls) return

    Spacer(modifier = Modifier.height(14.dp))
    Text(
        text = "My GIF",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = gifStatusText(selection, importedName, hasImported),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = {
                gifPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            modifier = Modifier.testTag("refresh_gif_add")
        ) {
            Text("Add your GIF")
        }
        if (hasImported) {
            TextButton(
                onClick = {
                    // File deletion off the main thread; the state flips
                    // land when it completes, a beat later.
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            CustomRefreshGifStore.deleteImported(context)
                        }
                        hasImported = false
                        importedName = null
                        if (selection is RefreshGifSelection.Imported) {
                            themePreferences.setRefreshGifSelection(null)
                        }
                        gifMessage = "Your GIF was removed."
                        gifMessageIsError = false
                        onPreviewReplay()
                    }
                },
                modifier = Modifier.testTag("refresh_gif_remove")
            ) {
                Text("Remove")
            }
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

private fun gifStatusText(
    selection: RefreshGifSelection?,
    importedName: String?,
    hasImported: Boolean
): String = when (val current = selection) {
    RefreshGifSelection.Imported ->
        "Playing your GIF${importedName?.let { " · $it" } ?: ""}"
    is RefreshGifSelection.Asset ->
        "Playing bundled GIF · ${bundledGifLabel(current.name)}"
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

/**
 * One stage that plays pull, refresh and settle for [style].
 *
 * The driver is one [Animatable] for the pull and one boolean for the
 * refreshing leg, sequenced pull -> hold-refreshing -> release. Both are
 * read by the renderer behind lambdas, so the stage's frame-by-frame work
 * stays in the draw pass. The pill's own travel (parked above its place at
 * rest, seated at the threshold) is read in its `graphicsLayer`, mirroring
 * the real indicator's arithmetic at stage scale.
 */
@Composable
internal fun RefreshAnimationPreview(
    style: RefreshAnimationStyle,
    run: Int,
    onReplayRequest: () -> Unit,
    customGifScale: Float? = null
) {
    val pull = remember(style) { Animatable(0f) }
    var refreshing by remember(style) { mutableStateOf(false) }
    val resumed = rememberIsResumed()
    val instant = ExpressiveMotion.speed == MotionStyle.INSTANT

    LaunchedEffect(style, run, resumed, instant) {
        if (!resumed) return@LaunchedEffect
        try {
            refreshing = false
            pull.snapTo(0f)
            if (instant) {
                // No travel to show: arrive, refresh briefly, leave. The
                // pauses keep the sequence legible as three states instead
                // of one frame flashing all of them.
                delay(PREVIEW_REST_MILLIS)
                pull.snapTo(1f)
                refreshing = true
                delay(PREVIEW_REFRESH_MILLIS)
                refreshing = false
                pull.snapTo(0f)
            } else {
                // The shared spatial tokens, not a copy of their numbers -
                // the same rule the motion sample states for its springs.
                pull.animateTo(1f, ExpressiveMotion.DefaultSpatial)
                refreshing = true
                delay(PREVIEW_REFRESH_MILLIS)
                refreshing = false
                pull.animateTo(0f, ExpressiveMotion.DefaultSpatial)
            }
        } finally {
            // A page left mid-playback cancels this effect; leaving the
            // driver parked at "refreshing" would hand the next entry a
            // stage already spinning before its first frame.
            refreshing = false
            if (pull.value != 0f) pull.snapTo(0f)
        }
    }

    val parkedPx = with(LocalDensity.current) { PREVIEW_TRAVEL.dp.toPx() }
    val skeleton = MaterialTheme.colorScheme.surfaceContainerHighest
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClickLabel = "Replay the ${style.displayName} preview") {
                onReplayRequest()
            }
            .testTag("refresh_animation_preview")
    ) {
        Column(
            // Top padding exceeds the pill's 28dp parked travel: at 14dp
            // the arriving pill drew over the stage's top edge and read as
            // overlapping the card title above it.
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 34.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        // Read in the draw phase: the pill's ride down is the
                        // pull's own progress, and a layout read would
                        // recompose the stage every frame of it.
                        val fraction = pull.value.coerceIn(0f, 1f)
                        translationY = (fraction - 1f) * parkedPx
                        alpha = when {
                            refreshing -> 1f
                            fraction <= 0f -> 0f
                            fraction < 0.25f -> fraction / 0.25f
                            else -> 1f
                        }
                    }
                    .size(48.dp)
                    .shadow(elevation = 4.dp, shape = CircleShape)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                RefreshAnimationRenderer(
                    style = style,
                    progress = { pull.value },
                    refreshing = { refreshing },
                    modifier = Modifier.size(36.dp),
                    customGifScale = customGifScale
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            // Two skeleton rows under the pill: enough of a list to read as
            // "the content this would pull", without pretending to be one.
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(12.dp)
                    .clip(ExpressiveShapes.pill)
                    .background(skeleton)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.52f)
                    .height(12.dp)
                    .clip(ExpressiveShapes.pill)
                    .background(skeleton)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = AppVectorIcons.Refresh,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Tap the stage or a style to watch ${style.displayName} again",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private const val PREVIEW_TRAVEL = 28
private const val PREVIEW_REST_MILLIS = 350L
private const val PREVIEW_REFRESH_MILLIS = 1_250L
