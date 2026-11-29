package com.agentku.app.mcp

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import com.agentku.app.core.AgentActions
import com.agentku.app.core.AgentState
import com.agentku.app.core.ScreenReader
import com.agentku.app.core.ToolOutput
import com.agentku.app.service.AgentAccessibilityService
import org.json.JSONArray
import org.json.JSONObject

/** Kegagalan yang pesannya layak dibaca agen (bukan crash). */
class ToolFailure(message: String) : Exception(message)

/** Daftar tool MCP + eksekusinya. Eksekusi diserialkan agar gestur tidak saling timpa. */
class McpTools(private val context: Context, private val config: McpConfig) {

    private class Tool(
        val name: String,
        val description: String,
        val inputSchema: JSONObject,
        val isAction: Boolean,
        val run: (JSONObject) -> ToolOutput
    )

    private val lock = Any()

    private val tools: Map<String, Tool> = listOf(
        Tool(
            "get_device_status",
            "Check whether the device is ready: accessibility service active, screen on, unlocked, " +
                "foreground app package and screen size. Call this first.",
            schema(),
            false
        ) { _ ->
            ToolOutput.ok(AgentActions.deviceStatus(context, AgentAccessibilityService.instance).toString())
        },
        Tool(
            "get_screen_state",
            "Read the current screen as a JSON tree (class, text, desc, id, bounds, center, " +
                "clickable/editable/scrollable flags). Use 'center' coordinates for tap. " +
                "Re-read after every action because the UI changes.",
            schema("depth" to num("Max hierarchy depth, 1-500. Default: the app setting (100).")),
            false
        ) { a ->
            val s = requireReady()
            val depth = a.optIntOrNull("depth")?.coerceIn(1, 500) ?: config.depth
            ToolOutput.ok(ScreenReader.captureTree(s, depth).toString())
        },
        Tool(
            "tap",
            "Tap at screen coordinates (pixels).",
            schema("x" to num("X in pixels"), "y" to num("Y in pixels"), required = listOf("x", "y")),
            true
        ) { a -> AgentActions.tap(requireReady(), a.reqInt("x"), a.reqInt("y")) },
        Tool(
            "long_press",
            "Long press at screen coordinates (pixels).",
            schema(
                "x" to num("X in pixels"),
                "y" to num("Y in pixels"),
                "duration_ms" to num("Hold time in ms, 300-5000. Default 900."),
                required = listOf("x", "y")
            ),
            true
        ) { a ->
            val d = a.optIntOrNull("duration_ms")?.coerceIn(300, 5000)?.toLong()
            AgentActions.longPress(requireReady(), a.reqInt("x"), a.reqInt("y"), d)
        },
        Tool(
            "swipe",
            "Swipe from (x1,y1) to (x2,y2) in pixels. To scroll a list down, swipe upward.",
            schema(
                "x1" to num("Start X"), "y1" to num("Start Y"),
                "x2" to num("End X"), "y2" to num("End Y"),
                "duration_ms" to num("Duration in ms, 50-5000. Default 300."),
                required = listOf("x1", "y1", "x2", "y2")
            ),
            true
        ) { a ->
            val d = (a.optIntOrNull("duration_ms") ?: 300).coerceIn(50, 5000).toLong()
            AgentActions.swipe(
                requireReady(),
                a.reqInt("x1"), a.reqInt("y1"), a.reqInt("x2"), a.reqInt("y2"), d
            )
        },
        Tool(
            "click_text",
            "Click a visible element by its text or content description. Safer than tap because the " +
                "element is located again at click time. Falls back to tapping its center.",
            schema(
                "text" to str("Text or content description to find (case-insensitive, substring)."),
                "index" to num("Which match to click when several match. Default 0."),
                "exact" to flag("Require the whole text to match. Default false."),
                required = listOf("text")
            ),
            true
        ) { a ->
            AgentActions.clickText(
                requireReady(),
                a.reqString("text"),
                a.optIntOrNull("index") ?: 0,
                a.optBoolean("exact", false)
            )
        },
        Tool(
            "type_text",
            "Type text into the currently focused input field (tap the field first). " +
                "Replaces the field content unless append=true.",
            schema(
                "text" to str("Text to enter."),
                "append" to flag("Append to existing text instead of replacing. Default false."),
                required = listOf("text")
            ),
            true
        ) { a ->
            AgentActions.typeText(requireReady(), a.reqString("text"), a.optBoolean("append", false))
        },
        Tool(
            "press",
            "Press a system navigation key.",
            schema(
                "key" to str("One of: back, home, recents")
                    .put("enum", JSONArray(listOf("back", "home", "recents"))),
                required = listOf("key")
            ),
            true
        ) { a -> AgentActions.press(requireReady(), a.reqString("key")) },
        Tool(
            "scroll",
            "Scroll the largest scrollable area on screen. 'forward' reveals content further " +
                "down/right, 'backward' goes back up/left.",
            schema(
                "direction" to str("forward or backward")
                    .put("enum", JSONArray(listOf("forward", "backward"))),
                required = listOf("direction")
            ),
            true
        ) { a ->
            val forward = when (a.reqString("direction").lowercase()) {
                "forward" -> true
                "backward" -> false
                else -> throw ToolFailure("direction harus forward atau backward")
            }
            AgentActions.scroll(requireReady(), forward)
        },
        Tool(
            "launch_app",
            "Launch an installed app by package name (use list_apps to find it).",
            schema("package_name" to str("Android package name, e.g. com.android.settings"), required = listOf("package_name")),
            true
        ) { a -> AgentActions.launchApp(requireReady(), a.reqString("package_name")) },
        Tool(
            "list_apps",
            "List launchable apps (label + package). Optional filter by label or package.",
            schema("query" to str("Case-insensitive filter on label or package name.")),
            false
        ) { a ->
            AgentActions.listApps(context.packageManager, a.optString("query", "").ifBlank { null })
        }
    ).associateBy { it.name }

