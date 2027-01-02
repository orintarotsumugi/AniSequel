package com.anisequel.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.icons.Icons
import com.anisequel.ui.components.icons.automirrored.filled.ArrowForward
import com.anisequel.ui.components.icons.filled.BarChart
import com.anisequel.ui.components.icons.automirrored.filled.Comment
import com.anisequel.ui.components.icons.filled.FormatListNumbered
import com.anisequel.ui.components.icons.automirrored.filled.KeyboardArrowRight
import com.anisequel.ui.components.icons.automirrored.filled.List
import com.anisequel.ui.components.icons.automirrored.filled.Login
import com.anisequel.ui.components.icons.automirrored.filled.Logout
import com.anisequel.ui.components.icons.automirrored.filled.MenuBook
import com.anisequel.ui.components.icons.automirrored.filled.OpenInNew
import com.anisequel.ui.components.icons.automirrored.filled.Redo
import com.anisequel.ui.components.icons.automirrored.filled.Send
import com.anisequel.ui.components.icons.automirrored.filled.TrendingUp
import com.anisequel.ui.components.icons.automirrored.filled.Undo
import com.anisequel.ui.components.icons.filled.AccountCircle
import com.anisequel.ui.components.icons.filled.Add
import com.anisequel.ui.components.icons.filled.Badge
import com.anisequel.ui.components.icons.filled.Bookmark
import com.anisequel.ui.components.icons.filled.BookmarkAdd
import com.anisequel.ui.components.icons.filled.CalendarMonth
import com.anisequel.ui.components.icons.filled.CalendarViewMonth
import com.anisequel.ui.components.icons.filled.Category
import com.anisequel.ui.components.icons.filled.CheckCircle
import com.anisequel.ui.components.icons.filled.Close
import com.anisequel.ui.components.icons.filled.Done
import com.anisequel.ui.components.icons.filled.Download
import com.anisequel.ui.components.icons.filled.Edit
import com.anisequel.ui.components.icons.filled.EmojiPeople
import com.anisequel.ui.components.icons.filled.Event
import com.anisequel.ui.components.icons.filled.ExpandLess
import com.anisequel.ui.components.icons.filled.ExpandMore
import com.anisequel.ui.components.icons.filled.Favorite
import com.anisequel.ui.components.icons.filled.FilterList
import com.anisequel.ui.components.icons.filled.GridView
import com.anisequel.ui.components.icons.filled.Group
import com.anisequel.ui.components.icons.filled.Home
import com.anisequel.ui.components.icons.filled.Image
import com.anisequel.ui.components.icons.filled.Inbox
import com.anisequel.ui.components.icons.filled.Info
import com.anisequel.ui.components.icons.filled.Insights
import com.anisequel.ui.components.icons.filled.Link
import com.anisequel.ui.components.icons.filled.LocalOffer
import com.anisequel.ui.components.icons.filled.Lock
import com.anisequel.ui.components.icons.filled.LockOpen
import com.anisequel.ui.components.icons.filled.Mail
import com.anisequel.ui.components.icons.filled.Mic
import com.anisequel.ui.components.icons.filled.MoreHoriz
import com.anisequel.ui.components.icons.filled.Movie
import com.anisequel.ui.components.icons.filled.OpenInBrowser
import com.anisequel.ui.components.icons.filled.Phone
import com.anisequel.ui.components.icons.filled.PauseCircle
import com.anisequel.ui.components.icons.filled.PlayArrow
import com.anisequel.ui.components.icons.filled.Public
import com.anisequel.ui.components.icons.filled.RadioButtonChecked
import com.anisequel.ui.components.icons.filled.Refresh
import com.anisequel.ui.components.icons.filled.Remove
import com.anisequel.ui.components.icons.filled.Schedule
import com.anisequel.ui.components.icons.filled.Search
import com.anisequel.ui.components.icons.filled.Settings
import com.anisequel.ui.components.icons.filled.Star
import com.anisequel.ui.components.icons.filled.SystemUpdate
import com.anisequel.ui.components.icons.filled.Tv
import com.anisequel.ui.components.icons.filled.Visibility
import com.anisequel.ui.components.icons.outlined.VisibilityOff
import com.anisequel.ui.components.icons.filled.Warning
import com.anisequel.ui.components.icons.filled.Wifi
import com.anisequel.ui.components.icons.filled.WifiOff
import com.anisequel.ui.components.icons.outlined.Api
import com.anisequel.ui.components.icons.outlined.ColorLens
import com.anisequel.ui.components.icons.outlined.DarkMode
import com.anisequel.ui.components.icons.outlined.FavoriteBorder
import com.anisequel.ui.components.icons.outlined.LightMode
import com.anisequel.ui.components.icons.outlined.NewReleases
import com.anisequel.ui.components.icons.outlined.RestartAlt
import com.anisequel.ui.components.icons.outlined.Tune
import com.anisequel.ui.components.icons.AppActionVectors
import com.anisequel.ui.components.icons.AppCustomVectors
import com.anisequel.ui.components.icons.AppExtraVectors
import com.anisequel.ui.components.icons.MotionVectors

