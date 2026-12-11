package com.anisequel.ui.poster

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterTemplate
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.poster.render.PosterComposition
import com.anisequel.ui.poster.render.PosterPlan
import com.anisequel.ui.poster.render.PosterPlanner
import com.anisequel.ui.poster.render.drawPoster
import androidx.compose.ui.draw.clip
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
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
        title = { Text("Your posters") },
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
                    text = "A template keeps the theme, layout, spacing, size, element " +
                        "switches and your extra text. Applying one changes the look " +
                        "only: your title, synopsis and hidden genres stay as you left " +
                        "them.",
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
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp),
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
            title = "Rename poster",
            confirm = "Rename",
            initial = template.name,
            onDismiss = { renaming = null },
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
            text = { Text("The poster already in your gallery is not affected.") },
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
                    text = describeDesign(template.design),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Edited ${formatDate(template.updatedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
    onConfirm: (String) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(48) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Name") },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim()) },
                enabled = name.isNotBlank()
            ) { Text(confirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/** One line that says what a template is without opening it. */
private fun describeDesign(design: PosterDesign): String {
    val size = design.outputSize()
    return listOf(
        design.theme.label,
        design.layout.label,
        design.preset.label,
        "${size.width}×${size.height}"
    ).joinToString(" · ")
}

private fun formatDate(epochMillis: Long): String {
    if (epochMillis <= 0L) return "just now"
    return DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(epochMillis))
}
/**
 * A template's miniature, drawn by the real renderer at badge size.
 *
 * The plan is scaled by [drawPoster] to the badge's box (aspect preserved by
 * sizing the box from the plan's own ratio), so the thumbnail cannot drift from
 * what applying the template produces - a hand-drawn schematic of colours could,
 * and did.
 */
@Composable
private fun TemplateThumbnail(plan: PosterPlan, modifier: Modifier = Modifier) {
    val ratio = plan.size.width / plan.size.height
    val boxWidth = if (ratio >= 1f) 64.dp else (64f * ratio).dp
    val boxHeight = if (ratio >= 1f) (64f / ratio).dp else 64.dp
    Box(modifier = modifier.size(64.dp), contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier
                .size(boxWidth, boxHeight)
                .clip(RoundedCornerShape(4.dp))
        ) {
            drawPoster(plan)
        }
    }
}