    fun list(): JSONArray {
        val arr = JSONArray()
        tools.values.forEach { t ->
            arr.put(
                JSONObject()
                    .put("name", t.name)
                    .put("description", t.description)
                    .put("inputSchema", t.inputSchema)
            )
        }
        return arr
    }

    /** null = tool tidak dikenal. */
    fun call(name: String, args: JSONObject): ToolOutput? {
        val tool = tools[name] ?: return null
        AgentState.addLog("mcp: $name")
        return synchronized(lock) {
            try {
                val out = tool.run(args)
                if (tool.isAction && !out.isError) Thread.sleep(SETTLE_MS)
                out
            } catch (e: ToolFailure) {
                ToolOutput.error(e.message ?: "gagal")
            } catch (e: Exception) {
                ToolOutput.error("gagal menjalankan $name: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    // ---------- prasyarat ----------

    private fun requireService(): AgentAccessibilityService =
        AgentAccessibilityService.instance
            ?: throw ToolFailure(
                "Layanan aksesibilitas belum aktif. Minta pengguna membuka aplikasi agentku lalu mengaktifkannya."
            )

    private fun requireReady(): AgentAccessibilityService {
        val s = requireService()
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!pm.isInteractive) throw ToolFailure("Layar mati. Minta pengguna menyalakan layar.")
        if (km.isKeyguardLocked) throw ToolFailure("Perangkat terkunci. Minta pengguna membuka kunci layar.")
        return s
    }

    // ---------- helper skema & argumen ----------

    private fun schema(vararg props: Pair<String, JSONObject>, required: List<String> = emptyList()): JSONObject {
        val properties = JSONObject()
        props.forEach { (k, v) -> properties.put(k, v) }
        val obj = JSONObject().put("type", "object").put("properties", properties)
        if (required.isNotEmpty()) obj.put("required", JSONArray(required))
        return obj
    }

    private fun num(desc: String) = JSONObject().put("type", "integer").put("description", desc)
    private fun str(desc: String) = JSONObject().put("type", "string").put("description", desc)
    private fun flag(desc: String) = JSONObject().put("type", "boolean").put("description", desc)

    private fun JSONObject.reqString(name: String): String {
        val v = opt(name)
        if (v == null || v == JSONObject.NULL) throw ToolFailure("parameter '$name' wajib diisi")
        return v.toString()
    }

    private fun JSONObject.reqInt(name: String): Int {
        val v = opt(name)
        return when (v) {
            is Number -> v.toInt()
            is String -> v.trim().toIntOrNull()
            else -> null
        } ?: throw ToolFailure("parameter '$name' wajib berupa angka bulat")
    }

    private fun JSONObject.optIntOrNull(name: String): Int? {
        val v = opt(name)
        return when (v) {
            is Number -> v.toInt()
            is String -> v.trim().toIntOrNull()
            else -> null
        }
    }

    private companion object {
        const val SETTLE_MS = 300L
    }
}
