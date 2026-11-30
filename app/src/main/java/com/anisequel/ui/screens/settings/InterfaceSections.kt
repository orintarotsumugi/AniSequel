package com.anisequel.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.repository.InterfacePreferences
import com.anisequel.domain.card.CardDesign
import com.anisequel.domain.card.CardSize
import com.anisequel.domain.card.MediaCardStyle
import com.anisequel.domain.ui.AppLayout
import com.anisequel.domain.ui.PosterSource
import com.anisequel.domain.ui.posterSourceSwitchPrompt
import com.anisequel.domain.ui.HomeSequelStyle
import com.anisequel.domain.ui.LibraryViewMode
import com.anisequel.domain.ui.NavBarLift
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.components.rememberBoundSliderState
import com.anisequel.ui.navigation.MainTab
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The bodies behind the Interface page's shelf - one part per file section.
 *
 * Every card here used to sit in `InterfaceTab.kt`, stacked in one scroll. They were
 * moved, not rewritten: the controls, their tags and the preferences they write are
 * unchanged. The reason for the move is in [InterfaceTab]'s documentation - the page
 * had become six previews deep before it reached the control a reader came for.
 *
 * The rule that put these choices on the Interface page in the first place still
 * holds one level down: a part whose decision is only judgeable by looking at it (a
 * card, a layout, a bar gap, a motion feel) gets a sample above its picker, and the
 * sample is drawn by the component the app actually uses rather than a drawing of it.
 */

