package com.anisequel.data.model

import com.anisequel.domain.poster.DEFAULT_POSTER_BACKGROUND_STRENGTH
import com.anisequel.domain.poster.DEFAULT_POSTER_ELEMENTS
import com.anisequel.domain.poster.PosterAlignment
import com.anisequel.domain.poster.PosterBackgroundMode
import com.anisequel.domain.poster.PosterCustomText
import com.anisequel.domain.poster.PosterDensity
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterDimensionPreset
import com.anisequel.domain.poster.PosterElement
import com.anisequel.domain.poster.PosterEpisodeAccent
import com.anisequel.domain.poster.PosterEpisodeEffect
import com.anisequel.domain.poster.PosterExportResolution
import com.anisequel.domain.poster.PosterLayout
import com.anisequel.domain.poster.PosterMediaEdits
import com.anisequel.domain.poster.PosterSynopsisLength
import com.anisequel.domain.poster.PosterSynopsisSignal
import com.anisequel.domain.poster.PosterTemplate
import com.anisequel.domain.poster.PosterTheme
import com.anisequel.domain.poster.PosterTone
import com.squareup.moshi.JsonClass

/**
 * The on-disk shape of one poster design.
 *
 * Enums are stored as their names, not as ints, and a name this build does not
 * know falls back to the default instead of failing the whole document. That is
 * the same contract `StoredRecommendationPreferences` uses. The visibility list is
 * nullable on purpose: `null` means "this build predates the field, use the
 * shipped defaults", while an empty list is a real choice - a poster with every
 * element hidden.
 */
@JsonClass(generateAdapter = true)
data class StoredPosterDesign(
    val theme: String = PosterTheme.MINIMAL.name,
    val layout: String = PosterLayout.STACK.name,
    val alignment: String = PosterAlignment.START.name,
    val density: String = PosterDensity.BALANCED.name,
    val textScale: Float = 1f,
    val displayScale: Float = 1f,
    val spacing: Float = 1f,
    val episodeAccent: String = PosterEpisodeAccent.ACCENT.name,
    val episodeEffect: String = PosterEpisodeEffect.NONE.name,
    val preset: String = PosterDimensionPreset.PORTRAIT.name,
    val resolution: String = PosterExportResolution.STANDARD.name,
    val width: Int = PosterDimensionPreset.PORTRAIT.width,
    val height: Int = PosterDimensionPreset.PORTRAIT.height,
    val visible: List<String>? = null,
    val tone: String = PosterTone.ORIGINAL.name,
    val backgroundMode: String = PosterBackgroundMode.SOLID.name,
    val backgroundStrength: Float = DEFAULT_POSTER_BACKGROUND_STRENGTH,
    val backgroundArgb: Long? = null
) {
    fun toDesign(): PosterDesign {
        val decodedPreset = PosterDimensionPreset.entries
            .firstOrNull { it.name == preset }
            ?: PosterDimensionPreset.PORTRAIT
        val decodedVisible = visible
            ?.mapNotNull { raw -> PosterElement.entries.firstOrNull { it.name == raw } }
            ?.toSet()
            ?: DEFAULT_POSTER_ELEMENTS
        return PosterDesign(
            theme = PosterTheme.entries.firstOrNull { it.name == theme } ?: PosterTheme.MINIMAL,
            layout = PosterLayout.entries.firstOrNull { it.name == layout } ?: PosterLayout.STACK,
            alignment = PosterAlignment.entries
                .firstOrNull { it.name == alignment } ?: PosterAlignment.START,
            density = PosterDensity.entries
                .firstOrNull { it.name == density } ?: PosterDensity.BALANCED,
            textScale = textScale.takeIf { it.isFinite() } ?: 1f,
            displayScale = displayScale.takeIf { it.isFinite() } ?: 1f,
            spacing = spacing.takeIf { it.isFinite() } ?: 1f,
            episodeAccent = PosterEpisodeAccent.entries
                .firstOrNull { it.name == episodeAccent } ?: PosterEpisodeAccent.ACCENT,
            episodeEffect = PosterEpisodeEffect.entries
                .firstOrNull { it.name == episodeEffect } ?: PosterEpisodeEffect.NONE,
            preset = decodedPreset,
            export = PosterExportResolution.entries
                .firstOrNull { it.name == resolution } ?: PosterExportResolution.STANDARD,
            width = width.takeIf { it > 0 } ?: decodedPreset.width,
            height = height.takeIf { it > 0 } ?: decodedPreset.height,
            visibleElements = decodedVisible,
            tone = PosterTone.entries.firstOrNull { it.name == tone } ?: PosterTone.ORIGINAL,
            backgroundMode = PosterBackgroundMode.entries
                .firstOrNull { it.name == backgroundMode } ?: PosterBackgroundMode.SOLID,
            backgroundStrength = backgroundStrength
                .takeIf { it.isFinite() }
                ?: DEFAULT_POSTER_BACKGROUND_STRENGTH,
            backgroundArgb = backgroundArgb
        ).normalized()
    }

    companion object {
        fun from(design: PosterDesign): StoredPosterDesign = StoredPosterDesign(
            theme = design.theme.name,
            layout = design.layout.name,
            alignment = design.alignment.name,
            density = design.density.name,
            textScale = design.textScale,
            displayScale = design.displayScale,
            spacing = design.spacing,
            episodeAccent = design.episodeAccent.name,
            episodeEffect = design.episodeEffect.name,
            preset = design.preset.name,
            resolution = design.export.name,
            // The shape, not the file: the resolution is stored beside it, so a
            // custom 1600 x 2000 poster saved at 4K comes back as 1600 x 2000 at
            // 4K rather than as 4K written into the text fields.
            width = design.width,
            height = design.height,
            visible = design.visibleElements.map { it.name },
            tone = design.tone.name,
            backgroundMode = design.backgroundMode.name,
            backgroundStrength = design.backgroundStrength,
            backgroundArgb = design.backgroundArgb
        )
    }
}

