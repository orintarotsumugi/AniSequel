package com.anisequel.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.starPromptDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "anisequel_star_prompt_prefs"
)

/**
 * Whether the "star AniSequel on GitHub" prompt has been turned off for good.
 *
 * One flag and nothing else. The ten-minute wait before the first ask is
 * foreground time held in composition ([com.anisequel.ui.components.star.StarPromptHost]),
 * not a stored counter: the prompt is allowed to come back on a later launch
 * when the reader chose "Not now", and a per-install counter would need a disk
 * write on every pause to measure the same thing. "Never show again" is the
 * one answer that has to outlive the process, so it is the one thing stored.
 *
 * The read failure defaults to "not dismissed" for the same reason the first-run
 * preferences do: a temporarily unreadable file should not permanently silence
 * the ask, and the setting itself is left untouched.
 */
class StarPromptPreferences(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val DISMISSED = booleanPreferencesKey("dismissed_forever")
    }

    val dismissed: Flow<Boolean> = appContext.starPromptDataStore.data.map { preferences ->
        preferences[Keys.DISMISSED] ?: false
    }
        .catch { error ->
            if (error is IOException) emit(false) else throw error
        }

    suspend fun setDismissed(dismissed: Boolean) {
        appContext.starPromptDataStore.edit { preferences ->
            preferences[Keys.DISMISSED] = dismissed
        }
    }
}
