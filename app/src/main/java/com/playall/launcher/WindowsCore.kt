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
    /** Jalankan file .exe. Mengembalikan pesan kalau belum bisa (misalnya perlu setup dulu), atau null kalau berhasil. */
    fun launch(activity: Activity, exe: File): String?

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

    fun exeFor(ctx: Context, game: Game): File? {
        if (game.exe.isNotEmpty()) File(game.exe).takeIf { it.isFile }?.let { return it }
        return findExe(File(game.dir)) ?: findExe(File(game.baseDir))
    }
}
