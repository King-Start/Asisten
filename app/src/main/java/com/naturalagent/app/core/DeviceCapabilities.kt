package com.naturalagent.app.core

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.ContactsContract
import android.provider.Settings
import android.telephony.SmsManager
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/** Tool kemampuan opsional. Semua sinkron; dipanggil dari thread server. */
object DeviceCapabilities {

    private fun need(context: Context, group: String): ToolOutput? =
        if (Capabilities.hasAccess(context, group)) null
        else ToolOutput.error("Izin belum diberikan. Minta pengguna mengaktifkannya di Pengaturan agentku → Kemampuan.")

    @SuppressLint("MissingPermission")
    fun locationGet(context: Context): ToolOutput {
        need(context, Capabilities.LOCATION)?.let { return it }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        for (p in lm.getProviders(true)) {
            val l = try { lm.getLastKnownLocation(p) } catch (e: SecurityException) { null } ?: continue
            if (best == null || l.time > best.time) best = l
        }
        val out = JSONObject()
        if (best != null) {
            out.put("latitude", best.latitude).put("longitude", best.longitude)
                .put("accuracy_m", best.accuracy.roundToInt())
                .put("age_s", ((System.currentTimeMillis() - best.time) / 1000).coerceAtLeast(0))
        } else {
            out.put("location", "tidak tersedia (belum ada fix; nyalakan GPS)")
        }
        try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            val ssid = wm.connectionInfo?.ssid?.trim('"')
            out.put("wifi_ssid", if (ssid.isNullOrBlank() || ssid == "<unknown ssid>") JSONObject.NULL else ssid)
        } catch (e: Exception) {
            out.put("wifi_ssid", JSONObject.NULL)
        }
        val bt = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        out.put("bluetooth_enabled", bt?.isEnabled ?: false)
        return ToolOutput.ok(out.toString())
    }

    fun contactsSearch(context: Context, query: String, limit: Int): ToolOutput {
        need(context, Capabilities.CONTACTS)?.let { return it }
        val arr = JSONArray()
        val sel = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ? OR " +
            "${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?"
        val args = arrayOf("%$query%", "%$query%")
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            if (query.isBlank()) null else sel,
            if (query.isBlank()) null else args,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
        )?.use { c ->
            while (c.moveToNext() && arr.length() < limit) {
                arr.put(JSONObject().put("name", c.getString(0)).put("number", c.getString(1)))
            }
        }
        return ToolOutput.ok(JSONObject().put("count", arr.length()).put("contacts", arr).toString())
    }

    fun smsSend(context: Context, number: String, text: String): ToolOutput {
        need(context, Capabilities.SMS)?.let { return it }
        if (number.isBlank() || text.isBlank()) return ToolOutput.error("nomor dan teks wajib diisi")
        return try {
            val sms = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java)
            else @Suppress("DEPRECATION") SmsManager.getDefault()
            val parts = sms.divideMessage(text)
            sms.sendMultipartTextMessage(number, null, parts, null, null)
            ToolOutput.ok("SMS dikirim ke $number (${parts.size} bagian)")
        } catch (e: Exception) {
            ToolOutput.error("gagal mengirim SMS: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun phoneCall(context: Context, number: String): ToolOutput {
        need(context, Capabilities.PHONE)?.let { return it }
        if (number.isBlank()) return ToolOutput.error("nomor wajib diisi")
        return try {
            val i = Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(number)))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
            ToolOutput.ok("menelepon $number")
        } catch (e: Exception) {
            ToolOutput.error("gagal menelepon: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    // ── Pengaturan layar ──

    fun brightnessGet(context: Context): ToolOutput {
        val r = context.contentResolver
        val level = Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS, 0)
        val auto = Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == 1
        return ToolOutput.ok(
            JSONObject().put("level", level).put("max", 255)
                .put("percent", (level * 100f / 255f).roundToInt()).put("auto", auto).toString()
        )
    }

    fun brightnessSet(context: Context, percent: Int?, auto: Boolean?): ToolOutput {
        need(context, Capabilities.SCREEN)?.let { return it }
        val r = context.contentResolver
        if (auto != null) {
            Settings.System.putInt(
                r, Settings.System.SCREEN_BRIGHTNESS_MODE,
                if (auto) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
        }
        if (percent != null) {
            Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, (percent.coerceIn(0, 100) * 255 / 100f).roundToInt())
        }
        return brightnessGet(context)
    }

    fun screenTimeoutSet(context: Context, seconds: Int): ToolOutput {
        need(context, Capabilities.SCREEN)?.let { return it }
        val ms = (seconds.coerceIn(5, 1800)) * 1000
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, ms)
        return ToolOutput.ok("batas waktu layar = ${ms / 1000} detik")
    }

    fun autoRotateGet(context: Context): ToolOutput {
        val on = Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
        return ToolOutput.ok(JSONObject().put("auto_rotate", on).toString())
    }

    fun autoRotateSet(context: Context, on: Boolean): ToolOutput {
        need(context, Capabilities.SCREEN)?.let { return it }
        Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (on) 1 else 0)
        return ToolOutput.ok("putar otomatis ${if (on) "nyala" else "mati"}")
    }

    // ── Jangan Ganggu ──

    private fun filterName(f: Int) = when (f) {
        NotificationManager.INTERRUPTION_FILTER_NONE -> "total_silence"
        NotificationManager.INTERRUPTION_FILTER_ALARMS -> "alarms_only"
        NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "priority_only"
        else -> "off"
    }

    fun dndGet(context: Context): ToolOutput {
        need(context, Capabilities.DND)?.let { return it }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return ToolOutput.ok(JSONObject().put("mode", filterName(nm.currentInterruptionFilter)).toString())
    }

    fun dndSet(context: Context, mode: String): ToolOutput {
        need(context, Capabilities.DND)?.let { return it }
        val filter = when (mode.trim().lowercase()) {
            "off" -> NotificationManager.INTERRUPTION_FILTER_ALL
            "priority_only" -> NotificationManager.INTERRUPTION_FILTER_PRIORITY
            "alarms_only" -> NotificationManager.INTERRUPTION_FILTER_ALARMS
            "total_silence" -> NotificationManager.INTERRUPTION_FILTER_NONE
            else -> return ToolOutput.error("mode harus off, priority_only, alarms_only atau total_silence")
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.setInterruptionFilter(filter)
        return ToolOutput.ok("Jangan Ganggu = ${filterName(filter)}")
    }
}
