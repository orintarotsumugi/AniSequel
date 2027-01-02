package com.anisequel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.anisequel.data.repository.StarPromptPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Never show again" has to survive the process, not only the sheet. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StarPromptPreferencesTest {
    private fun preferences() =
        StarPromptPreferences(ApplicationProvider.getApplicationContext<Context>())

    @Before
    fun reset() = runTest {
        preferences().setDismissed(false)
    }

    @Test
    fun `prompt is eligible on a fresh install`() = runTest {
        assertFalse(preferences().dismissed.first())
    }

    @Test
    fun `never show again is persisted`() = runTest {
        preferences().setDismissed(true)
        assertTrue(preferences().dismissed.first())
    }
}
