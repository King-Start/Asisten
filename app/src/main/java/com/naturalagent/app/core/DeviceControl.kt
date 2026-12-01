package com.naturalagent.app.core

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Injeksi gestur dan navigasi lewat AccessibilityService.
 * Fungsi gestur MENUNGGU hasil (true = selesai, false = ditolak/dibatalkan),
 * jadi jangan dipanggil dari main thread (di main thread hanya dikirim, tanpa menunggu).
 */
object DeviceControl {

    fun tap(service: AccessibilityService, x: Int, y: Int): Boolean =
        stroke(service, x, y, x, y, 60)

    fun longPress(service: AccessibilityService, x: Int, y: Int, durationMs: Long = 900): Boolean =
        stroke(service, x, y, x, y, durationMs)

    fun swipe(
        service: AccessibilityService,
        x1: Int, y1: Int,
        x2: Int, y2: Int,
        durationMs: Long = 300
    ): Boolean = stroke(service, x1, y1, x2, y2, durationMs)

    fun press(service: AccessibilityService, action: Int): Boolean =
        service.performGlobalAction(action)

    private fun stroke(
        service: AccessibilityService,
        x1: Int, y1: Int,
        x2: Int, y2: Int,
        durationMs: Long
    ): Boolean {
        val path = Path().apply {
            moveTo(x1.toFloat(), y1.toFloat())
            if (x1 != x2 || y1 != y2) lineTo(x2.toFloat(), y2.toFloat())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        return dispatch(service, gesture, durationMs)
    }

    private fun dispatch(
        service: AccessibilityService,
        gesture: GestureDescription,
        durationMs: Long
    ): Boolean {
        val onMain = Looper.myLooper() == Looper.getMainLooper()
        val latch = CountDownLatch(1)
        val completed = AtomicBoolean(false)
        val callback = object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                completed.set(true)
                latch.countDown()
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                latch.countDown()
            }
        }
        val accepted = service.dispatchGesture(gesture, callback, Handler(Looper.getMainLooper()))
        if (!accepted) return false
        if (onMain) return true // menunggu di main thread = deadlock (callback juga di main)
        latch.await(durationMs + 3000, TimeUnit.MILLISECONDS)
        return completed.get()
    }
}
