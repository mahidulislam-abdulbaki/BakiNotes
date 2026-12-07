package com.mahidul.bakinotes

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricPrompt
import androidx.biometric.BiometricManager
import androidx.core.content.ContextCompat
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.consume
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import com.mahidul.bakinotes.data.AppDatabase
import com.mahidul.bakinotes.data.BackupFormat
import com.mahidul.bakinotes.data.NoteEntity
import com.mahidul.bakinotes.data.HistoryEntity
import com.mahidul.bakinotes.security.AppSecurity
import com.mahidul.bakinotes.security.LocalDataReset
import com.mahidul.bakinotes.security.VaultEntry
import java.util.UUID
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

/** Reminder notification থেকে কোন নোট খুলতে হবে তার intent extra। */
const val EXTRA_OPEN_NOTE_ID = "open_note_id"

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        // ডেটাবেস খুলতে না পারলে crash না করে পুনরুদ্ধারের পর্দা দেখায়।
        val dbError = runCatching { AppDatabase.get(this) }.exceptionOrNull()
        if (dbError != null) {
            setContent {
                DatabaseRecoveryScreen(detail = dbError.message ?: dbError.javaClass.simpleName, onReset = {
                    LocalDataReset.reset(this)
                    recreate()
                })
            }
            return
        }
        launchRequest.value = requestFrom(intent)
        setContent { BakiNotesApp(launchRequest = launchRequest) }
    }

    /** singleTask activity: অ্যাপ খোলা থাকলে নতুন share বা notification এখানে আসে। */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestFrom(intent)?.let { launchRequest.value = it }
    }

    private fun requestFrom(intent: Intent): LaunchRequest? {
        val text = intent.takeIf { it.action == Intent.ACTION_SEND && it.type?.startsWith("text/") == true }
            ?.getStringExtra(Intent.EXTRA_TEXT)
        val noteId = intent.getStringExtra(EXTRA_OPEN_NOTE_ID)
        return if (text == null && noteId == null) null else LaunchRequest(text, noteId)
    }

    private val launchRequest = mutableStateOf<LaunchRequest?>(null)
}

/** একটি বাইরের অনুরোধ: শেয়ার করা টেক্সট, অথবা খোলার জন্য নোট আইডি। unlock হওয়ার পর পূরণ হয়। */
data class LaunchRequest(val sharedText: String?, val openNoteId: String?)

