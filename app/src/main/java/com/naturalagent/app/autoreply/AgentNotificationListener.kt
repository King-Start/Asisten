package com.naturalagent.app.autoreply

import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.naturalagent.app.core.AgentState

/** Menerima notifikasi masuk untuk fitur auto-balas. Butuh "Akses notifikasi" dari pengguna. */
class AgentNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        try {
            AutoReplyEngine.onPosted(applicationContext, sbn)
        } catch (e: Exception) {
            AgentState.addLog("auto-balas error: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    companion object {
        fun isGranted(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }
}
