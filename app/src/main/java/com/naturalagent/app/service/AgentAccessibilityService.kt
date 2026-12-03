package com.naturalagent.app.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.naturalagent.app.core.AgentState
import com.naturalagent.app.core.DeviceControl
import com.naturalagent.app.core.ScreenReader
import java.util.concurrent.atomic.AtomicLong

/**
 * Layanan aksesibilitas: baca layar + injeksi tindakan.
 * Tidak ada polling — semua aksi dipicu permintaan (hemat baterai).
 * Perintah datang lewat referensi langsung dari proses aplikasi yang sama,
 * karena startService dilarang untuk service dengan izin BIND_ACCESSIBILITY_SERVICE.
 */
class AgentAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        AgentState.setServiceConnected(true)
        AgentState.addLog("layanan tersambung")
        FloatingOverlay.restore(this)
    }

    private val changeCounter = AtomicLong(0)

    @Volatile
    private var lastChangeAt = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Hanya menghitung perubahan (untuk await_screen_change); isi layar tidak dibaca di sini.
        when (event?.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                lastChangeAt = SystemClock.uptimeMillis()
                changeCounter.incrementAndGet()
            }
        }
    }

    fun changeCount(): Long = changeCounter.get()

    fun millisSinceLastChange(): Long = SystemClock.uptimeMillis() - lastChangeAt

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        FloatingOverlay.hideAll()
        instance = null
        AgentState.setServiceConnected(false)
        super.onDestroy()
    }

    /** Baca hierarki layar saat ini lalu publikasikan hasilnya. */
    fun readScreen(maxDepth: Int = 100) {
        val snapshot = ScreenReader.capture(this, maxDepth)
        AgentState.publishSnapshot(snapshot)
        AgentState.addLog("baca layar: ${snapshot.summary}")
    }

    fun tapAt(x: Int, y: Int) {
        DeviceControl.tap(this, x, y)
        AgentState.addLog("tap di $x,$y")
    }

    fun swipeBetween(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long = 300) {
        DeviceControl.swipe(this, x1, y1, x2, y2, durationMs)
        AgentState.addLog("swipe $x1,$y1 -> $x2,$y2")
    }

    fun pressKey(key: String): Boolean {
        val action = when (key) {
            KEY_HOME -> GLOBAL_ACTION_HOME
            KEY_BACK -> GLOBAL_ACTION_BACK
            KEY_RECENTS -> GLOBAL_ACTION_RECENTS
            else -> null
        } ?: return false
        AgentState.addLog("tombol sistem: $key")
        return DeviceControl.press(this, action)
    }

    companion object {
        @Volatile
        var instance: AgentAccessibilityService? = null
            private set

        const val KEY_HOME = "home"
        const val KEY_BACK = "back"
        const val KEY_RECENTS = "recents"

        /** Apakah layanan ini diaktifkan user di pengaturan aksesibilitas sistem? */
        fun isEnabledByUser(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val full = ComponentName(context, AgentAccessibilityService::class.java)
                .flattenToString()
            val short = ComponentName(context, AgentAccessibilityService::class.java)
                .flattenToShortString()
            return enabled.split(':').any { it == full || it == short }
        }
    }
}
