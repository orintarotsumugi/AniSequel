package com.anisequel.data.network

/**
 * What AniList looks like from here, in words the reader can act on.
 *
 * "Connection error" was the whole vocabulary: it means "the internet", "their
 * server", "our token" and "a bug in this build" all at once, and the advice
 * that follows it ("try again") is wrong for half of those. This enum is the
 * distinction the error screen draws the moment something fails.
 *
 * [UNKNOWN] is deliberately its own value rather than a synonym for "offline".
 * A probe that could not run has told us nothing, and a screen that says
 * "AniList is down" in that case is guessing.
 */
enum class ApiReachability {
    /** Nothing has been checked, or the check itself could not complete. */
    UNKNOWN,

    /** A real request round-tripped in a reasonable time. */
    ONLINE,

    /** A request completed, but took long enough that it counts as a warning. */
    SLOW,

    /** AniList answered - it just asked for fewer requests first. */
    RATE_LIMITED,

    /** This device has no usable connection, so nothing left it. */
    OFFLINE,

    /** The request reached AniList and came back as a server-side failure. */
    DOWN,

    /** A request went out and nothing answered before the probe gave up. */
    NO_ANSWER;

    /** True only when AniList actually answered us. */
    val isReachable: Boolean
        get() = this == ONLINE || this == SLOW

    /** The short label the status strip leads with. */
    val label: String
        get() = when (this) {
            UNKNOWN -> "AniList status unknown"
            ONLINE -> "AniList is reachable"
            SLOW -> "AniList is reachable, slowly"
            RATE_LIMITED -> "AniList is rate limiting"
            OFFLINE -> "AniList is unreachable"
            DOWN -> "AniList is down"
            NO_ANSWER -> "AniList is not answering"
        }

    /**
     * The sentence under [label], which has to explain *why* the verdict is
     * what it is - a status that says "unreachable" next to a working Wi-Fi
     * icon is more confusing than no status at all.
     */
    fun detail(latencyMillis: Long? = null): String = when (this) {
        UNKNOWN -> "The check did not finish, so this is not a verdict either way."
        ONLINE -> latencyMillis
            ?.let { "A test request came back in ${formatLatency(it)}." }
            ?: "A test request came back."
        SLOW -> latencyMillis
            ?.let { "A test request took ${formatLatency(it)}. It is there, just busy." }
            ?: "A test request came back, but slowly."
        RATE_LIMITED -> "The last request was refused for arriving too fast. Give it a minute."
        OFFLINE -> "This device has no usable connection, so nothing can leave it."
        DOWN -> "The request reached AniList and came back as a server error."
        NO_ANSWER -> "The test request timed out before AniList answered."
    }
}

/**
 * One probe's result.
 *
 * [latencyMillis] is present only when the request actually completed, which is
 * what lets the strip say "came back in 240 ms" instead of merely "reachable".
 */
data class ApiStatusSnapshot(
    val reachability: ApiReachability,
    val latencyMillis: Long? = null
)

/**
 * Friendly copy for one failure kind.
 *
 * The joke is a [List] rather than a single line so repeated failures do not
 * show the same sentence every time, and [quipFor] picks one deterministically
 * from the seed it is given - deterministic so that a recomposition cannot
 * reshuffle the joke under the reader's eyes.
 *
 * Callers that want a *retry* to land on a different line append a per-instance
 * random seed to the key: seeding on `kind:message` alone is stable across every
 * retry of the same failure, which is the loop the pool exists to break. See
 * `ApiFailureBody` and `ProfileErrorView`.
 */
data class ApiErrorCopy(
    val headline: String,
    val detail: String,
    val quips: List<String>
) {
    fun quipFor(seed: String): String = quips[seed.hashCode().mod(quips.size)]
}

/**
 * Whether this failure is worth spending a request to diagnose.
 *
 * Only the failures that leave the reachability genuinely ambiguous qualify.
 * A rejected session, a 404 or a malformed reply *proves* AniList answered, so
 * probing would only restate what we already know - and doing it during a rate
 * limit would stack another refused request on top of the one that just failed.
 */
