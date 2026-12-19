package com.anisequel.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.SystemFont
import com.anisequel.data.repository.ThemeMode
import com.anisequel.domain.color.Hct
import com.anisequel.domain.color.TonalPalette
import kotlin.math.roundToInt

internal val DarkColorScheme = darkColorScheme(
    primary = AniBlueLight,
    onPrimary = Color(0xFF00325F),
    primaryContainer = AniBlueContainerDark,
    onPrimaryContainer = Color(0xFFD6E7FF),
    inversePrimary = AniBlue,
    secondary = AniCyan,
    onSecondary = Color(0xFF00363A),
    secondaryContainer = Color(0xFF004E52),
    onSecondaryContainer = Color(0xFF9CF0F4),
    tertiary = StatusWarningDark,
    onTertiary = Color(0xFF452B00),
    tertiaryContainer = StatusWarningContainerDark,
    onTertiaryContainer = Color(0xFFFFE0B8),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = DarkBgMain,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceContainerHigh,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = Color(0xFF070C12),
    surfaceContainerLow = DarkSurfaceLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    surfaceDim = DarkSurfaceDim,
    surfaceBright = DarkSurfaceBright,
    surfaceTint = AniBlueLight,
    inverseSurface = LightSurfaceContainer,
    inverseOnSurface = LightTextPrimary,
    outline = DarkBorder,
    outlineVariant = Color(0xFF24333F),
    scrim = Color(0xFF000000),
)

internal val LightColorScheme = lightColorScheme(
    primary = AniBlue,
    onPrimary = Color.White,
    primaryContainer = AniBlueContainerLight,
    onPrimaryContainer = Color(0xFF001C38),
    inversePrimary = AniBlueLight,
    secondary = Color(0xFF00696B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF9CF0F4),
    onSecondaryContainer = Color(0xFF002021),
    tertiary = StatusWarningLight,
    onTertiary = Color.White,
    tertiaryContainer = StatusWarningContainerLight,
    onTertiaryContainer = Color(0xFF2C1700),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = LightBgMain,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceContainer,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightSurfaceLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    surfaceDim = LightSurfaceDim,
    surfaceBright = LightSurfaceBright,
    surfaceTint = AniBlue,
    inverseSurface = DarkSurfaceContainer,
    inverseOnSurface = DarkTextPrimary,
    outline = LightBorder,
    outlineVariant = Color(0xFFD8E1EC),
    scrim = Color(0xFF000000),
)

/**
 * How much of a canvas colour's own chroma survives into its neutral ramp.
 *
 * A picked canvas is not wallpaper colour: it is one field the reader chose,
 * and the cards around it should look like shades of that field rather than
 * like a different palette laid on top. A fraction is enough to carry the hue
 * without turning every elevated container into a pastel copy of the canvas.
 */
private const val CANVAS_NEUTRAL_FRACTION = 0.35
// 4.0, not 2.0: CAM16 measures a pure sRGB grey at chroma ~1.9 and white at
// ~2.9 (chromatic adaptation, not colour in the pick), so a 2.0 floor let
// both through as "coloured" and tinted every variant surface blue-grey.
// This is the same floor `MaterialColorSchemes` trusts a hue at.
private const val MIN_CANVAS_CHROMA = 4.0
private const val MIN_CANVAS_NEUTRAL_CHROMA = 4.0
private const val MAX_CANVAS_NEUTRAL_CHROMA = 12.0
private const val CANVAS_VARIANT_CHROMA = 4.0

/**
 * The tone band a canvas ramp may occupy on the side its text is printed.
 *
 * `onSurface` is pure white or pure black, chosen against the bare canvas.
 * White needs a background luminance of 0.183 or less to hold 4.5:1 (tone
 * ~48) and black needs 0.175 or more (tone ~49), so a mid-tone canvas at tone
 * 45 or 55 put its `surfaceContainerHighest` (+/-18 tones away) across the
 * line: white text measured 2.88:1 on the cards of a tone-45 canvas. Clamping
 * the ramp to the text's side of the crossover keeps every container on the
 * side where [applyCanvasColour]'s choice still passes; a mid-tone ramp goes
 * flatter at the far end instead of becoming illegible there. The band edges
 * sit a tone inside the crossover (47/50, not 48/49) because the gamut solver
 * lands an asked-for tone within about half a tone, and at the edge that
 * half-tone was the whole margin.
 */
