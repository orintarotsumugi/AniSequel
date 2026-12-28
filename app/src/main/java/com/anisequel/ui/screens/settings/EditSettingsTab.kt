package com.anisequel.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.model.ViewerProfile
import com.anisequel.data.repository.AniListRepository
import com.anisequel.data.repository.AuthRepositoryImpl
import com.anisequel.data.repository.CommentMediaSettings
import com.anisequel.data.repository.MediaPreferences
import com.anisequel.domain.gif.GifProvider
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.RedirectUrlHint
import com.anisequel.ui.components.StatsBanner
import com.anisequel.ui.components.icons.Icons
import com.anisequel.ui.components.icons.filled.CheckCircleOutline
import com.anisequel.ui.components.openExternalUrl
import com.anisequel.ui.viewmodel.AuthUiState
import com.anisequel.ui.viewmodel.AuthViewModel
import kotlinx.coroutines.launch

/**
 * The AniList account page.
 *
 * It used to be the "Edit" tab and held six unrelated cards. Refresh, arriving
 * rows and quick add moved to [LibrarySettingsTab]; what is left is one subject:
 * who this app is signed in as. The Client ID and the sign-out button are two
 * ends of the same session. The app lock moved to [DeviceManagerTab]: whether the
 * phone will even let the app open is answered by the device, not by AniList.
 *
 * ## Why the profile card and the list snapshot are here
 *
 * Both were on the About page, which is why About had two sign-out buttons, a
 * sign-in prompt and a second copy of the connection check: it had become the
 * place where "account" and "about the app" overlapped. The account page is the
 * page whose whole subject is the session, so the avatar, the demo prompt and
 * the snapshot taken from that session belong here. About keeps only what is
 * true of the build regardless of who is signed in.
 */
@Composable
fun EditSettingsTab(
    authViewModel: AuthViewModel,
    onNavigateToLogin: () -> Unit,
    viewer: ViewerProfile? = null,
    totalWatchedCount: Int? = null,
    totalMissedCount: Int? = null,
    aniListRepository: AniListRepository? = null,
    modifier: Modifier = Modifier
) {
    val authState by authViewModel.uiState.collectAsStateWithLifecycle()
    val currentClientId by authViewModel.clientId.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SettingsScrollColumn(modifier) {
        if (viewer != null) {
            ProfileCard(
                viewer = viewer,
                // AniList's own pages, not Settings routes: this is the one place
                // the app can show the account as AniList sees it, alongside the
                // two lists the profile card points at.
                onOpenProfile = {
                    openExternalUrl(context, "https://anilist.co/user/${viewer.name}")
                },
                onOpenAnimeList = {
                    openExternalUrl(context, "https://anilist.co/user/${viewer.name}/animelist")
                },
                onOpenMangaList = {
                    openExternalUrl(context, "https://anilist.co/user/${viewer.name}/mangalist")
                }
            )
        } else {
            // Text only. The sign-in action is the button at the foot of this
            // page, and a second one here is exactly the kind of duplicate this
            // rework removed from About - two controls, one logout(), and no way
            // to tell whether they differed.
            DemoIdentityCard()
        }

        if (totalWatchedCount != null && totalMissedCount != null) {
            ListSnapshotCard(
                totalWatchedCount = totalWatchedCount,
                totalMissedCount = totalMissedCount,
                isSignedIn = viewer != null
            )
        }

        // Account options are server-side AniList settings, so they are only
        // meaningful for a signed-in viewer with a repository to read them from.
        if (viewer != null && aniListRepository != null) {
            AniListAccountOptionsCard(repository = aniListRepository)
        }

        SectionCard(
            title = "AniList Client ID",
            icon = AppVectorIcons.SectionAniList,
            subtitle = "The app identity AniList signs you in with"
        ) {
            CollapsibleText(
                text = "The default works. Change it only if you registered your own " +
                    "AniList client and want AniSequel to use that one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            ClientIdEditor(
                currentClientId = currentClientId,
                onSave = { authViewModel.updateClientId(it) }
            )

            Spacer(modifier = Modifier.height(16.dp))
            RedirectUrlHint()
        }

        // The app lock moved to Device Manager: it is answered by this phone's
        // lock screen, which the account page has no way to know about.

        CommentMediaCard(context = context)

        SettingsButton(
            text = if (authState is AuthUiState.Authenticated) "Sign out" else "Sign in",
            onClick = {
                if (authState is AuthUiState.Authenticated) {
                    // Clears the token, the detail cache and the viewer
                    // session. This button used to only navigate back, which
                    // means "Sign out" signed the user out of nothing - they
                    // stayed authenticated and only got dropped one screen.
                    authViewModel.logout()
                } else {
                    onNavigateToLogin()
                }
            },
            icon = if (authState is AuthUiState.Authenticated) {
                AppVectorIcons.Logout
            } else {
                AppVectorIcons.Login
            },
            variant = SettingsButtonVariant.Outlined,
            fillWidth = true,
            testTag = "edit_logout_button"
        )

    }
}

