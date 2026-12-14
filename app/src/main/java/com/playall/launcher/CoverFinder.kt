package com.playall.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import org.json.JSONObject
import java.io.File
import kotlin.experimental.xor

/**
 * Mencari gambar sampul/logo game:
 * 1. Gambar pilihan sendiri (kalau pernah diganti)
 * 2. Gambar layar judul / ikon bawaan game (termasuk gambar MV/MZ yang dienkripsi)
 */
object CoverFinder {

    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8 / 1024).toInt()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun cached(id: String): Bitmap? = cache.get(id)

    fun forget(id: String) {
        cache.remove(id)
    }

    fun customFile(ctx: Context, id: String): File =
        File(File(ctx.filesDir, "covers").apply { mkdirs() }, "$id.img")

    /** Dipanggil di thread latar. */
    fun load(ctx: Context, game: Game, maxWidth: Int): Bitmap? {
        cache.get(game.id)?.let { return it }
        val bmp = try {
            val custom = customFile(ctx, game.id)
            if (custom.exists()) decode(custom.readBytes(), maxWidth)
            else findBytes(game)?.let { decode(it, maxWidth) } ?: exeIcon(ctx, game)
        } catch (e: Throwable) {
            null
        }
        if (bmp != null) cache.put(game.id, bmp)
        return bmp
    }

    /** Ikon dari file .exe (hanya di build lengkap dengan core Windows). */
    private fun exeIcon(ctx: Context, game: Game): Bitmap? {
        val core = WindowsCores.impl ?: return null
        val exe = WindowsCores.exeFor(ctx, game) ?: return null
        val out = File(File(ctx.filesDir, "covers").apply { mkdirs() }, "${game.id}.exeicon.png")
        if (!out.exists() && !core.extractIcon(exe, out)) return null
        return BitmapFactory.decodeFile(out.absolutePath)
    }

    private fun decode(bytes: ByteArray, maxWidth: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun child(dir: File?, name: String): File? =
        dir?.listFiles()?.firstOrNull { it.name.equals(name, ignoreCase = true) }

    private fun path(root: File, vararg parts: String): File? {
        var cur: File? = root
        for (p in parts) cur = child(cur, p) ?: return null
        return cur
    }

    private fun firstImage(dir: File?): File? =
        dir?.listFiles()
            ?.filter { it.isFile && it.extension.lowercase() in setOf("png", "jpg", "jpeg", "bmp", "webp") }
            ?.minByOrNull { it.name.lowercase() }

    private fun findBytes(game: Game): ByteArray? {
        val root = File(game.dir)
        return when (game.engine) {
            Engine.RPGM_MV, Engine.RPGM_MZ -> rpgmMvMz(root, game.engine == Engine.RPGM_MZ)
            Engine.RENPY -> listOf(
                path(root, "game", "gui", "main_menu.png"),
                path(root, "game", "gui", "main_menu.jpg"),
                path(root, "game", "gui", "game_menu.png"),
                path(root, "game", "gui", "window_icon.png"),
            ).firstOrNull { it != null }?.readBytes()
            Engine.RPGM_XP -> firstImage(path(root, "Graphics", "Titles"))?.readBytes()
            Engine.RPGM_VX -> (path(root, "Graphics", "System", "Title.png") ?: firstImage(path(root, "Graphics", "System")))?.readBytes()
            Engine.RPGM_VXACE -> firstImage(path(root, "Graphics", "Titles1"))?.readBytes()
            Engine.RPGM_2K -> firstImage(path(root, "Title"))?.readBytes()
            else -> null
        } ?: generic(root)
    }

    private fun generic(root: File): ByteArray? {
        val names = listOf("cover.png", "cover.jpg", "title.png", "title.jpg", "logo.png", "icon.png", "favicon.png")
        for (n in names) child(root, n)?.let { return it.readBytes() }
        path(root, "icon", "icon.png")?.let { return it.readBytes() }
        return null
    }

    /** Gambar layar judul RPG Maker MV/MZ, didekripsi kalau perlu. */
    private fun rpgmMvMz(root: File, isMz: Boolean): ByteArray? {
        val sysFile = path(root, "data", "System.json") ?: return generic(root)
        val sys = JSONObject(sysFile.readText().removePrefix("﻿"))
        val title = sys.optString("title1Name")
        val key = sys.optString("encryptionKey")
        val titles = path(root, "img", "titles1")

        if (title.isNotEmpty() && titles != null) {
            child(titles, "$title.png")?.let { return it.readBytes() }
            val enc = child(titles, if (isMz) "$title.png_" else "$title.rpgmvp")
                ?: child(titles, "$title.rpgmvp") ?: child(titles, "$title.png_")
            if (enc != null && key.length >= 32) decrypt(enc.readBytes(), key)?.let { return it }
        }
        // Ikon game (biasanya icon/icon.png)
        return generic(root)
    }

    private fun decrypt(data: ByteArray, hexKey: String): ByteArray? {
        if (data.size <= 32) return null
        val key = ByteArray(16) { i -> hexKey.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        val out = data.copyOfRange(16, data.size)
        for (i in 0 until 16) out[i] = out[i] xor key[i]
        return out
    }
}
