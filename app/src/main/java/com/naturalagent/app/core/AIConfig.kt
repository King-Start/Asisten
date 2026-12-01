package com.naturalagent.app.core

import android.content.Context
import android.content.SharedPreferences

/**
 * Konfigurasi penyedia AI (provider, model, base URL, API key).
 * Disimpan di SharedPreferences privat aplikasi.
 */
class AIConfig(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("ai_config", Context.MODE_PRIVATE)

    var provider: String
        get() = prefs.getString(KEY_PROVIDER, DEFAULT_PROVIDER)!!
        set(value) = prefs.edit().putString(KEY_PROVIDER, value).apply()

    var model: String
        get() = prefs.getString(KEY_MODEL, DEFAULT_MODEL)!!
        set(value) = prefs.edit().putString(KEY_MODEL, value).apply()

    var baseUrl: String
        get() = prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL)!!
        set(value) = prefs.edit().putString(KEY_BASE_URL, value).apply()

    var apiKey: String
        get() = prefs.getString(KEY_API_KEY, "")!!
        set(value) = prefs.edit().putString(KEY_API_KEY, value).apply()

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    fun hasApiKey(): Boolean = apiKey.isNotBlank()

    companion object {
        const val DEFAULT_PROVIDER = "OpenAI"
        const val DEFAULT_MODEL = "gpt-4o-mini"
        const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
        private const val PREFS = "ai_config"
        private const val KEY_PROVIDER = "ai_provider"
        private const val KEY_MODEL = "ai_model"
        private const val KEY_BASE_URL = "ai_base_url"
        private const val KEY_API_KEY = "ai_api_key"
        private const val KEY_ENABLED = "ai_enabled"
    }
}

/**
 * Konfigurasi kunci PIN untuk melindungi akses aplikasi.
 */
class PinConfig(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("pin_config", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    var pinHash: String?
        get() = prefs.getString(KEY_PIN_HASH, null)
        set(value) = prefs.edit().putString(KEY_PIN_HASH, value).apply()

    fun setPin(pin: String) {
        pinHash = hashPin(pin)
    }

    fun checkPin(pin: String): Boolean {
        val stored = pinHash ?: return false
        return stored == hashPin(pin)
    }

    fun clearPin() {
        pinHash = null
        enabled = false
    }

    private fun hashPin(pin: String): String {
        import java.security.MessageDigest
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(pin.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val PREFS = "pin_config"
        private const val KEY_ENABLED = "pin_enabled"
        private const val KEY_PIN_HASH = "pin_hash"
    }
}
