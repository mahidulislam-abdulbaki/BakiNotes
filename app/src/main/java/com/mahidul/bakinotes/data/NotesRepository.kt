package com.mahidul.bakinotes.data

import com.mahidul.bakinotes.security.VaultEntry
import kotlinx.coroutines.flow.Flow

class NotesRepository(private val dao: NotesDao) {
    val notes: Flow<List<NoteEntity>> = dao.observeAll()
    suspend fun get(id: String): NoteEntity? = dao.get(id)
    suspend fun save(note: NoteEntity) {
        val previous = dao.get(note.id)
        if (previous != null && (previous.title != note.title || previous.body != note.body)) {
            dao.addHistory(HistoryEntity(noteId = note.id, title = previous.title, body = previous.body, savedAt = System.currentTimeMillis()))
        }
        dao.put(note)
    }

    /** চিরতরে মুছলে revision history-ও মুছে যায়, যাতে মোছা লেখা ডাটাবেসে না থাকে। */
    suspend fun removeForever(id: String) {
        dao.deleteHistory(id)
        dao.deleteForever(id)
    }

    suspend fun minTaskOrder(): Long? = dao.minTaskOrder()
    fun history(id: String) = dao.history(id)
    suspend fun allOnce(): List<NoteEntity> = dao.getAllOnce()

    /** বর্তমান ফরম্যাটে backup তৈরি। vault শুধু পাসওয়ার্ড চালু থাকলে দেওয়া হয়। */
    suspend fun exportBackup(vault: List<VaultEntry>?): String =
        BackupFormat.encode(dao.getAllOnce(), dao.getAllHistoryOnce(), vault)

    suspend fun exportOrg(): String = OrgMode.export(dao.getAllOnce())

    /** ব্যাকআপ থেকে নোট ও history যোগ হয়। ডিভাইসের নতুন নোট পুরোনো ব্যাকআপে overwrite হয় না। */
    suspend fun importBackup(backup: DecodedBackup): Int {
        val written = importItems(backup.notes)
        val known = dao.getAllHistoryOnce().mapTo(HashSet()) { historyKey(it) }
        backup.history.forEach { h ->
            if (known.add(historyKey(h))) dao.addHistory(h.copy(historyId = 0))
        }
        return written
    }

    suspend fun importOrg(content: String): Int {
        val fresh = newOrgNotes(OrgMode.import(content), dao.getAllOnce())
        require(fresh.size <= 20000) { "ব্যাকআপে অতিরিক্ত রেকর্ড রয়েছে" }
        dao.putAll(fresh)
        return fresh.size
    }

    private suspend fun importItems(items: List<NoteEntity>): Int {
        require(items.size <= 20000) { "ব্যাকআপে অতিরিক্ত রেকর্ড রয়েছে" }
        val existing = dao.getAllOnce().associate { it.id to it.updatedAt }
        val toWrite = selectImportable(items, existing)
        dao.putAll(toWrite)
        return toWrite.size
    }

    private fun historyKey(h: HistoryEntity): String =
        listOf(h.noteId, h.savedAt, h.title, h.body).joinToString("\u0001")
}
