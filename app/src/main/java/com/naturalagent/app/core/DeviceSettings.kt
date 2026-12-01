package com.naturalagent.app.core

import android.bluetooth.BluetoothManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

/** Tool pengaturan perangkat yang tidak butuh layanan aksesibilitas. */
object DeviceSettings {

    private val STREAMS = linkedMapOf(
        "music" to AudioManager.STREAM_MUSIC,
        "ring" to AudioManager.STREAM_RING,
        "notification" to AudioManager.STREAM_NOTIFICATION,
        "alarm" to AudioManager.STREAM_ALARM,
        "call" to AudioManager.STREAM_VOICE_CALL
    )

    val streamNames: List<String> get() = STREAMS.keys.toList()

    private fun ringerName(mode: Int) = when (mode) {
        AudioManager.RINGER_MODE_SILENT -> "silent"
        AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
        else -> "normal"
    }

    fun volumeGet(context: Context): ToolOutput {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val streams = JSONObject()
        for ((name, id) in STREAMS) {
            val max = am.getStreamMaxVolume(id)
            val level = am.getStreamVolume(id)
            streams.put(
                name,
                JSONObject().put("level", level).put("max", max)
                    .put("percent", if (max > 0) (level * 100f / max).roundToInt() else 0)
            )
        }
        val out = JSONObject().put("streams", streams).put("ringer_mode", ringerName(am.ringerMode))
        return ToolOutput.ok(out.toString())
    }

    fun volumeSet(context: Context, stream: String, percent: Int?, level: Int?): ToolOutput {
        val id = STREAMS[stream.trim().lowercase(Locale.ROOT)]
            ?: return ToolOutput.error("stream tidak dikenal: \"$stream\" (pakai ${STREAMS.keys.joinToString()})")
        if (percent == null && level == null) return ToolOutput.error("isi percent (0-100) atau level")
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(id)
        val target = (level ?: (percent!!.coerceIn(0, 100) * max / 100f).roundToInt()).coerceIn(0, max)
        return try {
            am.setStreamVolume(id, target, 0)
            ToolOutput.ok("volume $stream = $target/$max")
        } catch (e: SecurityException) {
            ToolOutput.error("Android menolak mengubah volume $stream (kemungkinan mode Jangan Ganggu aktif): ${e.message}")
        }
    }

    fun ringerModeSet(context: Context, mode: String): ToolOutput {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val target = when (mode.trim().lowercase(Locale.ROOT)) {
            "normal" -> AudioManager.RINGER_MODE_NORMAL
            "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
            "silent" -> AudioManager.RINGER_MODE_SILENT
            else -> return ToolOutput.error("mode tidak dikenal: \"$mode\" (normal, vibrate, silent)")
        }
        return try {
            am.ringerMode = target
            ToolOutput.ok("mode dering = ${ringerName(am.ringerMode)}")
        } catch (e: SecurityException) {
            ToolOutput.error(
                "Android memblokir mode ini tanpa akses \"Jangan Ganggu\" untuk agentku. " +
                    "Coba mode vibrate atau beri akses di Pengaturan > Jangan Ganggu."
            )
        }
    }

    fun flashlightSet(context: Context, on: Boolean): ToolOutput {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val withFlash = cm.cameraIdList.filter {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            val id = withFlash.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_BACK
            } ?: withFlash.firstOrNull() ?: return ToolOutput.error("perangkat ini tidak punya lampu flash")
            cm.setTorchMode(id, on)
            ToolOutput.ok("senter ${if (on) "menyala" else "mati"}")
        } catch (e: Exception) {
            ToolOutput.error("gagal mengatur senter: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun wifiStatus(context: Context): ToolOutput {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val out = JSONObject()
            .put("wifi_enabled", wm.isWifiEnabled)
            .put("connected_via_wifi", caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true)
            .put("mobile_data_active", caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true)
            .put("internet_validated", caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true)
        return ToolOutput.ok(out.toString())
    }

    fun bluetoothStatus(context: Context): ToolOutput {
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
            ?: return ToolOutput.ok(JSONObject().put("supported", false).toString())
        val enabled = try {
            adapter.isEnabled
        } catch (e: SecurityException) {
            return ToolOutput.error("Android menolak membaca status Bluetooth tanpa izin: ${e.message}")
        }
        return ToolOutput.ok(JSONObject().put("supported", true).put("enabled", enabled).toString())
    }
}
