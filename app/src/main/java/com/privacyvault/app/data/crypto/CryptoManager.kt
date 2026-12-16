package com.privacyvault.app.data.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.MasterKey
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * All at-rest encryption lives here.
 *  - Files: AndroidX EncryptedFile (AES-256-GCM, HKDF streaming, 4 KB segments).
 *  - Text metadata (names, notes, phone numbers): AES-256-GCM with a non-exportable Android Keystore key.
 */
class CryptoManager(private val context: Context) {

    private val masterKey: MasterKey by lazy {
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
    }

    private val vaultDir = File(context.filesDir, "vault").apply { mkdirs() }
    private val thumbDir = File(context.filesDir, "thumbs").apply { mkdirs() }
    private val intruderDir = File(context.filesDir, "intruders").apply { mkdirs() }
    val tempDir = File(context.cacheDir, "tmp").apply { mkdirs() }

    fun newId(): String = UUID.randomUUID().toString()
    fun vaultFile(id: String) = File(vaultDir, "$id.bin")
    fun thumbFile(id: String) = File(thumbDir, "$id.bin")
    fun intruderFile(id: String) = File(intruderDir, "$id.bin")

    private fun encFile(file: File): EncryptedFile =
        EncryptedFile.Builder(
            context, file, masterKey, EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
        ).build()

    fun encryptStream(input: InputStream, target: File): Long {
        if (target.exists()) target.delete()
        var total = 0L
        encFile(target).openFileOutput().use { out ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                total += n
            }
        }
        return total
    }

    fun encryptBytes(bytes: ByteArray, target: File) {
        encryptStream(ByteArrayInputStream(bytes), target)
    }

    fun decryptBytes(source: File): ByteArray = encFile(source).openFileInput().use { it.readBytes() }

    fun decryptTo(source: File, out: OutputStream) {
        encFile(source).openFileInput().use { it.copyTo(out) }
    }

    /** Decrypts to an app-private temp file (used only for video playback). Wiped on lock / app start. */
    fun decryptToTemp(source: File, extension: String): File {
        tempDir.mkdirs()
        val tmp = File(tempDir, UUID.randomUUID().toString() + extension)
        tmp.outputStream().use { decryptTo(source, it) }
        return tmp
    }

    fun wipeTemp() {
        tempDir.listFiles()?.forEach { it.delete() }
    }

    // ---- text ----
    private val textKey: SecretKey by lazy {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey) ?: run {
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            gen.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            gen.generateKey()
        }
    }

    fun encryptText(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, textKey)
        val iv = cipher.iv
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv + ct, Base64.NO_WRAP)
    }

    fun decryptText(enc: String): String = try {
        val all = Base64.decode(enc, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, textKey, GCMParameterSpec(128, all, 0, 12))
        String(cipher.doFinal(all, 12, all.size - 12), Charsets.UTF_8)
    } catch (e: Exception) {
        ""
    }

    companion object {
        // DO NOT RENAME: this Keystore alias decrypts every note / name / contact / link. Changing it makes old data unreadable.
        private const val KEY_ALIAS = "privacy_vault_text_key"
    }
}
