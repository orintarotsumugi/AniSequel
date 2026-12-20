package com.anisequel.ui.components.novamarkdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import com.anisequel.data.model.EntityPreview
import com.anisequel.data.model.EntityPreviewKey
import com.anisequel.data.model.MediaCover
import com.anisequel.data.model.MediaCoverKey
import com.anisequel.data.repository.AniListRepository

/** Batched poster lookups for the AniList links in one document. */
interface NovaMediaCoverLoader {
    suspend fun load(keys: List<MediaCoverKey>): Map<MediaCoverKey, MediaCover>
}

/** Batched name-and-portrait lookups for character, staff and studio links. */
interface NovaEntityPreviewLoader {
    suspend fun load(keys: List<EntityPreviewKey>): Map<EntityPreviewKey, EntityPreview>
}

val LocalNovaMediaCovers = staticCompositionLocalOf<NovaMediaCoverLoader?> { null }

val LocalNovaEntityPreviews = staticCompositionLocalOf<NovaEntityPreviewLoader?> { null }

/**
 * Process-wide memory for the preview cards that AniList links resolve to.
 *
 * A comment row or a bio in a `LazyColumn` loses its `remember`ed maps when it
 * scrolls out; scrolling back used to start empty and re-issue the batched cover
 * lookups for the same links. Keeping the answers in a bounded, access-ordered
 * map means a reloaded comment draws its poster immediately and only asks for
 * keys that are genuinely new. These are AniList cover URLs, not GIF-provider
 * media, so process memory is the same policy the cover loader already uses.
 */
internal object NovaCoverMemory {
    private const val MAX_COVERS = 512
    private const val MAX_PREVIEWS = 512
    private val covers = boundedMap<MediaCoverKey, MediaCover>(MAX_COVERS)
    private val previews = boundedMap<EntityPreviewKey, EntityPreview>(MAX_PREVIEWS)

    @Synchronized
    fun mediaCover(key: MediaCoverKey): MediaCover? = covers[key]

    @Synchronized
    fun putMediaCovers(values: Map<MediaCoverKey, MediaCover>) {
        covers.putAll(values)
    }

    @Synchronized
    fun entityPreview(key: EntityPreviewKey): EntityPreview? = previews[key]

    @Synchronized
    fun putEntityPreviews(values: Map<EntityPreviewKey, EntityPreview>) {
        previews.putAll(values)
    }

    @Synchronized
    fun clear() {
        covers.clear()
        previews.clear()
    }

    private fun <K, V> boundedMap(maxEntries: Int): LinkedHashMap<K, V> =
        object : LinkedHashMap<K, V>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean =
                size > maxEntries
        }
}

/**
 * Provides both preview loaders for every NovaMarkdown surface inside [content].
 *
 * The two are provided together because they decorate the same card list. A host
 * that provided only the media half would draw a title's poster beside a
 * character's raw `Character #127222` heading, which is a worse card than either
 * one alone.
 */
@Composable
fun ProvideNovaCovers(
    repository: AniListRepository?,
    content: @Composable () -> Unit
) {
    val media = remember(repository) {
        repository?.let { source ->
            object : NovaMediaCoverLoader {
                override suspend fun load(keys: List<MediaCoverKey>): Map<MediaCoverKey, MediaCover> =
                    source.getMediaCovers(keys).getOrNull().orEmpty()
            }
        }
    }
    val entities = remember(repository) {
        repository?.let { source ->
            object : NovaEntityPreviewLoader {
                override suspend fun load(
                    keys: List<EntityPreviewKey>
                ): Map<EntityPreviewKey, EntityPreview> =
                    source.getEntityPreviews(keys).getOrNull().orEmpty()
            }
        }
    }
    CompositionLocalProvider(
        LocalNovaMediaCovers provides media,
        LocalNovaEntityPreviews provides entities,
        content = content
    )
}

/**
 * Resolves the faces of one document's character/staff/studio cards.
 *
 * Kept across key sets for the same reason the media map is: an edit to the prose
 * around the same links must not clear the faces already on screen, and an edit
 * that adds one link asks for that link alone.
 */
