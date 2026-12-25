package com.anisequel.ui.screens.login

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.MotionStyle
import com.anisequel.data.repository.RefreshInterval
import com.anisequel.data.repository.ThemeMode
import com.anisequel.domain.card.CardDesign
import com.anisequel.domain.card.MediaCardStyle
import com.anisequel.domain.jokes.JokeFrequency
import com.anisequel.domain.ui.DisplayDpi
import com.anisequel.domain.ui.LibraryViewMode
import com.anisequel.domain.ui.PosterSource
import com.anisequel.domain.ui.UiSize
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.screens.settings.BackupRestoreCard
import com.anisequel.ui.screens.settings.RefreshIntervalPicker
import com.anisequel.ui.screens.settings.SectionCard
import com.anisequel.ui.screens.settings.SwitchRow
import com.anisequel.ui.screens.settings.motionDescription
import com.anisequel.ui.theme.rememberDeviceDensityDpi
import java.util.Locale
import kotlin.math.roundToInt
import com.anisequel.ui.components.expressive.ExpressiveShapes

/** The wizard's choices, bundled so one page can receive all of them in one value. */
internal data class SetupDraft(
    val displayDpi: Int,
    val posterSource: String,
    val theme: String,
    val useDynamicColor: Boolean,
    val fontScale: Float,
    val retainAnimeColor: Boolean,
    val motion: String,
    val jokesEnabled: Boolean,
    val jokeFrequency: String,
    val refreshInterval: String,
    val searchShortcut: Boolean,
    val tiersShortcut: Boolean,
    val searchAnimeEnabled: Boolean,
    val searchMangaEnabled: Boolean,
    val notificationsTopBar: Boolean,
    /**
     * Stored appearance the walk does not edit, carried so the previews draw
     * the reader's actual palette/font instead of the shipped defaults.
     * Not written by the save path - onboarding has no control for these.
     */
    val previewTheme: SetupPreviewTheme,
    /** The stored card look, likewise preview-only (see [previewTheme]). */
    val cardStyle: MediaCardStyle,
    val cardDesign: CardDesign,
    val libraryView: LibraryViewMode
)

/**
 * The stored theme context the previews render inside. See [SetupDraft].
 */
internal data class SetupPreviewTheme(
    val paletteId: String,
    val trueBlack: Boolean,
    val systemFontStorage: String,
    val customFontPath: String?,
    val customFontBoldPath: String?
)

/**
 * The text-size stops offered on the Size page, beside the density presets.
 *
 * Three named stops rather than the Settings slider: the walk asks "comfortable
 * or not", Settings asks for a number. The store clamps to 75-175% on write, so
 * a value from a previous slider session simply selects no chip and is shown
 * as a percentage.
 */
private val TEXT_SIZE_OPTIONS: List<Pair<Float, String>> = listOf(
    0.9f to "Small",
    1f to "Default",
    1.15f to "Large"
)

