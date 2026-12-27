@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.anisequel.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.AniSequelApplication
import com.anisequel.R
import com.anisequel.data.repository.AppIcon
import com.anisequel.data.repository.AppIconManager
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.expressive.rememberStateColor
import com.anisequel.ui.theme.AniSequelTheme
import java.util.Locale

/**
 * Chooses the actual launcher icon, the way Discord and other Android apps do:
 * one manifest `<activity-alias>` per built-in icon, swapped when the app is
 * backgrounded.
 *
 * This cannot offer an arbitrary user image. Android only resolves a launcher
 * icon from an installed resource, so a runtime bitmap cannot become the app
 * icon; the custom picture below stays the in-app logo and the pinned shortcut.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppIconSettingsCard(
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val manager = remember(context) {
        (context.applicationContext as? AniSequelApplication)?.appIconManager
            ?: AppIconManager(context.applicationContext)
    }
    val current by manager.current.collectAsStateWithLifecycle()

    SectionCard(
        title = "App icon",
        icon = AppVectorIcons.SectionAppearance,
        subtitle = "The real home-screen icon. Choose one, then leave AniSequel for your launcher to apply it.",
        modifier = modifier
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("app_icon_choices"),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppIcon.entries.forEach { icon ->
                AppIconTile(
                    icon = icon,
                    selected = icon == current,
                    onClick = {
                        manager.setIcon(icon)
                        onMessage(
                            "${icon.label} icon chosen. Leave AniSequel so your launcher can switch to it."
                        )
                    }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "The new icon appears after you leave the app. Some launchers need a " +
                "moment or a restart, and a shortcut pinned to the home screen may need " +
                "mounting again. A custom picture cannot be the launcher icon on Android; " +
                "use the picture below inside the app and on a shortcut.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppIconTile(
    icon: AppIcon,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val borderColor = rememberStateColor(
        active = selected,
        whenInactive = AniSequelTheme.emphasis.boundary,
        whenActive = MaterialTheme.colorScheme.primary,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "app_icon_border_${icon.name}"
    )
    val labelColor = rememberStateColor(
        active = selected,
        whenInactive = MaterialTheme.colorScheme.onSurfaceVariant,
        whenActive = MaterialTheme.colorScheme.primary,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "app_icon_label_${icon.name}"
    )
    val name = icon.name.lowercase(Locale.ROOT)
    Column(
        modifier = modifier
            .width(82.dp)
            .bouncyPress(pressedScale = 0.94f, interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClickLabel = "Use the ${icon.label} app icon"
            ) { onClick() }
            .testTag("app_icon_$name")
            .semantics { this.selected = selected },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(1.5.dp, borderColor),
            modifier = Modifier.size(68.dp)
        ) {
            AppIconPreview(icon)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = icon.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = labelColor,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

/**
 * Draws the tile preview from the icon's layers instead of its adaptive-icon XML:
 * `painterResource` only inflates vector and bitmap resources, so passing
 * `@mipmap/ic_launcher_*` here would throw at runtime. A color and the shared
 * foreground/monochrome layer are enough to show what each launcher icon looks
 * like.
 */
@Composable
private fun AppIconPreview(icon: AppIcon) {
    val background: Color
    val foreground: Int
    val tint: Color?
    when (icon) {
        AppIcon.CLASSIC -> {
            background = Color.Black
            foreground = R.drawable.ic_launcher_foreground
            tint = null
        }
        AppIcon.INK -> {
            background = Color.Black
            foreground = R.drawable.ic_launcher_monochrome
            tint = Color.White
        }
        AppIcon.PAPER -> {
            background = Color(0xFFF7F5F2)
            foreground = R.drawable.ic_launcher_monochrome
            tint = Color(0xFF111111)
        }
        AppIcon.BLUE -> {
            background = Color(0xFF0B67D1)
            foreground = R.drawable.ic_launcher_monochrome
            tint = Color.White
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(4.dp)
            .clip(CircleShape)
            .background(background)
    ) {
        Image(
            painter = painterResource(foreground),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            colorFilter = tint?.let { ColorFilter.tint(it) },
            modifier = Modifier.fillMaxSize()
        )
    }
}
