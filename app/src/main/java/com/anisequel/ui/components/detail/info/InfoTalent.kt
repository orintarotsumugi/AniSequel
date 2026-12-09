package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.data.model.MediaCharacterEdge
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRelationEdge
import com.anisequel.data.model.MediaStaffEdge
import com.anisequel.data.model.characterList
import com.anisequel.data.model.compactCount
import com.anisequel.data.model.displayName
import com.anisequel.data.model.isManga
import com.anisequel.data.model.metaLabel
import com.anisequel.data.model.posterColor
import com.anisequel.data.model.posterUrl
import com.anisequel.data.model.relatedMedia
import com.anisequel.data.model.roleLabel
import com.anisequel.data.model.staffList
import com.anisequel.data.model.typeLabelFor
import com.anisequel.data.network.missingThingJoke
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.JokePreviewBus
import com.anisequel.ui.components.cards.ScoreBadge
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.cards.toCoverColorOrNull
import com.anisequel.ui.components.detail.SectionHeading
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress

/**
 * The cast and crew sections: the rows behind every tap that opens a person.
 *
 * Character and actor side by side is the whole point of the cast row - a cast list
 * without the actor is a list of names the reader can get from the synopsis, and the
 * pairing is what AniList's own data is organised around. Only the Japanese cast is
 * asked for: it is the one AniList has for essentially every title, and a second
 * language would double the row for a fact most viewers are not reading it for.
 *
 * [onOpenCharacter] and [onOpenStaff] are **nullable** rather than defaulting to a
 * no-op lambda, and the distinction matters. A `(Int) -> Unit = { _, _ -> }` default
 * is a lie the card cannot detect: it would draw a tappable card on a screen whose
 * host never wired a store, and the tap would do nothing — which is precisely the
 * failure these rows had before, reintroduced. Null means "this host cannot open a
 * profile", and the card draws a caption instead.
 */
@Composable
fun InfoCharactersSection(
    media: MediaNode,
    onOpenCharacter: ((Int) -> Unit)? = null,
    /**
     * Opens the voice actor's own page from the card's actor line. Null draws
     * the actor as a caption, the same rule as [onOpenCharacter]: the actor's
     * face used to sit inside a card that opened the *character*, so tapping
     * the person actually being asked about opened somebody else's page.
     */
    onOpenVoiceActor: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cast = media.characterList
    if (cast.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeading(
            title = "Characters & Voice Actors",
            icon = AppVectorIcons.FavouriteCharacters,
            modifier = Modifier.padding(horizontal = PAGE_INSET)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = PAGE_INSET),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // The id is the card's identity, but it is not guaranteed unique in
            // the payload: a character can be credited twice (two voice tracks,
            // one role), and a repeated `LazyRow` key is a hard
            // `IllegalArgumentException` - the app closed while the title page was
            // opening. The position only disambiguates; it changes nothing drawn.
            itemsIndexed(
                items = cast,
                key = { index, edge -> "cast_${edge.node?.id ?: "row"}#$index" },
                // Every card in the row is the same composable at the same size,
                // so a slot scrolled out of reach can be reused for the one
                // arriving instead of being disposed and rebuilt - a cast row is
                // routinely fifty entries long.
                contentType = { _, _ -> "cast_card" }
            ) { _, edge ->
                CharacterCard(edge = edge, onOpen = onOpenCharacter, onOpenActor = onOpenVoiceActor)
            }
        }
    }
}

@Composable
/**
 * One cast row: the character's art and name beside the actor who plays them.
 */
