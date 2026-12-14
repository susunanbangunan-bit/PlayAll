package com.playall.launcher

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.Charset
import java.util.zip.ZipInputStream

/**
 * Menyalin game (dari folder atau file ZIP) ke penyimpanan internal aplikasi.
 * Disalin supaya game jalan cepat dan save game bisa ditulis tanpa masalah izin.
 */
class Importer(context: Context, private val onProgress: (Int) -> Unit) {

    private val ctx = context.applicationContext
    private var count = 0

    private fun newBase(): Pair<String, File> {
        val id = System.currentTimeMillis().toString(36)
        val dir = File(GameLibrary.gamesDir(ctx), id)
        dir.mkdirs()
        return id to dir
    }

    private fun tick() {
        count++
        if (count % 20 == 0) onProgress(count)
    }

    private fun safeName(name: String) = name.replace('/', '_').replace('\\', '_')

    // ---------- Dari folder ----------

    fun fromTree(uri: Uri): Game {
        val root = DocumentFile.fromTreeUri(ctx, uri) ?: throw IOException("Folder tidak bisa dibuka")
        val (id, base) = newBase()
        try {
            copyDoc(root, base)
            return finish(id, base, root.name ?: "Game")
        } catch (e: Exception) {
            base.deleteRecursively()
            throw e
        }
    }

    private fun copyDoc(doc: DocumentFile, dest: File) {
        if (doc.isDirectory) {
            dest.mkdirs()
            for (child in doc.listFiles()) {
                val n = child.name ?: continue
                copyDoc(child, File(dest, safeName(n)))
            }
        } else {
            ctx.contentResolver.openInputStream(doc.uri)?.use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out, 64 * 1024) }
            }
            tick()
        }
    }

    // ---------- Dari ZIP ----------

    fun fromZip(uri: Uri, nameOverride: String? = null): Game {
        val display = nameOverride ?: queryName(uri) ?: "game.zip"
        val (id, base) = newBase()
        // Banyak game Jepang memakai nama file Shift_JIS di dalam ZIP.
        val charsets = listOf("UTF-8", "Shift_JIS", "windows-1252")
            .mapNotNull { runCatching { Charset.forName(it) }.getOrNull() }

        var lastError: Exception? = null
        var ok = false
        for (cs in charsets) {
            try {
                base.deleteRecursively()
                base.mkdirs()
                count = 0
                unzip(uri, base, cs)
                ok = true
                break
            } catch (e: SecurityException) {
                base.deleteRecursively()
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        if (!ok) {
            base.deleteRecursively()
            throw IOException("Gagal mengekstrak ZIP: ${lastError?.message ?: "tidak diketahui"}")
        }
        return finish(id, base, display.substringBeforeLast('.'))
    }

    private fun unzip(uri: Uri, base: File, cs: Charset) {
        val baseCanon = base.canonicalPath + File.separator
        val input = ctx.contentResolver.openInputStream(uri) ?: throw IOException("File ZIP tidak bisa dibuka")
        ZipInputStream(BufferedInputStream(input), cs).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name.replace('\\', '/')
                val out = File(base, name)
                if (!out.canonicalPath.startsWith(baseCanon) && out.canonicalPath + File.separator != baseCanon) {
                    throw SecurityException("Isi ZIP mencurigakan: $name")
                }
                if (entry.isDirectory || name.endsWith("/")) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { zis.copyTo(it, 64 * 1024) }
                    tick()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    private fun queryName(uri: Uri): String? = if (uri.scheme == "file") uri.lastPathSegment else
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    // ---------- Selesai ----------

    private fun finish(id: String, base: File, fallbackName: String): Game {
        onProgress(count)
        val (engine, root) = EngineDetector.detect(base)
        val name = EngineDetector.readTitle(engine, root) ?: fallbackName
        val game = Game(id, name, engine, root.absolutePath, base.absolutePath)
        GameLibrary.add(ctx, game)
        return game
    }
}
