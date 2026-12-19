package com.anisequel.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.ThemePreferences
import com.anisequel.data.repository.ThemeSettings
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.domain.color.Contrast
import com.anisequel.ui.components.expressive.rememberStateColor
import com.anisequel.ui.theme.DynamicThemeBuilder
import com.anisequel.ui.theme.LocalAppDarkTheme
import com.anisequel.ui.theme.ThemePalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The whole accent story in one card: the wallpaper toggle, the brand palettes,
 * then a custom hue.
 *
 * Picking a palette or a hue steps off everything that outranks it in `Theme.kt`,
 * because an active override silently ignores the new choice. That used to mean
 * only the anime colour adaptation, and the wallpaper switch was missed: with
 * dynamic colour on, the palette cards and hue chips did nothing at all - the
 * wallpaper scheme kept drawing - yet the card the reader had just tapped moved its
 * check mark and lit its border, so the pick looked applied and was not. The same
 * rule now covers both, and turning the switch itself *on* steps the anime layer off
 * for the same reason.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccentColourSection(
    themePreferences: ThemePreferences,
    settings: ThemeSettings,
    scope: CoroutineScope
) {
    SectionCard(
        // The screen's header already says "Accent colour".
        title = "Palette",
        icon = AppVectorIcons.SectionAppearance,
        subtitle = "Wallpaper, a palette, or a custom hue - the last pick wins",
        iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
        iconContent = MaterialTheme.colorScheme.onTertiaryContainer
    ) {
        SwitchRow(
            title = "Dynamic colour",
            subtitle = "Take the accent from your wallpaper.",
            checked = settings.useDynamicColor,
            onCheckedChange = { enabled ->
                scope.launch {
                    // Turning it on has to release the anime's claim for exactly the
                    // reason a palette pick does: the anime colour outranks the
                    // wallpaper scheme in `Theme.kt`, so either the live layer or a
                    // *retained* cover colour would make this switch look broken -
                    // the retained tint is what the app keeps drawing with after the
                    // sheet, which is precisely the state this switch has to beat.
                    if (enabled) {
                        themePreferences.clearAnimeColorLayer()
                        themePreferences.releaseAnimeRetainedColor()
                    }
                    themePreferences.setUseDynamicColor(enabled)
                }
            },
            modifier = Modifier.testTag("dynamic_color_switch")
        )

        // While wallpaper theming is on, the current scheme already *is* the
        // wallpaper palette, so the roles are the live preview — no extra system
        // call to read the wallpaper again.
        if (settings.useDynamicColor) {
            Spacer(modifier = Modifier.height(2.dp))
            Surface(
                shape = RoundedCornerShape(ExpressiveShapes.SmallCorner),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "From your wallpaper",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    ColorTriple(
                        first = MaterialTheme.colorScheme.primary,
                        second = MaterialTheme.colorScheme.secondary,
                        third = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        SettingsFieldLabel(text = "Palette")
        Spacer(modifier = Modifier.height(10.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ThemePalette.entries.forEach { palette ->
                PaletteCard(
                    palette = palette,
                    // A palette is "selected" only when nothing outranks it: the
                    // wallpaper scheme, a custom hue, or an anime colour - live or
                    // retained - means no palette read is actually driving the
                    // scheme. Without the dynamic-colour term the check mark moved to
                    // a card that had changed nothing; without the retained term it
                    // moved back the moment a title's colour was kept.
                    selected = settings.paletteId == palette.id &&
                        settings.customColorHex == null &&
                        !settings.animeThemeActive &&
                        settings.retainedAnimeColorHex == null &&
                        !settings.useDynamicColor,
                    onClick = {
                        scope.launch {
                            // The palette picker used to clear only the custom
                            // hue, leaving an active anime colour to silently
                            // overrule whatever the user had just chosen. The
                            // wallpaper does the same, so it is stepped off here
                            // too, and `setCustomColorHex(null)` is what makes the
                            // chosen palette the basis again.
                            themePreferences.setCustomColorHex(null)
                            themePreferences.clearAnimeColorLayer()
                            // The retained cover colour outranks a palette in
                            // `Theme.kt`, so without this the tap moved the check
                            // mark (the selection terms already exclude the
                            // retained tint) and changed nothing the app drew. A
                            // pick is the reader taking the accent back, which is
                            // what `releaseAnimeRetainedColor` does.
                            themePreferences.releaseAnimeRetainedColor()
                            themePreferences.setUseDynamicColor(false)
                            themePreferences.setPalette(palette.id)
                        }
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        SettingsFieldLabel(text = "Custom hue")
        Spacer(modifier = Modifier.height(10.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            customHues.forEach { (hex, name) ->
                HueChip(
                    hex = hex,
                    name = name,
                    // A retained cover colour writes its hex into the custom
                    // accent, so a show whose cover happens to match a preset hue
                    // used to light that chip while the anime's tinted scheme - not
                    // the hue - was what the app drew.
                    isSelected = settings.customColorHex?.equals(hex, ignoreCase = true) == true &&
                        settings.retainedAnimeColorHex == null &&
                        !settings.animeThemeActive &&
                        !settings.useDynamicColor,
                    onClick = {
                        scope.launch {
                            // Picking a hue used to leave an active anime colour
                            // in place, and because the anime colour outranks
                            // everything in `Theme.kt`, the new hue appeared to
                            // do nothing. It now steps the anime adaptation off,
                            // like the palette picker does - and the wallpaper
                            // with it, which is the other override that made this
                            // chip a control that could not change anything.
                            themePreferences.clearAnimeColorLayer()
                            // Same reason as the palette arm: the kept cover colour
                            // outranks a custom hue, so a hue picked while it was
                            // present was stored and never drawn. Tapping the
                            // selected hue to go back to the palette releases it
                            // too - the palette is the destination either way.
                            themePreferences.releaseAnimeRetainedColor()
                            themePreferences.setUseDynamicColor(false)
                            themePreferences.setCustomColorHex(
                                if (settings.customColorHex?.equals(hex, ignoreCase = true) == true) null else hex
                            )
                        }
                    }
                )
            }
        }

        Text(
            text = when {
                // The wallpaper outranks a stored hue, and the two are separate
                // preferences, so naming the hue here would name a colour the app
                // is not drawing.
                settings.useDynamicColor ->
                    "Your wallpaper is providing the accent. Pick a palette or a hue to switch to it."
                // The retained cover colour writes its hex into the same stored
                // key a picked hue uses, so the custom-hue arm below would name
                // a kept title colour as the reader's own pick - the same
                // mislabel the chip selection already guards against.
                settings.retainedAnimeColorHex != null ->
                    "Keeping a title's colour (${settings.retainedAnimeColorHex}). " +
                        "Pick a palette or a hue to take the accent back."
                // The hue chips toggle, and nothing on the chip says so. Naming the
                // way back is cheaper than a second "None" chip that would be the
                // only uncoloured circle in the row.
                settings.customColorHex != null ->
                    "Custom hue: ${settings.customColorHex}. Tap it again to go back to the palette."
                // A hint, not a state: this arm is also reached while an anime
                // colour or a retained cover colour is what the theme is drawing,
                // so claiming "the palette provides the accent" here would be the
                // same wrong-label bug the pill above had. It says what the chips
                // do instead.
                else -> "Pick a hue to set the accent yourself. Tap the selected " +
                    "hue again to go back to the palette."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp)
        )
    }
}

/**
 * One brand in the palette picker: a rounded card washed with the palette's own
 * key colours as a gradient, so two similar blues are told apart by their
 * primary family rather than by reading the label.
 */
@Composable
private fun PaletteCard(
    palette: ThemePalette,
    selected: Boolean,
    onClick: () -> Unit
) {
    // Draw the palette in the mode the app is actually in. The swatch used to mix
    // `dark.primary` (tone 80) with `light.primary` (tone 40) and `dark.secondary`,
    // so every card ran light-to-dark-to-light and no longer looked like any one
    // coherent scheme - and the selected border was always the dark-mode primary,
    // which is a pale pastel on a light card.
    val dark = LocalAppDarkTheme.current
    val swatchScheme = if (dark) palette.dark else palette.light
    val checkInk = inkOn(swatchScheme.secondary)
    // `outlineVariant` is a scheme role and the scheme is animated, so a colour
    // spring aimed at it re-targeted on every frame of a theme change. One progress,
    // live endpoints.
    val borderColor = rememberStateColor(
        active = selected,
        whenInactive = MaterialTheme.colorScheme.outlineVariant,
        whenActive = swatchScheme.primary,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "palette_border_color"
    )
    val cardShape = RoundedCornerShape(ExpressiveShapes.MediumCorner)
    val swatchShape = RoundedCornerShape(ExpressiveShapes.SmallCorner)

    // Shared with the `clickable` below so a drag that starts on the card does
    // not spring it: the source reports press only until the gesture is claimed.
    val pressSource = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .clip(cardShape)
            .bouncyPress(pressedScale = 0.94f, interactionSource = pressSource)
            .clickable(
                interactionSource = pressSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {
                // The name is the one drawn under the swatch, and `clickable`
                // already merges that in - so this adds what the card could not
                // say before: which one is chosen. The check mark used to carry a
                // `contentDescription` equal to that same visible name, which the
                // merge then read out twice once a palette was selected ("Kitsu
                // Kitsu"); the description is gone and the state is a property.
                this.selected = selected
                role = Role.RadioButton
            }
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(width = 64.dp, height = 46.dp)
                .clip(swatchShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            swatchScheme.primary,
                            swatchScheme.secondary,
                            swatchScheme.tertiary
                        )
                    )
                )
                // One width, animated colour. The selected state is fully carried
                // by [borderColor]; growing the stroke resized the card by a pixel
                // and could not crossfade.
                .border(
                    width = 1.5.dp,
                    color = borderColor,
                    shape = swatchShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Surface(
                    shape = CircleShape,
                    // Opposite the chosen ink so the badge stays visible on both a
                    // dark light-mode swatch and a pale dark-mode one.
                    color = if (checkInk == Color.White) {
                        Color.Black.copy(alpha = 0.30f)
                    } else {
                        Color.White.copy(alpha = 0.30f)
                    },
                    modifier = Modifier.size(22.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = AppVectorIcons.CheckCircle,
                            // The merged semantics above already name the card, and
                            // the name is drawn below it: a description here would
                            // make a screen reader say it twice.
                            contentDescription = null,
                            tint = checkInk,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = palette.displayName,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * One custom hue as a round chip with a white/black check chosen for contrast
 * against the hue itself.
 */
@Composable
private fun HueChip(
    hex: String,
    name: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val color = DynamicThemeBuilder.parseHexColor(hex) ?: MaterialTheme.colorScheme.surfaceContainerHigh
    val checkColor = inkOn(color)
    // Constant ring, animated colour: a selected hue used to thicken the border,
    // which made the chip resize and moved the chips beside it. Both endpoints are
    // scheme roles, so the decision animates and the roles are read live.
    val ring = rememberStateColor(
        active = isSelected,
        whenInactive = MaterialTheme.colorScheme.outlineVariant,
        whenActive = MaterialTheme.colorScheme.onSurface,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "hue_chip_ring"
    )

    // The chip's own source, as on the palette card above: one press, reported
    // by the control that also owns the gesture.
    val pressSource = remember { MutableInteractionSource() }
    Surface(
        shape = CircleShape,
        color = color,
        tonalElevation = if (isSelected) 6.dp else 1.dp,
        border = BorderStroke(width = 1.5.dp, color = ring),
        modifier = Modifier
            // 48dp, not 44: a hue is a target, and the row has the width.
            .size(48.dp)
            .bouncyPress(pressedScale = 0.88f, interactionSource = pressSource)
            .clickable(
                interactionSource = pressSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            // The chip is a colour and nothing else, so the name has to be spoken:
            // it used to hang off the check mark, which only exists once the chip is
            // selected, leaving every other hue as an unlabelled circle.
            .semantics {
                contentDescription = name
                this.selected = isSelected
                role = Role.RadioButton
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isSelected) {
                Icon(
                    imageVector = AppVectorIcons.CheckCircle,
                    // Named on the chip above, not here.
                    contentDescription = null,
                    tint = checkColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * The ink that reads on a hue chip: whichever of black or white measures higher.
 *
 * This used to threshold `calculateLuminance` at 0.5, which picks white for
 * everything at or below it - and six of the eleven preset hues sit there
 * (cyan, jade, green, amber, flame, crimson), where white measures 2.16:1 to
 * 3.68:1 and black 4.80:1 to 9.74:1. The crossover where the two are equal is a
 * luminance of about 0.18, not 0.5; measuring both sides cannot pick the loser.
 */
internal fun inkOn(color: Color): Color {
    val argb = color.toArgb()
    val onWhite = Contrast.ratio(0xFFFFFFFF.toInt(), argb)
    val onBlack = Contrast.ratio(0xFF000000.toInt(), argb)
    return if (onWhite >= onBlack) Color.White else Color.Black
}

/** Three dots showing a colour family at a glance (used for the wallpaper row). */
@Composable
private fun ColorTriple(
    first: Color,
    second: Color,
    third: Color
) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        listOf(first, second, third).forEach { color ->
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            )
        }
    }
}

/** The fixed hues the custom-accent picker offers, with display names. */
private val customHues = listOf(
    "#0057B7" to "Blue",
    "#E91E63" to "Rose",
    "#9C27B0" to "Violet",
    "#673AB7" to "Indigo",
    "#00BCD4" to "Cyan",
    "#00BFA5" to "Jade",
    "#4CAF50" to "Green",
    "#FF9800" to "Amber",
    "#FF5722" to "Flame",
    "#F44336" to "Crimson",
    "#607D8B" to "Slate"
)