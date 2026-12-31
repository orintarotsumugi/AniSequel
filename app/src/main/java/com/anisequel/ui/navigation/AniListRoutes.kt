package com.anisequel.ui.navigation

import com.anisequel.domain.links.AniListLink

/**
 * The in-app destination for a parsed AniList link.
 *
 * Kept apart from the parser so the domain object stays free of navigation
 * strings, and apart from the provider so tests can pin the mapping without a
 * NavController.
 */
fun routeForAniListLink(link: AniListLink): String = when (link) {
    is AniListLink.Media -> AppRoutes.notificationMedia(link.id, link.type)
    is AniListLink.Staff -> PersonProfileRoutes.staff(link.id)
    is AniListLink.Character -> PersonProfileRoutes.character(link.id)
    is AniListLink.Studio -> StudioRoutes.studio(link.id, null)
    is AniListLink.User -> ProfileRoutes.byUsername(link.name)
}
