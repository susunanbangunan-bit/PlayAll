package com.playall.launcher

import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream

/**
 * Menyajikan file game ke WebView lewat alamat https palsu
 * (https://g<id>.appassets.androidplatform.net/...), jadi game HTML
 * berjalan seperti di browser biasa tanpa masalah CORS / file://.
 *
 * Nama file dicari tanpa membedakan huruf besar-kecil, karena game
 * buatan Windows sering salah huruf (Actor1.png vs actor1.png).
 */
class GameFileHandler(root: File) : WebViewAssetLoader.PathHandler {

    private val rootDir: File = root.canonicalFile
    private val dirCache = HashMap<String, Map<String, File>>()

    override fun handle(path: String): WebResourceResponse {
        val clean = path.trimStart('/').ifEmpty { "index.html" }
        val file = resolve(clean) ?: return notFound()
        return try {
            WebResourceResponse(
                mimeOf(file.name), null, 200, "OK",
                mapOf("Cache-Control" to "no-cache", "Access-Control-Allow-Origin" to "*"),
                FileInputStream(file),
            )
        } catch (e: Exception) {
            notFound()
        }
    }

    private fun resolve(relative: String): File? {
        val direct = File(rootDir, relative)
        val directCanon = runCatching { direct.canonicalFile }.getOrNull() ?: return null
        if (!directCanon.path.startsWith(rootDir.path)) return null
        if (directCanon.isFile) return directCanon

        // Cari tanpa membedakan huruf besar-kecil, satu folder demi satu folder.
        var current = rootDir
        for (part in relative.split('/').filter { it.isNotEmpty() && it != "." }) {
            if (part == "..") return null
            val listing = synchronized(dirCache) {
                dirCache.getOrPut(current.path) {
                    current.listFiles()?.associateBy { it.name.lowercase() }.orEmpty()
                }
            }
            current = listing[part.lowercase()] ?: return null
        }
        return if (current.isFile) current else null
    }

    private fun notFound() = WebResourceResponse(
        "text/plain", "utf-8", 404, "Not Found", emptyMap(),
        ByteArrayInputStream(ByteArray(0)),
    )

    private fun mimeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "html", "htm" -> "text/html"
        "js", "mjs" -> "text/javascript"
        "css" -> "text/css"
        "json" -> "application/json"
        "txt" -> "text/plain"
        "xml" -> "application/xml"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        "ico" -> "image/x-icon"
        "ogg" -> "audio/ogg"
        "m4a" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "mp4" -> "video/mp4"
        "webm" -> "video/webm"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "wasm" -> "application/wasm"
        else -> "application/octet-stream"
    }
}
