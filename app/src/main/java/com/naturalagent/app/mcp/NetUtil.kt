package com.naturalagent.app.mcp

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

object NetUtil {

    private val LAN_PREFIXES = listOf("wlan", "swlan", "eth", "ap", "softap")
    private val CELLULAR_PREFIXES = listOf("rmnet", "ccmni", "v4-", "dummy")

    /**
     * Alamat IPv4 privat pada antarmuka Wi-Fi/Ethernet/hotspot.
     * Sengaja tidak memakai antarmuka seluler (rmnet*, ccmni*) supaya server
     * tidak pernah terbuka ke jaringan operator.
     */
    fun lanAddress(): InetAddress? = try {
        val up = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
        up.filter { nif -> LAN_PREFIXES.any { nif.name.startsWith(it, ignoreCase = true) } }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
            ?: tailnetAddress(up)
    } catch (_: Exception) {
        null
    }

    /** Alamat VPN mesh seperti Tailscale (100.64.0.0/10); antarmuka seluler tetap dikecualikan. */
    private fun tailnetAddress(up: List<NetworkInterface>): InetAddress? =
        up.filter { nif -> CELLULAR_PREFIXES.none { nif.name.startsWith(it, ignoreCase = true) } }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { addr ->
                if (addr !is Inet4Address) return@firstOrNull false
                val b = addr.address
                (b[0].toInt() and 0xFF) == 100 && (b[1].toInt() and 0xFF) in 64..127
            }

    fun loopback(): InetAddress = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
}
