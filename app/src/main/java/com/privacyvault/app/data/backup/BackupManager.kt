package com.privacyvault.app.data.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.privacyvault.app.data.crypto.CryptoManager
import com.privacyvault.app.data.db.ContactEntity
import com.privacyvault.app.data.db.LinkEntity
import com.privacyvault.app.data.db.NoteEntity
import com.privacyvault.app.data.db.VaultDatabase
import com.privacyvault.app.data.db.VaultFileEntity
import com.privacyvault.app.logic.DecryptingInputStream
import com.privacyvault.app.logic.EncryptingOutputStream
import com.privacyvault.app.logic.NotABackupException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Encrypted, portable backups (.pvbackup) of the REAL vault (the decoy vault is never included).
 * Everything is decrypted from this phone's keys and re-encrypted with a key derived from the user's backup password,
 * so the file can be restored on any phone. Save it anywhere through the system file picker, including Google Drive.
 */
class BackupManager(
    private val context: Context,
    private val db: VaultDatabase,
    private val crypto: CryptoManager
) {
    data class RestoreResult(val files: Int, val notes: Int, val contacts: Int, val links: Int, val skipped: Int, val missing: Int)

    /** Returns the number of files that were backed up. Deletes the target file again if anything fails. */
    suspend fun create(target: Uri, password: CharArray, onProgress: (Float) -> Unit): Int = withContext(Dispatchers.IO) {
        val files = db.fileDao().getAll(0).filter { crypto.vaultFile(it.id).exists() }
        val notes = db.noteDao().getAll(0)
        val contacts = db.contactDao().getAll(0)
        val links = db.linkDao().getAll(0)

        val manifest = JSONObject().apply {
            put("format", 1)
            put("createdAt", System.currentTimeMillis())
            put("fileCount", files.size)
            put("files", JSONArray().also { arr ->
                files.forEach {
                    arr.put(JSONObject().apply {
                        put("id", it.id)
                        put("name", crypto.decryptText(it.nameEnc))
                        put("mime", it.mime)
                        put("size", it.size)
                        put("isVideo", it.isVideo)
                        put("hasThumb", it.hasThumb && crypto.thumbFile(it.id).exists())
                        put("addedAt", it.addedAt)
                        put("category", it.category)
                        put("favorite", it.favorite)
                    })
                }
            })
            put("notes", JSONArray().also { arr ->
                notes.forEach {
                    arr.put(JSONObject().apply {
                        put("title", crypto.decryptText(it.titleEnc))
                        put("body", crypto.decryptText(it.bodyEnc))
                        put("color", it.color)
                        put("createdAt", it.createdAt)
                        put("updatedAt", it.updatedAt)
                        put("pinned", it.pinned)
                        put("archived", it.archived)
                        put("position", it.position)
                    })
                }
            })
            put("contacts", JSONArray().also { arr ->
                contacts.forEach {
                    arr.put(JSONObject().apply {
                        put("name", crypto.decryptText(it.nameEnc))
                        put("phone", crypto.decryptText(it.phoneEnc))
                        put("email", crypto.decryptText(it.emailEnc))
                        put("favorite", it.favorite)
                        put("createdAt", it.createdAt)
                    })
                }
            })
            put("links", JSONArray().also { arr ->
                links.forEach {
                    arr.put(JSONObject().apply {
                        put("type", it.type)
                        put("title", crypto.decryptText(it.titleEnc))
                        put("value", crypto.decryptText(it.valueEnc))
                        put("note", crypto.decryptText(it.noteEnc))
                        put("createdAt", it.createdAt)
                    })
                }
            })
        }

        val total = files.sumOf { it.size }.coerceAtLeast(1L)
        var done = 0L
        try {
            val raw = context.contentResolver.openOutputStream(target, "w")
                ?: throw IOException("Cannot write to the chosen location")
            ZipOutputStream(EncryptingOutputStream(raw, password)).use { zip ->
                zip.setLevel(0) // photos/videos are already compressed
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                for (f in files) {
                    zip.putNextEntry(ZipEntry("data/${f.id}"))
                    crypto.decryptTo(crypto.vaultFile(f.id), zip)
                    zip.closeEntry()
                    if (f.hasThumb && crypto.thumbFile(f.id).exists()) {
                        zip.putNextEntry(ZipEntry("thumbs/${f.id}"))
                        crypto.decryptTo(crypto.thumbFile(f.id), zip)
                        zip.closeEntry()
                    }
                    done += f.size
                    onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                }
            }
        } catch (e: Throwable) {
            try { DocumentsContract.deleteDocument(context.contentResolver, target) } catch (ignored: Exception) { }
            throw if (e is IOException) e else IOException(e.message ?: "Backup failed", e)
        }
        files.size
    }

    suspend fun restore(source: Uri, password: CharArray, onProgress: (Float) -> Unit): RestoreResult =
        withContext(Dispatchers.IO) {
            val input = context.contentResolver.openInputStream(source) ?: throw IOException("Cannot read the backup file")
            val fileDao = db.fileDao()
            var restored = 0
            var skipped = 0
            lateinit var manifest: JSONObject
            val metas = HashMap<String, JSONObject>()

            ZipInputStream(DecryptingInputStream(input, password)).use { zip ->
                val first = zip.nextEntry ?: throw NotABackupException()
                if (first.name != "manifest.json") throw NotABackupException()
                manifest = JSONObject(String(zip.readBytes(), Charsets.UTF_8))
                val arr = manifest.getJSONArray("files")
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    val id = m.getString("id")
                    if (ID_REGEX.matches(id)) metas[id] = m
                }
                val expected = metas.size.coerceAtLeast(1)
                var seen = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name
                    if (name.startsWith("data/")) {
                        val id = name.removePrefix("data/")
                        val m = metas[id] ?: continue
                        seen++
                        if (fileDao.get(id) != null) {
                            skipped++
                        } else {
                            crypto.encryptStream(zip, crypto.vaultFile(id))
                            fileDao.insert(
                                VaultFileEntity(
                                    id = id, space = 0, category = m.optInt("category", 0),
                                    nameEnc = crypto.encryptText(m.getString("name")),
                                    mime = m.optString("mime", "application/octet-stream"),
                                    size = m.optLong("size", 0L), isVideo = m.optBoolean("isVideo"),
                                    hasThumb = m.optBoolean("hasThumb"), addedAt = m.optLong("addedAt", System.currentTimeMillis()),
                                    favorite = m.optBoolean("favorite")
                                )
                            )
                            restored++
                        }
                        onProgress((seen.toFloat() / expected).coerceIn(0f, 1f))
                    } else if (name.startsWith("thumbs/")) {
                        val id = name.removePrefix("thumbs/")
                        if (metas.containsKey(id)) crypto.encryptStream(zip, crypto.thumbFile(id))
                    }
                }
            }

            // notes / contacts / links (skip ones that already exist so restoring twice never duplicates)
            var notesAdded = 0
            val existingNotes = db.noteDao().getAll(0).map { it.createdAt to crypto.decryptText(it.titleEnc) }.toSet()
            val notesArr = manifest.optJSONArray("notes") ?: JSONArray()
            for (i in 0 until notesArr.length()) {
                val n = notesArr.getJSONObject(i)
                val key = n.optLong("createdAt") to n.optString("title")
                if (key in existingNotes) continue
                db.noteDao().insert(
                    NoteEntity(
                        space = 0, titleEnc = crypto.encryptText(n.optString("title")), bodyEnc = crypto.encryptText(n.optString("body")),
                        color = n.optInt("color"), createdAt = n.optLong("createdAt"), updatedAt = n.optLong("updatedAt"),
                        pinned = n.optBoolean("pinned"), archived = n.optBoolean("archived"),
                        position = n.optLong("position")
                    )
                )
                notesAdded++
            }
            var contactsAdded = 0
            val existingContacts = db.contactDao().getAll(0).map { crypto.decryptText(it.nameEnc) to crypto.decryptText(it.phoneEnc) }.toSet()
            val contactsArr = manifest.optJSONArray("contacts") ?: JSONArray()
            for (i in 0 until contactsArr.length()) {
                val c = contactsArr.getJSONObject(i)
                if ((c.optString("name") to c.optString("phone")) in existingContacts) continue
                db.contactDao().insert(
                    ContactEntity(
                        space = 0, nameEnc = crypto.encryptText(c.optString("name")), phoneEnc = crypto.encryptText(c.optString("phone")),
                        createdAt = c.optLong("createdAt", System.currentTimeMillis()),
                        emailEnc = crypto.encryptText(c.optString("email")), favorite = c.optBoolean("favorite")
                    )
                )
                contactsAdded++
            }
            var linksAdded = 0
            val existingLinks = db.linkDao().getAll(0).map { Triple(it.type, crypto.decryptText(it.titleEnc), crypto.decryptText(it.valueEnc)) }.toSet()
            val linksArr = manifest.optJSONArray("links") ?: JSONArray()
            for (i in 0 until linksArr.length()) {
                val l = linksArr.getJSONObject(i)
                if (Triple(l.optInt("type"), l.optString("title"), l.optString("value")) in existingLinks) continue
                db.linkDao().insert(
                    LinkEntity(
                        space = 0, type = l.optInt("type"), titleEnc = crypto.encryptText(l.optString("title")),
                        valueEnc = crypto.encryptText(l.optString("value")), noteEnc = crypto.encryptText(l.optString("note")),
                        createdAt = l.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                linksAdded++
            }
            val missing = (metas.size - restored - skipped).coerceAtLeast(0)
            RestoreResult(restored, notesAdded, contactsAdded, linksAdded, skipped, missing)
        }

    companion object {
        private val ID_REGEX = Regex("^[0-9a-fA-F-]{8,64}$")
    }
}