private fun toast(context: android.content.Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BakiNotesApp(launchRequest: MutableState<LaunchRequest?> = mutableStateOf(null), vm: MainViewModel = viewModel()) {
    val notes by vm.visibleNotes.collectAsState()
    val all by vm.notes.collectAsState()
    val query by vm.query.collectAsState()
    val filter by vm.filter.collectAsState()
    var selected by remember { mutableStateOf<NoteEntity?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("baki_settings", android.content.Context.MODE_PRIVATE) }
    var dark by remember { mutableStateOf(preferences.getBoolean("dark_mode", false)) }
    // শেয়ার বা notification-এর অনুরোধ unlock হওয়ার পর একবারই পূরণ হয়, তারপর মুছে যায়।
    LaunchedEffect(launchRequest.value, unlocked) {
        val request = launchRequest.value
        if (unlocked && request != null) {
            val text = request.sharedText
            if (!text.isNullOrBlank()) {
                val now = System.currentTimeMillis()
                val sharedNote = NoteEntity(UUID.randomUUID().toString(), "", text, kind = "NOTE", createdAt = now, updatedAt = now)
                vm.save(sharedNote)
                selected = sharedNote
            }
            request.openNoteId?.let { id -> vm.getNote(id)?.let { selected = it } }
            launchRequest.value = null
        }
    }
    DisposableEffect(security, preserveSessionForPicker) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && security.isPasswordSet() && !preserveSessionForPicker) {
                security.lock()
                unlocked = false
                selected = null
                showVault = false
            }
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(observer)
        onDispose { ProcessLifecycleOwner.get().lifecycle.removeObserver(observer) }
    }
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val vault = if (security.isPasswordSet()) security.readVault() else null
                val json = vm.exportJson(vault)
                val bytes = if (security.isPasswordSet()) security.encryptBackup(json) else json.toByteArray(Charsets.UTF_8)
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("ফাইল খোলা যায়নি")
            }.onSuccess { toast(context, "ব্যাকআপ সংরক্ষিত হয়েছে") }
                .onFailure { toast(context, it.message ?: "ব্যাকআপ সংরক্ষণ ব্যর্থ") }
            preserveSessionForPicker = false
        } else preserveSessionForPicker = false
    }
    val orgExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val text = vm.exportOrg()
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(text) } ?: error("ফাইল খোলা যায়নি")
            }.onSuccess { toast(context, "Org ফাইল সংরক্ষিত হয়েছে") }
                .onFailure { toast(context, it.message ?: "Org export ব্যর্থ") }
            preserveSessionForPicker = false
        }
        else preserveSessionForPicker = false
    }
    val orgImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: "" }
                .onSuccess { text -> vm.importOrg(text, { n -> toast(context, "$n টি আইটেম ইমপোর্ট হয়েছে") }, { msg -> toast(context, msg) }) }
                .onFailure { toast(context, it.message ?: "Org ফাইল পড়া যায়নি") }
            preserveSessionForPicker = false
        } else preserveSessionForPicker = false
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.use { security.decryptBackup(it.readBytes()) }
                    ?: error("ফাইল খোলা যায়নি")
                BackupFormat.decode(text)
            }.onSuccess { backup ->
                if (backup.vault.isNotEmpty()) {
                    runCatching { security.mergeVault(backup.vault) }
                        .onFailure { toast(context, "ভল্ট যোগ করা যায়নি: ${it.message}") }
                }
                vm.importBackup(backup, { n -> toast(context, "$n টি নোট ইমপোর্ট হয়েছে") }, { msg -> toast(context, msg) })
            }.onFailure { toast(context, it.message ?: "ব্যাকআপ পড়া যায়নি") }
            preserveSessionForPicker = false
        } else preserveSessionForPicker = false
    }
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
      if (!unlocked) {
        LockScreen(onUnlock = { candidate ->
            val ok = security.unlock(candidate)
            unlocked = ok
            ok
        }, onForgotPassword = { showRecoveryReset = true }, remainingLockoutMs = { security.lockoutRemainingMs() }, onBiometricUnlock = if (security.isBiometricEnabled()) ({
            val activity = context as? FragmentActivity
            val cipher = runCatching { security.biometricDecryptCipher() }.getOrNull()
            if (activity != null && cipher != null) {
                val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        if (result.cryptoObject?.cipher?.let(security::finishBiometricUnlock) == true) unlocked = true
                    }
                })
                prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Baki Notes আনলক")
                    .setSubtitle("ফিঙ্গারপ্রিন্ট দিয়ে পরিচয় নিশ্চিত করুন")
                    .setNegativeButtonText("পাসওয়ার্ড ব্যবহার করুন").build(), BiometricPrompt.CryptoObject(cipher))
            }
        }) else null)
      } else Scaffold(
            topBar = {
                TopAppBar(
                    title = { Column { Text("Baki Notes", fontWeight = FontWeight.Bold); Text("Mahidul Islam Abdul Baki", style = MaterialTheme.typography.labelSmall) } },
                    actions = {
                        if (security.isPasswordSet()) {
                            IconButton(onClick = { showVault = true }) { Icon(Icons.Default.Lock, "Encrypted vault") }
                            IconButton(onClick = { security.lock(); unlocked = false; selected = null }) { Icon(Icons.Default.LockOpen, "Lock app") }
                        }
                        IconButton(onClick = { showBackup = true }) { Icon(Icons.Default.Backup, "Backup") }
                        IconButton(onClick = { showOrg = true }) { Icon(Icons.Default.Description, "Org mode") }
                        IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Settings, "Settings") }
                    }
                )
            },
            floatingActionButton = {
                Column(horizontalAlignment = Alignment.End) {
                    SmallFloatingActionButton(onClick = { vm.create("TASK") }) { Icon(Icons.Default.Check, "New task") }
                    Spacer(Modifier.height(10.dp))
                    FloatingActionButton(onClick = { vm.create("NOTE") }) { Icon(Icons.Default.Add, "New note") }
                }
            },
            bottomBar = {
                NavigationBar {
                    listOf("ALL" to Icons.Default.Notes, "TASKS" to Icons.Default.Checklist, "PINNED" to Icons.Default.PushPin, "ARCHIVE" to Icons.Default.Archive, "TRASH" to Icons.Default.Delete).forEach { (key, icon) ->
                        NavigationBarItem(selected = filter == key, onClick = { vm.setFilter(key); selected = null },
                            icon = { Icon(icon, key) }, label = { Text(when(key) { "ALL" -> "নোট"; "TASKS" -> "কাজ"; "PINNED" -> "পিন"; "ARCHIVE" -> "আর্কাইভ"; else -> "ট্র্যাশ" }) })
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                OutlinedTextField(value = query, onValueChange = vm::setQuery, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("নোট, ট্যাগ বা কাজ খুঁজুন") }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true)
                Spacer(Modifier.height(10.dp))
                if (selected == null) {
                    Text("${notes.size}টি আইটেম", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                    var draggedTaskId by remember { mutableStateOf<String?>(null) }
                    var dragTargetId by remember { mutableStateOf<String?>(null) }
                    LazyColumn(state = listState, contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        items(notes, key = { it.id }) { item ->
                            var dragOffset by remember(item.id) { mutableFloatStateOf(0f) }
                            val dragModifier = if (filter == "TASKS" && item.kind == "TASK") Modifier.pointerInput(item.id, notes) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggedTaskId = item.id
                                        dragTargetId = item.id
                                        dragOffset = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                        val draggedInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == item.id }
                                        if (draggedInfo != null) {
                                            val center = draggedInfo.offset + draggedInfo.size / 2 + dragOffset
                                            val target = listState.layoutInfo.visibleItemsInfo
                                                .filter { it.key != item.id }
                                                .minByOrNull { kotlin.math.abs((it.offset + it.size / 2) - center) }
                                            dragTargetId = target?.key as? String ?: item.id
                                        }
                                    },
                                    onDragEnd = {
                                        val from = draggedTaskId
                                        val to = dragTargetId
                                        if (from != null && to != null) vm.reorderTask(from, to)
                                        draggedTaskId = null
                                        dragTargetId = null
                                        dragOffset = 0f
                                    },
                                    onDragCancel = {
                                        draggedTaskId = null
                                        dragTargetId = null
                                        dragOffset = 0f
                                    }
                                )
                            } else Modifier
                            NoteCard(item, onClick = { selected = item }, onComplete = { vm.complete(item) },
                                onMoveUp = { vm.move(item, -1) }, onMoveDown = { vm.move(item, 1) },
                                modifier = dragModifier.graphicsLayer { translationY = if (draggedTaskId == item.id) dragOffset else 0f })
                        }
                    }
                } else {
                    EditorScreen(selected!!, onBack = { selected = null }, onSave = { vm.save(it); selected = it },
                        onPin = { vm.togglePin(it); selected = it.copy(pinned = !it.pinned) },
                        onArchive = { vm.archive(it); selected = null }, onTrash = { vm.trash(it); selected = null },
                        onRestore = { vm.restore(it); selected = null }, onDelete = { vm.deleteForever(it); selected = null },
                        onSetReminder = { n, at, days -> vm.setReminder(n, at, days); selected = n.copy(reminderAt = at, reminderRepeatDays = days) },
                        onClearReminder = { n -> vm.clearReminder(n); selected = n.copy(reminderAt = null, reminderRepeatDays = 0) },
                        onAutoSave = { vm.save(it) }, history = vm.history(selected!!.id))
                }
            }
        }
        if (showBackup) AlertDialog(onDismissRequest = { showBackup = false }, title = { Text("ব্যাকআপ ও রিস্টোর") },
            text = { Text(if (security.isPasswordSet()) "নোট, revision history ও ভল্ট AES-256-GCM দিয়ে এনক্রিপ্ট করে .bakinotes.enc ফাইলে সংরক্ষণ হবে। পুরোনো JSON backup-ও import করা যাবে।" else "পাসওয়ার্ড চালু না থাকায় Backup সাধারণ JSON হিসেবে export হবে। এনক্রিপ্টেড backup-এর জন্য আগে Settings থেকে App Password চালু করুন।") },
            confirmButton = { TextButton(onClick = { showBackup = false; preserveSessionForPicker = true; createBackup.launch(if (security.isPasswordSet()) "baki-notes-backup.bakinotes.enc" else "baki-notes-backup.json") }) { Text("Export") } },
            dismissButton = { TextButton(onClick = { showBackup = false; preserveSessionForPicker = true; openBackup.launch(arrayOf("application/json", "application/octet-stream", "text/*")) }) { Text("Import") } })
        if (showOrg) AlertDialog(onDismissRequest = { showOrg = false }, title = { Text("Org-mode Import / Export") },
            text = { Text("Org-mode .org ফাইলে নোট ও কাজ আদান-প্রদান করুন। Export-এ শিরোনাম, TODO/DONE, priority, tag ও body রাখা হয়।") },
            confirmButton = { TextButton(onClick = { showOrg = false; preserveSessionForPicker = true; orgExportLauncher.launch("baki-notes.org") }) { Text("Export .org") } },
            dismissButton = { TextButton(onClick = { showOrg = false; preserveSessionForPicker = true; orgImportLauncher.launch(arrayOf("text/*", "application/octet-stream")) }) { Text("Import .org") } })
        if (showSettings) SecuritySettingsDialog(
            dark = dark, onDarkChange = { dark = it; preferences.edit().putBoolean("dark_mode", it).apply() }, security = security,
            onPasswordCreated = { unlocked = true }, onDismiss = { showSettings = false },
            onEnableBiometric = {
                val activity = context as? FragmentActivity
                if (activity != null && BiometricManager.from(activity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS) {
                    runCatching { security.biometricEnrollmentCipher() }.onSuccess { cipher ->
                        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                result.cryptoObject?.cipher?.let { runCatching { security.finishBiometricEnrollment(it) } }
                            }
                        })
                        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Fingerprint Unlock চালু করুন")
                            .setSubtitle("আপনার আঙুলের ছাপ নিশ্চিত করুন").setNegativeButtonText("বাতিল").build(), BiometricPrompt.CryptoObject(cipher))
                    }
                }
            }
        )
        if (showVault) VaultDialog(security = security, onDismiss = { showVault = false })
        if (showRecoveryReset) RecoveryResetDialog(security, onDismiss = { showRecoveryReset = false }, onSuccess = { unlocked = true; showRecoveryReset = false })
    }
}

