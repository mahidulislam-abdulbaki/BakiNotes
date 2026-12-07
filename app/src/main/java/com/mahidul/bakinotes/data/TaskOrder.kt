package com.mahidul.bakinotes.data

/** কাজের তালিকার একমাত্র ক্রম: পিন আগে, তারপর ম্যানুয়াল ক্রম, সমান হলে সবচেয়ে নতুন সম্পাদনা আগে। */
object TaskOrder {
    private val comparator = compareBy<NoteEntity>({ !it.pinned }, { it.sortOrder }, { -it.updatedAt })

    fun isActiveTask(note: NoteEntity) = note.kind == "TASK" && !note.deleted && !note.archived

    fun sorted(notes: List<NoteEntity>): List<NoteEntity> = notes.sortedWith(comparator)
}

/**
 * ব্যাকআপ থেকে import-এর নিয়ম: যদি ডিভাইসে একই id-র নোট বেশি সাম্প্রতিক হয়,
 * তবে পুরোনো ব্যাকআপ সেটাকে overwrite করবে না।
 */
fun selectImportable(incoming: List<NoteEntity>, existingUpdatedAt: Map<String, Long>): List<NoteEntity> =
    incoming.filter { item ->
        val existing = existingUpdatedAt[item.id]
        existing == null || item.updatedAt >= existing
    }

/** Org থেকে আসা নোটের মধ্যে যেগুলো ডিভাইসে আগে থেকে নেই (এবং ফাইলের ভেতরেও একবারের বেশি নয়)। */
fun newOrgNotes(parsed: List<NoteEntity>, existing: List<NoteEntity>): List<NoteEntity> {
    val seen = existing.filter { !it.deleted }.mapTo(HashSet()) { orgKey(it) }
    return parsed.filter { seen.add(orgKey(it)) }
}

/** Org-এ id নেই, তাই বিষয়বস্তু দিয়ে নোট চেনা হয়। */
internal fun orgKey(n: NoteEntity): String =
    listOf(n.listName, n.kind, n.title, n.body.trimEnd(), n.tags, n.priority, n.completed).joinToString("\u0001")