fun AniListErrorKind.isWorthProbing(): Boolean = when (this) {
    AniListErrorKind.OFFLINE,
    AniListErrorKind.SERVER,
    AniListErrorKind.UNKNOWN -> true

    else -> false
}

/**
 * Whether this failure is a connection problem rather than an answer.
 *
 * Drives the heartbreak: a dead token or a missing profile is AniList talking to
 * us, so a broken heart would be theatre - the session needs a sign-in, not
 * sympathy. Everything that leaves reachability in doubt earns the animation.
 */
fun AniListErrorKind?.isConnectionTrouble(): Boolean =
    toReachability() != ApiReachability.ONLINE

/**
 * The reachability this failure kind already proves, before any probe runs.
 *
 * A failed request is evidence. If AniList rejected the token, or said it had no
 * such user, then AniList was obviously reachable - so the status strip can say
 * so immediately instead of leaving a spinner up for a check that can only
 * agree.
 */
fun AniListErrorKind?.toReachability(): ApiReachability = when (this) {
    AniListErrorKind.OFFLINE -> ApiReachability.OFFLINE
    AniListErrorKind.SERVER -> ApiReachability.DOWN
    AniListErrorKind.RATE_LIMITED -> ApiReachability.RATE_LIMITED
    AniListErrorKind.INVALID_SESSION,
    AniListErrorKind.NOT_FOUND,
    AniListErrorKind.PRIVATE_PROFILE,
    AniListErrorKind.INVALID_REQUEST,
    AniListErrorKind.MALFORMED_RESPONSE -> ApiReachability.ONLINE

    AniListErrorKind.UNKNOWN, null -> ApiReachability.UNKNOWN
}

/**
 * The error screen's voice: what broke, what it means, and one line of levity.
 *
 * ## Why "Ani-chan"
 *
 * AniList's failures are, from this app's side, always somebody else's server
 * taking a nap. Naming that somebody gives the screen a subject to be fond of
 * instead of an API to be angry at, which is the difference between "AniList
 * connection error" and a message a person can read without sighing.
 *
 * ## Why the pools are this large
 *
 * A retry loop is exactly when the same joke is seen the most. One line per
 * failure kind stops being funny on the third attempt and starts reading as the
 * app not noticing that anything changed. [DOWN_JOKES] is deliberately a single
 * shared pool for every "it did not answer" failure rather than three
 * per-kind lists: the reader does not care whether the cause was the socket,
 * a 500 or a timeout, only that Ani-chan is not there - and one large pool
 * gives them a different line for far longer than three small ones.
 *
 * None of these are emoji: the app draws its own vectors, and a joke is carried
 * by the words rather than by a face.
 */
