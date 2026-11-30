package com.agentku.app.automation

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.agentku.app.R
import com.agentku.app.core.AgentActions
import com.agentku.app.core.AgentState
import com.agentku.app.core.DeviceControl
import com.agentku.app.core.ToolOutput
import com.agentku.app.service.AgentAccessibilityService
import java.util.concurrent.Executors

/**
 * Menjalankan langkah-langkah satu otomasi. Satu otomasi pada satu waktu.
 * Menyalakan layar, membuka kunci geser (bukan PIN/pola), lalu mengeksekusi langkah berurutan.
 */
object AutomationRunner {

    private val executor = Executors.newSingleThreadExecutor()
    private const val CHANNEL_ID = "automation_result"

    fun runAsync(context: Context, id: String) {
        val app = context.applicationContext
        executor.execute {
            val automation = AutomationStore.get(app, id) ?: return@execute
            run(app, automation)
        }
    }

    private fun run(app: Context, a: Automation) {
        val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        @Suppress("DEPRECATION")
        val wl = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "agentku:automation"
        )
        wl.acquire(10 * 60 * 1000L)
        var status = ""
        try {
            status = execute(app, a)
        } catch (e: Exception) {
            status = "Gagal: ${e.message ?: e.javaClass.simpleName}"
        } finally {
            if (wl.isHeld) wl.release()
        }
        AutomationStore.recordRun(app, a.id, System.currentTimeMillis(), status)
        AgentState.addLog("otomasi \"${a.name}\": $status")
        notifyResult(app, a, status)
    }

    private fun execute(app: Context, a: Automation): String {
        val service = waitForService(15_000L)
            ?: return "Gagal: layanan aksesibilitas agentku tidak aktif"
        prepareDevice(app, service)?.let { return "Gagal: $it" }

        val vars = HashMap<String, String>()
        a.steps.forEachIndexed { i, step ->
            AgentState.addLog("otomasi \"${a.name}\": langkah ${i + 1} ${step.type}")
            val out = runStep(app, service, step, vars)
            if (out.isError) {
                return "Gagal di langkah ${i + 1} (${StepSpecs.title(step.type)}): ${out.text}"
            }
        }
        return "Selesai"
    }

    private fun waitForService(timeoutMs: Long): AgentAccessibilityService? {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            AgentAccessibilityService.instance?.let { return it }
            Thread.sleep(250)
        }
        return AgentAccessibilityService.instance
    }

    /** null = siap; selain itu alasan gagal. */
    private fun prepareDevice(app: Context, service: AgentAccessibilityService): String? {
        val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        val km = app.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!pm.isInteractive) Thread.sleep(1200)
        if (!pm.isInteractive) return "layar tidak mau menyala"
        if (km.isKeyguardLocked) {
            if (km.isDeviceSecure) {
                return "perangkat terkunci PIN/pola/sandi; otomasi tidak bisa membuka kunci itu"
            }
            val dm = app.resources.displayMetrics
            DeviceControl.swipe(
                service,
                dm.widthPixels / 2, (dm.heightPixels * 0.85).toInt(),
                dm.widthPixels / 2, (dm.heightPixels * 0.2).toInt(),
                350
            )
            Thread.sleep(900)
            if (km.isKeyguardLocked) return "gagal membuka kunci layar geser"
        }
        return null
    }

    // ---------- langkah ----------

    private fun expand(text: String, vars: Map<String, String>): String =
        text.replace(StepSpecs.VAR_COPIED, vars["salinan"].orEmpty())

    private fun retry(timeoutMs: Long, block: () -> ToolOutput): ToolOutput {
        val end = SystemClock.uptimeMillis() + timeoutMs
        var last = block()
        while (last.isError && SystemClock.uptimeMillis() < end) {
            Thread.sleep(700)
            last = block()
        }
        return last
    }

    private fun runStep(
        app: Context,
        s: AgentAccessibilityService,
        step: Step,
        vars: MutableMap<String, String>
    ): ToolOutput {
        val p = step.params
        fun v(key: String) = expand(p[key].orEmpty(), vars)
        fun num(key: String, default: Long) = p[key]?.trim()?.toLongOrNull() ?: default

        return when (step.type) {
            "launch_app" -> {
                val r = AgentActions.launchApp(s, p["package"].orEmpty())
                if (!r.isError) {
                    AgentActions.awaitScreenChange(s, 4000)
                    Thread.sleep(500)
                }
                r
            }
            "wait" -> {
                Thread.sleep(num("seconds", 1).coerceIn(0, 600) * 1000)
                ToolOutput.ok("menunggu selesai")
            }
            "wait_change" -> AgentActions.awaitScreenChange(s, num("seconds", 5).coerceIn(1, 60) * 1000)
            "click_text" -> {
                val r = retry(8000) { AgentActions.clickText(s, v("text"), 0, false) }
                if (!r.isError) Thread.sleep(700)
                r
            }
            "type_text" -> retry(4000) { AgentActions.typeText(s, v("text"), false) }
            "submit" -> {
                val r = AgentActions.submitText(s)
                if (!r.isError) Thread.sleep(700)
                r
            }
            "copy_text" -> retry(8000) { copyText(app, s, v("text"), vars) }
            "set_clipboard" -> {
                val text = v("text")
                setClipboard(app, text)
                vars["salinan"] = text
                ToolOutput.ok("clipboard terisi")
            }
            "press" -> AgentActions.press(s, p["key"].orEmpty())
            "scroll" -> AgentActions.scroll(s, p["direction"] != "backward")
            "tap" -> AgentActions.tap(s, num("x", -1).toInt(), num("y", -1).toInt())
            "whatsapp_send" -> whatsappSend(app, s, v("phone"), v("message"))
            "quick_tile" -> quickTile(s, v("label"))
            else -> ToolOutput.error("jenis langkah tidak dikenal: ${step.type}")
        }
    }

    private fun setClipboard(app: Context, text: String) {
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("agentku", text))
    }

    private fun copyText(
        app: Context,
        s: AccessibilityService,
        needle: String,
        vars: MutableMap<String, String>
    ): ToolOutput {
        if (needle.isBlank()) return ToolOutput.error("kata yang dicari kosong")
        val root = s.rootInActiveWindow ?: return ToolOutput.error("tidak ada jendela aktif")
        try {
            val node = root.findAccessibilityNodeInfosByText(needle)
                .firstOrNull { it.isVisibleToUser && !it.text.isNullOrBlank() }
                ?: return ToolOutput.error("teks \"$needle\" tidak ditemukan di layar")
            val text = node.text.toString()
            setClipboard(app, text)
            vars["salinan"] = text
            return ToolOutput.ok("disalin ${text.length} karakter")
        } finally {
            root.recycle()
        }
    }

    private fun whatsappSend(
        app: Context,
        s: AccessibilityService,
        phone: String,
        message: String
    ): ToolOutput {
        val digits = phone.filter { it.isDigit() }
        if (digits.length < 8) {
            return ToolOutput.error("nomor tidak valid; pakai format internasional tanpa +, mis. 628123456789")
        }
        val uri = Uri.parse("https://wa.me/$digits?text=${Uri.encode(message)}")
        var launched = false
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            if (app.packageManager.getLaunchIntentForPackage(pkg) == null) continue
            val intent = Intent(Intent.ACTION_VIEW, uri)
                .setPackage(pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                s.startActivity(intent)
                launched = true
                break
            } catch (_: Exception) {
                // coba paket berikutnya
            }
        }
        if (!launched) return ToolOutput.error("WhatsApp tidak terpasang atau tidak bisa dibuka")

        if (s is AgentAccessibilityService) AgentActions.awaitScreenChange(s, 5000)
        Thread.sleep(1500)
        val sent = retry(10_000) {
            val first = AgentActions.clickText(s, "Send", 0, true)
            if (!first.isError) first else AgentActions.clickText(s, "Kirim", 0, true)
        }
        return if (sent.isError) {
            ToolOutput.error("chat terbuka tetapi tombol kirim tidak ditemukan: ${sent.text}")
        } else {
            Thread.sleep(800)
            ToolOutput.ok("pesan WhatsApp dikirim ke $digits")
        }
    }

    private fun quickTile(s: AccessibilityService, label: String): ToolOutput {
        if (label.isBlank()) return ToolOutput.error("nama tile kosong")
        if (!s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)) {
            return ToolOutput.error("gagal membuka Pengaturan Cepat")
        }
        Thread.sleep(1200)
        val r = retry(5000) { AgentActions.clickText(s, label, 0, false) }
        Thread.sleep(500)
        if (Build.VERSION.SDK_INT >= 31) {
            s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        } else {
            s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
        return if (r.isError) {
            ToolOutput.error("tile \"$label\" tidak ditemukan di Pengaturan Cepat: ${r.text}")
        } else {
            ToolOutput.ok("tile \"$label\" diklik")
        }
    }

    // ---------- notifikasi hasil ----------

    private fun notifyResult(app: Context, a: Automation, status: String) {
        val nm = app.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Hasil otomasi", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val n = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("Otomasi: ${a.name}")
            .setContentText(status)
            .setStyle(NotificationCompat.BigTextStyle().bigText(status))
            .setAutoCancel(true)
            .build()
        try {
            nm.notify(a.id.hashCode(), n)
        } catch (_: SecurityException) {
            // izin notifikasi ditolak: abaikan
        }
    }
}
