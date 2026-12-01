package com.naturalagent.app.autoreply

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Aturan balas otomatis berbasis aturan (tanpa AI).
 * mode: 0 = selalu, 1 = hanya saat layar mati, 2 = hanya pada jam tertentu (fromMin..toMin, menit sejak 00:00).
 */
data class AutoReplyRule(
    val id: String,
    val name: String,
    val enabled: Boolean,
    val packages: List<String>,
    val senders: String,
    val keywords: String,
    val includeGroups: Boolean,
    val mode: Int,
    val fromMin: Int,
    val toMin: Int,
    val reply: String,
    val cooldownMin: Int,
    val delaySec: Int,
    val fallbackUi: Boolean,
    val repliedCount: Int = 0,
    val lastReplyAt: Long = 0L
) {
    fun toJson(): JSONObject {
        val pk = JSONArray()
        packages.forEach { pk.put(it) }
        return JSONObject()
            .put("id", id).put("name", name).put("enabled", enabled)
            .put("packages", pk).put("senders", senders).put("keywords", keywords)
            .put("includeGroups", includeGroups).put("mode", mode)
            .put("fromMin", fromMin).put("toMin", toMin).put("reply", reply)
            .put("cooldownMin", cooldownMin).put("delaySec", delaySec)
            .put("fallbackUi", fallbackUi)
            .put("repliedCount", repliedCount).put("lastReplyAt", lastReplyAt)
    }

    companion object {
        fun fromJson(o: JSONObject): AutoReplyRule {
            val pk = o.optJSONArray("packages") ?: JSONArray()
            return AutoReplyRule(
                id = o.getString("id"),
                name = o.optString("name", ""),
                enabled = o.optBoolean("enabled", false),
                packages = (0 until pk.length()).map { pk.getString(it) },
                senders = o.optString("senders", ""),
                keywords = o.optString("keywords", ""),
                includeGroups = o.optBoolean("includeGroups", false),
                mode = o.optInt("mode", 0),
                fromMin = o.optInt("fromMin", 22 * 60),
                toMin = o.optInt("toMin", 7 * 60),
                reply = o.optString("reply", ""),
                cooldownMin = o.optInt("cooldownMin", 60),
                delaySec = o.optInt("delaySec", 5),
                fallbackUi = o.optBoolean("fallbackUi", false),
                repliedCount = o.optInt("repliedCount", 0),
                lastReplyAt = o.optLong("lastReplyAt", 0L)
            )
        }
    }
}

/** Penyimpanan aturan sebagai satu file JSON di folder privat aplikasi. */
object AutoReplyStore {

    private const val FILE = "autoreply.json"
    private val lock = Any()

    fun all(context: Context): List<AutoReplyRule> = synchronized(lock) { read(context) }

    fun save(context: Context, rule: AutoReplyRule) = synchronized(lock) {
        val list = read(context)
        val idx = list.indexOfFirst { it.id == rule.id }
        if (idx >= 0) list[idx] = rule else list.add(rule)
        write(context, list)
    }

    fun delete(context: Context, id: String) = synchronized(lock) {
        val list = read(context)
        list.removeAll { it.id == id }
        write(context, list)
    }

    fun bump(context: Context, id: String, at: Long) = synchronized(lock) {
        val list = read(context)
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            list[idx] = list[idx].copy(repliedCount = list[idx].repliedCount + 1, lastReplyAt = at)
            write(context, list)
        }
    }

    private fun read(context: Context): MutableList<AutoReplyRule> {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) return mutableListOf()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { AutoReplyRule.fromJson(arr.getJSONObject(it)) }.toMutableList()
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    private fun write(context: Context, list: List<AutoReplyRule>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        val tmp = File(context.filesDir, "$FILE.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(File(context.filesDir, FILE))
    }
}
