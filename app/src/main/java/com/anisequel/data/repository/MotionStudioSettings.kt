package com.anisequel.data.repository

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * The shape one cover takes while it travels between a card and the page/viewer.
 *
 * Kept as a stored preset name as well as editable numbers: the preset is what
 * the reader picked, the numbers are what the flight actually uses. Choosing a
 * preset copies its numbers into the sliders, and dragging a slider switches to
 * [CUSTOM] rather than silently leaving a preset chip selected over numbers it
 * does not describe.
 */
enum class CoverFlightPreset(val storageValue: String, val displayName: String) {
    ARC("arc", "Arc"),
    S_BEND("sbend", "S-Bend"),
    STRAIGHT("straight", "Straight"),
    FLOATY("floaty", "Floaty"),
    SPRINGY("springy", "Springy"),
    PAPER_CLOSING("paper", "Paper closing"),
    CUSTOM("custom", "Custom");

    companion object {
        val DEFAULT = ARC

        fun fromStorage(value: String?): CoverFlightPreset =
            entries.firstOrNull { it.storageValue == value } ?: DEFAULT
    }
}

/** How a Settings page opens and closes. [DEFAULT] is the shipped push/drop pair. */
enum class UiPageTransition(val storageValue: String, val displayName: String) {
    SLIDE_SCALE("slide_scale", "Slide & scale"),
    FADE("fade", "Fade"),
    SLIDE("slide", "Slide"),
    SCALE("scale", "Scale");

    companion object {
        val DEFAULT = SLIDE_SCALE

        fun fromStorage(value: String?): UiPageTransition =
            entries.firstOrNull { it.storageValue == value } ?: DEFAULT
    }
}

/**
 * Every Motion studio preference, in one immutable value.
 *
 * [normalized] is the write and read boundary: a hand-edited file or an older
 * build can hold any float, and a spring stiffness of zero or a negative trail
 * would not be a preference - it would be a broken animation. Clamping here
 * rather than in each slider means the preview, the real flight and the stored
 * value cannot describe three different numbers.
 */
data class MotionStudioSettings(
    val coverPreset: CoverFlightPreset = CoverFlightPreset.DEFAULT,
    /** Signed bow away from the straight line, as a fraction of the smaller cover. */
    val side: Float = 0.07f,
    val drift: Float = 0.01f,
    val lift: Float = 0.015f,
    val zoom: Float = 0.03f,
    /** In-plane tilt at the midpoint, in degrees. */
    val tilt: Float = 1.5f,
    /** Second-harmonic S-bend amplitude, as a fraction of the smaller cover. */
    val swing: Float = 0f,
    /** 3D pitch/yaw at the midpoint, in degrees. */
    val pitch: Float = 1.5f,
    val yaw: Float = 2f,
    /** Per-open random variation around the stored curve, 0 = identical every time. */
    val variation: Float = 0.35f,
    /** Fold/crease depth for the Paper closing look; 0 keeps the copy flat. */
    val foldDepth: Float = 0f,
    /** Visual smoothness multipliers/effects. */
    val shadowStrength: Float = 1f,
    val trailStrength: Float = 1f,
    val edgeBlur: Float = 0f,
    val cornerBloom: Float = 0f,
    val uiTransition: UiPageTransition = UiPageTransition.DEFAULT,
    val uiOpenSpeed: Float = 1f,
    val uiCloseSpeed: Float = 1f,
    /** Multiplier on every shared spring's stiffness; 1 = shipped physics. */
    val springStiffness: Float = 1f,
    /** 0.5 = shipped damping. Higher is bouncier, lower is calmer. */
    val springBounce: Float = 0.5f
) {
    fun normalized(): MotionStudioSettings = copy(
        side = side.coerceIn(-MAX_SIDE, MAX_SIDE),
        drift = drift.coerceIn(-MAX_DRIFT, MAX_DRIFT),
        lift = lift.coerceIn(-MAX_LIFT, MAX_LIFT),
        zoom = zoom.coerceIn(0f, MAX_ZOOM),
        tilt = tilt.coerceIn(-MAX_TILT, MAX_TILT),
        swing = swing.coerceIn(-MAX_SWING, MAX_SWING),
        pitch = pitch.coerceIn(-MAX_PITCH, MAX_PITCH),
        yaw = yaw.coerceIn(-MAX_YAW, MAX_YAW),
        variation = variation.coerceIn(0f, 1f),
        foldDepth = foldDepth.coerceIn(0f, 1f),
        shadowStrength = shadowStrength.coerceIn(0f, 1f),
        trailStrength = trailStrength.coerceIn(0f, 1f),
        edgeBlur = edgeBlur.coerceIn(0f, 1f),
        cornerBloom = cornerBloom.coerceIn(0f, 1f),
        uiOpenSpeed = uiOpenSpeed.coerceIn(0.5f, 1.5f),
        uiCloseSpeed = uiCloseSpeed.coerceIn(0.5f, 1.5f),
        springStiffness = springStiffness.coerceIn(0.6f, 1.6f),
        springBounce = springBounce.coerceIn(0f, 1f)
    )

    companion object {
        val DEFAULT = MotionStudioSettings()

        const val MAX_SIDE = 0.10f
        const val MAX_DRIFT = 0.04f
        const val MAX_LIFT = 0.06f
        const val MAX_ZOOM = 0.08f
        const val MAX_TILT = 4f
        const val MAX_SWING = 0.04f
        const val MAX_PITCH = 14f
        const val MAX_YAW = 14f
    }
}

/**
 * The DataStore key map for [MotionStudioSettings].
 *
 * Lives beside the value rather than inside [ThemePreferences] because
 * ThemePreferences is already close to the file ceiling; keeping the keys and
 * the encode/decode in one object also means the preview and the stored read
 * clamp through the same [MotionStudioSettings.normalized].
 */
