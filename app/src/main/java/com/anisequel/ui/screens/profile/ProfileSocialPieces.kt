package com.anisequel.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.data.model.FollowUser
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveEmptyOrb
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.rememberShimmerPhase
import com.anisequel.ui.theme.AniSequelTheme
import com.anisequel.domain.usecase.SocialPeopleFilter
import com.anisequel.domain.usecase.SocialRelationship
import com.anisequel.domain.usecase.socialRelationshipLabel
import com.anisequel.domain.usecase.socialRelationshipShortLabel
import com.anisequel.ui.viewmodel.SocialList

/**
 * The pieces the Social tab is built from.
 *
 * Split out of ProfileSocialTab for the same reason the rest of the tab directory
 * is split: the tab's *behaviour* - which half is selected, what a chip tap does to
 * an in-flight fetch, whether rows are shown as a grid - is one reason to change a
 * file, and the sixteen-line composables that paint a face are another.
 */
/**
 * Grid or list, as one control.
 *
 * The glyph is the mode that is *on screen*, not the one the tap will switch to,
 * because the control sits under the grid it describes and a button showing an
 * incoming layout reads as a claim about the current one - the same mistake the
 * Library's sort chips were fixed for, where the chip pressed and the order
 * applied were different controls. The content description carries the action.
 *
 * 48dp rather than the chip row's 44: it is a square icon with no label beside
 * it, so its hit area is the only thing telling the user it is a control at all.
 */
