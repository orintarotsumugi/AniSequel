package com.anisequel.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.anisequel.data.model.StoredRecommendationPreferences
import com.anisequel.domain.recommend.RecommendationProfile
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.recommendationDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "anisequel_recommendation_prefs"
)

/**
 * The reader's last recommendation choices.
 *
 * One JSON document under one key rather than a key per category: the profile is
 * a single value the screen edits as a whole, and a partial write would leave
 * "seed from this title" next to "genres from the last taste profile". A decode
 * failure (a file written by an incompatible older build) falls back to the
 * defaults rather than crashing a screen that is only trying to restore a draft.
 *
 * Written on Apply, and when the seed or mode changes, not on every chip: the
 * reader's *applied* preferences are what should come back, not every genre they
 * tapped and backed out of. Picking a title is a decision the next Apply needs,
 * so it is worth remembering before that press.
 */
class RecommendationPreferences(private val context: Context) {

    // Its own Moshi rather than the network client's: a preferences file has no
    // relationship with AniList's wire format, and building it here keeps this
    // class loadable in a plain JVM test without dragging in Coil or a Context.
    private val adapter = Moshi.Builder()
        .build()
        .adapter(StoredRecommendationPreferences::class.java)

    /** Emits the stored profile, decoded, every time it changes. */
    val profile: Flow<RecommendationProfile> = context.recommendationDataStore.data.map { preferences ->
        decode(preferences[KEY])
    }

    suspend fun load(): RecommendationProfile = profile.first()

    suspend fun save(profile: RecommendationProfile) {
        val encoded = adapter.toJson(StoredRecommendationPreferences.from(profile))
        context.recommendationDataStore.edit { preferences ->
            preferences[KEY] = encoded
        }
    }

    /** Back to the shipped defaults, used by Reset and by the tests. */
    suspend fun clear() {
        context.recommendationDataStore.edit { preferences ->
            preferences.remove(KEY)
        }
    }

    /** Decodes a stored document, falling back to the defaults on any failure. */
    fun decode(raw: String?): RecommendationProfile {
        if (raw.isNullOrBlank()) return RecommendationProfile()
        return runCatching { adapter.fromJson(raw) }
            .getOrNull()
            ?.toProfile()
            ?: RecommendationProfile()
    }

    private companion object {
        val KEY = stringPreferencesKey("recommendation_profile")
    }
}
