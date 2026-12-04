package com.naturalagent.app.core

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityNodeInfo
import com.naturalagent.app.service.AgentAccessibilityService
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Hasil satu eksekusi tool: teks untuk agen + penanda error (+ gambar opsional). */
class ToolOutput(
    val text: String,
    val isError: Boolean = false,
    val imageBase64: String? = null,
    val imageMime: String? = null
) {
    companion object {
        fun ok(text: String) = ToolOutput(text, false)
        fun error(text: String) = ToolOutput(text, true)
        fun image(text: String, base64: String, mime: String) = ToolOutput(text, false, base64, mime)
    }
}

/**
 * Operasi perangkat tingkat tinggi. Semua fungsi sinkron dan aman dipanggil dari
 * thread server (bukan main thread).
 */
object AgentActions {

    private const val LONG_PRESS_DEFAULT_MS = 900L

    // ---------- status ----------

    fun deviceStatus(context: Context, service: AccessibilityService?): JSONObject {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val dm = context.resources.displayMetrics
        val active = service != null
        val screenOn = pm.isInteractive
        val unlocked = !km.isKeyguardLocked
        val foreground = service?.rootInActiveWindow?.packageName?.toString()

        val json = JSONObject()
        json.put("ready", active && screenOn && unlocked)
        json.put("service_active", active)
        json.put("screen_on", screenOn)
        json.put("unlocked", unlocked)
        json.put("foreground_package", foreground ?: JSONObject.NULL)
        json.put("screen", JSONObject().put("width", dm.widthPixels).put("height", dm.heightPixels))
        json.put("android_sdk", Build.VERSION.SDK_INT)
        val hint = when {
            !active -> "Layanan aksesibilitas belum aktif. Minta pengguna mengaktifkannya di aplikasi agentku."
            !screenOn -> "Layar mati. Minta pengguna menyalakan layar."
            !unlocked -> "Perangkat terkunci. Minta pengguna membuka kunci layar."
            else -> null
        }
        if (hint != null) json.put("hint", hint)
        return json
    }

    // ---------- gestur ----------

    fun tap(s: AccessibilityService, x: Int, y: Int): ToolOutput {
        outOfScreen(s, x to y)?.let { return it }
        return if (DeviceControl.tap(s, x, y)) ToolOutput.ok("tap di $x,$y")
        else ToolOutput.error("tap di $x,$y gagal atau dibatalkan sistem")
    }

    fun longPress(s: AccessibilityService, x: Int, y: Int, durationMs: Long?): ToolOutput {
        outOfScreen(s, x to y)?.let { return it }
        val d = durationMs ?: LONG_PRESS_DEFAULT_MS
        return if (DeviceControl.longPress(s, x, y, d)) ToolOutput.ok("tekan lama di $x,$y (${d}ms)")
        else ToolOutput.error("tekan lama di $x,$y gagal atau dibatalkan sistem")
    }

    fun swipe(
        s: AccessibilityService,
        x1: Int, y1: Int, x2: Int, y2: Int,
        durationMs: Long
    ): ToolOutput {
        outOfScreen(s, x1 to y1, x2 to y2)?.let { return it }
        return if (DeviceControl.swipe(s, x1, y1, x2, y2, durationMs))
            ToolOutput.ok("swipe $x1,$y1 -> $x2,$y2")
        else ToolOutput.error("swipe gagal atau dibatalkan sistem")
    }

    private fun outOfScreen(s: AccessibilityService, vararg points: Pair<Int, Int>): ToolOutput? {
        val dm = s.resources.displayMetrics
        for ((x, y) in points) {
            if (x < 0 || y < 0 || x >= dm.widthPixels || y >= dm.heightPixels) {
                return ToolOutput.error(
                    "koordinat ($x,$y) di luar layar (${dm.widthPixels}x${dm.heightPixels})"
                )
            }
        }
        return null
    }

    // ---------- navigasi ----------

