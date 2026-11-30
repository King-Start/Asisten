package com.agentku.app.automation

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

enum class FieldKind { TEXT, MULTILINE, NUMBER, APP, CHOICE }

class FieldSpec(
    val key: String,
    val label: String,
    val kind: FieldKind,
    val choices: List<String> = emptyList(),
    val default: String = ""
)

class StepSpec(
    val type: String,
    val title: String,
    val help: String,
    val fields: List<FieldSpec>
)

/** Deskripsi semua jenis langkah; editor di UI dibangun otomatis dari daftar ini. */
object StepSpecs {

    const val VAR_COPIED = "{salinan}"

    val all: List<StepSpec> = listOf(
        StepSpec(
            "launch_app", "Buka aplikasi", "Pilih aplikasi yang dibuka.",
            listOf(FieldSpec("package", "Aplikasi", FieldKind.APP))
        ),
        StepSpec(
            "wait", "Tunggu", "Jeda tetap beberapa detik.",
            listOf(FieldSpec("seconds", "Detik", FieldKind.NUMBER, default = "2"))
        ),
        StepSpec(
            "wait_change", "Tunggu layar berubah", "Menunggu sampai isi layar berganti dan stabil.",
            listOf(FieldSpec("seconds", "Maksimal detik", FieldKind.NUMBER, default = "5"))
        ),
        StepSpec(
            "click_text", "Klik teks", "Klik tombol atau teks yang terlihat di layar. Dicoba ulang beberapa detik bila belum muncul.",
            listOf(FieldSpec("text", "Teks di layar", FieldKind.TEXT))
        ),
        StepSpec(
            "type_text", "Ketik teks", "Mengetik ke kolom yang sedang aktif (klik kolomnya dulu). Tulis $VAR_COPIED untuk teks hasil salin.",
            listOf(FieldSpec("text", "Teks", FieldKind.MULTILINE))
        ),
        StepSpec(
            "submit", "Tekan Enter / Cari / Kirim", "Menekan aksi Enter pada kolom yang aktif.",
            emptyList()
        ),
        StepSpec(
            "copy_text", "Cari teks lalu salin", "Mencari elemen di layar yang mengandung kata ini, lalu menyalin seluruh teksnya. Hasilnya bisa dipakai lewat $VAR_COPIED.",
            listOf(FieldSpec("text", "Kata yang dicari", FieldKind.TEXT))
        ),
        StepSpec(
            "set_clipboard", "Isi clipboard", "Menyalin teks tertentu ke clipboard.",
            listOf(FieldSpec("text", "Teks", FieldKind.MULTILINE))
        ),
        StepSpec(
            "press", "Tombol sistem", "Back, Home, atau aplikasi terbaru.",
            listOf(FieldSpec("key", "Tombol", FieldKind.CHOICE, listOf("back", "home", "recents"), "back"))
        ),
        StepSpec(
            "scroll", "Scroll", "Menggulir area terbesar di layar.",
            listOf(FieldSpec("direction", "Arah", FieldKind.CHOICE, listOf("forward", "backward"), "forward"))
        ),
        StepSpec(
            "tap", "Tap koordinat", "Ketuk titik tertentu (piksel).",
            listOf(
                FieldSpec("x", "X", FieldKind.NUMBER),
                FieldSpec("y", "Y", FieldKind.NUMBER)
            )
        ),
        StepSpec(
            "whatsapp_send", "Kirim pesan WhatsApp",
            "Membuka chat lalu menekan Kirim. Nomor format internasional tanpa + (contoh 628123456789). Pesan boleh memakai $VAR_COPIED.",
            listOf(
                FieldSpec("phone", "Nomor tujuan", FieldKind.TEXT),
                FieldSpec("message", "Pesan", FieldKind.MULTILINE)
            )
        ),
        StepSpec(
            "quick_tile", "Ubah tile Pengaturan Cepat",
            "Membuka panel Pengaturan Cepat lalu mengklik tile, misalnya untuk menyalakan data seluler. Tulis nama tile persis seperti di HP-mu.",
            listOf(FieldSpec("label", "Nama tile", FieldKind.TEXT))
        )
    )

    fun spec(type: String): StepSpec? = all.firstOrNull { it.type == type }

    fun title(type: String): String = spec(type)?.title ?: type

    private fun cut(s: String?, max: Int = 40): String {
        val t = (s ?: "").replace('\n', ' ')
        return if (t.length > max) t.take(max) + "…" else t
    }

    fun summary(step: Step, appLabel: (String) -> String): String {
        val p = step.params
        return when (step.type) {
            "launch_app" -> appLabel(p["package"].orEmpty())
            "wait" -> "${p["seconds"]} detik"
            "wait_change" -> "maksimal ${p["seconds"]} detik"
            "click_text" -> "\"${cut(p["text"])}\""
            "type_text" -> "\"${cut(p["text"])}\""
            "submit" -> "Enter / Cari / Kirim"
            "copy_text" -> "mengandung \"${cut(p["text"])}\""
            "set_clipboard" -> "\"${cut(p["text"])}\""
            "press" -> p["key"].orEmpty()
            "scroll" -> if (p["direction"] == "backward") "mundur" else "maju"
            "tap" -> "${p["x"]}, ${p["y"]}"
            "whatsapp_send" -> "ke ${p["phone"]}: \"${cut(p["message"], 24)}\""
            "quick_tile" -> "\"${cut(p["label"])}\""
            else -> ""
        }
    }
}

/** Daftar aplikasi yang bisa dibuka (label + package). */
object InstalledApps {

    @Suppress("DEPRECATION")
    fun list(pm: PackageManager): List<Pair<String, String>> {
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(main, 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
    }

    fun label(context: Context, pkg: String): String = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }
}
