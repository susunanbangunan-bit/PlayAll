package com.playall.launcher

import android.app.Activity
import android.content.Context
import java.io.File

/**
 * Core Windows (Wine + Box64 + DXVK) untuk menjalankan game PC.
 * Implementasinya (WindowsCoreImpl) hanya ada di build lengkap yang digabung dengan Winlator.
 * Di build "Lite", core ini tidak ada dan [WindowsCores.impl] bernilai null.
 */
interface WindowsCore {
    /**
     * Jalankan file .exe. [controls] = tombol layar: "wasd", "arrows", "gamepad", atau "none".
     * Mengembalikan pesan kalau belum bisa (misalnya perlu setup dulu), atau null kalau berhasil.
     */
    fun launch(activity: Activity, exe: File, controls: String): String?

    /** Buka pengaturan Winlator (container, driver GPU, Box64, dll). */
    fun openSettings(activity: Activity)

    /** Ambil ikon dari file .exe. */
    fun extractIcon(exe: File, dest: File): Boolean
}

object WindowsCores {
    val impl: WindowsCore? by lazy {
        runCatching {
            Class.forName("com.playall.launcher.WindowsCoreImpl").getDeclaredConstructor().newInstance() as WindowsCore
        }.getOrNull()
    }

    val available: Boolean get() = impl != null

    private val NOT_GAME = listOf(
        "unins", "setup", "install", "config", "crashhandler", "crashreport", "notification_helper",
        "vc_redist", "vcredist", "dxsetup", "dxwebsetup", "update", "patch", "launcherhelper", "uninstall",
    )

    /** Cari .exe utama game di sebuah folder (yang paling besar dan bukan installer/uninstaller). */
    fun findExe(dir: File): File? {
        val candidates = (dir.listFiles().orEmpty().toList() + dir.listFiles().orEmpty().filter { it.isDirectory }
            .flatMap { it.listFiles().orEmpty().toList() })
            .filter { it.isFile && it.extension.equals("exe", true) }
            .filter { f -> NOT_GAME.none { f.name.lowercase().contains(it) } }
        return candidates.maxByOrNull { it.length() }
    }

    val CONTROL_OPTIONS = listOf(
        "wasd" to "Keyboard WASD + mouse (game PC umum)",
        "arrows" to "Panah + Z/X/Esc (RPG Maker, Ren'Py, game RPG)",
        "gamepad" to "Gamepad Xbox (game yang mendukung controller)",
        "none" to "Tanpa tombol layar (sentuh = mouse)",
    )

    fun controlsFor(ctx: Context, game: Game): String {
        val saved = ctx.getSharedPreferences("game_${game.id}", Context.MODE_PRIVATE).getString("win_controls", null)
        if (saved != null) return saved
        return when (game.engine) {
            Engine.RPGM_2K, Engine.RPGM_XP, Engine.RPGM_VX, Engine.RPGM_VXACE, Engine.RPGM_MV, Engine.RPGM_MZ, Engine.RENPY -> "arrows"
            else -> "wasd"
        }
    }

    fun setControls(ctx: Context, game: Game, value: String) {
        ctx.getSharedPreferences("game_${game.id}", Context.MODE_PRIVATE).edit().putString("win_controls", value).apply()
    }

    fun exeFor(ctx: Context, game: Game): File? {
        if (game.exe.isNotEmpty()) File(game.exe).takeIf { it.isFile }?.let { return it }
        return findExe(File(game.dir)) ?: findExe(File(game.baseDir))
    }
}
