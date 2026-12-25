package com.anisequel.ui.poster

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

import com.anisequel.data.model.displayName
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.synopsis
import com.anisequel.domain.poster.MAX_CUSTOM_TEXT_ENTRIES
import com.anisequel.domain.poster.MAX_CUSTOM_TEXT_LENGTH
import com.anisequel.domain.poster.MAX_SYNOPSIS_OVERRIDE_LENGTH
import com.anisequel.domain.poster.MAX_TAGLINE_OVERRIDE_LENGTH
import com.anisequel.domain.poster.MAX_TITLE_OVERRIDE_LENGTH
import com.anisequel.domain.poster.PosterElement
import com.anisequel.domain.poster.PosterElementGroup
import com.anisequel.domain.poster.PosterSynopsis
import com.anisequel.domain.poster.PosterSynopsisLength
import com.anisequel.domain.poster.PosterSynopsisSignal
import com.anisequel.domain.poster.alternateSpelling
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.expressive.ExpressiveShapes

private val CUSTOM_TEXT_CORNER = RoundedCornerShape(ExpressiveShapes.LargeCorner)

/**
 * The Content tab: what is on the poster, and the words themselves.
 *
 * Three sections, one job each, in the order a reader works: the element switches
 * (including, under Story, the genre-by-genre picker - it used to be a separate
 * "Genres" section repeating the Genres element's own name), then the title lines
 * and the story, then the reader's extra lines. Nothing here appears twice: the
 * title field is the title, the field under it is the one line beneath it, and
 * the group chips and the genre chips are the same list of things to show or hide.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ContentTab(state: PosterExporterUiState, viewModel: PosterExporterViewModel) {
    val content = state.content
    if (content == null) {
        Text(
            text = "Waiting for this title's information…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    ControlSection(
        title = "On the poster",
        hint = "Only what this title actually has is offered. The line under the " +
            "title has its own switch."
    ) {
        PosterElementGroup.entries.forEach { group ->
            val elements = PosterElement.entries.filter {
                it.group == group && it in content.elements
            }
            if (elements.isNotEmpty()) {
                Text(
                    text = group.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    elements.forEach { element ->
                        val visible = element in state.design.visibleElements
                        ExpressiveStateChip(
                            label = element.label,
                            selected = visible,
                            onClick = { viewModel.toggleElement(element) },
                            minTouchTargetHeight = 44.dp,
                            role = Role.Checkbox,
                            onClickLabel = if (visible) {
                                "Hide ${element.label.lowercase()}"
                            } else {
                                "Show ${element.label.lowercase()}"
                            }
                        )
                    }
                }
            }
        }
        GenrePicker(state, viewModel)
    }
    ControlSection(
        title = "Title & story",
        hint = "Edits apply to this title's poster, not to the saved template."
    ) {
        TitleEditor(state, viewModel)
        TaglineEditor(state, viewModel)
        SynopsisEditor(state, viewModel)
    }
    ControlSection(
        title = "Extra text",
        hint = "Your own lines for this poster. Nothing is invented for you."
    ) {
        state.edits.customTexts.forEachIndexed { index, text ->
            Surface(
                shape = CUSTOM_TEXT_CORNER,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Line ${index + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${text.text.length} / $MAX_CUSTOM_TEXT_LENGTH",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Switch(
                            checked = text.visible,
                            onCheckedChange = { viewModel.setCustomTextVisible(text.id, it) },
                            // The switch has no visible label beside it, so without
                            // this TalkBack announced an unqualified "on" in a card
                            // whose only other named control deletes the line.
                            modifier = Modifier.semantics {
                                contentDescription = "Show line ${index + 1} on the poster"
                            }
                        )
                        IconButton(onClick = { viewModel.removeCustomText(text.id) }) {
                            Icon(
                                imageVector = AppVectorIcons.Close,
                                contentDescription = "Delete line ${index + 1}",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = text.text,
                        onValueChange = { viewModel.updateCustomText(text.id, it) },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("e.g. Aired with friends") },
                        singleLine = false,
                        minLines = 1,
                        maxLines = 3
                    )
                }
            }
        }
        OutlinedButton(
            onClick = viewModel::addCustomText,
            enabled = state.edits.customTexts.size < MAX_CUSTOM_TEXT_ENTRIES,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Icon(
                imageVector = AppVectorIcons.NewList,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                if (state.edits.customTexts.size >= MAX_CUSTOM_TEXT_ENTRIES) {
                    "Line limit reached"
                } else {
                    "Add a line"
                }
            )
        }
    }
}

/**
 * Which genres this poster shows, in the same section as the switches.
 *
 * Visible genres are selected chips and hidden ones are not, in one flow each:
 * tap a lit chip to hide that genre, tap a dim one to bring it back. It was a
 * second section with its own heading duplicating the Genres switch above it,
 * and the visible genres were bare surfaces whose only affordance was a hint
 * sentence - no selected state, no switch role, nothing announcing the tap
 * would hide rather than select.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenrePicker(state: PosterExporterUiState, viewModel: PosterExporterViewModel) {
    val content = state.content ?: return
    if (content.allGenres.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Genres shown",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            content.genres.forEach { genre ->
                GenreChip(
                    label = genre,
                    onClick = { viewModel.hideGenre(genre) }
                )
            }
            if (content.genres.isEmpty()) {
                Text(
                    text = "None - bring one back below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (state.hiddenGenres.isNotEmpty()) {
            Text(
                text = "Hidden - tap to bring back",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.hiddenGenres.forEach { genre ->
                    ExpressiveStateChip(
                        label = genre,
                        selected = false,
                        onClick = { viewModel.showGenre(genre) },
                        minTouchTargetHeight = 44.dp,
                        onClickLabel = "Restore $genre"
                    )
                }
            }
        }
    }
}

@Composable
private fun TitleEditor(state: PosterExporterUiState, viewModel: PosterExporterViewModel) {
    val content = state.content ?: return
    var focused by remember { mutableStateOf(false) }
    var draft by remember(state.media?.namespaceKey) {
        mutableStateOf(state.edits.titleOverride ?: content.title)
    }
    // `focused` is a key as well: a field that is not being typed into follows the
    // state again as soon as the reader leaves it, which is what resyncs a draft
    // after a template or a reset has changed the words underneath it.
    LaunchedEffect(state.edits.titleOverride, content.title, focused) {
        if (!focused) draft = state.edits.titleOverride ?: content.title
    }
    OutlinedTextField(
        value = draft,
        onValueChange = {
            // Cap the draft itself, not only the normalized state: the field
            // used to keep accepting characters the poster could never store.
            val next = it.take(MAX_TITLE_OVERRIDE_LENGTH)
            draft = next
            viewModel.setTitleOverride(next)
        },
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused },
        label = { Text("Title on the poster") },
        supportingText = {
            Text(
                if (state.edits.titleOverride != null) {
                    "Your edit, this title only. Clear it to go back to the stored title."
                } else {
                    "As stored. Clearing the field leaves the poster without a title line."
                }
            )
        },
        singleLine = true,
        maxLines = 1,
        trailingIcon = {
            if (state.edits.titleOverride != null) {
                IconButton(
                    onClick = {
                        viewModel.setTitleOverride(null)
                        // The field is still focused when this is tapped, and the
                        // effect above deliberately leaves a focused draft alone,
                        // so without this the box kept the typed title while the
                        // poster went back to the stored one. It is the *stored*
                        // title that goes back in the box: `content` still holds
                        // the override, so taking it from there put the text the
                        // reader had just cleared straight back.
                        draft = state.media?.displayName.orEmpty()
                    }
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Refresh,
                        contentDescription = "Restore the stored title"
                    )
                }
            }
        }
    )
}

/**
 * The line under the title.
 *
 * A plain field rather than a rich one: a tagline is a caption, and the poster has
 * exactly one slot for it. What it buys over the extra-text block is position -
 * every layout sets the subtitle directly under the title at the theme's own size,
 * where the extra lines sit at the foot in small type. The supporting line says
 * what a blank field falls back to, because the field *starts* by showing that
 * fallback: without the sentence it read as a tagline the reader had written.
 */
