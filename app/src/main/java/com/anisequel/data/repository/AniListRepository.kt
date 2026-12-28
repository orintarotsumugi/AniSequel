package com.anisequel.data.repository

import com.anisequel.data.model.AccountOptionsPatch
import com.anisequel.data.model.ActivityDetail
import com.anisequel.data.model.ActivityLikeState
import com.anisequel.data.model.AniListAccountOptions
import com.anisequel.data.model.ActivityReply
import com.anisequel.data.model.ActivityReplyWindow
import com.anisequel.data.model.CharacterProfile
import com.anisequel.data.model.EntityPreview
import com.anisequel.data.model.EntityPreviewKey
import com.anisequel.data.model.FavouriteSubject
import com.anisequel.data.model.FollowUser
import com.anisequel.data.model.ProfileActivity
import com.anisequel.data.model.MediaCover
import com.anisequel.data.model.MediaCoverKey
import com.anisequel.data.model.MediaEntryEdit
import com.anisequel.data.model.MediaFriend
import com.anisequel.data.model.MediaListCollection
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRecommendationPage
import com.anisequel.data.model.MediaSearchType
import com.anisequel.data.model.MessageNode
import com.anisequel.data.model.NotificationPage
import com.anisequel.data.model.SimpleMediaListEntry
import com.anisequel.data.model.StaffProfile
import com.anisequel.data.model.StudioNode
import com.anisequel.data.model.ThreadCommentPage
import com.anisequel.data.model.ThreadNode
import com.anisequel.data.model.UserActivityPage
import com.anisequel.data.model.UserMessagesPage
import com.anisequel.data.model.UserOverview
import com.anisequel.data.model.ViewerProfile
import com.anisequel.data.network.ApiReachability
import com.anisequel.data.network.ApiStatusSnapshot
import com.anisequel.domain.recommend.RecommendationCandidateRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

interface AniListRepository {
    /**
     * Bumped every time a write changes the viewer's lists.
     *
     * A write made on one screen is invisible to a screen that already loaded
     * its data: the repository drops its caches, but `UserActivityViewModel` has
     * its pages in its own state and the Activity tab is *not* refetched when it
     * is re-entered (that is the pagination guard). So planning a title from the
     * dashboard left the Activity feed claiming nothing had happened until the
     * profile was closed and reopened.
     *
     * The same gap has a second reader: the Library and profile pages keep the
     * list they painted, and a write made from the entry editor is on the server
     * before the next pull. Finishing a show there left its row under Currently
     * Watching until the grid was pulled down, while the dashboard's copy of the
     * same title was right within the second. `UserOverviewViewModel` follows
     * this too - see `watchListMutations` - which is what makes the two screens
     * agree.
     *
     * A counter rather than an event: there is no replay, no queue, and a
     * collector that starts late reads the current value instead of missing the
     * write. [AniListRepositoryImpl] overrides it; the demo and test doubles keep
     * this never-changing flow, so nothing can depend on a signal they do not
     * send.
     */
    val listMutationVersion: StateFlow<Long> get() = IdleListMutations

    suspend fun getViewer(): Result<ViewerProfile>
    suspend fun getUserByName(userName: String): Result<ViewerProfile>

    /**
     * Asks AniList "are you there?" with the smallest possible query and reports
     * what came back.
     *
     * A default, not an abstract member: the demo repository and the test
     * doubles have no network to probe, and forcing them to implement this
     * would give every one of them a method that lies. They report [UNKNOWN],
     * which is the truth for them - "nothing was checked" - and the UI already
     * treats that as a non-verdict.
     *
     * [AniListRepositoryImpl] measures the round trip so the UI can distinguish
     * "reachable" from "reachable but painfully slow", which is the difference
     * between "wait" and "something is wrong on their side".
     */
    suspend fun checkApiReachability(): ApiStatusSnapshot = ApiStatusSnapshot(ApiReachability.UNKNOWN)
    /**
     * The user's full anime list.
     *
     * [forceRefresh] skips the short-lived response cache and re-asks AniList.
     * It exists because a cache that every caller can bypass is not a cache, it
     * is a stale-data generator: pull-to-refresh went through the cached copy
     * and silently did nothing, which is the exact opposite of what the gesture
     * promises. Default values live here and not on the overrides, which is
     * where Kotlin requires them for an interface method.
     */
    suspend fun getUserAnimeList(
        userId: Int,
        forceRefresh: Boolean = false
    ): Result<MediaListCollection>

