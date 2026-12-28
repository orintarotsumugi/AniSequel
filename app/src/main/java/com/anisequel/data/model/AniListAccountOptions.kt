/*
 * AniList account-options model adapted from AniSync
 * (https://github.com/Marco-9456/AniSync) by Marco-9456 / Mohammed.Aldakhil
 * (https://github.com/Marco-9456), licensed under the GNU General Public
 * License v3.0. Upstream references:
 * data/UserOptionsRepositoryImpl.kt (option defaults and disabledListActivity
 * mapping), app/src/main/graphql/Viewer.graphql and
 * UpdateUserOptions.graphql (selection shape). Rebuilt over AniSequel's Moshi
 * models, nullable patch type and list-activity enum; no upstream source code
 * was copied verbatim. See THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * AniList's `UserTitleLanguage` values.
 *
 * The stylised variants are real server values, so they are modelled rather than
 * collapsed at parse time: a saved stylised choice has to survive a round trip
 * even though the Settings chips only offer the three base languages.
 */
enum class AniListTitleLanguage(val apiValue: String, val label: String) {
    ROMAJI("ROMAJI", "Romaji"),
    ENGLISH("ENGLISH", "English"),
    NATIVE("NATIVE", "Native"),
    ROMAJI_STYLISED("ROMAJI_STYLISED", "Romaji (stylised)"),
    ENGLISH_STYLISED("ENGLISH_STYLISED", "English (stylised)"),
    NATIVE_STYLISED("NATIVE_STYLISED", "Native (stylised)");

    /** The plain choice this value belongs to; stylised values collapse onto their base. */
    fun base(): AniListTitleLanguage = when (this) {
        ROMAJI_STYLISED -> ROMAJI
        ENGLISH_STYLISED -> ENGLISH
        NATIVE_STYLISED -> NATIVE
        else -> this
    }

    companion object {
        val primaryChoices: List<AniListTitleLanguage> = listOf(ROMAJI, ENGLISH, NATIVE)

        fun fromApi(value: String?): AniListTitleLanguage? =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) }
    }
}

/** AniList's `UserStaffNameLanguage` values. */
enum class AniListStaffNameLanguage(val apiValue: String, val label: String) {
    ROMAJI_WESTERN("ROMAJI_WESTERN", "Romaji, Western order"),
    ROMAJI("ROMAJI", "Romaji"),
    NATIVE("NATIVE", "Native");

    companion object {
        fun fromApi(value: String?): AniListStaffNameLanguage? =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) }
    }
}

/** AniList's `ScoreFormat` values, with the labels the settings screen uses. */
enum class AniListScoreFormat(val apiValue: String, val label: String) {
    POINT_100("POINT_100", "100 Point (5/100)"),
    POINT_10_DECIMAL("POINT_10_DECIMAL", "10 Point Decimal (5.5/10)"),
    POINT_10("POINT_10", "10 Point (5/10)"),
    POINT_5("POINT_5", "5 Star (3/5)"),
    POINT_3("POINT_3", "3 Point Smiley :)");

    companion object {
        fun fromApi(value: String?): AniListScoreFormat? =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) }
    }
}

/** The statuses `disabledListActivity` can suppress activity for. */
enum class AniListListActivityStatus(val apiValue: String, val label: String) {
    CURRENT("CURRENT", "Watching / Reading"),
    PLANNING("PLANNING", "Planning"),
    COMPLETED("COMPLETED", "Completed"),
    DROPPED("DROPPED", "Dropped"),
    PAUSED("PAUSED", "Paused"),
    REPEATING("REPEATING", "Rewatching / Rereading");

    companion object {
        fun fromApi(value: String?): AniListListActivityStatus? =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) }
    }
}

/** Moshi shape of the nested `User.options` object. */
@JsonClass(generateAdapter = true)
data class ViewerOptions(
    val titleLanguage: String? = null,
    val displayAdultContent: Boolean? = null,
    val includeAdultContentInSearch: Boolean? = null,
    val includeAdultContentInQuickSearch: Boolean? = null,
    val displayAdultActivities: Boolean? = null,
    val airingNotifications: Boolean? = null,
    val profileColor: String? = null,
    val activityMergeTime: Int? = null,
    val staffNameLanguage: String? = null,
    val restrictMessagesToFollowing: Boolean? = null,
    val disabledListActivity: List<ListActivityOption>? = null
)

@JsonClass(generateAdapter = true)
data class ListActivityOption(
    val disabled: Boolean? = null,
    val type: String? = null
)

/** The options/media-list-options pair both the read and the mutation return. */
@JsonClass(generateAdapter = true)
data class AccountOptionsPayload(
    val options: ViewerOptions? = null,
    val mediaListOptions: MediaListOptions? = null
)

