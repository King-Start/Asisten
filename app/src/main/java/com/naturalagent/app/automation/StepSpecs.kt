package com.naturalagent.app.automation

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

enum class FieldKind { TEXT, MULTILINE, NUMBER, APP, CHOICE }

class FieldSpec(
    val key: String,
    val label: String,
    val kind: FieldKind,
    val choices: List<String> = emptyList(),
    val default: String = "",
    val optional: Boolean = false
)

class StepSpec(
    val type: String,
    val title: String,
    val help: String,
    val fields: List<FieldSpec>,
    val category: String,
    val emoji: String,
    val hidden: Boolean = false
)

/** Deskripsi semua jenis langkah; editor langkah dibangun otomatis dari daftar ini. */
object StepSpecs {

    const val VAR_COPIED = "{salinan}"

    val categories = listOf("Aplikasi", "Layar", "Teks", "Perangkat")

    val all: List<StepSpec> = listOf(
        // ---- Aplikasi ----
        StepSpec(
            "launch_app", "Buka aplikasi", "Pilih aplikasi yang dibuka.",
            listOf(FieldSpec("package", "Aplikasi", FieldKind.APP)), "Aplikasi", "📱"
        ),
        StepSpec(
            "open_url", "Buka tautan",
            "Membuka tautan/deep link, mis. https://wa.me/628123456789?text=halo. Aplikasi boleh dikosongkan.",
            listOf(
                FieldSpec("url", "Tautan", FieldKind.TEXT),
                FieldSpec("package", "Buka di aplikasi", FieldKind.APP, optional = true)
            ), "Aplikasi", "🔗"
        ),
        StepSpec(
            "share_text", "Bagikan teks ke aplikasi",
            "Membuka layar bagikan di aplikasi pilihan dengan teks terisi. Cocok untuk posting teks.",
            listOf(
                FieldSpec("package", "Aplikasi tujuan", FieldKind.APP),
                FieldSpec("text", "Teks", FieldKind.MULTILINE)
            ), "Aplikasi", "📤"
        ),
        StepSpec(
            "share_media", "Bagikan foto/video ke aplikasi",
            "Dibuat otomatis oleh tugas Posting.",
            listOf(
                FieldSpec("package", "Aplikasi tujuan", FieldKind.APP),
                FieldSpec("uri", "Berkas", FieldKind.TEXT),
                FieldSpec("mime", "Jenis", FieldKind.TEXT, optional = true),
                FieldSpec("text", "Caption", FieldKind.MULTILINE, optional = true)
            ), "Aplikasi", "🖼️", hidden = true
        ),
        // ---- Layar ----
        StepSpec(
            "click_text", "Klik teks",
            "Klik tombol/teks yang terlihat. Pisahkan beberapa kemungkinan dengan | (mis. Kirim|Send). Dicoba ulang beberapa detik bila belum muncul.",
            listOf(
                FieldSpec("text", "Teks di layar", FieldKind.TEXT),
                FieldSpec("exact", "Harus sama persis", FieldKind.CHOICE, listOf("tidak", "ya"), "tidak", optional = true),
                FieldSpec("skip_editable", "Abaikan kolom input", FieldKind.CHOICE, listOf("tidak", "ya"), "tidak", optional = true),
                FieldSpec("timeout_ms", "Timeout pencarian (ms)", FieldKind.NUMBER, default = "8000", optional = true),
                FieldSpec("fallback_x", "X cadangan (opsional)", FieldKind.NUMBER, optional = true),
                FieldSpec("fallback_y", "Y cadangan (opsional)", FieldKind.NUMBER, optional = true)
            ), "Layar", "👆"
        ),
        StepSpec(
            "focus_input", "Fokus ke kolom input",
            "Mengklik kolom input pertama yang terlihat, supaya siap diketik.",
            emptyList(), "Layar", "✍️"
        ),
        StepSpec(
            "tap", "Tap koordinat", "Ketuk titik tertentu (piksel).",
            listOf(FieldSpec("x", "X", FieldKind.NUMBER), FieldSpec("y", "Y", FieldKind.NUMBER)),
            "Layar", "🎯"
        ),
        StepSpec(
            "swipe_dir", "Geser layar", "Menggeser jari ke arah tertentu.",
            listOf(FieldSpec("direction", "Arah", FieldKind.CHOICE, listOf("up", "down", "left", "right"), "up")),
            "Layar", "↕️"
        ),
        StepSpec(
            "scroll", "Scroll", "Menggulir area terbesar di layar.",
            listOf(FieldSpec("direction", "Arah", FieldKind.CHOICE, listOf("forward", "backward"), "forward")),
            "Layar", "📜"
        ),
        StepSpec(
            "wait", "Tunggu", "Jeda tetap beberapa detik.",
            listOf(FieldSpec("seconds", "Detik", FieldKind.NUMBER, default = "2")), "Layar", "⏱️"
        ),
        StepSpec(
            "wait_change", "Tunggu layar berubah", "Menunggu sampai isi layar berganti dan stabil.",
            listOf(FieldSpec("seconds", "Maksimal detik", FieldKind.NUMBER, default = "5")), "Layar", "⏳"
        ),
        StepSpec(
            "press", "Tombol sistem", "Back, Home, atau aplikasi terbaru.",
            listOf(FieldSpec("key", "Tombol", FieldKind.CHOICE, listOf("back", "home", "recents"), "back")),
            "Layar", "⬅️"
        ),
        // ---- Teks ----
        StepSpec(
            "type_text", "Ketik teks",
            "Mengetik ke kolom yang sedang aktif. Tulis $VAR_COPIED untuk teks hasil salin.",
            listOf(FieldSpec("text", "Teks", FieldKind.MULTILINE)), "Teks", "⌨️"
        ),
        StepSpec(
            "paste", "Tempel dari clipboard", "Menempel isi clipboard ke kolom yang aktif.",
            emptyList(), "Teks", "📋"
        ),
        StepSpec(
            "submit", "Tekan Enter / Cari / Kirim", "Menekan aksi Enter pada kolom yang aktif.",
            emptyList(), "Teks", "↩️"
        ),
        StepSpec(
            "copy_text", "Cari teks lalu salin",
            "Mencari elemen di layar yang mengandung kata ini, lalu menyalin seluruh teksnya. Hasilnya bisa dipakai lewat $VAR_COPIED.",
            listOf(FieldSpec("text", "Kata yang dicari", FieldKind.TEXT)), "Teks", "🔍"
        ),
        StepSpec(
            "set_clipboard", "Isi clipboard", "Menyalin teks tertentu ke clipboard.",
            listOf(FieldSpec("text", "Teks", FieldKind.MULTILINE)), "Teks", "📎"
        ),
        // ---- Perangkat ----
        StepSpec(
            "volume", "Atur volume", "Mengatur volume satu jalur suara.",
            listOf(
                FieldSpec("stream", "Jalur", FieldKind.CHOICE, listOf("music", "ring", "notification", "alarm"), "music"),
                FieldSpec("percent", "Persen (0-100)", FieldKind.NUMBER, default = "50")
            ), "Perangkat", "🔊"
        ),
        StepSpec(
            "ringer", "Mode dering", "Normal, getar, atau senyap (senyap bisa butuh akses Jangan Ganggu).",
            listOf(FieldSpec("mode", "Mode", FieldKind.CHOICE, listOf("normal", "vibrate", "silent"), "normal")),
            "Perangkat", "🔔"
        ),
        StepSpec(
            "flashlight", "Senter", "Menyalakan atau mematikan senter.",
            listOf(FieldSpec("state", "Status", FieldKind.CHOICE, listOf("on", "off"), "on")),
            "Perangkat", "🔦"
        ),
        StepSpec(
            "quick_tile", "Ubah tile Pengaturan Cepat",
            "Membuka panel Pengaturan Cepat lalu mengklik tile (mis. Data seluler, Wi-Fi). Tulis nama tile persis seperti di HP-mu.",
            listOf(FieldSpec("label", "Nama tile", FieldKind.TEXT)), "Perangkat", "📶"
        )
    )

