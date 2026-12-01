package com.naturalagent.app.automation

import org.json.JSONArray
import org.json.JSONObject

/** Satu langkah otomasi. Parameter disimpan sebagai teks; runner yang menafsirkannya. */
data class Step(val type: String, val params: Map<String, String> = emptyMap()) {

    fun toJson(): JSONObject = JSONObject().put("type", type).put("params", JSONObject(params))

    companion object {
        fun fromJson(o: JSONObject): Step {
            val po = o.optJSONObject("params") ?: JSONObject()
            val m = LinkedHashMap<String, String>()
            po.keys().forEach { k -> m[k] = po.optString(k) }
            return Step(o.getString("type"), m)
        }
    }
}

/**
 * Satu otomasi terjadwal.
 * daysMask: bit0=Minggu … bit6=Sabtu (sama dengan Calendar.DAY_OF_WEEK - 1). 0 = sekali saja.
 */
data class Automation(
    val id: String,
    val name: String,
    val enabled: Boolean,
    val hour: Int,
    val minute: Int,
    val daysMask: Int,
    val steps: List<Step>,
    val lastRunAt: Long = 0L,
    val lastStatus: String = "",
    /** "message", "post", atau "custom". Template message/post bisa dibuka lagi lewat config. */
    val kind: String = "custom",
    val config: Map<String, String> = emptyMap()
) {
    fun toJson(): JSONObject {
        val arr = JSONArray()
        steps.forEach { arr.put(it.toJson()) }
        return JSONObject()
            .put("id", id)
            .put("name", name)
            .put("enabled", enabled)
            .put("hour", hour)
            .put("minute", minute)
            .put("days", daysMask)
            .put("steps", arr)
            .put("lastRunAt", lastRunAt)
            .put("lastStatus", lastStatus)
            .put("kind", kind)
            .put("config", JSONObject(config))
    }

    companion object {
        fun fromJson(o: JSONObject): Automation {
            val arr = o.optJSONArray("steps") ?: JSONArray()
            val steps = (0 until arr.length()).map { Step.fromJson(arr.getJSONObject(it)) }
            return Automation(
                id = o.getString("id"),
                name = o.optString("name", ""),
                enabled = o.optBoolean("enabled", false),
                hour = o.optInt("hour", 8),
                minute = o.optInt("minute", 0),
                daysMask = o.optInt("days", 0),
                steps = steps,
                lastRunAt = o.optLong("lastRunAt", 0L),
                lastStatus = o.optString("lastStatus", ""),
                kind = o.optString("kind", "custom"),
                config = o.optJSONObject("config")?.let { c ->
                    val m = LinkedHashMap<String, String>()
                    c.keys().forEach { k -> m[k] = c.optString(k) }
                    m
                } ?: emptyMap()
            )
        }
    }
}
