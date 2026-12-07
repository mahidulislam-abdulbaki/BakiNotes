package com.mahidul.bakinotes.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface NotesDao {
    @Query("SELECT * FROM notes ORDER BY pinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes")
    suspend fun getAllOnce(): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun get(id: String): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(note: NoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAll(notes: List<NoteEntity>)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteForever(id: String)

    @Query("DELETE FROM note_history WHERE noteId = :id")
    suspend fun deleteHistory(id: String)

    @Query("DELETE FROM notes")
    suspend fun clearAll()

    @Insert
    suspend fun addHistory(item: HistoryEntity)

    @Query("SELECT * FROM note_history")
    suspend fun getAllHistoryOnce(): List<HistoryEntity>

    @Query("SELECT * FROM note_history WHERE noteId = :id ORDER BY savedAt DESC LIMIT 100")
    fun history(id: String): Flow<List<HistoryEntity>>

    @Query("SELECT MIN(sortOrder) FROM notes WHERE kind = 'TASK'")
    suspend fun minTaskOrder(): Long?

    @Query("SELECT COUNT(*) FROM notes WHERE deleted = 0 AND archived = 0")
    suspend fun activeCount(): Int
}

