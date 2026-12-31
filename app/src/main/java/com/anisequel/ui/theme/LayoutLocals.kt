package com.anisequel.ui.theme

import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.anisequel.domain.ui.ContinueRailStyle
import com.anisequel.domain.ui.HomeSequelStyle
import com.anisequel.domain.ui.LibraryViewMode
import com.anisequel.domain.ui.MadeForYouStyle
import com.anisequel.domain.ui.NavBarLift
import com.anisequel.domain.ui.NovaHomeSection
import com.anisequel.domain.ui.ProgressBarStyle
import com.anisequel.domain.ui.RefreshAnimationStyle
import com.anisequel.domain.ui.RefreshGifScale
import com.anisequel.domain.ui.RefreshGifSelection

/**
 * How the Info page's progress card is drawn.
 *
 * A dynamic local, like [LocalHomeSequelStyle], so changing it invalidates the
 * bars rather than the app root. The picker is opened from inside the bar, which
 * is several layers below the preferences owner, so the choice is provided here
 * instead of threaded through the detail sheet.
 */
val LocalProgressBarStyle = compositionLocalOf { ProgressBarStyle.DEFAULT }

/**
 * Writes a new progress-bar style.
 *
 * The picker is opened from inside the bar, which is several layers below the
 * preferences owner, and a callback threaded through the detail sheet and its
 * page sections would be easy to miss on the next reader. Provided once at the app
 * root beside [LocalProgressBarStyle]. Defaults to a no-op so a preview or a host
 * without preferences still renders a bar that does not crash when held.
 */
val LocalSetProgressBarStyle = staticCompositionLocalOf<(ProgressBarStyle) -> Unit> { {} }

/**
 * How dense the new Library draws itself.
 *
 * Read by the library grid and by the Settings preview, written only by the
 * preference, so a tap in Settings repaints the real grid on the same trip back.
 */
val LocalLibraryViewMode = staticCompositionLocalOf { LibraryViewMode.DEFAULT }

/**
 * Whether the new Home starts with the Continue Watching rail.
 *
 * A rail is a whole request's worth of covers above the list; the reader who
 * wants Home to be lists and sequels can take it off without losing the feature,
 * which still lives in the Library.
 */
val LocalShowContinueRail = staticCompositionLocalOf { true }

/**
 * How Home's Continue Watching rail draws each card.
 *
 * Dynamic, like [LocalHomeSequelStyle], so picking a rail style invalidates
 * only the cards that read it rather than the Home page around them. The read
 * sits inside each rail item, so a style switch does not replay the page's
 * opening animations or the rail heading.
 */
val LocalContinueRailStyle = compositionLocalOf { ContinueRailStyle.DEFAULT }

/**
 * Whether the title page's capsule carries the Watch Order destination.
 *
 * Dynamic like [LocalProgressBarStyle]: the switch that writes it sits in the
 * Details appearance page, several layers below the preferences owner, and a
 * static local would rebuild the app root's content on every flip for a value
 * only the detail dock and the detail page read. Written only through
 * [LocalSetWatchOrderEnabled].
 */
val LocalWatchOrderEnabled = compositionLocalOf { true }

/** Writes [LocalWatchOrderEnabled]; the Details appearance page's Watch order switch is the only writer. */
val LocalSetWatchOrderEnabled = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

/**
 * Whether Home opens with its rotating greeting above the shortcuts.
 *
 * Read by both the loaded Home page and its skeleton so turning the greeting
 * off does not leave a greeting-shaped placeholder that collapses on the first
 * answer. The switch in Interface > Nova Home is the only writer.
 */
val LocalShowHomeGreeting = staticCompositionLocalOf { true }

/**
 * Whether Home draws its "Made for You" rail.
 *
 * The rail also carries a hide control in its own header, so this local is what
 * makes that one tap persist instead of lasting until the next navigation. Off is
 * not the same as unavailable: the recommendation destination still works, and
 * Interface > Nova Home sections can put the shelf back.
 */
val LocalShowRecommendationRail = staticCompositionLocalOf { true }

