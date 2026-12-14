package com.playall.launcher

import android.app.Activity
import android.content.Intent
import com.winlator.cmod.XServerDisplayActivity
import com.winlator.cmod.container.Container
import com.winlator.cmod.container.ContainerManager
import com.winlator.cmod.core.ExeIconExtractor
import com.winlator.cmod.xenvironment.ImageFs
import java.io.File
import java.io.PrintWriter

/**
 * Jembatan PlayAll -> Winlator Ludashi (Wine + Box64 + DXVK).
 * File ini hanya ikut dikompilasi di build lengkap (lihat core/merge.py).
 */
class WindowsCoreImpl : WindowsCore {

    override fun launch(activity: Activity, exe: File): String? {
        if (!ImageFs.find(activity).isValid) {
            openSettings(activity)
            return "Core Windows perlu dipasang dulu (sekali saja, butuh beberapa menit).\n\n" +
                "Ikuti langkah di layar Winlator yang baru terbuka sampai selesai, lalu kembali ke PlayAll dan buka game-nya lagi."
        }

        val manager = ContainerManager(activity)
        val container = pickContainer(activity, manager)
        if (container == null) {
            openSettings(activity)
            return "Belum ada container Windows.\n\n" +
                "Di layar Winlator yang baru terbuka, buat 1 container (cukup pakai pengaturan bawaan), lalu kembali ke PlayAll dan buka game-nya lagi."
        }

        if (!isMapped(container, exe)) {
            return "Lokasi game ini (${exe.parent}) belum terhubung ke drive Windows.\n\n" +
                "Pindahkan folder game ke memori internal (misalnya folder Download), atau tambahkan drive untuk lokasi itu di Pengaturan Windows → container → Drives."
        }

        val winePrefix = wineHome(activity, container) + "/.wine"
        val shortcut = File(activity.cacheDir, "playall_run.desktop")
        PrintWriter(shortcut).use { w ->
            w.println("[Desktop Entry]")
            w.println("Name=" + exe.nameWithoutExtension)
            w.println("Exec=env WINEPREFIX=\"" + winePrefix + "\" wine \"" + exe.absolutePath + "\"")
            w.println("Type=Application")
            w.println("Path=" + (exe.parentFile?.absolutePath ?: ""))
            w.println("container_id:" + container.id)
        }

        activity.getSharedPreferences("playall_windows", Activity.MODE_PRIVATE)
            .edit().putInt("last_container", container.id).apply()

        val intent = Intent(activity, XServerDisplayActivity::class.java)
            .putExtra("container_id", container.id)
            .putExtra("shortcut_path", shortcut.absolutePath)
            .putExtra("shortcut_name", exe.nameWithoutExtension)
        activity.startActivity(intent)
        return null
    }

    override fun openSettings(activity: Activity) {
        activity.startActivity(Intent(activity, com.winlator.cmod.MainActivity::class.java))
    }

    override fun extractIcon(exe: File, dest: File): Boolean =
        runCatching { ExeIconExtractor.extractIcon(exe, dest) }.getOrDefault(false)

    private fun pickContainer(activity: Activity, manager: ContainerManager): Container? {
        val containers = manager.containers
        if (containers.isEmpty()) return null
        val last = activity.getSharedPreferences("playall_windows", Activity.MODE_PRIVATE).getInt("last_container", -1)
        return containers.firstOrNull { it.id == last } ?: containers.first()
    }

    /** Apakah lokasi .exe ada di salah satu drive container (misalnya F: = memori internal). */
    private fun isMapped(container: Container, exe: File): Boolean {
        val path = exe.absolutePath
        for (drive in container.drivesIterator()) {
            val target = drive.getOrNull(1)?.trimEnd('/') ?: continue
            if (target.isNotEmpty() && (path == target || path.startsWith("$target/"))) return true
        }
        return path.startsWith(container.rootDir.absolutePath)
    }

    private fun wineHome(activity: Activity, container: Container): String {
        val imagefs = File(activity.filesDir, "imagefs").absolutePath
        val root = container.rootDir.absolutePath
        return if (root.startsWith(imagefs)) root.substring(imagefs.length) else "/home/" + ImageFs.USER
    }
}
