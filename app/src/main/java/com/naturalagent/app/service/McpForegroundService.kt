package com.naturalagent.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.naturalagent.app.R
import com.naturalagent.app.SettingsActivity
import com.naturalagent.app.core.AgentState
import com.naturalagent.app.mcp.McpConfig
import com.naturalagent.app.mcp.McpServer
import com.naturalagent.app.mcp.McpTools

/**
 * Foreground service (tipe connectedDevice) yang menjaga server MCP tetap hidup.
 * Memulai ulang service = memulai ulang server (menerapkan port/IP/mode LAN terbaru).
 */
class McpForegroundService : Service() {

    private var server: McpServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(
            CHANNEL_ID, "Server MCP", NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            McpConfig(this).enabled = false
            AgentState.clearServerError()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!McpConfig(this).enabled) {
            stopSelf()
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(
            this,
            NOTIF_ID,
            buildNotification("Menyalakan server MCP…"),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        )
        startServer()
        // Android may recreate the process after reclaiming memory; startServer re-reads
        // the saved port/LAN setting and still requires the user's switch to remain enabled.
        return START_STICKY
    }

    private fun startServer() {
        server?.stop()
        server = null
        val config = McpConfig(this)
        val srv = McpServer(
            tokenProvider = { config.token() },
            tools = McpTools(applicationContext, config)
        )
        try {
            val endpoint = srv.start(config.port, config.bindLan)
            server = srv
            AgentState.setServerRunning(endpoint)
            AgentState.addLog("server MCP berjalan di $endpoint")
            getSystemService(NotificationManager::class.java)
                .notify(NOTIF_ID, buildNotification("Berjalan di $endpoint"))
        } catch (e: Exception) {
            val msg = e.message ?: e.javaClass.simpleName
            AgentState.setServerFailed(msg)
            AgentState.addLog("server MCP gagal: $msg")
            stopSelf()
        }
    }

    private fun buildNotification(text: String): Notification {
        val stop = PendingIntent.getService(
            this, 0,
            Intent(this, McpForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, SettingsActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("agentku — server MCP")
            .setContentText(text)
            .setContentIntent(open)
            .addAction(0, "Matikan", stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    override fun onDestroy() {
        server?.stop()
        server = null
        AgentState.markServerStopped()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.naturalagent.app.action.STOP_MCP"
        private const val CHANNEL_ID = "mcp_server"
        private const val NOTIF_ID = 1001

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, McpForegroundService::class.java)
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, McpForegroundService::class.java))
        }
    }
}
