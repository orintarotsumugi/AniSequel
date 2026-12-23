/*
 * Adapted from Dantotsu (https://github.com/itsmechinmoy/Dantotsu) by
 * itsmechinmoy (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-23: expanded the demo fixture's anime/manga statistics to
 * mirror the extra `getUserStatistics()` distributions and per-row metric fields
 * used by the Stats tab. No upstream code was copied.
 */

package com.anisequel.data.repository

import com.anisequel.data.model.ActivityHistoryDay
import com.anisequel.data.model.AniListUserStats
import com.anisequel.data.model.AnimeStats
import com.anisequel.data.model.FavouriteCharacter
import com.anisequel.data.model.FavouriteCharacterConnection
import com.anisequel.data.model.FavouriteMediaConnection
import com.anisequel.data.model.FavouriteStaff
import com.anisequel.data.model.FavouriteStaffConnection
import com.anisequel.data.model.Favourites
import com.anisequel.data.model.FollowUser
import com.anisequel.data.model.ProfileActivity
import com.anisequel.data.model.ListScoreStats
import com.anisequel.data.model.MangaStats
import com.anisequel.data.model.MediaCoverImage
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTag
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.MessageNode
import com.anisequel.data.model.PersonImage
import com.anisequel.data.model.PersonName
import com.anisequel.data.model.ScoreAmount
import com.anisequel.data.model.StatusAmount
import com.anisequel.data.model.StudioConnection
import com.anisequel.data.model.StudioNode
import com.anisequel.data.model.UserAvatar
import com.anisequel.data.model.UserCountryStatistic
import com.anisequel.data.model.UserFormatStatistic
import com.anisequel.data.model.UserGenreStatistic
import com.anisequel.data.model.UserLengthStatistic
import com.anisequel.data.model.UserOverview
import com.anisequel.data.model.UserPersonNode
import com.anisequel.data.model.UserReleaseYearStatistic
import com.anisequel.data.model.UserScoreStatistic
import com.anisequel.data.model.UserStaffStatistic
import com.anisequel.data.model.UserStartYearStatistic
import com.anisequel.data.model.UserStatistics
import com.anisequel.data.model.UserStatusStatistic
import com.anisequel.data.model.UserStudioStatistic
import com.anisequel.data.model.UserTagStatistic
import com.anisequel.data.model.UserVoiceActorStatistic

/**
 * The demo profile screen's fixture.
 *
 * Separate from [DemoDataProvider] because the two change for different reasons:
 * that file is the missed-sequel graph - which shows are finished and which
 * sequels they lead to - and every entry in it exists to make a relation edge.
 * This one is a person's bio, list statistics and pinned favourites, which the
 * sequel walk never reads. Folding them together would mean editing the sequel
 * fixture to change a studio chip, and editing the sequel fixture to change a
 * chip is how the graph quietly stops testing what it was written to test.
 *
 * The numbers here are deliberately not consistent with [DemoDataProvider]'s
 * five-entry list. The list is a worked example of five franchises; a person with
 * 128 completed and 118 planned is what the screen is actually for, and a demo
 * whose statistics card said "5 completed" would read as the feature reporting
 * the wrong thing rather than as a small sample.
 */
object DemoProfileProvider {

