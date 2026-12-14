package com.playall.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Animasi pembuka logo PlayAll, seperti layar booting HP. Ketuk untuk lewati. */
@SuppressLint("ViewConstructor")
class SplashView(context: Context, private val onDone: () -> Unit) : FrameLayout(context) {

    private val d = resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()

    private val ring1 = ring()
    private val ring2 = ring()
    private val logo = ImageView(context).apply {
        setImageResource(R.drawable.playall_logo)
        alpha = 0f
        scaleX = 0.2f
        scaleY = 0.2f
        rotation = -120f
    }
    private val title = TextView(context).apply {
        text = "PlayAll"
        textSize = 36f
        setTypeface(Typeface.DEFAULT_BOLD)
        setTextColor(Color.WHITE)
        letterSpacing = 0.08f
        gravity = Gravity.CENTER
        alpha = 0f
    }
    private val tagline = TextView(context).apply {
        text = "GAME LAUNCHER"
        textSize = 12f
        setTextColor(0xFFB9B0FF.toInt())
        letterSpacing = 0.4f
        gravity = Gravity.CENTER
        alpha = 0f
    }
    private val barTrack = View(context).apply {
        background = GradientDrawable().apply { cornerRadius = 4 * d; setColor(0x33FFFFFF) }
        alpha = 0f
    }
    private val barFill = View(context).apply {
        background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(0xFF7C6CF2.toInt(), 0xFF4FD1FF.toInt()),
        ).apply { cornerRadius = 4 * d }
        scaleX = 0f
        pivotX = 0f
    }
    private var finished = false

    init {
        background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xFF1B1240.toInt(), 0xFF07070D.toInt()),
        )
        isClickable = true
        setOnClickListener { finish() }

        val logoSize = dp(120)
        val center = FrameLayout(context)
        center.addView(ring1, LayoutParams(logoSize, logoSize, Gravity.CENTER))
        center.addView(ring2, LayoutParams(logoSize, logoSize, Gravity.CENTER))
        center.addView(logo, LayoutParams(logoSize, logoSize, Gravity.CENTER))

        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        column.addView(center, LinearLayout.LayoutParams(dp(260), dp(220)))
        column.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        column.addView(tagline, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })
        val bar = FrameLayout(context)
        bar.addView(barTrack, LayoutParams(dp(180), dp(4)))
        bar.addView(barFill, LayoutParams(dp(180), dp(4)))
        column.addView(bar, LinearLayout.LayoutParams(dp(180), dp(4)).apply { topMargin = dp(28) })

        addView(column, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
    }

    private fun ring() = View(context).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setStroke((3 * d).toInt(), 0xFF7C6CF2.toInt())
        }
        alpha = 0f
    }

    fun start() {
        // 1. Logo berputar & membesar
        logo.animate().alpha(1f).scaleX(1f).scaleY(1f).rotation(0f)
            .setDuration(750).setInterpolator(OvershootInterpolator(1.6f)).start()

        // 2. Gelombang cahaya keluar dari logo
        pulse(ring1, 450)
        pulse(ring2, 750)

        // 3. Tulisan muncul
        title.translationY = 30 * d
        title.animate().alpha(1f).translationY(0f).setStartDelay(550).setDuration(500)
            .setInterpolator(DecelerateInterpolator()).start()
        tagline.animate().alpha(1f).setStartDelay(850).setDuration(500).start()

        // 4. Bar loading
        barTrack.animate().alpha(1f).setStartDelay(900).setDuration(300).start()
        barFill.animate().scaleX(1f).setStartDelay(1000).setDuration(1200)
            .setInterpolator(AccelerateInterpolator(0.8f)).start()

        // 5. Logo "berdetak" sekali lalu selesai
        postDelayed({
            logo.animate().scaleX(1.1f).scaleY(1.1f).setDuration(150).withEndAction {
                logo.animate().scaleX(1f).scaleY(1f).setDuration(150).start()
            }.start()
        }, 2050)
        postDelayed({ finish() }, 2500)
    }

    private fun pulse(v: View, delay: Long) {
        v.scaleX = 0.8f
        v.scaleY = 0.8f
        v.alpha = 0f
        v.animate().alpha(0.9f).setStartDelay(delay).setDuration(120).withEndAction {
            v.animate().scaleX(2.4f).scaleY(2.4f).alpha(0f).setStartDelay(0).setDuration(900)
                .setInterpolator(DecelerateInterpolator()).start()
        }.start()
    }

    private fun finish() {
        if (finished) return
        finished = true
        animate().alpha(0f).scaleX(1.06f).scaleY(1.06f).setStartDelay(0).setDuration(380).withEndAction {
            (parent as? ViewGroup)?.removeView(this)
            onDone()
        }.start()
    }
}
