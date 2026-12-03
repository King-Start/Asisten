package com.naturalagent.app.agent

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.naturalagent.app.ChatActivity
import com.naturalagent.app.core.AIConfig
import com.naturalagent.app.core.AgentPrefs
import com.naturalagent.app.core.AppLog
import com.naturalagent.app.core.MemoryStore
import com.naturalagent.app.core.ModuleStore
import com.naturalagent.app.core.ToolOutput
import com.naturalagent.app.mcp.McpConfig
import com.naturalagent.app.mcp.McpTools
import com.naturalagent.app.service.FloatingOverlay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Role { USER, ASSISTANT }
enum class RunStatus { RUNNING, DONE, STOPPED, ERROR }
enum class Source { CHAT, DEVICE }

data class StepInfo(val name: String, val args: String, val result: String?, val isError: Boolean)

data class ChatMessage(
    val id: Long,
    val role: Role,
    val text: String,
    val steps: List<StepInfo> = emptyList(),
    val status: RunStatus = RunStatus.DONE
)

class ConfirmRequest(val tool: String, val args: String, val reply: CompletableDeferred<Boolean>)

/**
 * Otak obrolan: menyimpan percakapan di memori proses dan menjalankan loop agen
 * (LLM → tool → LLM …) di latar belakang agar tetap jalan saat layar pindah ke aplikasi lain.
 */
object ChatStore {
    private const val MAX_STEPS = 25