/**
 * One question's controls, and the welcome page at index zero.
 *
 * Every picture on these pages is a Settings preview rather than a drawing made
 * for setup: the card frame, theme card, type specimen, motion sample, toast
 * pill and bottom bar all come from `ui/screens/settings`. The page
 * brings the question and the draft; the preview components bring the pixels.
 *
 * The branching lives here, in its own function: it is not the wizard's control
 * flow, and keeping it out of the dialog is what keeps the host readable.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SetupStepChoices(
    index: Int,
    draft: SetupDraft,
    onDraftChange: (SetupDraft) -> Unit,
    onBackupRestored: (() -> Unit)? = null
) {
    when (index) {
        0 -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SetupWelcomePreview(draft)
            WelcomePerks()
        }
        1 -> SectionCard(
            title = "Display size",
            icon = AppVectorIcons.Tune,
            subtitle = "The sample is drawn at the size you tap. Fine-tune it later in " +
                "Settings > Type & display."
        ) {
            SetupSizePreview(draft)
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_ui_size")
            ) {
                UiSize.entries.forEach { option ->
                    ExpressiveStateChip(
                        label = option.displayName,
                        selected = UiSize.of(draft.displayDpi) == option,
                        onClick = { onDraftChange(draft.copy(displayDpi = option.dpi)) },
                        role = Role.RadioButton,
                        minTouchTargetHeight = 48.dp,
                        animateSelection = false,
                        onClickLabel = "Draw the app at the ${option.displayName} UI size",
                        modifier = Modifier.testTag(
                            "onboarding_ui_size_${option.name.lowercase(Locale.ROOT)}"
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = UiSize.of(draft.displayDpi)?.blurb
                    ?: "A custom density. You can adjust it in Settings > Type & display.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Manual · ${DisplayDpi.clamp(draft.displayDpi)} dpi",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Your device reports ${rememberDeviceDensityDpi()} dpi. " +
                    "You can switch the app to Automatic density later in " +
                    "Settings > Type & display.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Text size",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            ChoiceChips(
                values = TEXT_SIZE_OPTIONS.map { option ->
                    option.first.toString() to option.second
                },
                selected = draft.fontScale.toString(),
                onSelect = { onDraftChange(draft.copy(fontScale = it.toFloat())) },
                tag = "onboarding_font_scale"
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${(draft.fontScale * 100).roundToInt()}% text. The sample " +
                    "above is drawn at this size; fine-tune the slider later in " +
                    "Settings > Type & display.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        2 -> SectionCard(
            title = "Poster art",
            icon = AppVectorIcons.SectionAppearance,
            subtitle = "Sample covers in the real card frame. The art source applies " +
                "to your real posters - these stand-ins are tinted samples, chosen " +
                "the same either way. Change it later in Settings > Interface > Poster art."
        ) {
            SetupPosterPreview(draft)
            Spacer(modifier = Modifier.height(12.dp))
            ChoiceChips(
                values = PosterSource.entries.map { it.storageValue to it.displayName },
                selected = draft.posterSource,
                onSelect = { onDraftChange(draft.copy(posterSource = it)) },
                tag = "onboarding_poster_source"
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = PosterSource.fromStorage(draft.posterSource).blurb,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        3 -> SectionCard(
            title = "Theme",
            icon = AppVectorIcons.ThemeDark,
            subtitle = "The card repaints as you choose. It is the same theme preview " +
                "Settings uses."
        ) {
            SetupThemePreview(draft)
            Spacer(modifier = Modifier.height(12.dp))
            ChoiceChips(
                values = listOf(
                    ThemeMode.SYSTEM.storageValue to "System",
                    ThemeMode.LIGHT.storageValue to "Light",
                    ThemeMode.DARK.storageValue to "Dark"
                ),
                selected = draft.theme,
                onSelect = { onDraftChange(draft.copy(theme = it)) },
                tag = "onboarding_theme"
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = when (ThemeMode.fromStorage(draft.theme)) {
                    ThemeMode.LIGHT ->
                        "Always light, even if your phone is in dark mode."
                    ThemeMode.DARK ->
                        "Always dark, even if your phone is in light mode."
                    else -> "Follows your phone's light or dark appearance."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            SwitchRow(
                title = "Material You",
                subtitle = "Colour the app from your wallpaper. Off keeps " +
                    "AniSequel's own palette, whatever the wallpaper is.",
                checked = draft.useDynamicColor,
                onCheckedChange = { onDraftChange(draft.copy(useDynamicColor = it)) },
                modifier = Modifier.testTag("onboarding_dynamic_color")
            )
        }
        4 -> SectionCard(
            title = "Title colour",
            icon = AppVectorIcons.SectionAppearance,
            subtitle = "An example cover colour, applied the way the app applies a real one."
        ) {
            SetupColourPreview(draft)
            Spacer(modifier = Modifier.height(12.dp))
            SwitchRow(
                title = "Keep a title's colour",
                subtitle = "Opening a show tints the app, and the colour stays " +
                    "after you leave its page.",
                checked = draft.retainAnimeColor,
                onCheckedChange = { onDraftChange(draft.copy(retainAnimeColor = it)) },
                modifier = Modifier.testTag("onboarding_retain_anime_color")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (draft.retainAnimeColor) {
                    "On: the app takes each title's cover colour and keeps the last one. " +
                        "The preview uses the blue of the sample cover."
                } else {
                    "Off: every page uses your own theme. You can turn this on later."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        5 -> SectionCard(
            title = "Motion",
            icon = AppVectorIcons.SectionMotion,
            subtitle = "Tap the sample to replay it with the selected spring."
        ) {
            val selectedMotion = MotionStyle.fromStorage(draft.motion)
            SetupMotionPreview(draft)
            Spacer(modifier = Modifier.height(10.dp))
            ChoiceChips(
                values = MotionStyle.entries.map {
                    it.storageValue to it.displayName
                },
                selected = draft.motion,
                onSelect = { onDraftChange(draft.copy(motion = it)) },
                tag = "onboarding_motion"
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = motionDescription(selectedMotion),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        6 -> SectionCard(
            title = "Jokes",
            icon = AppVectorIcons.Star,
            subtitle = "The pill below is the real toast, not a drawing of it."
        ) {
            SwitchRow(
                title = "Ani-chan's jokes",
                subtitle = "Keep the app's occasional one-liners on.",
                checked = draft.jokesEnabled,
                onCheckedChange = { onDraftChange(draft.copy(jokesEnabled = it)) },
                modifier = Modifier.testTag("onboarding_jokes_switch")
            )
            Spacer(modifier = Modifier.height(12.dp))
            SetupJokePreview(draft)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (draft.jokesEnabled) {
                    "The pill appears now and then, at the frequency you pick below."
                } else {
                    "Jokes are off. The pill still shows what you can turn on later."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (draft.jokesEnabled) {
                Spacer(modifier = Modifier.height(10.dp))
                ChoiceChips(
                    values = JokeFrequency.entries.map {
                        it.storageValue to it.displayName
                    },
                    selected = draft.jokeFrequency,
                    onSelect = { onDraftChange(draft.copy(jokeFrequency = it)) },
                    tag = "onboarding_joke_frequency"
                )
            }
        }
        7 -> SectionCard(
            title = "List refresh",
            icon = AppVectorIcons.Refresh,
            subtitle = "How old your saved list may get before the app asks again"
        ) {
            RefreshIntervalPicker(
                selected = RefreshInterval.fromStorage(draft.refreshInterval),
                onSelect = { onDraftChange(draft.copy(refreshInterval = it.storageValue)) },
                tag = "onboarding_refresh_interval",
                // Shorter than the Settings copy on purpose: this page asks which
                // interval to start with, and has no saved list yet to describe.
                detail = { interval ->
                    when (interval) {
                        RefreshInterval.ALWAYS ->
                            "Check every time you return to the app."
                        RefreshInterval.MANUAL_ONLY ->
                            "Only the refresh button asks AniList for a new copy."
                        else ->
                            "Ask again after ${interval.displayName} of being away. A " +
                                "shorter interval spends more requests."
                    }
                }
            )
        }
        8 -> SectionCard(
            title = "Bar shortcuts",
            icon = AppVectorIcons.Search,
            subtitle = "Search and Tiers add their page to the bottom bar and their " +
                "shortcut to the top bar; the bell sits in the top bar. The phone below " +
                "shows both."
        ) {
            SetupShortcutPreview(draft)
            Spacer(modifier = Modifier.height(12.dp))
            SwitchRow(
                title = "Catalogue search",
                subtitle = "Add a Search tab to the bottom bar and the magnifier to the top bar.",
                checked = draft.searchShortcut,
                onCheckedChange = { onDraftChange(draft.copy(searchShortcut = it)) },
                modifier = Modifier.testTag("onboarding_search_shortcut")
            )
            Spacer(modifier = Modifier.height(8.dp))
            SwitchRow(
                title = "Tier lists",
                subtitle = "Add a Tiers tab to the bottom bar and its shortcut to the top bar.",
                checked = draft.tiersShortcut,
                onCheckedChange = { onDraftChange(draft.copy(tiersShortcut = it)) },
                modifier = Modifier.testTag("onboarding_tiers_shortcut")
            )
            Spacer(modifier = Modifier.height(8.dp))
            SwitchRow(
                title = "Anime search",
                subtitle = "Let the Search page include anime results.",
                checked = draft.searchAnimeEnabled,
                onCheckedChange = {
                    onDraftChange(draft.copy(searchAnimeEnabled = it))
                },
                modifier = Modifier.testTag("onboarding_search_anime")
            )
            Spacer(modifier = Modifier.height(8.dp))
            SwitchRow(
                title = "Manga search",
                subtitle = "Let the Search page include manga results. " +
                    "Turning both halves off hides the Search tab and its shortcut, " +
                    "as in Settings.",
                checked = draft.searchMangaEnabled,
                onCheckedChange = {
                    onDraftChange(draft.copy(searchMangaEnabled = it))
                },
                modifier = Modifier.testTag("onboarding_search_manga")
            )
            Spacer(modifier = Modifier.height(8.dp))
            SwitchRow(
                title = "Notification bell",
                subtitle = "Show the inbox bell in the top bar.",
                checked = draft.notificationsTopBar,
                onCheckedChange = { onDraftChange(draft.copy(notificationsTopBar = it)) },
                modifier = Modifier.testTag("onboarding_notifications_top_bar")
            )
        }
        9 -> BackupRestoreCard(onRestoreApplied = onBackupRestored)
    }
}

/**
 * The welcome page's three promises.
 *
 * A settings card here would have been a fourth switch page; the first page is the
 * only place the setup can say what it is for, so it says it in the app's own
 * vocabulary rather than with a paragraph of prose.
 */
@Composable
private fun WelcomePerks() {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            OnboardingPerk(
                icon = AppVectorIcons.SequelJump,
                title = "Find what you missed",
                detail = "Sequels, films and side stories from the shows you finished."
            )
            OnboardingPerk(
                icon = AppVectorIcons.ViewGrid,
                title = "A home that reads like yours",
                detail = "A Nova shelf, a card style and a bar you can lift."
            )
            OnboardingPerk(
                icon = AppVectorIcons.Star,
                title = "Nothing is permanent",
                detail = "Every choice here lives in Settings afterwards, and every " +
                    "preview is the real component."
            )
        }
    }
}

@Composable
private fun OnboardingPerk(icon: ImageVector, title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(ExpressiveShapes.MediumCorner))
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceChips(
    values: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    tag: String
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.testTag(tag)
    ) {
        values.forEach { (value, label) ->
            ExpressiveStateChip(
                label = label,
                selected = selected == value,
                onClick = { onSelect(value) },
                role = Role.RadioButton,
                minTouchTargetHeight = 48.dp,
                animateSelection = false,
                modifier = Modifier.testTag("${tag}_$value")
            )
        }
    }
}