@Composable
private fun TaglineEditor(state: PosterExporterUiState, viewModel: PosterExporterViewModel) {
    val content = state.content ?: return
    // Read from the node, not from `content`: `PosterContent.subtitle` is already the
    // resolved line, so using it here would refill the field with the override the
    // Clear button is in the middle of removing - the same trap the title field
    // documents. `alternateSpelling` is the domain's own rule, so the box and the
    // poster cannot disagree about which name goes underneath.
    val blankTagline = state.media?.alternateSpelling(content.title).orEmpty()
    var focused by remember { mutableStateOf(false) }
    var draft by remember(state.media?.namespaceKey) {
        mutableStateOf(state.edits.taglineOverride ?: blankTagline)
    }
    LaunchedEffect(state.edits.taglineOverride, blankTagline, focused) {
        if (!focused) draft = state.edits.taglineOverride ?: blankTagline
    }
    // The tagline shares the subtitle slot, and that slot is its own element
    // switch ("Other title") which starts off - so a reader could type a line,
    // see it counted in the box, and watch it never appear on the poster, with
    // nothing on screen saying why. The field's own supporting text used to
    // mention the switch in one clause; once they have actually written a line
    // the reason deserves to be a notice they can act on from here, not a note
    // to take away and match to a chip in a section above.
    val taglineTyped = state.edits.taglineOverride?.isNotBlank() == true
    val slotOff = PosterElement.SUBTITLE in content.elements &&
        PosterElement.SUBTITLE !in state.design.visibleElements
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = draft,
            onValueChange = {
                val next = it.take(MAX_TAGLINE_OVERRIDE_LENGTH)
                draft = next
                viewModel.setTaglineOverride(next)
            },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .testTag("poster_tagline"),
            label = { Text("Line under the title") },
            placeholder = { Text("A line of your own under the title") },
            supportingText = {
                val fallback = if (blankTagline.isBlank()) {
                    "Blank leaves the slot empty - this title has no other spelling."
                } else {
                    "Blank shows \"$blankTagline\"."
                }
                Text("${draft.length} / $MAX_TAGLINE_OVERRIDE_LENGTH · $fallback")
            },
            singleLine = true,
            maxLines = 1,
            trailingIcon = {
                if (state.edits.taglineOverride != null) {
                    IconButton(
                        onClick = {
                            viewModel.setTaglineOverride(null)
                            draft = blankTagline
                        }
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.Refresh,
                            contentDescription = "Clear the tagline"
                        )
                    }
                }
            }
        )
        if (taglineTyped && slotOff) {
            ControlNotice(
                text = "Not on the poster yet: the Other title switch is off above.",
                actionLabel = "Turn on",
                onAction = { viewModel.toggleElement(PosterElement.SUBTITLE) }
            )
        }
    }
}

