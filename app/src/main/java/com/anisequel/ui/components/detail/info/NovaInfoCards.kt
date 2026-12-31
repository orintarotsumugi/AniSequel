package com.anisequel.ui.components.detail.info

/*
 * The countdown row inside `NovaStatsCard` is adapted from AniSync
 * (https://github.com/Marco-9456/AniSync) by Marco-9456 / Mohammed.Aldakhil,
 * specifically `NextEpisodeStrip` / `NextEpisodeCountdownText` in
 * `app/src/main/java/com/anisync/android/presentation/details/components/TrackingCard.kt`.
 * AniSync is licensed under the GNU General Public License Version 3 (GPLv3);
 * this file is distributed under those terms. Changes: redrawn in AniSequel's
 * Material 3 Expressive surface/badge style and merged back into the single
 * stats card under the comparison numbers (the separate strip was removed),
 * driven by the shared `rememberAiringLine` clock and
 * `AiringLine.adaptiveCountdown`, and labelled with the same episode detail the
 * details grid uses ("12 of 131") rather than an episode integer alone. See
 * `THIRD_PARTY_NOTICES.md`.
 */

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.airingCountdown
import com.anisequel.data.model.compactCount
import com.anisequel.data.model.isManga
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.progressCountLabel
import com.anisequel.data.model.watchFraction
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.ShimmerBox
import com.anisequel.ui.components.rememberShimmerPhase
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.WavyProgressBar
import com.anisequel.ui.components.expressive.bouncyPress
import java.util.Locale

/**
 * The three summary surfaces of the title page.
 *
 * They live together because they are the page's *summary*: the numbers, the
 * progress and the trailer are what a reader looks at before deciding whether to
 * read the synopsis or the cast. The section cards - synopsis, details,
 * categories, the rows - stay in their own files, so this one has no second copy
 * of them to drift from.
 */

/** One number in [NovaStatsCard], with the label the reference prints under it. */
internal data class NovaStat(
    val label: String,
    val value: String,
    /**
     * The share of a ring this number is, when it is one.
     *
     * Only the score has a whole to be a share of - 76 of 100 - which is what makes
     * it the one number on the strip that earns a ring rather than a plain figure.
     * Null for the rest, and the null is load-bearing: a ring drawn around
     * "58K popularity" at some made-up fraction would be a picture of a measurement
     * nobody took.
     */
    val fraction: Float? = null
)

/**
 * The strip's numbers, shared by the card and by the gate that reserves its slot.
 *
 * The gate used to test a hand-written list of fields while the card drew a
 * different list: an anime with episodes but no per-episode duration, or a manga
 * with volumes but no chapter count, made the gate say "empty" and the item was
 * never added, so the only length AniList supplied was invisible. Both now read
 * this one builder, which is the only way the two answers cannot drift.
 *
 * The fallbacks follow AniList's fields: `duration` is anime-only episode length,
 * `episodes` is the anime total; `chapters` and `volumes` are the two manga
 * totals. "When complete" is why a zero means unknown and is filtered here rather
 * than printed as a real zero.
 */
internal fun novaStatsFor(media: MediaNode): List<NovaStat> = buildList {
    media.averageScore?.takeIf { it > 0 }?.let { score ->
        add(
            NovaStat(
                label = "Score",
                value = String.format(Locale.US, "%.1f", score / 10f),
                fraction = (score / 100f).coerceIn(0f, 1f)
            )
        )
    }
    media.popularity?.takeIf { it > 0 }?.let { popularity ->
        add(NovaStat(label = "Popularity", value = compactCount(popularity)))
    }
    media.favourites?.takeIf { it > 0 }?.let { favourites ->
        add(NovaStat(label = "Favourites", value = compactCount(favourites)))
    }
    if (media.isManga) {
        val chapters = media.chapters?.takeIf { it > 0 }
        val volumes = media.volumes?.takeIf { it > 0 }
        when {
            chapters != null -> add(NovaStat(label = "Chapters", value = chapters.toString()))
            // A volumes-only manga would otherwise have no length at all in the
            // strip. Chapters are still the progress unit, so this is the total
            // the page can honestly show, labelled as volumes.
            volumes != null -> add(NovaStat(label = "Volumes", value = volumes.toString()))
        }
    } else {
        // One episode's length in the strip's own compact spelling: the
        // details card's "24 mins / ep" is too wide for a quarter-width
        // cell and ellipsizes under the value it is supposed to label.
        val duration = media.duration?.takeIf { it > 0 }
        val episodes = media.episodes?.takeIf { it > 0 }
        when {
            duration != null -> add(NovaStat(label = "Duration", value = "${duration}m"))
            // No per-episode length, but AniList does know the total. The
            // alternative was a strip with three numbers and an invisible
            // fourth fact.
            episodes != null -> add(NovaStat(label = "Episodes", value = episodes.toString()))
        }
    }
}