    /**
     * The anime list with the tag, studio and source fields the taste profile reads.
     *
     * A separate read from [getUserAnimeList] on purpose: those fields are
     * expensive once per entry, and the dashboard's list is fetched on every
     * profile open. Only library-built recommendations need them.
     */
    suspend fun getRecommendationLibrary(userId: Int): Result<MediaListCollection> =
        unsupported("getRecommendationLibrary")

    /**
     * Every PLANNING entry of [mediaType] for [userId], in one complete walk.
     *
     * Unlike [getUserAnimeList] this does not return a collection grouped by
     * status: Next Up only ever wants Planning, and asking AniList for it server
     * side means a large Completed list is never downloaded. The nodes carry
     * `description` and `tags`, which the shared list query omits.
     *
     * A failure on any page fails the whole result. Returning the pages that
     * happened to arrive would show a Planning list missing its tail as though
     * the reader had deleted those titles, so partial success is not represented.
     *
     * [forceRefresh] bypasses the short-lived memory cache, like the list reads.
     */
    suspend fun getPlanningMedia(
        userId: Int,
        mediaType: String,
        forceRefresh: Boolean = false
    ): Result<List<MediaNode>> = unsupported("getPlanningMedia")

    /**
     * Cover art for several media, in **one** request.
     *
     * Batched because AniList is currently degraded to 30 requests a minute and a
     * bio with a dozen AniList links would otherwise spend a dozen of them
     * before the reader had scrolled. Keys already cached cost nothing, and this
     * returns the known ones without a round trip when the batch is entirely
     * satisfied.
     *
     * Keyed by [MediaCoverKey] rather than by a bare id, because an id is only
     * unique *within* a media type and `anilist.co/anime/1` and
     * `anilist.co/manga/1` are different shows. Keying on the id alone makes the
     * two cards share one poster, which looks correct and is not.
     *
     * The title comes back beside the URL in the same response. A media AniList
     * does not serve, or one with no cover, is simply absent from the map - the
     * caller draws a placeholder rather than treating it as an error.
     */
    suspend fun getMediaCovers(keys: List<MediaCoverKey>): Result<Map<MediaCoverKey, MediaCover>> =
        unsupported("getMediaCovers")

    /**
     * Names and portraits for the character, staff and studio links in a document.
     *
     * Batched for the same reason as [getMediaCovers]: a favourites hall can link
     * twenty entities, and AniList allows roughly thirty requests a minute. The
     * answer is decoration, not content - a key with no entry is simply absent
     * from the map and its card keeps the label it was written with - so a partial
     * answer is a success and only a wholly refused document is a failure.
     *
     * Separate from [getMediaCovers] because the ids live in different namespaces
     * and the lookups have different shapes (see [EntityPreviewKey]), not because
     * callers should have to think about it: the markdown renderer resolves both
     * through the same composition-local plumbing.
     */
    suspend fun getEntityPreviews(
        keys: List<EntityPreviewKey>
    ): Result<Map<EntityPreviewKey, EntityPreview>> = unsupported("getEntityPreviews")

    /** As [getUserAnimeList], for a profile looked up by name. */
    suspend fun getUserAnimeListByUsername(
        userName: String,
        forceRefresh: Boolean = false
    ): Result<MediaListCollection>

    /**
     * The user's manga list, for the Library page.
     *
     * Fetched only when somebody actually filters the Library to manga, unlike
     * the anime list which a profile opens with because the Stats tab needs it.
     */
    suspend fun getUserMangaList(
        userId: Int,
        forceRefresh: Boolean = false
    ): Result<MediaListCollection> = unsupported("getUserMangaList")

    /**
     * A few manga on the viewer's list, for Home's Manga shortcut.
     *
     * A page of `mediaList` rows rather than the full collection: the shortcut
     * needs covers, and the Library intentionally defers the manga download until
     * the reader opens that tab. An empty list means the account has no manga,
     * which is a real answer and leaves the card as a styled placeholder.
     *
     * A list rather than one node because the card shows a cover from the
     * reader's own shelf on each visit: one poster forever made the shortcut look
     * like a fixed illustration instead of a door into their list.
     */
    suspend fun getUserMangaPreviews(userId: Int): Result<List<MediaNode>> =
        unsupported("getUserMangaPreviews")

