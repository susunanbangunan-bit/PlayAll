package com.playall.launcher

import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.nio.channels.NonWritableChannelException
import java.nio.channels.SeekableByteChannel
import java.nio.charset.Charset
import java.util.zip.ZipInputStream

/**
 * Membongkar game yang dibungkus jadi satu file .exe.
 *
 * Bisa:   .exe berisi ZIP (NW.js / SFX ZIP), .exe berisi 7-Zip (SFX 7z)
 * Dikenali tapi belum bisa dibongkar: Enigma Virtual Box, installer Inno Setup, SFX RAR
 */
object ExeUnpacker {

    enum class Kind { ZIP, SEVEN_ZIP, GODOT_PCK, ENIGMA, INNO, RAR, NONE }

    data class Analysis(val kind: Kind, val offset: Long = 0L)

    private val SIG_7Z = byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C)
    private val SIG_RAR = "Rar!".toByteArray() + byteArrayOf(0x1A, 0x07)
    private val SIG_INNO = "Inno Setup Setup Data".toByteArray()
    private val SIG_ENIGMA = ".enigma1".toByteArray()
    private val SIG_ENIGMA_VB = "EVB\u0000".toByteArray(Charsets.ISO_8859_1)

    fun analyze(file: File): Analysis {
        RandomAccessFile(file, "r").use { raf ->
            val len = raf.length()

            // 1) ZIP yang ditempel di belakang .exe (cara NW.js & banyak SFX)
            findZipStart(raf)?.let { return Analysis(Kind.ZIP, it) }

            // 2) Godot: .pck ditempel di akhir .exe, diakhiri "GDPC"
            if (len > 16) {
                val tail = ByteArray(4)
                raf.seek(len - 4)
                raf.readFully(tail)
                if (String(tail, Charsets.ISO_8859_1) == "GDPC") return Analysis(Kind.GODOT_PCK)
            }

            // 3) Cari tanda tangan lain di 64 MB pertama
            val header = ByteArray(4096)
            raf.seek(0)
            val hn = raf.read(header)
            if (hn > 0 && indexOf(header, hn, SIG_ENIGMA, 0) >= 0) return Analysis(Kind.ENIGMA)

            val limit = minOf(len, 64L * 1024 * 1024)
            val chunk = 1024 * 1024
            val overlap = 32
            val buf = ByteArray(chunk + overlap)
            var pos = 0L
            var foundRar = false
            var foundInno = false
            var foundEvb = false
            while (pos < limit) {
                raf.seek(pos)
                val n = raf.read(buf, 0, minOf(buf.size.toLong(), len - pos).toInt())
                if (n <= 0) break
                var from = 0
                while (true) {
                    val i = indexOf(buf, n, SIG_7Z, from)
                    if (i < 0) break
                    val at = pos + i
                    if (at > 0 && looksLike7z(raf, at)) return Analysis(Kind.SEVEN_ZIP, at)
                    from = i + 1
                }
                if (!foundRar && indexOf(buf, n, SIG_RAR, 0) >= 0) foundRar = true
                if (!foundInno && indexOf(buf, n, SIG_INNO, 0) >= 0) foundInno = true
                if (!foundEvb && indexOf(buf, n, SIG_ENIGMA_VB, 0) >= 0) foundEvb = true
                pos += chunk
            }
            return when {
                foundInno -> Analysis(Kind.INNO)
                foundRar -> Analysis(Kind.RAR)
                foundEvb -> Analysis(Kind.ENIGMA)
                else -> Analysis(Kind.NONE)
            }
        }
    }

    // ---------- ZIP ----------

    private fun findZipStart(raf: RandomAccessFile): Long? {
        val len = raf.length()
        if (len < 22) return null
        val tailLen = minOf(len, 65_557L + 22).toInt()
        val tail = ByteArray(tailLen)
        raf.seek(len - tailLen)
        raf.readFully(tail)
        // Cari "PK\5\6" (End Of Central Directory) dari belakang
        for (i in tailLen - 22 downTo 0) {
            if (tail[i] == 0x50.toByte() && tail[i + 1] == 0x4B.toByte() && tail[i + 2] == 0x05.toByte() && tail[i + 3] == 0x06.toByte()) {
                val eocdPos = len - tailLen + i
                var cenSize = u32(tail, i + 12)
                var cenOffset = u32(tail, i + 16)
                var cdEnd = eocdPos
                if (cenSize == 0xFFFFFFFFL || cenOffset == 0xFFFFFFFFL) {
                    // ZIP64
                    val z64 = eocdPos - 20 - 56
                    if (z64 < 0) return null
                    val b = ByteArray(56)
                    raf.seek(z64)
                    raf.readFully(b)
                    if (u32(b, 0) != 0x06064b50L) return null
                    cenSize = u64(b, 40)
                    cenOffset = u64(b, 48)
                    cdEnd = z64
                }
                val start = cdEnd - cenSize - cenOffset
                if (start < 0 || start >= eocdPos) return null
                val sig = ByteArray(4)
                raf.seek(start)
                raf.readFully(sig)
                return if (u32(sig, 0) == 0x04034b50L) start else null
            }
        }
        return null
    }

    // ---------- 7z ----------

    private fun looksLike7z(raf: RandomAccessFile, at: Long): Boolean {
        if (at + 32 > raf.length()) return false
        val h = ByteArray(32)
        raf.seek(at)
        raf.readFully(h)
        // versi mayor harus 0, dan offset header berikutnya masuk akal
        if (h[6].toInt() != 0) return false
        val nextHeaderOffset = u64(h, 12)
        val nextHeaderSize = u64(h, 20)
        return nextHeaderSize in 1..(64L * 1024 * 1024) &&
            nextHeaderOffset >= 0 && at + 32 + nextHeaderOffset + nextHeaderSize <= raf.length()
    }

    /** Channel yang "mulai" dari posisi tertentu di dalam file .exe. */
    private class OffsetChannel(private val ch: FileChannel, private val offset: Long) : SeekableByteChannel {
        private var pos = 0L
        override fun read(dst: ByteBuffer): Int {
            val n = ch.read(dst, offset + pos)
            if (n > 0) pos += n
            return n
        }
        override fun write(src: ByteBuffer): Int = throw NonWritableChannelException()
        override fun position(): Long = pos
        override fun position(newPosition: Long): SeekableByteChannel {
            pos = newPosition
            return this
        }
        override fun size(): Long = ch.size() - offset
        override fun truncate(size: Long): SeekableByteChannel = throw NonWritableChannelException()
        override fun isOpen(): Boolean = ch.isOpen
        override fun close() = ch.close()
    }

    // ---------- Ekstrak ----------

    fun extract(exe: File, analysis: Analysis, dest: File, onProgress: (Int) -> Unit) {
        dest.mkdirs()
        when (analysis.kind) {
            Kind.ZIP -> extractZip(exe, analysis.offset, dest, onProgress)
            Kind.SEVEN_ZIP -> extract7z(exe, analysis.offset, dest, onProgress)
            else -> throw IOException("Jenis .exe ini belum bisa dibongkar")
        }
    }

    private fun safeTarget(dest: File, rawName: String): File {
        val name = rawName.replace('\\', '/').trimStart('/')
        val out = File(dest, name)
        val base = dest.canonicalPath + File.separator
        if (!out.canonicalPath.startsWith(base) && out.canonicalPath != dest.canonicalPath) {
            throw SecurityException("Isi arsip mencurigakan: $rawName")
        }
        return out
    }

    private fun extractZip(exe: File, offset: Long, dest: File, onProgress: (Int) -> Unit) {
        val charsets = listOf("UTF-8", "Shift_JIS", "windows-1252")
            .mapNotNull { runCatching { Charset.forName(it) }.getOrNull() }
        var last: Exception? = null
        for (cs in charsets) {
            try {
                var count = 0
                openAt(exe, offset).use { input ->
                    ZipInputStream(BufferedInputStream(input, 256 * 1024), cs).use { zis ->
                        var e = zis.nextEntry
                        while (e != null) {
                            val out = safeTarget(dest, e.name)
                            if (e.isDirectory || e.name.endsWith("/") || e.name.endsWith("\\")) {
                                out.mkdirs()
                            } else {
                                out.parentFile?.mkdirs()
                                FileOutputStream(out).use { zis.copyTo(it, 64 * 1024) }
                                count++
                                if (count % 20 == 0) onProgress(count)
                            }
                            zis.closeEntry()
                            e = zis.nextEntry
                        }
                    }
                }
                onProgress(count)
                return
            } catch (e: SecurityException) {
                throw e
            } catch (e: Exception) {
                last = e
            }
        }
        throw IOException("Gagal membongkar ZIP di dalam .exe: ${last?.message}")
    }

    private fun openAt(file: File, offset: Long): InputStream {
        val ch = RandomAccessFile(file, "r").channel
        ch.position(offset)
        return Channels.newInputStream(ch)
    }

    private fun extract7z(exe: File, offset: Long, dest: File, onProgress: (Int) -> Unit) {
        val ch = RandomAccessFile(exe, "r").channel
        @Suppress("DEPRECATION")
        SevenZFile(OffsetChannel(ch, offset)).use { sz ->
            var count = 0
            val buf = ByteArray(256 * 1024)
            var next = sz.nextEntry
            while (next != null) {
                val entry = next
                val out = safeTarget(dest, entry.name)
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { o ->
                        if (entry.hasStream()) {
                            while (true) {
                                val n = sz.read(buf)
                                if (n < 0) break
                                o.write(buf, 0, n)
                            }
                        }
                    }
                    count++
                    if (count % 20 == 0) onProgress(count)
                }
                next = sz.nextEntry
            }
            onProgress(count)
        }
    }

    // ---------- Util ----------

    private fun u32(b: ByteArray, i: Int): Long =
        (b[i].toLong() and 0xFF) or
            ((b[i + 1].toLong() and 0xFF) shl 8) or
            ((b[i + 2].toLong() and 0xFF) shl 16) or
            ((b[i + 3].toLong() and 0xFF) shl 24)

    private fun u64(b: ByteArray, i: Int): Long = u32(b, i) or (u32(b, i + 4) shl 32)

    private fun indexOf(hay: ByteArray, len: Int, needle: ByteArray, from: Int): Int {
        val last = len - needle.size
        var i = from
        outer@ while (i <= last) {
            for (j in needle.indices) {
                if (hay[i + j] != needle[j]) {
                    i++
                    continue@outer
                }
            }
            return i
        }
        return -1
    }
}