    /** Tool yang mengubah sesuatu di luar navigasi layar; diminta konfirmasi bila diaktifkan. */
    private val SENSITIVE = setOf(
        "sms_send", "phone_call", "dnd_set", "brightness_set", "screen_timeout_set", "auto_rotate_set",
        "volume_set", "ringer_mode_set", "flashlight_set", "calendar_create_event", "type_text", "submit_text"
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _confirm = MutableStateFlow<ConfirmRequest?>(null)
    val confirm: StateFlow<ConfirmRequest?> = _confirm.asStateFlow()

    @Volatile var chatVisible = false

    private val history = JSONArray()
    private var job: Job? = null
    private var nextId = 1L
    private var runCounter = 0

    fun resolveConfirm(allow: Boolean) {
        _confirm.value?.reply?.complete(allow)
    }

    fun clear() {
        stop()
        synchronized(history) { while (history.length() > 0) history.remove(0) }
        _messages.value = emptyList()
    }

    fun stop() {
        resolveConfirm(false)
        job?.cancel()
        _running.value = false
        _messages.update { list ->
            list.map { if (it.status == RunStatus.RUNNING) it.copy(status = RunStatus.STOPPED) else it }
        }
    }

    fun send(context: Context, text: String, source: Source = Source.CHAT) {
        val app = context.applicationContext
        val prompt = text.trim()
        if (prompt.isEmpty() || _running.value) return
        AppLog.init(app)
        val replyId = nextId + 1
        val runId = ++runCounter
        _messages.update {
            it + ChatMessage(nextId, Role.USER, prompt) + ChatMessage(replyId, Role.ASSISTANT, "", status = RunStatus.RUNNING)
        }
        nextId += 2
        _running.value = true
        val prev = job
        job = scope.launch {
            prev?.join()
            run(app, prompt, source, replyId, runId)
        }
    }

    private fun update(id: Long, f: (ChatMessage) -> ChatMessage) {
        _messages.update { list -> list.map { if (it.id == id) f(it) else it } }
    }

    private suspend fun run(app: Context, prompt: String, source: Source, replyId: Long, runId: Int) {
        val ai = AIConfig(app)
        val prefs = AgentPrefs(app)
        val steps = ArrayList<StepInfo>()
        var partial = ""
        val allIds = ArrayList<String>()
        val answered = HashSet<String>()

        fun publish(status: RunStatus, text: String = partial) =
            update(replyId) { it.copy(text = text, steps = steps.toList(), status = status) }

        try {
            if (!ai.isEnabled || !ai.hasApiKey()) {
                publish(
                    RunStatus.ERROR,
                    "Integrasi AI belum siap. Buka Pengaturan → Mode Aplikasi, isi API key, lalu nyalakan Integrasi AI."
                )
                return
            }
            val tools = buildTools(app, source, prefs)
            val toolsJson = JSONArray()
            tools.forEach {
                toolsJson.put(
                    JSONObject().put("type", "function").put(
                        "function",
                        JSONObject().put("name", it.name).put("description", it.description).put("parameters", it.schema)
                    )
                )
            }
            synchronized(history) {
                history.put(JSONObject().put("role", "user").put("content", prompt))
                trimHistory()
            }
            AppLog.log("agent", "tugas: $prompt (${tools.size} tool, sumber $source)")
            val client = LlmClient(ai)
            var finalText = ""
            var finished = false

            for (i in 0 until MAX_STEPS) {
                currentCoroutineContext().ensureActive()
                val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", systemPrompt(app, source, prefs)))
                synchronized(history) { for (k in 0 until history.length()) msgs.put(history.get(k)) }

                val reply = client.complete(msgs, toolsJson)
                currentCoroutineContext().ensureActive()

                val calls = reply.optJSONArray("tool_calls")
                val content = if (reply.isNull("content")) "" else reply.optString("content", "")
                val clean = JSONObject().put("role", "assistant")
                clean.put("content", if (content.isBlank() && calls != null) JSONObject.NULL else content)
                if (calls != null && calls.length() > 0) {
                    clean.put("tool_calls", calls)
                    for (c in 0 until calls.length()) allIds.add(calls.getJSONObject(c).optString("id"))
                }
                synchronized(history) { history.put(clean) }

                if (calls == null || calls.length() == 0) {
                    finalText = content.ifBlank { "Selesai." }
                    finished = true
                    break
                }
                if (content.isNotBlank()) { partial = content; publish(RunStatus.RUNNING) }

                for (c in 0 until calls.length()) {
                    currentCoroutineContext().ensureActive()
                    val call = calls.getJSONObject(c)
                    val id = call.optString("id")
                    val fn = call.getJSONObject("function")
                    val name = fn.optString("name")
                    val argsStr = fn.optString("arguments", "{}").ifBlank { "{}" }
                    val args = try { JSONObject(argsStr) } catch (_: Exception) { JSONObject() }

                    steps.add(StepInfo(name, argsStr, null, false))
                    publish(RunStatus.RUNNING)

                    val out = execute(app, tools, name, args, argsStr, prefs)
                    steps[steps.lastIndex] = StepInfo(name, argsStr, out.text.take(400), out.isError)
                    publish(RunStatus.RUNNING)

                    synchronized(history) {
                        history.put(
                            JSONObject().put("role", "tool").put("tool_call_id", id).put("content", out.text.take(12_000))
                        )
                    }
                    answered.add(id)
                    if (out.imageBase64 != null) addImage(out)
                }
            }
            if (!finished) finalText = "Berhenti: batas $MAX_STEPS langkah tercapai."
            publish(RunStatus.DONE, finalText)
            AppLog.log("agent", "selesai: ${finalText.take(300)}")
            notifyDone(app, finalText, source, prefs)
        } catch (e: CancellationException) {
            AppLog.log("agent", "dihentikan pengguna")
            publish(RunStatus.STOPPED)
            throw e
        } catch (e: Exception) {
            AppLog.log("agent", "gagal: ${e.javaClass.simpleName}: ${e.message}")
            publish(RunStatus.ERROR, "Gagal: ${AppLog.redact(e.message ?: e.javaClass.simpleName)}")
        } finally {
            // Pasangkan tool_call yang belum terjawab agar riwayat tetap valid untuk permintaan berikutnya.
            synchronized(history) {
                for (id in allIds) if (id !in answered) {
                    history.put(JSONObject().put("role", "tool").put("tool_call_id", id).put("content", "(dibatalkan)"))
                }
            }
            if (runId == runCounter) _running.value = false
            _confirm.value = null
        }
    }

    // ── alat ──

    private fun buildTools(app: Context, source: Source, prefs: AgentPrefs): List<AgentTool> {
        val list = ArrayList<AgentTool>()
        val mcp = McpTools(app, McpConfig(app))
        val arr = mcp.list()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val name = o.getString("name")
            list.add(AgentTool(name, o.optString("description"), o.getJSONObject("inputSchema")) { a ->
                mcp.call(name, a) ?: ToolOutput.error("tool tidak dikenal: $name")
            })
        }
        ModuleStore(app).all()
            .filter { it.availableFor == "both" || (it.availableFor == "chat" && source == Source.CHAT) || (it.availableFor == "device" && source == Source.DEVICE) }
            .forEach { list.addAll(Modules.tools(app, it)) }
        if (prefs.memoryEnabled) {
            val store = MemoryStore(app)
            list.add(AgentTool(
                "remember", "Save a durable fact or preference about the user for future conversations.",
                toolSchema(Triple("text", "string", "The fact to remember, one short sentence"), required = listOf("text"))
            ) { a ->
                val t = a.optString("text").trim()
                if (t.isEmpty()) ToolOutput.error("text kosong") else { store.add(t); ToolOutput.ok("tersimpan") }
            })
            list.add(AgentTool(
                "forget", "Delete a saved memory by its id.",
                toolSchema(Triple("id", "string", "Memory id"), required = listOf("id"))
            ) { a -> store.remove(a.optString("id")); ToolOutput.ok("dihapus") })
        }
        return list
    }

