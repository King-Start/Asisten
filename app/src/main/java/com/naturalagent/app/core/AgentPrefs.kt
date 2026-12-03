package com.naturalagent.app.core

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Pengaturan agen, penampilan, onboarding. */
class AgentPrefs(context: Context) {
    private val p: SharedPreferences =
        context.applicationContext.getSharedPreferences("agent_prefs", Context.MODE_PRIVATE)

    var confirmActions: Boolean
        get() = p.getBoolean("confirm_actions", false)
        set(v) = p.edit().putBoolean("confirm_actions", v).apply()

    var planningMode: Boolean
        get() = p.getBoolean("planning_mode", false)
        set(v) = p.edit().putBoolean("planning_mode", v).apply()

    var customRules: String
        get() = p.getString("custom_rules", "") ?: ""
        set(v) = p.edit().putString("custom_rules", v).apply()

    var memoryEnabled: Boolean
        get() = p.getBoolean("memory_enabled", true)
        set(v) = p.edit().putBoolean("memory_enabled", v).apply()

    /** "expanded" = jendela mengambang penuh, "compact" = notifikasi kecil. */
    var taskDisplay: String
        get() = p.getString("task_display", "expanded") ?: "expanded"
        set(v) = p.edit().putString("task_display", v).apply()

    var floatingEnabled: Boolean
        get() = p.getBoolean("floating_enabled", false)
        set(v) = p.edit().putBoolean("floating_enabled", v).apply()

    var floatingStyle: Int
        get() = p.getInt("floating_style", 0)
        set(v) = p.edit().putInt("floating_style", v).apply()

    var floatingX: Int
        get() = p.getInt("floating_x", 24)
        set(v) = p.edit().putInt("floating_x", v).apply()

    var floatingY: Int
        get() = p.getInt("floating_y", 600)
        set(v) = p.edit().putInt("floating_y", v).apply()

    fun isOnboardingDone(id: String): Boolean = p.getBoolean("onb_$id", false)
    fun setOnboardingDone(id: String, done: Boolean) = p.edit().putBoolean("onb_$id", done).apply()
}

data class QuickAction(val id: String, val title: String, val prompt: String)
data class MemoryItem(val id: String, val text: String, val ts: Long)

class QuickActionStore(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("quick_actions", Context.MODE_PRIVATE)

    fun list(): List<QuickAction> {
        val raw = p.getString("items", null) ?: return defaults()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                QuickAction(o.getString("id"), o.getString("title"), o.getString("prompt"))
            }
        } catch (_: Exception) { defaults() }
    }

    fun save(items: List<QuickAction>) {
        val a = JSONArray()
        items.forEach { a.put(JSONObject().put("id", it.id).put("title", it.title).put("prompt", it.prompt)) }
        p.edit().putString("items", a.toString()).apply()
    }

    private fun defaults() = listOf(
        QuickAction("qa1", "Peramban Web", "Buka peramban web dan buka www.google.com"),
        QuickAction("qa2", "Kamera", "Buka Kamera dan ambil foto"),
        QuickAction("qa3", "YouTube", "Buka YouTube dan cari resep kue"),
        QuickAction("qa4", "Gmail", "Buka Gmail dan mulai menulis email baru"),
        QuickAction("qa5", "Instagram", "Buka Instagram dan cek notifikasi"),
        QuickAction("qa6", "Spotify", "Buka Spotify dan mulai memutar musik")
    )

    companion object { fun newId() = UUID.randomUUID().toString().take(8) }
}

class MemoryStore(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("agent_memory", Context.MODE_PRIVATE)

    fun all(): List<MemoryItem> {
        val raw = p.getString("items", null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                MemoryItem(o.getString("id"), o.getString("text"), o.optLong("ts"))
            }
        } catch (_: Exception) { emptyList() }
    }

    private fun write(items: List<MemoryItem>) {
        val a = JSONArray()
        items.forEach { a.put(JSONObject().put("id", it.id).put("text", it.text).put("ts", it.ts)) }
        p.edit().putString("items", a.toString()).apply()
    }

    fun add(text: String): MemoryItem {
        val item = MemoryItem(UUID.randomUUID().toString().take(6), text.trim().take(500), System.currentTimeMillis())
        write((all() + item).takeLast(200))
        return item
    }

    fun remove(id: String) = write(all().filter { it.id != id })
    fun clear() = write(emptyList())
}

data class ModuleConfig(
    val type: String,
    val availableFor: String = "both",   // both | chat | device
    val provider: String = "",
    val apiKey: String = "",
    val unit: String = "C",
    val location: String = ""
)

class ModuleStore(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("agent_modules", Context.MODE_PRIVATE)

    fun all(): List<ModuleConfig> = listOf("weather", "calendar", "web_search").mapNotNull { get(it) }

    fun get(type: String): ModuleConfig? {
        val raw = p.getString("m_$type", null) ?: return null
        return try {
            val o = JSONObject(raw)
            ModuleConfig(
                type, o.optString("availableFor", "both"), o.optString("provider"),
                o.optString("apiKey"), o.optString("unit", "C"), o.optString("location")
            )
        } catch (_: Exception) { null }
    }

    fun save(c: ModuleConfig) {
        val o = JSONObject().put("availableFor", c.availableFor).put("provider", c.provider)
            .put("apiKey", c.apiKey).put("unit", c.unit).put("location", c.location)
        p.edit().putString("m_${c.type}", o.toString()).apply()
    }

    fun delete(type: String) = p.edit().remove("m_$type").apply()
}
