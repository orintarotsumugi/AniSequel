package com.anisequel.ui.screens.settings

/**
 * The shared hub's grouping and the new layout's studio indexes.
 *
 * Both layouts draw the same grouped-card hub from [hubGroups], so the labels and
 * order live here once rather than in two roots. The studio index only applies to
 * flat pages in the new layout. This catalog never owns a preference key, a
 * callback or a page body.
 */
internal data class SettingsV2Group(
    val label: String,
    val pages: List<SettingsPage>
)

internal object SettingsV2Catalog {

    /** The hub's groups, in the order a reader arrives with questions. */
    val hubGroups: List<SettingsV2Group> = listOf(
        SettingsV2Group(
            label = "Look & layout",
            pages = listOf(
                SettingsPage.APPEARANCE,
                SettingsPage.UI,
                SettingsPage.MOTION,
                SettingsPage.TYPE_AND_DISPLAY
            )
        ),
        SettingsV2Group(
            label = "What it shows",
            pages = listOf(
                SettingsPage.LIBRARY,
                SettingsPage.JOKES,
                SettingsPage.SEASONAL,
                SettingsPage.NOTIFICATIONS
            )
        ),
        SettingsV2Group(
            label = "Device & app",
            pages = listOf(
                SettingsPage.DEVICE,
                SettingsPage.APP_LOGO,
                SettingsPage.UPDATES,
                SettingsPage.ABOUT
            )
        )
    )

    /**
     * Card titles a flat page's index can jump to.
     *
     * These are the real SectionCard titles in each page, not new copy. Some
     * pages draw a card conditionally (the account page swaps the demo card for
     * the profile when signed in), so the studio index only shows titles that
     * actually registered an anchor while the page is composed.
     */
    fun studioSections(page: SettingsPage): List<String> = when (page) {
        SettingsPage.MOTION -> listOf(
            "Live preview",
            "Page transitions",
            "Cover flight",
            "Smoothness",
            "Style and sample"
        )
        SettingsPage.SEASONAL -> listOf(
            "Preview",
            "Season & shape",
            "Settling & wind",
            "Density & size"
        )
        SettingsPage.DEVICE -> listOf(
            "This phone",
            "Device management",
            "App files & cache",
            "Backup & restore",
            "App lock"
        )
        SettingsPage.NOTIFICATIONS -> listOf(
            "Inbox",
            "Categories",
            "Background alerts",
            "Android notifications",
            "Battery optimisation"
        )
        SettingsPage.ACCOUNT -> listOf(
            "Demo mode",
            "Your list",
            "AniList account settings",
            "AniList Client ID",
            "Comments and attachments"
        )
        SettingsPage.UPDATES -> listOf(
            "Updates",
            "What's new"
        )
        SettingsPage.APP_LOGO -> listOf(
            "App icon",
            "Your logo",
            "How it works"
        )
        else -> emptyList()
    }

    /** Whether the page is a single-scroll studio page with jumpable cards. */
    fun isStudio(page: SettingsPage): Boolean = studioSections(page).isNotEmpty()
}
