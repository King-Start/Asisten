package com.naturalagent.app.ui

import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.naturalagent.app.ui.theme.Bg
import com.naturalagent.app.ui.theme.TextPrimary
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Derau deterministik −1..1 supaya goyangan garis stabil antar-frame. */
internal fun noise(i: Int, seed: Int): Float {
    val x = sin(i * 12.9898f + seed * 78.233f) * 43758.5453f
    return (x - floor(x)) * 2f - 1f
}

private fun roundRectPoints(w: Float, h: Float, r: Float, step: Float): List<Offset> {
    val rr = r.coerceAtMost(min(w, h) / 2f).coerceAtLeast(0f)
    val pts = ArrayList<Offset>()
    fun line(x0: Float, y0: Float, x1: Float, y1: Float) {
        val len = hypot(x1 - x0, y1 - y0)
        val n = max(1, (len / step).toInt())
        for (k in 0 until n) {
            val t = k / n.toFloat()
            pts.add(Offset(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t))
        }
    }
    fun arc(cx: Float, cy: Float, a0: Double, a1: Double) {
        val n = 4
        for (k in 0 until n) {
            val a = Math.toRadians(a0 + (a1 - a0) * k / n)
            pts.add(Offset(cx + rr * cos(a).toFloat(), cy + rr * sin(a).toFloat()))
        }
    }
    line(rr, 0f, w - rr, 0f); arc(w - rr, rr, -90.0, 0.0)
    line(w, rr, w, h - rr); arc(w - rr, h - rr, 0.0, 90.0)
    line(w - rr, h, rr, h); arc(rr, h - rr, 90.0, 180.0)
    line(0f, h - rr, 0f, rr); arc(rr, rr, 180.0, 270.0)
    return pts
}

/** Persegi bersudut bulat dengan tepi sedikit bergoyang, digambar sebagai kurva halus. */
fun DrawScope.sketchRoundRect(
    color: Color,
    strokeWidth: Float,
    radius: Float,
    seed: Int,
    jitter: Float,
    inset: Float = 0f
) {
    val w = size.width - 2 * inset
    val h = size.height - 2 * inset
    if (w <= 4f || h <= 4f) return
    val raw = roundRectPoints(w, h, radius, 30.dp.toPx())
    val pts = raw.mapIndexed { i, p ->
        Offset(p.x + inset + noise(i, seed) * jitter, p.y + inset + noise(i + 1000, seed) * jitter)
    }
    val n = pts.size
    fun mid(a: Offset, b: Offset) = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
    var cur = mid(pts[n - 1], pts[0])
    val path = Path()
    path.moveTo(cur.x, cur.y)
    for (i in 0 until n) {
        val c = pts[i]
        val e = mid(c, pts[(i + 1) % n])
        // kuadratik → kubik
        path.cubicTo(
            cur.x + (c.x - cur.x) * 2f / 3f, cur.y + (c.y - cur.y) * 2f / 3f,
            e.x + (c.x - e.x) * 2f / 3f, e.y + (c.y - e.y) * 2f / 3f,
            e.x, e.y
        )
        cur = e
    }
    drawPath(path, color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Bingkai dua goresan: satu tegas, satu lebih tipis dan melenceng, seperti digambar ulang. */
fun DrawScope.sketchBox(color: Color, radius: Float, seed: Int, width: Float = 1.7.dp.toPx()) {
    val j = 1.2.dp.toPx()
    sketchRoundRect(color, width, radius, seed, j, inset = 2.5.dp.toPx())
    sketchRoundRect(color.copy(alpha = color.alpha * 0.40f), width * 0.6f, radius, seed + 17, j * 1.5f, inset = 3.5.dp.toPx())
}

/** Garis lurus dengan goyangan tegak lurus. */
fun DrawScope.sketchLine(color: Color, from: Offset, to: Offset, strokeWidth: Float, seed: Int, jitter: Float) {
    val dx = to.x - from.x
    val dy = to.y - from.y
    val len = hypot(dx, dy)
    if (len < 1f) return
    val nx = -dy / len
    val ny = dx / len
    val n = max(2, (len / 14.dp.toPx()).toInt() + 1)
    val path = Path()
    for (i in 0..n) {
        val t = i / n.toFloat()
        val o = if (i == 0 || i == n) 0f else noise(i, seed) * jitter
        val x = from.x + dx * t + nx * o
        val y = from.y + dy * t + ny * o
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Arsiran diagonal tipis (isi harus dipotong dengan clip oleh pemanggil). */
fun DrawScope.hatch(color: Color, spacing: Float, strokeWidth: Float) {
    var x = -size.height
    while (x < size.width) {
        drawLine(color, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = strokeWidth, cap = StrokeCap.Round)
        x += spacing
    }
}

/** Latar kertas krem dengan butiran halus. */
fun Modifier.paperBackground(): Modifier = this
    .background(Bg)
    .drawWithCache {
        val count = ((size.width * size.height) / 2400f).toInt().coerceIn(200, 1800)
        val dark = List(count) { i ->
            Offset((noise(i, 3) * 0.5f + 0.5f) * size.width, (noise(i, 11) * 0.5f + 0.5f) * size.height)
        }
        val light = List(count / 2) { i ->
            Offset((noise(i, 19) * 0.5f + 0.5f) * size.width, (noise(i, 29) * 0.5f + 0.5f) * size.height)
        }
        onDrawBehind {
            drawPoints(light, PointMode.Points, Color(0x30FFFFFF), 2.2f, StrokeCap.Round)
            drawPoints(dark, PointMode.Points, Color(0x185A4632), 1.5f, StrokeCap.Round)
        }
    }

internal val InkColor = TextPrimary
