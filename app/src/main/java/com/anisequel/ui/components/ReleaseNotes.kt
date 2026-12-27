package com.anisequel.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.anisequel.data.update.ReleaseNote
import com.anisequel.data.update.ReleaseNoteTone
import com.anisequel.data.update.releaseNoteTone

/**
 * Release notes, drawn the same way wherever they appear.
 *
 * ## One renderer, two sources
 *
 * Settings > What's new reads the bundled `assets/changelog.json`; the update
 * prompt reads the `notes` field of the published manifest, which the release
 * workflow writes *from that same file*. They are the same sentences, and before
 * this composable they were two different screens: the card was a list of small
 * bulleted surfaces and the prompt was a single line and a link. Somebody deciding
 * whether to update was shown less than somebody reading the settings page after
 * updating - the wrong way round.
 *
 * ## Colour, without inventing categories
 *
 * Each note carries a tone inferred from its title (`releaseNoteTone`) and is drawn
 * as a card in that tone's M3 container, with a tone chip and matching code/emphasis
 * colour. This is the update's only at-a-glance answer to "what kind of release is
 * this": six paragraphs of `bodySmall` in a dialog all look identical, and a reader
 * who only cares about a crash fix should not have to read six titles to find it.
 * The categories are the app's own outcomes - New, Fix, Faster, Changed, Note -
 * rather than a taxonomy the changelog does not actually record.
 *
 * The card colour is a *container/content pair* from the current scheme, never a
 * raw hue: it keeps contrast in light and dark and under dynamic colour. The update
 * hero reads the first note's pair through [releaseToneColors], so the header and
 * the lede card are the same colour family instead of two hand-picked tints.
 *
 * ## Markup
 *
 * The changelog is written by hand and contains inline code (the `<escape>` tag
 * the bio parser strips) and, occasionally, `**emphasis**`. Those used to print
 * their backticks and asterisks literally in the one surface that explains a
 * release. They are rendered here: code in the theme's primary with a monospace
 * face, emphasis in the font's real Bold - not ExtraBold, which many imported
 * fonts do not have and Compose then synthesises.
 *
 * ## Scrolling belongs to the caller
 *
 * This draws the list at its natural height. The update prompt puts it in a
 * bounded scrolling box because a dialog cannot grow; Settings puts it in the
 * page's own scroll, because a second scrollable region inside a `LazyColumn`
 * makes the gesture ambiguous about which one it is moving.
 */
@Composable
fun ReleaseNotes(
    notes: List<ReleaseNote>,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        notes.forEachIndexed { index, note ->
            if (index > 0) {
                Spacer(modifier = Modifier.height(10.dp))
            }
            ReleaseNoteCard(note)
        }
    }
}

/**
 * The four roles one tone needs, as M3 colour-scheme pairs.
 *
 * [container]/[onContainer] are the card surface; [accent]/[onAccent] are the
 * small strong hit (the tone chip, the hero's icon tile and the tone dot). Both
 * pairs are scheme roles, so the colour survives a light/dark switch and a
 * dynamic-colour palette.
 */
internal data class ReleaseToneColors(
    val container: Color,
    val onContainer: Color,
    val accent: Color,
    val onAccent: Color
)

/**
 * The current scheme's colour pair for [tone].
 *
 * Shared by the note cards below and the update hero
 * (`ui/components/update/UpdatePromptParts.kt`), so the hero cannot drift to a
 * different tint than the entry it is summarising. NOTE uses the neutral
 * surface pair rather than a fourth accent: an unclassified entry has no
 * category to shout about.
 */
