package com.mahidul.bakinotes.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.mahidul.bakinotes.MainActivity
import com.mahidul.bakinotes.R
import com.mahidul.bakinotes.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotesWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        CoroutineScope(Dispatchers.IO).launch {
            val count = runCatching { AppDatabase.get(context).notesDao().activeCount().toString() }.getOrNull()
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_notes)
                views.setTextViewText(
                    R.id.widget_count,
                    if (count == null) "অ্যাপ খুলে দেখুন" else "$count টি সক্রিয় নোট ও কাজ"
                )
                val intent = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                views.setOnClickPendingIntent(R.id.widget_title, intent)
                manager.updateAppWidget(id, views)
            }
        }
    }
}
