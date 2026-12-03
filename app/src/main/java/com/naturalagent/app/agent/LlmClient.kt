package com.naturalagent.app.agent

import com.naturalagent.app.core.AIConfig
import com.naturalagent.app.core.AppLog
import org.json.JSONArray
import org.json.JSONObject

/**
 * Klien chat-completions berformat OpenAI (juga dipakai OpenRouter, Groq, Gemini & Anthropic
 * lewat endpoint kompatibel OpenAI). Sinkron; panggil dari thread latar.
 */
class LlmClient(private val ai: AIConfig) {

    fun complete(messages: JSONArray, tools: JSONArray): JSONObject {
        val url = ai.baseUrl.trim().trimEnd('/') + "/chat/completions"
        val body = JSONObject().put("model", ai.model.trim()).put("messages", messages)
        if (tools.length() > 0) body.put("tools", tools).put("tool_choice", "auto")
        val r = Http.request(
            "POST", url,
            mapOf("Content-Type" to "application/json", "Authorization" to "Bearer ${ai.apiKey.trim()}"),
            body.toString()
        )
        if (!r.ok) {
            AppLog.log("llm", "HTTP ${r.code}: ${r.body.take(500)}")
            throw IllegalStateException("AI menjawab ${r.code}: ${AppLog.redact(r.body).take(240)}")
        }
        val choices = JSONObject(r.body).optJSONArray("choices")
        if (choices == null || choices.length() == 0) throw IllegalStateException("Respons AI kosong")
        return choices.getJSONObject(0).getJSONObject("message")
    }

    /** Uji koneksi: kembalikan teks balasan singkat. */
    fun ping(): String {
        val msgs = JSONArray().put(JSONObject().put("role", "user").put("content", "Balas satu kata saja: ok"))
        val m = complete(msgs, JSONArray())
        return m.optString("content", "").trim().take(80)
    }
}