private const val CANVAS_DARK_MAX_TONE = 47
private const val CANVAS_LIGHT_MIN_TONE = 50

/**
 * The picked canvas colour as a whole surface ramp, not just `background`.
 *
 * Overriding only `background`/`surface` left most of the app on the old ramp:
 * cards sit on `surfaceContainer*`, and sheets and app bars on `surfaceDim`/
 * `surfaceBright`, so a changed canvas looked half-applied - "the colour
 * doesn't stick". Every neutral role is re-derived from the canvas itself, and
 * the `on` roles are derived too, which is what lets a canvas apply in light
 * mode without putting dark-on-dark text on screen.
 *
 * ## Why HCT tones rather than RGB lifts
 *
 * This used to interpolate each channel toward white or black. RGB has no idea
 * which direction is perceptually lighter, so a saturated canvas desaturated
 * unevenly and a mid-tone could put two adjacent containers on nearly the same
 * luminance while a third jumped. HCT tone is CIELAB L*: sampling the canvas's
 * own hue at neighbouring tones gives an evenly spaced elevation ramp and lets
 * the foreground be picked by measured contrast instead of a 0.18 threshold.
 */
internal fun applyCanvasColour(base: ColorScheme, canvas: Color?): ColorScheme {
    if (canvas == null) return base

    // Opaque, always: a translucent pick (a stored 8-digit hex keeps its alpha
    // by design in `ArgbHex`) used to become `background`/`surface` at half
    // alpha over the window black, while every contrast here was measured
    // against the opaque RGB. The seed paths in `DynamicThemeBuilder` already
    // force opacity; the canvas path was the one that forgot.
    val opaqueCanvas = canvas.copy(alpha = 1f)
    val hct = Hct.fromInt(opaqueCanvas.toArgb())
    // Which side of the canvas the text belongs on is a contrast question, not
    // a tone threshold: a mid-tone canvas can be closer to white than to black
    // in luminance while still having more room on the dark side.
    val canvasIsDark = canvasContrast(Color.White, opaqueCanvas) >=
        canvasContrast(Color.Black, opaqueCanvas)
    val onCanvas = if (canvasIsDark) Color.White else Color.Black
    val ramp = CanvasRamp(canvas = opaqueCanvas, hct = hct, isDark = canvasIsDark)
    // Elevation tints every surface with `surfaceTint`. Leaving the scheme's old
    // value here put the previous accent's hue over a newly picked canvas; derive
    // it from the canvas so the raised surfaces agree with the flat ones.
    val canvasTint = Color(
        TonalPalette(hct.hue, canvasNeutralChroma(hct))
            .tone(if (canvasIsDark) 80 else 40)
    )

    return base.copy(
        background = opaqueCanvas,
        onBackground = onCanvas,
        surface = opaqueCanvas,
        onSurface = onCanvas,
        surfaceTint = canvasTint,
        surfaceContainerLowest = ramp.lowest(),
        surfaceContainerLow = ramp.surface(4.0),
        surfaceContainer = ramp.surface(8.0),
        surfaceContainerHigh = ramp.surface(13.0),
        surfaceContainerHighest = ramp.surface(18.0),
        surfaceDim = ramp.dim(),
        surfaceBright = ramp.bright(),
        surfaceVariant = ramp.variantSurface(),
        onSurfaceVariant = ramp.onSurfaceVariant(),
        outline = ramp.outline(),
        outlineVariant = ramp.outlineVariant(),
        inverseSurface = ramp.inverseSurface(),
        inverseOnSurface = ramp.inverseOnSurface()
    )
}

/**
 * The surface ladder for one picked canvas.
 *
 * A class rather than four local helpers because every role is sampled from the
 * same two palettes at the same tone origin. Keeping that origin in one object
 * is what stops the container ramp, the borders and the inverse pair drifting
 * onto different hues; it also keeps [applyCanvasColour] itself small enough to
 * read as a role map rather than a colour-science routine.
 */