/**
 * How Home's "Made for You" rail draws its cards.
 *
 * Dynamic, like [LocalHomeSequelStyle], because a style tap should repaint the
 * rail and the Settings sample, not the Home hero and its animation. The rail is
 * the only reader; title-page recommendation shelves stay on their own compact
 * card so a Home preference cannot silently reshape a title page.
 */
val LocalMadeForYouStyle = compositionLocalOf { MadeForYouStyle.DEFAULT }

/**
 * The reader's order for the new Home's shelves.
 *
 * The read is here rather than in Settings so the page and the drag preview in
 * Settings are drawn from one stored list.
 */
val LocalNovaHomeSectionOrder = staticCompositionLocalOf { NovaHomeSection.DefaultOrder }

/**
 * How the new Home draws its missed sequels: compact rows or poster cards.
 *
 * Read by the Home list and by the Interface page's preview, written only by the
 * preference - so the sample the reader is choosing between is drawn by the same
 * enum the real rows are, and a card style added later cannot appear in one and
 * not the other.
 *
 * A *dynamic* local, though the value changes only when the reader picks a style.
 * It used to be `staticCompositionLocalOf`, which recomposes the provider's whole
 * content on a change - and that is what a style switch looked like on the Home
 * page: the hero's backdrop and the Continue rail were rebuilt from scratch, so
 * their animations started over from their first frame at the same moment every
 * row re-composed. The switch is meant to change how the sequels are drawn and
 * nothing else, and a dynamic local invalidates only the composables that read
 * it - which is now the inside of each sequel item, not the page.
 */
val LocalHomeSequelStyle = compositionLocalOf { HomeSequelStyle.DEFAULT }

/**
 * How far the main bar floats above the bottom edge, in dp.
 *
 * Read by the bar, by every list's bottom clearance and by the Interface page's
 * live preview, so dragging the slider in Settings and leaving the page cannot
 * leave one of the three describing a different position. Provided once at the
 * app root from [com.anisequel.data.repository.InterfacePreferences]; see
 * [com.anisequel.domain.ui.NavBarLift] for the range and why its ceiling is
 * where it is.
 *
 * A *dynamic* local of a [State], unlike its neighbours here. The root animates
 * this value on every frame of the spring between two lift settings, and a
 * `staticCompositionLocalOf` recomposes the provider's entire content when it
 * changes - the whole app, once per frame of an animation whose whole point is to
 * look smooth. Holding the animated `State` itself means the app root supplies it
 * without reading it, so the provider does not recompose per frame either; only
 * the readers - the bar and the handful of containers that reserve clearance -
 * observe the frames they actually draw.
 *
 * The provided value is clamped to [NavBarLift]'s range on **every animated
 * frame**. A spring overshoots, and below zero dp Compose throws rather than
 * drawing a smaller lift, so the provider cannot rely on the stored preference
 * having been clamped at write time.
 *
 * A `Float` rather than an `Int`: the spring's frames are fractional, and rounding
 * each of them to the slider's 4dp step would make a 96dp travel play as a
 * staircase. The stored preference is still whole dp - see [NavBarLift.STEP_DP] -
 * so only the flight between two values is fractional.
 */
val LocalMainBarLift = compositionLocalOf<State<Float>> {
    mutableStateOf(NavBarLift.DEFAULT_DP.toFloat())
}

/**
 * Whether tapping "Add to Planning" asks for a tick or a cross first.
 *
 * Defaults to **true** - the confirmation is the shipped behaviour. The option
 * exists because the previous one-tap add was genuinely quick, and a reader who
 * has decided they trust it should not have to press twice forever; turning this
 * off is the way back to it. Read by
 * [com.anisequel.ui.components.cards.QuickAddPlanningButton], so every card, row
 * and detail sheet honours one switch.
 */
val LocalConfirmPlanningAdd = staticCompositionLocalOf { true }

/** Optional direct catalogue shortcut shown beside the top-bar actions. */
val LocalSearchTopBarShortcut = staticCompositionLocalOf { false }

/**
 * Which namespaces the catalogue page may search.
 *
 * Read by the Search page and written only by Settings, so the chips and the
 * actual request cannot disagree. Both default on: the page keeps the combined
 * search a fresh install has always had until the reader narrows it.
 */
val LocalSearchAnimeEnabled = staticCompositionLocalOf { true }
val LocalSearchMangaEnabled = staticCompositionLocalOf { true }

