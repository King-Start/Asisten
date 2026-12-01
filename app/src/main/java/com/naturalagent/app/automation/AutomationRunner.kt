package com.naturalagent.app.automation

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
import com.naturalagent.app.R
import com.naturalagent.app.core.AgentActions
import com.naturalagent.app.core.AgentState
import com.naturalagent.app.core.DeviceControl
import com.naturalagent.app.core.DeviceSettings
import com.naturalagent.app.core.ToolOutput
import com.naturalagent.app.service.AgentAccessibilityService
import java.util.concurrent.Executors

/**
 * Menjalankan langkah-langkah satu tugas. Satu pekerjaan UI pada satu waktu
 * (tugas terjadwal dan balasan UI dari auto-balas berbagi antrean yang sama).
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

    /** Menjalankan pekerjaan UI lain dalam antrean yang sama. */
    fun submit(block: () -> Unit) {
        executor.execute {
            try {
                block()
            } catch (e: Exception) {
                AgentState.addLog("pekerjaan UI gagal: ${e.message ?: e.javaClass.simpleName}")
            }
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
        AgentState.addLog("tugas \"${a.name}\": $status")
        notifyResult(app, a, status)
    }

    private fun execute(app: Context, a: Automation): String {
        val service = waitForService(15_000L)
            ?: return "Gagal: layanan aksesibilitas agentku tidak aktif"
        prepareDevice(app, service)?.let { return "Gagal: $it" }

        val vars = HashMap<String, String>()
        a.steps.forEachIndexed { i, step ->
            AgentState.addLog("tugas \"${a.name}\": langkah ${i + 1} ${step.type}")
            val out = runStep(app, service, step, vars)
            if (out.isError) {
                return "Gagal di langkah ${i + 1} (${StepSpecs.title(step.type)}): ${out.text}"
            }
        }
        return "Selesai"
    }

    fun waitForService(timeoutMs: Long): AgentAccessibilityService? {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            AgentAccessibilityService.instance?.let { return it }
            Thread.sleep(250)
        }
        return AgentAccessibilityService.instance
    }

    /** null = siap; selain itu alasan gagal. Menyalakan layar dan membuka kunci geser. */
    fun prepareDevice(app: Context, service: AgentAccessibilityService): String? {
        val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        val km = app.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!pm.isInteractive) {
            @Suppress("DEPRECATION")
            val wl = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "agentku:wake"
            )
            wl.acquire(60_000L)
            Thread.sleep(1200)
        }
        if (!pm.isInteractive) return "layar tidak mau menyala"
        if (km.isKeyguardLocked) {
            if (km.isDeviceSecure) {
                return "perangkat terkunci PIN/pola/sandi; tidak bisa dibuka otomatis"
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

    fun retry(timeoutMs: Long, block: () -> ToolOutput): ToolOutput {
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
        fun yes(key: String) = p[key] == "ya"

        return when (step.type) {
            "launch_app" -> {
                val r = AgentActions.launchApp(s, p["package"].orEmpty())
                if (!r.isError) settle(s)
                r
            }
            "open_url" -> openUrl(s, v("url"), p["package"].orEmpty())
            "share_text" -> share(s, p["package"].orEmpty(), v("text"), null, null)
            "share_media" -> share(s, p["package"].orEmpty(), v("text"), p["uri"], p["mime"])
            "click_text" -> {
                val r = retry(8000) {
                    AgentActions.clickTextAny(s, v("text"), 0, yes("exact"), yes("skip_editable"))
                }
                if (!r.isError) Thread.sleep(700)
                r
            }
            "focus_input" -> retry(6000) { AgentActions.focusInput(s) }
            "tap" -> AgentActions.tap(s, num("x", -1).toInt(), num("y", -1).toInt())
            "swipe_dir" -> swipeDir(app, s, p["direction"].orEmpty())
            "scroll" -> AgentActions.scroll(s, p["direction"] != "backward")
            "wait" -> {
                Thread.sleep(num("seconds", 1).coerceIn(0, 600) * 1000)
                ToolOutput.ok("menunggu selesai")
            }
            "wait_change" -> AgentActions.awaitScreenChange(s, num("seconds", 5).coerceIn(1, 60) * 1000)
            "press" -> AgentActions.press(s, p["key"].orEmpty())
            "type_text" -> retry(4000) { AgentActions.typeText(s, v("text"), false) }
            "paste" -> AgentActions.pasteText(s)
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
            "volume" -> DeviceSettings.volumeSet(
                app, p["stream"].orEmpty(), num("percent", 50).toInt(), null
            )
            "ringer" -> DeviceSettings.ringerModeSet(app, p["mode"].orEmpty())
            "flashlight" -> DeviceSettings.flashlightSet(app, p["state"] != "off")
            "quick_tile" -> quickTile(s, v("label"))
            else -> ToolOutput.error("jenis langkah tidak dikenal: ${step.type}")
        }
    }

    private fun settle(s: AgentAccessibilityService) {
        AgentActions.awaitScreenChange(s, 4000)
        Thread.sleep(500)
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

    private fun openUrl(s: AgentAccessibilityService, url: String, pkg: String): ToolOutput {
        if (url.isBlank()) return ToolOutput.error("tautan kosong")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (pkg.isNotBlank()) intent.setPackage(pkg)
        return try {
            s.startActivity(intent)
            settle(s)
            ToolOutput.ok("tautan dibuka")
        } catch (e: Exception) {
            ToolOutput.error("gagal membuka tautan: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun share(
        s: AgentAccessibilityService,
        pkg: String,
        text: String,
        uri: String?,
        mime: String?
    ): ToolOutput {
        if (pkg.isBlank()) return ToolOutput.error("aplikasi tujuan belum dipilih")
        val intent = Intent(Intent.ACTION_SEND)
            .setPackage(pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (!uri.isNullOrBlank()) {
            intent.type = mime?.takeIf { it.isNotBlank() } ?: "*/*"
            intent.putExtra(Intent.EXTRA_STREAM, Uri.parse(uri))
        } else {
            intent.type = "text/plain"
        }
        if (text.isNotBlank()) intent.putExtra(Intent.EXTRA_TEXT, text)
        return try {
            s.startActivity(intent)
            settle(s)
            ToolOutput.ok("dibagikan ke $pkg")
        } catch (e: Exception) {
            ToolOutput.error("gagal membagikan ke $pkg (aplikasi tidak menerima jenis ini?): ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun swipeDir(app: Context, s: AccessibilityService, dir: String): ToolOutput {
        val dm = app.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        return when (dir) {
            "up" -> AgentActions.swipe(s, w / 2, (h * 0.7).toInt(), w / 2, (h * 0.3).toInt(), 350)
            "down" -> AgentActions.swipe(s, w / 2, (h * 0.3).toInt(), w / 2, (h * 0.7).toInt(), 350)
            "left" -> AgentActions.swipe(s, (w * 0.8).toInt(), h / 2, (w * 0.2).toInt(), h / 2, 350)
            "right" -> AgentActions.swipe(s, (w * 0.2).toInt(), h / 2, (w * 0.8).toInt(), h / 2, 350)
            else -> ToolOutput.error("arah tidak dikenal: $dir")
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
            NotificationChannel(CHANNEL_ID, "Hasil tugas", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val n = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("Tugas: ${a.name}")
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