/**
 * Shelf or classic, the bar's gap and the Home rail.
 *
 * The rail switch stays beside the layout picker rather than moving to the sequel
 * sub-page: it is gated on the new layout, and a setting whose dependency is on a
 * different page is a switch that appears not to work.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InterfaceLayoutSection(
    interfacePreferences: InterfacePreferences,
    previewEntries: List<MediaListEntryItem>,
    /**
     * The bar the phone preview should draw.
     *
     * The preview used to draw four fixed glyphs, so a reader who had turned the tier
     * tab off met it again in the drawing of the bar they had just shortened. The list
     * is the one the real bar is built from, so the two cannot disagree.
     */
    barTabs: List<MainTab>
) {
    val scope = rememberCoroutineScope()
    val interfaceSettings by interfacePreferences.settings.collectAsStateWithLifecycle(
        initialValue = InterfacePreferences.InterfaceSettings()
    )
    // The slider's live value while the finger is down. The preview above reads
    // this, not the preference, so dragging moves the mini bar immediately; the
    // preference is written once on release rather than on every tick, because a
    // DataStore write per frame would make the drag the thing that stutters.
    // Saved as well as keyed: a rotation while the thumb is down kept the
    // preference but lost the draft, so the mini previews snapped back to the
    // stored value under a finger that had not lifted. The key still resets the
    // draft when an external write (Reset, or the preference after release)
    // changes the stored value.
    var liftDraft by rememberSaveable(interfaceSettings.mainBarLift) {
        mutableStateOf(interfaceSettings.mainBarLift.toFloat())
    }
    SettingsScrollColumn {
        SectionCard(
            // Not "App layout": that is the header above this card now, and a card
            // title repeating the screen's own title is the stacking this page just
            // stopped doing one level up.
            title = "Layout and bar",
            icon = AppVectorIcons.Settings,
            subtitle = "Classic is untouched. New look changes Home and Library; " +
                "the Info page is its own choice below."
        ) {
            AppLayoutPreviews(
                selected = interfaceSettings.layout,
                entries = previewEntries,
                onSelect = { option ->
                    if (option != interfaceSettings.layout) {
                        scope.launch { interfacePreferences.setLayout(option) }
                    }
                },
                modifier = Modifier.testTag("app_layout_row"),
                barLift = NavBarLift.clamp(liftDraft.roundToInt())
            )

            // A second, independent choice rather than a third value on the layout
            // picker above: wanting the new Home and the classic title page is a
            // real preference, and folding the two together would make it
            // unexpressible. The previews draw the two pages' *shape* - hero,
            // stats, cards - so the switch is understood before it is tapped.
            Spacer(modifier = Modifier.height(16.dp))
            SettingsFieldLabel(text = "Info page")
            Spacer(modifier = Modifier.height(8.dp))
            InfoPageStylePreviews(
                selected = interfaceSettings.infoPageStyle,
                onSelect = { option ->
                    if (option != interfaceSettings.infoPageStyle) {
                        scope.launch { interfacePreferences.setInfoPageStyle(option) }
                    }
                },
                modifier = Modifier.testTag("info_page_style_row")
            )
            Spacer(modifier = Modifier.height(6.dp))
            CollapsibleText(
                text = "Classic keeps the title page exactly as it shipped: one card per " +
                    "section under a collapsing hero. Nova draws the key art full-bleed, " +
                    "puts the poster and title in a lockup with the status capsule, and " +
                    "leads with the score, popularity, favourites and length before the " +
                    "synopsis. Both pages use the same AniList data and the same entry " +
                    "editor, and this choice does not move the Home or Library layout.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsFieldLabel(text = "Bottom bar lift")
                Text(
                    text = "${NavBarLift.clamp(liftDraft.roundToInt())} dp",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                // Bound, not owned: Reset writes this preference back to zero from
                // elsewhere, and a state that only read its first value would leave
                // the thumb where the reader left it.
                state = rememberBoundSliderState(
                    value = liftDraft,
                    // One tick every 2dp between 0 and 24. The divisor is the step,
                    // not a hand-written 11, so changing the range above keeps the
                    // ticks honest.
                    steps = ((NavBarLift.MAX_DP - NavBarLift.MIN_DP) / NavBarLift.STEP_DP - 1)
                        .coerceAtLeast(0),
                    trackRange = NavBarLift.MIN_DP.toFloat()..NavBarLift.MAX_DP.toFloat()
                ),
                onValueChange = { liftDraft = it },
                onValueChangeFinished = {
                    val lift = NavBarLift.clamp(liftDraft.roundToInt())
                    scope.launch { interfacePreferences.setMainBarLift(lift) }
                },
                modifier = Modifier.testTag("main_bar_lift_slider")
            )
            CollapsibleText(
                text = "The mini layouts above move with the slider, and the phone " +
                    "below shows the real gap from 0 to ${NavBarLift.MAX_DP} dp. " +
                    "The real bar floats this far above the bottom edge, and every " +
                    "list keeps room for it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            BottomBarLiftPreview(liftDp = liftDraft.roundToInt(), tabs = barTabs)

            Spacer(modifier = Modifier.height(8.dp))
            SwitchRow(
                title = "Continue Watching rail",
                // A disabled switch says *why* here, like the Seasonal page's
                // dependent controls: "on" + grey without a sentence reads as a
                // setting that broke, not as one waiting for the layout above.
                subtitle = if (interfaceSettings.layout == AppLayout.NOVA) {
                    "Show in-progress anime above the sequel feed on the new Home."
                } else {
                    "Only the new Home has this rail. Choose New look above to use it."
                },
                checked = interfaceSettings.showContinueRail,
                enabled = interfaceSettings.layout == AppLayout.NOVA,
                onCheckedChange = { show ->
                    scope.launch { interfacePreferences.setShowContinueRail(show) }
                },
                modifier = Modifier.testTag("show_continue_rail_switch")
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

/** How the sequel feed draws each title: rows, cards or banners. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InterfaceSequelSection(
    interfacePreferences: InterfacePreferences,
    previewEntries: List<MediaListEntryItem>
) {
    val scope = rememberCoroutineScope()
    val interfaceSettings by interfacePreferences.settings.collectAsStateWithLifecycle(
        initialValue = InterfacePreferences.InterfaceSettings()
    )

    SettingsScrollColumn {
        SectionCard(
            title = "Feed shape",
            icon = AppVectorIcons.ViewGrid,
            subtitle = interfaceSettings.homeSequelStyle.blurb
        ) {
            SequelStylePreview(
                style = interfaceSettings.homeSequelStyle,
                entries = previewEntries
            )

            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_sequel_style_row")
            ) {
                HomeSequelStyle.entries.forEach { option ->
                    ExpressiveStateChip(
                        label = option.displayName,
                        selected = option == interfaceSettings.homeSequelStyle,
                        onClick = {
                            if (option != interfaceSettings.homeSequelStyle) {
                                scope.launch {
                                    interfacePreferences.setHomeSequelStyle(option)
                                }
                            }
                        },
                        minTouchTargetHeight = 48.dp,
                        role = Role.RadioButton,
                        onClickLabel = "Draw Home sequels as ${option.displayName}",
                        modifier = Modifier.testTag("home_sequel_style_${option.storageValue}")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

/**
 * How the Library draws the list, with a sample of the chosen mode.
 *
 * A card style and a library view are two decisions, not one: the style changes the
 * shape of a card everywhere it appears, the view changes how many of them share a
 * row. They are on separate sub-pages for that reason, even though both previews are
 * made of the reader's own covers.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InterfaceLibrarySection(
    interfacePreferences: InterfacePreferences,
    previewEntries: List<MediaListEntryItem>
) {
    val scope = rememberCoroutineScope()
    val interfaceSettings by interfacePreferences.settings.collectAsStateWithLifecycle(
        initialValue = InterfacePreferences.InterfaceSettings()
    )

    SettingsScrollColumn {
        SectionCard(
            title = "Grid and rows",
            icon = AppVectorIcons.ViewGrid,
            subtitle = interfaceSettings.libraryView.blurb
        ) {
            // The preview comes first, as it does on Home sequels: the reader sees
            // the shape the current choice produces before a wall of other names
            // asks them to compare it. It also stops the card's own subtitle
            // - which is the chosen mode's blurb - from being repeated a second time
            // in the paragraph below the chips.
            val mode = interfaceSettings.libraryView
            LibraryViewPreview(
                mode = mode,
                entries = previewEntries
            )

            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_view_row")
            ) {
                LibraryViewMode.entries.forEach { option ->
                    ExpressiveStateChip(
                        label = option.displayName,
                        selected = option == interfaceSettings.libraryView,
                        onClick = {
                            if (option != interfaceSettings.libraryView) {
                                scope.launch { interfacePreferences.setLibraryView(option) }
                            }
                        },
                        minTouchTargetHeight = 48.dp,
                        role = Role.RadioButton,
                        onClickLabel = "Draw the library as ${option.displayName}",
                        modifier = Modifier.testTag("library_view_${option.storageValue}")
                    )
                }
            }

            // What the chosen view does *not* share with the card design. The two
            // used to fight: card size added a column to this grid, so "Big cards"
            // picked here could draw three across. The view owns the columns and the
            // caption policy now, and saying so here is cheaper than discovering it.
            // The mode's blurb is the card's subtitle, so it is not repeated here.
            CollapsibleText(
                text = when (mode) {
                    LibraryViewMode.LIST,
                    LibraryViewMode.GROUPED,
                    LibraryViewMode.TABLE ->
                        "A row is the layout in this mode, so the card design only " +
                            "changes the thumbnail and the type beside it."
                    LibraryViewMode.COVERS ->
                        "Cover wall is caption-free on purpose: the artwork names the " +
                            "title and the progress badge is the only thing printed " +
                            "on it, whatever the card design says."
                    LibraryViewMode.SHELF ->
                        "A strip of compact covers with no caption, for scanning a " +
                            "long list quickly."
                    else ->
                        "This view decides how many covers share a row and whether " +
                            "a caption is printed. The card design changes each " +
                            "card's type and cover shape; it cannot add or remove a " +
                            "column from this grid."
                } + " The choice follows the cards onto a profile's list too.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

/**
 * The card's own group on the Interface shelf: the preview, its three screens and
 * the reset.
 *
 * ## Why this is a group and no longer a shelf
 *
 * The three parts used to sit one level below a "Card design" row, which made this
 * the only four-level stack in Settings and stacked three titles before a control.
 * The intermediate level held nothing but three rows and this preview, so it is
 * gone: the parts are rows here, and the preview - the one thing that level was
 * worth - is drawn above them, where a reader choosing a style is already looking.
 *
 * ## Why the explanatory line is not padding
 *
 * "Card design" sounds like it owns the Library's layout, and it does not: the
 * Library view decides the columns and whether a mode prints captions at all, and
 * this decides only what each card is made of. Saying so here is cheaper than a
 * reader discovering it after choosing Big cards and finding three across.
 *
 * ## Why the reset stays here
 *
 * It resets every part - the frame, the two type scales and the source - so a
 * button inside one of them would be a button that clears controls the reader
 * cannot see from there.
 */
@Composable
internal fun CardDesignGroup(
    interfacePreferences: InterfacePreferences,
    previewEntries: List<MediaListEntryItem>,
    barTabs: List<MainTab>,
    onOpen: (InterfaceSection) -> Unit
) {
    val scope = rememberCoroutineScope()
    val style by interfacePreferences.cardStyle.collectAsStateWithLifecycle(
        initialValue = MediaCardStyle.DEFAULT
    )
    val interfaceSettings by interfacePreferences.settings.collectAsStateWithLifecycle(
        initialValue = InterfacePreferences.InterfaceSettings()
    )
    val design = interfaceSettings.cardDesign

    SettingsSectionLabel(text = "Cards", compact = true)
    CollapsibleText(
        text = "These three screens change the card itself: its frame, the words " +
            "on it and the art behind them. They never change the Library's chosen " +
            "view - its column count, and a caption-free mode such as Cover wall, " +
            "stay exactly as the Library page set them - so a card can be restyled " +
            "without the list rearranging under it.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    CardDesignPreview(
        style = style,
        design = design,
        entries = previewEntries,
        viewMode = interfaceSettings.libraryView,
        barTabs = barTabs
    )
    SettingsHubGroup(
        entries = listOf(
            InterfaceSection.CARD_SHAPE.shelfEntry(onOpen),
            InterfaceSection.CARD_TEXT.shelfEntry(onOpen),
            InterfaceSection.CARD_POSTER.shelfEntry(onOpen)
        )
    )
    // "Card design" is the whole group, and the group's own reset has to reset
    // all of it: the frame (style), the proportions and corners, the two type
    // scales and the source of the art. It used to write only
    // `CardDesign.DEFAULT`, so changing the style or the poster source and then
    // pressing "Reset card design" left both in place - and when those were the
    // only changes, the button was disabled and there was no reset at all.
    val styleChanged = style != MediaCardStyle.DEFAULT
    val sourceChanged = interfaceSettings.posterSource != PosterSource.DEFAULT
    SettingsButton(
        text = "Reset card design",
        icon = AppVectorIcons.Refresh,
        variant = SettingsButtonVariant.Outlined,
        // Disabled rather than hidden: a control that vanishes leaves the reader
        // wondering whether the page lost a feature.
        enabled = design != CardDesign.DEFAULT || styleChanged || sourceChanged,
        onClick = {
            scope.launch {
                if (styleChanged) interfacePreferences.setCardStyle(MediaCardStyle.DEFAULT)
                if (sourceChanged) interfacePreferences.setPosterSource(PosterSource.DEFAULT)
                interfacePreferences.setCardDesign(CardDesign.DEFAULT)
            }
        },
        modifier = Modifier.testTag("card_design_reset")
    )
}

/** Style and cover shape: the two answers that only change what a card's frame is. */
@Composable
internal fun CardShapeSection(
    interfacePreferences: InterfacePreferences,
    previewEntries: List<MediaListEntryItem>,
    barTabs: List<MainTab>
) {
    val scope = rememberCoroutineScope()
    val style by interfacePreferences.cardStyle.collectAsStateWithLifecycle(
        initialValue = MediaCardStyle.DEFAULT
    )
    val interfaceSettings by interfacePreferences.settings.collectAsStateWithLifecycle(
        initialValue = InterfacePreferences.InterfaceSettings()
    )
    val design = interfaceSettings.cardDesign

    SettingsScrollColumn {
        CardShapePart(
            style = style,
            design = design,
            entries = previewEntries,
            viewMode = interfaceSettings.libraryView,
            barTabs = barTabs,
            onStyle = { option ->
                if (option != style) {
                    scope.launch { interfacePreferences.setCardStyle(option) }
                }
            },
            onSize = { option ->
                if (option != design.size) {
                    scope.launch { interfacePreferences.setCardDesign(design.copy(size = option)) }
                }
            },
            onCorner = { radius ->
                scope.launch {
                    interfacePreferences.setCardDesign(design.copy(cornerRadius = radius))
                }
            }
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
}

/** The words a card prints, on their own screen so the previews get the height. */
@Composable
internal fun CardTextSection(
    interfacePreferences: InterfacePreferences,
    previewEntries: List<MediaListEntryItem>,
    barTabs: List<MainTab>
) {
    val scope = rememberCoroutineScope()
    val style by interfacePreferences.cardStyle.collectAsStateWithLifecycle(
        initialValue = MediaCardStyle.DEFAULT
    )
    val interfaceSettings by interfacePreferences.settings.collectAsStateWithLifecycle(
        initialValue = InterfacePreferences.InterfaceSettings()
    )
    val design = interfaceSettings.cardDesign

    // Live values while a finger is down. Saved as well as keyed, for the reason the
    // bar-lift slider documents: a rotation mid-drag kept the preference and lost the
    // draft, so the preview snapped back under a thumb that had not lifted. The key
    // still resets the draft whenever a write from elsewhere - Reset, or the
    // preference after release - changes the stored value.
    var titleDraft by rememberSaveable(design.titleScale) {
        mutableStateOf(design.titleScale)
    }
    var ratingDraft by rememberSaveable(design.ratingScale) {
        mutableStateOf(design.ratingScale)
    }
    val draft = design.copy(titleScale = titleDraft, ratingScale = ratingDraft)

    // One write for the whole design: the page commits a drag on release, and the
    // reader moved a title size whose boldness, size and scrolling are already part
    // of the answer.
    val commit: (CardDesign) -> Unit = { updated ->
        scope.launch { interfacePreferences.setCardDesign(updated) }
    }

    SettingsScrollColumn {
        CardTextPart(
            design = draft,
            entries = previewEntries,
            viewMode = interfaceSettings.libraryView,
            barTabs = barTabs,
            style = style,
            titleDraft = titleDraft,
            ratingDraft = ratingDraft,
            onTitleDraft = { titleDraft = it },
            onRatingDraft = { ratingDraft = it },
            showMyRatings = interfaceSettings.showMyRatings,
            showTheirRatings = interfaceSettings.showTheirRatings,
            onShowMyRatings = { show ->
                scope.launch { interfacePreferences.setShowMyRatings(show) }
            },
            onShowTheirRatings = { show ->
                scope.launch { interfacePreferences.setShowTheirRatings(show) }
            },
            onCommit = commit
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
}

/** The two ends of a source change, kept together so the dialog cannot guess one. */
private data class PosterSourceSwitch(val from: PosterSource, val to: PosterSource)

/**
 * The artwork, its source, and what btttr may print on it.
 *
 * The clear-artwork dialog lives here rather than on the shelf because this is the
 * one control that changes the source; it is asked once per switch, not on arrival,
 * and its confirm action is the reader's, never automatic. Its copy names the source
 * being left and the one being moved to, so it reads correctly in both directions.
 */
@Composable
internal fun CardPosterSection(
    interfacePreferences: InterfacePreferences,
    previewEntries: List<MediaListEntryItem>,
    barTabs: List<MainTab>
) {
    val scope = rememberCoroutineScope()
    val style by interfacePreferences.cardStyle.collectAsStateWithLifecycle(
        initialValue = MediaCardStyle.DEFAULT
    )
    val interfaceSettings by interfacePreferences.settings.collectAsStateWithLifecycle(
        initialValue = InterfacePreferences.InterfaceSettings()
    )
    val design = interfaceSettings.cardDesign
    val context = LocalContext.current
    // Both ends are captured when the switch is tapped: the preference write is
    // fired before the dialog opens, so reading `posterSource` here later would
    // always name the source the reader had just moved *to* as the one being left.
    var pendingPosterSwitch by remember { mutableStateOf<PosterSourceSwitch?>(null) }

    SettingsScrollColumn {
        CardPosterPart(
            design = design,
            entries = previewEntries,
            viewMode = interfaceSettings.libraryView,
            barTabs = barTabs,
            style = style,
            posterSource = interfaceSettings.posterSource,
            onPosterSource = { option ->
                if (option != interfaceSettings.posterSource) {
                    pendingPosterSwitch = PosterSourceSwitch(
                        from = interfaceSettings.posterSource,
                        to = option
                    )
                    scope.launch { interfacePreferences.setPosterSource(option) }
                }
            },
            overlays = interfaceSettings.posterOverlays,
            onOverlays = { updated ->
                scope.launch { interfacePreferences.setPosterOverlays(updated) }
            },
            uniqueSeasons = interfaceSettings.posterUniqueSeasons,
            onUniqueSeasons = { unique ->
                scope.launch { interfacePreferences.setPosterUniqueSeasons(unique) }
            },
            onCommit = { updated ->
                scope.launch { interfacePreferences.setCardDesign(updated) }
            }
        )
        Spacer(modifier = Modifier.height(24.dp))
    }

    val switch = pendingPosterSwitch
    if (switch != null) {
        val prompt = posterSourceSwitchPrompt(from = switch.from, to = switch.to)
        AlertDialog(
            onDismissRequest = { pendingPosterSwitch = null },
            title = { Text(prompt.title) },
            text = { Text(prompt.body) },
            confirmButton = {
                TextButton(onClick = {
                    // The clear deletes Coil's disk cache; doing it on the click
                    // frame froze the dialog while the files went. The dialog
                    // closes at once and the delete finishes off the main thread.
                    scope.launch {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            context.clearCoverCache()
                        }
                    }
                    pendingPosterSwitch = null
                }) { Text("Clear saved art") }
            },
            dismissButton = {
                TextButton(onClick = { pendingPosterSwitch = null }) {
                    Text("Keep saved art")
                }
            }
        )
    }
}

/**
 * The frame: the style, the cover's proportions, and the one sentence that keeps the
 * card design from claiming the Library's grid.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardShapePart(
    style: MediaCardStyle,
    design: CardDesign,
    entries: List<MediaListEntryItem>,
    viewMode: LibraryViewMode,
    barTabs: List<MainTab>,
    onStyle: (MediaCardStyle) -> Unit,
    onSize: (CardSize) -> Unit,
    onCorner: (Float) -> Unit
) {
    // The slider's live value while the finger is down. The preview reads this,
    // not the preference, so the corners move under the thumb; the preference is
    // written once on release, like the two type sliders.
    var cornerDraft by rememberSaveable(design.cornerRadius) {
        mutableStateOf(design.cornerRadius)
    }

    SectionCard(
        title = "Style and cover",
        icon = AppVectorIcons.ViewGrid,
        subtitle = "The frame every grid in the app draws"
    ) {
        CardDesignPreview(
            style = style,
            design = design.copy(cornerRadius = cornerDraft),
            entries = entries,
            viewMode = viewMode,
            barTabs = barTabs
        )

        Spacer(modifier = Modifier.height(14.dp))
        SettingsFieldLabel(text = "Style")
        Spacer(modifier = Modifier.height(8.dp))

        // A wrapping row, not a scrolling one: a picker that hides two of its ten
        // options off the edge reads as those options having been removed, because
        // nothing about the row says it scrolls.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("card_style_row")
        ) {
            MediaCardStyle.entries.forEach { option ->
                ExpressiveStateChip(
                    label = option.displayName,
                    selected = option == style,
                    onClick = { onStyle(option) },
                    // This picker is the primary control of its sub-page, not a
                    // filter beside a grid: a 30dp chip is a fingertip target found
                    // by aiming, and the ten options are the whole decision.
                    minTouchTargetHeight = 48.dp,
                    // One style is active at a time, so this is a radio choice.
                    role = Role.RadioButton,
                    onClickLabel = "Use the ${option.displayName} card style",
                    modifier = Modifier.testTag("card_style_${option.storageValue}")
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        SettingsFieldLabel(text = "Cover proportions")
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("card_size_row")
        ) {
            CardSize.entries.forEach { option ->
                ExpressiveStateChip(
                    label = option.displayName,
                    selected = option == design.size,
                    onClick = { if (option != design.size) onSize(option) },
                    minTouchTargetHeight = 48.dp,
                    role = Role.RadioButton,
                    onClickLabel = "Draw covers at ${option.displayName} proportions",
                    modifier = Modifier.testTag("card_size_${option.storageValue}")
                )
            }
        }
        CollapsibleText(
            text = design.size.blurb + " This changes the cover's own proportions only. " +
                "How many covers share a row is the Library view's decision: " +
                "\"Big cards\" stays two across and \"Cover wall\" three, whatever " +
                "size you pick here, and the same proportions follow the cards onto " +
                "a profile's list.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))
        CardDesignSlider(
            label = "Layout sharpness",
            valueLabel = "${cornerDraft.roundToInt()} dp",
            value = cornerDraft,
            range = CardDesign.MIN_CORNER_RADIUS..CardDesign.MAX_CORNER_RADIUS,
            steps = CORNER_RADIUS_STEPS,
            testTag = "card_corner_radius_slider",
            supporting = "How sharp the cover's corners are. 0 dp is a hard tile; " +
                "higher values soften the frame. The preview above and every grid, " +
                "shelf and profile list move together, so this is the one control " +
                "that decides how soft the whole layout looks.",
            onValueChange = { cornerDraft = it },
            onCommit = { onCorner(cornerDraft) }
        )
    }
}

/** 2dp between 0 and 28, as Slider's step count excludes both ends. */
private const val CORNER_RADIUS_STEPS = 13

/**
 * One labelled slider: a name, the value it is on, the track and a sentence about
 * what it changes.
 *
 * The preview above reads the draft, not the preference, so the number beside the
 * label and the card on the screen are the same number. Bound through
 * [rememberBoundSliderState] rather than owned: Reset writes this preference from a
 * button on another screen, and a slider that only read its first value would leave
 * its thumb where the reader left it.
 */
@Composable
internal fun CardDesignSlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    testTag: String,
    supporting: String,
    onValueChange: (Float) -> Unit,
    onCommit: () -> Unit,
    /** A word after the label, for a control whose name needs disambiguating. */
    labelDetail: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SettingsFieldLabel(text = label)
            if (labelDetail != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = labelDetail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = valueLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
    }
    Slider(
        state = rememberBoundSliderState(value = value, steps = steps, trackRange = range),
        onValueChange = onValueChange,
        onValueChangeFinished = onCommit,
        modifier = Modifier.testTag(testTag)
    )
    CollapsibleText(
        text = supporting,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
