package com.playall.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors

/**
 * Kartu game bergaya rak konsol: sampul potret (3:4) bersudut bulat, nama di bawah.
 * [fixedWidthDp] diisi untuk baris horizontal; null = mengikuti lebar kolom grid.
 * Kartu yang sedang dipilih ([selectedId]) membesar dan diberi garis biru.
 */
class GameAdapter(
    private val context: Context,
    private val fixedWidthDp: Int? = null,
    private val onClick: (Game) -> Unit,
    private val onLongClick: (Game) -> Unit,
) : RecyclerView.Adapter<GameAdapter.Holder>() {

    private var items: List<Game> = emptyList()
    var selectedId: String? = null
        set(value) {
            val old = field
            field = value
            items.indexOfFirst { it.id == old }.takeIf { it >= 0 }?.let { notifyItemChanged(it) }
            items.indexOfFirst { it.id == value }.takeIf { it >= 0 }?.let { notifyItemChanged(it) }
        }

    private val loader = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    /** FrameLayout yang tingginya 4/3 dari lebarnya (kartu potret). */
    private class CoverFrame(ctx: Context) : FrameLayout(ctx) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = View.MeasureSpec.getSize(widthMeasureSpec)
            super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(w * 4 / 3, View.MeasureSpec.EXACTLY))
        }
    }

    class Holder(
        val card: LinearLayout,
        val frame: FrameLayout,
        val image: ImageView,
        val placeholder: TextView,
        val title: TextView,
        val badge: TextView,
    ) : RecyclerView.ViewHolder(card) {
        var boundId: String? = null
    }

    fun submit(list: List<Game>) {
        items = list
        notifyDataSetChanged()
    }

    fun reload(id: String) {
        CoverFinder.forget(id)
        val index = items.indexOfFirst { it.id == id }
        if (index >= 0) notifyItemChanged(index)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val d = parent.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val frame = CoverFrame(parent.context).apply {
            background = GradientDrawable().apply {
                cornerRadius = 16 * d
                setColor(0xFF1B1D24.toInt())
            }
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
            elevation = 6 * d
        }
        val placeholder = TextView(parent.context).apply {
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        val image = ImageView(parent.context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        // Gradasi gelap di bawah sampul supaya badge selalu terbaca
        val shade = View(parent.context).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x00000000, 0x00000000, 0xAA000000.toInt()),
            )
        }
        val badge = TextView(parent.context).apply {
            textSize = 9f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }
        frame.addView(placeholder, FrameLayout.LayoutParams(-1, -1))
        frame.addView(image, FrameLayout.LayoutParams(-1, -1))
        frame.addView(shade, FrameLayout.LayoutParams(-1, -1))
        frame.addView(badge, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START).apply {
            setMargins(dp(8), 0, 0, dp(8))
        })

        val title = TextView(parent.context).apply {
            textSize = 12.5f
            setTextColor(0xFFE8EAF0.toInt())
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(2), dp(7), dp(2), 0)
        }

        val card = LinearLayout(parent.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(7), dp(8), dp(7), dp(10))
            isClickable = true
            isFocusable = true
            clipChildren = false
            clipToPadding = false
            addView(frame, LinearLayout.LayoutParams(-1, -2))
            addView(title, LinearLayout.LayoutParams(-1, -2))
            layoutParams = RecyclerView.LayoutParams(fixedWidthDp?.let { dp(it) } ?: -1, -2)
        }
        return Holder(card, frame, image, placeholder, title, badge)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val g = items[position]
        val d = holder.card.resources.displayMetrics.density
        holder.boundId = g.id
        holder.title.text = g.name

        val playable = g.engine.isNative || WindowsCores.available
        holder.badge.text = shortLabel(g.engine)
        holder.badge.background = GradientDrawable().apply {
            cornerRadius = 6 * d
            setColor(if (playable) colorFor(g.engine) else 0xCC8A4B12.toInt())
        }
        holder.placeholder.text = g.name
        holder.placeholder.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(colorFor(g.engine), 0xFF14161C.toInt()),
        )
        holder.card.alpha = if (playable) 1f else 0.6f

        // Kartu terpilih: membesar + garis biru
        val selected = g.id == selectedId
        holder.frame.foreground = if (selected) GradientDrawable().apply {
            cornerRadius = 16 * d
            setStroke((2.5f * d).toInt(), ACCENT_LIGHT)
        } else null
        val scale = if (selected) 1.06f else 1f
        holder.card.animate().scaleX(scale).scaleY(scale).setDuration(160).start()

        holder.card.setOnClickListener { onClick(g) }
        holder.card.setOnLongClickListener { onLongClick(g); true }

        val cached = CoverFinder.cached(g.id)
        if (cached != null) {
            showImage(holder, cached, animate = false)
            return
        }
        holder.image.setImageDrawable(null)
        holder.image.visibility = View.INVISIBLE
        loader.execute {
            val bmp = CoverFinder.load(context, g, 480)
            main.post { if (holder.boundId == g.id && bmp != null) showImage(holder, bmp, animate = true) }
        }
    }

    private fun showImage(holder: Holder, bmp: Bitmap, animate: Boolean) {
        holder.image.scaleType = if (bmp.width < 160) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
        holder.image.setImageBitmap(bmp)
        holder.image.visibility = View.VISIBLE
        if (animate) {
            holder.image.alpha = 0f
            holder.image.animate().alpha(1f).setDuration(250).start()
        }
    }

    companion object {
        val ACCENT = 0xFF2F6FE0.toInt()
        val ACCENT_LIGHT = 0xFF35B6F0.toInt()

        fun shortLabel(e: Engine): String = when (e) {
            Engine.RPGM_MV -> "RPG MV"
            Engine.RPGM_MZ -> "RPG MZ"
            Engine.RPGM_2K -> "RPG 2K"
            Engine.RPGM_XP -> "RPG XP"
            Engine.RPGM_VX -> "RPG VX"
            Engine.RPGM_VXACE -> "VX ACE"
            Engine.HTML -> "HTML5"
            Engine.RENPY -> "REN'PY"
            Engine.GODOT -> "GODOT"
            Engine.UNITY -> "UNITY"
            Engine.WINDOWS -> "PC"
            Engine.UNKNOWN -> "?"
        }

        fun colorFor(e: Engine): Int = when (e) {
            Engine.RPGM_MV, Engine.RPGM_MZ -> 0xE65B3FD6.toInt()
            Engine.HTML -> 0xE61F7A8C.toInt()
            Engine.RENPY -> 0xE6B23A6B.toInt()
            Engine.GODOT -> 0xE62F6DB5.toInt()
            Engine.UNITY -> 0xE6444444.toInt()
            Engine.WINDOWS -> 0xE60E5FA8.toInt()
            else -> 0xE66B4E2E.toInt()
        }
    }
}
