package com.anisequel.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.anisequel.domain.color.ArgbHex
import com.anisequel.domain.ui.RefreshAnimationStyle
import com.anisequel.domain.ui.RefreshGifScale
import com.anisequel.domain.ui.RefreshGifSelection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Internal rather than private so a test can write the keys an older build wrote,
 * which is the only way to cover the upgrade path below. Nothing outside this file
 * should read it: every access goes through `ThemePreferences` and its
 * application-context field.
 */
internal val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "anisequel_theme_prefs"
)

/**
 * The user's appearance choices, persisted.
 *
 * Read once at startup as a plain value rather than a Flow at every call site:
 * the theme wraps the entire app, so it needs a value up front, and a Flow here
 * would only mean every screen collecting the same preference to draw one
 * switch.
 *
 * Material You (dynamic colour) defaults to **on**. A fresh install draws from
 * the wallpaper through [setUseDynamicColor]; a switch beside it keeps the app's
 * own palette one tap away. It was previously unreachable - the flag existed on
 * `AniSequelTheme` but nothing ever set it - so the default now reaches readers
 * instead of leaving the feature dormant.
 */
class ThemePreferences(context: Context) {

    /** Process-scoped writes that must outlive the screen that asked for them. */
    private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * The application context, and every DataStore access through it.
     *
     * `preferencesDataStore` allows exactly one instance per file, and callers hand
     * this class whatever they happen to have: `MainActivity` passes the application
     * context, a detail sheet passes `LocalContext`, which is the Activity. Reading
     * and writing through this field is what keeps both paths on the same store
     * instead of the second one dying with "there is already one instance of
     * DataStore handles that file".
     */
    private val appContext: Context = context.applicationContext

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val THEME_PALETTE = stringPreferencesKey("theme_palette")
        val MOTION_STYLE = stringPreferencesKey("motion_style")

        /**
         * The pull-to-refresh figure. Absent means [RefreshAnimationStyle.DEFAULT]:
         * it is a garnish on a gesture that already worked with the stock
         * indicator, so an install that has never opened the picker keeps the
         * morph rather than a spinner it never asked to lose.
         */
        val REFRESH_ANIMATION_STYLE = stringPreferencesKey("refresh_animation_style")
        val REFRESH_GIF_SELECTION = stringPreferencesKey("refresh_gif_selection")
        val REFRESH_GIF_SCALE = floatPreferencesKey("refresh_gif_scale")
        val TRUE_BLACK = booleanPreferencesKey("true_black")
        val CUSTOM_COLOR_HEX = stringPreferencesKey("custom_color_hex")
        val ANIME_THEME_ENABLED = booleanPreferencesKey("anime_theme_enabled")

        /**
         * Legacy. This build keeps the *applied* anime layer in memory and reads
         * the switch from [ANIME_THEME_ENABLED]; the key is only consulted when
         * the new one has never been written, and removed on the first write so
         * the value never depends on which key a later build reads.
         */
        val ANIME_THEME_ACTIVE = booleanPreferencesKey("anime_theme_active")

        /** Legacy, and dropped rather than adapted: see [ANIME_THEME_ACTIVE]. */
        val ANIME_THEME_COLOR_HEX = stringPreferencesKey("anime_theme_color_hex")

        /**
         * The cover colour this feature wrote into [CUSTOM_COLOR_HEX].
         *
         * Provenance, not a second copy of the accent: it is what lets turning
         * the feature off take back *only* the colour the anime chose, and lets
         * Settings say "keeping this show's colour" about a specific accent
         * instead of guessing from whatever hex happens to be stored.
         */
        val ANIME_THEME_RETAINED_COLOR_HEX = stringPreferencesKey("anime_theme_retained_color_hex")

        /**
         * The artwork's second hue, stored beside the retained colour.
         *
         * The seed alone cannot rebuild the scheme the reader saw: tertiary is
         * either the cover's second colour or Material's blind +60 rotation, and
         * after the sheet closes there is no bitmap left to ask. Persisting it
         * beside the marker is what carries the poster's other hue out of the
         * sheet and into every other screen, instead of the whole app quietly
         * reverting to the synthetic neighbour until the title is opened again.
         *
         * Provenance is the same as the colour's: this key is the feature's, never
         * the reader's, and [removeAnimeClaim] takes it back with the marker.
         */
        val ANIME_THEME_RETAINED_ACCENT_HEX =
            stringPreferencesKey("anime_theme_retained_accent_hex")
        val ANIME_THEME_RETAIN_COLOR = booleanPreferencesKey("anime_theme_retain_color")
        val ANIME_THEME_RETAINED_TINT = stringPreferencesKey("anime_theme_retained_tint")
        val ANIME_THEME_REVERT_DURATION = androidx.datastore.preferences.core.intPreferencesKey("anime_theme_revert_duration")
        val APP_BACKGROUND_COLOR = stringPreferencesKey("app_background_color")

