package com.anisequel.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.repository.JokePreferences
import com.anisequel.domain.jokes.DEFAULT_SPEAKER_NAME
import com.anisequel.domain.jokes.DEFAULT_STAMP
import com.anisequel.domain.jokes.JokeDwell
import com.anisequel.domain.jokes.JokeFrequency
import com.anisequel.domain.jokes.JokeMoment
import com.anisequel.domain.jokes.JokePosition
import com.anisequel.domain.jokes.JokeScope
import com.anisequel.domain.jokes.JokeSettings
import com.anisequel.domain.jokes.JokeTextEffect
import com.anisequel.domain.jokes.JokeTone
import com.anisequel.domain.jokes.MAX_SPEAKER_NAME_LENGTH
import com.anisequel.domain.jokes.MAX_STAMP_LENGTH
import com.anisequel.ui.components.AppJokes
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.JokeLineText
import com.anisequel.ui.components.JokePreviewBus
import com.anisequel.ui.components.JokeToastPill
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.format.counted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One part of the joke page.
 *
 * The page was seven cards in one scroll - the switch and the persona, the line
 * style and its sample, the pace, the placement, the topics, the moments, the
 * saved lines and a preview button at the bottom. A reader who wanted to slow her
 * down scrolled past four cards that had nothing to do with it, and the page's
 * subtitle ("personality, jokes, triggers and animations") had stopped describing
 * most of what was on it.
 *
 * The parts are the questions, and the shelf says which is which. Titles and
 * subtitles live here only, so the row and the part cannot drift apart.
 */
internal enum class JokeSection(
    override val title: String,
    override val subtitle: String,
    override val icon: ImageVector,
    override val testTag: String
) : SettingsShelfSection {
    PERSONA(
        title = "Ani-chan",
        subtitle = "The switch, golden lines, her name and her stamp",
        icon = AppVectorIcons.AnimeSparkle,
        testTag = "joke_row_persona"
    ),
    TEXT_EFFECT(
        title = "Line style",
        subtitle = "How the words arrive, with a sample to watch",
        icon = AppVectorIcons.TextBold,
        testTag = "joke_row_text"
    ),
    PACE(
        title = "Pace & dwell",
        subtitle = "How often a line comes, and how long it stays",
        icon = AppVectorIcons.Schedule,
        testTag = "joke_row_pace"
    ),
    PLACEMENT(
        title = "Where she appears",
        subtitle = "The edge she speaks from and the pages she visits",
        icon = AppVectorIcons.Tune,
        testTag = "joke_row_placement"
    ),
    MOMENTS(
        title = "When she appears",
        subtitle = "The moments that invite a line",
        icon = AppVectorIcons.Refresh,
        testTag = "joke_row_moments"
    ),
    TONES(
        title = "Topics",
        subtitle = "What she is allowed to talk about",
        icon = AppVectorIcons.Tag,
        testTag = "joke_row_tones"
    ),
    SAVED(
        title = "Saved lines",
        subtitle = "The jokes you kept, and where to hear them again",
        icon = AppVectorIcons.Star,
        testTag = "joke_row_saved"
    )
}

