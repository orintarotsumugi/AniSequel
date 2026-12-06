package com.anisequel.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.anisequel.data.model.StoredNextUpState
import com.anisequel.domain.discovery.DiscoveryMediaType
import com.anisequel.domain.discovery.NextUpDocument
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * The storage boundary Next Up needs.
 *
 * An interface rather than the concrete class because the ViewModel's persistence
 * and undo rules are tested on the JVM with an in-memory store; DataStore only
 * appears in its own Robolectric test. The implementation is keyed by account and
 * media type, so switching accounts cannot surface the previous reader's saved
 * titles - the same rule the AniList list caches follow.
 */
interface NextUpStore {
    suspend fun load(accountId: Int, type: DiscoveryMediaType): NextUpDocument

    suspend fun save(accountId: Int, type: DiscoveryMediaType, document: NextUpDocument)

    suspend fun lastMediaType(accountId: Int): DiscoveryMediaType?

    suspend fun saveLastMediaType(accountId: Int, type: DiscoveryMediaType)
}

private val Context.nextUpDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "anisequel_next_up_prefs"
)

/**
 * Next Up's decisions and filters, one JSON document per account and media type.
 *
 * One document rather than a key per collection: saving a decision has to update
 * three lists, the picker session and the undo record atomically, and separate
 * keys would let a process death between two edits leave a title in both Saved
 * and Next Queue. A decode failure falls back to an empty document - the reader
 * loses the local queue, but a corrupt preference file cannot crash a tab that
 * is only trying to restore it.
 *
 * The media type is part of every key *and* every stored entry. The duplication
 * is deliberate: a copied file or a changed key builder still cannot put a manga
 * id into the anime queue when [StoredNextUpState.toDocument] filters by type.
 */
class NextUpPreferences(private val context: Context) : NextUpStore {

    // Its own Moshi, like RecommendationPreferences: this file is not AniList's
    // wire format and has no reason to share the network client's configuration.
    private val adapter = Moshi.Builder()
        .build()
        .adapter(StoredNextUpState::class.java)

    override suspend fun load(accountId: Int, type: DiscoveryMediaType): NextUpDocument {
        val raw = context.nextUpDataStore.data.first()[stateKey(accountId, type)]
        return decode(raw, type)
    }

    override suspend fun save(
        accountId: Int,
        type: DiscoveryMediaType,
        document: NextUpDocument
    ) {
        // A decision plus its undo snapshot can be large, and serialising it on
        // the caller's main thread was a visible hitch on every swipe. The
        // encoding is pure CPU, so Default rather than IO.
        val encoded = withContext(Dispatchers.Default) {
            adapter.toJson(StoredNextUpState.from(document))
        }
        context.nextUpDataStore.edit { preferences ->
            preferences[stateKey(accountId, type)] = encoded
        }
    }

    override suspend fun lastMediaType(accountId: Int): DiscoveryMediaType? {
        val raw = context.nextUpDataStore.data.first()[lastTypeKey(accountId)]
        return DiscoveryMediaType.fromApi(raw)
    }

    override suspend fun saveLastMediaType(accountId: Int, type: DiscoveryMediaType) {
        context.nextUpDataStore.edit { preferences ->
            preferences[lastTypeKey(accountId)] = type.apiValue
        }
    }

    internal fun decode(raw: String?, type: DiscoveryMediaType): NextUpDocument {
        if (raw.isNullOrBlank()) return NextUpDocument()
        return runCatching { adapter.fromJson(raw) }
            .getOrNull()
            ?.toDocument(type)
            ?.sanitizedFor(type)
            ?: NextUpDocument()
    }

    private fun stateKey(accountId: Int, type: DiscoveryMediaType) =
        stringPreferencesKey("state_${accountId}_${type.apiValue.lowercase(Locale.ROOT)}")

    private fun lastTypeKey(accountId: Int) = stringPreferencesKey("last_type_$accountId")
}
