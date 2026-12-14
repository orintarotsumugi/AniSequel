package com.anisequel.ui.theme

import androidx.compose.ui.graphics.Color

// AniList brand seed. Everything else is derived by hand into full Material 3
// role sets below, because the brand blue alone is not enough to build an
// accessible UI: the status colours used for "Airing", "Upcoming" and
// "Missed" had to be picked separately for light and dark to clear the 4.5:1
// contrast requirement, which the old hardcoded 0xFF10B981 on a light surface
// did not.

// --- Brand ------------------------------------------------------------------
// A richer azure than the old #1673D6. The old primary cleared white at 4.71:1
// but had only a little headroom, so any future tint or alpha overlay could push
// it under AA; this one is 5.4:1 on white and 4.8:1 on the light surface while
// keeping more blue chroma. The dark-side primary is deliberately lighter and
// slightly softer, because #64B5FF is the same hue the eye reads as the light
// theme's blue rather than a second, unrelated cyan.
val AniBlueLight = Color(0xFF64B5FF)
val AniBlue = Color(0xFF0B67D1)
val AniBlueDark = Color(0xFF0753A8)
val AniBlueContainerLight = Color(0xFFD3E4FF)
val AniBlueContainerDark = Color(0xFF06437E)
val AniCyan = Color(0xFF00B8C4)

// --- Semantic status colours ------------------------------------------------
// Light theme: darker, so text/icon on a tinted chip stays legible.
// Success was #0F7A4A (4.31:1 on its container) and warning #9A5B00 (4.48:1) -
// both a hair under the 4.5:1 the chips' labels need. Darkened ~4% and ~2%
// respectively (#0E7547 / #975900, both >4.6:1); warning is also the brand
// schemes' tertiary, so its `onTertiary` pairing gains the same headroom.
val StatusSuccessLight = Color(0xFF0E7547)
val StatusSuccessContainerLight = Color(0xFFC8EFDC)
val StatusWarningLight = Color(0xFF975900)
val StatusWarningContainerLight = Color(0xFFFFE6C2)
val StatusInfoLight = Color(0xFF1667B3)
val StatusInfoContainerLight = Color(0xFFD5E8FF)

// Dark theme: lighter, for the same reason on dark surfaces.
val StatusSuccessDark = Color(0xFF5FD9A3)
val StatusSuccessContainerDark = Color(0xFF0B3D2A)
val StatusWarningDark = Color(0xFFFFC46B)
val StatusWarningContainerDark = Color(0xFF4A2F00)
val StatusInfoDark = Color(0xFF8FC2FF)
val StatusInfoContainerDark = Color(0xFF0B3A63)

// --- Surfaces ---------------------------------------------------------------
val DarkBgMain = Color(0xFF0A1017)
val DarkSurfaceLow = Color(0xFF101A24)
val DarkSurface = Color(0xFF141F2B)
val DarkSurfaceContainer = Color(0xFF1A2734)
val DarkSurfaceContainerHigh = Color(0xFF21303F)
val DarkSurfaceContainerHighest = Color(0xFF2A3B4C)
// The two surface roles the app was leaving at their M3 defaults. Expressive
// components (sheets, menus, the tonal app-bar states) read `surfaceDim` and
// `surfaceBright` directly, and the Material defaults are derived from a
// purple-grey seed - so they sat a shade off this app's navy scale and read as
// a different palette wherever one appeared. Pinning them keeps the whole
// surface ladder on the one hue.
val DarkSurfaceDim = Color(0xFF0D151E)
val DarkSurfaceBright = Color(0xFF34485C)
val DarkBorder = Color(0xFF33465A)
val DarkTextPrimary = Color(0xFFE8EFF6)
val DarkTextSecondary = Color(0xFFA3B4C6)

val LightBgMain = Color(0xFFF3F6FB)
val LightSurfaceLow = Color(0xFFFAFCFF)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceContainer = Color(0xFFEDF2F9)
val LightSurfaceContainerHigh = Color(0xFFE4EBF5)
val LightSurfaceContainerHighest = Color(0xFFDCE5F2)
val LightSurfaceDim = Color(0xFFDDE4EF)
val LightSurfaceBright = Color(0xFFFFFFFF)
val LightBorder = Color(0xFFC3D0E0)
val LightTextPrimary = Color(0xFF0D1520)
val LightTextSecondary = Color(0xFF51637A)