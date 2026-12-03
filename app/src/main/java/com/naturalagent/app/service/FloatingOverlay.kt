package com.naturalagent.app.service

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.naturalagent.app.ChatActivity
import com.naturalagent.app.core.AgentPrefs
import kotlin.math.abs

/**
 * Tombol mengambang + kartu hasil tugas. Memakai jendela overlay milik layanan aksesibilitas
 * (TYPE_ACCESSIBILITY_OVERLAY) sehingga tidak butuh izin "tampil di atas aplikasi lain".
 * Semua fungsi harus dipanggil dari main thread.
 */
object FloatingOverlay {
    private const val INK = 0xFF2A2521.toInt()
    private const val PAPER = 0xFFF4ECDA.toInt()

    private val handler = Handler(Looper.getMainLooper())
    private var bubble: BubbleView? = null
    private var resultCard: View? = null
    private var hideRunnable: Runnable? = null

    private fun wm(): WindowManager? =
        AgentAccessibilityService.instance?.getSystemService(Context.WINDOW_SERVICE) as? WindowManager

    private fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    fun restore(context: Context) {
        if (AgentPrefs(context).floatingEnabled) showBubble(context)
    }

    fun showBubble(context: Context): Boolean {
        val service = AgentAccessibilityService.instance ?: return false
        val manager = wm() ?: return false
        val prefs = AgentPrefs(service)
        if (bubble != null) { bubble?.style = prefs.floatingStyle; bubble?.invalidate(); return true }

        val size = service.dp(56)
        val params = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.floatingX
            y = prefs.floatingY
        }
        val view = BubbleView(service, prefs.floatingStyle)
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        view.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = params.x; startY = params.y; moved = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (abs(dx) > service.dp(8) || abs(dy) > service.dp(8)) moved = true
                    if (moved) {
                        params.x = (startX + dx).toInt(); params.y = (startY + dy).toInt()
                        try { manager.updateViewLayout(view, params) } catch (_: Exception) { }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) { prefs.floatingX = params.x; prefs.floatingY = params.y } else openChat(service)
                    true
                }
                else -> false
            }
        }
        return try {
            manager.addView(view, params)
            bubble = view
            true
        } catch (_: Exception) {
            false
        }
    }

    fun refreshStyle(context: Context) {
        bubble?.let { it.style = AgentPrefs(context).floatingStyle; it.invalidate() }
    }

    fun hideBubble() {
        bubble?.let { try { wm()?.removeView(it) } catch (_: Exception) { } }
        bubble = null
    }

    fun hideAll() {
        hideResult()
        hideBubble()
    }

    private fun openChat(context: Context) {
        try {
            context.startActivity(
                Intent(context, ChatActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        } catch (_: Exception) { }
    }

    fun hideResult() {
        hideRunnable?.let { handler.removeCallbacks(it) }
        hideRunnable = null
        resultCard?.let { try { wm()?.removeView(it) } catch (_: Exception) { } }
        resultCard = null
    }

    /** @return false bila overlay tidak tersedia (layanan belum tersambung). */
    fun showResult(context: Context, text: String): Boolean {
        val service = AgentAccessibilityService.instance ?: return false
        val manager = wm() ?: return false
        hideResult()

        val bg = GradientDrawable().apply {
            setColor(PAPER); setStroke(service.dp(2), INK); cornerRadius = service.dp(18).toFloat()
        }
        fun label(t: String, sp: Float, bold: Boolean) = TextView(service).apply {
            this.text = t; textSize = sp; setTextColor(INK)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }
        val body = label(text.ifBlank { "Selesai." }, 14f, false).apply { maxLines = 8 }
        fun button(t: String, onClick: () -> Unit) = label(t, 14f, true).apply {
            setPadding(service.dp(14), service.dp(8), service.dp(14), service.dp(8))
            background = GradientDrawable().apply { setStroke(service.dp(1), INK); cornerRadius = service.dp(12).toFloat() }
            setOnClickListener { onClick() }
        }
        val buttons = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, service.dp(12), 0, 0)
            addView(button("Buka obrolan") { hideResult(); openChat(service) })
            addView(View(service), LinearLayout.LayoutParams(service.dp(10), 1))
            addView(button("Tutup") { hideResult() })
        }
        val card = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(service.dp(18), service.dp(16), service.dp(18), service.dp(16))
            addView(label("Tugas selesai", 15f, true))
            addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = service.dp(6) })
            addView(buttons)
        }
        val params = WindowManager.LayoutParams(
            service.resources.displayMetrics.widthPixels - service.dp(32),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = service.dp(72)
        }
        return try {
            manager.addView(card, params)
            resultCard = card
            hideRunnable = Runnable { hideResult() }.also { handler.postDelayed(it, 25_000) }
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Gaya tombol: 0 cakram tinta, 1 cakram kertas, 2 cincin, 3 kotak, 4 segitiga. */
    class BubbleView(context: Context, var style: Int) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(c: Canvas) {
            val w = width.toFloat()
            val cx = w / 2f
            val cy = height / 2f
            val r = w / 2f
            val d = resources.displayMetrics.density
            p.style = Paint.Style.FILL
            when (style) {
                0 -> {
                    p.color = INK; c.drawCircle(cx, cy, r * 0.78f, p)
                    p.color = PAPER; c.drawCircle(cx, cy, r * 0.2f, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = 2f * d; p.color = Color.argb(90, 42, 37, 33)
                    c.drawCircle(cx, cy, r * 0.94f, p)
                }
                1 -> {
                    p.color = PAPER; c.drawCircle(cx, cy, r * 0.78f, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f * d; p.color = INK
                    c.drawCircle(cx, cy, r * 0.78f, p)
                    p.style = Paint.Style.FILL; c.drawCircle(cx, cy, r * 0.18f, p)
                }
                2 -> {
                    p.style = Paint.Style.STROKE; p.strokeWidth = 4f * d; p.color = INK
                    c.drawCircle(cx, cy, r * 0.7f, p)
                    p.style = Paint.Style.FILL; p.color = Color.argb(60, 244, 236, 218); c.drawCircle(cx, cy, r * 0.7f, p)
                }
                3 -> {
                    p.color = INK; c.drawRoundRect(RectF(cx - r * 0.72f, cy - r * 0.72f, cx + r * 0.72f, cy + r * 0.72f), 12f * d, 12f * d, p)
                    p.color = PAPER; c.drawCircle(cx, cy, r * 0.18f, p)
                }
                else -> {
                    p.color = INK
                    val path = Path().apply {
                        moveTo(cx - r * 0.45f, cy - r * 0.62f); lineTo(cx + r * 0.68f, cy); lineTo(cx - r * 0.45f, cy + r * 0.62f); close()
                    }
                    c.drawPath(path, p)
                }
            }
        }
    }
}