@Composable
private fun SynopsisEditor(state: PosterExporterUiState, viewModel: PosterExporterViewModel) {
    val content = state.content ?: return
    var focused by remember { mutableStateOf(false) }
    var draft by remember(state.media?.namespaceKey) {
        mutableStateOf(state.edits.synopsisOverride ?: content.synopsis.orEmpty())
    }
    LaunchedEffect(state.edits.synopsisOverride, content.synopsis, focused) {
        if (!focused) draft = state.edits.synopsisOverride ?: content.synopsis.orEmpty()
    }
    // What the recogniser lifted, so the reader can see exactly what is not on the
    // poster. Read from the *stored* story rather than the resolved one: the resolved
    // text has already had the notes taken off it, so it could not say what they were.
    val recognized = remember(state.media?.synopsis, state.edits.synopsisOverride) {
        PosterSynopsis.recognize(state.edits.synopsisOverride ?: state.media?.synopsis)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = draft,
            onValueChange = {
                val next = it.take(MAX_SYNOPSIS_OVERRIDE_LENGTH)
                draft = next
                viewModel.setSynopsisOverride(next)
            },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
            label = { Text("Synopsis") },
            // The full story is here to be *edited*, so the box grows rather than
            // staying at six lines and hiding two thirds of a paragraph behind a
            // scroll. The poster's own line count is the length control below.
            minLines = 6,
            maxLines = 14,
            trailingIcon = {
                if (state.edits.synopsisOverride != null) {
                    IconButton(
                        onClick = {
                            viewModel.setSynopsisOverride(null)
                            // The stored story with its notes taken off - the text
                            // the poster draws once the override is gone, and the
                            // text this field resyncs to when it loses focus.
                            // Taking the raw stored synopsis put AniList's "Note:
                            // ..." preamble back in the box while the poster went
                            // on drawing the stripped body, and the field snapped
                            // to a different string on the next blur. The resolved
                            // `content.synopsis` cannot be used either: it still
                            // carries the override being cleared.
                            draft = PosterSynopsis.recognize(state.media?.synopsis).body
                        }
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.Refresh,
                            contentDescription = "Restore the stored synopsis"
                        )
                    }
                }
            }
        )
        if (recognized.lifted.isEmpty()) {
            Text(
                text = "No notes found at the start of this synopsis.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = "Lifted off the front of the story",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            recognized.lifted.forEach { sentence ->
                val signals = PosterSynopsisSignal.detect(sentence)
                // Chips above the sentence, never beside it. Side by side, the
                // chips took the sentence's width down to a narrow column in
                // which a lifted note wrapped to its three-line cap and
                // ellipsised - the reader could not read the very sentence they
                // were being asked to hide. Stacked, the sentence gets the full
                // panel width and the chips read as its label.
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        signals.forEach { signal ->
                            SignalChip(
                                label = signal.label,
                                warning = signal == PosterSynopsisSignal.CONTENT_WARNING ||
                                    signal == PosterSynopsisSignal.SPOILER,
                                active = state.edits.hiddenSignals?.let { signal !in it } ?: true,
                                onClick = {
                                    // `null` means every recognised note is showing, so the
                                    // first toggle has to ask what is showing before it can
                                    // switch one off.
                                    val visible = state.edits.hiddenSignals?.let { signal !in it } ?: true
                                    viewModel.setSynopsisSignalVisible(signal, !visible)
                                }
                            )
                        }
                    }
                    Text(
                        text = sentence,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Text(
            text = "How much of the story the poster shows",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Equal weights, like every other chip row in the panel: three unweighted
        // chips sized to their labels, so the selected one's neighbours moved
        // when the labels did and the row read ragged beside the weighted rows
        // in Design.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PosterSynopsisLength.entries.forEach { option ->
                ExpressiveStateChip(
                    label = option.label,
                    selected = option == state.edits.synopsisLength,
                    onClick = { viewModel.setSynopsisLength(option) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("poster_synopsis_length_${option.name}"),
                    minTouchTargetHeight = 44.dp,
                    role = Role.RadioButton,
                    onClickLabel = "Show ${option.label.lowercase()} of the story"
                )
            }
        }
    }
}

