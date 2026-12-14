package com.playall.launcher

import android.annotation.SuppressLint
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.json.JSONTokener
import java.io.File

class GameActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ID = "game_id"
    }

    private lateinit var webView: WebView
    private lateinit var controlsView: ControlsView
    private lateinit var menuButton: TextView
    private lateinit var editBar: LinearLayout
    private lateinit var game: Game
    private lateinit var prefs: SharedPreferences
    private var documentStartHandler: ScriptHandler? = null

    private val cheatLib: String by lazy { readAsset("cheats.js") }
    private val patchLib: String by lazy { readAsset("patch.js") }

    /** "fit" = ukuran asli (pas layar, tidak gepeng), "720"/"1080"/"1440", atau "stretch". */
    private var displayMode: String
        get() = prefs.getString("display_mode", "fit") ?: "fit"
        set(v) = prefs.edit().putString("display_mode", v).apply()

    private var controlsVisible: Boolean
        get() = prefs.getBoolean("controls_visible", game.engine.hasCheats)
        set(v) = prefs.edit().putBoolean("controls_visible", v).apply()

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
        prefs = getSharedPreferences("game_${game.id}", MODE_PRIVATE)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        hideSystemBars()

        val assetLoader = WebViewAssetLoader.Builder()
            .setDomain(game.host)
            .addPathHandler("/", GameFileHandler(File(game.dir), patchOverlays()))
            .build()

        webView = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            isFocusable = true
            isFocusableInTouchMode = true
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true      // save game MV/MZ disimpan di localStorage
            settings.databaseEnabled = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE  // file terjemahan baru langsung terbaca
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

                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    view.evaluateJavascript(patchScript(), null)
                    view.evaluateJavascript("PlayAllPatch.setMode('$displayMode')", null)
                }
            }
        }

        // Perbaikan suara & layar penuh dipasang sejak awal halaman dimuat (kalau WebView mendukung).
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            documentStartHandler = runCatching {
                WebViewCompat.addDocumentStartJavaScript(webView, patchScript(), setOf(game.origin))
            }.getOrNull()
        }

        controlsView = ControlsView(this) { code, down -> sendKey(code, down) }.apply {
            controls = ControlStore.load(this@GameActivity, game.id)
            opacity = prefs.getFloat("opacity", 0.6f)
            visibility = if (controlsVisible) View.VISIBLE else View.GONE
            onEditTap = { editControl(it) }
            onLayoutChanged = { saveControls() }
        }

        menuButton = TextView(this).apply {
            text = "☰"
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            alpha = 0.6f
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(0x99000000.toInt())
            }
            setOnClickListener { showMainMenu() }
        }

        editBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(0xCC000000.toInt())
            }
            setPadding(dp(8), dp(4), dp(8), dp(4))
            addView(barButton("+ Tombol") { addButton() })
            addView(barButton("Reset") { resetControls() })
            addView(barButton("Selesai") { setEditMode(false) })
        }

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        root.addView(webView, FrameLayout.LayoutParams(match, match))
        root.addView(controlsView, FrameLayout.LayoutParams(match, match))
        root.addView(menuButton, FrameLayout.LayoutParams(dp(42), dp(42), Gravity.TOP or Gravity.END).apply {
            setMargins(0, dp(8), dp(8), 0)
        })
        root.addView(editBar, FrameLayout.LayoutParams(wrap, wrap, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            setMargins(0, dp(8), 0, 0)
        })
        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (controlsView.editMode) {
                    setEditMode(false)
                    return
                }
                confirmExit()
            }
        })

        webView.loadUrl("${game.origin}/index.html")
        webView.requestFocus()
    }

    /** Bahasa yang "dilaporkan" ke game. Banyak game multi-bahasa memilih bahasa dari sini. */
    private var gameLanguage: String
        get() = prefs.getString("language", "en-US") ?: "en-US"
        set(v) = prefs.edit().putString("language", v).apply()

    private val languages = listOf(
        "en-US" to "English",
        "id-ID" to "Bahasa Indonesia",
        "ja-JP" to "日本語 (Jepang)",
        "zh-CN" to "中文 (China)",
        "ko-KR" to "한국어 (Korea)",
    )

    private fun patchScript() = "window.__PA_MODE = '$displayMode'; window.__PA_LANG = '$gameLanguage';\n$patchLib"

    /**
     * Untuk game yang dibongkar dari .exe: patch terjemahan biasanya ditaruh di sebelah .exe
     * (misalnya folder www/ atau data/). File-file itu didahulukan daripada hasil bongkaran.
     */
    private fun patchOverlays(): List<File> {
        val base = File(game.baseDir)
        if (!base.name.endsWith("_PlayAll")) return emptyList()
        val exeFolder = base.parentFile ?: return emptyList()
        val rel = File(game.dir).absolutePath.removePrefix(base.absolutePath).trim('/')
        val candidates = mutableListOf<File>()
        if (rel.isNotEmpty()) {
            candidates += File(exeFolder, rel)
            if (rel.contains('/')) candidates += File(exeFolder, rel.substringAfter('/'))
            if (File(rel).name.equals("www", ignoreCase = true)) candidates += File(exeFolder, "www")
        } else {
            candidates += exeFolder
        }
        return candidates.filter { it.isDirectory }.distinct()
    }

    private fun readAsset(name: String) = assets.open(name).bufferedReader().use { it.readText() }

    // ---------------- Tombol keyboard ke game ----------------

    /**
     * Tombol layar -> game. Dikirim lewat JavaScript (PlayAllKey di patch.js), karena WebView
     * tidak selalu meneruskan tombol huruf (Z, X, W, A, S, D, dll) dari KeyEvent buatan ke game.
     * Kalau patch.js belum siap, dipakai cara lama (KeyEvent Android).
     */
    private fun sendKey(code: Int, down: Boolean) {
        val js = jsKeyOf(code)
        if (js == null) {
            sendNativeKey(code, down)
            return
        }
        val (keyCode, key, keyName) = js
        val safeKey = key.replace("\\", "\\\\").replace("'", "\\'")
        webView.evaluateJavascript(
            "window.PlayAllKey ? PlayAllKey($keyCode, '$safeKey', '$keyName', $down) : 'missing'"
        ) { result ->
            if (result != null && result.contains("missing")) sendNativeKey(code, down)
        }
    }

    private fun sendNativeKey(code: Int, down: Boolean) {
        val now = SystemClock.uptimeMillis()
        val action = if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
        val meta = if (code == KeyEvent.KEYCODE_SHIFT_LEFT && down) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0
        if (!webView.hasFocus()) webView.requestFocus()
        webView.dispatchKeyEvent(KeyEvent(now, now, action, code, 0, meta))
    }

    /** Kode tombol Android -> (keyCode DOM, key, code). */
    private fun jsKeyOf(code: Int): Triple<Int, String, String>? = when (code) {
        in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> {
            val ch = 'a' + (code - KeyEvent.KEYCODE_A)
            Triple(65 + (code - KeyEvent.KEYCODE_A), ch.toString(), "Key" + ch.uppercaseChar())
        }
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> {
            val n = code - KeyEvent.KEYCODE_0
            Triple(48 + n, n.toString(), "Digit$n")
        }
        KeyEvent.KEYCODE_ENTER -> Triple(13, "Enter", "Enter")
        KeyEvent.KEYCODE_SPACE -> Triple(32, " ", "Space")
        KeyEvent.KEYCODE_ESCAPE -> Triple(27, "Escape", "Escape")
        KeyEvent.KEYCODE_SHIFT_LEFT -> Triple(16, "Shift", "ShiftLeft")
        KeyEvent.KEYCODE_CTRL_LEFT -> Triple(17, "Control", "ControlLeft")
        KeyEvent.KEYCODE_ALT_LEFT -> Triple(18, "Alt", "AltLeft")
        KeyEvent.KEYCODE_TAB -> Triple(9, "Tab", "Tab")
        KeyEvent.KEYCODE_DPAD_UP -> Triple(38, "ArrowUp", "ArrowUp")
        KeyEvent.KEYCODE_DPAD_DOWN -> Triple(40, "ArrowDown", "ArrowDown")
        KeyEvent.KEYCODE_DPAD_LEFT -> Triple(37, "ArrowLeft", "ArrowLeft")
        KeyEvent.KEYCODE_DPAD_RIGHT -> Triple(39, "ArrowRight", "ArrowRight")
        KeyEvent.KEYCODE_F5 -> Triple(116, "F5", "F5")
        KeyEvent.KEYCODE_F9 -> Triple(120, "F9", "F9")
        else -> null
    }

    // ---------------- Menu utama ----------------

    private fun showMainMenu() {
        val items = mutableListOf<Pair<String, () -> Unit>>()
        if (game.engine.hasCheats) items += "⚡ Cheat" to { showCheatMenu() }
        items += "🖥️ Ukuran layar: ${modeLabel(displayMode)}" to { chooseDisplayMode() }
        items += "🌐 Bahasa game: ${languages.firstOrNull { it.first == gameLanguage }?.second ?: gameLanguage}" to { chooseLanguage() }
        items += (if (controlsVisible) "🎮 Sembunyikan tombol panah & tombol" else "🎮 Tampilkan tombol panah & tombol") to { toggleControls() }
        items += "✏️ Edit tombol" to { setEditMode(true) }
        items += "🔆 Transparansi tombol" to { askOpacity() }
        items += "🚪 Keluar game" to { confirmExit() }

        MaterialAlertDialogBuilder(this)
            .setTitle(game.name)
            .setItems(items.map { it.first }.toTypedArray()) { _, which -> items[which].second() }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun chooseLanguage() {
        val current = languages.indexOfFirst { it.first == gameLanguage }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle("Bahasa game")
            .setSingleChoiceItems(languages.map { it.second }.toTypedArray(), current) { dialog, which ->
                dialog.dismiss()
                val picked = languages[which].first
                if (picked == gameLanguage) return@setSingleChoiceItems
                gameLanguage = picked
                MaterialAlertDialogBuilder(this)
                    .setTitle("Muat ulang game?")
                    .setMessage("Bahasa baru dipakai setelah game dimuat ulang. Progres yang belum disimpan akan hilang.")
                    .setPositiveButton("Muat ulang") { _, _ -> reloadGame() }
                    .setNegativeButton("Nanti", null)
                    .show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun reloadGame() {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            // pasang ulang skrip dengan bahasa baru
            documentStartHandler?.remove()
            documentStartHandler = runCatching {
                WebViewCompat.addDocumentStartJavaScript(webView, patchScript(), setOf(game.origin))
            }.getOrNull()
        }
        webView.reload()
    }

    private fun modeLabel(mode: String) = when (mode) {
        "720" -> "720p (HD)"
        "1080" -> "1080p (Full HD)"
        "1440" -> "2K (1440p)"
        "stretch" -> "Penuh (stretch)"
        else -> "Asli (pas layar)"
    }

    /** Hanya resolusi yang muat di layar HP/tablet ini yang ditampilkan. */
    private fun chooseDisplayMode() {
        val m = resources.displayMetrics
        val screenShort = minOf(m.widthPixels, m.heightPixels)
        val modes = mutableListOf("fit")
        for (h in listOf("720", "1080", "1440")) if (h.toInt() <= screenShort + 8) modes += h
        modes += "stretch"
        val labels = modes.map {
            when (it) {
                "fit" -> "Asli (pas layar, tidak gepeng)"
                "stretch" -> "Penuh (stretch, bisa gepeng)"
                else -> modeLabel(it)
            }
        }.toTypedArray()
        val current = modes.indexOf(displayMode).coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle("Ukuran layar (layarmu ${maxOf(m.widthPixels, m.heightPixels)}×$screenShort)")
            .setSingleChoiceItems(labels, current) { dialog, which ->
                displayMode = modes[which]
                webView.evaluateJavascript("window.PlayAllPatch && PlayAllPatch.setMode('${modes[which]}')", null)
                toast("Ukuran layar: ${modeLabel(modes[which])}")
                dialog.dismiss()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun toggleControls() {
        controlsVisible = !controlsVisible
        controlsView.releaseAll()
        controlsView.visibility = if (controlsVisible) View.VISIBLE else View.GONE
    }

    private fun confirmExit() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Keluar dari game?")
            .setMessage("Progres yang belum disimpan di dalam game akan hilang.")
            .setPositiveButton("Keluar") { _, _ -> finish() }
            .setNegativeButton("Lanjut main", null)
            .show()
    }

    // ---------------- Edit tombol ----------------

    private fun setEditMode(on: Boolean) {
        if (on && !controlsVisible) toggleControls()
        controlsView.editMode = on
        editBar.visibility = if (on) View.VISIBLE else View.GONE
        menuButton.visibility = if (on) View.GONE else View.VISIBLE
        if (!on) {
            saveControls()
            toast("Susunan tombol disimpan")
        }
    }

    private fun saveControls() = ControlStore.save(this, game.id, controlsView.controls)

    private fun editControl(c: Ctrl) {
        if (c.isJoystick) {
            val options = arrayOf("Perbesar", "Perkecil", "Hapus tombol panah")
            MaterialAlertDialogBuilder(this)
                .setTitle("Tombol panah (D-pad)")
                .setItems(options) { _, which ->
                    when (which) {
                        0 -> c.size = (c.size + 8f).coerceAtMost(130f)
                        1 -> c.size = (c.size - 8f).coerceAtLeast(35f)
                        2 -> controlsView.controls.remove(c)
                    }
                    controlsView.invalidate()
                    saveControls()
                }
                .show()
            return
        }
        val options = arrayOf(
            "Ganti fungsi tombol (sekarang: ${ControlStore.keyName(c.key)})",
            "Ganti tulisan (sekarang: ${c.label})",
            "Perbesar",
            "Perkecil",
            "Hapus tombol",
        )
        MaterialAlertDialogBuilder(this)
            .setTitle("Tombol ${c.label}")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> pickKey { code, name ->
                        c.key = code
                        if (c.label.isBlank()) c.label = name.substringBefore(' ')
                        controlsView.invalidate()
                        saveControls()
                    }
                    1 -> askText("Tulisan tombol", "Maksimal 6 huruf", c.label, false) { t ->
                        c.label = t.take(6)
                        controlsView.invalidate()
                        saveControls()
                    }
                    2 -> c.size = (c.size + 5f).coerceAtMost(80f)
                    3 -> c.size = (c.size - 5f).coerceAtLeast(16f)
                    4 -> controlsView.controls.remove(c)
                }
                controlsView.invalidate()
                saveControls()
            }
            .show()
    }

    private fun pickKey(onPicked: (Int, String) -> Unit) {
        val names = ControlStore.KEYS.map { it.first }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("Pilih fungsi tombol")
            .setItems(names) { _, which ->
                val (name, code) = ControlStore.KEYS[which]
                onPicked(code, name)
            }
            .show()
    }

    private fun addButton() {
        pickKey { code, name ->
            val label = name.substringBefore(' ').take(6)
            controlsView.controls.add(Ctrl(Ctrl.TYPE_BUTTON, label, code, 0.5f, 0.5f, 28f))
            if (controlsView.controls.none { it.isJoystick }) {
                controlsView.controls.add(0, ControlStore.defaults().first())
            }
            controlsView.invalidate()
            saveControls()
            toast("Tombol \"$label\" ditambahkan di tengah. Geser ke posisi yang kamu mau.")
        }
    }

    private fun resetControls() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Reset tombol?")
            .setMessage("Susunan tombol kembali ke bawaan.")
            .setPositiveButton("Reset") { _, _ ->
                controlsView.controls = ControlStore.defaults()
                saveControls()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun askOpacity() {
        val bar = SeekBar(this).apply {
            max = 90
            progress = ((controlsView.opacity - 0.1f) * 100).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    controlsView.opacity = 0.1f + p / 100f
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }
        val box = LinearLayout(this).apply {
            setPadding(dp(24), dp(16), dp(24), 0)
            addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Transparansi tombol")
            .setView(box)
            .setPositiveButton("OK") { _, _ -> prefs.edit().putFloat("opacity", controlsView.opacity).apply() }
            .show()
    }

    private fun barButton(label: String, onClick: () -> Unit) = MaterialButton(this).apply {
        text = label
        textSize = 12f
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(4), 0, dp(4), 0)
        }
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
        if (::webView.isInitialized) {
            controlsView.releaseAll()
            webView.evaluateJavascript("window.PlayAllPatch && PlayAllPatch.pause()", null)
            webView.onPause()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized) {
            webView.onResume()
            webView.evaluateJavascript("window.PlayAllPatch && PlayAllPatch.resume()", null)
        }
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }
}
