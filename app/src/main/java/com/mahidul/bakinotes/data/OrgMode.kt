package com.mahidul.bakinotes.data

/**
 * Basic Org-mode interchange. Preserves title, body, TODO state, priority, tags,
 * pinned/archived state (PROPERTIES drawer) and list headings.
 */
object OrgMode {
    // Org-এর নিয়মে body-র "*" বা ":" দিয়ে শুরু লাইনে কমা যোগ হয়, যাতে সেটি heading বা drawer হিসেবে না পড়ে।
    private val NEEDS_ESCAPE = Regex("^,*[*:]")
    private val ESCAPED = Regex("^,+[*:]")

    fun export(notes: List<NoteEntity>): String = buildString {
        append("#+TITLE: Baki Notes Export\n#+FILETAGS: :bakinotes:\n\n")
        notes.filter { !it.deleted }.sortedBy { it.listName }.groupBy { it.listName.ifBlank { "ব্যক্তিগত" } }.forEach { (list, items) ->
            append("* ").append(list.replace('\n', ' ')).append("\n")
            items.forEach { n ->
                append("** ").append(if (n.kind == "TASK") if (n.completed) "DONE " else "TODO " else "")
                if (n.priority > 0) append("[#").append(if (n.priority == 2) "A" else "B").append("] ")
                append(n.title.ifBlank { "Untitled" }.replace('\n', ' '))
                val tags = n.tags.split(',').map { it.trim() }.filter { it.isNotBlank() }
                if (tags.isNotEmpty()) append(" :").append(tags.joinToString(":")).append(":")
                append("\n")
                if (n.pinned || n.archived) {
                    append(":PROPERTIES:\n")
                    if (n.pinned) append(":PINNED: t\n")
                    if (n.archived) append(":ARCHIVED: t\n")
                    append(":END:\n")
                }
                n.body.lineSequence().forEach { line ->
                    append(if (NEEDS_ESCAPE.containsMatchIn(line)) ",$line" else line).append("\n")
                }
                append("\n")
            }
        }
    }

    fun import(text: String): List<NoteEntity> {
        val result = mutableListOf<NoteEntity>()
        var list = "ব্যক্তিগত"; var title = ""; var body = StringBuilder(); var kind = "NOTE"; var done = false
        var priority = 0; var tags = ""; var pinned = false; var archived = false
        var expectDrawer = false; var inDrawer = false

        fun flush() {
            if (title.isNotBlank()) {
                val now = System.currentTimeMillis()
                result += NoteEntity(
                    java.util.UUID.randomUUID().toString(), title, body.toString().trimEnd(), tags, kind, list,
                    pinned = pinned, archived = archived, completed = done, priority = priority,
                    createdAt = now, updatedAt = now
                )
            }
            title = ""; body = StringBuilder(); kind = "NOTE"; done = false; priority = 0; tags = ""
            pinned = false; archived = false
        }

        text.lineSequence().forEach { line ->
            // drawer শুধু heading-এর ঠিক পরের লাইন হলে তবেই শুরু হয়
            val opensDrawer = expectDrawer && line.trim() == ":PROPERTIES:"
            expectDrawer = false
            when {
                inDrawer -> when (line.trim()) {
                    ":END:" -> inDrawer = false
                    ":PINNED: t" -> pinned = true
                    ":ARCHIVED: t" -> archived = true
                    else -> Unit
                }
                opensDrawer -> inDrawer = true
                line.startsWith("* ") && !line.startsWith("** ") -> { flush(); list = line.removePrefix("* ").trim() }
                line.startsWith("** ") -> {
                    flush(); var value = line.removePrefix("** ").trim()
                    if (value.startsWith("TODO ")) { kind = "TASK"; value = value.removePrefix("TODO ") }
                    else if (value.startsWith("DONE ")) { kind = "TASK"; done = true; value = value.removePrefix("DONE ") }
                    if (value.startsWith("[#A] ")) { priority = 2; value = value.removePrefix("[#A] ") }
                    else if (value.startsWith("[#B] ")) { priority = 1; value = value.removePrefix("[#B] ") }
                    val tagMatch = Regex("\\s+:([^\\s]+):$").find(value)
                    if (tagMatch != null) { tags = tagMatch.groupValues[1].replace(':', ','); value = value.removeRange(tagMatch.range).trim() }
                    title = value
                    expectDrawer = true
                }
                title.isNotBlank() -> body.append(unescape(line)).append('\n')
            }
            require(result.size < 20000) { "Org ফাইলে অতিরিক্ত আইটেম রয়েছে" }
        }
        flush(); return result
    }

    private fun unescape(line: String): String = if (ESCAPED.containsMatchIn(line)) line.substring(1) else line
}
