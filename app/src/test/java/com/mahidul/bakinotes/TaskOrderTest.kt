package com.mahidul.bakinotes

import com.mahidul.bakinotes.data.NoteEntity
import com.mahidul.bakinotes.data.TaskOrder
import com.mahidul.bakinotes.data.selectImportable
import org.junit.Assert.*
import org.junit.Test

class TaskOrderTest {
    private fun task(id: String, order: Long, updated: Long = 1L, pinned: Boolean = false) =
        NoteEntity(id, id, "", kind = "TASK", pinned = pinned, sortOrder = order, createdAt = 1L, updatedAt = updated)

    @Test fun manualOrderIsUsedAndUpdatedAtIsNotTheKey() {
        val sorted = TaskOrder.sorted(listOf(task("b", 1, updated = 999), task("a", 0, updated = 1)))
        assertEquals(listOf("a", "b"), sorted.map { it.id })
    }

    @Test fun pinnedTasksComeFirst() {
        val sorted = TaskOrder.sorted(listOf(task("a", 0), task("p", 5, pinned = true)))
        assertEquals(listOf("p", "a"), sorted.map { it.id })
    }

    @Test fun equalOrderFallsBackToNewestFirst() {
        val sorted = TaskOrder.sorted(listOf(task("old", 0, updated = 1), task("new", 0, updated = 9)))
        assertEquals(listOf("new", "old"), sorted.map { it.id })
    }

    @Test fun importKeepsNewerLocalNoteAndAcceptsOlderOrUnknown() {
        val incoming = listOf(
            NoteEntity("same-old", "backup", "", createdAt = 1L, updatedAt = 10L),
            NoteEntity("same-new", "backup", "", createdAt = 1L, updatedAt = 50L),
            NoteEntity("unknown", "backup", "", createdAt = 1L, updatedAt = 5L)
        )
        val existing = mapOf("same-old" to 20L, "same-new" to 30L)
        val chosen = selectImportable(incoming, existing).map { it.id }
        assertEquals(listOf("same-new", "unknown"), chosen)
    }

    @Test fun reimportingTheSameOrgFileAddsNothing() {
        val existing = NoteEntity("x", "Milk", "2 litre", kind = "TASK", createdAt = 1L, updatedAt = 1L)
        val parsed = listOf(
            NoteEntity("n1", "Milk", "2 litre", kind = "TASK", createdAt = 2L, updatedAt = 2L),
            NoteEntity("n2", "Bread", "", createdAt = 2L, updatedAt = 2L)
        )
        assertEquals(listOf("Bread"), com.mahidul.bakinotes.data.newOrgNotes(parsed, listOf(existing)).map { it.title })
    }

    @Test fun deletedNotesDoNotBlockOrgImport() {
        val trashed = NoteEntity("t", "Old", "", deleted = true, createdAt = 1L, updatedAt = 1L)
        val parsed = listOf(NoteEntity("n", "Old", "", createdAt = 2L, updatedAt = 2L))
        assertEquals(1, com.mahidul.bakinotes.data.newOrgNotes(parsed, listOf(trashed)).size)
    }
}
