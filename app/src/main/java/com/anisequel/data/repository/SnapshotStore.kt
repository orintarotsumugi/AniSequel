package com.anisequel.data.repository

import android.content.Context
import com.anisequel.BuildConfig
import com.anisequel.data.network.NetworkClient
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * One entry of a snapshot file: what was stored, and when.
 *
 * The payload is the value's own JSON as a string rather than a nested object.
 * That costs one extra parse on read and a little escaping on write, and buys a
 * file whose shape cannot depend on the shape of any model: a stored snapshot
 * either parses into today's model or it is a miss, and the file format itself
 * never needs changing when a model does.
 */
@JsonClass(generateAdapter = true)
internal data class SnapshotEntry(
    val storedAtMillis: Long,
    val payload: String
)

/** One kind's whole file: the format version, the release that wrote it, the entries. */
@JsonClass(generateAdapter = true)
internal data class SnapshotFile(
    val schema: Int,
    val formatTag: String,
    val entries: Map<String, SnapshotEntry>
)

/**
 * The disk tier under the repository's in-memory caches.
 *
 * ## The failure this fixes
 *
 * Every cache in [AniListRepositoryImpl] used to live for exactly one process.
 * Kill the app - or let Android do it while the user is in the browser signing
 * in - and the next launch knew nothing: the whole list was re-bought from
 * AniList (one request per chunk of it), the viewer's own profile had to be
 * fetched before the dashboard could even name the account, and every title
 * whose synopsis, cast, studios and release year had already been read was read
 * again. None of that had changed in the ten seconds the app was gone.
 *
 * ## What is stored, and for how long
 *
 * The caller decides both: the `kind` picks the file, and the `ttlMillis` passed
 * to [read] picks the window. A value that comes back off disk is returned with
 * the moment it was *written*, so it is exactly as old as it was when the
 * process died - reading a snapshot never extends its own life.
 *
 * ## The rules that keep a cache from becoming a bug
 *
 * - **A file is never trusted.** A parse failure, a payload today's models
 *   cannot read, a schema or app-version mismatch: each is a miss and the file
 *   is deleted. A corrupt cache must never be the reason a screen fails to
 *   open, and it must not be re-attempted on every open either.
 * - **A write is atomic.** The file is written beside itself and renamed over
 *   the old one, so a process killed mid-write leaves either the old file or the
 *   new one - never half of either.
 * - **The cache is bounded.** Each kind may hold [MAX_BYTES_PER_KIND] of JSON;
 *   past that, the oldest entries are dropped first. The newest entry is never
 *   dropped, even when it alone is over the budget: discarding what was just
 *   written would make the store a no-op for exactly the payloads too big to
 *   fetch casually.
 * - **The app version is part of the key.** A snapshot written by the previous
 *   release can parse into today's models and still be missing a field the new
 *   release's query asks for - so an update drops the whole cache rather than
 *   trusting it. The cost is one re-fetch; the alternative is a title page that
 *   is quietly incomplete until its window runs out and nobody can tell why.
 */