fun AniListErrorKind.friendlyCopy(): ApiErrorCopy = when (this) {
    AniListErrorKind.INVALID_SESSION -> ApiErrorCopy(
        headline = "Ani-chan forgot your name",
        detail = "The AniList session has expired. Sign in again and the app will pick up " +
            "exactly where it left off - your list is safe on AniList's side.",
        quips = listOf(
            "It's not you. It's the token.",
            "Ani-chan has an enormous memory for anime and a tiny one for tokens.",
            "Sessions expire. The list does not.",
            "Ani-chan will remember you again after a sign-in.",
            "The token had a good run.",
            "You are logged out - emotionally and technically.",
            "Ani-chan needs to see some ID.",
            "The session packed its bags and left a note.",
            "The token retired early. It had earned it, reportedly.",
            "Ani-chan misplaced your name the way it misplaces sequels: permanently.",
            "Session expired, like a limited-time offer nobody wanted.",
            "Your login did a vanishing act. The list, heroically, stayed."
        )
    )

    AniListErrorKind.RATE_LIMITED -> ApiErrorCopy(
        headline = "Ani-chan needs a breather",
        detail = "AniList has temporarily asked this app to slow down. The request will " +
            "be retried when its cooldown allows it; you do not need to keep tapping refresh.",
        quips = listOf(
            "Too many questions at once. Ani-chan only has two hands.",
            "Ani-chan is holding up one finger: one request at a time, please.",
            "The API equivalent of \"wait your turn\".",
            "Ani-chan is not ignoring you. Ani-chan is pacing itself.",
            "Less refresh spam, more patience.",
            "You are going faster than the plot.",
            "The refresh button is not a slot machine.",
            "Ani-chan can only read so fast.",
            "One request per breath. House rules.",
            "That was not a challenge. It was a limit.",
            "Ani-chan is asking you to slow your roll.",
            "The request queue is a queue, not a suggestion.",
            "You are spending requests like they are free. They are not.",
            "Ani-chan put the API on a tiny cooldown. Let it cook.",
            "Even Goku has to wait for the next episode.",
            "The server needs a training arc before the next request.",
            "Ani-chan is buffering. Please do not shake the router.",
            "This is a cooldown, not a speedrun category.",
            "The API has entered its mysterious training montage.",
            "Your refresh button is getting more screen time than the anime.",
            "Ani-chan asked for a minute of peace. Respect the filler arc.",
            "The server is taking a snack break between episodes.",
            "One does not simply spam-refresh into AniList.",
            "The request queue has a queue. Very organised. Very slow.",
            "Ani-chan is counting to ten. Help by not making it count twice.",
            "The API's stamina bar is recharging. No potion needed."
        )
    )

    AniListErrorKind.OFFLINE -> ApiErrorCopy(
        headline = "Ani-chan can't hear you",
        detail = "This device has no usable connection right now. Check Wi-Fi or mobile " +
            "data, then try again.",
        quips = OFFLINE_JOKES
    )

    AniListErrorKind.SERVER -> ApiErrorCopy(
        headline = "Ani-chan is having a nap",
        detail = "AniList's servers are not answering right now. Nothing on this device is " +
            "broken, and nothing you did caused it.",
        quips = DOWN_JOKES
    )

    AniListErrorKind.NOT_FOUND -> ApiErrorCopy(
        headline = "Ani-chan can't find that one",
        detail = "AniList has no record under that name. Check the spelling - the account " +
            "may also have been renamed or deleted.",
        quips = listOf(
            "It is not hiding. It genuinely is not there.",
            "Ani-chan checked under the couch.",
            "Maybe it is going by a different name now.",
            "Ani-chan looked. Twice.",
            "This profile is in the witness protection program now.",
            "Ani-chan searched the whole wardrobe. Nothing.",
            "It exists in your heart, not in the database.",
            "The account did not log out. It left.",
            "Ani-chan found the username. It was in the obituary section.",
            "Somebody deleted their whole personality and took the watch history with it.",
            "The profile was last seen arguing about filler and then the signal cut out.",
            "No such user. The internet has finally granted them privacy.",
            "Ani-chan checked the blocked list. That is where hope goes to die.",
            "AniList doesn't have that one. Ani-chan checked the attic twice.",
            "That face is not in Ani-chan's photo album. Never was.",
            "Ani-chan flipped through the whole cast list. Nope, still no.",
            "Some credits are listed under 'mystery guest', and the mystery won.",
            "Ani-chan's filing cabinet has a drawer labelled exactly this. It is empty.",
            "Not hidden. Not deleted. Just never written down.",
            "Ani-chan asked the credits department. They shrugged in unison.",
            "The username is a ghost story with no narrator left to tell it.",
            "Ani-chan checked whether they were banned, deleted or fictional. All three remain possible.",
            "That account's last words were 'great filler arc, actually'. Then silence, forever.",
            "The profile dissolved the way a villain dissolves at the end of an episode: completely, and mid-monologue.",
            "AniList keeps a small cemetery for deleted accounts. This one does not even qualify for a grave.",
            "No user. No list. Just a username-shaped hole in the internet.",
            "Ani-chan knocked, waited, and the echo came back alone.",
            "That username is a legend now: people talk about it, but nobody can link to it.",
            "Ani-chan checked the database, the cache and one very optimistic drawer. Nothing.",
            "The account is not late. It is not coming. It is not on the roster.",
            "Ani-chan traced the profile and found only a cold trail of deleted posts.",
            "The account exists only in old screenshots and other people's memories now.",
            "This is what a season finale looks like when the character never returns.",
            "Ani-chan's search returned a shrug and a faint apology.",
            "Someone erased the whole profile and left the filler arc behind.",
            "You cannot be friends with a ghost, and AniList agrees.",
            "The account did not rage-quit. It quietly logged out of existence.",
            "AniList checked the seats and that name is not on the reservation.",
            "No user under that spelling. Try a different spelling or a different ghost.",
            "Ani-chan checked the deleted-accounts drawer. It was mostly dust and this username."
        )
    )

    AniListErrorKind.PRIVATE_PROFILE -> ApiErrorCopy(
        headline = "This profile is private",
        detail = "AniList keeps a private account's list and statistics to itself, so there " +
            "is nothing here to read. A block looks the same from this side, and neither " +
            "is something signing in again can change.",
        quips = listOf(
            "The list is there. It is just not for us.",
            "Ani-chan respects a closed door.",
            "Private means private, even for Ani-chan.",
            "Their watch history is a state secret.",
            "The profile is wearing its invisibility cloak.",
            "Ani-chan knocked. Nobody answered, on purpose.",
            "Some shelves are not for browsing.",
            "This one is between them and AniList.",
            "Ani-chan was told to come back with a warrant.",
            "The list exists. Your invitation does not.",
            "Behind that door is a watchlist guarded by a dragon with excellent boundaries.",
            "The list exists. You just are not in the will.",
            "Private profile: the one cliffhanger AniList refuses to resolve for you.",
            "Ani-chan pressed its ear to the door. The list pressed back, silently."
        )
    )

    AniListErrorKind.MALFORMED_RESPONSE -> ApiErrorCopy(
        headline = "Ani-chan said something odd",
        detail = "AniList answered in a shape this version cannot read. Updating the app " +
            "usually fixes it.",
        quips = listOf(
            "That reply was in a language we do not speak.",
            "Ani-chan sneezed mid-sentence.",
            "The JSON arrived wearing a fake moustache.",
            "We asked for a list and got a riddle.",
            "The parser looked at it and went home.",
            "Looks like a list. Smells like a list. Refuses to parse like one.",
            "Ani-chan sent a haiku instead of a schema.",
            "The reply arrived decoded wrong, like a badly dubbed funeral scene.",
            "AniList sent a puzzle box with no puzzle. Just the box, and disappointment.",
            "That JSON had the right family name and none of the fingerprints.",
            "The schema said goodbye before the data even arrived."
        )
    )

    AniListErrorKind.INVALID_REQUEST -> ApiErrorCopy(
        headline = "Ani-chan didn't understand that",
        detail = "AniList rejected the request. This is a bug on our side, not something " +
            "you did - trying again is still worth a shot.",
        quips = listOf(
            "The query was valid in our head.",
            "Ani-chan tilted its head.",
            "That request made sense right up until it did not.",
            "This one is our bug, not yours.",
            "We wrote the question. AniList disagreed with the grammar.",
            "The request was declined by the server's taste.",
            "Our question got rejected faster than a confession in the final episode.",
            "The request was so wrong even the error message felt second-hand embarrassment.",
            "AniList read our question and quietly closed the book.",
            "We asked politely. The server said no, politely, in red."
        )
    )

    AniListErrorKind.UNKNOWN -> ApiErrorCopy(
        headline = "Ani-chan is confused",
        detail = "Something unexpected happened while talking to AniList. Trying again is " +
            "the honest suggestion.",
        quips = listOf(
            "That answer made no sense to us either.",
            "Ani-chan shrugged. We are shrugging with it.",
            "Something happened. It was not the documented thing.",
            "The API blinked first.",
            "Ani-chan is improvising.",
            "This is either a bug or a very fancy feature.",
            "The server sent a postcard. No return address.",
            "Something broke in a way that has no name yet. Give it a tragic backstory.",
            "The error arrived without context, like a mysterious masked character.",
            "Ani-chan is filing this one under 'mystery', next to its missing socks.",
            "Nobody knows what that was. It knows. It is not saying."
        )
    )
}