        /**
         * Full screen: the status and navigation bars hidden, revealed by an edge
         * swipe.
         *
         * **Off by default.** Hiding the bars also zeroes every screen's
         * `statusBarsPadding()`, so a top app bar sits flush against the screen
         * edge - which reads as cramped on a device with no cutout, and as a bug on
         * one that has. It is a choice the reader makes in Appearance, not the
         * shape a fresh install lands in.
         */
        val IMMERSIVE_MODE = booleanPreferencesKey("immersive_mode")

        /** The reading scale applied to every text style, 1.0 = as designed. */
        val FONT_SCALE = floatPreferencesKey("font_scale")

        /**
         * A font the reader imported, as an absolute path inside the app's files
         * directory - copied there rather than referenced by URI so the choice
         * survives the granting app being uninstalled.
         */
        val CUSTOM_FONT_PATH = stringPreferencesKey("custom_font_path")
        val CUSTOM_FONT_BOLD_PATH = stringPreferencesKey("custom_font_bold_path")
        val CUSTOM_FONT_NAME = stringPreferencesKey("custom_font_name")

        /**
         * The system face used when no imported font is active.
         *
         * Stored separately from [CUSTOM_FONT_PATH] so importing a file and then
         * removing it returns to the reader's chosen face rather than resetting
         * the whole page. An absent key is [SystemFont.DEFAULT].
         */
        val SYSTEM_FONT = stringPreferencesKey("system_font")

        /** How fast a title too long for its row scrolls, in dp per second. */
        val TITLE_SCROLL_VELOCITY = floatPreferencesKey("title_scroll_velocity_dp")

        /** Which artwork sits behind the Info page, how soft it is, and its tint. */
        val INFO_BACKDROP_SOURCE = stringPreferencesKey("info_backdrop_source")
        val INFO_BACKDROP_BLUR = stringPreferencesKey("info_backdrop_blur")
        val INFO_BACKDROP_TINT = stringPreferencesKey("info_backdrop_tint")
        val INFO_SHOW_WATCH_TIME = booleanPreferencesKey("info_show_watch_time")

