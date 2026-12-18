package com.playall.launcher

import org.json.JSONObject

enum class Engine(val label: String, val supported: Boolean, val roadmap: String) {
    RPGM_MZ("RPG Maker MZ", true, "Sudah didukung."),
    RPGM_MV("RPG Maker MV", true, "Sudah didukung."),
    HTML("HTML5", true, "Sudah didukung."),
    WINDOWS("Windows (PC)", true, "Dijalankan lewat core Windows (Wine + Box64)."),
    RPGM_2K("RPG Maker 2000/2003", false, "Fase 2: pakai core EasyRPG Player."),
    RPGM_XP("RPG Maker XP", false, "Fase 3: pakai core mkxp-z."),
    RPGM_VX("RPG Maker VX", false, "Fase 3: pakai core mkxp-z."),
    RPGM_VXACE("RPG Maker VX Ace", false, "Fase 3: pakai core mkxp-z."),
    RENPY("Ren'Py", false, "Fase 4: pakai runtime Ren'Py Android."),
    GODOT("Godot", false, "Fase 5: pakai runtime Godot 3.x / 4.x."),
    UNITY("Unity", false, "Fase terakhir (eksperimental)."),
    UNKNOWN("Tidak dikenal", false, "Engine game ini belum bisa dikenali.");

    val hasCheats: Boolean get() = this == RPGM_MV || this == RPGM_MZ

    /** Dijalankan langsung oleh PlayAll (WebView), bukan lewat core Windows. */
    val isNative: Boolean get() = this == RPGM_MV || this == RPGM_MZ || this == HTML
}

data class Game(
    val id: String,
    val name: String,
    val engine: Engine,
    /** Folder yang berisi file utama game (misalnya folder "www" untuk MV). */
    val dir: String,
    /** Folder hasil impor (dihapus seluruhnya saat game dihapus, kalau copied = true). */
    val baseDir: String,
    /** false = game dibaca langsung dari folder aslinya (tidak disalin, tidak pernah dihapus). */
    val copied: Boolean = true,
    /** File .exe game (dipakai untuk menjalankan lewat core Windows). */
    val exe: String = "",
    /** Kapan terakhir dimainkan (ms), 0 = belum pernah. */
    val lastPlayed: Long = 0L,
) {
    /** Tiap game punya domain sendiri, jadi save (localStorage) tidak saling tabrakan. */
    val host: String get() = "g$id.appassets.androidplatform.net"
    val origin: String get() = "https://$host"

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("engine", engine.name)
        .put("dir", dir)
        .put("baseDir", baseDir)
        .put("copied", copied)
        .put("exe", exe)
        .put("lastPlayed", lastPlayed)

    companion object {
        fun fromJson(o: JSONObject): Game = Game(
            id = o.getString("id"),
            name = o.optString("name", "Game"),
            engine = runCatching { Engine.valueOf(o.optString("engine")) }.getOrDefault(Engine.UNKNOWN),
            dir = o.getString("dir"),
            baseDir = o.optString("baseDir", o.getString("dir")),
            copied = o.optBoolean("copied", true),
            exe = o.optString("exe", ""),
            lastPlayed = o.optLong("lastPlayed", 0L),
        )
    }
}
