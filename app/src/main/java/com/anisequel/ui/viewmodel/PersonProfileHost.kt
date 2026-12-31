package com.anisequel.ui.viewmodel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.anisequel.data.model.PersonKind
import com.anisequel.data.model.PersonProfileState
import com.anisequel.data.model.ProfileAppearance
import com.anisequel.data.repository.AniListRepository
import kotlinx.coroutines.CoroutineScope
import com.anisequel.ui.components.detail.PersonProfileSheet

/**
 * Everything a screen needs to offer character and staff profiles, in one object.
 *
 * ## Why this exists
 *
 * Three screens host [PersonProfileSheet] - the dashboard, a user's profile, and a
 * studio page - and each needs the same five things: a store, a read of its state,
 * two callbacks to hand the detail sheet, and the sheet itself drawn as a sibling of
 * that sheet. Written out per screen that is about forty lines of identical code
 * three times over, and the drift is the ordinary kind: one screen gains a retry
 * button and the other two do not.
 *
 * ## Why the callbacks are nullable
 *
 * A host with no repository - the demo dashboard - must draw the cast and crew
 * cards as captions rather than as buttons whose tap opens a sheet that can only
 * report a failure. A `(Int) -> Unit = { }` default cannot express that: the card
 * cannot tell a no-op from a real handler, so it would draw a tappable control that
 * does nothing. That is the dead control this whole feature replaced, so `null` is
 * the honest answer and the card reads it.
 *
 * ## Why [Sheet] is a method rather than something the screen calls
 *
 * The sheet has to be drawn by the screen, not by the sheet it sits beside: a
 * `ModalBottomSheet` is its own window, so one drawn from inside the detail sheet
 * covers it. That relationship is invisible at the call site if the screen has to
 * remember it, and it is exactly the relationship that is easy to get wrong.
 */
