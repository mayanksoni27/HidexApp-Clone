package com.privacyvault.app.data.crypto

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** PINs and settings, stored in EncryptedSharedPreferences. PINs are salted PBKDF2 hashes, never plain text. */
class SecurePrefs(context: Context) {

    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "pv_secure_prefs", // DO NOT RENAME: holds the PIN and settings; a new name would reset them
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    private val _setupDone = MutableStateFlow(prefs.getBoolean(K_SETUP, false))
    val setupDone: StateFlow<Boolean> = _setupDone.asStateFlow()

    private val _biometric = MutableStateFlow(prefs.getBoolean(K_BIO, false))
    val biometric: StateFlow<Boolean> = _biometric.asStateFlow()

    private val _disguise = MutableStateFlow(prefs.getBoolean(K_DISGUISE, false))
    val disguise: StateFlow<Boolean> = _disguise.asStateFlow()

    private val _intruder = MutableStateFlow(prefs.getBoolean(K_INTRUDER, false))
    val intruder: StateFlow<Boolean> = _intruder.asStateFlow()

    private val _shake = MutableStateFlow(prefs.getBoolean(K_SHAKE, false))
    val shake: StateFlow<Boolean> = _shake.asStateFlow()

    private val _decoyEnabled = MutableStateFlow(prefs.contains("decoy_hash"))
    val decoyEnabled: StateFlow<Boolean> = _decoyEnabled.asStateFlow()

    /** 0 = follow system, 1 = light, 2 = dark */
    private val _themeMode = MutableStateFlow(prefs.getInt(K_THEME, 0))
    val themeMode: StateFlow<Int> = _themeMode.asStateFlow()

    private fun putBool(flow: MutableStateFlow<Boolean>, key: String, v: Boolean) {
        prefs.edit().putBoolean(key, v).apply()
        flow.value = v
    }

    fun setBiometric(v: Boolean) = putBool(_biometric, K_BIO, v)
    fun setDisguise(v: Boolean) = putBool(_disguise, K_DISGUISE, v)
    fun setIntruder(v: Boolean) = putBool(_intruder, K_INTRUDER, v)
    fun setShake(v: Boolean) = putBool(_shake, K_SHAKE, v)
    fun setThemeMode(mode: Int) {
        prefs.edit().putInt(K_THEME, mode).apply()
        _themeMode.value = mode
    }

    // ---- app icon mode: 0 = normal, 1 = calculator, 2 = hidden (open with dialer code) ----
    private val _iconMode = MutableStateFlow(prefs.getInt(K_ICON, if (prefs.getBoolean(K_DISGUISE, false)) 1 else 0))
    val iconMode: StateFlow<Int> = _iconMode.asStateFlow()
    fun setIconMode(m: Int) {
        prefs.edit().putInt(K_ICON, m).apply()
        _iconMode.value = m
    }

    /** 0 = low, 1 = medium, 2 = high */
    private val _shakeSensitivity = MutableStateFlow(prefs.getInt("shake_sens", 1))
    val shakeSensitivity: StateFlow<Int> = _shakeSensitivity.asStateFlow()
    fun setShakeSensitivity(v: Int) {
        prefs.edit().putInt("shake_sens", v).apply()
        _shakeSensitivity.value = v
    }

    /** true = FLAG_SECURE on: blocks screenshots, screen recording and the recent-apps preview. */
    private val _screenshotBlock = MutableStateFlow(prefs.getBoolean("screenshot_block", true))
    val screenshotBlock: StateFlow<Boolean> = _screenshotBlock.asStateFlow()
    fun setScreenshotBlock(v: Boolean) = putBool(_screenshotBlock, "screenshot_block", v)

    private val _lastBackup = MutableStateFlow(prefs.getLong("last_backup", 0L))
    val lastBackup: StateFlow<Long> = _lastBackup.asStateFlow()
    fun setLastBackup(t: Long) {
        prefs.edit().putLong("last_backup", t).apply()
        _lastBackup.value = t
    }

    // ---- view modes (grid / list) ----
    private fun intFlow(key: String, def: Int) = MutableStateFlow(prefs.getInt(key, def))
    private fun putInt(flow: MutableStateFlow<Int>, key: String, v: Int) {
        prefs.edit().putInt(key, v).apply()
        flow.value = v
    }

    private val _mediaView = intFlow("view_media", 1)
    val mediaView: StateFlow<Int> = _mediaView.asStateFlow()
    fun setMediaView(v: Int) = putInt(_mediaView, "view_media", v)

    private val _docsView = intFlow("view_docs", 1)
    val docsView: StateFlow<Int> = _docsView.asStateFlow()
    fun setDocsView(v: Int) = putInt(_docsView, "view_docs", v)

    private val _notesView = intFlow("view_notes", 0)
    val notesView: StateFlow<Int> = _notesView.asStateFlow()
    fun setNotesView(v: Int) = putInt(_notesView, "view_notes", v)

    private val _contactsView = intFlow("view_contacts", 1)
    val contactsView: StateFlow<Int> = _contactsView.asStateFlow()
    fun setContactsView(v: Int) = putInt(_contactsView, "view_contacts", v)

    /** Seconds the vault stays open after the app is minimized (0 = lock immediately). */
    private val _lockDelay = intFlow("lock_delay", 0)
    val lockDelay: StateFlow<Int> = _lockDelay.asStateFlow()
    fun setLockDelay(v: Int) = putInt(_lockDelay, "lock_delay", v)

    // ---- PINs ----
    fun setPin(pin: String) = storeSecret("pin", pin)
    fun verifyPin(pin: String): Boolean = checkSecret("pin", pin)

    fun setDecoyPin(pin: String) {
        storeSecret("decoy", pin)
        _decoyEnabled.value = true
    }

    fun verifyDecoy(pin: String): Boolean = checkSecret("decoy", pin)

    fun clearDecoy() {
        prefs.edit().remove("decoy_hash").remove("decoy_salt").apply()
        _decoyEnabled.value = false
    }

    fun hasDecoy(): Boolean = prefs.contains("decoy_hash")

    // ---- security question ----
    fun setQuestion(question: String, answer: String) {
        prefs.edit().putString("question", question).apply()
        storeSecret("answer", normalize(answer))
    }

    fun question(): String = prefs.getString("question", "") ?: ""
    fun verifyAnswer(answer: String): Boolean = checkSecret("answer", normalize(answer))

    fun markSetupDone() {
        putBool(_setupDone, K_SETUP, true)
    }

    // ---- hashing ----
    private fun normalize(s: String) = s.trim().lowercase()

    private fun hash(secret: String, salt: ByteArray): String {
        val spec = PBEKeySpec(secret.toCharArray(), salt, 20_000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun storeSecret(prefix: String, secret: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString("${prefix}_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("${prefix}_hash", hash(secret, salt))
            .apply()
    }

    private fun checkSecret(prefix: String, secret: String): Boolean {
        val salt = prefs.getString("${prefix}_salt", null) ?: return false
        val stored = prefs.getString("${prefix}_hash", null) ?: return false
        val computed = hash(secret, Base64.decode(salt, Base64.NO_WRAP))
        return MessageDigest.isEqual(stored.toByteArray(), computed.toByteArray())
    }

    companion object {
        private const val K_SETUP = "setup_done"
        private const val K_BIO = "biometric"
        private const val K_DISGUISE = "disguise"
        private const val K_INTRUDER = "intruder"
        private const val K_SHAKE = "shake"
        private const val K_THEME = "theme"
        private const val K_ICON = "icon_mode"
    }
}
