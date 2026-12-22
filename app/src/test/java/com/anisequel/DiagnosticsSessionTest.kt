package com.anisequel

import android.app.Application
import android.os.StrictMode
import androidx.test.core.app.ApplicationProvider
import com.anisequel.data.diagnostics.DiagnosticsSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The parts of the live diagnostics session that need Android's StrictMode.
 *
 * The frame arithmetic is pure and lives in JankStatsTest. What can only be
 * checked with the Android runtime is that the session leaves the StrictMode
 * thread policy the way it found it: the KDoc promised that, but stop used to
 * set LAX unconditionally and silently discard any policy a host or test had
 * installed before diagnostics started.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DiagnosticsSessionTest {

    @Test
    fun `stopping diagnostics restores the previous StrictMode policy`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        DiagnosticsSession.stop(context, flush = false)
        val original = StrictMode.ThreadPolicy.Builder().detectDiskReads().build()
        StrictMode.setThreadPolicy(original)
        try {
            DiagnosticsSession.start(context, enabled = true)
            assertNotEquals(
                "diagnostics should install its own StrictMode listener policy",
                original.toString(),
                StrictMode.getThreadPolicy().toString()
            )

            DiagnosticsSession.stop(context, flush = false)

            assertEquals(
                "stop must put back the policy it found, not force LAX",
                original.toString(),
                StrictMode.getThreadPolicy().toString()
            )
        } finally {
            DiagnosticsSession.stop(context, flush = false)
            StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.LAX)
        }
    }
}
