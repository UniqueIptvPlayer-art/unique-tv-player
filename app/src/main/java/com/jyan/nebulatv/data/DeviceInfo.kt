package com.jyan.nebulatv.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import java.net.NetworkInterface

data class NetInfo(val type: String, val ip: String, val mac: String)

object DeviceInfo {
    fun network(context: Context): NetInfo {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val type = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "WiFi"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Móvil"
            else -> "Sin conexión"
        }
        var ip = "—"
        var mac = "—"
        try {
            for (iface in NetworkInterface.getNetworkInterfaces()) {
                if (iface.isLoopback || !iface.isUp) continue
                if (mac == "—") iface.hardwareAddress?.let { bytes -> mac = bytes.joinToString(":") { "%02X".format(it) } }
                for (addr in iface.inetAddresses) {
                    val host = addr.hostAddress.orEmpty()
                    if (!addr.isLoopbackAddress && host.contains('.')) {
                        ip = host
                        break
                    }
                }
                if (ip != "—" && mac != "—") break
            }
        } catch (_: Exception) {}
        if (mac == "—" || mac.all { it == '0' || it == ':' }) {
            try {
                @Suppress("DEPRECATION")
                val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                @Suppress("DEPRECATION")
                wifi.connectionInfo?.macAddress?.takeIf { it != "02:00:00:00:00:00" }?.let { mac = it }
            } catch (_: Exception) {}
        }
        return NetInfo(type, ip, mac)
    }
}
