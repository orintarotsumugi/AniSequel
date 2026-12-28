package com.anisequel.data.network

import com.anisequel.data.model.AccountOptionsData
import com.anisequel.data.model.ActivityDetailData
import com.anisequel.data.model.ApiStatusData
import com.anisequel.data.model.ActivityFeedData
import com.anisequel.data.model.ActivityLikesData
import com.anisequel.data.model.ActivityReplyLikersData
import com.anisequel.data.model.ActivityReplyWindowData
import com.anisequel.data.model.DeleteActivityReplyData
import com.anisequel.data.model.DeleteMediaListEntryData
import com.anisequel.data.model.EntityPreviewPages
import com.anisequel.data.model.FollowersData
import com.anisequel.data.model.FollowingData
import com.anisequel.data.model.GraphQLRequest
import com.anisequel.data.model.GraphQLResponse
import com.anisequel.data.model.MediaCoverPage
import com.anisequel.data.model.MediaCoversData
import com.anisequel.data.model.MediaFriendsData
import com.anisequel.data.model.MangaPreviewData
import com.anisequel.data.model.MediaListCollectionData
import com.anisequel.data.model.MediaListEntryData
import com.anisequel.data.model.MediaDetailData
import com.anisequel.data.model.MediaRecommendationsData
import com.anisequel.data.model.MediaRelationGraphData
import com.anisequel.data.model.MediaSearchData
import com.anisequel.data.model.NotificationsData
import com.anisequel.data.model.PlanningMediaData
import com.anisequel.data.model.CharacterProfileData
import com.anisequel.data.model.ReceivedMessagesData
import com.anisequel.data.model.SaveActivityReplyData
import com.anisequel.data.model.SaveTextActivityData
import com.anisequel.data.model.ToggleFollowData
import com.anisequel.data.model.SendActivityMessageData
import com.anisequel.data.model.SaveMediaListEntryData
import com.anisequel.data.model.SentMessagesData
import com.anisequel.data.model.StudioData
import com.anisequel.data.model.StaffProfileData
import com.anisequel.data.model.ThreadCommentsData
import com.anisequel.data.model.ThreadDetailData
import com.anisequel.data.model.ToggleLikeData
import com.anisequel.data.model.ToggleFavouriteData
import com.anisequel.data.model.UpdateAccountOptionsData
import com.anisequel.data.model.UserByNameData
import com.anisequel.data.model.UserOverviewData
import com.anisequel.data.model.ViewerData
import retrofit2.http.Body
import retrofit2.http.Headers
import retrofit2.http.POST

/**
 * The Retrofit declaration of AniList's GraphQL endpoint.
 *
 * Every annotated method here must stay **abstract**. Retrofit's proxy checks
 * [java.lang.reflect.Method.isDefault] before it looks for a Retrofit service
 * method and invokes the default body directly when it finds one. Kotlin 2.2+
 * emits an interface method with a body as a JVM default method (the old
 * `-Xjvm-default=disable` behaviour put the body in `DefaultImpls` and kept the
 * interface method abstract, but that is no longer the default), so a body here
 * is not a test-only fallback - it silently replaces the network call in the
 * real app. That is exactly what happened to
 * [recommendationCandidates] and [recommendationTags]: both had an
 * `error("... is served by Retrofit")` body, and pressing Apply surfaced that
 * message instead of candidates. The methods are abstract now, and every test
 * double answers them with `notServed` if it does not use them.
 */
interface AniListApiService {

    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getViewer(
        @Body request: GraphQLRequest
    ): GraphQLResponse<ViewerData>

