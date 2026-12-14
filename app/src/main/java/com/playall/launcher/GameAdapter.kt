package com.playall.launcher

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

/** Daftar game di layar utama. */
class GameAdapter(
    private val onClick: (Game) -> Unit,
    private val onLongClick: (Game) -> Unit,
) : RecyclerView.Adapter<GameAdapter.Holder>() {

    private var items: List<Game> = emptyList()

    class Holder(val card: LinearLayout, val title: TextView, val subtitle: TextView) :
        RecyclerView.ViewHolder(card)

    fun submit(list: List<Game>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val density = parent.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val title = TextView(parent.context).apply {
            textSize = 17f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        val subtitle = TextView(parent.context).apply {
            textSize = 13f
            setPadding(0, dp(2), 0, 0)
        }
        val card = LinearLayout(parent.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(0xFF1E1E2A.toInt())
            }
            isClickable = true
            isFocusable = true
            addView(title)
            addView(subtitle)
        }
        card.layoutParams = RecyclerView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { bottomMargin = dp(10) }
        return Holder(card, title, subtitle)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val g = items[position]
        holder.title.text = g.name
        if (g.engine.supported) {
            val cheat = if (g.engine.hasCheats) " • Cheat ✓" else ""
            holder.subtitle.text = "${g.engine.label} • Siap main$cheat"
            holder.subtitle.setTextColor(0xFF8FE3A8.toInt())
        } else {
            holder.subtitle.text = "${g.engine.label} • Belum didukung"
            holder.subtitle.setTextColor(0xFFE3B98F.toInt())
        }
        holder.card.setOnClickListener { onClick(g) }
        holder.card.setOnLongClickListener { onLongClick(g); true }
    }
}
