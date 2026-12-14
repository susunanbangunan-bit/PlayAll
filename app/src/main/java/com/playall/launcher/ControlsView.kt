package com.playall.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Lapisan joystick + tombol virtual di atas game.
 * Sentuhan yang tidak mengenai kontrol diteruskan ke game (jadi tap langsung di game tetap bisa).
 */
@SuppressLint("ViewConstructor")
class ControlsView(
    context: Context,
    private val sendKey: (code: Int, down: Boolean) -> Unit,
) : View(context) {

    var controls: MutableList<Ctrl> = mutableListOf()
        set(value) {
            releaseAll()
            field = value
            invalidate()
        }

    var editMode = false
        set(value) {
            releaseAll()
            field = value
            invalidate()
        }

    var opacity = 0.6f
        set(value) {
            field = value.coerceIn(0.1f, 1f)
            invalidate()
        }

    /** Dipanggil saat kontrol diketuk di mode edit. */
    var onEditTap: ((Ctrl) -> Unit)? = null

    /** Dipanggil saat kontrol selesai digeser di mode edit. */
    var onLayoutChanged: (() -> Unit)? = null

    private val density = resources.displayMetrics.density

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * resources.displayMetrics.density
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val editStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.YELLOW
        strokeWidth = 2f * resources.displayMetrics.density
        pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
    }

    // Status sentuhan
    private val pointerCtrl = HashMap<Int, Ctrl>()
    private val pressed = HashSet<Ctrl>()
    private var joyKeys: Set<Int> = emptySet()
    private var knobDx = 0f
    private var knobDy = 0f

    // Status mode edit
    private var dragCtrl: Ctrl? = null
    private var downX = 0f
    private var downY = 0f
    private var moved = false

    private fun cx(c: Ctrl) = c.x * width
    private fun cy(c: Ctrl) = c.y * height
    private fun radius(c: Ctrl) = c.size * density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val a = (opacity * 255).roundToInt()
        for (c in controls) {
            val x = cx(c)
            val y = cy(c)
            val r = radius(c)
            if (c.isJoystick) {
                fill.color = Color.argb((a * 0.35f).roundToInt(), 255, 255, 255)
                canvas.drawCircle(x, y, r, fill)
                stroke.color = Color.argb((a * 0.8f).roundToInt(), 255, 255, 255)
                canvas.drawCircle(x, y, r, stroke)
                fill.color = Color.argb((a * 0.85f).roundToInt(), 255, 255, 255)
                val active = pointerCtrl.containsValue(c)
                canvas.drawCircle(x + if (active) knobDx else 0f, y + if (active) knobDy else 0f, r * 0.42f, fill)
            } else {
                val isDown = c in pressed
                fill.color = if (isDown) Color.argb(a, 124, 108, 242) else Color.argb((a * 0.45f).roundToInt(), 30, 30, 40)
                canvas.drawCircle(x, y, r, fill)
                stroke.color = Color.argb((a * 0.9f).roundToInt(), 255, 255, 255)
                canvas.drawCircle(x, y, r, stroke)
                text.alpha = (a * 1.2f).roundToInt().coerceAtMost(255)
                text.textSize = (r * 0.55f).coerceAtMost(18f * density)
                canvas.drawText(c.label, x, y + text.textSize * 0.35f, text)
            }
            if (editMode) {
                canvas.drawRect(x - r - 6, y - r - 6, x + r + 6, y + r + 6, editStroke)
            }
        }
        if (editMode) {
            text.alpha = 255
            text.textSize = 14f * density
            canvas.drawText("MODE EDIT: geser tombol untuk pindah, ketuk tombol untuk ubah", width / 2f, height * 0.30f, text)
        }
    }

    private fun hit(x: Float, y: Float): Ctrl? = controls.asReversed().firstOrNull { c ->
        val extra = if (c.isJoystick) 1.4f else 1.25f
        hypot(x - cx(c), y - cy(c)) <= radius(c) * extra
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (editMode) return handleEdit(e)

        val idx = e.actionIndex
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val c = hit(e.getX(idx), e.getY(idx))
                if (c == null) {
                    // Sentuhan pertama di luar kontrol -> biarkan game yang menerima.
                    return e.actionMasked != MotionEvent.ACTION_DOWN
                }
                pointerCtrl[e.getPointerId(idx)] = c
                if (c.isJoystick) {
                    updateJoystick(c, e.getX(idx), e.getY(idx))
                } else if (pressed.add(c)) {
                    sendKey(c.key, true)
                }
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) {
                    val c = pointerCtrl[e.getPointerId(i)] ?: continue
                    if (c.isJoystick) updateJoystick(c, e.getX(i), e.getY(i))
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> release(e.getPointerId(idx))
            MotionEvent.ACTION_CANCEL -> releaseAll()
        }
        return true
    }

    private fun updateJoystick(c: Ctrl, x: Float, y: Float) {
        val r = radius(c)
        var dx = x - cx(c)
        var dy = y - cy(c)
        val dist = hypot(dx, dy)
        if (dist > r) {
            dx = dx / dist * r
            dy = dy / dist * r
        }
        knobDx = dx
        knobDy = dy

        val keys = HashSet<Int>()
        if (dist > r * 0.3f) {
            // 8 arah: 0=kanan, 1=kanan-bawah, 2=bawah, ... (sumbu y ke bawah)
            val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
            val sector = (((angle + 360.0) % 360.0) / 45.0).roundToInt() % 8
            when (sector) {
                0 -> keys += KeyEvent.KEYCODE_DPAD_RIGHT
                1 -> { keys += KeyEvent.KEYCODE_DPAD_RIGHT; keys += KeyEvent.KEYCODE_DPAD_DOWN }
                2 -> keys += KeyEvent.KEYCODE_DPAD_DOWN
                3 -> { keys += KeyEvent.KEYCODE_DPAD_LEFT; keys += KeyEvent.KEYCODE_DPAD_DOWN }
                4 -> keys += KeyEvent.KEYCODE_DPAD_LEFT
                5 -> { keys += KeyEvent.KEYCODE_DPAD_LEFT; keys += KeyEvent.KEYCODE_DPAD_UP }
                6 -> keys += KeyEvent.KEYCODE_DPAD_UP
                7 -> { keys += KeyEvent.KEYCODE_DPAD_RIGHT; keys += KeyEvent.KEYCODE_DPAD_UP }
            }
        }
        setJoyKeys(keys)
        invalidate()
    }

    private fun setJoyKeys(keys: Set<Int>) {
        for (k in joyKeys) if (k !in keys) sendKey(k, false)
        for (k in keys) if (k !in joyKeys) sendKey(k, true)
        joyKeys = keys
    }

    private fun release(pointerId: Int) {
        val c = pointerCtrl.remove(pointerId) ?: return
        if (c.isJoystick) {
            knobDx = 0f
            knobDy = 0f
            setJoyKeys(emptySet())
        } else if (!pointerCtrl.containsValue(c) && pressed.remove(c)) {
            sendKey(c.key, false)
        }
        invalidate()
    }

    fun releaseAll() {
        pointerCtrl.clear()
        for (c in pressed) sendKey(c.key, false)
        pressed.clear()
        setJoyKeys(emptySet())
        knobDx = 0f
        knobDy = 0f
        invalidate()
    }

    private fun handleEdit(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragCtrl = hit(e.x, e.y)
                downX = e.x
                downY = e.y
                moved = false
            }
            MotionEvent.ACTION_MOVE -> {
                val c = dragCtrl ?: return true
                if (!moved && hypot(e.x - downX, e.y - downY) > 10 * density) moved = true
                if (moved && width > 0 && height > 0) {
                    c.x = (e.x / width).coerceIn(0.02f, 0.98f)
                    c.y = (e.y / height).coerceIn(0.02f, 0.98f)
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP -> {
                val c = dragCtrl
                if (c != null) {
                    if (moved) onLayoutChanged?.invoke() else onEditTap?.invoke(c)
                }
                dragCtrl = null
            }
            MotionEvent.ACTION_CANCEL -> dragCtrl = null
        }
        return true
    }
}
