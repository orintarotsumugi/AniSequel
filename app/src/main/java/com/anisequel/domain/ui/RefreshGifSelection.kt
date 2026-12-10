package com.anisequel.domain.ui

sealed interface RefreshGifSelection {

    data object Imported : RefreshGifSelection

    data class Asset(val name: String) : RefreshGifSelection

    companion object {

        private const val IMPORTED_VALUE = "imported"
        private const val ASSET_PREFIX = "asset:"

        fun decode(storage: String?): RefreshGifSelection? = when {
            storage == IMPORTED_VALUE -> Imported
            storage?.startsWith(ASSET_PREFIX) == true ->
                storage.removePrefix(ASSET_PREFIX).takeIf { it.isNotBlank() }?.let { Asset(it) }
            else -> null
        }

        fun encode(selection: RefreshGifSelection): String = when (selection) {
            Imported -> IMPORTED_VALUE
            is Asset -> ASSET_PREFIX + selection.name
        }
    }
}

object RefreshGifScale {

    const val MIN = 0.4f
    const val MAX = 1f
    const val DEFAULT = 0.9f

    fun clamp(value: Float): Float =
        if (value.isNaN() || value.isInfinite()) DEFAULT else value.coerceIn(MIN, MAX)
}
