package com.agentku.app.mcp

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

object NetUtil {

    private val LAN_PREFIXES = listOf("wlan", "swlan", "eth", "ap", "softap")

    /**
     * Alamat IPv4 privat pada antarmuka Wi-Fi/Ethernet/hotspot.
     * Sengaja tidak memakai antarmuka seluler (rmnet*, ccmni*) supaya server
     * tidak pernah terbuka ke jaringan operator.
     */
    fun lanAddress(): InetAddress? = try {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { nif ->
                nif.isUp && !nif.isLoopback &&
                    LAN_PREFIXES.any { nif.name.startsWith(it, ignoreCase = true) }
            }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
    } catch (_: Exception) {
        null
    }

    fun loopback(): InetAddress = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
}
