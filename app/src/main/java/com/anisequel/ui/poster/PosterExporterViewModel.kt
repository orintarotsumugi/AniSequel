/*
 * The poster studio ViewModel. resetDesign() and restoreDesign() back the
 * Reset design + Undo flow adapted from AniSync
 * (https://github.com/Marco-9456/AniSync) by Marco-9456 / Mohammed.Aldakhil
 * (https://github.com/Marco-9456), licensed under the GNU General Public
 * License v3.0. Upstream reference:
 * presentation/share/studio/ShareStudioScreen.kt. The rest is AniSequel's.
 * See THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.ui.poster

import com.anisequel.ui.poster.render.PosterComposition

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.posterUrl
import com.anisequel.data.repository.PosterPreferences
import com.anisequel.data.repository.PosterTemplatePreferences
import com.anisequel.domain.poster.MAX_CUSTOM_TEXT_ENTRIES
import com.anisequel.domain.poster.MAX_CUSTOM_TEXT_LENGTH
import com.anisequel.domain.poster.PosterBackgroundMode
import com.anisequel.domain.poster.PosterContent
import com.anisequel.domain.poster.PosterCustomText
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterDimensionPreset
import com.anisequel.domain.poster.PosterElement
import com.anisequel.domain.poster.PosterExportResolution
import com.anisequel.domain.poster.PosterEpisodeAccent
import com.anisequel.domain.poster.PosterEpisodeEffect
import com.anisequel.domain.poster.PosterMediaEdits
import com.anisequel.domain.poster.PosterSynopsisLength
import com.anisequel.domain.poster.PosterSynopsisSignal
import com.anisequel.domain.poster.PosterTemplate
import com.anisequel.domain.poster.PosterTone
import com.anisequel.domain.poster.nextPosterTemplateName
import com.anisequel.domain.poster.resolvePosterContent
import com.anisequel.domain.poster.withTemplate
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

internal data class PosterNotice(val id: Long, val text: String)

internal data class PosterExporterUiState(
    val media: MediaNode? = null,
    val content: PosterContent? = null,
    val design: PosterDesign = PosterDesign(),
    val edits: PosterMediaEdits = PosterMediaEdits(),
    val templates: List<PosterTemplate> = emptyList(),
    val activeTemplateId: String? = null,
    val loading: Boolean = true,
    val notice: PosterNotice? = null
) {
    /**
     * The design and this title's words, together.
     *
     * Everything a poster needs is here: the planner adds the artwork and turns this
     * into a plan, and nothing downstream has to know whether the preview or the
     * exporter is asking.
     */
    val composition: PosterComposition?
        get() = content?.let {
            PosterComposition(
                content = it,
                design = design,
                customTexts = edits.customTexts
            )
        }

    val hiddenGenres: List<String>
        get() = content?.allGenres.orEmpty().filter { it in edits.hiddenGenres }

    val suggestedTemplateName: String
        get() = nextPosterTemplateName(templates.map { it.name })
}

/**
 * The exporter's state, and the only place its two preference stores are written.
 *
 * ## Why this is a ViewModel rather than a remembered object
 *
 * The draft has to survive the dialog being recreated by the system, and a
 * debounced write has to have somewhere to land after the composable is gone.
 * Both are what a ViewModel is for. It also means the DataStore reads happen once
 * for the screen rather than on every rotation.
 *
 * ## Why the content is resolved here rather than in the composable
 *
 * `resolvePosterContent` is pure and cheap, but it reads the media node and both
 * overrides. Keeping the single resolved value beside the design means the
 * preview cannot draw the old title for a frame after the reader changes an
 * override, and the export reads the same value the preview is showing.
 *
 * ## Why the writes are debounced
 *
 * A slider drag is dozens of values a second and a typo in the title is one per
 * key. DataStore writes are atomic file writes; one per frame is the wrong shape
 * for state that only has to be right when the exporter closes. [flush] is called
 * on dismiss, so closing immediately after a drag still persists the last value.
 */
