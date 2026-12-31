package com.anisequel.ui.components.detail.info

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.SimpleMediaListEntry
import com.anisequel.data.model.displayName
import com.anisequel.data.model.isManga
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.progressTotalUnits
import com.anisequel.domain.franchise.WatchGraphEdge
import com.anisequel.domain.franchise.watchCompletionEdit
import com.anisequel.ui.components.detail.EntryEditor
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The subject's loaded graph and whether that load failed, for the page. */
internal data class WatchTicks(
    val tickedKeys: Set<String>,
    val tickingKeys: Set<String>,
    val error: String?,
    val pending: MediaNode?,
    val onRequestTick: (MediaNode) -> Unit,
    val onConfirmTick: () -> Unit,
    val onDismissTick: () -> Unit
)

/**
 * The swipe-tick state for one title's page.
 *
 * A swipe only requests the tick; nothing is saved until the reader accepts the
 * confirmation dialog. The saved entry is the truth; [tickedKeys] is only the
 * optimistic half - it makes the row, its standing and the header bar move in
 * the same frame the confirmation lands, instead of waiting for a reload that
 * may never come while the page stays open. A failed save never joins the set.
 */
@Composable
internal fun rememberWatchTicks(
    subject: MediaNode,
    entryEditor: EntryEditor?
): WatchTicks {
    var tickedKeys by remember(subject.namespaceKey) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var tickingKeys by remember(subject.namespaceKey) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var tickError by remember(subject.namespaceKey) { mutableStateOf<String?>(null) }
    var pendingNode by remember(subject.namespaceKey) { mutableStateOf<MediaNode?>(null) }
    val tickScope = rememberCoroutineScope()

    fun tickNode(node: MediaNode) {
        val editor = entryEditor ?: return
        val key = node.namespaceKey
        if (key in tickingKeys || key in tickedKeys) return
        val markVerb = if (node.isManga) "read" else "watched"
        // Claim the key synchronously: two rapid swipes can both get past the
        // check above before the launched coroutine starts, and the second would
        // save the same completion a second time.
        tickingKeys += key
        tickScope.launch {
            try {
                val result = editor.save(watchCompletionEdit(node))
                if (result.isSuccess) {
                    tickedKeys += key
                    tickError = null
                } else {
                    tickError = "Couldn't mark ${node.displayName} as $markVerb."
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                tickError = "Couldn't mark ${node.displayName} as $markVerb."
            } finally {
                tickingKeys -= key
            }
        }
    }

    fun requestTick(node: MediaNode) {
        val key = node.namespaceKey
        if (entryEditor == null || key in tickingKeys || key in tickedKeys) return
        pendingNode = node
    }

    fun confirmTick() {
        val node = pendingNode ?: return
        pendingNode = null
        tickNode(node)
    }

    return WatchTicks(
        tickedKeys = tickedKeys,
        tickingKeys = tickingKeys,
        error = tickError,
        pending = pendingNode,
        onRequestTick = ::requestTick,
        onConfirmTick = ::confirmTick,
        onDismissTick = { pendingNode = null }
    )
}

/**
 * The confirmation before a swipe marks a title finished.
 *
 * The swipe on a row is easy to catch while scrolling through a long order, and
 * completion writes both status and progress to the account, so the write waits
 * for an explicit accept. The copy names the title and exactly what the save
 * will set - episodes for anime, chapters for manga - and says when AniList has
 * no announced total so "progress left unchanged" is not a surprise.
 */
@Composable
internal fun WatchOrderTickDialog(
    node: MediaNode,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val read = node.isManga
    val total = node.progressTotalUnits
    val unit = if (read) "chapters" else "episodes"
    val detail = if (total != null) {
        val noun = if (read) "read" else "watched"
        "This marks ${node.displayName} as $noun and sets your progress to $total $unit."
    } else {
        "This marks ${node.displayName} as completed. AniList has no announced total, " +
            "so your progress is left unchanged."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("watch_order_tick_dialog"),
        title = {
            Text(
                text = if (read) "Mark as read?" else "Mark as watched?",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            ExpressivePrimaryButton(
                text = if (read) "Mark read" else "Mark watched",
                onClick = onConfirm,
                testTag = "watch_order_tick_confirm"
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("watch_order_tick_cancel")
            ) {
                Text("Cancel")
            }
        }
    )
}

/**
 * The subject's graph, loaded once per title; the subject's own edges when
 * the loader is absent (previews) or the load failed - the detail query
 * already paid for them, and an empty page over a franchise the reader can
 * see on the info page would be a worse answer than the shorter verified one.
 */
@Composable
internal fun rememberWatchOrderLoad(
    subject: MediaNode
): Pair<WatchOrderData?, Boolean> {
    val loader = LocalWatchOrderLoader.current
    // The graph depends on the subject's relations and the viewer's own entry,
    // not only on its namespace: a detail refresh or entry edit arriving while
    // Watch Order is open used to leave the header, neighbour standings and
    // edges frozen on the launch-time summary.
    val contentKey = subject.relations to subject.mediaListEntry
    var data by remember(subject.namespaceKey) {
        mutableStateOf<WatchOrderData?>(null)
    }
    var failed by remember(subject.namespaceKey) { mutableStateOf(false) }
    LaunchedEffect(subject.namespaceKey, contentKey, loader) {
        data = null
        failed = false
        if (loader == null) {
            data = subjectGraph(subject)
            return@LaunchedEffect
        }
        try {
            loader.load(subject)
                .onSuccess { data = it }
                .onFailure { failed = true }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Throwable) {
            failed = true
        }
        if (data == null) {
            data = subjectGraph(subject)
        }
    }
    return data to failed
}

/** The verified graph the subject's own page already paid for. */
private fun subjectGraph(subject: MediaNode): WatchOrderData = WatchOrderData(
    subject = subject,
    graphEdges = subject.relations?.edges.orEmpty()
        .map { WatchGraphEdge(subject, it) }
)

/** [this] as it reads once it has been ticked from the watch-order page. */
internal fun MediaNode.tickedCopy(tickedKeys: Set<String>): MediaNode {
    if (namespaceKey !in tickedKeys) return this
    // Chapters for a manga, episodes for anime: the units its entry counts.
    // A volumes total here wrote a chapter progress the size of a shelf.
    val total = progressTotalUnits
    return copy(
        mediaListEntry = SimpleMediaListEntry(
            status = "COMPLETED",
            progress = total,
            mediaId = id
        )
    )
}
