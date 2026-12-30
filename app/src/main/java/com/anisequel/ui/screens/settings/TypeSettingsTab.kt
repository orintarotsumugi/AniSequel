package com.anisequel.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.repository.CustomFontStore
import com.anisequel.data.repository.DEFAULT_TITLE_SCROLL_DP_PER_SECOND
import com.anisequel.data.repository.MAX_FONT_SCALE
import com.anisequel.data.repository.MAX_TITLE_SCROLL_DP_PER_SECOND
import com.anisequel.data.repository.MIN_FONT_SCALE
import com.anisequel.data.repository.MIN_TITLE_SCROLL_DP_PER_SECOND
import com.anisequel.data.repository.SystemFont
import com.anisequel.data.repository.ThemePreferences
import com.anisequel.data.repository.ThemeSettings
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.LocalTitleMotion
import com.anisequel.ui.components.MarqueeText
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressivePolygonSegmentedBar
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.SegmentedOption
import com.anisequel.ui.components.expressive.expressiveShape
import com.anisequel.ui.components.rememberBoundSliderState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The Text half of Type & display: the reader's own font, size and title motion.
 *
 * ## Why it is a section body rather than a page
 *
 * Text size and display density were two pages, and inline "Display size" on one
 * of them linked to the other - the code already knew the question was one
 * question. Both now live behind one row on the shelf, so "make everything
 * bigger" has one place to start and a visible choice at the top of it.
 *
 * ## Why every control commits on release
 *
 * A DataStore write per drag tick would put a disk round trip inside the animation
 * the slider is driving.
 *
 * The samples are the point of the section. A size slider without text to look
 * at, or a scroll-speed slider without a long title, asks the reader to set a
 * number and then go find out what it did.
 */