    fun getDemoUserOverview(): UserOverview = UserOverview(
        id = DemoDataProvider.DEMO_VIEWER_ID,
        name = "OtakuExplorer",
        about = """
            ### How I rate

            * 10 / 10 — Peak fiction / personal favourite
            * 9 / 10 — Highly enjoyable and deeply satisfying
            * 8 / 10 — Solid entry, open to minor adjustments over time
            * 7 / 10 — Okay / decent watch
            * 6 & below — Not good. Completed purely out of commitment

            ### Leave a comment!

            I love hearing feedback. Tell me what you think of my list, or what
            you thought of anything I recommended.

            *You're always welcome here.*
        """.trimIndent(),
        siteUrl = "https://anilist.co/user/OtakuExplorer",
        avatar = UserAvatar(
            large = "https://s4.anilist.co/file/anilistcdn/character/large/b154587-n6onjReL2gwM.jpg",
            medium = "https://s4.anilist.co/file/anilistcdn/character/large/b154587-n6onjReL2gwM.jpg"
        ),
        bannerImage = "https://s4.anilist.co/file/anilistcdn/media/anime/banner/101922-YfZhKBUDDS6L.jpg",
        statistics = UserStatistics(
            // The distributions live here rather than in `stats` because that is
            // where the real query reads them now: the four `stats.favoured*`
            // fields answer HTTP 500 for the whole document. A fixture built on
            // the old shape would let the Stats tab pass its demo run while the
            // real request could not complete at all.
            anime = AnimeStats(
                count = 261,
                episodesWatched = 3842,
                minutesWatched = 92_208,
                meanScore = 84.0,
                formats = demoFormats(),
                statuses = demoAnimeStatuses(),
                scores = demoScoreStats(),
                lengths = demoLengths(),
                releaseYears = demoReleaseYears(),
                startYears = demoStartYears(),
                genres = demoGenres(),
                tags = demoTags(),
                countries = demoCountries(),
                voiceActors = demoVoiceActors(),
                staff = demoStaff(),
                studios = demoStudios()
            ),
            manga = MangaStats(
                count = 21,
                chaptersRead = 1_946,
                volumesRead = 188,
                meanScore = 89.0,
                formats = listOf(
                    UserFormatStatistic("MANGA", 16, 89.0, chaptersRead = 1_522),
                    UserFormatStatistic("ONE_SHOT", 3, 86.0, chaptersRead = 74),
                    UserFormatStatistic("NOVEL", 2, 92.0, chaptersRead = 350)
                ),
                statuses = listOf(
                    UserStatusStatistic("CURRENT", 13, 88.0, chaptersRead = 612),
                    UserStatusStatistic("COMPLETED", 8, 90.5, chaptersRead = 1_334)
                ),
                scores = listOf(
                    UserScoreStatistic(70, 2, 89.0, chaptersRead = 120),
                    UserScoreStatistic(80, 5, 87.0, chaptersRead = 510),
                    UserScoreStatistic(90, 8, 90.0, chaptersRead = 820),
                    UserScoreStatistic(100, 6, 92.0, chaptersRead = 496)
                ),
                lengths = listOf(
                    UserLengthStatistic("1-25", 7, 86.0, chaptersRead = 110),
                    UserLengthStatistic("26-100", 9, 89.0, chaptersRead = 620),
                    UserLengthStatistic("101+", 5, 92.0, chaptersRead = 1_216)
                ),
                releaseYears = listOf(
                    UserReleaseYearStatistic(2015, 2, 88.0, chaptersRead = 210),
                    UserReleaseYearStatistic(2019, 4, 87.0, chaptersRead = 430),
                    UserReleaseYearStatistic(2022, 6, 90.0, chaptersRead = 590),
                    UserReleaseYearStatistic(2024, 9, 91.0, chaptersRead = 716)
                ),
                startYears = listOf(
                    UserStartYearStatistic(2023, 4, 88.0, chaptersRead = 310),
                    UserStartYearStatistic(2024, 7, 90.0, chaptersRead = 680),
                    UserStartYearStatistic(2025, 8, 89.0, chaptersRead = 850),
                    UserStartYearStatistic(2026, 2, 90.0, chaptersRead = 106)
                ),
                genres = listOf(
                    UserGenreStatistic("Fantasy", 12, 90.0, chaptersRead = 1_280),
                    UserGenreStatistic("Action", 10, 86.0, chaptersRead = 1_020),
                    UserGenreStatistic("Romance", 8, 89.0, chaptersRead = 760),
                    UserGenreStatistic("Comedy", 7, 84.0, chaptersRead = 520)
                ),
                tags = listOf(
                    UserTagStatistic(MediaTag(id = 1, name = "Male Protagonist"), 12, 88.0, chaptersRead = 1_100),
                    UserTagStatistic(MediaTag(id = 5, name = "Magic"), 8, 90.0, chaptersRead = 820)
                ),
                countries = listOf(
                    UserCountryStatistic("JP", 18, 89.0, chaptersRead = 1_700),
                    UserCountryStatistic("KR", 2, 87.0, chaptersRead = 180),
                    UserCountryStatistic("CN", 1, 88.0, chaptersRead = 66)
                ),
                staff = listOf(
                    UserStaffStatistic(UserPersonNode(1, PersonName(full = "Tatsuki Fujimoto")), 4, 91.0, chaptersRead = 430),
                    UserStaffStatistic(UserPersonNode(2, PersonName(full = "Hajime Isayama")), 3, 90.0, chaptersRead = 420)
                )
            )
        ),
        createdAt = 1_587_561_600,
        updatedAt = 1_762_000_000,
        stats = demoStats(),
        favourites = Favourites(
            anime = FavouriteMediaConnection(
                nodes = listOf(
                    favourite(101922, "Demon Slayer: Kimetsu no Yaiba", "TV", "FINISHED", 84,
                        "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx101922-WBsBl0ClmgLd.jpg"),
                    favourite(154587, "Frieren: Beyond Journey's End", "TV", "FINISHED", 91,
                        "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx154587-n6onjReL2gwM.jpg"),
                    favourite(113415, "Jujutsu Kaisen", "TV", "FINISHED", 86,
                        "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx113415-Yf3QlMhCyczL.jpg"),
                    favourite(20605, "Spy x Family", "TV", "FINISHED", 80,
                        "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx20605-4RA8h8JiqdPU.jpg"),
                    favourite(20958, "Haibane Renmei", "TV", "FINISHED", 82,
                        "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx20958-HuFJyr54Mmir.jpg")
                )
            ),
            manga = FavouriteMediaConnection(
                nodes = listOf(
                    favourite(30013, "Black Clover", "MANGA", "FINISHED", 78,
                        "https://s4.anilist.co/file/anilistcdn/media/manga/cover/large/bx30013-tXMKBoU8Xfqu.jpg"),
                    favourite(109660, "Tokyo Ghoul", "MANGA", "FINISHED", 79,
                        "https://s4.anilist.co/file/anilistcdn/media/manga/cover/large/bx109660-qBTByh7YC0VE.jpg"),
                    favourite(11061, "Hunter x Hunter", "MANGA", "FINISHED", 90,
                        "https://s4.anilist.co/file/anilistcdn/media/manga/cover/large/bx11061-f8ItEwX3XDNM.jpg")
                )
            ),
            characters = FavouriteCharacterConnection(
                nodes = listOf(
                    character(151317, "Rintarou Tsumugi", 78_430,
                        "https://s4.anilist.co/file/anilistcdn/character/large/bx151317-K0O2xt5vGxAg.png"),
                    character(128670, "Kaoruko Waguri", 41_220,
                        "https://s4.anilist.co/file/anilistcdn/character/large/bx128670-MNBqHFn6V1Fr.png"),
                    character(134588, "Gabimaru", 22_870,
                        "https://s4.anilist.co/file/anilistcdn/character/large/bx134588-2L0GmfjRTJmq.png"),
                    character(140602, "Hitori Gotou", 19_004,
                        "https://s4.anilist.co/file/anilistcdn/character/large/bx140602-1S2RZgQJHscV.png"),
                    character(135781, "Subaru Natsuki", 17_665,
                        "https://s4.anilist.co/file/anilistcdn/character/large/bx135781-FhHDmSBLVoSp.png")
                )
            ),
            staff = FavouriteStaffConnection(
                nodes = listOf(
                    staff(112401, "Saka Mikami", listOf("Director"), 4_812,
                        "https://s4.anilist.co/file/anilistcdn/staff/large/bx112401-BIkOAtW2o0Qv.png"),
                    staff(109733, "Yuuji Kaku", listOf("Story & Art"), 9_140,
                        "https://s4.anilist.co/file/anilistcdn/staff/large/bx109733-MiEQqR0mX6Oz.png"),
                    staff(113352, "Mika Yamamori", listOf("Art Director"), 2_276,
                        "https://s4.anilist.co/file/anilistcdn/staff/large/bx113352-8p2pXQ2xK4nJ.png")
                )
            ),
            studios = StudioConnection(
                listOf(
                    StudioNode(569, "MAPPA", isAnimationStudio = true),
                    StudioNode(805, "CloverWorks", isAnimationStudio = true),
                    StudioNode(43, "ufotable", isAnimationStudio = true),
                    StudioNode(11, "Madhouse", isAnimationStudio = true)
                )
            )
        )
    )

