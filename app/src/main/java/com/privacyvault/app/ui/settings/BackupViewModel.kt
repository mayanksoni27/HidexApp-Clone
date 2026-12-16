package com.privacyvault.app.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import com.privacyvault.app.di.AppContainer
import com.privacyvault.app.logic.NotABackupException
import com.privacyvault.app.logic.TruncatedBackupException
import com.privacyvault.app.logic.WrongPasswordException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BackupViewModel(private val c: AppContainer) : ViewModel() {
    val busy = MutableStateFlow(false)
    val progress = MutableStateFlow(0f)
    val message = MutableStateFlow<String?>(null)
    val lastBackup: StateFlow<Long> = c.prefs.lastBackup

    fun suggestedName(): String =
        "PrivacyVault_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date()) + ".pvbackup"

    fun create(target: Uri, password: String) {
        if (busy.value) return
        busy.value = true
        progress.value = 0f
        c.appScope.launch {
            try {
                val n = c.backup.create(target, password.toCharArray()) { progress.value = it }
                c.prefs.setLastBackup(System.currentTimeMillis())
                message.value = "Backup saved ✓  ($n file${if (n == 1) "" else "s"}, plus notes, contacts and links)"
            } catch (e: Exception) {
                message.value = "Backup failed: ${e.message ?: "unknown error"}"
            } finally {
                busy.value = false
            }
        }
    }

    fun restore(source: Uri, password: String) {
        if (busy.value) return
        busy.value = true
        progress.value = 0f
        c.appScope.launch {
            try {
                val r = c.backup.restore(source, password.toCharArray()) { progress.value = it }
                message.value = buildString {
                    append("Restored ${r.files} file(s), ${r.notes} note(s), ${r.contacts} contact(s), ${r.links} link(s).")
                    if (r.skipped > 0) append(" ${r.skipped} were already in the vault.")
                    if (r.missing > 0) append(" Warning: ${r.missing} file(s) were missing from the backup.")
                }
            } catch (e: WrongPasswordException) {
                message.value = "Wrong password, or the backup file is damaged."
            } catch (e: NotABackupException) {
                message.value = "That file is not a Hidex backup."
            } catch (e: TruncatedBackupException) {
                message.value = "That backup file is incomplete (the upload or download was cut short)."
            } catch (e: Exception) {
                message.value = "Restore failed: ${e.message ?: "unknown error"}"
            } finally {
                busy.value = false
            }
        }
    }

    fun clearMessage() {
        message.value = null
    }
}
