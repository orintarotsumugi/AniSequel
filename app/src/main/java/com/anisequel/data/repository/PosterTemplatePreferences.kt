package com.anisequel.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.anisequel.data.model.StoredPosterTemplate
import com.anisequel.data.model.StoredPosterTemplateDocument
import com.anisequel.domain.poster.PosterTemplate
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.posterTemplateDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "anisequel_poster_template_prefs"
)

/**
 * The reader's saved poster designs.
 *
 * ## Why one JSON document rather than a key per template
 *
 * A rename has to change the id *and* the name atomically, and a delete has to
 * leave nothing behind - the per-key form of that is a write, a delete and a
 * rewrite of the index, three chances to disagree. This library is a few dozen
 * designs at most, so the document is read and written whole, the way
 * `TierListPreferences` treats a list's own settings.
 *
 * ## Why a corrupt document is empty rather than fatal
 *
 * Templates are conveniences: an exporter that cannot read them can still make a
 * poster, and the alternative is a title page that crashes because a preference
 * file was truncated. The reader loses the saved designs and is told nothing,
 * which is the honest failure for state that was never load-bearing.
 */
class PosterTemplatePreferences(private val context: Context) {

    private val adapter = Moshi.Builder()
        .build()
        .adapter(StoredPosterTemplateDocument::class.java)

    /** Emits every saved template, newest first. */
    val templates: Flow<List<PosterTemplate>> = context.posterTemplateDataStore.data.map {
        preferences -> decode(preferences[KEY])
    }

    suspend fun save(template: PosterTemplate): PosterTemplate {
        val stamped = template.normalized().let { normalized ->
            val existing = normalized.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis()
            normalized.copy(
                id = normalized.id.ifBlank { UUID.randomUUID().toString() },
                createdAt = existing,
                updatedAt = System.currentTimeMillis()
            )
        }
        mutate { current ->
            val index = current.indexOfFirst { it.id == stamped.id }
            if (index >= 0) current.toMutableList().apply { set(index, stamped) }
            else current + stamped
        }
        return stamped
    }

    suspend fun delete(id: String) {
        mutate { current -> current.filterNot { it.id == id } }
    }

    /** @return the edited template, or null when the id is gone. */
    suspend fun rename(id: String, name: String): PosterTemplate? {
        var renamed: PosterTemplate? = null
        mutate { current ->
            current.map { template ->
                if (template.id == id) {
                    template.copy(name = name, updatedAt = System.currentTimeMillis())
                        .normalized()
                        .also { renamed = it }
                } else {
                    template
                }
            }
        }
        return renamed
    }

    fun decode(raw: String?): List<PosterTemplate> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { adapter.fromJson(raw) }
            .getOrNull()
            ?.templates
            ?.map { it.toDomain() }
            ?.filter { it.id.isNotBlank() && it.name.isNotBlank() }
            // One row per id. The library keys its list on the id, and a document
            // that somehow carried the same id twice crashed it with a duplicate
            // key before the reader saw a single row. A duplicate is not a record
            // either way, so the first copy wins and the file is rewritten clean
            // on the next save.
            ?.distinctBy { it.id }
            ?.sortedByDescending { it.updatedAt }
            ?: emptyList()
    }

    private suspend fun mutate(
        change: (List<PosterTemplate>) -> List<PosterTemplate>
    ) {
        context.posterTemplateDataStore.edit { preferences ->
            val updated = change(decode(preferences[KEY]))
            preferences[KEY] = adapter.toJson(
                StoredPosterTemplateDocument(
                    templates = updated.map(StoredPosterTemplate::from)
                )
            )
        }
    }

    private companion object {
        val KEY = stringPreferencesKey("poster_templates")
    }
}