/** Optional direct tier-list shortcut shown beside the top-bar actions. */
val LocalTierTopBarShortcut = staticCompositionLocalOf { false }

/**
 * Whether the inbox bell is drawn in the dashboard's top bar.
 *
 * Defaults to true because the bell predates the switch and is the only door
 * into the inbox. Settings > Library > Top bar turns it off without disabling
 * the inbox page itself.
 */
val LocalNotificationsTopBarShortcut = staticCompositionLocalOf { true }

/** Whether the top bar draws the app logo mark. Settings > Library > Top bar is the only writer. */
val LocalShowTopBarMark = staticCompositionLocalOf { true }

/**
 * Whether the top bar draws the app name and viewer handle.
 *
 * Separate from [LocalShowTopBarMark] so the mark and the title can be hidden
 * independently; hiding both leaves only the action icons.
 */
val LocalShowTopBarTitle = staticCompositionLocalOf { true }

/**
 * Whether the app is drawing its dark scheme right now.
 *
 * Not the same question as `isSystemInDarkTheme()`, and the difference is a real
 * bug that shipped: Settings > Theme can force Light or Dark, so a reader on a
 * light phone with the app set to Dark was drawn the *light* scheme - while two
 * surfaces kept asking the phone instead of the app. The hero's backdrop and the
 * "Now matching this anime" swatch both derived their accent at
 * `accentColor(seed, dark = isSystemInDarkTheme())`, which picks tone 40 or tone
 * 80 - so on the mismatched pair the swatch was the light tone over a dark sheet,
 * the exact undoing of the "the colour shown is the colour the scheme uses" rule
 * [`com.anisequel.ui.theme.DynamicThemeBuilder.accentColor`] exists for.
 *
 * Provided once by `AniSequelTheme` from the resolved mode. Reads are static: the
 * value changes only when the reader changes the theme, never per frame.
 */
val LocalAppDarkTheme = staticCompositionLocalOf { false }

/** Whether Nova backdrop accent blur is enabled; off by default for performance. */
val LocalNovaBackdropBlur = staticCompositionLocalOf { false }

/**
 * How the pull-to-refresh gesture is drawn, on every refreshable page.
 *
 * Provided once at the app root from `ThemePreferences` (see
 * [com.anisequel.data.repository.ThemeSettings.refreshAnimationStyle]) and
 * read only by the one pull-to-refresh wrapper and the profile's refresh
 * bar, so a pick in Settings repaints the indicator on the next pull
 * without threading a parameter through four screens' navigation graphs.
 *
 * Dynamic rather than static for the reason [LocalHomeSequelStyle] records:
 * a static local recomposes the provider's whole content when it changes,
 * and the provider here is the app root. Only the composables that read the
 * style should pay for a style switch.
 */
val LocalRefreshAnimationStyle = compositionLocalOf { RefreshAnimationStyle.DEFAULT }

data class CustomRefreshGifConfig(
    val selection: RefreshGifSelection? = null,
    val scale: Float = RefreshGifScale.DEFAULT
)

val LocalCustomRefreshGif = compositionLocalOf { CustomRefreshGifConfig() }

/**
 * Opens another user's profile page by AniList id and display name.
 *
 * Provided once at the app root so the title page's friends row can open a
 * profile from inside its dialog window. The row used to say it could not be
 * tapped because opening a profile would mean threading a callback through every
 * host that draws the sheet; a local is the one wiring that reaches all of them
 * at once. The default no-op keeps previews and demo hosts inert.
 */
val LocalOpenUserProfile = staticCompositionLocalOf<(Int, String) -> Unit> { { _, _ -> } }

/**
 * Opens an AniList entity link on its in-app page, returning false when the URL
 * is not one this app knows how to route.
 *
 * Provided once at the root beside [LocalOpenUserProfile] so every Markdown
 * surface - bios, comments, activity posts, synopses, person biographies - handles
 * AniList links the same way without threading a callback through each renderer.
 * The default declines the link, which leaves previews and standalone previews on
 * the ordinary external-link fallback.
 */
val LocalAniListLinkOpener = staticCompositionLocalOf<(String) -> Boolean> { { false } }