private class CanvasRamp(
    private val canvas: Color,
    hct: Hct,
    private val isDark: Boolean
) {
    private val neutralChroma = canvasNeutralChroma(hct)
    // A neutral canvas has no hue to sample: CAM16 gives a grey an arbitrary
    // one (209 degrees, a blue-grey), and the variant palette used to inherit
    // it at +4 chroma, tinting every variant surface of a grey, white or
    // black canvas. Zero chroma makes the hue moot; say so instead of
    // sampling noise.
    private val rampHue = if (neutralChroma == 0.0) 0.0 else hct.hue
    private val neutral = TonalPalette(rampHue, neutralChroma)
    private val variant = TonalPalette(
        rampHue,
        if (neutralChroma == 0.0) 0.0 else neutralChroma + CANVAS_VARIANT_CHROMA
    )
    private val tone = hct.tone

    // Positive offsets travel toward the lighter end on a dark canvas and the
    // darker end on a light one, which is Material's elevation direction in
    // each mode. The offsets are in HCT tone, so they stay perceptually even
    // whatever the canvas's hue or saturation.
    private val direction = if (isDark) 1.0 else -1.0

    /** [tone] clamped to the side of the canvas band its text is printed on. */
    private fun bandTone(rawTone: Double): Int = if (isDark) {
        rawTone.roundToInt().coerceIn(0, CANVAS_DARK_MAX_TONE)
    } else {
        rawTone.roundToInt().coerceIn(CANVAS_LIGHT_MIN_TONE, 100)
    }

    fun surface(offset: Double): Color = Color(
        neutral.tone(bandTone(tone + offset * direction))
    )

    private fun variantAt(offset: Double): Color = Color(
        variant.tone(bandTone(tone + offset * direction))
    )

    fun lowest(): Color = surface(if (isDark) -2.0 else -3.0)

    fun dim(): Color = surface(if (isDark) -2.0 else 4.0)

    fun bright(): Color = surface(if (isDark) 8.0 else -3.0)

    fun variantSurface(): Color = variantAt(8.0)

    fun onSurfaceVariant(): Color = textOnSurfaces(
        // Measured against every surface it is actually printed on. Comparing
        // with the bare canvas let a light-leaning foreground clear 4.5:1 on
        // the canvas and then fail on surfaceVariant, which sits several tones
        // away from it on a picked light or dark canvas - and measuring only
        // surfaceVariant repeated the mistake one rung up, on the containers.
        surfaces = listOf(variantSurface(), canvas, surface(8.0), surface(18.0)),
        preferredTone = if (isDark) 80 else 30,
        minimum = 4.5f
    )

    fun outline(): Color = textOnSurfaces(
        // Borders sit on the elevated surfaces, not on the raw background;
        // measuring against the canvas picked a border that vanished on a
        // card, and measuring only `surface(8)` picked one that vanished on
        // `surfaceContainerHighest`, eighteen tones up the ramp (2.62:1 on a
        // tone-15 canvas).
        surfaces = listOf(
            canvas, dim(), lowest(), surface(4.0), surface(8.0),
            surface(13.0), surface(18.0), bright(), variantSurface()
        ),
        preferredTone = if (isDark) 60 else 50,
        minimum = 3.0f
    )

    /**
     * The preferred variant tone, or the candidate that reads best on the worst
     * of [surfaces] - the surface this text can land on where it reads worst,
     * which is the only measurement that is true on all of them at once.
     */
    private fun textOnSurfaces(
        surfaces: List<Color>,
        preferredTone: Int,
        minimum: Float
    ): Color {
        val preferred = Color(variant.tone(preferredTone))
        fun worstRatio(candidate: Color) = surfaces.minOf { canvasContrast(candidate, it) }
        if (worstRatio(preferred) >= minimum) return preferred
        return CANVAS_TEXT_TONES
            .map { Color(variant.tone(it)) }
            .maxByOrNull { worstRatio(it) } ?: preferred
    }

    fun outlineVariant(): Color = variantAt(if (isDark) 30.0 else 20.0)

    fun inverseSurface(): Color = Color(neutral.tone(if (isDark) 90 else 20))

    fun inverseOnSurface(): Color = Color(neutral.tone(if (isDark) 10 else 90))
}

/**
 * A genuinely neutral canvas stays neutral; a coloured one keeps a small,
 * bounded amount of its chroma rather than becoming a saturated card wall.
 */
private fun canvasNeutralChroma(hct: Hct): Double = if (hct.chroma < MIN_CANVAS_CHROMA) {
    0.0
} else {
    (hct.chroma * CANVAS_NEUTRAL_FRACTION).coerceIn(
        MIN_CANVAS_NEUTRAL_CHROMA,
        MAX_CANVAS_NEUTRAL_CHROMA
    )
}

private fun canvasContrast(a: Color, b: Color): Float {
    val first = a.luminance()
    val second = b.luminance()
    return (maxOf(first, second) + 0.05f) / (minOf(first, second) + 0.05f)
}