/**
 * Central vector icon repository for AniSequel to avoid emoji usage
 * and enforce strict SVG/ImageVector compliance.
 */
object AppVectorIcons {
    val Search = Icons.Default.Search
    val Filter = Icons.Default.FilterList
    val Refresh = Icons.Default.Refresh
    val Settings = Icons.Default.Settings
    val Logout = Icons.AutoMirrored.Filled.Logout
    val Login = Icons.AutoMirrored.Filled.Login
    val Movie = Icons.Default.Movie
    val Tv = Icons.Default.Tv
    val SequelArrow = Icons.AutoMirrored.Filled.ArrowForward
    val SequelJump = AppCustomVectors.SequelJump
    val FranchiseBranch = AppExtraVectors.FranchiseBranch

    // The Library destination. A shelf of books, not the Stats tab's stopwatch:
    // "the list I keep" and "time spent watching" shared one glyph, which made two
    // unrelated destinations look like the same page at 22dp.
    val Library = AppExtraVectors.LibraryShelf
    val CheckDouble = AppExtraVectors.CheckDouble
    val CalendarClock = AppExtraVectors.CalendarClock
    val BookmarkAdd = Icons.Default.BookmarkAdd
    val BookmarkDone = Icons.Default.Bookmark
    val CheckCircle = Icons.Default.CheckCircle
    val Star = Icons.Default.Star
    val Artwork = Icons.Default.Image
    val Comment = Icons.AutoMirrored.Filled.Comment
    val Category = Icons.Default.Category
    val Calendar = Icons.Default.CalendarMonth
    val Warning = Icons.Default.Warning
    val Close = Icons.Default.Close

    // The Info page's close at 19dp. The filled Material X closes into a knot at
    // that size; this is the same idea drawn as two round-capped strokes.
    val InfoClose = AppCustomVectors.InfoClose
    val Done = Icons.Default.Done
    val List = Icons.AutoMirrored.Filled.List
    val OpenInBrowser = Icons.Default.OpenInBrowser
    val OpenInNew = Icons.AutoMirrored.Filled.OpenInNew

    // The title page's one-tap "copy the AniList link" action. Named for the thing
    // the control does rather than for the glyph, so it survives a redraw; a chain
    // link is the one pictogram that means "this is a URL" without a word.
    val CopyLink = Icons.Default.Link
    val Visibility = Icons.Default.Visibility
    /** The eye with the slash: a section that is off, in the nav bar that turned it off. */
    val VisibilityOff = Icons.Outlined.VisibilityOff

    // GitHub's own mark, for the link to this app's source. The one glyph here
    // that is a brand rather than a drawing of an idea: a link to GitHub wearing
    // a generic "code" or "link" icon is a link the reader has to read.
    val GitHub = AppExtraVectors.GitHub

