package com.naturalagent.app.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager

/** Menerima alarm otomasi, serta boot/ganti waktu/update untuk memasang ulang alarm. */
class AutomationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            AutomationScheduler.ACTION_RUN -> {
                val id = intent.getStringExtra(AutomationScheduler.EXTRA_ID) ?: return
                val automation = AutomationStore.get(app, id) ?: return
                if (!automation.enabled) return

                // jaga CPU tetap hidup sampai runner mengambil alih
                val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
                pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "agentku:alarm").acquire(30_000L)

                if (automation.daysMask == 0) {
                    AutomationStore.setEnabled(app, id, false) // sekali saja
                } else {
                    AutomationScheduler.schedule(app, automation) // jadwalkan kemunculan berikutnya
                }
                AutomationRunner.runAsync(app, id)
            }

            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> AutomationScheduler.scheduleAll(app)
        }
    }
}
