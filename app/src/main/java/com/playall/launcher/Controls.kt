package com.playall.launcher

import android.content.Context
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Satu kontrol di layar: joystick atau tombol. Posisi x/y = pecahan lebar/tinggi layar. */
class Ctrl(
    var type: String,
    var label: String,
    var key: Int,
    var x: Float,
    var y: Float,
    var size: Float,
) {
    val isJoystick: Boolean get() = type == TYPE_JOYSTICK

    fun toJson(): JSONObject = JSONObject()
        .put("type", type).put("label", label).put("key", key)
        .put("x", x.toDouble()).put("y", y.toDouble()).put("size", size.toDouble())

    companion object {
        const val TYPE_JOYSTICK = "joystick"
        const val TYPE_BUTTON = "button"

        fun fromJson(o: JSONObject) = Ctrl(
            type = o.optString("type", TYPE_BUTTON),
            label = o.optString("label", "?"),
            key = o.optInt("key", KeyEvent.KEYCODE_Z),
            x = o.optDouble("x", 0.5).toFloat(),
            y = o.optDouble("y", 0.5).toFloat(),
            size = o.optDouble("size", 32.0).toFloat(),
        )
    }
}

/** Menyimpan susunan tombol per game. */
object ControlStore {

    /** Tombol keyboard yang bisa dipilih (nama, kode tombol Android). */
    val KEYS: List<Pair<String, Int>> = listOf(
        "Z (OK / Konfirmasi)" to KeyEvent.KEYCODE_Z,
        "X (Batal / Menu)" to KeyEvent.KEYCODE_X,
        "Enter" to KeyEvent.KEYCODE_ENTER,
        "Spasi" to KeyEvent.KEYCODE_SPACE,
        "Esc (Menu)" to KeyEvent.KEYCODE_ESCAPE,
        "Shift (Lari)" to KeyEvent.KEYCODE_SHIFT_LEFT,
        "Ctrl" to KeyEvent.KEYCODE_CTRL_LEFT,
        "Alt" to KeyEvent.KEYCODE_ALT_LEFT,
        "Tab" to KeyEvent.KEYCODE_TAB,
        "Q (Page Up)" to KeyEvent.KEYCODE_Q,
        "W (Page Down)" to KeyEvent.KEYCODE_W,
        "A" to KeyEvent.KEYCODE_A,
        "S" to KeyEvent.KEYCODE_S,
        "D" to KeyEvent.KEYCODE_D,
        "C" to KeyEvent.KEYCODE_C,
        "V" to KeyEvent.KEYCODE_V,
        "E" to KeyEvent.KEYCODE_E,
        "R" to KeyEvent.KEYCODE_R,
        "F" to KeyEvent.KEYCODE_F,
        "1" to KeyEvent.KEYCODE_1,
        "2" to KeyEvent.KEYCODE_2,
        "3" to KeyEvent.KEYCODE_3,
        "Panah Atas" to KeyEvent.KEYCODE_DPAD_UP,
        "Panah Bawah" to KeyEvent.KEYCODE_DPAD_DOWN,
        "Panah Kiri" to KeyEvent.KEYCODE_DPAD_LEFT,
        "Panah Kanan" to KeyEvent.KEYCODE_DPAD_RIGHT,
        "F5" to KeyEvent.KEYCODE_F5,
        "F9 (debug)" to KeyEvent.KEYCODE_F9,
    )

    fun keyName(code: Int): String = KEYS.firstOrNull { it.second == code }?.first ?: "Tombol $code"

    fun defaults(): MutableList<Ctrl> = mutableListOf(
        Ctrl(Ctrl.TYPE_JOYSTICK, "", 0, 0.13f, 0.70f, 75f),
        Ctrl(Ctrl.TYPE_BUTTON, "OK", KeyEvent.KEYCODE_Z, 0.90f, 0.72f, 36f),
        Ctrl(Ctrl.TYPE_BUTTON, "Batal", KeyEvent.KEYCODE_X, 0.79f, 0.84f, 30f),
        Ctrl(Ctrl.TYPE_BUTTON, "Menu", KeyEvent.KEYCODE_ESCAPE, 0.90f, 0.47f, 26f),
        Ctrl(Ctrl.TYPE_BUTTON, "Lari", KeyEvent.KEYCODE_SHIFT_LEFT, 0.79f, 0.60f, 26f),
    )

    private fun file(ctx: Context, gameId: String): File =
        File(File(ctx.filesDir, "controls").apply { mkdirs() }, "$gameId.json")

    fun load(ctx: Context, gameId: String): MutableList<Ctrl> {
        val f = file(ctx, gameId)
        if (!f.exists()) return defaults()
        return try {
            val arr = JSONArray(f.readText())
            MutableList(arr.length()) { Ctrl.fromJson(arr.getJSONObject(it)) }
        } catch (e: Exception) {
            defaults()
        }
    }

    fun save(ctx: Context, gameId: String, list: List<Ctrl>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        file(ctx, gameId).writeText(arr.toString())
    }
}