    /**
     * A recent activity feed, newest first.
     *
     * Relative timestamps rather than fixed ones, for the same reason
     * [com.anisequel.data.repository.DemoDataProvider.daysAgo] is: a fixture
     * pinned to 2024 would say "2 years ago" forever and the feed would look
     * broken. The `MediaNode` ids are the real AniList ids of the demo shows, so
     * tapping a card opens something that exists.
     */
    fun getDemoActivity(): List<ProfileActivity> = listOf(
        activity(1, 100465, "completed", null, hoursAgo(2), likes = 8, replies = 0),
        activity(2, 142329, "current", "7", hoursAgo(9), likes = 3, replies = 1),
        // A text post, the other half of `ActivityUnion`. The feed asked AniList
        // for list updates only for its whole first life, so this card shape had
        // no offline path; without this row the demo would keep proving that a
        // feed of list updates still works and nothing about the posts it used
        // to hide. Markdown on purpose - the body goes through the same parser
        // as the bio.
        ProfileActivity(
            id = 10,
            text = "Seasonal check-in: **Frieren** is still the best thing airing, " +
                "and nobody can tell me otherwise. What is everyone else watching?",
            createdAt = (System.currentTimeMillis() / 1000 - hoursAgo(20)).toInt(),
            likeCount = 6,
            replyCount = 2
        ),
        activity(3, 154587, "planning", null, hoursAgo(26), likes = 1, replies = 0),
        activity(4, 113415, "completed", null, hoursAgo(31), likes = 12, replies = 4),
        activity(5, 20605, "current", "22", hoursAgo(50), likes = 2, replies = 0),
        activity(6, 20958, "paused", "5", hoursAgo(74), likes = 0, replies = 0),
        // A manga entry, and the only one in this fixture. The feed's type chip and
        // its "Chapter N" wording have no other offline path - every other row here
        // is an anime, so without this the demo would show the anime branch twice
        // and the manga branch never, which is exactly how a manga regression ships
        // unnoticed.
        activity(9, 30013, "current", "42", hoursAgo(96), likes = 4, replies = 0),
        activity(7, 164212, "completed", null, hoursAgo(120), likes = 5, replies = 1),
        // The same show as row 4, dropped earlier. Two rows on one media is the
        // normal case for a feed - watched, then completed - and it is why the
        // list is keyed on the activity id rather than the media id.
        activity(8, 113415, "dropped", null, hoursAgo(168), likes = 0, replies = 0)
    )

