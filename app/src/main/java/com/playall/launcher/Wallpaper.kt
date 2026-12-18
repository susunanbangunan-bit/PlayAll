package com.playall.launcher

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.drawable.GradientDrawable
import android.widget.ImageView
import java.io.File

/** Wallpaper layar utama: gradasi bawaan atau gambar dari galeri. */
object Wallpaper {

    data class Preset(val name: String, val top: Int, val bottom: Int)

    val PRESETS = listOf(
        Preset("Gelap konsol", 0xFF141822.toInt(), 0xFF0B0C10.toInt()),
        Preset("Ungu malam", 0xFF2A1B5C.toInt(), 0xFF0D0D1A.toInt()),
        Preset("Biru laut", 0xFF0B3D91.toInt(), 0xFF06122B.toInt()),
        Preset("Merah senja", 0xFF7A1F3D.toInt(), 0xFF1A0A12.toInt()),
        Preset("Hijau hutan", 0xFF0F4D38.toInt(), 0xFF07140F.toInt()),
        Preset("Hitam polos", 0xFF121218.toInt(), 0xFF121218.toInt()),
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    fun customFile(ctx: Context) = File(ctx.filesDir, "wallpaper.img")

    fun setPreset(ctx: Context, index: Int) {
        prefs(ctx).edit().putString("wallpaper", "preset:$index").apply()
    }

    fun setCustom(ctx: Context) {
        prefs(ctx).edit().putString("wallpaper", "custom").apply()
    }

    fun apply(ctx: Context, view: ImageView) {
        val value = prefs(ctx).getString("wallpaper", "preset:0") ?: "preset:0"
        if (value == "custom") {
            val f = customFile(ctx)
            if (f.exists()) {
                val metrics = ctx.resources.displayMetrics
                val target = maxOf(metrics.widthPixels, metrics.heightPixels)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.absolutePath, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= target) sample *= 2
                val bmp = BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
                if (bmp != null) {
                    view.scaleType = ImageView.ScaleType.CENTER_CROP
                    view.setImageBitmap(bmp)
                    return
                }
            }
        }
        val index = value.removePrefix("preset:").toIntOrNull()?.coerceIn(0, PRESETS.lastIndex) ?: 0
        val p = PRESETS[index]
        view.setImageDrawable(null)
        view.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(p.top, p.bottom))
    }

    fun bootAnimationEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("boot_anim", true)

    fun setBootAnimation(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("boot_anim", on).apply()
    }
}
