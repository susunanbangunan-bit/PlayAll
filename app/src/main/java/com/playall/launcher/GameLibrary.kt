package com.playall.launcher

import android.content.Context
import org.json.JSONArray
import java.io.File

/** Daftar game tersimpan di file JSON kecil di penyimpanan internal aplikasi. */
object GameLibrary {

    private fun libraryFile(ctx: Context) = File(ctx.filesDir, "library.json")

    fun gamesDir(ctx: Context): File = File(ctx.filesDir, "games").apply { mkdirs() }

    @Synchronized
    fun all(ctx: Context): MutableList<Game> {
        val f = libraryFile(ctx)
        if (!f.exists()) return mutableListOf()
        return try {
            val arr = JSONArray(f.readText())
            MutableList(arr.length()) { i -> Game.fromJson(arr.getJSONObject(i)) }
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    @Synchronized
    private fun saveAll(ctx: Context, list: List<Game>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        val tmp = File(ctx.filesDir, "library.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(libraryFile(ctx))
    }

    @Synchronized
    fun add(ctx: Context, game: Game) {
        val list = all(ctx)
        list.add(0, game)
        saveAll(ctx, list)
    }

    @Synchronized
    fun remove(ctx: Context, id: String) {
        saveAll(ctx, all(ctx).filterNot { it.id == id })
    }

    @Synchronized
    fun rename(ctx: Context, id: String, newName: String) {
        saveAll(ctx, all(ctx).map { if (it.id == id) it.copy(name = newName) else it })
    }

    @Synchronized
    fun touch(ctx: Context, id: String) {
        val now = System.currentTimeMillis()
        saveAll(ctx, all(ctx).map { if (it.id == id) it.copy(lastPlayed = now) else it })
    }

    fun get(ctx: Context, id: String): Game? = all(ctx).firstOrNull { it.id == id }
}