/** Foreground tones tried when the preferred one does not clear the contrast floor. */
private val CANVAS_TEXT_TONES = listOf(0, 10, 20, 30, 40, 60, 70, 80, 90, 100)

/**
 * Status colours Material 3 has no role for.
 *
 * "Airing", "Upcoming" and "Missed" are meanings, not theme roles, but they
 * have to be readable in both themes - which the previous hardcoded
 * `Color(0xFF10B981)` on a translucent chip was not, at roughly 2.6:1 in light
 * mode.
 */
@Immutable
data class StatusColors(
    val success: Color,
    val onSuccessContainer: Color,
    val successContainer: Color,
    val warning: Color,
    val onWarningContainer: Color,
    val warningContainer: Color,
    val info: Color,
    val onInfoContainer: Color,
    val infoContainer: Color,
)

/**
 * The light-theme status colours, and the fallback for anything rendering
 * outside [AniSequelTheme].
 *
 * Named rather than inlined: the light set was previously spelled out twice -
 * once here as the CompositionLocal's default and once implicitly by
 * `else LocalStatusColors.current`, which read the local it was providing.
 * That second read happened to return the right thing and was pure accident.
 */
private val LightStatusColors = StatusColors(
    success = StatusSuccessLight,
    onSuccessContainer = StatusSuccessLight,
    successContainer = StatusSuccessContainerLight,
    warning = StatusWarningLight,
    onWarningContainer = StatusWarningLight,
    warningContainer = StatusWarningContainerLight,
    info = StatusInfoLight,
    onInfoContainer = StatusInfoLight,
    infoContainer = StatusInfoContainerLight,
)

// Dynamic, not static: the value is animated on every frame of a theme
// cross-fade, and a static local would recompose the provider's entire content -
// the whole app - once per frame for nine status colours. Only the components
// that actually draw a status colour need to be invalidated.
private val LocalStatusColors = compositionLocalOf { LightStatusColors }

object AniSequelTheme {
    val statusColors: StatusColors
        @Composable
        @ReadOnlyComposable
        get() = LocalStatusColors.current

    /**
     * The quieter-than-`onSurfaceVariant` roles, derived rather than dimmed.
     *
     * Material 3 has no slot for "the same text, one step quieter", so the app used
     * to hand `onSurfaceVariant` an alpha - which is measured against whatever sits
     * behind it, and which in the light theme put a disabled label at 2.7:1 and a
     * skeleton at 1.5:1. These are the quietest tones that still clear a stated
     * floor on the worst surface the app draws on. See [EmphasisColors].
     */
    val emphasis: EmphasisColors
        @Composable
        @ReadOnlyComposable
        get() = LocalEmphasisColors.current
}

private val DarkStatusColors = StatusColors(
    success = StatusSuccessDark,
    onSuccessContainer = StatusSuccessDark,
    successContainer = StatusSuccessContainerDark,
    warning = StatusWarningDark,
    onWarningContainer = StatusWarningDark,
    warningContainer = StatusWarningContainerDark,
    info = StatusInfoDark,
    onInfoContainer = StatusInfoDark,
    infoContainer = StatusInfoContainerDark,
)

