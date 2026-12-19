package com.anisequel.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.CoverCacheCeiling
import com.anisequel.data.storage.AppStorageManager
import com.anisequel.domain.seasonal.SeasonalFrameRate
import com.anisequel.domain.seasonal.SeasonalQuality
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.WavyProgressBar
import com.anisequel.ui.components.seasonal.SeasonalScreen
import kotlin.math.roundToInt

/**
 * The settings page's choice pills, and the card that manages the phone.
 *
 * Split out of [SeasonalSettingsTab] because the file was over the ceiling and the
 * two halves change for different reasons: the page assembles previews and sliders
 * around the current settings, while this is the control vocabulary the page draws
 * with and the one card that reads the *device* rather than the preference file.
 *
 * ## Why the device facts are on a page of their own
 *
 * They used to sit at the bottom of the Seasonal effects page, because the sky was
 * the first heavy thing in the app that needed a refresh rate and a cache ceiling -
 * and that left the rest of the device's controls scattered by accident: full screen
 * on Appearance, the app lock on the account page, quick-add gestures on Library.
 * The four now share [DeviceManagerTab], which is the page a reader reaches for when
 * the question is about the phone rather than about a feature.
 */

/**
 * The frame-rate ceiling, and what this phone says about itself.
 *
 * ## Why the pills appear and disappear
 *
 * A 60 Hz panel cannot run the sky at 120 - the pacing helper clamps the choice to
 * what the screen reports, so the pill would be a control with exactly one effect:
 * none. The list comes from `availableSeasonalFrameRates`, and a rate the panel has
 * never had is not drawn. The reader who unlocks 120 Hz in the system settings comes
 * back to find the pill expanded into place, because the page re-reads the screen on
 * resume - a value cached at first composition would keep it hidden until restart.
 *
 * A choice that has *become* unavailable stays drawn and still selected. The system
 * setting can come back, and a selected option that has gone silent reads as the app
 * forgetting what was picked rather than as a phone currently running slower.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DeviceCard(
    rate: SeasonalFrameRate,
    offered: List<SeasonalFrameRate>,
    resolvedHz: Int,
    screen: SeasonalScreen,
    tierName: String,
    ceiling: CoverCacheCeiling,
    usedBytes: Long,
    onRateChange: (SeasonalFrameRate) -> Unit,
    onCeilingChange: (CoverCacheCeiling) -> Unit,
    onClearCache: () -> Unit
) {
    SectionCard(
        title = "Device management",
        icon = AppVectorIcons.Refresh,
        subtitle = "What this phone reports, and how hard the app may work on it"
    ) {
        Text(
            text = "Frame rate",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = screenReport(screen, resolvedHz, tierName),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag("seasonal_frame_rate_row")
        ) {
            // Enum order, so the row runs Auto - 60 - 120 - 144 and does not
            // reshuffle itself when the panel changes rate under the reader.
            SeasonalFrameRate.entries.forEach { option ->
                AnimatedVisibility(
                    visible = option in offered || option == rate,
                    enter = fadeIn(ExpressiveMotion.FastEffects) +
                        expandHorizontally(
                            animationSpec = ExpressiveMotion.FastSpatialSize,
                            expandFrom = Alignment.Start
                        ) +
                        scaleIn(
                            animationSpec = ExpressiveMotion.BouncySpatial,
                            initialScale = 0.82f
                        ),
                    exit = fadeOut(ExpressiveMotion.FastEffects) +
                        shrinkHorizontally(
                            animationSpec = ExpressiveMotion.FastSpatialSize,
                            shrinkTowards = Alignment.Start
                        ) +
                        scaleOut(
                            animationSpec = ExpressiveMotion.FastSpatial,
                            targetScale = 0.82f
                        )
                ) {
                    SettingsChoiceChip(
                        label = option.displayName,
                        selected = option == rate,
                        onClick = { onRateChange(option) },
                        testTag = "seasonal_frame_rate_${option.storageValue}"
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = rate.blurb,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Cover cache",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag("device_cache_row")
        ) {
            CoverCacheCeiling.entries.forEach { option ->
                SettingsChoiceChip(
                    label = option.displayName,
                    selected = option == ceiling,
                    onClick = { onCeilingChange(option) },
                    testTag = "device_cache_${option.storageValue}"
                )
            }
        }
        // The byte count and the note travel with the rung that produced them, so a
        // tap on 1 GB animates the line under it instead of replacing it.
        Column(modifier = Modifier.animateContentSize(ExpressiveMotion.FastSpatialSize)) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = cacheReport(ceiling, usedBytes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            val cacheFraction = if (ceiling.bytes <= 0L) 0f
            else (usedBytes.toFloat() / ceiling.bytes.toFloat()).coerceIn(0f, 1f)
            val animatedCacheFraction: State<Float> = animateFloatAsState(
                targetValue = cacheFraction,
                animationSpec = ExpressiveMotion.FastSpatial,
                label = "device_cache_fraction"
            )
            WavyProgressBar(
                progress = { animatedCacheFraction.value },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("device_cache_progress"),
                color = if (cacheFraction >= 0.999f) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
            Spacer(modifier = Modifier.height(4.dp))
            CollapsibleText(
                text = "Coil fixes a disk cache's ceiling when it builds the loader, so a " +
                    "new ceiling takes hold the next time the app opens. Clearing empties " +
                    "what is on disk now.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SettingsButton(
                text = "Clear cover cache",
                variant = SettingsButtonVariant.Text,
                onClick = onClearCache,
                modifier = Modifier.testTag("device_cache_clear")
            )
        }
    }
}

/** "412 KB used of 256 MB" - uses the shared formatter so tiny caches never read "0 MB". */
private fun cacheReport(ceiling: CoverCacheCeiling, usedBytes: Long): String {
    val used = AppStorageManager.formatBytes(usedBytes.coerceAtLeast(0L))
    val allowed = AppStorageManager.formatBytes(ceiling.bytes)
    return "$used used of the $allowed you allow is saved on this device."
}

/**
 * What the page says about the phone it is running on.
 *
 * Rates are rounded to whole numbers because the panel reports 119.88 and 59.94 and
 * nobody reads those as two different things. The supported list is rounded and
 * de-duplicated for the same reason: a phone offering 59.94/119.88/120.01 is one
 * 60 and one 120 screen.
 */
private fun screenReport(screen: SeasonalScreen, resolvedHz: Int, tierName: String): String {
    val rates = (screen.supportedHz + listOf(screen.currentHz))
        .filter { it > 0f }
        .map { it.roundToInt() }
        .distinct()
        .sorted()
    return buildString {
        append(
            if (screen.currentHz > 0f) "This screen runs at ${screen.currentHz.roundToInt()} Hz"
            else "This screen reports no rate"
        )
        if (rates.isNotEmpty()) append(", and can be set to ${rates.joinToString(", ")} Hz")
        append(". The sky is stepping at $resolvedHz Hz with the $tierName quality budget.")
    }
}

/**
 * One seasonal quality, as the app's one pill.
 *
 * It used to be `SeasonalPill`: a fifth hand-rolled selected/unselected capsule,
 * 14/9 padding where the Jokes page used 18/11, and its own settle scale. See
 * [SettingsChoiceChip] for why that is one composable now - a settings page is a
 * page of chips, and they have to be the same chip.
 */
@Composable
internal fun SeasonalQualityChip(
    quality: SeasonalQuality,
    selected: Boolean,
    onClick: () -> Unit
) {
    SettingsChoiceChip(
        label = quality.displayName,
        selected = selected,
        onClick = onClick,
        testTag = "seasonal_quality_${quality.storageValue}"
    )
}