    /**
     * One popular anime drawn from a random page of the catalogue, for Home.
     *
     * The Anime List card used to take its cover from the reader's own list, which
     * meant the newest account saw the same three posters as the Settings preview
     * and the card could be empty on a first load. This asks AniList for one node
     * with both a portrait cover and a wide banner, so the Anime List and Other
     * cards can share one request and still show a different piece of artwork on
     * each visit.
     *
     * Null is an answer: a page past the end of the catalogue comes back empty,
     * and the caller draws the themed placeholder rather than claiming a failure.
     * A default that refuses, like every optional read here, because the demo and
     * the test doubles have no catalogue to draw from.
     */
    suspend fun getRandomAnimeArtwork(): Result<MediaNode?> =
        unsupported("getRandomAnimeArtwork")

    /**
     * Description, banner and studio for one entry, fetched on demand because
     * the list query omits them (they are only rendered for the entry the user
     * opens, and asking for them up front makes AniList fail on large lists).
     */
    suspend fun getMediaDetail(mediaId: Int, mediaType: String? = null): Result<MediaNode>

    /**
     * The relations and season facts for many same-medium media in one batch.
     *
     * Used by the watch order to walk a complete franchise without spending one
     * request per season; keyed by id because [mediaType] fixes the namespace.
     * A default that refuses, like every optional read, so demo and test doubles
     * keep their existing single-title path.
     */
    suspend fun getMediaRelationGraph(
        mediaType: String,
        mediaIds: List<Int>
    ): Result<List<MediaNode>> = unsupported("getMediaRelationGraph")

    /**
     * One more page of a title's AniList recommendations.
     *
     * The detail response carries the first twelve edges, because that is what
     * one page open costs beside its cast and staff. This asks for the rest on
     * demand when a reader reaches the end of the row; it deliberately does not
     * touch the detail cache, because appending twelve edges is not a reason to
     * refetch a synopsis and a cast list.
     *
     * Defaulted to refuse like every other optional read, so a demo or test double
     * keeps compiling and the row simply stops at the first page.
     */
    suspend fun getMediaRecommendations(
        mediaId: Int,
        mediaType: String?,
        page: Int,
        perPage: Int = 12
    ): Result<MediaRecommendationPage> = unsupported("getMediaRecommendations")

    /**
     * One studio, with one page of everything it worked on.
     *
     * Reached by tapping a studio name anywhere it is drawn - the title page's
     * credits, its hero chip, or another studio page - so it is deliberately not
     * viewer-scoped: a studio is public data, and the page works signed out, in
     * demo mode and on somebody else's profile.
     *
     * Returns the studio node itself rather than a wrapped page type, because the
     * page of titles *is* a field of that node ([StudioNode.media]); a second type
     * holding the same thing would be one more place for `hasNextPage` to be
     * computed differently. "Is there another page" is answered by whether a full
     * page came back, which is how the activity feed already decides it.
     */
    suspend fun getStudio(studioId: Int, page: Int): Result<StudioNode> = unsupported("getStudio")

    /**
     * One character, for the in-app profile sheet.
     *
     * The cast row used to hand its tap to the browser. That is the one thing the rest
     * of the title page does not do - a studio credit opens a studio page - so a
     * character credit now opens a character page, and a staff credit a staff page.
     *
     * Defaulted like every other read here so the demo and fake implementations keep
     * compiling; a profile is a read, so it has no session requirement and the demo
     * answers it rather than refusing.
     */
    suspend fun getCharacterProfile(characterId: Int): Result<CharacterProfile> =
        unsupported("getCharacterProfile")

    /** One staff member. Same shape and same reason as [getCharacterProfile]. */
    suspend fun getStaffProfile(staffId: Int): Result<StaffProfile> =
        unsupported("getStaffProfile")

    suspend fun addToPlanning(mediaId: Int): Result<SimpleMediaListEntry>
    suspend fun addToWatching(mediaId: Int): Result<SimpleMediaListEntry> = unsupported("addToWatching")

    /**
     * The viewer's own entry for one media, as the editor tab opens on it.
     *
     * A missing entry is an *empty* [SimpleMediaListEntry] rather than a failure:
     * "not on my list yet" is the state the editor is most likely to be opened in
     * for an arriving show, and turning it into an error would draw a failure over
     * a form that is perfectly able to create the entry.
     *
     * [userId] is the viewer's own id. AniList does not infer the user from the
     * bearer token for `MediaList`, so a null id is resolved by the repository
     * (cached viewer, then `getViewer()`) rather than omitted. The demo and test
     * doubles that do not implement this answer with [unsupported].
     */
    suspend fun getMediaListEntry(
        mediaId: Int,
        userId: Int?
    ): Result<SimpleMediaListEntry> = unsupported("getMediaListEntry")