@Composable
fun AniSequelTheme(
    /**
     * Light, dark, or follow the device.
     *
     * Takes a [ThemeMode] rather than a `darkTheme: Boolean` because the
     * settings screen has to offer "follow system" as a third choice, and
     * folding that into a boolean would mean the theme re-deriving which
     * system value to use from a flag it was never given.
     */
    themeMode: ThemeMode = ThemeMode.DEFAULT,
    /**
     * Material You - derive the palette from the user's wallpaper.
     *
     * Opt-in rather than automatic. The brand blue is the app's identity, and
     * a wallpaper-derived palette can leave the two status greens and the
     * coral unreadable against an arbitrary background. The user decides, and
     * the decision is remembered.
     */
    dynamicColor: Boolean = false,
    /**
     * The non-dynamic-color palette. Switches which static identity is
     * shown when `dynamicColor` is off. Defaults to the brand blue, named by
     * storage id for round-tripping through the preferences file.
     */
    palette: ThemePalette = ThemePalette.ANISDK,
    /** Which compiled motion scheme the app animates with. */
    motionStyle: com.anisequel.data.repository.MotionStyle = com.anisequel.data.repository.MotionStyle.DEFAULT,
    /**
     * Swap the dark theme surfaces to true black. Useful on OLED panels
     * where [Color.Black] draws zero light instead of a dark navy.
     */
    trueBlack: Boolean = false,
    /** Custom hex accent colour chosen by user. */
    customColorHex: String? = null,
    animeThemeActive: Boolean = false,
    animeThemeColorHex: String? = null,
    /**
     * The cover colour retention kept, used as the seed when no sheet is open.
     *
     * Retention used to stop at the accent: the sheet closed, the immersive layer
     * ended, and the background snapped back to the palette's neutral navy while
     * only the buttons kept the show's hue. That is a visible flick back to normal
     * on every exit, which reads as the colour being lost rather than kept. The
     * stored marker is what the retained tint is built from now, so a kept colour
     * keeps the *whole* scheme - surfaces included - until the reader picks a
     * palette, a hue or Reset appearance in Settings (each of which clears the
     * marker in `ThemePreferences`).
     *
     * Resolved by the caller rather than by a second flag here: only
     * `ThemePreferences` knows whether retention is on and whether the feature is
     * still enabled, and a theme that re-derived that would be a second answer to
     * a question the preferences already answer.
     */
    animeThemeRetainedColorHex: String? = null,
    /**
     * The artwork's second hue, belonging to whichever seed is driving the layer.
     *
     * Resolved by the caller with the same precedence as the seed - live layer
     * first, retained marker second - because an accent and the seed it was
     * sampled beside are one palette. Pairing a live seed with a stale retained
     * accent would paint a hue that is not in the artwork on screen. Null keeps
     * tertiary on Material's +60 rotation, which is the old behaviour for a
     * one-hue cover.
     */
    animeThemeAccentHex: String? = null,
    /**
     * How much of the retained colour's tinted surfaces survive the sheet.
     *
     * 1 is the full scheme the sheet was drawn with; lower values ease the neutral
     * roles back toward the palette while leaving the accent on the cover. It is
     * ignored while a sheet is open, because a preview that does not match the
     * sheet is not a preview. See `RetainedTint` in the preferences for the three
     * offered values and why this is a setting rather than a constant.
     */
    animeTintStrength: Float = 1f,
    appBackgroundColor: String? = null,
    /**
     * The reader's reading scale, from Settings > Type & reading.
     *
     * Applied to the whole type scale in one place - see [anisequelTypography] -
     * because the alternative, a per-screen `fontSize`, is what this app already
     * paid for once: a dozen sizes that no setting could reach.
     */
    fontScale: Float = 1f,
    /** A local font's regular file path, or null for the system face. */
    customFontPath: String? = null,
    /** A downloaded family's bold file, when it has a real 700 weight. */
    customFontBoldPath: String? = null,
    /**
     * Which of the platform's five generic faces the app uses when no local
     * font is installed. Ignored while [customFontPath] resolves to a font.
     */
    systemFont: SystemFont = SystemFont.FALLBACK,
    /** Scroll speed for titles that outgrow their row, in dp per second. */
    titleScrollDpPerSecond: Float =
        com.anisequel.data.repository.DEFAULT_TITLE_SCROLL_DP_PER_SECOND,
    /** Subtle blur accents on Nova/home backdrops; off by default for performance. */
    novaBackdropBlur: Boolean = false,
    /**
     * Whether a scheme change cross-fades every colour role.
     *
     * True for the app: a title opening and a wallpaper change both rely on the
     * scheme easing rather than cutting. False while the stored scheme is still
     * being read - the first target is only the default, and animating 48 roles
     * away from it spends the launch's spare frames on a transition the reader
     * never asked to see - and for first-run setup previews, which are a draft
     * theme nested inside a page of chips. See [rememberAnimatedColorScheme].
     */
    animateColors: Boolean = true,
    /**
     * The display density the whole app draws at, in dpi.
     *
     * A theme parameter rather than a wrapper around the Activity's content because
     * the theme is already the app's only composition root: every page, sheet and
     * bar is inside it, so one provider here reaches all of them - see
     * [AppDisplayDensity] for what it replaces and what it deliberately keeps.
     */
    displayDpi: Int = com.anisequel.domain.ui.DisplayDpi.DEFAULT_DPI,
    /**
     * Whether [displayDpi] is used or the device's own density is followed.
     *
     * Defaulted to Manual so every existing call site keeps the shipped behaviour;
     * `MainActivity` passes the reader's stored choice. See [AppDisplayDensity].
     */
    dpiMode: com.anisequel.domain.ui.DpiMode = com.anisequel.domain.ui.DpiMode.DEFAULT,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val effectiveDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    // The live layer while a sheet is open, and the retained marker after it
    // closes. Both produce the tinted scheme; which one is present is the only
    // difference, and keeping them in one seed is what makes the exit stop
    // repainting every surface back to the brand.
    val animeSeedHex = animeThemeColorHex?.takeIf { animeThemeActive }
        ?: animeThemeRetainedColorHex
    val animeColor = androidx.compose.runtime.remember(animeSeedHex) {
        DynamicThemeBuilder.parseHexColor(animeSeedHex)
    }
    val animeAccentColor = androidx.compose.runtime.remember(animeThemeAccentHex) {
        DynamicThemeBuilder.parseHexColor(animeThemeAccentHex)
    }

    // The anime layer follows Light/Dark/System. It used to force dark mode,
    // which meant a reader on a light phone got a dark sheet the moment they
    // opened a title - and made the light anime scheme below unreachable. Both
    // schemes are generated now and the same mode switch that governs the rest of
    // the app selects between them.
    val darkTheme = effectiveDark

    val customColor = androidx.compose.runtime.remember(customColorHex) {
        DynamicThemeBuilder.parseHexColor(customColorHex)
    }

    val bgCustomColor = androidx.compose.runtime.remember(appBackgroundColor) {
        DynamicThemeBuilder.parseHexColor(appBackgroundColor)
    }

    // Keep the tokens the app uses directly in step with the M3 motion scheme.
    // They are the same property by different key: theme tokens animate M3
    // components, the ExpressiveMotion tokens animate everything we write, and
    // both have to agree on what happens after the curve (and on what that is).
    //
    // Written from a `SideEffect` because the tokens are snapshot state: this write
    // is what invalidates every composable that read one, which is what makes the
    // Motion style switch reach the app that is already on screen. A commit-phase
    // write rather than an assignment in the body, and not out of tidiness - a
    // composition that is discarded would leave the assignment behind, describing a
    // theme that never reached the screen.
    // The previous value is restored when this theme leaves composition. A root
    // theme never needs it, but first-run setup nests a draft theme around its live
    // previews to make the Motion page show the style being chosen. Without this,
    // closing setup would leave the whole app animating at the preview's style until
    // the root theme happened to recompose.
    val previousMotionSpeed = remember {
        com.anisequel.ui.components.expressive.ExpressiveMotion.speed
    }
    DisposableEffect(Unit) {
        onDispose {
            com.anisequel.ui.components.expressive.ExpressiveMotion.speed =
                previousMotionSpeed
        }
    }
    SideEffect {
        com.anisequel.ui.components.expressive.ExpressiveMotion.speed = motionStyle
    }

    // Dynamic colour used to be `dynamicColor && supportsDynamicColor`. The
    // second half was a runtime SDK_INT check against `S`, and the floor is now
    // 31, so it can only ever be true. Dropped rather than left in: a guard
    // that reads as load-bearing and cannot fail is worse than no guard,
    // because the next reader assumes there is a device class it excludes.
    //
    // The scheme builders used to run inline in the `when` below, so every
    // recomposition of the theme - the whole app - re-derived the transforms
    // even when nothing about the colour had changed. The heavy half now runs
    // once per colour, keyed on the parsed value.
    //
    // The anime layer generates both light and dark. While a sheet is open it uses
    // the full tint: the cover's hue reaches the neutral palettes, so the backdrop
    // behind a Chainsaw Man page is not the brand navy it was behind a Frieren one.
    //
    // A retained theme keeps that backdrop at the reader's chosen strength. It is
    // generated at that strength rather than generated fully tinted and blended
    // toward the palette afterwards: the strength moves the neutral palette's hue
    // and chroma *before* the tonal ladder samples it, so Subtle and Balanced keep
    // one coherent, contrast-checked surface ramp instead of an RGB average of two
    // ramps. The live sheet still uses the full tint, because it is the preview of
    // what retention will keep.
    val retainedOnly = animeThemeColorHex?.takeIf { animeThemeActive } == null &&
        animeThemeRetainedColorHex != null
    val animeSchemes = androidx.compose.runtime.remember(
        animeColor,
        animeAccentColor,
        retainedOnly,
        animeTintStrength
    ) {
        animeColor?.let {
            if (retainedOnly) {
                DynamicThemeBuilder.createRetainedSchemes(
                    it,
                    animeTintStrength,
                    accent = animeAccentColor
                )
            } else {
                DynamicThemeBuilder.createDynamicSchemes(
                    it,
                    tintSurfaces = true,
                    accent = animeAccentColor
                )
            }
        }
    }
    val customDynamicSchemes = androidx.compose.runtime.remember(customColor) {
        // A custom accent is a standing preference, not a title. Its surfaces
        // stay on the brand's neutral hue: picking a colour in Settings must not
        // repaint every card, which is what `appBackgroundColor` is for.
        customColor?.let { DynamicThemeBuilder.createDynamicSchemes(it) }
    }
    val context = LocalContext.current
    val wallpaperScheme = androidx.compose.runtime.remember(dynamicColor, darkTheme, context) {
        if (dynamicColor) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else null
    }

    val colorScheme = rememberResolvedColorScheme(
        darkTheme = darkTheme,
        dynamicColor = dynamicColor,
        palette = palette,
        animeColor = animeColor,
        animeSchemes = animeSchemes,
        customColor = customColor,
        customDynamicSchemes = customDynamicSchemes,
        wallpaperScheme = wallpaperScheme,
        trueBlack = trueBlack,
        background = bgCustomColor
    )

    // Every role eases to its new value instead of cutting. This is read after
    // the true-black and custom-background overrides so those are animated too,
    // and it is the scheme the M3 components actually receive.
    val animatedColorScheme = rememberAnimatedColorScheme(colorScheme, animateColors)
    val statusColors = rememberAnimatedStatusColors(
        target = if (darkTheme) DarkStatusColors else LightStatusColors,
        animate = animateColors
    )

    // The reader's type, resolved once per change: the family from the local
    // files (or the system face) and the whole scale at their reading size. Keyed
    // and remembered because this composable wraps the entire app and rebuilt
    // sixteen TextStyles on every animation frame of a scheme change otherwise.
    val customFamily = androidx.compose.runtime.remember(customFontPath, customFontBoldPath) {
        customFontFamily(customFontPath, customFontBoldPath)
    }
    // The local files win while they resolve; the chosen system face is the
    // fallback, and it is the *reader's* choice rather than `FontFamily.Default`
    // so removing an import or download does not silently reset the page.
    val family = customFamily ?: systemFont.toFontFamily()
    val appTypography = androidx.compose.runtime.remember(fontScale, family) {
        anisequelTypography(fontScale, family)
    }

    CompositionLocalProvider(
        LocalStatusColors provides statusColors,
        // Derived from the *animated* scheme and keyed on it, so a theme change
        // carries the captions, tracks and hairlines with it instead of leaving
        // them on the previous palette for the length of the cross-fade. The
        // arithmetic is a handful of blends per role; the alternative is the UI
        // guessing with an alpha again.
        LocalEmphasisColors provides remember(animatedColorScheme) {
            animatedColorScheme.toEmphasisColors()
        },
        // The *resolved* mode, not the phone's. A page that derives a colour at
        // tone 40 or 80 has to ask the same question the scheme asked, or a
        // reader who forced Light on a dark phone gets the dark tone on a light
        // card - see [LocalAppDarkTheme].
        LocalAppDarkTheme provides darkTheme,
        LocalNovaBackdropBlur provides novaBackdropBlur
    ) {
        // MaterialExpressiveTheme rather than MaterialTheme: the difference that
        // matters is the motion scheme it installs, which is what every
        // expressive component in the app animates against. Colour, typography
        // and shapes are passed explicitly so this stays the app's identity.
        ExpressiveThemeHost(
            colorScheme = animatedColorScheme,
            motionStyle = motionStyle,
            typography = appTypography,
            content = {
                // The title-scroll preference, handed down once. `animates` is false
                // under INSTANT: a reader who asked for no motion did not ask for
                // "except the text", and a marquee is the one loop that runs while
                // they are reading.
                CompositionLocalProvider(
                    com.anisequel.ui.components.LocalTitleMotion provides
                        com.anisequel.ui.components.TitleMotion(
                            velocity = titleScrollDpPerSecond
                                .coerceIn(
                                    com.anisequel.data.repository.MIN_TITLE_SCROLL_DP_PER_SECOND,
                                    com.anisequel.data.repository.MAX_TITLE_SCROLL_DP_PER_SECOND
                                )
                                .dp,
                            animates = motionStyle !=
                                com.anisequel.data.repository.MotionStyle.INSTANT
                        )
                ) {
                    // Above `content()` and nothing else: the theme has just built the
                    // type scale, and this is the point where every page it will be
                    // drawn on is inside the same density.
                    AppDisplayDensity(displayDpi, dpiMode) {
                        content()
                    }
                }
            },
        )
    }
}

