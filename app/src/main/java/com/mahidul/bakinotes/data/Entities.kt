package com.mahidul.bakinotes.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val body: String,
    val tags: String = "",
    val kind: String = "NOTE", // NOTE or TASK
    val listName: String = "ব্যক্তিগত",
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val deleted: Boolean = false,
    val completed: Boolean = false,
    val priority: Int = 0,
    val dueAt: Long? = null,
    val reminderAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
    /** কাজের ম্যানুয়াল ক্রম (ছোট মান আগে)। updatedAt-এর সঙ্গে মেশায় না। */
    @ColumnInfo(defaultValue = "0") val sortOrder: Long = 0,
    /** পুনরাবৃত্তির ধাপ (দিন): 0 মানে একবার। reminderAt-এর সঙ্গে থাকে, যাতে restore বা upgrade-এর পরও ঠিক থাকে। */
    @ColumnInfo(defaultValue = "0") val reminderRepeatDays: Long = 0
)

@Entity(tableName = "note_history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val historyId: Long = 0,
    val noteId: String,
    val title: String,
    val body: String,
    val savedAt: Long
)