class SnapshotStore(
    private val directory: File,
    private val moshi: Moshi,
    /**
     * The release that wrote these files, as part of the file's identity.
     *
     * `BuildConfig` by default; injectable so a test can prove that a snapshot
     * from another release is a miss rather than a stale hit.
     */
    private val formatTag: String = BuildConfig.VERSION_CODE.toString(),
    /** Injectable so a test can move the clock without sleeping. */
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val maxBytesPerKind: Long = MAX_BYTES_PER_KIND,
    /**
     * How long a kind's waited-for rewrite may ride before it is paid.
     *
     * Injectable so a test can walk the clock past it: a default of a quarter
     * second is the natural width of the back-to-back read burst this guards,
     * and longer would only delay a rewrite the reader is never charged for.
     */
    private val dropCoalesceMillis: Long = 250L
) {

    /** A value read back from disk, with the moment it was written. */
    data class Stored<T>(val value: T, val storedAtMillis: Long)

    private val lock = Mutex()

    /** One parsed file per kind, loaded on first touch and kept for the session. */
    private val kinds = mutableMapOf<String, MutableMap<String, SnapshotEntry>>()

    /** Kinds whose file still describes entries the in-memory map has dropped. */
    private val dirtyKinds = mutableSetOf<String>()

    /** The clock reading [persist] last ran with, per kind. */
    private val lastPersistAt = mutableMapOf<String, Long>()

    /**
     * Whole-file rewrites the store has performed.
     *
     * Internal on purpose: the drop-coalescing contract is invisible anywhere a
     * caller can look, and a wrong coalescing is invisible too - each symptom is
     * a disk churn nobody asked for. This counter is what the test pins.
     */
    internal val persistCount: Int get() = persistWrites

    private var persistWrites = 0

    private val fileAdapter = moshi.adapter(SnapshotFile::class.java)

    /**
     * The value stored under [key], or null when there is none, when it is older
     * than [ttlMillis], or when it cannot be read back into [type].
     *
     * A `ttlMillis` of `Long.MAX_VALUE` is the repository's "manual only" choice:
     * an interval no elapsed clock reaches, so it needs no special case here.
     */
    suspend fun <T : Any> read(
        kind: String,
        key: String,
        type: Class<T>,
        ttlMillis: Long
    ): Stored<T>? = lock.withLock {
        try {
            readLocked(kind, key, type, ttlMillis)
        } finally {
            // A read that dropped an entry must not pay for the rewrite unless
            // the burst waited out the window - see [flushDrops].
            flushDrops(kind)
        }
    }

    private suspend fun <T : Any> readLocked(
        kind: String,
        key: String,
        type: Class<T>,
        ttlMillis: Long
    ): Stored<T>? {
        val entry = entries(kind)[key] ?: return null
        if (isCacheEntryExpired(nowMillis(), entry.storedAtMillis, ttlMillis)) {
            drop(kind, key)
            return null
        }
        // Parsed off the main thread. A completed list is multi-megabyte JSON,
        // and this read is on the cold-start path: decoding it inline showed up
        // as first-frame jank in exactly the launch the disk tier exists to make
        // fast. The mutex is already suspend, so the context switch is free here.
        val value = withContext(Dispatchers.IO) {
            runCatching { moshi.adapter(type).fromJson(entry.payload) }.getOrNull()
        }
        if (value == null) {
            // Distinct from expiry: these bytes will never parse, so leaving
            // them would buy a file read on every open to answer the same "no".
            drop(kind, key)
            return null
        }
        return Stored(value, entry.storedAtMillis)
    }

    /**
     * Loads one kind's file into memory without answering a lookup.
     *
     * The store already caches a parsed file for the session, but it is loaded
     * on the *first* [read] - which is, by construction, the lookup on the
     * caller's critical path. A completed list is a multi-megabyte file, and on
     * a cold start that read landed after the first frame had already been asked
     * for, so the dashboard waited for it with the reader looking at a spinner.
     *
     * Prefetching moves the file read to a moment that is not the critical path
     * (see [StartupWarmup]) and changes nothing else: no entry is added, nothing
     * is deleted, and a stale entry stays stale, because expiry is decided by
     * the TTL each [read] passes in, not by when the file was loaded.
     *
     * A kind that is not on disk costs one failed `isFile` check.
     */
    suspend fun prefetch(kind: String) {
        lock.withLock { entries(kind) }
    }

    /**
     * Stores [value] under [key] and writes the file.
     *
     * [storedAtMillis] is passed by the caller when the same moment is already
     * being recorded elsewhere - the repository stamps its memory cache and the
     * disk copy with one clock reading, so the two can never disagree about the
     * age of the same answer.
     */
    suspend fun <T : Any> write(
        kind: String,
        key: String,
        type: Class<T>,
        value: T,
        storedAtMillis: Long = nowMillis()
    ) {
        lock.withLock {
            // Serialised on the IO dispatcher for the same reason the read is
            // parsed there: a list snapshot is megabytes, and encoding it on the
            // caller's thread is jank in the middle of a refresh.
            val payload = withContext(Dispatchers.IO) { moshi.adapter(type).toJson(value) }
            entries(kind)[key] = SnapshotEntry(storedAtMillis, payload)
            persist(kind, protectedKeys = setOf(key))
        }
    }

    /**
     * One file rewrite for many entries.
     *
     * Covers arrive a dozen at a time for one bio; storing them one by one would
     * re-serialize and re-write the whole kind a dozen times for one screen.
     */
    suspend fun <T : Any> writeAll(
        kind: String,
        values: Map<String, T>,
        type: Class<T>,
        storedAtMillis: Long = nowMillis()
    ) {
        if (values.isEmpty()) return
        lock.withLock {
            val target = entries(kind)
            // One context switch for the whole batch, and off the caller's
            // thread - see [write].
            val encoded = withContext(Dispatchers.IO) {
                val adapter = moshi.adapter(type)
                values.mapValues { (_, value) -> adapter.toJson(value) }
            }
            encoded.forEach { (key, payload) ->
                target[key] = SnapshotEntry(storedAtMillis, payload)
            }
            persist(kind, protectedKeys = encoded.keys)
        }
    }

    /**
     * Drops one kind entirely - memory and disk.
     *
     * This is what a mutation calls: a changed list must not leave the
     * pre-mutation copy on disk, or the next lookup would resurrect exactly the
     * stale list the mutation was supposed to invalidate.
     */
    suspend fun removeKind(kind: String) {
        lock.withLock {
            kinds.remove(kind)
            // The kind is gone; a queued rewrite and its timestamp are bookkeeping
            // for a file that no longer exists.
            dirtyKinds.remove(kind)
            lastPersistAt.remove(kind)
            withContext(Dispatchers.IO) { fileFor(kind).delete() }
        }
    }

    /** Every kind, memory and disk. Sign-out calls this. */
    suspend fun clear() {
        lock.withLock {
            kinds.clear()
            dirtyKinds.clear()
            lastPersistAt.clear()
            withContext(Dispatchers.IO) {
                directory.listFiles()?.forEach { it.deleteRecursively() }
            }
        }
    }

    private suspend fun drop(kind: String, key: String) {
        entries(kind).remove(key)
        // The rewrite is the expensive half, and a bio screen dropping a dozen
        // covers the morning after their expiry used to pay it a dozen times in
        // a row - each rewrite re-serialising the whole kind under the lock that
        // every other snapshot read waits on. The removal lands in memory now;
        // the file when the burst has passed. See [flushDrops].
        dirtyKinds.add(kind)
        flushDrops(kind)
    }

    /**
     * Rewrites [kind] if its drops have waited out [dropCoalesceMillis].
     *
     * The burst is the case this exists for: reads arrive back to back within
     * milliseconds, so the first drop pays one rewrite and the rest ride on it or
     * on a later [persist] that the kind was due for anyway. A drop that never
     * flushes wastes nothing: the in-memory removal is what every read answers
     * from, and an expired entry left on disk is re-checked against its TTL on
     * the next open, which is the same test that dropped it.
     */
    private suspend fun flushDrops(kind: String) {
        if (kind !in dirtyKinds) return
        if (nowMillis() - (lastPersistAt[kind] ?: 0L) < dropCoalesceMillis) return
        // [persist] removes the dirty mark only after the file actually landed:
        // clearing it here meant a failed serialization or unwritable directory
        // silently lost the pending removal from disk forever.
        persist(kind)
    }

    private suspend fun entries(kind: String): MutableMap<String, SnapshotEntry> =
        kinds.getOrPut(kind) { withContext(Dispatchers.IO) { load(kind) }.toMutableMap() }

    private suspend fun persist(kind: String, protectedKeys: Set<String> = emptySet()) {
        val stored = kinds[kind] ?: return
        evictToFit(stored, protectedKeys)
        // Both halves of the write run on the IO dispatcher. Serialising the
        // whole file used to happen on the caller's thread before this switch,
        // which put a multi-megabyte encode on the main thread during a refresh
        // - exactly the jank the read path had already moved off it for. The
        // mutex is held across the switch, so `stored` cannot be mutated while
        // the IO thread encodes it.
        //
        // Best-effort: the disk tier is an optimisation over the in-memory
        // caches, and a full disk (or a revoked app directory) must not turn a
        // successful AniList response into a failed screen. This used to throw
        // straight out of the fetch's success path, so a write error made a
        // loaded list look unloaded even though the answer was already in
        // memory. The in-memory entry stays either way.
        val wrote = withContext(Dispatchers.IO) {
            val text = runCatching {
                fileAdapter.toJson(SnapshotFile(SCHEMA, formatTag, stored))
            }.getOrNull() ?: return@withContext false
            runCatching {
                directory.mkdirs()
                val file = fileFor(kind)
                // A unique sibling per write: two concurrent kinds or a retry
                // accounting for one fixed `.tmp` could rename each other's
                // half-written bytes over the target. Files.move with an atomic
                // move, with a replace fallback for filesystems that refuse it,
                // never lets a reader see a truncated snapshot.
                val temp = File.createTempFile("${file.name}.", ".tmp", directory)
                try {
                    temp.writeText(text)
                    try {
                        Files.move(
                            temp.toPath(),
                            file.toPath(),
                            StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE
                        )
                    } catch (_: AtomicMoveNotSupportedException) {
                        Files.move(
                            temp.toPath(),
                            file.toPath(),
                            StandardCopyOption.REPLACE_EXISTING
                        )
                    }
                } finally {
                    runCatching { temp.delete() }
                }
            }.isSuccess
        }
        if (!wrote) return
        // Carried by anything that lands in the file, whatever called it: a drop
        // waiting out [dropCoalesceMillis] rides on this write or a later one.
        // Recorded only after the bytes are on disk, so a refused write keeps the
        // pending drop marked dirty and does not count as a persisted rewrite.
        dirtyKinds.remove(kind)
        lastPersistAt[kind] = nowMillis()
        persistWrites++
    }

    private fun evictToFit(
        entries: MutableMap<String, SnapshotEntry>,
        protectedKeys: Set<String>
    ) {
        var total = entries.entries.sumOf { sizeOf(it.key, it.value) }
        if (total <= maxBytesPerKind) return

        // Oldest first, never the entry or batch that was just written. Sorting
        // by timestamp alone and dropping the last row broke when two writes
        // shared a clock tick or when a caller persisted an older storedAtMillis
        // (a delayed write): the just-written key could be the one evicted, so
        // the store returned a miss for the payload that had just paid for a
        // write. With no explicit write (a drop flush), keep every entry at the
        // newest timestamp.
        val keep = protectedKeys.ifEmpty {
            val newest = entries.values.maxOfOrNull { it.storedAtMillis }
                ?: return
            entries.filterValues { it.storedAtMillis == newest }.keys
        }
        val evictable = entries.entries
            .filter { it.key !in keep }
            .sortedBy { it.value.storedAtMillis }
        for (entry in evictable) {
            if (total <= maxBytesPerKind) break
            entries.remove(entry.key)
            total -= sizeOf(entry.key, entry.value)
        }
    }

    private fun sizeOf(key: String, entry: SnapshotEntry): Long =
        key.length + entry.payload.length + ENTRY_OVERHEAD_BYTES

    private fun load(kind: String): Map<String, SnapshotEntry> {
        val file = fileFor(kind)
        if (!file.isFile) return emptyMap()

        val parsed = runCatching { fileAdapter.fromJson(file.readText()) }.getOrNull()
        if (parsed == null || parsed.schema != SCHEMA || parsed.formatTag != formatTag) {
            // A file this build cannot read is a miss, and it is deleted so the
            // next launch does not pay for the same parse to reach the same
            // answer. `formatTag` covers the app-update case above; `schema`
            // covers a change to the file layout itself.
            file.delete()
            return emptyMap()
        }
        return parsed.entries
    }

    private fun fileFor(kind: String): File = File(directory, "$kind.json")

    private companion object {
        /** Bumped when the *file layout* changes. Not the app version - that is `formatTag`. */
        const val SCHEMA = 1

        /**
         * Approximate ceiling on one kind's JSON on disk.
         *
         * A completed list is the only payload measured in megabytes; a detail
         * node is a few tens of kilobytes and a cover a few hundred bytes. Four
         * megabytes holds the signed-in account's own lists - written most
         * often, so always the newest - with a couple of scanned profiles or a
         * hundred opened titles behind them.
         */
        const val MAX_BYTES_PER_KIND = 4L * 1024 * 1024

        /** An entry's own JSON around the payload: braces, its key, its timestamp. */
        const val ENTRY_OVERHEAD_BYTES = 48L
    }
}