@JsonClass(generateAdapter = true)
data class AccountOptionsData(
    @Json(name = "Viewer") val viewer: AccountOptionsPayload? = null
)

@JsonClass(generateAdapter = true)
data class UpdateAccountOptionsData(
    @Json(name = "UpdateUser") val user: AccountOptionsPayload? = null
)

/**
 * The account settings AniList stores server-side and shares with the website.
 *
 * Boolean defaults follow AniSync's reading of AniList's defaults, so a missing
 * field on a sparse response does not turn every switch off. A null enum/string
 * means AniList did not answer that field rather than asserting a value.
 */
data class AniListAccountOptions(
    val displayAdultContent: Boolean = false,
    val includeAdultContentInSearch: Boolean = true,
    val includeAdultContentInQuickSearch: Boolean = true,
    val displayAdultActivities: Boolean = true,
    val airingNotifications: Boolean = true,
    val restrictMessagesToFollowing: Boolean = false,
    val titleLanguage: String? = null,
    val staffNameLanguage: String? = null,
    val scoreFormat: String? = null,
    val rowOrder: String? = null,
    val profileColor: String? = null,
    val activityMergeTime: Int? = null,
    /** Statuses mapped to AniList's `disabled` flag; absent or false means enabled. */
    val disabledListActivity: Map<AniListListActivityStatus, Boolean> = emptyMap()
) {
    fun isListActivityEnabled(status: AniListListActivityStatus): Boolean =
        disabledListActivity[status] != true

    fun titleLanguageChoice(): AniListTitleLanguage? =
        AniListTitleLanguage.fromApi(titleLanguage)?.base()

    fun staffNameLanguageChoice(): AniListStaffNameLanguage? =
        AniListStaffNameLanguage.fromApi(staffNameLanguage)

    fun scoreFormatChoice(): AniListScoreFormat? =
        AniListScoreFormat.fromApi(scoreFormat)

    companion object {
        fun from(
            options: ViewerOptions?,
            mediaListOptions: MediaListOptions?
        ): AniListAccountOptions {
            val disabled = options?.disabledListActivity.orEmpty()
                .mapNotNull { entry ->
                    val status = AniListListActivityStatus.fromApi(entry.type) ?: return@mapNotNull null
                    status to (entry.disabled ?: false)
                }
                .toMap()
            return AniListAccountOptions(
                displayAdultContent = options?.displayAdultContent ?: false,
                includeAdultContentInSearch = options?.includeAdultContentInSearch ?: true,
                includeAdultContentInQuickSearch = options?.includeAdultContentInQuickSearch ?: true,
                displayAdultActivities = options?.displayAdultActivities ?: true,
                airingNotifications = options?.airingNotifications ?: true,
                restrictMessagesToFollowing = options?.restrictMessagesToFollowing ?: false,
                titleLanguage = options?.titleLanguage,
                staffNameLanguage = options?.staffNameLanguage,
                scoreFormat = mediaListOptions?.scoreFormat,
                rowOrder = mediaListOptions?.rowOrder,
                profileColor = options?.profileColor,
                activityMergeTime = options?.activityMergeTime,
                disabledListActivity = disabled
            )
        }
    }
}

/**
 * A partial `UpdateUser` request.
 *
 * Every field is nullable so only the setting the user touched is sent. Sending
 * the whole form back would make two pages opened on two devices overwrite each
 * other's unrelated changes.
 */
data class AccountOptionsPatch(
    val displayAdultContent: Boolean? = null,
    val includeAdultContentInSearch: Boolean? = null,
    val includeAdultContentInQuickSearch: Boolean? = null,
    val displayAdultActivities: Boolean? = null,
    val airingNotifications: Boolean? = null,
    val restrictMessagesToFollowing: Boolean? = null,
    val titleLanguage: String? = null,
    val staffNameLanguage: String? = null,
    val scoreFormat: String? = null,
    val rowOrder: String? = null,
    val profileColor: String? = null,
    val activityMergeTime: Int? = null,
    /** Map of status to AniList's `disabled` flag. */
    val disabledListActivity: Map<AniListListActivityStatus, Boolean>? = null
) {
    /**
     * Whether the change alters how lists or activity are shown, which means
     * cached list/detail/overview responses may no longer match the account.
     */
    fun affectsDisplayedData(): Boolean = listOf(
        displayAdultContent,
        includeAdultContentInSearch,
        includeAdultContentInQuickSearch,
        displayAdultActivities,
        titleLanguage,
        staffNameLanguage,
        scoreFormat,
        rowOrder,
        profileColor
    ).any { it != null }
}
