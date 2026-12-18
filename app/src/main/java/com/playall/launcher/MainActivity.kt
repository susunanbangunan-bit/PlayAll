package com.playall.launcher

import android.content.Intent
import androidx.recyclerview.widget.LinearLayoutManager
import android.widget.ScrollView
import android.widget.HorizontalScrollView
import android.text.format.DateUtils
import android.text.TextUtils
import android.os.Build
import android.graphics.Shader
import android.graphics.RenderEffect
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
    private lateinit var backdropView: ImageView
    private lateinit var grid: RecyclerView
    private lateinit var recentAdapter: GameAdapter
    private lateinit var allAdapter: GameAdapter
    private lateinit var homePage: View
    private lateinit var libraryPage: View
    private lateinit var homeContent: View
    private lateinit var heroTitle: TextView
    private lateinit var heroMeta: TextView
    private lateinit var chipRow: LinearLayout
    private val tabViews = mutableListOf<TextView>()
    private var currentTab = 0
    private var selectedGame: Game? = null
    private var currentFilter = "all"

    private val engineFilters = listOf(
        "all" to "Semua",
        "rpgm" to "RPG Maker",
        "pc" to "PC / Windows",
        "html" to "HTML5",
        "renpy" to "Ren'Py",
        "other" to "Lainnya",
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xFF0B0C10.toInt()
        window.navigationBarColor = 0xFF0B0C10.toInt()

        wallpaperView = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        Wallpaper.apply(this, wallpaperView)
        backdropView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0f
            if (Build.VERSION.SDK_INT >= 31) {
                setRenderEffect(RenderEffect.createBlurEffect(60f, 60f, Shader.TileMode.CLAMP))
            }
        }
        val shade = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x660B0C10, 0xCC0B0C10.toInt(), 0xF20B0C10.toInt()),
            )
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), 0)
        }
        content.addView(buildTopBar())

        adapter = GameAdapter(this, onClick = { openGame(it) }, onLongClick = ::showGameOptions)
        recentAdapter = GameAdapter(this, fixedWidthDp = 118, onClick = ::onHomeCardClick, onLongClick = ::showGameOptions)
        allAdapter = GameAdapter(this, fixedWidthDp = 104, onClick = ::onHomeCardClick, onLongClick = ::showGameOptions)

        homePage = buildHomePage()
        libraryPage = buildLibraryPage()
        val pages = FrameLayout(this)
        pages.addView(homePage, FrameLayout.LayoutParams(-1, -1))
        pages.addView(libraryPage, FrameLayout.LayoutParams(-1, -1))
        content.addView(pages, LinearLayout.LayoutParams(-1, 0, 1f))

        val root = FrameLayout(this).apply { setBackgroundColor(0xFF0B0C10.toInt()) }
        root.addView(wallpaperView, FrameLayout.LayoutParams(-1, -1))
        root.addView(backdropView, FrameLayout.LayoutParams(-1, -1))
        root.addView(shade, FrameLayout.LayoutParams(-1, -1))
        root.addView(content, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        showTab(0)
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

    // ---------------- Tampilan ----------------

    private fun buildTopBar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bar.addView(ImageView(this).apply { setImageResource(R.drawable.playall_logo) }, LinearLayout.LayoutParams(dp(30), dp(30)))
        bar.addView(TextView(this).apply {
            text = "PlayAll"
            textSize = 19f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(8), 0, dp(18), 0)
        })
        for ((i, label) in listOf("Beranda", "Pustaka").withIndex()) {
            val tab = TextView(this).apply {
                text = label
                textSize = 15f
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(6), dp(14), dp(6))
                setOnClickListener { showTab(i) }
            }
            tabViews += tab
            bar.addView(tab)
        }
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(circleButton("＋", accent = true) { openBrowser() }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(8) })
        bar.addView(circleButton("⚙", accent = false) { showSettings() }, LinearLayout.LayoutParams(dp(40), dp(40)))
        return bar
    }

    private fun circleButton(label: String, accent: Boolean, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 18f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        background = if (accent) {
            GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(GameAdapter.ACCENT, GameAdapter.ACCENT_LIGHT)).apply {
                shape = GradientDrawable.OVAL
            }
        } else {
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x33FFFFFF)
            }
        }
        setOnClickListener { onClick() }
    }

    private fun pill(label: String, primary: Boolean, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 15f
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setPadding(dp(26), 0, dp(26), 0)
        background = if (primary) {
            GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(GameAdapter.ACCENT, GameAdapter.ACCENT_LIGHT)).apply {
                cornerRadius = dp(24).toFloat()
            }
        } else {
            GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(0x33FFFFFF)
            }
        }
        setOnClickListener { onClick() }
    }

    private fun sectionTitle(text: String, action: String?, onAction: (() -> Unit)?): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(18), 0, dp(4))
        }
        row.addView(TextView(this).apply {
            this.text = text
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        if (action != null && onAction != null) {
            row.addView(TextView(this).apply {
                this.text = action
                textSize = 13f
                setTextColor(GameAdapter.ACCENT_LIGHT)
                setOnClickListener { onAction() }
            })
        }
        return row
    }

    private fun horizontalRow(a: GameAdapter) = RecyclerView(this).apply {
        layoutManager = LinearLayoutManager(this@MainActivity, LinearLayoutManager.HORIZONTAL, false)
        adapter = a
        clipToPadding = false
        clipChildren = false
        setPadding(0, dp(4), dp(16), dp(4))
        overScrollMode = View.OVER_SCROLL_NEVER
    }

    private fun buildHomePage(): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(18), 0, dp(24))
            clipChildren = false
        }

        // Bagian utama: game yang sedang dipilih
        heroTitle = TextView(this).apply {
            textSize = 30f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setShadowLayer(8f, 0f, 2f, Color.BLACK)
        }
        heroMeta = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFFB8BCC8.toInt())
            setPadding(0, dp(6), 0, dp(14))
        }
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(pill("▶  MAIN", primary = true) { selectedGame?.let { openGame(it) } }, LinearLayout.LayoutParams(-2, dp(46)))
        actions.addView(pill("•••", primary = false) { selectedGame?.let { showGameOptions(it) } },
            LinearLayout.LayoutParams(-2, dp(46)).apply { marginStart = dp(10) })

        val hero = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        hero.addView(heroTitle)
        hero.addView(heroMeta)
        hero.addView(actions)

        val rows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
        }
        rows.addView(hero)
        rows.addView(sectionTitle("Terakhir dimainkan", "Lihat semua ›") { showTab(1) })
        rows.addView(horizontalRow(recentAdapter))
        rows.addView(sectionTitle("Semua game", null, null))
        rows.addView(horizontalRow(allAdapter))
        homeContent = rows

        // Tampilan kosong
        emptyText = TextView(this).apply {
            text = "Belum ada game\n\nTekan ＋ lalu pilih file .exe di folder game.\nGame langsung jalan dari foldernya, tanpa disalin." +
                if (WindowsCores.available) "\n\nRPG Maker MV/MZ & HTML5 jalan langsung.\nGame PC (.exe) lain jalan lewat core Windows." else ""
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(0xFFD0D3DC.toInt())
            setPadding(0, dp(40), 0, dp(20))
        }
        val emptyBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(emptyText)
            addView(pill("＋  Tambah game", primary = true) { openBrowser() }, LinearLayout.LayoutParams(-2, dp(48)))
        }
        emptyText.tag = emptyBox

        column.addView(rows)
        column.addView(emptyBox)
        return ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(column)
        }
    }

    private fun buildLibraryPage(): View {
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, dp(6))
        }
        page.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chipRow)
        })
        grid = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, spanCount())
            adapter = this@MainActivity.adapter
            clipToPadding = false
            setPadding(0, 0, 0, dp(24))
        }
        page.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
        renderChips()
        return page
    }

    private fun renderChips() {
        chipRow.removeAllViews()
        for ((key, label) in engineFilters) {
            val on = key == currentFilter
            chipRow.addView(TextView(this).apply {
                text = label
                textSize = 13f
                setTextColor(if (on) Color.WHITE else 0xFFB8BCC8.toInt())
                setTypeface(typeface, if (on) Typeface.BOLD else Typeface.NORMAL)
                setPadding(dp(14), dp(7), dp(14), dp(7))
                background = if (on) {
                    GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(GameAdapter.ACCENT, GameAdapter.ACCENT_LIGHT)).apply {
                        cornerRadius = dp(18).toFloat()
                    }
                } else {
                    GradientDrawable().apply {
                        cornerRadius = dp(18).toFloat()
                        setColor(0x22FFFFFF)
                    }
                }
                setOnClickListener {
                    currentFilter = key
                    renderChips()
                    refresh()
                }
            }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
        }
    }

    private fun showTab(index: Int) {
        currentTab = index
        tabViews.forEachIndexed { i, tab ->
            val on = i == index
            tab.setTextColor(if (on) Color.WHITE else 0xFF8C90A0.toInt())
            tab.setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
            tab.background = if (on) GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(0x26FFFFFF)
            } else null
        }
        val show = if (index == 0) homePage else libraryPage
        val hide = if (index == 0) libraryPage else homePage
        hide.visibility = View.GONE
        show.alpha = 0f
        show.visibility = View.VISIBLE
        show.animate().alpha(1f).setDuration(180).start()
    }

    private fun onHomeCardClick(game: Game) {
        if (selectedGame?.id == game.id) openGame(game) else selectGame(game)
    }

    /** Pilih game: tampil besar di atas + latar belakang ikut berganti. */
    private fun selectGame(game: Game?) {
        selectedGame = game
        recentAdapter.selectedId = game?.id
        allAdapter.selectedId = game?.id
        if (game == null) {
            backdropView.animate().alpha(0f).setDuration(300).start()
            return
        }
        heroTitle.text = game.name
        val playable = game.engine.isNative || WindowsCores.available
        val last = if (game.lastPlayed > 0) {
            "Terakhir dimainkan " + DateUtils.getRelativeTimeSpanString(game.lastPlayed, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
        } else "Belum pernah dimainkan"
        val how = when {
            game.engine.isNative -> "Native"
            playable -> "Core Windows"
            else -> "Belum didukung"
        }
        heroMeta.text = "${game.engine.label}  •  $how  •  $last"

        executor.execute {
            val bmp = CoverFinder.load(this, game, 720)
            runOnUiThread {
                if (selectedGame?.id != game.id) return@runOnUiThread
                if (bmp == null || bmp.width < 160) {
                    backdropView.animate().alpha(0f).setDuration(300).start()
                } else {
                    backdropView.setImageBitmap(bmp)
                    backdropView.animate().alpha(0.55f).setDuration(400).start()
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        (grid.layoutManager as? GridLayoutManager)?.spanCount = spanCount()
    }

    private fun spanCount(): Int {
        val widthDp = resources.configuration.screenWidthDp - 32
        return (widthDp / 118).coerceIn(3, 9)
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
        val recent = games.sortedByDescending { it.lastPlayed }.take(12)
        recentAdapter.submit(recent)
        allAdapter.submit(games.sortedBy { it.name.lowercase() })
        adapter.submit(games.filter { matchesFilter(it) }.sortedBy { it.name.lowercase() })

        val empty = games.isEmpty()
        (emptyText.tag as? View)?.visibility = if (empty) View.VISIBLE else View.GONE
        homeContent.visibility = if (empty) View.GONE else View.VISIBLE

        val keep = selectedGame?.let { sel -> games.firstOrNull { it.id == sel.id } }
        selectGame(keep ?: recent.firstOrNull())
    }

    private fun matchesFilter(g: Game): Boolean = when (currentFilter) {
        "rpgm" -> g.engine in setOf(Engine.RPGM_MV, Engine.RPGM_MZ, Engine.RPGM_2K, Engine.RPGM_XP, Engine.RPGM_VX, Engine.RPGM_VXACE)
        "pc" -> g.engine in setOf(Engine.WINDOWS, Engine.UNITY, Engine.GODOT)
        "html" -> g.engine == Engine.HTML
        "renpy" -> g.engine == Engine.RENPY
        "other" -> g.engine == Engine.UNKNOWN
        else -> true
    }

    private fun openGame(game: Game) {
        GameLibrary.touch(this, game.id)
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
