package com.ggervzsss.gasta.app

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.datastore.preferences.core.edit
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.viewModelScope
import com.ggervzsss.gasta.app.recovery.Automatic
import com.ggervzsss.gasta.app.recovery.RecoveryModel
import com.ggervzsss.gasta.ledger.Purchase
import com.ggervzsss.gasta.ledger.Entry
import com.ggervzsss.gasta.ledger.Start
import com.ggervzsss.gasta.ledger.newId
import com.ggervzsss.gasta.storage.RoomLedger
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import java.time.Clock
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withTimeout
import com.ggervzsss.gasta.app.recovery.Delivery
import com.ggervzsss.gasta.app.recovery.readBackup
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Use a disposable Gasta test installation and grant the single empty Documents/GastaFixture directory in the picker. */
@RunWith(AndroidJUnit4::class)
class FolderAccessTest {
    companion object {
        @JvmStatic @BeforeClass fun onlyOnFixture() = requireFixtureDevice()
    }
    @get:Rule val ui = createComposeRule()

    @Test fun v13v20DeliveryAfterPermissionLossKeepsLastGoodFile() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as GastaApplication
        assertEquals(expectedTestTarget(),app.packageName)
        val resolver = app.contentResolver
        val target = "primary:Documents/GastaFixture"
        val provider = "com.android.externalstorage.documents"
        val done = CountDownLatch(1)
        var granted: Uri? = null
        val expected = DocumentsContract.buildTreeDocumentUri(provider,target)
        assertFalse(resolver.persistedUriPermissions.any { it.uri == expected })
        assertNull(runBlocking { app.preferences.data.first()[Automatic.folder] })
        ui.setContent {
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
                granted = it
                done.countDown()
            }
            LaunchedEffect(Unit) { picker.launch(DocumentsContract.buildDocumentUri(provider,target)) }
        }
        assertTrue("Select the test folder on the test device",done.await(180,TimeUnit.SECONDS))
        assertEquals(expected,granted)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(expected,target)
        val id = DocumentsContract.Document.COLUMN_DOCUMENT_ID
        fun files() = checkNotNull(resolver.query(children,arrayOf(id),null,null,null)).use {
            buildList { while (it.moveToNext()) add(DocumentsContract.buildDocumentUriUsingTree(expected,it.getString(0))) }
        }
        assertTrue(files().isEmpty())
        runBlocking {
            val before = app.ledger.get().home()
            try {
                Automatic.select(app, expected, daily = true)
                assertEquals(Delivery.Success,Automatic.attempt(app,0))
                val file = files().single()
                val bytes = app.readBackup(file)
                val verified = checkNotNull(app.preferences.data.first()[Automatic.lastVerified])
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                resolver.releasePersistableUriPermission(expected,flags)
                assertFalse(resolver.persistedUriPermissions.any { it.uri == expected })
                assertEquals(Delivery.Retry,Automatic.attempt(app,0))
                assertEquals(Delivery.Failed,Automatic.attempt(app,1))
                val failed = app.preferences.data.first()
                assertEquals(verified,failed[Automatic.lastVerified])
                assertTrue(checkNotNull(failed[Automatic.failure]).contains("access lost"))
                assertTrue(checkNotNull(failed[Automatic.lastAttempt]) >= verified)
                // Relinquishing the persisted grant leaves the picker's temporary grant intact.
                resolver.takePersistableUriPermission(expected,flags)
                assertEquals(listOf(file),files())
                assertArrayEquals(bytes,app.readBackup(file))
                val preview = app.backups.get().preview(bytes)
                assertEquals(before.position,preview.position)
                assertEquals(before.cursor.revision.toInt(),preview.recordCount)
                assertEquals(Delivery.Success,Automatic.attempt(app,0))
                assertEquals(2,files().size)
                assertNull(app.preferences.data.first()[Automatic.failure])
                assertEquals(before,app.ledger.get().home())
            } finally {
                Automatic.disable(app)
            }
            assertEquals(Delivery.Disabled,Automatic.attempt(app,0))
            assertTrue(resolver.persistedUriPermissions.any { it.uri == expected })
            assertEquals(expected.toString(), app.preferences.data.first()[Automatic.folder])
            assertFalse(Automatic.enabled(app.preferences.data.first()))
            assertNotNull(app.preferences.data.first()[Automatic.lastVerified])
            Automatic.select(app, expected, daily = true)
            assertTrue(Automatic.enabled(app.preferences.data.first()))
            Automatic.disable(app)
            val db = "test-folder-" + newId() + ".db"
            val clock = Clock.systemUTC()
            try {
                RoomLedger.open(app, clock, db).use { store ->
                    val recovery = RecoveryModel(app, LedgerBackups(store, clock))
                    suspend fun verified() {
                        val result = withTimeout(30_000) { recovery.state.first { !it.busy } }
                        assertFalse(result.result, result.failed)
                    }
                    try {
                        val start = Entry(Start(30000), clock.millis(), "Asia/Manila")
                        val purchase = Entry(Purchase(6500), clock.millis(), "Asia/Manila")
                        store.save(store.home().command(add = listOf(start, purchase)))
                        val funded = store.home()
                        val previous = files()
                        recovery.export(expected, false)
                        verified()
                        val saved = (files() - previous.toSet()).single()
                        recovery.reset(funded.cursor)
                        verified()
                        assertEquals(0L, store.home().cursor.revision)
                        recovery.preview(saved)
                        verified()
                        recovery.restore(requireNotNull(recovery.state.value.preview))
                        verified()
                        assertEquals(funded.position, store.home().position)
                        assertEquals(4, files().size)
                    } finally {
                        recovery.viewModelScope.cancel()
                    }
                }
            } finally {
                app.deleteDatabase(db)
            }
            app.preferences.edit { it.remove(Automatic.folder); it.remove(Automatic.portable) }
            resolver.releasePersistableUriPermission(expected,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
    }
}
