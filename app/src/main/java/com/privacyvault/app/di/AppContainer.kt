package com.privacyvault.app.di

import android.content.Context
import androidx.room.Room
import com.privacyvault.app.data.crypto.CryptoManager
import com.privacyvault.app.data.crypto.SecurePrefs
import com.privacyvault.app.data.backup.BackupManager
import com.privacyvault.app.data.db.MIGRATION_1_2
import com.privacyvault.app.data.db.MIGRATION_2_3
import com.privacyvault.app.data.db.MIGRATION_3_4
import com.privacyvault.app.data.db.VaultDatabase
import com.privacyvault.app.data.repo.VaultRepository
import com.privacyvault.app.security.IntruderCapture
import com.privacyvault.app.security.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Tiny hand-written dependency container (keeps the build simple: no Hilt/Dagger annotation processing). */
class AppContainer(val context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val prefs = SecurePrefs(context)
    val crypto = CryptoManager(context)
    val db: VaultDatabase = Room.databaseBuilder(context, VaultDatabase::class.java, "vault.db")
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
        .build()
    val repo = VaultRepository(context, db, crypto)
    val backup = BackupManager(context, db, crypto)
    val session = SessionManager(crypto).also {
        it.onLock = { repo.clearCaches() }
        it.delayProvider = { prefs.lockDelay.value }
    }
    val intruder = IntruderCapture(this)
    val factory = VMFactory(this)
}
