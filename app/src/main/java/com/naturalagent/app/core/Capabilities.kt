package com.naturalagent.app.core

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat

/** Satu kelompok kemampuan: sekali nyala/mati + daftar tool di dalamnya. */
class CapabilityGroup(
    val id: String,
    val title: String,
    val subtitle: String,
    val tools: List<String>,
    /** false = selalu aktif (hanya tool-nya yang bisa dimatikan satu per satu). */
    val switchable: Boolean = true
)

object Capabilities {

    const val DEVICE = "device_settings"
    const val LOCATION = "location"
    const val CONTACTS = "contacts"
    const val SMS = "sms"
    const val PHONE = "phone"
    const val SCREEN = "screen"
    const val DND = "dnd"

    val accessibilityTools = listOf(
        "get_device_status", "get_screen_state", "tap", "long_press", "swipe", "click_text",
        "type_text", "press", "scroll", "launch_app", "click_node", "long_click_node",
        "submit_text", "await_screen_change", "take_screenshot", "list_apps", "detect_pin_password",
        "analyze_screen_with_ai"
    )

    val groups = listOf(
        CapabilityGroup(DEVICE, "Pengaturan Perangkat", "Volume, mode dering, senter, status konektivitas",
            listOf("volume_get", "volume_set", "ringer_mode_set", "flashlight_set", "wifi_status", "bluetooth_status"),
            switchable = false),
        CapabilityGroup(LOCATION, "Lokasi", "Lokasi perangkat, nama jaringan Wi-Fi, deteksi Bluetooth",
            listOf("location_get")),
        CapabilityGroup(CONTACTS, "Kontak", "Cari kontak di perangkat", listOf("contacts_search")),
        CapabilityGroup(SMS, "SMS", "Kirim pesan teks", listOf("sms_send")),
        CapabilityGroup(PHONE, "Panggilan Telepon", "Melakukan panggilan telepon", listOf("phone_call")),
        CapabilityGroup(SCREEN, "Pengaturan Layar", "Kecerahan, batas waktu layar, putar otomatis",
            listOf("brightness_get", "brightness_set", "screen_timeout_set", "auto_rotate_get", "auto_rotate_set")),
        CapabilityGroup(DND, "Jangan Ganggu", "Kontrol mode Jangan Ganggu", listOf("dnd_get", "dnd_set"))
    )

    val toolDescriptions = mapOf(
        "get_device_status" to "Cek layanan aktif, layar, kunci, aplikasi di depan",
        "get_screen_state" to "Baca hierarki UI layar sebagai JSON",
        "tap" to "Ketuk koordinat layar (x, y)",
        "long_press" to "Tekan lama pada koordinat layar",
        "swipe" to "Usap antara dua titik, juga untuk gulir",
        "click_text" to "Klik elemen lewat teks atau deskripsinya",
        "type_text" to "Ketik ke kolom input yang sedang fokus",
        "press" to "Tombol sistem: kembali, beranda, recents",
        "scroll" to "Gulir area yang bisa digulir terbesar",
        "launch_app" to "Buka aplikasi lewat nama paket",
        "click_node" to "Klik elemen lewat nid dari get_screen_state",
        "long_click_node" to "Klik lama elemen lewat nid",
        "submit_text" to "Tekan Enter / aksi IME pada input",
        "await_screen_change" to "Tunggu isi layar berubah dan stabil",
        "take_screenshot" to "Ambil tangkapan layar (JPEG)",
        "list_apps" to "Daftar aplikasi yang bisa dibuka",
        "detect_pin_password" to "Deteksi kolom PIN atau sandi di layar",
        "analyze_screen_with_ai" to "Kirim pohon layar ke AI untuk saran langkah berikutnya",
        "volume_get" to "Baca volume semua aliran suara",
        "volume_set" to "Atur volume satu aliran suara",
        "ringer_mode_set" to "Atur mode dering: normal, getar, senyap",
        "flashlight_set" to "Nyalakan atau matikan senter",
        "wifi_status" to "Status Wi-Fi dan jaringan aktif",
        "bluetooth_status" to "Status Bluetooth",
        "location_get" to "Lokasi, nama Wi-Fi, status Bluetooth",
        "contacts_search" to "Cari kontak berdasarkan nama atau nomor",
        "sms_send" to "Kirim SMS ke sebuah nomor",
        "phone_call" to "Telepon sebuah nomor",
        "brightness_get" to "Baca kecerahan layar",
        "brightness_set" to "Atur kecerahan layar",
        "screen_timeout_set" to "Atur batas waktu layar mati",
        "auto_rotate_get" to "Baca status putar otomatis",
        "auto_rotate_set" to "Nyalakan atau matikan putar otomatis",
        "dnd_get" to "Baca mode Jangan Ganggu",
        "dnd_set" to "Atur mode Jangan Ganggu"
    )

    fun groupOfTool(tool: String): CapabilityGroup? = groups.firstOrNull { tool in it.tools }

    fun runtimePermissions(groupId: String): Array<String> = when (groupId) {
        LOCATION -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        CONTACTS -> arrayOf(Manifest.permission.READ_CONTACTS)
        SMS -> arrayOf(Manifest.permission.SEND_SMS)
        PHONE -> arrayOf(Manifest.permission.CALL_PHONE)
        else -> emptyArray()
    }

    /** Intent ke layar izin khusus (bukan dialog runtime), atau null bila tidak perlu. */
    fun specialAccessIntent(context: Context, groupId: String): Intent? = when (groupId) {
        SCREEN -> Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
        DND -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        else -> null
    }

    fun hasAccess(context: Context, groupId: String): Boolean = when (groupId) {
        SCREEN -> Settings.System.canWrite(context)
        DND -> (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .isNotificationPolicyAccessGranted
        LOCATION -> runtimePermissions(groupId).any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        else -> runtimePermissions(groupId).all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }
}

/** Status nyala/mati kelompok dan tool; dibaca ulang setiap panggilan sehingga langsung berlaku. */
class CapabilityConfig(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("capabilities", Context.MODE_PRIVATE)

    fun isGroupEnabled(id: String): Boolean {
        val g = Capabilities.groups.firstOrNull { it.id == id } ?: return false
        if (!g.switchable) return true
        return prefs.getBoolean("group_$id", false)
    }

    fun setGroupEnabled(id: String, on: Boolean) {
        prefs.edit().putBoolean("group_$id", on).apply()
    }

    fun isToolEnabled(tool: String): Boolean = prefs.getBoolean("tool_$tool", true)

    fun setToolEnabled(tool: String, on: Boolean) {
        prefs.edit().putBoolean("tool_$tool", on).apply()
    }

    /** Tool dari kelompok opsional hanya boleh jika kelompoknya menyala. */
    fun isAllowed(tool: String): Boolean {
        if (!isToolEnabled(tool)) return false
        val g = Capabilities.groupOfTool(tool) ?: return true
        return isGroupEnabled(g.id)
    }

    fun enabledAccessibilityCount(): Int = Capabilities.accessibilityTools.count { isToolEnabled(it) }

    fun availableCount(): Int =
        (Capabilities.accessibilityTools + Capabilities.groups.flatMap { it.tools }).count { isAllowed(it) }
}
