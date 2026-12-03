package com.naturalagent.app.agent

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.naturalagent.app.core.ModuleConfig
import com.naturalagent.app.core.ToolOutput
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Satu tool untuk agen (alat perangkat, modul, atau memori). */
class AgentTool(
    val name: String,
    val description: String,
    val schema: JSONObject,
    val run: (JSONObject) -> ToolOutput
)

fun toolSchema(vararg props: Triple<String, String, String>, required: List<String> = emptyList()): JSONObject {
    val p = JSONObject()
    props.forEach { (name, type, desc) -> p.put(name, JSONObject().put("type", type).put("description", desc)) }
    return JSONObject().put("type", "object").put("properties", p).put("required", JSONArray(required))
}

/** Modul tambahan: cuaca, kalender, pencarian web. */
object Modules {
    class Info(
        val type: String,
        val title: String,
        val desc: String,
        val tools: List<String>,
        val supported: Boolean = true
    )

    val infos = listOf(
        Info("weather", "Cuaca", "Info cuaca dan prakiraan", listOf("get_weather", "get_weather_forecast")),
        Info("calendar", "Kalender", "Akses dan kelola acara kalender", listOf("calendar_list_events", "calendar_create_event")),
        Info("mcp", "Server MCP", "Hubungkan ke server MCP eksternal untuk alat tambahan (belum didukung)", emptyList(), supported = false),
        Info("web_search", "Pencarian Web", "Cari di web lewat Serper (serper.dev), Tavily (tavily.com) atau Brave Search (brave.com)", listOf("web_search"))
    )

    val weatherProviders = listOf("OpenWeatherMap")
    val searchProviders = listOf("Serper (Google)", "Tavily", "Brave Search")
    val availability = listOf("both" to "Obrolan & Kontrol Perangkat", "chat" to "Hanya obrolan", "device" to "Hanya kontrol perangkat")

    fun info(type: String) = infos.first { it.type == type }

    fun tools(context: Context, cfg: ModuleConfig): List<AgentTool> = when (cfg.type) {
        "weather" -> listOf(
            AgentTool(
                "get_weather", "Get current weather for a city (e.g. \"Jakarta, ID\").",
                toolSchema(Triple("location", "string", "City name. Optional if a default is configured."))
            ) { a -> weather(cfg, a, forecast = false) },
            AgentTool(
                "get_weather_forecast", "Get a daily weather forecast (up to 5 days) for a city.",
                toolSchema(
                    Triple("location", "string", "City name. Optional if a default is configured."),
                    Triple("days", "integer", "Number of days, 1-5. Default 3.")
                )
            ) { a -> weather(cfg, a, forecast = true) }
        )
        "calendar" -> listOf(
            AgentTool(
                "calendar_list_events", "List upcoming calendar events.",
                toolSchema(Triple("days_ahead", "integer", "How many days ahead, 1-60. Default 7."))
            ) { a -> calendarList(context, a.optInt("days_ahead", 7).coerceIn(1, 60)) },
            AgentTool(
                "calendar_create_event", "Create a calendar event.",
                toolSchema(
                    Triple("title", "string", "Event title"),
                    Triple("start", "string", "Start, local time, format yyyy-MM-dd HH:mm"),
                    Triple("duration_minutes", "integer", "Duration in minutes. Default 60."),
                    Triple("location", "string", "Optional location"),
                    required = listOf("title", "start")
                )
            ) { a -> calendarCreate(context, a) }
        )
        "web_search" -> listOf(
            AgentTool(
                "web_search", "Search the web and return the top results (title, url, snippet).",
                toolSchema(Triple("query", "string", "Search query"), required = listOf("query"))
            ) { a -> webSearch(cfg, a.optString("query")) }
        )
        else -> emptyList()
    }