    // The connection status strip's two faces. SignalOn is the same glyph the
    // system Wi-Fi picker uses, so "can I reach AniList" reads without a label.
    val SignalOn = Icons.Default.Wifi
    val SignalOff = Icons.Default.WifiOff

    // The heartbreak/recovery family. Both hearts are hand-authored halves in
    // AppCustomVectors so the scene can animate them apart and back together;
    // these two are the single-glyph versions for buttons and section headers.
    val BrokenHeart = AppCustomVectors.BrokenHeart
    val HeartMended = AppCustomVectors.HeartMended
    val MusicNote = AppCustomVectors.MusicNote
    val Grass = AppExtraVectors.GrassTuft
    // The Seasonal settings page's own glyph. It used to be [Grass], which is the
    // "go touch grass" recovery action on a failed API call; the two pages need
    // different pictures, so the settings row has one that cannot be reused by
    // accident when a third page wants a lawn.
    val Seasonal = AppExtraVectors.SeasonalSky
    val Play = Icons.Default.PlayArrow
    // The trailer card's circular play action. Material's PlayArrow is slightly
    // left-weighted and the old 3dp start padding pushed it right, off-centre;
    // this is the same filled triangle with its centroid on the frame's centre.
    val PlayAction = AppCustomVectors.PlayAction

    /**
     * The mark beside a *chapter* count, where [Play] sits beside an episode count.
     *
     * A progress badge is one capsule with one small glyph, and the glyph was a play
     * triangle on every poster - including the manga grid, where the number next to it
     * reads "Ch 42/50". The same book the manga chips already use says what the count
     * is without reading the label, which is the whole job of a glyph that small.
     */
    val ChapterProgress = Icons.AutoMirrored.Filled.MenuBook
    val Trailer = AppCustomVectors.TrailerPlay
    val Info = Icons.Default.Info
    val Schedule = Icons.Default.Schedule
    val SourceBook = Icons.AutoMirrored.Filled.MenuBook
    val Trending = Icons.AutoMirrored.Filled.TrendingUp
    val Studio = AppCustomVectors.StudioBuilding
    val Trophy = AppCustomVectors.TrophyRank

    /**
     * The tier list's own glyph, beside [Trophy] because the two used to be one.
     *
     * A trophy is what a *ranking* looks like - a prize someone won - and the tier
     * feature borrowed it, so the tab, the Library's door and the profile's row all
     * drew the anime rankings section's mark. A tier list is a board the reader
     * builds. See [AppCustomVectors.TierBoard] for what the drawing says.
     */
    val TierBoard = AppCustomVectors.TierBoard
    val Tag = AppCustomVectors.TagLabel
    val SystemUpdate = Icons.Default.SystemUpdate
    val Download = Icons.Default.Download
    val Pause = Icons.Default.PauseCircle

