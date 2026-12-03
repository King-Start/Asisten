package com.naturalagent.app.core

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Log diagnostik lokal. Token & API key disamarkan; tidak pernah diunggah otomatis. */
object AppLog {
    private const val MAX_BYTES = 256 * 1024
    private var file: File? = null
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)

    private val patterns = listOf(
        Regex("Bearer\\s+[A-Za-z0-9._\\-]+") to "Bearer ***",
        Regex("sk-[A-Za-z0-9_\\-]{10,}") to "sk-***",
        Regex("zt_[A-Za-z0-9]{8,}") to "zt_***",
        Regex("AIza[0-9A-Za-z_\\-]{20,}") to "AIza***",
        Regex("(?i)(api[_-]?key|appid|token|x-api-key)([\"'=:\\s]+)[A-Za-z0-9._\\-]{8,}") to "$1$2***"
    )

    fun init(context: Context) {
        if (file == null) file = File(context.applicationContext.filesDir, "agentku.log")
    }

    fun redact(text: String): String {
        var s = text
        for ((re, rep) in patterns) s = re.replace(s, rep)
        return s
    }

    @Synchronized
    fun log(tag: String, msg: String) {
        val f = file ?: return
        try {
            f.appendText("${fmt.format(Date())} [$tag] ${redact(msg).take(2000)}\n")
            if (f.length() > MAX_BYTES) f.writeText(f.readText().takeLast(MAX_BYTES / 2))
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun read(): String = try { file?.takeIf { it.exists() }?.readText() ?: "" } catch (_: Exception) { "" }

    @Synchronized
    fun clear() {
        try { file?.delete() } catch (_: Exception) { }
    }
}