    fun spec(type: String): StepSpec? = all.firstOrNull { it.type == type }

    fun title(type: String): String = spec(type)?.title ?: type

    fun emoji(type: String): String = spec(type)?.emoji ?: "▫️"

    private fun cut(s: String?, max: Int = 40): String {
        val t = (s ?: "").replace('\n', ' ')
        return if (t.length > max) t.take(max) + "…" else t
    }

    fun summary(step: Step, appLabel: (String) -> String): String {
        val p = step.params
        return when (step.type) {
            "launch_app" -> appLabel(p["package"].orEmpty())
            "open_url" -> cut(p["url"], 44)
            "share_text" -> "ke ${appLabel(p["package"].orEmpty())}: \"${cut(p["text"], 28)}\""
            "share_media" -> "ke ${appLabel(p["package"].orEmpty())}"
            "click_text" -> "\"${cut(p["text"])}\""
            "focus_input" -> "kolom input pertama"
            "tap" -> "${p["x"]}, ${p["y"]}"
            "swipe_dir" -> p["direction"].orEmpty()
            "scroll" -> if (p["direction"] == "backward") "mundur" else "maju"
            "wait" -> "${p["seconds"]} detik"
            "wait_change" -> "maksimal ${p["seconds"]} detik"
            "press" -> p["key"].orEmpty()
            "type_text" -> "\"${cut(p["text"])}\""
            "paste" -> "isi clipboard"
            "submit" -> "Enter / Cari / Kirim"
            "copy_text" -> "mengandung \"${cut(p["text"])}\""
            "set_clipboard" -> "\"${cut(p["text"])}\""
            "volume" -> "${p["stream"]} ${p["percent"]}%"
            "ringer" -> p["mode"].orEmpty()
            "flashlight" -> p["state"].orEmpty()
            "quick_tile" -> "\"${cut(p["label"])}\""
            else -> ""
        }
    }
}

/** Daftar aplikasi yang bisa dibuka (label + package). */
object InstalledApps {

    /** Aplikasi chat/sosial yang sering dipakai; hanya yang terpasang yang ditampilkan sebagai saran. */
    val KNOWN = listOf(
        "WhatsApp" to "com.whatsapp",
        "WhatsApp Business" to "com.whatsapp.w4b",
        "Telegram" to "org.telegram.messenger",
        "Messenger" to "com.facebook.orca",
        "Instagram" to "com.instagram.android",
        "TikTok" to "com.zhiliaoapp.musically",
        "TikTok" to "com.ss.android.ugc.trill",
        "Facebook" to "com.facebook.katana",
        "X" to "com.twitter.android",
        "YouTube" to "com.google.android.youtube"
    )

    @Suppress("DEPRECATION")
    fun list(pm: PackageManager): List<Pair<String, String>> {
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(main, 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
    }

    fun installedKnown(pm: PackageManager): List<Pair<String, String>> =
        KNOWN.filter { pm.getLaunchIntentForPackage(it.second) != null }

    fun label(context: Context, pkg: String): String = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }
}