/** One recognised note, as a switch the reader can turn off. */
@Composable
private fun SignalChip(
    label: String,
    warning: Boolean,
    active: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val container = when {
        !active -> MaterialTheme.colorScheme.surfaceContainerHighest
        warning -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = when {
        !active -> MaterialTheme.colorScheme.onSurfaceVariant
        warning -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(
        shape = ExpressiveShapes.full,
        color = container,
        contentColor = contentColor,
        // A switch the reader can turn off, announced as one: a bare clickable
        // chip reported only its label, so TalkBack never said whether the note
        // was on the poster or off it.
        modifier = Modifier
            .bouncyPress(interactionSource = interactionSource)
            .semantics { this.selected = active }
            .selectable(
                selected = active,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (warning) AppVectorIcons.Warning else AppVectorIcons.Info,
                contentDescription = null,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun GenreChip(label: String, onClick: () -> Unit) {
    // A plain clickable chip, not a `combinedClickable` with its long-press
    // wired to the same hide: TalkBack read out "double tap to hide" and "long
    // press to hide" for one action, and the tag went through the generic click
    // role rather than the checkbox one the hidden genres below already use.
    // `clickable` rather than `selectable` because only the former carries
    // `onClickLabel`; the checkbox role and the selected state are set here.
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = Modifier
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = "Hide $label",
                role = Role.Checkbox,
                onClick = onClick
            )
            .semantics { selected = true }
            .testTag("poster_genre_$label"),
        shape = ExpressiveShapes.full,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelMedium
        )
    }
}