    /**
     * Clean two-bar pause glyph for filled circular media transport buttons.
     *
     * Unlike [Pause] (`PauseCircle`), which draws a circle inside the button's own
     * circular container, two solid rounded bars pair cleanly with [Play].
     */
    val PlaybackPause: ImageVector by lazy {
        ImageVector.Builder(
            name = "PlaybackPause",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            ) {
                // Rounded capsules rather than hard rectangles: the glyph
                // sits inside a circular transport button, where square bar
                // ends read as a different weight from the rounded play icon.
                moveTo(8.9f, 5.2f)
                curveTo(9.8f, 5.2f, 10.5f, 5.9f, 10.5f, 6.8f)
                verticalLineTo(17.2f)
                curveTo(10.5f, 18.1f, 9.8f, 18.8f, 8.9f, 18.8f)
                curveTo(8f, 18.8f, 7.3f, 18.1f, 7.3f, 17.2f)
                verticalLineTo(6.8f)
                curveTo(7.3f, 5.9f, 8f, 5.2f, 8.9f, 5.2f)
                close()
                moveTo(15.1f, 5.2f)
                curveTo(16f, 5.2f, 16.7f, 5.9f, 16.7f, 6.8f)
                verticalLineTo(17.2f)
                curveTo(16.7f, 18.1f, 16f, 18.8f, 15.1f, 18.8f)
                curveTo(14.2f, 18.8f, 13.5f, 18.1f, 13.5f, 17.2f)
                verticalLineTo(6.8f)
                curveTo(13.5f, 5.9f, 14.2f, 5.2f, 15.1f, 5.2f)
                close()
            }
        }.build()
    }
    val OverflowMenu = Icons.Default.MoreHoriz

    // The library's "make one" action. Named for what it makes, not for the shape
    // it is drawn with, so the day it is redrawn nobody has to rename a screen.
    val NewList = Icons.Default.Add

    // The Activity tab's "write a post" action. Deliberately a second name for
    // the same glyph rather than reusing [NewList]: the two are different writes
    // on different tabs, and a screen asking for `NewActivity` should not break
    // the day the list icon changes shape.
    val NewActivity = Icons.Default.Add
    val ExpandMore = Icons.Default.ExpandMore
    val ExpandLess = Icons.Default.ExpandLess

    /**
     * The small "this row opens something" mark on Home's shortcut cards.
     *
     * `KeyboardArrowRight` rather than [SequelArrow]: the arrow is the app's
     * "go to the next title" control and this is a disclosure inside a card, so
     * the two should not be the same drawing at 14dp.
     */
    val ChevronRight = Icons.AutoMirrored.Filled.KeyboardArrowRight

    // The entry editor's own controls. The stepper pair is named for the
    // direction it moves a number rather than for the glyph, so a redraw cannot
    // silently swap them.
    val StepUp = Icons.Default.Add
    val StepDown = Icons.Default.Remove
    val Privacy = Icons.Default.Lock
    val LockOpen = Icons.Default.LockOpen

    // Backup, tier, Wrap-Up and poster exports all use this one action. It was
    // Material's Image glyph, which said "photo" on controls that hand over JSON
    // and spreadsheets; the tray-and-arrow drawing says export on every one.
    val Export = AppActionVectors.ExportAction
    val EditEntry = Icons.Default.Edit

    // The profile screen's four destinations. Every one is named for what the
    // destination *is*, and each of the four was picked because it cannot be
    // mistaken for one of the others at 22dp.
    //
    // `Insights` rather than `BarChart`: [StatScore] already uses `BarChart`
    // for the score-distribution chart on the Stats tab, and a destination tab
    // wearing the glyph of a chart inside the destination one tap away reads as
    // a shortcut to that chart rather than as the tab's own page. `Insights`
    // reads as analytics without being the same drawing, so the two sit on one
    // screen without being mistaken for each other.
    val ProfileHome = Icons.Default.Home

    /**
     * The main bar's Home tab.
     *
     * Its own glyph rather than [ProfileHome]: the profile's Home *tab* and the
     * app's Home *page* are two different destinations, and sharing one drawing
     * made the bar look like a shortcut into somebody's overview. See
     * [com.anisequel.ui.components.icons.AppCustomVectors.HomeHearth].
     */
    val HomeTab = AppCustomVectors.HomeHearth
    val ProfileActivity = Icons.AutoMirrored.Filled.Comment
    val ProfileStats = Icons.Default.Insights
    val ProfileSocial = Icons.Default.Group
    // The Activity tab's Messages segment: site messages rather than a feed. An
    // envelope rather than a chat bubble, which is already [ProfileActivity] -
    // the two sit side by side in the segment row and must not read as one icon.
    //
    // `Mail`, not `Email`: 1.7.8 has no `Email` icon at all - the Material name
    // changed - so `Icons.Default.Email` is an unresolved reference discovered in
    // CI, not at a glance. Checked against `material-icons-extended-android`'s own
    // class list rather than assumed, the same way [ProfileStats] was.
    val ProfileMessages = Icons.Default.Mail
    val Notifications = AppExtraVectors.NotificationBell
    // The battery card in Notification settings: the platform switch, not another
    // notification preference, so it does not wear the bell above.
    val BatteryBolt = AppExtraVectors.BatteryBolt
    // The same distinction inside a message card: an envelope arriving, against
    // [ActivitySend] leaving.
    val MessageReceived = Icons.Default.Inbox
    // The main bar's Profile tab falls back to this while the viewer's avatar is unknown.
    val ProfilePerson = Icons.Default.AccountCircle
    // The profile header's follow action: adding the person, and the state once
    // added. Named for the relationship, not the glyph, so the two states of the
    // one button cannot drift onto different pictures.
    val FollowPerson = AppExtraVectors.FollowPerson
    val FollowingPerson = AppExtraVectors.FollowingPerson

    // The Social tab's view switch, which shows the mode currently on screen: a
    // grid of faces, or the same people as name rows. Paired with [List], which is
    // already the app's list glyph, so the two states cannot drift apart.
    val ViewGrid = Icons.Default.GridView

    // Section headers on the profile screen.
    val FavouriteAnime = Icons.Default.Movie
    val FavouriteManga = Icons.AutoMirrored.Filled.MenuBook
    val FavouriteCharacters = Icons.Default.EmojiPeople
    val FavouriteStaff = Icons.Default.Badge
    val FavouriteStudios = AppCustomVectors.StudioBuilding
    // The biography headings and the text-post chip used to share a quotation
    // mark, which means "a quote" on both. They are two different things now:
    // a person card for About and a lined page for a post.
    val ProfileAbout = AppActionVectors.ProfileBio
    val ProfilePost = AppActionVectors.TextPost
    val ProfileJoined = Icons.Default.CalendarMonth
    val ProfileUpdated = Icons.Default.Schedule

    // The person sheet's "Voiced by" heading. A microphone is the one glyph that
    // means "a voice rather than a face", which is what the section lists: the people
    // who perform the character the page is about.
    val Mic = Icons.Default.Mic

    // One per Stats-tab chart, so the card and its meaning are never a guess.
    val StatSummary = Icons.Default.Insights
    val StatStatus = Icons.Default.RadioButtonChecked
    // `Category`, not `Smartphone`: the Format card breaks a list down by TV,
    // Movie, OVA, ONA and Special. A phone stood for none of those - it read as
    // "the device this app is on" on a card that is about what was watched.
    val StatFormat = Icons.Default.Category
    val StatCountry = Icons.Default.Public
    val StatScore = Icons.Default.BarChart
    // `FormatListNumbered`, not `Timer`: the card counts episodes per bucket -
    // 1-12, 13-24 - and a stopwatch says "time spent", which is the summary
    // card above it, not this one.
    val StatEpisodeCount = Icons.Default.FormatListNumbered
    val StatReleaseYear = Icons.Default.Event
    val StatWatchYear = Icons.Default.CalendarViewMonth
    val StatGenre = Icons.Default.LocalOffer
    val ActivityReplies = Icons.AutoMirrored.Filled.Comment

    // Activity engagement. Filled and outlined hearts are two states of one
    // control, so they are named for the state rather than the shape.
    val ActivityLiked = Icons.Default.Favorite
    val ActivityNotLiked = Icons.Outlined.FavoriteBorder
    // The title page's favourite control, the title page's card and the docked bar
    // all draw these two. Aliases rather than new vectors: filled and outlined are
    // the two states of one glyph, and a second hand-authored heart would be a
    // second thing to keep in step with the one the activity row already uses.
    val FavouriteOn = Icons.Default.Favorite
    val FavouriteOff = Icons.Outlined.FavoriteBorder
    val ActivitySend = Icons.AutoMirrored.Filled.Send
    // The overflow on the viewer's own comment. Horizontal dots rather than
    // vertical: the control sits beside a name and a timestamp on one line, and
    // the glyph reads as "more of this row" rather than as another line of it.
    val ActivityManage = Icons.Default.MoreHoriz

    // The comment composer's format bar. Every control is a hand-authored vector,
    // so one toolbar is not half a font glyph and half paths that scale with the
    // icon font loading or not. The set covers what AniList's own markup can carry
    // in a comment - emphasis, a heading, a quote, code, centring, an embed - and
    // the two things a phone needs and a desktop keyboard has: a photo from the
    // device, and a GIF search.
    val TextBold = AppCustomVectors.TextBold
    val TextItalic = AppCustomVectors.TextItalic
    val TextSpoiler = AppCustomVectors.TextSpoiler
    val AttachImage = AppCustomVectors.AttachImage
    val TextStrikethrough = AppExtraVectors.TextStrikethrough
    val TextHeader = AppExtraVectors.TextHeader
    val TextQuote = AppExtraVectors.TextQuote
    val TextCode = AppExtraVectors.TextCode
    val TextCentered = AppExtraVectors.TextCentered
    val AnimatedGif = AppExtraVectors.AnimatedGif
    val PhotoUpload = AppExtraVectors.PhotoUpload
    // The two embeds that need an address the app cannot guess. Named for what
    // they insert, not for the glyph: a film frame and a marked page are the same
    // idea two ways, and the reader has to know which one writes `youtube(...)`.
    val YouTube = AppExtraVectors.YouTubeEmbed
    val WebmVideo = AppExtraVectors.VideoFile

    // Settings section headers. All from the extended set, which R8 prunes to
    // whatever is actually reachable - adding names here costs nothing in the
    // release APK, and it keeps every Settings header in one reviewable list.
    /**
     * The phone in the reader's hand, for the Device Manager row.
     *
     * The row used `Refresh` - the same glyph as the refresh interval above it -
     * on a page that is about the device, not about reloading. A device is what
     * the page is.
     */
    val DevicePhone = Icons.Default.Phone
    val SectionAppearance = Icons.Outlined.ColorLens
    val SectionAniList = Icons.Outlined.Api
    // The About shelf carried a contrast half-circle, which names a display
    // setting rather than the page that holds the build, privacy and credits.
    // Diagnostics moved from Info to Warning so the two rows do not share a mark.
    val SectionAbout = Icons.Default.Info
    val SectionUpdates = Icons.Default.SystemUpdate
    // Not the manga book: Help & links and both credits cards wore the same
    // MenuBook as Source, Chapter progress and Favourite manga, so the row read
    // as a link into the manga section. A question mark has no second meaning.
    val SectionHelp = AppActionVectors.HelpMark
    val SectionBackground = AppCustomVectors.SurfaceTones
    val SectionMotion = MotionVectors.MotionTrail
    val ThemeLight = Icons.Outlined.LightMode
    val ThemeDark = Icons.Outlined.DarkMode
    val Restore = Icons.Outlined.RestartAlt
    val Tune = Icons.Outlined.Tune

    // The tier board's undo/redo pair. Auto-mirrored: in a right-to-left locale
    // the arrows have to point the other way, and a hand-flipped glyph here would
    // be the one control on the screen pointing backwards.
    val Undo = Icons.AutoMirrored.Filled.Undo
    val Redo = Icons.AutoMirrored.Filled.Redo
    val NewReleases = Icons.Outlined.NewReleases
    val FullscreenExpand = AppCustomVectors.FullscreenExpand
    val FullscreenCollapse = AppCustomVectors.FullscreenCollapse
    val VoteUp = AppExtraVectors.VoteUp
    val VoteDown = AppExtraVectors.VoteDown
    val SortAscending = AppExtraVectors.SortAscending
    val SortDescending = AppExtraVectors.SortDescending
    val SortOrder = AppExtraVectors.SortOrder
    val CommunityRules = AppExtraVectors.CommunityRules

    // The six motion styles are deliberately *not* listed here. Their glyphs are
    // one family with one mapping (`motionGlyph` in `icons/MotionVectors.kt`), and a
    // second list of the same six names is exactly how Snappy and Floaty ended up
    // borrowing another style's icon: the picker read a mapping that had gone stale.
}