@Composable
internal fun releaseToneColors(tone: ReleaseNoteTone): ReleaseToneColors {
    val scheme = MaterialTheme.colorScheme
    return when (tone) {
        ReleaseNoteTone.NEW -> ReleaseToneColors(
            container = scheme.tertiaryContainer,
            onContainer = scheme.onTertiaryContainer,
            accent = scheme.tertiary,
            onAccent = scheme.onTertiary
        )
        ReleaseNoteTone.FIX -> ReleaseToneColors(
            container = scheme.primaryContainer,
            onContainer = scheme.onPrimaryContainer,
            accent = scheme.primary,
            onAccent = scheme.onPrimary
        )
        ReleaseNoteTone.IMPROVE -> ReleaseToneColors(
            container = scheme.secondaryContainer,
            onContainer = scheme.onSecondaryContainer,
            accent = scheme.secondary,
            onAccent = scheme.onSecondary
        )
        ReleaseNoteTone.CHANGE -> ReleaseToneColors(
            container = scheme.errorContainer,
            onContainer = scheme.onErrorContainer,
            accent = scheme.error,
            onAccent = scheme.onError
        )
        ReleaseNoteTone.NOTE -> ReleaseToneColors(
            container = scheme.surfaceContainerHighest,
            onContainer = scheme.onSurface,
            accent = scheme.onSurfaceVariant,
            onAccent = scheme.surface
        )
    }
}

/** The tone a release's hero should take: its first note's, or NEW when none. */
internal fun releaseNotesTone(notes: List<ReleaseNote>): ReleaseNoteTone =
    notes.firstOrNull()?.let { releaseNoteTone(it.title) } ?: ReleaseNoteTone.NEW

@Composable
private fun ReleaseNoteCard(note: ReleaseNote) {
    val tone = remember(note.title) { releaseNoteTone(note.title) }
    val palette = releaseToneColors(tone)
    val codeBackground = palette.accent.copy(alpha = 0.14f)

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = palette.container,
        contentColor = palette.onContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            // The dot stays a bullet, not an icon: at 8dp the colour is the
            // signal and a glyph would be a smudge. Its accent is the same hit
            // as the chip, which is what makes a six-note dialog scannable.
            Box(
                modifier = Modifier
                    .padding(top = 5.dp, end = 10.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = noteMarkup(note.title, palette.accent, codeBackground),
                        // The title is the only line a reader scanning six notes
                        // actually reads. SemiBold rendered as the body's own
                        // medium face under several of the imported fonts, which
                        // is why every heading in this dialog looked like a
                        // paragraph. Bold is a real face here, not ExtraBold.
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.onContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = palette.accent,
                        contentColor = palette.onAccent
                    ) {
                        Text(
                            text = tone.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                note.detail?.takeIf { it.isNotBlank() }?.let { detail ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = noteMarkup(detail, palette.accent, codeBackground),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onContainer.copy(alpha = 0.86f)
                    )
                }
            }
        }
    }
}

/**
 * `code` and `**emphasis**`, rendered; everything else stays literal.
 *
 * Deliberately small: this is release-note copy, not AniList markdown. Links,
 * images and spoilers would be a second parser for a surface that never has them.
 * An unmatched marker falls through as text, which is the honest failure - a
 * stray backtick should look like a typo, not swallow the rest of the sentence.
 */
@Composable
private fun noteMarkup(text: String, codeColor: Color, codeBackground: Color): AnnotatedString {
    return remember(text, codeColor, codeBackground) {
        buildAnnotatedString {
            var cursor = 0
            markupPattern.findAll(text).forEach { match ->
                append(text.substring(cursor, match.range.first))
                val token = match.value
                if (token.startsWith("`") && token.length > 2) {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            color = codeColor,
                            background = codeBackground
                        )
                    ) {
                        append(token.substring(1, token.length - 1))
                    }
                } else if (token.startsWith("**") && token.length > 4) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(token.substring(2, token.length - 2))
                    }
                } else {
                    append(token)
                }
                cursor = match.range.last + 1
            }
            append(text.substring(cursor))
        }
    }
}

private val markupPattern = Regex("(`[^`]+`|\\*\\*[^*]+\\*\\*)")
