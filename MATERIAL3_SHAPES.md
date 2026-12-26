# Material 3 shapes in AniSequel

Reference for keeping the app's shape tokens aligned with official Material 3
and Material 3 Expressive. **Last verified: 2026-12-26.** For theme wiring,
motion, type, and the wider design-system rules, see
[MATERIAL3_EXPRESSIVE.md](MATERIAL3_EXPRESSIVE.md).

Sources checked on that date:

- Material 3 shape overview: <https://m3.material.io/styles/shape/overview-principles>
- Material 3 corner radius scale: <https://m3.material.io/styles/shape/corner-radius-scale>
- Material 3 shape morph: <https://m3.material.io/styles/shape/shape-morph>
- Compose `Shapes` API: <https://developer.android.com/reference/kotlin/androidx/compose/material3/Shapes>
- Compose `MaterialShapes` API: <https://developer.android.com/reference/kotlin/androidx/compose/material3/MaterialShapes>
- Compose Material 3 release notes: <https://developer.android.com/jetpack/androidx/releases/compose-material3>

## Official corner radius scale

Material 3 uses ten shape styles rather than the old three-level Material 2
scale. The app defines every dp value once in
`ui/components/expressive/ExpressiveShapes.kt` and wires the eight slots
available in the pinned material3 library in `ui/theme/ExpressiveTheme.kt`.

| Step | Corner radius | App token | Compose text-field/component note |
| --- | --- | --- | --- |
| none | 0dp | `NoneCorner` / `none` | Square corners; opt-in, not the default for cards |
| extraSmall | 4dp | `ExtraSmallCorner` / `extraSmall` | Material default for text fields, menus, snackbars |
| small | 8dp | `SmallCorner` / `small` | Material default for chips |
| medium | 12dp | `MediumCorner` / `medium` | Cards and mid-size containers |
| large | 16dp | `LargeCorner` / `large` | Larger cards and panels |
| largeIncreased | 20dp | `LargeIncreasedCorner` / `largeIncreased` | Expressive addition |
| extraLarge | 28dp | `ExtraLargeCorner` / `extraLarge` | Expressive addition; dialogs and prominent surfaces |
| extraLargeIncreased | 32dp | `ExtraLargeIncreasedCorner` / `extraLargeIncreased` | Expressive addition |
| extraExtraLarge | 48dp | `ExtraExtraLargeCorner` / `extraExtraLarge` | Expressive addition |
| full | fully rounded | `full` / `pill` / `pillSoft` | Capsule at any size; was previously "50%" |

### `full` and `none` in Compose

- Material 3 Expressive renamed the old percentage pill to **full** (fully
  rounded corners) and added **none** (0dp).
- `Shapes.full`, `Shapes.none`, `ShapeDefaults.Full` and `ShapeDefaults.None`
  were added in **material3 1.6.0-alpha02**.
- This app is pinned to **material3 1.5.0** (see
  `gradle/libs.versions.toml` for the compileSdk rationale), so its `Shapes`
  constructor only has the eight dp slots wired in `ExpressiveTheme.kt`.
  `ExpressiveShapes.full` and `ExpressiveShapes.none` are app-owned tokens
  until the dependency moves to 1.6.0-alpha02 or later. Recheck this note when
  upgrading Material 3.

### Why `full` is `RoundedCornerShape(percent = 50)`

`RoundedCornerShape(percent = 50)` recomputes the radius as
`min(width, height) / 2` on every draw, so it stays a true capsule at any
size and aspect ratio. Never use a `MaterialShapes` polygon for a variable-aspect
control: `RoundedPolygon` is authored/normalized on a square perimeter and
`toShape()` stretches x and y independently, which turns a wide pill into an
ellipse. Existing tests pin this behaviour in `ExpressiveShapesTest.kt`.

## Dynamic shape morphing

Material 3 Expressive animates between shape styles rather than snapping a
radius. The app has one shared path for that:

- **`ExpressiveShapes.morph(from, to, progress)`** wraps Compose foundation's
  `lerp(RoundedCornerShape, RoundedCornerShape, Float)`. It clamps `progress`
  to `0f..1f` because expressive springs can overshoot; an overshoot must hold
  the destination shape, not carry the corner past it. Both endpoints are
  `RoundedCornerShape` values, and the `CornerSize` lerp evaluates each
  endpoint at the component's measured size, so a `dp -> percent=50` morph is a
  true capsule when the control grows taller (for example 40dp and 80dp).
- **`rememberShapeMorphProgress(active, label, animationSpec)`** returns the
  `State<Float>` that drives the morph and snaps to `0f`/`1f` under
  `MotionStyle.INSTANT`. Read `.value` inside `graphicsLayer`/draw-phase code
  instead of delegating it in composition, so a spring frame does not recompose
  the whole component.
- **Where it is used:** chips (`medium -> full` when selected), segmented
  controls (per-position `medium/large` outer and `extraSmall/small` inner
  endpoints), press/loading buttons (`medium -> full`), the hold-to-plan button
  (`small -> full`), and the theme-song card (`medium -> large`). The shared
  spring token is `ExpressiveMotion.FastSpatial` unless the control already had
  a reason to use another token.

Keep new shape animations on this helper rather than `animateDpAsState` over a
corner radius: a dp interpolation only reaches a capsule at one fixed height and
leaves a stale radius when the control resizes.

