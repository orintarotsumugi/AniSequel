# Material 3 Expressive in AniSequel

How AniSequel uses Material 3 Expressive shapes, motion, and type, and how to add
to the system without creating a second scale. **Local sources audited:
2026-12-27.** The companion [MATERIAL3_SHAPES.md](MATERIAL3_SHAPES.md) holds the
deeper shape history, official references, exceptions, and shape-only checklist.

The local reference checkout `reference/AniSync` (inspected at `b6b84fdd`) was
read for design patterns only. It is untracked and is not a dependency. APIs
described below as "AniSequel" exist here; APIs listed under
[Reference comparison](#9-reference-comparison-anisync) are reference patterns
unless this guide says they were adopted.

## 1. Source map

| File | Responsibility |
| --- | --- |
| `ui/components/expressive/ExpressiveShapes.kt` | Shape tokens, corner scale, decorative `RoundedPolygon` tokens, morph helpers |
| `ui/theme/ExpressiveTheme.kt` | The eight `Shapes` slots available in material3 1.5.0 |
| `ui/components/expressive/ExpressiveMotion.kt` | Named spring/fade/color/offset/size tokens, `MotionEmphasis` / `HeroMotionScope`, and the live `speed` state |
| `ui/components/expressive/ExpressiveIndicators.kt` | Gated `ExpressiveLoadingIndicator` / contained loader and `WavyIndeterminateProgressBar` |
| `ui/components/expressive/PressModifiers.kt` | `Modifier.bouncyPress` and `Modifier.expressiveHoldGesture` |
| `ui/theme/Theme.kt` | `MaterialExpressiveTheme` wiring and the canvas/color scheme hosts |
| `ui/theme/MotionScheme.kt` | Per-`MotionStyle` `StyleMotionScheme` implementing all six `MotionScheme` slots |
| `data/repository/AppearanceOptions.kt` | `MotionStyle` enum, storage values, default `CHILL` |
| `ui/theme/Type.kt` | The single 15-role Material 3 type scale, scaled by the reader's type setting |
| `app/src/test/java/com/anisequel/ExpressiveShapesTest.kt` | Shape scale values, capsule geometry, morph endpoints, theme slots |

## 2. Quick decision guide

| You are building | Use |
| --- | --- |
| A standard Material component's default shape | Read `MaterialTheme.shapes.*`; the theme wires the same scale |
| A custom surface that accepts a `Shape` | `ExpressiveShapes.small` / `medium` / `large` / `extraLarge` etc. |
| A fixed corner radius in a `Canvas`, per-corner shape, or non-`Shape` API | `RoundedCornerShape(ExpressiveShapes.LargeCorner)`, or the `*Corner` `Dp` token |
| A capsule that can grow with its label or font scale | `ExpressiveShapes.full` (existing `pill` / `pillSoft` call sites remain valid) |
| A control that changes outline between two rounded shapes | `ExpressiveShapes.morph` + `rememberShapeMorphProgress` |
| A hero arrival that should feel louder than its quiet neighbours | `HeroMotionScope` + `rememberHeroArrivalScale` |
| Decorative artwork on a fixed square (icon tile, orb) | A decorative token from `ExpressiveShapes` + `expressiveShape(...)` |
| A decorative polygon that morphs every frame | `Morph` + `Morph.writeSilhouette(...)` inside `drawBehind` |
| An app-driven spring, fade, color, slide, size, count, or press | A named `ExpressiveMotion` token |
| A Material component's built-in animation | Let `MaterialExpressiveTheme` supply its per-style `motionScheme` |
| A progress/loading state | `WavyIndeterminateProgressBar` / `WavyProgressBar`, or the gated `ExpressiveLoadingIndicator` |
| An action with a primary job and a secondary detail | Material `SplitButtonLayout` (see Update actions) |
| A pill/segment toggle | Material `ToggleButton` |
| Typography | `MaterialTheme.typography.*`; never hardcode a call-site `fontSize`; use `asExpressiveDisplay` / `asExpressiveEmphasis` for hero emphasis |

## 3. Theme wiring

`AniSequelTheme` resolves color, type, display density, and motion once, then calls
the private `ExpressiveThemeHost`, which invokes `MaterialExpressiveTheme`:

- `colorScheme = animatedColorScheme`
- `motionScheme = motionSchemeFor(motionStyle)` — `StyleMotionScheme` in
  `ui/theme/MotionScheme.kt`, with its own spatial and effects springs per
  `MotionStyle` (see §6.1); `INSTANT` returns `snap()` for all six slots
- `shapes = com.anisequel.ui.theme.ExpressiveShapes`
- `typography = anisequelTypography(fontScale, family)`

The theme host also writes `ExpressiveMotion.speed = motionStyle`. That is a
snapshot state value, so changing Settings live invalidates composables that gate
on it; it is not a plain variable frozen at first composition.

### Theme shape slots

material3 **1.5.0** is deliberately pinned above the Compose BOM. Its `Shapes`
constructor exposes eight slots, and `ExpressiveTheme` fills every one:

| Slot | Value | Backing token |
| --- | --- | --- |
| `extraSmall` | 4dp | `ExpressiveShapes.ExtraSmallCorner` |
| `small` | 8dp | `ExpressiveShapes.SmallCorner` |
| `medium` | 12dp | `ExpressiveShapes.MediumCorner` |
| `large` | 16dp | `ExpressiveShapes.LargeCorner` |
| `largeIncreased` | 20dp | `ExpressiveShapes.LargeIncreasedCorner` |
| `extraLarge` | 28dp | `ExpressiveShapes.ExtraLargeCorner` |
| `extraLargeIncreased` | 32dp | `ExpressiveShapes.ExtraLargeIncreasedCorner` |
| `extraExtraLarge` | 48dp | `ExpressiveShapes.ExtraExtraLargeCorner` |

`Shapes.full` and `Shapes.none` arrived in material3 1.6.0-alpha02, so they are
**not** theme slots in this version. `ExpressiveShapes.full` and
`ExpressiveShapes.none` are the app-owned tokens until the dependency moves.
There is one shape scale, not one in `Type.kt` and another in the theme.

**Naming trap:** `ui.theme.ExpressiveShapes` is the `Shapes` value for
`MaterialTheme`, while `ui.components.expressive.ExpressiveShapes` is the token
object. `ExpressiveTheme.kt` aliases the token object as `Corner` to keep them
distinct. Import the type you actually mean.

## 4. Shape tokens

### 4.1 Official corner scale

Material 3 uses ten shape steps. The app defines each `Dp` once in
`ExpressiveShapes.kt`. `ExpressiveShapesTest` pins the values, order, theme
slots, and `full`/`none` geometry.

| Step | Radius | `Dp` token | Shape token | Theme slot | Typical role |
| --- | --- | --- | --- | --- | --- |
| none | 0dp | `NoneCorner` | `none` | no | Intentionally square surfaces only |
| extraSmall | 4dp | `ExtraSmallCorner` | `extraSmall` | yes | Chips, badges, dense rows |
| small | 8dp | `SmallCorner` | `small` | yes | Small cards, menus, controls |
| medium | 12dp | `MediumCorner` | `medium` | yes | Cards, list items, dialogs |
| large | 16dp | `LargeCorner` | `large` | yes | Panels and larger cards |
| largeIncreased | 20dp | `LargeIncreasedCorner` | `largeIncreased` | yes | Expressive addition |
| extraLarge | 28dp | `ExtraLargeCorner` | `extraLarge` | yes | Prominent sheets, hero cards |
| extraLargeIncreased | 32dp | `ExtraLargeIncreasedCorner` | `extraLargeIncreased` | yes | Expressive addition |
| extraExtraLarge | 48dp | `ExtraExtraLargeCorner` | `extraExtraLarge` | yes | Expressive addition |
| full | fully rounded | — | `full` | no (1.5.0) | Capsule at any measured size |

`PillCorner = 24.dp` is **not** an official Material step. It is a fixed radius
for fixed-height chrome that still passes a `Dp` directly (for example
`ProfileHeaderCard` and `ProfileStateViews`). Controls that can grow use
`full`, because a fixed radius only reads as a capsule at one height.

### 4.2 Structural tokens and aliases

| Token | Type | Definition | Use |
| --- | --- | --- | --- |
| `full` | `RoundedCornerShape` | `RoundedCornerShape(percent = 50)` | Preferred name for a capsule at any size |
| `pill` | `RoundedCornerShape` | Same percent-50 capsule | Existing call sites; outer segmented track etc. |
| `pillSoft` | `RoundedCornerShape` | Same percent-50 capsule | Existing segmented-bar inner segment role |
| `PillCorner` | `Dp` | `24.dp` | Fixed-height / `Dp`-only chrome only |

`pill` and `pillSoft` are kept as separate names because their call sites mean
different things (outer track versus selected segment) and may diverge later.
They are identical today and `ExpressiveShapesTest` pins that they are both
capsules, including their rendered radius at real tab heights.

**Capsule rule:** never outline a variable-aspect control with a
`RoundedPolygon`. A polygon is authored on a square perimeter and `toShape()`
scales x and y independently, so `MaterialShapes.Pill` on a 120×44 tab becomes
an ellipse. Use `full` (or `pill` / `pillSoft`) instead.

### 4.3 Decorative polygon tokens

These are `RoundedPolygon` values from `MaterialShapes`, not structural corner
tokens. Each has a real fixed-square call site in the app.

| Token | Material preset | Meaning / current call site |
| --- | --- | --- |
| `orb` | `Cookie9Sided` | `ExpressiveEmptyOrb`; also morphs to `SoftBurst` |
| `softBurst` | `SoftBurst` | Wrap-Up icon cycles and expressive loading artwork |
| `clover` | `Clover8Leaf` | Wrap-Up icon cycles |
| `cookie` | `Cookie4Sided` | Settings and Wrap-Up fixed-square icon tiles |
| `burst` | `Burst` | Settings / motion icon tiles |
| `diamond` | `Diamond` | Settings type/icon tiles |
| `gem` | `Gem` | Pull-to-refresh header tile (fixed 40dp square) |
| `flower` | `Flower` | Settings / motion / credits tiles |

Rules:

- **Fixed square only.** Decorative polygons are authored on a square perimeter.
  `expressiveShape(polygon)` calls `toShape()`; it is only valid on a square,
  fixed-size surface. Do not use it for variable-aspect controls.
- **Only add tokens with a call site.** Unused polygon getters are live shrinker
  references and invite misuse.
- **Be sparing and non-literal.** Material warns against fixed semantic meaning
  for abstract shapes; use them for emphasis or decorative flair, never as the
  only way functionality is communicated.
- **Do not mix families.** Structural controls use corner-radius tokens;
  artwork uses polygon tokens.

### 4.4 The MaterialShapes library

material3 1.5.0 exposes 35 normalized `RoundedPolygon` presets:

`Arch`, `Arrow`, `Boom`, `Bun`, `Burst`, `Circle`, `ClamShell`,
`Clover4Leaf`, `Clover8Leaf`, `Cookie12Sided`, `Cookie4Sided`,
`Cookie6Sided`, `Cookie7Sided`, `Cookie9Sided`, `Diamond`, `Fan`,
`Flower`, `Gem`, `Ghostish`, `Heart`, `Oval`, `Pentagon`, `Pill`,
`PixelCircle`, `PixelTriangle`, `Puffy`, `PuffyDiamond`, `SemiCircle`,
`Slanted`, `SoftBoom`, `SoftBurst`, `Square`, `Sunny`, `Triangle`,
`VerySunny`.

The app's structural tokens cover the variable-aspect cases, so most of these
presets stay unused by design. Pull-to-refresh has its own renderer styles that
pair several presets (for example `Sunny`, `Heart`, `Gem`, `ClamShell`,
`Ghostish`, `Bun`, `Puffy`, `Fan`, `Arch`) inside its draw surface.

## 5. Shape morphing

### 5.1 Rounded-corner morphs

`ExpressiveShapes.morph(from, to, progress)` interpolates four `CornerSize`
values and clamps `progress` to `0f..1f`. The clamp is deliberate: bouncy
motion styles can overshoot, but an overshoot must hold the destination outline
rather than carry corners past it. Because the percent endpoint is evaluated at
the measured size, a `dp -> full` morph stays a true capsule as the control
grows.

`rememberShapeMorphProgress(active, label, animationSpec = FastSpatial)`
returns `State<Float>`. Read `.value` inside `graphicsLayer`/draw phase, not
in composition:

```kotlin
val morphProgress = rememberShapeMorphProgress(
    active = selected,
    label = "segment_morph",
)
val restingShape = ExpressiveShapes.medium
val selectedShape = ExpressiveShapes.full

Box(
    Modifier
        .bouncyPress(interactionSource = interactionSource)
        .graphicsLayer {
            shape = ExpressiveShapes.morph(
                from = restingShape,
                to = selectedShape,
                progress = morphProgress.value,
            )
            clip = true
        }
)
```

Do not animate a corner radius with `animateDpAsState`: a `dp` lerp reaches a
capsule at only one fixed height and leaves a stale radius when the control
resizes. Existing morph call sites include chips (`medium -> full`), segmented
controls (outside `medium/large`, inside `extraSmall/small`), buttons
(`medium -> full`), the hold-to-plan button (`small -> full`), the
theme-song card (`medium -> large`), and the unread pill
(`extraSmall -> full`).

### 5.2 Decorative polygon morphs

`Morph.writeSilhouette(progress, size, target, matrix, bounds, scaleFraction)`
is the draw-phase path helper for morphing two `RoundedPolygon`s. It rewinds
and rewrites the caller's `Path`, centres and scales uniformly to the smaller
dimension, and can leave a margin for a halo.

- **Why not clip:** `Modifier.clip` builds a graphics layer whose outline is
  computed when the layer is configured, not per frame. A `Shape` reading an
  animated value only inside `createOutline` freezes on one frame. Drawing the
  path from `drawBehind` invalidates only the draw pass and rebuilds the
  silhouette every frame.
- **Choose adjacent Material presets.** `ExpressiveEmptyOrb` morphs
  `Cookie9Sided -> SoftBurst`, the adjacent pair from Material's
  loading-indicator sequence. Pairing unrelated silhouettes (the old
  `Cookie -> Flower` attempt) made curves fold through themselves.
- **Reuse allocations:** remember one `Path`, one `Matrix`, and one
  `FloatArray(4)` bounds buffer per composable.
- **Gate indefinite loops:** `ExpressiveEmptyOrb` uses `OrbMorph` only while
  resumed, visible in the window, and not under `MotionStyle.INSTANT`; otherwise
  it composes the static orb.

## 6. Motion styles and tokens

### 6.1 Six motion styles

`MotionStyle` lives in `data/repository/AppearanceOptions.kt`. Its order is the
Settings picker order. `DEFAULT` is `CHILL`. Legacy storage values
`"expressive"` and `"standard"` map to `CHILL` and `SMOOTH`.

| Style | Material `motionScheme` (`StyleMotionScheme`) | App token physics |
| --- | --- | --- |
| `INSTANT` | All six specs return `snap()` | Every app token returns `snap()`; indefinite loops are suppressed where they are decorative |
| `SMOOTH` | Spatial `NoBouncy`, `StiffnessMedium` (slow `MediumLow`); effects `NoBouncy`, `StiffnessMedium` | `NoBouncy`, `StiffnessMedium` |
| `SNAPPY` | Spatial `NoBouncy`, `StiffnessHigh` (slow `Medium`); effects `NoBouncy`, `StiffnessHigh` | `NoBouncy`, `StiffnessHigh` |
| `CHILL` (default) | Spatial `MediumBouncy`, `StiffnessMedium` (slow `MediumLow`); effects `NoBouncy`, fast `Medium` / default `MediumLow` / slow `Low` | Spatial tokens use their expressive damping/stiffness; effects/color use `NoBouncy` with the token's stiffness |
| `FLOATY` | Spatial `LowBouncy`, `StiffnessLow`; effects `NoBouncy`, `StiffnessLow` | Spatial: `LowBouncy` / `StiffnessLow`; effects/color: `NoBouncy` / `StiffnessLow` |
| `DREAMY` | Spatial `LowBouncy`, `StiffnessVeryLow`; effects `NoBouncy`, `StiffnessVeryLow` | Spatial: `LowBouncy` / `StiffnessVeryLow`; effects/color: `NoBouncy` / `StiffnessVeryLow` |

`PressSpatialIn` is the one `noOvershoot` exception: on `FLOATY`/`DREAMY` it
keeps the softer stiffness but uses `NoBouncy`, so going down cannot dip below
the pressed scale and flicker at the touch frame.

Use the right layer:

- Material components' built-in motion comes from `MaterialExpressiveTheme`'s
  `motionScheme`.
- App-driven animations (route transitions, list items, fades, press feedback,
  shape morph loops) use `ExpressiveMotion`; that is what the live `speed`
  setting drives.
- If you need a scheme spec directly in a composable, read
  `MaterialTheme.motionScheme` and `remember` it. Do not inline a literal
  `spring(...)` at a call site.
- **Local emphasis.** Dense screens keep the quiet standard tokens; a hero
  surface (the Nova greeting, the Wrap-Up headline card) opts into
  `HeroMotionScope { ... }`, which provides `MotionEmphasis.Hero` through
  `LocalMotionEmphasis`. Inside it, `expressiveSpatialSpec()` returns
  `HeroSpatial` and effects tokens resolve to `HeroEffects`.
  `rememberHeroArrivalScale(key)` is the reusable arrival scale for a hero
  element, keyed so it replays only when its content actually changes.

### 6.2 Token reference

All tokens are members of `ExpressiveMotion`. The right-hand column names the
value type the token is for; pick by the type the API requires, not by a cast.

| Token | Type | Use / why it exists |
| --- | --- | --- |
| `FastSpatial` | `FiniteAnimationSpec<Float>` | Quick taps, selection morphs, micro-interactions; default morph progress spec |
| `DefaultSpatial` | `FiniteAnimationSpec<Float>` | Fluid layout adaptation with expressive overshoot |
| `SettleSpatial` | `FiniteAnimationSpec<Float>` | Spatial spring that arrives and stays; no overshoot (viewer growth, page scale) |
| `BouncySpatial` | `FiniteAnimationSpec<Float>` | Celebratory icon reveals / lifts |
| `SuperBouncy` | `FiniteAnimationSpec<Float>` | Hero moments; high bounce, very low stiffness |
| `FastEffects` | `FiniteAnimationSpec<Float>` | Fades, alpha, progress; non-overshooting on every style |
| `DefaultEffects` | `FiniteAnimationSpec<Float>` | Calmer state/container fades |
| `FastColorEffects` | `FiniteAnimationSpec<Color>` | Control color state changes; never overshoots color channels |
| `ThemeColorEffects` | `FiniteAnimationSpec<Color>` | Whole-scheme accent/color role transition |
| `SurfaceColorEffects` | `FiniteAnimationSpec<Color>` | Large surface roles, slower than accent roles so areas trail the accent |
| `PressSpatial` | `FiniteAnimationSpec<Float>` | Symmetric press spring kept for compatibility; new press work uses In/Out |
| `PressSpatialIn` | `FiniteAnimationSpec<Float>` | Press down: `NoBouncy`, `StiffnessHigh`; no down-stroke flicker |
| `PressSpatialOut` | `FiniteAnimationSpec<Float>` | Release: `LowBouncy`, `StiffnessMediumLow`; the bounce is on the way back |
| `DefaultSpatialOffset` | `FiniteAnimationSpec<IntOffset>` | Lazy-item placement and calm slide transitions |
| `FastSpatialOffset` | `FiniteAnimationSpec<IntOffset>` | Chained page/tab slides and fast slides |
| `ListItemFadeIn` | `FiniteAnimationSpec<Float>` | `animateItem` entrance fade |
| `ListItemFadeOut` | `FiniteAnimationSpec<Float>` | `animateItem` exit fade |
| `FastSpatialSize` | `FiniteAnimationSpec<IntSize>` | Expand/shrink and `animateContentSize` |
| `SelectionScale` | `FiniteAnimationSpec<Float>` | Selected tab/segment scale |
| `FastSpatialInt` | `FiniteAnimationSpec<Int>` | Integer position/size; may overshoot on expressive styles |
| `FastEffectsInt` | `FiniteAnimationSpec<Int>` | Counts; non-overshooting on every style, so totals never tick past the true value |
| `FastSpatialDp` | `FiniteAnimationSpec<Dp>` | Dp radius/elevation where overshoot is acceptable |
| `SettleSpatialDp` | `FiniteAnimationSpec<Dp>` | Dp with a hard lower bound (for example blur radius that must not go negative) |
| `OrbMorph` | `InfiniteRepeatableSpec<Float>` | Empty-state orb breathing cycle: 650ms rest + 2650ms travel, reverse repeat |
| `HeroSpatial` | `FiniteAnimationSpec<Float>` | Louder spatial spring used under `HeroMotionScope` |
| `HeroEffects` | `FiniteAnimationSpec<Float>` | Non-overshooting hero effect spec |
| `RefreshMorphSpatial` | `FiniteAnimationSpec<Float>` | Pull-to-refresh shape-morph spring (damping 0.6, stiffness 200, visibility threshold 0.1) |
| `holdFill(durationMillis)` | `FiniteAnimationSpec<Float>` | Hold-to-plan / gesture fill progress, linear and duration-keyed |
| `waveTurn(durationMillis)` | `FiniteAnimationSpec<Float>` | Wavy track/slider travelling phase, linear and duration-keyed |
| `linearLoop(durationMillis)` | `DurationBasedAnimationSpec<Float>` | Constant-speed periodic sweep (shimmer, drift, wavy rings/progress, refresh clocks) |

### 6.3 Usage rules and examples

```kotlin
// Draw-phase scale: do not delegate the State in composition.
val scale = animateFloatAsState(
    targetValue = if (selected) 1f else 0.95f,
    animationSpec = ExpressiveMotion.SelectionScale,
    label = "segment_scale",
)
Box(
    Modifier.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
)

// Color state.
val container = animateColorAsState(
    targetValue = if (selected) activeColor else inactiveColor,
    animationSpec = ExpressiveMotion.FastColorEffects,
    label = "segment_container",
)

// Lazy-list item.
Modifier.animateItem(
    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
    fadeInSpec = ExpressiveMotion.ListItemFadeIn,
    fadeOutSpec = ExpressiveMotion.ListItemFadeOut,
)
```

- **Type is the selector.** Use `FastSpatialSize` for `IntSize` expansion,
  `FastSpatialOffset` for `IntOffset` slides, and `FastEffectsInt` for counts.
  A `Float` token cannot be passed to an `Int`/`Offset`/`Size` API.
- **Do not bounce what must not overshoot.** Alpha, color, counts, blur radius,
  and viewer growth use the effects/settle tokens, not bouncy spatial ones.
- **Do not re-declare spring numbers.** Add a named token in
  `ExpressiveMotion.kt` if a genuinely new feel is needed.
- **Read live state.** `ExpressiveMotion.speed` is snapshot state; read it where
  the decision is made (including draw-phase lambdas) rather than capturing it
  into an unkeyed `remember`.
- **Gate loops.** One `rememberInfiniteTransition` per screen where possible,
  gated on visibility/resume and suppressed under `INSTANT` where decorative.

### 6.4 Press modifiers

- `Modifier.bouncyPress(pressedScale = 0.94f, interactionSource = null)` applies
  the down/up pair in a draw-phase layer. Install it immediately after size and
  **before** `clip`/`background`, or only the content squashes while the surface
  stays still. Pass the `clickable`'s own `InteractionSource` so drags cancel the
  press; without one, a fallback pointer loop releases after touch slop.
- `Modifier.expressiveHoldGesture(onHold, onClick = null)` adds the same press
  physics (target scale `0.96f`), long-press timeout, haptics, and touch-slop
  cancellation for hold actions. Callbacks live in the node element so recycled
  lazy rows use the current composition's lambdas.

## 7. Typography

`Type.kt` builds every one of the 15 Material 3 roles explicitly through
`anisequelTypography(fontScale, family)`. No role is left at a platform
default, and screens should not re-pin a call-site `fontSize`. The reader's
type setting is clamped to `0.75f..1.75f`; size, line height, and tracking scale
together so glyphs never grow into an unscaled line box. `LineHeightStyle` is
centred with no trim.

| Role | Weight | Size / line height | Tracking |
| --- | --- | --- | --- |
| `displayLarge` | Bold | 52 / 60sp | -0.5sp |
| `displayMedium` | Bold | 42 / 50sp | -0.5sp |
| `displaySmall` | Bold | 34 / 42sp | -0.5sp |
| `headlineLarge` | Bold | 30 / 38sp | -0.4sp |
| `headlineMedium` | Bold | 26 / 34sp | -0.3sp |
| `headlineSmall` | SemiBold | 22 / 30sp | 0.0sp |
| `titleLarge` | SemiBold | 20 / 28sp | 0.0sp |
| `titleMedium` | SemiBold | 16 / 24sp | 0.1sp |
| `titleSmall` | SemiBold | 14 / 20sp | 0.1sp |
| `bodyLarge` | Normal | 16 / 24sp | 0.15sp |
| `bodyMedium` | Normal | 14 / 21sp | 0.2sp |
| `bodySmall` | Normal | 12 / 17sp | 0.3sp |
| `labelLarge` | SemiBold | 14 / 20sp | 0.1sp |
| `labelMedium` | Medium | 12 / 16sp | 0.4sp |
| `labelSmall` | Medium | 11 / 15sp | 0.4sp |

Helpers for derived style live beside the scale:

- `TextStyle.withLeadingFactor(factor)` multiplies the style's own line height.
  Use it instead of a literal `lineHeight = 22.sp`: a literal is right at 100%
  and overlaps lines at 175% when the style has already scaled.
- `TextStyle.asHeroTitle()` derives hero leading/tracking as ratios of
  `headlineSmall`'s own font size (30/22 leading, -0.4/22 tracking), so the
  lockup is identical at 100% and survives the type setting.
- `TextStyle.asExpressiveDisplay()` and `TextStyle.asExpressiveEmphasis()`
  derive the heavier display/emphasis treatment for hero moments (Nova greeting,
  Wrap-Up headline and fact tiles) from the base style, never a call-site
  `fontSize`.
- A custom imported font wins while it resolves; the chosen system face is the
  fallback. The resolved family is passed into the one typography builder.

## 8. Component guidance

- **Shapes by role, not by screen.** Buttons use `full` (or a deliberate morph
  into it); chips use small radii that morph toward `full` on selection; text
  fields/menus/snackbars follow Material's `extraSmall`; cards and panels use
  the medium-to-extra-large range. Dense cards should not blindly take
  `extraLarge` or `full`.
- **Use theme slots for Material defaults; use tokens for custom surfaces.**
  Both come from the same numbers in `ExpressiveShapes.kt`.
- **Morph, don't snap, selection outlines.** Route new controls through
  `morph` + `rememberShapeMorphProgress`.
- **Prefer Material's expressive controls for the matching job.** The update
  card uses `SplitButtonLayout` for Download plus Release notes; the activity
  calendar range switch uses `ToggleButton`. Do not hand-roll a split action or
  segmented toggle beside them.
- **Progress is wavy or gated morphing.** Indeterminate progress and loaders use
  `WavyIndeterminateProgressBar`/`ExpressiveLoadingIndicator`; determinate
  bars use `WavyProgressBar`. Classic `LinearProgressIndicator` /
  `CircularProgressIndicator` are retired in UI code.
- **Hero emphasis stays local.** Wrap only the hero surface in
  `HeroMotionScope`; do not raise the default tokens or wrap a whole screen.
- **Decorative polygon tiles stay fixed-square.** The existing icon tiles are
  34dp or 40dp squares; the empty orb is a fixed 80dp square.
- **Do not "clean up" documented exceptions.** User-configurable card radius,
  renderer/export-canvas proportional radii, capsule-by-height `Canvas` draws,
  multi-corner surfaces, circle avatars, fixed-height profile chrome,
  `SettingsComponents.kt`'s percent-50 pill, cover pixel interpolation, and
  blur-radius animation are listed with reasons in
  [MATERIAL3_SHAPES.md](MATERIAL3_SHAPES.md#intentional-exceptions).
- **Keep draw-phase animations in the draw phase.** `graphicsLayer`, `drawBehind`,
  and `placeWithLayer` layer lambdas are the places to read animated state.

## 9. Reference comparison (AniSync)

The local reference uses the same Material 3 Expressive foundation with a smaller
token set and a different split of responsibilities. Do not copy a reference
name or value into AniSequel without checking the table below.

### 9.1 Shape inventory

| Reference API / token | Reference value | AniSequel equivalent or decision |
| --- | --- | --- |
| `AppShapes` | `Shapes` with 5 slots: 4 / 8 / 12 / 16 / 28dp | `ui.theme.ExpressiveShapes` wires all 8 slots available in material3 1.5.0 |
| `ExpressiveShapes.mediumLarge` | 20dp | Official `ExpressiveShapes.LargeIncreasedCorner` / `largeIncreased` |
| `ExpressiveShapes.large` | 24dp | Not an official step; AniSequel keeps `PillCorner = 24.dp` only for fixed-height chrome and does not define a 24dp card token |
| `ExpressiveShapes.pill` | `RoundedCornerShape(percent = 50)` | Same geometry, with `full` as the preferred new name and `pill`/`pillSoft` role aliases |
| `ExpressiveShapes.extraLarge` | 28dp | Official `ExtraLargeCorner` / `extraLarge` |
| `ExpressiveShapes.mediaCover` | 18dp, coupled to `ic_list_corner_tab` | Reference-specific semantic token; AniSequel has no global `mediaCover`. Cover radius is card-design/user-configured or local; do not adopt 18dp without the matching tab geometry |
| `FittedPolygonShape` / `RoundedPolygon.fitted()` | Keeps a polygon's own proportions, centred in any box | Not present in AniSequel. The app keeps decorative polygons on fixed squares and uses `writeSilhouette` for uniform draw-phase morphs; adopt `fitted()` only if a non-square decorative slot is actually designed |
| `AvatarShape` | `CLOVER_8_LEAF -> Clover8Leaf`, `CIRCLE -> CircleShape`, `CLOVER_4_LEAF -> Clover4Leaf`, `GHOSTISH -> Ghostish`, `NONE -> RectangleShape` | AniSequel's credits use a local two-value `AvatarShape` (`FLOWER` via `ExpressiveShapes.flower`, `CIRCLE`); no app-wide avatar-shape setting |
| `ExpressiveBadgeShape` | Custom `Shape` wave ring: 16 waves, 4% amplitude | Not present in AniSequel; a reference-only custom shape |

MaterialShapes presets used in the reference are `Cookie9Sided`,
`Cookie12Sided`, `Sunny`, `Flower`, `SoftBurst`, `Clover8Leaf`,
`Clover4Leaf`, `Ghostish`, and `Circle`. AniSequel's token object deliberately
exposes only the eight decorative presets with real fixed-square call sites
(`orb`, `softBurst`, `clover`, `cookie`, `burst`, `diamond`, `gem`,
`flower`); its pull-to-refresh renderer uses additional presets internally.

### 9.2 Motion and typography inventory

| Reference area | Reference implementation | AniSequel equivalent / difference |
| --- | --- | --- |
| Motion style | Two-value `MotionStyle` (`EXPRESSIVE`, `STANDARD`), default `EXPRESSIVE`, mapped with `toMotionScheme()` | Six-value `MotionStyle` (Instant, Smooth, Snappy, Chill default, Floaty, Dreamy) each mapped to its own `MotionScheme` in `MotionScheme.kt` |
| Motion scheme access | `AppMotion` memoized `MaterialTheme.motionScheme` wrappers: `rememberSlowSpatialSpec` (`Rect`), `rememberOffsetSpatialSpec` (`IntOffset`), `rememberSizeSpatialSpec` (`IntSize`), float spatial default/fast/slow, effects default/fast/slow, color default/fast; `settlingAt(threshold)` restores a visibility threshold on theme springs | `ExpressiveMotion` typed tokens cover app-driven motion and already encode thresholds/types; `MaterialExpressiveTheme` supplies the scheme to Material components. No separate `AppMotion` layer |
| Motion constants | `MotionConstants`: `STAGGER_DELAY_MS = 40`, `PRESSED_SCALE = 0.95f`, `SHIMMER_DURATION_MS = 1200`, `AMBIENT_CYCLE_MS = 12000` | AniSequel's press defaults are `0.94f` for `bouncyPress` and `0.96f` for hold gestures; ambient loops live with their components and must respect `INSTANT` |
| Transition helpers | `FadeThrough` (fade + scale `0.92f`), `fastFadeThroughTransition`, `StaggeredAnimatedVisibility` with `StaggerDirection` | Not ported; AniSequel's route and list transitions use `ExpressiveMotion` tokens directly |
| Type scale | `M3TypeScale` 15 official type-scale tokens (57/64 through 11/16) used by `AppTypography` and widgets | `anisequelTypography` 15 roles with AniSequel's weights, line heights, tracking, and reader scaling; see §7 |
| Editorial type | `ExpressiveTypography` editorial tokens: `heroNumeric` 96sp W900 tabular, `statNumericLarge` 64sp W700, `statNumericMedium` 40sp W700, `statLabel` 11sp W500 uppercase, `editorialLead` 20sp W400, `numericMono` 14sp W700, `sectionByline` 13sp W400, plus `heroWide` (W900, wdth 125) and `titleWide` (W800, wdth 112) via `WideRole` | Not present in AniSequel; if editorial surfaces are added, add named tokens and a builder rather than one-off `TextStyle`s |
| Display scale | `DisplayScale` / `ProvideDisplaySize` scales density, with `LocalDisplaySize` re-read inside sheets/dialogs/popups | `AppDisplayDensity` / `LayoutLocals` in `ui/theme/` provide AniSequel's density mode |

`AppMotion.settlingAt` is the reference helper that rebuilds a `SpringSpec`
with a visibility threshold so a theme spring does not run on for sub-pixel
movement. None of these reference helpers are required by AniSequel code today;
the relevant values in this app are the named `ExpressiveMotion` tokens.

## 10. Maintenance checklist

### Changing a shape token

1. Read [MATERIAL3_SHAPES.md](MATERIAL3_SHAPES.md) and the official Material 3
   corner-radius/shape pages linked there.
2. Check the Kotlin/AGP/compileSdk/material3 pin in
   `gradle/libs.versions.toml` before using a new API. Do not upgrade to reuse a
   token unless the compileSdk rationale allows it.
3. Keep the `*Corner` `Dp` token and its ready `RoundedCornerShape` alias in
   sync in `ExpressiveShapes.kt`; wire any new `Shapes` slot in
   `ExpressiveTheme.kt`.
4. Recheck whether `Shapes.full`/`Shapes.none` (or newer slots) exist in the
   pinned material3 line; if they do, make a deliberate migration decision and
   update both files and this guide.
5. Update `ExpressiveShapesTest.kt` for any value, ordering, slot, geometry, or
   morph expectation you changed.
6. Search for drift:
   `rg -n "RoundedCornerShape\\(([0-9]|percent)" app/src/main/java`
   and replace one-off radii with tokens. Shape animations should use
   `morph` + `rememberShapeMorphProgress`, not `animateDpAsState` over a corner.
   Leave the documented exceptions in `MATERIAL3_SHAPES.md` alone.
7. Keep new decorative polygon tokens tied to a fixed-square call site; verify
   `ExpressiveShapesTest` still fails if a polygon is used as a variable-aspect
   capsule.

### Changing motion or typography

1. Add a named token in `ExpressiveMotion.kt` (or a helper in `Type.kt`) rather
   than a literal spring or call-site size.
2. Make every token obey the six `MotionStyle` branches; do not add a style
   branch at a call site. Keep loops and counts non-overshooting.
3. Check `MotionStyle` storage compatibility and `ExpressiveMotion.speed`
   invalidation when touching settings or theme wiring.
4. Update the tables in this guide and the relevant source KDoc.
5. For Kotlin changes, run the relevant checks when Android tooling is available:
   `./gradlew test` is the project gate; `ExpressiveShapesTest` and
   `DeprecatedMaterial3CallTest` directly guard this layer.

### Shipping

- Docs-only changes do not need a version or changelog bump. A runtime shape,
  motion, typography, or component change follows `AGENTS.md` §6: update
  `gradle.properties`, `app/build.gradle.kts`, `update.json`, and
  `app/src/main/assets/changelog.json` together and run the version/changelog
  tests.
- Update the "Local sources audited" date and source map in this file whenever
  you refresh the Material 3 system or the reference comparison.
