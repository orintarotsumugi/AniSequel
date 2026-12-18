package com.anisequel.ui.screens.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anisequel.data.changelog.ChangelogRepository
import com.anisequel.data.changelog.ChangelogVersion
import com.anisequel.data.update.ReleaseNote
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.ReleaseNotes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The Updates page: whether this build is current, and what changed.
 *
 * ## Why this left the About page
 *
 * About carried the build, the updater, the changelog, the crash report, privacy
 * and the help links in one scroll. The updater and the notes are the two cards a
 * reader comes *back* to - "is there a new version" and "what did it change" -
 * while the rest is read once. Splitting them means the check and its notes are
 * one tap from the shelf instead of two-thirds of the way down the page whose
 * subtitle used to promise them.
 *
 * The build number stays on About, where a bug report looks for it.
 */
@Composable
fun UpdatesSettingsTab(
    changelogRepository: ChangelogRepository? = null,
    modifier: Modifier = Modifier
) {
    // Newest block in the changelog file, not a lookup by BuildConfig.VERSION_NAME:
    // the release workflow advances the patch number past the newest published
    // release, so the version a build reports is not knowable when the notes are
    // written and an exact match would always miss. See ChangelogRepository.
    // Read and parsed off the main thread. `latestWithNotes()` opens and decodes
    // the changelog asset, and this ran it in composition - the Updates page's
    // first frame paid for the file. The third state (`loading`) is what keeps the
    // empty copy from flashing before the notes arrive: "No release notes yet" is
    // a claim about the file, not about the frame it has not been read on.
    var changelog by remember(changelogRepository) { mutableStateOf<ChangelogVersion?>(null) }
    var loading by remember(changelogRepository) { mutableStateOf(changelogRepository != null) }
    LaunchedEffect(changelogRepository) {
        changelog = changelogRepository?.let { repository ->
            withContext(Dispatchers.IO) { repository.latestWithNotes() }
        }
        loading = false
    }

    SettingsScrollColumn(modifier) {
        UpdateSectionCard()
        ChangelogSectionCard(
            changelog = changelog,
            loading = loading,
            available = changelogRepository != null
        )
    }
}

@Composable
private fun ChangelogSectionCard(
    changelog: ChangelogVersion?,
    loading: Boolean,
    available: Boolean
) {
    val entries = changelog?.entries
        ?.filterNot { it.title.isNullOrBlank() }
        .orEmpty()

    SectionCard(
        title = "What's new",
        icon = AppVectorIcons.NewReleases,
        // A bare version number is not a subtitle - it is the answer to a question
        // nobody asked, under a heading that already says these are release notes.
        // The version is only worth naming when it is the version these notes are
        // for, and the fallback says what the card is instead.
        subtitle = changelog?.version?.let { "Release notes for $it" } ?: "Release notes"
    ) {
        if (loading) {
            Text(
                text = "Reading the release notes…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (!available) {
            // Null repository means no changelog source was provided at all,
            // not that this version has an empty release block. Saying "No
            // release notes for this version yet" was a false claim about the
            // asset.
            Text(
                text = "Release notes aren't available in this build. Open the release page to see what changed.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (entries.isEmpty()) {
            Text(
                text = "No release notes for this version yet. They are on the download page in the meantime.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            // The same renderer the update prompt uses: the workflow writes that
            // manifest's notes from this file, so the two are the same sentences
            // and had no business looking different.
            ReleaseNotes(
                notes = entries.map { ReleaseNote(title = it.title.orEmpty(), detail = it.detail) }
            )
        }
    }
}
