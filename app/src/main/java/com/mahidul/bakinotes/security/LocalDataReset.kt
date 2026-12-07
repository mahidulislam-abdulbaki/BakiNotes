package com.mahidul.bakinotes.security

import android.content.Context
import androidx.work.WorkManager
import java.io.File
import java.security.KeyStore

/**
 * Database বা Keystore কী হারিয়ে গেলে অ্যাপকে নতুন অবস্থায় ফিরিয়ে আনে।
 * এখানে জমানো সব নোট, কাজ, ইতিহাস ও ভল্ট মুছে যায়। ডার্ক মোডের পছন্দ থাকে।
 */
object LocalDataReset {
    fun reset(context: Context) {
        runCatching { WorkManager.getInstance(context).cancelAllWork() }
        context.deleteDatabase("baki_notes.db")
        context.getDatabasePath("baki_notes.db.encrypted.tmp").delete()
        context.getDatabasePath("baki_notes.db.plaintext.backup").delete()
        context.getSharedPreferences("baki_database_security", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("baki_security", Context.MODE_PRIVATE).edit().clear().commit()
        listOf("private_vault.enc", "private_vault.tmp", "private_vault.bak").forEach { File(context.filesDir, it).delete() }
        runCatching {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            store.deleteEntry(DatabaseKeyManager.ALIAS)
            store.deleteEntry(AppSecurity.BIOMETRIC_ALIAS)
        }
    }
}
