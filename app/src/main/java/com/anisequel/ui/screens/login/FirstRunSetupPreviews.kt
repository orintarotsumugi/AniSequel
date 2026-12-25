package com.anisequel.ui.screens.login

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.MotionStyle
import com.anisequel.data.repository.SystemFont
import com.anisequel.data.repository.ThemeMode
import com.anisequel.data.repository.ThemeSettings
import com.anisequel.domain.jokes.JokeFrequency
import com.anisequel.domain.jokes.JokeSettings
import com.anisequel.domain.ui.DisplayDpi
import com.anisequel.domain.ui.DpiMode
import com.anisequel.domain.ui.PosterSource
import com.anisequel.ui.components.cards.LocalPosterSource
import com.anisequel.ui.navigation.enabledMainTabs
import com.anisequel.ui.screens.settings.BottomBarLiftPreview
import com.anisequel.ui.screens.settings.CardDesignPreview
import com.anisequel.ui.screens.settings.JokePillPreview
import com.anisequel.ui.screens.settings.MotionSample
import com.anisequel.ui.screens.settings.SAMPLE_PREVIEW_COVER_COLOR
import com.anisequel.ui.screens.settings.ThemePreviewCard
import com.anisequel.ui.screens.settings.TypeSpecimenPreview
import com.anisequel.ui.screens.settings.previewSamples
import com.anisequel.ui.theme.AniSequelTheme
import com.anisequel.ui.theme.ThemePalette
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * The live previews first-run setup shows, drawn by the Settings components.
 *
 * The walk used to describe each choice with chips and a paragraph, and its few
 * pictures were bespoke drawings that could drift from the controls they stood in
 * for. Every panel here calls the component Settings itself renders - the
 * card-design frame, the theme card, the type specimen, the real toast pill and
 * the bottom bar - so a preview cannot disagree with the app it is previewing.
 *
 * ## Why a nested theme
 *
 * The draft choices are not saved until Finish, so the root theme still has the
 * old values. Each panel renders inside a theme built from the draft: Light/Dark
 * repaints the card immediately, the Size page draws the specimen at the draft
 * density, and Motion replays with the draft spring. The nested theme restores the
 * previous global motion speed when it leaves composition (see AniSequelTheme), so
 * closing setup cannot leave the app on the preview's style.
 */
@Composable
internal fun SetupWelcomePreview(draft: SetupDraft) {
    SetupLiveTheme(draft) {
        ThemePreviewCard(themeSettings = draftThemeSettings(draft))
    }
}

