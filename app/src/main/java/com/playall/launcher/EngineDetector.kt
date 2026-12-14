package com.playall.launcher

import org.json.JSONObject
import java.io.File

/**
 * Mengenali engine game dari file "penanda" khas tiap engine.
 * Mencari sampai 5 tingkat folder ke dalam, karena game sering
 * berada di dalam subfolder (misalnya NamaGame/www/index.html).
 */
object EngineDetector {

    fun detect(base: File, maxDepth: Int = 5): Pair<Engine, File> {
        var level = listOf(base)
        repeat(maxDepth) {
            for (dir in level) {
                val engine = check(dir)
                if (engine != null) return engine to dir
            }
            level = level.flatMap { d ->
                d.listFiles()
                    ?.filter { it.isDirectory && !it.name.startsWith(".") && it.name != "__MACOSX" }
                    .orEmpty()
            }
            if (level.isEmpty()) return Engine.UNKNOWN to base
        }
        return Engine.UNKNOWN to base
    }

    private fun lowerNames(dir: File?): Set<String> =
        dir?.list()?.map { it.lowercase() }?.toSet().orEmpty()

    private fun subDir(dir: File, name: String): File? =
        dir.listFiles()?.firstOrNull { it.isDirectory && it.name.equals(name, ignoreCase = true) }

    private fun check(dir: File): Engine? {
        val names = lowerNames(dir)
        if (names.isEmpty()) return null
        fun has(n: String) = n in names
        fun hasExt(vararg ext: String) = names.any { n -> ext.any { n.endsWith(it) } }

        // RPG Maker MV / MZ (berbasis HTML5)
        val js = lowerNames(subDir(dir, "js"))
        if ("rmmz_core.js" in js) return Engine.RPGM_MZ
        if ("rpg_core.js" in js) return Engine.RPGM_MV

        // RPG Maker 2000 / 2003
        if (has("rpg_rt.ldb") || has("rpg_rt.lmt")) return Engine.RPGM_2K

        // RPG Maker XP / VX / VX Ace
        val data = lowerNames(subDir(dir, "data"))
        if (hasExt(".rgss3a") || data.any { it.endsWith(".rvdata2") }) return Engine.RPGM_VXACE
        if (hasExt(".rgss2a") || data.any { it.endsWith(".rvdata") }) return Engine.RPGM_VX
        if (hasExt(".rgssad") || data.any { it.endsWith(".rxdata") }) return Engine.RPGM_XP

        // Ren'Py
        if (subDir(dir, "renpy") != null) return Engine.RENPY
        val gameFolder = lowerNames(subDir(dir, "game"))
        if (gameFolder.any { it.endsWith(".rpa") || it.endsWith(".rpyc") || it.endsWith(".rpy") }) {
            return Engine.RENPY
        }

        // Godot
        if (hasExt(".pck")) return Engine.GODOT

        // Unity
        if (has("unityplayer.dll")) return Engine.UNITY
        val unityData = dir.listFiles()?.any {
            it.isDirectory && it.name.endsWith("_Data") && File(it, "globalgamemanagers").exists()
        } == true
        if (unityData) return Engine.UNITY

        // HTML5 biasa
        if (has("index.html")) return Engine.HTML

        return null
    }

    /** Ambil judul asli game kalau ada. */
    fun readTitle(engine: Engine, root: File): String? = try {
        when (engine) {
            Engine.RPGM_MV, Engine.RPGM_MZ -> {
                val dataDir = subDir(root, "data")
                val sys = dataDir?.listFiles()?.firstOrNull { it.name.equals("System.json", true) }
                if (sys != null) {
                    JSONObject(sys.readText().removePrefix("﻿"))
                        .optString("gameTitle").trim().takeIf { it.isNotEmpty() }
                } else null
            }
            Engine.HTML -> {
                val html = File(root, "index.html").readText()
                Regex("<title>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(html)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
            }
            else -> null
        }
    } catch (e: Exception) {
        null
    }
}
