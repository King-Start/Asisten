package com.naturalagent.app.mcp

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import java.security.SecureRandom

/**
 * Konfigurasi lokal server MCP + pengaturan baca layar.
 * Disimpan di SharedPreferences privat aplikasi (allowBackup dimatikan di manifest,
 * jadi token tidak ikut ter-backup).
 */
class McpConfig(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    var port: Int
        get() = prefs.getInt(KEY_PORT, DEFAULT_PORT).coerceIn(1024, 65535)
        set(value) = prefs.edit().putInt(KEY_PORT, value.coerceIn(1024, 65535)).apply()

    /** true = bind ke IP Wi-Fi/LAN; false = hanya localhost (perangkat ini saja). */
    var bindLan: Boolean
        get() = prefs.getBoolean(KEY_BIND_LAN, true)
        set(value) = prefs.edit().putBoolean(KEY_BIND_LAN, value).apply()

    /** Kedalaman baca layar (1–500, default 100). */
    var depth: Int
        get() = prefs.getInt(KEY_DEPTH, DEFAULT_DEPTH).coerceIn(1, 500)
        set(value) = prefs.edit().putInt(KEY_DEPTH, value.coerceIn(1, 500)).apply()

    /** Token bearer; dibuat otomatis saat pertama kali diminta. */
    fun token(): String = synchronized(LOCK) {
        prefs.getString(KEY_TOKEN, null) ?: generate().also {
            prefs.edit().putString(KEY_TOKEN, it).apply()
        }
    }

    fun regenerateToken(): String = synchronized(LOCK) {
        generate().also { prefs.edit().putString(KEY_TOKEN, it).apply() }
    }

    private fun generate(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    companion object {
        const val DEFAULT_PORT = 8485
        const val DEFAULT_DEPTH = 100
        private const val PREFS = "mcp_config"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_PORT = "port"
        private const val KEY_BIND_LAN = "bind_lan"
        private const val KEY_DEPTH = "screen_reading_depth"
        private const val KEY_TOKEN = "token"
        private val LOCK = Any()
    }
}
