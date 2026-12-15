package com.yinliu.music.domain

/**
 * Pure ordering rules for user-defined playlists.
 *
 * Every occurrence has its own queueItemId. Repeated song URIs are deliberate:
 * three occurrence IDs remain three playback slots after any edit or reorder.
 */
object QueueLogic {
    /** Insert a NEW occurrence immediately below [movingId]. */
    fun insertCopyBelow(ids: List<Long>, movingId: Long): List<Long> {
        val index = ids.indexOf(movingId)
        require(index >= 0) { "未知队列项" }
        return buildList(ids.size + 1) {
            addAll(ids.subList(0, index + 1))
            add(movingId)
            addAll(ids.subList(index + 1, ids.size))
        }
    }

    /** Copy an occurrence to the tail; the source occurrence stays where it was. */
    fun appendCopy(ids: List<Long>, movingId: Long): List<Long> {
        require(movingId in ids) { "未知队列项" }
        return ids + movingId
    }

    /** The submitted order must be a true permutation of the existing occurrence IDs. */
    fun isValidReorder(currentIds: List<Long>, proposedIds: List<Long>): Boolean {
        if (currentIds.isEmpty() || currentIds.size != proposedIds.size) return false
        if (currentIds.toSet().size != currentIds.size || proposedIds.toSet().size != proposedIds.size) return false
        return currentIds.toSet() == proposedIds.toSet()
    }

    /** Missing or duplicated IDs are rejected rather than partially persisted. */
    fun reorder(currentIds: List<Long>, proposedIds: List<Long>): List<Long>? =
        proposedIds.takeIf { isValidReorder(currentIds, it) }

    fun remove(ids: List<Long>, occurrenceId: Long): List<Long> {
        require(occurrenceId in ids) { "未知队列项" }
        return ids.filterNot { it == occurrenceId }
    }
}
