package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.expressive.bouncyPress

/**
 * One outbound link as a Material 3 tonal tile.
 *
 * ## Why this is shared between Where to Watch and External Links
 *
 * The two sections answer different questions but are the same gesture: tap a
 * service or a profile and leave the app. They used to be two different pill
 * implementations - one with a spring, one without, two padding rules, two icon
 * treatments - so the page looked like two components from two versions of the
 * app. This tile gives both the same tonal container, icon vessel, 52dp touch
 * target and press spring while the caller chooses the colour roles that keep
 * the sections distinct.
 *
 * ## Why there is no service logo
 *
 * A logo per site would mean bundling or fetching a dozen brand marks, and the
 * app has a vectors-only rule. The leading icon states what kind of link it is
 * (play, reading book, outbound arrow) and the site name carries the identity.
 * The tile is a plain clickable rather than a Material button because the press
 * response is the shared [bouncyPress] spring already used by the page's cards.
 */
@Composable
internal fun InfoLinkTile(
    label: String,
    onClick: () -> Unit,
    leadingIcon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    leadingContainerColor: Color,
    leadingIconTint: Color,
    modifier: Modifier = Modifier,
    trailingIcon: ImageVector? = null,
    border: BorderStroke? = null,
    shape: Shape = MaterialTheme.shapes.large
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = border,
        modifier = modifier
            .bouncyPress(pressedScale = 0.96f, interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 52.dp)
                .padding(start = 8.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = leadingContainerColor,
                modifier = Modifier.size(32.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = leadingIconTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (trailingIcon != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = contentColor.copy(alpha = 0.72f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
