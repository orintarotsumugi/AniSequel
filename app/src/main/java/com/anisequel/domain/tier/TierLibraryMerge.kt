package com.anisequel.domain.tier

/**
 * A restore is an old snapshot, not an instruction to delete what is on the phone.
 *
 * Restoring a backup used to replace the tier list store wholesale. A list made
 * after the backup - or one edited after it - was simply gone, which is the same
 * visible result as the store deleting it. This merge keeps every local list,
 * adds lists that exist only in the backup, and takes whichever copy of a shared
 * list was edited last. The ids in [deletedIds] are the one exception: the person
 * deleted those on purpose, so an older backup must not bring them back.
 *
 * Ordering is local-first so the library a person is already looking at does not
 * reshuffle when a backup adds a list at the end.
 */
data class TierLibraryMerge(
    val documents: List<TierListDocument>,
    val lastOpenedId: String?
)

/**
 * Merges the live tier library with the one inside a backup.
 *
 * [currentLastOpenedId] wins over the backup's when it still names a surviving
 * list: opening a list is the most recent thing the person did, and a restore
 * should not move the "carry on" card to a list they were not using.
 */
fun mergeTierLibraries(
    current: List<TierListDocument>,
    restored: List<TierListDocument>,
    deletedIds: Set<String>,
    currentLastOpenedId: String?,
    restoredLastOpenedId: String?
): TierLibraryMerge {
    val currentById = current.associateBy { it.id }
    val restoredById = restored.associateBy { it.id }
    val ids = (current.map { it.id } + restored.map { it.id })
        .filterNot { it in deletedIds }
        .distinct()
    val documents = ids.mapNotNull { id ->
        val local = currentById[id]
        val backup = restoredById[id]
        when {
            local == null -> backup
            backup == null -> local
            // A tie keeps the local copy: it is the one the person can see, and
            // an older backup with the same timestamp must not replace it.
            backup.updatedAt > local.updatedAt -> backup
            else -> local
        }
    }
    val surviving = documents.mapTo(HashSet()) { it.id }
    val lastOpened = sequenceOf(currentLastOpenedId, restoredLastOpenedId)
        .filterNotNull()
        .firstOrNull { it in surviving }
    return TierLibraryMerge(documents = documents, lastOpenedId = lastOpened)
}