    /** Creates or replaces the viewer's entry with the fields [edit] carries. */
    suspend fun saveMediaListEntry(edit: MediaEntryEdit): Result<SimpleMediaListEntry> =
        unsupported("saveMediaListEntry")

    /** Removes the entry with this list-entry id from the viewer's list. */
    suspend fun deleteMediaListEntry(entryId: Int): Result<Unit> =
        unsupported("deleteMediaListEntry")

    /**
     * Adds ([favourite] true) or removes ([favourite] false) one title from the
     * signed-in viewer's AniList favourites.
     *
     * ## What it returns, and what it deliberately does not
     *
     * `Unit`. The mutation's own `Favorites` payload is a paginated connection, and
     * deciding the new state from membership in it is what makes a heart snap back:
     * a title added when the account already has more than a page of favourites can
     * be missing from the page the mutation returns, and the control would clear
     * itself after a write that succeeded. The call's success is the confirmation,
     * and the caller keeps the state it already showed.
     *
     * ## The argument the caller must get right
     *
     * [mediaType] chooses `animeId` or `mangaId`: AniList ids are not unique across
     * the two namespaces, and a call that named both is rejected. An absent type is
     * read as anime, which is the same rule [com.anisequel.data.model.namespaceKey]
     * uses; the title page only offers the control once the detail has supplied a
     * type, so this fallback is a guard rather than a normal path.
     *
     * The default is [unsupported] for the demo and for test doubles, so a demo
     * session cannot pretend to have written to an account.
     */
    suspend fun setFavourite(
        mediaId: Int,
        mediaType: String?,
        favourite: Boolean
    ): Result<Unit> = unsupported("setFavourite")

    /**
     * Adds or removes a character, a creator or a studio from the viewer's favourites.
     *
     * The same AniList mutation as [setFavourite], with the argument [subject] names:
     * `characterId`, `staffId` or `studioId`. It is a separate call rather than a
     * wider [setFavourite] because the two write into different places - a title's
     * flag lives on its detail node, a person's on their profile, a studio's on the
     * page's own state - and a single signature would have to guess which.
     *
     * [id] is an AniList id in the subject's own namespace: `Character(1)` and
     * `Staff(1)` are different people.
     *
     * Defaulted to [unsupported] so the demo and every test double keep compiling and
     * cannot pretend to have written to an account.
     */
    suspend fun setEntityFavourite(
        subject: FavouriteSubject,
        id: Int,
        favourite: Boolean
    ): Result<Unit> = unsupported("setEntityFavourite")

    /**
     * The favourite flags written this session, keyed by media namespace.
     *
     * Published by the write rather than fetched: it exists so a screen that keeps
     * its own copy of a detail node - `MediaDetailStore` does, and serves it to the
     * next open - can apply a confirmed toggle without asking AniList again. A
     * read-back would be the other half of the snap-back bug, because AniList can
     * answer it from a copy that has not caught up with the write.
     *
     * Viewer-scoped, so [AniListRepositoryImpl.clearDetailCache] empties it with the
     * rest of the session's data: one account's flags must not survive a sign-out.
     */
    val favouriteStates: StateFlow<Map<MediaCoverKey, Boolean>>
        get() = NoFavouriteStates

    /**
     * Bio, list statistics and favourites for the profile screen.
     *
     * Exactly one of [userId] / [userName] identifies who; passing neither
     * resolves to nothing and AniList answers with an error the caller surfaces.
     *
     * [forceRefresh] skips the short-lived response cache for the same reason
     * [getUserAnimeList]'s does: a refresh that returns the cached copy is not a
     * refresh.
     */
    suspend fun getUserOverview(
        userId: Int?,
        userName: String?,
        forceRefresh: Boolean = false
    ): Result<UserOverview> = unsupported("getUserOverview")

    /**
     * The last answer this device has for something, whatever its age.
     *
     * ## Why this is separate from the ordinary cached reads
     *
     * Every other read here honours the refresh interval, and that is right for
     * the answer to "what is my list now". It is the wrong question for "can I
     * draw anything at all while the network is down": the disk snapshots hold a
     * complete list and profile, and refusing them because they are 31 minutes old
     * is how a cold start with no signal landed on a full-screen failure page over
     * data the device already had.
     *
     * So these are deliberately TTL-free (with a wide outer bound in the
     * implementation) and are meant for two moments only:
     *
     *  - first paint on a cold start, before the network answers; and
     *  - the fallback when a fetch fails.
     *
     * A caller that shows this data should say it is a saved copy - the screen's
     * `isCached` flag - rather than passing it off as live.
     *
     * Defaulted to null for the demo and test doubles, which have no disk tier and
     * therefore no saved copy to offer.
     */
    suspend fun lastKnownViewer(): ViewerProfile? = null

