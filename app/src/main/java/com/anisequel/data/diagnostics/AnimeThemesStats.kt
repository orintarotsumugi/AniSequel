package com.anisequel.data.diagnostics

/**
 * What AnimeThemes loading actually cost this session: where answers came
 * from, how long the network took, how often the service made the app ask
 * twice, and whether an answer arrived whole.
 *
 * Pure Kotlin, like [JankStats]: no Android, no content. The counters hold
 * no title id, no title name and no response body - counts, statuses,
 * sizes and durations only - because the diagnostics promise (see
 * [DiagnosticsSession]) is that the session file describes how the app
 * ran, never what was opened. A reader who shares a report to say "the
 * themes rail is slow" hands over evidence, not a viewing history.
 *
 * Recording happens only while the diagnostics switch is on: the session
 * driver flips [setRecording] with the same switch that starts and stops
 * frame measurement, and turning it off clears the counters, so a session
 * measured under one consent never surfaces under another. While off,
 * every record is a single volatile read - the repository calls these on
 * paths the reader is waiting on, and an off switch must cost nothing.
 *
 * The question this exists to answer: did the 3.0.1 overhaul (cache-key
 * unification, async persistence, budgeted retries, partial-response
 * handling) actually make the rail faster and cheaper, or only feel like
 * it? Counts of memory vs disk vs network hits and the slowest fetch say
 * so in one report.
 */
object AnimeThemesStats {

    /** Where a served answer came from. */
    enum class CacheSource { MEMORY, DISK, NETWORK }

    @Volatile
    private var recording = false

    private val lock = Any()

    private var memoryHits = 0L
    private var diskHits = 0L
    private var networkFetches = 0L
    private var completeAnswers = 0L
    private var partialAnswers = 0L
    private var permanentFailures = 0L
    private var transientFailures = 0L
    private var retries = 0L
    private var responseBytesTotal = 0L
    private var lastHttpCode: Int? = null
    private var slowestFetchMillis = 0L
    private var lastFetchMillis = 0L
    private var cacheWrites = 0L
    private var cacheWriteFailures = 0L
    private var slowestWriteMillis = 0L
    private var slowestDiskReadMillis = 0L

    /**
     * Arms or disarms recording, and clears on disarm. Called by
     * [DiagnosticsSession] with the user's switch; internal so a test in
     * this module can arm recording without the session driver.
     */
    internal fun setRecording(on: Boolean) {
        recording = on
        if (!on) reset()
    }

    /** Whether recording is armed. The repository reads this to skip work. */
    fun isRecording(): Boolean = recording

    fun recordCacheHit(source: CacheSource) {
        if (!recording) return
        synchronized(lock) {
            when (source) {
                CacheSource.MEMORY -> memoryHits++
                CacheSource.DISK -> diskHits++
                CacheSource.NETWORK -> Unit
            }
        }
    }

    fun recordDiskRead(durationMillis: Long) {
        if (!recording) return
        synchronized(lock) {
            if (durationMillis > slowestDiskReadMillis) {
                slowestDiskReadMillis = durationMillis
            }
        }
    }

    /**
     * One [com.anisequel.data.network.AnimeThemesApi.themes] call, retries
     * and pauses included. Outcome numbers are kept apart because they are
     * different failures: a partial answer served is a service that
     * answered badly; a permanent failure is a request the service
     * rejected; a transient failure is one the budget ran out on.
     */
    fun recordFetch(
        outcome: Outcome,
        attempts: Int,
        httpCode: Int?,
        responseBytes: Int,
        durationMillis: Long
    ) {
        if (!recording) return
        synchronized(lock) {
            networkFetches++
            when (outcome) {
                Outcome.COMPLETE -> completeAnswers++
                Outcome.PARTIAL -> partialAnswers++
                Outcome.FAILED_PERMANENT -> permanentFailures++
                Outcome.FAILED_TRANSIENT -> transientFailures++
            }
            if (attempts > 1) retries += (attempts - 1).toLong()
            if (responseBytes > 0) responseBytesTotal += responseBytes.toLong()
            if (httpCode != null) lastHttpCode = httpCode
            lastFetchMillis = durationMillis
            if (durationMillis > slowestFetchMillis) slowestFetchMillis = durationMillis
        }
    }

    /** Mirrors the API's outcome vocabulary without importing the network layer. */
    enum class Outcome { COMPLETE, PARTIAL, FAILED_PERMANENT, FAILED_TRANSIENT }

    fun recordCacheWrite(success: Boolean, durationMillis: Long) {
        if (!recording) return
        synchronized(lock) {
            if (success) {
                cacheWrites++
                if (durationMillis > slowestWriteMillis) {
                    slowestWriteMillis = durationMillis
                }
            } else {
                cacheWriteFailures++
            }
        }
    }

    /** Clears every counter. Session start and switch-off both call this. */
    internal fun reset() {
        synchronized(lock) {
            memoryHits = 0L
            diskHits = 0L
            networkFetches = 0L
            completeAnswers = 0L
            partialAnswers = 0L
            permanentFailures = 0L
            transientFailures = 0L
            retries = 0L
            responseBytesTotal = 0L
            lastHttpCode = null
            slowestFetchMillis = 0L
            lastFetchMillis = 0L
            cacheWrites = 0L
            cacheWriteFailures = 0L
            slowestWriteMillis = 0L
            slowestDiskReadMillis = 0L
        }
    }

    /** Whether anything has been measured yet this session. */
    internal fun hasData(): Boolean = synchronized(lock) {
        memoryHits + diskHits + networkFetches + cacheWrites + cacheWriteFailures > 0L
    }

    /**
     * This session as report lines, or empty when nothing was measured -
     * the same contract as the frame-health section it sits beside, so a
     * session with no theme loads adds no section at all.
     */
    internal fun section(): String {
        if (!recording && !hasData()) return ""
        return synchronized(lock) {
            if (memoryHits + diskHits + networkFetches + cacheWrites +
                cacheWriteFailures == 0L
            ) {
                return@synchronized ""
            }
            buildString {
                appendLine("AnimeThemes theme loading")
                appendLine(
                    "  Served from memory: $memoryHits · disk: $diskHits · " +
                        "network fetches: $networkFetches"
                )
                appendLine(
                    "  Answers complete: $completeAnswers · partial: $partialAnswers · " +
                        "failed permanent: $permanentFailures · failed transient: $transientFailures"
                )
                if (retries > 0L) appendLine("  Retries spent: $retries")
                if (networkFetches > 0L) {
                    appendLine(
                        "  Fetch time last: ${lastFetchMillis}ms · slowest: ${slowestFetchMillis}ms"
                    )
                    appendLine("  Response bytes received: $responseBytesTotal")
                    lastHttpCode?.let { appendLine("  Last HTTP status: $it") }
                }
                if (slowestDiskReadMillis > 0L) {
                    appendLine("  Slowest disk read: ${slowestDiskReadMillis}ms")
                }
                if (cacheWrites > 0L || cacheWriteFailures > 0L) {
                    appendLine(
                        "  Cache writes: $cacheWrites" +
                            if (cacheWriteFailures > 0L) {
                                " ($cacheWriteFailures failed)"
                            } else {
                                ""
                            } +
                            if (slowestWriteMillis > 0L) {
                                " · slowest ${slowestWriteMillis}ms"
                            } else {
                                ""
                            }
                    )
                }
            }.trimEnd()
        }
    }
}