### Intentional exceptions

Not every radius is a shape token. These are deliberate and should not be
"cleaned up" without checking the reason:

- **User-configurable card radius** (`CardDesign.cornerRadius`) and anything
  reading `LocalCardDesign` — the reader chose the value.
- **Proportional preview/artwork radii** in renderers and export canvases
  (poster, Wrap-Up, tier-board previews, widget placeholder pixel radius) that
  scale with the rendered bitmap rather than device dp.
- **Capsule-by-height Canvas draws** (`CornerRadius(height / 2f)` and similar)
  which are already geometric capsules.
- **Multi-corner surfaces** (message bubbles, profile header/state, skeleton and
  cover-shape parameters) that use per-corner radii or pass a `Dp` through.
- **`CircleShape` avatars and circular icon buttons**, which are circles by
  intent rather than rounded rectangles.
- **Fixed-height profile chrome** (`ProfileHeaderCard`, `ProfileStateViews`)
  that still feeds `ExpressiveShapes.PillCorner` as a `Dp`.
- **`SettingsComponents.kt`'s literal percent-50 pill**, pinned by
  `SettingsShowMoreTest`.
- **Layered cover transitions** that lerp corner pixels with `ui.unit.lerp`
  (`CoverTravel`, `CoverViewerReveal`).
- **Backdrop blur animations** (`InfoPageBackdrop`, `InfoAppearanceEditor`)
  animate a `BlurEffect` radius in dp, not a corner shape.

## Material 3 Expressive shape library (35 normalized shapes)

`MaterialShapes` (Compose material3 1.5.0) exposes 35 normalized
`RoundedPolygon` presets for decorative artwork and shape morphing:

`Arch`, `Arrow`, `Boom`, `Bun`, `Burst`, `Circle`, `ClamShell`,
`Clover4Leaf`, `Clover8Leaf`, `Cookie12Sided`, `Cookie4Sided`,
`Cookie6Sided`, `Cookie7Sided`, `Cookie9Sided`, `Diamond`, `Fan`,
`Flower`, `Gem`, `Ghostish`, `Heart`, `Oval`, `Pentagon`, `Pill`,
`PixelCircle`, `PixelTriangle`, `Puffy`, `PuffyDiamond`, `SemiCircle`,
`Slanted`, `SoftBoom`, `SoftBurst`, `Square`, `Sunny`, `Triangle`,
`VerySunny`.

Usage rules in this repo:

- **Only on fixed-square artwork** (for example `ExpressiveEmptyOrb` and fixed
  icon tiles), through `toShape()` or the draw-path helper. Do not outline
  variable-aspect controls with them.
- **Be sparing and non-literal.** Material warns against assigning strict
  semantic meaning to abstract shapes; use them for emphasis or decorative
  flair, not as the only way functionality is communicated.
- **Morph between related library shapes** with the expressive motion scheme
  (`ExpressiveMotion.kt`) and driven from the draw phase where appropriate.
  `ExpressiveShapes.writeSilhouette` documents why a clip layer freezes a
  morph; keep that pattern.
- **Only add tokens with a real call site.** Unused `RoundedPolygon` getters
  become shrinker references and invite misuse.

## Component guidance

Material components map to the shape scale by role, not by screen. Buttons use
`full` by default; chips use `small`; text fields/menus/snackbars use
`extraSmall`; cards and panels use the medium-to-extra-large range. If a
product needs different roundness, override the component/token deliberately
rather than introducing a new local radius. Dense cards should not blindly take
`extraLarge` or `full`; keep corners purposeful.

## Update checklist

Run through this whenever refreshing Material 3 shapes or material3:

1. Read the four Material 3 shape pages and the Compose `Shapes`,
   `ShapeDefaults` and `MaterialShapes` API references linked above.
2. Check the app's Kotlin, AGP, compileSdk and `material3` pin in
   `gradle/libs.versions.toml` before using any new API. Do not upgrade the
   dependency just to reuse a shape token unless the compileSdk/version
   rationale in that file allows it.
3. Update values in `ExpressiveShapes.kt` (`*Corner` dp tokens and shape
   aliases) and wire any new `Shapes` slots in `ExpressiveTheme.kt`.
4. Recheck whether `Shapes.full`/`Shapes.none` (or newer slots) exist in the
   pinned material3 line; if so, decide deliberately whether to move the local
   tokens onto the theme and update the caveat above.
5. Update `ExpressiveShapesTest.kt` (official values, ordering, all wired
   slots, full/none geometry).
6. Search for drift:
   `rg -n "RoundedCornerShape\\(([0-9]|percent)" app/src/main/java`
   and replace one-off radii with the tokens. Shape animations should use
   `ExpressiveShapes.morph` and `rememberShapeMorphProgress` instead of
   `animateDpAsState` over a corner. Leave the documented exceptions above alone.
   Check for stale raw `RoundedCornerShape` imports after migrating to
   `ExpressiveShapes.full`.
7. Keep any new `MaterialShapes` decorative token tied to a fixed-square call
   site; verify `ExpressiveShapesTest` still fails if a polygon is used as a
   variable-aspect pill.
8. Align version/changelog/`update.json` per `AGENTS.md` §6 and run the
   relevant JVM/static checks (`./gradlew test` where Android tooling is
   available).
9. Update the "Last verified" date and sources at the top of this file.
