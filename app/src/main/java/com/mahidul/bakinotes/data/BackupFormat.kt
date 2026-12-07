package com.mahidul.bakinotes.data

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.mahidul.bakinotes.security.VaultEntry

/** একটি backup ফাইল পড়ার পর পাওয়া বিষয়বস্তু। */
class DecodedBackup(
    val notes: List<NoteEntity>,
    val history: List<HistoryEntity>,
    val vault: List<VaultEntry>
)

/**
 * Backup ফরম্যাট।
 * - সংস্করণ ১ (পুরোনো): শুধু নোটের JSON array। এখনও import করা যায়।
 * - সংস্করণ ২: নোট, revision history এবং (পাসওয়ার্ড চালু থাকলে) ভল্ট একসাথে।
 *   ফাইল পুরোটাই পাসওয়ার্ড-ভিত্তিক key দিয়ে এনক্রিপ্ট হয়, তাই ভল্টও সুরক্ষিত থাকে।
 */
object BackupFormat {
    private const val FORMAT = "baki-notes"
    private const val VERSION = 2
    private const val MAX_ITEMS = 20000

    private class EnvelopeOut(
        val format: String,
        val version: Int,
        val notes: List<NoteEntity>,
        val history: List<HistoryEntity>,
        val vault: List<VaultEntry>?
    )

    private class EnvelopeIn(
        val format: String? = null,
        val version: Int? = null,
        val notes: List<BackupNote?>? = null,
        val history: List<BackupHistory?>? = null,
        val vault: List<BackupVault?>? = null
    )

    fun encode(notes: List<NoteEntity>, history: List<HistoryEntity>, vault: List<VaultEntry>?): String =
        Gson().toJson(EnvelopeOut(FORMAT, VERSION, notes, history, vault))

    fun decode(json: String): DecodedBackup {
        val text = json.trimStart()
        require(text.isNotEmpty()) { "ব্যাকআপ ফাইল খালি" }
        val gson = Gson()
        if (text.startsWith("[")) {
            // সংস্করণ ১: শুধু নোট
            val list: List<BackupNote?> = gson.fromJson(text, object : TypeToken<List<BackupNote?>>() {}.type) ?: emptyList()
            return DecodedBackup(toNotes(list), emptyList(), emptyList())
        }
        val env = gson.fromJson(text, EnvelopeIn::class.java) ?: throw IllegalArgumentException("ব্যাকআপ পড়া যায়নি")
        require(env.format == null || env.format == FORMAT) { "এটি Baki Notes-এর ব্যাকআপ নয়" }
        require((env.version ?: 1) <= VERSION) { "এই ব্যাকআপ নতুন অ্যাপ সংস্করণে তৈরি; অ্যাপ আপডেট করুন" }
        val history = env.history.orEmpty().mapNotNull { it?.toEntity() }
        val vault = env.vault.orEmpty().mapNotNull { it?.toEntry() }
        require(history.size <= MAX_ITEMS && vault.size <= MAX_ITEMS) { "ব্যাকআপে অতিরিক্ত রেকর্ড রয়েছে" }
        return DecodedBackup(toNotes(env.notes.orEmpty()), history, vault)
    }

    private fun toNotes(list: List<BackupNote?>): List<NoteEntity> {
        require(list.size <= MAX_ITEMS) { "ব্যাকআপে অতিরিক্ত রেকর্ড রয়েছে" }
        return list.mapNotNull { it?.toEntity() }
    }
}

/**
 * Backup পড়ার nullable DTO। পুরোনো backup-এ কোনো field না থাকলে Gson সেটি null রাখে
 * (Kotlin default মানে না), তাই এখানে default বসিয়ে তবেই entity বানানো হয়।
 */
internal class BackupNote(
    val id: String? = null,
    val title: String? = null,
    val body: String? = null,
    val tags: String? = null,
    val kind: String? = null,
    val listName: String? = null,
    val pinned: Boolean? = null,
    val archived: Boolean? = null,
    val deleted: Boolean? = null,
    val completed: Boolean? = null,
    val priority: Int? = null,
    val dueAt: Long? = null,
    val reminderAt: Long? = null,
    val createdAt: Long? = null,
    val updatedAt: Long? = null,
    val sortOrder: Long? = null,
    val reminderRepeatDays: Long? = null
) {
    fun toEntity(): NoteEntity? {
        val noteId = id?.takeIf { it.isNotBlank() } ?: return null
        val now = System.currentTimeMillis()
        return NoteEntity(
            id = noteId,
            title = title.orEmpty(),
            body = body.orEmpty(),
            tags = tags.orEmpty(),
            kind = if (kind == "TASK") "TASK" else "NOTE",
            listName = listName?.takeIf { it.isNotBlank() } ?: "ব্যক্তিগত",
            pinned = pinned ?: false,
            archived = archived ?: false,
            deleted = deleted ?: false,
            completed = completed ?: false,
            priority = priority ?: 0,
            dueAt = dueAt,
            reminderAt = reminderAt,
            createdAt = createdAt ?: now,
            updatedAt = updatedAt ?: now,
            sortOrder = sortOrder ?: 0,
            reminderRepeatDays = reminderRepeatDays ?: 0
        )
    }
}

internal class BackupHistory(
    val noteId: String? = null,
    val title: String? = null,
    val body: String? = null,
    val savedAt: Long? = null
) {
    fun toEntity(): HistoryEntity? {
        val id = noteId?.takeIf { it.isNotBlank() } ?: return null
        return HistoryEntity(noteId = id, title = title.orEmpty(), body = body.orEmpty(), savedAt = savedAt ?: 0L)
    }
}

internal class BackupVault(
    val id: String? = null,
    val title: String? = null,
    val body: String? = null,
    val createdAt: Long? = null
) {
    fun toEntry(): VaultEntry? {
        val entryId = id?.takeIf { it.isNotBlank() } ?: return null
        return VaultEntry(entryId, title.orEmpty(), body.orEmpty(), createdAt ?: 0L)
    }
}