    /**
     * Followers and following, as other real AniList accounts.
     *
     * Real usernames on purpose: tapping one of these opens that person's actual
     * profile, and a demo whose grid of faces opened an error screen would make
     * the Social tab look broken rather than demonstrate it.
     */
    fun getDemoFollowers(): List<FollowUser> = listOf(
        FollowUser(2, "matchai", avatarFor("b2-2qclWjtFUXkI")),
        FollowUser(7, "jamiejakov", avatarFor("b7-1yTxkLdGnfdO")),
        FollowUser(12, "JesterOW", avatarFor("b12-QwPnKlEbrFGf")),
        FollowUser(100, "GuardianLettuce", avatarFor("b100-1yTxkLdGnfdO")),
        FollowUser(41457, "shujinkou", avatarFor("b41457-1yTxkLdGnfdO"))
    )

    fun getDemoFollowing(): List<FollowUser> = listOf(
        FollowUser(12, "JesterOW", avatarFor("b12-QwPnKlEbrFGf")),
        FollowUser(100, "GuardianLettuce", avatarFor("b100-1yTxkLdGnfdO")),
        FollowUser(1535, "smkybear15", avatarFor("b1535-1yTxkLdGnfdO"))
    )

    /**
     * The friends feed: activity attributed to the accounts the demo follows.
     *
     * The rows are [getDemoActivity]'s, copied with a `user` attached rather
     * than written out again: the friends tab's only visual difference is whose
     * name sits on the card, and sharing the rows means a card change is
     * exercised by both feeds without a second fixture to keep in step.
     *
     * Authors cycle through [getDemoFollowing] so every followed account shows
     * up. The ids stay as they are - each feed is its own list, and ids only
     * have to be unique within one.
     */
    fun getDemoFollowingActivity(): List<ProfileActivity> {
        val authors = getDemoFollowing()
        return getDemoActivity().mapIndexed { index, activity ->
            activity.copy(user = authors[index % authors.size])
        }
    }