    /** See [lastKnownViewer]. Keyed exactly as [getUserOverview] is. */
    suspend fun lastKnownOverview(userId: Int?, userName: String?): UserOverview? = null

    /** See [lastKnownViewer]. Keyed exactly as [getUserAnimeList] is. */
    suspend fun lastKnownAnimeList(userId: Int): MediaListCollection? = null

    /** See [lastKnownViewer]. Keyed exactly as [getUserAnimeListByUsername] is. */
    suspend fun lastKnownAnimeListByUsername(userName: String): MediaListCollection? = null

    /**
     * One page of the person's list activity, newest first.
     *
     * [userId] only - the feed is not addressable by name, and the profile
     * screen always has the id it arrived with. [page] is 1-based, as everywhere
     * else on this API.
     *
     * The page carries AniList's own [UserActivityPage.hasMore] rather than a
     * bare list. "Fewer rows than we asked for" is not the same as "the last
     * page": this feed drops union members and updates for removed media before
     * returning, so a full server page can arrive short. Callers must page on
     * [UserActivityPage.hasMore].
     */
    suspend fun getUserActivity(
        userId: Int,
        page: Int = 1,
        forceRefresh: Boolean = false
    ): Result<UserActivityPage> = unsupported("getUserActivity")

    /** The people who follow this account. Empty list means no followers. */
    suspend fun getUserFollowers(
        userId: Int,
        forceRefresh: Boolean = false
    ): Result<List<FollowUser>> = unsupported("getUserFollowers")

    /** The people this account follows. */
    suspend fun getUserFollowing(
        userId: Int,
        forceRefresh: Boolean = false
    ): Result<List<FollowUser>> = unsupported("getUserFollowing")

    /**
     * The activity feed of everyone the viewer follows.
     *
     * No user id on purpose: `isFollowing` is resolved from the request's token,
     * so the account asking is the account whose follow list is read. Same
     * paging contract as [getUserActivity] - a short page is not the last page.
     *
     * Defaulted rather than abstract for the same reason the follower calls
     * are: a repository without a session cannot answer, and its empty feed is
     * the truth rather than an error the tab cannot act on.
     */
    suspend fun getFollowingActivity(
        page: Int = 1,
        forceRefresh: Boolean = false
    ): Result<UserActivityPage> = unsupported("getFollowingActivity")

    /**
     * The site's own activity stream: everybody's list edits and text posts,
     * newest first, with no relation to who the viewer follows.
     *
     * Not a default of [getFollowingActivity] with a flag: the answer is a
     * different set of rows, it is cached under its own key because clearing the
     * friends feed must not clear it, and most readers never want it at all.
     */
    suspend fun getGlobalActivity(
        page: Int,
        forceRefresh: Boolean = false
    ): Result<UserActivityPage> = unsupported("getGlobalActivity")

    /**
     * One page of messages the viewer sent, newest first.
     *
     * [messengerId] is the signed-in viewer's id - AniList filters messages by
     * their sender through `messengerId`, and only sent messages are listable
     * that way. The inbox is [getReceivedMessages].
     */
    suspend fun getSentMessages(
        messengerId: Int,
        page: Int = 1,
        forceRefresh: Boolean = false
    ): Result<UserMessagesPage> = unsupported("getSentMessages")

    /**
     * One page of messages the viewer received, newest first.
     *
     * Read through `Page.notifications` because the activity listing has no
     * recipient filter; see `GET_RECEIVED_MESSAGES`. The page's `hasMore` is the
     * only end-of-inbox signal for the same reason it is on the activity feed.
     */
    suspend fun getReceivedMessages(
        page: Int = 1,
        forceRefresh: Boolean = false
    ): Result<UserMessagesPage> = unsupported("getReceivedMessages")

    /**
     * One page of the viewer notification inbox, unfiltered and newest first.
     *
     * Newest-first is part of the contract: the local read baseline is an id
     * watermark, and every caller relies on a page arriving in descending id
     * order. [NotificationPage.serverUnreadCount] is the one-shot seed for that
     * baseline on the first page and null afterwards.
     */
    suspend fun getNotifications(
        page: Int = 1,
        forceRefresh: Boolean = false
    ): Result<NotificationPage> = unsupported("getNotifications")

