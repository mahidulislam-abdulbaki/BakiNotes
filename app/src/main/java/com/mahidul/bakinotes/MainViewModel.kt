package com.mahidul.bakinotes

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.mahidul.bakinotes.data.*
import com.mahidul.bakinotes.notifications.ReminderMath
import com.mahidul.bakinotes.notifications.ReminderWorker
import com.mahidul.bakinotes.security.VaultEntry
import com.mahidul.bakinotes.widget.NotesWidget
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.TimeUnit

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = NotesRepository(AppDatabase.get(app).notesDao())
    init {
        val prefs = app.getSharedPreferences("baki_reminders", android.content.Context.MODE_PRIVATE)
        viewModelScope.launch {
            runCatching {
                if (!prefs.getBoolean("work_cleanup_v3", false)) {
                    // আগের সংস্করণের reminder-এ নোটের লেখা WorkManager-এ ছিল; সেগুলো বাতিল করা হয়।
                    WorkManager.getInstance(app).cancelAllWork()
                    prefs.edit().putBoolean("work_cleanup_v3", true).apply()
                }
                rescheduleAllReminders()
            }
        }
    }

    val notes = repository.notes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _query = MutableStateFlow("")
    val query = _query.asStateFlow()
    private val _filter = MutableStateFlow("ALL")
    val filter = _filter.asStateFlow()
    fun setQuery(value: String) { _query.value = value }
    fun setFilter(value: String) { _filter.value = value }

    val visibleNotes = combine(notes, query, filter) { all, q, f ->
        val matched = all.filter { n ->
            val matchFilter = when (f) {
                "TASKS" -> TaskOrder.isActiveTask(n)
                "PINNED" -> n.pinned && !n.archived && !n.deleted
                "ARCHIVE" -> n.archived && !n.deleted
                "TRASH" -> n.deleted
                else -> !n.archived && !n.deleted
            }
            val matchQuery = q.isBlank() || (n.title + " " + n.body + " " + n.tags + " " + n.listName).contains(q, true)
            matchFilter && matchQuery
        }
        if (f == "TASKS") TaskOrder.sorted(matched) else matched
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun create(kind: String) = viewModelScope.launch {
        val time = System.currentTimeMillis()
        // নতুন কাজ তালিকার শুরুতে বসে।
        val order = if (kind == "TASK") (repository.minTaskOrder() ?: 1L) - 1 else 0L
        val note = NoteEntity(UUID.randomUUID().toString(), "", "", kind = kind, createdAt = time, updatedAt = time, sortOrder = order)
        repository.save(note)
        refreshWidget()
    }
    fun save(note: NoteEntity) = viewModelScope.launch {
        repository.save(note.copy(updatedAt = System.currentTimeMillis()))
        refreshWidget()
    }
    fun togglePin(note: NoteEntity) = save(note.copy(pinned = !note.pinned))
    fun archive(note: NoteEntity) = save(note.copy(archived = !note.archived))
    fun trash(note: NoteEntity) {
        cancelReminders(note.id)
        save(note.copy(deleted = true))
    }
    fun restore(note: NoteEntity) = save(note.copy(deleted = false, archived = false))
    fun complete(note: NoteEntity) {
        // সম্পন্ন কাজের reminder আর বাজার দরকার নেই।
        if (!note.completed) cancelReminders(note.id)
        save(note.copy(completed = !note.completed))
    }
    fun deleteForever(note: NoteEntity) = viewModelScope.launch {
        cancelReminders(note.id)
        repository.removeForever(note.id)
        refreshWidget()
    }
    fun history(noteId: String) = repository.history(noteId)

    /** আইডি দিয়ে একটি নোট (notification থেকে খোলার জন্য)। */
    suspend fun getNote(id: String): NoteEntity? = repository.get(id)

    /** একসাথে একাধিক ক্রম বদল একে অপরের ফলাফল ওলটপালট করতে না পারে, তাই এক সময়ে একটিই চলে। */
    private val orderMutex = Mutex()

    fun move(note: NoteEntity, direction: Int) = viewModelScope.launch {
        orderMutex.withLock {
            val active = orderedActiveTasks().toMutableList()
            val index = active.indexOfFirst { it.id == note.id }
            val target = index + direction
            if (index >= 0 && target in active.indices) {
                val item = active.removeAt(index)
                active.add(target, item)
                persistTaskOrder(active)
                refreshWidget()
            }
        }
    }

    fun reorderTask(draggedId: String, targetId: String) = viewModelScope.launch {
        orderMutex.withLock {
            if (draggedId != targetId) {
                val active = orderedActiveTasks().toMutableList()
                val from = active.indexOfFirst { it.id == draggedId }
                val to = active.indexOfFirst { it.id == targetId }
                if (from >= 0 && to >= 0 && from != to) {
                    val item = active.removeAt(from)
                    active.add(to, item)
                    persistTaskOrder(active)
                    refreshWidget()
                }
            }
        }
    }

    private suspend fun orderedActiveTasks(): List<NoteEntity> =
        TaskOrder.sorted(repository.allOnce().filter(TaskOrder::isActiveTask))

    private fun refreshWidget() {
        val app = getApplication<Application>()
        val manager = AppWidgetManager.getInstance(app)
        val ids = manager.getAppWidgetIds(ComponentName(app, NotesWidget::class.java))
        if (ids.isNotEmpty()) NotesWidget().onUpdate(app, manager, ids)
    }

    /** ক্রম আলাদা sortOrder কলামে লেখা হয়; updatedAt অপরিবর্তিত থাকে। */
    private suspend fun persistTaskOrder(ordered: List<NoteEntity>) {
        ordered.forEachIndexed { index, note ->
            if (note.sortOrder != index.toLong()) repository.save(note.copy(sortOrder = index.toLong()))
        }
    }

    /** repeatDays = 0 মানে একবার; 1 বা 7 মানে প্রতিদিন/সাপ্তাহিক। */
    fun setReminder(note: NoteEntity, at: Long, repeatDays: Long) {
        cancelReminders(note.id)
        enqueueReminder(note.id, at, repeatDays)
        save(note.copy(reminderAt = at, reminderRepeatDays = repeatDays))
    }

    private fun enqueueReminder(noteId: String, at: Long, repeatDays: Long) {
        val now = System.currentTimeMillis()
        val manager = WorkManager.getInstance(getApplication())
        val data = workDataOf(ReminderWorker.KEY_NOTE_ID to noteId)
        if (repeatDays <= 0) {
            val fire = ReminderMath.nextFire(at, 0, now) ?: return
            val request = OneTimeWorkRequestBuilder<ReminderWorker>()
                .setInitialDelay(fire - now, TimeUnit.MILLISECONDS)
                .setInputData(data)
                .build()
            manager.enqueueUniqueWork(reminderWorkName(noteId), ExistingWorkPolicy.REPLACE, request)
        } else {
            val fire = ReminderMath.nextFire(at, repeatDays, now) ?: return
            val request = PeriodicWorkRequestBuilder<ReminderWorker>(repeatDays, TimeUnit.DAYS)
                .setInitialDelay(fire - now, TimeUnit.MILLISECONDS)
                .setInputData(data)
                .build()
            manager.enqueueUniquePeriodicWork(repeatWorkName(noteId), ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }

    /**
     * ডেটাবেসের সব সক্রিয় reminder আবার শিডিউল করে। অ্যাপ শুরুতে ও backup restore-এর পরে চলে,
     * কারণ restore বা আপগ্রেডের পর WorkManager-এ কিছুই থাকে না।
     */
    private suspend fun rescheduleAllReminders() {
        repository.allOnce()
            .filter { !it.deleted && !it.completed }
            .forEach { note -> note.reminderAt?.let { at -> enqueueReminder(note.id, at, note.reminderRepeatDays) } }
    }

    /** Reminder পুরোপুরি বন্ধ করে এবং নোট থেকে সময়টিও সরিয়ে দেয়। */
    fun clearReminder(note: NoteEntity) {
        cancelReminders(note.id)
        save(note.copy(reminderAt = null, reminderRepeatDays = 0))
    }

    private fun reminderWorkName(noteId: String) = "reminder-$noteId"
    private fun repeatWorkName(noteId: String) = "repeat-$noteId"

    /** নোট মোছা, সম্পন্ন বা নতুন reminder সেট করার আগে পুরোনো সব reminder বাতিল করে। */
    private fun cancelReminders(noteId: String) {
        val manager = WorkManager.getInstance(getApplication())
        manager.cancelUniqueWork(reminderWorkName(noteId))
        manager.cancelUniqueWork(repeatWorkName(noteId))
    }

    /** বর্তমান backup ফরম্যাট; vault দিলে তা-ও যোগ হয়। */
    suspend fun exportJson(vault: List<VaultEntry>? = null): String = repository.exportBackup(vault)
    suspend fun exportOrg(): String = repository.exportOrg()
    fun importOrg(content: String, done: (Int) -> Unit, error: (String) -> Unit) = viewModelScope.launch {
        try { done(repository.importOrg(content)); refreshWidget() } catch (e: Exception) { error(e.message ?: "Org import ব্যর্থ") }
    }
    fun importBackup(backup: DecodedBackup, done: (Int) -> Unit, error: (String) -> Unit) = viewModelScope.launch {
        try { done(repository.importBackup(backup)); rescheduleAllReminders(); refreshWidget() } catch (e: Exception) { error(e.message ?: "ইমপোর্ট করা যায়নি") }
    }
}