    /**
     * Received and sent messages in one list, as the inbox and the sent page
     * would each answer.
     *
     * Both directions are present on purpose: the Messages tab exists to tell
     * them apart, and a fixture with one direction would make every filter chip
     * draw the same list. `messengerId` and `recipientId` are what decide that -
     * the demo viewer's id is [DemoDataProvider.DEMO_VIEWER_ID], the same one
     * [getDemoUserOverview] reports. The bodies are Markdown, one with an
     * AniList spoiler block, because the tab renders them with the same parser
     * as the bio.
     */
    fun getDemoMessages(): List<MessageNode> {
        val viewer = DemoDataProvider.getDemoViewer()
        val me = FollowUser(viewer.id, viewer.name, viewer.avatar)
        val following = getDemoFollowing()
        val jester = following[0]
        val lettuce = following[1]
        val smky = following[2]

        fun message(
            id: Int,
            from: FollowUser,
            to: FollowUser,
            body: String,
            ageMinutes: Long,
            likes: Int = 0,
            replies: Int = 0
        ) = MessageNode(
            id = id,
            message = body,
            isPrivate = true,
            createdAt = (System.currentTimeMillis() / 1000 - ageMinutes * 60L).toInt(),
            likeCount = likes,
            replyCount = replies,
            recipientId = to.id,
            messengerId = from.id,
            recipient = to,
            messenger = from
        )

        return listOf(
            message(
                5001, jester, me,
                "yo, did you finish *Frieren* yet? That last episode destroyed me.",
                ageMinutes = 190, likes = 1
            ),
            message(
                5002, me, jester,
                "Finished it last night. The funeral scene... had to pause it for a minute.",
                ageMinutes = 175
            ),
            message(
                5003, lettuce, me,
                "Your tier list is a war crime. Putting **Haibane Renmei** below JJK is not real.",
                ageMinutes = 61, replies = 2
            ),
            message(
                5004, me, lettuce,
                "Haibane Renmei is a mood, JJK is a sugar rush. They are not the same food group.",
                ageMinutes = 44, likes = 2
            ),
            message(
                5005, smky, me,
                "Seasonal check-in: are you picking anything up this season, or is it backlog-only again?",
                ageMinutes = 12
            ),
            message(
                5006, me, smky,
                "Backlog-only. I have 114 planned shows and ~!absolutely no self-control!~.",
                ageMinutes = 6
            )
        )
    }

    private fun avatarFor(hash: String) = UserAvatar(
        medium = "https://s4.anilist.co/file/anilistcdn/user/avatar/medium/$hash.png",
        large = "https://s4.anilist.co/file/anilistcdn/user/avatar/large/$hash.png"
    )

    /**
     * The explicit [index] is the activity id.
     *
     * Derived from the media id and the age instead, the two rows for the same show
     * would collide - and the feed is a `LazyColumn` keyed on that id, which throws
     * on a duplicate key rather than quietly drawing one row.
     */
    private fun activity(
        index: Int,
        mediaId: Int,
        status: String,
        progress: String?,
        createdAtSecondsAgo: Long,
        likes: Int,
        replies: Int
    ): ProfileActivity = ProfileActivity(
        id = index,
        status = status,
        progress = progress,
        createdAt = (System.currentTimeMillis() / 1000 - createdAtSecondsAgo).toInt(),
        likeCount = likes,
        replyCount = replies,
        media = demoMediaFor(mediaId)
    )

    private fun hoursAgo(hours: Long): Long = hours * 60L * 60L

    /**
     * The aggregate statistics block.
     *
     * Deliberately the *same* [stats] shape the real query reads, deprecated
     * field and all - the demo is the only place this screen's statistics are
     * ever exercised end to end without a session, and a fixture built on
     * anything else would not have caught a change to that block.
     *
     * The counts are internally consistent with the Status Distribution and add
     * up to the 261 in `statistics.anime.count`, because a Stats tab whose own
     * cards disagree with each other is worse than an empty one.
     */
    private fun demoStats() = AniListUserStats(
        watchedTime = 92_208,
        chaptersRead = 1_946,
        activityHistory = demoActivityHistory(),
        animeStatusDistribution = listOf(
            StatusAmount("CURRENT", 7),
            StatusAmount("COMPLETED", 128),
            StatusAmount("PAUSED", 8),
            StatusAmount("DROPPED", 4),
            StatusAmount("PLANNING", 114)
        ),
        mangaStatusDistribution = listOf(
            StatusAmount("CURRENT", 13),
            StatusAmount("COMPLETED", 8)
        ),
        animeScoreDistribution = demoScoreDistribution(),
        animeListScores = ListScoreStats(meanScore = 84, standardDeviation = 18),
        mangaListScores = ListScoreStats(meanScore = 89, standardDeviation = 12)
    )

    /** Format tallies, in the shape `statistics.anime.formats` answers. */
    private fun demoFormats() = listOf(
        UserFormatStatistic("TV", 104, 84.0, minutesWatched = 62_400L),
        UserFormatStatistic("MOVIE", 21, 88.0, minutesWatched = 2_520L),
        UserFormatStatistic("ONA", 6, 79.0, minutesWatched = 1_440L),
        UserFormatStatistic("SPECIAL", 4, 71.0, minutesWatched = 360L)
    )