@Composable
private fun NoteCard(note: NoteEntity, onClick: () -> Unit, onComplete: () -> Unit, onMoveUp: () -> Unit, onMoveDown: () -> Unit, modifier: Modifier = Modifier) {
    Card(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (note.kind == "TASK") Checkbox(note.completed, { onComplete() })
            Column(Modifier.weight(1f)) {
                Text(note.title.ifBlank { if (note.kind == "TASK") "নামহীন কাজ" else "শিরোনামহীন নোট" }, fontWeight = FontWeight.SemiBold)
                if (note.body.isNotBlank()) Text(note.body.take(100), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary, maxLines = 2)
                Spacer(Modifier.height(5.dp))
                Text(listOf(note.listName, note.tags, if (note.pinned) "পিন" else "").filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }
            if (note.pinned) Icon(Icons.Default.PushPin, null, tint = MaterialTheme.colorScheme.primary)
            if (note.kind == "TASK") Column { IconButton(onClick = onMoveUp) { Icon(Icons.Default.KeyboardArrowUp, "উপরে") }; IconButton(onClick = onMoveDown) { Icon(Icons.Default.KeyboardArrowDown, "নিচে") } }
        }
    }
}

/** এডিটরের সর্বশেষ অবস্থা; dispose-এর সময় সেভ করার জন্য। */
private class EditorDraft(var original: NoteEntity) {
    var latest: NoteEntity = original
    var finished = false
}