/**
 * Copy for a *probe result*, where there is no exception to classify.
 *
 * The connection dialog and the recovery moment know only what the test request
 * did, so they need the same voice as the error screen without inventing an
 * [AniListErrorKind] to get it. Reachable results get their own pool on
 * purpose: "Ani-chan is awake" should not be one of the lines that also appears
 * when everything is on fire.
 */
fun ApiReachability.friendlyCopy(): ApiErrorCopy = when (this) {
    ApiReachability.ONLINE,
    ApiReachability.SLOW -> ApiErrorCopy(
        headline = "Ani-chan is awake",
        detail = detail(),
        quips = listOf(
            "Heart intact. Go watch something.",
            "The server is up. The watchlist is not going to shrink itself.",
            "All clear. Ani-chan even combed its hair for this.",
            "Reachable, responsive, and mildly smug about it.",
            "No glue required today.",
            "Alive, answering, and pretending the outage was a character-development episode.",
            "The server returned from the dead. It demands snacks, not congratulations.",
            "Heartbeats present. Nobody tell the on-call engineer it ever stopped."
        )
    )

    ApiReachability.OFFLINE -> AniListErrorKind.OFFLINE.friendlyCopy()
    ApiReachability.DOWN -> AniListErrorKind.SERVER.friendlyCopy()
    ApiReachability.RATE_LIMITED -> AniListErrorKind.RATE_LIMITED.friendlyCopy()
    ApiReachability.UNKNOWN -> AniListErrorKind.UNKNOWN.friendlyCopy()

    ApiReachability.NO_ANSWER -> ApiErrorCopy(
        headline = "Ani-chan is not picking up",
        detail = "The test request went out and nothing came back before we gave up. " +
            "AniList may be very slow, or something between here and there is dropping it.",
        quips = DOWN_JOKES
    )
}

