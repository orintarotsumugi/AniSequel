package com.anisequel.data.diagnostics

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.StrictMode
import android.view.Choreographer
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.Executor

/**
 * The live half of diagnostics: frames, stalls and warnings, while enabled.
 *
 * Everything here is off until the reader turns the one switch on in
 * Settings > Info > Diagnostics - the same switch that gates crash reports,
 * because "keep records of how the app ran" is one permission, not three.
 * The session is started from the Application when the stored switch is on
 * and from the switch itself when it flips, and stopped (with the stored
 * files cleared) when it flips off.
 *
 * ## What it observes, and the honest limits of each
 *
 *  - **Frames (Choreographer).** Frame-to-frame spans on the main thread:
 *    drops, severe frames, streaks and stalls. A span over five seconds is
 *    a background return, not a stall - see [JankStats].
 *  - **Stalls become warnings.** A stall is the closest thing to "the app
 *    froze here" a frame callback can claim, and it lands in the log with
 *    its wall-clock time so a report can be lined up against what the
 *    reader was doing.
 *  - **Memory pressure (`onTrimMemory`).** The system's own statement that
 *    it wanted memory back, at the level it asked. A lag report that ends
 *    in a trim storm is a different bug from one that does not.
 *  - **StrictMode thread violations.** Disk or network work on the main
 *    thread, observed through a listener rather than the logcat penalty.
 *    The thread policy found at start is restored on stop; nothing is made
 *    fatal, and the violations themselves are the warning.
 *
 * What it deliberately does not do: record which screen was showing, what
 * was tapped, or any content. Frame times and violation stack frames are
 * the whole payload, for the same reason the crash report carries no
 * account id - the promise on the About page is about *content*, and a
 * diagnostics file that quietly kept a browsing history would break it.
 *
 * The session file is flushed when the last activity stops (the app going
 * to the background is when a reader is most likely to come and look) and
 * its contents are folded into the crash report when one is written, so a
 * crash caused by the jank it was preceded by carries both. Nothing here
 * throws outward: a diagnostics feature that can crash the app it watches
 * is worse than none, so every entry point is guarded.
 */
object DiagnosticsSession {

    private val stats = JankStats()
    private val warnings = WarningLog()

    @Volatile
    private var running = false

    @Volatile
    private var lastFrameNanos = 0L

    /**
     * The thread policy that was active before [start] installed the
     * diagnostics one. Stop used to set LAX unconditionally while its KDoc
     * promised to restore what StrictMode found; a host build or test policy
     * was silently discarded on the way out.
     */
    @Volatile
    private var previousThreadPolicy: StrictMode.ThreadPolicy? = null