@Composable
private fun EditorScreen(
    initial: NoteEntity, onBack: () -> Unit, onSave: (NoteEntity) -> Unit,
    onPin: (NoteEntity) -> Unit, onArchive: (NoteEntity) -> Unit, onTrash: (NoteEntity) -> Unit,
    onRestore: (NoteEntity) -> Unit, onDelete: (NoteEntity) -> Unit,
    onSetReminder: (NoteEntity, Long, Long) -> Unit, onClearReminder: (NoteEntity) -> Unit,
    onAutoSave: (NoteEntity) -> Unit,
    history: kotlinx.coroutines.flow.Flow<List<HistoryEntity>>
) {
    var title by remember(initial.id) { mutableStateOf(initial.title) }
    var body by remember(initial.id) { mutableStateOf(initial.body) }
    var tags by remember(initial.id) { mutableStateOf(initial.tags) }
    var list by remember(initial.id) { mutableStateOf(initial.listName) }
    var priority by remember(initial.id) { mutableIntStateOf(initial.priority) }
    val isDeleted = initial.deleted
    var showHistory by remember(initial.id) { mutableStateOf(false) }
    var showReminder by remember(initial.id) { mutableStateOf(false) }
    val revisions by history.collectAsState(initial = emptyList())
    // এডিটরে যা লেখা আছে (সেভ হয়নি সহ) সেটাই সব কাজে ব্যবহার হবে।
    val current = initial.copy(title = title, body = body, tags = tags, listName = list, priority = priority)
    // কোনো কাজ (trash/archive/delete/back) নিজেই নোট বদলালে draft.finished = true হয়,
    // যাতে পরে পুরোনো লেখা আবার সেভ না হয়। বাকি ক্ষেত্রে (ট্যাব বদল, অ্যাপ লক) আনসেভ লেখা সেভ হয়।
    val draft = remember(initial.id) { EditorDraft(initial) }
    SideEffect { draft.latest = current; draft.original = initial }
    DisposableEffect(draft) {
        onDispose { if (!draft.finished && draft.latest != draft.original) onAutoSave(draft.latest) }
    }
    // সিস্টেম Back চাপলেও লেখা হারাবে না।
    BackHandler { draft.finished = true; onSave(current); onBack() }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { draft.finished = true; onSave(current); onBack() }) { Icon(Icons.Default.ArrowBack, "Back") }
            Text(if (initial.kind == "TASK") "কাজ সম্পাদনা" else "নোট সম্পাদনা", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { onPin(current) }) { Icon(Icons.Default.PushPin, "Pin") }
            IconButton(onClick = { showHistory = true }) { Icon(Icons.Default.History, "Revision history") }
            IconButton(onClick = { onSave(current) }) { Icon(Icons.Default.Save, "Save") }
        }
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("শিরোনাম") }, singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth().weight(1f), label = { Text(if (initial.kind == "TASK") "কাজের বিবরণ" else "আপনার লেখা") }, minLines = 6)
        OutlinedTextField(tags, { tags = it }, Modifier.fillMaxWidth(), label = { Text("ট্যাগ (কমা দিয়ে আলাদা করুন)") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { showReminder = true }) { Icon(Icons.Default.Notifications, null); Text("Reminder") }
            if (initial.reminderAt != null) Text("স্মরণ: ${DateFormat.getDateTimeInstance().format(Date(initial.reminderAt))}", style = MaterialTheme.typography.labelSmall)
        }
        OutlinedTextField(list, { list = it }, Modifier.fillMaxWidth(), label = { Text("লিস্ট / ফোল্ডার") }, singleLine = true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Priority", Modifier.weight(1f))
            (0..2).forEach { p -> FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(listOf("সাধারণ", "মাঝারি", "জরুরি")[p]) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isDeleted) {
                OutlinedButton(onClick = { draft.finished = true; onRestore(initial) }) { Text("ফেরত আনুন") }
                OutlinedButton(onClick = { draft.finished = true; onDelete(initial) }) { Text("চিরতরে মুছুন") }
            } else {
                OutlinedButton(onClick = { draft.finished = true; onArchive(current) }) { Text("আর্কাইভ") }
                OutlinedButton(onClick = { draft.finished = true; onTrash(current) }) { Text("ট্র্যাশ") }
                if (initial.kind == "TASK") OutlinedButton(onClick = { onSave(initial.copy(completed = !initial.completed, title = title, body = body, tags = tags, listName = list, priority = priority)) }) { Text(if (initial.completed) "অসম্পূর্ণ" else "সম্পন্ন") }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    if (showHistory) AlertDialog(onDismissRequest = { showHistory = false }, title = { Text("Revision History (${revisions.size})") },
        text = { if (revisions.isEmpty()) Text("এখনও কোনো পূর্ববর্তী সংস্করণ নেই।") else LazyColumn(Modifier.heightIn(max = 420.dp)) { items(revisions, key = { it.historyId }) { rev -> Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Text(DateFormat.getDateTimeInstance().format(Date(rev.savedAt)), style = MaterialTheme.typography.labelSmall); Text(rev.title.ifBlank { "শিরোনামহীন" }, fontWeight = FontWeight.Bold); Text(rev.body, maxLines = 5); Divider() } } } },
        confirmButton = { TextButton(onClick = { showHistory = false }) { Text("বন্ধ") } })
    if (showReminder) ReminderDialog(
        current = current,
        onDismiss = { showReminder = false },
        onConfirm = { at, days -> showReminder = false; onSetReminder(current, at, days) },
        onClear = { showReminder = false; onClearReminder(current) }
    )
}


