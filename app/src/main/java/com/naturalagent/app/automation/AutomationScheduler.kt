package com.naturalagent.app.automation

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

/** Memasang alarm presisi (membangunkan perangkat) untuk otomasi yang aktif. */
object AutomationScheduler {

    const val ACTION_RUN = "com.naturalagent.app.action.RUN_AUTOMATION"
    const val EXTRA_ID = "automation_id"

    /** Waktu picu berikutnya setelah nowMs, atau null bila tidak ada. */
    fun nextTrigger(a: Automation, nowMs: Long = System.currentTimeMillis()): Long? {
        val cal = Calendar.getInstance()
        for (offset in 0..7) {
            cal.timeInMillis = nowMs
            cal.add(Calendar.DAY_OF_YEAR, offset)
            cal.set(Calendar.HOUR_OF_DAY, a.hour)
            cal.set(Calendar.MINUTE, a.minute)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            if (cal.timeInMillis <= nowMs) continue
            if (a.daysMask == 0) return cal.timeInMillis
            val dow = cal.get(Calendar.DAY_OF_WEEK) // 1 = Minggu
            if ((a.daysMask and (1 shl (dow - 1))) != 0) return cal.timeInMillis
        }
        return null
    }

    /** @return waktu alarm yang dipasang, atau null bila tidak aktif / tidak ada jadwal. */
    fun schedule(context: Context, a: Automation): Long? {
        cancel(context, a.id)
        if (!a.enabled) return null
        val at = nextTrigger(a) ?: return null
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context, a.id)
        val canExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        try {
            if (canExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
        return at
    }

    fun cancel(context: Context, id: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pendingIntent(context, id))
    }

    fun scheduleAll(context: Context) {
        AutomationStore.all(context).forEach { schedule(context, it) }
    }

    private fun pendingIntent(context: Context, id: String): PendingIntent {
        val intent = Intent(context, AutomationReceiver::class.java)
            .setAction(ACTION_RUN)
            .putExtra(EXTRA_ID, id)
        return PendingIntent.getBroadcast(
            context, id.hashCode(), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}