    private fun demoAnimeStatuses() = listOf(
        UserStatusStatistic("CURRENT", 7, 80.0, minutesWatched = 2_100L),
        UserStatusStatistic("COMPLETED", 128, 84.5, minutesWatched = 76_800L),
        UserStatusStatistic("PAUSED", 8, 79.0, minutesWatched = 3_500L),
        UserStatusStatistic("DROPPED", 4, 65.0, minutesWatched = 1_800L),
        UserStatusStatistic("PLANNING", 114, 0.0, minutesWatched = 0L)
    )

    private fun demoScoreStats() = listOf(
        UserScoreStatistic(50, 2, 72.0, minutesWatched = 480L),
        UserScoreStatistic(60, 5, 70.0, minutesWatched = 1_400L),
        UserScoreStatistic(70, 11, 74.0, minutesWatched = 3_600L),
        UserScoreStatistic(75, 6, 78.0, minutesWatched = 2_200L),
        UserScoreStatistic(80, 14, 82.0, minutesWatched = 5_100L),
        UserScoreStatistic(85, 9, 86.0, minutesWatched = 3_300L),
        UserScoreStatistic(90, 26, 91.0, minutesWatched = 9_800L),
        UserScoreStatistic(95, 12, 94.0, minutesWatched = 4_600L),
        UserScoreStatistic(100, 34, 97.0, minutesWatched = 12_400L)
    )

    private fun demoLengths() = listOf(
        UserLengthStatistic("1-12", 42, 82.0, minutesWatched = 3_100L),
        UserLengthStatistic("13-24", 96, 85.0, minutesWatched = 14_400L),
        UserLengthStatistic("25-48", 58, 84.0, minutesWatched = 20_000L),
        UserLengthStatistic("49+", 25, 86.0, minutesWatched = 17_500L)
    )

    /** Release-year tallies, in the shape `statistics.anime.releaseYears` answers. */
    private fun demoReleaseYears() = listOf(
        UserReleaseYearStatistic(2006, 1, 72.0, minutesWatched = 300L),
        UserReleaseYearStatistic(2009, 1, 68.0, minutesWatched = 340L),
        UserReleaseYearStatistic(2011, 1, 81.0, minutesWatched = 360L),
        UserReleaseYearStatistic(2013, 2, 75.0, minutesWatched = 690L),
        UserReleaseYearStatistic(2014, 4, 88.0, minutesWatched = 1_420L),
        UserReleaseYearStatistic(2015, 3, 71.0, minutesWatched = 1_050L),
        UserReleaseYearStatistic(2016, 5, 90.0, minutesWatched = 1_760L),
        UserReleaseYearStatistic(2017, 2, 66.0, minutesWatched = 700L),
        UserReleaseYearStatistic(2018, 5, 84.0, minutesWatched = 1_780L),
        UserReleaseYearStatistic(2019, 9, 77.0, minutesWatched = 3_200L),
        UserReleaseYearStatistic(2020, 6, 92.0, minutesWatched = 2_140L),
        UserReleaseYearStatistic(2021, 12, 79.0, minutesWatched = 4_300L),
        UserReleaseYearStatistic(2022, 17, 85.0, minutesWatched = 6_100L),
        UserReleaseYearStatistic(2023, 20, 73.0, minutesWatched = 7_200L),
        UserReleaseYearStatistic(2024, 16, 88.0, minutesWatched = 5_800L),
        UserReleaseYearStatistic(2025, 12, 69.0, minutesWatched = 4_300L),
        UserReleaseYearStatistic(2026, 20, 82.0, minutesWatched = 7_200L)
    )

    private fun demoStartYears() = listOf(
        UserStartYearStatistic(2021, 8, 80.0, minutesWatched = 2_600L),
        UserStartYearStatistic(2022, 24, 83.0, minutesWatched = 8_200L),
        UserStartYearStatistic(2023, 56, 85.0, minutesWatched = 19_800L),
        UserStartYearStatistic(2024, 72, 84.0, minutesWatched = 25_400L),
        UserStartYearStatistic(2025, 68, 85.0, minutesWatched = 24_100L),
        UserStartYearStatistic(2026, 33, 82.0, minutesWatched = 12_100L)
    )

    /** Genre tallies. `minutesWatched` is what the old `timeWatched` carried. */
    private fun demoGenres() = listOf(
        UserGenreStatistic("Action", 96, 78.0, 38_040L),
        UserGenreStatistic("Fantasy", 74, 85.0, 27_210L),
        UserGenreStatistic("Adventure", 61, 82.0, 24_880L),
        UserGenreStatistic("Romance", 44, 88.0, 12_400L),
        UserGenreStatistic("Comedy", 39, 71.0, 9_120L),
        UserGenreStatistic("Drama", 33, 90.0, 14_600L)
    )