/**
 * Jokes for the other kind of nothing: AniList answered fine, and the thing
 * simply is not in there.
 *
 * Shared by the two places that say so - the empty-credits block on a person
 * page that loaded with nothing to show, and the reused joke toast fired when
 * a reader taps a credit AniList never gave an id to. One pool, seeded per
 * subject, so the same missing credit says the same line twice but a
 * different missing credit says something else.
 */
val MISSING_THING_JOKES = listOf(
    "AniList doesn't have that one.",
    "Ani-chan looked that up. It looked back. Nothing.",
    "That credit is playing hide and seek, and it is winning.",
    "Ani-chan checked the cast list. The name was not invited.",
    "No page for that one. AniList never got the memo.",
    "Ani-chan searched the credits. It found a snack instead.",
    "That face lives only in the opening theme, apparently.",
    "AniList's records end exactly where this one begins.",
    "Ani-chan would open it if Ani-chan could find it. Ani-chan cannot.",
    "Somewhere between 'cast' and 'crew', this one fell out.",
    "AniList has no page for that. Some careers are born cancelled.",
    "That credit died in the spreadsheet before anyone noticed.",
    "Ani-chan found the gap in the cast list. It is shaped exactly like this person.",
    "No record, no body, no credits-sequence appearance. A classic cold case.",
    "AniList never wrote it down, so officially it never happened. Harsh, but binding.",
    "That one fell out of the database and the database did not look down.",
    "The cast list has a hole where that name should be, and the hole is doing fine.",
    "Ani-chan checked. AniList checked. The name is simply not in either universe.",
    "Somewhere there is a deleted scene with that credit in it. It stays deleted.",
    "That credit was written in pencil during production, and production was not careful."
)

/**
 * The [MISSING_THING_JOKES] line for [seed], chosen the same way
 * [ApiErrorCopy.quipFor] chooses: deterministically, so recomposition cannot
 * reshuffle the joke, and in range for negative hashes.
 */
fun missingThingJoke(seed: String): String =
    MISSING_THING_JOKES[seed.hashCode().mod(MISSING_THING_JOKES.size)]

/**
 * The big one: every joke about AniList not being there.
 *
 * Shared by [AniListErrorKind.SERVER] and every "no answer" result, because the
 * reader's experience is identical in all of them. A pool this size is not
 * excess: the whole point is that a person hammering Retry does not see the same
 * sentence twice before they give up, and that a joke which lands badly for one
 * reader is not the only one on offer.
 */
