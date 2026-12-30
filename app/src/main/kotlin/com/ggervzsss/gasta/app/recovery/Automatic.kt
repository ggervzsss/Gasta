package com.ggervzsss.gasta.app.recovery

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.preferences.core.*
import androidx.work.*
import com.ggervzsss.gasta.app.GastaApplication
import com.ggervzsss.gasta.app.preferences
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal fun deviceKey(alias: String, create: Boolean): SecretKey {
    val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    val key = ks.getKey(alias, null)
    if (key is SecretKey) return key
    check(create)
    val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        .apply { init(spec) }.generateKey()
}

internal object Automatic {
    val folder = stringPreferencesKey("backup-folder")
    val manualVerified = longPreferencesKey("backup-manual-verified")
    val lastVerified = longPreferencesKey("backup-verified")
    val lastAttempt = longPreferencesKey("backup-attempt")
    val failure = stringPreferencesKey("backup-error")
    private val wrapped = byteArrayPreferencesKey("backup-wrapped")
    private val iv = byteArrayPreferencesKey("backup-iv")
    private const val alias = "automatic-backup"
    private const val workName = "Gasta-automatic"
    private val lock = Mutex()
    private const val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    // Absence of this flag must never opt an existing encrypted schedule into public files.
    val portable = booleanPreferencesKey("daily-portable")

    suspend fun enable(context: Context, tree: Uri) = withContext(Dispatchers.IO) {
        lock.withLock {
            val previous = context.preferences.data.first()[folder]
            context.contentResolver.takePersistableUriPermission(tree, flags)
            try {
                val request = PeriodicWorkRequestBuilder<BackupWorker>(24, TimeUnit.HOURS)
                    .setInitialDelay(24, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                    .build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(workName, ExistingPeriodicWorkPolicy.UPDATE, request).await()
                context.preferences.edit {
                    it[folder] = tree.toString()
                    it[portable] = true
                    it.remove(wrapped)
                    it.remove(iv)
                    it[lastVerified] = System.currentTimeMillis()
                    it[lastAttempt] = System.currentTimeMillis()
                    it.remove(failure)
                }
            } catch (e: Exception) {
                if (previous != tree.toString()) releaseFolder(context,tree.toString())
                throw e
            }
            if (previous != null && previous != tree.toString())
                releaseFolder(context,previous)

        }
    }

    private fun releaseFolder(context: Context, uri: String) {
        try {
            context.contentResolver.releasePersistableUriPermission(uri.toUri(),flags)
        } catch (_: SecurityException) {
            // A grant revoked outside Gasta is already unavailable.
        }
    }

    suspend fun disable(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            WorkManager.getInstance(context).cancelUniqueWork(workName).await()
            val previous = context.preferences.data.first()[folder]
            context.preferences.edit {
                it.remove(portable); it.remove(folder); it.remove(iv); it.remove(wrapped)
                it.remove(lastAttempt); it.remove(lastVerified); it.remove(failure)
            }
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
            previous?.let { releaseFolder(context,it) }
        }
    }

    suspend fun attempt(app: GastaApplication, attempt: Int) = lock.withLock {
        val prefs = app.preferences.data.first()
        val folderUri = prefs[folder]?.toUri() ?: return@withLock Delivery.Disabled
        runBackup(
            attempt = attempt,
            before = { at -> app.preferences.edit { it[lastAttempt] = at } },
            verify = {
                if (app.contentResolver.persistedUriPermissions.none {
                        it.uri == folderUri && it.isReadPermission && it.isWritePermission
                    }) throw SecurityException("Folder access expired.")
                export(app, prefs, folderUri)
            },
            success = { at -> app.preferences.edit { it[lastVerified] = at; it.remove(failure) } },
            failed = { message -> app.preferences.edit { it[failure] = message } },
        )
    }

    private suspend fun export(app: GastaApplication, prefs: Preferences, folderUri: Uri) {
        if (prefs[portable] == true) {
            app.ledger.get().summary()
            app.writeBackup(folderUri, app.backups.get().exportPortable())
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deviceKey(alias, false), GCMParameterSpec(128, requireNotNull(prefs[iv])))
        val bytes = cipher.doFinal(requireNotNull(prefs[wrapped]))
        val chars = try { Charsets.UTF_8.decode(java.nio.ByteBuffer.wrap(bytes)) } finally { bytes.fill(0) }
        val phrase = CharArray(chars.remaining())
        chars.get(phrase)
        chars.clear()
        while (chars.hasRemaining()) chars.put(0.toChar())
        try {
            app.ledger.get().summary()
            val file = app.backups.get().export(phrase)
            app.writeBackup(folderUri, file)
        } finally { phrase.fill(0.toChar()) }
    }
}

class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            when (Automatic.attempt(applicationContext as GastaApplication, runAttemptCount)) {
                Delivery.Success, Delivery.Disabled -> Result.success()
                Delivery.Retry -> Result.retry()
                Delivery.Failed -> Result.failure()
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            if (runAttemptCount == 0) Result.retry() else Result.failure()
        }
    }
}
