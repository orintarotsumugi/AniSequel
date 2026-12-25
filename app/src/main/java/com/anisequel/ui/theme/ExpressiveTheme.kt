package com.anisequel.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes

/**
 * Shapes for this app's surfaces.
 *
 * The slots below use the official Material 3 corner radius scale
 * (https://m3.material.io/styles/shape/corner-radius-scale):
 * 4 / 8 / 12 / 16 / 20 / 28 / 32 / 48dp. M3 Expressive added the increased and
 * extra-extra-large steps, and material3 1.5.0 exposes all eight slots
 * on `Shapes`; every slot available in this dependency line is therefore set
 * from the matching token rather than leaving defaults that would drift.
 *
 * Material 3 Expressive also defines `full` (formerly a 50% corner radius) and
 * `none` (0dp). `Shapes.full` / `Shapes.none` only arrived in material3
 * 1.6.0-alpha, while this app is deliberately pinned to 1.5.0; those two
 * app-level tokens therefore live on `ExpressiveShapes` itself (`full`, `none`)
 * until the dependency can move. The theme slots that exist in
 * 1.5.0 are wired below.
 *
 * This is the app's *only* shape scale. A second `Shapes` used to be declared
 * alongside the typography in `Type.kt` with different values, which made "the
 * app's roundness" whichever one a file happened to import and meant tuning the
 * theme changed some surfaces and not others. That declaration is gone: add a
 * slot here rather than a second scale.
 */
// Aliased rather than imported: this file's own `ExpressiveShapes` shadows the
// token object of the same name, and a bare `import ...ExpressiveShapes` would
// resolve to whichever one wins and silently change every radius below.
private val Corner = com.anisequel.ui.components.expressive.ExpressiveShapes

val ExpressiveShapes: Shapes = Shapes(
    extraSmall = RoundedCornerShape(Corner.ExtraSmallCorner),
    small = RoundedCornerShape(Corner.SmallCorner),
    medium = RoundedCornerShape(Corner.MediumCorner),
    large = RoundedCornerShape(Corner.LargeCorner),
    extraLarge = RoundedCornerShape(Corner.ExtraLargeCorner),
    largeIncreased = RoundedCornerShape(Corner.LargeIncreasedCorner),
    extraLargeIncreased = RoundedCornerShape(Corner.ExtraLargeIncreasedCorner),
    extraExtraLarge = RoundedCornerShape(Corner.ExtraExtraLargeCorner)
)