private val DOWN_JOKES = listOf(
    "Shhh. Ani-chan is sleeping.",
    "Ani-chan tripped over a server cable.",
    "A server fan stopped spinning somewhere in the world.",
    "Ani-chan rebooted and cannot find its socks.",
    "AniList is having a day. So is the poor server.",
    "Maintenance: the anime way of saying \"brb\".",
    "Ani-chan is buffering its feelings.",
    "The server is on a training arc. It will be back stronger.",
    "Ani-chan went to get a glass of water. It has been forty minutes.",
    "The database is doing its best.",
    "Somewhere, a load balancer is crying.",
    "Ani-chan is currently held together by hope and duct tape.",
    "The backend has entered its filler-arc era.",
    "AniList is rebooting. Please imagine a tiny progress bar.",
    "A wild 500 appeared. It is not very effective.",
    "Ani-chan is meditating. Loudly.",
    "The servers are having a group nap.",
    "Ani-chan spilled ramen on the racks.",
    "Even the cloud needs a rainy day.",
    "Ani-chan is waiting for the next episode of its own uptime.",
    "The health check came back with a shrug.",
    "Ani-chan is out buying milk. Classic.",
    "Somewhere, a sysadmin is typing very fast.",
    "The API is doing the anime thing where it stares dramatically at the horizon.",
    "Ani-chan is on a side quest.",
    "The server room is currently a vibe, not a service.",
    "Ani-chan is asleep in a pile of figurines.",
    "The uptime graph is doing modern art.",
    "Ani-chan put the database in the washing machine. Again.",
    "This is not a bug. It is a plot twist.",
    "Ani-chan is charging its aura.",
    "The request is fine. The server is on break.",
    "Ani-chan is having a small, temporary existential crisis.",
    "Somewhere, a cache is missing.",
    "The API is in its silent-protagonist arc.",
    "Ani-chan is at the convenience store. Do not wait up.",
    "The server is doing cardio. It will be back out of breath.",
    "Ani-chan forgot its lines.",
    "The backend is rebooting in the way that means \"soon\".",
    "Nobody panic. Except the server. It is panicking.",
    "Ani-chan is practicing its dramatic pause.",
    "The server went to the beach. It left a note.",
    "Ani-chan is recompiling its soul.",
    "The 500 is a cry for help, not a status code.",
    "Ani-chan is waiting for the dub to come out.",
    "The racks are warm, the API is cold.",
    "Ani-chan rolled a natural one.",
    "This episode is a recap. The servers are recapping.",
    "Ani-chan is rereading the same chapter until the server comes back.",
    "Somebody deployed on a Friday. We all know how this ends.",
    "Ani-chan is in the onsen. The steam got into the racks.",
    "The request is queued behind a very long opening theme.",
    "Ani-chan is waiting for the recap episode to finish. It has been twenty minutes.",
    "The backend is having a beach episode.",
    "Ani-chan is monologuing before it answers. It always does this.",
    "The server is in a flashback arc. Give it a moment.",
    "Ani-chan dropped the database. It bounced. Twice.",
    "The uptime needle is twitching ominously. That is a technical term.",
    "Ani-chan is stuck in an isekai where the Wi-Fi is a plot device.",
    "The server is powering up. Give it three episodes.",
    "Ani-chan is resolving a cliffhanger with the database.",
    "The CDN is having a filler arc.",
    "Ani-chan is waiting for the sub to drop. Any minute now.",
    "The load balancer rolled a critical failure.",
    "Ani-chan is in the recap movie. Same frames, no new data.",
    "The request reached the server and was never seen again.",
    "Ani-chan is doing the thing where it stands dramatically in the rain.",
    "Somewhere a cron job is crying in production.",
    "Ani-chan is re-reading the error log like it is a light novel.",
    "The server is in a coma arc. The doctors say three episodes.",
    "Ani-chan rolled the credits early and hopes you did not notice.",
    "The response is stuck behind a very slow gate.",
    "Ani-chan is buffering its opening theme.",
    "Somewhere, a container restarted and took the plot with it.",
    "The request went to the beach episode. It will be back with no new information.",
    "Ani-chan is practicing its comeback monologue. It needs a minute.",
    "The database is doing that thing where it stares out of a train window.",
    "Ani-chan tripped on the ethernet cable it was told not to touch.",
    "The uptime is fine. The uptime is lying.",
    "The API is in a training arc. Nobody knows how long those take.",
    "Ani-chan is waiting for its turn in the queue. There is no queue.",
    "Somewhere, a health check just said 'lol'.",
    "The server is pretending to be a background character.",
    "Ani-chan is doing the recap. Same plot, no data.",
    "The backend is powering up with a very long stock-footage sequence.",
    "Ani-chan took the day off to reread its own documentation.",
    "The request reached the server and was politely declined by the void.",
    "Ani-chan is on a vision quest. It forgot to bring the response.",
    "The socket is open. The answer is not in it.",
    "Ani-chan is doing that thing where it stands on a cliff until sunrise.",
    "Ani-chan is waiting for the filler arc to end. So are we.",
    "The server has flatlined. Ani-chan is doing CPR with a strongly worded retry.",
    "Requests sent here are buried in the same shallow grave as last season's hype.",
    "Ani-chan has arranged a small funeral for the uptime graph. It was loved.",
    "Somewhere, a server just became a cautionary tale told at onboarding.",
    "The response did not die heroically. It died between a cache miss and a timeout.",
    "Ani-chan is opening a tiny inquest into the server. The verdict so far: it is dead.",
    "This request's obituary is one line long: 'It tried.'",
    "The server entered its final arc without announcing it. Bold choice.",
    "Ani-chan laid flowers on the status page. It keeps coming back as a zombie.",
    "Every server has an episode where it dies screaming. This is that episode.",
    "AniList is not answering because the server attended its own funeral early.",
    "Somewhere, a load balancer just wrote a will leaving everything to nobody.",
    "The 500 is not an error code. It is the number of times this server has died this week.",
    "Ani-chan read the logs at the graveside. The logs were mostly goodbye.",
    "The request walked into the void and the void sent flowers.",
    "Development hell is real, and the server has a timeshare there.",
    "Ani-chan is lighting a candle for the connection. Old habits.",
    "The server did not pass away peacefully. It took the response with it.",
    "Here lies the uptime: young, brief, and taken too soon by a Friday deploy.",
    "Ani-chan is wearing black for the backend. It respects the drip.",
    "The server's last words were a 504 and a regret about deploying on Friday.",
    "Flags fly at half-mast over the server room. Business as funeral."
)