    /**
     * The viewer's server-side AniList preferences, read fresh for the account
     * page. See [GraphQLQueries.GET_ACCOUNT_OPTIONS].
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getAccountOptions(
        @Body request: GraphQLRequest
    ): GraphQLResponse<AccountOptionsData>

    /** Updates one or more server-side AniList preferences. Requires a session. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun updateAccountOptions(
        @Body request: GraphQLRequest
    ): GraphQLResponse<UpdateAccountOptionsData>

    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getUserByName(
        @Body request: GraphQLRequest
    ): GraphQLResponse<UserByNameData>

    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getMediaListCollection(
        @Body request: GraphQLRequest
    ): GraphQLResponse<MediaListCollectionData>

    /**
     * One page of the viewer's PLANNING entries, for Next Up.
     *
     * Separate from [getMediaListCollection] because it asks only for Planning,
     * carries `description` and `tags`, and is paged by `Page` rather than the
     * legacy `chunk`. It must stay abstract: Retrofit dispatches an abstract
     * method, while a default body would silently run instead of the request -
     * the failure documented on the interface itself.
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getNextUpPlanning(
        @Body request: GraphQLRequest
    ): GraphQLResponse<PlanningMediaData>

    /** A few manga covers for Home's shortcut. See [GraphQLQueries.GET_MANGA_PREVIEW]. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getMangaPreview(
        @Body request: GraphQLRequest
    ): GraphQLResponse<MangaPreviewData>

    /** One randomly paged popular anime for Home's shortcut artwork. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getRandomAnime(
        @Body request: GraphQLRequest
    ): GraphQLResponse<MediaSearchData>

    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun saveMediaListEntry(
        @Body request: GraphQLRequest
    ): GraphQLResponse<SaveMediaListEntryData>

    /** The viewer's own list entry for one media. Read-only; the editor tab opens on it. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getMediaListEntry(
        @Body request: GraphQLRequest
    ): GraphQLResponse<MediaListEntryData>

    /** Removes one entry from the viewer's list. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun deleteMediaListEntry(
        @Body request: GraphQLRequest
    ): GraphQLResponse<DeleteMediaListEntryData>

    /**
     * Adds or removes one title from the signed-in viewer's favourites.
     *
     * Abstract like every other endpoint here: Retrofit dispatches an abstract
     * method, while a default body would run instead of the request. See
     * [GraphQLQueries.toggleFavouriteQuery] for why the document names exactly one
     * of `animeId` / `mangaId` / `characterId` / `staffId` / `studioId`.
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun toggleFavourite(
        @Body request: GraphQLRequest
    ): GraphQLResponse<ToggleFavouriteData>

    /** Fetches the fields the list query leaves out, for one entry only. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getMediaDetail(
        @Body request: GraphQLRequest
    ): GraphQLResponse<MediaDetailData>

    /**
     * Relations for a wave of same-medium seasons in one request.
     *
     * Abstract like every endpoint here so Retrofit dispatches it; the watch
     * order uses it instead of one detail request per season.
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getMediaRelationGraph(
        @Body request: GraphQLRequest
    ): GraphQLResponse<MediaRelationGraphData>

    /**
     * One more page of a title's AniList recommendations.
     *
     * Separate from [getMediaDetail] because the detail query cannot paginate:
     * it is one cached document per title, and re-fetching all of it to append
     * twelve edges would pay for the cast, staff, relations and synopsis again.
     * This asks only the recommendation connection.
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getMediaRecommendations(
        @Body request: GraphQLRequest
    ): GraphQLResponse<MediaRecommendationsData>

    /**
     * One studio and one page of its work.
     *
     * The same `POST /` as everything else, with a different document - AniList is
     * a single GraphQL endpoint, so the queries are told apart by what they ask
     * for rather than by their path.
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getStudio(
        @Body request: GraphQLRequest
    ): GraphQLResponse<StudioData>

    /**
     * Cover art for many media in one round trip.
     *
     * One `Page.media` connection aliased `media` for the whole batch. It used to
     * be `Map<String, ...>` because the query built one alias per id (`m0`, `m1`,
     * ...); AniList's limiter now charges for each of those aliases separately, so
     * the document asks `Page.media(id_in: [...])` once and the answer has a
     * fixed shape. See [MediaCoversData] and [GraphQLQueries.getMediaCoversQuery].
     *
     * The field is a `Page` because the same request written against the `Media`
     * root field answers **404** - taking every cover in the bio with it - as soon
     * as one id in the batch has no media. See [MediaCoverPage].
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getMediaCovers(
        @Body request: GraphQLRequest
    ): GraphQLResponse<MediaCoversData>

    /**
     * Names and portraits for a batch of characters, staff or studios.
     *
     * The document has one alias per *type* present (see
     * [GraphQLQueries.getEntityPreviewsQuery]), so the response is read as a
     * fixed record with three nullable pages rather than a runtime-keyed map.
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getEntityPreviews(
        @Body request: GraphQLRequest
    ): GraphQLResponse<EntityPreviewPages>

    /** Bio, list statistics, favourites and aggregate stats. Profile screen only. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getUserOverview(
        @Body request: GraphQLRequest
    ): GraphQLResponse<UserOverviewData>

    /** One page of the person's list activity. Opened with the Activity tab. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getUserActivity(
        @Body request: GraphQLRequest
    ): GraphQLResponse<ActivityFeedData>

    /**
     * Followers, and [getUserFollowing] separately.
     *
     * Two methods rather than one with a flag because `Page` accepts a single data
     * field - asking for `followers` and `following` in one document is a GraphQL
     * validation error ("Page query can only accept 1 child field"), not a merged
     * result. Checked, not assumed.
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getUserFollowers(
        @Body request: GraphQLRequest
    ): GraphQLResponse<FollowersData>

    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getUserFollowing(
        @Body request: GraphQLRequest
    ): GraphQLResponse<FollowingData>

    /**
     * The activity feed of the accounts the viewer follows.
     *
     * The same [ActivityFeedData] shape as [getUserActivity]: it is the same
     * union and the same fragments, only filtered by `isFollowing` instead of
     * `userId`, with each row carrying its own author.
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getFollowingActivity(
        @Body request: GraphQLRequest
    ): GraphQLResponse<ActivityFeedData>

    /**
     * The site-wide activity stream. The same response shape as the other two
     * feeds, because it is the same union - see
     * [GraphQLQueries.GET_GLOBAL_ACTIVITY] for why it is behind a setting.
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getGlobalActivity(
        @Body request: GraphQLRequest
    ): GraphQLResponse<ActivityFeedData>

    /** Messages the viewer sent. The inbox has no activity listing; see [getReceivedMessages]. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getSentMessages(
        @Body request: GraphQLRequest
    ): GraphQLResponse<SentMessagesData>

    /**
     * Messages the viewer received, read through `Page.notifications`.
     *
     * Not an oversight in naming: `Page.activities` has no recipient filter, so
     * a received message is only listable through the notification AniList
     * raises for it. See the class docs on `MessageNotificationNode`.
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getReceivedMessages(
        @Body request: GraphQLRequest
    ): GraphQLResponse<ReceivedMessagesData>

    /**
     * One page of the viewer notification inbox.
     *
     * The document also carries `Viewer.unreadNotificationCount` so the first
     * page and the seed for the local read baseline cost one request, not two.
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getNotifications(
        @Body request: GraphQLRequest
    ): GraphQLResponse<NotificationsData>

    /**
     * The followed users' list entries for one title.
     *
     * Its own method rather than a parameter on the follower calls: it is a
     * different `Page` field, with different arguments, answering a different
     * question. See [GraphQLQueries.getMediaFriendsQuery].
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getMediaFriends(
        @Body request: GraphQLRequest
    ): GraphQLResponse<MediaFriendsData>

    /** One activity and its replies. Opened with the comments sheet. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getActivityReplies(
        @Body request: GraphQLRequest
    ): GraphQLResponse<ActivityDetailData>

    /**
     * One page of an activity's replies, with the thread's reply count.
     *
     * The chat view's read: it is the only way to reach the newest comments of a
     * long thread without downloading the thread. See
     * [GraphQLQueries.GET_ACTIVITY_REPLY_WINDOW].
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getActivityReplyWindow(
        @Body request: GraphQLRequest
    ): GraphQLResponse<ActivityReplyWindowData>

    /** One forum thread's opening post. Opened from a thread notification. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getThread(
        @Body request: GraphQLRequest
    ): GraphQLResponse<ThreadDetailData>

    /** One page of a forum thread's comments. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getThreadComments(
        @Body request: GraphQLRequest
    ): GraphQLResponse<ThreadCommentsData>

    /** The people who liked one comment. Opened from a comment's heart. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getActivityReplyLikers(
        @Body request: GraphQLRequest
    ): GraphQLResponse<ActivityReplyLikersData>

    /** The people who liked one activity. Opened with the likers sheet. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getActivityLikes(
        @Body request: GraphQLRequest
    ): GraphQLResponse<ActivityLikesData>

    /** Likes or un-likes an activity. Requires a session. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun toggleActivityLike(
        @Body request: GraphQLRequest
    ): GraphQLResponse<ToggleLikeData>

    /** Likes or un-likes a comment on an activity. Requires a session. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun toggleActivityReplyLike(
        @Body request: GraphQLRequest
    ): GraphQLResponse<ToggleLikeData>

    /** Posts a comment on an activity. Requires a session. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun saveActivityReply(
        @Body request: GraphQLRequest
    ): GraphQLResponse<SaveActivityReplyData>

    /** Sends a direct message to one account. Requires a session. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun saveActivityMessage(
        @Body request: GraphQLRequest
    ): GraphQLResponse<SendActivityMessageData>

    /**
     * Posts a text activity to the viewer's own stream. Requires a session.
     *
     * Not a reply and not a message: there is no parent activity and no recipient,
     * which is why this is [saveTextActivity] rather than a fourth call through
     * [saveActivityReply].
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun saveTextActivity(
        @Body request: GraphQLRequest
    ): GraphQLResponse<SaveTextActivityData>

    /** Follows or unfollows a user. Requires a session. Toggling twice flips twice. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun toggleFollow(
        @Body request: GraphQLRequest
    ): GraphQLResponse<ToggleFollowData>

    /**
     * Deletes one of the viewer's own comments. Requires a session.
     *
     * Editing goes through [saveActivityReply] - one mutation type on the
     * server, a create and an update - so only the delete has a method to itself.
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun deleteActivityReply(
        @Body request: GraphQLRequest
    ): GraphQLResponse<DeleteActivityReplyData>

    /** One character and the titles they appear in. Opened by the cast row. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getCharacterProfile(
        @Body request: GraphQLRequest
    ): GraphQLResponse<CharacterProfileData>

    /** One staff member and the titles they worked on. Opened by the crew row. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun getStaffProfile(
        @Body request: GraphQLRequest
    ): GraphQLResponse<StaffProfileData>

    /**
     * The app-wide title search.
     *
     * Its own endpoint rather than a reuse of the cover batch: this is the one
     * query the app makes that is *about* the catalogue rather than about one
     * person's corner of it, and it is the only one whose variable is a text
     * query rather than an id. See [GraphQLQueries.SEARCH_MEDIA].
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun searchMedia(
        @Body request: GraphQLRequest
    ): GraphQLResponse<MediaSearchData>

    /**
     * One page of the local recommendation candidate pool.
     *
     * The server-side arguments (genre/tag/format/sort) only decide which
     * catalogue slice is fetched. No score or ordering from this response is
     * displayed as a recommendation; [com.anisequel.domain.recommend.RecommendationEngine]
     * scores every returned node on the device.
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun recommendationCandidates(
        @Body request: GraphQLRequest
    ): GraphQLResponse<RecommendationCandidateData>

    /** The AniList tag vocabulary used to populate the narrowing sheet. */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun recommendationTags(
        @Body request: GraphQLRequest
    ): GraphQLResponse<RecommendationTagCollectionData>

    /**
     * The reachability probe. Deliberately the narrowest call in this interface:
     * see [GraphQLQueries.API_STATUS] for why it asks for the root `__typename`
     * instead of anything the app actually wants.
     */
    @POST("/")
    @Headers("Content-Type: application/json", "Accept: application/json")
    suspend fun ping(
        @Body request: GraphQLRequest
    ): GraphQLResponse<ApiStatusData>
}