internal object MotionStudioStorage {
    private val PRESET = stringPreferencesKey("motion_studio_cover_preset")
    private val SIDE = floatPreferencesKey("motion_studio_side")
    private val DRIFT = floatPreferencesKey("motion_studio_drift")
    private val LIFT = floatPreferencesKey("motion_studio_lift")
    private val ZOOM = floatPreferencesKey("motion_studio_zoom")
    private val TILT = floatPreferencesKey("motion_studio_tilt")
    private val SWING = floatPreferencesKey("motion_studio_swing")
    private val PITCH = floatPreferencesKey("motion_studio_pitch")
    private val YAW = floatPreferencesKey("motion_studio_yaw")
    private val VARIATION = floatPreferencesKey("motion_studio_variation")
    private val FOLD_DEPTH = floatPreferencesKey("motion_studio_fold_depth")
    private val SHADOW = floatPreferencesKey("motion_studio_shadow")
    private val TRAIL = floatPreferencesKey("motion_studio_trail")
    private val EDGE_BLUR = floatPreferencesKey("motion_studio_edge_blur")
    private val CORNER_BLOOM = floatPreferencesKey("motion_studio_corner_bloom")
    private val UI_TRANSITION = stringPreferencesKey("motion_studio_ui_transition")
    private val UI_OPEN_SPEED = floatPreferencesKey("motion_studio_ui_open_speed")
    private val UI_CLOSE_SPEED = floatPreferencesKey("motion_studio_ui_close_speed")
    private val SPRING_STIFFNESS = floatPreferencesKey("motion_studio_spring_stiffness")
    private val SPRING_BOUNCE = floatPreferencesKey("motion_studio_spring_bounce")

    fun read(preferences: Preferences): MotionStudioSettings {
        val defaults = MotionStudioSettings.DEFAULT
        return MotionStudioSettings(
            coverPreset = CoverFlightPreset.fromStorage(preferences[PRESET]),
            side = preferences[SIDE] ?: defaults.side,
            drift = preferences[DRIFT] ?: defaults.drift,
            lift = preferences[LIFT] ?: defaults.lift,
            zoom = preferences[ZOOM] ?: defaults.zoom,
            tilt = preferences[TILT] ?: defaults.tilt,
            swing = preferences[SWING] ?: defaults.swing,
            pitch = preferences[PITCH] ?: defaults.pitch,
            yaw = preferences[YAW] ?: defaults.yaw,
            variation = preferences[VARIATION] ?: defaults.variation,
            foldDepth = preferences[FOLD_DEPTH] ?: defaults.foldDepth,
            shadowStrength = preferences[SHADOW] ?: defaults.shadowStrength,
            trailStrength = preferences[TRAIL] ?: defaults.trailStrength,
            edgeBlur = preferences[EDGE_BLUR] ?: defaults.edgeBlur,
            cornerBloom = preferences[CORNER_BLOOM] ?: defaults.cornerBloom,
            uiTransition = UiPageTransition.fromStorage(preferences[UI_TRANSITION]),
            uiOpenSpeed = preferences[UI_OPEN_SPEED] ?: defaults.uiOpenSpeed,
            uiCloseSpeed = preferences[UI_CLOSE_SPEED] ?: defaults.uiCloseSpeed,
            springStiffness = preferences[SPRING_STIFFNESS] ?: defaults.springStiffness,
            springBounce = preferences[SPRING_BOUNCE] ?: defaults.springBounce
        ).normalized()
    }

    fun write(preferences: MutablePreferences, value: MotionStudioSettings) {
        val settings = value.normalized()
        preferences[PRESET] = settings.coverPreset.storageValue
        preferences[SIDE] = settings.side
        preferences[DRIFT] = settings.drift
        preferences[LIFT] = settings.lift
        preferences[ZOOM] = settings.zoom
        preferences[TILT] = settings.tilt
        preferences[SWING] = settings.swing
        preferences[PITCH] = settings.pitch
        preferences[YAW] = settings.yaw
        preferences[VARIATION] = settings.variation
        preferences[FOLD_DEPTH] = settings.foldDepth
        preferences[SHADOW] = settings.shadowStrength
        preferences[TRAIL] = settings.trailStrength
        preferences[EDGE_BLUR] = settings.edgeBlur
        preferences[CORNER_BLOOM] = settings.cornerBloom
        preferences[UI_TRANSITION] = settings.uiTransition.storageValue
        preferences[UI_OPEN_SPEED] = settings.uiOpenSpeed
        preferences[UI_CLOSE_SPEED] = settings.uiCloseSpeed
        preferences[SPRING_STIFFNESS] = settings.springStiffness
        preferences[SPRING_BOUNCE] = settings.springBounce
    }

    fun clear(preferences: MutablePreferences) {
        preferences.remove(PRESET)
        preferences.remove(SIDE)
        preferences.remove(DRIFT)
        preferences.remove(LIFT)
        preferences.remove(ZOOM)
        preferences.remove(TILT)
        preferences.remove(SWING)
        preferences.remove(PITCH)
        preferences.remove(YAW)
        preferences.remove(VARIATION)
        preferences.remove(FOLD_DEPTH)
        preferences.remove(SHADOW)
        preferences.remove(TRAIL)
        preferences.remove(EDGE_BLUR)
        preferences.remove(CORNER_BLOOM)
        preferences.remove(UI_TRANSITION)
        preferences.remove(UI_OPEN_SPEED)
        preferences.remove(UI_CLOSE_SPEED)
        preferences.remove(SPRING_STIFFNESS)
        preferences.remove(SPRING_BOUNCE)
    }
}