    private suspend fun execute(
        app: Context, tools: List<AgentTool>, name: String, args: JSONObject, argsStr: String, prefs: AgentPrefs
    ): ToolOutput {
        val tool = tools.firstOrNull { it.name == name } ?: return ToolOutput.error("tool tidak dikenal: $name")
        if (prefs.confirmActions && name in SENSITIVE) {
            if (!askConfirm(app, name, argsStr)) {
                AppLog.log("agent", "ditolak pengguna: $name")
                return ToolOutput.error("Pengguna menolak aksi ini.")
            }
        }
        return try {
            val out = tool.run(args)
            AppLog.log("tool", "$name $argsStr -> ${out.text.take(200)}")
            out
        } catch (e: Exception) {
            AppLog.log("tool", "$name gagal: ${e.message}")
            ToolOutput.error(e.message ?: e.javaClass.simpleName)
        }
    }

    private suspend fun askConfirm(app: Context, name: String, args: String): Boolean {
        val req = ConfirmRequest(name, args, CompletableDeferred())
        _confirm.value = req
        if (!chatVisible) {
            try {
                app.startActivity(Intent(app, ChatActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            } catch (_: Exception) { }
        }
        val ok = withTimeoutOrNull(120_000) { req.reply.await() } ?: false
        if (_confirm.value === req) _confirm.value = null
        return ok
    }

    private fun addImage(out: ToolOutput) {
        synchronized(history) {
            for (k in 0 until history.length()) {
                val m = history.getJSONObject(k)
                if (m.optString("role") == "user" && m.opt("content") is JSONArray) {
                    m.put("content", "[tangkapan layar lama dihapus]")
                }
            }
            val parts = JSONArray()
                .put(JSONObject().put("type", "text").put("text", "Tangkapan layar dari tool terakhir:"))
                .put(JSONObject().put("type", "image_url").put(
                    "image_url", JSONObject().put("url", "data:${out.imageMime ?: "image/jpeg"};base64,${out.imageBase64}")
                ))
            history.put(JSONObject().put("role", "user").put("content", parts))
        }
    }

    private fun trimHistory() {
        if (history.length() <= 60) return
        while (history.length() > 0 && (history.length() > 40 || history.getJSONObject(0).optString("role") != "user")) {
            history.remove(0)
        }
    }

    private fun systemPrompt(app: Context, source: Source, prefs: AgentPrefs): String {
        val sb = StringBuilder()
        sb.append(
            "You are agentku, an AI agent that operates the user's Android phone through tools (accessibility-based). " +
                "Workflow: call get_device_status once, then get_screen_state to see the screen, act with click_node " +
                "(preferred), tap, swipe or type_text, and re-read the screen after every action because node ids change. " +
                "Use launch_app with a package name (use list_apps if unsure). When the task is done or blocked, stop " +
                "calling tools and reply with a short result in the user's language. Never enter passwords or PINs unless " +
                "the user typed them in this chat. Ask before irreversible actions (sending messages, calls, purchases) " +
                "unless the request clearly authorizes them. "
        )
        sb.append("Today is ").append(SimpleDateFormat("EEEE, d MMMM yyyy HH:mm", Locale("id")).format(Date())).append(". ")
        if (source == Source.CHAT) sb.append("The user is chatting inside the agentku app; answer plainly when no device action is needed. ")
        if (prefs.planningMode) sb.append("Before the first tool call, write a short numbered plan (max 5 steps) as your message, then execute it. ")
        val rules = prefs.customRules.trim()
        if (rules.isNotEmpty()) sb.append("\nUser rules:\n").append(rules.take(2000))
        if (prefs.memoryEnabled) {
            val mem = MemoryStore(app).all()
            if (mem.isNotEmpty()) {
                sb.append("\nKnown facts about the user (ids are for forget):\n")
                mem.takeLast(50).forEach { sb.append("- [").append(it.id).append("] ").append(it.text).append('\n') }
            }
        }
        return sb.toString()
    }

    private fun notifyDone(app: Context, text: String, source: Source, prefs: AgentPrefs) {
        if (chatVisible) return
        main.post {
            if (prefs.taskDisplay == "expanded" && FloatingOverlay.showResult(app, text)) return@post
            Toast.makeText(app, text.take(200), Toast.LENGTH_LONG).show()
        }
    }
}
