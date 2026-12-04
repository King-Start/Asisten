package com.naturalagent.app.mcp

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import android.view.accessibility.AccessibilityNodeInfo
import com.naturalagent.app.core.AgentActions
import com.naturalagent.app.core.AgentState
import com.naturalagent.app.core.CapabilityConfig
import com.naturalagent.app.core.DeviceCapabilities
import com.naturalagent.app.core.DeviceSettings
import com.naturalagent.app.core.ScreenReader
import com.naturalagent.app.core.ToolOutput
import com.naturalagent.app.agent.ScreenAiBridge
import com.naturalagent.app.service.AgentAccessibilityService
import org.json.JSONArray
import org.json.JSONObject

/** Kegagalan yang pesannya layak dibaca agen (bukan crash). */
class ToolFailure(message: String) : Exception(message)

/** Daftar tool MCP + eksekusinya. Eksekusi diserialkan agar gestur tidak saling timpa. */
class McpTools(private val context: Context, private val config: McpConfig) {

    private val caps = CapabilityConfig(context)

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
            "Read the current screen as a JSON tree (nid, class, text, desc, id, bounds, center, " +
                "clickable/editable/scrollable flags). Prefer click_node with the nid; use 'center' " +
                "coordinates with tap only as a fallback. nids are valid until the next get_screen_state, " +
                "so re-read after every action because the UI changes.",
            schema("depth" to num("Max hierarchy depth, 1-500. Default: the app setting (100).")),
            false
        ) { a ->
            val s = requireReady()
            val depth = a.optIntOrNull("depth")?.coerceIn(1, 500) ?: config.depth
            ToolOutput.ok(ScreenReader.captureTree(s, depth).toString())
        },
        Tool(
            "analyze_screen_with_ai",
            "Send the current redacted accessibility tree and a goal to the AI provider configured in NaturalAgent. " +
                "Returns one suggested next action only; it does not execute the suggestion. Visible screen text is sent to that provider.",
            schema("goal" to str("What the user is trying to do on the current screen."), required = listOf("goal")),
            false
        ) { a ->
            requireReady()
            ScreenAiBridge.decide(context, a.reqString("goal"))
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
            "click_node",
            "Click a UI element by its nid from the latest get_screen_state. Preferred over tap/click_text.",
            schema("nid" to num("nid from get_screen_state"), required = listOf("nid")),
            true
        ) { a -> AgentActions.clickNode(requireReady(), a.reqInt("nid"), false) },
        Tool(
            "long_click_node",
            "Long-click (press and hold) a UI element by its nid from the latest get_screen_state.",
            schema("nid" to num("nid from get_screen_state"), required = listOf("nid")),
            true
        ) { a -> AgentActions.clickNode(requireReady(), a.reqInt("nid"), true) },
        Tool(
            "submit_text",
            "Press Enter / the IME action (search, send, go) on the focused input field. Android 11+.",
            schema(),
            true
        ) { _ -> AgentActions.submitText(requireReady()) },
        Tool(
            "await_screen_change",
            "Wait until the screen content changes and settles, or the timeout passes. " +
                "Use after launching an app or tapping something that loads.",
            schema("timeout_ms" to num("Max wait in ms, 500-15000. Default 5000.")),
            false
        ) { a ->
            val timeout = (a.optIntOrNull("timeout_ms") ?: 5000).coerceIn(500, 15000).toLong()
            AgentActions.awaitScreenChange(requireReady(), timeout)
        },
        Tool(
            "take_screenshot",
            "Capture the current screen as a JPEG image. Windows that block screenshots appear black.",
            schema(),
            false
        ) { _ -> AgentActions.takeScreenshot(requireReady()) },
        Tool(
            "volume_get",
            "Get volume level for music, ring, notification, alarm and call streams, plus ringer mode.",
            schema(),
            false
        ) { _ -> DeviceSettings.volumeGet(context) },
        Tool(
            "volume_set",
            "Set the volume of a stream. Give percent (0-100) or level.",
            schema(
                "stream" to str("music, ring, notification, alarm or call")
                    .put("enum", JSONArray(DeviceSettings.streamNames)),
                "percent" to num("Volume percent 0-100"),
                "level" to num("Raw volume level (alternative to percent)"),
                required = listOf("stream")
            ),
            false
        ) { a ->
            DeviceSettings.volumeSet(
                context, a.reqString("stream"), a.optIntOrNull("percent"), a.optIntOrNull("level")
            )
        },
        Tool(
            "ringer_mode_set",
            "Set the ringer mode. 'silent' may be blocked unless Do Not Disturb access is granted.",
            schema(
                "mode" to str("normal, vibrate or silent")
                    .put("enum", JSONArray(listOf("normal", "vibrate", "silent"))),
                required = listOf("mode")
            ),
            false
        ) { a -> DeviceSettings.ringerModeSet(context, a.reqString("mode")) },
        Tool(
            "flashlight_set",
            "Turn the flashlight on or off.",
            schema("on" to flag("true = on, false = off"), required = listOf("on")),
            false
        ) { a ->
            if (!a.has("on")) throw ToolFailure("parameter 'on' wajib diisi")
            DeviceSettings.flashlightSet(context, a.optBoolean("on", false))
        },
        Tool(
            "wifi_status",
            "Wi-Fi enabled/connected, whether mobile data is the active network, and internet validation.",
            schema(),
            false
        ) { _ -> DeviceSettings.wifiStatus(context) },
        Tool(
            "bluetooth_status",
            "Whether Bluetooth is supported and enabled.",
            schema(),
            false
        ) { _ -> DeviceSettings.bluetoothStatus(context) },
        Tool(
            "list_apps",
            "List launchable apps (label + package). Optional filter by label or package.",
            schema("query" to str("Case-insensitive filter on label or package name.")),
            false
        ) { a ->
            AgentActions.listApps(context.packageManager, a.optString("query", "").ifBlank { null })
        },
        Tool(
            "detect_pin_password",
            "Deteksi field PIN atau sandi pada layar saat ini. Mengembalikan daftar elemen input yang kemungkinan besar untuk PIN/sandi, termasuk tipe input, bounds, dan apakah konten disamarkan (masked).",
            schema(),
            false
        ) { a ->
            val s = requireReady()
            val root = s.rootInActiveWindow
                ?: return@Tool ToolOutput.error("tidak ada jendela aktif")
            try {
                val results = JSONArray()
                val stack = java.util.ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
                stack.addLast(android.view.accessibility.AccessibilityNodeInfo.obtain(root))
                var visited = 0
                val r = android.graphics.Rect()
                while (stack.isNotEmpty() && visited < 3000) {
                    val n = stack.removeLast()
                    try {
                        visited++
                        val className = n.className?.toString().orEmpty()
                        val inputType = n.inputType
                        val cls = inputType and android.text.InputType.TYPE_MASK_CLASS
                        val variation = inputType and android.text.InputType.TYPE_MASK_VARIATION
                        val isPasswordField = cls == android.text.InputType.TYPE_CLASS_TEXT &&
                            (variation == android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                                variation == android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                                variation == android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
                        val isPinField = cls == android.text.InputType.TYPE_CLASS_NUMBER &&
                            variation == android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
                        val isEditable = n.isEditable && n.isVisibleToUser && n.isEnabled
                        val isSensitive = n.isPassword || isPasswordField || isPinField
                        if (isEditable && (isSensitive || className.contains("EditText", ignoreCase = true))) {
                            n.getBoundsInScreen(r)
                            results.put(org.json.JSONObject()
                                .put("class", className)
                                .put("text", "[REDACTED]")
                                .put("masked", true)
                                .put("isPassword", n.isPassword)
                                .put("isPinField", isPinField)
                                .put("isPasswordField", isPasswordField)
                                .put("bounds", org.json.JSONObject()
                                    .put("left", r.left).put("top", r.top).put("right", r.right).put("bottom", r.bottom)
                                    .put("centerX", r.centerX()).put("centerY", r.centerY())))
                        }
                        for (i in 0 until n.childCount) {
                            n.getChild(i)?.let { stack.addLast(it) }
                        }
                    } finally {
                        n.recycle()
                    }
                }
                val out = org.json.JSONObject()
                    .put("count", results.length())
                    .put("fields", results)
                ToolOutput.ok(out.toString())
            } finally {
                while (stack.isNotEmpty()) runCatching { stack.removeLast().recycle() }
                root.recycle()
            }
        },
        Tool(
            "location_get",
            "Get the device location (last known fix), connected Wi-Fi name and Bluetooth state.",
            schema(), false
        ) { _ -> DeviceCapabilities.locationGet(context) },
        Tool(
            "contacts_search",
            "Search device contacts by name or number. Empty query lists contacts.",
            schema(
                "query" to str("Name or number fragment."),
                "limit" to num("Max results, 1-50. Default 10.")
            ),
            false
        ) { a ->
            DeviceCapabilities.contactsSearch(
                context, a.optString("query", ""), (a.optIntOrNull("limit") ?: 10).coerceIn(1, 50)
            )
        },
        Tool(
            "sms_send",
            "Send a text message (SMS) to a phone number.",
            schema("number" to str("Recipient phone number"), "text" to str("Message text"), required = listOf("number", "text")),
            false
        ) { a -> DeviceCapabilities.smsSend(context, a.reqString("number"), a.reqString("text")) },
        Tool(
            "phone_call",
            "Start a phone call to a number.",
            schema("number" to str("Phone number to call"), required = listOf("number")),
            false
        ) { a -> DeviceCapabilities.phoneCall(context, a.reqString("number")) },
        Tool(
            "brightness_get",
            "Get screen brightness (0-255 level, percent) and whether adaptive brightness is on.",
            schema(), false
        ) { _ -> DeviceCapabilities.brightnessGet(context) },
        Tool(
            "brightness_set",
            "Set screen brightness by percent (0-100) and/or toggle adaptive brightness.",
            schema("percent" to num("Brightness percent 0-100"), "auto" to flag("true = adaptive brightness")),
            false
        ) { a ->
            DeviceCapabilities.brightnessSet(
                context, a.optIntOrNull("percent"), if (a.has("auto")) a.optBoolean("auto") else null
            )
        },
        Tool(
            "screen_timeout_set",
            "Set how long until the screen turns off, in seconds (5-1800).",
            schema("seconds" to num("Seconds"), required = listOf("seconds")),
            false
        ) { a -> DeviceCapabilities.screenTimeoutSet(context, a.reqInt("seconds")) },
        Tool(
            "auto_rotate_get",
            "Whether auto-rotate is enabled.",
            schema(), false
        ) { _ -> DeviceCapabilities.autoRotateGet(context) },
        Tool(
            "auto_rotate_set",
            "Turn auto-rotate on or off.",
            schema("on" to flag("true = on"), required = listOf("on")),
            false
        ) { a ->
            if (!a.has("on")) throw ToolFailure("parameter 'on' wajib diisi")
            DeviceCapabilities.autoRotateSet(context, a.optBoolean("on", false))
        },
        Tool(
            "dnd_get",
            "Get the current Do Not Disturb mode.",
            schema(), false
        ) { _ -> DeviceCapabilities.dndGet(context) },
        Tool(
            "dnd_set",
            "Set Do Not Disturb mode: off, priority_only, alarms_only or total_silence.",
            schema(
                "mode" to str("off, priority_only, alarms_only or total_silence")
                    .put("enum", JSONArray(listOf("off", "priority_only", "alarms_only", "total_silence"))),
                required = listOf("mode")
            ),
            false
        ) { a -> DeviceCapabilities.dndSet(context, a.reqString("mode")) }
    ).associateBy { it.name }

    fun list(): JSONArray {
        val arr = JSONArray()
        tools.values.filter { caps.isAllowed(it.name) }.forEach { t ->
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
        if (!caps.isAllowed(name)) {
            return ToolOutput.error("tool '$name' dinonaktifkan di Pengaturan agentku → Kemampuan")
        }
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