/**
 * Resolves the scheme the app draws with: the title layer while one is open, the
 * reader's live wallpaper when Material You is on, a chosen accent, or the static
 * palette. Extracted from [AniSequelTheme] so the one long `when` that picks a
 * colour does not also have to hold the type scale, the motion token and every
 * composition local the theme installs.
 */
@Composable
private fun rememberResolvedColorScheme(
    darkTheme: Boolean,
    dynamicColor: Boolean,
    palette: ThemePalette,
    animeColor: Color?,
    animeSchemes: Pair<ColorScheme, ColorScheme>?,
    customColor: Color?,
    customDynamicSchemes: Pair<ColorScheme, ColorScheme>?,
    wallpaperScheme: ColorScheme?,
    trueBlack: Boolean,
    background: Color?
): ColorScheme {
    // The brand palettes are hand-written and name only the 36 mode roles, so their
    // twelve fixed roles were still Material's baseline - purple on a blue page.
    // The cover-, custom- and wallpaper-derived schemes arrive with their own fixed
    // roles and are not touched here.
    //
    // Remembered rather than computed in the branch below: this composable is
    // re-called on every composition of the app root, and each derivation is four
    // tone solves per accent, so doing it inline would put twelve HCT solves on
    // every recomposition. Do it once per palette and mode instead.
    val staticScheme = remember(palette, darkTheme) {
        palette.staticScheme(darkTheme)
    }
    val scheme = when {
        animeColor != null -> requireNotNull(animeSchemes).let { schemes ->
            if (darkTheme) schemes.second else schemes.first
        }
        dynamicColor -> requireNotNull(wallpaperScheme)
        customColor != null -> requireNotNull(customDynamicSchemes).let { schemes ->
            if (darkTheme) schemes.second else schemes.first
        }
        else -> staticScheme
    }
    return remember(scheme, trueBlack, darkTheme, background) {
        val baseScheme = if (trueBlack && darkTheme) {
            scheme.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF070707),
                surfaceContainer = Color(0xFF101010),
                surfaceContainerHigh = Color(0xFF1A1A1A),
                surfaceContainerHighest = Color(0xFF262626),
                surfaceDim = Color.Black,
                surfaceBright = Color(0xFF2E2E2E)
            )
        } else {
            scheme
        }
        applyCanvasColour(baseScheme, background)
    }
}