@Composable
internal fun SocialViewToggle(
    asGrid: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onToggle,
        modifier = modifier
            .size(48.dp)
            .bouncyPress(pressedScale = 0.92f)
            .clip(ExpressiveShapes.pill)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .testTag("social_view_toggle")
    ) {
        Icon(
            imageVector = if (asGrid) AppVectorIcons.ViewGrid else AppVectorIcons.List,
            contentDescription = if (asGrid) "Show as list" else "Show as grid",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
internal fun SocialSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.testTag("social_search_input"),
        placeholder = {
            Text(
                text = "Search users...",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        leadingIcon = {
            Icon(
                imageVector = AppVectorIcons.Search,
                contentDescription = "Search",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = AppVectorIcons.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        singleLine = true,
        shape = ExpressiveShapes.pill,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
        )
    )
}

/**
 * How many people this tab can currently prove are in a list.
 *
 * The query asks for one page of 50 and the model carries no `pageInfo`, so a
 * full page is a lower bound, not a total. Printing it as exact was the one
 * number on the tab that could not be wrong in a visible way: both a person
 * with 50 followers and one with 5,000 read "Followers (50)".
 */
internal const val SOCIAL_LIST_PAGE_SIZE = 50

internal fun socialCountLabel(label: String, count: Int?): String = when {
    count == null -> label
    count >= SOCIAL_LIST_PAGE_SIZE -> "$label ($count+)"
    else -> "$label ($count)"
}

@Composable
internal fun SocialSelector(
    selected: SocialList,
    followersCount: Int?,
    followingCount: Int?,
    onSelect: (SocialList) -> Unit,
    modifier: Modifier = Modifier
) {
    val followersLabel = socialCountLabel("Followers", followersCount)
    val followingLabel = socialCountLabel("Following", followingCount)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ExpressiveStateChip(
            label = followersLabel,
            selected = selected == SocialList.FOLLOWERS,
            onClick = { onSelect(SocialList.FOLLOWERS) },
            // Exactly one of the two is always selected, so a screen reader
            // should announce a radio choice rather than an independent checkbox.
            role = Role.RadioButton,
            onClickLabel = "Show followers",
            // These two are this tab's only navigation, and at the chip's own
            // ~30dp height they were the smallest targets on the screen.
            minTouchTargetHeight = 48.dp,
            modifier = Modifier
                .weight(1f)
                .testTag("social_tab_followers")
        )
        ExpressiveStateChip(
            label = followingLabel,
            selected = selected == SocialList.FOLLOWING,
            onClick = { onSelect(SocialList.FOLLOWING) },
            role = Role.RadioButton,
            onClickLabel = "Show following",
            minTouchTargetHeight = 48.dp,
            modifier = Modifier
                .weight(1f)
                .testTag("social_tab_following")
        )
    }
}

/**
 * The second viewpoint row: everyone, mutuals, or one-sided follows.
 *
 * Followers and following are fetched as two lists, and the interesting people
 * are the overlap or its complement. The three count-bearing chips sit centered
 * in one wrapping row: a horizontally scrolling row hid the third chip off the
 * right edge on a narrow phone, and a left-aligned row left the controls looking
 * detached from the centered list selector above them. Wrapping keeps all three
 * visible while still reading as one centered group at every width.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SocialFilterRow(
    selected: SocialPeopleFilter,
    everyoneCount: Int?,
    mutualCount: Int?,
    oneSidedCount: Int?,
    onSelect: (SocialPeopleFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SocialFilterChip(
            label = socialCountLabel("Everyone", everyoneCount),
            selected = selected == SocialPeopleFilter.EVERYONE,
            onClick = { onSelect(SocialPeopleFilter.EVERYONE) },
            tag = "social_filter_everyone",
            onClickLabel = "Show everyone"
        )
        SocialFilterChip(
            label = socialCountLabel("Mutuals", mutualCount),
            selected = selected == SocialPeopleFilter.MUTUALS,
            onClick = { onSelect(SocialPeopleFilter.MUTUALS) },
            tag = "social_filter_mutuals",
            onClickLabel = "Show mutual follows"
        )
        SocialFilterChip(
            label = socialCountLabel("One-sided", oneSidedCount),
            selected = selected == SocialPeopleFilter.ONE_SIDED,
            onClick = { onSelect(SocialPeopleFilter.ONE_SIDED) },
            tag = "social_filter_one_sided",
            onClickLabel = "Show one-sided follows"
        )
    }
}

@Composable
private fun SocialFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    onClickLabel: String
) {
    ExpressiveStateChip(
        label = label,
        selected = selected,
        onClick = onClick,
        role = Role.RadioButton,
        onClickLabel = onClickLabel,
        minTouchTargetHeight = 48.dp,
        modifier = Modifier.testTag(tag)
    )
}

/**
 * Who this person is relative to the profile whose tab is open.
 *
 * Colour alone would not carry the difference between "follows you" and "not
 * following back" for a colour-blind reader, so the badge pairs a glyph with
 * the word; [compact] drops the full phrase to the shorter card wording.
 */
@Composable
internal fun SocialRelationshipBadge(
    relationship: SocialRelationship,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val container = when (relationship) {
        SocialRelationship.MUTUAL -> MaterialTheme.colorScheme.primaryContainer
        SocialRelationship.FOLLOWS_YOU -> MaterialTheme.colorScheme.secondaryContainer
        SocialRelationship.NOT_FOLLOWING_BACK -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val content = when (relationship) {
        SocialRelationship.MUTUAL -> MaterialTheme.colorScheme.onPrimaryContainer
        SocialRelationship.FOLLOWS_YOU -> MaterialTheme.colorScheme.onSecondaryContainer
        SocialRelationship.NOT_FOLLOWING_BACK -> MaterialTheme.colorScheme.onTertiaryContainer
    }
    val icon = when (relationship) {
        SocialRelationship.MUTUAL -> AppVectorIcons.CheckDouble
        SocialRelationship.FOLLOWS_YOU -> AppVectorIcons.FollowPerson
        SocialRelationship.NOT_FOLLOWING_BACK -> AppVectorIcons.FollowingPerson
    }
    Row(
        modifier = modifier
            .clip(ExpressiveShapes.pill)
            .background(container)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = if (compact) {
                socialRelationshipShortLabel(relationship)
            } else {
                socialRelationshipLabel(relationship)
            },
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun FollowerCard(
    person: FollowUser,
    relationship: SocialRelationship?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            // The pressed scale has to wrap the surface it is scaling, so the
            // press modifier stays before clip/background.
            .bouncyPress(pressedScale = 0.96f, interactionSource = interactionSource)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(
                interactionSource = interactionSource,
                onClickLabel = "Open ${person.name}'s profile",
                onClick = onClick
            )
            .padding(8.dp)
            .testTag("follower_card"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            AsyncImage(
                model = (person.avatar?.medium ?: person.avatar?.large)?.takeIf { it.isNotBlank() },
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    // Square, matching the reference. A 1:1 crop of a 220x220
                    // avatar is also what AniList serves, so nothing is
                    // resampled. `shapes.medium` and the hairline border are what
                    // separate one face from the next: two hundred avatars on the
                    // app's surface colour used to bleed into each other into a
                    // single mosaic with no edges.
                    .aspectRatio(1f)
                    .clip(MaterialTheme.shapes.medium)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentScale = ContentScale.Crop,
                placeholder = rememberVectorPainter(AppVectorIcons.ProfileSocial),
                error = rememberVectorPainter(AppVectorIcons.ProfileSocial),
                fallback = rememberVectorPainter(AppVectorIcons.ProfileSocial)
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = person.name,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        if (relationship != null) {
            Spacer(modifier = Modifier.height(5.dp))
            SocialRelationshipBadge(
                relationship = relationship,
                compact = true
            )
        }
    }
}

/**
 * One person as a full-width row: portrait, then the whole name.
 *
 * The name is `titleSmall` and unconstrained in width where the grid's card is a
 * single ellipsised `labelLarge` line - which is the entire point of the mode.
 * The portrait is 52dp because it has to survive being seen next to a line of text
 * rather than on its own; below about 48 it stops reading as a face.
 */
@Composable
internal fun FollowerRow(
    person: FollowUser,
    relationship: SocialRelationship?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth()
            .bouncyPress(pressedScale = 0.98f, interactionSource = interactionSource)
            .clip(MaterialTheme.shapes.large)
            // The floor for a person whose account has no banner. AniList's
            // default accounts have none, and a transparent row would show
            // whatever the list happened to paint behind it.
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(
                interactionSource = interactionSource,
                onClickLabel = "Open ${person.name}'s profile",
                onClick = onClick
            )
            .testTag("follower_row")
    ) {
        PersonBannerBackdrop(person.bannerImage)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = person.avatar?.medium ?: person.avatar?.large,
                contentDescription = null,
                modifier = Modifier
                    .size(52.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentScale = ContentScale.Crop,
                placeholder = rememberVectorPainter(AppVectorIcons.ProfileSocial),
                error = rememberVectorPainter(AppVectorIcons.ProfileSocial),
                fallback = rememberVectorPainter(AppVectorIcons.ProfileSocial)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = person.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (relationship != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    SocialRelationshipBadge(relationship = relationship)
                }
            }
        }
    }
}

@Composable
internal fun SocialLoading() {
    val phase = rememberShimmerPhase()
    PersonRowsSkeleton(
        phase = phase,
        avatarSize = 52.dp,
        // The rows it stands in for clip their avatars to a rounded square, not a
        // circle - see `FollowerRow` - and a skeleton of the wrong shape is a
        // layout the reader will watch change.
        avatarShape = MaterialTheme.shapes.medium,
        horizontalPadding = 12.dp,
        modifier = Modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth()
            .testTag("social_loading")
    )
}

/**
 * The in-place marker for a re-fetch over rows that are already on screen.
 *
 * Deliberately not [SocialLoading]: the skeletons stand in for a grid that has
 * nothing to show yet, and swapping them under a reader who can see fifty people
 * both hides those people and jumps the scroll position - the grid's item count
 * changes, so where they were is no longer where anything is.
 */
@Composable
internal fun SocialRefreshing() {
    Column(
        modifier = Modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth()
            .testTag("social_refreshing"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveLoadingIndicator(
            modifier = Modifier.size(20.dp),
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
internal fun SocialError(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp)
            .testTag("social_error"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        TextButton(
            onClick = onRetry,
            modifier = Modifier
                .bouncyPress()
                .testTag("social_retry_button")
        ) {
            Text("Try again")
        }
    }
}

@Composable
internal fun SocialEmpty(selected: SocialList) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp)
            .testTag("social_empty"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ExpressiveEmptyOrb(
            icon = AppVectorIcons.ProfileSocial,
            containerColor = AniSequelTheme.statusColors.infoContainer,
            iconTint = AniSequelTheme.statusColors.info
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = when (selected) {
                SocialList.FOLLOWERS -> "No followers"
                SocialList.FOLLOWING -> "Not following anyone"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