/**
 * What the app is while nobody is signed in.
 *
 * Demo mode is not an error state - the dashboard still works against the demo
 * list - so this says what is available rather than what is missing. It used to
 * carry its own "Sign in with AniList" button next to the sign-out button that
 * switched to "Sign in"; both did the same thing.
 */
@Composable
private fun DemoIdentityCard() {
    SectionCard(
        title = "Demo mode",
        icon = AppVectorIcons.Login,
        subtitle = "Read-only until you sign in",
        badge = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiaryContainer
            ) {
                Text(
                    text = "DEMO",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    ) {
        CollapsibleText(
            text = "You are browsing a built-in sample list. Sign in with your AniList " +
                "account to scan your own completed list, follow franchise trees, and add " +
                "sequels to Planning in one tap.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Sign in with the button below.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** The scan the dashboard is currently showing, in one card. */
@Composable
private fun ListSnapshotCard(
    totalWatchedCount: Int,
    totalMissedCount: Int,
    isSignedIn: Boolean
) {
    SectionCard(
        title = "Your list",
        icon = AppVectorIcons.List,
        subtitle = "Snapshot of the current scan"
    ) {
        StatsBanner(
            totalWatched = totalWatchedCount,
            missedCount = totalMissedCount
        )
        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(10.dp))
        InfoRow(
            label = "Planning sync",
            value = if (isSignedIn) "Write-enabled" else "Read-only on public profiles"
        )
    }
}

/**
 * The Client ID field and the two actions that belong to it.
 *
 * Three things were wrong here. `OutlinedTextField(label = ...)` notches the
 * top stroke to make room for the label, which put "Client ID" on the border
 * line and read as a collision; the label is now [SettingsFieldLabel] above the
 * field. "Use default" and "Save" were laid out with `Arrangement.End`, so
 * Save sat alone on the right with an arbitrary width and looked disabled even
 * when it was not - they now share the row evenly. And the second
 * "Manage AniList Developer Clients" button duplicated a link that
 * [RedirectUrlHint] already offers, so it is gone.
 */
@Composable
private fun ClientIdEditor(
    currentClientId: String,
    onSave: (String) -> Unit
) {
    var editingClientId by rememberSaveable { mutableStateOf(currentClientId) }
    var hasSavedClientId by rememberSaveable { mutableStateOf(false) }
    var savedValue by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(currentClientId) {
        if (currentClientId != savedValue) {
            editingClientId = currentClientId
            hasSavedClientId = false
        }
        savedValue = null
    }

    val trimmed = editingClientId.trim()
    val isDefault = trimmed == AuthRepositoryImpl.DEFAULT_CLIENT_ID
    val canSave = trimmed.isNotBlank() && trimmed != currentClientId
    val isNotNumeric = trimmed.isNotEmpty() && !trimmed.all { it.isDigit() }
    // "Saved" is a claim about the field, not a latch that stays on after the
    // field changes. `hasSavedClientId` alone survived "Use default" (and any
    // edit that did not go through `onValueChange`), so the button kept saying
    // "Saved" over a value that had never been saved.
    val saved = hasSavedClientId && trimmed == currentClientId

    SettingsFieldLabel(text = "Client ID")
    Spacer(modifier = Modifier.height(8.dp))

    Column {
        OutlinedTextField(
            value = editingClientId,
            onValueChange = {
                editingClientId = it
                hasSavedClientId = false
            },
            modifier = Modifier.fillMaxWidth().testTag("settings_client_id_input"),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            isError = isNotNumeric,
            supportingText = {
                Text(
                    text = when {
                        isNotNumeric -> "AniList Client IDs are numbers."
                        currentClientId == AuthRepositoryImpl.DEFAULT_CLIENT_ID ->
                            "Using the default AniSequel Client ID."
                        else -> "Custom ID: $currentClientId"
                    }
                )
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            // Kept mounted even when it has nothing to do, so the row does not
            // reflow from two buttons to one the moment the value changes.
            SettingsButton(
                text = "Use default",
                onClick = { editingClientId = AuthRepositoryImpl.DEFAULT_CLIENT_ID },
                // Still offered in the error state: "Use default" is the way
                // out of a mistyped non-numeric ID, and disabling it there
                // left deleting the field by hand as the only recovery.
                enabled = !isDefault,
                variant = SettingsButtonVariant.Outlined,
                modifier = Modifier.weight(1f),
                testTag = "reset_client_id_button"
            )
            SettingsButton(
                text = if (saved) "Saved" else "Save",
                onClick = {
                    savedValue = trimmed
                    onSave(trimmed)
                    hasSavedClientId = true
                },
                icon = if (saved) Icons.Filled.CheckCircleOutline else null,
                enabled = canSave && !isNotNumeric,
                variant = if (saved) SettingsButtonVariant.Tonal else SettingsButtonVariant.Filled,
                modifier = Modifier.weight(1f),
                testTag = "save_client_id_button"
            )
        }
    }
}

/**
 * How a comment thread opens, and what the composer is allowed to send where.
 *
 * Filed under AniList rather than Appearance because all three settings are about
 * writing to the site: how much of a thread to fetch, whether an open thread keeps
 * fetching, and which GIF index a search is sent to. The upload hosts are not a
 * choice here - the app tries catbox.moe, falls back to imgbb.com and then to
 * pomf.lain.la, in that order because the middle one is the last host whose files
 * AniList can actually read - and all three take an anonymous file. Their retention
 * rules are stated, because a comment's image disappearing after nobody looked at it
 * is a decision the reader made, not one the app should have made silently on their
 * behalf.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommentMediaCard(context: android.content.Context) {
    // Built here, at the page that edits it, the same way the About tab builds the
    // preferences it shows: the DataStore delegate is a property of the file it
    // names, so a second holder of the same file is fine while every one of them
    // reads through the application context.
    val scope = rememberCoroutineScope()
    val preferences = remember { MediaPreferences(context.applicationContext) }
    val settings by preferences.settings.collectAsStateWithLifecycle(
        initialValue = CommentMediaSettings()
    )

    SectionCard(
        title = "Comments and attachments",
        icon = AppVectorIcons.AttachImage,
        subtitle = "Threads, uploads and the GIF search"
    ) {
        SwitchRow(
            title = "Chat view",
            subtitle = "Open a thread at its newest comment and load older ones on " +
                "demand, instead of fetching every comment at once. Long threads " +
                "open faster; a comment you posted earlier may not be on screen.",
            checked = settings.chatView,
            onCheckedChange = { enabled -> scope.launch { preferences.setChatView(enabled) } },
            modifier = Modifier.testTag("settings_chat_view")
        )
        SwitchRow(
            title = "Check for new comments",
            subtitle = "While a thread is open, ask every fifteen seconds whether " +
                "anybody replied. Costs requests on a metered connection; a thread " +
                "still refreshes when you open it with this off.",
            checked = settings.pollForNewComments,
            onCheckedChange = { enabled ->
                scope.launch { preferences.setPollForNewComments(enabled) }
            },
            modifier = Modifier.testTag("settings_poll_comments")
        )

        SwitchRow(
            title = "Global activity feed",
            subtitle = "Adds a fourth chip to the Activity tab listing everybody's " +
                "list edits and text posts on AniList, not only the people you " +
                "follow. Off by default: it is the one feed here full of strangers, " +
                "and it spends the same request budget the dashboard and your list " +
                "draw on.",
            checked = settings.globalActivityFeed,
            onCheckedChange = { enabled ->
                scope.launch { preferences.setGlobalActivityFeed(enabled) }
            },
            modifier = Modifier.testTag("settings_global_feed")
        )

        Spacer(modifier = Modifier.height(14.dp))

        CollapsibleText(
            text = "Photos you attach are uploaded to an anonymous image host and " +
                "the comment carries the link. catbox.moe is tried first; if it is " +
                "paused or down the file goes to imgbb.com next, then to pomf.lain.la. " +
                "That order is not a preference: pomf.lain.la refuses to serve its " +
                "files to requests carrying AniList's own address, so a photo stored " +
                "there looks fine in this app and shows as a broken image on the site. " +
                "All three are public: anybody with the link can view the file, and " +
                "none can delete it without an account. GIF search runs against the " +
                "index chosen below. Klipy is the default: the general " +
                "catalogue - reactions, spoken-word phrases, anime and character " +
                "names - and the app carries a key for it, so it answers without " +
                "one from you (paste a key of your own to use your own quota " +
                "instead of the shared one). Gifukai needs no key either and " +
                "carries hand-picked anime reactions: a grid of scenes per " +
                "search, reads plurals and phrases like \"holding hands\", and " +
                "can narrow a reaction to a pairing (\"two girls hug\", \"boy and " +
                "girl hug\"); a name that is not a reaction word is answered by " +
                "Klipy, with a note saying which index answered. Safebooru and " +
                "nekos.best need no key either and ask for safe anime GIFs only. " +
                "GIPHY and Tenor take a " +
                "key you supply, and each key is stored on this device under its " +
                "own encrypted entry.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(14.dp))

        // The choice, not a consequence of holding a key. It used to be implied by
        // "a Tenor key exists", which could only name one provider; with three keyed
        // indexes that rule cannot say which one was meant, and saving a Klipy key
        // would have sent it to Tenor.
        SettingsFieldLabel(text = "GIF search index")
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            GifProvider.selectable.forEach { provider ->
                SettingsChoiceChip(
                    label = provider.displayName,
                    selected = settings.gifProvider == provider,
                    enabled = true,
                    onClick = {
                        scope.launch { preferences.setGifProvider(provider) }
                    },
                    testTag = "settings_gif_provider_${provider.storageValue}"
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        val currentKey = settings.gifProvider.keyFrom(
            settings.tenorApiKey,
            settings.klipyApiKey,
            settings.giphyApiKey
        )
        Text(
            text = when {
                !settings.gifProvider.needsKey ->
                    "${settings.gifProvider.displayName} answers without a key from " +
                        "you, so searches start as soon as you open the picker."
                currentKey.isNullOrBlank() ->
                    "${settings.gifProvider.displayName} needs a key. Searches fall " +
                        "back to Safebooru until one is saved below."
                else -> "Searches go to ${settings.gifProvider.displayName}."
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (settings.gifProvider.needsKey && currentKey.isNullOrBlank()) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )

        // The editor shows whenever the provider has a key slot in Settings, which
        // [GifProvider.keyLabel] encodes rather than [GifProvider.needsKey]: Klipy
        // carries the app's own key and works without one, but a reader with a key
        // of their own still needs somewhere to paste it. Which credential wins is
        // decided once, in `gifSearchApiFor` - a saved reader key replaces the
        // bundled one for as long as it is on this device.
        // Captured once. The save runs in a coroutine, and it used to read
        // `settings.gifProvider` when it resumed: switching chips while a save was
        // in flight stored the key under whichever provider was selected by then,
        // not the field it was typed into.
        val keyProvider = settings.gifProvider
        if (keyProvider.keyLabel.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            GifKeyEditor(
                provider = keyProvider,
                currentKey = currentKey,
                onSave = { key ->
                    scope.launch {
                        when (keyProvider) {
                            GifProvider.TENOR -> preferences.setTenorApiKey(key)
                            GifProvider.KLIPY -> preferences.setKlipyApiKey(key)
                            GifProvider.GIPHY -> preferences.setGiphyApiKey(key)
                            GifProvider.SAFEBOORU, GifProvider.NEKOS_BEST, GifProvider.GIFUKAI -> Unit
                        }
                    }
                }
            )
        }
    }
}

/**
 * The key for the chosen provider.
 *
 * One editor rather than one per provider: the field, the clear and the save are
 * identical, and three copies is how "leave this empty to clear it" ends up true in
 * two of them. The saved key is never echoed back - the field says whether one is
 * stored and a reader who wants to change it types a new one. Printing it would put
 * a credential on screen for anybody looking over a shoulder, which is the same
 * reason the token this app already stores is never shown either.
 *
 * `remember` is keyed on [provider] so switching chips cannot leave a half-typed
 * Klipy key sitting under the GIPHY label, where Save would send it to the wrong
 * service.
 */
@Composable
private fun GifKeyEditor(
    provider: GifProvider,
    currentKey: String?,
    onSave: (String) -> Unit
) {
    var editing by rememberSaveable(provider) { mutableStateOf("") }
    var feedback by remember(provider) { mutableStateOf<GifKeyFeedback?>(null) }
    val trimmed = editing.trim()

    SettingsFieldLabel(text = provider.keyLabel)
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedTextField(
        value = editing,
        onValueChange = {
            editing = it
            feedback = null
        },
        singleLine = true,
        placeholder = { Text(if (currentKey != null) "Stored - paste a new one to replace it" else "Not set") },
        supportingText = {
            Text(
                text = when (feedback) {
                    GifKeyFeedback.SAVED -> "Saved on this device, encrypted."
                    GifKeyFeedback.CLEARED -> "Key removed from this device."
                    null -> when {
                        // The copy used to say "leave empty and save", but Save
                        // is disabled on an empty field - following the
                        // instruction did nothing. Clearing is the Clear
                        // button's job; say so.
                        currentKey != null -> "A key is stored. Paste a new one to replace it, or Clear to remove it."
                        else -> provider.keyHint
                    }
                },
                style = MaterialTheme.typography.bodySmall
            )
        },
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_gif_key_field")
    )
    Spacer(modifier = Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        SettingsButton(
            text = "Clear",
            onClick = {
                onSave("")
                editing = ""
                feedback = GifKeyFeedback.CLEARED
            },
            enabled = currentKey != null,
            variant = SettingsButtonVariant.Outlined,
            modifier = Modifier.weight(1f),
            testTag = "settings_gif_key_clear"
        )
        SettingsButton(
            text = when (feedback) {
                GifKeyFeedback.SAVED -> "Saved"
                GifKeyFeedback.CLEARED -> "Cleared"
                null -> "Save"
            },
            onClick = {
                onSave(trimmed)
                editing = ""
                feedback = GifKeyFeedback.SAVED
            },
            icon = if (feedback != null) Icons.Filled.CheckCircleOutline else null,
            enabled = trimmed.isNotBlank(),
            // Both confirmations are equally finished states; Cleared fell
            // through to Filled, so a completed clear looked like a primary
            // action still waiting to be tapped.
            variant = if (feedback != null) {
                SettingsButtonVariant.Tonal
            } else {
                SettingsButtonVariant.Filled
            },
            modifier = Modifier.weight(1f),
            testTag = "settings_gif_key_save"
        )
    }
}

private enum class GifKeyFeedback { SAVED, CLEARED }
