package com.playall.launcher

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import java.io.File

/** Izin "Akses semua file" supaya game bisa dibaca langsung dari foldernya. */
object StorageAccess {

    fun has(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) {
            Environment.isExternalStorageManager()
        } else {
            ctx.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

    fun request(activity: Activity) {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                activity.startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                        .setData(Uri.parse("package:${activity.packageName}"))
                )
            } catch (e: Exception) {
                activity.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            activity.requestPermissions(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE),
                42,
            )
        }
    }

    /** Memori internal + kartu SD (kalau ada). */
    fun roots(ctx: Context): List<File> {
        val result = linkedSetOf<File>()
        @Suppress("DEPRECATION")
        result.add(Environment.getExternalStorageDirectory())
        ctx.getExternalFilesDirs(null).filterNotNull().forEach { appDir ->
            val path = appDir.absolutePath
            val idx = path.indexOf("/Android/")
            if (idx > 0) result.add(File(path.substring(0, idx)))
        }
        return result.filter { it.canRead() }
    }
}
