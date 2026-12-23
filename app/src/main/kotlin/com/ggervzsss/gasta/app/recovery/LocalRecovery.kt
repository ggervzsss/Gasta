package com.ggervzsss.gasta.app.recovery

import android.content.Context
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import com.ggervzsss.gasta.app.preferences
import com.ggervzsss.gasta.ledger.newId
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.first

/** Device-only secret for rollback files. Independent of daily backup and its old key.
 * Always read the persisted secret back before allowing a destructive operation. */
internal object LocalRecovery {
    private const val alias = "gasta-local-rollback"
    private val wrapped = byteArrayPreferencesKey("rollback-secret")
    private val nonce = byteArrayPreferencesKey("rollback-nonce")

    suspend fun secret(context: Context, create: Boolean): CharArray {
        if (create) context.preferences.edit { prefs ->
            if (prefs[wrapped] == null) {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, deviceKey(alias, true))
                val raw = (newId() + newId()).toByteArray(Charsets.US_ASCII)
                try {
                    prefs[wrapped] = cipher.doFinal(raw)
                    prefs[nonce] = cipher.iv
                } finally { raw.fill(0) }
            }
        }
        val prefs = context.preferences.data.first()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deviceKey(alias, false), GCMParameterSpec(128, requireNotNull(prefs[nonce])))
        val raw = cipher.doFinal(requireNotNull(prefs[wrapped]))
        return try { CharArray(raw.size) { raw[it].toInt().toChar() } } finally { raw.fill(0) }
    }
}
