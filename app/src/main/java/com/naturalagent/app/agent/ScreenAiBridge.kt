package com.naturalagent.app.agent

import android.content.Context
import com.naturalagent.app.core.AIConfig
import com.naturalagent.app.core.ScreenReader
import com.naturalagent.app.core.ToolOutput
import com.naturalagent.app.service.AgentAccessibilityService
import org.json.JSONArray
import org.json.JSONObject

/** Sends a redacted accessibility snapshot to the user's configured model for one-step reasoning. */
object ScreenAiBridge {

    fun decide(context: Context, goal: String): ToolOutput {
        val ai = AIConfig(context)
        if (!ai.isEnabled || !ai.hasApiKey()) {
            return ToolOutput.error("Integrasi AI belum aktif atau API key belum diatur")
        }
        if (goal.isBlank()) return ToolOutput.error("tujuan/langkah yang diinginkan belum diisi")
        val service = AgentAccessibilityService.instance
            ?: return ToolOutput.error("layanan aksesibilitas NaturalAgent belum aktif")

        return try {
            // ScreenReader masks password fields. Visible screen content is still sent to the
            // provider configured by the user, so the caller should avoid sensitive screens.
            val screen = ScreenReader.captureTree(service, maxDepth = 80).toString().take(MAX_SCREEN_CHARS)
            val messages = JSONArray()
                .put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
                .put(
                    JSONObject().put("role", "user").put(
                        "content",
                        "TUJUAN: ${goal.take(1500)}\n\n" +
                            "POHON AKSESIBILITAS LAYAR SAAT INI (JSON):\n$screen\n\n" +
                            "Tentukan satu langkah berikutnya yang paling aman. Sertakan nid atau koordinat " +
                            "hanya jika dapat ditentukan dari pohon."
                    )
                )
            val message = LlmClient(ai).complete(messages, JSONArray())
            val answer = message.optString("content", "").trim()
            if (answer.isBlank()) ToolOutput.error("AI tidak memberikan rekomendasi")
            else ToolOutput.ok(answer.take(MAX_ANSWER_CHARS))
        } catch (e: Exception) {
            ToolOutput.error("analisis AI gagal: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private const val MAX_SCREEN_CHARS = 48_000
    private const val MAX_ANSWER_CHARS = 6_000
    private const val SYSTEM_PROMPT =
        "You are a cautious Android UI decision assistant. Inspect only the supplied accessibility " +
            "snapshot and the stated goal. Recommend exactly one next UI action or explain that the " +
            "goal is already complete/blocked. Do not claim you performed any action; this tool is " +
            "read-only. Prefer a visible node id (nid) and its label over coordinates. Never infer " +
            "passwords, PINs, hidden content, or ask to bypass security. Ask for confirmation before " +
            "sending, publishing, deleting, paying, or other irreversible actions. Keep the response " +
            "concise and in the user's language."
}
