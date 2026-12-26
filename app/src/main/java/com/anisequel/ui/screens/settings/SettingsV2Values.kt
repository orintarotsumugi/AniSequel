package com.anisequel.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.repository.InterfacePreferences
import com.anisequel.data.repository.JokePreferences
import com.anisequel.data.repository.QuickAddPreferences
import com.anisequel.data.repository.ThemeMode
import com.anisequel.data.repository.ThemePreferences
import com.anisequel.data.repository.ThemeSettings
import com.anisequel.domain.card.MediaCardStyle
import com.anisequel.domain.jokes.JokeSettings
import com.anisequel.domain.ui.DpiMode
import kotlin.math.roundToInt

/**
 * Values for the v2 shelf rows one level below a page.
 *
 * Read from the same preference instances the pages write through, once at the
 * Settings screen, and provided as a map keyed by the row's test tag. A row with
 * no honest answer stays absent and draws no value, matching the hub's rule.
 */
@Composable
internal fun rememberSettingsV2RowValues(
    themePreferences: ThemePreferences,
    interfacePreferences: InterfacePreferences,
    quickAddPreferences: QuickAddPreferences,
    jokePreferences: JokePreferences
): Map<String, String> {
    val theme by themePreferences.settings.collectAsStateWithLifecycle(
        initialValue = ThemeSettings(themeMode = ThemeMode.DEFAULT, useDynamicColor = true)
    )
    val iface by interfacePreferences.settings.collectAsStateWithLifecycle(
        initialValue = InterfacePreferences.InterfaceSettings()
    )
    val cardStyle by interfacePreferences.cardStyle.collectAsStateWithLifecycle(
        initialValue = MediaCardStyle.DEFAULT
    )
    val quickAdd by quickAddPreferences.settings.collectAsStateWithLifecycle(
        initialValue = QuickAddPreferences.QuickAddSettings()
    )
    val jokes by jokePreferences.settings.collectAsStateWithLifecycle(
        initialValue = JokeSettings()
    )

    return remember(theme, iface, cardStyle, quickAdd, jokes) {
        buildMap {
            put("interface_row_motion", theme.motionStyle.displayName)
            put("interface_row_pull_to_refresh", theme.refreshAnimationStyle.displayName)
            put("theme_row_background", if (theme.trueBlack) "OLED on" else "OLED off")
            put(
                "type_row_text",
                "${theme.systemFont.displayName} · ${(theme.fontScale * 100).roundToInt()}%"
            )
            put("interface_row_layout", "Lift ${iface.mainBarLift} dp")
            put("interface_row_nova_home", iface.madeForYouStyle.displayName)
            put("interface_row_sequels", iface.homeSequelStyle.displayName)
            put("interface_row_library", iface.libraryView.displayName)
            put("card_design_row_poster", iface.posterSource.displayName)
            put(
                "card_design_row_text",
                "${iface.cardDesign.size.displayName} · ${(iface.cardDesign.titleScale * 100).roundToInt()}%"
            )
            put(
                "type_row_scale",
                if (iface.dpiMode == DpiMode.AUTOMATIC) {
                    "Automatic"
                } else {
                    "${iface.displayDpi} dpi"
                }
            )
            put("card_design_row_shape", cardStyle.displayName)
            put(
                "interface_row_gestures",
                "${quickAdd.holdDurationSeconds}s hold · ${if (quickAdd.swipeEnabled) "Swipe on" else "Swipe off"}"
            )
            put("joke_row_persona", if (!jokes.enabled) "Off" else jokes.displayName)
            put("joke_row_pace", jokes.frequency.displayName)
            put(
                "joke_row_placement",
                "${jokes.position.displayName} · ${jokes.scope.displayName}"
            )
            put("joke_row_tones", "${jokes.tones.size} topics")
        }
    }
}