class PersonProfileHost internal constructor(
    private val store: PersonProfileStore,
    private val session: PersonProfileSessionViewModel,
    /**
     * Whether this host can open profiles at all.
     *
     * Carried rather than derived from [store], because the store tolerates a null
     * repository so it can answer with an error instead of throwing - and a host
     * with no repository should never get as far as needing that answer.
     */
    private val enabled: Boolean
) {
    /**
     * The namespace key of the title whose Info page was showing when a person's
     * appearance was tapped, or null when no appearance is suspended.
     */
    val appearanceOriginKey: String? get() = session.appearanceOriginKey

    /** Whether Back from the current Info page should restore a suspended person. */
    val hasSuspendedAppearance: Boolean get() = session.suspended != null

    /**
     * Brings back the person hidden by an appearance tap and clears the origin.
     *
     * Does nothing when no appearance was suspended, so the caller can call this
     * unconditionally on Back.
     */
    fun restoreSuspended() {
        val suspended = session.suspended ?: return
        session.suspended = null
        session.appearanceOriginKey = null
        store.restoreSuspended(suspended)
    }

    /**
     * Drops a suspended person without showing it again.
     *
     * Called when the Info page is dismissed for good, so a later title opened
     * from the host does not inherit a Back route into a person from minutes ago.
     */
    fun discardSuspendedAppearance() {
        session.suspended = null
        session.appearanceOriginKey = null
    }
    /**
     * Opens one character directly, for a standalone route that starts on a person
     * rather than on a title. Does nothing when this host has no repository.
     */
    fun openCharacter(id: Int, name: String? = null) {
        if (enabled) store.openCharacter(id, name)
    }

    /** Opens one staff member directly, on the same terms as [openCharacter]. */
    fun openStaff(id: Int, name: String? = null) {
        if (enabled) store.openStaff(id, name)
    }

    /** Handed to `SequelDetailSheet`. Null draws captions; see the class KDoc. */
    val onOpenCharacter: ((Int) -> Unit)? =
        if (enabled) store::openCharacter else null

    /** The same, for the crew row. */
    val onOpenStaff: ((Int) -> Unit)? =
        if (enabled) store::openStaff else null

    /**
     * Writes a character's or a creator's favourite, or null when this host cannot.
     *
     * The same gate as the two callbacks above and for the same reason: a host with no
     * repository - the demo dashboard - must not draw a heart at all, because the only
     * thing it could do is fail. The sheet reads null as "no control".
     */
    val onSetFavourite: (suspend (PersonKind, Int, Boolean) -> Result<Unit>)? =
        if (enabled) store::setFavourite else null

    /**
     * Draws the profile sheet, if one is open.
     *
     * [onOpenAppearance] is what the host does with a tap on the titles row. It is
     * a parameter because the answer is host-specific and there is no right one:
     * the dashboard routes it into the sheet's own relation navigation, a profile
     * replaces its selected media, and a studio page does the same. Each is a
     * different screen's state, and the sheet cannot reach any of them.
     */
    @Composable
    fun Sheet(
        originKey: String?,
        /**
         * Called after the sheet has closed itself, for a host that is a route of
         * its own and has to leave the page rather than just hide the sheet.
         *
         * Defaulted so the three screens that host the sheet over a title keep
         * their existing call shape; inserted before the trailing lambda for the
         * same reason.
         */
        onDismiss: () -> Unit = {},
        onOpenAppearance: (ProfileAppearance) -> Unit
    ) {
        // Compared against `Closed` rather than null-checked: the state is not
        // nullable, and `Closed` is the answer meaning "nobody is looking at this".
        val state by store.state.collectAsStateWithLifecycle()
        if (state == PersonProfileState.Closed) return

        PersonProfileSheet(
            state = state,
            onDismiss = {
                store.close()
                onDismiss()
            },
            onRetry = { store.retry() },
            // Straight through, and null when this host has no repository - which is
            // what draws the "Voiced by" rows as captions rather than as controls that
            // could only fail. The name travels with the id: the sheet says it while
            // the actor's own page loads.
            onOpenStaff = if (enabled) {
                { credit -> store.openStaff(credit.staffId, credit.name) }
            } else {
                null
            },
            // The staff page's "Voiced" row, on the same terms as the row above: null
            // when this host has no repository, which draws the character cards as
            // captions. The name travels with the id so the sheet can say who is
            // loading before their own page lands.
            onOpenCharacter = if (enabled) {
                { voiced -> store.openCharacter(voiced.id, voiced.name) }
            } else {
                null
            },
            onOpenAppearance = { appearance ->
                // Suspend instead of closing. The sheet still has to leave the
                // screen so it does not cover the Info page the host is about to
                // open, but Back from that page is an undo of this tap and has to
                // restore the same person. The state lives in the destination's
                // session ViewModel, not only in this store, so a studio opened
                // from the appearance page does not lose it when the host's
                // composition is disposed.
                session.suspended = store.suspendForAppearance()
                session.appearanceOriginKey = originKey
                onOpenAppearance(appearance)
            },
            onSetFavourite = onSetFavourite
        )
    }
}

/**
 * Remembers a [PersonProfileHost] for the life of this composition.
 *
 * Pass a null [repository] on a host that cannot open profiles; see the class KDoc
 * for why that is not the same as passing a repository that will fail.
 */
@Composable
fun rememberPersonProfileHost(
    repository: AniListRepository?,
    isDemo: Boolean = false,
    scope: CoroutineScope? = null
): PersonProfileHost {
    val store = remember(repository, isDemo, scope) {
        PersonProfileStore(repository, isDemo, scope)
    }
    DisposableEffect(store) {
        onDispose { store.dispose() }
    }
    val session = viewModel<PersonProfileSessionViewModel>()
    return remember(store, session, repository != null) {
        PersonProfileHost(store, session, enabled = repository != null)
    }
}

/**
 * Holds the person hidden by an appearance tap across the pushed route.
 *
 * Scoped to the destination's `NavBackStackEntry` for the same reason
 * [DetailSelectionViewModel] and [DetailSubjectStackViewModel] are: opening a
 * studio from the appearance's Info page disposes the host's composition, and a
 * plain `remember` would lose the person and its origin title. The store itself
 * is recreated with the composition on return, so [PersonProfileHost.restoreSuspended]
 * hands the saved state straight back to it.
 */
internal class PersonProfileSessionViewModel : ViewModel() {
    var suspended: PersonProfileState? by mutableStateOf(null)
    var appearanceOriginKey: String? by mutableStateOf(null)
}