    private val mainHandler = Handler(Looper.getMainLooper())

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            val previous = lastFrameNanos
            lastFrameNanos = frameTimeNanos
            if (previous != 0L) {
                val duration = frameTimeNanos - previous
                val now = System.currentTimeMillis()
                val stalled = runCatching { stats.recordFrame(duration, now) }
                    .getOrDefault(false)
                if (stalled) {
                    warnings.add(now, "Main thread stalled for ${duration / 1_000_000}ms")
                }
            }
            if (running) {
                runCatching {
                    Choreographer.getInstance().postFrameCallback(this)
                }
            }
        }
    }

    private val trimCallbacks = object : ComponentCallbacks2 {
        override fun onTrimMemory(level: Int) {
            warnings.add(
                System.currentTimeMillis(),
                "Memory pressure: ${trimLevelName(level)}"
            )
        }

        // onLowMemory is deprecated as a callback and abstract in the
        // stubbed android.jar, so it must be overridden to implement the
        // interface - and nothing calls it directly. Marked @Deprecated
        // (the compiler's own suggestion) rather than suppressed: marking
        // is what silences the override warning, and the message says why
        // the body is still here. The system still delivers it, and a
        // low-memory event is exactly what a lag report needs to hear.
        @Deprecated("Still delivered by the system; kept deliberately.")
        override fun onLowMemory() {
            warnings.add(System.currentTimeMillis(), "Memory pressure: onLowMemory")
        }

        override fun onConfigurationChanged(newConfig: Configuration) = Unit
    }

    /**
     * Background flush: when the last activity stops, the session so far is
     * written, so the file the card shows is never more than one
     * home-press stale. A rotation does not flush - one activity stops and
     * the next starts in the same breath, and the count only reaches zero
     * when the app itself goes away.
     */
    private var startedActivities = 0
    private var flushContext: Context? = null

    private val lifecycleCallbacks = object :
        android.app.Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: android.app.Activity) {
            startedActivities++
        }

        override fun onActivityStopped(activity: android.app.Activity) {
            startedActivities--
            if (startedActivities <= 0) {
                startedActivities = 0
                flushContext?.let { context -> flush(context) }
            }
        }

        override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: android.app.Activity) = Unit
        override fun onActivityPaused(activity: android.app.Activity) = Unit
        override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: android.app.Activity) = Unit
    }

    private val strictModeListener = StrictMode.OnThreadViolationListener { violation ->
        val where = violation.stackTrace.firstOrNull()?.let { frame ->
            "${frame.className}.${frame.methodName}"
        } ?: "unknown call site"
        warnings.add(
            System.currentTimeMillis(),
            "StrictMode on ${Thread.currentThread().name}: $where"
        )
    }

    /**
     * Starts observing. Idempotent: the Application calls it at launch when
     * the stored switch is on, and the switch calls it when flipped on, and
     * the second call must not reset the session the first one started.
     *
     * Must be called from a thread with a Looper (the main thread, at both
     * call sites); the Choreographer post is itself marshalled to the main
     * handler so a future caller cannot violate that by accident.
     */
    fun start(context: Context, enabled: Boolean) {
        if (!enabled || running) return
        val app = context.applicationContext
        running = true
        stats.reset()
        warnings.clear()
        // The theme-loading counters ride the same switch: measured only
        // under the consent that arms the frames, cleared with them.
        AnimeThemesStats.setRecording(true)
        lastFrameNanos = 0L
        flushContext = app

        runCatching { app.registerComponentCallbacks(trimCallbacks) }
        // Lifecycle registration is an Application method; the context
        // handed in is one (from the Application and the Settings switch
        // alike), and the cast is the honest way to say so.
        runCatching {
            (app as? Application)?.registerActivityLifecycleCallbacks(lifecycleCallbacks)
        }
        runCatching {
            previousThreadPolicy = StrictMode.getThreadPolicy()
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectAll()
                    .penaltyListener(Executor { command -> command.run() }, strictModeListener)
                    .build()
            )
        }
        mainHandler.post {
            runCatching { Choreographer.getInstance().postFrameCallback(frameCallback) }
        }
    }

    /**
     * Stops observing and restores the thread policy StrictMode found.
     *
     * [flush] writes the session file first - the background path - while
     * the switch turning off passes false, because off means the stored
     * reports go too and the card clears them.
     */
    fun stop(context: Context, flush: Boolean) {
        if (!running) {
            if (flush) flush(context)
            return
        }
        if (flush) flush(context)
        running = false
        AnimeThemesStats.setRecording(false)
        val app = context.applicationContext
        runCatching { Choreographer.getInstance().removeFrameCallback(frameCallback) }
        runCatching { app.unregisterComponentCallbacks(trimCallbacks) }
        runCatching {
            (app as? Application)?.unregisterActivityLifecycleCallbacks(lifecycleCallbacks)
        }
        runCatching {
            StrictMode.setThreadPolicy(previousThreadPolicy ?: StrictMode.ThreadPolicy.LAX)
            previousThreadPolicy = null
        }
        flushContext = null
    }

    /** The switch's two positions, from the one place that owns the monitor. */
    fun setEnabled(context: Context, enabled: Boolean) {
        if (enabled) {
            start(context, enabled = true)
        } else {
            stop(context, flush = false)
        }
    }

    fun isRunning(): Boolean = running

    /** The live one-liner for the card, or an empty string before any frame. */
    fun summaryLine(): String = jankHeadline(stats.snapshot())

    /** Whether anything has been measured yet this session. */
    fun hasMeasuredFrames(): Boolean = stats.frames > 0

    /**
     * The sections folded into a crash report: frame health and warnings as
     * they stood when the process died. In-memory only and quick - the
     * handler calling this is on a dying thread - and empty when the
     * session never ran, which keeps an old-style report byte-identical.
     */
    fun crashSections(): String = runCatching {
        joinSections(
            buildSessionSections(stats.snapshot(), warnings.entries()),
            AnimeThemesStats.section()
        )
    }.getOrDefault("")

    /** The session report as it stands right now, header included. */
    fun liveReport(context: Context): String = joinSections(
        buildSessionReport(
            header = CrashReports.header(context),
            stats = stats.snapshot(),
            warnings = warnings.entries()
        ),
        AnimeThemesStats.section()
    )

    /** Two report sections under one blank line; either may be empty. */
    private fun joinSections(first: String, second: String): String = when {
        first.isBlank() -> second
        second.isBlank() -> first
        else -> "$first\n\n$second"
    }

    /** Whether the log holds anything a reader would call a warning. */
    fun hasWarnings(): Boolean = warnings.size() > 0

    /**
     * Adds one warning from outside this file - a refused network batch, a
     * failed lookup - to the same log the frame and memory warnings use, so
     * one report lines them up by time. A no-op while the session is not
     * running: the switch is the promise, and a warning recorded with it
     * off would be kept anyway. One line by construction, like the rest of
     * the log.
     */
    fun recordWarning(source: String, message: String, throwable: Throwable? = null) {
        if (!running) return
        val detail = throwable?.let { failure ->
            " (${failure::class.simpleName}: ${failure.message.orEmpty().singleLine()})"
        }.orEmpty()
        warnings.add(
            System.currentTimeMillis(),
            "$source: $message$detail".singleLine()
        )
    }

    private fun String.singleLine(): String = replace('\n', ' ').replace('\r', ' ')

    /**
     * Writes the session file over the previous one. Synchronous and small
     * (a few dozen lines); called from stop/background paths, never from a
     * frame callback.
     */
    fun flush(context: Context) {
        runCatching {
            val directory = CrashReports.directory(context)
            directory.mkdirs()
            val target = File(directory, CrashReports.SESSION_FILE_NAME)
            // Atomic sibling write, matching CrashReports.recordIn: a reader
            // opening the diagnostics card while a background stop flushes the
            // session must see either the old report or the new one, never a
            // truncated file.
            val temp = File.createTempFile("${CrashReports.SESSION_FILE_NAME}.", ".tmp", directory)
            try {
                temp.writeText(liveReport(context))
                try {
                    Files.move(
                        temp.toPath(),
                        target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
                    )
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(
                        temp.toPath(),
                        target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING
                    )
                }
            } finally {
                runCatching { temp.delete() }
            }
        }
    }

    /** The stored session report, or null when this session never flushed. */
    fun readStored(context: Context): String? = runCatching {
        File(CrashReports.directory(context), CrashReports.SESSION_FILE_NAME)
            .takeIf { it.isFile }
            ?.readText()
    }.getOrNull()?.takeIf { it.isNotBlank() }

    // The RUNNING_* / MODERATE / COMPLETE constants are deprecated in the
    // Java API but are still the values the system sends; their names are
    // the report's vocabulary, so they stay.
    @Suppress("DEPRECATION")
    private fun trimLevelName(level: Int): String = when (level) {
        ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> "RUNNING_MODERATE"
        ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> "RUNNING_LOW"
        ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> "RUNNING_CRITICAL"
        ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> "UI_HIDDEN"
        ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> "BACKGROUND"
        ComponentCallbacks2.TRIM_MEMORY_MODERATE -> "MODERATE"
        ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> "COMPLETE"
        else -> level.toString()
    }
}
