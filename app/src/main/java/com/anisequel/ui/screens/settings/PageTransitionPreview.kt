package com.anisequel.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.MotionStudioSettings
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.GuardedAnimatedContent
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.rememberIsResumed
import com.anisequel.ui.theme.AniSequelTheme
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * The Settings push/back scene, using the same transition as the real screen.
 *
 * The old demo was two coloured rectangles labelled "Settings page" and
 * "Opened page", which did not tell the reader what was moving or why. This one
 * is the real shelf and the real Motion studio page at miniature scale: the
 * sheet push and the drop-away Back are [settingsLevelTransition] itself, with
 * the draft settings passed in so every chip, speed and spring edit replays the
 * exact move the app will perform once the value is stored.
 *
 * The target stays nullable like the real Settings screen (null = shelf,
 * number = pushed page), so OPEN and CLOSE take their different branches rather
 * than testing a boolean that could only ever look like one kind of move.
 */
@Composable
internal fun PageTransitionPreview(
    settings: MotionStudioSettings,
    run: Int,
    modifier: Modifier = Modifier
) {
    val resumed = rememberIsResumed()
    var page by remember { mutableStateOf<Int?>(null) }
    // Tapping the scene replays the push/pop on its own, without asking the card
    // above to bump the shared run counter - the stage is a control, not a poster.
    var localReplay by remember { mutableIntStateOf(0) }

    // Replay both directions when a committed answer or a draft edit arrives.
    // Closing first means an open page shows the new close speed on the way out,
    // then the new open speed/style on the way back in; when the preview is
    // already on the shelf it simply pushes.
    LaunchedEffect(
        run,
        localReplay,
        settings.uiTransition,
        settings.uiOpenSpeed,
        settings.uiCloseSpeed,
        settings.springStiffness,
        settings.springBounce,
        resumed
    ) {
        if (!resumed) return@LaunchedEffect
        if (page != null) {
            page = null
            delay(260)
        } else {
            delay(80)
        }
        page = 0
    }

    val shape = MaterialTheme.shapes.large
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            shape = shape,
            color = scheme.surface,
            border = BorderStroke(1.dp, AniSequelTheme.emphasis.divider),
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Replay the page transition"
                ) { localReplay++ }
                .testTag("motion_studio_page_transition_demo")
        ) {
            GuardedAnimatedContent(
                targetState = page,
                transitionSpec = { settingsLevelTransition(settings) },
                label = "motion_studio_page_transition_scene",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .background(scheme.surface)
            ) { target ->
                if (target == null) {
                    SettingsHubPreview(onOpen = { page = 0 })
                } else {
                    MotionStudioPagePreview(
                        settings = settings,
                        onBack = { page = null }
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tap to replay",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant
            )
            Text(
                text = "${settings.uiTransition.displayName} · " +
                    "${transitionSpeedLabel(settings.uiOpenSpeed)} open · " +
                    "${transitionSpeedLabel(settings.uiCloseSpeed)} close",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp)
            )
        }
    }
}

/** The miniature Settings shelf the Motion studio row lives on. */
@Composable
private fun SettingsHubPreview(onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.surface)
            .padding(horizontal = 18.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface
        )
        Spacer(modifier = Modifier.height(12.dp))
        Surface(
            shape = ExpressiveShapes.extraLarge,
            color = scheme.surfaceContainerLow,
            border = BorderStroke(1.dp, AniSequelTheme.emphasis.divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                HubPreviewRow(
                    icon = AppVectorIcons.Info,
                    title = "Info",
                    subtitle = "Status, updates and about",
                    index = 0
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 66.dp),
                    color = AniSequelTheme.emphasis.divider
                )
                HubPreviewRow(
                    icon = AppVectorIcons.SectionMotion,
                    title = "Motion studio",
                    subtitle = "Live preview and motion settings",
                    index = 1,
                    onClick = onOpen
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 66.dp),
                    color = AniSequelTheme.emphasis.divider
                )
                HubPreviewRow(
                    icon = AppVectorIcons.SectionAppearance,
                    title = "Appearance",
                    subtitle = "Colours, cover themes and backgrounds",
                    index = 2
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Tap Motion studio to open the page",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant
        )
    }
}

@Composable
private fun HubPreviewRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    index: Int,
    onClick: (() -> Unit)? = null
) {
    val palette = settingsTilePalette()
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Open $title"
                        ) { onClick() }
                        .testTag("motion_studio_demo_open")
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(settingsTileShape(index))
                .background(palette.first),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.second,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = AppVectorIcons.ChevronRight,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

/** The miniature Motion studio page the shelf pushes into. */
@Composable
private fun MotionStudioPagePreview(
    settings: MotionStudioSettings,
    onBack: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.surface)
            .testTag("motion_studio_page_scene")
    ) {
        // The real sub-header, including its back arrow, so the pop is the same
        // gesture and the same surface transition the reader gets in the app.
        SettingsSubHeader(
            title = "Motion studio",
            subtitle = "Live preview and motion settings",
            onBack = onBack,
            backTestTag = "motion_studio_demo_close"
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PreviewSectionRow(
                icon = AppVectorIcons.SectionMotion,
                title = "Live preview",
                detail = "Opening the Info page",
                index = 0
            )
            PreviewSectionRow(
                icon = AppVectorIcons.Tune,
                title = "Page transitions",
                detail = "${settings.uiTransition.displayName} · " +
                    "${transitionSpeedLabel(settings.uiOpenSpeed)} open · " +
                    "${transitionSpeedLabel(settings.uiCloseSpeed)} close",
                index = 1
            )
            PreviewSectionRow(
                icon = AppVectorIcons.ViewGrid,
                title = "Cover flight",
                detail = settings.coverPreset.displayName,
                index = 2
            )
            PreviewSectionRow(
                icon = AppVectorIcons.SectionAppearance,
                title = "Smoothness",
                detail = "Shadow, trail, blur, glow and fold",
                index = 3
            )
        }
    }
}

@Composable
private fun PreviewSectionRow(
    icon: ImageVector,
    title: String,
    detail: String,
    index: Int
) {
    val scheme = MaterialTheme.colorScheme
    val palette = settingsTilePalette()
    Surface(
        shape = ExpressiveShapes.large,
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, AniSequelTheme.emphasis.divider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(settingsTileShape(index))
                    .background(palette.first),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = palette.second,
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun transitionSpeedLabel(value: Float): String =
    "${(value * 10f).roundToInt() / 10f}×"
