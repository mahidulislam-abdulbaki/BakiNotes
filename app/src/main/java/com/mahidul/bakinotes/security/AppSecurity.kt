package com.mahidul.bakinotes.security

import android.content.Context
import android.util.Base64
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator

/** Password gate and AES-256-GCM encrypted private vault. Passwords are never persisted. */
class AppSecurity(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("baki_security", Context.MODE_PRIVATE)
    private val vaultFile = File(appContext.filesDir, "private_vault.enc")
    private var sessionKey: ByteArray? = null
    private val gson = Gson()

    fun isPasswordSet(): Boolean = prefs.contains(KEY_SALT) && prefs.contains(KEY_VERIFIER)

    @Synchronized fun setInitialPassword(password: CharArray) {
        require(password.size >= 8) { "পাসওয়ার্ড কমপক্ষে ৮ অক্ষরের হতে হবে" }
        check(!isPasswordSet()) { "পাসওয়ার্ড আগে থেকেই সেট করা আছে" }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val key = derive(password, salt)
        val verifier = digest(key + VERIFIER_CONTEXT)
        check(prefs.edit().putString(KEY_SALT, b64(salt)).putString(KEY_VERIFIER, b64(verifier)).commit())
        sessionKey = key
        if (!vaultFile.exists()) writeVault(emptyList(), key)
    }

    @Synchronized fun unlock(password: CharArray): Boolean {
        val now = System.currentTimeMillis()
        val blockedUntil = prefs.getLong(LOCKOUT_UNTIL, 0L)
        if (now < blockedUntil) { password.fill('\u0000'); return false }
        val salt = prefs.getString(KEY_SALT, null)?.let(::unb64) ?: run { password.fill('\u0000'); return false }
        val expected = prefs.getString(KEY_VERIFIER, null)?.let(::unb64) ?: run { password.fill('\u0000'); return false }
        val candidate = derive(password, salt)
        val valid = MessageDigest.isEqual(expected, digest(candidate + VERIFIER_CONTEXT))
        if (valid) {
            sessionKey = candidate
            prefs.edit().remove(FAILED_ATTEMPTS).remove(LOCKOUT_UNTIL).apply()
        } else {
            candidate.fill(0)
            val failures = prefs.getInt(FAILED_ATTEMPTS, 0) + 1
            val delay = if (failures < 5) 0L else (30_000L * (1L shl (failures - 5).coerceAtMost(5))).coerceAtMost(15 * 60_000L)
            prefs.edit().putInt(FAILED_ATTEMPTS, failures).putLong(LOCKOUT_UNTIL, now + delay).apply()
        }
        return valid
    }

    @Synchronized fun lock() { sessionKey?.fill(0); sessionKey = null }

    /** ভুল পাসওয়ার্ডের কারণে অপেক্ষার বাকি সময় (মিলিসেকেন্ড); ০ মানে অপেক্ষা নেই। */
    fun lockoutRemainingMs(): Long = maxOf(0L, prefs.getLong(LOCKOUT_UNTIL, 0L) - System.currentTimeMillis())

    /** Encrypts a backup with the unlocked vault key; legacy plaintext JSON remains importable. */
    @Synchronized fun encryptBackup(json: String): ByteArray {
        val key = sessionKey ?: throw IllegalStateException("Encrypted backup করতে আগে অ্যাপ আনলক করুন")
        return BACKUP_MAGIC + encrypt(json.toByteArray(Charsets.UTF_8), key)
    }

    @Synchronized fun decryptBackup(data: ByteArray): String {
        val key = sessionKey ?: throw IllegalStateException("Backup restore করতে আগে অ্যাপ আনলক করুন")
        if (data.size >= BACKUP_MAGIC.size && data.copyOfRange(0, BACKUP_MAGIC.size).contentEquals(BACKUP_MAGIC)) {
            val plain = decrypt(data.copyOfRange(BACKUP_MAGIC.size, data.size), key)
            return try { String(plain, Charsets.UTF_8) } finally { plain.fill(0) }
        }
        // Backward compatibility for older, unencrypted JSON exports.
        return String(data, Charsets.UTF_8)
    }



    @Synchronized fun readVault(): List<VaultEntry> {
        val key = sessionKey ?: throw IllegalStateException("ভল্ট খুলতে আগে অ্যাপ আনলক করুন")
        if (!vaultFile.exists()) return emptyList()
        val plain = decrypt(vaultFile.readBytes(), key)
        return try {
            val type = object : TypeToken<List<VaultEntry>>() {}.type
            gson.fromJson<List<VaultEntry>>(String(plain, Charsets.UTF_8), type) ?: emptyList()
        } finally { plain.fill(0) }
    }

    /** Backup থেকে ভল্টের নতুন এন্ট্রি যোগ করে; একই id থাকলে ডিভাইসের এন্ট্রিই থাকে। */
    @Synchronized fun mergeVault(incoming: List<VaultEntry>): Int {
        val current = readVault()
        val known = current.mapTo(HashSet()) { it.id }
        val fresh = incoming.filter { it.id.isNotBlank() && known.add(it.id) }
        if (fresh.isNotEmpty()) writeVault(current + fresh)
        return fresh.size
    }

    @Synchronized fun writeVault(entries: List<VaultEntry>) {
        val key = sessionKey ?: throw IllegalStateException("ভল্ট খুলতে আগে অ্যাপ আনলক করুন")
        writeVault(entries, key)
    }

    private fun writeVault(entries: List<VaultEntry>, key: ByteArray) {
        val plain = gson.toJson(entries).toByteArray(Charsets.UTF_8)
        try { replaceVaultFile(encrypt(plain, key)) } finally { plain.fill(0) }
    }

    /** ভল্ট ফাইল atomically বদলায়: temp লেখা, পুরোনোটা backup, নতুনটা জায়গায় বসানো। */
    private fun replaceVaultFile(encrypted: ByteArray) {
        val temp = File(appContext.filesDir, "private_vault.tmp")
        val backup = File(appContext.filesDir, "private_vault.bak")
        temp.writeBytes(encrypted)
        if (backup.exists()) backup.delete()
        if (vaultFile.exists() && !vaultFile.renameTo(backup)) throw IllegalStateException("পুরোনো ভল্ট নিরাপদে ব্যাকআপ করা যায়নি")
        if (!temp.renameTo(vaultFile)) {
            if (backup.exists()) backup.renameTo(vaultFile)
            throw IllegalStateException("ভল্ট সংরক্ষণ করা যায়নি")
        }
        backup.delete()
    }

    /** পুরোনো key দিয়ে ভল্ট খুলে নতুন key দিয়ে লেখে। */
    private fun rekeyVault(fromKey: ByteArray, toKey: ByteArray) {
        if (!vaultFile.exists()) return
        val plain = decrypt(vaultFile.readBytes(), fromKey)
        try { replaceVaultFile(encrypt(plain, toKey)) } finally { plain.fill(0) }
    }

    @Synchronized fun biometricEnrollmentCipher(): Cipher {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(BIOMETRIC_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true).setUserAuthenticationValidityDurationSeconds(-1)
            .setInvalidatedByBiometricEnrollment(true).build())
        val key = generator.generateKey()
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
    }

    @Synchronized fun finishBiometricEnrollment(cipher: Cipher) {
        val key = sessionKey ?: throw IllegalStateException("আগে পাসওয়ার্ড দিয়ে আনলক করুন")
        val encrypted = cipher.doFinal(key)
        prefs.edit().putString(BIO_IV, b64(cipher.iv)).putString(BIO_ENVELOPE, b64(encrypted)).commit()
    }

    @Synchronized fun biometricDecryptCipher(): Cipher? {
        val iv = prefs.getString(BIO_IV, null)?.let(::unb64) ?: return null
        if (prefs.getString(BIO_ENVELOPE, null) == null) return null
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val key = store.getKey(BIOMETRIC_ALIAS, null) as? javax.crypto.SecretKey ?: return null
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv)) }
    }

    @Synchronized fun finishBiometricUnlock(cipher: Cipher): Boolean {
        val envelope = prefs.getString(BIO_ENVELOPE, null)?.let(::unb64) ?: return false
        return try { sessionKey = cipher.doFinal(envelope); true } catch (_: Exception) { false }
    }

    fun isBiometricEnabled(): Boolean = prefs.contains(BIO_IV) && prefs.contains(BIO_ENVELOPE)

    @Synchronized fun disableBiometric() {
        prefs.edit().remove(BIO_IV).remove(BIO_ENVELOPE).apply()
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(BIOMETRIC_ALIAS) }
    }

    /** Changes the gate password without changing the vault encryption key. */
    @Synchronized fun changePassword(currentPassword: CharArray, newPassword: CharArray) {
        require(newPassword.size >= 8) { "নতুন পাসওয়ার্ড কমপক্ষে ৮ অক্ষরের হতে হবে" }
        check(unlock(currentPassword)) { "বর্তমান পাসওয়ার্ড সঠিক নয়" }
        val oldKey = sessionKey ?: throw IllegalStateException("সেশন কী পাওয়া যায়নি")
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val newKey = derive(newPassword, salt)
        try {
            // Vault নতুন key-তে লেখা হয়, তারপর verifier commit হয়। commit ব্যর্থ হলে vault আগের key-তে ফেরানো হয়।
            rekeyVault(oldKey, newKey)
            val committed = prefs.edit().putString(KEY_SALT, b64(salt))
                .putString(KEY_VERIFIER, b64(digest(newKey + VERIFIER_CONTEXT))).commit()
            if (!committed) {
                rekeyVault(newKey, oldKey)
                throw IllegalStateException("নতুন পাসওয়ার্ড সংরক্ষণ করা যায়নি")
            }
        } catch (error: Throwable) {
            newKey.fill(0)
            throw error
        } finally {
            oldKey.fill(0)
        }
        sessionKey = newKey
        refreshBiometricEnvelope(newKey)
    }

    /** Creates a one-time recovery code and stores only a salted encrypted key envelope. */
    @Synchronized fun createRecoveryCode(): String {
        val key = sessionKey ?: throw IllegalStateException("আগে পাসওয়ার্ড দিয়ে আনলক করুন")
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        val raw = (1..20).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
        val code = raw.chunked(5).joinToString("-")
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val recoveryKey = deriveRecovery(raw.toCharArray(), salt)
        val encrypted = encrypt(key, recoveryKey)
        prefs.edit().putString(RECOVERY_SALT, b64(salt)).putString(RECOVERY_ENVELOPE, b64(encrypted)).apply()
        recoveryKey.fill(0)
        return code
    }

    /** Resets a forgotten password only when the user has the recovery code. */
    @Synchronized fun resetPasswordWithRecovery(recoveryCode: CharArray, newPassword: CharArray) {
        require(newPassword.size >= 8) { "নতুন পাসওয়ার্ড কমপক্ষে ৮ অক্ষরের হতে হবে" }
        val salt = prefs.getString(RECOVERY_SALT, null)?.let(::unb64)
            ?: throw IllegalStateException("Recovery code সেট করা নেই")
        val envelope = prefs.getString(RECOVERY_ENVELOPE, null)?.let(::unb64)
            ?: throw IllegalStateException("Recovery তথ্য পাওয়া যায়নি")
        val normalized = String(recoveryCode).filter { it.isLetterOrDigit() }.uppercase()
        val recoveryKey = deriveRecovery(normalized.toCharArray(), salt)
        val oldKey = try { decrypt(envelope, recoveryKey) } catch (_: Exception) {
            recoveryKey.fill(0); throw IllegalArgumentException("Recovery code সঠিক নয়")
        }
        recoveryKey.fill(0)
        val newSalt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val newKey = derive(newPassword, newSalt)
        try {
            rekeyVault(oldKey, newKey)
            val committed = prefs.edit().putString(KEY_SALT, b64(newSalt))
                .putString(KEY_VERIFIER, b64(digest(newKey + VERIFIER_CONTEXT))).commit()
            if (!committed) {
                rekeyVault(newKey, oldKey)
                throw IllegalStateException("Recovery reset সংরক্ষণ করা যায়নি")
            }
        } catch (error: Throwable) {
            newKey.fill(0)
            throw error
        } finally {
            oldKey.fill(0)
        }
        sessionKey = newKey
        refreshBiometricEnvelope(newKey)
    }

    private fun deriveRecovery(code: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(code, salt, 300_000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword(); code.fill('\u0000') }
    }

    private fun refreshBiometricEnvelope(key: ByteArray) {
        // A previously enrolled biometric envelope is invalidated after password change/reset.
        prefs.edit().remove(BIO_IV).remove(BIO_ENVELOPE)
            .remove(RECOVERY_SALT).remove(RECOVERY_ENVELOPE).apply()
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(BIOMETRIC_ALIAS) }
    }

    private fun derive(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword(); password.fill('\u0000') }
    }
    private fun encrypt(plain: ByteArray, key: ByteArray): ByteArray {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        return iv + cipher.doFinal(plain)
    }
    private fun decrypt(data: ByteArray, key: ByteArray): ByteArray {
        require(data.size >= 28) { "ভল্ট ফাইল ক্ষতিগ্রস্ত" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, data.copyOfRange(0, 12)))
        return cipher.doFinal(data.copyOfRange(12, data.size))
    }
    private fun digest(value: ByteArray) = MessageDigest.getInstance("SHA-256").digest(value)
    private fun b64(value: ByteArray) = Base64.encodeToString(value, Base64.NO_WRAP)
    private fun unb64(value: String) = Base64.decode(value, Base64.NO_WRAP)

    companion object {
        private const val KEY_SALT = "password_salt"
        private const val KEY_VERIFIER = "password_verifier"
        private const val FAILED_ATTEMPTS = "failed_password_attempts"
        private const val LOCKOUT_UNTIL = "password_lockout_until"
        private const val RECOVERY_SALT = "recovery_salt"
        private const val RECOVERY_ENVELOPE = "recovery_envelope"
        private const val BIO_IV = "biometric_iv"
        private const val BIO_ENVELOPE = "biometric_envelope"
        internal const val BIOMETRIC_ALIAS = "baki_notes_biometric_unlock_v1"
        private val BACKUP_MAGIC = "BAKIENC1".toByteArray(Charsets.US_ASCII)
        private const val ITERATIONS = 210_000
        private val VERIFIER_CONTEXT = "BakiNotes-password-check-v1".toByteArray(Charsets.UTF_8)
    }
}

data class VaultEntry(val id: String, val title: String, val body: String, val createdAt: Long)