@JsonClass(generateAdapter = true)
data class StoredPosterCustomText(
    val id: String = "",
    val text: String = "",
    val visible: Boolean = true
) {
    fun toDomain(): PosterCustomText = PosterCustomText(
        id = id,
        text = text,
        visible = visible
    )

    companion object {
        fun from(text: PosterCustomText): StoredPosterCustomText = StoredPosterCustomText(
            id = text.id,
            text = text.text,
            visible = text.visible
        )
    }
}

@JsonClass(generateAdapter = true)
data class StoredPosterMediaEdits(
    val titleOverride: String? = null,
    val taglineOverride: String? = null,
    val synopsisOverride: String? = null,
    val synopsisLength: String? = null,
    /**
     * The notes the reader switched off.
     *
     * Nullable, and `null` is load-bearing: it means "never asked", which is not
     * the same as the empty list. A document written before this field existed has
     * to keep following the recogniser as it learns, and only an explicit empty
     * list is the decision to show everything it finds.
     */
    val hiddenSignals: List<String>? = null,
    val hiddenGenres: List<String> = emptyList(),
    val customTexts: List<StoredPosterCustomText> = emptyList()
) {
    fun toDomain(): PosterMediaEdits = PosterMediaEdits(
        titleOverride = titleOverride,
        taglineOverride = taglineOverride,
        synopsisOverride = synopsisOverride,
        synopsisLength = PosterSynopsisLength.fromStored(synopsisLength),
        // A name this build does not know is dropped rather than failing the
        // document, exactly as the enums above are.
        hiddenSignals = hiddenSignals?.mapNotNullTo(LinkedHashSet()) { raw ->
            PosterSynopsisSignal.entries.firstOrNull { it.name == raw }
        },
        hiddenGenres = hiddenGenres.toSet(),
        customTexts = customTexts.map { it.toDomain() }
    ).normalized()

    companion object {
        fun from(edits: PosterMediaEdits): StoredPosterMediaEdits = StoredPosterMediaEdits(
            titleOverride = edits.titleOverride,
            taglineOverride = edits.taglineOverride,
            synopsisOverride = edits.synopsisOverride,
            synopsisLength = edits.synopsisLength.name,
            hiddenSignals = edits.hiddenSignals?.map { it.name }?.sorted(),
            hiddenGenres = edits.hiddenGenres.sorted(),
            customTexts = edits.customTexts.map(StoredPosterCustomText::from)
        )
    }
}

@JsonClass(generateAdapter = true)
data class StoredPosterMediaEditsDocument(
    /**
     * Keyed by `MediaNode.namespaceKey`, never by the bare id: AniList's anime
     * and manga ids share a number space, and a title's edits must not follow it
     * across the boundary.
     */
    val edits: Map<String, StoredPosterMediaEdits> = emptyMap()
)

@JsonClass(generateAdapter = true)
data class StoredPosterTemplate(
    val id: String = "",
    val name: String = "",
    val design: StoredPosterDesign = StoredPosterDesign(),
    val customTexts: List<StoredPosterCustomText> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    fun toDomain(): PosterTemplate = PosterTemplate(
        id = id,
        name = name,
        design = design.toDesign(),
        customTexts = customTexts.map { it.toDomain() },
        createdAt = createdAt,
        updatedAt = updatedAt
    ).normalized()

    companion object {
        fun from(template: PosterTemplate): StoredPosterTemplate = StoredPosterTemplate(
            id = template.id,
            name = template.name,
            design = StoredPosterDesign.from(template.design),
            customTexts = template.customTexts.map(StoredPosterCustomText::from),
            createdAt = template.createdAt,
            updatedAt = template.updatedAt
        )
    }
}

@JsonClass(generateAdapter = true)
data class StoredPosterTemplateDocument(
    val templates: List<StoredPosterTemplate> = emptyList()
)