/** তারিখ, সময় ও পুনরাবৃত্তি বেছে reminder সেট করার dialog। */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderDialog(
    current: NoteEntity,
    onDismiss: () -> Unit,
    onConfirm: (at: Long, repeatDays: Long) -> Unit,
    onClear: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var atMillis by remember { mutableLongStateOf(current.reminderAt ?: (System.currentTimeMillis() + 60 * 60_000L)) }
    var repeatDays by remember { mutableLongStateOf(current.reminderRepeatDays) }
    var error by remember { mutableStateOf("") }
    // 0 = মূল dialog, 1 = তারিখ, 2 = সময়
    var step by remember { mutableIntStateOf(0) }
    val base = Calendar.getInstance().apply { timeInMillis = atMillis }
    val dateState = rememberDatePickerState(
        initialSelectedDateMillis = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear(); set(base.get(Calendar.YEAR), base.get(Calendar.MONTH), base.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    )
    val timeState = rememberTimePickerState(
        initialHour = base.get(Calendar.HOUR_OF_DAY),
        initialMinute = base.get(Calendar.MINUTE),
        is24Hour = android.text.format.DateFormat.is24HourFormat(context)
    )

    when (step) {
        1 -> DatePickerDialog(
            onDismissRequest = { step = 0 },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { picked ->
                        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = picked }
                        atMillis = Calendar.getInstance().apply {
                            timeInMillis = atMillis
                            set(Calendar.YEAR, utc.get(Calendar.YEAR))
                            set(Calendar.MONTH, utc.get(Calendar.MONTH))
                            set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
                        }.timeInMillis
                    }
                    step = 0
                }) { Text("ঠিক আছে") }
            },
            dismissButton = { TextButton(onClick = { step = 0 }) { Text("বাতিল") } }
        ) { DatePicker(state = dateState) }

        2 -> AlertDialog(
            onDismissRequest = { step = 0 },
            title = { Text("সময় বাছুন") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    atMillis = Calendar.getInstance().apply {
                        timeInMillis = atMillis
                        set(Calendar.HOUR_OF_DAY, timeState.hour)
                        set(Calendar.MINUTE, timeState.minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                    step = 0
                }) { Text("ঠিক আছে") }
            },
            dismissButton = { TextButton(onClick = { step = 0 }) { Text("বাতিল") } }
        )

        else -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Reminder সেট করুন") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("সময়: ${DateFormat.getDateTimeInstance().format(Date(atMillis))}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { step = 1 }) { Text("তারিখ") }
                        OutlinedButton(onClick = { step = 2 }) { Text("সময়") }
                    }
                    Text("পুনরাবৃত্তি", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0L to "একবার", 1L to "প্রতিদিন", 7L to "সাপ্তাহিক").forEach { (days, label) ->
                            FilterChip(selected = repeatDays == days, onClick = { repeatDays = days }, label = { Text(label) })
                        }
                    }
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (atMillis <= System.currentTimeMillis()) error = "সময় এখন থেকে পরে হতে হবে"
                    else onConfirm(atMillis, repeatDays)
                }) { Text("সেট করুন") }
            },
            dismissButton = {
                Row {
                    if (current.reminderAt != null) TextButton(onClick = onClear) { Text("বন্ধ করুন") }
                    TextButton(onClick = onDismiss) { Text("বাতিল") }
                }
            }
        )
    }
}