        /** Subtle blur on Nova backdrop accents; off by default for performance. */
        val NOVA_BACKDROP_BLUR = booleanPreferencesKey("nova_backdrop_blur")
    }

    /**
     * The stored preferences and the in-memory anime layer, as one stream.
     *
     * Combined rather than collected twice at the call sites: the theme wraps the
     * whole app and needs *one* value, and a screen that watched the layer
     * separately could draw a scheme from the stored half and a label from the
     * other.
     */
    val settings: Flow<ThemeSettings> = combine(
        appContext.themeDataStore.data,
        appliedLayer
    ) { preferences, layer ->
        ThemeSettings(
            themeMode = ThemeMode.fromStorage(preferences[Keys.THEME_MODE]),
            useDynamicColor = preferences[Keys.USE_DYNAMIC_COLOR] ?: true,
            paletteId = preferences[Keys.THEME_PALETTE] ?: "anisequel",
            motionStyle = MotionStyle.fromStorage(preferences[Keys.MOTION_STYLE]),
            motionStudio = MotionStudioStorage.read(preferences),
            refreshAnimationStyle = RefreshAnimationStyle.fromStorage(
                preferences[Keys.REFRESH_ANIMATION_STYLE]
            ),
            refreshGifSelection = RefreshGifSelection.decode(
                preferences[Keys.REFRESH_GIF_SELECTION]
            ),
            refreshGifScale = RefreshGifScale.clamp(
                preferences[Keys.REFRESH_GIF_SCALE] ?: RefreshGifScale.DEFAULT
            ),
            trueBlack = preferences[Keys.TRUE_BLACK] ?: false,
            // A value written by an older build or a hand-edited file can be a
            // string the theme builder cannot parse. Left as-is, the app quietly
            // drew the palette while Settings printed "Custom hue: <garbage>" and
            // no chip looked selected. Normalise at the read boundary so every
            // consumer sees either a usable opaque hex or null.
            customColorHex = preferences[Keys.CUSTOM_COLOR_HEX]
                ?.let { ArgbHex.parse(it)?.let(ArgbHex::format) },
            animeThemeEnabled = preferences[Keys.ANIME_THEME_ENABLED]
                // An upgrade that has never written the new key had the switch on
                // if the old flag was set, which is the honest reading: that flag
                // meant "this feature is what colours my app".
                ?: preferences[Keys.ANIME_THEME_ACTIVE]
                ?: false,
            animeThemeActive = layer != null,
            animeThemeColorHex = layer?.colorHex?.let { ArgbHex.normalize(it) },
            // Normalised like `customColorHex` above: a marker written by an
            // older build (AniList's lowercase `coverColor`) or a hand-edited file
            // must read as the colour it names, not as a second spelling of it -
            // and junk must read as no marker rather than as a kept scheme.
            animeThemeRetainedColorHex = preferences[Keys.ANIME_THEME_RETAINED_COLOR_HEX]
                ?.let { ArgbHex.normalize(it) },
            animeThemeRetainedAccentHex =
                preferences[Keys.ANIME_THEME_RETAINED_ACCENT_HEX]
                    ?.let { ArgbHex.normalize(it) },
            animeThemeAccentHex = layer?.accentHex?.let { ArgbHex.normalize(it) },
            animeThemeRetainColor = preferences[Keys.ANIME_THEME_RETAIN_COLOR] ?: true,
            retainedTint = RetainedTint.fromStorage(preferences[Keys.ANIME_THEME_RETAINED_TINT]),
            // Normalised to the picker's three stops: a hand-edited or older
            // file can hold any int (999999 was read back verbatim and became
            // an eleven-day timer), and the picker displays a fallback for
            // unknown values - the timer has to be the value on screen.
            animeThemeRevertDuration = when (preferences[Keys.ANIME_THEME_REVERT_DURATION]) {
                0 -> 0
                600 -> 600
                else -> 300
            },
            appBackgroundColor = preferences[Keys.APP_BACKGROUND_COLOR]
                ?.let { ArgbHex.normalize(it) },
            // `?: false`: the bars are the default, and only an explicit true -
            // written by the switch - hides them.
            immersive = preferences[Keys.IMMERSIVE_MODE] ?: false,
            fontScale = preferences[Keys.FONT_SCALE] ?: 1f,
            customFontPath = preferences[Keys.CUSTOM_FONT_PATH],
            customFontBoldPath = preferences[Keys.CUSTOM_FONT_BOLD_PATH],
            customFontName = preferences[Keys.CUSTOM_FONT_NAME],
            systemFont = SystemFont.fromStorage(preferences[Keys.SYSTEM_FONT]),
            titleScrollDpPerSecond = preferences[Keys.TITLE_SCROLL_VELOCITY]
                ?: DEFAULT_TITLE_SCROLL_DP_PER_SECOND,
            infoBackdropSource = InfoBackdropSource.fromStorage(
                preferences[Keys.INFO_BACKDROP_SOURCE]
            ),
            infoBackdropBlur = InfoBackdropBlur.fromStorage(
                preferences[Keys.INFO_BACKDROP_BLUR]
            ),
            infoBackdropTint = InfoBackdropTint.fromStorage(
                preferences[Keys.INFO_BACKDROP_TINT]
            ),
            // Absent means shown: an install that has never opened the page's
            // appearance editor gets the line the feature shipped with.
            showInfoWatchTime = preferences[Keys.INFO_SHOW_WATCH_TIME] ?: true,
            novaBackdropBlur = preferences[Keys.NOVA_BACKDROP_BLUR] ?: false,
            isLoaded = true
        )
    }
        // A settings file the platform cannot read must not hold the launch screen
        // forever.
        //
        // `MainActivity` draws the branded placeholder until `isLoaded` is true, and
        // this flow used to be the only thing that could set it. DataStore throws
        // `IOException` on a corrupt or unreadable preferences file (a restore from
        // another device, a crash during a write, a failing flash), the exception
        // terminated the flow, and the app sat on "Restoring your settings..." with
        // no error and no way forward - indistinguishable from a slow disk and
        // permanent. Emitting the defaults is the only recoverable answer: the
        // reader gets the app, and their stored choices are still on disk if the
        // read was merely transient.
        //
        // Only `IOException` is swallowed. A programming error still crashes, because
        // a defaulted theme is not a fix for a bug in the parser.
        .catch { error ->
            if (error is IOException) {
                emit(
                    ThemeSettings(
                        themeMode = ThemeMode.DEFAULT,
                        useDynamicColor = true,
                        isLoaded = true
                    )
                )
            } else {
                throw error
            }
        }

    suspend fun setPalette(paletteId: String) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.THEME_PALETTE] = paletteId
        }
    }

    /**
     * Writes the app's own accent.
     *
     * Also ends the anime feature's claim on it: an explicit pick - including
     * clearing it - is the reader taking the accent back, so the retained marker
     * that lets Settings say "this colour came from that show" has to go with it,
     * or the card would keep describing an accent the reader just replaced.
     */
    suspend fun setCustomColorHex(hex: String?) {
        val clean = ArgbHex.normalize(hex)
        appContext.themeDataStore.edit { preferences ->
            // Every explicit write ends the claim, including one that names the
            // colour the anime kept. The old check kept the marker when the two
            // strings matched, so a reader who picked the kept colour as their own
            // accent still had it deleted the next time Retain was turned off -
            // the marker now means "this app wrote the accent" and nothing else.
            preferences.remove(Keys.ANIME_THEME_RETAINED_COLOR_HEX)
            preferences.remove(Keys.ANIME_THEME_RETAINED_ACCENT_HEX)
            if (clean != null) {
                preferences[Keys.CUSTOM_COLOR_HEX] = clean
            } else {
                preferences.remove(Keys.CUSTOM_COLOR_HEX)
            }
        }
    }

    suspend fun setMotionStyle(style: MotionStyle) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.MOTION_STYLE] = style.storageValue
        }
    }

    /** Writes the whole Motion studio value through the one clamp boundary. */
    suspend fun setMotionStudio(settings: MotionStudioSettings) {
        appContext.themeDataStore.edit { preferences ->
            MotionStudioStorage.write(preferences, settings)
        }
    }

    /**
     * Writes the pull-to-refresh figure. It is read back through
     * [settings] by `MainActivity` and published as
     * `LocalRefreshAnimationStyle`, so the pick applies on the next pull
     * anywhere in the app - there is no restart-shaped gap to fall into,
     * the same as [setMotionStyle].
     */
    suspend fun setRefreshAnimationStyle(style: RefreshAnimationStyle) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.REFRESH_ANIMATION_STYLE] = style.storageValue
        }
    }

    suspend fun setRefreshGifSelection(selection: RefreshGifSelection?) {
        appContext.themeDataStore.edit { preferences ->
            if (selection != null) {
                preferences[Keys.REFRESH_GIF_SELECTION] = RefreshGifSelection.encode(selection)
            } else {
                preferences.remove(Keys.REFRESH_GIF_SELECTION)
            }
        }
    }

    suspend fun setRefreshGifScale(scale: Float) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.REFRESH_GIF_SCALE] = RefreshGifScale.clamp(scale)
        }
    }

    suspend fun setTrueBlack(enabled: Boolean) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.TRUE_BLACK] = enabled
        }
    }

    /**
     * Full-screen mode.
     *
     * Only records the choice: the window applies it, and `MainActivity` watches
     * the same flow - a DataStore write from this screen and a window flag set
     * somewhere else would be two answers to one question.
     */
    suspend fun setImmersive(enabled: Boolean) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.IMMERSIVE_MODE] = enabled
        }
    }

    /** The reading scale, clamped to the range Settings offers. */
    suspend fun setFontScale(scale: Float) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.FONT_SCALE] = scale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
        }
    }

    /**
     * Records the imported font.
     *
     * The caller copies the file first and passes the copy's path: a picked
     * document URI stops working when the app that granted it is uninstalled, and
     * a font preference that silently reverts to the default months later is
     * indistinguishable from a bug.
     */
    suspend fun setCustomFont(path: String?, name: String?, boldPath: String? = null) {
        appContext.themeDataStore.edit { preferences ->
            if (path != null) {
                preferences[Keys.CUSTOM_FONT_PATH] = path
                preferences[Keys.CUSTOM_FONT_NAME] = name.orEmpty()
                if (boldPath != null) {
                    preferences[Keys.CUSTOM_FONT_BOLD_PATH] = boldPath
                } else {
                    preferences.remove(Keys.CUSTOM_FONT_BOLD_PATH)
                }
            } else {
                preferences.remove(Keys.CUSTOM_FONT_PATH)
                preferences.remove(Keys.CUSTOM_FONT_BOLD_PATH)
                preferences.remove(Keys.CUSTOM_FONT_NAME)
            }
        }
    }

    /**
     * The system face to fall back to when no imported font is active.
     *
     * Kept when an import replaces it, not cleared: a reader who tries a font file
     * and then removes it should land back on the face they picked, not on Default.
     */
    suspend fun setSystemFont(font: SystemFont) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.SYSTEM_FONT] = font.storageValue
        }
    }

    /** How fast overflowing titles scroll. */
    suspend fun setTitleScrollSpeed(dpPerSecond: Float) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.TITLE_SCROLL_VELOCITY] =
                dpPerSecond.coerceIn(MIN_TITLE_SCROLL_DP_PER_SECOND, MAX_TITLE_SCROLL_DP_PER_SECOND)
        }
    }

    /**
     * Which artwork the Info page draws behind its cards.
     *
     * Written even for [InfoBackdropSource.OFF]: "off" is a choice, not the
     * absence of one, and a removed key would be read back as the default banner
     * after a downgrade and upgrade.
     */
    suspend fun setInfoBackdropSource(source: InfoBackdropSource) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.INFO_BACKDROP_SOURCE] = source.storageValue
        }
    }

    suspend fun setInfoBackdropBlur(blur: InfoBackdropBlur) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.INFO_BACKDROP_BLUR] = blur.storageValue
        }
    }

    /** Natural or tinted; see [InfoBackdropTint]. */
    suspend fun setInfoBackdropTint(tint: InfoBackdropTint) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.INFO_BACKDROP_TINT] = tint.storageValue
        }
    }

    /**
     * Shows or hides the title page's estimated-time-watched line.
     *
     * The line is derived from progress and runtime, so hiding it loses no data;
     * it is a reading preference, not a feature switch. The page's appearance
     * editor writes it so the reader sees the line disappear under the same thumb
     * that hid it.
     */
    suspend fun setShowInfoWatchTime(show: Boolean) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.INFO_SHOW_WATCH_TIME] = show
        }
    }

    /**
     * Writes the Info page's appearance fields in one DataStore edit, from a
     * process-scoped coroutine.
     *
     * The appearance overlay used to launch each write from the sheet's own
     * composition scope: closing the page immediately after tapping a chip
     * cancelled the write before it reached disk, and Reset issued four separate
     * edits so the page could redraw a half-reset combination. One edit is atomic
     * for the reader and the scope outlives the sheet that asked for it.
     */
    internal fun writeInfoAppearance(
        source: InfoBackdropSource? = null,
        blur: InfoBackdropBlur? = null,
        tint: InfoBackdropTint? = null,
        showWatchTime: Boolean? = null
    ) {
        persistenceScope.launch {
            appContext.themeDataStore.edit { preferences ->
                source?.let { preferences[Keys.INFO_BACKDROP_SOURCE] = it.storageValue }
                blur?.let { preferences[Keys.INFO_BACKDROP_BLUR] = it.storageValue }
                tint?.let { preferences[Keys.INFO_BACKDROP_TINT] = it.storageValue }
                showWatchTime?.let { preferences[Keys.INFO_SHOW_WATCH_TIME] = it }
            }
        }
    }

    /** Enables subtle blur accents on Nova backdrops (off by default). */
    suspend fun setNovaBackdropBlur(enabled: Boolean) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.NOVA_BACKDROP_BLUR] = enabled
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.THEME_MODE] = mode.storageValue
        }
    }

    /**
     * The switch that lets a detail sheet recolour the app.
     *
     * Turning it off takes the anime's colour away completely: the live layer
     * ends, its timer with it, and so does an accent this feature retained - and
     * only if this feature is the one that wrote it, never the reader's own hue.
     */
    suspend fun setAnimeThemeEnabled(enabled: Boolean) {
        // The layer is process state, so a reader who turns the feature off while
        // a title is on screen has to see it go immediately, whatever the stored
        // value says next.
        appliedLayer.value = null
        cancelPendingRevert()
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.ANIME_THEME_ENABLED] = enabled
            // One source of truth from the first write: the legacy key is only a
            // migration read, and leaving it set would make the effective value
            // depend on which key a later build happens to look at.
            preferences.remove(Keys.ANIME_THEME_ACTIVE)
            preferences.remove(Keys.ANIME_THEME_COLOR_HEX)
            if (!enabled) {
                preferences.removeAnimeClaim()
            }
        }
    }

    /**
     * Hands the accent back to the reader, ending the anime's claim on it.
     *
     * Called when a control that *should* own the scheme would otherwise be
     * silently overruled by a retained cover colour. The wallpaper switch is the
     * one that needs it: a palette or a custom hue already clears the claim through
     * [setCustomColorHex], and the anime section's own switches have their paths.
     * Only the accent this feature wrote is removed - the marker is the whole
     * reason a reader's identical-looking hex is safe.
     *
     * The live layer is not touched: that is the sheet's, and this is about what the
     * app is drawn with once no sheet is open.
     */
    suspend fun releaseAnimeRetainedColor() {
        appContext.themeDataStore.edit { preferences ->
            preferences.removeAnimeClaim()
        }
    }

    /**
     * Applies the immersive layer for the title whose sheet is open.
     *
     * The colour lives in memory rather than in DataStore, and that is the fix for
     * two things the stored flag did:
     *
     *  - **A temporary colour that was not temporary.** The revert timer is a
     *    process-scoped coroutine; kill the app - or let the OS kill it - before
     *    the timer fires and the stored `active = true` outlived the job that was
     *    going to clear it. "5 minutes" became permanent until the next title
     *    overwrote it.
     *  - **A retained colour and the layer getting confused.** Retention and the
     *    live layer are two different lifetimes, and the bug was storing the
     *    layer's flag on disk. The retained *marker* is stored; the layer is not.
     *    The theme now builds the tinted scheme from the marker while no sheet is
     *    open (see `MainActivity` and `AniSequelTheme`), so a kept colour keeps the
     *    background it showed in the sheet - which is what the reader asked for -
     *    without a process-scoped flag pretending a sheet is still open.
     *
     * [retain] is the difference between the two paths: the accent, its
     * provenance marker and the artwork's second hue are persisted, so the
     * retained scheme has the same two palettes to be built from after the layer
     * ends. With retention off nothing is stored and the sheet is a preview on its
     * own timer.
     *
     * Order matters. The layer is emitted first, so everything the reader sees
     * while the accent write lands is the immersive scheme; writing the accent
     * first would flash the untinted theme in the middle of the sheet's entrance,
     * which is the two-wave arrival the old single-transaction comment is about.
     */
    suspend fun applyAnimeColorLayer(
        colorHex: String,
        retain: Boolean,
        accentHex: String? = null
    ) {
        // One spelling for one colour: `colorHex` can be AniList's lowercase
        // `coverColor`, and a stored lowercase accent would compare as a different
        // colour to the marker this same call writes.
        val hex = ArgbHex.normalize(colorHex) ?: return
        // A second hue is only a second hue when it parses. A malformed value is
        // dropped here rather than stored and handed to the palette builder, which
        // would fall back to the +60 rotation while Settings claimed otherwise.
        val accent = accentHex?.let { ArgbHex.normalize(it) }
        cancelPendingRevert()
        // One value, not two: the seed and its accent are one palette, and two
        // flows let the theme build a scheme from the new seed with the old
        // title's accent for a frame.
        appliedLayer.value = AppliedAnimeLayer(colorHex = hex, accentHex = accent)
        if (retain) {
            appContext.themeDataStore.edit { preferences ->
                // The same title reopened, or a recomposition that reaches this
                // effect again, must not rewrite two identical values: a write
                // emits a new `ThemeSettings` and a new `ThemeSettings` rebuilds
                // the scheme behind the whole app. Compared as colours, because a
                // value written by an older build can be the same colour in another
                // spelling and would otherwise rewrite on every open.
                if (!ArgbHex.sameColor(preferences[Keys.CUSTOM_COLOR_HEX], hex) ||
                    !ArgbHex.sameColor(preferences[Keys.ANIME_THEME_RETAINED_COLOR_HEX], hex) ||
                    !sameStoredColor(preferences[Keys.ANIME_THEME_RETAINED_ACCENT_HEX], accent)
                ) {
                    preferences[Keys.CUSTOM_COLOR_HEX] = hex
                    preferences[Keys.ANIME_THEME_RETAINED_COLOR_HEX] = hex
                    // The accent is a property of this seed. A new title with no
                    // second hue has to remove the previous title's or the new
                    // scheme would wear a hue that was never in its artwork.
                    if (accent == null) {
                        preferences.remove(Keys.ANIME_THEME_RETAINED_ACCENT_HEX)
                    } else {
                        preferences[Keys.ANIME_THEME_RETAINED_ACCENT_HEX] = accent
                    }
                }
            }
        }
    }

    /**
     * The sheet closed. Keep the colour for [revertAfterSeconds] or drop it now.
     *
     * A retained colour never gets here with a timer: the caller ends the layer on
     * the spot, and the accent the anime wrote is what carries the colour onward.
     */
    fun releaseAnimeColorLayer(revertAfterSeconds: Int) {
        if (revertAfterSeconds <= 0) {
            clearAnimeColorLayer()
        } else {
            val applied = appliedLayer.value
            revertJob?.cancel()
            revertJob = revertScope.launch {
                delay(revertAfterSeconds * 1000L)
                if (appliedLayer.value === applied) {
                    appliedLayer.value = null
                }
            }
        }
    }

    /** Ends the immersive layer now, keeping whatever accent is stored. */
    fun clearAnimeColorLayer() {
        cancelPendingRevert()
        appliedLayer.value = null
    }

    /**
     * The retain switch, applied to the colour that is live right now.
     *
     * On persists it as the app's accent; off ends the retained state properly -
     * the layer, the marker, and the accent *only if the marker says the anime
     * wrote it*. Checking the marker instead of comparing hexes is what keeps a
     * reader's own `#00BFA5` from being cleared because a cover happened to be
     * that colour.
     */
    suspend fun setAnimeThemeRetainColor(retain: Boolean) {
        val live = appliedLayer.value
        val liveHex = live?.colorHex
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.ANIME_THEME_RETAIN_COLOR] = retain
            if (retain) {
                // Normalise-or-nothing: the marker can hold junk an older build
                // or a hand-edited file wrote, and falling back to the raw string
                // resurrected it into `CUSTOM_COLOR_HEX` - overwriting a valid
                // accent the reader picked with a spelling `ArgbHex` rejects.
                val color = (liveHex ?: preferences[Keys.ANIME_THEME_RETAINED_COLOR_HEX])
                    ?.let { ArgbHex.normalize(it) }
                if (color != null) {
                    preferences[Keys.CUSTOM_COLOR_HEX] = color
                    preferences[Keys.ANIME_THEME_RETAINED_COLOR_HEX] = color
                    // The accent belongs to the seed beside it. A live layer
                    // without one must take a stale marker with it; re-colouring
                    // from the stored marker keeps the accent already stored,
                    // because that is the same title being kept again.
                    if (liveHex != null) {
                        val accent = live.accentHex?.let { ArgbHex.normalize(it) }
                        if (accent == null) {
                            preferences.remove(Keys.ANIME_THEME_RETAINED_ACCENT_HEX)
                        } else {
                            preferences[Keys.ANIME_THEME_RETAINED_ACCENT_HEX] = accent
                        }
                    }
                }
            } else {
                preferences.removeAnimeClaim()
            }
        }
        // With retention off there is nothing left to keep the colour alive, and
        // the layer outranks every other source in `Theme.kt`. Leaving it applied
        // is what made this switch look dead: the reader turned it off and the
        // app stayed the show's colour.
        if (!retain) clearAnimeColorLayer()
    }

    suspend fun setAnimeThemeRevertDuration(durationSeconds: Int) {
        appContext.themeDataStore.edit { preferences ->
            // Clamped to the offered range; the read side normalises anything
            // outside the three stops to the 5-minute default.
            preferences[Keys.ANIME_THEME_REVERT_DURATION] =
                durationSeconds.coerceIn(0, 600)
        }
    }

    suspend fun setRetainedTint(tint: RetainedTint) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.ANIME_THEME_RETAINED_TINT] = tint.storageValue
        }
    }

    private fun cancelPendingRevert() {
        revertJob?.cancel()
        revertJob = null
    }

    /**
     * Removes the retained marker, and the accent too when the marker says this
     * feature wrote it.
     *
     * One function rather than three copies of the check: the three exits (feature
     * off, Retain off, another control taking over) have to make the same decision,
     * and a fourth caller is how one of them would drift.
     */
    private fun MutablePreferences.removeAnimeClaim() {
        // Removed before the early return below: the accent is the feature's
        // whether or not the colour marker survived an older build's write, and a
        // stray second hue would outlive the claim that explains it.
        remove(Keys.ANIME_THEME_RETAINED_ACCENT_HEX)
        val retained = this[Keys.ANIME_THEME_RETAINED_COLOR_HEX] ?: return
        remove(Keys.ANIME_THEME_RETAINED_COLOR_HEX)
        // By colour, not by string: an accent written by an older build can be the
        // same colour in another spelling, and leaving it behind would strand a
        // colour the reader can no longer explain on the screen they just reset.
        if (ArgbHex.sameColor(retained, this[Keys.CUSTOM_COLOR_HEX])) {
            remove(Keys.CUSTOM_COLOR_HEX)
        }
    }

    suspend fun setAppBackgroundColor(hex: String?) {
        val clean = ArgbHex.normalize(hex)
        appContext.themeDataStore.edit { preferences ->
            if (clean != null) {
                preferences[Keys.APP_BACKGROUND_COLOR] = clean
            } else {
                preferences.remove(Keys.APP_BACKGROUND_COLOR)
            }
        }
    }

    /**
     * Turns Material You on or off.
     *
     * Unconditional. This used to be documented as ignored below Android 12,
     * where the UI disabled the switch rather than storing a value that could
     * do nothing - a guard against exactly the "written but never observed"
     * failure the refresh interval had. With `minSdk = 31` there is no device
     * it applies to, so the switch is always live and the caveat is gone.
     */
    suspend fun setUseDynamicColor(enabled: Boolean) {
        appContext.themeDataStore.edit { preferences ->
            preferences[Keys.USE_DYNAMIC_COLOR] = enabled
        }
    }

    /** Back to shipping defaults. Used by the "Reset appearance" action. */
    suspend fun reset() {
        clearAnimeColorLayer()
        appContext.themeDataStore.edit { preferences ->
            preferences.remove(Keys.THEME_MODE)
            preferences.remove(Keys.USE_DYNAMIC_COLOR)
            preferences.remove(Keys.THEME_PALETTE)
            preferences.remove(Keys.MOTION_STYLE)
            preferences.remove(Keys.REFRESH_ANIMATION_STYLE)
            preferences.remove(Keys.REFRESH_GIF_SELECTION)
            preferences.remove(Keys.REFRESH_GIF_SCALE)
            preferences.remove(Keys.TRUE_BLACK)
            preferences.remove(Keys.CUSTOM_COLOR_HEX)
            preferences.remove(Keys.ANIME_THEME_ENABLED)
            preferences.remove(Keys.ANIME_THEME_ACTIVE)
            preferences.remove(Keys.ANIME_THEME_COLOR_HEX)
            preferences.remove(Keys.ANIME_THEME_RETAINED_COLOR_HEX)
            preferences.remove(Keys.ANIME_THEME_RETAINED_ACCENT_HEX)
            preferences.remove(Keys.ANIME_THEME_RETAIN_COLOR)
            preferences.remove(Keys.ANIME_THEME_RETAINED_TINT)
            preferences.remove(Keys.ANIME_THEME_REVERT_DURATION)
            preferences.remove(Keys.APP_BACKGROUND_COLOR)
            preferences.remove(Keys.INFO_BACKDROP_SOURCE)
            preferences.remove(Keys.INFO_BACKDROP_BLUR)
            preferences.remove(Keys.INFO_BACKDROP_TINT)
            preferences.remove(Keys.INFO_SHOW_WATCH_TIME)
            preferences.remove(Keys.NOVA_BACKDROP_BLUR)
            // Back to the bars, which is the default this app ships with.
            // The reading font, size and title scroll are their own page's choices
            // and are reset there, not by "Reset appearance".
            preferences.remove(Keys.IMMERSIVE_MODE)
            MotionStudioStorage.clear(preferences)
        }
    }

    /**
     * Colour equality for a value that may be absent on either side.
     *
     * `ArgbHex.sameColor` deliberately says two nulls are *not* the same colour,
     * which is right for a stored accent and a new one but wrong for the "has
     * anything changed" check above: it would rewrite the accent key on every
     * open of a cover that has no second hue.
     */
    private fun sameStoredColor(stored: String?, incoming: String?): Boolean = when {
        stored == null || incoming == null -> stored == null && incoming == null
        else -> ArgbHex.sameColor(stored, incoming)
    }

    /** A live layer's two colours: the seed and the poster's second hue, if any. */
    private data class AppliedAnimeLayer(val colorHex: String, val accentHex: String?)

    private companion object {
        /**
         * The immersive layer a detail sheet applied, or null.
         *
         * Process state rather than a field on the instance because the sheet
         * builds its own `ThemePreferences` and the theme reads `MainActivity`'s:
         * two instances, one layer. And deliberately not DataStore - see
         * [applyAnimeColorLayer] for what storing it cost.
         *
         * The seed and its second hue are one value rather than two flows: they
         * are sampled from one palette, and two emissions would let the theme
         * build a scheme from the new seed wearing the previous title's accent
         * for a frame.
         */
        val appliedLayer = MutableStateFlow<AppliedAnimeLayer?>(null)

        /**
         * The temporary anime layer's revert timer. Process-scoped on purpose:
         * the sheet that started it is gone by the time it fires. There is only
         * one temporary layer at a time, so one job is the whole state, and a
         * new title (or Retain) cancels the previous one through
         * [cancelPendingRevert].
         */
        val revertScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        @Volatile var revertJob: Job? = null
    }
}
/**
 * The reading-scale range Settings > Type & reading offers.
 *
 * Bounds live here rather than in the slider so the preference and the control
 * cannot disagree about what "as large as it goes" is - the value that is written
 * and the value the screen claims are one.
 *
 * Every stop is five percent, so the span covers 21 sizes from 75% to 175%. It
 * widened twice: 85-130 first, because a reader who needs large text was stopping
 * at the top of the slider rather than at the size that worked, and again to
 * 75-175 because 140% is not large text - it is merely bigger - while the bottom
 * of the range is the only way to fit more of a dense list on a small screen.
 * The five-percent step is unchanged: it is fine enough that neighbouring stops
 * are distinct sizes rather than a pixel nudge, and coarse enough that a drag
 * lands on a deliberate one.
 */
const val MIN_FONT_SCALE = 0.75f
const val MAX_FONT_SCALE = 1.75f

/**
 * The title-scroll range, in dp per second.
 *
 * A title scrolls only when it does not fit its row, and this is the one number
 * that makes the effect readable: too slow reads as stuck, too fast is unreadable.
 * The span covers "very leisurely" to "brisk" without either end being useless.
 */
const val MIN_TITLE_SCROLL_DP_PER_SECOND = 24f
const val MAX_TITLE_SCROLL_DP_PER_SECOND = 140f
const val DEFAULT_TITLE_SCROLL_DP_PER_SECOND = 60f
