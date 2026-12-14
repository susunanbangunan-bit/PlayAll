package com.playall.launcher

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebViewAssetLoader
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.json.JSONTokener
import java.io.File

class GameActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ID = "game_id"
    }

    private lateinit var webView: WebView
    private lateinit var game: Game
    private val cheatLib: String by lazy {
        assets.open("cheats.js").bufferedReader().use { it.readText() }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val loaded = intent.getStringExtra(EXTRA_ID)?.let { GameLibrary.get(this, it) }
        if (loaded == null) {
            Toast.makeText(this, "Game tidak ditemukan", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        game = loaded

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        hideSystemBars()

        val assetLoader = WebViewAssetLoader.Builder()
            .setDomain(game.host)
            .addPathHandler("/", GameFileHandler(File(game.dir)))
            .build()

        webView = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true      // save game MV/MZ disimpan di localStorage
            settings.databaseEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.setSupportZoom(false)
            settings.builtInZoomControls = false
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    assetLoader.shouldInterceptRequest(request.url)
            }
        }

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(webView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        if (game.engine.hasCheats) {
            val cheatButton = Button(this).apply {
                text = "CHEAT"
                textSize = 11f
                alpha = 0.55f
                setOnClickListener { showCheatMenu() }
            }
            root.addView(cheatButton, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END,
            ).apply { setMargins(0, dp(8), dp(8), 0) })
        }
        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                MaterialAlertDialogBuilder(this@GameActivity)
                    .setTitle("Keluar dari game?")
                    .setMessage("Progres yang belum disimpan di dalam game akan hilang.")
                    .setPositiveButton("Keluar") { _, _ -> finish() }
                    .setNegativeButton("Lanjut main", null)
                    .show()
            }
        })

        webView.loadUrl("${game.origin}/index.html")
    }

    // ---------------- Cheat ----------------

    private fun showCheatMenu() {
        val options = arrayOf(
            "💰 Tambah uang",
            "⭐ Naik level",
            "💪 Tambah stat (ATK, DEF, dll)",
            "❤️ Pulihkan HP & MP",
            "🎒 Semua item ×99 + senjata & armor",
            "🛡️ God mode (on/off)",
            "👻 Tembus tembok (on/off)",
            "🚫 Matikan musuh acak (on/off)",
            "🔢 Ubah variabel game",
            "🔀 Ubah switch game",
            "ℹ️ Status cheat",
        )
        MaterialAlertDialogBuilder(this)
            .setTitle("Menu Cheat")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> askText("Tambah uang", "Jumlah uang:", "100000", true) { runCheat("PlayAllCheat.gold(${it.toLongOrNull() ?: 0})") }
                    1 -> askText("Naik level", "Naik berapa level?", "10", true) { runCheat("PlayAllCheat.level(${it.toIntOrNull() ?: 1})") }
                    2 -> askText("Tambah stat", "Tambah berapa per stat? (HP/MP dapat ×10)", "50", true) { runCheat("PlayAllCheat.stats(${it.toIntOrNull() ?: 50})") }
                    3 -> runCheat("PlayAllCheat.heal()")
                    4 -> runCheat("PlayAllCheat.items()")
                    5 -> runCheat("PlayAllCheat.god()")
                    6 -> runCheat("PlayAllCheat.through()")
                    7 -> runCheat("PlayAllCheat.noEncounter()")
                    8 -> askText("Ubah variabel", "Format: nomor=nilai\nContoh: 12=500", "", false) { input ->
                        val parts = input.split("=").map { it.trim() }
                        val id = parts.getOrNull(0)?.toIntOrNull()
                        val value = parts.getOrNull(1)?.toLongOrNull()
                        if (id == null || value == null) toast("Format salah. Contoh: 12=500")
                        else runCheat("PlayAllCheat.setVar($id, $value)")
                    }
                    9 -> askText("Ubah switch", "Format: nomor=on atau nomor=off\nContoh: 5=on", "", false) { input ->
                        val parts = input.split("=").map { it.trim().lowercase() }
                        val id = parts.getOrNull(0)?.toIntOrNull()
                        val on = when (parts.getOrNull(1)) {
                            "on", "1", "true" -> true
                            "off", "0", "false" -> false
                            else -> null
                        }
                        if (id == null || on == null) toast("Format salah. Contoh: 5=on")
                        else runCheat("PlayAllCheat.setSwitch($id, $on)")
                    }
                    10 -> runCheat("PlayAllCheat.status()")
                }
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun runCheat(call: String) {
        val script = "$cheatLib\n;(function(){ try { return $call; } catch (e) { return 'Cheat gagal: ' + e.message; } })();"
        webView.evaluateJavascript(script) { raw ->
            val msg = try {
                JSONTokener(raw).nextValue()?.toString()
            } catch (e: Exception) {
                raw
            }
            if (!msg.isNullOrBlank() && msg != "null") toast(msg)
        }
    }

    private fun askText(title: String, message: String, default: String, numeric: Boolean, onOk: (String) -> Unit) {
        val input = EditText(this).apply {
            setText(default)
            setSelection(default.length)
            inputType = if (numeric) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED else InputType.TYPE_CLASS_TEXT
        }
        val box = LinearLayout(this).apply {
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setMessage(message)
            .setView(box)
            .setPositiveButton("OK") { _, _ -> onOk(input.text.toString().trim()) }
            .setNegativeButton("Batal", null)
            .show()
    }

    // ---------------- Lain-lain ----------------

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onPause() {
        super.onPause()
        if (::webView.isInitialized) webView.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized) webView.onResume()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }
}
