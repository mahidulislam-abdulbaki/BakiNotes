package com.mahidul.bakinotes.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.mahidul.bakinotes.security.DatabaseKeyManager
import net.sqlcipher.database.SupportFactory
import net.sqlcipher.database.SQLiteDatabase as SQLCipherDatabase

@Database(entities = [NoteEntity::class, HistoryEntity::class], version = 3, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun notesDao(): NotesDao
    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        /** v1 -> v2: টাস্কের ম্যানুয়াল ক্রমের জন্য আলাদা কলাম (আগে updatedAt ব্যবহার হতো)। */
        /** v2 -> v3: reminder-এর পুনরাবৃত্তি সংরক্ষণ। */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN reminderRepeatDays INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** One-time in-place export of the previous plaintext Room file to SQLCipher. */
        private fun migratePlaintextDatabaseIfNeeded(context: Context, passphrase: ByteArray) {
            val marker = context.getSharedPreferences("baki_database_security", Context.MODE_PRIVATE)
            if (marker.getBoolean("sqlcipher_migration_complete", false)) return
            val oldFile = context.getDatabasePath("baki_notes.db")
            if (!oldFile.exists()) {
                marker.edit().putBoolean("sqlcipher_migration_complete", true).commit()
                return
            }
            val encryptedTemp = context.getDatabasePath("baki_notes.db.encrypted.tmp")
            val backup = context.getDatabasePath("baki_notes.db.plaintext.backup")
            encryptedTemp.delete()
            var legacy: net.sqlcipher.database.SQLiteDatabase? = null
            try {
                legacy = SQLCipherDatabase.openDatabase(oldFile.absolutePath, "", null, SQLCipherDatabase.OPEN_READWRITE)
                legacy.execSQL("ATTACH DATABASE ? AS encrypted KEY ?", arrayOf(encryptedTemp.absolutePath, String(passphrase, Charsets.UTF_8)))
                legacy.rawQuery("SELECT sqlcipher_export('encrypted')", null).use { cursor ->
                    check(cursor.moveToFirst()) { "SQLCipher export did not return a result" }
                }
                legacy.execSQL("DETACH DATABASE encrypted")
                legacy.close(); legacy = null
                check(oldFile.renameTo(backup)) { "পুরোনো database backup করা যায়নি" }
                if (!encryptedTemp.renameTo(oldFile)) {
                    backup.renameTo(oldFile)
                    throw IllegalStateException("Encrypted database স্থাপন করা যায়নি")
                }
                check(marker.edit().putBoolean("sqlcipher_migration_complete", true).commit())
                backup.delete()
                context.getDatabasePath("baki_notes.db-wal").delete()
                context.getDatabasePath("baki_notes.db-shm").delete()
            } catch (error: Exception) {
                encryptedTemp.delete()
                if (backup.exists()) {
                    oldFile.delete()
                    backup.renameTo(oldFile)
                }
                throw IllegalStateException("পুরোনো database নিরাপদভাবে encrypt করা যায়নি; মূল ফাইল অক্ষত রাখা হয়েছে। ${error.message}", error)
            } finally { runCatching { legacy?.close() } }
        }

        fun get(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: run {
                val app = context.applicationContext
                SQLCipherDatabase.loadLibs(app)
                val passphrase = DatabaseKeyManager.getPassphrase(app)
                migratePlaintextDatabaseIfNeeded(app, passphrase)
                val factory = SupportFactory(passphrase, null, true)
                Room.databaseBuilder(app, AppDatabase::class.java, "baki_notes.db")
                    .openHelperFactory(factory)
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build().also { INSTANCE = it }
            }
        }
    }
}