    /**
     * The followed users who have this title on their list, best rating first.
     *
     * Takes the media's AniList type as well as its id for the reason
     * [getMediaDetail] does: ids are unique per namespace, not globally, so a
     * filter on the number alone can answer with the other namespace's entries.
     *
     * Defaulted rather than abstract because the demo and test repositories have
     * no session to ask with. Their answer is an empty list - "nobody you follow
     * has watched this" - which is the truth for a repository that cannot know,
     * and it draws nothing rather than an error the page cannot act on.
     */
    suspend fun getMediaFriends(
        mediaId: Int,
        mediaType: String? = null,
        forceRefresh: Boolean = false
    ): Result<List<MediaFriend>> = unsupported("getMediaFriends")

    /**
     * One activity's comment thread, oldest first as AniList returns them.
     *
     * Fetched when the sheet opens rather than with the feed, so a person who
     * never taps a comment never pays for a thread.
     */
    suspend fun getActivityReplies(activityId: Int): Result<List<ActivityReply>> =
        unsupported("getActivityReplies")

    /**
     * One activity's root body, for opening a notification's activity by id.
     *
     * The comment sheet already knows how to draw replies; it does not know what
     * was replied to. Notification taps have no feed row to pass as the head, so
     * this read fills the opening post the same query already returns.
     */
    suspend fun getActivityDetail(activityId: Int): Result<ActivityDetail?> =
        unsupported("getActivityDetail")

    /** One forum thread's opening post, for a thread notification. */
    suspend fun getThread(threadId: Int): Result<ThreadNode> =
        unsupported("getThread")

    /** One page of a forum thread's comments, for the in-app thread page. */
    suspend fun getThreadComments(threadId: Int, page: Int): Result<ThreadCommentPage> =
        unsupported("getThreadComments")

    /**
     * One page of an activity's comment thread, oldest first within the page, with
     * the server's total alongside it.
     *
     * The chat view's read. [com.anisequel.domain.usecase.CommentWindow] works out
     * which [page] holds the newest replies; this method does not sort or guess -
     * it asks AniList for that page and reports the count that came back with it.
     */
    suspend fun getActivityReplyWindow(
        activityId: Int,
        page: Int,
        perPage: Int
    ): Result<ActivityReplyWindow> = unsupported("getActivityReplyWindow")

    /**
     * The people who liked one comment.
     *
     * Defaults to an empty list for the same reason [getActivityLikes] does: the
     * answer is readable without a session, so a repository that cannot serve it
     * says "nobody" rather than throwing.
     */
    suspend fun getActivityReplyLikers(replyId: Int): Result<List<FollowUser>> =
        Result.success(emptyList())

    /**
     * The people who liked one activity.
     *
     * The default is an empty list rather than [unsupported], unlike every sibling
     * above. Liking is the one engagement feature whose answer is still useful
     * without a session - anyone can read who liked a public activity - so a
     * repository that cannot serve it degrades to "no likers" instead of throwing.
     * Only test doubles exercise the default, and none of them opens this sheet.
     */
    suspend fun getActivityLikes(activityId: Int): Result<List<FollowUser>> =
        Result.success(emptyList())

    /**
     * Likes an activity if it is not liked, un-likes it if it is. AniList does
     * not have a separate "unlike"; the same call toggles, which is why the
     * return value - not the request - is what the UI trusts.
     *
     * Requires a session. Called with none (the demo feed) it fails with
     * [com.anisequel.data.network.AniListErrorKind.INVALID_SESSION], and the UI
     * hides the control rather than offering an action that cannot work.
     */
    suspend fun toggleActivityLike(activityId: Int): Result<ActivityLikeState> =
        unsupported("toggleActivityLike")

    /**
     * Likes or un-likes a comment, by the reply's own id.
     *
     * A reply id is a different namespace from an activity id, which is why this is
     * not `toggleActivityLike` with a different argument - see
     * [com.anisequel.data.network.GraphQLQueries.TOGGLE_REPLY_LIKE].
     */
    suspend fun toggleActivityReplyLike(replyId: Int): Result<ActivityLikeState> =
        unsupported("toggleActivityReplyLike")

    /** Posts [text] as a comment on an activity, returning the created reply. */
    suspend fun postActivityReply(activityId: Int, text: String): Result<ActivityReply> =
        unsupported("postActivityReply")