/** Offline deserves its own voice: the problem is the reader's side, not Ani-chan's. */
private val OFFLINE_JOKES = DOWN_JOKES + listOf(
    "Even Ani-chan needs a signal.",
    "The request is ready. The internet is not.",
    "Somewhere between here and AniList, a cable is loose.",
    "Your Wi-Fi and AniList are not currently on speaking terms.",
    "Airplane mode: the one setting AniList cannot argue with.",
    "This is the part where the anime cuts to static.",
    "Ani-chan is knocking. Nobody is opening the door.",
    "The router blinkenlights are not speaking API.",
    "The data is out there. Somewhere.",
    "Your packets went out for cigarettes and did not come back.",
    "Your internet has ghosted Ani-chan. Joint custody of the watchlist is denied.",
    "The connection is not dead. It is simply not returning calls, like a rival studio.",
    "Offline: the final frontier between you and your backlog. It is winning.",
    "Your router just entered witness protection. No forwarding address.",
    "Ani-chan sent the request out with a return ticket. It did not come back.",
    "Somewhere between your phone and AniList lies a tiny graveyard of undelivered packets.",
    "The Wi-Fi bars are a mirage. So is the mercy of the queue.",
    "No signal: Ani-chan is a voice crying in a desert of airplane mode."
)

/** "240 ms" below a second, "3.2 s" above it. */
internal fun formatLatency(latencyMillis: Long): String =
    if (latencyMillis < 1_000L) {
        "$latencyMillis ms"
    } else {
        String.format(java.util.Locale.US, "%.1f s", latencyMillis / 1_000.0)
    }