private fun CharacterCard(
    edge: MediaCharacterEdge,
    /** Opens this character's profile sheet, by AniList id. Null draws a caption. */
    onOpen: ((Int) -> Unit)?,
    /** Opens the voice actor's profile sheet, by AniList id. Null draws the actor as a caption. */
    onOpenActor: ((Int) -> Unit)?
) {
    val character = edge.node
    val actor = edge.voiceActors?.firstOrNull()
    val placeholder = MaterialTheme.colorScheme.surfaceContainerHighest
    // Null id draws the card as a plain caption: every character AniList returns has
    // one, and a card that looks live and does nothing is worse than one that plainly
    // is not. This is the same rule the title page's studio credits follow.
    val id = character?.id
    // The cast rail scrolls sideways, so the card's own press loop used to spring
    // it on a swipe that started there. Sharing the clickable's source ends the
    // press when the rail claims the gesture.
    val pressSource = remember { MutableInteractionSource() }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        // One size for every card, because the row is read as a row: the old
        // cards sized themselves to their contents, so a character with an alias
        // and an actor stood 30dp taller than the one beside them and the rail's
        // bottom edge was a staircase. 128dp is the tallest ordinary card - two
        // name lines, the alias, role, facts and the actor line - and the empty
        // space a shorter card has now is what gives every card the same grid.
        //
        // `heightIn(min = ...)`, not a fixed `height`: the five lines inside are
        // sized in sp, which Settings > Type & reading scales, while 128dp does not
        // move with it. At 175% the actor line was drawn past the bottom edge and
        // clipped - the one card on the page where a larger reading size lost text
        // instead of growing a card. Every card still starts at 128dp, so the grid
        // the paragraph above describes is intact.
        modifier = Modifier
            .width(288.dp)
            .heightIn(min = 128.dp)
            // Opens the character's own page *inside the app*, the way a studio credit
            // opens a studio page. It handed off to the browser before, which was the
            // one thing on this page that did: the reader left the app to read three
            // facts about a face they had just tapped.
            .then(
                if (id != null && onOpen != null) {
                    Modifier
                        .bouncyPress(pressedScale = 0.98f, interactionSource = pressSource)
                        .clickable(
                            interactionSource = pressSource,
                            indication = LocalIndication.current,
                            role = Role.Button
                        ) { onOpen(id) }
                } else if (onOpen != null) {
                    // The host can open a person but AniList gave this
                    // character no id to open one with. A card that looks
                    // live and says nothing is the dead tap this section
                    // exists to end, so the tap answers on the reused joke
                    // toast: AniList doesn't have that one.
                    Modifier
                        .bouncyPress(pressedScale = 0.98f, interactionSource = pressSource)
                        .clickable(
                            interactionSource = pressSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClickLabel = "Character unavailable"
                        ) {
                            JokePreviewBus.requestPreview(
                                missingThingJoke("character:${character?.name?.full ?: "unknown"}")
                            )
                        }
                } else {
                    Modifier
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 78x124, up from 62x100: the portrait is the reason the card is
            // tapped, and at the old size it was the smallest face on the page
            // that opens from it - the cast row promised a person and showed a
            // thumbnail. The card's 128dp floor grows to meet it; every card
            // still shares one height because they all carry this portrait.
            AsyncImage(
                model = character?.image?.bestUrl,
                // The name is a `Text` a few dp below; describing the portrait
                // with the same string made TalkBack say it twice per card.
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(78.dp)
                    .height(124.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(placeholder)
            )

            Spacer(modifier = Modifier.width(10.dp))

            // Grows to the card's full inner height so the actor line can sit on
            // the bottom edge instead of floating wherever the optional lines
            // above it happened to end. That is the difference between a card
            // that holds the same five facts and one that looks like it does.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                Text(
                    text = character?.name?.full ?: "Unknown character",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                // The aliases, when AniList has any. Spike Spiegel carries "Spike
                // Spike" and "Swimming Bird" there and the card printed one line, so
                // a reader who knows the character by a nickname had no way to match
                // the two. Deliberately the *second* name and never a list: a card
                // 268dp wide has room for one, and three would push the role and the
                // actor off the card.
                character?.name?.alternative
                    ?.firstOrNull { it.isNotBlank() && it != character.name.full }
                    ?.let { alias ->
                        Text(
                            text = "aka $alias",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = edge.roleLabel.uppercase(java.util.Locale.ROOT),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                // Age and gender, from the same pair of fields the character page
                // leads with. Free text on AniList's side - "23 (Physical), 77
                // (Actual)" is a real value - so both are printed as written and
                // joined only when both are present.
                val facts = listOfNotNull(
                    character?.age?.takeIf { it.isNotBlank() },
                    character?.gender?.takeIf { it.isNotBlank() }
                )
                if (facts.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = facts.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                }
                // Outside the text column on purpose: `SpaceBetween` has to see
                // two children for the actor line to land on the card's bottom
                // edge. Nested inside it, the card grew with the text and the
                // fixed height simply cut the line off.
                if (actor?.name?.full != null) {
                    // The actor's own tap target, inside the card that opens
                    // the character. The inner clickable claims taps on the
                    // actor line and portrait; the rest of the card still
                    // opens the character, which is the pair the row promises.
                    // No id + a host that can open people gets the same
                    // missing-thing toast as a card with no id.
                    val actorId = actor.id
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = if (onOpenActor != null) {
                            Modifier.clickable(
                                role = Role.Button,
                                onClickLabel = "Open voice actor"
                            ) {
                                if (actorId != null) onOpenActor(actorId)
                                else JokePreviewBus.requestPreview(
                                    missingThingJoke("voice_actor:${actor.name?.full ?: "unknown"}")
                                )
                            }
                        } else {
                            Modifier
                        }
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.Mic,
                            contentDescription = "Voiced by",
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = actor.name.full,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // The actor's portrait and the character's favourite count share one
            // fixed column, so the figures line up across the whole rail even
            // when a card has no actor at all.
            Column(
                modifier = Modifier.width(56.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (actor?.image?.bestUrl != null) {
                    // Same tap target as the actor's name line: the portrait
                    // is the obvious thing to aim at, and it used to be dead
                    // art inside a card opening a different person.
                    val actorId = actor.id
                    AsyncImage(
                        model = actor.image.bestUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(placeholder)
                            .then(
                                if (onOpenActor != null) {
                                    Modifier.clickable(
                                        role = Role.Button,
                                        onClickLabel = "Open voice actor"
                                    ) {
                                        if (actorId != null) onOpenActor(actorId)
                                        else JokePreviewBus.requestPreview(
                                            missingThingJoke("voice_actor:${actor.name?.full ?: "unknown"}")
                                        )
                                    }
                                } else {
                                    Modifier
                                }
                            )
                    )
                }
                // How many AniList users have this character in their favourites.
                // The same number the studio page leads with, and the reason a
                // supporting character with four thousand favourites is visibly a
                // different proposition from one with nine.
                character?.favourites?.takeIf { it > 0 }?.let { favourites ->
                    Surface(
                        shape = ExpressiveShapes.pill,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = AppVectorIcons.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(10.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = compactCount(favourites),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The crew: portraits with the position they held.
 *
 * AniList orders staff by relevance, which puts the original creator and the
 * director first - the two credits a reader is actually looking for - so the row is
 * drawn in the order it arrives rather than sorted here.
 */
@Composable
fun InfoStaffSection(
    media: MediaNode,
    onOpenStaff: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val crew = media.staffList
    if (crew.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeading(
            title = "Staff",
            icon = AppVectorIcons.FavouriteStaff,
            modifier = Modifier.padding(horizontal = PAGE_INSET)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = PAGE_INSET),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(
                items = crew,
                key = { index, edge -> "staff_${edge.node?.id ?: "row"}#$index" },
                // See the cast row's note: one card shape, so one reusable slot.
                contentType = { _, _ -> "staff_card" }
            ) { _, edge ->
                StaffCard(edge = edge, onOpen = onOpenStaff)
            }
        }
    }
}

@Composable
private fun StaffCard(edge: MediaStaffEdge, onOpen: ((Int) -> Unit)?) {
    val id = edge.node?.id

    Column(
        modifier = Modifier
            .width(112.dp)
            // The crew member's own page, in the app. The whole row - portrait, name
            // and the position they held - is the target, so the thing a reader aims at
            // is the thing that opens.
            .then(
                if (id != null && onOpen != null) {
                    Modifier
                        .bouncyPress(pressedScale = 0.97f)
                        .clickable(role = Role.Button) { onOpen(id) }
                } else if (onOpen != null) {
                    // Host can open people, AniList gave this credit no id:
                    // answer on the reused joke toast instead of a dead tap.
                    Modifier
                        .bouncyPress(pressedScale = 0.97f)
                        .clickable(role = Role.Button, onClickLabel = "Staff unavailable") {
                            JokePreviewBus.requestPreview(
                                missingThingJoke("staff:${edge.node?.name?.full ?: "unknown"}")
                            )
                        }
                } else {
                    Modifier
                }
            )
    ) {
        Box(
            modifier = Modifier
                .width(112.dp)
                .height(154.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            AsyncImage(
                model = edge.node?.image?.bestUrl,
                // The name is spoken by the `Text` immediately below this portrait, so
                // describing the image with the same string announces it twice in a row
                // as the reader swipes through the row.
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            val role = edge.role
            if (!role.isNullOrBlank()) {
                RolePill(
                    label = role,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = edge.node?.name?.full ?: "Unknown",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * The other titles in this franchise, labelled with how they relate.
 *
 * AniList's relation list is also the guidebook, the character song and the light
 * novel a show was adapted from, so [com.anisequel.data.model.relatedMedia] keeps the
 * subject's own medium plus its cross-medium adaptation, and orders the result - the
 * spine in story order, the adaptation next, the side material last. The row shows
 * that order as it is given; the sorting is the model's, not this section's.
 *
 * The cards are clickable, and tapping one *replaces* this page's subject rather
 * than opening a second sheet. That was the whole of the "universal info page"
 * question: a sheet stacked on a sheet has no back affordance the reader can see,
 * so the relation row was left inert and a franchise could only be walked one
 * title at a time by dismissing and starting again from the list.
 *
 * Replacing the subject in place gets both - a chain of related titles is
 * walkable, and there is still exactly one sheet with exactly one close control.
 * The cost is that a relation is one-way: the reader goes deeper, and back means
 * dismissing and finding the entry again. That is the trade the reference app
 * makes too, and it is a better one than a row of artwork that does nothing.
 *
 * The node handed to [onOpen] is the *relation's* own node, which carries `type` -
 * that is what lets the next open be scoped to the right AniList namespace
 * instead of resolving the id against both.
 */
@Composable
fun InfoRelationsSection(
    media: MediaNode,
    onOpen: (MediaNode) -> Unit,
    modifier: Modifier = Modifier
) {
    val related = media.relatedMedia
    if (related.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeading(
            // A manga does not have seasons; it has volumes and a source. The row is
            // the same relation data in the same order, only the heading was written
            // for the anime half of the app.
            title = if (media.isManga) "Volumes & Relations" else "Seasons & Relations",
            icon = AppVectorIcons.FranchiseBranch,
            modifier = Modifier.padding(horizontal = PAGE_INSET)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = PAGE_INSET),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(
                items = related,
                key = { index, edge -> "relation_${edge.node.id}#$index" },
                // See the cast row's note: one card shape, so one reusable slot.
                contentType = { _, _ -> "relation_card" }
            ) { _, edge ->
                RelationCard(subject = media, edge = edge, onOpen = onOpen)
            }
        }
    }
}

@Composable
private fun RelationCard(
    subject: MediaNode,
    edge: MediaRelationEdge,
    onOpen: (MediaNode) -> Unit
) {
    val node = edge.node

    Column(modifier = Modifier.width(RELATION_CARD_WIDTH)) {
        Box(
            modifier = Modifier
                .width(RELATION_CARD_WIDTH)
                // The app's cover shape, not a height guessed from one card and
                // reused for every poster: 144x202 is not quite 2:3, so every
                // relation was a few pixels squatter than the artwork.
                .aspectRatio(RELATION_POSTER_ASPECT)
                .bouncyPress(pressedScale = 0.97f)
                .clip(MaterialTheme.shapes.medium)
                // Tinted with the poster's own dominant colour until the art loads,
                // the same way the hero does: a grey rectangle tells the reader
                // nothing about which relation they are waiting on.
                .background(
                    node.posterColor.toCoverColorOrNull()
                        ?: MaterialTheme.colorScheme.surfaceContainerHighest
                )
                .clickable(role = Role.Button, onClick = { onOpen(node) })
                .testTag("info_relation_${node.id}")
        ) {
            AsyncImage(
                // The reader's chosen art, as everywhere else: this row is the
                // other titles on somebody's page, and their covers should be the
                // same pictures the grid draws.
                model = cardPosterUrl(node),
                // The relation's name is the `Text` under the poster; a
                // description here announced every title twice.
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            RolePill(
                // The relation label is read from the subject's side: a music video
                // reaches its show through a CHARACTER edge, and "Character" names
                // the wrong end of that relationship on the song's own page.
                label = edge.typeLabelFor(subject),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            )
            // Drawn over the artwork rather than in the text stack below: the
            // score is the fact that decides whether a reader taps a *related*
            // title they have never heard of, and it belongs where the eye already
            // is. It is also the one number AniList gives that the poster cannot.
            node.averageScore?.let { score ->
                ScoreBadge(
                    score = score,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = node.displayName,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        // `metaLabel` is the whole point of the widened relation query - see
        // [com.anisequel.data.model.metaLabel]. Before it, this row was the poster
        // and the name and nothing else.
        Text(
            text = edge.metaLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("info_relation_meta_${node.id}")
        )
    }
}

/**
 * The relation card's width and poster shape.
 *
 * Wider than the 132dp it used to be, because the card grew the metadata line under
 * the name and a line that always ellipsizes is not data. The height follows the
 * artwork rather than a second hardcoded number - see the card's `aspectRatio`.
 */
private val RELATION_CARD_WIDTH = 144.dp

/** The 2:3 shape every AniList cover is authored in. */
private val RELATION_POSTER_ASPECT = 2f / 3f

/** A capsule label laid over artwork - a cast role, a crew position, a relation. */
@Composable
private fun RolePill(
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = ExpressiveShapes.pill,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
        modifier = modifier
    ) {
        Text(
            text = label.uppercase(java.util.Locale.ROOT),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .widthIn(max = 118.dp)
        )
    }
}
