package com.playall.launcher

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebStorage
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var adapter: GameAdapter
    private lateinit var emptyText: TextView

    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) runImport { it.fromTree(uri) }
    }

    private val pickZip = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runImport { it.fromZip(uri) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(16))
        }

        root.addView(TextView(this).apply {
            text = "PlayAll"
            textSize = 28f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        root.addView(TextView(this).apply {
            text = "RPG Maker • Ren'Py • Godot • HTML5"
            textSize = 13f
            setTextColor(0xFF9A9AB0.toInt())
            setPadding(0, 0, 0, dp(12))
        })

        emptyText = TextView(this).apply {
            text = "Belum ada game.\n\nTekan \"+ Folder\" untuk memilih folder game,\natau \"+ ZIP\" untuk file game berbentuk ZIP.\n\nGame yang sudah bisa dimainkan:\nRPG Maker MV, RPG Maker MZ, dan game HTML5."
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(0xFFB0B0C0.toInt())
        }

        val list = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
        }
        adapter = GameAdapter(onClick = ::openGame, onLongClick = ::showGameOptions)
        list.adapter = adapter

        val content = android.widget.FrameLayout(this)
        content.addView(list, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        content.addView(emptyText, android.widget.FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER,
        ))
        root.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, 0)
        }
        buttons.addView(MaterialButton(this).apply {
            text = "+ Folder"
            setOnClickListener { pickFolder.launch(null) }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        buttons.addView(MaterialButton(this).apply {
            text = "+ ZIP"
            setOnClickListener {
                pickZip.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
            }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        root.addView(buttons)

        setContentView(root)
        refresh()
    }

    private fun refresh() {
        val games = GameLibrary.all(this)
        adapter.submit(games)
        emptyText.visibility = if (games.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun openGame(game: Game) {
        if (game.engine.supported) {
            startActivity(Intent(this, GameActivity::class.java).putExtra(GameActivity.EXTRA_ID, game.id))
        } else {
            MaterialAlertDialogBuilder(this)
                .setTitle("${game.engine.label} belum didukung")
                .setMessage("Game ini sudah tersimpan dan akan bisa dimainkan setelah core-nya ditambahkan.\n\n${game.engine.roadmap}")
                .setPositiveButton("OK", null)
                .show()
        }
    }

    private fun showGameOptions(game: Game) {
        MaterialAlertDialogBuilder(this)
            .setTitle(game.name)
            .setItems(arrayOf("Ganti nama", "Hapus game")) { _, which ->
                when (which) {
                    0 -> renameGame(game)
                    1 -> confirmDelete(game)
                }
            }
            .show()
    }

    private fun renameGame(game: Game) {
        val input = EditText(this).apply { setText(game.name); setSelection(game.name.length) }
        val box = LinearLayout(this).apply {
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Ganti nama")
            .setView(box)
            .setPositiveButton("Simpan") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    GameLibrary.rename(this, game.id, name)
                    refresh()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun confirmDelete(game: Game) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Hapus ${game.name}?")
            .setMessage("File game dan save game-nya di aplikasi ini akan dihapus. File asli di penyimpananmu tidak ikut terhapus.")
            .setPositiveButton("Hapus") { _, _ ->
                executor.execute {
                    File(game.baseDir).deleteRecursively()
                    GameLibrary.remove(this, game.id)
                    runOnUiThread {
                        WebStorage.getInstance().deleteOrigin(game.origin)
                        refresh()
                    }
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun runImport(block: (Importer) -> Game) {
        val status = TextView(this).apply {
            text = "Menyalin file..."
            setPadding(dp(24), dp(16), dp(24), dp(8))
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Mengimpor game")
            .setView(status)
            .setCancelable(false)
            .show()

        executor.execute {
            val result = runCatching {
                block(Importer(this) { n -> runOnUiThread { status.text = "Menyalin file... ($n file)" } })
            }
            runOnUiThread {
                dialog.dismiss()
                refresh()
                result.onSuccess { g ->
                    val note = if (g.engine.supported) "siap dimainkan!" else "tersimpan, tapi engine-nya belum didukung."
                    Toast.makeText(this, "${g.name} (${g.engine.label}) $note", Toast.LENGTH_LONG).show()
                }.onFailure { e ->
                    MaterialAlertDialogBuilder(this)
                        .setTitle("Gagal impor")
                        .setMessage(e.message ?: e.toString())
                        .setPositiveButton("OK", null)
                        .show()
                }
            }
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