@Composable
internal fun rememberNovaEntityPreviews(
    blocks: List<NovaBlock>,
    loader: NovaEntityPreviewLoader? = LocalNovaEntityPreviews.current
): Map<EntityPreviewKey, EntityPreview> {
    val keys = remember(blocks) { novaEntityPreviewKeysIn(blocks) }
    var previews by remember(loader) {
        mutableStateOf(
            keys.mapNotNull { key ->
                NovaCoverMemory.entityPreview(key)?.let { key to it }
            }.toMap()
        )
    }
    LaunchedEffect(keys, loader) {
        if (keys.isEmpty() || loader == null) return@LaunchedEffect
        val known = keys.mapNotNull { key ->
            (previews[key] ?: NovaCoverMemory.entityPreview(key))?.let { key to it }
        }.toMap()
        val missing = keys.filterNot { known.containsKey(it) }
        if (missing.isEmpty()) return@LaunchedEffect
        val loaded = loader.load(missing)
        NovaCoverMemory.putEntityPreviews(loaded)
        previews = previews + loaded
    }
    return remember(previews, keys) {
        keys.mapNotNull { key ->
            (previews[key] ?: NovaCoverMemory.entityPreview(key))?.let { key to it }
        }.toMap()
    }
}

/**
 * A NovaMarkdown document whose AniList link cards resolve their own posters.
 *
 * One call per document, one batched request for all of its links. The state is
 * deliberately not keyed on the key list: keying it that way cleared every poster
 * on an edit that only changed surrounding prose.
 */
@Composable
fun NovaMarkdownWithCovers(
    blocks: List<NovaBlock>,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    onOverflowChange: ((Boolean) -> Unit)? = null,
    loader: NovaMediaCoverLoader? = LocalNovaMediaCovers.current,
    userInputContent: Boolean = false
) {
    val keys = remember(blocks) { novaMediaCoverKeysIn(blocks) }
    var covers by remember(loader) {
        mutableStateOf(
            keys.mapNotNull { key ->
                NovaCoverMemory.mediaCover(key)?.let { key to it }
            }.toMap()
        )
    }
    LaunchedEffect(keys, loader) {
        if (keys.isEmpty() || loader == null) return@LaunchedEffect
        val known = keys.mapNotNull { key ->
            (covers[key] ?: NovaCoverMemory.mediaCover(key))?.let { key to it }
        }.toMap()
        val missing = keys.filterNot { known.containsKey(it) }
        if (missing.isEmpty()) return@LaunchedEffect
        val loaded = loader.load(missing)
        NovaCoverMemory.putMediaCovers(loaded)
        covers = covers + loaded
    }
    val resolvedCovers = remember(covers, keys) {
        keys.mapNotNull { key ->
            (covers[key] ?: NovaCoverMemory.mediaCover(key))?.let { key to it }
        }.toMap()
    }

    val configuration = LocalConfiguration.current
    val maxImageHeightDp = if (userInputContent) {
        novaCommentImageMaxHeightDp(configuration.screenHeightDp)
    } else {
        null
    }
    NovaMarkdownView(
        blocks = blocks,
        modifier = modifier,
        maxLines = maxLines,
        mediaCovers = resolvedCovers,
        onOverflowChange = onOverflowChange,
        maxImageHeightDp = maxImageHeightDp
    )
}

/** The same call for a document that has not been parsed yet. */
@Composable
fun NovaMarkdownWithCovers(
    markdown: String,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    onOverflowChange: ((Boolean) -> Unit)? = null,
    loader: NovaMediaCoverLoader? = LocalNovaMediaCovers.current,
    userInputContent: Boolean = false
) {
    val blocks = remember(markdown) { NovaMarkdown.parse(markdown) }
    NovaMarkdownWithCovers(
        blocks = blocks,
        modifier = modifier,
        maxLines = maxLines,
        onOverflowChange = onOverflowChange,
        loader = loader,
        userInputContent = userInputContent
    )
}
