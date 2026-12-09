package com.anisequel.data.diagnostics

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * What one measured session felt like: frame times, drops and stalls.
 *
 * Pure Kotlin on purpose, like the pure half of [CrashReports]: the Android
 * driver that feeds it ([DiagnosticsSession]) needs a Choreographer and a
 * device, but every number a report prints is decided here, where a JVM test
 * can check the arithmetic in milliseconds. A diagnostics feature whose
 * totals can only be verified by watching a device stutter is one nobody
 * verifies.
 *
 * ## What counts as what
 *
 * The frame budget is 60 Hz (16.7 ms) even on a 90/120 Hz panel: a 120 Hz
 * device reports 8.3 ms frames, which are comfortably inside budget, and a
 * dropped frame there still means the UI missed the beat it was given
 * several chances at. Reporting against the rarer denominator understates
 * nothing and overstates only smoothness the reader did not ask about.
 *
 *  - **Dropped** — frames beyond the first in a frame's span
 *    (`duration / budget - 1`), accumulated: a 100 ms hitch is five drops,
 *    not one.
 *  - **Severe** — frames over four budgets (~67 ms), where motion breaks
 *    down rather than merely stuttering.
 *  - **Stall** — a single frame over 250 ms: the main thread was busy, not
 *    merely late, and that is the event a bug report actually needs.
 *  - **Resume gap** — a span over five seconds is the app returning from
 *    the background, where no frames are produced at all. Counting it as a
 *    stall would make every home-screen return the worst event of the
 *    session; instead it is counted separately and excluded.
 */
class JankStats {

    /** Frames measured, excluding resume gaps. */
    var frames: Long = 0
        private set

    /** Accumulated dropped frames (see the class doc). */
    var droppedFrames: Long = 0
        private set

    /** Frames over four frame budgets. */
    var severeFrames: Long = 0
        private set

    /** Single frames over [STALL_NANOS] — the main thread was blocked, not late. */
    var stalls: Long = 0
        private set

    /** The longest single frame, in nanoseconds. */
    var worstFrameNanos: Long = 0
        private set

    /** When the worst stall happened (epoch millis), or 0 before the first. */
    var worstStallAtMillis: Long = 0
        private set

    /** Consecutive over-budget frames right now, and the longest run seen. */
    var currentStreak: Long = 0
        private set
    var longestStreak: Long = 0
        private set

    /** Spans treated as background returns rather than stalls. */
    var resumeGaps: Long = 0
        private set

    /** Total counted frame time, the denominator of the average frame rate. */
    private var elapsedNanos: Long = 0

    /**
     * Records one frame span. Returns true when the span was a stall, so the
     * driver can turn exactly those frames into warning lines without
     * re-deriving the threshold.
     */
    fun recordFrame(durationNanos: Long, atMillis: Long): Boolean {
        if (durationNanos >= BACKGROUND_GAP_NANOS) {
            resumeGaps++
            currentStreak = 0
            return false
        }
        if (durationNanos <= 0) return false

        frames++
        elapsedNanos += durationNanos
        if (durationNanos > worstFrameNanos) worstFrameNanos = durationNanos

        if (durationNanos > FRAME_BUDGET_NANOS) {
            droppedFrames += durationNanos / FRAME_BUDGET_NANOS - 1
            currentStreak++
            if (currentStreak > longestStreak) longestStreak = currentStreak
        } else {
            currentStreak = 0
        }
        if (durationNanos > SEVERE_NANOS) severeFrames++

        val stalled = durationNanos > STALL_NANOS
        if (stalled) {
            stalls++
            if (durationNanos == worstFrameNanos) worstStallAtMillis = atMillis
        }
        return stalled
    }

    fun snapshot(): JankSnapshot = JankSnapshot(
        frames = frames,
        droppedFrames = droppedFrames,
        severeFrames = severeFrames,
        stalls = stalls,
        worstFrameMillis = worstFrameNanos / 1_000_000,
        worstStallAtMillis = worstStallAtMillis,
        longestStreak = longestStreak,
        resumeGaps = resumeGaps,
        averageFps = if (elapsedNanos > 0) {
            frames * 1_000_000_000.0 / elapsedNanos
        } else {
            0.0
        }
    )

    fun reset() {
        frames = 0
        droppedFrames = 0
        severeFrames = 0
        stalls = 0
        worstFrameNanos = 0
        worstStallAtMillis = 0
        currentStreak = 0
        longestStreak = 0
        resumeGaps = 0
        elapsedNanos = 0
    }

    companion object {
        /** One 60 Hz frame. */
        const val FRAME_BUDGET_NANOS = 16_666_667L

        /** Four budgets: motion stops reading as motion. */
        const val SEVERE_NANOS = 4 * FRAME_BUDGET_NANOS

        /** A quarter second in one frame is a blocked main thread. */
        const val STALL_NANOS = 250_000_000L

        /** Past this the app was backgrounded, not stalled. */
        const val BACKGROUND_GAP_NANOS = 5_000_000_000L
    }
}

