package com.mahidul.bakinotes

import com.mahidul.bakinotes.data.BackupFormat
import com.mahidul.bakinotes.data.HistoryEntity
import com.mahidul.bakinotes.data.NoteEntity
import com.mahidul.bakinotes.security.VaultEntry
import org.junit.Assert.*
import org.junit.Test

class BackupFormatTest {
    @Test fun oldPlainArrayStillImports() {
        val json = """[{"id":"a","title":"Old","body":"text","createdAt":1,"updatedAt":2}]"""
        val backup = BackupFormat.decode(json)
        assertEquals(1, backup.notes.size)
        assertEquals("Old", backup.notes[0].title)
        assertEquals("NOTE", backup.notes[0].kind)
        assertTrue(backup.history.isEmpty())
        assertTrue(backup.vault.isEmpty())
    }

    @Test fun versionTwoRoundTripKeepsNotesHistoryAndVault() {
        val note = NoteEntity("n1", "Title", "body", createdAt = 1L, updatedAt = 2L)
        val history = listOf(HistoryEntity(noteId = "n1", title = "Old title", body = "old", savedAt = 5L))
        val vault = listOf(VaultEntry("v1", "secret", "value", 9L))
        val decoded = BackupFormat.decode(BackupFormat.encode(listOf(note), history, vault))
        assertEquals("Title", decoded.notes.single().title)
        assertEquals("Old title", decoded.history.single().title)
        assertEquals(5L, decoded.history.single().savedAt)
        assertEquals("v1", decoded.vault.single().id)
    }

    @Test fun vaultIsOmittedWhenNoPassword() {
        val json = BackupFormat.encode(emptyList(), emptyList(), null)
        assertFalse(json.contains("vault"))
        assertTrue(BackupFormat.decode(json).vault.isEmpty())
    }

    @Test fun rejectsForeignAndFutureFiles() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupFormat.decode("""{"format":"other-app","version":2,"notes":[]}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupFormat.decode("""{"format":"baki-notes","version":99,"notes":[]}""")
        }
    }
}
