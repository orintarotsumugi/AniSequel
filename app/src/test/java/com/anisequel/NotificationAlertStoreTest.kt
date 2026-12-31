package com.anisequel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.anisequel.data.notifications.NotificationAlertStore
import com.anisequel.domain.notifications.NotificationDeliveryState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The alert DataStore's account-keyed reset path, through the real file. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationAlertStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `resetting delivery history clears the cursor but keeps the switches`() = runTest {
        val store = NotificationAlertStore(context)
        val account = 99_401
        val original = store.loadPreferences()
        try {
            store.setEnabled(true)
            store.setIntervalMinutes(45)
            store.save(
                account,
                NotificationDeliveryState(
                    baselineEstablished = true,
                    deliveredThroughId = 500,
                    deliveredIds = setOf(501, 502),
                    lastCheckedAtMillis = 123_456L,
                    lastAlertCount = 2,
                    resumePage = 4
                )
            )

            store.resetDeliveryState(account)

            assertEquals(NotificationDeliveryState(), store.load(account))
            val after = store.loadPreferences()
            assertTrue("reset must not turn background alerts off", after.enabled)
            assertEquals("reset must keep the chosen interval", 45, after.intervalMinutes)
        } finally {
            store.setEnabled(original.enabled)
            store.setIntervalMinutes(original.intervalMinutes)
        }
    }
}
