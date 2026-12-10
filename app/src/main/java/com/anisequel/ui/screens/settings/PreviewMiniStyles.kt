package com.anisequel.ui.screens.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp

/**
 * The three type steps the minis draw with.
 *
 * Composed from the app's own steps and scaled down rather than written as bare sp
 * values, so a change to the type scale reaches the previews too - and so the mini's
 * text keeps its share of the frame instead of becoming 11sp captions in a 100dp
 * column.
 *
 * The reader's own font scale is divided out here. A mini is a picture of a page
 * inside a fixed-height frame: at 175% its 7sp captions and 9sp names would grow
 * into rows that no longer fit the diagram, and the shape the reader is choosing
 * would be the thing clipped. The labels, chips and descriptions around the frame
 * still follow the setting normally, so nothing that has to be *read* shrinks.
 */
@Composable
internal fun miniSp(base: Float) =
    (base / LocalDensity.current.fontScale.coerceAtLeast(0.5f)).sp

@Composable
internal fun miniTitleStyle() = MaterialTheme.typography.titleSmall.copy(
    fontSize = miniSp(11f),
    lineHeight = miniSp(13f)
)

@Composable
internal fun miniBodyStyle() = MaterialTheme.typography.labelSmall.copy(
    fontSize = miniSp(9f),
    lineHeight = miniSp(11f)
)

@Composable
internal fun miniCaptionStyle() = MaterialTheme.typography.labelSmall.copy(
    fontSize = miniSp(7f),
    lineHeight = miniSp(9f)
)