/**
 * The one [SnapshotStore] for this process.
 *
 * ## Why a singleton and not one per repository
 *
 * There are two repositories in the running app - the auth ViewModel's, built in
 * `MainActivity` so a pasted token can be checked against AniList, and the
 * dashboards', built in `AppNavigation` - and each keeps a parsed copy of these
 * files for as long as it lives.
 *
 * Two stores would mean two copies of the same file, and the copy that did not
 * just clear would happily write the cleared entries back on its next write:
 * sign out, and the other store's in-memory map still holds the signed-out
 * person's list, which it re-persists the moment anything else is written into
 * that kind. One store also means one [SnapshotStore.read]/[SnapshotStore.write]
 * lock instead of two racing over the same file.
 *
 * Holds a `File` derived from the application context, never the context itself,
 * so it cannot leak an Activity.
 */
object AniListSnapshots {

    @Volatile
    private var instance: SnapshotStore? = null

    fun of(context: Context): SnapshotStore =
        instance ?: synchronized(this) {
            instance ?: SnapshotStore(
                // Private storage, not `cacheDir`: see [snapshotDirectory] for why a
                // directory Android may empty is the wrong home for the profile the
                // screen is built from.
                directory = snapshotDirectory(context.applicationContext),
                moshi = NetworkClient.json
            ).also { instance = it }
        }
}
