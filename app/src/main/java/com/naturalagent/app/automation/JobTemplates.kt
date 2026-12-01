package com.naturalagent.app.automation

import android.net.Uri

/**
 * Mengubah isian formulir tugas (kirim pesan / posting) menjadi daftar langkah.
 * Label tombol memakai beberapa kemungkinan (Indonesia|Inggris) karena bahasa aplikasi berbeda-beda.
 */
object JobTemplates {

    const val KIND_MESSAGE = "message"
    const val KIND_POST = "post"

    const val DEFAULT_NEXT = "Berikutnya|Next|Lanjut"
    const val DEFAULT_FINAL = "Posting|Post|Bagikan|Share|Kirim|Send"

    private val WHATSAPP = setOf("com.whatsapp", "com.whatsapp.w4b")

    private fun s(type: String, vararg p: Pair<String, String>) = Step(type, mapOf(*p))

    /** config: package, target, message */
    fun message(cfg: Map<String, String>): List<Step> {
        val pkg = cfg["package"].orEmpty()
        val target = cfg["target"].orEmpty().trim()
        val message = cfg["message"].orEmpty()
        val digits = target.filter { it.isDigit() }
        val looksLikeNumber = digits.length >= 8 && target.all { it.isDigit() || it in "+ -()" }

        if (pkg in WHATSAPP && looksLikeNumber) {
            // jalur cepat WhatsApp: buka chat langsung ke nomor, pesan sudah terisi
            return listOf(
                s("open_url", "url" to "https://wa.me/$digits?text=${Uri.encode(message)}", "package" to pkg),
                s("wait_change", "seconds" to "6"),
                s("click_text", "text" to "Kirim|Send", "exact" to "ya")
            )
        }
        // jalur umum: cari nama di aplikasi, buka percakapan, ketik, kirim
        return listOf(
            s("launch_app", "package" to pkg),
            s("click_text", "text" to "Cari|Search"),
            s("focus_input"),
            s("type_text", "text" to target),
            s("wait", "seconds" to "2"),
            s("click_text", "text" to target, "skip_editable" to "ya"),
            s("wait_change", "seconds" to "4"),
            s("focus_input"),
            s("type_text", "text" to message),
            s("click_text", "text" to "Kirim|Send", "exact" to "ya")
        )
    }

    /** config: package, caption, media (uri), mime, next, final */
    fun post(cfg: Map<String, String>): List<Step> {
        val pkg = cfg["package"].orEmpty()
        val caption = cfg["caption"].orEmpty()
        val media = cfg["media"].orEmpty()
        val mime = cfg["mime"].orEmpty().ifBlank { "*/*" }
        val next = cfg["next"].orEmpty()
        val last = cfg["final"].orEmpty()

        val steps = ArrayList<Step>()
        if (media.isNotBlank()) {
            steps += s("share_media", "package" to pkg, "uri" to media, "mime" to mime, "text" to caption)
        } else {
            steps += s("share_text", "package" to pkg, "text" to caption)
        }
        steps += s("wait_change", "seconds" to "6")
        if (next.isNotBlank()) steps += s("click_text", "text" to next)
        if (media.isNotBlank() && caption.isNotBlank()) {
            steps += s("focus_input")
            steps += s("type_text", "text" to caption)
        }
        if (last.isNotBlank()) steps += s("click_text", "text" to last)
        return steps
    }

    fun build(kind: String, cfg: Map<String, String>): List<Step> = when (kind) {
        KIND_MESSAGE -> message(cfg)
        KIND_POST -> post(cfg)
        else -> emptyList()
    }
}