@Composable
internal fun TypeTextSectionBody(
    themePreferences: ThemePreferences,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val themeSettings by themePreferences.settings.collectAsStateWithLifecycle(
        initialValue = ThemeSettings(
            themeMode = com.anisequel.data.repository.ThemeMode.DEFAULT,
            useDynamicColor = true
        )
    )

    var importError by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }

    // `*/*` rather than `font/*`: plenty of document providers do not advertise a
    // font category at all, and a picker that hides every .ttf on the device is
    // worse than one that shows too much. `CustomFontStore` validates the bytes,
    // so the filter would only have been a convenience.
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importError = null
        importing = true
        scope.launch {
            try {
                CustomFontStore.import(context, uri).fold(
                    onSuccess = { font ->
                        themePreferences.setCustomFont(path = font.path, name = font.name)
                    },
                    onFailure = { failure ->
                        importError = failure.message
                            ?: "That file could not be read as a font."
                    }
                )
            } finally {
                // Cancellation used to leave the button disabled forever if the
                // Settings screen left composition during a large copy.
                importing = false
            }
        }
    }

    SettingsScrollColumn(modifier) {
        TextSizeSection(
            themePreferences = themePreferences,
            committedScale = themeSettings.fontScale,
            scope = scope
        )

        Spacer(modifier = Modifier.height(16.dp))
        SectionCard(
            title = "Font",
            icon = AppVectorIcons.TextBold,
            subtitle = "The face every screen is drawn in",
            iconShape = expressiveShape(ExpressiveShapes.diamond)
        ) {
            Text(
                text = themeSettings.customFontName
                    ?.takeIf { it.isNotBlank() && themeSettings.customFontPath != null }
                    ?: if (themeSettings.customFontPath != null) {
                        "Imported font"
                    } else {
                        "${themeSettings.systemFont.displayName} system font"
                    },
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(2.dp))
            CollapsibleText(
                text = when {
                    CustomFontStore.isDownloaded(themeSettings.customFontPath) ->
                        "Downloaded from Google Fonts and kept in the app's own storage, " +
                            "so switching away and back does not download it again."
                    themeSettings.customFontPath != null ->
                        "Imported into the app, so it survives the file being moved or " +
                            "the app that supplied it being uninstalled."
                    else ->
                        "Import a .ttf or .otf file, or download a family below. " +
                            "Either choice is copied into the app, not linked."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // The five faces Android ships for an app to ask for by name. This is
            // the choice that applies to every screen immediately; an imported
            // file replaces it until it is removed, and the system choice stays
            // underneath so removing the file returns to it rather than to
            // Default.
            Spacer(modifier = Modifier.height(12.dp))
            SettingsFieldLabel(text = "System font")
            Spacer(modifier = Modifier.height(8.dp))
            ExpressivePolygonSegmentedBar(
                options = SystemFont.entries.map { SegmentedOption(label = it.displayName) },
                selectedIndex = SystemFont.entries.indexOf(themeSettings.systemFont),
                onSelect = { index ->
                    scope.launch {
                        themePreferences.setSystemFont(SystemFont.entries[index])
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("system_font_row")
            )
            Spacer(modifier = Modifier.height(6.dp))
            CollapsibleText(
                text = "Default, Sans Serif, Serif, Monospace and Cursive are the " +
                    "faces the system already has, so every one renders on every " +
                    "device. An imported file replaces this choice until you remove it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            AnimatedVisibility(
                visible = importing,
                enter = fadeIn(animationSpec = ExpressiveMotion.FastEffects) +
                    scaleIn(animationSpec = ExpressiveMotion.FastSpatial),
                exit = fadeOut(animationSpec = ExpressiveMotion.FastEffects) +
                    scaleOut(animationSpec = ExpressiveMotion.FastSpatial)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("font_import_loading")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressiveLoadingIndicator(
                            modifier = Modifier.testTag("font_import_indicator"),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Loading font",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Checking the file and applying it to the preview.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = importError != null,
                enter = fadeIn(animationSpec = ExpressiveMotion.FastEffects),
                exit = fadeOut(animationSpec = ExpressiveMotion.FastEffects)
            ) {
                importError?.let { message ->
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("font_import_error")
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsButton(
                    text = "Choose a font file",
                    variant = SettingsButtonVariant.Tonal,
                    onClick = {
                        runCatching { picker.launch(arrayOf("*/*")) }
                            .onFailure {
                                importError = "No file picker is available on this device."
                            }
                    },
                    enabled = !importing,
                    modifier = Modifier.testTag("import_font_button")
                )
                if (themeSettings.customFontPath != null) {
                    SettingsButton(
                        text = "Use the system font",
                        variant = SettingsButtonVariant.Text,
                        onClick = {
                            importError = null
                            scope.launch {
                                CustomFontStore.clear(context)
                                themePreferences.setCustomFont(path = null, name = null)
                            }
                        },
                        enabled = !importing
                    )
                }
            }
        }

        DownloadableFontSection(
            themePreferences = themePreferences,
            currentFontPath = themeSettings.customFontPath
        )

        TitleMotionSection(
            themePreferences = themePreferences,
            committedSpeed = themeSettings.titleScrollDpPerSecond,
            scope = scope
        )
    }
}

@Composable
private fun TextSizeSection(
    themePreferences: ThemePreferences,
    committedScale: Float,
    scope: CoroutineScope
) {
    // Draft state so the drag is smooth and the sample follows the finger; the
    // DataStore write happens once, when the thumb is released. Saved as well as
    // keyed: a rotation while the thumb is down restored the preference but lost the
    // draft, so the sample and the percentage snapped back to the stored size under
    // a finger that had not lifted - the same fault the Interface page's bar-lift
    // slider already records.
    var draft by rememberSaveable(committedScale) {
        mutableStateOf(committedScale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE))
    }
    val ratio = if (committedScale > 0f) draft / committedScale else 1f

    // The sample is re-styled at the draft ratio below, not scaled in the draw
    // phase. The draw-phase version needed a reserved-height spacer to stop the
    // scaled sample drawing across the slider at 175%, and that spacer had two
    // faults of its own: below 100% the layout stayed full-height while the
    // drawn text shrank (a dead strip under the sample), and the reserved
    // height jumped in after the first measure landed. Two lines restyled per
    // tick cost nothing next to the whole-page relayout that fear was about,
    // and the reflow is the honest preview: at a larger size the real app wraps
    // at exactly these breaks, because its styles grow the same way.
    //
    // The ratio is read directly, not through a spring. The version here animated
    // *toward* `ratio`, and `ratio` moves on every tick of the thumb - which is the
    // pattern `AGENTS.md` §3 forbids, the one that made the dashboard counter
    // restart constantly: a spring re-aimed each frame lags the finger it is supposed
    // to be following and never settles while the drag runs. A slider is the finger.
    // Only a value that changes discretely - a preset, the reset button, the
    // committed scale landing - is worth animating toward, and those arrive through
    // `draft`, which is already the source of this number.

    SectionCard(
        title = "Text size",
        icon = AppVectorIcons.Tune,
        subtitle = "Scales every text style in the app",
        // A four-sided cookie on the tile: a fixed square is the one surface a
        // RoundedPolygon may outline - see ExpressiveShapes.
        iconShape = expressiveShape(ExpressiveShapes.cookie)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${(draft * 100).roundToInt()}%",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            // Appearing and disappearing on a threshold, so it animates rather
            // than popping a button into a row the reader is already dragging.
            //
            // Compared as the *percentage the label shows*, not as a float. A
            // slider lands on `start + i * span / (steps + 1)`, and a five percent
            // step is not representable in binary: the tick that reads "100%" is
            // 1.0000000149, so `draft != 1f` stayed true at the default size and the
            // reset link sat there describing a modification that was not one - the
            // same fault `ThemeHub` records for "Reset appearance".
            AnimatedVisibility(
                visible = (draft * 100f).roundToInt() != 100,
                enter = fadeIn(animationSpec = ExpressiveMotion.FastEffects) +
                    scaleIn(
                        initialScale = 0.9f,
                        animationSpec = ExpressiveMotion.FastSpatial
                    ),
                exit = fadeOut(animationSpec = ExpressiveMotion.FastEffects) +
                    scaleOut(
                        targetScale = 0.9f,
                        animationSpec = ExpressiveMotion.FastSpatial
                    )
            ) {
                SettingsButton(
                    text = "Reset",
                    variant = SettingsButtonVariant.Text,
                    onClick = {
                        draft = 1f
                        scope.launch { themePreferences.setFontScale(1f) }
                    }
                )
            }
        }

        // The sample styles are the *committed* scale's (the root theme has
        // applied them), so multiplying by the draft/committed ratio shows the
        // would-be size live without waiting for the release write - and
        // without rebuilding the whole type scale every frame.
        Column(modifier = Modifier.fillMaxWidth()) {
            SampleLine(
                text = "A long title scrolls here, so nothing is cut",
                base = MaterialTheme.typography.titleLarge,
                scale = ratio
            )
            SampleLine(
                text = "Body text at the same size, because a bigger title without " +
                    "bigger reading text would be half a setting.",
                base = MaterialTheme.typography.bodyMedium,
                scale = ratio
            )
        }

        Slider(
            state = rememberBoundSliderState(
                value = draft,
                // 75% to 175% in fives: 21 sizes, so 19 stops between the ends.
                steps = 19,
                trackRange = MIN_FONT_SCALE..MAX_FONT_SCALE
            ),
            onValueChange = { draft = it },
            onValueChangeFinished = {
                val target = draft
                scope.launch { themePreferences.setFontScale(target) }
            },
            // The stops are five percent apart, and the ends are what widened
            // (see MIN/MAX_FONT_SCALE): the span is a range a reader can actually
            // read half a dense list at and, at the top, a genuinely large size
            // rather than 140% and a shrug.
            //
            // `stateDescription` because the platform reads the raw 0.75-1.75
            // fraction, and "0.95" is not a text size a person can judge.
            modifier = Modifier
                .semantics {
                    stateDescription = "${(draft * 100).roundToInt()} percent"
                }
                .testTag("text_size_slider")
        )
    }
}

@Composable
private fun SampleLine(
    text: String,
    base: androidx.compose.ui.text.TextStyle,
    scale: Float = 1f
) {
    Text(
        text = text,
        style = if (scale == 1f || base.fontSize == androidx.compose.ui.unit.TextUnit.Unspecified) {
            base
        } else {
            base.copy(
                fontSize = base.fontSize * scale,
                lineHeight = base.lineHeight * scale
            )
        },
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(vertical = 4.dp)
    )
}

@Composable
private fun TitleMotionSection(
    themePreferences: ThemePreferences,
    committedSpeed: Float,
    scope: CoroutineScope
) {
    // Saved as well as keyed, for the rotation reason the text-size draft records.
    var draft by rememberSaveable(committedSpeed) {
        mutableStateOf(
            committedSpeed.coerceIn(
                MIN_TITLE_SCROLL_DP_PER_SECOND,
                MAX_TITLE_SCROLL_DP_PER_SECOND
            )
        )
    }

    SectionCard(
        title = "Long titles",
        icon = AppVectorIcons.SectionMotion,
        subtitle = "Scroll a name that does not fit instead of cutting it"
    ) {
        CollapsibleText(
            text = "A title too long for its row scrolls once it has rested, at the " +
                "speed below. Titles that fit stay still.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))

        // The sample uses the draft speed directly, so the slider's effect is the
        // thing moving in front of the reader rather than a number. The motion style
        // still decides whether anything moves at all - a sample that scrolled under
        // Instant would promise a behaviour the app does not have.
        MarqueeText(
            text = "That Time I Got Reincarnated as a Slime Season 3 Part 2",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("title_scroll_sample"),
            motion = LocalTitleMotion.current.copy(velocity = draft.dp)
        )
        if (!LocalTitleMotion.current.animates) {
            Text(
                text = "Motion style is Instant, so titles stay still in the app.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${draft.roundToInt()} dp/s",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            AnimatedVisibility(
                // Rounded to the dp/s the label prints, for the reason the text-size
                // slider records: this track has no steps, so a drag that lands back
                // on 60 dp/s lands on 60.000004 and the reset link stayed on screen
                // over its own default.
                visible = draft.roundToInt() != DEFAULT_TITLE_SCROLL_DP_PER_SECOND.roundToInt(),
                enter = fadeIn(animationSpec = ExpressiveMotion.FastEffects) +
                    scaleIn(
                        initialScale = 0.9f,
                        animationSpec = ExpressiveMotion.FastSpatial
                    ),
                exit = fadeOut(animationSpec = ExpressiveMotion.FastEffects) +
                    scaleOut(
                        targetScale = 0.9f,
                        animationSpec = ExpressiveMotion.FastSpatial
                    )
            ) {
                SettingsButton(
                    text = "Reset",
                    variant = SettingsButtonVariant.Text,
                    onClick = {
                        draft = DEFAULT_TITLE_SCROLL_DP_PER_SECOND
                        scope.launch {
                            themePreferences.setTitleScrollSpeed(
                                DEFAULT_TITLE_SCROLL_DP_PER_SECOND
                            )
                        }
                    }
                )
            }
        }

        Slider(
            state = rememberBoundSliderState(
                value = draft,
                trackRange = MIN_TITLE_SCROLL_DP_PER_SECOND..MAX_TITLE_SCROLL_DP_PER_SECOND
            ),
            onValueChange = { draft = it },
            onValueChangeFinished = {
                val target = draft
                scope.launch { themePreferences.setTitleScrollSpeed(target) }
            },
            // Same reason as the text-size slider: the raw value is dp/s, which
            // the platform would not read out at all helpfully.
            modifier = Modifier
                .semantics {
                    stateDescription = "${draft.roundToInt()} dp per second"
                }
                .testTag("title_scroll_slider")
        )
    }
}