class PosterExporterViewModel(
    private val preferences: PosterPreferences,
    private val templates: PosterTemplatePreferences
) : ViewModel() {

    private val _state = MutableStateFlow(PosterExporterUiState())
    internal val state: StateFlow<PosterExporterUiState> = _state.asStateFlow()

    private var mediaKey: String? = null
    private var coverUrl: String? = null
    private var bannerUrl: String? = null
    private var accentArgb: Int? = null
    private var allEdits: Map<String, PosterMediaEdits> = emptyMap()
    private var designSaveJob: Job? = null
    private var editsSaveJob: Job? = null
    private val pendingEdits = linkedMapOf<String, PosterMediaEdits>()
    // What the reader changed while the initial DataStore load was in flight.
    // The load used to overwrite the design and the current title's edits a
    // moment after the dialog opened, so an early slider drag or keystroke
    // vanished under the stored draft.
    private var designChanged = false
    private val locallyEditedKeys = mutableSetOf<String>()
    private var noticeCounter = 0L
    private var customTextCounter = 0

    init {
        viewModelScope.launch {
            val loadedDesign = preferences.loadDesign()
            val loadedEdits = preferences.loadAllEdits()
            // Local edits win over the stored ones: `allEdits` already holds
            // every updateEdits call made since the ViewModel was created.
            val mergedEdits = loadedEdits + allEdits
            allEdits = mergedEdits
            _state.update { current ->
                val key = mediaKey
                val edits = when {
                    key == null -> current.edits
                    key in locallyEditedKeys -> current.edits
                    else -> mergedEdits[key] ?: current.edits
                }
                current.copy(
                    design = if (designChanged) current.design else loadedDesign,
                    edits = edits,
                    content = current.media?.let { media ->
                        resolvePosterContent(media, edits, coverUrl, bannerUrl, accentArgb)
                    },
                    loading = false
                )
            }
        }
        viewModelScope.launch {
            templates.templates.collect { saved ->
                _state.update { it.copy(templates = saved) }
            }
        }
    }

    /**
     * Hands the exporter the media the Nova page is actually drawing.
     *
     * Called again when the detail response lands under an already-open dialog.
     * The edits are keyed by [namespaceKey], so a richer node updates the art and
     * facts without losing a title the reader just typed.
     */
    fun prepare(media: MediaNode, cover: String?, banner: String?, accent: Int?) {
        val key = media.namespaceKey
        val changedTitle = key != mediaKey
        mediaKey = key
        coverUrl = cover ?: media.posterUrl
        bannerUrl = banner ?: media.bannerImage
        accentArgb = accent
        _state.update { current ->
            val edits = if (changedTitle) {
                allEdits[key] ?: PosterMediaEdits()
            } else {
                current.edits
            }
            current.copy(
                media = media,
                edits = edits,
                content = resolvePosterContent(media, edits, coverUrl, bannerUrl, accentArgb),
                activeTemplateId = if (changedTitle) null else current.activeTemplateId
            )
        }
    }

    fun updateDesign(change: (PosterDesign) -> PosterDesign) {
        val next = change(_state.value.design).normalized()
        designChanged = true
        // Any change to the look means this is no longer the saved template it was
        // applied from - the library's row marked itself as current and went on
        // saying so after a theme, layout or shape change, so the row that was
        // highlighted and the poster on screen could disagree. Applying or updating
        // a template writes `activeTemplateId` back after this.
        _state.update { it.copy(design = next, activeTemplateId = null) }
        designSaveJob?.cancel()
        designSaveJob = viewModelScope.launch {
            delay(250)
            preferences.saveDesign(next)
        }
    }

    fun updateEdits(change: (PosterMediaEdits) -> PosterMediaEdits) {
        val next = change(_state.value.edits).normalized()
        _state.update { current ->
            current.copy(
                edits = next,
                content = current.media?.let { media ->
                    resolvePosterContent(media, next, coverUrl, bannerUrl, accentArgb)
                }
            )
        }
        val key = mediaKey ?: return
        locallyEditedKeys += key
        allEdits = allEdits + (key to next)
        pendingEdits[key] = next
        editsSaveJob?.cancel()
        editsSaveJob = viewModelScope.launch {
            delay(300)
            flushEdits()
        }
    }

    fun chooseTheme(theme: com.anisequel.domain.poster.PosterTheme) =
        updateDesign { it.copy(theme = theme) }

    fun chooseTone(tone: PosterTone) = updateDesign { it.copy(tone = tone) }

    fun chooseBackgroundMode(mode: PosterBackgroundMode) =
        updateDesign { it.copy(backgroundMode = mode) }

    fun setBackgroundStrength(strength: Float) =
        updateDesign { it.copy(backgroundStrength = strength) }

    fun chooseBackgroundArgb(argb: Long?) = updateDesign { it.copy(backgroundArgb = argb) }

    fun chooseLayout(layout: com.anisequel.domain.poster.PosterLayout) =
        updateDesign { it.copy(layout = layout) }

    fun chooseAlignment(alignment: com.anisequel.domain.poster.PosterAlignment) =
        updateDesign { it.copy(alignment = alignment) }

    fun chooseDensity(density: com.anisequel.domain.poster.PosterDensity) =
        updateDesign { it.copy(density = density) }

    fun setTextScale(scale: Float) = updateDesign { it.copy(textScale = scale) }

    fun setDisplayScale(scale: Float) = updateDesign { it.copy(displayScale = scale) }

    fun setSpacing(spacing: Float) = updateDesign { it.copy(spacing = spacing) }

    fun chooseEpisodeAccent(accent: PosterEpisodeAccent) =
        updateDesign { it.copy(episodeAccent = accent) }

    fun chooseEpisodeEffect(effect: PosterEpisodeEffect) =
        updateDesign { it.copy(episodeEffect = effect) }

    fun choosePreset(preset: PosterDimensionPreset) = updateDesign { design ->
        if (preset == PosterDimensionPreset.CUSTOM) {
            // The shape that is on the poster now, as a pair: see `shapePair`. The
            // boxes used to be set from the resolved sides one at a time and a
            // 9:16 poster came back a pixel narrower than the one on screen.
            val (shapeWidth, shapeHeight) = design.shapePair()
            design.copy(
                preset = preset,
                width = shapeWidth,
                height = shapeHeight
            )
        } else {
            // The shape, at the resolution already chosen: the pair stored here is
            // only what the size fields show, and the resolved size is
            // `preset` scaled by `export`.
            design.copy(preset = preset, width = preset.width, height = preset.height)
        }
    }

    fun chooseExport(resolution: PosterExportResolution) = updateDesign { design ->
        // One field on every shape: the boxes hold a proportion and the resolution
        // holds the pixels, so Custom has nothing of its own to rescale here. It
        // used to scale the typed sides by the ratio of the two long sides, which
        // turned a 1600 x 2000 shape into 4096 x 4096 - a different poster - the
        // moment the reader asked for a bigger file.
        design.copy(export = resolution)
    }

    fun setCustomDimensions(width: Int, height: Int) = updateDesign {
        it.copy(
            preset = PosterDimensionPreset.CUSTOM,
            width = width.coerceAtLeast(1),
            height = height.coerceAtLeast(1)
        )
    }

    /** Puts every design field back to the built-in defaults. */
    fun resetDesign() {
        updateDesign { PosterDesign() }
    }

    /** Restores a design captured before a reset, backing the snackbar's Undo. */
    fun restoreDesign(design: PosterDesign) {
        updateDesign { design }
    }

    /**
     * Restores the saved-template marker that resetDesign cleared. Called right
     * after [restoreDesign] so an Undo puts the template row back in agreement
     * with the poster instead of leaving it unhighlighted.
     */
    fun restoreActiveTemplate(id: String?) {
        _state.update { it.copy(activeTemplateId = id) }
    }

    fun toggleElement(element: PosterElement) = updateDesign { design ->
        val visible = design.visibleElements
        design.copy(
            visibleElements = if (element in visible) visible - element else visible + element
        )
    }

    fun hideGenre(genre: String) = updateEdits { edits ->
        edits.copy(hiddenGenres = edits.hiddenGenres + genre)
    }

    fun showGenre(genre: String) = updateEdits { edits ->
        edits.copy(hiddenGenres = edits.hiddenGenres - genre)
    }

    fun setTitleOverride(text: String?) = updateEdits {
        it.copy(titleOverride = text)
    }

    fun setTaglineOverride(text: String?) = updateEdits {
        it.copy(taglineOverride = text)
    }

    fun setSynopsisOverride(text: String?) = updateEdits {
        it.copy(synopsisOverride = text)
    }

    fun setSynopsisLength(length: PosterSynopsisLength) = updateEdits {
        it.copy(synopsisLength = length)
    }

    /**
     * Switches one recognised note on or off.
     *
     * The first toggle has to *create* the set. `hiddenSignals = null` means "never
     * asked", so writing `existing + signal` onto it would be writing onto nothing -
     * and what the reader sees before they ask is everything the recogniser found.
     */
    fun setSynopsisSignalVisible(signal: PosterSynopsisSignal, visible: Boolean) = updateEdits { edits ->
        // What the reader is looking at right now, not what the document says: a
        // `null` list means every recognised note is showing, so switching one off
        // starts from all of them rather than from nothing.
        val showing = edits.hiddenSignals ?: PosterSynopsisSignal.entries.toSet()
        edits.copy(hiddenSignals = if (visible) showing - signal else showing + signal)
    }

    fun addCustomText() {
        val current = _state.value.edits
        if (current.customTexts.size >= MAX_CUSTOM_TEXT_ENTRIES) {
            showNotice("You can add up to $MAX_CUSTOM_TEXT_ENTRIES extra lines.")
            return
        }
        val id = "text-${UUID.randomUUID()}-${customTextCounter++}"
        updateEdits { it.copy(customTexts = it.customTexts + PosterCustomText(id = id, text = "")) }
    }

    fun updateCustomText(id: String, text: String) = updateEdits { edits ->
        edits.copy(
            customTexts = edits.customTexts.map {
                if (it.id == id) it.copy(text = text.take(MAX_CUSTOM_TEXT_LENGTH)) else it
            }
        )
    }

    fun setCustomTextVisible(id: String, visible: Boolean) = updateEdits { edits ->
        edits.copy(
            customTexts = edits.customTexts.map {
                if (it.id == id) it.copy(visible = visible) else it
            }
        )
    }

    fun removeCustomText(id: String) = updateEdits { edits ->
        edits.copy(customTexts = edits.customTexts.filterNot { it.id == id })
    }

    fun applyTemplate(id: String) {
        val state = _state.value
        val template = state.templates.firstOrNull { it.id == id } ?: return
        // Only the design and, where this title has none of its own, the extra
        // lines come from the template: see [withTemplate] for why the title,
        // synopsis and hidden genres stay.
        val edits = state.edits.withTemplate(template)
        designChanged = true
        mediaKey?.let { locallyEditedKeys += it }
        _state.update { current ->
            current.copy(
                design = template.design,
                edits = edits,
                content = current.media?.let { media ->
                    resolvePosterContent(media, edits, coverUrl, bannerUrl, accentArgb)
                },
                activeTemplateId = template.id
            )
        }
        persistDesign(template.design)
        persistEditsNow(edits)
        // The shape is named because applying a template changes it: a Story
        // template turns the square poster on screen into a Story one, and the
        // confirmation used to say only that a look had been applied.
        showNotice("Applied ${template.name} (${template.design.shapeLabel}) to this title.")
    }

    fun saveAsTemplate(name: String) {
        val state = _state.value
        val template = PosterTemplate(
            id = "",
            name = name.ifBlank { nextPosterTemplateName(state.templates.map { it.name }) },
            design = state.design,
            // The lines come along, as they always have: they are design content the
            // reader wrote for a look, not part of one title. What cannot come along
            // is the reader's own title, synopsis and hidden genres - see the KDoc.
            customTexts = state.edits.customTexts.filter { it.text.isNotBlank() },
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            val saved = templates.save(template)
            _state.update { current ->
                // The mark means "this template is the look on screen". If the
                // reader changed the look while the write was in flight, the
                // template just saved is not what they are looking at, and
                // marking it current would be the same lie as keeping the mark
                // after an edit.
                if (current.design == state.design) {
                    current.copy(activeTemplateId = saved.id)
                } else {
                    current
                }
            }
            showNotice("Saved ${saved.name}.")
        }
    }

    fun updateTemplate(id: String) {
        val state = _state.value
        val existing = state.templates.firstOrNull { it.id == id } ?: return
        val updated = existing.copy(
            design = state.design,
            customTexts = state.edits.customTexts.filter { it.text.isNotBlank() },
            updatedAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            templates.save(updated)
            _state.update { current ->
                // Same rule as `saveAsTemplate`: only mark the template when the
                // design it was written from is still the design on screen.
                if (current.design == state.design) {
                    current.copy(activeTemplateId = id)
                } else {
                    current
                }
            }
            showNotice("Updated ${existing.name}.")
        }
    }

    fun renameTemplate(id: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        // Two templates under one name cannot be told apart on the row, and
        // delete and apply both act on an id the reader picked by reading it.
        // Suggested names are already unique; a typed one was not checked.
        val taken = _state.value.templates.any { it.id != id && it.name.equals(trimmed, true) }
        if (taken) {
            showNotice("Another template is already called \"$trimmed\".")
            return
        }
        viewModelScope.launch {
            templates.rename(id, trimmed)
            showNotice("Renamed to $trimmed.")
        }
    }

    fun deleteTemplate(id: String) {
        val name = _state.value.templates.firstOrNull { it.id == id }?.name
        viewModelScope.launch {
            templates.delete(id)
            _state.update {
                it.copy(activeTemplateId = it.activeTemplateId.takeUnless { active -> active == id })
            }
            if (name != null) showNotice("Deleted $name.")
        }
    }

    /** Writes both drafts now. Called on dismiss, so a last-second drag is not lost. */
    fun flush() {
        // Only write what the reader actually changed. Flushing an untouched
        // draft before the initial load finished overwrote the stored design
        // and edits with the defaults the dialog opened on.
        if (designChanged) persistDesign(_state.value.design)
        editsSaveJob?.cancel()
        val key = mediaKey
        if (key != null && key in locallyEditedKeys) {
            persistEditsNow(_state.value.edits)
        }
    }

    fun consumeNotice(id: Long) {
        _state.update { current ->
            if (current.notice?.id == id) current.copy(notice = null) else current
        }
    }

    private fun persistDesign(design: PosterDesign) {
        designChanged = true
        // The pending debounce has to die first. It was scheduled with the design
        // that was current *then*, so letting it fire after a write made now means
        // the older value lands last and wins: apply a template within 250 ms of
        // dragging the text slider and the theme reverted on the next launch, while
        // the poster on screen still looked right.
        designSaveJob?.cancel()
        designSaveJob = null
        viewModelScope.launch { preferences.saveDesign(design) }
    }

    private fun persistEditsNow(edits: PosterMediaEdits) {
        val key = mediaKey ?: return
        allEdits = allEdits + (key to edits)
        pendingEdits[key] = edits
        viewModelScope.launch { flushEdits() }
    }

    private suspend fun flushEdits() {
        val writes = pendingEdits.toMap()
        pendingEdits.clear()
        writes.forEach { (key, edits) -> preferences.saveEdits(key, edits) }
    }

    private fun showNotice(text: String) {
        val notice = PosterNotice(++noticeCounter, text)
        _state.update { it.copy(notice = notice) }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = PosterExporterViewModel(
            preferences = PosterPreferences(context.applicationContext),
            templates = PosterTemplatePreferences(context.applicationContext)
        ) as T
    }
}