    /**
     * Posts [text] as a new text activity on the viewer's own stream.
     *
     * A top-level post rather than a reply: there is no activity to hang it off,
     * which is why the answer is a whole [com.anisequel.data.model.ProfileActivity]
     * the feed can insert rather than an `ActivityReply`. Requires a session, and
     * `text` must satisfy `ContentLimits.checkStatus` - `SaveTextActivity`
     * documents Min 5, Max 10000.
     */
    suspend fun postTextActivity(text: String): Result<ProfileActivity> =
        unsupported("postTextActivity")

    /**
     * Flips the viewer's follow of [userId], returning the relationship AniList
     * holds afterwards. One call both follows and unfollows - calling it twice
     * undoes the first, so callers guard against a double submit rather than
     * treating a retry as harmless. [note] is the optional message sent with a
     * new follow request to a `FOLLOWER_REQUESTS` account (max 400 characters;
     * ignored by AniList when the mutation is not filing a request). Requires a
     * session.
     */
    suspend fun toggleFollow(
        userId: Int,
        note: String? = null
    ): Result<com.anisequel.data.model.FollowRelationship> =
        unsupported("toggleFollow")

    /**
     * Sends a direct message to [recipientId].
     *
     * [isPrivate] is the composer's public/private choice: AniList keeps a private
     * message between the two accounts rather than letting it also land on the
     * sender's profile stream. Requires a session.
     */
    suspend fun sendMessage(
        recipientId: Int,
        text: String,
        isPrivate: Boolean
    ): Result<Int> = unsupported("sendMessage")

    /**
     * Rewrites one of the viewer's own comments, returning the stored reply.
     *
     * [activityId] travels with the edit even though the reply id identifies the
     * row: `SaveActivityReply` declares it, and a resolver that re-checks the
     * thread is the one this cannot afford to starve. See
     * [com.anisequel.data.network.GraphQLQueries.EDIT_ACTIVITY_REPLY].
     *
     * Requires a session. The server enforces ownership, so a reply by somebody
     * else fails rather than being rewritten.
     */
    suspend fun editActivityReply(replyId: Int, activityId: Int, text: String): Result<ActivityReply> =
        unsupported("editActivityReply")

    /**
     * Deletes one of the viewer's own comments.
     *
     * [Unit] rather than the deleted reply: `DeleteActivityReply` answers with a
     * `deleted` boolean and nothing else, and the sheet already holds the row by
     * the id it sent. Requires a session, and the reply must be the viewer's own.
     */
    suspend fun deleteActivityReply(replyId: Int): Result<Unit> =
        unsupported("deleteActivityReply")

    fun getDemoProfile(): ViewerProfile
    fun getDemoAnimeList(): MediaListCollection

    /**
     * The same shape as the real thing, so the demo profile screen is the real
     * screen - including its failures, which is the point.
     */
    fun getDemoUserOverview(): UserOverview = unsupported("getDemoUserOverview")
    fun getDemoUserActivity(): List<ProfileActivity> = unsupported("getDemoUserActivity")
    fun getDemoFollowers(): List<FollowUser> = unsupported("getDemoFollowers")
    fun getDemoFollowing(): List<FollowUser> = unsupported("getDemoFollowing")

    /**
     * The friends feed and the inbox in demo form.
     *
     * The demo account follows people and trades messages like any other, so
     * both tabs have to have something to show without a token - otherwise the
     * one account the app can open signed-out would be the only one whose new
     * tabs are empty.
     */
    fun getDemoFollowingActivity(): List<ProfileActivity> =
        unsupported("getDemoFollowingActivity")
    fun getDemoMessages(): List<MessageNode> = unsupported("getDemoMessages")

    /**
     * Drops everything the repository holds about the signed-in person.
     *
     * Suspending because it reaches the disk snapshots as well as the memory
     * caches: the list, the bio and the viewer's own record are the most
     * identifying things the app holds, and a sign-out that left them on disk
     * would hand them to the next account signed in on this device.
     */
    suspend fun clearDetailCache() {
        favouriteStatesCleared()
    }

    /**
     * Drops the flags a double publishes in [favouriteStates], if it publishes any.
     *
     * Separate from [favouriteStates] rather than derived from it: a test double that
     * keeps its own flow can empty it by overriding one function, without
     * reimplementing this interface's default-argument methods - which the
     * `InvocationHandler` proxy other doubles are built on cannot answer.
     */
    fun favouriteStatesCleared() {}

