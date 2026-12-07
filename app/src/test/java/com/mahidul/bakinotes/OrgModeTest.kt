package com.mahidul.bakinotes

import com.mahidul.bakinotes.data.NoteEntity
import com.mahidul.bakinotes.data.OrgMode
import org.junit.Assert.*
import org.junit.Test

class OrgModeTest {
    @Test fun roundTripPreservesTaskStatePriorityTagsAndBody() {
        val note = NoteEntity(
            id = "task-1", title = "দোকানের কাজ", body = "প্রথম লাইন\nদ্বিতীয় লাইন",
            tags = "বাজার,জরুরি", kind = "TASK", listName = "ব্যক্তিগত",
            completed = true, priority = 2, createdAt = 10L, updatedAt = 20L
        )
        val imported = OrgMode.import(OrgMode.export(listOf(note))).single()
        assertEquals(note.title, imported.title)
        assertEquals(note.body, imported.body)
        assertEquals(note.kind, imported.kind)
        assertEquals(note.completed, imported.completed)
        assertEquals(note.priority, imported.priority)
        assertEquals(note.tags, imported.tags)
        assertEquals(note.listName, imported.listName)
    }

    @Test fun importsPlainNoteAndTodo() {
        val imported = OrgMode.import("* Work\n** TODO Call home\nremember this\n** A plain note\ntext")
        assertEquals(2, imported.size)
        assertEquals("TASK", imported[0].kind)
        assertFalse(imported[0].completed)
        assertEquals("NOTE", imported[1].kind)
        assertEquals("text", imported[1].body)
    }

    @Test fun bodyLinesThatLookLikeHeadingsSurviveRoundTrip() {
        val body = "* not a heading\n** also not\n,* escaped\nnormal"
        val note = NoteEntity(id = "n1", title = "Title", body = body, createdAt = 1L, updatedAt = 1L)
        val imported = OrgMode.import(OrgMode.export(listOf(note)))
        assertEquals(1, imported.size)
        assertEquals("Title", imported.single().title)
        assertEquals(body, imported.single().body)
    }
}

class OrgModeStateTest {
    @Test fun pinnedAndArchivedSurviveRoundTrip() {
        val notes = listOf(
            NoteEntity("p", "Pinned one", "a", pinned = true, createdAt = 1L, updatedAt = 1L),
            NoteEntity("a", "Archived one", "b", archived = true, createdAt = 1L, updatedAt = 1L),
            NoteEntity("n", "Plain", "c", createdAt = 1L, updatedAt = 1L)
        )
        val imported = OrgMode.import(OrgMode.export(notes)).associateBy { it.title }
        assertTrue(imported.getValue("Pinned one").pinned)
        assertFalse(imported.getValue("Pinned one").archived)
        assertTrue(imported.getValue("Archived one").archived)
        assertFalse(imported.getValue("Plain").pinned)
    }

    @Test fun bodyStartingWithColonIsNotMistakenForDrawer() {
        val body = ":PROPERTIES:\n:END:\n:other"
        val note = NoteEntity("c", "Colon", body, createdAt = 1L, updatedAt = 1L)
        val imported = OrgMode.import(OrgMode.export(listOf(note)))
        assertEquals(1, imported.size)
        assertFalse(imported.single().pinned)
        assertEquals(body, imported.single().body)
    }
}
