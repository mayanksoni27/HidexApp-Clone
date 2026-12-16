package com.privacyvault.app.logic

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class WrongPasswordException : IOException("Wrong password, or the backup file is damaged")
class TruncatedBackupException : IOException("The backup file is incomplete")
class NotABackupException : IOException("This is not a Hidex backup file")

/**
 * Password-protected backup container:
 *   "PVBK1" | iterations(4) | salt(16) | frames...
 *   frame = lastFlag(1) | ctLen(4) | iv(12) | AES-256-GCM ciphertext+tag
 * Key = PBKDF2-HMAC-SHA256(password, salt). Each frame authenticates its index and the "last" flag,
 * so reordering, flipping bits or cutting the file short is detected. Streaming: memory use is one 256 KB chunk.
 */
object BackupFormat {
    val MAGIC: ByteArray = "PVBK1".toByteArray(Charsets.US_ASCII)
    const val SALT_LEN = 16
    const val IV_LEN = 12
    const val TAG_BITS = 128
    const val ITERATIONS = 150_000
    const val CHUNK_SIZE = 256 * 1024

    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    internal fun aad(index: Long, last: Boolean): ByteArray {
        val b = ByteArray(9)
        for (i in 0 until 8) b[i] = (index shr (8 * (7 - i))).toByte()
        b[8] = if (last) 1 else 0
        return b
    }

    internal fun intBytes(v: Int) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())
}

class EncryptingOutputStream(private val out: OutputStream, password: CharArray) : OutputStream() {
    private val rnd = SecureRandom()
    private val key: SecretKeySpec
    private val buf = ByteArray(BackupFormat.CHUNK_SIZE)
    private var len = 0
    private var index = 0L
    private var closed = false

    init {
        val salt = ByteArray(BackupFormat.SALT_LEN).also { rnd.nextBytes(it) }
        key = BackupFormat.deriveKey(password, salt, BackupFormat.ITERATIONS)
        out.write(BackupFormat.MAGIC)
        out.write(BackupFormat.intBytes(BackupFormat.ITERATIONS))
        out.write(salt)
    }

    override fun write(b: Int) {
        write(byteArrayOf(b.toByte()), 0, 1)
    }

    override fun write(b: ByteArray, off: Int, n: Int) {
        var o = off
        var remaining = n
        while (remaining > 0) {
            val c = minOf(remaining, buf.size - len)
            System.arraycopy(b, o, buf, len, c)
            len += c
            o += c
            remaining -= c
            if (len == buf.size) flushChunk(false)
        }
    }

    private fun flushChunk(last: Boolean) {
        val iv = ByteArray(BackupFormat.IV_LEN).also { rnd.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(BackupFormat.TAG_BITS, iv))
        cipher.updateAAD(BackupFormat.aad(index, last))
        val ct = cipher.doFinal(buf, 0, len)
        out.write(if (last) 1 else 0)
        out.write(BackupFormat.intBytes(ct.size))
        out.write(iv)
        out.write(ct)
        index++
        len = 0
    }

    override fun flush() { /* partial chunks are only written on close */ }

    override fun close() {
        if (closed) return
        closed = true
        flushChunk(true)
        out.flush()
        out.close()
    }
}

class DecryptingInputStream(private val input: InputStream, password: CharArray) : InputStream() {
    private val key: SecretKeySpec
    private var buf = ByteArray(0)
    private var pos = 0
    private var index = 0L
    private var finished = false

    init {
        val magic = readHeader(BackupFormat.MAGIC.size)
        if (!magic.contentEquals(BackupFormat.MAGIC)) throw NotABackupException()
        val it = readHeader(4)
        val iterations = ((it[0].toInt() and 255) shl 24) or ((it[1].toInt() and 255) shl 16) or
            ((it[2].toInt() and 255) shl 8) or (it[3].toInt() and 255)
        if (iterations < 1000 || iterations > 5_000_000) throw NotABackupException()
        val salt = readHeader(BackupFormat.SALT_LEN)
        key = BackupFormat.deriveKey(password, salt, iterations)
    }

    private fun readHeader(n: Int): ByteArray {
        val b = ByteArray(n)
        var got = 0
        while (got < n) {
            val r = input.read(b, got, n - got)
            if (r < 0) throw NotABackupException()
            got += r
        }
        return b
    }

    private fun readFully(n: Int): ByteArray {
        val b = ByteArray(n)
        var got = 0
        while (got < n) {
            val r = input.read(b, got, n - got)
            if (r < 0) throw TruncatedBackupException()
            got += r
        }
        return b
    }

    private fun nextChunk(): Boolean {
        if (finished) return false
        val flag = input.read()
        if (flag < 0) throw TruncatedBackupException()
        val lenBytes = readFully(4)
        val ctLen = ((lenBytes[0].toInt() and 255) shl 24) or ((lenBytes[1].toInt() and 255) shl 16) or
            ((lenBytes[2].toInt() and 255) shl 8) or (lenBytes[3].toInt() and 255)
        if (ctLen < 16 || ctLen > BackupFormat.CHUNK_SIZE + 64) throw WrongPasswordException()
        val iv = readFully(BackupFormat.IV_LEN)
        val ct = readFully(ctLen)
        val last = flag == 1
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(BackupFormat.TAG_BITS, iv))
            cipher.updateAAD(BackupFormat.aad(index, last))
            buf = cipher.doFinal(ct)
        } catch (e: GeneralSecurityException) {
            throw WrongPasswordException()
        }
        pos = 0
        index++
        finished = last
        return true
    }

    override fun read(): Int {
        val one = ByteArray(1)
        val n = read(one, 0, 1)
        return if (n < 0) -1 else one[0].toInt() and 255
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        while (pos >= buf.size) {
            if (!nextChunk()) return -1
        }
        val c = minOf(len, buf.size - pos)
        System.arraycopy(buf, pos, b, off, c)
        pos += c
        return c
    }

    override fun close() {
        input.close()
    }
}