    fun press(s: AccessibilityService, key: String): ToolOutput {
        val action = when (key.trim().lowercase(Locale.ROOT)) {
            "back" -> AccessibilityService.GLOBAL_ACTION_BACK
            "home" -> AccessibilityService.GLOBAL_ACTION_HOME
            "recents" -> AccessibilityService.GLOBAL_ACTION_RECENTS
            else -> return ToolOutput.error("tombol tidak dikenal: \"$key\" (pakai back, home, atau recents)")
        }
        return if (DeviceControl.press(s, action)) ToolOutput.ok("tombol $key ditekan")
        else ToolOutput.error("sistem menolak tombol $key")
    }

    // ---------- aksi berbasis elemen (dicari ulang saat eksekusi) ----------

    fun clickText(
        s: AccessibilityService,
        text: String,
        index: Int,
        exact: Boolean,
        skipEditable: Boolean = false
    ): ToolOutput {
        if (text.isBlank()) return ToolOutput.error("label yang dicari kosong")
        val root = s.rootInActiveWindow ?: return ToolOutput.error("tidak ada jendela aktif")
        val matches = ArrayList<AccessibilityNodeInfo>()
        try {
            var visited = 0
            fun walk(node: AccessibilityNodeInfo, depth: Int) {
                if (visited++ >= 2500 || depth > 50 || !node.isVisibleToUser) return
                val labels = listOfNotNull(node.text?.toString(), node.contentDescription?.toString())
                    .filter { it.isNotBlank() }
                val found = labels.any { label ->
                    if (exact) label.equals(text, ignoreCase = true)
                    else label.contains(text, ignoreCase = true)
                }
                if (found && node.isEnabled && (!skipEditable || !node.isEditable)) {
                    matches.add(AccessibilityNodeInfo.obtain(node))
                }
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i) ?: continue
                    try { walk(child, depth + 1) } finally { child.recycle() }
                }
            }
            walk(root, 0)
            if (matches.isEmpty()) return ToolOutput.error("tidak ada elemen terlihat dengan teks/deskripsi \"$text\"")
            if (index !in matches.indices) {
                return ToolOutput.error("index $index di luar jangkauan (${matches.size} elemen cocok)")
            }
            val target = matches[index]
            val bounds = Rect()
            target.getBoundsInScreen(bounds)
            var candidate: AccessibilityNodeInfo? = AccessibilityNodeInfo.obtain(target)
            var hops = 0
            while (candidate != null && !candidate.isClickable && hops < 8) {
                val parent = candidate.parent
                candidate.recycle()
                candidate = parent
                hops++
            }
            val clicked = candidate?.let {
                val ok = it.isClickable && it.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                it.recycle()
                ok
            } ?: false
            if (clicked) return ToolOutput.ok("klik \"$text\" (${matches.size} cocok, index $index)")
            // Cadangan: gestur di tengah node. Untuk label anak dari tombol ikon, pakai bounds tombol induk.
            val clickBounds = Rect(bounds)
            var parent = target.parent
            var parentHops = 0
            while (parent != null && parentHops < 8) {
                if (parent.isClickable) {
                    parent.getBoundsInScreen(clickBounds)
                    parent.recycle()
                    parent = null
                    break
                }
                val next = parent.parent
                parent.recycle()
                parent = next
                parentHops++
            }
            parent?.recycle()
            return tap(s, clickBounds.centerX(), clickBounds.centerY())
        } finally {
            matches.forEach { runCatching { it.recycle() } }
            root.recycle()
        }
    }

    /** Beberapa kemungkinan teks dipisah "|"; yang pertama berhasil dipakai. */
    fun clickTextAny(
        s: AccessibilityService,
        alternatives: String,
        index: Int,
        exact: Boolean,
        skipEditable: Boolean
    ): ToolOutput {
        val options = alternatives.split('|').map { it.trim() }.filter { it.isNotEmpty() }
        if (options.isEmpty()) return ToolOutput.error("teks yang diklik kosong")
        for (o in options) {
            val r = clickText(s, o, index, exact, skipEditable)
            if (!r.isError) return r
        }
        return ToolOutput.error("tidak ada elemen terlihat untuk: ${options.joinToString(" / ")}")
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
        if (depth > 40) return null
        if (node.isEditable && node.isVisibleToUser && node.isEnabled) {
            return AccessibilityNodeInfo.obtain(node)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = try {
                findFirstEditable(child, depth + 1)
            } finally {
                child.recycle()
            }
            if (found != null) return found
        }
        return null
    }

    /** Mengklik kolom input pertama yang terlihat supaya siap diketik. */
    fun focusInput(s: AccessibilityService): ToolOutput {
        val root = s.rootInActiveWindow ?: return ToolOutput.error("tidak ada jendela aktif")
        var target: AccessibilityNodeInfo? = null
        try {
            val editable = findFirstEditable(root, 0)
                ?: return ToolOutput.error("tidak ada kolom input yang terlihat")
            target = editable
            val clicked = editable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            val focused = editable.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            Thread.sleep(400)
            return if (clicked || focused) ToolOutput.ok("kolom input difokuskan")
            else ToolOutput.error("aplikasi menolak fokus ke kolom input")
        } finally {
            target?.recycle()
            root.recycle()
        }
    }

    fun pasteText(s: AccessibilityService): ToolOutput {
        val focus = s.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: return ToolOutput.error("tidak ada kolom input yang terfokus")
        try {
            return if (focus.performAction(AccessibilityNodeInfo.ACTION_PASTE)) ToolOutput.ok("clipboard ditempel")
            else ToolOutput.error("aplikasi menolak aksi tempel")
        } finally {
            focus.recycle()
        }
    }

    fun typeText(s: AccessibilityService, text: String, append: Boolean): ToolOutput {
        val focus = s.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: return ToolOutput.error(
                "tidak ada kolom input yang terfokus. Tap kolom input dulu, lalu ulangi type_text."
            )
        try {
            if (!focus.isEditable) return ToolOutput.error("elemen terfokus bukan kolom input yang bisa diedit")
            if (append && focus.isPassword) {
                return ToolOutput.error("append tidak didukung di kolom sandi; pakai append=false")
            }
            val current = if (focus.isShowingHintText) "" else focus.text?.toString().orEmpty()
            val newText = if (append) current + text else text
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
            }
            return if (focus.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                ToolOutput.ok("teks diketik (${text.length} karakter${if (append) ", ditambahkan" else ""})")
            } else {
                ToolOutput.error("aplikasi menolak input teks pada kolom ini")
            }
        } finally {
            focus.recycle()
        }
    }

    fun scroll(s: AccessibilityService, forward: Boolean): ToolOutput {
        val root = s.rootInActiveWindow ?: return ToolOutput.error("tidak ada jendela aktif")
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        var best: AccessibilityNodeInfo? = null
        try {
            var bestArea = -1L
            stack.addLast(AccessibilityNodeInfo.obtain(root))
            var visited = 0
            val r = Rect()
            while (stack.isNotEmpty() && visited < 2000) {
                val n = stack.removeLast()
                try {
                    visited++
                    if (n.isScrollable && n.isVisibleToUser) {
                        n.getBoundsInScreen(r)
                        val area = r.width().toLong() * r.height().toLong()
                        if (area > bestArea) {
                            bestArea = area
                            best?.recycle()
                            best = AccessibilityNodeInfo.obtain(n)
                        }
                    }
                    for (i in 0 until n.childCount) {
                        n.getChild(i)?.let { stack.addLast(it) }
                    }
                } finally {
                    n.recycle()
                }
            }
            val target = best ?: return ToolOutput.error("tidak ada elemen yang bisa di-scroll di layar")
            val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            return if (target.performAction(action)) {
                ToolOutput.ok(if (forward) "scroll maju" else "scroll mundur")
            } else {
                ToolOutput.error("tidak bisa scroll lagi ke arah itu (mungkin sudah di ujung)")
            }
        } finally {
            while (stack.isNotEmpty()) runCatching { stack.removeLast().recycle() }
            best?.recycle()
            root.recycle()
        }
    }

    // ---------- aksi berbasis nid (dari get_screen_state) ----------

    private class Resolved(val node: AccessibilityNodeInfo?, val error: String?)

    private fun resolveNode(s: AccessibilityService, nid: Int): Resolved {
        val ref = NodeRegistry.get(nid) ?: return Resolved(
            null, "nid $nid tidak dikenal. Panggil get_screen_state dulu, lalu pakai nid dari hasilnya."
        )
        val root = s.rootInActiveWindow ?: return Resolved(null, "tidak ada jendela aktif")
        var node: AccessibilityNodeInfo? = null
        try {
            if (root.packageName?.toString() != ref.pkg) {
                return Resolved(null, "aplikasi di layar sudah berganti. Panggil get_screen_state lagi.")
            }
            node = AccessibilityNodeInfo.obtain(root)
            for (idx in ref.path) {
                val parent = node ?: return Resolved(null, "layar sudah berubah (nid $nid hilang). Panggil get_screen_state lagi.")
                val child = parent.getChild(idx)
                parent.recycle()
                node = null
                if (child == null) {
                    return Resolved(null, "layar sudah berubah (nid $nid hilang). Panggil get_screen_state lagi.")
                }
                node = child
            }
            val resolvedNode = node ?: return Resolved(null, "elemen nid $nid tidak ditemukan")
            val bounds = Rect()
            resolvedNode.getBoundsInScreen(bounds)
            val sameClass = resolvedNode.className?.toString() == ref.className
            val sameText = resolvedNode.text?.toString() == ref.text &&
                resolvedNode.contentDescription?.toString() == ref.desc
            if (!sameClass || !(sameText || bounds == ref.bounds)) {
                return Resolved(null, "elemen nid $nid sudah berubah. Panggil get_screen_state lagi.")
            }
            node = null // Ownership transfers to the caller.
            return Resolved(resolvedNode, null)
        } finally {
            node?.recycle()
            root.recycle()
        }
    }

    fun clickNode(s: AccessibilityService, nid: Int, long: Boolean): ToolOutput {
        val resolved = resolveNode(s, nid)
        val node = resolved.node ?: return ToolOutput.error(resolved.error ?: "elemen tidak ditemukan")
        var target: AccessibilityNodeInfo? = AccessibilityNodeInfo.obtain(node)
        try {
            val wanted = if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
            var hops = 0
            while (target != null && hops < 8) {
                val current = target
                val can = if (long) current.isLongClickable else current.isClickable
                if (can) {
                    if (current.performAction(wanted)) {
                        return ToolOutput.ok((if (long) "klik tahan" else "klik") + " elemen nid $nid")
                    }
                    break
                }
                val parent = current.parent
                current.recycle()
                target = parent
                hops++
            }
            val r = Rect()
            node.getBoundsInScreen(r)
            return if (long) longPress(s, r.centerX(), r.centerY(), null)
            else tap(s, r.centerX(), r.centerY())
        } finally {
            target?.recycle()
            node.recycle()
        }
    }

    fun submitText(s: AccessibilityService): ToolOutput {
        val focus = s.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: return ToolOutput.error("tidak ada kolom input yang terfokus. Tap kolom input dulu.")
        try {
            if (Build.VERSION.SDK_INT < 30) return ToolOutput.error("submit_text butuh Android 11+")
            val accepted = focus.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            return if (accepted) ToolOutput.ok("Enter/aksi IME dikirim")
            else ToolOutput.error("aplikasi menolak aksi Enter. Cari tombol kirim/cari di layar lalu klik.")
        } finally {
            focus.recycle()
        }
    }

    // ---------- menunggu & screenshot ----------

    private const val QUIET_MS = 350L

    fun awaitScreenChange(s: AgentAccessibilityService, timeoutMs: Long): ToolOutput {
        val start = SystemClock.uptimeMillis()
        val before = s.changeCount()
        var changed = false
        while (true) {
            val elapsed = SystemClock.uptimeMillis() - start
            if (elapsed >= timeoutMs) break
            if (!changed && s.changeCount() != before) changed = true
            if (changed && s.millisSinceLastChange() >= QUIET_MS) {
                return ToolOutput.ok("layar berubah dan sudah stabil (${elapsed}ms)")
            }
            Thread.sleep(50)
        }
        return if (changed) ToolOutput.ok("layar berubah tetapi masih bergerak saat batas waktu habis")
        else ToolOutput.ok("tidak ada perubahan layar dalam ${timeoutMs}ms")
    }

    private val screenshotExecutor by lazy { Executors.newSingleThreadExecutor() }

    fun takeScreenshot(s: AccessibilityService): ToolOutput {
        if (Build.VERSION.SDK_INT < 30) return ToolOutput.error("screenshot butuh Android 11+")
        val latch = CountDownLatch(1)
        val result = AtomicReference<ToolOutput>()
        s.takeScreenshot(
            Display.DEFAULT_DISPLAY,
            screenshotExecutor,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                    try {
                        val hw = screenshot.hardwareBuffer
                        val wrapped = Bitmap.wrapHardwareBuffer(hw, screenshot.colorSpace)
                        if (wrapped == null) {
                            hw.close()
                            result.set(ToolOutput.error("gagal membaca hasil screenshot"))
                            return
                        }
                        val soft = wrapped.copy(Bitmap.Config.ARGB_8888, false)
                        hw.close()
                        val maxW = 1080
                        val scaled = if (soft.width > maxW) {
                            Bitmap.createScaledBitmap(soft, maxW, (soft.height * maxW.toFloat() / soft.width).toInt(), true)
                        } else soft
                        val bos = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 70, bos)
                        val b64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
                        result.set(
                            ToolOutput.image("screenshot ${scaled.width}x${scaled.height}", b64, "image/jpeg")
                        )
                    } catch (e: Exception) {
                        result.set(ToolOutput.error("gagal memproses screenshot: ${e.message}"))
                    } finally {
                        latch.countDown()
                    }
                }

                override fun onFailure(errorCode: Int) {
                    val msg = when (errorCode) {
                        2 -> "izin screenshot belum aktif. Matikan lalu nyalakan lagi layanan aksesibilitas agentku."
                        3 -> "terlalu cepat, tunggu sekitar 1 detik antar screenshot"
                        else -> "screenshot gagal (kode $errorCode)"
                    }
                    result.set(ToolOutput.error(msg))
                    latch.countDown()
                }
            }
        )
        if (!latch.await(10, TimeUnit.SECONDS)) return ToolOutput.error("screenshot kehabisan waktu")
        return result.get() ?: ToolOutput.error("screenshot gagal")
    }

    // ---------- aplikasi ----------

    fun launchApp(s: AccessibilityService, packageName: String): ToolOutput {
        val intent = s.packageManager.getLaunchIntentForPackage(packageName)
            ?: return ToolOutput.error(
                "aplikasi \"$packageName\" tidak ditemukan atau tidak punya activity peluncur (coba list_apps)"
            )
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return try {
            s.startActivity(intent)
            ToolOutput.ok("membuka $packageName")
        } catch (e: Exception) {
            ToolOutput.error("gagal membuka $packageName: ${e.message}")
        }
    }

    @Suppress("DEPRECATION")
    fun listApps(pm: PackageManager, query: String?, limit: Int = 100): ToolOutput {
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val q = query?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val items = pm.queryIntentActivities(main, 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .distinctBy { it.second }
            .filter { q.isEmpty() || it.first.lowercase(Locale.ROOT).contains(q) || it.second.lowercase(Locale.ROOT).contains(q) }
            .sortedBy { it.first.lowercase(Locale.ROOT) }
        val arr = JSONArray()
        items.take(limit).forEach { (label, pkg) ->
            arr.put(JSONObject().put("label", label).put("package", pkg))
        }
        val result = JSONObject()
            .put("count", items.size)
            .put("returned", arr.length())
            .put("apps", arr)
        return ToolOutput.ok(result.toString())
    }
}
