package com.privacyvault.app.data.repo

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.LruCache
import com.privacyvault.app.data.crypto.CryptoManager
import com.privacyvault.app.data.db.ContactEntity
import com.privacyvault.app.data.db.IntruderEntity
import com.privacyvault.app.data.db.NoteEntity
import com.privacyvault.app.data.db.VaultDatabase
import com.privacyvault.app.data.db.VaultFileEntity
import com.privacyvault.app.domain.BinEntry
import com.privacyvault.app.domain.BinKind
import com.privacyvault.app.data.db.LinkEntity
import com.privacyvault.app.domain.IntruderLog
import com.privacyvault.app.domain.LinkItem
import com.privacyvault.app.domain.Note
import com.privacyvault.app.domain.PrivateContact
import com.privacyvault.app.domain.VaultItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

class VaultRepository(
    private val context: Context,
    db: VaultDatabase,
    private val crypto: CryptoManager
) {
    private val fileDao = db.fileDao()
    private val noteDao = db.noteDao()
    private val contactDao = db.contactDao()
    private val intruderDao = db.intruderDao()
    private val linkDao = db.linkDao()
    private val thumbCache = LruCache<String, Bitmap>(80)

    fun clearCaches() = thumbCache.evictAll()

    // ------------------------------------------------------------------ files
    fun files(space: Int, category: Int): Flow<List<VaultItem>> =
        fileDao.observe(space, category)
            .map { list -> list.map { it.toItem() } }
            .flowOn(Dispatchers.Default)

    fun fileCount(space: Int, category: Int): Flow<Int> = fileDao.count(space, category)

    private fun VaultFileEntity.toItem() = VaultItem(
        id = id, name = crypto.decryptText(nameEnc), mime = mime, size = size,
        isVideo = isVideo, hasThumb = hasThumb, addedAt = addedAt, category = category, favorite = favorite
    )

    suspend fun importUri(uri: Uri, space: Int, category: Int): Boolean = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            var name = "file_${System.currentTimeMillis()}"
            resolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (ni >= 0) c.getString(ni)?.let { name = it }
                }
            }
            val mime = resolver.getType(uri) ?: "application/octet-stream"
            val id = crypto.newId()
            val written = resolver.openInputStream(uri)?.use { crypto.encryptStream(it, crypto.vaultFile(id)) }
                ?: return@withContext false
            val isVideo = mime.startsWith("video/")
            val isImage = mime.startsWith("image/")
            var hasThumb = false
            if (isImage || isVideo) {
                val bmp = makeThumb(uri, isVideo)
                if (bmp != null) {
                    crypto.encryptBytes(bmp.toJpeg(85), crypto.thumbFile(id))
                    hasThumb = true
                }
            }
            fileDao.insert(
                VaultFileEntity(
                    id = id, space = space, category = category,
                    nameEnc = crypto.encryptText(name), mime = mime, size = written,
                    isVideo = isVideo, hasThumb = hasThumb, addedAt = System.currentTimeMillis()
                )
            )
            true
        } catch (e: Throwable) {
            false
        }
    }

    private fun makeThumb(uri: Uri, video: Boolean): Bitmap? = try {
        val src: Bitmap? = if (video) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(context, uri)
                r.getFrameAtTime(0)
            } finally {
                r.release()
            }
        } else {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            opts.inSampleSize = sampleSize(opts.outWidth, opts.outHeight, 512)
            opts.inJustDecodeBounds = false
            val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            val deg = context.contentResolver.openInputStream(uri)?.use { exifDegrees(it) } ?: 0
            bmp?.let { rotate(it, deg) }
        }
        src?.let { scaleDown(it, 320) }
    } catch (e: Throwable) {
        null
    }

    suspend fun thumbnail(id: String): Bitmap? {
        thumbCache.get(id)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val bytes = crypto.decryptBytes(crypto.thumbFile(id))
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { thumbCache.put(id, it) }
            } catch (e: Throwable) {
                null
            }
        }
    }

    suspend fun fullImage(id: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val bytes = crypto.decryptBytes(crypto.vaultFile(id))
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            o.inSampleSize = sampleSize(o.outWidth, o.outHeight, 2560)
            o.inJustDecodeBounds = false
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o) ?: return@withContext null
            rotate(bmp, exifDegrees(ByteArrayInputStream(bytes)))
        } catch (e: Throwable) {
            null
        }
    }

    /** Decrypts a video into the app's private cache so ExoPlayer can seek. Wiped when the vault locks. */
    suspend fun decryptVideo(id: String): File? = withContext(Dispatchers.IO) {
        try {
            val entity = fileDao.get(id) ?: return@withContext null
            val ext = crypto.decryptText(entity.nameEnc).substringAfterLast('.', "mp4").let { ".$it" }
            crypto.decryptToTemp(crypto.vaultFile(id), ext)
        } catch (e: Throwable) {
            null
        }
    }

    /** "Unhide": copies the decrypted file to Downloads/PrivacyVault. The vault copy is kept. */
    suspend fun exportFile(item: VaultItem): Boolean = withContext(Dispatchers.IO) {
        try {
            val src = crypto.vaultFile(item.id)
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, item.name)
                    put(MediaStore.Downloads.MIME_TYPE, item.mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/PrivacyVault")
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext false
                context.contentResolver.openOutputStream(uri)?.use { crypto.decryptTo(src, it) }
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "PrivacyVault"
                ).apply { mkdirs() }
                File(dir, item.name).outputStream().use { crypto.decryptTo(src, it) }
            }
            true
        } catch (e: Throwable) {
            false
        }
    }

    suspend fun trashFile(id: String) = withContext(Dispatchers.IO) {
        fileDao.setDeleted(id, System.currentTimeMillis())
    }

    private suspend fun removeFilePermanently(id: String) {
        crypto.vaultFile(id).delete()
        crypto.thumbFile(id).delete()
        fileDao.delete(id)
    }

    // ------------------------------------------------------------------ notes
    fun notes(space: Int): Flow<List<Note>> =
        noteDao.observe(space)
            .map { list -> list.map { it.toNote() } }
            .flowOn(Dispatchers.Default)

    fun noteCount(space: Int): Flow<Int> = noteDao.count(space)

    private fun NoteEntity.toNote() = Note(
        id = id, title = crypto.decryptText(titleEnc), body = crypto.decryptText(bodyEnc),
        color = color, createdAt = createdAt, updatedAt = updatedAt, pinned = pinned,
        archived = archived, position = position
    )

    suspend fun getNote(id: Long): Note? = withContext(Dispatchers.IO) { noteDao.get(id)?.toNote() }

    /** Saves a note and returns its id (new id for a new note). New notes go to the top of "My order". */
    suspend fun saveNote(id: Long, space: Int, title: String, body: String, color: Int, pinned: Boolean): Long =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val t = crypto.encryptText(title)
            val b = crypto.encryptText(body)
            if (id <= 0L) {
                val pos = (noteDao.minPosition(space) ?: 0L) - 1L
                noteDao.insert(
                    NoteEntity(
                        space = space, titleEnc = t, bodyEnc = b, color = color,
                        createdAt = now, updatedAt = now, pinned = pinned, position = pos
                    )
                )
            } else {
                noteDao.update(id, t, b, color, pinned, now)
                if (pinned) noteDao.setArchived(id, false)
                id
            }
        }

    suspend fun trashNote(id: Long) = withContext(Dispatchers.IO) {
        noteDao.setDeleted(id, System.currentTimeMillis())
    }

    suspend fun trashNotes(ids: List<Long>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        ids.forEach { noteDao.setDeleted(it, now) }
    }

    suspend fun restoreNotes(ids: List<Long>) = withContext(Dispatchers.IO) {
        ids.forEach { noteDao.setDeleted(it, 0) }
    }

    /** Archiving also unpins (like Keep). */
    suspend fun setNotesArchived(ids: List<Long>, archived: Boolean) = withContext(Dispatchers.IO) {
        ids.forEach {
            noteDao.setArchived(it, archived)
            if (archived) noteDao.setPinned(it, false)
        }
    }

    /** Pinning an archived note brings it back to the main list (like Keep). */
    suspend fun setNotesPinned(ids: List<Long>, pinned: Boolean) = withContext(Dispatchers.IO) {
        ids.forEach {
            noteDao.setPinned(it, pinned)
            if (pinned) noteDao.setArchived(it, false)
        }
    }

    suspend fun setNotesColor(ids: List<Long>, color: Int) = withContext(Dispatchers.IO) {
        ids.forEach { noteDao.setColor(it, color) }
    }

    /** Stores the given order as positions 0..n-1 ("My order"). */
    suspend fun setNotePositions(ids: List<Long>) = withContext(Dispatchers.IO) {
        ids.forEachIndexed { index, id -> noteDao.setPosition(id, index.toLong()) }
    }

    /** Changes only the body (used when ticking a checklist item on a card) - keeps the edit time. */
    suspend fun setNoteBody(id: Long, body: String) = withContext(Dispatchers.IO) {
        noteDao.setBody(id, crypto.encryptText(body))
    }

    suspend fun copyNote(id: Long): Long = withContext(Dispatchers.IO) {
        val e = noteDao.get(id) ?: return@withContext 0L
        val now = System.currentTimeMillis()
        val pos = (noteDao.minPosition(e.space) ?: 0L) - 1L
        noteDao.insert(
            e.copy(id = 0, createdAt = now, updatedAt = now, pinned = false, archived = false, deletedAt = 0L, position = pos)
        )
    }

    // --------------------------------------------------------------- contacts
    fun contacts(space: Int): Flow<List<PrivateContact>> =
        contactDao.observe(space)
            .map { list ->
                list.map {
                    PrivateContact(
                        it.id, crypto.decryptText(it.nameEnc), crypto.decryptText(it.phoneEnc),
                        crypto.decryptText(it.emailEnc), it.favorite
                    )
                }
            }
            .flowOn(Dispatchers.Default)

    fun contactCount(space: Int): Flow<Int> = contactDao.count(space)

    suspend fun saveContact(id: Long, space: Int, name: String, phone: String, email: String = "") =
        withContext(Dispatchers.IO) {
            val n = crypto.encryptText(name)
            val p = crypto.encryptText(phone)
            val e = crypto.encryptText(email)
            if (id == 0L) {
                contactDao.insert(
                    ContactEntity(space = space, nameEnc = n, phoneEnc = p, emailEnc = e, createdAt = System.currentTimeMillis())
                )
            } else {
                contactDao.update(id, n, p, e)
            }
            Unit
        }

    suspend fun setContactFavorite(id: Long, fav: Boolean) = withContext(Dispatchers.IO) {
        contactDao.setFavorite(id, fav)
    }

    suspend fun trashContact(id: Long) = withContext(Dispatchers.IO) {
        contactDao.setDeleted(id, System.currentTimeMillis())
    }

    suspend fun restoreFile(id: String) = withContext(Dispatchers.IO) { fileDao.setDeleted(id, 0) }

    suspend fun setFileFavorite(id: String, fav: Boolean) = withContext(Dispatchers.IO) {
        fileDao.setFavorite(id, fav)
    }

    suspend fun renameFile(id: String, name: String) = withContext(Dispatchers.IO) {
        fileDao.rename(id, crypto.encryptText(name))
    }

    fun totalSize(space: Int): Flow<Long> = fileDao.totalSize(space)

    // -------------------------------------------------------------------- bin
    fun binCount(space: Int): Flow<Int> =
        combine(fileDao.trashCount(space), noteDao.trashCount(space), contactDao.trashCount(space)) { a, b, c -> a + b + c }

    fun bin(space: Int): Flow<List<BinEntry>> =
        combine(fileDao.observeTrash(space), noteDao.observeTrash(space), contactDao.observeTrash(space)) { f, n, c ->
            buildList {
                f.forEach { add(BinEntry(BinKind.FILE, it.id, crypto.decryptText(it.nameEnc), sizeLabel(it.size), it.deletedAt)) }
                n.forEach {
                    val title = crypto.decryptText(it.titleEnc).ifBlank { crypto.decryptText(it.bodyEnc).take(40) }
                    add(BinEntry(BinKind.NOTE, it.id.toString(), title.ifBlank { "Untitled note" }, "Note", it.deletedAt))
                }
                c.forEach { add(BinEntry(BinKind.CONTACT, it.id.toString(), crypto.decryptText(it.nameEnc), "Contact", it.deletedAt)) }
            }.sortedByDescending { it.deletedAt }
        }.flowOn(Dispatchers.Default)

    suspend fun restore(e: BinEntry) = withContext(Dispatchers.IO) {
        when (e.kind) {
            BinKind.FILE -> fileDao.setDeleted(e.key, 0)
            BinKind.NOTE -> noteDao.setDeleted(e.key.toLong(), 0)
            else -> contactDao.setDeleted(e.key.toLong(), 0)
        }
    }

    suspend fun restoreAll(space: Int) = withContext(Dispatchers.IO) {
        fileDao.observeTrash(space).first().forEach { fileDao.setDeleted(it.id, 0) }
        noteDao.observeTrash(space).first().forEach { noteDao.setDeleted(it.id, 0) }
        contactDao.observeTrash(space).first().forEach { contactDao.setDeleted(it.id, 0) }
    }

    suspend fun deleteForever(e: BinEntry) = withContext(Dispatchers.IO) {
        when (e.kind) {
            BinKind.FILE -> removeFilePermanently(e.key)
            BinKind.NOTE -> noteDao.delete(e.key.toLong())
            else -> contactDao.delete(e.key.toLong())
        }
    }

    suspend fun emptyBin(space: Int) = withContext(Dispatchers.IO) {
        fileDao.observeTrash(space).first().forEach { removeFilePermanently(it.id) }
        noteDao.observeTrash(space).first().forEach { noteDao.delete(it.id) }
        contactDao.observeTrash(space).first().forEach { contactDao.delete(it.id) }
    }

    /** Permanently removes everything that has been in the Bin for more than 30 days. */
    suspend fun purgeExpired() = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        fileDao.expired(cutoff).forEach { removeFilePermanently(it.id) }
        noteDao.deleteExpired(cutoff)
        contactDao.deleteExpired(cutoff)
    }

    // --------------------------------------------------------------- intruders
    fun intruderLogs(): Flow<List<IntruderLog>> =
        intruderDao.observe().map { l -> l.map { IntruderLog(it.id, it.takenAt) } }

    suspend fun saveIntruder(tmp: File) = withContext(Dispatchers.IO) {
        try {
            val bytes = tmp.readBytes()
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            val out = if (decoded != null) {
                rotate(decoded, exifDegrees(ByteArrayInputStream(bytes))).toJpeg(90)
            } else bytes
            val id = crypto.newId()
            crypto.encryptBytes(out, crypto.intruderFile(id))
            intruderDao.insert(IntruderEntity(id, System.currentTimeMillis()))
        } catch (e: Throwable) {
            // ignore: capture is best-effort
        } finally {
            tmp.delete()
        }
    }

    suspend fun intruderBitmap(id: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val bytes = crypto.decryptBytes(crypto.intruderFile(id))
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (e: Throwable) {
            null
        }
    }

    suspend fun deleteIntruder(id: String) = withContext(Dispatchers.IO) {
        crypto.intruderFile(id).delete()
        intruderDao.delete(id)
    }

    // ------------------------------------------------------------------ links
    fun links(space: Int): Flow<List<LinkItem>> =
        linkDao.observe(space)
            .map { l ->
                l.map {
                    LinkItem(
                        it.id, it.type, crypto.decryptText(it.titleEnc), crypto.decryptText(it.valueEnc),
                        crypto.decryptText(it.noteEnc), it.createdAt
                    )
                }
            }
            .flowOn(Dispatchers.Default)

    fun linkCount(space: Int): Flow<Int> = linkDao.count(space)

    suspend fun saveLink(id: Long, space: Int, type: Int, title: String, value: String, note: String) =
        withContext(Dispatchers.IO) {
            val t = crypto.encryptText(title)
            val v = crypto.encryptText(value)
            val n = crypto.encryptText(note)
            if (id == 0L) {
                linkDao.insert(LinkEntity(space = space, type = type, titleEnc = t, valueEnc = v, noteEnc = n, createdAt = System.currentTimeMillis()))
            } else {
                linkDao.update(id, type, t, v, n)
            }
            Unit
        }

    suspend fun deleteLink(id: Long) = withContext(Dispatchers.IO) { linkDao.delete(id) }

    // ------------------------------------------------------------ photo editor
    /** Stores an edited JPEG. replaceId = overwrite that vault photo, null = save as a new photo. Returns the item id. */
    suspend fun saveEditedImage(jpeg: ByteArray, name: String, space: Int, replaceId: String?): String =
        withContext(Dispatchers.IO) {
            val id = replaceId ?: crypto.newId()
            crypto.encryptBytes(jpeg, crypto.vaultFile(id))
            var hasThumb = false
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, opts)
            opts.inSampleSize = sampleSize(opts.outWidth, opts.outHeight, 512)
            opts.inJustDecodeBounds = false
            val bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, opts)
            if (bmp != null) {
                crypto.encryptBytes(scaleDown(bmp, 320).toJpeg(85), crypto.thumbFile(id))
                hasThumb = true
            }
            thumbCache.remove(id)
            if (replaceId != null) {
                fileDao.updateContent(id, jpeg.size.toLong(), "image/jpeg", hasThumb)
            } else {
                fileDao.insert(
                    VaultFileEntity(
                        id = id, space = space, category = 0, nameEnc = crypto.encryptText(name),
                        mime = "image/jpeg", size = jpeg.size.toLong(), isVideo = false, hasThumb = hasThumb,
                        addedAt = System.currentTimeMillis()
                    )
                )
            }
            id
        }

    // ----------------------------------------------------------------- helpers
    private fun sizeLabel(b: Long): String = when {
        b < 1024 -> "$b B"
        b < 1024 * 1024 -> "%.1f KB".format(b / 1024.0)
        else -> "%.1f MB".format(b / 1024.0 / 1024.0)
    }

    private fun sampleSize(w: Int, h: Int, max: Int): Int {
        var s = 1
        var mw = w
        var mh = h
        while (mw > max || mh > max) {
            mw /= 2; mh /= 2; s *= 2
        }
        return s
    }

    private fun scaleDown(b: Bitmap, max: Int): Bitmap {
        val m = maxOf(b.width, b.height)
        if (m <= max) return b
        val s = max.toFloat() / m
        return Bitmap.createScaledBitmap(
            b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true
        )
    }

    private fun exifDegrees(stream: InputStream): Int = try {
        when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    } catch (e: Throwable) {
        0
    }

    private fun rotate(b: Bitmap, deg: Int): Bitmap =
        if (deg == 0) b
        else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(deg.toFloat()) }, true)

    private fun Bitmap.toJpeg(quality: Int): ByteArray =
        ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
}
