package com.playall.launcher

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebStorage
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var adapter: GameAdapter
    private lateinit var emptyText: TextView

    private val browse = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val path = res.data?.getStringExtra(FileBrowserActivity.EXTRA_PATH)
        if (res.resultCode == RESULT_OK && path != null) onFilePicked(File(path))
    }

    private val pickWallpaper = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) saveImage(uri, Wallpaper.customFile(this)) {
            Wallpaper.setCustom(this)
            Wallpaper.apply(this, wallpaperView)
        }
    }

    private var pendingCoverId: String? = null
    private val pickCover = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val id = pendingCoverId
        if (uri != null && id != null) saveImage(uri, CoverFinder.customFile(this, id)) { adapter.reload(id) }
    }

    private lateinit var wallpaperView: ImageView
    private lateinit var grid: RecyclerView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        wallpaperView = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        Wallpaper.apply(this, wallpaperView)
        val dim = View(this).apply { setBackgroundColor(0x66000000) }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(20), dp(14), dp(14))
        }

        // Baris judul + tombol pengaturan
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(ImageView(this).apply { setImageResource(R.drawable.playall_logo) }, LinearLayout.LayoutParams(dp(36), dp(36)))
        header.addView(TextView(this).apply {
            text = "PlayAll"
            textSize = 26f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(10), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(this).apply {
            text = "⚙"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setOnClickListener { showSettings() }
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        content.addView(header)
        content.addView(View(this), LinearLayout.LayoutParams(1, dp(12)))

        emptyText = TextView(this).apply {
            text = "Belum ada game.\n\nTekan \"Pilih game (.exe)\" lalu pilih file .exe di folder game.\nGame langsung jalan dari foldernya, tanpa disalin.\n\nSudah bisa dimainkan:\nRPG Maker MV, RPG Maker MZ, dan game HTML5." +
                if (WindowsCores.available) "\nGame PC (.exe) lain dijalankan lewat core Windows." else ""
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(0xFFD0D0E0.toInt())
            setShadowLayer(4f, 0f, 1f, Color.BLACK)
        }

        adapter = GameAdapter(this, onClick = ::openGame, onLongClick = ::showGameOptions)
        grid = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, spanCount())
            adapter = this@MainActivity.adapter
            clipToPadding = false
        }

        val listArea = FrameLayout(this)
        listArea.addView(grid, FrameLayout.LayoutParams(-1, -1))
        listArea.addView(emptyText, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        content.addView(listArea, LinearLayout.LayoutParams(-1, 0, 1f))

        content.addView(MaterialButton(this).apply {
            text = "🎮  Pilih game (.exe)"
            textSize = 16f
            setOnClickListener { openBrowser() }
        }, LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(10) })

        val root = FrameLayout(this)
        root.addView(wallpaperView, FrameLayout.LayoutParams(-1, -1))
        root.addView(dim, FrameLayout.LayoutParams(-1, -1))
        root.addView(content, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        refresh()

        // Animasi pembuka (hanya saat aplikasi baru dibuka)
        if (savedInstanceState == null && Wallpaper.bootAnimationEnabled(this)) {
            content.alpha = 0f
            val splash = SplashView(this) {
                content.translationY = dp(20).toFloat()
                content.animate().alpha(1f).translationY(0f).setDuration(350).start()
            }
            root.addView(splash, FrameLayout.LayoutParams(-1, -1))
            splash.post { splash.start() }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        (grid.layoutManager as? GridLayoutManager)?.spanCount = spanCount()
    }

    private fun spanCount(): Int {
        val widthDp = resources.configuration.screenWidthDp
        return (widthDp / 170).coerceIn(2, 6)
    }

    // ---------------- Pengaturan ----------------

    private fun showSettings() {
        val boot = Wallpaper.bootAnimationEnabled(this)
        val items = mutableListOf(
            "🖼️ Wallpaper: pilih gambar dari galeri",
            "🎨 Wallpaper: warna bawaan",
            if (boot) "✨ Animasi pembuka: NYALA (matikan)" else "✨ Animasi pembuka: MATI (nyalakan)",
        )
        if (WindowsCores.available) items += "🪟 Pengaturan Windows (container, driver GPU, Box64)"
        MaterialAlertDialogBuilder(this)
            .setTitle("Pengaturan")
            .setItems(items.toTypedArray()) { _, which ->
                when (which) {
                    3 -> WindowsCores.impl?.openSettings(this)
                    0 -> pickWallpaper.launch("image/*")
                    1 -> pickPresetWallpaper()
                    2 -> {
                        Wallpaper.setBootAnimation(this, !boot)
                        Toast.makeText(this, if (!boot) "Animasi pembuka dinyalakan" else "Animasi pembuka dimatikan", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun pickPresetWallpaper() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Warna wallpaper")
            .setItems(Wallpaper.PRESETS.map { it.name }.toTypedArray()) { _, which ->
                Wallpaper.setPreset(this, which)
                Wallpaper.apply(this, wallpaperView)
            }
            .show()
    }

    /** Menyalin gambar pilihan dari galeri ke penyimpanan aplikasi. */
    private fun saveImage(uri: Uri, dest: File, then: () -> Unit) {
        executor.execute {
            val ok = runCatching {
                contentResolver.openInputStream(uri)?.use { input -> dest.outputStream().use { input.copyTo(it) } }
                    ?: throw IllegalStateException()
            }.isSuccess
            runOnUiThread {
                if (ok) then() else Toast.makeText(this, "Gambar tidak bisa dibuka", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::adapter.isInitialized) refresh()
    }

    // ---------------- Pilih .exe, langsung jalan ----------------

    private fun openBrowser() {
        if (!StorageAccess.has(this)) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Izinkan akses file")
                .setMessage("Supaya game bisa langsung dibaca dari foldernya (tanpa disalin), PlayAll butuh izin \"Akses semua file\".\n\nNyalakan izinnya, lalu kembali ke sini dan tekan tombolnya lagi.")
                .setPositiveButton("Buka pengaturan") { _, _ -> StorageAccess.request(this) }
                .setNegativeButton("Batal", null)
                .show()
            return
        }
        browse.launch(Intent(this, FileBrowserActivity::class.java))
    }

    private fun onFilePicked(file: File) {
        if (file.extension.equals("zip", ignoreCase = true)) {
            runImport { it.fromZip(Uri.fromFile(file), file.nameWithoutExtension) }
            return
        }
        val folder = file.parentFile ?: return
        val status = TextView(this).apply {
            text = "Mengecek game..."
            setPadding(dp(24), dp(16), dp(24), dp(8))
        }
        val checking = MaterialAlertDialogBuilder(this).setView(status).setCancelable(false).show()

        executor.execute {
            val folderPath = folder.absolutePath
            val extracted = extractedFolderFor(file)
            val existing = GameLibrary.all(this).firstOrNull {
                !it.copied && (it.dir == folderPath || it.dir.startsWith("$folderPath/"))
            }
            var game: Game? = existing
            var analysis: ExeUnpacker.Analysis? = null

            if (game == null) {
                // 1) Folder game biasa: cek folder .exe itu sendiri, lalu subfolder www/ (RPG Maker MV)
                game = detectAndAdd(folder, file, folderPath, maxDepth = 1)
                    ?: File(folder, "www").takeIf { it.isDirectory }?.let { detectAndAdd(it, file, folderPath, maxDepth = 1) }
            }
            if (game == null && extracted.isDirectory) {
                // 2) Pernah dibongkar sebelumnya: pakai hasilnya, tidak perlu bongkar lagi
                game = detectAndAdd(extracted, file, extracted.absolutePath, maxDepth = 5)
            }
            if (game == null && file.extension.equals("exe", ignoreCase = true)) {
                // 3) Game yang isinya .exe doang: cek apakah ada arsip di dalamnya
                analysis = runCatching { ExeUnpacker.analyze(file) }.getOrNull()
            }

            val foundGame = game
            val foundAnalysis = analysis
            runOnUiThread {
                checking.dismiss()
                refresh()
                when {
                    foundGame != null -> {
                        Toast.makeText(this, "Terdeteksi: ${foundGame.engine.label}", Toast.LENGTH_SHORT).show()
                        openGame(foundGame)
                    }
                    foundAnalysis != null -> handlePackedExe(file, foundAnalysis)
                    file.extension.equals("exe", true) && WindowsCores.available -> addWindowsGame(file, Engine.WINDOWS)
                    else -> showUnknown(folder)
                }
            }
        }
    }

    private fun extractedFolderFor(exe: File) = File(exe.parentFile, exe.nameWithoutExtension + "_PlayAll")

    private fun detectAndAdd(dir: File, exe: File, baseDir: String, maxDepth: Int, copied: Boolean = false): Game? {
        val (engine, root) = EngineDetector.detect(dir, maxDepth)
        if (engine == Engine.UNKNOWN) return null
        val title = EngineDetector.readTitle(engine, root) ?: niceName(exe, exe.parentFile ?: dir)
        val game = Game(
            id = System.currentTimeMillis().toString(36),
            name = title,
            engine = engine,
            dir = root.absolutePath,
            baseDir = baseDir,
            copied = copied,
            exe = if (exe.extension.equals("exe", true)) exe.absolutePath else "",
        )
        GameLibrary.add(this, game)
        return game
    }

    private fun showUnknown(folder: File) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Engine tidak dikenali")
            .setMessage("File di folder \"${folder.name}\" tidak cocok dengan engine yang dikenal (RPG Maker, Ren'Py, Godot, HTML5), dan tidak ada arsip game di dalam .exe-nya.\n\nPastikan kamu memilih .exe di folder utama game, bukan file setup/installer.")
            .setPositiveButton("OK", null)
            .show()
    }

    private fun handlePackedExe(exe: File, analysis: ExeUnpacker.Analysis) {
        when (analysis.kind) {
            ExeUnpacker.Kind.ZIP, ExeUnpacker.Kind.SEVEN_ZIP -> {
                val type = if (analysis.kind == ExeUnpacker.Kind.ZIP) "ZIP" else "7-Zip"
                MaterialAlertDialogBuilder(this)
                    .setTitle("Game terbungkus di dalam .exe")
                    .setMessage("File game ada di dalam ${exe.name} (format $type).\n\nPlayAll akan membongkarnya SEKALI ke folder:\n${extractedFolderFor(exe).name}\n\nSetelah itu game langsung jalan, dan lain kali tidak perlu dibongkar lagi.")
                    .setPositiveButton("Bongkar & main") { _, _ -> unpackExe(exe, analysis) }
                    .setNegativeButton("Batal", null)
                    .show()
            }
            ExeUnpacker.Kind.GODOT_PCK -> addWindowsGame(exe, Engine.GODOT)
            else -> if (WindowsCores.available) {
                addWindowsGame(exe, Engine.WINDOWS)
            } else {
                explainPacked(exe, analysis)
            }
        }
    }

    /** Game .exe biasa: dijalankan lewat core Windows. */
    private fun addWindowsGame(exe: File, engine: Engine) {
        val folder = exe.parentFile ?: return
        val game = Game(
            id = System.currentTimeMillis().toString(36),
            name = niceName(exe, folder),
            engine = engine,
            dir = folder.absolutePath,
            baseDir = folder.absolutePath,
            copied = false,
            exe = exe.absolutePath,
        )
        GameLibrary.add(this, game)
        refresh()
        openGame(game)
    }

    private fun explainPacked(exe: File, analysis: ExeUnpacker.Analysis) {
        when (analysis.kind) {
            ExeUnpacker.Kind.ENIGMA -> info(
                "Dibungkus Enigma Virtual Box",
                "Game ini dibungkus pakai Enigma Virtual Box. Format ini belum bisa dibongkar oleh PlayAll (direncanakan menyusul).",
            )
            ExeUnpacker.Kind.INNO -> info(
                "Ini file installer",
                "${exe.name} adalah installer (Inno Setup), bukan game-nya langsung. Format installer ini belum bisa dibongkar oleh PlayAll (direncanakan menyusul).",
            )
            ExeUnpacker.Kind.RAR -> info(
                "Arsip RAR di dalam .exe",
                "Game ini dibungkus sebagai RAR self-extract. Format ini belum bisa dibongkar oleh PlayAll. Coba buka ${exe.name} pakai aplikasi ZArchiver lalu ekstrak.",
            )
            else -> showUnknown(exe.parentFile ?: exe)
        }
    }

    private fun info(title: String, message: String) {
        MaterialAlertDialogBuilder(this).setTitle(title).setMessage(message).setPositiveButton("OK", null).show()
    }

    private fun unpackExe(exe: File, analysis: ExeUnpacker.Analysis) {
        val status = TextView(this).apply {
            text = "Membongkar..."
            setPadding(dp(24), dp(16), dp(24), dp(8))
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Membongkar ${exe.name}")
            .setView(status)
            .setCancelable(false)
            .show()

        executor.execute {
            val result = runCatching {
                // Coba bongkar di sebelah .exe; kalau folder itu tidak bisa ditulis, simpan di dalam aplikasi.
                var dest = extractedFolderFor(exe)
                var copied = false
                if (!(dest.mkdirs() || dest.isDirectory) || !dest.canWrite()) {
                    dest = File(GameLibrary.gamesDir(this), System.currentTimeMillis().toString(36))
                    copied = true
                }
                try {
                    ExeUnpacker.extract(exe, analysis, dest) { n ->
                        runOnUiThread { status.text = "Membongkar... ($n file)" }
                    }
                } catch (e: Exception) {
                    dest.deleteRecursively()
                    throw e
                }
                detectAndAdd(dest, exe, dest.absolutePath, maxDepth = 5, copied = copied)
                    ?: if (WindowsCores.available) {
                        dest.deleteRecursively()
                        Game(
                            id = System.currentTimeMillis().toString(36),
                            name = niceName(exe, exe.parentFile ?: exe),
                            engine = Engine.WINDOWS,
                            dir = exe.parentFile!!.absolutePath,
                            baseDir = exe.parentFile!!.absolutePath,
                            copied = false,
                            exe = exe.absolutePath,
                        ).also { GameLibrary.add(this, it) }
                    } else {
                        throw IllegalStateException("Sudah dibongkar ke ${dest.name}, tapi engine game-nya tetap tidak dikenali.")
                    }
            }
            runOnUiThread {
                dialog.dismiss()
                refresh()
                result.onSuccess { g ->
                    Toast.makeText(this, "Terdeteksi: ${g.engine.label}", Toast.LENGTH_SHORT).show()
                    openGame(g)
                }.onFailure { e ->
                    info("Gagal membongkar", e.message ?: e.toString())
                }
            }
        }
    }

    private fun niceName(file: File, folder: File): String {
        val base = file.nameWithoutExtension
        val generic = setOf("game", "rpg_rt", "index", "nw", "start", "play", "launcher")
        return if (base.lowercase() in generic) folder.name else base
    }

    private fun refresh() {
        val games = GameLibrary.all(this)
        adapter.submit(games)
        emptyText.visibility = if (games.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun openGame(game: Game) {
        when {
            game.engine.isNative ->
                startActivity(Intent(this, GameActivity::class.java).putExtra(GameActivity.EXTRA_ID, game.id))
            WindowsCores.available -> launchWindows(game)
            else -> MaterialAlertDialogBuilder(this)
                .setTitle("${game.engine.label} belum didukung")
                .setMessage("Game ini butuh core Windows, yang hanya ada di PlayAll versi lengkap (bukan Lite).\n\n${game.engine.roadmap}")
                .setPositiveButton("OK", null)
                .show()
        }
    }

    private fun chooseWindowsControls(game: Game) {
        val options = WindowsCores.CONTROL_OPTIONS
        val current = options.indexOfFirst { it.first == WindowsCores.controlsFor(this, game) }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle("Tombol layar untuk ${game.name}")
            .setSingleChoiceItems(options.map { it.second }.toTypedArray(), current) { dialog, which ->
                WindowsCores.setControls(this, game, options[which].first)
                dialog.dismiss()
                Toast.makeText(this, "Dipakai saat game dibuka berikutnya", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun launchWindows(game: Game) {
        val core = WindowsCores.impl ?: return
        val exe = WindowsCores.exeFor(this, game)
        if (exe == null) {
            info("File .exe tidak ditemukan", "PlayAll tidak menemukan file .exe untuk ${game.name}. Hapus game ini dari daftar lalu pilih ulang file .exe-nya.")
            return
        }
        val message = core.launch(this, exe, WindowsCores.controlsFor(this, game))
        if (message != null) info("Siapkan core Windows", message)
    }

    private fun showGameOptions(game: Game) {
        MaterialAlertDialogBuilder(this)
            .setTitle(game.name)
            .setItems(
                arrayOf(
                    "Ganti nama", "Ganti gambar game", "Pakai gambar otomatis", "Hapus game",
                    "🎮 Tombol layar (Windows): " + (WindowsCores.CONTROL_OPTIONS.firstOrNull { it.first == WindowsCores.controlsFor(this, game) }?.second ?: "-"),
                    "Jalankan versi Windows (.exe)",
                ).let {
                    when {
                        !WindowsCores.available -> it.copyOfRange(0, 4)
                        game.engine.isNative -> it
                        else -> it.copyOfRange(0, 5)
                    }
                }
            ) { _, which ->
                when (which) {
                    4 -> chooseWindowsControls(game)
                    5 -> launchWindows(game)
                    0 -> renameGame(game)
                    1 -> {
                        pendingCoverId = game.id
                        pickCover.launch("image/*")
                    }
                    2 -> {
                        CoverFinder.customFile(this, game.id).delete()
                        adapter.reload(game.id)
                    }
                    3 -> confirmDelete(game)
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
            .setMessage(
                if (game.copied) "File game hasil ekstrak ZIP dan save game-nya di aplikasi ini akan dihapus."
                else "Game hanya dihapus dari daftar. Folder game aslimu TIDAK dihapus. (Save game MV/MZ di aplikasi ikut terhapus.)"
            )
            .setPositiveButton("Hapus") { _, _ ->
                executor.execute {
                    if (game.copied) File(game.baseDir).deleteRecursively()
                    CoverFinder.customFile(this, game.id).delete()
                    CoverFinder.forget(game.id)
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
