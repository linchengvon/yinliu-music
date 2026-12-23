package com.yinliu.music.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueLogicTest {
    private data class Slot(val id: Long, val song: String)

    /** Stable user-facing example: one A, B and C, with B and C repeated as occurrences. */
    private val abc = listOf(Slot(11, "A"), Slot(22, "B"), Slot(33, "C"))

    @Test fun duplicateBelowGetsIndependentSlotWithoutReplacingSource() {
        val current = abc.map { it.id }
        val pattern = QueueLogic.insertCopyBelow(current, movingId = 22)
        // The placeholder denotes the newly inserted B occurrence; Room supplies the real ID.
        val persisted = listOf(abc[0], abc[1], Slot(44, "B"), abc[2])
        val ids = persisted.map { if (it.id == 44L) 22L else it.id }
        assertEquals(pattern, ids)
        assertEquals(listOf(11L, 22L, 44L, 33L), persisted.map { it.id })
        assertEquals(listOf("A", "B", "B", "C"), persisted.map { it.song })
    }

    @Test fun appendCopyNeverMovesOrDeletesOriginal() {
        val pattern = QueueLogic.appendCopy(abc.map { it.id }, movingId = 33)
        assertEquals(listOf(11L, 22L, 33L, 33L), pattern)
        assertThrows(IllegalArgumentException::class.java) { QueueLogic.appendCopy(listOf(11L, 22L), 99L) }
    }

    @Test fun userCanBuildExactAbcbcPatternAndRepeatIt() {
        var slots = abc.toList()
        var nextId = 40L
        fun append(sourceId: Long) {
            val source = slots.first { it.id == sourceId }
            val expected = QueueLogic.appendCopy(slots.map { it.id }, sourceId)
            val created = Slot(nextId++, source.song)
            slots = slots + created
            assertEquals(expected, slots.map { if (it.id == created.id) sourceId else it.id })
        }
        append(22L) // A B C B
        append(33L) // A B C B C
        assertEquals(listOf("A", "B", "C", "B", "C"), slots.map { it.song })
        assertEquals(5, slots.map { it.id }.toSet().size)
        val repeated = List(3) { slots }.flatten().map { it.song }
        assertEquals("ABCBCABCBCABCBC", repeated.joinToString(""))
    }

    @Test fun dragReorderKeepsEveryDuplicateExactlyOnce() {
        val ids = listOf(11L, 22L, 44L, 33L, 55L)
        val reordered = QueueLogic.reorder(ids, listOf(33L, 11L, 55L, 22L, 44L))
        assertEquals(listOf(33L, 11L, 55L, 22L, 44L), reordered)
        // Both repeated occurrences survived the drag; IDs are unique even when songs match.
        assertEquals(ids.toSet(), reordered!!.toSet())
    }

    @Test fun reorderRejectsMissingExtraOrDuplicateIds() {
        val ids = listOf(11L, 22L, 44L)
        assertNull(QueueLogic.reorder(ids, listOf(11L, 22L)))
        assertNull(QueueLogic.reorder(ids, listOf(11L, 22L, 44L, 55L)))
        assertNull(QueueLogic.reorder(ids, listOf(11L, 22L, 22L)))
        assertNull(QueueLogic.reorder(ids, listOf(11L, 22L, 99L)))
        assertFalse(QueueLogic.isValidReorder(emptyList(), emptyList()))
        assertTrue(QueueLogic.isValidReorder(ids, listOf(44L, 11L, 22L)))
    }

    @Test fun removingOneOccurrenceLeavesOtherCopyWithStableId() {
        val remaining = QueueLogic.remove(listOf(11L, 22L, 44L, 33L), occurrenceId = 44L)
        assertEquals(listOf(11L, 22L, 33L), remaining)
        assertThrows(IllegalArgumentException::class.java) { QueueLogic.remove(listOf(11L, 22L), 44L) }
    }
}