/** One session's frame health, in the units a report prints. */
data class JankSnapshot(
    val frames: Long = 0,
    val droppedFrames: Long = 0,
    val severeFrames: Long = 0,
    val stalls: Long = 0,
    val worstFrameMillis: Long = 0,
    val worstStallAtMillis: Long = 0,
    val longestStreak: Long = 0,
    val resumeGaps: Long = 0,
    val averageFps: Double = 0.0
)

/** One timestamped warning: a stall, a memory trim, a StrictMode violation. */
data class WarningEntry(val atMillis: Long, val message: String)

/**
 * A bounded, oldest-first log of warnings.
 *
 * Bounded because the thing being diagnosed can be the log's own producer: a
 * main thread that stalls every frame would otherwise grow this list until
 * the diagnostics feature OOMs the app it was panicking about. Sixty lines
 * is far past the handful a report needs, and the oldest are the ones a
 * reader chasing *this* crash has already moved past.
 *
 * Synchronized because the producers are not one thread: frames arrive on
 * the main thread, StrictMode on whatever thread violated, trims on the
 * main thread again. The lock is uncontended in practice and held for nanoseconds.
 */
class WarningLog(private val capacity: Int = DEFAULT_CAPACITY) {

    private val entries = ArrayDeque<WarningEntry>()

    @Synchronized
    fun add(atMillis: Long, message: String) {
        entries.addLast(WarningEntry(atMillis, message))
        while (entries.size > capacity) entries.removeFirst()
    }

    @Synchronized
    fun entries(): List<WarningEntry> = entries.toList()

    @Synchronized
    fun clear() {
        entries.clear()
    }

    @Synchronized
    fun size(): Int = entries.size

    companion object {
        const val DEFAULT_CAPACITY = 60
    }
}

/**
 * The session-diagnostics sections: frame health, then the warnings.
 *
 * Pure so the format is pinnable like [CrashReports.buildReport]'s. Times
 * are wall-clock `HH:mm:ss` in the device zone - a report is read against
 * "when did it stutter", not against an epoch nobody can picture.
 */
internal fun buildSessionSections(
    stats: JankSnapshot,
    warnings: List<WarningEntry>
): String {
    if (stats.frames == 0L && warnings.isEmpty()) return ""
    val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
    return buildString {
        appendLine("Session frame health")
        appendLine(
            "  Frames measured: ${stats.frames} " +
                "(avg ${formatFps(stats.averageFps)} fps)"
        )
        appendLine("  Dropped frames (>16.7ms): ${stats.droppedFrames}")
        appendLine("  Severe frames (>66ms): ${stats.severeFrames}")
        appendLine("  Worst frame: ${stats.worstFrameMillis}ms")
        if (stats.stalls > 0) {
            val whenText = if (stats.worstStallAtMillis > 0) {
                " at ${timeFormat.format(Date(stats.worstStallAtMillis))}"
            } else {
                ""
            }
            appendLine(
                "  Main-thread stalls (>250ms): ${stats.stalls}$whenText"
            )
        }
        appendLine("  Longest jank streak: ${stats.longestStreak} frames")
        if (stats.resumeGaps > 0) {
            appendLine("  Background returns excluded: ${stats.resumeGaps}")
        }
        if (warnings.isNotEmpty()) {
            appendLine()
            appendLine("Warnings (${warnings.size})")
            warnings.forEach { warning ->
                appendLine(
                    "  [${timeFormat.format(Date(warning.atMillis))}] ${warning.message}"
                )
            }
        }
    }.trimEnd()
}

/** The whole session-diagnostics file: the crash header, then the sections. */
internal fun buildSessionReport(
    header: String,
    stats: JankSnapshot,
    warnings: List<WarningEntry>
): String {
    val sections = buildSessionSections(stats, warnings)
    return if (sections.isEmpty()) {
        header
    } else {
        "$header\n\n$sections"
    }
}

/**
 * The card's one line: the session in a sentence.
 *
 * Empty when nothing has been measured yet, so the card can show its
 * "collecting" line instead of zeroes that read as a verdict.
 */
internal fun jankHeadline(stats: JankSnapshot): String {
    if (stats.frames == 0L) return ""
    return buildString {
        append("Avg ${formatFps(stats.averageFps)} fps")
        append(" · ${stats.droppedFrames} dropped")
        if (stats.severeFrames > 0) append(" · ${stats.severeFrames} severe")
        if (stats.stalls > 0) {
            append(" · ${stats.stalls} stall${if (stats.stalls == 1L) "" else "s"}")
        }
        append(" · worst frame ${stats.worstFrameMillis}ms")
    }
}

private fun formatFps(fps: Double): String =
    String.format(Locale.US, "%.0f", fps)

/**
 * The stored session report's summary line, for a card reading last
 * session's file before this session has measured anything.
 *
 * [buildSessionSections] writes a fixed "Frames measured" line second, so
 * the headline is that line rather than the section title above it.
 */
internal fun sessionHeadline(report: String): String =
    report.lineSequence()
        .firstOrNull { it.contains("Frames measured:") }
        ?.trim()
        ?: "Session diagnostics"