/**
 * Implementing `MotionScheme` is the documented route
 * (m3.material.io/styles/motion) for making every built-in M3 component
 * switch to a caller-supplied curve. This one is a no-op curve: every
 * animation it hands out is `snap()`, so Material components resolve the
 * transition instantly. It has the same cardinality as the standard scheme,
 * just with the duration set to zero.
 *
 * The app's own springs and fades do not go through MaterialExpressiveTheme;
 * they read [com.anisequel.ui.components.expressive.ExpressiveMotion.speed],
 * which the same preference drives.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private object InstantMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveThemeHost(
    colorScheme: androidx.compose.material3.ColorScheme,
    motionStyle: com.anisequel.data.repository.MotionStyle,
    typography: androidx.compose.material3.Typography,
    content: @Composable () -> Unit
) {
    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = when (motionStyle) {
            com.anisequel.data.repository.MotionStyle.INSTANT -> InstantMotionScheme
            com.anisequel.data.repository.MotionStyle.SMOOTH -> MotionScheme.standard()
            com.anisequel.data.repository.MotionStyle.SNAPPY -> MotionScheme.standard()
            com.anisequel.data.repository.MotionStyle.CHILL -> MotionScheme.expressive()
            com.anisequel.data.repository.MotionStyle.FLOATY, com.anisequel.data.repository.MotionStyle.DREAMY -> MotionScheme.expressive()
        },
        shapes = ExpressiveShapes,
        typography = typography,
        content = content
    )
}

/*
 * The old `MyApplicationTheme(darkTheme: Boolean, ...)` alias is gone rather
 * than adapted. Nothing in the app called it - `MainActivity` has used
 * `AniSequelTheme` since the theme was introduced - and adapting it would have
 * meant keeping a second public entry point whose `darkTheme: Boolean` cannot
 * express "follow the system", which is now the default. A compatibility alias
 * that silently cannot represent the default is a trap for the next person who
 * reaches for it.
 */