    /**
     * Titles matching [query] anywhere in AniList's catalogue.
     *
     * The only read in this interface that is not about a person. It exists for
     * the bar's Search page, which answers "what is this show called" for a title
     * the reader has never tracked - so the result set is the catalogue's, not
     * theirs, and each returned node carries its own `mediaListEntry` when they
     * already own it.
     *
     * [type] names one namespace. The page asks anime and manga separately
     * because a shared result list cannot answer which of the two the reader
     * meant, and because the two ids are only unique inside their namespace.
     * Null keeps the old "ask both" behaviour for a caller that genuinely wants
     * the whole catalogue.
     *
     * A blank query is answered with an empty list by the implementation rather
     * than by every caller: the search field is a text field, and a request for
     * an empty string returns the most popular titles instead of nothing, which
     * would look like the search ignoring what was typed.
     *
     * A default that refuses, for the same reason every optional read here has
     * one: the demo and the test doubles have no catalogue to search, and an
     * empty list would claim they had looked.
     */
    suspend fun searchMedia(
        query: String,
        type: MediaSearchType? = null
    ): Result<List<MediaNode>> = unsupported("searchMedia")

    /**
     * One page of AniList's catalogue for the local recommendation engine.
     *
     * Defaulted like the other optional reads: a demo or test double has no
     * catalogue, and claiming it looked would be worse than refusing. The
     * implementation sends [GraphQLQueries.RECOMMENDATION_CANDIDATES], whose
     * isAdult false is fixed in the document.
     */
    suspend fun recommendationCandidates(
        request: RecommendationCandidateRequest
    ): Result<List<MediaNode>> = unsupported("recommendationCandidates")

    /**
     * The filterable AniList tag names, best-ranked first.
     *
     * A read, so it works signed out. The repository caches it for the process;
     * the narrowing sheet opens far more often than AniList's tag vocabulary
     * changes.
     */
    suspend fun recommendationTagOptions(): Result<List<String>> =
        unsupported("recommendationTagOptions")

    /**
     * The viewer's server-side AniList preferences, read fresh.
     *
     * Defaulted to refuse for the same reason the other optional calls are: demo
     * mode has no account settings, and pretending it had read them would show a
     * form of invented values.
     */
    suspend fun getAccountOptions(): Result<AniListAccountOptions> =
        unsupported("getAccountOptions")

    /**
     * Writes a partial update to the viewer's AniList preferences.
     *
     * Defaulted to refuse so test doubles that only exercise local preferences
     * keep compiling without pretending a server write landed.
     */
    suspend fun updateAccountOptions(
        patch: AccountOptionsPatch
    ): Result<AniListAccountOptions> =
        unsupported("updateAccountOptions")
}

/**
 * The default for a screen an implementation does not serve.
 *
 * Thrown rather than returned as an empty list, on purpose. An empty activity
 * feed and a failed one look identical on screen - both are a blank list - so a
 * silent default would turn "this repository cannot answer that" into "this
 * person has not done anything", which is the one claim this screen must never
 * make about somebody.
 *
 * `AniListRepositoryImpl` overrides every one. Only the test doubles that exist
 * to exercise the dashboard's two calls rely on the default, and none of them
 * opens a profile.
 */
private fun unsupported(operation: String): Nothing =
    throw UnsupportedOperationException("AniListRepository does not serve $operation")

/**
 * The never-changing [AniListRepository.listMutationVersion] a double gets.
 *
 * One instance shared by every implementation that does not override it, rather
 * than a fresh flow per property read: a `get()` that allocated would hand a
 * collector a different object on each recomposition, and the collector would
 * restart on every frame of a title sheet.
 */
private val IdleListMutations = MutableStateFlow(0L)

/**
 * The never-changing [AniListRepository.favouriteStates] a double gets.
 *
 * Shared for the same reason [IdleListMutations] is: a `get()` that allocated would
 * hand each collection a different flow and restart it.
 */
private val NoFavouriteStates: StateFlow<Map<MediaCoverKey, Boolean>> =
    MutableStateFlow(emptyMap())

/**
 * How many titles one studio page asks for.
 *
 * **25 is AniList's documented maximum on `Studio.media`** - not a preference, and
 * not the root `Page` query's 50, which is where a copy-pasted page size comes
 * from. Asking for 50 there is a 400 on the whole document, so the size lives in
 * one named place that both the request and the "is there another page" test
 * read, rather than as a literal at each site.
 */
const val STUDIO_PAGE_SIZE = 25
