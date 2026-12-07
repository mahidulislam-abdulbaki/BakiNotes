package com.mahidul.bakinotes

import com.mahidul.bakinotes.data.NoteEntity
import org.junit.Assert.*
import org.junit.Test

class NoteEntityTest {
    @Test fun defaultNoteStartsActiveAndUnpinned() {
        val now = 1L
        val note = NoteEntity("id", "title", "body", createdAt = now, updatedAt = now)
        assertFalse(note.pinned)
        assertFalse(note.archived)
        assertFalse(note.deleted)
        assertEquals("NOTE", note.kind)
    }
    @Test fun taskCanBeCompleted() {
        val now = 1L
        val task = NoteEntity("id", "task", "", kind = "TASK", completed = true, createdAt = now, updatedAt = now)
        assertTrue(task.completed)
    }
}