/**
 * The joke toast's control panel.
 *
 * The shelf answers the page's first question before anything is opened: what the
 * pill actually looks like with the reader's own name, stamp and line style. It is
 * the real toast drawn by the real composable, not a mock - a preview written
 * separately is an advert, and it is the kind of thing that is left behind when
 * the pill changes.
 *
 * The master switch and everything else stay separate: "Off but Chatty" is a real
 * state, and turning jokes back on restores the pace, dwell, tones and moments the
 * reader chose rather than silently resetting them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JokeSettingsTab(
    jokePreferences: JokePreferences,
    pageTitle: String,
    pageSubtitle: String,
    onClosePage: () -> Unit,
    modifier: Modifier = Modifier,
    /** A part a Settings search result asked for; consumed once. */
    initialSection: JokeSection? = null,
    onInitialSectionConsumed: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val settings by jokePreferences.settings.collectAsStateWithLifecycle(initialValue = JokeSettings())
    val favourites by jokePreferences.favourites.collectAsStateWithLifecycle(initialValue = emptySet())
    // Pool order, with lines this build no longer knows about at the end - see
    // `AppJokes.orderedFavourites` for why a saved line is never dropped.
    val saved = remember(favourites) { AppJokes.orderedFavourites(favourites) }

    SettingsShelf<JokeSection>(
        hubTitle = pageTitle,
        hubSubtitle = pageSubtitle,
        initialSection = initialSection,
        onInitialSectionConsumed = onInitialSectionConsumed,
        onClosePage = onClosePage,
        contentTag = "jokes_tab_content",
        modifier = modifier,
        hub = { onOpen ->
            SettingsScrollColumn {
                JokePillSample(settings = settings)
                PreviewAndReset(settings = settings, scope = scope, preferences = jokePreferences)

                SettingsShelfGroup(
                    label = "Her voice",
                    sections = listOf(JokeSection.PERSONA, JokeSection.TEXT_EFFECT),
                    onOpen = onOpen
                )
                SettingsShelfGroup(
                    label = "When she appears",
                    sections = listOf(
                        JokeSection.PACE,
                        JokeSection.PLACEMENT,
                        JokeSection.MOMENTS
                    ),
                    onOpen = onOpen
                )
                SettingsShelfGroup(
                    label = "What she says",
                    sections = listOf(JokeSection.TONES, JokeSection.SAVED),
                    onOpen = onOpen
                )

                Spacer(modifier = Modifier.height(24.dp))
            }
        },
        body = { section ->
            when (section) {
                JokeSection.PERSONA -> SettingsScrollColumn {
                    AniChanCard(
                        settings = settings,
                        onEnabledChange = { enabled ->
                            scope.launch {
                                jokePreferences.setEnabled(enabled)
                                // "Off but Chatty" is worth preserving, but an
                                // *enabled* stale Off would have nothing to schedule.
                                // Normal is the honest fallback when the switch comes
                                // back on.
                                if (enabled && settings.frequency == JokeFrequency.OFF) {
                                    jokePreferences.setFrequency(JokeFrequency.NORMAL)
                                }
                            }
                        },
                        onGoldenChange = { enabled ->
                            scope.launch { jokePreferences.setGoldenJokesEnabled(enabled) }
                        }
                    )
                    PersonaCard(settings = settings, scope = scope, preferences = jokePreferences)
                    Spacer(modifier = Modifier.height(24.dp))
                }
                JokeSection.TEXT_EFFECT -> SettingsScrollColumn {
                    TextEffectCard(settings = settings, scope = scope, preferences = jokePreferences)
                    Spacer(modifier = Modifier.height(24.dp))
                }
                JokeSection.PACE -> SettingsScrollColumn {
                    PaceCard(settings = settings, scope = scope, preferences = jokePreferences)
                    Spacer(modifier = Modifier.height(24.dp))
                }
                JokeSection.PLACEMENT -> SettingsScrollColumn {
                    PlacementCard(settings = settings, scope = scope, preferences = jokePreferences)
                    Spacer(modifier = Modifier.height(24.dp))
                }
                JokeSection.MOMENTS -> SettingsScrollColumn {
                    MomentsCard(settings = settings, scope = scope, preferences = jokePreferences)
                    Spacer(modifier = Modifier.height(24.dp))
                }
                JokeSection.TONES -> SettingsScrollColumn {
                    TonesCard(settings = settings, scope = scope, preferences = jokePreferences)
                    Spacer(modifier = Modifier.height(24.dp))
                }
                JokeSection.SAVED -> SettingsScrollColumn {
                    JokeFavouritesCard(
                        lines = saved,
                        onPreview = { line -> JokePreviewBus.requestPreview(line) },
                        onRemove = { line -> scope.launch { jokePreferences.toggleFavourite(line) } },
                        onClear = { scope.launch { jokePreferences.clearFavourites() } }
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    )
}

/**
 * The real toast, drawn where the reader is choosing how it looks.
 *
 * `visible = true` because this is not an arrival: it is the resting pill. It is
 * drawn non-interactive (`interactive = false` in [JokePillPreview]) - the point
 * of the sample is the name, the stamp, the edge and the line effect, and making
 * the heart work in a settings card would be a second copy of a control that
 * lives on the toast itself. The tag is on the wrapper so it cannot be mistaken
 * for the live pill.
 */
@Composable
private fun JokePillSample(settings: JokeSettings) {
    SectionCard(
        title = "The pill",
        icon = AppVectorIcons.AnimeSparkle,
        subtitle = "The real toast, with your name, stamp and line style"
    ) {
        JokePillPreview(settings = settings)
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "This is the toast itself rather than a drawing of it - the same " +
                "surface that appears over the app, on the edge you chose. Change the " +
                "name, stamp or line style and it updates here.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * The real toast pill, without the Settings card around it.
 *
 * First-run setup reuses this rather than drawing a stand-in, so the joke page shows
 * the exact surface the reader will meet over the app. The host owns the fallbacks
 * for a blank name or stamp; drawing the raw fields here would be the one place the
 * pill looks broken.
 */
@Composable
internal fun JokePillPreview(
    settings: JokeSettings,
    modifier: Modifier = Modifier
) {
    // Drawn from the tones the reader has switched on, and re-drawn when they
    // change: the sample is the pill, and a pill showing a line from a tone the
    // reader turned off is previewing a pool that cannot speak. Keyed on the
    // tone set for the same reason the live host redraws from it.
    val sampleLine = remember(settings.activeTones) {
        AppJokes.poolFor(settings.activeTones).firstOrNull()?.text
            ?: "A backlog is a load-bearing word."
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("joke_pill_sample"),
        contentAlignment = Alignment.Center
    ) {
        JokeToastPill(
            joke = sampleLine,
            // The sample line is an ordinary pool line, so it is drawn ordinary:
            // styling it golden just because the golden switch is on would show a
            // gold pill saying a line that will never arrive in gold.
            golden = false,
            visible = true,
            fromBottom = settings.position == JokePosition.BOTTOM,
            dwell = settings.dwell,
            speakerName = settings.displayName,
            stamp = settings.displayStamp,
            textEffect = settings.textEffect,
            compact = settings.compact,
            isFavourite = false,
            onToggleFavourite = {},
            onDismiss = {},
            modifier = Modifier.fillMaxWidth(),
            // A sample, not the toast: no tap, no ripple, no live region, and
            // its own tag so a UI check for the live `joke_toast` cannot find two
            // nodes while Settings is open over one.
            interactive = false,
            testTag = "joke_pill_sample_pill"
        )
    }
}

@Composable
private fun AniChanCard(
    settings: JokeSettings,
    onEnabledChange: (Boolean) -> Unit,
    onGoldenChange: (Boolean) -> Unit
) {
    SectionCard(
        title = "Ani-chan",
        icon = AppVectorIcons.AnimeSparkle,
        subtitle = "A line about anime, now and then"
    ) {
        SwitchRow(
            title = "Jokes on their own",
            subtitle = "A small pill about backlogs and recaps, never more than one at a time.",
            checked = settings.enabled,
            onCheckedChange = onEnabledChange,
            modifier = Modifier.testTag("jokes_switch")
        )
        Spacer(modifier = Modifier.height(10.dp))
        SwitchRow(
            title = "Golden jokes",
            subtitle = "Warning: intentionally harsh and may contain profanity. These lines are generated by the app, not statements from or affiliated with the app creator. About 1 in 1,000 lines.",
            checked = settings.goldenJokesEnabled,
            onCheckedChange = onGoldenChange,
            modifier = Modifier.testTag("golden_jokes_switch")
        )
    }
}

/**
 * The stamps offered beside the free field.
 *
 * Text glyphs on purpose, and the one place in the app that draws a symbol the
 * reader picked rather than a shipped vector: this is the pill's signature, not
 * chrome. Emoji are included because that is what "customise the star" means to
 * the person asking for it; the default stays the plain star.
 */
private val stampChoices = listOf(
    "\u2605", // ★
    "\u2606", // ☆
    "\u2726", // ✦
    "\u2727", // ✧
    "\u2665", // ♥
    "\u2620", // ☠
    "\u263E", // ☾
    "\u273F", // ✿
    "\u26A1", // ⚡
    "\uD83C\uDF80", // 🎀
    "\uD83D\uDC7B", // 👻
    "\uD83C\uDF5C", // 🍥
)

/**
 * How a line arrives, with a sample that plays it.
 *
 * The reveal effects are opt-in, so the card leads with "off by default" and then
 * hands the decision to a preview rather than to a description: a typewriter judged
 * by its name is a guess, and the sample uses the toast's own renderer at the same
 * cadence.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextEffectCard(
    settings: JokeSettings,
    scope: CoroutineScope,
    preferences: JokePreferences
) {
    // Keyed on the effect so switching the choice replays the sample in the new
    // style without a second tap; the counter is for replaying the same one.
    var replay by remember(settings.textEffect) { mutableIntStateOf(0) }

    SectionCard(
        title = "Line style",
        icon = AppVectorIcons.TextBold,
        subtitle = "How a joke arrives, and a sample to judge it by"
    ) {
        CollapsibleText(
            text = "Off by default. A reveal delays the sentence, so pair a writer " +
                "with a longer dwell; the sample uses the real speed and the same " +
                "time budget the toast has.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag("joke_text_effect_row")
        ) {
            JokeTextEffect.entries.forEach { effect ->
                SettingsChoiceChip(
                    label = effect.displayName,
                    selected = settings.textEffect == effect,
                    enabled = true,
                    onClick = {
                        if (effect != settings.textEffect) {
                            scope.launch { preferences.setTextEffect(effect) }
                        }
                    },
                    testTag = "joke_text_effect_${effect.storageValue}"
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .clickable { replay++ }
                .testTag("joke_text_preview")
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = "Tap to replay · ${settings.textEffect.displayName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                // A real line from the pool, drawn by the toast's own renderer at
                // its own cadence - a mock here would be a second implementation.
                // It used to carry an invented "pool" line, so the one preview whose
                // job is to show the real cadence was the one line the app never
                // speaks. Drawn from the active tones for the hub sample's reason,
                // and guarded the same way - this copy's unguarded `.first()` was
                // the one sample that would throw on an empty pool.
                key(replay, settings.activeTones) {
                    JokeLineText(
                        line = AppJokes.poolFor(settings.activeTones).firstOrNull()?.text
                            ?: "A backlog is a load-bearing word.",
                        effect = settings.textEffect,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = settings.textEffect.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Who the pill says it is, the stamp beside the name, and how much the pill shows.
 *
 * The toast used to hard-code "Ani-chan" and a fixed sparkle. Both are the app's
 * voice rather than a law - the line arrives on the reader's own phone - so they
 * are editable here. These fields stay editable while the master switch is off,
 * like the preview button and the controls the preview draws with (edge, dwell,
 * tones, line style): a reader auditioning the pill should not have to enable a
 * feature they are still deciding about. The scheduling controls - pace, scope,
 * moments, the arrival tick - stay gated on the switch instead, because they
 * change when a line arrives rather than what the preview would look like.
 * Writes are debounced, and compared after trimming, so typing a trailing space
 * does not fight the stored value.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonaCard(
    settings: JokeSettings,
    scope: CoroutineScope,
    preferences: JokePreferences
) {
    var name by remember(settings.speakerName) { mutableStateOf(settings.speakerName) }
    var stamp by remember(settings.stamp) { mutableStateOf(settings.stamp) }

    LaunchedEffect(name) {
        // Trimmed on the way *out* as well as on the way in. Comparing trimmed but
        // writing raw meant a stray trailing space was stored, and the stored value
        // is what the pill draws and what the stamp chips compare against: after one
        // extra space at the end, no chip in the row below was selected any more even
        // though the reader had tapped one, and the pill drew the padding.
        val trimmed = name.trim()
        if (trimmed == settings.speakerName.trim()) return@LaunchedEffect
        delay(450)
        preferences.setSpeakerName(trimmed)
    }
    LaunchedEffect(stamp) {
        val trimmed = stamp.trim()
        if (trimmed == settings.stamp.trim()) return@LaunchedEffect
        delay(450)
        preferences.setStamp(trimmed)
    }

    SectionCard(
        title = "Name, stamp and size",
        icon = AppVectorIcons.EditEntry,
        subtitle = "Who the pill speaks as, and how much of it shows"
    ) {
        OutlinedTextField(
            value = name,
            // Clamped, not rejected. `if (next.length <= MAX) name = next` threw the
            // whole paste away, so pasting a name two characters too long left the
            // field exactly as it was and read as a field that does not accept
            // input; the first 24 characters are what the reader meant.
            onValueChange = { next -> name = next.take(MAX_SPEAKER_NAME_LENGTH) },
            label = { Text("Name") },
            placeholder = { Text(DEFAULT_SPEAKER_NAME) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("joke_speaker_name")
        )
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "The stamp",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag("joke_stamp_row")
        ) {
            stampChoices.forEach { choice ->
                SettingsChoiceChip(
                    label = choice,
                    selected = settings.stamp == choice,
                    enabled = true,
                    onClick = {
                        stamp = choice
                        scope.launch { preferences.setStamp(choice) }
                    },
                    testTag = "joke_stamp_$choice"
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = stamp,
            onValueChange = { next -> stamp = next.take(MAX_STAMP_LENGTH) },
            label = { Text("Or type your own") },
            placeholder = { Text(DEFAULT_STAMP) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("joke_stamp_custom")
        )
        Spacer(modifier = Modifier.height(6.dp))
        CollapsibleText(
            text = "The name and stamp are yours: they are stored on this device " +
                "and appear on every line. Preview a joke to see them.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        SwitchRow(
            title = "Compact pill",
            subtitle = "The line and the heart only - no speaker line, no caption.",
            checked = settings.compact,
            onCheckedChange = { compact ->
                scope.launch { preferences.setCompact(compact) }
            },
            modifier = Modifier.testTag("joke_compact_switch")
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaceCard(
    settings: JokeSettings,
    scope: CoroutineScope,
    preferences: JokePreferences
) {
    SectionCard(
        title = "Pace and dwell",
        icon = AppVectorIcons.Schedule,
        subtitle = "How often she speaks, and how long a line stays"
    ) {
        CollapsibleText(
            text = "The first line arrives sooner than the rest, so a session is not " +
                "over before the feature appears. After that, Calm waits 10 to 22 " +
                "minutes between lines, Normal 4 to 15, and Chatty 1.5 to 3.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(14.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.testTag("joke_frequency_row")
        ) {
            JokeFrequency.entries
                .filter { it != JokeFrequency.OFF }
                .forEach { frequency ->
                    SettingsChoiceChip(
                        label = frequency.displayName,
                        selected = settings.frequency == frequency,
                        // Auditionable while the master switch is off, like the
                        // dwell below: choosing a pace is part of deciding
                        // whether to turn jokes on, and a disabled chip is a
                        // decision the preview cannot rehearse. The switch in
                        // Persona still gates whether any wait is scheduled.
                        enabled = true,
                        onClick = { scope.launch { preferences.setFrequency(frequency) } },
                        testTag = "joke_frequency_${frequency.storageValue}"
                    )
                }
        }

        Spacer(modifier = Modifier.height(18.dp))
        SettingsFieldLabel(text = "Time on screen")
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.testTag("joke_dwell_row")
        ) {
            JokeDwell.entries.forEach { dwell ->
                SettingsChoiceChip(
                    label = dwell.displayName,
                    selected = settings.dwell == dwell,
                    // Editable while off for the preview's sake: the preview
                    // button promises the dwell above applies even with jokes
                    // off, which is a promise a disabled chip makes unkept -
                    // the reader could not change the thing being promised.
                    enabled = true,
                    onClick = { scope.launch { preferences.setDwell(dwell) } },
                    testTag = "joke_dwell_${dwell.storageValue}"
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        CollapsibleText(
            text = "Quick stays 3 seconds, Standard 5, Relaxed 8 and Long 12. Until " +
                "tapped waits for you instead, which suits the longest lines.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlacementCard(
    settings: JokeSettings,
    scope: CoroutineScope,
    preferences: JokePreferences
) {
    SectionCard(
        title = "Where she appears",
        icon = AppVectorIcons.Tune,
        subtitle = "The edge of the screen, the pages, and the arrival tick"
    ) {
        SettingsFieldLabel(text = "Edge of the screen")
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.testTag("joke_position_row")
        ) {
            JokePosition.entries.forEach { position ->
                SettingsChoiceChip(
                    label = position.displayName,
                    selected = settings.position == position,
                    // Deliberately no `enabled = settings.enabled`: for the reason
                    // this page's persona card records, the pill above is drawn at
                    // this edge, so the edge is part of auditioning her rather than
                    // part of turning her on. It was the one control that could change
                    // the sample and could not be touched while she was off.
                    onClick = { scope.launch { preferences.setPosition(position) } },
                    testTag = "joke_position_${position.storageValue}"
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        SettingsFieldLabel(text = "Pages")
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.testTag("joke_scope_row")
        ) {
            JokeScope.entries.forEach { jokeScope ->
                SettingsChoiceChip(
                    label = jokeScope.displayName,
                    selected = settings.scope == jokeScope,
                    enabled = settings.enabled,
                    onClick = { scope.launch { preferences.setScope(jokeScope) } },
                    testTag = "joke_scope_${jokeScope.storageValue}"
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        CollapsibleText(
            text = "Main pages keeps jokes over Home, Library and Profile. Everywhere " +
                "also allows them over pages you open from there, such as Settings, the " +
                "tier list and a title. The sign-in screen stays quiet either way.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))
        SwitchRow(
            title = "Arrival tick",
            subtitle = "One light vibration when a line appears. Off means a silent pill.",
            checked = settings.haptics,
            onCheckedChange = { enabled -> scope.launch { preferences.setHaptics(enabled) } },
            enabled = settings.enabled,
            modifier = Modifier.testTag("joke_haptics_switch")
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TonesCard(
    settings: JokeSettings,
    scope: CoroutineScope,
    preferences: JokePreferences
) {
    val active = settings.activeTones
    val lineCount = AppJokes.countFor(active)

    SectionCard(
        title = "What she talks about",
        icon = AppVectorIcons.Tag,
        subtitle = "Switch off the kinds of line you would rather not read"
    ) {
        // Mixed is a preset, not a sixth tone: it is every tone switched on at
        // once, so it cannot open a separate pool that drifts from these five.
        // It is shown selected and disabled while it applies for the same reason
        // the last tone's switch is - the reader cannot unselect the entire pool.
        SettingsFieldLabel(text = "Quick pick")
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.testTag("joke_tone_preset_row")
        ) {
            SettingsChoiceChip(
                label = "Mixed",
                selected = settings.isMixed,
                // Editable while off, like the tone switches below: the preview
                // draws from these tones, so gating them on the master switch
                // would make the preview describe a pool the reader cannot
                // rehearse changing.
                enabled = !settings.isMixed,
                onClick = {
                    scope.launch { preferences.setTones(JokeTone.entries.toSet()) }
                },
                testTag = "joke_tone_mixed"
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        CollapsibleText(
            text = "Mixed turns every kind back on at once, so the bag holds the " +
                "whole pool. Switch one off below to narrow it down again.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Spaced like every other stack of switch rows. Without the gap a checked
        // row's rounded wash touched the next one, so two switched-on tones read as
        // one tall slab rather than two rows.
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            JokeTone.entries.forEach { tone ->
                val on = tone in active
                SwitchRow(
                    title = tone.displayName,
                    subtitle = tone.subtitle,
                    checked = on,
                    onCheckedChange = { scope.launch { preferences.toggleTone(tone) } },
                    // The last tone on cannot be switched off: an empty pool would
                    // make the toast disappear with no explanation. The repository
                    // refuses the same write, because a UI flag is not a guarantee.
                    // That guard is the only gate: while the master switch is off
                    // the tones stay editable so the preview button previews the
                    // pool the reader is choosing, not the one they had.
                    enabled = !(on && active.size == 1),
                    modifier = Modifier.testTag("joke_tone_${tone.storageValue}")
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        CollapsibleText(
            text = "Drawing from ${counted(lineCount, "line")} across ${active.size} of " +
                "${JokeTone.entries.size} tones" +
                (if (settings.isMixed) ", mixed." else ".") +
                " At least one tone stays on.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MomentsCard(
    settings: JokeSettings,
    scope: CoroutineScope,
    preferences: JokePreferences
) {
    SectionCard(
        title = "When she appears",
        icon = AppVectorIcons.Refresh,
        subtitle = "The timer is the baseline. These are extra invitations"
    ) {
        // Same gap as the tones above, for the same merged-wash reason.
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            JokeMoment.entries.forEach { moment ->
                SwitchRow(
                    title = moment.displayName,
                    subtitle = moment.subtitle,
                    checked = moment in settings.moments,
                    onCheckedChange = { scope.launch { preferences.toggleMoment(moment) } },
                    enabled = settings.enabled,
                    modifier = Modifier.testTag("joke_moment_${moment.storageValue}")
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        CollapsibleText(
            text = "Each moment still waits for a quiet gap after the last line, so a " +
                "busy tab is not a drum roll. Nothing appears over the sign-in screen.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PreviewAndReset(
    settings: JokeSettings,
    scope: CoroutineScope,
    preferences: JokePreferences
) {
    SettingsButton(
        text = "Preview a joke",
        onClick = { JokePreviewBus.requestPreview() },
        icon = AppVectorIcons.AnimeSparkle,
        variant = SettingsButtonVariant.Tonal,
        fillWidth = true,
        testTag = "joke_preview_button"
    )
    Text(
        text = "The preview uses the edge, dwell and tones above, even while jokes are off.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp)
    )

    // Same entry as the Theme and Library reset rows: the pair appears with a
    // spring expansion instead of shoving the page's footer down on one frame.
    AnimatedVisibility(
        visible = settings != JokeSettings(),
        enter = fadeIn(animationSpec = ExpressiveMotion.FastEffects) +
            expandVertically(animationSpec = ExpressiveMotion.FastSpatialSize),
        exit = fadeOut(animationSpec = ExpressiveMotion.FastEffects) +
            shrinkVertically(animationSpec = ExpressiveMotion.FastSpatialSize)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SettingsButton(
                text = "Reset joke settings",
                onClick = { scope.launch { preferences.reset() } },
                icon = AppVectorIcons.Restore,
                variant = SettingsButtonVariant.Outlined,
                fillWidth = true,
                testTag = "reset_jokes_button"
            )
            Text(
                text = "Saved lines are kept: they are yours, not a setting.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }

    Spacer(modifier = Modifier.height(24.dp))
}
