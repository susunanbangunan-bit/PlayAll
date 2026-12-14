package com.playall.launcher

import android.content.Context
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

/** Kartu game bergaya rak: gambar/logo game besar, nama kecil di bawahnya. */
class GameAdapter(
    private val context: Context,
    private val onClick: (Game) -> Unit,
    private val onLongClick: (Game) -> Unit,
) : RecyclerView.Adapter<GameAdapter.Holder>() {

    private var items: List<Game> = emptyList()
    private val loader = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    /** FrameLayout yang tingginya otomatis 60% dari lebarnya. */
    private class CoverFrame(ctx: Context) : FrameLayout(ctx) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = View.MeasureSpec.getSize(widthMeasureSpec)
            super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec((w * 0.62f).toInt(), View.MeasureSpec.EXACTLY))
        }
    }

    class Holder(
        val card: LinearLayout,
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
                cornerRadius = 14 * d
                setColor(0xFF1E1E2A.toInt())
            }
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
        }
        val placeholder = TextView(parent.context).apply {
            textSize = 34f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        val image = ImageView(parent.context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        val badge = TextView(parent.context).apply {
            textSize = 10f
            setTextColor(Color.WHITE)
            setPadding(dp(6), dp(2), dp(6), dp(2))
            background = GradientDrawable().apply {
                cornerRadius = 6 * d
                setColor(0xAA000000.toInt())
            }
        }
        frame.addView(placeholder, FrameLayout.LayoutParams(-1, -1))
        frame.addView(image, FrameLayout.LayoutParams(-1, -1))
        frame.addView(badge, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
            setMargins(dp(6), dp(6), 0, 0)
        })

        val title = TextView(parent.context).apply {
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setShadowLayer(4f, 0f, 1f, Color.BLACK)
            setPadding(dp(2), dp(6), dp(2), 0)
        }

        val card = LinearLayout(parent.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(10))
            isClickable = true
            isFocusable = true
            addView(frame, LinearLayout.LayoutParams(-1, -2))
            addView(title, LinearLayout.LayoutParams(-1, -2))
            layoutParams = RecyclerView.LayoutParams(-1, -2)
        }
        return Holder(card, image, placeholder, title, badge)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val g = items[position]
        holder.boundId = g.id
        holder.title.text = g.name
        val playable = g.engine.isNative || WindowsCores.available
        holder.badge.text = when {
            g.engine.isNative || g.engine == Engine.WINDOWS -> g.engine.label
            playable -> "${g.engine.label} • via Windows"
            else -> "${g.engine.label} • belum didukung"
        }
        holder.badge.background = GradientDrawable().apply {
            cornerRadius = 6 * holder.badge.resources.displayMetrics.density
            setColor(if (playable) 0xAA000000.toInt() else 0xCC8A4B12.toInt())
        }
        holder.placeholder.text = "🎮"
        holder.placeholder.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(colorFor(g.engine), 0xFF15151F.toInt()),
        )
        holder.card.alpha = if (playable) 1f else 0.7f
        holder.card.setOnClickListener { pressAnim(it) { onClick(g) } }
        holder.card.setOnLongClickListener { onLongClick(g); true }

        val cached = CoverFinder.cached(g.id)
        if (cached != null) {
            holder.image.scaleType = if (cached.width < 160) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
            holder.image.setImageBitmap(cached)
            holder.image.visibility = View.VISIBLE
            return
        }
        holder.image.setImageDrawable(null)
        holder.image.visibility = View.INVISIBLE
        loader.execute {
            val bmp = CoverFinder.load(context, g, 480)
            main.post {
                if (holder.boundId == g.id && bmp != null) {
                    holder.image.scaleType = if (bmp.width < 160) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
                    holder.image.setImageBitmap(bmp)
                    holder.image.alpha = 0f
                    holder.image.visibility = View.VISIBLE
                    holder.image.animate().alpha(1f).setDuration(250).start()
                }
            }
        }
    }

    private fun pressAnim(v: View, then: () -> Unit) {
        v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(90).withEndAction {
            v.animate().scaleX(1f).scaleY(1f).setDuration(90).withEndAction { then() }.start()
        }.start()
    }

    private fun colorFor(e: Engine): Int = when (e) {
        Engine.RPGM_MV, Engine.RPGM_MZ -> 0xFF5B3FD6.toInt()
        Engine.HTML -> 0xFF1F7A8C.toInt()
        Engine.RENPY -> 0xFFB23A6B.toInt()
        Engine.GODOT -> 0xFF2F6DB5.toInt()
        Engine.UNITY -> 0xFF444444.toInt()
        Engine.WINDOWS -> 0xFF0E5FA8.toInt()
        else -> 0xFF6B4E2E.toInt()
    }
}
