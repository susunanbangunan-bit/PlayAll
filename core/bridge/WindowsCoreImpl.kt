package com.playall.launcher

import android.app.Activity
import android.content.Intent
import com.winlator.cmod.XServerDisplayActivity
import com.winlator.cmod.container.Container
import com.winlator.cmod.container.ContainerManager
import com.winlator.cmod.core.ExeIconExtractor
import com.winlator.cmod.inputcontrols.InputControlsManager
import com.winlator.cmod.xenvironment.ImageFs
import java.io.File
import java.io.PrintWriter
import org.json.JSONArray
import org.json.JSONObject

/**
 * Jembatan PlayAll -> Winlator Ludashi (Wine + Box64 + DXVK).
 * File ini hanya ikut dikompilasi di build lengkap (lihat core/merge.py).
 */
class WindowsCoreImpl : WindowsCore {

    override fun launch(activity: Activity, exe: File, controls: String): String? {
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
            val profileId = profileFor(activity, controls)
            if (profileId != null) {
                w.println()
                w.println("[Extra Data]")
                w.println("controlsProfile=$profileId")
            }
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

    // ---------------- Tombol layar (profil kontrol Winlator) ----------------

    /** Profil kontrol buatan PlayAll ditulis ke folder profil Winlator kalau belum ada. */
    private fun profileFor(activity: Activity, controls: String): Int? {
        val dir = InputControlsManager.getProfilesDir(activity)
        return when (controls) {
            "wasd" -> { writeProfile(dir, 900, "PlayAll WASD (keyboard)", WASD); 900 }
            "arrows" -> { writeProfile(dir, 901, "PlayAll Panah (RPG)", ARROWS); 901 }
            "gamepad" -> 3 // "Virtual Gamepad" bawaan Winlator (tombol Xbox)
            else -> null
        }
    }

    private fun writeProfile(dir: File, id: Int, name: String, elements: List<El>) {
        val file = File(dir, "controls-$id.icp")
        if (file.exists()) return // jangan timpa kalau sudah diedit di Winlator
        val arr = JSONArray()
        for (e in elements) {
            val bindings = JSONArray()
            e.bindings.forEach { bindings.put(it) }
            while (bindings.length() < 4) bindings.put("NONE")
            arr.put(
                JSONObject()
                    .put("type", e.type).put("shape", e.shape).put("bindings", bindings)
                    .put("scale", e.scale.toDouble()).put("x", e.x.toDouble()).put("y", e.y.toDouble())
                    .put("toggleSwitch", false).put("text", e.text).put("iconId", 0)
            )
        }
        file.writeText(JSONObject().put("id", id).put("name", name).put("cursorSpeed", 1).put("elements", arr).toString())
    }

    private class El(val type: String, val shape: String, val bindings: List<String>, val text: String, val x: Float, val y: Float, val scale: Float)

    private companion object {
        fun btn(key: String, text: String, x: Float, y: Float, scale: Float = 0.85f, shape: String = "CIRCLE") =
            El("BUTTON", shape, listOf(key), text, x, y, scale)

        /** Game PC umum: WASD + mouse + tombol yang sering dipakai. */
        val WASD = listOf(
            El("STICK", "CIRCLE", listOf("KEY_W", "KEY_D", "KEY_S", "KEY_A"), "", 0.13f, 0.74f, 1.0f),
            El("D_PAD", "CIRCLE", listOf("KEY_UP", "KEY_RIGHT", "KEY_DOWN", "KEY_LEFT"), "", 0.33f, 0.82f, 0.6f),
            btn("KEY_SPACE", "Spasi", 0.88f, 0.82f, 0.95f),
            btn("KEY_E", "E", 0.79f, 0.72f),
            btn("KEY_F", "F", 0.88f, 0.62f),
            btn("KEY_R", "R", 0.70f, 0.82f),
            btn("KEY_Q", "Q", 0.70f, 0.62f),
            btn("KEY_SHIFT_L", "Shift", 0.10f, 0.45f, 0.8f),
            btn("KEY_CTRL_L", "Ctrl", 0.22f, 0.50f, 0.7f),
            btn("MOUSE_LEFT_BUTTON", "Klik", 0.86f, 0.22f, 1.0f, "RECT"),
            btn("MOUSE_RIGHT_BUTTON", "Klik2", 0.72f, 0.22f, 0.9f, "RECT"),
            btn("KEY_ESC", "Esc", 0.47f, 0.92f, 0.7f, "ROUND_RECT"),
            btn("KEY_ENTER", "Enter", 0.56f, 0.92f, 0.7f, "ROUND_RECT"),
            btn("KEY_TAB", "Tab", 0.38f, 0.92f, 0.7f, "ROUND_RECT"),
        )

        /** RPG Maker XP/VX/Ace/2000, Ren'Py, game RPG: panah + Z/X/Esc/Shift. */
        val ARROWS = listOf(
            El("D_PAD", "CIRCLE", listOf("KEY_UP", "KEY_RIGHT", "KEY_DOWN", "KEY_LEFT"), "", 0.14f, 0.74f, 1.0f),
            btn("KEY_Z", "OK", 0.88f, 0.80f, 1.0f),
            btn("KEY_X", "Batal", 0.78f, 0.88f, 0.85f),
            btn("KEY_ESC", "Menu", 0.90f, 0.58f, 0.75f),
            btn("KEY_SHIFT_L", "Lari", 0.78f, 0.66f, 0.75f),
            btn("KEY_Q", "Q", 0.10f, 0.42f, 0.7f),
            btn("KEY_W", "W", 0.20f, 0.42f, 0.7f),
            btn("KEY_ENTER", "Enter", 0.56f, 0.92f, 0.7f, "ROUND_RECT"),
            btn("KEY_SPACE", "Spasi", 0.46f, 0.92f, 0.7f, "ROUND_RECT"),
            btn("KEY_CTRL_L", "Ctrl", 0.36f, 0.92f, 0.7f, "ROUND_RECT"),
            btn("MOUSE_LEFT_BUTTON", "Klik", 0.86f, 0.22f, 0.9f, "RECT"),
        )
    }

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