/** The actual type specimen at the draft density, in the app's own surface. */
@Composable
internal fun SetupSizePreview(draft: SetupDraft) {
    SetupLiveTheme(draft) {
        Surface(
            shape = RoundedCornerShape(ExpressiveShapes.ExtraLargeCorner),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            TypeSpecimenPreview(
                fontScale = draft.fontScale,
                displayDpi = DisplayDpi.clamp(draft.displayDpi),
                automatic = false,
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

/**
 * The real card-design frame with sample posters from the selected source.
 *
 * The label says "sample" because setup has no library yet; the frame, spacing,
 * card and bar are the ones Settings draws. Overriding [LocalPosterSource] here,
 * beside the setup host providing the BetterPosters API, is what makes the
 * BetterPosters choice reach the preview.
 */
@Composable
internal fun SetupPosterPreview(draft: SetupDraft) {
    val source = PosterSource.fromStorage(draft.posterSource)
    SetupLiveTheme(draft) {
        CompositionLocalProvider(LocalPosterSource provides source) {
            CardDesignPreview(
                // The stored card look, not the shipped one: the preview used
                // to hardcode both defaults, so a re-shown walk described a
                // card the reader had already restyled.
                style = draft.cardStyle,
                design = draft.cardDesign,
                entries = previewSamples(6),
                viewMode = draft.libraryView,
                barTabs = enabledMainTabs(
                    tierListTab = draft.tiersShortcut,
                    searchTab = draft.searchShortcut,
                    searchAnimeEnabled = draft.searchAnimeEnabled,
                    searchMangaEnabled = draft.searchMangaEnabled
                ),
                previewLabel = "Preview · sample cards · ${source.displayName}"
            )
        }
    }
}

/** The live theme card, with the selected mode already applied around it. */
@Composable
internal fun SetupThemePreview(draft: SetupDraft) {
    SetupLiveTheme(draft) {
        ThemePreviewCard(themeSettings = draftThemeSettings(draft))
    }
}

/**
 * The same theme card under an example cover colour.
 *
 * Setup cannot know which title the reader will open first, so this uses the blue
 * of the built-in sample cover and says so in the page copy. The tint itself is
 * the app's real cover-colour scheme, not a painted-on swatch: switching the
 * retain choice on and off adds and removes it exactly as the app would.
 */
@Composable
internal fun SetupColourPreview(draft: SetupDraft) {
    val sampleHex = SAMPLE_PREVIEW_COVER_COLOR.takeIf { draft.retainAnimeColor }
    SetupLiveTheme(draft, sampleAnimeColorHex = sampleHex) {
        ThemePreviewCard(themeSettings = draftThemeSettings(draft, animeColor = sampleHex))
    }
}

/** The Motion sample driven by the draft spring. */
@Composable
internal fun SetupMotionPreview(draft: SetupDraft) {
    SetupLiveTheme(draft) {
        MotionSample(style = MotionStyle.fromStorage(draft.motion))
    }
}

/** The actual toast pill, using the draft switch and frequency. */
@Composable
internal fun SetupJokePreview(draft: SetupDraft) {
    SetupLiveTheme(draft) {
        JokePillPreview(
            settings = JokeSettings(
                enabled = draft.jokesEnabled,
                frequency = JokeFrequency.fromStorage(draft.jokeFrequency)
            )
        )
    }
}

/**
 * The actual bottom bar with the draft shortcut tabs on it, its header carrying
 * the matching top-bar shortcuts. One draft choice writes both surfaces (see
 * the finish path), so the preview shows both halves: the page is titled for
 * the shortcuts, and a bottom bar alone was only half the answer it writes.
 */
@Composable
internal fun SetupShortcutPreview(draft: SetupDraft) {
    SetupLiveTheme(draft) {
        BottomBarLiftPreview(
            liftDp = 0,
            tabs = enabledMainTabs(
                tierListTab = draft.tiersShortcut,
                searchTab = draft.searchShortcut,
                searchAnimeEnabled = draft.searchAnimeEnabled,
                searchMangaEnabled = draft.searchMangaEnabled
            ),
            showSearchShortcut = draft.searchShortcut,
            showTierShortcut = draft.tiersShortcut
        )
    }
}

/**
 * Renders [content] under the draft's theme, motion and display density.
 *
 * `DpiMode.MANUAL` because setup always writes a concrete number; Automatic is a
 * later advanced choice in Settings. [sampleAnimeColorHex] is only used by the
 * title-colour page, where the sample cover stands in for the title no one has
 * opened yet.
 */
@Composable
private fun SetupLiveTheme(
    draft: SetupDraft,
    sampleAnimeColorHex: String? = null,
    content: @Composable () -> Unit
) {
    val retainedAnimeColor = if (draft.retainAnimeColor) sampleAnimeColorHex else null
    AniSequelTheme(
        themeMode = ThemeMode.fromStorage(draft.theme),
        // The draft's own switches, not hardcoded true/1f: the preview used
        // to always show Material You at 100% text, so the Theme and Size
        // pages described an app the reader had not chosen. Palette, true
        // black and typeface are the stored ones (see SetupPreviewTheme).
        dynamicColor = draft.useDynamicColor,
        palette = ThemePalette.fromStorage(draft.previewTheme.paletteId),
        trueBlack = draft.previewTheme.trueBlack,
        fontScale = draft.fontScale,
        systemFont = SystemFont.fromStorage(draft.previewTheme.systemFontStorage),
        customFontPath = draft.previewTheme.customFontPath,
        customFontBoldPath = draft.previewTheme.customFontBoldPath,
        motionStyle = MotionStyle.fromStorage(draft.motion),
        animeThemeActive = retainedAnimeColor != null,
        animeThemeColorHex = retainedAnimeColor,
        animeThemeRetainedColorHex = retainedAnimeColor,
        // The draft is not the app's live theme, and every chip tap updates it.
        // Letting the 48-role scheme cross-fade run inside the preview made a
        // page of choices repaint through a spring per role on every tap; the
        // preview's job is to show the destination, not to animate the journey.
        animateColors = false,
        displayDpi = DisplayDpi.clamp(draft.displayDpi),
        dpiMode = DpiMode.MANUAL
    ) {
        content()
    }
}

private fun draftThemeSettings(
    draft: SetupDraft,
    animeColor: String? = null
): ThemeSettings = ThemeSettings(
    themeMode = ThemeMode.fromStorage(draft.theme),
    useDynamicColor = draft.useDynamicColor,
    paletteId = draft.previewTheme.paletteId,
    trueBlack = draft.previewTheme.trueBlack,
    fontScale = draft.fontScale,
    systemFont = SystemFont.fromStorage(draft.previewTheme.systemFontStorage),
    customFontPath = draft.previewTheme.customFontPath,
    customFontBoldPath = draft.previewTheme.customFontBoldPath,
    motionStyle = MotionStyle.fromStorage(draft.motion),
    animeThemeEnabled = draft.retainAnimeColor,
    animeThemeActive = animeColor != null && draft.retainAnimeColor,
    animeThemeColorHex = animeColor,
    animeThemeRetainColor = draft.retainAnimeColor
)
