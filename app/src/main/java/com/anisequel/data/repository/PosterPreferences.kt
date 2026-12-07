package com.anisequel.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.anisequel.data.model.StoredPosterDesign
import com.anisequel.data.model.StoredPosterMediaEdits
import com.anisequel.data.model.StoredPosterMediaEditsDocument
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterMediaEdits
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.posterDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "anisequel_poster_prefs"
)

/**
 * The poster exporter's two kinds of memory, kept in separate files.
 *
 * ## Why the design and the per-title edits are not one document
 *
 * They have different lifetimes. The design is a *preference* - the reader's
 * theme, layout and switches, which they expect to find again on the next title
 * and after a restart. The edits are about one title: a rewritten title line, a
 * hidden genre. Folding them together means loading a template has to be careful
 * not to write one title's text into every other, and it is exactly that care
 * that a version bump later forgets. Two keys, two owners.
 *
 * ## Why the last title's edits are not written on every keystroke
 *
 * Only when the exporter closes, and only if something changed. A DataStore write
 * per character of the title field would be a file write per frame of typing, and
 * the reader would still be looking at the same poster.
 *
 * ## Why a decode failure falls back rather than throws
 *
 * This restores a draft. A corrupt file - written by an incompatible older build,
 * or truncated by a kill mid-write - should open the exporter on its defaults,
 * not crash the title page that was doing something else entirely.
 */
class PosterPreferences(private val context: Context) {

    // Its own Moshi, like RecommendationPreferences: a preference file has no
    // relationship with AniList's wire format, and building it here keeps the
    // encoding readable in a plain JVM test.
    private val designAdapter = Moshi.Builder()
        .build()
        .adapter(StoredPosterDesign::class.java)
    private val editsAdapter = Moshi.Builder()
        .build()
        .adapter(StoredPosterMediaEditsDocument::class.java)

    /** Emits the stored design, decoded, every time it changes. */
    val design: Flow<PosterDesign> = context.posterDataStore.data.map { preferences ->
        decodeDesign(preferences[DESIGN_KEY])
    }

    suspend fun loadDesign(): PosterDesign = decodeDesign(
        context.posterDataStore.data.first()[DESIGN_KEY]
    )

    suspend fun saveDesign(design: PosterDesign) {
        val encoded = designAdapter.toJson(StoredPosterDesign.from(design.normalized()))
        context.posterDataStore.edit { preferences ->
            preferences[DESIGN_KEY] = encoded
        }
    }

    suspend fun loadEdits(namespaceKey: String): PosterMediaEdits =
        loadAllEdits()[namespaceKey] ?: PosterMediaEdits()

    /** Every title's edits, for a ViewModel that opens more than one title in its lifetime. */
    suspend fun loadAllEdits(): Map<String, PosterMediaEdits> {
        val raw = context.posterDataStore.data.first()[EDITS_KEY]
        return decodeEdits(raw)
    }

    /**
     * Writes one title's edits, keeping every other title's.
     *
     * Read-modify-write of the whole document because DataStore's update block is
     * not suspend; the document is small (a few hundred bytes per title), and the
     * alternative is a key per title with no way to enumerate them for cleanup.
     */
    suspend fun saveEdits(namespaceKey: String, edits: PosterMediaEdits) {
        val normalized = edits.normalized()
        context.posterDataStore.edit { preferences ->
            val document = decodeStoredEdits(preferences[EDITS_KEY]).toMutableMap()
            if (normalized == PosterMediaEdits()) {
                document.remove(namespaceKey)
            } else {
                document[namespaceKey] = StoredPosterMediaEdits.from(normalized)
            }
            preferences[EDITS_KEY] = editsAdapter.toJson(
                StoredPosterMediaEditsDocument(edits = document)
            )
        }
    }

    fun decodeDesign(raw: String?): PosterDesign {
        if (raw.isNullOrBlank()) return PosterDesign()
        return runCatching { designAdapter.fromJson(raw) }
            .getOrNull()
            ?.toDesign()
            ?: PosterDesign()
    }

    fun decodeEdits(raw: String?): Map<String, PosterMediaEdits> =
        decodeStoredEdits(raw).mapValues { (_, stored) -> stored.toDomain() }

    /**
     * The stored entries, so a write of one title does not re-spell the others.
     *
     * Round-tripping the whole document through the domain type and back is where
     * a save of title A would quietly normalise title B - dropping its whitespace,
     * or a custom text this build's length limit no longer agrees with.
     */
    private fun decodeStoredEdits(raw: String?): Map<String, StoredPosterMediaEdits> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching { editsAdapter.fromJson(raw) }
            .getOrNull()
            ?.edits
            ?: emptyMap()
    }

    private companion object {
        val DESIGN_KEY = stringPreferencesKey("poster_design")
        val EDITS_KEY = stringPreferencesKey("poster_media_edits")
    }
}