    /** Tag tallies, with the tag objects the chart labels from. */
    private fun demoTags() = listOf(
        UserTagStatistic(MediaTag(id = 1, name = "Male Protagonist"), 88, 74.0, minutesWatched = 29_000L),
        UserTagStatistic(MediaTag(id = 2, name = "Female Protagonist"), 61, 81.0, minutesWatched = 21_000L),
        UserTagStatistic(MediaTag(id = 3, name = "Ensemble Cast"), 44, 86.0, minutesWatched = 15_000L),
        UserTagStatistic(MediaTag(id = 4, name = "Isekai"), 39, 68.0, minutesWatched = 12_000L)
    )

    private fun demoCountries() = listOf(
        UserCountryStatistic("JP", 228, 84.0, minutesWatched = 80_100L),
        UserCountryStatistic("CN", 18, 80.0, minutesWatched = 6_400L),
        UserCountryStatistic("US", 9, 79.0, minutesWatched = 3_200L),
        UserCountryStatistic("KR", 6, 83.0, minutesWatched = 2_500L)
    )

    private fun demoVoiceActors() = listOf(
        UserVoiceActorStatistic(UserPersonNode(101, PersonName(full = "Kana Hanazawa")), 22, 85.0, minutesWatched = 8_200L),
        UserVoiceActorStatistic(UserPersonNode(102, PersonName(full = "Yuichi Nakamura")), 18, 84.0, minutesWatched = 6_900L),
        UserVoiceActorStatistic(UserPersonNode(103, PersonName(full = "Saori Hayami")), 15, 86.0, minutesWatched = 5_400L),
        UserVoiceActorStatistic(UserPersonNode(104, PersonName(full = "Tomokazu Sugita")), 12, 83.0, minutesWatched = 4_800L)
    )

    private fun demoStaff() = listOf(
        UserStaffStatistic(UserPersonNode(201, PersonName(full = "Hayao Miyazaki")), 8, 89.0, minutesWatched = 3_100L),
        UserStaffStatistic(UserPersonNode(202, PersonName(full = "Yoko Kanno")), 7, 88.0, minutesWatched = 2_600L),
        UserStaffStatistic(UserPersonNode(203, PersonName(full = "Hiroyuki Imaishi")), 6, 86.0, minutesWatched = 2_300L),
        UserStaffStatistic(UserPersonNode(204, PersonName(full = "Akiyuki Shinbo")), 5, 84.0, minutesWatched = 1_900L)
    )

    private fun demoStudios() = listOf(
        UserStudioStatistic(StudioNode(id = 1, name = "MAPPA"), 21, 85.0, minutesWatched = 8_900L),
        UserStudioStatistic(StudioNode(id = 2, name = "ufotable"), 16, 87.0, minutesWatched = 6_700L),
        UserStudioStatistic(StudioNode(id = 3, name = "Madhouse"), 14, 86.0, minutesWatched = 5_600L),
        UserStudioStatistic(StudioNode(id = 4, name = "Kyoto Animation"), 11, 90.0, minutesWatched = 4_300L)
    )

    /**
     * A year of daily activity at AniList's own intensity levels.
     *
     * Generated rather than written out because 365 literal lines would be
     * unreadable and untestable, and because the levels have to look plausible -
     * a heatmap where every day is level 1 is a demo of an empty screen.
     */
    private fun demoActivityHistory(): List<ActivityHistoryDay> {
        val today = java.time.LocalDate.now()
        return (364 downTo 0).map { daysBack ->
            val date = today.minusDays(daysBack.toLong())
            val amount = activityAmountFor(daysBack, date.dayOfWeek.value)
            ActivityHistoryDay(
                date = date.atStartOfDay(java.time.ZoneOffset.UTC).toEpochSecond().toInt(),
                amount = amount,
                // AniList's levels run 1 to 7.
                level = when {
                    amount == 0 -> 0
                    amount < 2 -> 1
                    amount < 5 -> 3
                    amount < 9 -> 5
                    else -> 7
                }
            )
        }
    }

    /** Weekends and the run-up to them are busier, which is what makes a grid legible. */
    private fun activityAmountFor(daysBack: Int, dayOfWeek: Int): Int {
        if (daysBack > 300 && daysBack % 3 != 0) return 0
        val weekdayBoost = if (dayOfWeek == 6 || dayOfWeek == 7) 2 else 0
        return (daysBack * 7 % 9) + weekdayBoost
    }

