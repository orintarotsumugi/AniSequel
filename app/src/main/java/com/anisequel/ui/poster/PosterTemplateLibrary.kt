package com.anisequel.ui.poster

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.poster.MAX_TEMPLATE_NAME_LENGTH
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterTemplate
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
import com.anisequel.ui.poster.render.PosterComposition
import com.anisequel.ui.poster.render.PosterPlan
import com.anisequel.ui.poster.render.PosterPlanner
import com.anisequel.ui.poster.render.drawPoster
import java.text.DateFormat
import java.util.Date

/**
 * The saved designs, and the four things a reader wants from one.
 *
 * ## Why saving and applying are here rather than in the main panel
 *
 * A template is a saved *look*. The panel changes the current look; the library
 * is what makes that look reusable on the next title. Keeping them apart means the
 * main panel never has to explain what "Apply" would overwrite, and applying a
 * template can't be mistaken for a normal design change.
 *
 * ## Why the redesign of a title is not saved into the template
 *
 * Updating a template writes the current design and the *custom text*, never the
 * rewritten title or synopsis or the hidden genres. Those describe one media item;
 * a template that carried them would drop the last title's words onto the next
 * poster, which is the exact failure the per-title edits exist to prevent.
 */
@Composable
internal fun PosterTemplateLibrary(
    state: PosterExporterUiState,
    viewModel: PosterExporterViewModel,
    onDismiss: () -> Unit
) {
    var renaming by remember { mutableStateOf<PosterTemplate?>(null) }
    var deleting by remember { mutableStateOf<PosterTemplate?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Saved templates") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("poster_template_library"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    // "Applying one keeps this title's own facts" was the one thing a
                    // template does *not* keep - a template has no facts, and applying
                    // it re-reads them from this title. What it does keep is the
                    // reader's edits to them, which is the sentence worth having.
                    // The shape and the resolution are named because a template brings
                    // both: applying a Story template turns a square poster into a
                    // Story one, and the row above could not say so.
                    text = "A template keeps the theme, layout, shape, resolution, " +
                        "spacing, element switches and your extra lines. Applying one " +
                        "changes the look only: your title, synopsis and hidden genres " +
                        "stay as you left them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ExpressivePrimaryButton(
                    text = "Save current look",
                    icon = AppVectorIcons.NewList,
                    onClick = {
                        viewModel.saveAsTemplate(state.suggestedTemplateName)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "poster_template_save"
                )
                if (state.templates.isEmpty()) {
                    Text(
                        text = "Nothing saved yet. Save a look you like and it will be here " +
                            "for the next title.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    // A ceiling, not a fixed height: one or two saved looks sat at
                    // the top of a 320dp well of empty dialog. It still has to be
                    // bounded so a long library scrolls inside the dialog instead
                    // of pushing the buttons off it.
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.templates, key = { it.id }) { template ->
                            // The template's own look, planned (not drawn to a
                            // bitmap): the same pipeline the preview uses, at
                            // thumbnail size, with this title's words so the
                            // shape reads as the poster it would make.
                            val plan = remember(template.id, template.design, state.content) {
                                state.content?.let { content ->
                                    PosterPlanner(
                                        PosterComposition(content, template.design, template.customTexts)
                                    ).plan()
                                }
                            }
                            TemplateRow(
                                template = template,
                                plan = plan,
                                active = template.id == state.activeTemplateId,
                                onApply = {
                                    viewModel.applyTemplate(template.id)
                                    onDismiss()
                                },
                                onUpdate = {
                                    viewModel.updateTemplate(template.id)
                                    onDismiss()
                                },
                                onRename = { renaming = template },
                                onDelete = { deleting = template }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )

    renaming?.let { template ->
        TemplateNameDialog(
            title = "Rename template",
            confirm = "Rename",
            initial = template.name,
            onDismiss = { renaming = null },
            // The view model's duplicate guard answers with a snackbar, which the
            // library's own scrim covers - this dialog closes on confirm, so a
            // refused rename read as a rename that silently did nothing. The
            // field owns the rule now, and the guard stays as the backstop for
            // any other caller.
            isNameTaken = { candidate ->
                state.templates.any { saved ->
                    saved.id != template.id && saved.name.equals(candidate, ignoreCase = true)
                }
            },
            onConfirm = { name ->
                viewModel.renameTemplate(template.id, name)
                renaming = null
            }
        )
    }
    deleting?.let { template ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${template.name}?") },
            text = { Text("Posters you have already exported are not affected.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteTemplate(template.id)
                        deleting = null
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("Keep") }
            }
        )
    }
}

@Composable
private fun TemplateRow(
    template: PosterTemplate,
    plan: PosterPlan?,
    active: Boolean,
    onApply: () -> Unit,
    onUpdate: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        onClick = onApply,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("poster_template_${template.name}")
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (plan != null) {
                TemplateThumbnail(plan, modifier = Modifier.padding(end = 12.dp))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = template.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${template.design.theme.label} · ${template.design.layout.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // The shape before the file size: a template brings a proportion
                // as well as a look, and "Portrait" alone did not say which one.
                Text(
                    text = template.design.shapeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = describeOutput(template.design) + editedLabel(template.updatedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(
                        imageVector = AppVectorIcons.OverflowMenu,
                        contentDescription = "More options for ${template.name}"
                    )
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Apply") },
                        onClick = {
                            menu = false
                            onApply()
                        },
                        leadingIcon = { Icon(AppVectorIcons.CheckCircle, null) }
                    )
                    DropdownMenuItem(
                        text = { Text("Update with current look") },
                        onClick = {
                            menu = false
                            onUpdate()
                        },
                        leadingIcon = { Icon(AppVectorIcons.Refresh, null) }
                    )
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        onClick = {
                            menu = false
                            onRename()
                        },
                        leadingIcon = { Icon(AppVectorIcons.EditEntry, null) }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        onClick = {
                            menu = false
                            onDelete()
                        },
                        leadingIcon = { Icon(AppVectorIcons.Close, null) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun TemplateNameDialog(
    title: String,
    confirm: String,
    initial: String,
    onDismiss: () -> Unit,
    /**
     * Whether this name already belongs to another template.
     *
     * Defaulted rather than required so the dialog stays a plain name prompt for
     * callers that have no library to check against.
     */
    isNameTaken: (String) -> Boolean = { false },
    onConfirm: (String) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial) }
    val trimmed = name.trim()
    // Two templates under one name cannot be told apart on the row, and apply
    // and delete both act on an id picked by reading that name. This used to be
    // refused in the view model with a snackbar the library's scrim hid, so the
    // dialog closed and nothing appeared to happen; the field says it here,
    // where the reader is still typing.
    val taken = trimmed.isNotEmpty() && isNameTaken(trimmed)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                // The domain's cap, not a second number typed here: the field
                // stopped at 48 while a stored template could hold 60, so a name
                // that already fit its own rule was cut on the way into Rename.
                onValueChange = { name = it.take(MAX_TEMPLATE_NAME_LENGTH) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Name") },
                isError = taken,
                supportingText = if (taken) {
                    { Text("Another template is already called \"$trimmed\".") }
                } else {
                    null
                },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(trimmed) },
                enabled = trimmed.isNotEmpty() && !taken
            ) { Text(confirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/** The size the template writes at, as its row spells it. */
private fun describeOutput(design: PosterDesign): String {
    val size = design.outputSize()
    return "${size.width} × ${size.height} px"
}

/**
 * The "Edited ..." tail, or nothing for a document this build wrote before the
 * field existed.
 *
 * It used to answer "just now" for a missing stamp, so a template saved months
 * earlier claimed to have been edited on the row's first draw.
 */
private fun editedLabel(updatedAt: Long): String =
    if (updatedAt > 0L) " · Edited ${formatDate(updatedAt)}" else ""

private fun formatDate(epochMillis: Long): String =
    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(epochMillis))

/**
 * The frame every template thumbnail fits inside, in dp.
 *
 * One frame for every row so the names line up down the list; the poster inside
 * is the plan's own ratio. The first version gave each thumbnail a square 64dp
 * box instead and drew the poster at its ratio inside it, which left a Story
 * template 36dp wide in a 64dp well and a Landscape one 36dp tall with 28dp of
 * dead space above and below - the shape, which is half of what a template is,
 * read as a gap rather than a decision.
 */
private val TEMPLATE_THUMBNAIL_WIDTH = 72.dp
private val TEMPLATE_THUMBNAIL_HEIGHT = 80.dp

/**
 * A template's miniature, drawn by the real renderer at badge size.
 *
 * The plan is scaled by [drawPoster] to the badge's box, and the box is the plan's
 * own ratio contained inside one frame, so the thumbnail cannot drift from what
 * applying the template produces: not its colours, not its composition, and not
 * its shape. A hand-drawn schematic of colours could, and did.
 */
@Composable
private fun TemplateThumbnail(plan: PosterPlan, modifier: Modifier = Modifier) {
    val fit = minOf(
        TEMPLATE_THUMBNAIL_WIDTH.value / plan.size.width,
        TEMPLATE_THUMBNAIL_HEIGHT.value / plan.size.height
    )
    Box(
        modifier = modifier.size(TEMPLATE_THUMBNAIL_WIDTH, TEMPLATE_THUMBNAIL_HEIGHT),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size((plan.size.width * fit).dp, (plan.size.height * fit).dp)
                .clip(RoundedCornerShape(5.dp))
                // A hairline edge: a Minimal, Square or Portrait template is cream
                // paper on the dialog's own light surface, so the thumbnail had no
                // boundary and read as a hole in the row rather than a poster.
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(5.dp)
                )
        ) {
            drawPoster(plan)
        }
    }
}
