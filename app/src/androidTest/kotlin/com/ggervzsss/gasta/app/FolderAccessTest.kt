package com.ggervzsss.gasta.app

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.recovery.Automatic
import com.ggervzsss.gasta.app.recovery.Delivery
import com.ggervzsss.gasta.app.recovery.readBackup
import com.ggervzsss.gasta.ledger.newId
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
        val secret = newId().toCharArray()
        runBlocking {
            val before = app.ledger.get().home()
            try {
                Automatic.enable(app,expected,secret)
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
                val preview = app.backups.get().preview(bytes,secret)
                assertEquals(before.position,preview.position)
                assertEquals(before.cursor.revision.toInt(),preview.recordCount)
                assertEquals(Delivery.Success,Automatic.attempt(app,0))
                assertEquals(2,files().size)
                assertNull(app.preferences.data.first()[Automatic.failure])
                assertEquals(before,app.ledger.get().home())
            } finally {
                secret.fill(0.toChar())
                Automatic.disable(app)
            }
            assertEquals(Delivery.Disabled,Automatic.attempt(app,0))
            assertFalse(resolver.persistedUriPermissions.any { it.uri == expected })
        }
    }
}