/**
 * The length label the placeholder shows, matching what [novaStatsFor] will draw.
 *
 * The placeholder used to hard-code "Chapters" for every manga and "Duration" for
 * every anime, so a volumes-only manga replaced its skeleton label with a
 * different word and the strip visibly changed shape as it landed.
 */
internal fun novaLengthLabel(media: MediaNode): String = when {
    media.isManga -> when {
        (media.chapters ?: 0) > 0 -> "Chapters"
        (media.volumes ?: 0) > 0 -> "Volumes"
        else -> "Chapters"
    }
    (media.duration ?: 0) > 0 -> "Duration"
    (media.episodes ?: 0) > 0 -> "Episodes"
    else -> "Duration"
}

/**
 * The four-up number strip under the hero.
 *
 * The reference client's single most useful block, and the reason the Nova page
 * does not scatter these facts through the details grid: score, popularity,
 * favourites and length are the four numbers a reader compares between titles, and
 * a row that puts them side by side is a comparison rather than a paragraph.
 *
 * The values are deliberately *not* the details card's rows. That card prints what
 * production knows - source, season, country, dates - and printing "Popularity"
 * there as well would make one fact appear twice on the same scroll under two
 * headings, which is the duplication the details card's own KDoc argues against.
 * This card owns the four numbers; the details card owns the rest.
 *
 * The live next-episode countdown sits under the four numbers in this same
 * card, separated by a seam: it is the page's most perishable fact, and keeping
 * it in the stats surface means the reader sees the score, length and airing
 * together instead of reading a separate card for one sentence. It is driven by
 * the page's single `rememberAiringLine` clock, and the details grid is told to
 * skip its own airing row so the countdown never appears twice.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun NovaStatsCard(
    media: MediaNode,
    modifier: Modifier = Modifier,
    /**
     * Whether the detail response is still in flight.
     *
     * The list keeps this card's slot while it is loading (see `novaPageItems`),
     * so an empty strip here is *reserved*, not absent: drawing nothing would leave
     * a bare `primaryContainer` rectangle, and returning early would collapse the
     * item and make every card below jump up. The placeholders are the four labels
     * the strip is about to carry, with the numbers still shimmering.
     */
    isLoading: Boolean = false,
    /**
     * How long the viewer has spent on this title, already formatted, or null.
     *
     * A slot rather than a fifth statistic: the strip is a row of four numbers a
     * reader compares between titles, and a time-watched value is a sentence
     * derived from the progress below it. It is drawn under the strip in the same
     * card so the estimator sits with the facts it multiplies - progress and
     * runtime - rather than in a card of its own. Null draws nothing at all, so a
     * title with no runtime, no progress or a manga keeps the strip exactly as it
     * was.
     */
    estimatedWatchTime: String? = null,
    /**
     * How long the whole series would take, or null when it has no known length.
     *
     * The denominator the progress bar needs. It is the *series* estimate - the
     * announced episode count times the runtime - and not the watched time, so a
     * completed title reads full instead of the bar always ending at 100% by
     * construction.
     */
    estimatedTotalWatchTime: String? = null,
    /**
     * The watched share of the announced episode count, 0..1, or null.
     *
     * Null removes the bar rather than drawing an empty one: a series whose
     * episode total AniList has not announced has no denominator, which is the
     * same reason the quick editor refuses to print "7 / 0".
     */
    watchTimeFraction: Float? = null
) {
    // `namespaceKey`, not the raw `type`: an anime summary arrives with a null
    // type and the detail fills in "ANIME", and those are the same namespace, so
    // the fill no longer closes this drawer or replays the cells' entrance. A
    // manga summary that genuinely arrives typeless still flips its namespace
    // when the detail says MANGA; that one reset is unavoidable because nothing
    // in the summary says which medium it is.
    var selectedStat by remember(media.namespaceKey) { mutableStateOf<String?>(null) }
    // The shared full-height state, not a hand-built one. This sheet used to be
    // measured with `PartiallyExpanded` enabled as well, so the statistics drawer
    // could settle half-open on a tall distribution list - the top of the drawer
    // cut off mid-row with nothing to drag but the scrim. Every other sheet in the
    // app opens to one stop; this one is no longer the exception.
    val sheetState = rememberFullHeightSheetState()
    val stats = remember(media) { novaStatsFor(media) }
    // Only anime carry `nextAiringEpisode`. The countdown is drawn here for any
    // anime with an airing, independent of the progress card (which needs an
    // announced episode total) and of tracking, and the details grid is told to
    // skip its own row so there is still exactly one clock per page.
    val airing = if (media.isManga) null else rememberAiringLine(media)
    // Loading and *empty*: a summary node that already carries some numbers keeps
    // them on screen while the rest arrives, rather than replacing live data with
    // shimmer it already has.
    val hasWatchTime = estimatedWatchTime != null
    val placeholder = isLoading && stats.isEmpty() && airing == null && !hasWatchTime
    if (stats.isEmpty() && airing == null && !placeholder && !hasWatchTime) return

    Surface(
        shape = MaterialTheme.shapes.large,
        // The four numbers are the page's first summary, so they get the
        // primary container instead of the shared neutral surface. The page's
        // scheme is derived from the artwork, which means this is the cover's
        // hue at a readable tone rather than the one blue every card used to be.
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.76f),
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("nova_info_stats_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Crossfade(
                targetState = placeholder,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "nova_stats_content"
            ) { loading ->
                if (loading) {
                    NovaStatsPlaceholder(media = media)
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        stats.forEach { stat ->
                            NovaStatCell(
                                stat = stat,
                                entranceKey = media.namespaceKey,
                                onClick = { selectedStat = stat.label }
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = airing != null,
                enter = fadeIn(animationSpec = ExpressiveMotion.FastEffects) +
                    expandVertically(animationSpec = ExpressiveMotion.FastSpatialSize),
                exit = fadeOut(animationSpec = ExpressiveMotion.FastEffects) +
                    shrinkVertically(animationSpec = ExpressiveMotion.FastSpatialSize)
            ) {
                val currentAiring = airing ?: return@AnimatedVisibility
                val episodeLabel =
                    currentAiring.episodeDetail?.let { "Episode $it" } ?: "Next episode"
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // A divider rather than a second card: the countdown belongs to
                    // the stats surface, and a seam inside one surface is a weaker
                    // boundary than a second card around a single sentence.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f)
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("nova_info_countdown"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(ExpressiveShapes.full)
                                    .background(
                                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = AppVectorIcons.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = episodeLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                    alpha = 0.74f
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Airs in",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                    alpha = 0.74f
                                )
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = currentAiring.adaptiveCountdown,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        // The wave is the wait itself: full when the episode lands,
                        // empty when the previous release is the last thing that
                        // aired. When AniList supplies no interval it stays an
                        // unfilled wavy track instead of guessing a cadence.
                        WavyProgressBar(
                            progress = { (currentAiring.progress ?: 0f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                            color = MaterialTheme.colorScheme.tertiary,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f)
                        )
                    }
                }
            }

            if (estimatedWatchTime != null) {
                // The same seam the stats row uses, because this is a second line
                // under the same strip rather than a new section of the card.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f)
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("nova_info_watch_time"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = AppVectorIcons.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Estimated time watched",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center
                        )
                    }
                    Text(
                        text = estimatedWatchTime,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center
                    )
                    // The bar is the episode share, and the caption under it is the
                    // same share in time. Both are drawn only when AniList has
                    // announced an episode total: an empty bar over "0 / 0" would
                    // be the quick editor's old lie in a different shape.
                    if (watchTimeFraction != null && estimatedTotalWatchTime != null) {
                        WavyProgressBar(
                            progress = { watchTimeFraction.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                            color = MaterialTheme.colorScheme.tertiary,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f)
                        )
                        Text(
                            text = "$estimatedWatchTime of $estimatedTotalWatchTime",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }

    selectedStat?.let { label ->
        ModalBottomSheet(
            onDismissRequest = { selectedStat = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            NovaStatDetails(media = media, selectedLabel = label)
        }
    }
}

/**
 * The watched share as the page's own wave.
 *
 * Same [WavyProgressBar] used by the other progress surfaces, not a second drawing
 * of one: the wave is the app's progress mark, and two versions of it would be two
 * different answers to "how far in am I". The card around it is the new part - a
 * capsule-width surface with the count on the same line as the label, so the wave
 * is read *with* the number rather than under a card heading.
 */
@Composable
internal fun NovaProgressCard(
    media: MediaNode,
    modifier: Modifier = Modifier
) {
    val fraction = media.watchFraction() ?: return
    val count = media.progressCountLabel ?: return
    val isManga = media.isManga

    Surface(
        shape = MaterialTheme.shapes.large,
        // The second summary surface gets the secondary container, not another
        // copy of the stats card's tone. Holding the bar opens the style picker,
        // and this is also where the chosen style's own accent is read against a
        // surface chosen for it.
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.76f),
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("nova_info_progress_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isManga) "Reading Progress" else "Watching Progress",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.76f),
                    modifier = Modifier.weight(1f)
                )
                AnimatedContent(
                    targetState = count,
                    transitionSpec = {
                        fadeIn(animationSpec = ExpressiveMotion.FastEffects) togetherWith
                            fadeOut(animationSpec = ExpressiveMotion.FastEffects) using null
                    },
                    label = "nova_progress_count"
                ) { progressCount ->
                    Text(
                        text = progressCount,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            StyledProgressBar(
                progress = fraction,
                // namespaceKey, not type to id: a walk can cross the anime/manga
                // boundary where the same id belongs to two different titles.
                entranceKey = media.namespaceKey,
                height = 38.dp,
                progressColor = MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.3f)
            )
        }
    }
}

/** How tall the value slot is in every cell, ringed or not. */
private val STAT_VALUE_SLOT = 46.dp

/**
 * One number of the strip: its value over its label, tappable for the drawer.
 *
 * ## Why the value slot has a fixed height
 *
 * The score is drawn inside [NovaWavyRing] and the other three are plain figures, so
 * the cells have different natural heights. Left to themselves the labels would sit
 * at four different heights on the one row a reader scans across, which reads as
 * four unrelated numbers rather than as one strip. The slot is therefore reserved for
 * every cell - the ring fits it exactly, and a plain figure is centred in it - so the
 * four labels share a baseline whether or not their number carries a ring.
 */
@Composable
private fun RowScope.NovaStatCell(
    stat: NovaStat,
    entranceKey: Any?,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(MaterialTheme.shapes.small)
            .bouncyPress(pressedScale = 0.95f, interactionSource = interactionSource)
            .combinedClickable(
                interactionSource = interactionSource,
                role = Role.Button,
                onClickLabel = "Show ${stat.label} details",
                onClick = onClick,
                onLongClickLabel = "Show ${stat.label} details",
                onLongClick = onClick
            )
            .heightIn(min = 52.dp)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.height(STAT_VALUE_SLOT),
            contentAlignment = Alignment.Center
        ) {
            val fraction = stat.fraction
            if (fraction != null) {
                NovaWavyRing(
                    progress = fraction,
                    entranceKey = entranceKey,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.22f),
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(STAT_VALUE_SLOT)
                ) {
                    // `titleSmall` inside the ring rather than `titleLarge` beside
                    // it: three characters in a 46dp ring at titleLarge touch the
                    // stroke on both sides.
                    NovaStatValue(stat = stat, style = MaterialTheme.typography.titleSmall)
                }
            } else {
                NovaStatValue(stat = stat, style = MaterialTheme.typography.titleLarge)
            }
        }
        Text(
            text = stat.label,
            // `labelSmall`, not `labelMedium`: four columns on a 360dp phone
            // leave about 78dp each, and "Popularity" at labelMedium ellipsizes
            // into "Populari...".
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * The number itself, rolling to a new value rather than fading.
 *
 * A fade was the whole transition, and on this strip it read as a flicker: two
 * numbers of different widths cross-faded in place, so the row twitched sideways
 * while it changed. The slide is the one [com.anisequel.ui.components.expressive.AnimatedCounterText]
 * uses for the same job - up and out, in from below, on the shared offset token - so
 * the strip and the counters elsewhere in the app move the same way, and under
 * `INSTANT` they both simply become the new number.
 */
@Composable
private fun NovaStatValue(
    stat: NovaStat,
    style: TextStyle
) {
    AnimatedContent(
        targetState = stat.value,
        transitionSpec = {
            // No parentheses: `+` binds tighter than the `togetherWith` infix, and
            // grouping these two enter/exit pairs was only ever noise.
            slideInVertically(animationSpec = ExpressiveMotion.FastSpatialOffset) { it / 3 } +
                fadeIn(animationSpec = ExpressiveMotion.FastEffects) togetherWith
                slideOutVertically(animationSpec = ExpressiveMotion.FastSpatialOffset) { -it / 3 } +
                fadeOut(animationSpec = ExpressiveMotion.FastEffects) using null
        },
        label = "nova_stat_value_${stat.label}"
    ) { value ->
        Text(
            text = value,
            style = style,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * The four cells of [NovaStatsCard] while its numbers are still loading.
 *
 * One `rememberShimmerPhase` for the row, not one per box: the phase is the frame
 * clock, and four copies of it are four infinite transitions running behind one
 * card. The labels are real because they are already known - it is only the values
 * that are in flight - so the strip does not change shape when the numbers land.
 */
@Composable
private fun NovaStatsPlaceholder(media: MediaNode) {
    val labels = listOf("Score", "Popularity", "Favourites", novaLengthLabel(media))
    val phase = rememberShimmerPhase()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Top
    ) {
        labels.forEach { label ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier.height(STAT_VALUE_SLOT),
                    contentAlignment = Alignment.Center
                ) {
                    // The score's cell is a *measurement* that has not been taken
                    // yet, so it waits as the page's loading mark - the wavy ring,
                    // turning - rather than as a shimmer bar standing in for a
                    // number. The other three have no ring to fill, so they keep the
                    // shimmer, which is the strip saying "these are coming" instead
                    // of three spinners turning beside one.
                    if (label == "Score") {
                        NovaWavyRing(
                            progress = null,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                alpha = 0.22f
                            ),
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(STAT_VALUE_SLOT)
                        )
                    } else {
                        ShimmerBox(
                            modifier = Modifier
                                .width(46.dp)
                                .height(22.dp),
                            shape = MaterialTheme.shapes.extraSmall,
                            phase = phase
                        )
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Whether [NovaStatsCard] has anything to draw. Kept beside the card so the gate
 * and the content cannot disagree. */
internal fun novaHasStats(media: MediaNode): Boolean = novaStatsFor(media).isNotEmpty()

/** Whether [NovaStatsCard] has an aired-or-upcoming anime countdown to draw. */
internal fun novaHasAiring(media: MediaNode): Boolean =
    !media.isManga && media.airingCountdown() != null