private fun lockoutText(waitMs: Long): String =
    "অনেকবার ভুল পাসওয়ার্ড দেওয়া হয়েছে। ${(waitMs + 999) / 1000} সেকেন্ড পর আবার চেষ্টা করুন"

@Composable
private fun LockScreen(
    onUnlock: (CharArray) -> Boolean, onForgotPassword: () -> Unit,
    onBiometricUnlock: (() -> Unit)?, remainingLockoutMs: () -> Long
) {
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.Lock, null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("Baki Notes লক করা আছে", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("আপনার পাসওয়ার্ড দিয়ে আনলক করুন", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(password, { password = it; error = "" }, modifier = Modifier.fillMaxWidth(), label = { Text("পাসওয়ার্ড") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        Button(onClick = {
            val wait = remainingLockoutMs()
            if (wait > 0) error = lockoutText(wait)
            else if (onUnlock(password.toCharArray())) password = ""
            else {
                error = "পাসওয়ার্ড সঠিক নয়"
                val after = remainingLockoutMs()
                if (after > 0) error = lockoutText(after)
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("আনলক") }
        if (onBiometricUnlock != null) { Spacer(Modifier.height(8.dp)); OutlinedButton(onClick = onBiometricUnlock, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Fingerprint, null); Spacer(Modifier.width(8.dp)); Text("ফিঙ্গারপ্রিন্ট দিয়ে আনলক") } }
        TextButton(onClick = onForgotPassword) { Text("পাসওয়ার্ড ভুলে গেছেন? Recovery Code ব্যবহার করুন") }
    }
}

@Composable
private fun RecoveryResetDialog(security: AppSecurity, onDismiss: () -> Unit, onSuccess: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Recovery দিয়ে পাসওয়ার্ড রিসেট") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("আপনার সংরক্ষিত Recovery Code দিন। কোড ছাড়া পাসওয়ার্ড রিসেট করা যাবে না।")
            OutlinedTextField(code, { code = it }, label = { Text("Recovery Code") }, singleLine = true)
            OutlinedTextField(password, { password = it }, label = { Text("নতুন পাসওয়ার্ড (৮+ অক্ষর)") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            OutlinedTextField(confirm, { confirm = it }, label = { Text("নতুন পাসওয়ার্ড নিশ্চিত করুন") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        } }, confirmButton = { TextButton(onClick = {
            if (password.length < 8) error = "পাসওয়ার্ড কমপক্ষে ৮ অক্ষরের হতে হবে"
            else if (password != confirm) error = "পাসওয়ার্ড দুটি মিলছে না"
            else runCatching { security.resetPasswordWithRecovery(code.toCharArray(), password.toCharArray()) }
                .onSuccess { onSuccess() }.onFailure { error = it.message ?: "Recovery ব্যর্থ হয়েছে" }
        }) { Text("রিসেট ও আনলক") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } })
}

@Composable
private fun SecuritySettingsDialog(
    dark: Boolean, onDarkChange: (Boolean) -> Unit, security: AppSecurity,
    onPasswordCreated: () -> Unit, onDismiss: () -> Unit, onEnableBiometric: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var current by remember { mutableStateOf("") }
    var recovery by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var recoveryCode by remember { mutableStateOf("") }
    var alreadySet by remember { mutableStateOf(security.isPasswordSet()) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("সেটিংস ও নিরাপত্তা") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text("ডার্ক মোড", Modifier.weight(1f)); Switch(dark, onDarkChange) }
            Divider(); Text("অ্যাপ পাসওয়ার্ড", fontWeight = FontWeight.SemiBold)
            if (!alreadySet) {
                OutlinedTextField(password, { password = it }, label = { Text("নতুন পাসওয়ার্ড (৮+ অক্ষর)") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                OutlinedTextField(confirm, { confirm = it }, label = { Text("পাসওয়ার্ড নিশ্চিত করুন") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                Button(onClick = {
                    if (password.length < 8) message = "কমপক্ষে ৮ অক্ষরের পাসওয়ার্ড দিন"
                    else if (password != confirm) message = "দুটি পাসওয়ার্ড মিলছে না"
                    else runCatching { security.setInitialPassword(password.toCharArray()) }.onSuccess { message = "পাসওয়ার্ড চালু হয়েছে"; alreadySet = true; password = ""; confirm = ""; onPasswordCreated() }.onFailure { message = it.message ?: "সেট করা যায়নি" }
                }, modifier = Modifier.fillMaxWidth()) { Text("পাসওয়ার্ড চালু করুন") }
            } else {
                Text("পাসওয়ার্ড লক সক্রিয়", color = MaterialTheme.colorScheme.primary)
                Text("পাসওয়ার্ড পরিবর্তন", fontWeight = FontWeight.SemiBold)
                OutlinedTextField(current, { current = it }, label = { Text("বর্তমান পাসওয়ার্ড") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                OutlinedTextField(password, { password = it }, label = { Text("নতুন পাসওয়ার্ড") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                OutlinedTextField(confirm, { confirm = it }, label = { Text("নতুন পাসওয়ার্ড নিশ্চিত করুন") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                Button(onClick = {
                    if (password != confirm) message = "নতুন পাসওয়ার্ড দুটি মিলছে না"
                    else runCatching { security.changePassword(current.toCharArray(), password.toCharArray()) }
                        .onSuccess { message = "পাসওয়ার্ড পরিবর্তন হয়েছে। নতুন Recovery Code তৈরি করুন এবং Fingerprint আবার চালু করুন।"; current = ""; password = ""; confirm = ""; recoveryCode = "" }
                        .onFailure { message = it.message ?: "পরিবর্তন ব্যর্থ" }
                }, modifier = Modifier.fillMaxWidth()) { Text("পাসওয়ার্ড পরিবর্তন করুন") }
                OutlinedButton(onClick = {
                    runCatching { security.createRecoveryCode() }.onSuccess { recoveryCode = it; message = "Recovery code তৈরি হয়েছে। নিরাপদ স্থানে লিখে রাখুন।" }.onFailure { message = it.message ?: "কোড তৈরি হয়নি" }
                }, modifier = Modifier.fillMaxWidth()) { Text("Recovery Code তৈরি / Refresh") }
                if (recoveryCode.isNotBlank()) Text("$recoveryCode\nএটি একবারই দেখানো হবে। নিরাপদ অফলাইন স্থানে সংরক্ষণ করুন।", fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = onEnableBiometric, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Fingerprint, null); Spacer(Modifier.width(8.dp)); Text("Fingerprint Unlock চালু করুন") }
                if (security.isBiometricEnabled()) {
                    Text("Fingerprint Unlock সক্রিয়", color = MaterialTheme.colorScheme.primary)
                    TextButton(onClick = { security.disableBiometric(); message = "Fingerprint Unlock বন্ধ হয়েছে" }) { Text("Fingerprint বন্ধ করুন") }
                }
                Text("Recovery দিয়ে পাসওয়ার্ড রিসেট", fontWeight = FontWeight.SemiBold)
                OutlinedTextField(recovery, { recovery = it }, label = { Text("Recovery code") }, singleLine = true)
                OutlinedTextField(password, { password = it }, label = { Text("নতুন পাসওয়ার্ড (৮+ অক্ষর)") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                Button(onClick = {
                    if (password.length < 8) message = "নতুন পাসওয়ার্ড কমপক্ষে ৮ অক্ষরের হতে হবে"
                    else runCatching { security.resetPasswordWithRecovery(recovery.toCharArray(), password.toCharArray()) }
                        .onSuccess { message = "পাসওয়ার্ড রিসেট হয়েছে। নতুন Recovery Code তৈরি করুন।"; recovery = ""; password = ""; recoveryCode = "" }
                        .onFailure { message = it.message ?: "Recovery ব্যর্থ" }
                }, modifier = Modifier.fillMaxWidth()) { Text("Recovery দিয়ে রিসেট") }
            }
            if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            Text("নোট ও কাজের Room database SQLCipher দিয়ে এনক্রিপ্টেড। Vault AES-256-GCM ব্যবহার করে। Database key Android Keystore-এ মোড়ানো থাকে।", style = MaterialTheme.typography.bodySmall)
        } }, confirmButton = { TextButton(onClick = onDismiss) { Text("বন্ধ") } })
}

@Composable
private fun VaultDialog(security: AppSecurity, onDismiss: () -> Unit) {
    var loadError by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf(runCatching { security.readVault() }.onFailure { loadError = it.message ?: "ভল্ট পড়া যায়নি" }.getOrDefault(emptyList())) }
    val passwordConfigured = remember { security.isPasswordSet() }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var toDelete by remember { mutableStateOf<VaultEntry?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Encrypted Vault") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("এই তালিকার নোটগুলো পাসওয়ার্ড-নির্ভর AES-256-GCM এনক্রিপশনে সংরক্ষিত থাকে।")
            if (!passwordConfigured) Text("প্রথমে সেটিংস থেকে অ্যাপ পাসওয়ার্ড চালু করুন।", color = MaterialTheme.colorScheme.error)
            OutlinedTextField(title, { title = it }, modifier = Modifier.fillMaxWidth(), label = { Text("শিরোনাম") }, singleLine = true)
            OutlinedTextField(body, { body = it }, modifier = Modifier.fillMaxWidth(), label = { Text("গোপন নোট") }, minLines = 2)
            Button(onClick = {
                if (!passwordConfigured) error = "প্রথমে সেটিংস থেকে পাসওয়ার্ড চালু করুন"
                else if (title.isBlank() && body.isBlank()) error = "শিরোনাম বা লেখা দিন"
                else runCatching {
                    val next = entries + VaultEntry(UUID.randomUUID().toString(), title, body, System.currentTimeMillis())
                    security.writeVault(next); entries = next; title = ""; body = ""; error = ""
                }.onFailure { error = it.message ?: "ভল্টে সংরক্ষণ ব্যর্থ" }
            }, enabled = loadError.isBlank() && passwordConfigured, modifier = Modifier.fillMaxWidth()) { Text("এনক্রিপ্ট করে যোগ করুন") }
            if (loadError.isNotBlank()) Text(loadError, color = MaterialTheme.colorScheme.error)
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            Divider()
            if (entries.isEmpty()) Text("ভল্টে এখনো কোনো নোট নেই।")
            else LazyColumn(Modifier.heightIn(max = 260.dp)) {
                items(entries, key = { it.id }) { entry ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(entry.title.ifBlank { "শিরোনামহীন" }, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { toDelete = entry }) { Text("মুছুন") }
                        }
                        Text(entry.body, style = MaterialTheme.typography.bodySmall)
                    }
                    Divider()
                }
            }
        } }, confirmButton = { TextButton(onClick = onDismiss) { Text("বন্ধ") } })
    toDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("নিশ্চিত করুন") },
            text = { Text("\"${target.title.ifBlank { "শিরোনামহীন" }}\" ভল্ট থেকে স্থায়ীভাবে মুছে যাবে।") },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        val next = entries.filterNot { it.id == target.id }
                        security.writeVault(next)
                        entries = next
                    }.onFailure { error = it.message ?: "মুছতে ব্যর্থ" }
                    toDelete = null
                }) { Text("মুছুন") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("বাতিল") } }
        )
    }
}
