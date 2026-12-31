package com.ggervzsss.gasta.app.recovery

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.datastore.preferences.core.*
import androidx.work.*
import com.ggervzsss.gasta.app.GastaApplication
import com.ggervzsss.gasta.app.preferences
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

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

    private val scheduled = booleanPreferencesKey("backup-scheduled")

    // Older installations saved a folder only when periodic work was enabled.
    fun enabled(prefs: Preferences) = prefs[folder] != null && prefs[scheduled] != false

    suspend fun select(context: Context, tree: Uri, daily: Boolean) = withContext(Dispatchers.IO) {
        lock.withLock {
            val prior = context.preferences.data.first()
            val previous = prior[folder]
            check(previous == null || prior[portable] == true) { "Disable encrypted backup first." }
            context.contentResolver.takePersistableUriPermission(tree, flags)
            try {
                if (daily && !enabled(prior)) {
                    val request = PeriodicWorkRequestBuilder<BackupWorker>(24, TimeUnit.HOURS)
                        .setInitialDelay(24, TimeUnit.HOURS)
                        .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                        .build()
                    WorkManager.getInstance(context)
                        .enqueueUniquePeriodicWork(workName, ExistingPeriodicWorkPolicy.UPDATE, request).await()
                }
                context.preferences.edit {
                    it[folder] = tree.toString()
                    it[portable] = true
                    it[scheduled] = daily
                    it.remove(failure)
                }
            } catch (e: Exception) {
                if (previous != tree.toString()) releaseFolder(context, tree.toString())
                throw e
            }
            if (previous != null && previous != tree.toString()) releaseFolder(context, previous)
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
            val previous = context.preferences.data.first()
            val legacy = previous[portable] != true
            context.preferences.edit {
                it[scheduled] = false
                it.remove(failure)
                if (legacy) {
                    it.remove(folder)
                    it.remove(iv)
                    it.remove(wrapped)
                }
            }
            if (legacy) {
                previous[folder]?.let { releaseFolder(context, it) }
                KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
            }
        }
    }

    suspend fun attempt(app: GastaApplication, attempt: Int) = lock.withLock {
        val prefs = app.preferences.data.first()
        if (!enabled(prefs)) return@withLock Delivery.Disabled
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
        // Only legacy schedules use a device key. Never replace a missing key.
        val key = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(alias, null)
        check(key is SecretKey)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, requireNotNull(prefs[iv])))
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
