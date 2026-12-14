package com.playall.launcher

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File

/**
 * Penjelajah file sederhana: pilih file .exe (atau index.html / .zip) game.
 * Mengembalikan path file yang dipilih ke MainActivity.
 */
class FileBrowserActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PATH = "path"
        private const val PREFS = "browser"
        private const val KEY_LAST = "last_dir"
        val PICKABLE = setOf("exe", "html", "htm", "zip")
    }

    private lateinit var pathText: TextView
    private lateinit var list: RecyclerView
    private var current: File = File("/")
    private var roots: List<File> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        roots = StorageAccess.roots(this)
        val last = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_LAST, null)?.let { File(it) }
        current = if (last != null && last.isDirectory && last.canRead()) last else roots.firstOrNull() ?: File("/")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(16), dp(12), dp(12))
        }
        root.addView(TextView(this).apply {
            text = "Pilih file .exe game"
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        pathText = TextView(this).apply {
            textSize = 12f
            setTextColor(0xFF9A9AB0.toInt())
            setPadding(0, dp(4), 0, dp(8))
        }
        root.addView(pathText)

        list = RecyclerView(this).apply { layoutManager = LinearLayoutManager(this@FileBrowserActivity) }
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val bar = LinearLayout(this).apply { setPadding(0, dp(8), 0, 0) }
        bar.addView(MaterialButton(this).apply {
            text = "Penyimpanan"
            setOnClickListener { chooseRoot() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        bar.addView(MaterialButton(this).apply {
            text = "Batal"
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        root.addView(bar)
        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val parent = current.parentFile
                if (roots.any { it.absolutePath == current.absolutePath } || parent == null || !parent.canRead()) finish()
                else show(parent)
            }
        })

        show(current)
    }

    private fun show(dir: File) {
        current = dir
        pathText.text = dir.absolutePath
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_LAST, dir.absolutePath).apply()

        val entries = dir.listFiles()
            ?.filter { !it.name.startsWith(".") && (it.isDirectory || it.extension.lowercase() in PICKABLE) }
            ?.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
            .orEmpty()

        val items = mutableListOf<Pair<String, () -> Unit>>()
        val parent = dir.parentFile
        if (parent != null && parent.canRead() && roots.none { it.absolutePath == dir.absolutePath }) {
            items.add("⬆️  ..  (folder atas)" to { show(parent) })
        }
        for (f in entries) {
            if (f.isDirectory) {
                items.add("📁  ${f.name}" to { show(f) })
            } else {
                val icon = when (f.extension.lowercase()) {
                    "exe" -> "🎮"
                    "zip" -> "🗜️"
                    else -> "🌐"
                }
                items.add("$icon  ${f.name}" to { pick(f) })
            }
        }
        if (items.isEmpty()) items.add("(folder kosong)" to {})
        list.adapter = SimpleAdapter(items)
        list.scrollToPosition(0)
    }

    private fun pick(file: File) {
        setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_PATH, file.absolutePath))
        finish()
    }

    private fun chooseRoot() {
        val labels = roots.mapIndexed { i, f -> if (i == 0) "Memori internal" else "Kartu SD (${f.name})" }
        MaterialAlertDialogBuilder(this)
            .setTitle("Pilih penyimpanan")
            .setItems(labels.toTypedArray()) { _, which -> show(roots[which]) }
            .show()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private class SimpleAdapter(private val items: List<Pair<String, () -> Unit>>) :
        RecyclerView.Adapter<SimpleAdapter.Holder>() {

        class Holder(val text: TextView) : RecyclerView.ViewHolder(text)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val d = parent.resources.displayMetrics.density
            val tv = TextView(parent.context).apply {
                textSize = 15f
                setTextColor(Color.WHITE)
                setPadding((12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt())
                isClickable = true
                isFocusable = true
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                )
            }
            return Holder(tv)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val (label, action) = items[position]
            holder.text.text = label
            holder.text.setOnClickListener { action() }
        }
    }
}