    private fun demoScoreDistribution() = listOf(
        ScoreAmount(50, 2), ScoreAmount(60, 5), ScoreAmount(70, 11), ScoreAmount(75, 6),
        ScoreAmount(80, 14), ScoreAmount(85, 9), ScoreAmount(90, 26), ScoreAmount(95, 12),
        ScoreAmount(100, 34)
    )

    private fun demoMediaFor(mediaId: Int): MediaNode = when (mediaId) {
        100465 -> MediaNode(
            id = 100465,
            type = "ANIME",
            title = MediaTitle(english = "Attack on Titan: The Roar of Awakening"),
            format = "MOVIE",
            episodes = 1,
            coverImage = MediaCoverImage(large = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx100465-ivKS0RqXg5dI.png")
        )
        142329 -> MediaNode(
            id = 142329,
            type = "ANIME",
            title = MediaTitle(english = "Demon Slayer: Entertainment District Arc"),
            format = "TV",
            episodes = 11,
            coverImage = MediaCoverImage(large = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx142329-3L1p5rR0kZ0H.jpg")
        )
        154587 -> MediaNode(
            id = 154587,
            type = "ANIME",
            title = MediaTitle(english = "Frieren: Beyond Journey's End"),
            format = "TV",
            episodes = 28,
            coverImage = MediaCoverImage(large = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx154587-n6onjReL2gwM.jpg")
        )
        113415 -> MediaNode(
            id = 113415,
            type = "ANIME",
            title = MediaTitle(english = "Jujutsu Kaisen"),
            format = "TV",
            episodes = 24,
            coverImage = MediaCoverImage(large = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx113415-Yf3QlMhCyczL.jpg")
        )
        20605 -> MediaNode(
            id = 20605,
            type = "ANIME",
            title = MediaTitle(english = "Spy x Family"),
            format = "TV",
            episodes = 25,
            coverImage = MediaCoverImage(large = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx20605-4RA8h8JiqdPU.jpg")
        )
        20958 -> MediaNode(
            id = 20958,
            type = "ANIME",
            title = MediaTitle(english = "Haibane Renmei"),
            format = "TV",
            episodes = 12,
            coverImage = MediaCoverImage(large = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx20958-HuFJyr54Mmir.jpg")
        )
        // The one manga in the feed. `type = "MANGA"` is what the card reads to
        // label it, and it is also what makes the row say "Chapter 42" instead of
        // "Episode 42" - so both the chip and the wording are pinned by one row.
        // No `episodes`, deliberately: a manga has none, and the card must not
        // print "Chapter 42 of null".
        30013 -> MediaNode(
            id = 30013,
            type = "MANGA",
            title = MediaTitle(english = "Black Clover"),
            format = "MANGA",
            coverImage = MediaCoverImage(large = "https://s4.anilist.co/file/anilistcdn/media/manga/cover/large/bx30013-tXMKBoU8Xfqu.jpg")
        )
        else -> MediaNode(
            id = 164212,
            type = "ANIME",
            title = MediaTitle(english = "Blue Box"),
            format = "TV",
            episodes = 25,
            coverImage = MediaCoverImage(large = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx164212-1yTxkLdGnfdO.png")
        )
    }

    private fun favourite(
        id: Int,
        title: String,
        format: String,
        status: String,
        score: Int,
        cover: String
    ): MediaNode = MediaNode(
        id = id,
        title = MediaTitle(english = title, romaji = title),
        type = if (format.equals("MANGA", ignoreCase = true) || format.equals("NOVEL", ignoreCase = true) || format.equals("ONE_SHOT", ignoreCase = true)) "MANGA" else "ANIME",
        format = format,
        status = status,
        averageScore = score,
        coverImage = MediaCoverImage(large = cover)
    )

    private fun character(id: Int, name: String, favourites: Int, image: String) =
        FavouriteCharacter(
            id = id,
            name = PersonName(full = name),
            image = PersonImage(large = image),
            favourites = favourites,
            siteUrl = "https://anilist.co/character/$id"
        )

    private fun staff(id: Int, name: String, roles: List<String>, favourites: Int, image: String) =
        FavouriteStaff(
            id = id,
            name = PersonName(full = name),
            image = PersonImage(large = image),
            primaryOccupations = roles,
            favourites = favourites,
            siteUrl = "https://anilist.co/staff/$id"
        )
}