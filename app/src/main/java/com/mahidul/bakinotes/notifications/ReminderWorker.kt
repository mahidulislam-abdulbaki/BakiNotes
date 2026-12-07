package com.mahidul.bakinotes.notifications

import android.app.NotificationChannel
import android.app.PendingIntent
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.mahidul.bakinotes.EXTRA_OPEN_NOTE_ID
import com.mahidul.bakinotes.MainActivity
import com.mahidul.bakinotes.data.AppDatabase

/**
 * Reminder শুধু note id বহন করে। শিরোনাম ও লেখা encrypted database থেকে পড়া হয়,
 * যাতে WorkManager-এর plaintext storage-এ নোটের কন্টেন্ট না থাকে।
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val noteId = inputData.getString(KEY_NOTE_ID) ?: return Result.success()
        val note = AppDatabase.get(applicationContext).notesDao().get(noteId) ?: return Result.success()
        // মুছে ফেলা বা সম্পন্ন কাজের reminder দেখানো হবে না।
        if (note.deleted || note.completed) return Result.success()

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "নোটের রিমাইন্ডার", NotificationManager.IMPORTANCE_DEFAULT)
        )
        // লক স্ক্রিনে শুধু সাধারণ লেখা দেখাবে; আসল কন্টেন্ট নয়।
        val publicVersion = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Baki Notes")
            .setContentText("একটি রিমাইন্ডার আছে")
            .build()
        // notification-এ ট্যাপ করলে সরাসরি ওই নোট খুলবে।
        val openIntent = Intent(applicationContext, MainActivity::class.java)
            .putExtra(EXTRA_OPEN_NOTE_ID, noteId)
        val contentIntent = PendingIntent.getActivity(
            applicationContext, noteId.hashCode(), openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(note.title.ifBlank { "Baki Notes" })
            .setContentText(note.body.take(120).ifBlank { "আপনার একটি কাজের সময় হয়েছে" })
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setContentIntent(contentIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        // একই নোটের নতুন reminder পুরোনোটাকে replace করে।
        manager.notify(noteId.hashCode(), notification)
        return Result.success()
    }

    companion object {
        const val KEY_NOTE_ID = "note_id"
        private const val CHANNEL_ID = "baki_reminders"
    }
}