    /** Uji konfigurasi dengan satu panggilan nyata. */
    fun test(context: Context, cfg: ModuleConfig): String {
        val out = when (cfg.type) {
            "weather" -> weather(cfg, JSONObject().put("location", cfg.location.ifBlank { "Jakarta" }), false)
            "web_search" -> webSearch(cfg, "agentku test")
            "calendar" -> calendarList(context, 1)
            else -> ToolOutput.error("tidak didukung")
        }
        return (if (out.isError) "Gagal: " else "Berhasil: ") + out.text.take(300)
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    // ── Cuaca (OpenWeatherMap) ──
    private fun weather(cfg: ModuleConfig, a: JSONObject, forecast: Boolean): ToolOutput {
        if (cfg.apiKey.isBlank()) return ToolOutput.error("API key cuaca belum diisi")
        val loc = a.optString("location").ifBlank { cfg.location }
        if (loc.isBlank()) return ToolOutput.error("lokasi wajib diisi (atau atur lokasi bawaan)")
        val units = if (cfg.unit == "F") "imperial" else "metric"
        val sym = if (cfg.unit == "F") "°F" else "°C"
        val path = if (forecast) "forecast" else "weather"
        val r = try {
            Http.request("GET", "https://api.openweathermap.org/data/2.5/$path?q=${enc(loc)}&appid=${cfg.apiKey}&units=$units&lang=id")
        } catch (e: Exception) {
            return ToolOutput.error("gagal terhubung: ${e.message}")
        }
        if (!r.ok) return ToolOutput.error("OpenWeatherMap ${r.code}: ${r.body.take(160)}")
        return try {
            val o = JSONObject(r.body)
            if (!forecast) {
                val w = o.getJSONArray("weather").getJSONObject(0).optString("description")
                val m = o.getJSONObject("main")
                ToolOutput.ok(
                    "${o.optString("name", loc)}: $w, ${m.optDouble("temp")}$sym (terasa ${m.optDouble("feels_like")}$sym), " +
                        "kelembapan ${m.optInt("humidity")}%, angin ${o.optJSONObject("wind")?.optDouble("speed") ?: 0.0}"
                )
            } else {
                val days = a.optInt("days", 3).coerceIn(1, 5)
                val list = o.getJSONArray("list")
                val byDay = LinkedHashMap<String, MutableList<JSONObject>>()
                for (i in 0 until list.length()) {
                    val entry = list.getJSONObject(i)
                    byDay.getOrPut(entry.getString("dt_txt").substring(0, 10)) { mutableListOf() }.add(entry)
                }
                val sb = StringBuilder(o.optJSONObject("city")?.optString("name", loc) ?: loc).append(":\n")
                byDay.entries.take(days).forEach { (day, items) ->
                    val temps = items.map { it.getJSONObject("main").getDouble("temp") }
                    val desc = items[items.size / 2].getJSONArray("weather").getJSONObject(0).optString("description")
                    sb.append("$day: $desc, ${temps.minOrNull() ?: 0.0}–${temps.maxOrNull() ?: 0.0}$sym\n")
                }
                ToolOutput.ok(sb.toString().trim())
            }
        } catch (e: Exception) {
            ToolOutput.error("respons cuaca tidak terbaca: ${e.message}")
        }
    }

    // ── Pencarian web ──
    private fun webSearch(cfg: ModuleConfig, query: String): ToolOutput {
        if (query.isBlank()) return ToolOutput.error("query wajib diisi")
        if (cfg.apiKey.isBlank()) return ToolOutput.error("API key pencarian belum diisi")
        return try {
            val items = ArrayList<Triple<String, String, String>>()
            when {
                cfg.provider.startsWith("Tavily") -> {
                    val r = Http.request(
                        "POST", "https://api.tavily.com/search",
                        mapOf("Content-Type" to "application/json", "Authorization" to "Bearer ${cfg.apiKey}"),
                        JSONObject().put("query", query).put("max_results", 5).toString()
                    )
                    if (!r.ok) return ToolOutput.error("Tavily ${r.code}: ${r.body.take(160)}")
                    val a = JSONObject(r.body).optJSONArray("results") ?: JSONArray()
                    for (i in 0 until a.length()) a.getJSONObject(i).let {
                        items.add(Triple(it.optString("title"), it.optString("url"), it.optString("content")))
                    }
                }
                cfg.provider.startsWith("Brave") -> {
                    val r = Http.request(
                        "GET", "https://api.search.brave.com/res/v1/web/search?q=${enc(query)}&count=5",
                        mapOf("Accept" to "application/json", "X-Subscription-Token" to cfg.apiKey)
                    )
                    if (!r.ok) return ToolOutput.error("Brave ${r.code}: ${r.body.take(160)}")
                    val a = JSONObject(r.body).optJSONObject("web")?.optJSONArray("results") ?: JSONArray()
                    for (i in 0 until a.length()) a.getJSONObject(i).let {
                        items.add(Triple(it.optString("title"), it.optString("url"), it.optString("description")))
                    }
                }
                else -> {
                    val r = Http.request(
                        "POST", "https://google.serper.dev/search",
                        mapOf("Content-Type" to "application/json", "X-API-KEY" to cfg.apiKey),
                        JSONObject().put("q", query).put("num", 5).toString()
                    )
                    if (!r.ok) return ToolOutput.error("Serper ${r.code}: ${r.body.take(160)}")
                    val a = JSONObject(r.body).optJSONArray("organic") ?: JSONArray()
                    for (i in 0 until a.length()) a.getJSONObject(i).let {
                        items.add(Triple(it.optString("title"), it.optString("link"), it.optString("snippet")))
                    }
                }
            }
            if (items.isEmpty()) ToolOutput.ok("tidak ada hasil")
            else ToolOutput.ok(items.take(5).joinToString("\n\n") { "${it.first}\n${it.second}\n${it.third.take(300)}" })
        } catch (e: Exception) {
            ToolOutput.error("pencarian gagal: ${e.message}")
        }
    }

    // ── Kalender ──
    private fun has(context: Context, p: String) =
        ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    private fun calendarList(context: Context, days: Int): ToolOutput {
        if (!has(context, Manifest.permission.READ_CALENDAR)) {
            return ToolOutput.error("izin kalender belum diberikan (Pengaturan → Modul → Kalender)")
        }
        val begin = System.currentTimeMillis()
        val end = begin + days * 86_400_000L
        val b: Uri.Builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(b, begin)
        ContentUris.appendId(b, end)
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        val lines = ArrayList<String>()
        context.contentResolver.query(
            b.build(),
            arrayOf(
                CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END, CalendarContract.Instances.EVENT_LOCATION
            ),
            null, null, "${CalendarContract.Instances.BEGIN} ASC"
        )?.use { c ->
            while (c.moveToNext() && lines.size < 50) {
                val loc = c.getString(3).orEmpty()
                lines.add("${fmt.format(Date(c.getLong(1)))} – ${fmt.format(Date(c.getLong(2)))}  ${c.getString(0).orEmpty()}" +
                    if (loc.isNotBlank()) " @ $loc" else "")
            }
        }
        return ToolOutput.ok(if (lines.isEmpty()) "tidak ada acara dalam $days hari" else lines.joinToString("\n"))
    }

    private fun calendarCreate(context: Context, a: JSONObject): ToolOutput {
        if (!has(context, Manifest.permission.WRITE_CALENDAR) || !has(context, Manifest.permission.READ_CALENDAR)) {
            return ToolOutput.error("izin kalender belum diberikan (Pengaturan → Modul → Kalender)")
        }
        val title = a.optString("title")
        val startParsed: Long? = try {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(a.optString("start"))?.time
        } catch (_: Exception) {
            null
        }
        val start = startParsed ?: return ToolOutput.error("format start harus yyyy-MM-dd HH:mm")
        if (title.isBlank()) return ToolOutput.error("title wajib diisi")
        var calId: Long? = null
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            arrayOf(CalendarContract.Calendars._ID),
            "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ${CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR} AND ${CalendarContract.Calendars.VISIBLE} = 1",
            null, null
        )?.use { if (it.moveToFirst()) calId = it.getLong(0) }
        val id = calId ?: return ToolOutput.error("tidak ada kalender yang bisa ditulisi")
        val dur = a.optInt("duration_minutes", 60).coerceIn(5, 1440)
        val v = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, id)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DTSTART, start)
            put(CalendarContract.Events.DTEND, start + dur * 60_000L)
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
            a.optString("location").takeIf { it.isNotBlank() }?.let { put(CalendarContract.Events.EVENT_LOCATION, it) }
        }
        return if (context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, v) != null)
            ToolOutput.ok("acara \"$title\" dibuat")
        else ToolOutput.error("gagal membuat acara")
    }
}
